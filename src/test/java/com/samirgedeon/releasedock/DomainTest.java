package com.samirgedeon.releasedock;

import static com.samirgedeon.releasedock.Domain.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DomainTest {
  CheckItem item(boolean required, boolean done) {
    return new CheckItem("test", "A useful check", required, done);
  }

  @Test
  void versionNormalizesOptionalPrefix() {
    assertEquals("1.2.3", version(" v1.2.3 "));
  }

  @ParameterizedTest
  @ValueSource(strings = {"01.2.3", "1.2", "1.2.3-beta", "-1.2.3", "latest"})
  void invalidVersionsRejected(String input) {
    assertThrows(Domain.Error.class, () -> version(input));
  }

  @Test
  void optionalChecksDoNotBlockReadiness() {
    assertDoesNotThrow(
        () -> transition("draft", "ready", List.of(item(true, true), item(false, false))));
  }

  @Test
  void incompleteRequiredChecksBlockReadiness() {
    assertThrows(
        Domain.Error.class, () -> transition("draft", "ready", List.of(item(true, false))));
  }

  @Test
  void emptyOrOptionalOnlyChecklistsCannotBeReady() {
    assertThrows(Domain.Error.class, () -> transition("draft", "ready", List.of()));
    assertThrows(
        Domain.Error.class, () -> transition("draft", "ready", List.of(item(false, true))));
  }

  @Test
  void lifecycleIncludesExplicitReopeningAndTerminalRollback() {
    assertDoesNotThrow(() -> transition("ready", "draft", List.of()));
    assertDoesNotThrow(() -> transition("ready", "released", List.of()));
    assertDoesNotThrow(() -> transition("released", "rolled_back", List.of()));
    assertThrows(Domain.Error.class, () -> transition("rolled_back", "draft", List.of()));
    assertThrows(Domain.Error.class, () -> transition("draft", "released", List.of()));
  }

  @Test
  void duplicateChecklistIdsRejected() {
    assertThrows(
        Domain.Error.class, () -> checklist(List.of(item(true, false), item(false, false))));
  }

  @Test
  void checklistTitlesAreTrimmed() {
    assertEquals(
        "Reviewed",
        checklist(List.of(new CheckItem("one", " Reviewed ", true, false))).getFirst().title());
  }

  @Test
  void fingerprintSeparatesActionsAndNotes() {
    assertEquals(fingerprint("ready", "Reviewed"), fingerprint("ready", "Reviewed"));
    assertNotEquals(fingerprint("ready", "Reviewed"), fingerprint("released", "Reviewed"));
    assertNotEquals(fingerprint("ready", "Reviewed"), fingerprint("ready", "Changed"));
  }
}
