# Project profile — ManaBandhu (MB-AI)

## Overview
Adaptive community platform, governed monorepo. Expo client (phones, tablets, foldables, mobile/desktop web) + Spring Boot API. 102 catalogued screens across 14 product groups (`frontend/src/modules/screen-catalog.ts`). Upstream: github.com/Manabandhu/MB-AI (default branch `main`).

## Stack
- Frontend: Expo SDK 57, React Native 0.86, React 19.2, Expo Router, TypeScript 6, Tamagui, TanStack Query, Zod, Zustand, RHF
- Backend: Java 25, Spring Boot 4.1, Spring Security, Data JPA; REST `/api/v1`, GraphQL `/graphql`
- Data/Auth: Supabase Postgres 17 (Flyway), Supabase Auth
- Packages: `packages/core`, `packages/design-system`, `packages/api-contracts`
- Architecture: modular monolith, package-by-feature (`com.manabandhu.backend.<feature>`); authz in services via `Actor`. PostGIS enabled. Flyway V1–V42 in repo (next: V43); V29 exists only in hosted DB (TD-002). No client uses GraphQL (TD-005). Backend tests run on H2, not Postgres (TD-006). See `docs/sdlc/onboarding/architecture-assessment.md`, `docs/sdlc/architecture/tech-debt.md`.

## Commands
- **Node on this machine:** default `node` (/usr/local/bin) is v20 and pnpm 11 refuses it. Prefix commands with `PATH=/opt/homebrew/opt/node@24/bin:$PATH` and use `corepack pnpm` (Node 24.19, nothing installed).
- Install: `corepack enable && pnpm install`
- Dev: `pnpm dev:frontend`, `pnpm dev:backend`
- Lint: `pnpm lint` · Verify all: `pnpm verify` · Test: `pnpm test`
- Backend tests: `./backend/mvnw -f backend/pom.xml test`
- Verified locally: `pnpm install --frozen-lockfile`, `pnpm test:packages` (17), `pnpm --filter @manabandhu/frontend test` (128), backend `./backend/mvnw -f backend/pom.xml test` (290, H2, ~2m40s, no Docker needed). `pnpm lint`/`verify` currently fail (BUG-0001). See onboarding/test-baseline.md.

## Conventions
See `AGENTS.md`, `CLAUDE.md`, `REVIEW.md`. Any behavioral/contract change must update the matching `.codex/skills/**/SKILL.md` in the same commit (`pnpm verify:skills`). Biome formatting, TS strict.

## CI/CD
GitHub Actions: backend-ci, frontend-ci, contracts-ci, quality, security-analysis, dependency-review, workflow-validation, deploy-backend, deploy-web, migrate, release-mobile, rollback.

## Infrastructure
No IaC, Dockerfile or compose in repo. DB: hosted Supabase Postgres 17 (Flyway, 41 migration files V1-V42 with V29 only in the hosted DB, forward-only). Shared by local, sandbox and deployed backend (TD-001). Server-side integrations: Supabase Admin/Storage (service-role key), Google Maps web services, Expo Push, GitHub Actions dispatch. Backend/web hosting provider unknown: deploy and rollback run opaque `BACKEND_DEPLOY_COMMAND` / `WEB_DEPLOY_COMMAND` / `ROLLBACK_COMMAND` GitHub Environment secrets (TODO: confirm provider). Mobile via EAS profiles development/staging/production. Details: `docs/sdlc/onboarding/devops-baseline.md`.

## Environments
| Env | URL | Account/region | Deploy mechanism | Approval |
|---|---|---|---|---|
| local | localhost | — | `pnpm dev:*` | none |
| supabase `manabandhu` (shared) | https://lpzaioyurvgdysdfktzc.supabase.co (TODO: confirm) | TODO region | migrate.yml / direct | **user** |
| prod web/backend (GitHub Environments, names TODO: confirm) | `vars.EXPO_PUBLIC_API_URL` (TODO) | TODO | deploy-web.yml / deploy-backend.yml | **user** |

## Observability
Actuator health (liveness/readiness) + info + metrics; public `GET /api/v1/health`. No APM, error tracking, log shipping, dashboards or alarms (TODO: confirm Supabase logs as only source).

## Security & compliance
Secrets scanner `pnpm verify:secrets`. Supabase Auth. No real PII in artifacts. Shared Supabase project is never written to without user approval.

## Change management
Base branch for the AI team: `claude-sdlc` (branched from `main` on 2026-12-01; user decision). Feature branches `feature/<person-id>/<story-id>-<slug>` (v4; the earlier `feature/bug-0001-0002-verify-green` keeps its name) are cut from and `--no-ff` merged into `claude-sdlc`, which is pushed to origin. Older claude/* branches are not merged. `main` is never pushed by the team.

## Autonomy
level: full
auto_push: all   # push claude-sdlc after each merge; feature/* and ci-probe/* may be pushed for CI-only checks (D-020). main is never pushed.
base_branch: claude-sdlc
deploy_targets: local

## Team settings
- sprint capacity: 6 S-equivalents
- pair on Pair?=yes tasks
- UAT every story
- max_parallel_bench: 2
- wip_limit: 2
- integration_branch: claude-sdlc   # user decision D-001; no develop branch
- auto_deploy_envs: none
- schedule: docs/sdlc/schedule.json (America/Chicago, Mon–Fri 09:00–18:00; confirmed by user, D-022)

## Budget
See `docs/sdlc/budget.json` (no limit, report only).

## Team rules
- Only `claude-sdlc` is pushed to GitHub (user-approved 2026-12-01); nothing else pushed, no remote deploys, no writes to the shared Supabase project without explicit user approval.
- Agents never connect to the hosted Supabase DB (read or write, incl. Supabase MCP/psql); all dev and test work uses the local offline stack (D-050, ADR-0009). Local prerequisite: PostgreSQL ≥17 + PostGIS on localhost — not installed on this machine by user decision D-015; Postgres-backed tests run in GitHub CI only.
- Team ADRs 0008+ are drafted in `docs/sdlc/architecture/adr/` and copied to `docs/architecture/decisions/` (repo convention) in the implementing commit.
