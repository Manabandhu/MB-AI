# Test baseline (QA, BASELINE) - 2026-12-01
Branch: claude-sdlc. Env: Node 24.19.0 (engines >=22.18; .nvmrc 22.18 / .tool-versions 22.18.0 not matched exactly), pnpm 11.21.0 via corepack, OpenJDK 25.0.4 (present), Docker NOT installed, backend/.env absent. Local only; no shared Supabase access.

## Build / install
| Command | Result |
|---|---|
| `corepack enable && pnpm install --frozen-lockfile` | OK, 730 packages, ~53 s |
| `pnpm --filter @manabandhu/frontend typecheck` (tsc) | OK |
| `./backend/mvnw -f backend/pom.xml test` (compiles backend) | OK |

## Test suites
| Suite | Command | Passed | Failed | Skipped | Time |
|---|---|---|---|---|---|
| packages/core | `pnpm test:packages` | 17 | 0 | 0 | ~1 s |
| frontend (node --test) | `pnpm --filter @manabandhu/frontend test` | 128 | 0 | 0 | ~5 s |
| backend (JUnit, Spring Boot) | `./backend/mvnw -f backend/pom.xml test` | 290 | 0 | 0 | 2m40s |

Backend DB safety: no Testcontainers (no Docker). Context test `ManaBandhuBackendApplicationTests` overrides datasource to in-memory H2 (PostgreSQL mode), Flyway disabled; other tests are Mockito / MockMvc. I found no connection to the hosted Supabase DB in the output (no jdbc:postgresql). Ran with no .env, so default `DATABASE_URL` (localhost:5432) was never needed. Note: the default `SUPABASE_PROJECT_URL` in application.yml points at the shared project; tests did not call it. Real Flyway/Postgres migrations are therefore NOT exercised by any suite runnable here.

## Lint / verify
| Step | Result |
|---|---|
| `pnpm lint` (biome + tsc + core platform-free) | FAIL - BUG-0001 (format in scripts/local-dev/authz-smoke.mjs); tsc and verify:core pass individually |
| `pnpm verify` | FAIL at lint step (BUG-0001) |
| verify:contracts / skills (26) / routes (167 calls vs 255 routes) / screens (126 routes) / boundaries (1031 imports) / secrets (1151 files) | each PASS when run individually |
| verify:design | FAIL in this checkout - BUG-0002 (path with space; low, environmental trigger) |

## Coverage
None configured (no jacoco, no c8/coverage script). Not measured.

## Flaky tests
None observed. Failures were deterministic (lint), so no re-run needed; test suites were run once, all green.

## Gaps by area
- No frontend component/UI or screen tests: the 128 frontend tests cover pure helpers only (utils, formatters, paging); 126 routes / 102 screens have no render or e2e tests. No Playwright/Detox/Maestro.
- No tests for `packages/design-system` or `packages/api-contracts` (only core has tests).
- No backend integration tests against real Postgres/Flyway migrations (no Docker/Testcontainers; H2 in test); RLS/SQL-specific behavior untested.
- Backend modules with no matching test file seen in listing: not exhaustively mapped; test dirs include rides, chat, expenses, rooms, jobs, events, safety, etc. Controller/web-level tests exist for only a few (identity, error shape, paged shape, GraphQL for community/rooms).
- `scripts/local-dev/authz-smoke.mjs` is an HTTP authz smoke script needing a running backend + DB; not run (would need DB).
- No API contract/performance/security tests in a runner; CI-only quality workflows not run locally.

## Environment blockers
- Docker missing (no Testcontainers, no local Supabase/Postgres).
- authz-smoke and `pnpm dev:backend` need DB/.env pointing at a shared Supabase; not run.
- Node 24 present vs pinned 22.18 (all green anyway).
- Node warnings MODULE_TYPELESS_PACKAGE_JSON in frontend tests (frontend/package.json lacks "type": "module"; perf/noise only).

## Existing defects
BUG-0001 (medium), BUG-0002 (low).

## Recommendations
1. Fix BUG-0001 so `pnpm verify` is green (format-only).
2. Add coverage reporting (jacoco; node --experimental-test-coverage) and a threshold.
3. Add component/e2e smoke tests for critical flows (auth, rooms, rides, expenses) on web.
4. Add Postgres-backed backend integration tests (Testcontainers in CI or local Postgres) covering Flyway migrations.
5. Fix BUG-0002 and add "type": "module" to frontend/package.json; align Node pin (.nvmrc 22.18) with CI.
