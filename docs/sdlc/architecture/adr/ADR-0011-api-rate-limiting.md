# ADR 0011: In-process API rate limiting (shared filter) now; edge limits when hosting is chosen

Status: accepted (2026-12-01, solution-architect, decision D-056). Promote to `docs/architecture/decisions/0011-*.md`
with the implementing commit.

## Context
SEC-006 / TD-009: no throttling except a hand-rolled fixed one-minute window in `RideMapsController.throttle`. Writes
(posts, comments, chat, reports, upload-URL minting), `/graphql` and large public GET lists are unthrottled; one account
can spam content or exhaust the 10-connection Hikari pool. Hosting provider and instance count are unknown (TD-019), so
an edge/gateway limit cannot be designed yet.

## Options
| Option | Pros | Cons |
|---|---|---|
| Edge/gateway only | No app code | Hosting unknown; cannot do per-user limits without JWT parsing |
| Bucket4j (`com.bucket4j`) | Mature, token bucket, JDBC/Postgres backend for multi-instance | New dependency + ADR; more than needed for one instance |
| **Generalise the existing in-house limiter into a filter** | Matches existing pattern, no dependency, ~150 lines, easy to test | Per-instance counts; fixed window allows boundary bursts |

## Decision
- New package `com.manabandhu.backend.common.ratelimit`: `RateLimiter` interface + `FixedWindowRateLimiter`
  (ConcurrentHashMap keyed `policy:subject`, bounded size with stale-window eviction, same algorithm as the maps throttle)
  and a `RateLimitFilter` registered in `SecurityConfig` **after** `BearerTokenAuthenticationFilter` so the subject is
  the JWT `sub`; anonymous requests use the client IP (`request.getRemoteAddr()`; forwarded headers are trusted only
  once hosting sets `server.forward-headers-strategy`, TODO with DevOps).
- Policies (config `app.rate-limit.*`, starting values, tune with data):

  | Policy | Match | Limit / minute | Key |
  |---|---|---|---|
  | `write` | POST/PUT/PATCH/DELETE `/api/v1/**` | 60 | user |
  | `upload` | media upload-URL endpoints | 20 | user |
  | `chat` | chat/ride-chat message send | 120 | user |
  | `graphql` | `/graphql` | 60 | user |
  | `read-auth` | authenticated GET | 600 | user |
  | `read-public` | public GET list (SecurityConfig list) | 120 | IP |
  | exempt | `/api/v1/health`, `/actuator/health/**` | — | — |

  Most specific policy wins; a request consumes one policy only. `RideMapsController` keeps its tighter limit but
  delegates to the shared `RateLimiter`.
- Rejection: HTTP 429 problem+json via the existing error shape (`error`, `message`), `Retry-After` seconds header.
  Frontend: `@manabandhu/core` maps 429 to an `ApiError` the UI surfaces (no fake success; CLAUDE.md).
- Flag `app.rate-limit.enabled` (default `true`; local profile may raise limits so `authz-smoke.mjs` passes).
- Observability: Micrometer counter `http.ratelimit.rejected{policy}`; WARN log with policy and subject type only
  (no IP or token in logs).
- GraphQL depth/complexity limits are covered by ADR 0008.

## Consequences
- Closes SEC-006 for a single instance. With more than one instance, effective limits multiply by instance count;
  when hosting is decided (TD-019), add an edge limit and/or swap `RateLimiter` for a Bucket4j Postgres-backed
  implementation (new ADR).
- Rollback: set `app.rate-limit.enabled=false` (config only) or revert.
