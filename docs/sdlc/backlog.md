# Product backlog
Product: ManaBandhu (MB-AI)    Last updated: 2026-12-02 (BUG-0001/0002 accepted and done; TD-024, TD-025 added; TD-022 narrowed)    Owner: product-owner

Sources: `onboarding/product-brief.md`, `onboarding/as-is-features.md` (F#, OQ-#), `architecture/tech-debt.md` (TD-#), `onboarding/security-baseline.md` (SEC-#), `onboarding/test-baseline.md`, `onboarding/devops-baseline.md`, `bugs/`, `decisions.md` (D-#).
Consistent with the solution architect's decisions: D-050 local stack is the dev default (ADR-0009), D-052 GraphQL frozen then retired (ADR-0008), D-053 V29 repo-side plan, D-054 Postgres tests via `PG_TEST_URL` (ADR-0010), D-055 i18n ratchet, D-056 in-process rate limiter (ADR-0011), D-057 least-privilege roles (ADR-0012). Technical "how" lives there; this file says what and why.

## Product goal
A newcomer to a US diaspora metro can find a trusted room and a ride, talk to the other person safely, and split costs with flatmates in one app — with moderation working before any member of the public joins (D-003, D-009).

## How to read this
- **Priority:** P1 = blocks safe/testable delivery, security or most other work · P2 = needed for the first (private) beta · P3 = needed before public beta or high value/low size · P4 = after beta.
- **Size:** S = 1, M = 2, L = 4 S-equivalents. Sprint capacity 6.
- **Pair?** yes = risky change (data, authz, infra) → developer pairs with reviewer/architect. **UI?** yes = user-visible, UAT on web.
- **Blocked: USER-ONLY** = cannot start until the user decides; see "Waiting on the user".
- Sprint column is filled by SPRINT-PLAN; "Wave" is the suggested order.

## Epics
| Epic | Outcome | Stories |
|---|---|---|
| E0 Safe local delivery | Any team member can build, verify and test locally and in CI without touching the hosted DB | BUG-0001 (done), BUG-0002 (done), TD-001, TD-025, TD-003, TD-006, TD-002 (repo side), TD-024 |
| E1 Security hardening | API resists abuse and runs with least privilege | TD-009, TD-021, TD-005, TD-010, TD-022, TD-015, TD-023 |
| E2 Beta slice: newcomer housing + rides | Rooms, rides, chat, expenses feel complete and honest for a newcomer | S-001, S-002, S-003, S-010, S-011, S-012, S-013, TD-018 |
| E3 Trust and safety (beta gate) | Admins can act on bad content/users; members can protect themselves | S-004, S-005, S-006, S-007, S-008, S-009 |
| E4 Beta readiness | We can see failures, keep contracts honest and regression-test top flows | TD-007, TD-004, TD-013, TD-016, TD-012, S-014, S-015, TD-011, TD-008 |
| E5 After beta: other modules | Jobs, events, marketplace, community, immigration extras reach beta quality | S-016 … S-026 |
| E6 Waiting on the user | Paid services, legal, personal data, hosted DB | S-027, S-028, TD-019, hosted halves of TD-002/TD-021, U-01 … U-08 |

## Stories
| ID | Title | Epic | Type | Area | Code status | Priority | Size | Depends on | Pair? | UI? | Why / evidence | Wave | Sprint |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| BUG-0001 | `pnpm lint`/`verify` green: format `authz-smoke.mjs` | E0 | bug | tooling | done | P1 | S | — | no | no | **Done 2026-12-02** (G5 accepted; commit `5cf6819`; shipped with BUG-0002 as one S story `stories/bug-0001-0002-verify-green.md`) | A | Sprint 1 |
| BUG-0002 | `verify:design` works in paths with spaces | E0 | bug | tooling | done | P1 | S | — | no | no | **Done 2026-12-02** (G5 accepted; commit `1e57d70`). Follow-up guard = TD-024 | A | Sprint 1 |
| TD-025 | Remove `start-supabase.sh --migrate` (no laptop/sandbox migrations of the hosted DB) | E0 | tech-debt | devops | todo | P1 | S | TD-001 | yes | no | P1: a laptop or sandbox can still apply Flyway migrations to the shared hosted DB (`start-supabase.sh` lines 5–7, 23), against ADR-0009/ADR-0012 and CLAUDE.md. The approved TD-001 design puts this out of scope (02-design R4), so it is **not bundled**: it goes straight after TD-001 (same files and reviewers). Sprint 1 stretch, using the 1 S freed because BUG-0001+0002 shipped as one S; otherwise first in Sprint 2 | A | Sprint 1 (stretch) |
| TD-001 | Offline local stack is the default dev path (local half) | E0 | tech-debt | devops/backend | partial | P1 | M | — | yes | no | P1: today `pnpm dev:backend` reads/writes the shared hosted DB (`scripts/dev-backend.mjs:40`). `scripts/local-dev/start.sh` exists but is optional. Staging-project half is U-03 (staging project approved, D-016; waits for settings). Per D-015 the full local stack is verified end-to-end in CI only (via TD-006) | A | Sprint 1 |
| TD-003 | Remove hosted-project defaults; fail startup when unset (SEC-009) | E0 | tech-debt | backend | todo | P1 | S | TD-001 | yes | no | P1: a misconfigured local run silently trusts production tokens/URL (`application.yml` defaults) | A | Sprint 1 (stretch) |
| TD-006 | Postgres + Flyway + authz-smoke job in CI | E0 | tech-debt | ci/backend | todo | P1 | M | BUG-0001, TD-001 | yes | no | P1: migrations, RLS, PostGIS, `validate` never run anywhere; unblocks every schema story (TD-021, S-002, S-005). D-015: Postgres tests run in GitHub CI only; locally only skip/fail-fast paths. CI push trigger is `main` only today — must add `claude-sdlc` | A | Sprint 1 |
| TD-009 | Rate limiting on writes, uploads, auth-adjacent and public list endpoints (SEC-006) | E1 | tech-debt | backend | todo | P1 | M | — | yes | no | P1: one account can spam posts/chat/reports or exhaust the 10-connection pool. Beta with strangers needs it | B | — |
| TD-021 | Least-privilege DB role for the API; DDL stays with migration role (SEC-007) | E1 | tech-debt | backend/db | todo | P1 | M | TD-001, TD-006 | yes | no | P1: every API bug is a full-DB bug today. Scope = local stack + CI + migration/docs. Applying on hosted DB is U-05 (USER-ONLY) | B | — |
| TD-005 | Freeze GraphQL: ADR-0008, no new ops, depth/complexity limits | E1 | tech-debt | backend | partial | P2 | S | — | no | no | No client uses GraphQL; unlimited query depth is an abuse vector (SEC-006). Architect owns the ADR | B | — |
| TD-010 | Empty CORS default; LAN/`exp://` patterns only in local env (SEC-008) | E1 | tech-debt | backend | todo | P2 | S | TD-001 | no | no | Prod inherits permissive dev origins | B | — |
| TD-022 | Regression-test the admin-only guard on `POST /api/v1/notifications` | E1 | tech-debt | backend | partial | P2 | S | — | yes | no | Code guard already exists (`NotificationsController.create`: `actor.requireAdmin()`, self-targeted). Missing: member → 403 test, `authz-smoke.mjs` check, OpenAPI admin-only note (tech-debt.md TD-022). Endpoint kept | B | — |
| TD-015 | Bounded DB reads (Pageable/Limit instead of in-memory caps) | E1 | tech-debt | backend | todo | P3 | S | — | no | no | `findAll()` in immigration/nearby services; REVIEW.md rule 15 | C | — |
| TD-023 | SHA-pin Actions and Flyway image; `persist-credentials: false` (SEC-010) | E1 | tech-debt | ci | todo | P3 | S | — | no | no | Supply-chain hygiene | D | — |
| S-001 | Beta module flags: show only beta modules; hide placeholders | E2 | feature | foundation | todo | P2 | M | — | no | yes | D-004. Hides out-of-beta modules and honest-but-empty screens (`SavedJobsScreen`, immigration saved/Q&A, assistant) from tabs, Home, Explore, Search, Saved | C | — |
| S-002 | Edit my profile (display name, photo, languages) | E2 | feature | foundation | partial | P2 | M | TD-006 | no | yes | `GET /me` only, no `PATCH /me` (as-is F9). Strangers meeting for rooms/rides need a recognisable name | C | — |
| S-003 | Show member display names instead of "Rider ABCD" | E2 | feature | rides/rooms/chat | partial | P2 | M | S-002 | yes | yes | `rides/MODULE.md`: names are placeholders until public profiles exist. Privacy-sensitive (name + photo only) | C | — |
| TD-018 | Remove hard-coded marketing metrics from content screens (rooms, immigration first) | E2 | tech-debt | rooms/immigration | partial | P2 | M | — | no | yes | Violates "no invented numbers" (CLAUDE.md); security review 2026-10-09 item 3 | C | — |
| S-004 | Admin: hide / remove / restore a room listing with a reason | E3 | feature | admin/rooms | partial | P2 | M | — | yes | yes | D-009 beta gate. Backend `/admin/listings/{id}/moderate` exists, no UI (as-is F24) | C | — |
| S-005 | Admin: cancel / hide a ride offer with a reason; driver and riders notified | E3 | feature | admin/rides | partial | P2 | M | TD-006 | yes | yes | D-009. `AdminRidesController` is list-only (as-is F32) | C | — |
| S-006 | Admin: one report queue incl. room-listing, chat and user reports; resolve with action | E3 | feature | admin/safety | partial | P2 | M | S-004 | yes | yes | Room reports use a separate `/admin/reports/{id}/review` with no UI (as-is F21) | C | — |
| S-007 | Suspended members cannot post, book, list or message (enforced at API) | E3 | feature | admin/auth | partial | P2 | M | — | yes | yes | Admin can set user status (as-is F67); enforcement across modules unverified — confirm then close gaps | C | — |
| S-008 | Block a member from profile, chat, ride or room screens | E3 | feature | safety | partial | P2 | M | S-003 | yes | yes | D-011. `POST /blocked-users` exists but nothing calls it (as-is F63) | C | — |
| S-009 | Trusted contacts: edit and remove | E3 | feature | safety | partial | P3 | M | — | no | yes | Add-only today (`TrustedContactsScreen.tsx:131`) | D | — |
| S-010 | Search tells the truth about its scope; add rides | E2 | feature | foundation | partial | P3 | S | S-001 | no | yes | Placeholder promises "rooms, rides, jobs, people"; searches 4 lists client-side, no rides (as-is F7) | D | — |
| S-011 | Record terms version for Apple/Google sign-ups; re-ask on new version | E2 | feature | auth | partial | P3 | S | — | no | yes | Only email sign-up stores `terms_version` (`manabandhu-auth` skill). Legal text approval is U-04 | D | — |
| S-012 | Women-only rides: make the rider verification path clear (spike + copy) | E2 | spike | rides | partial | P3 | S | — | no | yes | Server 403s unverified riders; how a rider becomes verified is not documented (PQ-11) | D | — |
| S-013 | Immigration content shows source and last-reviewed date | E2 | feature | immigration | partial | P3 | S | — | no | yes | Immigration is read-only in beta; freshness/citations pending (brief) | D | — |
| TD-007 | Request IDs, structured logs, error tracking hooks | E4 | tech-debt | backend/observability | todo | P2 | M | — | no | no | Beta without any error visibility means we learn of bugs from members only | C | — |
| TD-004 | OpenAPI ↔ controller parity check + Redocly lint in CI | E4 | tech-debt | contracts | todo | P2 | M | BUG-0001 | no | no | 165 documented paths vs ~250 mappings; CLAUDE.md already requires lint | C | — |
| TD-013 | Playwright web smoke: sign-in, onboarding, rooms browse/inquire, ride book | E4 | tech-debt | frontend/qa | todo | P2 | M | TD-001 | no | no | No UI tests at all; UAT runs every story, so regression of the beta loop must be automated | B | — |
| TD-016 | Fix docs drift (16 groups/126 screens, ADR 0005, README DB section) | E4 | tech-debt | docs | todo | P3 | S | — | no | no | D-002 | D | — |
| TD-012 | i18n ratchet: no new hard-coded strings | E4 | tech-debt | frontend | todo | P3 | S | BUG-0001 | no | no | Architect recommendation; D-012 scopes translation | D | — |
| S-014 | Hindi/Telugu for sign-in, onboarding and rooms | E4 | feature | i18n | partial | P3 | M | TD-012 | no | yes | D-012; hi/te offered but ~98 screens hardcode English | D | — |
| S-015 | Hindi/Telugu for rides, chat and safety | E4 | feature | i18n | partial | P3 | M | S-014 | no | yes | D-012 | D | — |
| TD-011 | Onboarding progress through the backend; revoke client table access | E4 | tech-debt | onboarding | partial | P3 | M | TD-006 | yes | no | Only client→table path (`modules/onboarding/api.ts`) | D | — |
| TD-008 | ArchUnit test for backend module boundaries | E4 | tech-debt | backend | todo | P3 | S | — | no | no | Graph acyclic today but untested | D | — |
| TD-014 | `src/lib` no longer imports feature modules; single identity type | E4 | tech-debt | frontend | todo | P4 | S | — | no | no | Layer inversion | — | — |
| TD-017 | Split very large UI files when next touched (boy-scout) | E4 | tech-debt | frontend | todo | P4 | M | — | no | no | Do inside S-003/S-004 when touching `RoomDetailScreen`, `RideManageScreen`; no standalone sprint slot | — | — |
| TD-020 | Guard ride-chat purge for multiple instances | E4 | tech-debt | backend | todo | P4 | S | — | no | no | Only matters when scaling out | — | — |
| S-016 | Events list shows upcoming events first (paging fix) | E5 | bug-like | events | partial | P3 | S | — | no | yes | Upcoming events can be missed after one page of past events (`manabandhu-events` skill). Events hidden in beta (D-004) | E | — |
| S-017 | Admin moderation actions: marketplace and jobs | E5 | feature | admin | partial | P3 | M | S-006 | yes | yes | D-009: module leaves the beta-hidden list only once it has moderation actions | E | — |
| S-018 | Admin moderation actions: community and events | E5 | feature | admin | partial | P3 | M | S-006 | yes | yes | as S-017 | E | — |
| S-019 | Organisers can edit and cancel their events | E5 | feature | events | todo | P4 | M | — | no | yes | No backend endpoint (brief) | — | — |
| S-020 | Poster shortlists/rejects job applications | E5 | feature | jobs | partial | P4 | S | — | no | yes | `PATCH /jobs/applications/{id}` has no UI (as-is F35) | — | — |
| S-021 | Saved jobs | E5 | feature | jobs | partial | P4 | M | — | no | yes | Screen exists, no backend (as-is F36) | — | — |
| S-022 | Server-side job filters | E5 | feature | jobs | partial | P4 | M | — | no | yes | Filters apply to loaded pages only | — | — |
| S-023 | Save immigration resources | E5 | feature | immigration | partial | P4 | M | — | no | yes | Placeholder screen (as-is F52) | — | — |
| S-024 | Chat: mute and leave a conversation | E5 | feature | chat | todo | P4 | M | — | no | yes | Brief "no mute/leave" | — | — |
| S-025 | Reporter sees status of reports they filed (rooms) | E5 | feature | rooms/safety | partial | P4 | S | S-006 | no | yes | Backend `/my-reports`, no UI (as-is F21) | — | — |
| S-026 | Rides: "my ratings" view | E5 | feature | rides | partial | P4 | S | — | no | yes | `/my-ratings` has no UI (as-is F29) | — | — |
| S-027 | AI assistant answers with a model and citations | E6 | feature | assistant | partial | P4 | L | U-01 | yes | yes | **Parked** (D-017: hidden for beta; U-01 deferred by user). Hidden via S-001 | — | — |
| S-028 | Privacy-safe product analytics for success metrics (opt-in, aggregate) | E6 | feature | analytics | todo | P3 | M | — | yes | no | Unblocked by D-018 within scope: opt-in, aggregate counts only, no immigration/location detail. After E0/E1 | D | — |
| TD-024 | Guard against `URL.pathname` file-path bugs in scripts; verify runs from a path with spaces | E0 | tech-debt | tooling | todo | P3 | S | — | no | no | Follow-up from BUG-0002 code review CR-1. No remaining offenders today, so low risk; cheap insurance for the CI gate | D | — |
| TD-002 | Repo side: no-op V29 placeholder; drop Flyway `*:missing` (SEC-011) | E0 | tech-debt | db | todo | P2 | S | TD-006 | yes | no | D-053: safe to merge to `claude-sdlc` (local only); makes drift fail fast. **Hosted rollout Blocked: USER-ONLY** (U-05: read hosted V29 row, approve `flyway repair`); must not be deployed before that | B | — |
| TD-019 | Versioned deploy steps, Dockerfile, post-deploy health check | E6 | tech-debt | devops | todo | P2 | L | U-07 | yes | no | **Blocked: USER-ONLY** — hosting provider/cost unknown. `deploy_targets: local` for now | — | — |

### Suggested waves (capacity 6 S-eq per sprint)
| Wave | Theme | Items | Size |
|---|---|---|---|
| A | Safe and testable locally | BUG-0001 + BUG-0002 (done, 1), TD-001, TD-025, TD-006, TD-003 | 7 (TD-025 then TD-003 may slip to B) |
| B | Hardening + regression net | TD-009, TD-021, TD-002 (repo), TD-005, TD-010, TD-022, TD-013 | 10 |
| C | Beta slice + moderation gate | S-001, S-002, S-003, S-004, S-005, S-006, S-007, S-008, TD-018, TD-007, TD-004 | ~22 (≈ 4 sprints) |
| D | Public-beta polish | S-009..S-015, TD-011, TD-012, TD-015, TD-016, TD-008, TD-023, TD-024 | ~17 |
| E | Unlock more modules | S-016, S-017, S-018 | 5 |

## Acceptance-criteria sketches (analyst expands these in 01-requirements.md)
| ID | Sketch |
|---|---|
| BUG-0001 | `pnpm lint` and `pnpm verify` exit 0 on a clean checkout; no behaviour change in `authz-smoke.mjs` |
| BUG-0002 | `pnpm verify:design` passes from a path containing a space; uses `fileURLToPath` like the other verify scripts |
| TD-001 | One documented command starts Postgres+PostGIS, applies `supabase-stub.sql` + V1..V42, starts the backend with Flyway on; `pnpm dev:backend` uses it by default; using the hosted DB needs an explicit opt-in flag and prints a warning; README/CLAUDE.md/hooks updated; works without Docker if local PG is installed |
| TD-003 | Backend refuses to start outside the test/local profile when JWKS/issuer/project URL/DB creds are unset; no hosted project ref in `application.yml` defaults |
| TD-006 | CI job on PRs: Postgres+PostGIS service, all migrations apply, Hibernate `validate` passes, `authz-smoke.mjs` passes; failing migration fails the PR |
| TD-009 | Per-user (authenticated) and per-IP (public) limits on writes, uploads, reports, chat send, GraphQL; 429 with `Retry-After` and standard error shape; limits configurable; tests for limit hit and reset; OpenAPI documents 429 |
| TD-021 | Migration creates an app role with DML on app tables only (no DDL, no `auth`/`storage` admin); backend connects as it locally and in CI; Flyway uses a separate role; smoke suite passes; runbook for applying on hosted DB (user-run) |
| TD-005 | Per D-052: ADR-0008 copied to `docs/architecture/decisions/`; no new ops; root fields `@deprecated`; depth 8 / complexity 200 enforced (test rejects over-limit query); `GRAPHQL_ENABLED` flag; request counter; skill updated. Retirement needs user traffic check |
| TD-002 | Per D-053: no-op V29 placeholder; `*:missing` removed from `application.yml` and `migrate.yml`; TD-006 job proves a fresh DB migrates; story notes "do not deploy before U-05" |
| TD-010 | Default CORS patterns empty; local `.env.example` documents dev patterns |
| TD-022 | (Narrowed 2026-12-02; code guard already exists) Test proves a member gets 403 on `POST /api/v1/notifications`; `authz-smoke.mjs` has the same check; OpenAPI marks the operation admin-only |
| TD-024 | Check fails when `scripts/**` or `packages/*/scripts/**` uses `new URL(…).pathname` / `import.meta.url).pathname` as a file path (must use `fileURLToPath`); `pnpm verify` runs from a checkout path containing a space (CI job or test) |
| TD-025 | `start-supabase.sh` has no `--migrate` flag or Flyway branch; always runs with `SPRING_FLYWAY_ENABLED=false`; `--migrate` prints a "removed — migrations run only via the `migrate` workflow" message and exits non-zero; `--no-migrate` still accepted as a no-op; CLAUDE.md, README and `manabandhu-deployments` skill updated |
| S-001 | One config lists beta modules (D-004); hidden modules absent from tabs, Home widgets, Explore, Search, Saved; a deep link to a hidden route shows an honest "not part of this beta" screen with a way back; `verify:screens` still passes; admin can still see everything |
| S-002 | Member edits display name (2–40 chars), photo, languages; validation errors shown; changes visible on next load; `PATCH /me` in OpenAPI; owner-only (service test + smoke) |
| S-003 | Ride members, room inquiries and chat headers show display name + photo; never email/phone/IDs; falls back to a neutral label if unset; public views keep approximate-location rules |
| TD-018 | No content screen shows a number that is not computed from data or clearly labelled editorial |
| S-004 | Admin sees listing, reason for report(s); can hide, remove or restore with a required reason; owner is notified; hidden/removed listings disappear from public lists/search; action written to audit log |
| S-005 | Admin can hide or cancel a ride with a reason; driver and booked riders notified; ride disappears from search; audit-logged; non-admin gets 403 |
| S-006 | Admin queue lists open reports from rooms, rides, chat, users, safety in one place, newest/most-reported first; resolve with outcome (no action / content removed / user suspended); reporter's report status updates |
| S-007 | Suspended member gets a clear message and 403 on create/book/inquire/message endpoints; reading own data and account export/delete still work; reinstate restores access; tests per module |
| S-008 | "Block" on member surfaces with confirm; blocked pair cannot message, book each other's rides or inquire on each other's rooms; unblock from Safety > Blocked users; the blocked person is not told |
| S-009 | Edit and remove a trusted contact with confirm; errors surfaced |
| S-010 | Search placeholder lists exactly what is searched; rides included; hidden modules excluded (S-001) |
| S-011 | Apple/Google sign-up stores terms version and time; when terms version changes, member must accept before continuing |
| S-012 | Document how verification is granted; women-only ride screens explain the path in plain words; if no path exists, raise a product question before beta |
| S-013 | Each resource/guide shows source link and last-reviewed date; items older than a threshold are labelled "may be out of date"; "not legal advice" stays visible |
| TD-007 | Every request has an `X-Request-Id` (generated or propagated from client) in logs and error bodies; JSON logs; no PII/tokens in logs |
| TD-004 | CI fails when a controller route is missing from OpenAPI or vice versa (allow-list for internal); Redocly lint passes |
| TD-013 | Playwright suite runs against the local stack: sign-in, onboarding, browse rooms + inquire, search + book a ride; runs in CI or nightly |
| TD-016 | PROJECT.md, README, `platform.md`, ADR 0005 match the code (16 groups / 126 screens) |
| TD-012 | Check fails when a changed file adds a new hard-coded user-facing string outside i18n; baseline file for existing ones |
| S-014 / S-015 | Named flows fully translated in hi/te (no English fallback visible); key parity test passes |
| TD-011 | Onboarding progress read/write via backend endpoints; owner RLS exception revoked by a new migration; onboarding still resumes |
| S-016 | Events list starts with the next upcoming event; past events reachable via a separate filter |
| S-017 / S-018 | Same pattern as S-004 for each module; module may then be removed from the beta-hidden list |
| S-027 | Blocked until U-01 is answered |
| S-028 | Blocked until U-06 is answered; must be opt-in, aggregate, no immigration/location detail |

## Already done (verified in code by onboarding)
Email sign-in/sign-up/reset; onboarding wizard; Home/Explore; account export and deletion; media upload; notifications inbox/settings/push registration; rooms browse/map/filter, create/edit/publish/pause, favourites, inquiry → chat; rides search/map, offer/manage, instant booking, participants, ride chat with auto-expiry, ratings, history; jobs browse/post/apply; referrals request/offer/contact; community join/post/comment/react; chat conversations; immigration guides/resources/checklists/FAQ/news; expenses groups/balances/settlements (equal split); events list/create/RSVP; marketplace browse/sell/save/contact/report; utilities nearby/emergency; admin dashboard, user status, report resolve, audit log, automations. Evidence: `onboarding/as-is-features.md` F1–F68 marked "done" (static read + 435 passing unit tests; no UI tests).

## Parked (decided not now — see decisions)
| Item | Decision |
|---|---|
| Rooms bookings / availability / saved searches / listing analytics UI (backend exists) | D-010: park; no UI, no removal |
| Riders creating seat requests (driver approval) | D-008: instant booking is canonical |
| Custom expense splits (exact / %) | D-007: equal split only for beta |
| Members creating communities | D-011: seeded/admin communities for beta |
| New GraphQL operations | TD-005 / architect: frozen |
| Server-side global search | after beta; S-010 covers honesty now |

## Waiting on the user (USER-ONLY — the team will not decide or do these)
| ID | Item | Blocks | Default until answered |
|---|---|---|---|
| U-01 | AI assistant provider, scope and budget (PQ-04, OQ-3) — **answered: defer, hidden for beta (D-017)** | S-027 | Assistant hidden (S-001); backend stub stays |
| U-02 | Rotate/revoke leaked credentials (SEC-001 DB password, SEC-002 GitHub PAT, SEC-003 Maps key) and decide on history purge | any beta | Team never uses these credentials |
| U-03 | Paid separate staging Supabase project (TD-001 staging half, D-051) — **answered: yes (D-016); waiting for connection settings shared privately** | Storage/Realtime UAT (offline gaps per D-050), migration rehearsal, TD-019 | Local stack only; no staging |
| U-04 | Who approves Terms of Service / Privacy Policy text (PQ-05) | any public release | Current text for local testing only |
| U-05 | Anything that writes to / reconciles the hosted DB: V29 row + `flyway repair` (TD-002, OQ-7, D-053), hosted rollout of least-privilege roles (TD-021, D-058) | hosted halves of TD-002 and TD-021 | Dev work never touches the hosted DB |
| U-06 | Whether to collect product analytics (PQ-07 data part) — **answered: opt-in, aggregate only, no immigration/location detail (D-018)** | — | S-028 within that scope |
| U-07 | Hosting provider for backend/web (cost) | TD-019, any deploy | `deploy_targets: local` |
| U-08 | GitHub environment protection (required reviewers, branch rules — SEC-005); auth provider (Apple/Google/SMS) and push (EAS) config in hosted consoles | public beta | Email sign-in only in local testing |

## Open product questions
| ID | Question | Options | Recommended default |
|---|---|---|---|
| PQ-06b | Which metro hosts the first beta? (D-005 decided "one metro") | e.g. a top diaspora hub from `LocationStep` list | User picks; no code depends on it until beta invites |
| PQ-11 | How does a rider become "verified" for women-only rides? | a) existing admin flag; b) ID check (personal data — USER-ONLY); c) hide women-only option in beta | S-012 finds out; if only (b) exists, recommend (c) |
