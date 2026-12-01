# ManaBandhu

ManaBandhu is an adaptive community platform built as a governed monorepo. Its current Expo client targets native phones, tablets, foldables, mobile/tablet browsers, and desktop web. Watch and TV shells are explicit future boundaries, not active runtimes.

## Stack

- Mobile: Expo SDK 57, React Native 0.86, React 19.2, Expo Router 57, TypeScript 6.0
- UI and client data: Tamagui, TanStack Query, Zod, Zustand, React Hook Form
- Authentication: Supabase Auth with sessions stored in Expo Secure Store
- Backend: Java 25, Spring Boot 4.1.0, Spring Security, Spring Data JPA
- APIs: versioned REST under `/api/v1` and GraphQL at `/graphql`
- Database: Supabase Postgres 17 with Flyway migrations
- Quality: pnpm workspaces, Biome, TypeScript strict mode, Maven tests
- Operations: role-gated Super Admin control plane and protected GitHub Actions workflows

## Repository layout

- `frontend`: the Expo workspace (`frontend/src/app` routes, `frontend/src/modules/<feature>` business capabilities,
  `frontend/src/modules/shared/ui` shared primitives)
- `backend`: Spring Boot REST + GraphQL API, package-by-feature under `com.manabandhu.backend`, cross-cutting helpers in
  `com.manabandhu.backend.common`
- `packages/core`: platform-free TypeScript shared by every client (HTTP client, formatters, module metadata)
- `packages/design-system`: cross-platform tokens and adaptive breakpoints
- `packages/api-contracts`: canonical OpenAPI, GraphQL, and AsyncAPI contracts
- `scripts`: verification, review, and local-dev tooling
- `.github/workflows`: CI pipelines and audited deploy/migrate/release workflows

Architecture is documented in `docs/architecture/platform.md` and its ADRs.

The canonical screen inventory is `frontend/src/modules/screen-catalog.ts`. It currently defines 102 unique screens across 14 product groups without treating planned routes as completed UI.

## AI maintenance skills

Every governed module has a repo-local skill under `.codex/skills`. Root `AGENTS.md` tells AI agents which skill to load. Any behavioral, dependency, contract, path, or invariant change must update the matching `SKILL.md` in the same commit.

`pnpm verify:skills` enforces that coupling locally and in CI. `pnpm review:commit` checks staged files, while `pnpm review:history` identifies the exact commit that introduced skill drift. `pnpm verify:contracts` ensures the canonical and runtime GraphQL schemas remain identical.

## Requirements

- Node.js 22.18 or newer (see `.nvmrc`)
- Java 25 (see `.tool-versions`)
- pnpm 11.21.0 (see `packageManager` in `package.json`)

Use the Maven wrapper in `backend/mvnw` for backend builds and tests.

## Start the mobile app

Copy the frontend environment template and set `EXPO_PUBLIC_SUPABASE_URL` and
`EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY` for your development project. Set `EXPO_PUBLIC_API_URL` to your backend URL.

```bash
cp frontend/.env.example frontend/.env.local
pnpm install --frozen-lockfile
pnpm dev:frontend
```

For Android emulators, replace `localhost` in `frontend/.env.local` with `10.0.2.2`. For a physical device, use the development machine's LAN address.

## Start the backend

Local and sandbox runs connect straight to the hosted Supabase database; no local PostgreSQL is needed. Copy
`backend/.env.example` to `backend/.env`, set `DATABASE_PASSWORD` (Supabase → Project Settings → Database), then start
the backend. The password must never be committed. Shell environment variables override values from `backend/.env`.

```bash
cp backend/.env.example backend/.env
pnpm dev:backend
```

The development launcher defaults to `SPRING_FLYWAY_ENABLED=false` for the hosted database. If the pooler host
differs for your project, set `SUPABASE_POOLER_HOST`. See [Database changes](#database-changes) for migration behavior.

For production or serverless deployments, prefer Supabase's transaction pooler connection string instead of the direct database host and keep the Hikari pool small.

## Optional: offline database for the security smoke test

The offline stack uses a local PostgreSQL server with PostGIS, the `psql` client, and synthetic authentication.
Start PostgreSQL before running the commands below. The startup script creates and seeds the local database.
Set `PGHOST`, `PGPORT`, `PGUSER`, `PGPASSWORD`, or `LOCAL_DB` as needed for your local database.

```bash
bash scripts/local-dev/start.sh
node scripts/local-dev/authz-smoke.mjs
bash scripts/local-dev/stop.sh
```

Use the synthetic database and auth setup only for local verification.

## API examples

The readiness endpoint is public. Use a Supabase access token for authenticated routes such as `GET /api/v1/me`.

```bash
curl http://localhost:8080/api/v1/health

curl -H "Authorization: Bearer $ACCESS_TOKEN" \
  http://localhost:8080/api/v1/me
```

GraphQL supports `communityPosts` and `createCommunityPost`. Set `GRAPHIQL_ENABLED=true` locally to use `/graphiql`.

## Super Admin automation

The universal `/admin` route dispatches only backend allow-listed operations. Set `AUTOMATION_GITHUB_REPOSITORY=owner/repository` and a narrowly scoped `AUTOMATION_GITHUB_TOKEN` on the backend. Assign `SUPER_ADMIN` through trusted Supabase `app_metadata.roles`; never use user-editable metadata. Configure provider secrets and required reviewers in GitHub Environments before enabling production workflows.

## Contributing

Start feature branches from `codex-sdlc` and target that branch when opening pull requests. After the applicable
checks pass, integrate verified changes into `codex-sdlc`. The repository owner reviews and decides when to
promote the integration branch into `main`.

Run `pnpm review:commit` after staging changes to check the required module skill updates. Run `pnpm verify:contracts`
for API contract changes.

VS Code uses the repository commit editor so an empty commit message is generated from staged areas. Generated and manually entered messages must use Conventional Commits and contain at most 20 words. Examples: `feat(frontend): add community profile module` or `fix(auth): preserve refreshed sessions`.

## Database changes

Flyway migrations live in `backend/src/main/resources/db/migration`. The offline stack and the PostgreSQL smoke
check apply pending migrations to disposable test data. For hosted databases, use the protected `migrate` workflow
or start the deployed backend with Flyway enabled. Both use baseline version `0`.

## Verification

```bash
pnpm lint
pnpm test
pnpm verify
pnpm review:history
```

Pull request checks cover Frontend, Backend, API Contracts, Governance, Dependency Review, Security Analysis,
Workflow Validation, and Authorization Smoke. Path filters limit checks to relevant changes where applicable.
Security Analysis also runs weekly.

