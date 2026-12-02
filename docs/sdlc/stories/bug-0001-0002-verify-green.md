---
id: BUG-0001+BUG-0002
title: pnpm verify green (formatting + paths with spaces)
status: review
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


## QA second inspection


## UAT
Skipped — tooling only, no user-facing change.

## Gates
| Gate | Result | Date | By |
|---|---|---|---|
| G1 Requirements | Bug files accepted | 2026-12-01 | product-owner |
| G2 Design | Skipped (trivial) | 2026-12-01 | solution-architect |
| G3 Review | Passed | 2026-12-02 | automatic |

## Decisions
| Date | Decision | By |
|---|---|---|

## History
- 2026-12-01 — in_progress — developer
- 2026-12-02 — review — code-reviewer, security-reviewer

