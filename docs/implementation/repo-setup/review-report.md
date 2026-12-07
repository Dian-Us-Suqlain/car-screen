# Review: repo-setup
2026-12-07 · 83c9861..working tree (staged) · 47 files

| # | Severity | Where | Finding | Status |
|---|---|---|---|---|
| 1 | Blocker | `scripts/__pycache__/*.pyc` | Two compiled Python files (made by the test run's `py_compile`) were staged. `.gitignore` didn't cover them, and the privacy check can't read binary files. | Fixed: unstaged and deleted; `__pycache__/` and `*.pyc` added to `.gitignore`; the privacy check now rejects tracked `.pyc` files |
| 2 | Major | `scripts/privacy-check.sh --history` in CI | Any outside contributor committing with their own email fails CI with no warning (confirmed: `git log --format='%ae%n%ce'` covers PR commits). | Fixed: the no-reply rule is in CONTRIBUTING and the PR template. The rule itself stays strict, by design |
| 3 | Major | `private/` (worktree only) | The private notes (dev password, re-pair, cleanup log) exist only in the worktree's ignored `private/`. Switching the main checkout to the clean history and then removing the worktree would lose them, and the memory link would break. | Fixed in the plan: step 5.0 copies `private/` to the main checkout, diffs it and updates the memory pointer before anything switches. Done at publish |
| 4 | Minor | `scripts/blur-regions.py` presets | The map box stopped at x=466, leaving one sharp pixel column of map (confirmed by pixel compare). Presets were applied to any image size without checking. | Fixed: box measured to (29,72)–(467,583); presets refuse anything not 1280×720. All 4 Drive screenshots re-blurred and checked |
| 5 | Minor | `scripts/blur-regions.py` `main()` | An unknown or missing preset, or a malformed box, crashed with a traceback. | Fixed: clear messages (tested on all 4 paths) |
| 6 | Note | `app/assets/remote.html:50` | The replacement CarPlay glyph was a colour 📱 emoji among white glyphs. | Fixed: ▣ with the text-style selector (same idiom as the YouTube tile). Rebuilt, reinstalled, remote re-captured |
| 7 | Note | 3 files `AM` | Newer edits to the PR template, CONTRIBUTING and the test report weren't staged. | Fixed: everything staged; nothing left unstaged |

**Verdict:** ready for your check, after the fixes above. The re-test passed (see [test-report.md](test-report.md), "Re-test after the review fixes").

## Checklist
- 1 Matches the spec and plan: ok. Deviations are listed in [00-overview.md](00-overview.md) "Progress" (cleanup-log also private, THIRD_PARTY.md, remote screenshot source, CarPlay glyph, privacy pattern scope, memory figure, v0.1.0 tag).
- 2 Correct on real inputs: #4, #5. CI first run on a clean checkout: `build.sh` makes a throw-away key when `keystore/` is missing (read, lines 44–47).
- 3 Errors: #5. The privacy check prints every hit before failing.
- 4 Concurrency and lifetimes: n/a (no app logic changed beyond an icon name and a glyph).
- 5 Builds that differ: CI signs with a throw-away key, local builds with the real one. Documented in the README, CI comment and SECURITY.md. Tested on the real unit with the real key.
- 6 Secrets and privacy: #1, #3. Screenshots checked by eye and carry no PNG metadata. The privacy check passes. Your email is no longer in any file (the first run caught it in the spec). SECURITY.md now says what leaves the unit (tile areas to OSM, rounded position to Open-Meteo).
- 7 Untrusted input: n/a (scripts take only local arguments).
- 8 Tests: 171 pass. No new app behaviour needs a unit test. The scripts were exercised by hand (privacy probe, blur error paths).
- 9 Performance: memory 76 MB PSS, unchanged by this work.
- 10 Docs: README, CHANGELOG, THIRD_PARTY, CONTRIBUTING, SECURITY, the spec §7 and the plan progress notes.
- 11 Fits in: script style matches `build.sh` / `test.sh` (set -euo pipefail, short comments saying why).
- 12 Leftovers: the probe drawable was removed, the `.pyc` files removed (#1), and the keystore symlink is git-ignored. Scratch files live in the job tmp dir only.

## Built-in code review
`/code-review` on the staged diff reported 6 findings. All were verified and fixed: its 1 → #1, 2 → #7 (and #2 above, found in my own pass), 3 → #3, 4 → #4, 5 → #5, 6 → #6. It also noted, correctly, that `--history` fails on today's private history. That's expected, since the clean public history is created in step 5.

## Seen nearby (not changed)
- `serve.py` writes `index.html` into `build/out` on every run. It's harmless, since `build/` is ignored.
- `theme.json` favourites include `carplay`, `youtube` and `spotify` keys. Those are app ids, not logos, so they're fine.
- The CHANGELOG links to tag `v0.1.0`, which doesn't exist until step 5 creates it.
