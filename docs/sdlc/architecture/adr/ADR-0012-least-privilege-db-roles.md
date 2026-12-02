# ADR 0012: Separate migration (owner) and runtime (DML-only) database roles; single migration path

Status: accepted for repo-side work (2026-12-01, solution-architect, decision D-057). Hosted rollout is USER-ONLY
(D-058). Promote to `docs/architecture/decisions/0012-*.md` with the implementing commit.

## Context
SEC-007: the API connects as the table owner (`manabandhu_app.<ref>` per `scripts/dev-backend.mjs:45`, "the application
role owns every table"; historically `postgres`). Every API bug is a full-database bug (DDL, TRUNCATE, ownership), and
the deployed backend runs Flyway at startup while `migrate.yml` also migrates (dual path, devops-baseline risk 4). The
backend reads `auth.users` (6 references) and calls a few SQL functions (9 function definitions in migrations).
RLS is enabled on all 71 tables; RLS protects the Data API, not the backend.

## Decision
1. **Two roles.**
   - Owner/migration role: the existing table owner (`manabandhu_app` hosted; `postgres` locally). Used **only** by the
     `migrate` workflow (and Flyway in local/test). Never configured in the running API.
   - Runtime role `manabandhu_api_rt` (NOLOGIN group role) created by a new migration `V4x__runtime_role.sql`
     (idempotent `DO` block, no password in git): `USAGE` on `public` and `extensions`; `SELECT, INSERT, UPDATE, DELETE`
     on all tables in `public`; `USAGE, SELECT` on sequences; `EXECUTE` on the app's functions; `SELECT` on
     `auth.users` columns the backend reads only; no `TRUNCATE`, `REFERENCES`, `TRIGGER`, DDL or ownership.
     `ALTER DEFAULT PRIVILEGES FOR ROLE <owner> IN SCHEMA public GRANT … TO manabandhu_api_rt` so new tables get DML
     grants automatically.
   - **RLS:** the runtime role is not the owner, so RLS would hide every row. Preferred: `BYPASSRLS` on the runtime
     role (keeps RLS a Data API control, as today). If the hosted platform does not allow the migration role to grant
     `BYPASSRLS` (TODO: confirm, USER-ONLY check), fallback: the same migration adds a permissive policy
     `TO manabandhu_api_rt USING (true) WITH CHECK (true)` per table in a loop, and the RLS catalog test (ADR 0010)
     also asserts that every table has that policy, so new tables cannot forget it.
   - A LOGIN user (e.g. `manabandhu_api`) that is `GRANT manabandhu_api_rt` is created **out of band** with its password
     in the hosting secret store: locally by `scripts/local-dev/start.sh` (password `postgres`-style local default),
     on hosted by the user.
2. **Single migration path:** production backend runs with `SPRING_FLYWAY_ENABLED=false` (the runtime role cannot do
   DDL); migrations go only through `migrate.yml` using the owner credentials, before the deploy. Local offline stack
   and Postgres tests keep Flyway-on-startup but as the owner, then the app/test connects as the runtime user to prove
   the grants are sufficient (the authz smoke suite and Postgres tests run as `manabandhu_api`).
3. Developer convention added to `CLAUDE.md`: a new table needs nothing extra if default privileges hold; a new
   function needs an explicit `GRANT EXECUTE … TO manabandhu_api_rt` in its migration.

## Consequences
- An API bug can no longer drop/alter tables or change ownership; blast radius is DML on app tables.
- Rollout order on hosted (USER-ONLY, D-058): apply the role migration via `migrate`; create the login user and secret;
  switch `DATABASE_USERNAME/PASSWORD` for the API; disable startup Flyway; verify `/api/v1/health` and smoke.
  Rollback: switch the API secret back to the owner user (no schema rollback needed; the role migration is additive).
