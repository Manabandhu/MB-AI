# Architecture assessment
Author: solution-architect   Date: 2026-12-01   Mode: ASSESS (local clone only, no remote access)

Related: `docs/architecture/platform.md`, ADRs 0001–0007 in `docs/architecture/decisions/`,
`docs/reviews/2026-10-09-end-to-end-security-review.md`, `docs/sdlc/onboarding/devops-baseline.md`.
Tech-debt register: `docs/sdlc/architecture/tech-debt.md` (TD-001…TD-020). This document does not restate ADRs; it links to them.

## System map

Governed pnpm monorepo, modular monolith (per `platform.md`): one adaptive Expo client, one Spring Boot API, one
Supabase project (Postgres 17 + Auth + Storage + Realtime).

| Component | Path | Responsibility |
|---|---|---|
| Expo client | `frontend/` | Native phone/tablet/foldable + web (RN Web). Router files in `src/app` are thin; 19 feature modules in `src/modules/<feature>` (ADR 0003, 0004). Shared UI in `src/modules/shared/ui` (ADR 0005). |
| Client infra | `frontend/src/lib` | `api.ts` (`apiFetch` with Supabase bearer token), `supabase.ts`, `authStore.ts` (Zustand), query persistence, env (Zod-validated `EXPO_PUBLIC_*`). |
| Shared core | `packages/core` | Platform-free HTTP client, error types, formatters, `ModuleMeta` (ADR 0007, enforced by `pnpm verify:core`). |
| Design system | `packages/design-system` | Tokens + breakpoints; JSON export for future native clients (ADR 0005, 0007). |
| Contracts | `packages/api-contracts` | `rest/openapi.yaml` (165 paths), `graphql/schema.graphqls` (copy of runtime schema), `events/asyncapi.yaml` (one channel, not implemented by a broker). Not a pnpm package (no `package.json`). |
| API | `backend/` (`com.manabandhu.backend`) | Spring Boot 4.1 modular monolith, package-by-feature: admin, ai, auth, chat, community, events, expenses, foundation, immigration, jobs, marketplace, media, notifications, onboarding, referrals, rides, rooms, safety, utilities, plus `common`, `config`, `health`. ~250 REST mappings under `/api/v1`, GraphQL at `/graphql` (community, rooms, rides, events only). |
| Schedulers (in API process) | `notifications/NotificationDispatcherService`, `rides/RideChatPurgeScheduler` | Expo push dispatch (`FOR UPDATE SKIP LOCKED`, multi-instance safe); ride chat purge (every 10 min). |
| Database | Supabase Postgres 17, Flyway `backend/src/main/resources/db/migration` V1–V42 (V29 lives only in the hosted DB) | System of record. RLS enabled, `anon`/`authenticated` revoked on tables; access mediated by Spring. PostGIS (V20, moved to `extensions` in V38). |
| Identity | Supabase Auth | Issues JWTs (ES256/RS256 via JWKS); roles in `app_metadata.roles`. |
| Control plane | `backend/.../admin`, `frontend/src/app/admin` | Super Admin dispatches allow-listed GitHub Actions workflows (ADR 0002). |
| Governance tooling | `scripts/`, `.codex/skills`, `.claude/`, `REVIEW.md` | verify:* checks (contracts, skills, routes, screens, boundaries, design, secrets), authz smoke suite, offline stack. |
| CI/CD | `.github/workflows/` | See `devops-baseline.md`. Deploy/rollback run an opaque `secrets.*_COMMAND`; no Dockerfile or IaC in repo. |

Folders named in `platform.md` that do **not** exist: `services/`, `infra/` (TD-016).

```mermaid
flowchart LR
  subgraph Client["Expo client (frontend/)"]
    R[Expo Router src/app] --> M[Feature modules src/modules/*]
    M --> L[lib/api.ts apiFetch]
    M -. onboarding only .-> SB[lib/supabase.ts]
    L --> C["@manabandhu/core HTTP client"]
    AS[lib/authStore.ts] --> SB
    CH[chat useRealtimeChat] --> SB
  end
  C -- "REST /api/v1 + Bearer JWT" --> API
  subgraph API["Spring Boot 4.1 (backend/)"]
    SEC[SecurityConfig: JWT resource server, explicit public GET list] --> CTRL[REST controllers]
    SEC --> GQL[GraphQL controllers /graphql]
    CTRL --> SVC[Feature services: Actor / *Access authz]
    GQL --> SVC
    SVC --> REPO[JPA repos + JdbcTemplate]
    SCHED[@Scheduled dispatch + purge] --> SVC
    ADM[admin AutomationService] --> GH[(GitHub Actions API)]
    SVC --> SADM[SupabaseAdminClient / MediaService]
    SVC --> MAPS[(Google Maps web services)]
    SCHED --> EXPO[(Expo Push)]
  end
  REPO -- "JDBC (pooler, sslmode=require)" --> PG[(Supabase Postgres 17 + PostGIS, RLS on)]
  SB -- "Auth, onboarding tables (owner RLS), Realtime private channel" --> SUPA[(Supabase Auth / Realtime / Storage)]
  SADM -- "service-role key" --> SUPA
  SEC -. "JWKS" .-> SUPA
  FW[Flyway: deployed backend startup or migrate.yml] --> PG
```

### Request / data flow
1. Client signs in with Supabase Auth (`authStore.ts`); session stored in SecureStore (chunked, `lib/chunkedStorage.ts`).
2. Module `api.ts` calls `apiFetch(path)`; `@manabandhu/core` attaches `Authorization: Bearer <access_token>` and parses
   RFC 9457 problem+json errors into `ApiError`/`AuthError`.
3. Spring `SecurityConfig` validates JWT (JWKS, issuer, audience `authenticated`, timestamps); maps
   `app_metadata.roles` to `ROLE_*`. Public routes are an explicit GET list; `/api/v1/admin/**` and `/actuator/**`
   (except health/info) need ADMIN or SUPER_ADMIN; everything else authenticated.
4. Controllers (REST and GraphQL) call the same services; services resolve `Actor.require(authentication)` and enforce
   ownership/membership (`requireOwner`, `RideAccess`, `ExpenseAccess`, `requireParticipant`).
5. Services use Spring Data JPA (Hibernate `ddl-auto: validate`, `open-in-view: false`) and some `JdbcTemplate`;
   counters/state machines use `PESSIMISTIC_WRITE` row locks.
6. Errors are mapped by `ApiExceptionHandler` / `GraphqlExceptionResolver`; 5xx bodies never leak internals.
7. Paging: Spring `PagedModel` DTO (`content` + `page`), max page size 500; `common/Paging` caps lists.

### Contracts
- REST: `packages/api-contracts/rest/openapi.yaml` is hand-maintained; code is not generated from it and nothing checks
  it against controllers (165 paths vs ~250 mappings; TD-004). Frontend↔backend route parity *is* checked
  (`pnpm verify:routes`), but request/response shapes are hand-written TS types on the client.
- GraphQL: canonical and runtime copies must be byte-identical (`verify:contracts`). No client in the repo uses
  GraphQL (TD-005).
- AsyncAPI: describes `notification.requested.v1`, but there is no broker; notifications are a DB table polled by the
  dispatcher. Treat as aspirational.

## Tech stack

| Layer | Choice (version) | Source |
|---|---|---|
| Client | Expo SDK 57, React Native 0.86.3, React 19.2.3, Expo Router 57, RN Web 0.21, TypeScript ~6.0.3 | `frontend/package.json` |
| Client UI/data | Tamagui 2.7.7, TanStack Query 5.105 (+ AsyncStorage persister), Zod 4, Zustand 5, RHF 7, i18next 26, Lucide, react-native-maps 1.27 | `frontend/package.json` |
| Backend | Java 25 (temurin), Spring Boot 4.1.0: webmvc, security + oauth2 resource server, data-jpa, graphql, validation, actuator, flyway (+ flyway-database-postgresql) | `backend/pom.xml` |
| DB | Supabase Postgres 17, PostGIS; tests use H2 in PostgreSQL mode | `application.yml`, tests |
| Build | pnpm 11.21 workspaces, Maven wrapper, Biome 2.6.4, EAS (`frontend/eas.json`: development/staging/production) | root `package.json` |
| Runtime | Node >= 22.18 for tooling; JVM 25 for API; hosting provider undecided (deploy commands are secrets) | workflows |

## Data & integrations
- **Store:** single Supabase Postgres. ~42 Flyway migrations, append-only, RLS + revoke on each table (V31, V39 hardening).
  `ignore-migration-patterns: "*:missing"` tolerates an out-of-repo V29 load-test seed in the hosted DB (TD-002).
  Baseline at version 0 both at startup and in `migrate.yml`.
- **Environments share one DB:** local, sandbox and (by README) deployed backend all point at the same hosted
  `manabandhu` project; local runs disable Flyway (TD-001).
- **External APIs (server-side):** Supabase Admin/Storage (service-role key; `SupabaseAdminClient`, `MediaService`),
  Google Maps web services (`RideMapsController`, per-user throttle), Expo Push (`NotificationDispatcherService`,
  timeouts set), GitHub Actions dispatch (`admin/AutomationService`).
- **Client-direct Supabase:** Auth; onboarding tables (`frontend/src/modules/onboarding/api.ts`, owner RLS, documented
  exception) although a backend `onboarding` package also serves `/api/v1/onboarding/config` (TD-011); Realtime
  private channel for chat (`chat/hooks/useRealtimeChat.ts`, participant-only policy V31).
- **Queues:** none. Notification outbox table + polling with `SKIP LOCKED`.
- **AI:** `backend/.../ai` stores assistant conversations/messages/citations; no model provider integration found.

## Cross-cutting
- **Authn:** Supabase JWT validated in Spring (ES256/RS256, issuer, audience). If JWKS URI is blank the decoder rejects
  all tokens (fail closed). Defaults in `application.yml` point at the hosted project ref (TD-003).
- **Authz:** service-layer `Actor` pattern (strong, codified in `CLAUDE.md`/`REVIEW.md`); trusted roles/gender from
  `app_metadata` only. Coarse URL rules in `SecurityConfig`. `ADMIN_PUBLIC_ACCESS_ENABLED` is ignored unless issuer is
  local (`AdminAccessPolicy`). Privileged actions audited to `admin_audit_log` (`common/audit/AdminAuditService`).
- **Config & secrets:** env vars (`backend/.env`, gitignored; `.env.example` placeholders); `EXPO_PUBLIC_*` validated
  with Zod; GitHub Environment secrets for deploy. `pnpm verify:secrets` scans tracked files. Historic leaked tokens
  (commit `1e8022a`) need rotation — owned by security review, not re-tracked here.
- **Logging/observability:** SLF4J default; actuator health/info/metrics (metrics admin-only). No correlation/trace IDs,
  no structured logging, no metrics export or alerting, despite `platform.md` requiring trace IDs (TD-007).
- **Error handling:** uniform RFC 9457 problem+json with `error`/`message` aliases; GraphQL resolver mirrors it.
- **Rate limiting:** only the maps proxy throttles; no general API or GraphQL depth/complexity limits (TD-009).
- **CORS:** explicit origins + permissive LAN patterns by default; production must blank the patterns (TD-010).
- **i18n:** i18next with en/hi/te (~90 keys) used only in a handful of foundation files; ~98 screens hardcode English (TD-012).

## Code health
- **Structure:** clean package-by-feature backend with an acyclic dependency graph (features depend on `auth`, `common`,
  and a few shared services: `chat`, `notifications`, `media`). Not enforced by any test (TD-008). Frontend module
  boundaries are enforced (`verify:boundaries`) but `src/lib/authStore.ts` imports from `modules/auth` and
  `modules/rooms` (lib→module inversion, TD-014).
- **Conventions:** strong, written down and machine-checked: skill coupling, route parity, screen catalog, design-system
  ratchet (baseline now empty), secrets scan, Conventional Commits.
- **Tests:** backend ~57 test classes, mostly Mockito service tests (authz denied paths), 5 Spring context/web tests;
  DB-touching tests use H2 with `ddl-auto: none` and Flyway off, so migrations, RLS, PostGIS and Hibernate `validate`
  are not exercised in CI (TD-006). Frontend: 24 `node --test` files on pure utils; no component, integration or e2e
  tests (TD-013). `authz-smoke.mjs` (81 checks) needs the offline PG stack and is not in CI.
- **Patterns to keep:** `Actor`-based authz in services; problem+json errors; `PagedModel` + caps; pessimistic locks on
  state machines; `SKIP LOCKED` outbox; thin router files; module-owned Home widgets (ADR 0006).
- **Anti-patterns found:** load-then-`stream().limit()` reads in `RideRatingService`, `ListingCategoryService`,
  `ListingFavoriteService`, and uncapped `findAll()` in immigration/utilities content services (TD-015); very large
  UI files (`UniversalMapView.web.tsx` 953 lines, `RoomForm.tsx` 861, `RideManageScreen.tsx` 761; TD-017); duplicated
  `IdentityResponse` type in `lib/api.ts` and `lib/authStore.ts`; hard-coded marketing metrics in content services
  (security review open item 3, TD-018).
- **Doc drift:** ADR 0005 says Uniwind remains, but it is gone (0 `className=` usages); `platform.md` lists
  `services/` and `infra/` folders that do not exist; README says V1 "has not been applied" (TD-016).

## Tech-debt register
Full register with severity, evidence, fix and size: `docs/sdlc/architecture/tech-debt.md`. Summary:

| ID | Item | Where | Impact | Effort (S/M/L) | Recommendation |
|---|---|---|---|---|---|
| TD-001 | One shared hosted DB for local, sandbox and deployed backend | `README.md`, `scripts/dev-backend.mjs`, `backend/.env.example` | Dev traffic hits real data; no staging; risky migrations | M | Separate dev/staging Supabase project or local Supabase CLI stack; make offline stack default for dev |
| TD-002 | Out-of-repo V29 + `ignore-migration-patterns: *:missing` | `application.yml`, `migrate.yml` | Schema history not reproducible; masks real missing migrations | S | Document/remove V29 in hosted DB, then drop the ignore pattern |
| TD-003 | Hosted project ref as config default | `application.yml`, `scripts/dev-backend.mjs` | Misconfigured envs silently trust/point at shared project | S | No default for JWKS/issuer/project URL; fail fast on startup |
| TD-004 | OpenAPI not verified against controllers; not linted in CI | `packages/api-contracts/rest/openapi.yaml`, `contracts-ci.yml` | Contract drift (165 paths vs ~250 mappings) | M | Add route-vs-OpenAPI parity check + Redocly lint to contracts-ci |
| TD-005 | GraphQL surface with no client | `*GraphqlController.java`, `schema.graphqls` | Double authz/attack surface, upkeep | M | ADR: freeze or retire GraphQL; add depth/complexity limits meanwhile |
| TD-006 | Tests use H2; migrations/RLS/`validate` untested in CI | `backend/src/test` | Schema/entity drift ships | M | Postgres (PostGIS) service container in backend-ci; run Flyway + validate + authz smoke |
| TD-007 | No correlation IDs, structured logs, metrics export, alerts | backend-wide | Blind in production; violates `platform.md` | M | Micrometer tracing/OTel + JSON logs + request-id filter |

(TD-008 … TD-020 in the register.)

## Risks
1. **Shared production-like database for all work** (TD-001, TD-002): one bad local query or migration affects every
   environment; there is no staging to verify migrations or rollback. Highest delivery risk.
2. **Opaque deploy/rollback** (`secrets.*_COMMAND`, no Dockerfile/IaC): hosting target unknown; rollback is untested
   and DB changes are forward-only (see `devops-baseline.md`).
3. **Test fidelity gap** (TD-006, TD-013): CI green does not prove migrations, RLS, PostGIS queries, or UI flows work.
4. **Contract drift** (TD-004): OpenAPI is incomplete and client types are hand-written.
5. **Fragile large files** in rooms/rides/maps (TD-017): most feature work lands there.
6. **Unknowns:** hosted Supabase state (paused per security review; V29 contents), hosting provider, GitHub Environment
   protection rules, provider keys (Maps, Expo push, Apple/Google, SMS).
7. **Supply-chain freshness:** very recent majors (Spring Boot 4.1, Java 25, Expo 57, TS 6); fine, but upgrade churn is
   frequent. `TODO: confirm` support windows when planning upgrades.

## Recommended conventions for new work
- Follow `CLAUDE.md` non-negotiables and `REVIEW.md`; load the module skill from `.codex/skills` and update it in the
  same change.
- New features are **REST-first** under `/api/v1/<feature>`; do not add GraphQL operations until TD-005 is decided.
- Authorization only in services via `Actor` / `*Access`; add a denied-path unit test and an `authz-smoke.mjs` check.
- Migrations: next is `V43__*.sql`; append-only; RLS on + revoke `anon`/`authenticated`; must run on a fresh DB
  (`scripts/local-dev/start.sh --reset`) with Hibernate `validate`. Never run Flyway against the hosted project from a
  laptop or sandbox.
- Every list endpoint paged (`Pageable` + `Paging.bounded`) or capped in the query, never `findAll().stream().limit()`.
- Update `openapi.yaml` for every REST change; keep frontend types aligned with Java records.
- Frontend: thin router files, module-owned API/state, Tamagui primitives from `shared/ui`, no fake success, surface
  errors; new user-facing strings go through i18next (TD-012) where the screen already uses it.
- Keep `packages/core` platform-free; put cross-client logic there, not in `frontend/src/lib`.
- Deviations from ADR 0001–0007 or the above need a new ADR in `docs/architecture/decisions/` (next: 0008).
