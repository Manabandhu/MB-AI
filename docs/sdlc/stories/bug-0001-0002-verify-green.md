---
id: BUG-0001+BUG-0002
title: pnpm verify green (formatting + paths with spaces)
status: done
sprint: 1
size: S
priority: P1
epic: E0
assignees: [kavya-iyer]
branch: feature/bug-0001-0002-verify-green
updated: 2026-12-02
---

# BUG-0001+BUG-0002 pnpm verify green (formatting + paths with spaces)

<!-- Migrated to the v4 story document on 2026-12-02. Earlier per-phase files are kept as attachments in stories/bug-0001-0002-verify-green/. -->

## Story
As a developer on ManaBandhu, I want `pnpm lint`/`pnpm verify` to pass on any checkout path so that the CI quality gate is trustworthy.

## Acceptance criteria
From the bug files: [BUG-0001](../bugs/BUG-0001.md) — `pnpm lint` and `pnpm verify` exit 0; [BUG-0002](../bugs/BUG-0002.md) — `pnpm verify:design` works when the repo path contains spaces.

## Requirements notes


## UX


## Technical design
Skipped — trivial fixes (`fileURLToPath` for the repo root; Biome formatting only).

## Tasks


## Build log
Commits `1e57d70` (BUG-0002) and `5cf6819` (BUG-0001). `pnpm verify` exit 0; 145/145 unit tests. Details: [03-build-log.md](bug-0001-0002-verify-green/03-build-log.md).

## Pairing


## Code review
### Round 1 — APPROVE_WITH_COMMENTS
0 blocker, 0 major, 1 minor (CR-1: no automated guard against the path bug returning → TD item), 1 nit. [04-code-review.md](bug-0001-0002-verify-green/04-code-review.md)

## Security review
### Round 1 — PASS
No findings. [04-security-review.md](bug-0001-0002-verify-green/04-security-review.md)

## Test results
### Round 1
Verdict: PASS    Date: 2026-12-02    Commit: 5cf6819 (feature/bug-0001-0002-verify-green)
Unit: 17/17 (packages) + 128/128 (frontend) + 290/290 (backend) · Integration: n/a (backend suite is H2 Spring tests, included in 290) · E2E: n/a · Coverage: not measured

### Traceability
| Bug | Check | Level | Result |
|---|---|---|---|
| BUG-0001 | `pnpm lint` -> "Checked 526 files ... No fixes applied", exit 0 | static | PASS |
| BUG-0001 | `pnpm verify` runs end-to-end, exit 0 (tsc, platform-free, contracts, skills, api-routes, screen-catalog, module-boundaries, design, secrets) | static | PASS |
| BUG-0002 | `verify:design` from the spaced path ("Application Support"): "Design ratchet OK: 0 legacy violations across 0 files", exit 0 | script | PASS |
| Regression | `pnpm test:packages` 17/17; frontend 128/128; backend `./mvnw -q -B test` 290/290, 0 fail/err/skip, ~33s | unit | PASS |

### Bugs
| ID | Severity | Title | Status |
|---|---|---|---|
| BUG-0001 | medium | lint/verify fail on authz-smoke.mjs formatting | verified (closed) |
| BUG-0002 | low | verify:design crashes on path with space | verified (closed) |

### Not tested / limitations
- "0 legacy violations across 0 files" in verify:design: the ratchet scans zero files; plausible but not independently checked that the scan root resolves to the right dir (it no longer errors).
- Backend needs JDK 25 (`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home`); the default shell has no Java.
- Backend DB: only `jdbc:h2:mem` URLs appear in the log; the hosted Supabase host appears only as a JWT issuer string in a test log line. No hosted DB connection.
- Coverage not measured; no flaky failures observed (no re-runs needed).

### Commands run
- `PATH=/opt/homebrew/opt/node@24/bin:$PATH corepack pnpm lint`
- `... corepack pnpm verify`
- `... corepack pnpm test:packages`
- `... corepack pnpm --filter @manabandhu/frontend test`
- `cd backend && JAVA_HOME=<jdk25> ./mvnw -q -B test`

Delivery lead check (2026-12-02): the design ratchet walks 287 module files and none contain colour literals, so "0 files" means 0 files with violations — the scan root is correct.


## QA second inspection


## UAT
Skipped — tooling only, no user-facing change.

### Product Owner acceptance
**G5: ACCEPT_WITH_FOLLOW_UPS** (2026-12-02, product-owner, autonomous mode)

| Criterion | Result | Evidence |
|---|---|---|
| BUG-0001: `pnpm lint` exits 0 | met | Test results R1: "Checked 526 files … No fixes applied", exit 0 |
| BUG-0001: `pnpm verify` exits 0 | met | Test results R1: all verify steps, exit 0; no regressions (17 + 128 + 290 tests) |
| BUG-0002: `verify:design` works from a path with spaces | met | Run from the "Application Support" path, exit 0; the delivery lead confirmed the scan root (287 files) |

Follow-ups added to backlog.md: TD-024 (regression guard for `URL.pathname` path bugs, from CR-1; P3, S). Not blocking: security PASS, code review has no blockers.

## Gates
| Gate | Result | Date | By |
|---|---|---|---|
| G1 Requirements | Bug files accepted | 2026-12-01 | product-owner |
| G2 Design | Skipped (trivial) | 2026-12-01 | solution-architect |
| G3 Review | Passed | 2026-12-02 | automatic |
| G4 Test | Passed (QA run 1) | 2026-12-02 | automatic |
| G5 Acceptance | ACCEPT_WITH_FOLLOW_UPS (TD-024) | 2026-12-02 | product-owner |

## Decisions
| Date | Decision | By |
|---|---|---|

## History
- 2026-12-01 — in_progress — developer
- 2026-12-02 — review — code-reviewer, security-reviewer
- 2026-12-02 — testing — qa-engineer (PASS)
- 2026-12-02 — accepted (G5) — product-owner

- 2026-12-02 — done — merged into claude-sdlc (572bceb) by delivery-lead

### Summary
Shipped: `pnpm lint`/`pnpm verify` pass again (Biome formatting of `scripts/local-dev/authz-smoke.mjs`), and `verify:design` resolves the repo root with `fileURLToPath` so it works from paths containing spaces. Evidence: on the merge commit `pnpm verify`, package (17), frontend (128) and backend (290, H2) tests all pass. Follow-ups: TD-024 (automated guard against `URL.pathname` file-path bugs).

PR description: *Restore the quality gate — format authz-smoke.mjs (BUG-0001) and fix verify:design on paths with spaces via fileURLToPath (BUG-0002). No behaviour change; verify and all unit tests green.*
