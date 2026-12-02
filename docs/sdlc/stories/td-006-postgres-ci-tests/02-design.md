# Design: TD-006 Postgres + Flyway + authz-smoke job in CI
Status: Approved (G2, solution-architect, autonomy full, 2026-12-02)    Last updated: 2026-12-02
Inputs: `01-requirements.md` (Final), ADR-0010 (D-054), ADR-0009 (D-050), D-015, `../td-001-local-db-default/02-design.md`.

## 1. Summary
Postgres-backed tests are JUnit 5 classes tagged `postgres` that extend `PostgresTestSupport`. A JUnit
`ExecutionCondition` decides skip / fail / run from `PG_TEST_URL` and `REQUIRE_PG_TESTS`. It enforces the
local-host-only and `manabandhu_test`-only guards before any connection is opened.

Once per JVM, a guarded preparation step:
1. resets the test database (Flyway `clean` with `cleanDisabled=false` in test code only, after the guard, plus an
   explicit PostGIS/schema drop),
2. applies `supabase-stub.sql`,
3. lets Spring Boot's own Flyway (the same `application.yml` settings production uses) migrate,
4. boots Spring with `ddl-auto: validate` under profile `pgtest`.

Maven excludes the tag by default. `-Ppg` runs only the tagged tests. A new `backend-postgres` job in
`backend-ci.yml` does the following:
1. starts a digest-pinned `postgis/postgis:17-3.5` service,
2. runs `./mvnw verify -Ppg` with `REQUIRE_PG_TESTS=true`,
3. asserts that the number of executed postgres tests is greater than 0,
4. runs the TD-001 `start.sh` (full path, profile `local`) against the same service,
5. runs `authz-smoke.mjs`.

## 2. Current state
| Path | Today |
|---|---|
| `backend/pom.xml` | Boot parent 4.1.0. Has H2 (test), Flyway + `flyway-database-postgresql`, and the PG driver (runtime). No surefire config, no profiles. `spring-boot-maven-plugin` builds `target/backend-0.0.1-SNAPSHOT.jar`. |
| Tests | 290 tests. H2 settings are inline per class (e.g. `ManaBandhuBackendApplicationTests`: H2 URL, `ddl-auto=none`, Flyway off). No `src/test/resources`. |
| `application.yml` | `ddl-auto: validate`; Flyway `baseline-on-migrate`, `baseline-version 0`, `ignore-migration-patterns "*:missing"` (V29 gap, TD-002). |
| Migrations | V1–V42 (V29 missing). V20 installs PostGIS in `public` with unqualified `geography` columns. V38 moves PostGIS to schema `extensions` (drop/recreate). |
| PostGIS in app code | **None.** `room_listings.location` and `ride_offers.origin_location`/`destination_location` exist, but no Java code queries them. V38's comment says so too. The only "nearby" endpoint (`/api/v1/utilities/nearby`) filters by category, not distance. |
| `SKIP LOCKED` | `NotificationRepository.claimUndispatched(limit, maxAttempts)`: native `FOR UPDATE SKIP LOCKED`. |
| `scripts/local-dev/supabase-stub.sql` | Creates pgcrypto, roles `anon`/`authenticated`/`service_role` (NOLOGIN), `auth.users`, `auth.uid()`, and the `supabase_realtime` publication. It does **not** emulate Supabase's default privileges (on hosted, new `public` tables are granted to `anon`/`authenticated` by default). |
| `.github/workflows/backend-ci.yml` | Job `verify` only. Triggers: PR paths (`backend/**`, `packages/api-contracts/**`, the workflow), push to `main` only. |
| Machine | No Docker, no PostGIS (D-015). CI is the only execution environment for DB-backed assertions. |

## 3. Options
The test mechanism is decided by ADR-0010 (external PostgreSQL via `PG_TEST_URL`; not Testcontainers, not zonky).
The options below cover only the open design points.

**3a. Where the DB reset and migration happen**
| Option | Pros | Cons |
|---|---|---|
| **A. Prep before context: guard → reset → stub; then Spring Boot Flyway migrates with the real `application.yml` settings** | Migrates with exactly the production Flyway config (`baseline`, `*:missing`), so TD-002 removes the pattern in one place. A cached Spring context = once per JVM. | Reset order is clean → stub → migrate (AC-1.5 lists stub first; the intent is the same). |
| B. Programmatic Flyway clean+migrate in test code | Full control | Duplicates the Flyway config. It drifts from production when TD-002 changes the yml. |

**3b. Running `authz-smoke.mjs` in CI**
| Option | Pros | Cons |
|---|---|---|
| **A. Reuse `scripts/local-dev/start.sh` (full path) against the service** | One code path for laptops and CI. It proves TD-001's default stack end-to-end (AC-1.1/1.3 of TD-001 are CI-only). Seeds users and the JWKS stand-in. | Needs `psql` on the runner (Ubuntu runners ship a PostgreSQL client) |
| B. Bespoke workflow steps (psql + java -jar) | No script coupling | Duplicates `start.sh`. The CI-tested path differs from the documented one. |

**3c. Which tests `-Ppg` runs**
| Option | Pros | Cons |
|---|---|---|
| **A. `-Ppg` runs only `postgres`-tagged tests** | Job well under 15 min. H2 suite already covered by `verify` job | `pnpm test:backend:pg` locally runs only PG tests (fine; they're the point) |
| B. `-Ppg` runs everything | One command for all | +~3 min duplicated in CI |

## 4. Recommendation
3a-A, 3b-A, 3c-A. These are the boring options: one Flyway configuration and one local-stack script, and the job
stays fast. None of them deviates from ADR-0010, so no new ADR is needed.

## 5. Design detail

### 5.1 Components
```mermaid
flowchart TB
  subgraph JVM["./mvnw verify -Ppg (surefire, groups=postgres)"]
    C{{"PgTestCondition<br/>(ExecutionCondition)"}} -->|unset & !REQUIRE| S["skipped"]
    C -->|unset & REQUIRE / bad host / bad db| F["fail, host only"]
    C -->|ok| P["PgTestDatabase.prepareOnce()<br/>reset → supabase-stub.sql"]
    P --> B["Spring context (profile pgtest)<br/>Flyway migrate (application.yml) → Hibernate validate"]
    B --> T["MigrationsApplyPgTest · RlsAndGrantsPgTest ·<br/>NotificationClaimSkipLockedPgTest · PostgisNearbyPgTest"]
  end
  subgraph CI["backend-postgres job"]
    SVC[("postgis/postgis:17-3.5@sha256:…<br/>db manabandhu_test")] --- JVM
    JVM --> CNT["assert executed postgres tests > 0"]
    CNT --> ST["scripts/local-dev/start.sh (profile local, Flyway on, validate)<br/>db manabandhu"] --> SM["node authz-smoke.mjs"]
  end
```

### 5.2 Test support (package `com.manabandhu.backend.testsupport`, `backend/src/test/java/...`)
- **`PgTestGuard`** (pure, unit-tested without a DB):
  - Parses `PG_TEST_URL` (`jdbc:postgresql://host[:port]/db[?…]`). Single host only; multi-host or unparseable input
    means refuse.
  - Allowed hosts are exactly `localhost`, `127.0.0.1`, `::1` / `[::1]` and `postgres`. Anything else throws
    `IllegalStateException("PG_TEST_URL host '<host>' is not local; Postgres tests only run against localhost or the
    CI service")`, **regardless of `REQUIRE_PG_TESTS`** (AC-1.3).
  - The database name must equal `manabandhu_test`. `postgres`, `manabandhu` or anything else is refused (AC-1.4).
  - Messages contain the host and DB name only. The URL query, user and password are never included (AC-1.6, NFR-5).
  - The host list deliberately differs from TD-001's (`postgres` is added for the CI alias). Each list carries a
    comment pointing at the other.
- **`PgTestCondition implements ExecutionCondition`**. It is evaluated before any instance, context or connection
  exists:
  - URL unset and `REQUIRE_PG_TESTS` ≠ `true`: `disabled("PG_TEST_URL not set")`, so tests are reported as
    **skipped** (AC-1.1).
  - URL unset and `REQUIRE_PG_TESTS=true`: throw, naming `PG_TEST_URL` (AC-1.2). This makes the container fail.
  - URL set: run `PgTestGuard`. A violation throws (AC-1.3/1.4).
- **`PgTestDatabase.prepareOnce()`**: a static, synchronized, once-per-JVM flag. Called from the base class's
  `@DynamicPropertySource`, which runs during context creation and before the DataSource and Flyway beans.
  1. Re-run `PgTestGuard` (defence in depth).
  2. Reset over a plain JDBC connection: `DROP EXTENSION IF EXISTS postgis CASCADE; DROP SCHEMA IF EXISTS auth,
     extensions CASCADE;`, then `Flyway.configure().dataSource(url,user,pw).schemas("public").cleanDisabled(false)
     .load().clean()`.
     - Why the explicit drops: Flyway's clean covers `public` only. A leftover `extensions.postgis` would make V20's
       unqualified `geography` fail on a second local run. The database-engineer confirms the final reset statements
       on PG17 in CI.
     - `cleanDisabled(false)` exists only in this test class, only after the guard, and only when profile `pgtest` is
       active. No yml in `src/main` changes.
  3. Apply `../scripts/local-dev/supabase-stub.sql`, resolved from the Maven basedir. Run it statement by statement
     with Spring's `ScriptUtils` (handles `$$` blocks via `ScriptUtils.EOF_STATEMENT_SEPARATOR` / dollar-quote
     support). Do not shell out to psql.
  4. Register properties:
     - `spring.datasource.url/username/password` (`PG_TEST_USER`/`PG_TEST_PASSWORD`, default `postgres`/`postgres`)
     - `spring.flyway.enabled=true`
     - `spring.jpa.hibernate.ddl-auto=validate`
     - `app.notifications.dispatch-interval-ms=3600000`, so the scheduled dispatcher doesn't race the SKIP LOCKED test
- **`PostgresTestSupport`** (abstract):
  - Annotations: `@Tag("postgres")`, `@ExtendWith(PgTestCondition.class)`, `@SpringBootTest`,
    `@ActiveProfiles("pgtest")`.
  - All subclasses share one configuration, so Spring's context cache gives one context and one migration per JVM.
  - Offers helpers: `JdbcTemplate`, `TransactionTemplate`.
- **`backend/src/test/resources/application-pgtest.yml`** (new; first file in `src/test/resources`). It holds only
  non-secret test overrides (logging of the Flyway summary, push disabled) and **no credentials**. Note: H2 tests set
  their properties inline, so this file does not affect them.

### 5.3 First tests (`backend/src/test/java/com/manabandhu/backend/pg/`)
| Class | Asserts | AC |
|---|---|---|
| `MigrationsApplyPgTest` | Context starts. `flyway_schema_history` has all repo versions (V1..latest minus V29) with `success = true`. Prints the count. | AC-2.1, 2.2 |
| `RlsAndGrantsPgTest` | Catalog query over `pg_class` (relkind `r`,`p`) in the application schema `public`, excluding `flyway_schema_history`. Each table must have `relrowsecurity = true` and **no** `SELECT/INSERT/UPDATE/DELETE/TRUNCATE` held by `anon`/`authenticated` (`has_table_privilege`). On failure it lists every offender. A documented allowlist constant holds `{table, BUG-id}` entries (A-3); an empty allowlist is the goal. | AC-2.3 |
| `NotificationClaimSkipLockedPgTest` | Insert N=6 due notifications (and an `auth.users` row if an FK requires it). Thread 1 opens a tx and calls `claimUndispatched(3, max)`, then holds the tx open on a latch. Thread 2 calls `claimUndispatched(3, max)` in its own tx. The two ID sets must be disjoint and of size 3. Timeout 30 s. | AC-2.4 |
| `PostgisNearbyPgTest` | Insert 3 `room_listings` with `location` points at known distances. Query `… where extensions.st_dwithin(location, :p, :m) order by location <-> :p` with `extensions.`-qualified functions/types. Expect 2 rows (within radius) in distance order. **Note:** no app query exists, so this is a schema/extension test (PostGIS in `extensions` after V38, GiST index usable), written in the test. When a real "nearby" repository method appears, it replaces the inline SQL. | AC-2.5 |
| `PgTestGuardTest` (in `testsupport`, **not** tagged `postgres`, runs in default H2 build) | Host/DB/unparseable/multi-host table cases; message contains no password/query. | AC-1.3, 1.4, 1.6 (unit) |

**Stub change (database-engineer).** The hosted project grants `anon`/`authenticated` on new `public` tables by
default. Plain Postgres does not, so the revoke check in `RlsAndGrantsPgTest` would pass trivially. Add to
`supabase-stub.sql`:
`ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON TABLES TO anon, authenticated, service_role;` (and the same
for sequences/functions). This mirrors Supabase defaults, so migrations that forget the revoke fail in CI. It is
local/CI-only and has no hosted effect: the stub must never be applied to Supabase, as the file already says. If
existing tables fail, apply A-3: allowlist entry plus a new BUG. The test is not weakened.

### 5.4 Maven (`backend/pom.xml`; no new dependency, AC "no new Maven dependency")
- `<build><plugins>`: configure `maven-surefire-plugin` (version managed by the Boot parent) with
  `<excludedGroups>postgres</excludedGroups>` (AC-1.7).
- `<profiles><profile id="pg">`: surefire `<groups>postgres</groups>` and `<excludedGroups combine.self="override"/>`.
  `verify` then also packages the jar used by the smoke step.
- Flyway, PG driver and Spring JDBC are already on the test classpath. `org.postgresql` is runtime scope, which is
  visible to tests. `ScriptUtils` is in spring-jdbc.
- Root `package.json`: `"test:backend:pg": "./backend/mvnw -f backend/pom.xml verify -Ppg"`.

### 5.5 CI (`.github/workflows/backend-ci.yml`)
Triggers (AC-3.1, 3.5):
```yaml
on:
  pull_request:
    paths: [backend/**, packages/api-contracts/**, scripts/local-dev/**, .github/workflows/backend-ci.yml]
  push:
    branches: [main, claude-sdlc]
    paths: [backend/**, packages/api-contracts/**, scripts/local-dev/**, .github/workflows/backend-ci.yml]
  workflow_dispatch:
```
`backend/**` already includes `backend/src/main/resources/db/migration/**`. No job-level `if:` or extra filter may
exclude it (AC-3.5). `scripts/local-dev/**` is added because the smoke step depends on it.

New job (outline; developer/devops-engineer fills details, action versions per deployments skill rule 9):
```yaml
  backend-postgres:
    name: Postgres migrations, DB tests and authz smoke
    runs-on: ubuntu-latest
    timeout-minutes: 25
    permissions: { contents: read }
    services:
      postgres:
        image: postgis/postgis:17-3.5@sha256:<digest resolved at implementation>
        env: { POSTGRES_USER: postgres, POSTGRES_PASSWORD: postgres, POSTGRES_DB: manabandhu_test }
        ports: ['5432:5432']
        options: >-
          --health-cmd "pg_isready -U postgres -d manabandhu_test"
          --health-interval 5s --health-timeout 5s --health-retries 30
    env:
      PG_TEST_URL: jdbc:postgresql://localhost:5432/manabandhu_test
      REQUIRE_PG_TESTS: 'true'
      PGHOST: localhost
      PGUSER: postgres
      PGPASSWORD: postgres
    steps:
      - checkout@v7
      - setup-java@v5 (temurin 25, cache maven)
      - setup-node@v7 (node-version-file: .nvmrc)
      - run: ./mvnw -B -ntp verify -Ppg            # working-directory: backend
      - run: node scripts/ci/count-tests.mjs backend/target/surefire-reports --tag-min 1
        # prints executed/skipped/failed; exit 1 if executed == 0 (AC-3.6, NFR-6)
      - run: scripts/local-dev/start.sh            # full path: DB manabandhu, stub, users, JWKS, jar (profile local, Flyway on, validate)
      - run: node scripts/local-dev/authz-smoke.mjs
      - if: failure(): upload-artifact@v7 (backend/target/surefire-reports/**, .local-dev/*.log; retention 7)
```
Notes:
- `services:` health options make the runner wait for healthy before steps start (AC-3.2). `start.sh` additionally
  checks `psql select 1`.
- Both `start.sh`'s TD-001 guard and the Spring EPP pass, because the host is `localhost`. `CI` being set does not
  matter for local-only paths.
- `start.sh` uses DB `manabandhu` (dev stack). Tests use `manabandhu_test`. Both live on the same service and don't
  collide.
- Digest: devops-engineer resolves it read-only (`docker buildx imagetools inspect postgis/postgis:17-3.5` from any
  Docker host, or the Docker Hub tags API) and records tag+digest in a YAML comment. A-1: re-pin when the user
  confirms the hosted `postgis_full_version()`.
- `scripts/ci/count-tests.mjs` (new, ~40 lines, no deps) parses `TEST-*.xml`, sums `tests - skipped`, and prints
  counts. The surefire `pg` profile runs only `postgres`-tagged tests, so all executed tests are postgres tests.
- AC-3.7: no `secrets.*` reference anywhere in the job. The only credentials are throwaway `postgres`/`postgres`.
- AC-3.8: job `verify` unchanged (it now excludes the tag by default and still runs the 290 H2 tests plus
  `PgTestGuardTest` and TD-001's `LocalDatabaseGuardTest`). Making both jobs **required** checks on `claude-sdlc`
  needs a branch-protection change, which is a GitHub setting (USER-ONLY, see §13).

### 5.6 Docs
- `README.md`: "Postgres-backed tests" section covering `PG_TEST_URL`, `REQUIRE_PG_TESTS`, `pnpm test:backend:pg`, the
  `manabandhu_test` DB, and CI as the authority (D-015).
- `CLAUDE.md`: commands table row `pnpm test:backend:pg`. "Before you hand off" step 2 already says "always" from
  TD-001; add "schema/migration changes: the `backend-postgres` CI job must be green".
- `.codex/skills/manabandhu-deployments/SKILL.md`: Backend CI now has two jobs, triggers on `claude-sdlc`, and the
  postgis image is digest-pinned. `.codex/skills/manabandhu-backend-api/SKILL.md`: the test layout rule (H2 default,
  `@Tag("postgres")` + `PostgresTestSupport` for DB behaviour). Run `pnpm review:commit` to confirm which skills are
  required.
- Copy ADR-0010 to `docs/architecture/decisions/0010-postgres-backed-tests.md` with the TODO resolved (tag `17-3.5`
  pinned, re-pin pending the user).

## 6. Security & threat model
| STRIDE | Threat | Mitigation |
|---|---|---|
| Tampering | Postgres tests run `clean` against a real/hosted DB | Host allowlist (exact match, refused regardless of flags), DB name must be `manabandhu_test`, guard runs before any connection and again before clean, `cleanDisabled(false)` only in test code. Main yml unchanged. |
| Info disclosure | Credentials in logs/artifacts | Messages print host/db only. CI uses throwaway credentials and no secrets. The artifact contains only surefire reports and local logs from the ephemeral service. |
| Elevation | Workflow token abuse | `permissions: contents: read`, no `pull_request_target`, no secrets. Fork PRs run with a read-only token. |
| Supply chain | Mutable image tag | Image pinned by digest. Actions follow the skill's pinned majors. |
| Spoofing / Repudiation / DoS | — | `timeout-minutes: 25`. Concurrency group already cancels stale runs. |

## 7. Observability
- CI log: Flyway summary (migrations applied count) and executed/skipped/failed postgres-test counts (NFR-6).
- authz-smoke prints pass/fail/skip totals. On failure, surefire reports and `.local-dev/backend.log` are uploaded.
- The test-report (`05-test-report.md`) records the run URL and the executed count for the merge SHA.

## 8. Test strategy & AC traceability
| AC | Unit | Integration | E2E / CI | Where (D-015) |
|---|---|---|---|---|
| AC-1.1 | — | `pnpm test:backend:pg` with no env → surefire shows tests skipped, BUILD SUCCESS | — | Local |
| AC-1.2 | — | `REQUIRE_PG_TESTS=true pnpm test:backend:pg` → fails naming `PG_TEST_URL` | — | Local |
| AC-1.3 | PgTestGuardTest | `PG_TEST_URL=jdbc:postgresql://db.example.supabase.co:5432/manabandhu_test` → fails before connect (no timeout delay) | — | Local + CI |
| AC-1.4 | PgTestGuardTest | URL with `/postgres` → refused | — | Local + CI |
| AC-1.5 | — | — | backend-postgres job: reset + stub + migrate + validate | **CI only** |
| AC-1.6 | PgTestGuardTest (message content) | — | CI log review | Local + CI |
| AC-1.7 | — | default `./mvnw test`: no `postgres` tests in surefire report; script exists | — | Local |
| AC-2.1–2.5 | — | — | Four PG test classes in job | **CI only** |
| AC-3.1, 3.2, 3.5, 3.7, 3.8 | — | YAML parse + `actionlint` 1.7.9 (workflow-validation) + reviewer | Run on `claude-sdlc` | Local static + CI |
| AC-3.3, 3.4 | — | — | job steps green; smoke 0 failures | **CI only** |
| AC-3.6 | count-tests.mjs fixture test (`node --test`, zero-executed → exit 1) | — | One-off `workflow_dispatch` on a throwaway branch with an invalid `V9999__broken.sql` → red; record URL; branch deleted, never merged | CI |
| NFR-2 | — | — | job duration ≤ 15 min recorded | CI |

## 9. Deployment & rollback
- **Order: two sequential branches.** `feature/td-001-local-db-default` merges to `claude-sdlc` first. Then
  `feature/td-006-postgres-ci-tests` is cut from the updated `claude-sdlc`.
  - Overlapping files: `start.sh`, `supabase-stub.sql`, `package.json`, `CLAUDE.md`, `README.md`, the deployments
    skill.
  - TD-006 consumes TD-001's `start.sh` full path (guard, `SPRING_PROFILES_ACTIVE=local`) for the smoke step.
  - TD-006 does **not** edit `start.sh` logic. It edits `supabase-stub.sql` (default privileges), which TD-001 does not
    touch.
  - A single combined branch is rejected: it would mix a user-gated settings change (TD-001 T6) with CI work and
    block both on one confirmation.
  - Both also depend on BUG-0001/0002 being merged (verify green). The other developer's branch must land first.
- TD-001's end-to-end DoD is satisfied by the first green `backend-postgres` run after TD-006 merges.
- Mechanism: `--no-ff` merge to `claude-sdlc`, push (auto_push). The push itself triggers the job (new trigger). No
  deploy, no remote DB.
- Verification: `gh run list --branch claude-sdlc --workflow "CI · Backend"`. Both jobs are green for the merge SHA;
  executed count > 0.
- **Rollback trigger:** red `backend-postgres` on the merge SHA caused by the harness (not by a newly found migration
  defect, which becomes a BUG per A-2). Steps: fix forward within the sprint, or `git revert -m 1 <merge>` and push.
  Nothing stateful exists (the service container is ephemeral).
- If a pre-existing fresh-DB migration defect blocks green: open a BUG and escalate to the delivery lead (A-2). Do not
  weaken the tests.

## 10. Tasks
| Task | Goal | Files/modules | Depends on | ACs | Size | Pair? | Owner |
|---|---|---|---|---|---|---|---|
| T1 | Guard + condition + unit test | `testsupport/PgTestGuard.java`, `PgTestCondition.java`, `PgTestGuardTest.java` | TD-001 merged | AC-1.1–1.4, 1.6 | S | **yes** (safety-critical) | developer + database-engineer |
| T2 | Once-per-JVM reset/stub prep, base class, `pgtest` profile | `testsupport/PgTestDatabase.java`, `PostgresTestSupport.java`, `src/test/resources/application-pgtest.yml` | T1 | AC-1.5, 1.6 | M | **yes** (Flyway clean, ordering) | database-engineer (+ developer) |
| T3 | Maven default exclusion + `pg` profile; `test:backend:pg` script | `backend/pom.xml`, `package.json` | T1 | AC-1.1, 1.7 | S | no | developer |
| T4 | Stub default-privileges emulation | `scripts/local-dev/supabase-stub.sql` | — | AC-2.3 (meaningful) | XS | no (database-engineer owns) | database-engineer |
| T5 | Four PG tests (migrations/validate, RLS+grants with allowlist, SKIP LOCKED, PostGIS) | `backend/src/test/java/com/manabandhu/backend/pg/*` | T2, T4 | AC-2.1–2.5 | M | **yes** (concurrency test, catalog SQL) | developer + database-engineer |
| T6 | `backend-postgres` job, triggers, digest pin, test-count script + its node test | `.github/workflows/backend-ci.yml`, `scripts/ci/count-tests.mjs`, `scripts/ci/count-tests.test.mjs` | T3 | AC-3.1–3.8 | M | **yes** (first real run, CI-only feedback loop) | devops-engineer (+ developer) |
| T7 | Docs, skills, ADR copy | `README.md`, `CLAUDE.md`, `.codex/skills/manabandhu-deployments/SKILL.md`, `.codex/skills/manabandhu-backend-api/SKILL.md`, `docs/architecture/decisions/0010-postgres-backed-tests.md` | T6 | DoD | S | no | developer |
| T8 | AC-3.6 negative run on throwaway branch via `workflow_dispatch`; record evidence | throwaway branch only (never merged) | T6 | AC-3.6 | XS | no | qa-engineer (devops-engineer pushes) |

Notes:
- T8 pushes a non-`claude-sdlc` branch to origin. PROJECT.md says only `claude-sdlc` is pushed (user-approved), so
  this needs user OK (U-TD006-2) **or** the fallback: temporarily add the broken migration on the feature branch, open
  a PR to `claude-sdlc` (the PR trigger runs CI on the PR head, which also requires a push). Without a user OK, use
  reviewer evidence instead: a local run of the count script with a zero fixture, plus a review that Flyway failure
  propagates as a non-zero Maven exit. The requirements allow "or reviewer evidence of equivalent".
- 4 pair tasks (T1, T2, T5, T6). Overall size M; CI iteration is the schedule risk.

## 11. Risks & mitigations
| ID | Risk | Mitigation |
|---|---|---|
| R1 | Fresh-DB migration defects surface (V38 drop/recreate, `*:missing`, stub gaps) | Expected value of this story. Each becomes a BUG (A-2). Escalate if it blocks green. |
| R2 | CI-only feedback loop is slow (D-015) | Guard/skip logic is unit-tested locally. Keep the job small. Use `workflow_dispatch` on the feature branch only if the user allows pushing it (U-TD006-2); otherwise iterate via PR runs once pushed. |
| R3 | RLS/grants test finds many offenders after the default-privileges emulation | Allowlist + BUG per A-3. Do not drop the emulation. |
| R4 | SKIP LOCKED test flakes | Latch-based, own transactions, dispatcher interval raised, 30 s timeout |
| R5 | Image digest/tag drifts from hosted PostGIS | Pinned; re-pin when the user supplies `postgis_full_version()` (A-1) |
| R6 | New job not enforced as required | Branch protection is USER-ONLY (U-TD006-1). Until then, DoD checks run status manually. |
| R7 | Spring context cache splits (a subclass adds `@MockitoBean` etc.) → migrations re-run per context | `prepareOnce` is static per JVM. A second Spring Flyway run is a no-op on an already-migrated DB. Document "do not customise context in PG tests". |

## 12. ADRs
None new. Implements ADR-0010. Refinements recorded here:
- reset order clean → stub → migrate
- `-Ppg` runs only tagged tests
- smoke via `start.sh`
- stub emulates Supabase default privileges

They are within the ADR's decision.

## 13. Decisions needed from user
| ID | Decision | Options | Recommendation |
|---|---|---|---|
| U-TD006-1 | Make `Compile, test, and package Spring Boot` and `Postgres migrations, DB tests and authz smoke` required status checks on `claude-sdlc` (GitHub branch protection) | yes / later | Yes, after the first green run |
| U-TD006-2 | Allow pushing short-lived feature/throwaway branches to origin for CI-only verification (AC-3.6 negative run; CI iteration under D-015) | allow `feature/*` + `ci-probe/*` / keep claude-sdlc-only | Allow, deleted after use. Otherwise CI feedback exists only after merging to `claude-sdlc`. |
