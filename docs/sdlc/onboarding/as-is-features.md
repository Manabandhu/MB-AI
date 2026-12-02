# As-is feature inventory
Date: 2026-12-01. Scope: product features only (architecture, tests, security and CI are covered by other agents). Method: static read of `frontend/src/modules/screen-catalog.ts`, `frontend/src/app`, `frontend/src/modules/*/api.ts`, backend controllers and services, Flyway migrations, test file lists. Nothing was executed; "done" means code layers exist end to end and a backend or frontend test file is present, not that tests were run.

Status: done = works end-to-end with tests · partial = some layers exist (said which) · stub = placeholder only · missing = referenced but absent.
Test evidence is given per module; the frontend has 24 pure-logic tests in `frontend/test/*.test.mjs` and no component or screen tests, so "tested" for UI means logic helpers only.

## Catalog overview
- `screen-catalog.ts` has **16 module groups** (foundation incl. auth/onboarding, notifications, rooms, rides, jobs, referrals, community, chat, immigration, expenses, events, marketplace, utilities, safety, assistant, admin) and by my count **126 screens**. `PROJECT.md` says "102 screens across 14 groups". See OQ-1.
- Every catalog route has a file under `frontend/src/app` (enforced by `pnpm verify:screens`). Route files outside the catalog (planned or secondary): `(auth)/choose-login-method`, `(auth)/email-login`, `rides/request`, `rides/[rideId]/participants`, `rides/[rideId]/seat-requests`, the `(tabs)` group (home, explore, chat, community, profile). Not verified: the 35 route files not listed by my glob (alphabetical tail).
- Frontend uses REST only; no `/graphql` call found anywhere in `frontend/src`. Backend GraphQL controllers (community, events, rides, rooms) are therefore backend-only today.
- Backend "screen content" endpoints `GET /api/v1/{foundation,rooms,rides,jobs,referrals,expenses,immigration,marketplace}/screens/{screenId}` serve catalog copy (`common/catalog/*`, `*ContentService`). Only foundation's is called by the frontend (`modules/foundation/shell/api.ts`).

## Features by group

### G1 Foundation, auth and onboarding (28 catalog screens)
| # | Capability | Actor | Status | Evidence | Gaps / notes |
|---|---|---|---|---|---|
| F1 | Splash, welcome | Anyone | done | `app/index.tsx`, `app/welcome.tsx`; `GET /api/v1/foundation/welcome`; `FoundationContentServiceTest` | |
| F2 | Email sign-in/sign-up, forgot/reset password, callback | Visitor | done | `app/(auth)/*`, `modules/auth/screens/*`; Supabase Auth; `frontend/test/authHelpers.test.mjs`; `JwtDecoderValidationTest` | Auth is client-to-Supabase, backend only validates JWT |
| F3 | Phone login + OTP | Visitor | partial | `phone-login.tsx`, `otp-verification.tsx` | `authHelpers.ts:137` returns "sign-in option is not available yet" for unsupported providers; provider config not verifiable from code |
| F4 | Accept terms, Terms, Privacy | User | partial | `accept-terms.tsx`, `terms.tsx`, `privacy.tsx` | No backend persistence of acceptance found (no endpoint, no table) |
| F5 | Onboarding wizard (goals, location, languages, interests, photo, notifications, trust and safety, complete) | New user | done | `app/onboarding/*`, `modules/onboarding/api.ts`; `OnboardingController` `/config,/progress,/step,/complete`; migrations V23, V27, V33, V34; `OnboardingControllerTest` | Only module where frontend reads/writes Supabase directly with owner RLS (per CLAUDE.md) |
| F6 | Home, Explore tabs | User | done | `(tabs)/home.tsx`, `explore.tsx`; `exploreFilters.test.mjs`, `rankModules.test.mjs` | |
| F7 | Global search | User | partial | `modules/foundation/search/SearchScreen.tsx`; `rankSearch.test.mjs` | Client-side only: fetches full lists of rooms, events, marketplace, jobs and filters locally. No rides, community or people despite placeholder text "rooms, rides, jobs, people"; no backend search endpoint |
| F8 | Saved (cross-module) | User | partial | `modules/foundation/saved/SavedScreen.tsx` | Aggregates rooms, rides, events only; marketplace saved lives at `/marketplace/saved`, jobs and immigration saved are empty |
| F9 | Profile, Settings | User | partial | `(tabs)/profile.tsx`, `settings.tsx`; `GET /api/v1/me` | No profile edit endpoint found (no `PATCH /me`) |
| F10 | Account and data: export, delete account | User | done | `settings/account.tsx`; `GET /api/v1/me/export`, `DELETE /api/v1/me`; V36; `AccountServiceTest` | |
| F11 | Media upload (signed URL, delete) | User | done | `modules/shared/hooks/useImageUpload.ts`; `UploadController`; V37; `MediaServiceTest` | |
| F12 | Health check | Ops | done | `HealthController` `/api/v1/health` | No UI (expected) |

### G2 Notifications (3)
| F13 | Inbox, detail, mark read, read-all, unread badge | User | done | `app/notifications*`, `modules/notifications/api.ts`; `NotificationsController`; V13; `NotificationServiceTest`; `unreadBadge.test.mjs` | |
| F14 | Notification settings | User | done | `notifications/settings.tsx`; `/settings` GET/PATCH | |
| F15 | Push device registration and dispatch with retries | System | done | `/devices`, `/devices/remove`; V21, V32, V35; `NotificationDispatchRetryTest`, `pushRoutes.test.mjs` | Provider credentials not verifiable |
| F16 | Create notification (`POST /notifications`) | System/admin | partial | backend endpoint exists | No UI caller; purpose and authorization to confirm |

### G3 Rooms (10)
| F17 | Browse/search/filter listings, map | Seeker | done | `app/rooms*`, `modules/rooms/screens/RoomsScreen.tsx`, `components/RoomsMap.tsx`; `/listings`, `/amenities`; `roomFilters.test.mjs`; `RoomListingServiceTest` | |
| F18 | Create, edit, publish, pause, archive, delete listing; photos | Owner | done | `RoomCreateScreen`, `RoomEditScreen`, `RoomMyListingsScreen`; `RoomsController`; V2, V18, V24, V26 | |
| F19 | Save/favorite listings | Seeker | done | `RoomFavoritesScreen`; `/favorites` | |
| F20 | Inquire about a room (starts chat) | Seeker | done | `RoomInquiryScreen`; `/{id}/inquire`; `RoomInquiryHandshakeTest` | |
| F21 | Report listing | Seeker | partial | frontend `rooms/api.ts:200` calls `/listings/{id}/report`; `/my-reports` | No "my reports" UI; admin review via `/admin/reports/{id}/review` has no UI (admin UI uses `/api/v1/admin/rooms`) |
| F22 | Bookings and availability calendar | Seeker/owner | partial | backend `/bookings`, `/availability`, `/my-bookings`; `RoomBookingServiceTest`, `RoomAvailabilityServiceTest` | No frontend caller or screen (backend-only) |
| F23 | Saved searches, listing analytics | Seeker/owner | partial | backend `/saved-searches`, `/listings/{id}/analytics` | No frontend caller or screen |
| F24 | Rooms moderation | Admin | partial | `/admin/listings/{id}/moderate`; admin list `AdminRoomsScreen` | No moderate action in UI found |

### G4 Rides (11)
| F25 | Search/filter rides, map, route/geocode/autocomplete | Rider | done | `app/rides*`, `RidesScreen`, `mapsApi.ts`; `RideMapsController`; `RideMapsControllerTest`; `rideFormat.test.mjs` | Map provider key not verifiable |
| F26 | Offer a ride; edit, status, re-activate, delete | Driver | done | `RideOfferScreen`, `RideManageScreen`; `RidesController` `/offers*`; V3, V25, V40; `RideOfferServiceTest` | |
| F27 | Book seat / seat requests, approve/decline | Rider/driver | done | `rides/api.ts` bookings and requests; `seat-requests.tsx`, `rides/request.tsx` (uncatalogued); `RideBookingServiceTest`, `RideRequestServiceTest`; `rideBooking.test.mjs` | Two parallel models (bookings vs requests): confirm which is canonical (OQ-4) |
| F28 | Participants, ride chat | Driver/rider | done | `participants.tsx` (uncatalogued); `/offers/{id}/chat`; `RideChatServiceTest` | |
| F29 | Ratings | Rider | done | `RideRateScreen`; `/offers/{id}/ratings`; `RideRatingServiceTest` | `/my-ratings`, `/ratings/{id}` DELETE have no UI |
| F30 | Saved, mine, history | Rider | done | `RideSavedScreen`, `RideMyListingsScreen`, `RideHistoryScreen` | |
| F31 | Seats patch, rides GraphQL | - | partial | `PATCH /offers/{id}/seats`, `RidesGraphqlController` | No frontend caller |
| F32 | Rides moderation | Admin | done | `AdminRidesController`, `AdminRidesScreen`, `AdminRidesControllerTest` | List only |

### G5 Jobs (6)
| F33 | Browse, search, filter, view jobs | Seeker | done | `JobsHomeScreen`, `JobsFiltersScreen`, `JobDetailsScreen`; `/jobs`, `/categories`; `JobPostingServiceTest` | |
| F34 | Post/edit/delete job | Poster | done | `PostJobScreen`; `JobsController`; V6 | |
| F35 | Apply to job; view applicants | Seeker/poster | partial | `jobs/api.ts:59,69`; `JobApplicationServiceTest` | `PATCH /jobs/applications/{id}` (decide application) not called by frontend |
| F36 | Saved jobs | Seeker | stub | `SavedJobsScreen.tsx` header comment: backend has no saved-jobs endpoint; screen shows "Nothing saved" | Screen without backend |

### G6 Referrals (5)
| F37 | Request a referral | Seeker | done | `RequestReferralScreen`, `ReferralsHomeScreen`; `POST /referrals`; V8, V22; `ReferralVisibilityTest` | |
| F38 | Offer a referral | Insider | done | `OfferReferralScreen`; `POST /referrals/offer`; `ReferralContactServiceTest` | |
| F39 | Details, status change, contact | Both | done | `ReferralDetailsScreen`; `/{id}/status`, `/{id}/contact` | `GET /{id}/request`, `/{id}/offer` sub-reads have no UI caller |
| F40 | My referrals | User | partial | `app/referrals/mine.tsx` | Uses `GET /referrals` and `/public`; confirm whether it filters to caller |

### G7 Community (6)
| F41 | Discover, join/leave, joined list | Member | done | `CommunityDiscoverScreen`, `CommunityJoinedScreen`; `/posts/communities*`; V4, V17; `CommunityPostServiceTest` | |
| F42 | Create post, comment, react | Member | done | `CreatePostScreen`, `PostDetailsScreen`; `/posts`, comments, reactions; `communityJobsEvents.test.mjs` | |
| F43 | Create a community | Member | partial | `POST /posts/communities` (backend) | No frontend caller or screen |
| F44 | Community GraphQL | - | partial | `CommunityPostGraphqlController`, test exists | No frontend use |
| F45 | Community moderation | Admin | partial | `AdminCommunityScreen`, `/admin/community` | List only |

### G8 Chat (4)
| F46 | Conversation list, open, send, read state, unread | User | done | `(tabs)/chat.tsx`, `ConversationScreen`; `ChatController`; V14, V28, V42; `ChatReadStateTest`, `MessageServiceTest`; `chatReadState.test.mjs` | Transport is polling or REST (no websocket found; not verified) |
| F47 | New chat, conversation info/participants | User | done | `NewChatScreen`, `ConversationInfoScreen`; `/participants` | |
| F48 | Contact owner (rooms, marketplace, referrals) | User | done | `ContactOwnerServiceTest` | |

### G9 Immigration (10)
| F49 | Guides, news, resources (+detail), checklists, FAQ | User | done | `ImmigrationHomeScreen`, `ResourceDetailScreen`; `ImmigrationController`; V10, V30; `ImmigrationResourceServiceTest`, `ImmigrationChecklistServiceTest` | Editorial content; `POST /resources` has no UI |
| F50 | USCIS | User | partial | `immigration/uscis.tsx` renders `NewsList uscisOnly` | Filtered view of news, no dedicated source |
| F51 | Q&A | User | stub | `AskInCommunity` empty state redirects to Community create-post | No Q&A model |
| F52 | Saved resources | User | stub | `SavedPlaceholder`: "Saving immigration guides is not available yet" | No backend |

### G10 Expenses (6)
| F53 | Groups, members, add expense, splits | User | done | `ExpenseGroupsScreen`, `GroupDetailsScreen`, `AddExpenseScreen`; `ExpensesController`; V9, V28; `ExpenseServiceTest`, `ExpenseGroupServiceTest`, `ExpenseCurrencyTest`; `expenseMath.test.mjs` | Group PATCH/DELETE, `/expenses/{id}`, `/splits` no UI caller |
| F54 | Balances, settlements | User | done | `BalancesScreen`, `SettlementsScreen`; `SettlementServiceTest` | `GET /settlements/{id}` no UI |

### G11 Events (6)
| F55 | List, search, details, create, attend, saved, mine | User | done | `app/events*`, `modules/events/api.ts`; `EventsController`; V5; `EventsServiceTest` | Events GraphQL unused by UI |
| F56 | Events moderation | Admin | partial | `AdminEventsScreen` | List only |

### G12 Marketplace (8)
| F57 | Browse, search, categories, details | Buyer | done | `MarketplaceHomeScreen`, `ListingDetailsScreen`; V7, V41; `marketplaceRules.test.mjs`, `MarketplaceRulesTest` | |
| F58 | Sell, edit, delete, images, mine | Seller | done | `SellItemScreen`, `EditListingScreen`, `MyListingsScreen` | |
| F59 | Save, contact seller, report listing | Buyer | done | favorites, `/contact`, `/report` | Category `POST` has no UI |

### G13 Utilities and Safety
| F60 | Utilities home, nearby, emergency resources | User | done | `Utilities*Screen`; `UtilitiesController`; V12; `safetyUtilities.test.mjs` | Nearby data source (static vs external) not verified |
| F61 | Package tracking | User | partial | `PackageTrackingScreen`; `GET/POST /packages`; `PackageTrackingServiceTest` | Records user-entered packages; no carrier integration found |
| F62 | Safety center, reports list/create | User | partial | `SafetyCenterScreen`, `ReportsScreen`; V11; `SafetyReportServiceTest` | `GET /center` and `/reports/{id}/resolve` no UI caller |
| F63 | Blocked users | User | partial | `BlockedUsersScreen`; list and unblock called | No block action in any frontend module; `POST /blocked-users` unused |
| F64 | Trusted contacts | User | partial | `TrustedContactsScreen` | Add only; edit/remove not available (screen comment) |

### G14 Assistant and Admin
| F65 | AI assistant chat | User | stub | `AssistantScreen`; `AssistantController.sendMessage` returns a hard-coded reply "not connected to an AI model yet"; V15 | No model integration; history and citations screens read real tables, citations will be empty |
| F66 | Assistant history, citations | User | partial | `AssistantHistoryScreen`, `AssistantCitationsScreen`; `AssistantConversationServiceTest` | Data only exists once a model is wired in |
| F67 | Admin: dashboard, users (status), reports resolve, audit log | Admin | done | `app/admin/*`, `modules/admin/api.ts`; `AdminDirectoryController`, `AdminReportsController`; `AdminDirectoryServiceTest`, `AdminAccessPolicyTest`; `adminAccess.test.mjs` | Admin dashboard content to confirm |
| F68 | Admin automations (control plane) | Super admin | done | `AdminAutomationsScreen`; `SuperAdminController`; `AutomationCatalogTest` | Operation list is in code (`AutomationCatalog`) |
| F69 | Admin moderation of rooms/rides/jobs/community/events | Admin | partial | list screens exist | Read-only lists; no remove/approve actions found in frontend `admin/api.ts` |

## Screens without a backend (or with only fallback)
- `/jobs/saved` (no saved-jobs endpoint, `SavedJobsScreen.tsx`)
- `/immigration/saved` (placeholder), `/immigration/questions` (redirect to Community)
- `/search` (client-side filtering across four lists, no search API)
- `/profile` edit, `/accept-terms` persistence (no endpoint found)
- `/assistant` (backend returns canned message, no AI)
- `/safety/trusted-contacts` edit/remove (no endpoints)

## Backend endpoints without UI
- Rooms: bookings, availability, my-bookings, saved-searches, analytics, my-reports, admin review/moderate
- Rides: `/requests/{id}` reads, `/my-requests`, `/my-ratings`, rating delete, `/offers/{id}/seats`
- Jobs: `PATCH /applications/{id}`, `POST /categories`; Marketplace: `POST /categories`
- Community: `POST /posts/communities`; Chat: none notable
- Referrals: `/{id}/request`, `/{id}/offer` GETs
- Expenses: group PATCH/DELETE, expense detail and splits, settlement detail
- Safety: `/center`, `POST /blocked-users`, `/reports/{id}/resolve`
- Immigration: `POST /resources`; Notifications: `POST /notifications`
- All `/screens/{id}` content endpoints except foundation's
- All GraphQL operations (community, events, rides, rooms)

## Planned-only or uncatalogued routes
`(auth)/choose-login-method`, `(auth)/email-login`, `rides/request`, `rides/[rideId]/participants`, `rides/[rideId]/seat-requests` exist as files but are not in the catalog.
No "planned" marker, feature flag or `NotImplemented` was found in TS/Java/SQL; planned state is expressed as empty-state copy (see stubs above).

## Business rules found in code (selected, for confirmation)
- Rides statuses stored lowercase (`active`, `in_progress`) (CLAUDE.md; `rideFormat.test.mjs`).
- One pending ride request per user per offer (V40, `RideRequestServiceTest`).
- Marketplace has posting rules and reports (V41, `MarketplaceRulesTest`).
- Referral and immigration resource visibility rules (`ReferralVisibilityTest`, `ImmigrationResourceVisibilityTest`).
- Account deletion cascades via FK (V36); storage bucket size/type limits (V37).

## Roles and permissions
- User (authenticated): everything above except admin. Anonymous: welcome, auth, public referrals (`/referrals/public`), likely public reads (see `SecurityConfig`, owned by the security agent).
- Admin: `/api/v1/admin/*`, rooms admin endpoints (`AdminAccessPolicy`). Super admin: automations (`SuperAdminController`). A local-stub demo override exists in `AdminAccessPolicy`.

## Data entities
Tables by migration: community_posts (V1), rooms (V2, V18, V24, V26), rides (V3, V25), communities/comments/reactions (V4), events (V5), jobs (V6), marketplace (V7, V41), referrals (V8, V22), expenses/settlements (V9, V28), immigration (V10, V30), safety (V11), utilities (V12), notifications and dispatch (V13, V21, V32, V35), chat (V14, V28, V42), assistant (V15), onboarding config (V23, V27, V33, V34). Migrations V1 to V42 with V29 absent (gap, check whether intentional).

## Integrations
Supabase Auth and Postgres/Storage; Supabase PostGIS (V20, V38); maps route/geocode/autocomplete via `RideMapsController` (external provider not verified); push notifications (provider not verified); `SupabaseAdminClient` for account deletion. No AI model, no carrier tracking.

## Unfinished work markers
No TODO/FIXME/HACK found in source. Equivalent markers are code comments and empty states: `SavedJobsScreen.tsx`, `SavedPlaceholder` (immigration), `TrustedContactsScreen.tsx:131`, `AssistantController.java:50`, `authHelpers.ts:137`.

## Inferred requirements (assumptions)
- A1: Assistant should answer with an AI model and citations (schema V15 and citations screen imply it).
- A2: Rooms bookings and availability are intended features (full backend, tests, no UI).
- A3: Saved jobs and saved immigration resources are wanted (screens catalogued).
- A4: Admin moderation should allow actions, not just listing.

## Open questions
| ID | Question | Options | Recommended default |
|---|---|---|---|
| OQ-1 | Catalog has 16 groups and about 126 screens; brief and PROJECT.md say 14 groups and 102 screens. Which grouping is canonical? | (a) 16 catalog modules; (b) merge auth into foundation and drop admin and assistant (14); (c) other | Use the 16 catalog modules as-is; update PROJECT.md |
| OQ-2 | Rooms bookings/availability/saved searches/analytics: build UI, or remove backend? | build UI; park; remove | Park and add to backlog as a candidate story |
| OQ-3 | Assistant: which model/provider and scope for first release? | wire a model; keep disabled and hide the tab | Keep stub, hide from navigation until decided |
| OQ-4 | Rides: bookings vs seat requests, which is the canonical flow? | bookings; requests; both | Confirm with product owner before changing |
| OQ-5 | Admin moderation: which actions are required (remove, approve, suspend)? | list only; actions per module | Actions per module, prioritised by report volume |
| OQ-6 | Missing screens: profile edit, block-user action, create-community. Needed? | add; drop endpoints | Add block action first (safety) |
| OQ-7 | V29 is absent from migrations; intentional? | confirm | Confirm with owner |
