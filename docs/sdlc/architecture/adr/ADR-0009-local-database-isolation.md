# ADR 0009: Local PostgreSQL stack is the default for all dev and test work; the hosted DB is off-limits to agents

Status: accepted (2026-12-01, solution-architect, decision D-050). Promote to `docs/architecture/decisions/0009-*.md`
with the first implementing commit (same note as ADR 0008).

## Context
- `pnpm dev:backend` (`scripts/dev-backend.mjs`) and `scripts/local-dev/start-supabase.sh` default to the hosted
  shared Supabase project (`lpzaioyurvgdysdfktzc`, pooler `aws-0-us-east-2`) as `manabandhu_app`, the role that owns
  every table. `CLAUDE.md`/`AGENTS.md` describe this as the normal path. Any local bug or agent query reads or writes
  real data (TD-001, security-baseline "Non-prod" note, SEC-001 leaked password).
- An offline stack already exists: `scripts/local-dev/start.sh` (local PostgreSQL + PostGIS, `supabase-stub.sql`,
  fixed test users, local JWKS/auth stand-in via `auth.mjs`, Flyway applies all migrations on startup).
- This machine: Homebrew `psql`, `postgresql@14/15/17`, Supabase CLI; **no Docker** and **no PostGIS** installed.
  `supabase start` needs Docker, so it is not the default. Homebrew `postgis` (3.7.0) builds only against
  `postgresql@18`/`@19` (https://formulae.brew.sh/formula/postgis, checked 2026-12-01). Hosted is Postgres 17.

## Options
| Option | Pros | Cons |
|---|---|---|
| Supabase CLI local stack (`supabase start`) | Closest to hosted (Auth, Storage, Realtime) | Needs Docker (absent here); heavy |
| **Offline stack (`start.sh`) as default** | Exists, tested by `authz-smoke.mjs`, no Docker | No real Storage/Realtime; needs local PostGIS |
| Separate hosted dev/staging Supabase project | Real platform services | Costs money, new account resources: USER-ONLY |

## Decision
1. The offline stack is the **default** for every developer and agent dev/test run. `start.sh` loses its "OPTIONAL"
   label; `pnpm dev:backend` starts it (or connects to an already-running local DB). Hosted Supabase becomes an
   explicit opt-in: `pnpm dev:backend:hosted` (renamed current behaviour), which refuses to run unless
   `MB_ALLOW_HOSTED_DB=1` is set by a human, and always refuses when `CLAUDE_CODE`/`CI` or an agent marker env var is
   present (TODO: confirm the marker variable the harness sets; fall back to a `.local-dev/agent` sentinel file).
2. **Guard rails, defence in depth:**
   - `dev-backend.mjs` and `start.sh` reject a `DATABASE_URL` whose host is not `localhost`/`127.0.0.1`/`::1`
     unless the opt-in above is satisfied.
   - A Spring `local` profile `EnvironmentPostProcessor` (or `@Configuration` check) fails startup if the JDBC host is
     non-local while `SPRING_PROFILES_ACTIVE=local`.
   - Postgres-backed tests (ADR 0010) refuse non-local hosts unconditionally.
   - `.claude/settings.json` deny rules for `psql`/`supabase db` commands that reference `supabase.co`/`pooler.supabase.com`
     and for the `supabase` MCP server in agent sessions (TODO: confirm with DevOps whether the read-only MCP is
     still needed by anyone).
3. **Local DB baseline:** any PostgreSQL ≥ 17 with PostGIS 3.x reachable on localhost. Recommended on macOS:
   Postgres.app (bundles PostgreSQL 17 + PostGIS; matches hosted major) or Homebrew `postgresql@18` + `postgis`.
   CI pins Postgres 17 (ADR 0010) and is the authority for version-specific behaviour. Installing either is a free
   local change but alters the machine, so DevOps asks the user once before installing.
4. **Known gaps of the offline stack** (documented, not fixed now): Supabase Storage (`MediaService` uploads) and
   Realtime chat are not emulated; stories touching them need a human-run check against a non-production project.
5. **Staging project is pending the user** (D-051): a separate paid Supabase project for migration rehearsal and UAT.
   Until then, nothing in the team pipeline touches the hosted DB; migrations reach it only through the user-approved
   `migrate` workflow.
6. `CLAUDE.md`, `AGENTS.md`, `README.md` and the relevant `.codex/skills` are updated in the implementing commit so
   the written rules match (they currently say local runs use the hosted DB).

## Consequences
- Agents and developers can run the full backend, migrations and `authz-smoke.mjs` without credentials.
- TD-003 (remove hosted defaults from `application.yml`) becomes part of the same epic so a mis-configured run fails
  closed instead of trusting production tokens.
- Rollback: revert the script changes; nothing remote changes.
