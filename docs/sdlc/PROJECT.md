# Project profile — ManaBandhu (MB-AI)

## Overview
Adaptive community platform, governed monorepo. Expo client (phones, tablets, foldables, mobile/desktop web) + Spring Boot API. 102 catalogued screens across 14 product groups (`frontend/src/modules/screen-catalog.ts`). Upstream: github.com/Manabandhu/MB-AI (default branch `main`).

## Stack
- Frontend: Expo SDK 57, React Native 0.86, React 19.2, Expo Router, TypeScript 6, Tamagui, TanStack Query, Zod, Zustand, RHF
- Backend: Java 25, Spring Boot 4.1, Spring Security, Data JPA; REST `/api/v1`, GraphQL `/graphql`
- Data/Auth: Supabase Postgres 17 (Flyway), Supabase Auth
- Packages: `packages/core`, `packages/design-system`, `packages/api-contracts`

## Commands
- Install: `corepack enable && pnpm install`
- Dev: `pnpm dev:frontend`, `pnpm dev:backend`
- Lint: `pnpm lint` · Verify all: `pnpm verify` · Test: `pnpm test`
- Backend tests: `./backend/mvnw -f backend/pom.xml test`

## Conventions
See `AGENTS.md`, `CLAUDE.md`, `REVIEW.md`. Any behavioral/contract change must update the matching `.codex/skills/**/SKILL.md` in the same commit (`pnpm verify:skills`). Biome formatting, TS strict.

## CI/CD
GitHub Actions: backend-ci, frontend-ci, contracts-ci, quality, security-analysis, dependency-review, workflow-validation, deploy-backend, deploy-web, migrate, release-mobile, rollback.

## Infrastructure
No IaC, Dockerfile or compose in repo. DB: hosted Supabase Postgres 17 (Flyway, 41 migrations V2-V42, forward-only). Backend/web hosting provider unknown: deploy and rollback run opaque `BACKEND_DEPLOY_COMMAND` / `WEB_DEPLOY_COMMAND` / `ROLLBACK_COMMAND` GitHub Environment secrets (TODO: confirm provider). Mobile via EAS profiles development/staging/production. Details: `docs/sdlc/onboarding/devops-baseline.md`.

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
Base branch for the AI team: `claude-sdlc` (branched from `main` on 2026-12-01; user decision). Feature branches `feature/<slug>` are cut from and `--no-ff` merged into `claude-sdlc`, which is pushed to origin. Older claude/* branches are not merged. `main` is never pushed by the team.

## Autonomy
level: full
auto_push: all   # base branch is claude-sdlc; push it after each merge. main is never pushed.
base_branch: claude-sdlc
deploy_targets: local

## Team settings
- sprint capacity: 6 S-equivalents
- pair on Pair?=yes tasks
- UAT every story
- max_parallel_bench: 2

## Budget
See `docs/sdlc/budget.json` (no limit, report only).

## Team rules
- Only `claude-sdlc` is pushed to GitHub (user-approved 2026-12-01); nothing else pushed, no remote deploys, no writes to the shared Supabase project without explicit user approval.
