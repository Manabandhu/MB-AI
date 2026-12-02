# PRD: ManaBandhu (MB-AI)
Owner: product-owner   Last updated: 2026-12-01   Status: roadmap only (onboarding). Full PRD sections to follow in BENCH/PRD mode.
Sources: `onboarding/product-brief.md`, `backlog.md`, `decisions.md` (D-002 … D-014).

## Problem (one line)
Newcomers in the US South Asian diaspora piece together housing, rides, costs and community from scattered chat groups and classifieds with little trust or safety.

## Users for the first beta
Newcomer / student (primary), host / lister and driver (supply side), flatmates (expenses), moderator / admin.

## Roadmap
### First-beta goal (MVP)
> A newcomer in one diaspora metro can find a room and a ride, contact the other person safely in chat, and split costs with flatmates — in an honest app (no invented data) that admins can moderate.

| Release | Theme | Scope (backlog) | Exit criteria |
|---|---|---|---|
| **Now — Foundation** | Safe, testable delivery | E0 + E1: BUG-0001, BUG-0002, TD-001 (local stack default), TD-003, TD-006 (Postgres CI), TD-009 (rate limits), TD-021 (least-privilege role), TD-013 (web smoke) | `pnpm verify` green; CI runs migrations + authz smoke on Postgres; no dev path touches the hosted DB by default; 429s on abuse |
| **Private beta (MVP)** | Newcomer housing + rides, moderated | E2 + E3: S-001 (beta module flags), S-002/S-003 (profiles, names), S-004–S-008 (moderation, suspension, blocking), TD-018, TD-007, TD-004 | Beta modules only (D-004); admins can hide/remove rooms and rides, resolve one report queue, suspend; members can block; request IDs in logs; all beta flows pass UAT on web + one native platform |
| **Public beta** | Trust, polish, language | E4: S-009–S-015, TD-011, TD-012, TD-015, TD-016 + user items U-02, U-04, U-07, U-08 resolved | Credentials rotated, legal text approved, hosting chosen, auth providers configured, hi/te for core flows |
| **v1** | More of the community | E5: S-016–S-018 unlock events, marketplace, jobs, community (each only with moderation, D-009); jobs/events gaps | Each unlocked module has moderation actions and UAT pass |
| **Later** | Differentiators | S-027 AI assistant (U-01), S-028 analytics (U-06), rooms bookings (D-010), server search, more metros | User decisions taken |

### Beta module set (D-004)
Visible: foundation (auth, onboarding, home, profile, settings), rooms, rides, chat, notifications, safety, expenses, immigration (read-only content), admin.
Hidden until moderated or built: jobs, referrals, community, events, marketplace, utilities, assistant; placeholder screens (saved jobs, saved immigration, immigration Q&A).

## Success metrics (D-006; measurement blocked on U-06)
| Metric | Target for private beta (assumption) |
|---|---|
| Weekly active members in the beta metro | baseline first 4 weeks, then +10 %/month |
| Room listings that receive ≥ 1 inquiry within 7 days | ≥ 50 % |
| Rides completed with ≥ 1 booked rider | ≥ 30 % of offered rides |
| Median time to resolve a report | < 24 h |
| Members who block or report someone in first 30 days | tracked as a safety signal, no target |
Until the user approves analytics, only aggregate counts already visible to admins from operational tables may be used; no event tracking.

## Out of scope for the first beta
AI assistant, analytics/event tracking, rider seat requests, custom expense splits, rooms bookings/availability, member-created communities, new GraphQL operations, watch/TV, multiple metros.

## Assumptions
- Single-metro seeding beats nationwide launch for a two-sided local marketplace (D-005).
- Email sign-in is enough for private beta; phone/Apple/Google depend on user-configured providers (D-013).
- Expenses are private between flatmates and need no moderation to be in beta.
