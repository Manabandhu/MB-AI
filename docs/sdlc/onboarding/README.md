# Onboarding summary — ManaBandhu (MB-AI)

Date: 2026-12-01 · Base branch: `claude-sdlc` · Autonomy: full · Push: `claude-sdlc` only

## What the product is
Community super-app for the South Asian diaspora in the US (rooms, rides, jobs, referrals, immigration info, expenses, events, marketplace, community, chat, utilities, safety, admin). Late prototype / pre-beta. → [product-brief.md](product-brief.md)

## Where it stands
| Area | Headline | Doc |
|---|---|---|
| Features | 69 capabilities: 41 done, 24 partial, 4 stub. Catalog has ~126 screens in 16 groups (docs say 102/14). Several backends have no UI (rooms bookings, GraphQL). | [as-is-features.md](as-is-features.md) |
| Architecture | Clean modular monolith: Expo → REST `/api/v1` → Spring services (Actor authz) → JPA → Supabase Postgres + PostGIS. 20 tech-debt items, 6 high. | [architecture-assessment.md](architecture-assessment.md), [../architecture/tech-debt.md](../architecture/tech-debt.md) |
| Tests | Build OK; 435/435 unit tests pass. `pnpm lint`/`verify` fail (BUG-0001); `verify:design` breaks on paths with spaces (BUG-0002). No UI/e2e tests, nothing against real Postgres, no coverage. | [test-baseline.md](test-baseline.md) |
| Security | 0 critical, 2 high: real credentials in git history (DB password, GitHub PAT) + Maps key. No rate limiting; API uses `postgres` owner role. Strong authn/authz and RLS. | [security-baseline.md](security-baseline.md) |
| Delivery | GitHub Actions CI; deploy/rollback via opaque secret commands; one hosted Supabase DB shared by every environment incl. local dev; no observability. | [devops-baseline.md](devops-baseline.md) |

## Top risks
1. One shared hosted DB for local, CI-adjacent and deployed use (TD-001) — dev work can touch real data.
2. Leaked credentials in history (SEC-001/002/003) — need rotation by the owner.
3. Tests never exercise Postgres, Flyway, RLS (TD-006); migration V29 only exists in the hosted DB (TD-002).
4. No observability, opaque deploy/rollback (TD-007, TD-019).

## User goals (kickoff)
Onboard as-is; no budget cap; team works on `claude-sdlc` and pushes it; no other constraints.

## USER-ONLY items (not decided by the team)
- Rotate/revoke leaked credentials (Supabase DB password, GitHub PAT, Google Maps key) and decide on a history purge.
- Any paid service: separate staging Supabase project, AI assistant model provider.
- Legal: who approves Terms of Service / Privacy Policy text.
- Personal data: whether to collect product analytics.
- Anything that writes to the hosted Supabase DB (e.g. reconciling V29).
