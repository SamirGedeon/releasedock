# ReleaseDock

**A clear path to your next release.** A private release-planning workspace built with **Java 21, Spring Boot 4.2, Spring Security, Spring JDBC and H2**.

Prepare a checklist, verify the essentials, and keep a timeline of readiness decisions, publications and rollbacks. ReleaseDock records the decisions and outcomes; it does not deploy or roll back your software.

![Release workspace](docs/dashboard.png)

## Features

- Private accounts with independent release plans.
- Create releases with a name, summary and normalized `major.minor.patch` version.
- Add required and optional checklist items, then track completion.
- Block readiness until every required check is complete and at least one required item exists.
- Freeze checks at Ready; return explicitly to Draft before editing again.
- Record publication and rollback decisions with explanatory notes.
- Preserve an append-only-through-the-application history of changes.
- Reject stale writes and deduplicate retried state changes.
- Use the workspace on desktop or mobile.

## Run locally

Requires a **Java 21 JDK**. The Maven Wrapper downloads Maven 3.9.11 automatically; a global Maven installation is not required.

```sh
./mvnw package
java -jar target/releasedock-1.0.0.jar
```

Open **http://localhost:8094** and create an account. No demo credentials or seed releases are included. On Windows, use `mvnw.cmd`.

The frontend uses plain JavaScript and CSS served by Spring Boot. It needs no build step. Node.js is only used for browser tests and formatting.

Release/account data persists in `var/releasedock.mv.db`, outside version control. Login sessions are in memory; restarting the server requires signing in again.

## A deliberate release lifecycle

| State | Available actions |
| --- | --- |
| Draft | Edit checks, or mark Ready after required checks pass |
| Ready | Record publication, or return to Draft for changes |
| Released | Record a rollback |
| Rolled back | Read the closed plan and its history |

Optional checks do not block readiness. A checklist containing only optional items cannot be marked Ready. ReleaseDock models one owner's readiness decision; it does not claim an independent reviewer approved the release.

Every checklist save and state change adds a history entry. Publication and rollback records include the note supplied by the owner. They do not invoke deployment providers, GitHub releases, CI pipelines or production infrastructure.

![Checklist, release actions and history](docs/checklist.png)

## Version and request integrity

Each release has a numeric revision. Draft saves and state changes require the current revision; stale requests return **409**. State changes also carry a UUID request ID. Retrying the same ID with the same state/note adds no duplicate record, even if the original revision is now old. Reusing that ID with another payload returns 409.

The browser keeps a state-change request ID while retrying the same pending decision. Reloading starts a fresh attempt, so reload current state before resubmitting after an ambiguous network failure. Checklist saves use revision protection without request IDs.

Version labels use the stable `major.minor.patch` subset of semantic versioning. An optional lowercase `v` prefix is normalized away. Leading zeroes, prerelease labels and build metadata are not supported. A version label is unique within an account's workspace.

## Architecture

```mermaid
flowchart LR
    A[Plain JavaScript + responsive CSS] -->|Session + CSRF-protected JSON| B[Spring MVC controllers]
    B --> C[Readiness rules + transactional release store]
    C --> D[(Embedded H2)]
    B --> E[Spring Security]
    C --> F[Versioned event history]
```

- **Domain:** validated checklist definitions, stable version rules and explicit state transitions.
- **Persistence:** parameterized Spring JDBC queries and transactional row locks/version predicates.
- **Authentication:** Spring Security, BCrypt password hashing, session fixation protection and server-side logout.
- **Frontend:** native forms, escaped text rendering, a restrictive content security policy and responsive layouts.

See [architecture decisions](docs/architecture.md) and the [HTTP API reference](docs/api.md).

## Validation

```sh
./mvnw test
./mvnw package
npm ci
npx playwright install chromium --only-shell
npm run test:e2e
```

The Java suite exercises version validation, optional/required checks, forbidden transitions, private resource isolation, stale writes, idempotent retries, JSON/body validation, session logout and transactional rollback after a history-write failure.

The browser suite starts its own server on port **8094** using a separate `var/e2e` database. Keep that port free. It covers the full checklist/readiness/publication/rollback flow, password login, actual CSRF enforcement, account isolation, duplicate decisions and mobile overflow. GitHub Actions runs both suites.

`PLAYWRIGHT_EXTERNAL_SERVER=1` uses an existing development server and creates test accounts/releases in its database. `PLAYWRIGHT_CHROMIUM_PATH` selects an existing Chromium executable. Screenshots use fictional release content.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8094` | HTTP listener |
| `DATABASE_URL` | `jdbc:h2:file:./var/releasedock;DB_CLOSE_ON_EXIT=FALSE` | Embedded H2 path or operator-provided JDBC URL |
| `DATABASE_PASSWORD` | empty | H2 account password |
| `COOKIE_SECURE` | `false` | Enable Secure session cookies for public HTTPS |

The application uses a 120-minute inactivity session timeout, HttpOnly and SameSite=Strict cookies. Unsafe API requests require a session-bound CSRF token. JSON mutation bodies are capped at 64 KiB and unknown properties are rejected. Registration/login share a process-local limit of 20 attempts per direct IP in 15 minutes.

A [Docker example](docs/docker.md) is included. The native Java build and packaged JAR were tested; the Docker image has not been built in this environment. For public hosting, configure HTTPS, set `COOKIE_SECURE=true`, persist the database directory and choose a deliberate proxy/session/rate-limit policy. No forwarded-header trust override is included.

This repository publishes source and run instructions, not a hosted demo. Stop the application before copying its embedded H2 database, or use H2's supported backup mechanism.

## Scope and tradeoffs

Each account has one version namespace. A plan supports up to 20 checks. Names, versions and summaries are set at creation in the UI; checklist items can be added, removed and checked in Draft. There are no release deletion/renaming routes, teams, independent approvals, deployment integrations, scheduled releases, notifications, password recovery or email verification.

History cannot be edited/deleted through the app but is not a tamper-proof audit system. H2 is tested in embedded file mode and in-memory test mode; no PostgreSQL compatibility or distributed deployment claim is made. The startup schema initializer creates fresh tables but is not a migration framework. Introduce versioned migrations before changing deployed tables.

## License

[MIT](LICENSE)
