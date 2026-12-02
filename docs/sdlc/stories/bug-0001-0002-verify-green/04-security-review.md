# Security review: BUG-0002 + BUG-0001 (verify green) — Round 1
Verdict: PASS    Date: 2026-12-01
Scope: `git diff claude-sdlc...feature/bug-0001-0002-verify-green` (commits `1e57d70`, `5cf6819`): `scripts/verify-design-system.mjs` (+2/-1), `scripts/local-dev/authz-smoke.mjs` (Biome re-wrap). No manifests, lockfiles, IaC, workflows, containers or app code touched.
Scanners run: gitleaks 8.x (`detect --no-git` on the two changed files at branch HEAD; `git` mode over the 2 commits; both "no leaks found"), `pnpm verify:secrets` (1175 tracked files, no credentials), manual grep of diff (AKIA/ASIA/BEGIN/password/secret/token/eyJ: none).
Not available: trufflehog. Dependency/IaC/container scanners not applicable (no such files changed).

## Findings
| ID | Severity | Category | File:line | Issue | Exploit scenario | Fix |
|---|---|---|---|---|---|---|
| — | — | — | — | No findings | — | — |

Notes:
- `verify-design-system.mjs:6-8`: `fileURLToPath(new URL('..', import.meta.url))` is derived only from the script's own module URL. There is no external input and no new path-traversal surface. `--update` still writes only to `scripts/design-baseline.json` under the repo root. It now matches the other verify scripts.
- `authz-smoke.mjs:687-738`: `git diff -w` confirms only formatting changes. The authz assertions are the same expressions: GraphQL `ownerId` hidden, concurrent expense/leave-group race, and stranger group read. No coverage was weakened and no credentials or tokens were added. This is a local-dev script only.

## Compliance notes
No regime named in PROJECT.md. No change to authn/authz, data handling, logging or transport. Re-enabling `pnpm lint`/`pnpm verify` (BUG-0001) restores the CI quality gate. That gate includes `verify:secrets`, so this change slightly improves the control posture.

## Previously reported (re-review)
N/A (Round 1).
