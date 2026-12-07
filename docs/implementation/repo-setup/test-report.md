# Test report: repo-setup
2026-12-07 22:45 · 83c9861 (worktree-repo-setup) · uncommitted changes: yes (all of this task, staged)

No `docs/testing.md`. Stack detected: Android app in plain Java, no Gradle (`test.sh`, `build.sh`),
plus shell/Python scripts and GitHub YAML. No skill recipe fits, so the project's own scripts were run.
Device: the head unit (RK3326, Android 11) over wireless adb. There's no iPhone part to this task.

| # | Check | Command | Result | Detail |
|---|---|---|---|---|
| 1 | Unit tests (pure-Java core, remote page) | `./test.sh` | PASS | 171 passed, 0 failed |
| 2 | Privacy check (tracked files) | `scripts/privacy-check.sh` | **FAIL** | 1 hit: the plan's own progress note quotes the brand pattern (see Failures) |
| 3 | Script and config syntax | `bash -n` ×3, `py_compile` ×2, YAML parse | PASS | 3 shell, 2 Python, 5 YAML files |
| 4 | Icons reproducible | `python3 scripts/icons-to-vectors.py`, then `git status app/res` | PASS | 26 icons; no change from the staged files |
| 5 | Markdown links | relative-link check over all `*.md` | PASS | 0 broken |
| 6 | APK build | `./build.sh` | PASS | `build/out/car-launcher.apk` (660 KB) |
| 7 | APK signature | `apksigner verify -v` | PASS | v2 and v3 verified |
| 8 | Install on unit (same key) | `adb install -r` | PASS | `Success` (an update, so the signing key matches) |
| 9 | Launch and swipe through all pages | HOME, 2 swipes left, 2 right | PASS | still running (pid 23845), `MainActivity` resumed |
| 10 | Crash scan | `adb logcat -d -b crash`, grep for FATAL/ANR | PASS | 0 crash entries for `carscreen` |
| 11 | Web remote | `curl http://172.20.10.5:8080/` | PASS | HTTP 200; served the first replacement CarPlay glyph (📱; changed to ▣ in review #6) |
| 12 | Memory | `dumpsys meminfo` | PASS | 76 MB PSS (budget ≤ 120 MB) |
| 13 | Media page source icons | screenshot, checked by eye | PASS | Spotify uses a music note, YouTube a clapperboard |

**Verdict:** 1 failed (privacy check, a self-referencing doc line; fixed and re-run below). All build and device checks passed.

## Not run
- CI on GitHub (`test`, `build` jobs): it runs on the first push, in step 5 of the plan.
- `scripts/privacy-check.sh --history`: only meaningful on the clean public history, so it runs in
  step 5 before anything goes public. On today's private history it fails, as designed: the old
  commit has the Gmail author and the password note.

## Failures

**2. Privacy check**

```
$ scripts/privacy-check.sh
privacy-check: pattern '<!-- Simple Icons|"si:[a-z]' found:
docs/implementation/repo-setup/00-overview.md:47:- **The privacy check's brand pattern was narrowed** to brand files (`<!-- Simple Icons`, `"si:` keys).
privacy-check: FAILED
```

Cause: the deviation note added to the plan quoted the literal pattern. It isn't a leak, but the check
stopped it. Rewording the note only moved the hit into this report, so the real fix is in the script:
the brand pattern now scans only where icons live (`app/` and `scripts/icons.json`, in files and in
history), and docs may discuss brand logos.

## Re-run after the fix (22:50)

| # | Check | Command | Result | Detail |
|---|---|---|---|---|
| 2 | Privacy check (tracked files) | `scripts/privacy-check.sh` | PASS | `privacy-check: OK (147 files)` |
| 2a | Privacy check still catches brand logos | staged a temporary `app/res/drawable/zz_probe.xml` with a Simple Icons comment | PASS | `brand logo(s) found: app/res/drawable/zz_probe.xml:1`, rc=1. The probe was removed afterwards. |
| 3 | Script syntax | `bash -n scripts/privacy-check.sh` | PASS | |

**Verdict after the fix:** all checks pass. CI and the history check run at publish (step 5).

## Re-test after the review fixes (23:00)

| # | Check | Command | Result | Detail |
|---|---|---|---|---|
| 1 | Unit tests | `./test.sh` | PASS | 171 passed, 0 failed |
| 2 | Privacy check | `scripts/privacy-check.sh` | PASS | OK (145 files; the 2 stray `.pyc` files are gone) |
| 3 | Syntax | `bash -n`, Python AST parse | PASS | |
| 5 | Markdown links | link check | PASS | 0 broken |
| 6 | APK build | `./build.sh` | PASS | 660 KB |
| 8 | Install on unit | `adb install -r` | PASS | `Success` |
| 10 | Crash scan | `adb logcat -d -b crash` | PASS | 0 entries; launcher running |
| 11 | Web remote | `curl :8080` | PASS | serves `&#9635;&#xFE0E;` on the CarPlay tile |
| 14 | Blur script error paths | unknown or missing preset, 3-number box, preset on 780×1688 | PASS | each exits with a clear message, no traceback; boxes given by hand still work at any size |
| 15 | Map fully blurred | raw vs blurred pixel compare, columns 464–471 and the whole box | PASS | box now (29,72)–(467,583); the remaining unchanged pixels are flat areas only |

**Verdict:** all passed. CI and `--history` run at publish.
