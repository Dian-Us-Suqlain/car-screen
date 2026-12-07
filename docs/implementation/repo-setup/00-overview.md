# Plan: Make the GitHub repo complete and public

Status: **approved 2026-12-07** (owner: "approved, please proceed"; rename + clean public repo and Lahore default confirmed)
Spec: [repo-setup.md](../../specs/repo-setup.md) (approved 2026-12-07; §7 covers going public)
Work branch: `worktree-repo-setup` (worktree `.claude/worktrees/repo-setup`)

## Order

| Step | File | What | Needs |
|---|---|---|---|
| 1 | [01-privacy-scrub.md](01-privacy-scrub.md) | Move private docs out, swap the brand icons, set a no-reply author, add a privacy-check script | — |
| 2 | [02-ci.md](02-ci.md) | GitHub Actions: `test` and `build` jobs, plus Dependabot | — |
| 3 | [03-screenshots.md](03-screenshots.md) | Rebuild and install; capture 4 phases × Drive/Media plus the web remote; blur; check each by eye | Head unit on and awake, adb connected |
| 4 | [04-docs-and-community.md](04-docs-and-community.md) | README, LICENSE, NOTICE, CONTRIBUTING, code of conduct, SECURITY, templates, CHANGELOG, .editorconfig | Screenshots from step 3 |
| 5 | [05-publish.md](05-publish.md) | Rename the old repo to `car-screen-private`; create a public `car-screen` with clean history; turn on protection; set the description and topics | Your "commit and push" |
| 6 | — | `test-feature`, then `review-feature`; fix and re-test; then hand over | — |

## Decisions carried from the spec
- MIT license.
- A public repo with clean history, without force-pushing.
- Branch protection, without requiring a pull request.
- Blur the map, the place name, the Wi-Fi network name, the Bluetooth device name and what's playing.
- CI builds with a throw-away signing key.
- The Lahore default location stays (say if you want it swapped).
- Update the "no GitHub test workflow yet" line in your CLAUDE.md once CI is green.

## Verification (overall)
- `./test.sh` passes locally and in CI. `./build.sh` passes in CI and produces an APK artifact.
- `scripts/privacy-check.sh` passes on the public files **and** on the public history.
- The rebuilt APK runs on the unit with the generic source icons (Media page checked by eye).
- Every screenshot is viewed before it's committed, and none shows personal data.
- On GitHub: the repo is public, with one clean first commit by the no-reply address. `main` is
  protected and CI is green. `car-screen-private` is private and holds the old history.

## Progress (2026-12-07)

Steps 1–4 done in the worktree. Deviations from the plan, all deliberate:
- **`docs/cleanup-log.md` moved to `private/` too.** The earlier neon plan (step 05 §7) already listed it
  as private (unit-specific maintenance notes).
- **`THIRD_PARTY.md`, not `NOTICE`.** `scripts/icons-to-vectors.py` and the neon plan already point to
  `THIRD_PARTY.md`.
- **The remote screenshot is taken from the unit, not from `serve.py`.** `serve.py` only serves the APK
  download page. The remote is served by the launcher at `:8080`, so it was rendered with headless Chrome
  (temporary profile in the job tmp dir) inside a 390 px frame, because headless windows won't go that narrow.
- **The remote's CarPlay tile no longer uses the Apple logo** (`&#xF8FF;`, a private-use glyph only Apple
  fonts draw), for the same no-brand-logos rule. It now uses ▣ in text style (review #6 replaced the first choice, a colour 📱 emoji). Rebuilt, 171 tests pass, installed on the unit.
- **The privacy check's brand pattern was narrowed** to brand files (the generated XML comment and the source-path keys).
  Docs may mention Simple Icons by name. The first run caught the Gmail address written out in this spec's §7.1,
  which is now removed.
- **Memory figure:** measured at 77 MB PSS on the unit (the neon budget is ≤120 MB). The README says
  "under 80 MB".
- Step 5 also tags `v0.1.0`, so the CHANGELOG links resolve.
