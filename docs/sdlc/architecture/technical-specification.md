# Technical specification — ManaBandhu (MB-AI)

| Field | Value |
|---|---|
| Version | **1.0** |
| Date | 2026-12-02 |
| Owner | solution-architect (developers update it with their changes; the architect reviews it) |
| Baseline | branch `claude-sdlc` plus `feature/bug-0001-0002-verify-green` (HEAD `5cf6819`) |
| Status | Describes the system **as built**. Decided changes that are not built yet are marked *(planned, ADR-xxxx)* |

This document is the single current-state reference. It links to the detailed sources and does not repeat them:
- Architecture assessment: `docs/sdlc/onboarding/architecture-assessment.md` (system map, request flow, code health)
- Platform principles: `docs/architecture/platform.md`; repo ADRs 0001–0007: `docs/architecture/decisions/`
- Team ADRs 0008–0012 (accepted, copied to `docs/architecture/decisions/` in the commit that implements each one): `docs/sdlc/architecture/adr/`
- Decisions log: `docs/sdlc/decisions.md`; tech-debt register: `docs/sdlc/architecture/tech-debt.md`
- DevOps and security baselines: `docs/sdlc/onboarding/devops-baseline.md`, `docs/sdlc/onboarding/security-baseline.md`
- Rules for code changes: `CLAUDE.md`, `AGENTS.md`, `REVIEW.md`, `.codex/skills/**/SKILL.md`

---

## 1. Stack (exact versions)

Versions come from the manifests and `pnpm-lock.yaml`. A version marked "BOM" is managed by the Spring Boot 4.1.0
parent, and its resolved version was not checked because there is no JVM in the architect's shell (`TODO: confirm`
with `./backend/mvnw dependency:list`).

### Tooling and runtimes
| Item | Version | Source |
|---|---|---|
| Node.js | 22.18 (`.nvmrc`); engines `>=22.18.0` | `.nvmrc`, `package.json` |
| pnpm | 11.21.0 (corepack) | `package.json` `packageManager` |
| Biome | 2.6.4 | root `package.json` |
| sharp (brand icons) | 0.35.5 | root `package.json` |
| Java | 25 (Temurin in CI via `actions/setup-java@v5`) | `backend/pom.xml`, `backend-ci.yml` |
| Maven | wrapper `backend/mvnw` | `backend/.mvn/wrapper` |
| Flyway CLI (migrate workflow) | Docker image `flyway/flyway:11` (floating tag; TD-023) | `.github/workflows/migrate.yml` |

### Client (`frontend/`, package `@manabandhu/frontend` 1.0.0)
| Library | Version |
|---|---|
| Expo SDK | 57.0.27 (`expo ~57.0.27`); expo-* modules ~57.0.x |
| Expo Router | 57.0.25 |
| React / React DOM | 19.2.3 |
| React Native | 0.86.3 |
| React Native Web | 0.21.2 (`~0.21.0`) |
| TypeScript | 6.0.3 (`~6.0.3`) |
| Tamagui (+ animations-css, animations-reanimated) | 2.7.7 |
| TanStack Query (+ persist-client, async-storage-persister) | 5.105.0 |
| Zod | 4.4.3 (`^4.4.3`; zod 3.25.76 is present only as a transitive dependency) |
| Zustand | 5.0.16 |
| React Hook Form / @hookform/resolvers | 7.91.0 / 5.7.1 |
| i18next / react-i18next | 26.5.11 / 17.1.9 |
| @supabase/supabase-js | 2.118.0 |
| react-native-maps | 1.27.2 |
| react-native-reanimated / worklets | 4.5.1 / 0.10.1 |
| react-native-gesture-handler / screens / safe-area-context / svg | ~2.32.0 / ~4.26.0 / ~5.7.0 / 15.15.4 |
| lucide-react-native | 1.64.0 |
| @react-native-async-storage/async-storage | 2.2.0 |
| Tests | `node --test` (built into Node) |

### Shared packages
| Package | Version | Notes |
|---|---|---|
| `@manabandhu/core` | 0.1.0 | Platform-free TS (ADR 0007, `pnpm verify:core`) |
| `@manabandhu/design-system` | 0.1.0 | Tokens, breakpoints, JSON export (ADR 0005) |
| `packages/api-contracts` | not a pnpm package | OpenAPI 3.1.0, GraphQL SDL, AsyncAPI 3.0.0 |

### Backend (`backend/`, `com.manabandhu:backend` 0.0.1-SNAPSHOT)
| Item | Version |
|---|---|
| Spring Boot parent | 4.1.0 |
| Starters | actuator, data-jpa, flyway, graphql, security, security-oauth2-resource-server, validation, webmvc (all BOM) |
| Flyway PostgreSQL support | `flyway-database-postgresql` (BOM) |
| PostgreSQL JDBC | `org.postgresql:postgresql` (BOM, runtime) |
| Test | H2 (BOM, test scope), data-jpa-test, security-test, webmvc-test starters |
| Not used | Lombok, Testcontainers, Bucket4j, ArchUnit, OpenTelemetry (none in `pom.xml`) |

### Data and identity
| Item | Version |
|---|---|
| Supabase Postgres (hosted) | 17 |
| PostGIS | 3.x (V20, moved to the `extensions` schema in V38) |
| Supabase Auth | hosted; JWT ES256/RS256 via JWKS |
| CI Postgres *(planned, ADR-0010)* | `postgis/postgis:17-3.x`, pinned by digest |

---

## 2. Components and APIs

Modular monolith (`platform.md`). The component map and request flow are in the assessment, "System map".

| Component | Path | Responsibility | Interfaces |
|---|---|---|---|
| Expo client | `frontend/` | Native + web UI; 19 feature modules in `src/modules/<feature>`; thin routes in `src/app` | Calls REST through `lib/api.ts` → `@manabandhu/core`; Supabase Auth; Realtime (chat); direct onboarding tables (TD-011) |
| Core | `packages/core` | HTTP client (Bearer, problem+json → `ApiError`/`AuthError`), formatters, `ModuleMeta` | TS exports |
| Design system | `packages/design-system` | Tokens, breakpoints | TS exports, `tokens:json` |
| API | `backend/` `com.manabandhu.backend.<feature>` | Features: admin, ai, auth, chat, community, events, expenses, foundation, immigration, jobs, marketplace, media, notifications, onboarding, referrals, rides, rooms, safety, utilities; shared `common`, `config`, `health` | REST `/api/v1/**`, GraphQL `/graphql`, Actuator `/actuator/**` |
| In-process jobs | `notifications/NotificationDispatcherService`, `rides/RideChatPurgeScheduler` | Expo push dispatch from the outbox (`FOR UPDATE SKIP LOCKED`); ride chat purge every 10 minutes | `@Scheduled` |
| Control plane | `backend/.../admin`, `frontend/src/app/admin` | SUPER_ADMIN dispatches allow-listed GitHub Actions workflows (ADR 0002) | GitHub REST API |
| Governance tooling | `scripts/`, `.codex/skills` | `verify:*` checks, authz smoke suite (`scripts/local-dev/authz-smoke.mjs`), offline stack (`scripts/local-dev/start.sh`) | CLI |

### API contracts
| Surface | Contract (source of truth) | Notes |
|---|---|---|
| REST `/api/v1` | `packages/api-contracts/rest/openapi.yaml` (OpenAPI 3.1.0, info 1.0.0, 165 paths) | Hand-maintained. The code has about 250 Spring mappings, so it is incomplete (TD-004). Frontend↔backend route parity is checked by `pnpm verify:routes` |
| GraphQL `/graphql` | `packages/api-contracts/graphql/schema.graphqls` = `backend/src/main/resources/graphql/` (byte-identical, `verify:contracts`) | community, rooms, rides, events only. No client. Frozen, then retired (ADR-0008); limits *(planned)*: depth 8, complexity 200, `GRAPHQL_ENABLED` flag |
| Events | `packages/api-contracts/events/asyncapi.yaml` (AsyncAPI 3.0.0, `notification.requested.v1`) | Aspirational: there is no broker; notifications use a DB outbox |
| Health | `GET /api/v1/health` (public), Actuator `health` (liveness/readiness), `info` | `metrics` is admin-only |

API conventions (binding): versioned under `/api/v1/<feature>`, REST-first; errors are RFC 9457 problem+json
(`ApiExceptionHandler`, `GraphqlExceptionResolver`) and 5xx responses never leak internals; paging uses
`PagedModel` (`content` + `page`) with a maximum page size of 500 and `common/Paging` caps; every REST change updates `openapi.yaml`.
Rate limits *(planned, ADR-0011)*: 429 problem+json with `Retry-After`.

---

## 3. Data model overview

- **Store:** one PostgreSQL 17 database (Supabase), schema `public` for app tables. Supabase-owned `auth` and `storage`
  schemas, and `extensions` (PostGIS).
- **Migrations:** Flyway, `backend/src/main/resources/db/migration`. There are 41 files, V1–V42; V29 exists only in the hosted DB
  (TD-002, D-053). Next is **V43**. Rules: append-only and forward-only; every new table has RLS on and revokes
  `anon`/`authenticated`; it must migrate a fresh DB and pass Hibernate `validate`; use expand/contract for rollback-safe changes.
  `ignore-migration-patterns: "*:missing"` is still present (it will be removed by D-053).
- **Tables by feature** (one migration group per feature; see the `V*__create_<feature>.sql` names): profiles/foundation,
  onboarding (V23, V33, V34), rooms, rides (PostGIS geography, V20), chat (conversations, participants, messages;
  Realtime policy V31), notifications (outbox + devices + preferences), expenses, community, events, jobs, referrals,
  marketplace, immigration, utilities, safety/reports, ai (conversations/messages/citations), `admin_audit_log`.
- **Access:** all app access goes through Spring (JPA with `ddl-auto: validate`, `open-in-view: false`, plus some `JdbcTemplate`).
  State machines take `PESSIMISTIC_WRITE` locks. The client accesses tables directly only for onboarding (owner RLS, TD-011),
  and chat Realtime has a participant-only policy.
- **DB roles:** today the API connects as the owner role (`manabandhu_app`, SEC-007). *(Planned, ADR-0012)*: the owner role
  runs migrations only, and the API runs as a DML-only runtime role (`manabandhu_api_rt` + LOGIN user) (TD-021).
- **Hikari pool:** `DATABASE_POOL_SIZE`, default 10.

---

## 4. Integrations

| Integration | Direction | Where | Auth (secret name) | Notes |
|---|---|---|---|---|
| Supabase Auth | client → Supabase; API ← JWKS | `frontend/src/lib/authStore.ts`, `SecurityConfig` | publishable key (client); JWKS (API) | Roles come from `app_metadata.roles` |
| Supabase Admin / Storage | API → Supabase | `SupabaseAdminClient`, `MediaService` | `SUPABASE_SERVICE_ROLE_KEY` | The offline stack does not emulate it (ADR-0009) |
| Supabase Realtime | client ↔ Supabase | `chat/hooks/useRealtimeChat.ts` | user JWT | The offline stack does not emulate it |
| Google Maps web services | API → Google | `RideMapsController` (per-user throttle) | `GOOGLE_MAPS_SERVER_KEY` | Client map keys are separate (`EXPO_PUBLIC_GOOGLE_MAPS_API_KEY`, `GOOGLE_MAPS_ANDROID_API_KEY`) |
| Apple Maps (web) | client → Apple | map provider store | `EXPO_PUBLIC_APPLE_MAPS_TOKEN` | Optional provider |
| Expo Push | API → Expo | `NotificationDispatcherService` | `EXPO_ACCESS_TOKEN` | `PUSH_NOTIFICATIONS_ENABLED` defaults to false |
| GitHub Actions dispatch | API → GitHub | `admin/AutomationService` | `AUTOMATION_GITHUB_TOKEN` | Allow-listed workflows only (ADR 0002) |
| EAS Build/Submit | CI → Expo | `release-mobile.yml` | `EXPO_TOKEN` | Profiles: development/staging/production |
| AI model provider | — | `backend/.../ai` | — | None integrated; the assistant stays hidden (D-017) |

---

## 5. Configuration (names only; values never go in docs)

Backend (`backend/src/main/resources/application.yml`, placeholders in `backend/.env.example`; `backend/.env` is gitignored):

| Group | Variables |
|---|---|
| Database | `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `DATABASE_POOL_SIZE` |
| Flyway | `SPRING_FLYWAY_ENABLED`, `FLYWAY_BASELINE_ON_MIGRATE`, `FLYWAY_BASELINE_VERSION` |
| Auth | `SUPABASE_JWKS_URI`, `SUPABASE_JWT_ISSUER`, `SUPABASE_JWT_AUDIENCE`, `SUPABASE_PROJECT_URL` (defaults point at the hosted project: TD-003) |
| Secrets for integrations | `SUPABASE_SERVICE_ROLE_KEY`, `GOOGLE_MAPS_SERVER_KEY`, `EXPO_ACCESS_TOKEN`, `AUTOMATION_GITHUB_TOKEN`, `AUTOMATION_GITHUB_REPOSITORY` |
| HTTP / CORS | `PORT` (default 8080), `CORS_ALLOWED_ORIGINS`, `CORS_ALLOWED_ORIGIN_PATTERNS` (permissive default: TD-010) |
| Feature flags | `GRAPHIQL_ENABLED` (false), `PUSH_NOTIFICATIONS_ENABLED` (false), `NOTIFICATIONS_DISPATCH_INTERVAL_MS`, `ADMIN_PUBLIC_ACCESS_ENABLED` (false; ignored unless the issuer is local) |
| Planned | `GRAPHQL_ENABLED` (ADR-0008), `app.rate-limit.enabled` (ADR-0011), `MB_ALLOW_HOSTED_DB` (ADR-0009), `PG_TEST_URL` / `REQUIRE_PG_TESTS` (ADR-0010) |

Client (`frontend/.env.example`; `EXPO_PUBLIC_*` validated with Zod in `src/lib`): `EXPO_PUBLIC_API_URL`,
`EXPO_PUBLIC_SUPABASE_URL`, `EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY`, `EXPO_PUBLIC_WEB_URL`,
`EXPO_PUBLIC_GOOGLE_MAPS_API_KEY`, `EXPO_PUBLIC_APPLE_MAPS_TOKEN`; build-time `APP_LINK_DOMAIN`, `EAS_PROJECT_ID`,
`GOOGLE_MAPS_ANDROID_API_KEY`.

GitHub Actions: secrets `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `EXPO_TOKEN`,
`BACKEND_DEPLOY_COMMAND`, `WEB_DEPLOY_COMMAND`, `ROLLBACK_COMMAND`; vars `EXPO_PUBLIC_API_URL`,
`EXPO_PUBLIC_SUPABASE_URL`, `EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY`, `EXPO_PUBLIC_GOOGLE_MAPS_API_KEY`.

---

## 6. Infrastructure and environments

- **No IaC, Dockerfile or compose file** in the repo. The backend/web hosting provider is unknown: deploy and rollback run opaque
  `*_COMMAND` secrets (TD-019, `devops-baseline.md`).
- **Environments:** see the table in `docs/sdlc/PROJECT.md` "Environments". Team `deploy_targets: local`; there are no remote deploys.
- **Local (default, ADR-0009):** offline stack `scripts/local-dev/start.sh` (local PostgreSQL ≥ 17 + PostGIS,
  `supabase-stub.sql`, local JWKS/auth stand-in `auth.mjs`). Not installed on this machine (D-015). Postgres-backed
  checks therefore run in GitHub CI only. The hosted DB is off-limits to agents.
- **Hosted DB:** one shared Supabase project (TD-001). A staging project is coming from the user (D-016). Hosted halves of
  TD-002/TD-021 are USER-ONLY (U-05).
- **CI/CD (`.github/workflows/`):** backend-ci, frontend-ci, contracts-ci, quality, security-analysis (CodeQL v4),
  dependency-review, workflow-validation, deploy-backend, deploy-web, migrate (Flyway Docker), release-mobile (EAS),
  rollback. Actions are pinned by major tag, not SHA (TD-023).

---

## 7. Security controls

| Control | Implementation | Status / ref |
|---|---|---|
| Authentication | Spring OAuth2 resource server; Supabase JWT (JWKS, issuer, audience `authenticated`, timestamps); fails closed if JWKS is blank | Built; hosted defaults TD-003 |
| URL-level authz | `SecurityConfig`: explicit public GET list; `/api/v1/admin/**` and `/actuator/**` (except health/info) need ADMIN/SUPER_ADMIN; everything else authenticated | Built |
| Object-level authz | Services only, via `Actor` / `*Access` (`requireOwner`, `requireParticipant`, `requireAdmin`); trusted claims only from `app_metadata` | Built; binding rule (`CLAUDE.md`, `REVIEW.md`) |
| Notification creation | `POST /api/v1/notifications` calls `actor.requireAdmin()` and creates only for the caller | Built; regression test + smoke still needed (TD-022) |
| Audit | Privileged actions → `admin_audit_log` (`AdminAuditService`) | Built |
| DB least privilege | Runtime DML-only role; single migration path | Planned ADR-0012 / TD-021 |
| RLS | RLS on with `anon`/`authenticated` revoked on every table; client exceptions: onboarding (owner), chat Realtime (participant) | Built (V31, V39) |
| Rate limiting | Maps proxy throttle only; shared filter planned | ADR-0011 / TD-009 |
| GraphQL abuse | Depth/complexity limits, freeze | ADR-0008 / TD-005 |
| CORS | Explicit origins; permissive LAN patterns by default | TD-010 |
| Secrets | Env vars only; `pnpm verify:secrets`; GitHub Environment secrets; historic leak rotation tracked by the 2026-10-09 security review | Built |
| Supply chain | dependency-review, CodeQL; Actions/Flyway image not SHA-pinned | TD-023 |
| Hosted-DB isolation | Agents never connect; local-host guards | ADR-0009 / TD-001 |
| Threat model and findings | `docs/sdlc/onboarding/security-baseline.md` (SEC-001…), `docs/reviews/2026-10-09-end-to-end-security-review.md` | — |

---

## 8. Non-functional targets

Most of these targets are **proposed** by the architect because no production SLOs have been agreed yet. They are `TODO: confirm` with the PO and user once hosting is chosen (TD-019).

| Area | Target | Measured by |
|---|---|---|
| Availability (beta) | 99.5 % monthly for `/api/v1` (proposed) | Health checks once hosting exists |
| Latency | p95 < 300 ms for authenticated reads, < 500 ms for writes, at beta load (proposed) | Micrometer (TD-007) |
| Page size | ≤ 500 per request; lists bounded in the query (REVIEW.md rule 15, TD-015) | Code review |
| Rate limits | Per-minute: write 60, upload 20, chat 120, graphql 60, auth read 600, public read 120 | ADR-0011 |
| DB connections | Pool 10 per instance; a single instance assumed (`@Scheduled` jobs, TD-020) | config |
| Observability | Every request carries correlation/trace IDs (`platform.md`); not built yet | TD-007 |
| Security | No High/Critical open findings before the public beta; authz denied-path test per endpoint | security-baseline |
| Client | Phone, tablet, foldable, web (ADR 0001, 0007); i18n en shipped, hi/te selectable (D-012) | verify:screens, i18n ratchet (D-055) |
| Quality gates | `pnpm verify` green (BUG-0001/0002 in progress), backend tests, Postgres CI (ADR-0010) | CI |
| Recovery | DB forward-only; rollback = redeploy the previous app version and keep schema changes expand/contract | `devops-baseline.md`, TD-019 |

---

## 9. Change log

| Version | Date | Author | Change |
|---|---|---|---|
| 1.0 | 2026-12-02 | solution-architect | First version: stack with exact versions, components/APIs, data model, integrations, configuration names, infrastructure, security controls, NFR targets. Reflects ADR 0001–0012 and D-001…D-058, D-015…D-018 |
