# DevOps baseline: ManaBandhu (MB-AI)
Date: 2026-12-01   Mode: BASELINE (read-only; nothing installed, pushed, deployed or contacted)

## 1. Local dev setup and machine blockers
| Tool | Required | On this machine | Status |
|---|---|---|---|
| Node | `.nvmrc` 22.18, `.tool-versions` 22.18.0, engines `>=22.18.0`, EAS build pins 22.18.0 | v24.19.0 | OK for engines; differs from CI/EAS (22.x). Risk of "works locally only" |
| pnpm | 11.21.0 (`packageManager`) | 11.21.0 via corepack (it prints a download notice on first use; pnpm 11.17.0 also seen) | OK, corepack may need network on first use |
| Java | 25 (temurin per `.tool-versions`; `java.version` 25) | `java` on PATH = Homebrew openjdk@25 (25.0.4); `JAVA_HOME` unset | OK. Note `mvn` (brew) runs on JDK 24, so use `./backend/mvnw`, not system `mvn` |
| Maven | wrapper `backend/mvnw` | brew 3.9.10 (not needed) | OK |
| Docker | needed only by `migrate.yml` (Flyway container) | not installed | Not a local blocker; cannot reproduce migrate locally |
| psql / supabase CLI / PostgreSQL 17 | only for optional offline smoke stack (needs PG16 + PostGIS) | psql, supabase CLI, postgresql@14/15/17 present | Offline stack may work; PostGIS availability unchecked |

Blockers before anything runs:
1. `node_modules` missing: run `corepack enable && pnpm install` (needs network; not done here).
2. `backend/.env` missing: copy `backend/.env.example` and set `DATABASE_PASSWORD`. Default local path connects to the hosted shared Supabase project (project ref hard-coded in `scripts/dev-backend.mjs`), so even "local" backend runs read/write shared data. Flyway is disabled locally.
3. No credentials available to this role, so Supabase-backed runs were not attempted.
4. Backend has no Dockerfile or compose file; there is no one-command local stack (Postgres must be Supabase or hand-built via `scripts/local-dev/start.sh`).

Local commands (from README/package.json): `pnpm dev:frontend`, `pnpm dev:backend`, `pnpm lint`, `pnpm verify` (lint + contracts, skills, routes, screens, boundaries, design, secrets), `pnpm test`, `./backend/mvnw -f backend/pom.xml test`. Optional `pnpm hooks:install` (README mentions it; script is not in root package.json, TODO: confirm) for the commit hook.

## 2. CI pipeline map (GitHub Actions, `.github/workflows/`, Dependabot in `.github/dependabot.yml`)
| Workflow | Trigger | What it does |
|---|---|---|
| backend-ci | PR + push main (path filtered) | JDK 25, `./mvnw verify`, uploads artifact |
| frontend-ci | PR + push main (path filtered) | pnpm install --frozen-lockfile, `pnpm lint`, package tests, frontend tests, `expo export --platform web`, uploads artifact |
| contracts-ci | PR + push main (path filtered) | `verify-contracts.mjs` (OpenAPI/GraphQL/AsyncAPI parity) |
| quality ("Governance") | all PRs + push main | skills coupling, skill history, contracts, API routes, design system, screen catalog, module boundaries, secrets scan |
| security-analysis | PR, push main, weekly cron Tue 04:23 UTC | CodeQL |
| dependency-review | PR | dependency-review-action + new-vulnerability audit script |
| workflow-validation | PR/push on workflow changes | actionlint, dependabot YAML check |
Observations: path-filtered required checks can leave PRs without a status unless branch protection handles it (TODO: confirm branch protection / required checks, not visible locally). No test coverage gate, no container/image scan, no SAST for the frontend beyond CodeQL, backend `verify` has no mutation/integration against a real Postgres (TODO: confirm in pom).

## 3. Deploy, migrate, release, rollback workflows (all `workflow_dispatch`, `environment:` gated)
| Workflow | Inputs | Steps | Gate |
|---|---|---|---|
| deploy-backend | environment, reason, actor_id, execution_id | JDK 25, `./mvnw verify`, upload jar artifact, run `secrets.BACKEND_DEPLOY_COMMAND` via `sh -c` | GitHub Environment required reviewers (configured in GitHub, not verifiable here) |
| deploy-web | same | pnpm install, `expo export --platform web` with `vars.EXPO_PUBLIC_*`, upload, run `secrets.WEB_DEPLOY_COMMAND` | same |
| migrate | environment | Docker `flyway/flyway:11` with `baselineOnMigrate`, baselineVersion 0, `ignoreMigrationPatterns=*:missing`, `migrate` against `secrets.DATABASE_URL/USER/PASSWORD` | same |
| release-mobile | environment | typecheck, `eas-cli@27.2.0 build --platform all --profile <env>` using `EXPO_TOKEN` | same; `frontend/eas.json` profiles: development, staging (channel staging), production (autoIncrement) |
| rollback | environment, reason, ... | runs `secrets.ROLLBACK_COMMAND` | same |
The backend/web/rollback commands are opaque secrets, so the real hosting provider is unknown from the repo (TODO: confirm; Railway/Vercel MCPs exist in the tooling but nothing in the repo references them). The audit inputs (`actor_id`, `execution_id`) are produced by the app's Super Admin control plane, which dispatches these workflows through `AUTOMATION_GITHUB_TOKEN`.

Migrations: 41 files in `backend/src/main/resources/db/migration` (V2..V42, numbering has gaps, e.g. no V29 seen; V1 absent as baseline is version 0). The deployed backend also runs Flyway on startup, so a backend deploy and the migrate workflow can both apply migrations (double path). Migrations are forward-only; there are no down scripts.

Rollback reality: app rollback = opaque `ROLLBACK_COMMAND`; no documented procedure, no health verification step, no smoke test after any deploy; DB rollback is not possible via tooling (restore from Supabase backup/PITR, TODO: confirm plan tier). Mobile: EAS channel republish (not automated).

## 4. Environments
| Env | URL | Account/region | Mechanism | Approval |
|---|---|---|---|---|
| local | localhost:8080 (API), Expo dev server | developer machine | `pnpm dev:*` | none |
| Supabase `manabandhu` (shared) | https://lpzaioyurvgdysdfktzc.supabase.co (ref from `scripts/dev-backend.mjs`; TODO: confirm) | TODO region | migrate.yml / backend startup Flyway | user |
| GitHub Environments (names TODO: confirm, e.g. staging/production) | via `vars.EXPO_PUBLIC_API_URL` | TODO | deploy-backend / deploy-web / release-mobile / rollback | user + required reviewers |
Local dev and local sandbox share the hosted DB, so there is effectively no isolated dev data tier.

## 5. Observability
- Backend: Spring Boot Actuator with `health` (liveness/readiness probes enabled), `info`, `metrics` exposed; public readiness `GET /api/v1/health`.
- Missing: no APM/error tracking (no Sentry/OTel/Micrometer registry in pom), no log shipping, no dashboards/alarms/SLOs, no uptime check, no frontend crash reporting, no deploy markers. Supabase dashboard logs are the only likely source (TODO: confirm).

## 6. Secrets handling
`backend/.env` is git-ignored; `.env.example` has names only. `verify:secrets` scans in CI. Deploy secrets live in GitHub Environment secrets. Sensitive names to keep out of logs: `DATABASE_PASSWORD`, `SUPABASE_SERVICE_ROLE_KEY`, `AUTOMATION_GITHUB_TOKEN`, `EXPO_ACCESS_TOKEN`, `EXPO_TOKEN`. `sh -c "$SECRET_COMMAND"` means anyone able to edit environment secrets can run arbitrary commands in the runner.

## 7. Risks
1. Local backend runs hit the shared production-grade Supabase DB (no dev/staging DB).
2. Deploy/rollback logic is hidden in secrets; not reviewable, versioned or testable.
3. No post-deploy health/smoke verification and no automatic rollback trigger.
4. Dual migration paths (startup Flyway + migrate workflow) with `ignoreMigrationPatterns=*:missing` and baselineOnMigrate; forward-only migrations with no backup gate.
5. Node 24 locally vs 22 in CI/EAS; `mvn` on PATH uses JDK 24.
6. No IaC at all (no Terraform/Helm/Dockerfile); hosting config is manual and undocumented.
7. No monitoring or alerting.
8. Path-filtered CI may skip required checks (TODO: confirm).

## 8. Top 5 improvements
1. Introduce a separate dev/staging Supabase project (or local Supabase via `supabase start`) and point local runs at it.
2. Replace secret-command deploys with explicit, versioned steps for the real provider, plus a post-deploy health check (`/api/v1/health`, readiness probe) and a documented rollback job.
3. Single migration path: run `migrate` before deploy, disable startup Flyway in prod; add pre-migration backup/PITR check and a migration lint/dry-run (`flyway validate`/`info`) in CI.
4. Add observability: Micrometer/OTel + error tracking (backend and Expo), uptime check, alerts, deploy markers.
5. Add Dockerfile + docker compose (Postgres/PostGIS + backend) for one-command local, align Node to 22.18 via corepack/`.nvmrc` check in `pnpm dev`, and document environments/branch protection.

## 9. Not verified (no remote access)
GitHub Environments/reviewers, branch protection, Supabase region/plan/backups, hosting provider, real URLs, whether `pnpm install`/tests pass on this machine.
