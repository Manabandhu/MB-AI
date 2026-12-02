# Design: TD-001 Offline local stack is the default dev path (local half)
Status: Approved (G2, solution-architect, autonomy full, 2026-12-02)    Last updated: 2026-12-02
Inputs: `01-requirements.md` (Final), ADR-0009 (D-050), D-015, D-016, `docs/sdlc/decisions.md`, `CLAUDE.md`, `AGENTS.md`.

> **Flag for the delivery lead (confirm with the user before merge):** T6 changes `.claude/settings.json`, which
> governs every Claude Code session in this repo, including the team's own. The change only **adds `deny` entries**
> for hosted-DB access. It adds no allow rules and no hooks, changes no permission mode, and removes nothing. The
> exact list is in §5.6. The reviewer must reject any other diff to that file.

## 1. Summary
`pnpm dev:backend` becomes local-only. It prepares the offline stack (`start.sh --prepare`) and runs the backend with
profile `local` and Flyway on. One shared Node guard module, `scripts/lib/db-guard.mjs`, decides whether a host is
local and whether the hosted opt-in is allowed. `dev-backend.mjs`, `start.sh` and `start-supabase.sh` all call it
before they spawn anything or open any connection. Hosted access moves to `pnpm dev:backend:hosted` (and
`start-supabase.sh`). Both need `MB_ALLOW_HOSTED_DB=1` and always refuse inside Claude Code, CI or a marked agent
workspace. A Spring `EnvironmentPostProcessor` refuses a non-local JDBC host under profile `local` as a second line of
defence. Docs, the deployments skill and the Claude deny rules are updated to match.

## 2. Current state
| Path | Today |
|---|---|
| `scripts/dev-backend.mjs` | Merges `backend/.env` into the env (env wins). Defaults `DATABASE_URL` to the hosted session pooler and `DATABASE_USERNAME` to `manabandhu_app.<ref>`, sets Flyway off, forces the admin override off, requires `DATABASE_PASSWORD`, then runs `./backend/mvnw spring-boot:run` in the foreground. There is no host check. |
| `scripts/local-dev/start.sh` | Labelled "OPTIONAL". Needs `psql` and Java 25. Creates DB `manabandhu`, applies `supabase-stub.sql`, seeds test users A–F, starts the JWKS stand-in on :9999, runs the jar in the background with local `SUPABASE_*` values and Flyway on (yml default), then seeds `event_categories`. The host comes from `PGHOST` (default localhost) and is not validated. |
| `scripts/local-dev/start-supabase.sh` | Hosted backend + web. It curls `<ref>.supabase.co`, opens TCP to the pooler and has a `--migrate` option. There is no opt-in gate. |
| `backend/src/main/resources/application.yml` | Datasource defaults to `localhost:5432/postgres`. No `local` profile exists. Hosted JWKS/issuer/project-url defaults remain (TD-003, out of scope). |
| `.claude/settings.json` | The allow list includes `Bash(scripts/local-dev/start-supabase.sh:*)`. Deny covers force-push, hard reset and `.env` reads. There is nothing for psql/supabase/MCP. |
| `.mcp.json` | Defines a `supabase` MCP server (read-only, project-ref from env). |
| `CLAUDE.md`, `AGENTS.md` (via `@AGENTS.md`), `README.md` §Backend/offline, `.claude/hooks/session-start.sh` comment | All state that local runs use hosted Supabase. |
| `.codex/skills/manabandhu-deployments/SKILL.md` | Has no statement about the local DB path. Needs a rule line (AC-4.1). |
| Script tests | None exist (`find scripts -name '*.test.*'` is empty). `quality.yml` runs `node scripts/verify-*.mjs` on PRs and on pushes to `main` only. |

**Agent marker (resolves ADR-0009 TODO / A-1).** The Claude Code env-vars reference
(https://code.claude.com/docs/en/env-vars, checked 2026-12-02) documents **`CLAUDECODE=1`**, set in every subprocess
Claude Code spawns (Bash tool, hooks, stdio MCP servers, IDE integrated terminals). It also documents
`CLAUDE_CODE_CHILD_SESSION=1`, which is stricter. The analyst's name `CLAUDE_CODE` is **not** set. This session's
shell confirms that `CLAUDECODE` and `CLAUDE_CODE_CHILD_SESSION` are present and `CLAUDE_CODE` is absent. The guard
therefore treats any of these as an agent context: `CLAUDECODE`, `CLAUDE_CODE_CHILD_SESSION`, `CLAUDE_CODE` (kept for
the AC and harmless), `CI`, or the sentinel file `.local-dev/agent`. The sentinel covers Codex and other harnesses.
**Side effect:** a human running the hosted command in an IDE terminal with the Claude extension is also refused
(`CLAUDECODE` is set there). The refusal message tells them to use a plain terminal. This is intended (fail closed).

## 3. Options
| # | Option | Pros | Cons | Effort | Risk |
|---|---|---|---|---|---|
| A | **Shared Node guard module + `start.sh --prepare` + foreground `spring-boot:run`; Spring EPP backstop** | One host parser (testable with `node --test`). `dev:backend` keeps foreground hot-run UX. `start.sh` stays the single place that knows how to build the offline DB. | `start.sh` gains a flag. The shell scripts depend on Node (already a prerequisite for `auth.mjs`). | M | Low |
| B | `dev:backend` just execs `start.sh` (background jar) | Smallest change | Loses the `spring-boot:run` foreground dev loop. Logs go to a file. Changes the developer UX that §2 asks to preserve. | S | Low |
| C | Guard logic duplicated in bash (start.sh, start-supabase.sh) and JS | No Node call from shell | Two host parsers drift. Exact-match and IPv6 handling in bash are error-prone (NFR-3). | M | Medium |

## 4. Recommendation
**Option A.** It matches the existing pattern (Node scripts under `scripts/`, `scripts/lib/` for shared helpers). It
gives one fail-closed parser that can be tested without a database and keeps the current dev UX. Option C was
rejected because NFR-3 exact matching is the security-relevant part, so it must have exactly one implementation.

Two scope interpretations (stricter than the ACs, no AC weakened):
- `pnpm dev:backend` **never** goes hosted, even with `MB_ALLOW_HOSTED_DB=1`. A non-local URL is always refused, with
  a pointer to `dev:backend:hosted`. This gives one hosted entry point.
- `start.sh` is **always local-only**. It has no opt-in, because hosted is `start-supabase.sh`. AC-2.1 is satisfied
  because it refuses whether or not the flag is set.

## 5. Design detail

### 5.1 Components
```mermaid
flowchart LR
  dev["pnpm dev:backend<br/>(dev-backend.mjs)"] --> G{{"db-guard.mjs<br/>assertLocal()"}}
  G -- local --> P["start.sh --prepare<br/>(DB, stub, users, JWKS)"] --> M["mvnw spring-boot:run<br/>profile=local, Flyway on"]
  G -- non-local --> X1["exit 2: host + fix"]
  hosted["pnpm dev:backend:hosted"] --> H{{"db-guard.mjs<br/>assertHostedOptIn()"}}
  sup["start-supabase.sh"] --> H
  H -- agent/CI/sentinel or flag unset --> X2["exit 3: refusal, no details"]
  H -- human + MB_ALLOW_HOSTED_DB=1 --> W["PRODUCTION DATA warning"] --> HM["existing hosted path"]
  start["start.sh (full)"] --> G2{{"db-guard.mjs assert-local (CLI)"}} --> J["java -jar, profile=local"]
  M --> EPP{{"LocalDatabaseGuard (EPP)<br/>profile local => host must be local"}}
  J --> EPP
```

### 5.2 `scripts/lib/db-guard.mjs` (new; pure functions + small CLI)
Exports:
- `LOCAL_HOSTS = ['localhost', '127.0.0.1', '::1']` (frozen). Keep it in sync with the Java list in §5.4. TD-006 adds
  `postgres` to its own test-only list. It is not added here.
- `extractHosts(url) → string[] | null`. Accepts `jdbc:postgresql://…`, `postgresql://…` and `postgres://…`. It strips
  `user:pass@`, the port, the path and the query, splits multi-host lists on `,`, unwraps `[::1]`, and lowercases.
  It returns `null` for anything unparseable, including `jdbc:postgresql:dbname` with no host, non-Postgres schemes,
  empty strings and a missing `//`. It uses no DNS and no `URL` normalisation that could resolve names.
- `isLocalUrl(url)` returns true only if `extractHosts` is non-null and **every** host is an exact member of
  `LOCAL_HOSTS`. So `localhost.evil.com`, `127.0.0.1.nip.io`, `127.0.0.2` and `0.0.0.0` are all rejected (NFR-3).
- `candidateUrls(env)` returns the set values among `DATABASE_URL`, `SPRING_DATASOURCE_URL`, `SPRING_FLYWAY_URL`, plus
  `PGHOST` wrapped as a host. Spring relaxed binding means `SPRING_DATASOURCE_URL`/`SPRING_FLYWAY_URL` override
  `DATABASE_URL`, so they must be checked too.
- `assertLocal(env)` returns `{ok:true}` or `{ok:false, host, message}`. `host` is the first rejected host only (or
  `"<unparseable>"`). It never echoes the URL, user, password or query (NFR-1).
- `agentContext(env, root)` returns `true` if any of `CLAUDECODE`, `CLAUDE_CODE_CHILD_SESSION`, `CLAUDE_CODE` or `CI`
  is non-empty, or if `<root>/.local-dev/agent` exists. It returns the reason name so the message can say *why*,
  without printing values.
- `assertHostedOptIn(env, root)` checks the agent context first, then `MB_ALLOW_HOSTED_DB === '1'` exactly. In an agent
  context it always refuses (AC-2.3). Its message includes no connection details (AC-2.2).
- CLI: `node scripts/lib/db-guard.mjs assert-local | assert-hosted-opt-in`. It reads `process.env` and exits 0, or
  exits non-zero with the message on stderr. Exit codes: `2` = non-local host refused, `3` = hosted opt-in refused,
  `4` = local prerequisite missing.

### 5.3 Script changes
**`scripts/dev-backend.mjs`** (local mode is the default; `--hosted` selects hosted mode).
1. Merge `backend/.env` as today (env wins).
2. **Local mode:**
   - `assertLocal(env)`. On refusal print `Refusing non-local database host "<host>". pnpm dev:backend only uses a
     local PostgreSQL; unset DATABASE_URL (also check backend/.env), or, humans only: MB_ALLOW_HOSTED_DB=1 pnpm
     dev:backend:hosted.` and exit 2. This check comes before anything else. The message must not echo
     `MB_ALLOW_HOSTED_DB` values.
   - Prerequisite probe (AC-1.2). `psql` must be on PATH, and a TCP connect to `PGHOST:PGPORT` (default
     `localhost:5432`, already proven local) must succeed with a 3 s timeout using `node:net`. On failure print
     `No local PostgreSQL reachable on localhost:5432 (needs PostgreSQL >= 17 with PostGIS 3.x). See README "Local
     database" to install/start it; note: this machine relies on CI for DB-backed runs (D-015).` and exit 4. The whole
     path finishes in < 5 s, well inside the 30 s limit.
   - Spawn `scripts/local-dev/start.sh --prepare` (inherits stdio). A non-zero result propagates.
   - Build the child env by **overriding** (not `??=`) the following. Hosted secrets from `backend/.env` must never
     reach a local run, so the service-role key is overwritten:
     - `DATABASE_URL=jdbc:postgresql://${PGHOST}:${PGPORT}/${LOCAL_DB}`
     - `DATABASE_USERNAME=$PGUSER`, `DATABASE_PASSWORD=$PGPASSWORD` (defaults `postgres`/`postgres`, matching
       `start.sh`)
     - `SPRING_FLYWAY_ENABLED=true`, `SPRING_PROFILES_ACTIVE=local`
     - `SUPABASE_JWKS_URI`/`SUPABASE_JWT_ISSUER`/`SUPABASE_PROJECT_URL` set to the `localhost:9999` stand-ins
     - `SUPABASE_SERVICE_ROLE_KEY=local-service-role`
     - delete `SPRING_DATASOURCE_URL` and `SPRING_FLYWAY_URL`
   - Print `Starting backend against the local database (localhost:<port>/<db>, migrations on).` (AC-1.1) and spawn
     `mvnw spring-boot:run` as today.
3. **Hosted mode (`--hosted`)**: call `assertHostedOptIn` first (exit 3 on refusal). Then print the warning banner
   `WARNING: PRODUCTION DATA. This backend is connected to the shared hosted Supabase database …` to stderr (AC-2.4).
   Then run the **existing** hosted block unchanged: pooler default, `manabandhu_app.<ref>`, Flyway off, admin override
   off, password check. If `SPRING_PROFILES_ACTIVE` contains `local`, refuse, because the EPP would reject it anyway
   and failing early is clearer.

**`package.json`**: add `"dev:backend:hosted": "node scripts/dev-backend.mjs --hosted"` and
`"test:scripts": "node --test scripts/"`. Append `pnpm test:scripts` to `test`. `dev:backend` is unchanged.

**`scripts/local-dev/start.sh`**
- Replace the header comment. Drop "OPTIONAL". It now says "Default local stack for development, agents and the
  smoke suite (ADR-0009)". Update the install hint to PostgreSQL >= 17 + PostGIS 3.x (AC-1.4).
- Right after argument parsing, **before** the `psql` check, run `node "$ROOT/scripts/lib/db-guard.mjs" assert-local
  || exit $?`. `PGHOST` is exported with its default first, so it is covered.
- New flag `--prepare`: do everything up to and including starting the JWKS stand-in, then `exit 0`. Skip the jar
  build/run and the `event_categories` seed. The seed needs the migrated tables, so in `dev:backend` mode it is not
  applied. The smoke suite is documented to use full `start.sh`.
- The full path adds `SPRING_PROFILES_ACTIVE=local` to the jar env, so the EPP is exercised (CI, via TD-006).
- Make `LOCAL_DB` safe. `$DB` is interpolated into SQL today, so validate it against `^[a-z_][a-z0-9_]*$` and refuse
  otherwise.

**`scripts/local-dev/start-supabase.sh`**: first executable line after `ROOT=`: `node
"$ROOT/scripts/lib/db-guard.mjs" assert-hosted-opt-in || exit $?`. Then print the same production-data banner. The
rest is unchanged. The header says "humans only, needs MB_ALLOW_HOSTED_DB=1".

**`.claude/hooks/session-start.sh`**: comment text only (line 2–3 says the app runs against hosted). No logic change,
no settings change.

### 5.4 Backend defence in depth (US-3)
- New `backend/src/main/java/com/manabandhu/backend/config/LocalDatabaseGuard.java` implements
  **`org.springframework.boot.EnvironmentPostProcessor`**. In Boot 4 this interface moved out of
  `org.springframework.boot.env`; the old one is deprecated for removal
  (https://docs.spring.io/spring-boot/4.0/api/java/org/springframework/boot/EnvironmentPostProcessor.html).
  - Register it in new `backend/src/main/resources/META-INF/spring.factories` under the key
    `org.springframework.boot.EnvironmentPostProcessor`. The developer confirms the key against the Boot 4.1 reference
    and proves it with T4's "registered" test.
  - Order: `Ordered.LOWEST_PRECEDENCE`, so config data and profiles are resolved first.
  - Logic: if `environment.matchesProfiles("local")` (or `acceptsProfiles(Profiles.of("local"))`), resolve
    `spring.datasource.url` and, if set, `spring.flyway.url`. Apply the same exact-host rules as §5.2 (`LOCAL_HOSTS`,
    multi-host, `[::1]`, unparseable means reject). On a violation throw `IllegalStateException("Profile 'local'
    refuses non-local database host '<host>'. Use a localhost PostgreSQL (scripts/local-dev/start.sh).")`.
  - Any other profile: no-op (AC-3.3). An EPP runs before any bean, so no DataSource or Flyway connection exists yet
    (AC-3.1).
- No change to `application.yml`. No `application-local.yml` is needed, because the profile is only a switch.

### 5.5 API, config and data changes
- API: none. Data/migrations: none. Production runtime config: none (NFR-5). The EPP is inert unless profile `local`
  is active, and production never sets it.
- New env contract (documented in README and `backend/.env.example` comments; placeholders only):
  - `MB_ALLOW_HOSTED_DB=1` (human-only opt-in)
  - `SPRING_PROFILES_ACTIVE=local` (set by the scripts)
  - sentinel `.local-dev/agent` (already gitignored via `.local-dev/`)
- `backend/.env.example`: comment that `DATABASE_URL`/`DATABASE_PASSWORD` are only used by `dev:backend:hosted`, and
  leave `DATABASE_URL` empty so the local default applies. A developer whose `backend/.env` sets the hosted
  `DATABASE_URL` gets the AC-2.1 refusal with a pointer. That is intended.

### 5.6 `.claude/settings.json` — **ADD deny entries only** (AC-4.4, A-2) — flag for user confirmation
Append to `permissions.deny` (existing entries untouched, no other key changed):
```json
"Bash(psql *supabase.co*)",
"Bash(psql *supabase.com*)",
"Bash(pg_dump *supabase.co*)",
"Bash(pg_dump *supabase.com*)",
"Bash(supabase db *)",
"Bash(supabase link *)",
"Bash(pnpm dev:backend:hosted *)",
"Bash(scripts/local-dev/start-supabase.sh *)",
"mcp__supabase"
```
Notes:
- Deny takes precedence over the existing allow `Bash(scripts/local-dev/start-supabase.sh:*)`. A matching deny wins
  and "an allow rule can't carve an exception out of a deny rule" (https://code.claude.com/docs/en/permissions). The
  allow entry stays as is, because we do not edit allow rules. Cleaning it up is a follow-up for the user.
- `supabase.com` covers `*.pooler.supabase.com`.
- `mcp__supabase` matches every tool of the `supabase` server in `.mcp.json`. Whether anyone still needs that MCP is
  DevOps follow-up A-2.
- The same docs state that Bash argument patterns "are fragile" and that deny rules are not a security boundary
  (other invocation forms, `sh -c`). They are a tripwire. The real controls are the env-marker guard (§5.2) and the
  Spring EPP.

### 5.7 Documentation (US-4)
- `CLAUDE.md`:
  - commands table: `pnpm dev:backend` = "Run backend on the local offline database (default)"; `pnpm
    dev:backend:hosted` = "Hosted Supabase, humans only, `MB_ALLOW_HOSTED_DB=1`"; `start.sh` loses "Optional".
  - Replace lines 25–27 (hosted statement) with the ADR-0009 rule.
  - "Before you hand off" step 2: "run the offline stack and the smoke suite **always**; where no local PostGIS exists
    (D-015) the TD-006 CI job is the authority" (AC-4.2).
- `AGENTS.md`: same rule (agents never connect to the hosted DB).
- `README.md` §Backend/§Offline stack: rewrite. Local is the default. Prerequisites PG >= 17 + PostGIS 3.x
  (Postgres.app or Homebrew `postgresql@18` + `postgis`). Hosted opt-in section for humans. Known gaps: Storage,
  Realtime (A-3).
- `.codex/skills/manabandhu-deployments/SKILL.md`: new numbered rule: "Local, agent and CI runs use the offline
  PostgreSQL stack; hosted DB access only via `pnpm dev:backend:hosted` / `start-supabase.sh` with
  `MB_ALLOW_HOSTED_DB=1`, never from agents or CI (ADR 0009)."
- Copy ADR-0009 to `docs/architecture/decisions/0009-local-database-isolation.md` (AC-4.3). Update its TODO lines with
  the resolved marker (`CLAUDECODE`…) and MCP deny.
- `docs/sdlc/architecture/technical-specification.md` does not exist yet. The developer adds a "Local development
  database" entry when the architect creates the spec (see handoff). This is not a blocker.

## 6. Security & threat model
| STRIDE | Threat | Mitigation |
|---|---|---|
| Spoofing | An agent impersonates a human to use the hosted path | Env markers `CLAUDECODE`/`CLAUDE_CODE_CHILD_SESSION`/`CI` plus the sentinel always refuse. The deny rules are a tripwire. |
| Tampering | A dev/agent bug writes to shared prod data | Local is the default. The non-local host is refused before spawn. The EPP is a backstop. Flyway is only on locally. |
| Repudiation | Unclear who used hosted | Hosted is a single human-only entry point with a loud banner (no audit log; out of scope) |
| Info disclosure | Credentials or project ref leak in logs or errors | Messages print the host only. No URL, user, password or query is echoed. `SUPABASE_SERVICE_ROLE_KEY` is overwritten with a dummy in local mode. Test fixtures use `example.supabase.co`, never the real ref (keeps `verify:secrets` clean). |
| DoS | — | n/a |
| Elevation | Look-alike hosts (`localhost.evil.com`), relaxed-binding overrides (`SPRING_DATASOURCE_URL`), multi-host URLs | Exact host match on every host. All override variables are checked. Unparseable input is rejected. |
| Injection | `LOCAL_DB` interpolated into SQL in `start.sh` | Identifier regex check |

Residual: a human can still bypass everything deliberately (by design). `start-supabase.sh --migrate` still lets a
human migrate the hosted DB from a laptop, contrary to CLAUDE.md. This is recorded as a follow-up (R4), not changed
here.

## 7. Observability
Console lines only:
- "local database" start line
- refusal messages with the cause and one fix (NFR-4)
- the production-data banner

No metrics.

## 8. Test strategy & AC traceability
New tests:
- `scripts/lib/db-guard.test.mjs`: unit tests for the pure functions. Table-driven; includes `localhost.evil.com`,
  `127.0.0.1.nip.io`, `[::1]`, multi-host, credentials in the URL (asserts the message does not contain them),
  unparseable inputs, every agent marker, and the sentinel.
- `scripts/local-dev/guards.test.mjs`: process-level tests.
  - Copy `scripts/dev-backend.mjs`, `scripts/lib/db-guard.mjs`, `scripts/local-dev/start*.sh` into a temp root.
  - Put a stub `backend/mvnw` there, and stub `psql`, `curl`, `java`, `nc` first on `PATH`. Each stub writes a marker
    file.
  - Run with env combinations. Assert the exit code, the stderr text, **no marker file created** (NFR-2: nothing
    spawned), and a duration < 30 s.
  - Non-local hosts use the unroutable `203.0.113.10` / `db.example.supabase.co`. No DNS is needed, because the guard
    never resolves.
- `backend/src/test/java/com/manabandhu/backend/config/LocalDatabaseGuardTest.java`: plain JUnit on a
  `MockEnvironment` (no context, no DB). Add one assertion that `spring.factories` lists the class.

| AC | Unit | Integration | E2E | Where (D-015) |
|---|---|---|---|---|
| AC-1.1 | — | guards.test: no URL → `start.sh --prepare` stub invoked, env has local URL + `SPRING_PROFILES_ACTIVE=local` + Flyway on, prints "local database" | Real run with PostGIS: TD-006 CI job runs full `start.sh` + smoke | Local (stubbed) + **CI only** (real) |
| AC-1.2 | db-guard probe helper | guards.test with no `psql` on PATH / closed port → exit 4, message, < 30 s, no spawn | Also real on this machine (no Postgres) | Local + CI |
| AC-1.3 | db-guard: `localhost`, `127.0.0.1`, `::1`, `[::1]` pass | guards.test | CI start.sh | Local + CI |
| AC-1.4 | — | grep test: `start.sh` has no "OPTIONAL" | — | Local |
| AC-2.1 | db-guard | guards.test: `dev:backend` + start.sh with `*.supabase.co` / `*.pooler.supabase.com` → exit 2, host printed, no credentials, no spawn | — | Local + CI |
| AC-2.2 | db-guard | guards.test: `--hosted` + start-supabase.sh without flag → exit 3, no details, no curl marker | — | Local + CI |
| AC-2.3 | db-guard: each marker + sentinel | guards.test with flag + each marker → exit 3 | — | Local + CI |
| AC-2.4 | — | **Not exercised** (would connect to hosted; forbidden by D-050). Code review only | — | Review |
| AC-2.5 | db-guard | guards.test: flag=1 + local URL → local path | — | Local + CI |
| AC-3.1–3.3 | LocalDatabaseGuardTest | — | CI: jar under `local` profile in TD-006 job boots | Local + CI |
| AC-4.1–4.4 | — | `pnpm verify`, `verify:skills`, `review:commit`; grep for "hosted Supabase database directly" returns none; JSON parse of settings; reviewer diff check (deny-only) | — | Local |
| NFR-1/2/3 | db-guard | guards.test (no marker, no secret in output) | — | Local + CI |

CI wiring: add `push: branches: [main, claude-sdlc]` to `quality.yml`, plus a step `node --test scripts/` (Node from
`.nvmrc` 22.18, which has `node --test` with directory discovery). Without the branch trigger, script tests never run
on the team branch (same issue as TD-006 R2). `LocalDatabaseGuardTest` runs in the default `./mvnw test` (H2 suite,
`backend-ci` `verify` job). The TD-006 branch adds `claude-sdlc` to backend-ci.

## 9. Deployment & rollback
- Path: `feature/td-001-local-db-default` → `--no-ff` merge to `claude-sdlc` → push (auto_push). No deploy
  (deploy_targets: local). Production is untouched. The EPP is inert without the `local` profile.
- Verification after merge: Governance workflow green on `claude-sdlc` (script tests). Backend CI `verify` is green
  once the TD-006 trigger lands. End-to-end proof (AC-1.1/1.3 real) comes from the first green TD-006 `backend-postgres`
  run.
- Rollback: `git revert -m 1 <merge>` on `claude-sdlc`. Nothing remote or stateful changes. The deny rules disappear
  with the revert.
- Order relative to TD-006: **two sequential branches, TD-001 first.** See §10 and the TD-006 design.

## 10. Tasks
| Task | Goal | Files/modules | Depends on | ACs | Size | Pair? | Owner |
|---|---|---|---|---|---|---|---|
| T1 | Shared guard module + unit tests | `scripts/lib/db-guard.mjs`, `scripts/lib/db-guard.test.mjs` | — | AC-1.3, 2.1–2.3, 2.5, NFR-1/3 | S | **yes** (security-sensitive parsing) | developer (+ devops-engineer pair) |
| T2 | `dev-backend.mjs` local default + `--hosted` mode; `package.json` scripts | `scripts/dev-backend.mjs`, `package.json` | T1, T3 (`--prepare`) | AC-1.1, 1.2, 2.1, 2.2, 2.4, 2.5 | M | **yes** | developer (+ devops-engineer) |
| T3 | `start.sh` guard, `--prepare`, label, profile, `LOCAL_DB` check; `start-supabase.sh` opt-in gate | `scripts/local-dev/start.sh`, `scripts/local-dev/start-supabase.sh` | T1 | AC-1.4, 2.1, 2.2, 2.3 | S | no | devops-engineer |
| T4 | Spring `LocalDatabaseGuard` EPP + registration + JUnit | `backend/.../config/LocalDatabaseGuard.java`, `backend/src/main/resources/META-INF/spring.factories`, `backend/src/test/.../config/LocalDatabaseGuardTest.java` | — | AC-3.1–3.3 | S | **yes** (startup ordering, Boot 4 API move) | developer |
| T5 | Process-level guard tests + CI wiring | `scripts/local-dev/guards.test.mjs`, `.github/workflows/quality.yml` (trigger + step) | T2, T3 | AC-1.2, 2.x, NFR-2 | S | no | developer |
| T6 | **Deny-only** additions to `.claude/settings.json` (flag to delivery lead) | `.claude/settings.json` | — | AC-4.4 | XS | no (security-reviewer must check the diff is deny-only) | devops-engineer |
| T7 | Docs, skill, ADR copy, hook comment, `.env.example` comments | `CLAUDE.md`, `AGENTS.md`, `README.md`, `.codex/skills/manabandhu-deployments/SKILL.md`, `docs/architecture/decisions/0009-local-database-isolation.md`, `.claude/hooks/session-start.sh` (comment only), `backend/.env.example` | T2, T3 | AC-4.1–4.3 | S | no | developer (tech-writer review) |

Total ≈ M. 3 pair tasks (T1, T2, T4). Single commit series on one branch. `pnpm review:commit` will require the
deployments skill update in the same commit as the script changes.

## 11. Risks & mitigations
| ID | Risk | Mitigation |
|---|---|---|
| R1 | Developers with hosted `DATABASE_URL` in `backend/.env` find `dev:backend` "broken" | Refusal message names `backend/.env` and the hosted command. README migration note. |
| R2 | On this machine nothing DB-backed runs locally (D-015), so `dev:backend` always exits 4 here | Expected. The CI job (TD-006) is the authority. The message says so. |
| R3 | Boot 4 EPP key/package mis-registered → guard silently inactive | T4 test asserts the `spring.factories` entry. TD-006 CI boots the jar under `local`. Security reviewer checks. |
| R4 | `start-supabase.sh --migrate` remains (human laptop migration of hosted DB) | Out of scope. Propose TD item "remove `--migrate` from start-supabase.sh" to the PO. |
| R5 | `CLAUDECODE` also set in IDE terminals → humans refused there | Documented. Use a plain terminal. Fail-closed is the right default. |
| R6 | Deny-rule pattern fragility | Documented as a tripwire only. Env guard + EPP are the controls. |

## 12. ADRs
No new ADR. This design implements ADR-0009. Its two TODOs are resolved here (marker = `CLAUDECODE` /
`CLAUDE_CODE_CHILD_SESSION` + `CI` + sentinel; MCP deny = `mcp__supabase`) and are written into the promoted copy
(T7).

## 13. Decisions needed from user
| ID | Decision | Options | Recommendation |
|---|---|---|---|
| U-TD001-1 | Approve the `.claude/settings.json` change (deny-only list in §5.6) before merge | approve / amend / drop T6 | Approve. Deny-only; it removes no capability the team legitimately needs. |
| U-TD001-2 (non-blocking) | Remove the now-shadowed allow `Bash(scripts/local-dev/start-supabase.sh:*)` and the `supabase` MCP from `.mcp.json`? | keep / remove | Remove both in a later user-approved change. Not done here (we only add deny rules). |
