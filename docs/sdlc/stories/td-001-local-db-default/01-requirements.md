# Requirements: TD-001 Offline local stack is the default dev path (local half)
Status: Final    Last updated: 2026-12-01    Source: backlog row TD-001, ADR-0009 (D-050), D-015, D-016, sprint-1 plan

## 1. Problem statement
Today `pnpm dev:backend` (`scripts/dev-backend.mjs`) connects to the shared hosted Supabase project as `manabandhu_app`, the role that owns every table, with Flyway off. Any developer or agent bug reads or writes real data. `scripts/local-dev/start.sh` (local PostgreSQL + PostGIS, `supabase-stub.sql`, local auth stand-in) exists but is labelled optional, and `CLAUDE.md`/`AGENTS.md`/README tell people to use hosted. Goal: local is the default, hosted is a human-only explicit opt-in, and a wrong `DATABASE_URL` fails closed.

## 2. Existing behaviour to preserve
- `start.sh [--reset] [--build]`, `stop.sh`, fixed test users, `auth.mjs mint`, and `authz-smoke.mjs` keep working as documented.
- `.env` parsing in `dev-backend.mjs` (env vars win over `backend/.env`); no secret values are ever printed.
- Hosted behaviour (pooler URL, `manabandhu_app.<ref>` user, Flyway off, admin override switched off) is retained unchanged under the opt-in command.
- `start-supabase.sh` stays available only behind the same opt-in.

## 3. User stories & acceptance criteria
### US-1 Safe default start
As a developer or agent, I want `pnpm dev:backend` to use a local database, so that I cannot touch hosted data by accident.
- AC-1.1 Given no `DATABASE_URL` is set, When I run `pnpm dev:backend`, Then the backend is started against a localhost PostgreSQL (via `start.sh` or an already-running local DB) with Flyway enabled, and the console states "local database".
- AC-1.2 Given no local PostgreSQL/PostGIS is reachable, When I run `pnpm dev:backend`, Then it exits non-zero within 30 s with a message naming what is missing and the documented command to fix it, and it does not attempt any non-local connection.
- AC-1.3 Given `DATABASE_URL` host is `localhost`, `127.0.0.1` or `::1`, When the command runs, Then the guard passes.
- AC-1.4 Given `start.sh` is read, Then it no longer carries an "OPTIONAL" label.

### US-2 Hosted DB is explicit, human-only opt-in
As the product owner, I want hosted access to need a deliberate flag, so that automation cannot reach production data.
- AC-2.1 Given `DATABASE_URL` host is non-local (e.g. `*.supabase.co`, `*.pooler.supabase.com`) and `MB_ALLOW_HOSTED_DB` is unset, When `pnpm dev:backend` or `start.sh` runs, Then it exits non-zero before spawning Maven or any DB client, naming the rejected host (host only, no credentials) and the opt-in.
- AC-2.2 Given `pnpm dev:backend:hosted` is run without `MB_ALLOW_HOSTED_DB=1`, Then it refuses with a non-zero exit and prints no connection details.
- AC-2.3 Given `MB_ALLOW_HOSTED_DB=1` AND (`CI` is set OR `CLAUDE_CODE` is set OR the agent sentinel `.local-dev/agent` exists), When `pnpm dev:backend:hosted` runs, Then it always refuses.
- AC-2.4 Given the opt-in is satisfied by a human, Then a prominent warning that production data is in use is printed before start.
- AC-2.5 Given `MB_ALLOW_HOSTED_DB=1` is set but the URL is local, Then the local path runs unchanged (flag is not a bypass of anything else).

### US-3 Defence in depth on the backend
As a security reviewer, I want the Spring app to refuse a non-local JDBC host under the `local` profile, so that the script guard is not the only line.
- AC-3.1 Given `SPRING_PROFILES_ACTIVE=local` and a JDBC URL with a non-local host, When the application starts, Then startup fails with an error naming the host (no credentials) before opening a connection.
- AC-3.2 Given the `local` profile and a local host, Then startup proceeds.
- AC-3.3 Given a non-`local` profile (e.g. production), Then behaviour is unchanged.

### US-4 Documentation and agent rules match
As a new team member, I want the written rules to say local is the default.
- AC-4.1 `CLAUDE.md`, `AGENTS.md`, `README.md`, and affected `.codex/skills/**/SKILL.md` (deployments) no longer state that local runs use hosted Supabase; commands table lists `pnpm dev:backend` (local), `pnpm dev:backend:hosted` (opt-in, human only).
- AC-4.2 The "Before you hand off" step 2 in `CLAUDE.md` says to run the offline stack and smoke suite always (CI is the authority where no local PostGIS exists).
- AC-4.3 ADR-0009 is copied to `docs/architecture/decisions/0009-*.md` in the implementing commit.
- AC-4.4 `.claude/settings.json` deny rules cover `psql`/`supabase db` commands referencing `supabase.co` or `pooler.supabase.com`.

## 4. Non-functional requirements
| ID | Category | Requirement |
|---|---|---|
| NFR-1 | Security | No script, log or error prints a password, token, full JDBC URL with credentials, or the hosted project ref. Only the rejected host name may be printed. |
| NFR-2 | Security | Guard checks run before any network connection or process spawn; verified by test with an unroutable host (no DNS/connect attempt). |
| NFR-3 | Fail-closed | Unparseable `DATABASE_URL` is treated as non-local and rejected. Host matching is exact (e.g. `localhost.evil.com`, `127.0.0.1.nip.io` are rejected). |
| NFR-4 | Usability | Every refusal message names the cause and the one command/flag to resolve it. |
| NFR-5 | Compatibility | No change to production runtime config or the deployed backend. Rollback is revert of script changes. |
| NFR-6 | Portability | Works without Docker when a local PostgreSQL >= 17 with PostGIS 3.x is on localhost. |

## 5. Constraints, dependencies, assumptions
- D-015: no local PostgreSQL/PostGIS install on this machine; nobody starts local Postgres for this story. D-050/ADR-0009 govern design. D-016: staging half (U-03) out of this story.
- Depends on BUG-0002/BUG-0001 (verify green). TD-006 consumes the stub + migrate path.
- A-1 (resolves ADR-0009 TODO): agent marker is `CLAUDE_CODE` plus `CI`, with the `.local-dev/agent` sentinel file as fallback. Developer confirms the variable name actually set by the harness; if absent, the sentinel covers it.
- A-2 (resolves ADR-0009 TODO): MCP `supabase` deny rule is included in `.claude/settings.json` if present; whether anyone still needs the read-only MCP goes to DevOps as a non-blocking follow-up.
- A-3: Known gaps (Storage, Realtime not emulated) are documented, not fixed.

## 6. Open questions
None blocking. (Residual follow-up: A-2 MCP need, owner DevOps.)

## 7. Decisions
| ID | Question | Decision | Date |
|---|---|---|---|
| D-050 | Default DB path | Offline stack default; hosted opt-in via `MB_ALLOW_HOSTED_DB=1`; multi-layer guards (ADR-0009) | 2026-12-01 |
| D-015 | Local PostGIS | Not installed; DB-backed verification in CI only | 2026-12-01 |
| D-016 | Staging | Out of scope for this story | 2026-12-01 |

## 8. Scope
In: `dev-backend.mjs`, `start.sh`, `start-supabase.sh` guards, new `dev:backend:hosted` script, Spring `local` profile host check, docs/skills/settings updates, ADR copy.
Out: removing hosted defaults from `application.yml` (TD-003), staging project (U-03), Storage/Realtime emulation, installing PostgreSQL/PostGIS, any connection to hosted DB (including testing the opt-in path), least-privilege roles (TD-021).

## 9. Definition of Done and verification (D-015)
| AC | How verified | Where |
|---|---|---|
| AC-1.2, 2.1, 2.2, 2.3, 2.5, NFR-2, NFR-3 | Node/shell guard test: run the scripts with fake non-local URLs, `CI`/`CLAUDE_CODE` set, flag unset/set; assert exit code, message, and that no `mvnw`/`psql` was spawned (stub on PATH). Also exercised by running with no local Postgres present. | Local + CI |
| AC-3.1-3.3 | JUnit test of the post-processor with H2/no connection (no DB needed) | Local + CI (default `./mvnw test`) |
| AC-1.1, 1.3 end-to-end, AC-2.4 | Start local stack, Flyway applies all migrations, `authz-smoke.mjs` | **CI only** via TD-006 job (D-015) |
| AC-4.x | `pnpm verify`, `pnpm verify:skills`, `pnpm review:commit`, reviewer check; grep shows no "uses hosted" statements | Local |
| Opt-in path success | **Not exercised** (forbidden by D-050); code review by security-reviewer only | Review |
DoD: all above plus code-reviewer and security-reviewer sign-off; end-to-end claim for TD-001 rests on the green TD-006 CI run on the merge commit.
