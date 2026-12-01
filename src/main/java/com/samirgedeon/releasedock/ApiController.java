package com.samirgedeon.releasedock;

import static com.samirgedeon.releasedock.Domain.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ApiController {
  private final ReleaseStore store;
  private final JdbcTemplate db;
  private final PasswordEncoder encoder;
  private final AuthenticationManager auth;
  private final HttpSessionSecurityContextRepository contexts;
  private final HttpSessionCsrfTokenRepository tokens;

  public ApiController(
      ReleaseStore store,
      JdbcTemplate db,
      PasswordEncoder encoder,
      AuthenticationManager auth,
      HttpSessionSecurityContextRepository contexts,
      HttpSessionCsrfTokenRepository tokens) {
    this.store = store;
    this.db = db;
    this.encoder = encoder;
    this.auth = auth;
    this.contexts = contexts;
    this.tokens = tokens;
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "ok");
  }

  @GetMapping("/session")
  public Map<String, Object> session(CsrfToken token, Authentication authentication) {
    Map<String, Object> result = new HashMap<>();
    result.put("csrf", token.getToken());
    result.put(
        "user",
        authentication != null && !(authentication instanceof AnonymousAuthenticationToken)
            ? Map.of("email", authentication.getName())
            : null);
    return result;
  }

  @PostMapping("/auth/{action}")
  public Map<String, String> authenticate(
      @PathVariable String action,
      @Valid @RequestBody Credentials input,
      HttpServletRequest request,
      HttpServletResponse response) {
    if (!Set.of("signup", "login").contains(action))
      throw new Domain.Error(404, "Endpoint not found.");
    String email = input.email().trim().toLowerCase(Locale.ROOT);
    if (input.password().getBytes(StandardCharsets.UTF_8).length > 72)
      throw new Domain.Error(400, "Use a password of at most 72 UTF-8 bytes.");
    if (action.equals("signup")) {
      db.update(
          "INSERT INTO accounts VALUES(?,?,?)",
          UUID.randomUUID().toString(),
          email,
          encoder.encode(input.password()));
    }
    Authentication authenticated =
        auth.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(email, input.password()));
    request.getSession(true);
    request.changeSessionId();
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(authenticated);
    SecurityContextHolder.setContext(context);
    contexts.saveContext(context, request, response);
    tokens.saveToken(null, request, response);
    return Map.of("email", email);
  }

  private String owner(Principal principal) {
    return store.accountId(principal.getName());
  }

  @GetMapping("/releases")
  public List<Release> releases(Principal principal) {
    return store.list(owner(principal));
  }

  @PostMapping("/releases")
  @ResponseStatus(HttpStatus.CREATED)
  public Release create(Principal principal, @Valid @RequestBody CreateRelease input) {
    return store.create(owner(principal), input);
  }

  @GetMapping("/releases/{id}")
  public Release show(Principal principal, @PathVariable String id) {
    return store.owned(owner(principal), id);
  }

  @PutMapping("/releases/{id}/checklist")
  public Release checklist(
      Principal principal, @PathVariable String id, @Valid @RequestBody Checklist input) {
    return store.save(owner(principal), id, input);
  }

  @PostMapping("/releases/{id}/state")
  public Release state(
      Principal principal, @PathVariable String id, @Valid @RequestBody StateChange input) {
    return store.state(owner(principal), id, input);
  }

  @GetMapping("/releases/{id}/events")
  public List<Event> events(Principal principal, @PathVariable String id) {
    return store.events(owner(principal), id);
  }
}
