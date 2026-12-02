---
id: TD-025
title: Remove start-supabase.sh --migrate
status: todo
sprint: 1
size: S
priority: P1
epic: E0
assignees: []
branch:
updated: 2026-12-02
---

# TD-025 Remove `start-supabase.sh --migrate`

## Story
As the team lead, I want a laptop or sandbox to be unable to apply migrations to the shared hosted database, so that schema changes reach it only through the reviewed `migrate` workflow (ADR-0009, ADR-0012, CLAUDE.md).

Sprint 1 stretch, starting after TD-001 merges (same files and reviewers; the TD-001 design lists it as out of scope, R4). If it does not fit, it is first in Sprint 2.

## Acceptance criteria
Sketch (analyst to finalise):
- `start-supabase.sh` has no `--migrate` flag or Flyway branch; it always runs with `SPRING_FLYWAY_ENABLED=false`.
- Passing `--migrate` prints "removed — migrations run only via the `migrate` workflow" and exits non-zero.
- `--no-migrate` is still accepted and does nothing (old instructions keep working).
- CLAUDE.md, README and the `manabandhu-deployments` skill no longer mention migrating from a laptop.

Source: tech-debt.md TD-025.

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
| 2026-12-02 | Not bundled into TD-001 (approved design R4 puts it out of scope); goes straight after it | product-owner |

## History
- 2026-12-02 — todo — product-owner
