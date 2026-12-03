---
name: manabandhu-api-contracts
description: Maintain ManaBandhu's canonical OpenAPI, GraphQL, and AsyncAPI contracts and their consumers. Use when adding or changing endpoints, fields, operations, events, generated clients, compatibility rules, pagination, errors, or API versions.
---

# API contracts

1. Change the canonical artifact in `packages/api-contracts` before implementation.
2. Treat schemas as public compatibility boundaries across mobile, web, future watch/TV, backend, workers, and partners.
3. Prefer additive changes. Version breaking REST paths, GraphQL behavior, and event names explicitly.
4. Specify authentication, authorization expectations, validation, nullability, limits, errors, pagination, and idempotency.
5. Keep `packages/api-contracts/graphql/schema.graphqls` byte-identical to the backend runtime schema.
6. The Super Admin REST surface is `/api/v1/admin/automations`; changes require synchronized frontend types and backend records plus explicit 401, 403, confirmation, provider failure, and temporary public-admin override documentation.
7. Public demo content is exposed through additive REST endpoints under `/api/v1/foundation`, `/api/v1/notifications`, `/api/v1/rooms`, and `/api/v1/rides`; it must not require authentication or expose user data.
 8. Run `pnpm verify:contracts`, then validate every affected producer and consumer.
  9. Covered modules: community, rooms, rides, jobs, events, expenses, marketplace, referrals, immigration, safety, utilities, notifications, chat, ai, foundation, admin, auth.

- Day 01: added `GET /me` identity endpoint to the REST OpenAPI contract with `Identity` schema (`id`, `email`, `fullName`, `role`); documented that role is derived from trusted `app_metadata.roles` and the endpoint requires a verified JWT; added references to the backend `IdentityController`.
  10. Update this skill when contract locations, generators, compatibility policy, or validation commands change.
- Ride contract enums are aligned: offers use `draft`, `active`, `in_progress`, `completed`, `cancelled` (stored lowercase; clients compare case-insensitively); requests use `pending`, `accepted`, `rejected`, `withdrawn`; participants use `DRIVER`/`RIDER`; bookings use `pending`/`confirmed`/`cancelled`; ratings enforce 1-5 with optional comment.

- Day 01: added `GET /me` identity endpoint to the REST OpenAPI contract with `Identity` schema (`id`, `email`, `fullName`, `role`); documented that role is derived from trusted `app_metadata.roles` and the endpoint requires a verified JWT; added references to the backend `IdentityController`.
- Security & correctness hardening (2026-10): `rest/openapi.yaml` was invalid YAML (mis-indented `Health` schema) and now validates with `npx @redocly/cli@1.34.5 lint` (0 errors; style warnings remain). Uses OpenAPI 3.1 null types (`type: [string, 'null']`), every operation has a `summary`, and new endpoints are documented (expenses groups/members/expenses/balances/settlements, community join/leave, ride bookmarks/booking status/maps proxy, referrals public/offer, notification settings, immigration resource detail, admin directory/audit log). Ride offer statuses are stored lowercase (`draft|active|in_progress|completed|cancelled`).
- Notifications inbox (2026-10 review): `GET /notifications/inbox` is authenticated and returns `NotificationInbox` (`items` of `NotificationInboxItem`: `id`, `title`, `body`, `meta`, `read`, `route`, `createdAt`) instead of public demo `CatalogScreenContent`. `pnpm verify:routes` checks frontend `apiFetch` paths against backend mappings.
- `NotificationInboxItem` requires `id`, `title`, `body`, `meta` (notification type), `read`, `createdAt`; only `route` is nullable. `scripts/verify-api-routes.mjs` also reads `@RequestMapping(value|path = ...)` base paths and reports how many `apiFetch` calls build their path dynamically (not statically checkable).
- P0 hardening (2026-10-10): `GET /immigration/checklists` is authenticated and returns only the caller's checklists (documents `401`).
- P0 hardening (2026-10-10): documented `GET /referrals/{referralId}/request` and `/offer` (visibility rule, 401/404); `/referrals/public` lists open referrals only. Quoted two notification descriptions that contained commas, which broke the Redocly lint (0 errors again).
- P0 hardening (2026-10-10): GraphQL `savedRoomListings` returns the caller's favorites (login required), `createRoomListing` creates a validated draft, and `roomListings` returns at most 100 active listings. No schema shape changed.
- P0 hardening (2026-10-10): `GET /events/saved` is authenticated and caller-scoped (401 documented); `POST /events` and `POST /events/{eventId}/attendance` document their 400s. GraphQL `savedEvents` requires a login; `events` returns at most 100.
- P0 hardening (2026-10-10): `POST /expenses/groups/{groupId}/settlements` documents server-decided status and the 409, and `PATCH /expenses/settlements/{settlementId}` (confirm/cancel transitions) is documented. `settledAt` is no longer accepted from clients.
- Notifications (2026-10-11):
  - Paged `GET /notifications/inbox` with `unreadCount`.
  - `GET /notifications/{id}` has no side effect.
  - `POST /notifications/read-all`.
  - `POST /notifications/devices` and `/devices/remove`.
  - The settings description covers quiet hours and the 400.
  - `NotificationPreference` is `{channel, enabled}`.
- Account (2026-10-11): `GET /me/export` and `DELETE /me` (401 `reauth_required`, 502, 503) are documented under the existing `/me` path.
- Media (2026-10-11): `POST /media/upload-url` (bucket, contentType, size → ticket with publicUrl) and `POST /media/delete` documented.
- Event attendance `status` enum is now the real lowercase set (`going|interested|maybe|saved|not_going`), matching the 400 description.
- `GET /events?upcoming=true` filters out ended events before pagination and keeps in-progress events. The flag defaults to false and composes with the existing text filter `q`.
- `/immigration/resources` documents the view (no `ownerId`, `mine`) and visibility rule.
- Rooms (2026-10-11): the rooms section was rewritten from `RoomsController`. Real paths only (`/rooms/listings…`, `/favorites`, PATCH publish/pause/archive, short `/{listingId}` aliases with `…ShortPath` operationIds). Lowercase status enums (`RoomListingStatus` includes `rented`), preference enums from `RoomInputRules`. Public `RoomListing` has no `ownerId`/`exactAddress` and adds `isOwner`, `coverImageUrl`, rounded coordinates. Shared `ApiError` body and `BadRequest`/`NotOwner`/`ModeratorRequired`/`NotFound`/`InvalidTransition` responses. GraphQL `RoomListing.ownerId` is nullable, with `isOwner: Boolean!` and a nullable `broadLocation`.
- Rides (2026-10-11): the rides section was rewritten from `RidesController`/`RideMapsController` (real `/rides/offers…` paths and short aliases, lowercase enums, `RideOfferView` with member-only `driverId`/`conversationId`/`routePolyline`, `RideRatingView` without ids, no status or chat fields on the edit input, maps 429). GraphQL `RideOffer.driverId` is nullable with `isDriver: Boolean!`; `RideRating.raterId/rateeId` are nullable and always null.
- Marketplace (2026-10-11): the `/marketplace/*` section was added from `MarketplaceController` (14 paths): `ListingView` without `ownerId` (adds `isMine`, `savedByViewer`, `coverImageUrl`), server-side search with `ListingPage`, `/listings/mine`, `/favorites/listings`, `/contact`, `/report`, owner and moderator status rules, the 10-photo cap.
- Paged responses (2026-10-12): every Spring page response is a `PagedModel` (`{ content, page: PageMetadata }`). `RoomListingPage`, `RideOfferPage` and `ListingPage` now use the shared `PageMetadata` schema (`size`, `number`, `totalElements`, `totalPages`) instead of the flat `PageImpl` fields; `GET /events` returns the new `EventPage` (it was wrongly documented as an array) and `GET /events/search` is documented. `GET /jobs` is a page too but the jobs paths are not in the contract yet. Clients derive the last page as `page.number + 1 >= page.totalPages`.
- Chat (2026-10-12): `Conversation` now documents all four types (`DIRECT`, `GROUP`, `ROOM_INQUIRY`, `RIDE_TEMP`), nullable `title`/`lastMessageAt`, `lastMessage`, and the caller's `unreadCount`. Added `POST /chat/conversations/{id}/read` (`markConversationRead`, optional `MarkConversationReadInput { messageId }`, returns `ConversationReadState`) and the shared `ChatParticipantsOnly` 403 response. Chat is still REST-only (no GraphQL types).
- Community posts (2026-10-14): `openapi.yaml` adds `PostView`, `CommentView`, `GET /posts/{postId}`, `GET /posts/communities/{communityId}/posts`, `DELETE /posts/{postId}/reactions`, the reaction type enum, and 400/401/404 responses on post/comment/reaction writes. GraphQL is unchanged (entities).
- Review fixes (2026-10-14): `PostView`/`CommentView` lose `ownerId`/`authorId` and gain `mine`; `ReactionCount` for `GET /posts/{id}/reactions`; 403 on `POST /posts` for non-members; feeds documented as newest 100. Added `PATCH`/`DELETE /jobs/{jobId}` with `UpdateJobPostingInput` (blank clears, `clearSalary`, status open|closed) and `POST /referrals/{referralId}/contact`.
- Review fixes (2026-10-14, round 2): `Event` drops `organizerId` and requires `mine`; the `PATCH /jobs/{jobId}` response notes postings carry `mine`, not `ownerId`; `GET /referrals/public` documents null `ownerId`. GraphQL (both copies): `CommunityPost.ownerId`, `PostComment.authorId`, `PostReaction.userId` and `Event.organizerId` are nullable and always null, `Event.mine: Boolean!` was added, and `postReactions` is documented as the newest 200.
- Controller sync (2026-10-14): `CreatePostInput` requires `communityId`; `GET /posts/communities` and the new `GET /posts/communities/{communityId}` return `CommunityView` (`isJoined`, `image`, `slug`, `metroArea`, no owner id) and `Community` gains the database-managed fields; join/leave document 401/404. Immigration resource reads return `ImmigrationResourceView`. Assistant paths match `AssistantController` (`GET`/`POST /assistant/messages`, `/history`, `/citations`; the per-conversation POST, `/stream` and citation POST are gone, as is `CreateAssistantCitationInput`). Added `GET /admin/users/{id}`, typed admin directory lists (`AdminUser`, `AdminRoom`, `AdminJob`, `AdminEvent`, `AdminCommunityPost`, `AuditLogEntry`) with 401 and the new `AdminRequired` 403, `GET /expenses/groups/{groupId}/settlements`, `Expense`/`Settlement` schemas, expense `description`/`splitType` and settlement `currency`, `CreateReferralOfferInput`/`Referral`/`ReferralView`, `NotificationSettings` (`{preferences}`), and 401 on `POST /media/delete`. `AutomationExecution.requestedAt` is now `acceptedAt`; `Notification` allows the serialized `dispatched`/`dispatchedAt`/`dispatchAttempts` and the full type enum.
- Contract cleanup (2026-10-30): `ApiError` now documents the problem+json body every error uses (`type`, `title`, `status`, `detail`, plus `error` and `message`). Removed `GET /notifications` (list), `/notifications/preferences` and the `NotificationPreference`/`SetPreferenceRequest` schemas.
- Schema names (2026-11-02): `CreateNotificationRequest`→`CreateNotificationInput`, `CreateConversationRequest`→`CreateAssistantConversationInput` (chat already has `CreateConversationInput`), matching the Java records and the `*Input` convention.
- `/rides/offers` `size` maximum is 100 (2026-11-02), matching the backend cap.

- Expense creation accepts only EQUAL splits; deleting a group with financial records returns 409. GraphQL Community.ownerId always resolves to null.

- Room report moderation returns 409 when reopening a report would create a second open case for the same reporter and listing.

- Marketplace photo attachment returns 201 with the existing image ID and sort order when a validated URL is retried. The 10-photo limit still applies to new URLs.
