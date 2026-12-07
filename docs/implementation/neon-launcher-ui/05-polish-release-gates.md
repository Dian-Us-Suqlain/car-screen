# Phase 5: polish, quality gates, open-source export

## Steps

1. **Performance pass on the unit:** 2 minutes of swiping + speed sweep + visualiser, recorded with
   `gfxinfo framestats` and `meminfo`. Targets: <5% janky frames, ≤120 MB PSS, first frame <1.5 s after boot
   (`am start -W`). Fix the top offenders (usually overdraw, or a shader re-created per frame).
2. **Polish:** press states, spacing against the demo screenshots, fade-ins on boot, the "No GPS" and "Offline" states,
   About sheet (licences + Open-Meteo + OSM attribution).
3. **`test-feature` skill:** full run, report saved per the skill.
4. **`review-feature` skill:** review against this plan and the spec; fix confirmed findings; re-run `test-feature`.
5. **Hand-over:** what to try in the car (checklist: speed/gear on a drive, sunset switch, BT music bars,
   volume knob ↔ slider, brightness, apps).
6. **Docs:** update `docs/` (feature notes, troubleshooting: visualiser fallback, WRITE_SETTINGS grant, status bar
   toggle), changelog.
7. **Open-source export** (only after you're happy with it in the car):
   - `scripts/export-public.sh` copies the app, tests, `build.sh`, `test.sh`, a public `README.md`, `LICENSE` (MIT),
     `THIRD_PARTY.md` (Lucide ISC, Inter/Space Grotesk OFL, Open-Meteo CC BY 4.0, OSM ODbL) into a clean folder.
   - Leaves out: `keystore/`, `private/head-unit-access.md`, `private/cleanup-log.md` (both git-ignored since 2026-12-07), pairing material, `build/`.
   - Public `theme.json` uses a generic fallback city and no personal favourites.
   - A **privacy check** in the script fails the export if it finds the hotspot IPs, device serials, phone/Bluetooth
     names, email, or the dev-password note.
   - README: install via browser download or ADB, how to set as Home, how to theme, tested hardware, the
     Open-Meteo non-commercial note, the OSM tile policy note (bring your own tile URL for heavy use).
8. **Git:** car-screen isn't a repo yet. I'll ask you "commit" or "commit and push" and confirm the repo name and
   account. No Claude co-author or "generated with" lines anywhere.

## Verify

Gates 3–4 green; your in-car check passes; the privacy check passes on the exported folder.
