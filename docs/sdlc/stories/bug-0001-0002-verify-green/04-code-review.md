# Code review: BUG-0002 + BUG-0001 (`pnpm verify` green) — Round 1
Verdict: APPROVE_WITH_COMMENTS    Date: 2026-12-02    Diff: claude-sdlc...feature/bug-0001-0002-verify-green (2 files, +39/-11)

Commits: `1e57d70` fix(scripts): resolve repo root with fileURLToPath in verify-design-system [BUG-0002] · `5cf6819` style(scripts): biome-format authz-smoke.mjs [BUG-0001]

## Summary
Both fixes are correct, small and limited to what the bugs need.

- **BUG-0002** (`scripts/verify-design-system.mjs:6,8`): `fileURLToPath(new URL('..', import.meta.url))` is the correct cross-platform conversion.
  - It decodes percent-escapes such as `%20` and `%23`.
  - On Windows it returns a drive-letter path (`C:\...`) rather than `/C:/...`, which `.pathname` produced and which was also broken.
  - The result keeps a trailing separator, which `path.join` handles without issue.
  - Checked with node 24: `fileURLToPath(new URL('..','file:///a%20b/c%23d/x/y.mjs'))` gives `/a b/c#d/x/`, and with `{windows:true}` on `file:///C:/a%20b/s/x.mjs` it gives `C:\a b\`.
  - `pnpm verify:design` passes from this checkout, whose path contains `Application Support`. It walked 332 `.ts/.tsx` files under `frontend/src/modules` and found 0 violations against a `{}` baseline.
- **BUG-0001** (`scripts/local-dev/authz-smoke.mjs`): formatting only, confirmed independently. I removed all whitespace and trailing commas before `)`/`]`/`}` from both the base and head versions, and the results are identical (`SAME_TOKENS`, 49248 chars each). Trailing commas in call arguments and object literals do not change behaviour. `biome check scripts` reports clean (17 files, no fixes).
- **Same bug elsewhere:** there is no other instance. I grepped every tracked `.mjs/.cjs/.js` file for `.pathname`, `import.meta` and `__dirname`:
  - `scripts/brand/render-icons.mjs:7`, `scripts/local-dev/auth.mjs:26`, `packages/core/scripts/check-platform-free.mjs:6` and `packages/design-system/scripts/export-tokens.mjs:6` already use `fileURLToPath`.
  - The `.pathname` uses in `scripts/local-dev/auth.mjs:216,345` are HTTP request URLs, not file paths.
  - `frontend/test/*.test.mjs:15` passes `import.meta.url` as a URL to `register()`, which is correct.
  - `frontend/metro.config.js` uses `__dirname`, which is correct.
  - Shell scripts in `scripts/local-dev/*.sh` quote their `ROOT`/`STATE` derivations.
- **Technical specification gate:** not triggered. No API, schema, dependency, version, config or infrastructure change.
- **REVIEW.md:** rule 17 (`review:commit`) and rule 18 (`pnpm verify`) are satisfied according to the build log, and I re-checked `verify:design` and Biome here. No security, authorization or data rules are touched.

## Findings
| ID | Severity | File:line | Issue | Why it matters | Suggested fix |
|---|---|---|---|---|---|
| CR-1 | MINOR | scripts/verify-design-system.mjs:8 | No automated guard against `.pathname`-style file-URL handling coming back. The only regression check is running `pnpm verify` from a path with a space, and CI runners normally use paths without spaces. | The same bug can be reintroduced in a new `scripts/*.mjs` without CI catching it. | Raise a TD item for one of two options: (a) a CI step that runs `pnpm verify` from a checkout path containing a space, or (b) a cheap lint check, e.g. a grep in `verify-no-secrets`-style tooling, that flags `new URL(..., import.meta.url).pathname`. Not required for this merge. |
| CR-2 | NIT | scripts/verify-design-system.mjs:8 | BUG-0002 fix notes say the fix matches "the other verify scripts". The other scripts actually use `join(dirname(fileURLToPath(import.meta.url)), '..')`. The new form is equivalent and correct. | Wording only; no behaviour impact. | No code change needed. Optionally correct the wording in BUG-0002 fix notes. |

## AC coverage
| AC | Implemented | Tested | Notes |
|---|---|---|---|
| BUG-0001: `pnpm lint` passes (first step of `pnpm verify`) | Yes | Yes | `biome check scripts` clean (re-run by reviewer). Token comparison proves no behaviour change. |
| BUG-0001: no behaviour change to authz-smoke | Yes | Yes (static) | Whitespace/trailing-comma-normalised source identical. Not executed (needs backend + DB), which is acceptable for a formatting-only change. |
| BUG-0002: `pnpm verify:design` runs from a path containing a space | Yes | Yes (manual) | Re-run by reviewer from `.../Application Support/...`: exit 0. See CR-1 for the lack of an automated guard. |
| BUG-0002: correct on all platforms | Yes | Partly | POSIX verified by running it. Windows conversion verified with `fileURLToPath(..., {windows:true})`. Not run on a Windows host (unverified end-to-end). |

## Previously reported (re-review)
N/A (Round 1).

## What's good
- The fix is minimal and idiomatic, and matches the pattern already used across the repo.
- The developer grepped for the same bug and correctly classified the HTTP `.pathname` hits.
- The formatting commit is separate from the fix commit, with an honest `style` type, so history stays easy to bisect.
- The build log records the exact commands and the Node version caveat (default Node 20 is below `engines`).
