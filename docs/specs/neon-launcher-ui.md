# Spec: Neon launcher UI (swipeable Drive / Media / Apps) + open-source theme

Status: **approved 2026-12-06** (owner: "go with your recommendations"; decisions in [plan 00-overview](../implementation/neon-launcher-ui/00-overview.md))
Date: 2026-12-06
Project: `~/Projects/car-screen`
Design reference: canvas demo https://claude.ai/artifact/E9Ny8o6TgvfYS9Sjy3EKhM (version `1796576519-cb58`)

## 1. Goal

Replace the current phase-1 home screen with the approved neon design: three swipeable pages
(**Drive**, **Media**, **Apps**) with speed-linked animation, a simulated gear for the manual
Wagon R, and a theme that follows the sun (Dawn / Day / Dusk / Night). It must look polished
enough that people ask where the screen came from. It must also stay smooth on this weak head
unit.

Second goal: publish it as an **open-source launcher/theme on GitHub** that other owners of
similar Android head units can install and re-theme, without any of the owner's personal data.

## 2. What the demo shows (the target)

| Page | Contents |
|---|---|
| **Drive** (home) | Live map card (location name, GPS fix, heading) · 360 px speed gauge (colour shifts with speed, ticks, light streaks + rotating ring that speed up with the car) · mode chip PARKED/CITY/CRUISE/HIGHWAY · **gear strip N 1 2 3 4 5 "EST" + "SHIFT ↑" hint** · trip stats AVG / MAX / DRIVE time · clock + date + theme-phase label · weather card · Wi-Fi / Bluetooth card · mini music bar |
| **Media** | Source switcher (Bluetooth, Spotify, YouTube, Radio, USB) · spinning disc · title/artist · draggable seek bar · shuffle / prev / play / next / repeat · vertical touch volume slider + mute · **64-bar audio visualiser** · sound presets (Flat, Bass+, Vocal, Rock, Night) · up-next |
| **Apps** | 4 favourite cards · 12-app grid · quick controls: brightness, volume, Wi-Fi, Bluetooth, night mode, screen off |
| Global | Page pill (◀ ● ● ● ▶), swipe and drag between pages, 3 neon accents (Cyber / Acid / Ember), 4 time-of-day palettes fading into each other |

## 3. The device (relevant facts)

| Item | Value | Source |
|---|---|---|
| SoC / GPU | Rockchip RK3326, 4× Cortex-A35, Mali-G31 MP2 | confirmed earlier |
| RAM | 2 GB | confirmed earlier |
| Android | 11 (API 30), not rooted, ADB as shell (uid 2000) | confirmed |
| Screen | 1280×720 @ 160 dpi; nav bar now off; status bar still on (~72 px) | confirmed |
| Google Play | yes, signed in | confirmed |
| Current launcher | plain Java views, no Gradle, `build.sh` (aapt2 + d8), min SDK 26 / target 30 | `build.sh` |
| Existing pure code | `core/Theme` (fixed 19:00/07:00 day–night), `core/MapMath` (tile maths), `NowPlaying` (MediaSession), `core/Router`, `HttpServer`, `Pairing`, `CommandCodec` | source |

### Checked on the unit (2026-12-06, ADB over Wi-Fi)

| Check | Result | What it means |
|---|---|---|
| Refresh / GPU | 60 Hz · Mali-G31, OpenGL ES 3.2 | 60 fps target is realistic; GPU is entry-level, so blur/glow must be cached |
| RAM | 2.0 GB total, **~770 MB available** | Room for us, but a WebView UI would eat a large share |
| Current launcher memory | **39 MB PSS** | Native views are very light; budget for the new UI stays ≤120 MB |
| WebView | Chrome WebView 158 (current) | Option B would work technically; it's ruled out on weight, not version |
| Google services | Play Store + Play services present, fused location active | `Geocoder` (street names) should work; confirmed in phase 1 with one call |
| GPS | Provider active, 1 s updates already used by other apps | Speed at ~1 Hz as planned |
| Status bar | **72 px** high, visible (`[0,0][1280,72]`) | Q2 still open |
| Music volume | `STREAM_MUSIC` 0–30, currently 17 | `AudioManager` volume exists; whether the MCU follows it is checked by ear in phase 3 |
| Brightness | System value 71/255, manual mode | Settings-based brightness is in use; needs `WRITE_SETTINGS` grant |
| Bluetooth music | `com.android.bluetooth` publishes a **MediaSession** (AVRCP) | Title/artist/controls for phone music work through `NowPlaying` |
| Vendor apps | `com.imotor.btmusic`, `.music`, `.video`, `.avin`, `.videoin`, `.soundequalizer` (opens via `com.imotor.settings.SOUND_SETTINGS`), Spotify | Real targets for the source switcher and the presets button |
| Visualiser data for BT audio | iPhone music (A2DP sink) is played into Android's **MIXER output** by the BT module's `gocsdk` service as a 44.1 kHz media track (active, −5.5 dB) | Bluetooth audio passes through Android, so `Visualizer` on session 0 (the output mix) **should see the real music**. Confirmed with one real capture in phase 3; the beat fallback stays for sources that bypass the mixer (e.g. radio, AV-in) |

## 4. How others do it

- **AGAMA Car Launcher** (paid, 4.5★ / ~45k reviews) and **CarWebGuru** (free) are the popular head-unit
  launchers. Both are highly customisable with widgets, skins and speedometers, but are generic, look busy and are
  closed source. Nothing in their public material shows automatic sunrise/sunset theming.
- **Open-source launchers** (e.g. *Mini Car Launcher*, *carl*, *Open Launcher*) offer light/dark as
  "forced" or "follow system", not "follow the sun", and none has a speed-reactive design.
- **Car makers' own systems** (Android Automotive, CarPlay) switch day/night from the car's light sensor or
  headlight state, and dim the screen at night. Without a light sensor, the sun position from GPS is
  the usual substitute.

Our gap to fill: a **single, cohesive, animated design** (not a widget kit), automatic sun-based theming,
and a manual-gear estimate, all open source.

## 5. Options and recommendation

### 5.1 How to draw the UI

| Option | Pros | Cons |
|---|---|---|
| **A. Native Java views + custom Canvas views (recommended)** | Matches today's build (no Gradle). Lowest RAM and fastest start on 2 GB / Mali-G31. Full control over 60 fps animation; each animated element is its own hardware layer. No dependency on the unit's WebView version. | Every screen is hand-built in code; slower to restyle than HTML. |
| B. WebView hosting the demo HTML | Re-uses the demo almost as-is; restyling is easy; themes are just CSS. | Chromium WebView costs ~100–200 MB RAM and is the slowest path for 64 animated bars + blur glow on this GPU. It depends on the unit's WebView version. Speed, media and settings would need a JS bridge. Boot to first frame is slower. |
| C. Kotlin + Jetpack Compose | Modern, declarative, good animation APIs. | Needs Gradle + Kotlin + Compose runtime (~5–8 MB APK, more RAM). It would mean rebuilding the toolchain and rewriting the existing Java. Compose on a Cortex-A35 has noticeable start-up cost. |

**Recommendation: A.** The demo is the visual contract; we re-implement it natively. Expensive effects
(CSS blur glow) become pre-rendered glow bitmaps or `BlurMaskFilter` drawn once and cached, not
per-frame blurs.

### 5.2 Speed and gear

- **Speed** comes from GPS (`Location.getSpeed()`, m/s → km/h), about 1 Hz on head-unit GPS. It is smoothed with a
  short moving average. Below ~3 km/h with poor accuracy it shows 0, so the gauge doesn't wander while parked.
  Animation between fixes is interpolated so the gauge moves smoothly, not in 1-second jumps.
- **Gear estimate** uses the owner's bands: N at 0 · 1 below 10 · 2 for 10–25 · 3 for 25–40 · 4 for 40–60 · 5 at 60+ km/h. It uses
  **hysteresis**: shift up at the band edge, but shift down only ~3 km/h below it, so the gear doesn't flicker at
  the boundary. "SHIFT ↑" lights within 4 km/h of the next band while accelerating. The bands live
  in the theme file, so other cars and drivers can change them.
- It is always labelled **EST**. Real gear needs engine RPM. That is a possible later add-on: a Bluetooth OBD-II
  (ELM327) dongle, where gear = the closest match of speed÷RPM to the Wagon R gear ratios. **Out of scope here.**

### 5.3 Map

| Option | Notes |
|---|---|
| **A. Raster tiles drawn with the existing `MapMath` (recommended)** | Small and already half-built. Dark/light look comes from a colour filter or a dark tile style. Tiles are cached on disk. The tile URL is **configurable** in the theme file. |
| B. MapLibre Native + OpenFreeMap vector tiles | Beautiful, fully restylable, no API key; OpenFreeMap has no request limits. But it needs Gradle/AAR, adds ~10–20 MB of native libraries, and is heavy on this GPU. |
| C. Stylised "no real map" (route line only) | Lightest. But it shows no real streets, which weakens the "premium" look. |

Tile-source licences matter for the public release. OSM's own tile servers forbid heavy and app use, so the
public default must be a provider that allows it, or users bring their own URL. **Open question Q3.**

### 5.4 Location name, weather, sun

- **Street / city name:** Android `Geocoder` (works if Google Play services provide a backend, which is likely
  here). Fallback is "no name", showing coordinates only, so we don't call a third-party service by surprise.
- **Weather:** **Open-Meteo**: no API key; data under CC BY 4.0 (attribution shown in Settings/About); the
  free tier is for **non-commercial use**, under 10,000 calls/day. We poll every 30 min while there is a
  network, so ~48 calls/day. Fine for personal and open-source use, and the README will repeat the
  non-commercial condition.
- **Sun phases:** the NOAA sunrise/sunset formula (already in the demo, checked against Lahore today: 06:47 /
  16:59 PKT), from the **GPS position** (last known position, falling back to a configured home city). It replaces
  the fixed 19:00/07:00 rule in `core/Theme` with four phases: Dawn (rise −45 → +30 min), Day,
  Dusk (set −45 → +30 min), Night. Phase changes cross-fade over ~1 s. Pure Java, unit-tested.

### 5.5 Media page

- **Now playing / controls:** the existing `NowPlaying` (MediaSession via the notification listener) gives title, artist,
  position, play/pause/next/prev and seek for Spotify, YouTube and other apps. For the unit's own Bluetooth music, whether it
  publishes a MediaSession needs **checking**; if not, controls go through media key events.
- **Source switcher:** launches or brings forward the chosen app (BT music, Spotify, YouTube, the unit's radio, its USB
  player) using the real package names found on the unit.
- **Visualiser:** `android.media.audiofx.Visualizer` on the global output (session 0) gives real FFT bars. On this unit Bluetooth music is mixed by Android (checked), so real bars are expected for phone music. It
  needs `RECORD_AUDIO` + `MODIFY_AUDIO_SETTINGS`. **Risk:** on many head units Bluetooth and radio audio is routed
  by the MCU/BT chip straight to the amplifier and never passes through Android's mixer, so the visualiser
  only reads silence. **Fallback:** the demo's beat-driven simulation, gated by play/pause and volume.
  We pick automatically: if real data stays at zero for ~3 s while playing, switch to the simulation.
- **Volume:** `AudioManager` STREAM_MUSIC. **Check:** some units drive volume through the MCU and ignore it;
  then we use the vendor's volume broadcast, if one exists.
- **Sound presets:** Android's `Equalizer` on session 0 is deprecated and unreliable. Presets will **open the unit's own
  Equalizer app**, plus the visualiser weighting the demo shows. Real EQ control is only possible if the vendor
  app exposes an interface (to investigate; it is not promised).

### 5.6 Apps page and quick controls

- **App grid:** real installed apps (`PackageManager`, launcher intents) with **their real icons**. Favourites and
  order are configurable. This also avoids shipping brand logos (see §6).
- **Brightness:** system brightness needs the `WRITE_SETTINGS` special permission (granted once by the owner on
  the unit). **Check** whether the unit's MCU overrides it. Night mode lowers brightness further (and could tie into
  the sun phase: dimmer at Night automatically).
- **Bluetooth toggle:** `BluetoothAdapter.enable()/disable()` still works at target SDK 30.
- **Wi-Fi toggle:** apps targeting Android 10+ **cannot** switch Wi-Fi on/off themselves. The tile opens the
  system Wi-Fi panel instead (honest limitation; the demo toggles it directly).
- **Screen off:** a black full-screen overlay plus the lowest brightness, tap to wake. Real screen-off would need device-admin `lockNow()`,
  which may also lock the unit; not worth it.

### 5.7 Status bar

The ~72 px Android status bar still sits on top. Options:
- (a) hide it via the factory "show status bar" toggle (untested, global, like the nav bar fix);
- (b) immersive mode in our activity only (the earlier attempt with the nav bar was ignored by this ROM, so it may not work);
- (c) design for 1280×648.

**Q2.**

### 5.8 Performance budget

- 60 fps target while swiping and animating; first frame under 1.5 s after boot.
- RAM under ~120 MB PSS for the launcher.
- Animations only run on the visible page; the visualiser stops when the Media page is hidden and the
  screen is off. GPS keeps running for the trip stats.
- Network: weather every 30 min, map tiles cached.

## 6. Open-source release

- **Repo content:** the launcher source, `build.sh`, tests, docs, screenshots, and a **theme file** (`theme.json`):
  accents, four palettes, gear bands, mode thresholds, home city fallback, tile URL, favourites. Users re-theme
  by editing it. No code change needed.
- **Strip personal data:** no keystore (users generate their own; `build.sh` documents it), no hotspot IPs, no
  device IDs or pairing keys, no factory/developer passwords (`private/head-unit-access.md`, git-ignored, stays private or is
  scrubbed), placeholder track names only, generic default location.
- **Licences:** our code under **MIT** (or Apache-2.0, Q5) · icons **Lucide (ISC)**, licence file included ·
  fonts **Inter + Space Grotesk (SIL OFL)**, bundled with licence · **no Simple Icons brand logos in the public
  build**: the SVG files are CC0, but the brands are trademarks. The app grid uses each installed app's own icon
  instead · Open-Meteo attribution · map tile attribution.
- **Compatibility:** built for 1280×720 landscape; other resolutions are scaled by a single layout scale factor
  (common sizes: 1024×600, 1280×720, 1920×720). Best-effort, documented as "tested on RK3326 Android 11".
- The iPhone remote (phases 3–4) stays a separate, optional part; the public launcher works without it.

## 7. Delivery phases (for the plan)

1. **Shell:** pager with 3 pages, swipe/drag/indicator, theme engine (palettes, accents, sun phases, cross-fade), `theme.json`.
2. **Drive page:** gauge, streaks/ring, gear estimator, stats, clock, map card, weather, connectivity, mini player.
3. **Media page:** now-playing, controls, seek, volume, source switcher, visualiser (real + fallback), presets.
4. **Apps page:** real app grid, favourites, quick controls.
5. **Polish + performance pass on the unit**, then the open-source repo prep (README, licences, screenshots).

Each phase ships an installable APK, so you can try it in the car between phases.

## 8. Testing

- **Unit tests** (added to `tests/AllTests.java`, which runs on the Mac): sun times against known values
  (Lahore and a high latitude), phase boundaries, gear estimator incl. hysteresis, speed smoothing / parked
  clamp, `theme.json` parsing and defaults, visualiser fallback decision.
- **On the unit:** install via ADB, frame-time check (`dumpsys gfxinfo`), memory (`dumpsys meminfo`),
  real drive test by you (speed, gear, map, theme switch at sunset, Bluetooth music + visualiser).

## 9. Risks

| Risk | Impact | Mitigation |
|---|---|---|
| Visualiser silent for BT/radio audio | Bars don't follow the real music | Automatic beat-driven fallback |
| GPU too weak for glow + 64 bars + map | Stutter | Cached glow bitmaps, one custom View for all bars, pause hidden pages, measure early in phase 1 |
| GPS speed lags ~1 s | Gauge/gear feel late | Interpolation; OBD later if wanted |
| MCU owns volume/brightness | Sliders don't work | Check first; fall back to vendor broadcasts or opening the system control |
| Map tile terms | Public default could break rules | Configurable URL, compliant default (Q3) |
| Status bar can't be hidden | Lose 72 px | Layout scales to the available height |

## 10. Out of scope

Real gear/RPM (OBD-II), turn-by-turn navigation inside the launcher (Maps app handles it), real EQ control
without a vendor interface, multi-language, other car makes' testing, the iPhone remote (separate spec).

## 11. Open questions for you

1. **Rendering:** OK with native Java views (A) rather than WebView (B)? It's more work up front, but it's the
   smooth option on this hardware.
2. **Status bar:** try hiding it with the factory toggle (like the nav bar), or keep it?
3. **Map:** raster tiles (light, configurable), or full vector map (MapLibre, prettier, heavier)? For the
   public default, a free tile provider with attribution, or "bring your own URL"?
4. **Gear bands:** keep N/10/25/40/60, or adjust after a real drive?
5. **Licence:** MIT or Apache-2.0? And the repo name and GitHub account?
6. **Personal touches in your build:** your car name or a custom greeting on the Drive page? Your home city for
   the fallback location (public build would default to a generic city)?

## Sources

- AGAMA Car Launcher listing: https://chrome-stats.com/d/altergames.carlauncher
- CarWebGuru listing: https://cafebazaar.ir/app/com.softartstudio.carwebguru?l=en
- Mini Car Launcher: https://www.github.com/jamal2362/Mini-Car-Launcher
- Open-Meteo terms and licence: https://open-meteo.com/en/terms , https://open-meteo.com/en/license
- OpenFreeMap: https://openfreemap.org
- MapLibre on Android: https://dev.to/mubaraknative/getting-started-with-maplibre-on-android-45df
