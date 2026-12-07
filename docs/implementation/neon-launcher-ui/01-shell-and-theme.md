# Phase 1: shell, scaling and theme engine

Goal: the new skeleton runs on the unit. Three swipeable pages, correct scaling, and the sun-based theme
with all four palettes and three accents. The Drive page is a placeholder; today's tiles and map live on
page 3 until phase 4 replaces them.

## Steps

1. **Status bar (owner, 1 min):** Factory settings (0000) → Status Bar → "Show status bar" OFF → reboot.
   I then check `dumpsys window | grep ITYPE_STATUS_BAR`. If it reappears or breaks something, switch it back on;
   the scaling in step 3 covers both cases.
2. **Pure core (test-first):**
   - `SunTimes.compute(lat, lon, dayOfYear, utcOffsetMin)` → sunrise/sunset minutes (NOAA; same maths as the demo).
     Polar day/night returns flags instead of NaN.
   - `ThemePhase.of(minuteOfDay, sun)` → Dawn (rise−45…rise+30), Day, Dusk (set−45…set+30), Night;
     `nextSwitchMinute(...)`. `core/Theme` keeps its API but delegates; the old fixed-hour rule stays as
     the fallback when there is no location at all.
   - `JsonLite`: objects, arrays, strings (with escapes), numbers, booleans, null; clear errors with offset.
   - `Palette` (19 colour tokens per phase, from the demo) + `ThemeSpec.parse(json)` with defaults for
     every missing key, so a broken `theme.json` falls back to the built-in theme rather than crashing.
   - `NeonColor`: `hsl`, `lerpArgb`, `speedColor(lo, hi, speed, light)`.
3. **`ui/DesignFrame`:** a ViewGroup that measures the real area (after insets) and lays out children in
   1280×720 design px, applying one uniform scale and centring. All later views use design px.
4. **`ui/NeonPager`:** 3 pages side by side, translationX on a hardware layer. Drag with a 110 px threshold or fling
   velocity, rubber-band at the ends (×0.3), 500 ms decelerate. Page pill (◀ dots ▶) at the demo's position.
   Child views get `onPageVisible(bool)` so off-screen pages stop animating.
5. **Theme application:** a `ThemeHost` holds the current `Palette` + accent and notifies listeners. On phase change it
   animates a 0→1 blend over 800 ms (`lerpArgb` per token). A `Handler` re-checks at `nextSwitchMinute`
   and on `TIME_TICK`.
   Location for the sun comes from the last known GPS fix, then `theme.json` `fallbackCity` (Lahore 31.5204, 74.3587).
6. **Fonts:** download Inter and Space Grotesk (OFL) TTFs into `app/assets/fonts/` with `OFL.txt`; loaded once with
   `Typeface.createFromAsset`.
7. **`MainActivity` slimmed:** build DesignFrame → NeonPager → [DrivePlaceholder, MediaPlaceholder, LegacyPage].
   `LegacyPage` holds today's grid/map/now-bar code moved out of MainActivity unchanged. The remote service,
   boot receiver, notification listener and the `readThemeOverride` intent stay as they are (the intent now forces a phase).
8. **Manifest:** no new permissions yet.

## Files

New: `core/SunTimes.java`, `core/ThemePhase.java`, `core/JsonLite.java`, `core/Palette.java`,
`core/ThemeSpec.java`, `core/NeonColor.java`, `ui/DesignFrame.java`, `ui/NeonPager.java`, `ui/ThemeHost.java`,
`page/LegacyPage.java`, `assets/theme.json`, `assets/fonts/*`.
Changed: `MainActivity.java` (shrinks), `core/Theme.java` (delegates), `tests/AllTests.java`.

## Tests to add

- Sun: Lahore 2026-12-06 → 06:47 / 16:59 PKT (±2 min); Lahore 21 June; London 21 Dec; Tromsø 21 June (polar day flag).
- Phase boundaries at rise−45, rise+30, set−45, set+30 (±1 minute either side); next-switch across midnight.
- JsonLite: nested objects, escapes (`\"`, `é`), negative/exponent numbers, malformed input → error.
- ThemeSpec: full file parses; empty `{}` gives all defaults; wrong types ignored with defaults kept.
- NeonColor: hsl primaries, lerp endpoints and midpoint, Ember's negative hue range wraps correctly.
- Old `Theme` tests still pass (fallback path).

## Verify

`./test.sh` green → `./build.sh` → install. Swipe across the 3 pages at 60 fps (gfxinfo). `am broadcast` / intent
forcing Day / Dusk / Night shows the palettes cross-fading. Phone remote still works. Screenshot each palette.

## Progress (2026-12-06)

Done and installed on the unit. Deviations from the steps above, all deliberate:
- **No `LegacyPage` class yet.** The old home screen code stays in `MainActivity` and its root view is mounted
  as page 3 (lifted 108 design px so the page pill doesn't cover its now-playing bar). Same result on screen
  with far less churn; the code is removed when the Apps page replaces it in phase 4.
- **`core/Theme` unchanged** (not delegating): nothing calls it any more except its tests. It's deleted in phase 4.
  The sun rule always has a position (GPS or the fallback city), so the fixed-hour fallback isn't needed.
- **Phase re-check uses `TIME_TICK` only** (every minute while visible, plus on resume); no separate Handler.
- **NeonPager gives pages GPU layers while they move** (a standard pager optimisation).

Measured on the unit: cold start 0.92 s; 55 MB PSS; swipe test 7–14% "janky" by gfxinfo, but mostly
"high input latency" from `adb input swipe` injection. Draw-side deadline misses ~4% (15/369). To be
re-measured with real finger swipes in phase 5. Tests: 117 passed (41 new).
**Status bar (step 1) resolved differently:** the factory "Status Bar" section has no switch that removes the bar;
it only chooses which buttons it shows (`ro.config.show_power`, `show_volume_up`, … read by SystemUI). The launcher
now hides the status bar for its own window (`WindowInsetsController.hide(statusBars | navigationBars)` +
`FLAG_FULLSCREEN`, swipe from the top edge shows it briefly). Confirmed on the unit: `ITYPE_STATUS_BAR visible=false`
while the launcher is showing; the design renders at scale 1.0 (full 1280×720). Other apps keep their status bar.
