# ADR 0008: Freeze GraphQL now, retire it once production traffic is confirmed zero

Status: accepted (2026-12-01, solution-architect, decision D-052). Location note: the repo's ADR convention is
`docs/architecture/decisions/NNNN-*.md`; this ADR lives under `docs/sdlc/` because the AI team writes only there.
The developer who implements the first TD-005 task copies it to `docs/architecture/decisions/0008-graphql-freeze-then-retire.md`
in the same commit.

## Context
- `/graphql` (Spring for GraphQL) serves community, rooms, rides and events via `CommunityPostGraphqlController`,
  `RoomListingGraphqlController`, `RidesGraphqlController`, `EventsGraphqlController`, plus `GraphqlExceptionResolver`.
- No client in the repo calls it (`frontend/src`, `packages/core`: zero references). REST under `/api/v1` covers the
  same operations (~250 mappings). ADR 0007 plans future watch/car/TV clients on the REST API via `@manabandhu/core`.
- It doubles the authz surface (CLAUDE.md rule 1 exists because REST and GraphQL diverged once), has no depth or
  complexity limits (SEC-006), and two schema copies must be kept byte-identical (`pnpm verify:contracts`).
- We cannot see production traffic (no log shipping, hosting unknown), so we cannot prove no external consumer exists.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Keep as a peer API | No change | Ongoing double surface, upkeep, abuse risk |
| B. Freeze (no new operations, add limits) | Cheap, safe, reversible | Surface and upkeep remain indefinitely |
| C. Retire immediately (delete controllers, schema, starter) | Smallest surface | Breaks any unknown external consumer; not verifiable today |
| **D. Freeze now, retire after evidence** | Safe now, removes the surface later, reversible until the last step | Two small stories instead of one |

## Decision
Option D.
1. **Freeze (now, story S, TD-005a):** no new queries, mutations or fields. Mark every root field `@deprecated(reason:
   "Use REST /api/v1; GraphQL is being retired (ADR 0008)")` in both schema copies. Add graphql-java
   `MaxQueryDepthInstrumentation` (depth 8) and `MaxQueryComplexityInstrumentation` (complexity 200) as Spring beans
   (graphql-java is already on the classpath; no new dependency). `/graphql` falls under the SEC-006 rate limit
   (ADR 0011). Add a Micrometer counter `graphql.requests{operation}` and a WARN log per request so the retirement
   evidence can be collected. Add a `GRAPHQL_ENABLED` property (default `true`) that, when `false`, stops mapping
   `/graphql` (returns 404) so retirement can be rehearsed per environment without a code change.
2. **Retire (later, story M, TD-005b):** precondition is a USER-ONLY confirmation that production has seen no
   `/graphql` traffic for 30 days (hosting logs or the counter above). Then set `GRAPHQL_ENABLED=false` in production
   for one release; then delete the four controllers, `GraphqlExceptionResolver`, both schema copies, the
   `spring-boot-starter-graphql` dependency, the GraphQL parts of `verify-contracts.mjs`, `contracts-ci.yml`,
   `authz-smoke.mjs`, `SecurityConfig` and the affected `.codex/skills` files.

## Consequences
- New work is REST-only (already the convention in the architecture assessment).
- SEC-006's GraphQL depth/complexity gap is closed by step 1 and disappears with step 2.
- Rollback: step 1 is config + annotations (revert the commit); step 2 before deletion is a flag flip; after deletion,
  revert the deletion commit.
