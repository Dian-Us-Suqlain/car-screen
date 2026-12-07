# Phase 2: Drive page

Goal: the home page matches the demo with live data.

## Steps

1. **Pure core (test-first):**
   - `SpeedFilter`: input fixes (speed m/s, accuracy, time) → km/h. 3-sample moving average; shows 0 when
     speed < 3 km/h or accuracy is poor; stale after 4 s without a fix → shows 0 + "No GPS" state.
     `displayAt(nowMs)` interpolates linearly between fixes so the gauge glides.
   - `GearEstimator(bands, hysteresis=3)`: N at 0; up-shift at band edge; down-shift only below edge−3;
     `shiftHint` when accelerating and within 4 km/h of the next edge (not in 5th).
   - `TripStats`: avg (moving time only), max, drive time since launch or since the first movement after boot.
   - Mode label: PARKED / CITY <40 / CRUISE <80 / HIGHWAY (thresholds from theme).
2. **`src/SpeedSource`:** `LocationManager` GPS at 1 s / 0 m; feeds `SpeedFilter`, `TripStats` and the
   sun/theme location. Already has location permission.
3. **`ui/GaugeView`:** 270° arc r=150, width 16, track + value + glow. The glow is a pre-blurred arc bitmap from
   `GlowCache`, re-tinted by the colour filter, not blurred per frame. 33 ticks (on/off by speed), labels
   0/40/80/120/160, speed in Space Grotesk 96, KM/H, mode chip. The dotted outer ring rotates at speed/25 rev per 9 s.
4. **`ui/StreakView`:** 24 light streaks (fixed seed, as the demo), drawn as gradient lines, scrolling left at
   rate speed/55, opacity 0 when parked. Masked edges via a gradient shader.
5. **`ui/GearStripView`:** "GEAR · EST", N 1 2 3 4 5 chips (active in speed colour), "SHIFT ↑" fade.
6. **`ui/MapView`:** move the existing tile map out of `LegacyPage`. Tile URL from theme; User-Agent
   `CarScreenLauncher/<version>`; disk LRU cache (50 MB) in `cacheDir/tiles`. Heading-up rotation is optional (off);
   route line + position puck in speed colour; colour filter per phase (Day: none; others: the existing night
   matrix tinted with the palette). The map scrolls with movement, not a fake animation. Overlays: location name, GPS
   sats/accuracy, heading text. Small "© OpenStreetMap" attribution.
7. **`src/PlaceNamer`:** `Geocoder` on a background thread, at most once per 30 s / 150 m; shows the street and
   city; if Geocoder isn't present or fails, shows coordinates.
8. **`src/WeatherClient`:** Open-Meteo `forecast?latitude&longitude&current=temperature_2m,weather_code,
   wind_speed_10m,relative_humidity_2m,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto`. Every 30 min
   and on network-available; cached last result with time; WMO code → Lucide icon + text (pure mapper, tested).
9. **Right column:** clock (12 h, Space Grotesk 80) + date + phase label ("Auto · Night theme · sunrise 6:47 AM"),
   weather card, connectivity card (Wi-Fi: SSID + strength from `WifiManager`; BT: connected device name).
   Tapping Wi-Fi opens the system Wi-Fi panel; tapping BT toggles the adapter.
10. **Mini player bar:** from existing `NowPlaying`; the eq-bars animation runs only while playing.

## Files

New: `core/SpeedFilter.java`, `core/GearEstimator.java`, `core/TripStats.java`, `core/WeatherCodes.java`,
`src/SpeedSource.java`, `src/PlaceNamer.java`, `src/WeatherClient.java`, `ui/GaugeView.java`, `ui/StreakView.java`,
`ui/GearStripView.java`, `ui/MapView.java`, `ui/GlowCache.java`, `page/DrivePage.java`, Lucide icons as
`res/drawable/*.xml` vector drawables (converted by a small script from the icons already used in the demo).
Changed: `page/LegacyPage.java` (map moved out), `MainActivity.java`, `AllTests.java`.

## Tests to add

Gear: every band edge both directions, hysteresis no-flicker sequence (24↔26 oscillation stays in 2nd/3rd
correctly), 0 → N, hint on/off. SpeedFilter: parked clamp, poor accuracy, stale fix, interpolation midpoint.
TripStats: avg excludes stopped time. WeatherCodes: every WMO group maps; day/night icon variants.

## Verify

Install; gfxinfo while the simulated speed sweeps 0→120 (debug intent `--ei fakeSpeed`); with the car moving, owner checks
speed versus the car's speedometer (GPS usually reads 3–5 km/h lower than the dash, which is normal) and gear feel. Screenshot vs demo.

## Progress (2026-12-06)

Implemented and running on the head unit. Unit tests: 151 passed, 0 failed (`./test.sh`).

**Built:** `page/DrivePage`, `ui/` GaugeView, RingView, StreakView, GearStripView, MapView, PuckView,
EqBarsView, TransportButton, Icons; `data/` SpeedSource, PlaceNamer, WeatherClient, Connectivity;
`core/` SpeedFilter, GearEstimator, TripStats, Weather (with tests). Debug extra
`--ez com.carscreen.launcher.FAKE_DRIVE true|false` simulates a drive.

**Deviations from the plan**
- Package `data` instead of `src`.
- Needed `ACCESS_WIFI_STATE` (first build crashed on resume without it); `Connectivity.refresh()`
  now never throws.
- Fonts fall back to `sans-serif` for glyphs Inter/Space Grotesk lack.
- **Frame rate: the Drive loop runs at a steady 30 fps, not 60.** This ROM has partial screen
  updates off (`debug.hwui.use_partial_updates=false`), so every frame repaints all 1280×720 px,
  and the Mali-G31 needs 13–16 ms of GPU for this page even after the work below. At 60 fps that
  gave 84–96 % janky frames (uneven 40–60 fps). Paced at 30 fps: frame interval median 33.3 ms,
  p90 36.5 ms, 0 of 120 frames over budget, GPU median 11 ms.
- GPU work cut before pacing: tiles re-coloured once off the main thread into RGB_565 (no per-frame
  colour matrix); no full-screen background under the window background; the map card has no fill;
  static groups (right column, stats, gear strip, map overlays, mini player) are GPU layers; the
  dotted ring is its own layer spun by `setRotation`; streaks are one white layer moved by
  `translationX`, tinted by a layer colour filter and faded by view alpha (no redraws); map glide,
  puck pulse and EQ bars are ticked by the page loop instead of each running its own 60 fps loop.
- **Idle when nothing changes:** parked with music paused the page draws ~2 frames/s (22 in 10 s);
  the puck pulses only while moving, parked GPS jitter under 3 px is ignored, the streak fade
  settles exactly. Parked with music playing: ~31 fps (EQ bars), GPU median 9 ms.
- Streak box clips itself to its outline (`clipChildren` only clips a child to its own bounds).

**Measured on the unit:** PSS 57 MB fresh, 89 MB after driving with tiles cached. No FATAL in logcat.
Screenshots checked: parked night, driving night (City, gear 3), forced Day preview.

**Left for later phases:** finger-swipe jank re-measure (phase 5); real in-car check of GPS speed,
gear bands and place names.
