# Build log — bug-0001-0002-verify-green

## 2026-12-01 — fix round 1 (BUG-0002, BUG-0001)
Branch: `feature/bug-0001-0002-verify-green` (from `claude-sdlc`).

| Task/Finding | Status | Files changed | Commit |
|---|---|---|---|
| BUG-0002 verify:design ENOENT with spaces in repo path | fixed | `scripts/verify-design-system.mjs` | `1e57d70` fix(scripts): resolve repo root with fileURLToPath in verify-design-system [BUG-0002] |
| BUG-0001 authz-smoke.mjs not Biome-formatted | fixed | `scripts/local-dev/authz-smoke.mjs` | `5cf6819` style(scripts): biome-format authz-smoke.mjs [BUG-0001] |

### Commands run
Environment: default `node` on PATH is v20.15.0 (corepack pnpm 11.21.0 refuses it: needs >=22.13, `node:sqlite` missing). Used Homebrew `node@24` (v24.19.0, matches onboarding baseline) via PATH, with a scratchpad `pnpm` shim -> `corepack pnpm`. No software installed.
- `grep -rn pathname scripts` → only verify-design-system.mjs uses a file URL `.pathname`; `scripts/local-dev/auth.mjs` hits are HTTP request paths (not affected)
- `pnpm verify:design` (before fix) → fail (ENOENT, as reported)
- `pnpm verify:design` (after fix) → pass ("Design ratchet OK: 0 legacy violations across 0 files."; baseline is `{}`)
- `pnpm exec biome format --write scripts/local-dev/authz-smoke.mjs` → pass (1 file fixed; `git diff -w` re-wrapping only)
- `node --check scripts/local-dev/authz-smoke.mjs` → pass
- `pnpm review:commit` (each commit) → pass, no SKILL.md update required
- `pnpm verify` → pass (lint 526 files clean, tsc, verify:core, contracts, skills, routes, screens, boundaries 1031 imports, design, secrets)
- `pnpm test:packages` → pass 17/17
- `pnpm --filter @manabandhu/frontend test` → pass 128/128

### Deviations from design
None. BUG-0001 commit uses `style(scripts)` type (formatting only) rather than `fix`.

### Known gaps / follow-ups
- No unit-test harness for `scripts/`; the regression guard for both bugs is `pnpm verify` itself (run here from a path containing a space).
- The machine's default `node` (v20.15.0, /usr/local/bin) is below `engines` (>=22.18); PROJECT.md Commands could note using Node 22.18+/24 (e.g. Homebrew `node@24`) for pnpm 11.
- authz-smoke.mjs was not executed (needs backend + DB); change is formatting only.
