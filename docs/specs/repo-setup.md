# Spec: Make the GitHub repo complete

Status: **approved 2026-12-07** (owner: "go with your recommendations, blur the map, also it's fine to make the repo public as long as nothing confidential or personal is being uploaded"). Decisions in §7; plan in [docs/implementation/repo-setup/](../implementation/repo-setup/00-overview.md).
Date: 2026-12-07
Project: `~/Projects/car-screen`, GitHub `Dian-Us-Suqlain/car-screen` (**private**, first commit `83c9861` on `main`)

## 1. Goal

Turn the bare repo into a finished-looking project: a README with screenshots of the screen and its
themes, a license, CI on GitHub Actions, branch protection, and contribution guidelines. The repo
stays private for now, but everything should be ready for the day it goes public.

## 2. What I checked (evidence)

| Item | Finding |
|---|---|
| Tests | `test.sh` compiles `core/` and `tests/` with plain `javac` and runs `AllTests`. It needs only JDK 17, so it runs on a stock `ubuntu-latest` runner. |
| Build | `build.sh` needs the Android SDK (build-tools **37.0.0**, `platforms/android-30`) and signs with `keystore/car-launcher.keystore`, which is git-ignored (correctly). Paths default to Homebrew on macOS but read `ANDROID_SDK_ROOT` and `JAVA_HOME`, so CI can override them. |
| Branch protection | `GET /repos/.../branches/main/protection` **and** `/rulesets` both return **403 "Upgrade to GitHub Pro or make this repository public to enable this feature."** On the free plan, a private repo cannot have branch protection or rulesets. |
| Head unit | Connected now over wireless adb (`adb devices` shows one device). `adb exec-out screencap -p` can take screenshots. |
| Themes | `theme.json` "Neon" has 4 time-of-day palettes (**night, dawn, day, dusk**) and 3 accents (**Cyber, Acid, Ember**). `MainActivity.readThemeOverride` already accepts a theme extra on its launch intent and calls `ThemeHost.force(phase)`, so each phase can be shown on demand. The accent can't be switched at runtime yet. |
| Pages | Drive and Media are built. Apps is still a placeholder (plan step 04 not started). |
| Your other repos | All 8 of your repos that have a LICENSE use **MIT**. |
| Sensitive content | `docs/head-unit-access.md` contains the unit's developer-password formula. `build.sh` contains the stock `android` keystore password for a self-generated local key. Both are fine while the repo is private. |

## 3. What I propose, item by item

### 3.1 README.md
- A one-line pitch, a hero screenshot, then a **theme gallery**: Drive and Media in each of the
  4 phases (8 images), plus the web remote (`remote.html`) at a phone-sized viewport.
- Sections: features; the hardware it runs on (a generic 1280×720 Android head unit); how it's built
  (no Gradle: aapt2 → javac → d8 → apksigner, and why); quick start (`./test.sh`, `./build.sh`,
  `adb install`); project layout; roadmap (Apps page, phone remote); a docs index linking the specs.
- A status badge for the CI workflow.

### 3.2 Screenshots (`docs/screenshots/`)
- Taken from the real unit. For each phase: launch with the theme extra, swipe to the page, run
  `screencap`, then reset the theme to `auto`. Each image is 1280×720. I'll compress them with
  `pngquant` if it's installed, to keep the repo small.
- **Personal data:** the Media page shows whatever is playing, and the Drive page shows the **place
  name and the map around the car's location**. I'll check every image before committing it, and blur
  or retake any that show where you are or live. **Decision for you (Q3).**
- **Accents:** showing Cyber, Acid and Ember needs either a rebuild per accent or a small code change
  (an accent extra like the theme one). Proposed: **phases only for now**, and accents later with the
  Apps page.

### 3.3 LICENSE
- **Option A: MIT.** It matches your other 8 repos. Anyone may reuse the code once the repo is public.
- **Option B: All rights reserved** while private (no license file, or a short proprietary notice),
  and decide later.
- Recommended: **MIT**. It's what you use everywhere, and it has no effect while the repo is private.

### 3.4 GitHub Actions (`.github/workflows/ci.yml`)
Runs on pushes and pull requests to `main`:
1. **Test job:** set up JDK 17 (`actions/setup-java`), then run `./test.sh`.
2. **Build job:** install Android build-tools 37.0.0 and platform 30 (`android-actions/setup-android`),
   then run `./build.sh` with a **throw-away key generated in CI**, so the real keystore never leaves
   your Mac. Upload the APK as a workflow artifact, which proves the build works on a clean machine.
- `test.sh` and `build.sh` use the Homebrew `JAVA_HOME` and SDK paths only as *defaults*. CI sets the
  environment variables, so I don't expect any script changes. If build-tools 37 can't be installed on
  the runner, I'll use the newest available version and note it.
- Cost: private repos get 2,000 free Actions minutes a month on the free plan, and this workflow takes
  about 3 minutes a run.
- This also adds the "GitHub test workflow" that your CLAUDE.md says doesn't exist yet. I'll update
  that line only if you want me to (Q5).

### 3.5 Branch protection: **not possible as asked**
Three options:
- **A:** Do without it while the repo is private, and protect `main` the day it goes public.
  CONTRIBUTING will document the exact `gh api` command, ready to run. **Recommended.**
- **B:** Upgrade to GitHub Pro (about $4 a month) and turn it on now.
- **C:** Make the repo public now. You said private for now, so I don't recommend this.
- Note: your CLAUDE.md says "commit and push" goes straight to `main`, so a "require a pull request"
  rule would also change how we work. If you pick B, I'd block only force-pushes and deleting `main`,
  and require CI to pass on pull requests.

### 3.6 Contribution and community files
- `CONTRIBUTING.md`: the spec → plan → build → test → review flow from your CLAUDE.md; how to run the
  tests and the build; code style (Java 8 source level, no Gradle, no new dependencies without a spec);
  commit rules (no AI attribution lines); the branch-protection command for later.
- `.github/pull_request_template.md`: what and why, the spec link, `./test.sh` output, an on-unit
  check, and screenshots.
- `.github/ISSUE_TEMPLATE/`: a bug report (unit model, Android version) and a feature request.
- `CODE_OF_CONDUCT.md` (Contributor Covenant 2.1).
- `SECURITY.md`: report problems privately; the web remote has no pairing yet (see §3.7).
- `.editorconfig`, `CHANGELOG.md` (0.1.0 is this state), and the repo **description and topics**,
  set with `gh repo edit`.
- Dependabot for GitHub Actions versions only, since there are no package dependencies.
- `.gitignore`: add `.claude/`, so Claude's working folders never get committed.

### 3.7 Before it ever goes public (a checklist only, not done now)
- Move the developer-password formula out of `docs/head-unit-access.md`, or out of the repo.
- The web remote has **no pairing**: anyone on the hotspot can control the unit. SECURITY.md will say so.
- The screenshots must not show your location or personal media.

## 4. Risks
- The Android setup on the CI runner may need a version tweak. This is low risk and fixable in one run.
- Screenshots need the unit on and awake. Forcing a theme changes the live screen while I take them,
  and I reset it to `auto` afterwards.
- Personal data in screenshots (the map, the place name, what's playing). Handled by Q3.

## 5. Out of scope
Changes to the launcher's code, the Apps page, the phone remote, and releases or tags (a "build the
APK on a tag" job could come later).

## 6. Open questions
1. **License:** MIT (recommended), or all rights reserved for now?
2. **Branch protection:** A, wait until the repo is public (recommended); B, GitHub Pro now; or C?
3. **Screenshots:** may I drive the unit over adb to take them? Should the map and place name be
   blurred, or is your location fine to show in a private repo? (It would need redoing before the repo
   goes public.)
4. **CI build job:** include it (recommended), or tests only?
5. Once CI is green, should I update the "no GitHub test workflow yet" line in your `~/.claude/CLAUDE.md`?

## 7. Decisions (2026-12-07) and what going public adds

Answers: Q1 **MIT** · Q2 superseded: the repo **goes public**, so branch protection is free and gets
switched on · Q3 **yes, over adb; blur the map** · Q4 **CI build job included** · Q5 **yes**, update the
CLAUDE.md line once CI is green.

### 7.1 Privacy audit for a public repo (evidence: `git grep` over all tracked files, `git log`)

| # | Finding | Personal or confidential? | Action |
|---|---|---|---|
| 1 | `docs/head-unit-access.md`: the developer-password formula and an example | Confidential (your neon spec §6 already says it stays private) | Move to a git-ignored `private/` folder. Not in the public repo. |
| 2 | Commit author: your personal Gmail address | Personal | Public commits use GitHub's no-reply address `61990548+Dian-Us-Suqlain@users.noreply.github.com` (repo-local `git config`). |
| 3 | Commit `83c9861` (already on GitHub) contains #1 and #2 | Both | Deleting the files in a new commit leaves them in history. See §7.2. |
| 4 | `fallbackCity` Lahore city centre (31.5204, 74.3587) in `theme.json`, `ThemeSpec`, tests and one plan doc | City-level only, a public landmark, not an address | Keep (recommended; it's the default the sun and weather code need and the tests check). Swapping it for a neutral city is a 15-minute change if you'd rather. |
| 5 | Hotspot IP `172.20.10.5` | No: it's the default subnet of every iPhone hotspot | Keep. |
| 6 | Head unit model `auto_rk_t10`, "Kenwood-badged generic board" | No: it's hardware, not you | Keep. |
| 7 | `ic_l_spotify`/`ic_l_youtube` (Simple Icons brand logos) on the Media page source chips | Not personal, but your neon spec §6 rules out brand logos in the public build (trademarks) | Swap them for generic Lucide glyphs (`music`, `play`/`clapperboard`); the labels still say "Spotify" and "YouTube" in plain text. This is a small code change, rebuilt and tested on the unit. |
| 8 | Screenshots: map, place name, Wi-Fi SSID (likely your iPhone's name), Bluetooth device name, now-playing, weather/place | Personal | Blur the map and place name (your ask), **and also** blur the SSID, the BT device name and the now-playing title/artist/art. Every image is checked by eye before it's committed. |
| 9 | Fonts (Inter, Space Grotesk: SIL OFL, licences bundled), Lucide glyphs (ISC), OSM tiles ("© OpenStreetMap contributors" shown) | Third-party licences | Credit them in the README and a `NOTICE` file. |

### 7.2 How to publish without the old history (no force-push)

Your CLAUDE.md forbids force-pushing, so the history can't be rewritten in place. Proposed:
1. **Rename** the current private repo to `car-screen-private`. It keeps the full history and the private
   docs, and stays private. Nothing is deleted. You can delete it yourself later if you want.
2. **Create a new public `car-screen`** whose first commit is the cleaned tree, authored with the
   no-reply address. Local `main` becomes that clean history. The old local history stays on a local
   branch `private-history`, pushed only to `car-screen-private`.
3. Remotes: `origin` → public `car-screen`, `private` → `car-screen-private`.
4. Your memory pointer to `docs/head-unit-access.md` gets updated to the new `private/` path.

Alternatives (not recommended): delete and recreate the repo (destructive, needs the `delete_repo` scope),
or rewrite history and force-push (forbidden).

### 7.3 Branch protection on the public repo
- Block force-pushes and deleting `main`.
- Require the CI checks (`test`, `build`) to pass **on pull requests**.
- **Don't** require a pull request for your own pushes: your workflow pushes straight to `main` on
  "commit and push". Admins bypass, so your direct pushes still work.
