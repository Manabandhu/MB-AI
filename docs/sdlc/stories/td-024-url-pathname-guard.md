---
id: TD-024
title: Guard against URL.pathname file-path bugs in scripts
status: backlog
sprint:
size: S
priority: P3
epic: E0
assignees: []
branch:
updated: 2026-12-02
---

# TD-024 Guard against `URL.pathname` file-path bugs in scripts

## Story
As a developer, I want `pnpm verify` to catch scripts that build file paths from `URL.pathname`, so that the CI gate keeps working when the repo is checked out in a path with spaces (as BUG-0002 showed).

## Acceptance criteria
Sketch (analyst to finalise):
- A check fails when `scripts/**` or `packages/*/scripts/**` uses `new URL(…).pathname` or `import.meta.url).pathname` as a file path; the message says to use `fileURLToPath`.
- `pnpm verify` is run from a checkout path containing a space, in a CI job or a test.

Source: code review CR-1 on BUG-0002; tech-debt.md TD-024.

## Requirements notes


## UX


## Technical design


## Tasks


## Build log


## Pairing


## Code review


## Security review


## Test results


## QA second inspection


## UAT


## Gates
| Gate | Result | Date | By |
|---|---|---|---|

## Decisions
| Date | Decision | By |
|---|---|---|

## History
- 2026-12-02 — backlog — product-owner
