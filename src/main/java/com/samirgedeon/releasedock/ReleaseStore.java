package com.samirgedeon.releasedock;

import static com.samirgedeon.releasedock.Domain.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ReleaseStore {
  private final JdbcTemplate db;
  private final JsonMapper json;
  private final Clock clock;

  public ReleaseStore(JdbcTemplate db, JsonMapper json, Clock clock) {
    this.db = db;
    this.json = json;
    this.clock = clock;
  }

  public String accountId(String email) {
    return db.queryForObject("SELECT id FROM accounts WHERE email=?", String.class, email);
  }

  public List<Release> list(String owner) {
    return db.query(
        "SELECT * FROM releases WHERE account_id=? ORDER BY created DESC,id", this::map, owner);
  }

  public Release owned(String owner, String id) {
    return db
        .query("SELECT * FROM releases WHERE id=? AND account_id=?", this::map, id, owner)
        .stream()
        .findFirst()
        .orElseThrow(() -> new Domain.Error(404, "Release not found."));
  }

  private Release lock(String owner, String id) {
    return db
        .query(
            "SELECT * FROM releases WHERE id=? AND account_id=? FOR UPDATE", this::map, id, owner)
        .stream()
        .findFirst()
        .orElseThrow(() -> new Domain.Error(404, "Release not found."));
  }

  private Release map(ResultSet row, int index) throws SQLException {
    return new Release(
        row.getString("id"),
        row.getString("name"),
        row.getString("release_version"),
        row.getString("summary"),
        json.readValue(row.getString("checklist"), new TypeReference<List<CheckItem>>() {}),
        row.getString("state"),
        row.getLong("revision"),
        row.getLong("created"));
  }

  @Transactional
  public Release create(String owner, CreateRelease input) {
    String id = UUID.randomUUID().toString();
    String name = input.name().trim();
    if (name.isEmpty()) throw new Domain.Error(400, "Give this release a name.");
    db.update(
        "INSERT INTO releases VALUES(?,?,?,?,?,?,?,?,?)",
        id,
        owner,
        name,
        version(input.version()),
        input.summary().trim(),
        "[]",
        "draft",
        1,
        clock.millis());
    event(id, "draft", "Release created.", 1, null, null);
    return owned(owner, id);
  }

  @Transactional
  public Release save(String owner, String id, Checklist input) {
    List<CheckItem> items = checklist(input.items());
    Release current = lock(owner, id);
    if (current.revision() != input.revision())
      throw new Domain.Error(409, "Release changed. Reload before saving.");
    if (!current.state().equals("draft"))
      throw new Domain.Error(409, "Return a ready release to draft before editing checks.");
    int changed =
        db.update(
            "UPDATE releases SET checklist=?,revision=revision+1 WHERE id=? AND account_id=? AND revision=?",
            json.writeValueAsString(items),
            id,
            owner,
            input.revision());
    if (changed != 1) throw new Domain.Error(409, "Release changed. Reload before saving.");
    event(id, "draft", "Checklist updated.", input.revision() + 1, null, null);
    return owned(owner, id);
  }

  @Transactional
  public Release state(String owner, String id, StateChange input) {
    Release current = lock(owner, id);
    String note = input.note().trim();
    if (note.isEmpty()) throw new Domain.Error(400, "Add a note describing this change.");
    String requestId = input.requestId().toString();
    String fingerprint = fingerprint(input.state(), note);
    List<String> existing =
        db.query(
            "SELECT fingerprint FROM events WHERE release_id=? AND request_id=?",
            (rs, n) -> rs.getString(1),
            id,
            requestId);
    if (!existing.isEmpty()) {
      if (!existing.getFirst().equals(fingerprint))
        throw new Domain.Error(409, "This request ID was used for another change.");
      return current;
    }
    if (current.revision() != input.revision())
      throw new Domain.Error(409, "Release changed. Reload before continuing.");
    transition(current.state(), input.state(), current.items());
    int changed =
        db.update(
            "UPDATE releases SET state=?,revision=revision+1 WHERE id=? AND account_id=? AND revision=?",
            input.state(),
            id,
            owner,
            input.revision());
    if (changed != 1) throw new Domain.Error(409, "Release changed. Reload before continuing.");
    event(id, input.state(), note, input.revision() + 1, requestId, fingerprint);
    return owned(owner, id);
  }

  private void event(
      String id, String state, String note, long revision, String requestId, String fingerprint) {
    db.update(
        "INSERT INTO events VALUES(?,?,?,?,?,?,?,?)",
        UUID.randomUUID().toString(),
        id,
        state,
        note,
        revision,
        requestId,
        fingerprint,
        clock.millis());
  }

  public List<Event> events(String owner, String id) {
    owned(owner, id);
    return db.query(
        "SELECT * FROM events WHERE release_id=? ORDER BY revision DESC",
        (rs, n) ->
            new Event(
                rs.getString("id"),
                rs.getString("state"),
                rs.getString("note"),
                rs.getLong("revision"),
                rs.getLong("created")),
        id);
  }
}
