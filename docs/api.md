# HTTP API

Base path: `/api`; JSON bodies/responses. Except health, session-token and account-auth routes, endpoints require the Spring Security session cookie. Unsafe requests also need the matching `X-CSRF-TOKEN` header.

Call `GET /api/session` first. It returns `{csrf,user}` and creates a session as needed. After login/logout, request a fresh token. A user value is either null or `{email}`.

| Method | Path | Body | Result |
| --- | --- | --- | --- |
| GET | `/health` | — | `{status:"ok"}` |
| GET | `/session` | — | User summary and CSRF token |
| POST | `/auth/signup` | `{email,password}` | Account summary, authenticated session |
| POST | `/auth/login` | `{email,password}` | Account summary, authenticated session |
| POST | `/logout` | `{}` | Invalidates session |
| GET | `/releases` | — | Owned release plans, newest first |
| POST | `/releases` | `{name,version,summary}` | Draft release, HTTP 201 |
| GET | `/releases/:id` | — | Owned release |
| PUT | `/releases/:id/checklist` | `{items,revision}` | Updated Draft and next revision |
| POST | `/releases/:id/state` | `{state,note,revision,requestId}` | Current release after transition/replay |
| GET | `/releases/:id/events` | — | History, descending revision |

## Creating a release

Names are non-blank and bounded to 100 characters; summaries to 400. Version labels accept `major.minor.patch`, optionally prefixed by lowercase `v`, without leading zeroes, prerelease or build suffixes. Versions are unique per account.

```json
{"name":"A better onboarding experience","version":"1.4.0","summary":"A thoughtful step toward a clearer experience."}
```

## Checklist

```json
{
  "revision": 1,
  "items": [
    {"id":"qa","title":"Quality checks completed","required":true,"done":true},
    {"id":"polish","title":"Final visual polish","required":false,"done":false}
  ]
}
```

At most 20 items. IDs are unique, 1–48 ASCII letters/digits/underscores/hyphens. Titles contain 1–100 characters after trimming. The full checklist replaces the previous Draft checklist. Editing at another stage returns 409; return Ready plans to Draft first.

## State decisions

```json
{"state":"ready","note":"Required checks have passed.","revision":2,"requestId":"a478f0b3-8323-4f59-978c-99e80d8e371f"}
```

Allowed transitions: `draft → ready`, `ready → draft`, `ready → released`, `released → rolled_back`. Readiness additionally requires at least one required item and all required items complete. Notes are trimmed, non-blank and at most 1000 characters.

Every new decision needs a UUID request ID. Preserve that ID and payload when retrying an ambiguous network request. Matching retries add no event; conflicting reuse returns 409. A replay returns the plan's latest state, which may include later changes.

Release responses contain `id,name,version,summary,items,state,revision,created`. History events contain `id,state,note,revision,created`. Timestamps are Unix milliseconds.

## Errors

Application errors contain `{message:string}`. Standard servlet/container failures can use their normal HTTP response format.

- **400:** invalid fields, JSON, checklist, version label or lifecycle action.
- **401:** missing/expired session or invalid login.
- **403:** missing/invalid CSRF token.
- **404:** missing release or another account's private resource.
- **409:** stale revision, fixed checklist, duplicate email/version or conflicting request ID.
- **413:** mutation body exceeds 64 KiB.
- **429:** authentication rate limit.

Reload the latest release before reviewing/retrying a stale-write conflict. Successful requests return 200 except release creation, which returns 201.
