package com.samirgedeon.releasedock;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

public final class Domain {
  private Domain() {}

  public record CheckItem(
      @NotBlank @Pattern(regexp = "[a-zA-Z0-9_-]{1,48}") String id,
      @NotBlank @Size(max = 100) String title,
      boolean required,
      boolean done) {}

  public record CreateRelease(
      @NotBlank @Size(max = 100) String name,
      @NotBlank @Size(max = 30) String version,
      @NotNull @Size(max = 400) String summary) {}

  public record Checklist(
      @NotNull @Size(max = 20) List<@Valid CheckItem> items, @Min(1) long revision) {}

  public record StateChange(
      @NotBlank String state,
      @NotBlank @Size(max = 1000) String note,
      @Min(1) long revision,
      @NotNull UUID requestId) {}

  public record Credentials(
      @NotBlank @Email @Size(max = 254) String email,
      @NotNull @Size(min = 10, max = 72) String password) {}

  public record Release(
      String id,
      String name,
      String version,
      String summary,
      List<CheckItem> items,
      String state,
      long revision,
      long created) {}

  public record Event(String id, String state, String note, long revision, long created) {}

  public static class Error extends RuntimeException {
    public final int status;

    public Error(int status, String message) {
      super(message);
      this.status = status;
    }
  }

  public static String version(String raw) {
    String normalized = raw.trim();
    if (normalized.startsWith("v")) normalized = normalized.substring(1);
    if (!normalized.matches("(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)")
        || normalized.length() > 30)
      throw new Error(400, "Use a version such as 1.2.3, without leading zeroes.");
    return normalized;
  }

  public static List<CheckItem> checklist(List<CheckItem> input) {
    if (input == null || input.size() > 20) throw new Error(400, "Use at most 20 checklist items.");
    Set<String> ids = new HashSet<>();
    List<CheckItem> result = new ArrayList<>();
    for (CheckItem item : input) {
      if (item == null
          || item.id() == null
          || !item.id().matches("[a-zA-Z0-9_-]{1,48}")
          || !ids.add(item.id())) throw new Error(400, "Checklist IDs must be valid and unique.");
      String title = item.title() == null ? "" : item.title().trim();
      if (title.isEmpty() || title.length() > 100)
        throw new Error(400, "Each checklist item needs a title of 1–100 characters.");
      result.add(new CheckItem(item.id(), title, item.required(), item.done()));
    }
    return List.copyOf(result);
  }

  public static void transition(String current, String next, List<CheckItem> items) {
    boolean allowed =
        switch (current) {
          case "draft" -> next.equals("ready");
          case "ready" -> next.equals("draft") || next.equals("released");
          case "released" -> next.equals("rolled_back");
          default -> false;
        };
    if (!allowed) throw new Error(400, "This release cannot move to that state.");
    if (next.equals("ready")
        && (items.stream().noneMatch(CheckItem::required)
            || items.stream().anyMatch(i -> i.required() && !i.done())))
      throw new Error(400, "Complete every required check and include at least one required item.");
  }

  public static String fingerprint(String state, String note) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest((state + "\u0000" + note).getBytes(StandardCharsets.UTF_8)));
    } catch (Exception error) {
      throw new IllegalStateException(error);
    }
  }
}
