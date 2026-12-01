# Architecture decisions

## Readiness is a domain rule

`Domain` defines checklist items, request/response records and lifecycle rules. A release is Ready only after every required item is complete and at least one required item exists. Optional unchecked work does not block readiness. Publication is permitted only from Ready; rollback only from Released.

A Ready plan can return to Draft. This makes changes explicit and invalidates the previous readiness state without silently editing the recorded checklist. Released and Rolled-back plans remain fixed. The application records manual release outcomes and does not control deployed software.

## Transactions and history

`ReleaseStore` uses Spring JDBC with parameter bindings. Its mutation methods are Spring-managed transactions. A release row is selected with `FOR UPDATE`, scoped to the authenticated owner, before checking state and revision. Conditional updates also match the submitted revision.

A successful mutation advances the revision and inserts one history event in the same transaction. If event insertion fails, the state/revision change rolls back. An integration test deliberately adds an H2 constraint rejecting one test note, triggers the failure and checks that the original state/revision remain intact.

History records preserve stages, notes and revision order. Checklist-save events record that a save happened; they do not retain full historical checklist snapshots. The current fixed checklist remains available on closed release plans.

## Safe retries

State changes include a UUID request ID. The store locks the release, then checks for an existing event with that ID. The fingerprint covers the target state and trimmed note, excluding the submitted revision. An exact retry therefore succeeds without adding another event even after later revisions exist. Reusing the ID for another decision is a conflict.

A replay returns the release's current state, not a stored historical HTTP response. The database uniqueness constraint reinforces request-ID isolation within each release. Checklist writes are version-guarded but do not have idempotency keys; reload after an ambiguous save.

The frontend retains the pending request ID for an identical decision while the page remains open. A deliberately changed payload receives another ID. It disables form controls while saving so a pending render does not discard newer input.

## Ownership and authentication

Account email is normalized to lowercase. BCrypt hashes replace plaintext passwords in storage. Passwords require at least 10 characters and at most 72 UTF-8 bytes, matching BCrypt's input boundary.

Spring Security loads account credentials from H2, authenticates through a provider, changes the session ID on login and stores the security context in the server session. Logout invalidates that session. Sessions expire after 120 minutes of inactivity and are lost on server restart; account/release data stays in H2.

Private release and history queries are owner-scoped. Another account's release returns 404. The app has no administrator role or cross-account management surface.

## HTTP boundaries

Spring Security enforces CSRF for unsafe requests. `/api/session` supplies the session-bound token; the client obtains a fresh token after login/logout. Basic/form-login endpoints are disabled in favor of the JSON account flow. Cookies are HttpOnly and SameSite=Strict.

A servlet filter caps JSON mutation input at 64 KiB before deserialization and throttles authentication by direct client IP. Validation errors return field descriptions without echoing submitted passwords. Unknown JSON fields are rejected. There is no permissive CORS configuration or proxy-header trust override.

The authentication limiter is process-local, expires inactive entries and bounds its partition count. Production behind a proxy needs an explicit trust/rate-limit design because users may otherwise share the proxy's direct address.

## Storage and UI

H2 embedded file mode provides a runnable local application without an external database. The schema initializer is idempotent for fresh installations, not a versioned migration tool. H2's TCP server and web console are not enabled.

The frontend uses ES modules and native forms. User-provided names, summaries, check titles and notes are escaped before template insertion. CSP permits only same-origin scripts/styles and prevents framing. Form labels, native checkboxes, visible focus styles and live status/error regions support keyboard and assistive use. Playwright checks mobile overflow; no formal accessibility audit has been performed.
