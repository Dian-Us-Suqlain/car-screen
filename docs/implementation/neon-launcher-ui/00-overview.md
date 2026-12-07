# Implementation plan: neon launcher UI

Status: **draft, awaiting approval**
Date: 2026-12-06
Spec: [neon-launcher-ui.md](../../specs/neon-launcher-ui.md) (approved 2026-12-06, with the recommended answers)
Design contract: canvas demo https://claude.ai/artifact/E9Ny8o6TgvfYS9Sjy3EKhM (version `1796576519-cb58`)

## Decisions taken from the spec (owner: "go with your recommendations")

| Question | Decision |
|---|---|
| Rendering | **Native Java views + custom Canvas views**, no Gradle, same `build.sh` |
| Status bar | Owner tries the factory "show status bar" toggle; launcher **scales a 1280×720 design canvas** to whatever height is left, so both outcomes work |
| Map | Raster tiles via existing `MapMath`, **tile URL in `theme.json`**, default OpenStreetMap with attribution, proper User-Agent and a disk cache; night/dusk/dawn styling by colour filter |
| Gear bands | N / <10 / <25 / <40 / <60 / 60+ km/h, with ~3 km/h down-shift hysteresis, editable in `theme.json` |
| Licence | **MIT** for our code; repo name and GitHub account decided at publish time |
| Personal touches | Fallback city **Lahore** in the owner's build; public build uses a generic default; no car-name greeting for now |

## Where we start

- `MainActivity.java` (1,115 lines) holds today's whole UI: header, tile grid, OSM map card, now-playing bar,
  drawer, theme switch (`core/Theme`, fixed 19:00/07:00).
- Pure core with Mac tests: `Router`, `HttpServer`, `MapMath`, `Theme`, `NowPlayingFormat`, `Pairing`,
  `CommandCodec`, `Hmac`. `./test.sh` → **76 passed**.
- The launcher is 39 MB PSS on the unit. The phone remote (HTTP `:8080`) must keep working throughout.

## Target code layout

```
app/src/com/carscreen/launcher/
  MainActivity.java          thin: builds the pager, owns lifecycle, wires sources → pages
  core/                      pure Java, Mac-tested (no android.*)
    SunTimes, ThemePhase     sunrise/sunset + Dawn/Day/Dusk/Night (replaces fixed-hour Theme logic)
    Palette, ThemeSpec       colour tokens, accents, gear bands, tile URL, favourites, fallback city
    JsonLite                 tiny JSON reader for theme.json (org.json is not on the Mac JVM)
    GearEstimator            bands + hysteresis + shift hint
    SpeedFilter, TripStats   smoothing, parked clamp, interpolation target, avg/max/drive time
    Spectrum                 simulated beat spectrum + real-FFT banding + fallback decision
    NeonColor                hsl→argb, lerp, speed colour
  ui/                        Android views (no logic that tests need)
    NeonPager                3-page horizontal pager: drag, fling, rubber-band edges, dots
    DesignFrame              lays children out in 1280×720 design px, scaled to the real space
    GaugeView, StreakView, GearStripView, MapView, VisualizerView, DiscView, SliderView, GlowCache
  page/
    DrivePage, MediaPage, AppsPage
  src/                       Android data sources
    SpeedSource, PlaceNamer, WeatherClient, AudioViz, SystemControls
app/assets/theme.json        default theme (owner build)
app/assets/fonts/            Inter + Space Grotesk (OFL) + licences
```

## Phases (each ends with an installable APK you can try in the car)

1. [01-shell-and-theme.md](01-shell-and-theme.md): pager, design frame, theme engine (sun phases, palettes,
   cross-fade), `theme.json`, fonts. The old UI is moved into the Apps page temporarily so nothing is lost.
2. [02-drive-page.md](02-drive-page.md): gauge, streaks + ring, gear strip, stats, clock, map card, weather,
   connectivity, mini player.
3. [03-media-page.md](03-media-page.md): now playing, controls, seek, volume, sources, visualiser (real FFT +
   fallback), presets.
4. [04-apps-page.md](04-apps-page.md): real app grid + favourites, quick controls.
5. [05-polish-release-gates.md](05-polish-release-gates.md): performance pass on the unit, `test-feature`,
   `review-feature`, hand-over, docs, public-repo export, commit/push gate.

## Verification spine

- **Automated:** `./test.sh` grows from 76 to roughly 130+ tests (sun, phases, gear, speed, spectrum, JSON, theme).
  Every phase ends green.
- **Build:** `./build.sh` → signed APK; installed with `adb install -r` over wireless ADB.
- **On the unit, per phase:** `adb shell screencap` compared side by side with the demo;
  `dumpsys gfxinfo com.carscreen.launcher framestats` (target: <5% janky frames while swiping/animating);
  `dumpsys meminfo` (target ≤120 MB PSS); remote control still answers on `:8080`.
- **Owner checks:** drive test (speed, gear, map, stats), sunset theme switch, Bluetooth music + bars.

## Rollback

Each phase installs over the previous APK; the previous APK is kept in `build/prev.apk`. The stock launcher
stays installed, so pressing Home → stock launcher (or `adb install -r build/prev.apk`) always recovers.
