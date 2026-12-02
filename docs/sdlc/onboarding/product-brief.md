# Product brief: ManaBandhu (MB-AI)

Written by: product-owner (Onboarding O1, DISCOVER) · Date: 2026-12-01
Sources: `README.md`, `AGENTS.md`, `CLAUDE.md`, `docs/architecture/**`, `docs/reviews/**`, `frontend/src/modules/screen-catalog.ts`, `frontend/src/modules/*/MODULE.md`, `.codex/skills/*/SKILL.md`, `backend/src/main/resources/db/migration/`, UI copy. Items marked **(assumption)** are inferred, not stated.

## What it is
ManaBandhu ("our friend" in Telugu **(assumption: name meaning)**) is a community "super app" for the South Asian / Desi diaspora living in the US. One app (iOS, Android, tablets, foldables, mobile and desktop web) covers the practical needs of newcomers: rooms and roommates, carpools, jobs and employee referrals, immigration information, shared expenses, events, a local marketplace, community groups and chat. Tagline: "Your community, close to home" (`packages/design-system/src/brand.ts`).

Evidence for the audience: Welcome slides ("Find a room or roommate", "Share the ride", "Grow your career… Visa-friendly", "Belong, wherever you are… Visa help") in `frontend/src/modules/foundation/entry/WelcomeScreen.tsx`; "Key Diaspora Metro Hubs" in `onboarding/components/steps/LocationStep.tsx`; Hindi and Telugu translations (`frontend/src/i18n/hi.ts`, `te.ts`); immigration keywords "opt, stem opt, h1b, green card, uscis, f1"; US sources (uscis.gov, ssa.gov, irs.gov); "Call 911/988" in Safety; event examples "Diwali Mela, Telugu tech mixer"; auth skill note "Broadened community messaging to the wider Desi community… removed brokerage".

## Who uses it (personas)
| Persona | Goal | Key tasks | Evidence |
|---|---|---|---|
| **Newcomer / student** (F-1, OPT, new H-1B) | Settle in a new US city fast and safely | Find a room, carpool from the airport, read visa guides/checklists, join city groups, ask questions | Welcome slides; immigration keywords; onboarding "what brings you here", location, languages |
| **Working professional** | Grow career, help others | Browse/post jobs, request or offer employee referrals, attend networking events | `jobs`, `referrals` modules; event keyword "networking" |
| **Host / lister / seller** | Fill a room, sell or give away items, offer rides | Create/edit listings with photos, manage status (pause, rented, sold), answer inquiries in chat | `rooms/RoomForm`, `marketplace/ListingForm`, `rides/RideOfferScreen` |
| **Flatmate / group member** | Split shared costs fairly | Create expense groups, add expenses, see who owes whom, record settlements | `expenses/MODULE.md` |
| **Organiser** | Run cultural / community events | Create events, see RSVP counts | `events` skill |
| **Moderator / Admin** | Keep the community safe | Review reports, moderate rooms/rides/jobs/events/community, manage users, read audit log | `admin` module (12 screens) |
| **Super Admin / operator** | Operate the platform without infra credentials in the browser | Trigger allow-listed releases, migrations, rollbacks from `/admin` | ADR 0002, `docs/architecture/platform.md` |

## Problems it solves
| Problem | How the product answers it |
|---|---|
| Finding trusted housing without brokers | Member-listed rooms, approximate location for privacy, inquiry → chat with host |
| Getting around without a car / costly airport trips | Ride offers, instant seat booking, cost contribution, ride chat that auto-expires |
| Breaking into the US job market | Community job posts, in-app applications, referral requests/offers with intro chat |
| Confusing immigration information | Curated guides, official-source resources, FAQ, personal checklists, news — "general information, not legal advice" |
| Splitting rent/utilities among flatmates | Expense groups, per-currency balances, settlements |
| Isolation | Communities, posts, events, chat |
| Safety in stranger-to-stranger deals | Reports, blocking, trusted contacts, emergency numbers, admin moderation |

## Value proposition (assumption, derived from copy)
One trusted, culturally familiar app instead of scattered WhatsApp/Facebook groups, Craigslist and Splitwise — with privacy defaults (approximate locations, hidden owner IDs/contact info) and a strict "no invented data" honesty rule (`CLAUDE.md`). No competitor research exists in the repo yet.

## The product groups (catalog vs docs)
`screen-catalog.ts` is the canonical inventory (ADR 0004). Every catalog route has a route file (`pnpm verify:screens`), but ADR 0004 says catalog presence "does not claim that a screen is implemented".

| # | Group | Purpose | Screens in catalog | Maturity (evidence) |
|---|---|---|---|---|
| 1 | Foundation (incl. auth + onboarding) | Splash, welcome, sign-in (email, phone OTP, Apple/Google), 8-step onboarding, Home, Explore, Search, Saved, Profile, Settings, Account & Data, Terms, Privacy | 28 | **Built**; social/SMS providers need Supabase config (`docs/reviews/2026-10-09…`). Legal pages exist (`auth/legal/LegalScreen.tsx`) — content approval unknown |
| 2 | Notifications | Inbox, detail, settings (channels, categories, quiet hours), push | 3 | **Built**; push needs `EAS_PROJECT_ID` |
| 3 | Rooms | Discover (list/map/filters), save, create/edit listing, inquiry | 10 | **Most mature**; `RoomsScreen.tsx` flagged as too large |
| 4 | Rides | Search, map, offer, book, manage, history, rate | 11 | **Mature**; seat-request UI not built (`rides/MODULE.md` "Not yet built") |
| 5 | Jobs | Browse, filter, details, post/edit, apply | 6 | **Built, gaps**: `/jobs/saved` is an honest "not available" screen; filters client-side only |
| 6 | Referrals | Request/offer referrals, contact poster via chat, my referrals | 5 | **Built**; skill status line still says "Partial… pending" (stale vs later entries) |
| 7 | Community | Discover/join communities, posts, comments, reactions | 6 | **Built**; no images/tags |
| 8 | Chat | Conversations, new chat, info, report | 4 | **Built**; no mute/leave |
| 9 | Immigration | Guides, resources, checklists, FAQ, news, USCIS, Q&A | 10 | **Partial**: `/immigration/saved` placeholder; `/questions` redirects to Community/FAQ; freshness/citations pending |
| 10 | Expenses | Groups, add expense (equal split), balances, settlements | 6 | **Built** (equal split only) |
| 11 | Events | Discover, search, create, RSVP, saved, mine | 6 | **Built, gaps**: organisers cannot edit/cancel events; upcoming events can be missed after one page of past events |
| 12 | Marketplace | Browse, sell, edit, save, chat with seller, report | 8 | **Built**; no seller profiles/ratings, newest-first only |
| 13 | Utilities | Package tracking, nearby places, emergency resources | 4 | **Partial**: no real carrier/provider integration, location consent pending |
| 14 | Safety | Safety center, reports, blocked users, trusted contacts | 4 | **Built, gaps**: trusted contacts cannot be edited/removed |
| — | Assistant (AI) | AI chat, history, citations | 3 | **Placeholder**: "not connected to an AI model yet" (`ai-assistant/MODULE.md`) |
| — | Admin | Dashboard, users, reports, per-module moderation, automations, audit log | 12 | **Partial**: lists UI-complete; moderation actions/automation executions partly placeholder (`manabandhu-admin` skill) |

**Count drift:** README/platform.md say "102 screens across 14 groups" (assistant and notifications not counted as groups). The catalog file currently lists **126 screens in 16 groups** (my count of `screen(...)` entries). See PQ-01.

Cross-cutting, not built: analytics (none — `manabandhu-analytics` skill), observability beyond health/actuator, watch/TV surfaces (explicit future, `AGENTS.md`).

## Core capabilities (with evidence)
| Capability | Evidence |
|---|---|
| Email/phone OTP/Apple/Google sign-in, terms acceptance, reset | `frontend/src/app/(auth)/*`, `manabandhu-auth` skill |
| Data-driven onboarding (goals, location, languages, interests, photo, notifications, safety pledge) | `app/onboarding/*`, `V23`, `V33`, `V34` |
| Home widgets per module, Explore launcher, global search, Saved aggregation | `foundation/MODULE.md`, ADR 0006 |
| Room/marketplace listings with up to 10 photos | `RoomForm`, `ListingForm` |
| Ride booking, ratings, ephemeral ride chat (deleted 2 h after completion) | `rides/MODULE.md`, `manabandhu-chat` skill |
| Job applications with status lifecycle | `manabandhu-jobs` skill |
| Referral contact → direct chat | `ReferralContactService` |
| Multi-currency expense balances and settlements | `expenses/MODULE.md`, `expenseMath.ts` |
| Account data export and deletion | `foundation/account/` |
| English, Hindi, Telugu UI | `frontend/src/i18n/` |
| Super Admin automation dispatch to GitHub Actions | ADR 0002 |

## Business rules found in code
| Rule | Where |
|---|---|
| No fake success, sample data or invented numbers shown as user data | `CLAUDE.md`, every module MODULE.md |
| Public room/ride views show approximate location (~1 km / 2 decimals); exact address only to owner/members | `rooms/MODULE.md`, `rides/MODULE.md` |
| Public reads never expose owner/organiser IDs; `mine`/`isOwner` flags instead | jobs, events, referrals, immigration skills |
| Ride booking instant; blocked for driver, members, full/cancelled/departed rides; women-only rides need verified riders (server 403) | `rides/MODULE.md` |
| Ratings only after ride completion; one per pair (409) | `rides/MODULE.md` |
| One live job application per person/job; can't apply to own or closed posting | `manabandhu-jobs` skill |
| Closed referrals read as 404 to non-owners; contact message 20–2000 chars | `manabandhu-referrals` skill |
| Expense amounts in different currencies never summed; members with open balances can't be removed | `expenses/MODULE.md` |
| Immigration content is general information, not legal advice; only admins can mark resources verified | `manabandhu-immigration` skill |
| Marketplace price ≤ 99,999,999.99, 2 decimals; `removed` status moderator-only | `marketplace/MODULE.md` |
| Notifications respect consent, locale, quiet hours, dedupe | `docs/architecture/platform.md` |
| Super Admin role only from trusted `app_metadata`; allow-listed operations only | README, ADR 0002 |

## Constraints
| Area | Constraint |
|---|---|
| Data sensitivity | Immigration status, location, phone numbers, chat, money owed — high-sensitivity personal data. Every table has RLS, `anon`/`authenticated` revoked |
| Compliance | App Store requires privacy policy link; account deletion exists. No formal privacy/legal review found |
| Integrations | Supabase Auth (+ Apple/Google/SMS providers to configure), Google Maps (proxied), Photon/Zippopotam geocoding, Expo push (EAS), GitHub Actions |
| Environments | Local only for this engagement; shared Supabase project `manabandhu` must not be written to; no push/deploy (`docs/sdlc/PROJECT.md`) |
| Platforms | Phone/tablet/foldable/web now; watch/TV later (no runtime deps yet) |
| Security debt | Leaked credentials in git history must be rotated (`docs/reviews/2026-10-09…` open item 1) |

## What looks unfinished
| Item | Where |
|---|---|
| AI assistant has no model; replies are placeholders | `ai-assistant/MODULE.md`, `manabandhu-ai` skill |
| Saved jobs not available | `jobs/screens/SavedJobsScreen.tsx` |
| Saved immigration resources not available (unlinked) | `ImmigrationHomeScreen.tsx:524` |
| Immigration Q&A screen just redirects to Community/FAQ | `manabandhu-immigration` skill |
| Event edit/cancel missing (no backend endpoint) | `manabandhu-events` skill |
| Events list may miss upcoming events (ascending paging) | `manabandhu-events` skill |
| Rider seat-request flow not in UI | `rides/MODULE.md` |
| Trusted contacts: no edit/remove | `safety/MODULE.md` |
| Chat: no mute/leave, no attachments beyond photos **(assumption)** | `chat/MODULE.md` |
| Admin moderation actions / automations partly placeholder | `manabandhu-admin` skill line 93 |
| Utilities: no real carrier tracking or provider integration | `manabandhu-utilities` skill |
| Jobs filters run on loaded pages only (no server filters) | `manabandhu-jobs` skill |
| Member names shown as "Rider ABCD" until public profiles exist | `rides/MODULE.md` |
| Marketplace/community: no seller profiles, ratings, images on posts | module docs |
| Analytics: nothing; success metrics cannot be measured | `manabandhu-analytics` skill |
| Auth providers (Apple/Google/SMS), push, uploads, maps keys need per-env config | security review open item 6 |
| Docs drift: screen counts; README says V1 not applied; skills with stale "Partial" lines; migration V29 exists only in hosted DB | README, `manabandhu-deployments` skill |

## Apparent roadmap / intent
| Signal | Reading |
|---|---|
| Catalog lists full scope; ADR 0004 "implementation proceeds module by module using Stitch references" | Breadth-first scaffold, then depth per module |
| Oct 2026 "Phase 1 correctness" and "Phase 2 visual rebuild" passes across modules | Current focus is honesty, correctness and design consistency, not new features |
| Watch/TV boundaries preserved | Long-term multi-surface ambition |
| AI assistant module + "AI output untrusted until policy/audit checks" | AI help (likely immigration/settling-in Q&A) is a planned differentiator **(assumption)** |
| Super Admin control plane + deploy workflows disabled until secrets/reviewers set | Production launch not yet happened **(assumption)**; hosted Supabase was paused at last review |

**Maturity summary:** late prototype / pre-beta. Broad surface (16 groups, every route present), with real backend APIs, RLS and authorization tests for most modules; core marketplace-style loops (rooms, rides, marketplace, jobs, referrals, expenses, events, chat) work end to end locally. Not yet launch-ready: no analytics, AI placeholder, provider configuration, credential rotation, and several half-built secondary features.

## Open product questions
| ID | Question | Options | Recommended default |
|---|---|---|---|
| PQ-01 | What is the official scope count: 102 screens/14 groups (docs) or 126/16 (catalog)? | a) Update docs to catalog; b) trim catalog | a) Treat catalog as truth, fix docs (cheap, reversible) |
| PQ-02 | Which persona/loop is the launch wedge? | a) Newcomer housing + rides; b) careers (jobs + referrals); c) all modules at once | a) Rooms + Rides are the most mature and match the first welcome slides |
| PQ-03 | Should unfinished placeholders (saved jobs, saved immigration, Q&A, AI assistant) be hidden from navigation until built? | a) Hide; b) keep honest "not available" screens; c) build them | a) Hide behind a flag for launch; build later by priority |
| PQ-04 | AI assistant: which provider, what scope (immigration Q&A? general help?), and budget? | USER-ONLY (spend, data handling) | Defer; keep placeholder hidden |
| PQ-05 | Who approves Terms of Service / Privacy Policy content? | USER-ONLY (legal) | Use for local testing only; user/legal must approve before any release |
| PQ-06 | Launch geography: one metro hub first or nationwide? | a) Single metro; b) several diaspora hubs; c) nationwide | a) Single metro to seed density **(assumption)** |
| PQ-07 | Which success metrics matter (e.g. weekly active members, listings filled, rides completed)? Requires analytics, which handles personal data | USER-ONLY for data handling; product picks metrics | Define 3–5 metrics; add privacy-safe analytics as a TD story |
| PQ-08 | Expenses: is equal split enough, or are custom splits needed for flatmates? | a) Equal only; b) add exact/percentage splits | a) for now; revisit with user feedback |
| PQ-09 | Should riders be able to send seat requests (driver approval) instead of instant booking? | a) Instant only; b) driver-approval option | a) Instant only (simpler, already built) |
| PQ-10 | Is Admin moderation required before any public beta? | a) Yes, finish moderation actions first; b) launch with reports only | a) Yes — stranger-to-stranger features need working moderation |
