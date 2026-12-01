package com.samirgedeon.releasedock;

import static com.samirgedeon.releasedock.Domain.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
    properties = {"spring.datasource.url=jdbc:h2:mem:releasedock-tests;DB_CLOSE_DELAY=-1"})
class ApiTest {
  @Autowired WebApplicationContext context;
  @Autowired RequestBoundary boundary;
  @Autowired JsonMapper json;
  @Autowired ReleaseStore store;
  @Autowired JdbcTemplate db;
  MockMvc mvc;
  static final AtomicInteger ips = new AtomicInteger(1);

  @BeforeEach
  void setup() {
    mvc =
        MockMvcBuilders.webAppContextSetup(context)
            .addFilters(boundary)
            .apply(springSecurity())
            .build();
  }

  MockHttpSession register() throws Exception {
    String email = "test-" + UUID.randomUUID() + "@example.com";
    return (MockHttpSession)
        mvc.perform(
                post("/api/auth/signup")
                    .with(csrf().asHeader())
                    .with(
                        r -> {
                          r.setRemoteAddr("192.0.2." + ips.incrementAndGet());
                          return r;
                        })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json.writeValueAsString(new Credentials(email, "a-safe-test-password"))))
            .andExpect(status().isOk())
            .andReturn()
            .getRequest()
            .getSession();
  }

  Release create(MockHttpSession session) throws Exception {
    return json.readValue(
        mvc.perform(
                post("/api/releases")
                    .session(session)
                    .with(csrf().asHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json.writeValueAsString(
                            new CreateRelease("A clearer launch", "1.2.3", "A useful release."))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        Release.class);
  }

  Release checks(MockHttpSession session, Release release, boolean done) throws Exception {
    return json.readValue(
        mvc.perform(
                put("/api/releases/" + release.id() + "/checklist")
                    .session(session)
                    .with(csrf().asHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json.writeValueAsString(
                            new Checklist(
                                List.of(new CheckItem("qa", "Quality checks", true, done)),
                                release.revision()))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        Release.class);
  }

  Release state(MockHttpSession session, Release release, String next) throws Exception {
    return json.readValue(
        mvc.perform(
                post("/api/releases/" + release.id() + "/state")
                    .session(session)
                    .with(csrf().asHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json.writeValueAsString(
                            new StateChange(
                                next, "A clear decision.", release.revision(), UUID.randomUUID()))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        Release.class);
  }

  @Test
  void authenticationAndCsrfProtectPrivateMutations() throws Exception {
    mvc.perform(get("/api/releases")).andExpect(status().isUnauthorized());
    MockHttpSession session = register();
    mvc.perform(
            post("/api/releases")
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void readinessIsBlockedUntilRequiredChecksPass() throws Exception {
    var session = register();
    Release release = checks(session, create(session), false);
    mvc.perform(
            post("/api/releases/" + release.id() + "/state")
                .session(session)
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        new StateChange(
                            "ready", "Review.", release.revision(), UUID.randomUUID()))))
        .andExpect(status().isBadRequest());
    assertEquals("ready", state(session, checks(session, release, true), "ready").state());
  }

  @Test
  void completeLifecyclePreservesHistory() throws Exception {
    var session = register();
    Release release = state(session, checks(session, create(session), true), "ready");
    release = state(session, release, "released");
    release = state(session, release, "rolled_back");
    mvc.perform(get("/api/releases/" + release.id() + "/events").session(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(5))
        .andExpect(jsonPath("$[0].state").value("rolled_back"));
  }

  @Test
  void otherAccountsCannotReadOrMutateRelease() throws Exception {
    var owner = register();
    Release release = create(owner);
    var other = register();
    mvc.perform(get("/api/releases/" + release.id()).session(other))
        .andExpect(status().isNotFound());
    mvc.perform(get("/api/releases/" + release.id() + "/events").session(other))
        .andExpect(status().isNotFound());
    mvc.perform(
            put("/api/releases/" + release.id() + "/checklist")
                .session(other)
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Checklist(List.of(), 1))))
        .andExpect(status().isNotFound());
  }

  @Test
  void staleChecklistWriteCannotReplaceSavedChecks() throws Exception {
    var session = register();
    Release original = create(session);
    checks(session, original, true);
    mvc.perform(
            put("/api/releases/" + original.id() + "/checklist")
                .session(session)
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Checklist(List.of(), 1))))
        .andExpect(status().isConflict());
  }

  @Test
  void readyChecklistRequiresExplicitReturnToDraft() throws Exception {
    var session = register();
    Release ready = state(session, checks(session, create(session), true), "ready");
    mvc.perform(
            put("/api/releases/" + ready.id() + "/checklist")
                .session(session)
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Checklist(List.of(), ready.revision()))))
        .andExpect(status().isConflict());
    Release draft = state(session, ready, "draft");
    assertEquals("draft", checks(session, draft, false).state());
  }

  @Test
  void stateRequestRetriesDoNotDuplicateHistory() throws Exception {
    var session = register();
    Release release = checks(session, create(session), true);
    var change =
        new StateChange("ready", "Approved checklist.", release.revision(), UUID.randomUUID());
    String body = json.writeValueAsString(change);
    for (int i = 0; i < 2; i++)
      mvc.perform(
              post("/api/releases/" + release.id() + "/state")
                  .session(session)
                  .with(csrf().asHeader())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(body))
          .andExpect(status().isOk());
    mvc.perform(get("/api/releases/" + release.id() + "/events").session(session))
        .andExpect(jsonPath("$.length()").value(3));
    mvc.perform(
            post("/api/releases/" + release.id() + "/state")
                .session(session)
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        new StateChange(
                            "ready", "Different note.", release.revision(), change.requestId()))))
        .andExpect(status().isConflict());
  }

  @Test
  void duplicateNormalizedVersionIsRejected() throws Exception {
    var session = register();
    create(session);
    mvc.perform(
            post("/api/releases")
                .session(session)
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new CreateRelease("Duplicate", "v1.2.3", ""))))
        .andExpect(status().isConflict());
  }

  @Test
  void failedEventWriteRollsBackStateAndRevision() throws Exception {
    var session = register();
    Release release = checks(session, create(session), true);
    String owner =
        db.queryForObject("SELECT account_id FROM releases WHERE id=?", String.class, release.id());
    db.execute(
        "ALTER TABLE events ADD CONSTRAINT reject_test_note CHECK (note <> 'force failure')");
    try {
      assertThrows(
          DataIntegrityViolationException.class,
          () ->
              store.state(
                  owner,
                  release.id(),
                  new StateChange(
                      "ready", "force failure", release.revision(), UUID.randomUUID())));
      assertEquals("draft", store.owned(owner, release.id()).state());
      assertEquals(release.revision(), store.owned(owner, release.id()).revision());
    } finally {
      db.execute("ALTER TABLE events DROP CONSTRAINT reject_test_note");
    }
  }

  @Test
  void unknownJsonAndOversizedBodiesRejected() throws Exception {
    var session = register();
    mvc.perform(
            post("/api/releases")
                .session(session)
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"unknown\":true}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/api/releases")
                .session(session)
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("x".repeat(65537)))
        .andExpect(status().isPayloadTooLarge());
  }

  @Test
  void logoutInvalidatesSession() throws Exception {
    var session = register();
    mvc.perform(post("/api/logout").session(session).with(csrf().asHeader()))
        .andExpect(status().isOk());
    assertTrue(session.isInvalid());
  }
}
