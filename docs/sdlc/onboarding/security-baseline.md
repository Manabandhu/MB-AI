# Security baseline — ManaBandhu (MB-AI)

Date: 2026-12-01 · Mode: BASELINE (onboarding, nothing fails) · Reviewer: security-reviewer
Branch: `claude-sdlc` (working tree; upstream `main` @ f03359a) · Local only, no remote systems contacted.

## Scope

Whole repository: backend (Spring Boot, 340 Java files), Flyway migrations V1–V42 (71 tables), frontend Supabase
client, `.github/workflows/*` (12) and `dependabot.yml`, `.mcp.json`, `.claude/settings.json` and hooks, committed env
templates (`frontend/.env.example`, `backend/.env.example`, `backend/.env.test`), `docs/auth/SUPABASE_SETUP.md`, and git
history (241 commits).

Not in scope: Supabase dashboard settings, GitHub repository/environment settings, deployment provider configuration
(none of these live in the repo). Findings that depend on them are marked *(unverified)*.

## Scanners

| Scanner | Ran | Result |
|---|---|---|
| `gitleaks 8.29.0 detect --no-git` (working tree) | yes | 0 findings |
| `gitleaks detect` (git history, 234 commits) | yes | 6 findings, see SEC-001..SEC-004 |
| `node scripts/verify-no-secrets.mjs` (`pnpm verify:secrets`) | yes | 1151 tracked files, no credentials |
| `trivy config` (embedded checks, no update) | yes | 0 findings (no Dockerfile/Terraform/K8s in repo) |
| Manual review: SecurityConfig, admin/automation, media, migrations RLS, workflows | yes | below |
| `pnpm audit`, `trivy fs` (vuln DB), OWASP dependency-check, `osv-scanner` | **no** | need network / vuln DB download; not cached. Rely on CI `dependency-review.yml` + Dependabot for now |
| `trufflehog`, `checkov`, `semgrep`, `actionlint`, `zizmor`, `hadolint` | not installed | — |

Secret values are never reproduced here; at most the first 4 characters are shown.

## Security model (as found)

**Authentication.** Supabase Auth issues JWTs; the backend is an OAuth2 resource server
(`backend/src/main/java/com/manabandhu/backend/config/SecurityConfig.java:140-166`) using JWKS with ES256/RS256 only,
timestamp, issuer and audience (`authenticated`) validators. If no JWKS URI is configured the decoder fails closed
(`:145-149`). Stateless sessions, CSRF disabled (bearer tokens only), CORS without credentials (`:168-183`).
Mobile stores the session in `expo-secure-store` (chunked); web uses `localStorage` (`frontend/src/lib/supabase.ts:56-60`).

**Authorization.** Deny by default: an explicit list of public `GET` routes (`SecurityConfig.java:44-99`, no wildcards,
UUID-regex detail aliases), `/api/v1/admin/**` and `/actuator/**` need `ROLE_ADMIN`/`ROLE_SUPER_ADMIN`, everything else
(incl. `/graphql`) needs a valid JWT. Roles come from `app_metadata.roles` (server-writable only in Supabase).
Object-level checks use `Actor.require(authentication).id()` in controllers/services (spot-checked: media, community
GraphQL, admin automation). `AdminAccessPolicy` demo override is honoured only with a localhost issuer
(`admin/AdminAccessPolicy.java:15-36`) — good fail-closed design.

**Data layer / RLS.** The backend connects directly to Postgres as the table owner, so RLS does not constrain it; RLS
is defence-in-depth against the Supabase Data API (PostgREST) using the publishable key. Coverage:
- 71/71 tables created by Flyway have `ENABLE ROW LEVEL SECURITY`.
- `anon`/`authenticated` grants are revoked on all backend-only tables (V1–V15, V18, V31 loop for V28 tables, V35, V39
  for rides/room_inquiries/room_amenities, V41).
- Intentional Data API exposure: `onboarding_steps`/`onboarding_options` public read; `user_onboarding_progress`
  `auth.uid() = user_id` USING + WITH CHECK (V23:52-73); `public.messages` SELECT for conversation participants via
  `SECURITY DEFINER` `is_conversation_participant` with pinned `search_path` (V31:107-150); realtime broadcast channels
  limited to participants.
- Historical gap (V16 write policies that bypassed service rules) was closed in V39 — good.
- Gap: hosted DB has a V29 applied outside the repo (`application.yml:26-28`) whose RLS state cannot be verified here.

**Secrets handling.** Env templates contain placeholders only (`replace…`, `sb_publishable_[redacted]…`, localhost);
`.gitignore` excludes `.env*`; `.claude/settings.json` denies agent reads of `.env` files; `.mcp.json` takes the Supabase
token from env and pins `--read-only` and package versions. Service-role key is backend-only
(`auth/SupabaseAdminClient.java:25-63`, `media/MediaService.java`). CI deploy workflows use environment secrets with
`permissions: contents: read`. **However, git history still contains real credentials (SEC-001..003).**

## Findings

| ID | Severity | Category | Location | Issue | Fix |
|---|---|---|---|---|---|
| SEC-001 | **HIGH** | Secrets (history) | commit `7c17de20` `backend/.env.example:1-3` (2026-08-13) | Hosted Supabase Postgres connection string for the shared project with user `postgres` and a real-looking password (`[redacted]`) committed; later replaced by a placeholder but still in history of a GitHub repo. Anyone with repo read (or a fork/clone) gets direct owner-level DB access, bypassing RLS and the API. | User to rotate the database password in Supabase now (assume compromised), then purge history (`git filter-repo`) or accept exposure after rotation. Verify with Supabase logs for unknown connections. |
| SEC-002 | **HIGH** | Secrets (history) | commit `bae0e50d` `.kilo/kilo.json:30` (2026-08-27) | GitHub fine-grained PAT (`[redacted]`) committed in MCP config; file later removed but remains in history. Scope unknown *(unverified)*; could allow repo writes / workflow dispatch to deploy environments. | User to revoke the PAT in GitHub settings; audit its recent use; purge history. |
| SEC-003 | MEDIUM | Secrets (history) | commit `75c17e0a` `frontend/app.json:22` (2026-09-19) | Google API key (`AIza…`) committed; now moved to env (`frontend/app.config.js:11`). Client map keys are semi-public by nature, but if unrestricted it can be abused for billable Places/Directions calls. | Rotate, or confirm the key is restricted (Android package/SHA-1 or HTTP referrer, Maps SDK only) in Google Cloud. |
| SEC-004 | LOW | Secrets (history) | commit `144b027e` `scripts/integration-auth.mjs:5-6`; commit `bae0e50d` `frontend/.env:3` | `sb_secret_…` and `sb_publishable_…` keys for a local Supabase stack (`127.0.0.1:54321`), plus a publishable key in a committed `.env`. Local CLI keys are low value; publishable keys are public by design. | Confirm the `sb_secret_` key is a local CLI default, not the hosted project's. No further action if so. |
| SEC-005 | MEDIUM | CI/CD deploy protection | `.github/workflows/deploy-backend.yml:3-16`, `deploy-web.yml`, `migrate.yml:3-24`, `rollback.yml`, `release-mobile.yml`; `admin/AutomationService.java:47-57` | Deploy/migrate/rollback are `workflow_dispatch` with a free `environment` input and run the workflow file **from the dispatched ref**. The only in-repo production guard (SUPER_ADMIN + `main`/`v*` ref) lives in the backend; anyone with repo write, or an ADMIN via the API for `staging`/`development` with any branch, can run modified workflow code with that environment's secrets (DB password, deploy commands). Protection depends on GitHub environment rules *(unverified)*. | In GitHub: require reviewers on `production` and restrict deployment branches to `main` and `v*` tags for every environment holding secrets; restrict `staging` similarly. Document it in PROJECT.md. |
| SEC-006 | MEDIUM | App: abuse / DoS | backend-wide (no `RateLimit`/bucket4j/resilience4j in `backend/src/main` or `pom.xml`) | No request throttling on authenticated writes (posts, comments, chat, reports, upload-URL minting, `/graphql`) or public list endpoints. A single account can spam content/notifications or exhaust the 10-connection Hikari pool (`application.yml:9`). Gateway limits *(unverified)*. | Add per-user/IP rate limits (filter or gateway) for writes, uploads and GraphQL; add GraphQL depth/complexity limits (none found). |
| SEC-007 | MEDIUM | Least privilege (DB) | `application.yml:5-7`; history `7c17de20` (`DATABASE_USERNAME=postgres`) | Backend and migrations appear to use the `postgres` owner role on the hosted DB, so every API bug is a full-database bug and RLS never applies. | Create a dedicated app role with DML on app tables only; keep DDL to the migration role. |
| SEC-008 | LOW | CORS config | `application.yml:74` | Default `allowed-origin-patterns` includes LAN ranges, `*.local` and `exp://*`; applies in prod unless the env var is explicitly emptied. Impact limited (no credentials, bearer tokens). | Default to empty; set dev patterns only in local env. |
| SEC-009 | LOW | Secure defaults | `application.yml:5-7, 44, 83, 86` | Defaults fall back to `postgres/postgres` and to the **hosted** project's JWKS/issuer/URL; a mis-configured run silently trusts production tokens. Hosted project ref is public in the repo (not a secret). | Remove hosted defaults; fail startup when unset outside local profile. |
| SEC-010 | LOW | CI supply chain | `.github/workflows/*.yml` (32 `uses:` refs) ; `migrate.yml:20` | Actions pinned to major tags (`@v7`), not SHAs; `flyway/flyway:11` image is a floating tag; `actions/checkout` keeps persisted credentials. Mitigated by `contents: read` and Dependabot for actions. | Pin actions to SHAs (Dependabot updates them), pin the Flyway image digest, set `persist-credentials: false`. |
| SEC-011 | LOW | Migration integrity | `application.yml:24-28`; `migrate.yml:20` | `baselineOnMigrate` + `ignoreMigrationPatterns='*:missing'` tolerate out-of-repo migrations (hosted V29) so schema/RLS drift is invisible. | Bring V29 into the repo (or document it) and drop `*:missing` once aligned. |
| SEC-012 | LOW | Session storage (web) | `frontend/src/lib/supabase.ts:56-60` | Web sessions (incl. refresh token) in `localStorage`; any XSS gives account takeover. No XSS sink found (`dangerouslySetInnerHTML`/`eval` absent in `frontend/src`). | Keep a strict CSP on the web host; consider short refresh-token lifetime. |
| SEC-013 | INFO | Positive controls | see Security model | Fail-closed JWT decoder, explicit public route list, admin demo override tied to localhost issuer, upload paths scoped to `actor.id()/UUID` with bucket allow-list and size/type limits (`media/MediaService.java:58-133`), no SQL string concatenation found in 46 query sites, page size capped (500), GraphiQL off by default, CodeQL + dependency review + Dependabot (npm, maven, actions) + `verify:secrets` in CI. | Keep. |

## Data protection / PII

Data handled: profiles, phone/email (Supabase Auth), location (rides, rooms, GPS nearby), chat messages, trusted
contacts and safety reports, immigration checklists, expense records, device push tokens. Classification is not stated
in PROJECT.md — recommend adding one (this is personal data incl. location and safety information).
- In transit: Supabase JDBC with `sslmode=require` (seen in history); TLS on the web host *(unverified)*.
- At rest: Supabase-managed encryption *(unverified)*; `documents` bucket private, other buckets public-read
  (`MediaService.java:90-91`) — ensure no ID documents go to public buckets.
- Logging: no PII/token patterns in `log.*` calls found by grep; automation logs actor id and ref only.
- Retention: ride chats purged by `purge_expired_ride_chats()`; account deletion path exists (V36, `AccountService`).
  No general retention policy documented.
- Non-prod: `.claude/hooks/session-start.sh` and PROJECT.md state agent/dev sessions run against the **shared hosted**
  Supabase DB, so real user data may be visible in development — conflicts with "no real PII in artifacts"; see backlog.

## Compliance notes

No formal regime named in PROJECT.md. Mapping to NIST 800-53 for reference: AC-3/AC-6 (SEC-005, SEC-007), IA-5
(SEC-001..003 credential exposure), SC-5 (SEC-006), CM-2/CM-3 (SEC-010, SEC-011), SC-8/SC-28 (TLS/at-rest, unverified).
App-store privacy requirements (account deletion URL, privacy policy) are documented in `docs/auth/SUPABASE_SETUP.md`.

## Top 5 recommended backlog items

1. **Rotate exposed credentials** (SEC-001 DB password, SEC-002 GitHub PAT, SEC-003 Maps key) — user action in
   Supabase/GitHub/Google consoles; then decide on history purge. Highest priority.
2. **Lock GitHub environments** (SEC-005): required reviewers + deployment-branch rules for production/staging; record
   the settings in PROJECT.md.
3. **Rate limiting + GraphQL limits** (SEC-006).
4. **Dedicated least-privilege DB role for the API** and separate migration role (SEC-007), plus import/document hosted
   V29 (SEC-011).
5. **Secure-by-default config and CI hardening**: remove hosted/`postgres` defaults and permissive CORS defaults
   (SEC-008/009); SHA-pin actions and the Flyway image (SEC-010); run a dependency CVE scan (`pnpm audit`, OWASP
   dependency-check or `trivy fs`) once network access is approved.
