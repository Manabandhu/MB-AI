# Sprint 1 plan

Product: ManaBandhu (MB-AI) · Sprint: 1 · Planned: 2026-12-01 · Status: planned (sprint gate approved by product-owner, autonomy: full)
Base branch: `claude-sdlc` · Capacity: 6 S-equivalents (S=1, M=2, L=4) · Source: `docs/sdlc/backlog.md` Wave A

## Sprint goal
**Any team member can run the quality gate green and work against a local database by default, and CI proves every migration applies to real Postgres + PostGIS without anyone touching the hosted database.**

Why this goal: every later story (security hardening, beta slice, moderation gate) needs a working `pnpm verify`, a safe default dev database and a real-Postgres test. Today `verify` fails (BUG-0001, BUG-0002), `pnpm dev:backend` points at the shared hosted DB (TD-001) and migrations/PostGIS/`validate` never run anywhere (TD-006).

## User decisions reflected in this plan
| ID | Decision | Effect on sprint 1 |
|---|---|---|
| D-015 | No local PostgreSQL/PostGIS install; Postgres-backed tests run in GitHub CI only | Local verification of TD-001/TD-006 is limited to guards, skip and fail-fast paths. CI on `claude-sdlc` is the **only** place migrations, PostGIS, `validate` and `authz-smoke.mjs` run. This is permanent for this machine, not a temporary gap |
| D-016 | User will create a paid Supabase staging project; connection settings will be shared privately later | Nothing in sprint 1 depends on it. No staging work, no staging config, no connection attempts. TD-001's staging half (U-03) waits for those settings |
| D-017 | AI assistant stays hidden for beta; S-027 parked | No change (not in scope) |
| D-018 | Analytics: opt-in, aggregate counts only, no immigration/location detail; S-028 unblocked within that scope | Not in sprint 1. S-028 becomes a sprint 3+ candidate after E0/E1 foundations |

## Committed (build order)
| # | ID | Title | Size | S-eq | Pair? | Owner (builds) | Pair / reviewers | Why now |
|---|---|---|---|---|---|---|---|---|
| 1 | BUG-0002 | `verify:design` works in paths with spaces | S | 1 | no | developer | code-reviewer | This team's checkout path contains spaces ("Application Support"), so `verify` cannot go green here without it. Tiny, unblocks #2 |
| 2 | BUG-0001 | `pnpm lint`/`verify` green: format `authz-smoke.mjs` | S | 1 | no | developer | code-reviewer | `verify` is the CI gate and every story's DoD; TD-006 depends on it |
| 3 | TD-001 | Offline local stack is the default dev path (local half) | M | 2 | **yes** | developer | devops-engineer (pair), solution-architect (ADR-0009 conformance), security-reviewer, tech-writer (README/CLAUDE.md) | Removes the top risk: dev runs read/write the shared hosted DB. TD-006 reuses its stub + migrate path |
| 4 | TD-006 | Postgres + Flyway + authz-smoke job in CI | M | 2 | **yes** | developer | database-engineer (pair, owns test DB guard/Flyway/`validate`), devops-engineer (workflow), qa-engineer (verification), code-reviewer | First time migrations, RLS, PostGIS and Hibernate `validate` run anywhere; unblocks TD-002, TD-021, S-002, S-005 |
| | | **Total committed** | | **6 / 6** | | | | |

Dependencies honoured: BUG-0002 → BUG-0001 → TD-006; TD-001 → TD-006. BUG-0002/BUG-0001 and the start of TD-001 can run in parallel (different files).

## Stretch (only if all four committed items are Done)
| ID | Title | Size | Why stretch |
|---|---|---|---|
| TD-003 | Remove hosted-project defaults; fail startup when unset (SEC-009) | S | Wave A is 7 S-eq; this is the item the backlog already flagged as "may slip to B". Depends on TD-001 and is lower blast radius once TD-001 makes local the default. First item of sprint 2 if not started |

## Capacity math
| Item | Size | S-eq |
|---|---|---|
| BUG-0002 | S | 1 |
| BUG-0001 | S | 1 |
| TD-001 | M | 2 |
| TD-006 | M | 2 |
| **Committed** | | **6** (= capacity) |
| TD-003 (stretch) | S | +1 → 7 if pulled |

Trim rationale: Wave A = 7. TD-003 is cut rather than TD-006 because TD-006 unblocks the most later work (TD-002, TD-021, S-002, S-005, TD-011) and TD-003's risk is largely contained once TD-001 makes the local DB the default.

## Environment constraints and how each item is verified
Facts: no Docker on this machine; local PostgreSQL 14/15/17 binaries exist **without PostGIS**, and per D-015 no local PostgreSQL/PostGIS install will be done (the team does not start a local Postgres for these stories); nobody connects to the hosted Supabase DB (D-050, PROJECT.md team rules). Migration V20 needs PostGIS, so no full migrate can run locally.

Finding: `.github/workflows/backend-ci.yml` runs on `pull_request` and on `push` to `main` only. The team pushes only `claude-sdlc`, so **TD-006 must add `claude-sdlc` to the push trigger** (and `workflow_dispatch`) or the new job never runs.

| Item | Verified locally | Verified in CI (push to `claude-sdlc`) |
|---|---|---|
| BUG-0002 | `pnpm verify:design` exits 0 from this checkout (path has spaces) | quality job green |
| BUG-0001 | `pnpm lint` and `pnpm verify` exit 0; `authz-smoke.mjs` diff is formatting only | quality job green |
| TD-001 | `pnpm dev:backend` targets localhost by default; prerequisite check fails fast with a clear "PostGIS missing — install it or see README" message (this machine is the negative case); hosted path needs `dev:backend:hosted` + `MB_ALLOW_HOSTED_DB=1` and prints a warning (check the guard text/exit code with the flag **unset** only — never actually connect); non-localhost DB host rejected by scripts and the `local` profile (test with a reserved name such as `db.example.invalid`) | Full stack (stub + V1..V42 + backend start) is exercised by the TD-006 job using the same scripts — this is the end-to-end proof for TD-001 |
| TD-006 | (a) `./backend/mvnw -f backend/pom.xml -Ppg test` with `PG_TEST_URL` unset → `@Tag("postgres")` tests reported **skipped**, build green; (b) same with `REQUIRE_PG_TESTS=true` → build **fails** with a clear message (proves CI cannot silently skip); (c) `PG_TEST_URL` pointing at `db.example.invalid` → localhost guard rejects before any connection; (d) default H2 suite still 290 green; (e) workflow lint (repo's workflow-validation / actionlint if available) | Job on `postgis/postgis:17-3.x` pinned by digest with `REQUIRE_PG_TESTS=true`: log shows postgres tests **executed (count > 0, 0 skipped)**, Flyway applied V1..V42 on a fresh DB, Hibernate `validate` passed, `authz-smoke.mjs` passed. Negative proof without pushing another branch: the pg suite includes a test that applies a deliberately broken test-only migration and asserts Flyway fails |

TD-006 acceptance rule: the story is **not Done until the CI run on the `claude-sdlc` merge commit is green**, with the run URL and the executed-test count recorded in `05-test-report.md`. If red, fix forward within the sprint or revert the merge. qa-engineer reads the CI logs (via GitHub Actions UI/`gh run view`); UAT for TD-006 and TD-001 is a developer-experience walkthrough of the README steps, not a web UI test.

## Risks
| # | Risk | Likelihood | Impact | Mitigation / owner |
|---|---|---|---|---|
| R1 | TD-001 and TD-006 can never be fully run locally (D-015) — first and only real run is in CI after merge | certain | medium | Verification split above; CI-green gate on the merge commit; database-engineer reviews SQL/Flyway config before merge; revert path |
| R2 | CI push trigger is `main` only — new job silently never runs | high (certain today) | high | TD-006 AC: trigger on `claude-sdlc`; qa-engineer confirms a run exists for the merge SHA |
| R3 | Fresh-DB migrate surfaces real migration defects (e.g. V29 gap, stub mismatches, `validate` drift) | medium | medium | Expected and valuable. Missing V29 handled by current `*:missing` setting until TD-002; other defects become new BUG-#### items, not scope creep in TD-006 |
| R4 | Someone "tests" the hosted opt-in path and connects to Supabase | low | high | Explicitly forbidden (D-050); security-reviewer checks the guard; only flag-unset paths are exercised |
| R5 | Several CI round-trips on a shared branch slow the sprint | medium | low | Batch fixes; workflow lint locally first; keep the job self-contained |
| R6 | New specialist (database-engineer) onboarding time | low | low | Scope limited to TD-006 test infra per ADR-0010 |

## Definition of Done (sprint 1)
- Acceptance criteria in the story's `01-requirements.md` met (sketches in `backlog.md`; analyst expands).
- `pnpm verify` exits 0 locally (from BUG-0001 onward) and the quality job is green on `claude-sdlc`.
- Existing suites still pass: packages 17, frontend 128, backend H2 290.
- Pair?=yes items built in pair as listed; code-reviewer approved; security-reviewer signed off on TD-001 and TD-006.
- `pnpm review:commit` clean; matching `.codex/skills/**/SKILL.md` updated (deployments, backend-api as relevant); README/CLAUDE.md updated for TD-001; ADR-0009/ADR-0010 copied to `docs/architecture/decisions/` in the implementing commit.
- No connection of any kind to the hosted Supabase DB; no secrets in git (`pnpm verify:secrets`).
- TD-006 (and therefore TD-001 end-to-end): green CI run on the merge commit with executed postgres-test count recorded.
- Feature branch `--no-ff` merged into `claude-sdlc` and pushed; `main` untouched.
- UAT report written (developer-experience walkthrough for tooling items); PO acceptance recorded.

## Deliberately not in sprint 1 (deferred to sprint 2)
| ID | Why deferred |
|---|---|
| TD-003 | Capacity (stretch here); first pick for sprint 2 |
| TD-002 (repo side) | Depends on TD-006 being green; small S, natural sprint-2 pairing for database-engineer |
| TD-021 | Depends on TD-001 + TD-006; M, Pair; sprint 2 with database-engineer |
| TD-009 | P1 but independent of E0; M; sprint 2 candidate alongside TD-021 |
| TD-005, TD-010, TD-022, TD-013 | Wave B, sprint 2–3 |
| Everything in Waves C–E | After the safe-delivery foundation exists |
| Local PostGIS install | Decided no (D-015). Plan works without it |
| Staging Supabase work (U-03 / TD-001 staging half) | Waits for connection settings (D-016) |
| S-028 analytics (opt-in, aggregate) | Unblocked by D-018 but P3; after E0/E1 |
| S-027 AI assistant | Parked (D-017) |

Proposed sprint 2 shape (not committed): TD-003 (1) + TD-002 repo (1) + TD-021 (2) + TD-009 (2) = 6.
