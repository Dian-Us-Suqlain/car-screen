# Car Screen

[![CI](https://github.com/Dian-Us-Suqlain/car-screen/actions/workflows/ci.yml/badge.svg)](https://github.com/Dian-Us-Suqlain/car-screen/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

A neon home screen for Android car head units: swipeable **Drive**, **Media** and **Apps** pages
that follow the sun from night to dawn to day to dusk, plus a **phone remote** you pair once and keep on
your Home Screen. Plain Java views, no Gradle, no libraries, and under 80 MB of memory on a 2 GB unit.

## Before and after

**Before:** the head unit's stock home screen, as it came from the factory.

![The head unit's stock home screen](docs/screenshots/before-stock.png)

**After:** Car Screen's Drive page on the same unit.

![Car Screen's Drive page, night theme](docs/screenshots/drive-night.png)

> The map shows Badshahi Mosque, Lahore (a debug pin, not the car's real position). Wi-Fi and
> Bluetooth names are blurred in every screenshot.

## Themes

The theme changes on its own with the sun's position (sunrise and sunset worked out on the unit
from GPS, no network). Every colour comes from [`theme.json`](app/assets/theme.json).

| | Drive | Media |
|---|---|---|
| **Night** | ![Drive, night](docs/screenshots/drive-night.png) | ![Media, night](docs/screenshots/media-night.png) |
| **Dawn** | ![Drive, dawn](docs/screenshots/drive-dawn.png) | ![Media, dawn](docs/screenshots/media-dawn.png) |
| **Day** | ![Drive, day](docs/screenshots/drive-day.png) | ![Media, day](docs/screenshots/media-day.png) |
| **Dusk** | ![Drive, dusk](docs/screenshots/drive-dusk.png) | ![Media, dusk](docs/screenshots/media-dusk.png) |

## Features

**Drive page**
- Live map (OpenStreetMap tiles) centred on the car, with the place name and GPS accuracy.
- Speedometer from GPS speed, smoothed, with a "parked" state.
- Estimated gear for a manual car, from road speed alone (there's no RPM signal): N when stopped, 1st up to 10 km/h,
  then 2nd from 10, 3rd from 30, 4th from 50 and 5th from 86 (`gearBands` in `theme.json`).
- Trip average, maximum speed and driving time.
- Clock, date, and the next sunrise or sunset.
- Weather from Open-Meteo: temperature, high and low, wind, humidity, and the US air quality index
  ("AQI 166 · Unhealthy", with the EPA colour).
- Wi-Fi and Bluetooth status.

**Media page**
- One tap to switch source: Bluetooth (phone), Spotify, YouTube or USB. Only installed sources show.
- Now playing for any app that publishes a media session: title, artist, artwork, progress, controls,
  shuffle and repeat.
- A visualiser that reacts to the real audio, with a beat fallback. Tap it to switch style: Bars,
  Wave, Droplets or Pulse.
- Volume slider and sound presets (opens the unit's equaliser).

**Apps page**
- The first Radio open of each drive tunes to FM 106.2, so the radio never starts on static
  (`radioDefault` in `theme.json`; `"off"` turns it off). Later opens keep your station.
  See [quick wins](docs/features/quick-wins.md).

**Phone remote**

<img src="docs/screenshots/remote.png" alt="Phone remote, Media tab" width="260" align="right">

The launcher serves a web app on port 8080. Let the unit join your phone's hotspot, open the address
the Apps page shows (or scan its QR code), add it to the Home Screen and pair it with a 6-digit code
shown on the car. Then the phone has the car's now playing, volume and sources, a live Drive view,
**Send to car** for Maps links and places, the car's apps, and screen controls (page, theme,
brightness, screen off). Every command is signed; nothing on the network can control the car
without pairing. See [the feature page](docs/features/phone-remote.md).

<br clear="right">

## Hardware

Built and tested on a generic 1280×720 Android 11 head unit (Rockchip RK3326, 2 GB RAM, no root).
It should run on most Android 8+ units at that resolution. The layout scales from a 1280×720 design canvas.

## Build and install

You need JDK 17 and the Android SDK command-line tools with `build-tools;37.0.0` and
`platforms;android-30`. There's no Gradle: `build.sh` calls the SDK tools directly
(aapt2 → javac → d8 → zipalign → apksigner). That keeps the build small, fast and easy to read.

```sh
./test.sh                     # unit tests for the pure-Java core (no Android needed)
./build.sh                    # builds build/out/car-launcher.apk
adb install -r build/out/car-launcher.apk
```

Then press Home on the unit and pick **Car Screen** → **Always**. The unit's own home screen stays
installed, and the launcher has a button to go back to it.

- `JAVA_HOME` and `ANDROID_SDK_ROOT` override the default Homebrew paths.
- The first build makes a signing key in `keystore/` (git-ignored). Keep it: Android only accepts an
  update signed with the same key.
- No adb? Run `python3 serve.py` and open `http://<mac-ip>:8000` in the unit's browser to download the APK.

## Project layout

```
app/
  AndroidManifest.xml
  assets/            theme.json, fonts, the phone remote app (remote/)
  res/drawable/      Lucide line icons as vector drawables
  src/com/carscreen/launcher/
    core/            pure Java, unit tested: maths, sun times, gear, trip, HTTP, theme
    data/            Android data sources: location, place names, connectivity
    page/            Drive, Media, Apps pages; pairing card and phone remote sheet
    ui/              custom views: gauge, map, visualiser, pager, theme host
tests/               AllTests.java + test vectors
scripts/             icon generator, privacy check, screenshot blur
docs/                specs, implementation plans, screenshots
```

## Roadmap

- Done: **quick wins** ([feature page](docs/features/quick-wins.md)): gear ranges, FM 106.2, air quality,
  visualiser styles.
- Next, from the [feasibility report](docs/specs/ideas-backlog.md), in this order:
  - **Daily use:** namaz times, startup greeting, destination prompt, journeys, todos, news.
  - **Map layers:** traffic signals, aircraft, camera spots, offline cache.
  - **Look and feel:** weather themes, more themes, sports mode, games.
- Later: polish and quality checks for the neon UI (plan step 05), theme accents switchable on the unit.

## Docs

Every piece of work starts with a spec and a plan, kept in [`docs/`](docs):

- Specs: [neon launcher UI](docs/specs/neon-launcher-ui.md) · [custom launcher](docs/specs/custom-launcher.md) ·
  [phone remote](docs/specs/phone-remote.md) · [repo setup](docs/specs/repo-setup.md)
- Features: [phone remote](docs/features/phone-remote.md)
- Plans: [neon launcher UI](docs/implementation/neon-launcher-ui/00-overview.md) ·
  [phone remote](docs/implementation/phone-remote/00-overview.md) ·
  [repo setup](docs/implementation/repo-setup/00-overview.md)
- [Changelog](CHANGELOG.md) · [Contributing](CONTRIBUTING.md)

## Credits

Inter and Space Grotesk fonts (SIL OFL 1.1), Lucide icons (ISC), map data © OpenStreetMap
contributors (ODbL), weather by Open-Meteo, air quality by Open-Meteo from Copernicus CAMS (both CC BY 4.0). Details are in [THIRD_PARTY.md](THIRD_PARTY.md).
Not affiliated with Apple, Google, Spotify or the head unit's maker. App names are their owners' trademarks.

## License

[MIT](LICENSE) © 2026 Dian Us Suqlain
