# ADR 0010: Postgres-backed backend tests via an external PostgreSQL (CI service container, local PostGIS), not Testcontainers or embedded Postgres

Status: accepted (2026-12-01, solution-architect, decision D-054). Promote to `docs/architecture/decisions/0010-*.md`
with the first implementing commit.

## Context
- All 290 backend tests run on H2 (PostgreSQL mode) with Flyway off and `ddl-auto: none`; migrations, RLS, PostGIS,
  `SKIP LOCKED`, pessimistic locks and Hibernate `validate` are never exercised (TD-006). `authz-smoke.mjs` (81 checks)
  is not in CI.
- Migrations require PostGIS (V20, moved to `extensions` in V38) and Supabase stand-ins (`scripts/local-dev/supabase-stub.sql`).
- This machine has no Docker. GitHub-hosted Ubuntu runners do have Docker and support `services:` containers.

## Options
| Option | Local (no Docker) | CI | PostGIS | Verdict |
|---|---|---|---|---|
| Testcontainers | no | yes | yes (`postgis/postgis`) | Fails locally; two code paths |
| Embedded Postgres (zonky `embedded-postgres`) | yes | yes | **no** in stock binaries (README documents no extension support; custom binaries needed) | V20 fails; custom binary upkeep |
| **External PostgreSQL via `PG_TEST_URL`** (CI `services:` container; local Postgres.app / Homebrew + PostGIS) | yes, once PostGIS installed | yes | yes | Chosen |

## Decision
1. **One switch, `PG_TEST_URL`** (+ `PG_TEST_USER`/`PG_TEST_PASSWORD`, default `postgres`/`postgres`). Postgres tests
   are JUnit 5 classes tagged `@Tag("postgres")` extending a `PostgresTestSupport` base that:
   - refuses any host other than `localhost`/`127.0.0.1`/`::1`/`postgres` (the CI service alias) — hard guard for ADR 0009;
   - uses a dedicated database `manabandhu_test` (never `postgres`, never `manabandhu` used by the dev stack);
   - applies `supabase-stub.sql`, then Flyway `clean` + `migrate` once per JVM (`cleanDisabled=false` only in the
     `pgtest` profile, guarded by the host check), then boots Spring with `ddl-auto: validate`;
   - is skipped when `PG_TEST_URL` is unset **unless** `REQUIRE_PG_TESTS=true`, in which case it fails. CI sets it, so
     the suite cannot silently skip in CI.
   H2 stays for fast unit/slice tests; no existing test is migrated in this ADR.
2. **Maven:** default `./mvnw test` excludes the `postgres` tag (keeps today's 2m40s loop); `./mvnw verify -Ppg`
   includes it. Root script `pnpm test:backend:pg`. No new Maven dependency.
3. **CI (`backend-ci.yml`, new job `backend-postgres`):** `services: postgres: image: postgis/postgis:17-3.5` pinned by
   digest (Docker Hub tags `17-3.5`…`17-3.7` exist; pick the one matching hosted `postgis_full_version()` once the
   user confirms it, TODO), health-checked with `pg_isready`. Steps: `./mvnw verify -Ppg` with `REQUIRE_PG_TESTS=true`;
   then start the jar with Flyway on and `validate` against the same service and run `node scripts/local-dev/authz-smoke.mjs`.
   Remove the path filter for this job on `db/migration/**` changes so migrations always trigger it.
4. **Local:** `scripts/local-dev/start.sh` and the Postgres tests share the same local server (ADR 0009). README and
   `CLAUDE.md` "Before you hand off" step 2 change from "when PostgreSQL is available" to "always".
5. **First tests to add (TD-006 story):** migrations apply on an empty DB; Hibernate `validate` passes; RLS enabled +
   `anon`/`authenticated` revoked on every table (catalog query, guards CLAUDE.md rule 3); notification dispatcher
   `SKIP LOCKED` claim; one PostGIS nearby query.

## Consequences
- Same tests run locally and in CI with no Docker requirement on laptops; CI runs on Postgres 17 like hosted.
- Developers without local PostGIS skip the Postgres tests locally but CI still enforces them.
- If Docker later becomes available locally, Testcontainers can be added behind the same base class without changing tests.
