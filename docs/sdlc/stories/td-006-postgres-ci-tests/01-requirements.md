# Requirements: TD-006 Postgres + Flyway + authz-smoke job in CI
Status: Final    Last updated: 2026-12-01    Source: backlog row TD-006, ADR-0010 (D-054), D-015, sprint-1 plan

## 1. Problem statement
All 290 backend tests run on H2 with Flyway off and `ddl-auto: none`. Migrations, RLS, PostGIS, `SKIP LOCKED`, pessimistic locks and Hibernate `validate` are never exercised, and `authz-smoke.mjs` (81 checks) is not in CI. Schema stories (TD-002, TD-021, S-002, S-005) are unsafe until a real PostgreSQL + PostGIS run gates PRs. Per D-015 this machine cannot run them, so GitHub CI is the only execution environment.

## 2. Existing behaviour to preserve
- Job `verify` in `.github/workflows/backend-ci.yml` (compile, H2 tests, package, upload artifact) is unchanged; default `./mvnw test` stays H2-only and excludes tag `postgres` (about 2m40s loop).
- Existing PR trigger and path filters for `backend/**`, `packages/api-contracts/**`, the workflow file.
- No existing test is migrated off H2; no new Maven dependency.

## 3. User stories & acceptance criteria
### US-1 Postgres-backed test base
As a backend developer, I want tests tagged `postgres` to run against a real PostGIS database, so that migrations and DB behaviour are proven.
- AC-1.1 Given `PG_TEST_URL` is unset and `REQUIRE_PG_TESTS` is not `true`, When `./mvnw verify -Ppg` runs, Then every `postgres`-tagged test is reported skipped (not passed, not failed) and the build succeeds.
- AC-1.2 Given `PG_TEST_URL` is unset and `REQUIRE_PG_TESTS=true`, When the tests run, Then they fail with a message naming `PG_TEST_URL`.
- AC-1.3 Given `PG_TEST_URL` host is anything other than `localhost`, `127.0.0.1`, `::1` or `postgres`, (e.g. `*.supabase.co`, `*.pooler.supabase.com`, `localhost.evil.com`), When the tests run, Then they fail before opening a connection, regardless of `REQUIRE_PG_TESTS`; the message shows the host only.
- AC-1.4 Given the database name is `postgres` or `manabandhu`, Then the base refuses; only `manabandhu_test` is accepted.
- AC-1.5 Given a valid local URL, Then the base applies `supabase-stub.sql`, runs Flyway `clean` + `migrate` once per JVM, then boots Spring with `ddl-auto: validate`. `cleanDisabled=false` applies only in profile `pgtest` and only after the host check.
- AC-1.6 Given `PG_TEST_USER`/`PG_TEST_PASSWORD` unset, Then defaults `postgres`/`postgres` are used; no credential is logged.
- AC-1.7 Given default `./mvnw test` (no `-Ppg`), Then no `postgres`-tagged test runs. `pnpm test:backend:pg` runs `./mvnw verify -Ppg`.

### US-2 First Postgres tests
As a reviewer, I want baseline DB tests, so that regressions in schema rules are caught.
- AC-2.1 Migrations (stub + V1..latest) apply on an empty DB with no error.
- AC-2.2 Hibernate `validate` passes against the migrated schema (application context starts).
- AC-2.3 Catalog query: every table in the application schemas has RLS enabled and `anon`/`authenticated` hold no table privileges; the test lists offending tables on failure. (Guards CLAUDE.md rule 3. If existing tables genuinely violate it, see assumption A-3.)
- AC-2.4 Notification dispatcher `SKIP LOCKED` claim: two concurrent claimers receive disjoint rows.
- AC-2.5 One PostGIS nearby query returns the expected rows in distance order.

### US-3 CI job
As the team, I want a CI job that fails PRs on migration or DB defects.
- AC-3.1 `backend-ci.yml` triggers on `pull_request`, `push` to `main` AND `claude-sdlc`, and `workflow_dispatch`.
- AC-3.2 New job `backend-postgres` runs a `services: postgres` container using a `postgis/postgis:17-3.x` image pinned by digest, with `pg_isready` health check; the job waits for healthy before tests.
- AC-3.3 The job runs `./mvnw verify -Ppg` with `REQUIRE_PG_TESTS=true` and `PG_TEST_URL` pointing at the service (host `localhost` or alias `postgres`).
- AC-3.4 Then the job starts the packaged jar with Flyway enabled and `validate` against the same service and runs `node scripts/local-dev/authz-smoke.mjs`; any failed check fails the job.
- AC-3.5 A path change under `backend/src/main/resources/db/migration/**` always triggers the job (no filter that can skip it); the existing path filters otherwise cover it.
- AC-3.6 Given a deliberately broken migration (e.g. invalid SQL), Then the job is red; given a PR with zero executed postgres tests, Then the job is red (executed count > 0 asserted via surefire report or `REQUIRE_PG_TESTS`).
- AC-3.7 Job has `timeout-minutes` (<= 25), `permissions: contents: read`, no secrets used; surefire reports are uploaded as an artifact on failure.
- AC-3.8 The existing `verify` job is unaffected and remains required alongside the new job.

## 4. Non-functional requirements
| ID | Category | Requirement |
|---|---|---|
| NFR-1 | Safety | Postgres tests can never reach a non-local DB (AC-1.3); no hosted credentials exist in the workflow. |
| NFR-2 | Performance | New job completes in <= 15 min on a standard runner; default H2 loop time not increased (excludes tag). |
| NFR-3 | Reliability | Job cannot silently skip in CI (AC-1.2, AC-3.6). |
| NFR-4 | Reproducibility | CI uses PostgreSQL 17 (matches hosted major) and a digest-pinned image; GitHub Actions versions follow the existing workflow. |
| NFR-5 | Security | Only throwaway CI credentials (`postgres`/`postgres`) appear in the workflow; nothing real is logged. |
| NFR-6 | Observability | CI log prints executed/skipped postgres test counts. |

## 5. Constraints, dependencies, assumptions
- D-015: no local PostGIS; locally only skip/fail-fast/guard paths run. CI on `claude-sdlc` is the only place AC-1.5, 2.x, 3.x execute. Permanent for this machine.
- Depends on BUG-0001 (lint green) and TD-001 (stub + migrate path). Blocks TD-002, TD-021, S-002, S-005.
- A-1 (resolves ADR-0010 TODO): image tag is `postgis/postgis:17-3.5` pinned by digest; DevOps re-pins to the hosted `postgis_full_version()` when the user confirms it. Non-blocking.
- A-2: The missing V29 is handled by the existing `*:missing` Flyway setting until TD-002. Any other fresh-DB migration defect found becomes a new BUG-#### and is not scope creep here (plan R3). If one blocks green CI, escalate to the delivery lead.
- A-3: If AC-2.3 finds existing tables violating RLS/revoke rules, the test records a documented allowlist with a linked BUG ID rather than weakening the rule silently.
- CI trigger today is `main` only; without `claude-sdlc` the job never runs (plan R2).

## 6. Open questions
None blocking (A-1..A-3 are labelled assumptions).

## 7. Decisions
| ID | Question | Decision | Date |
|---|---|---|---|
| D-054 | How to run PG tests | External PostgreSQL via `PG_TEST_URL`, `@Tag("postgres")`, `-Ppg`, CI service container (ADR-0010) | 2026-12-01 |
| D-015 | Local PostGIS | Not installed; CI only | 2026-12-01 |
| D-050 | Hosted DB | Off-limits to agents; guard is unconditional | 2026-12-01 |

## 8. Scope
In: `PostgresTestSupport` + guard, `pgtest` profile, Maven `-Ppg` and default exclusion, `pnpm test:backend:pg`, the five first tests, workflow triggers and `backend-postgres` job, README/`CLAUDE.md`/deployments skill updates, ADR-0010 copy to `docs/architecture/decisions/`.
Out: migrating existing H2 tests, Testcontainers or embedded Postgres, installing local PostGIS, fixing found migration defects (new BUGs), V29 repair (TD-002), least-privilege role (TD-021), deploy/migrate workflow changes, frontend CI.

## 9. Definition of Done and verification (D-015)
| AC | How verified | Where |
|---|---|---|
| AC-1.1, 1.2, 1.3, 1.4, 1.7 | Run `./mvnw verify -Ppg` with env unset (expect skipped), `REQUIRE_PG_TESTS=true` (expect failure), and hosted-looking `PG_TEST_URL` (expect refusal, no connect). Guard logic also unit-tested without a DB. | Local (no PostGIS needed) + CI |
| AC-3.1, 3.2, 3.7, 3.8 | Static review of YAML (and `actionlint` if available); yaml parse | Local |
| AC-1.5, 1.6, 2.1-2.5, 3.3-3.6 | Executed by the CI job; qa-engineer reads logs (`gh run view`) | **CI only** |
| AC-3.6 negative | One-off throwaway branch/`workflow_dispatch` run with a bad migration, or reviewer evidence of equivalent; record result | CI |
DoD: the CI run on the `claude-sdlc` merge commit is green, with run URL and executed postgres-test count (> 0) recorded in `05-test-report.md`; a run exists for the merge SHA; database-engineer reviewed SQL/Flyway config; code-reviewer and security-reviewer sign-off; `pnpm verify` and `pnpm review:commit` clean. If red: fix forward in sprint or revert the merge.
