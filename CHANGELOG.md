# Changelog

All notable changes to this project are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- **Radio on FM 106.2:** the first Radio open of each drive (Apps page, All apps or the phone remote)
  tunes the unit's radio to a default station, so it never starts on static. Later opens keep your
  station. `radioDefault` in `theme.json` (`"off"` turns it off).
- **Visualiser styles:** tap the Media page visualiser to switch between Bars, Wave, Droplets and Pulse;
  the choice is kept.
- **Air quality:** the weather card shows the US AQI with its category and EPA colour
  (Open-Meteo air quality, Copernicus CAMS).
- **Phone remote ("Car Remote"):** a Home Screen web app paired with a 6-digit code (QR code for the
  address on the car). Media with artwork, seek, shuffle and repeat; volume, mute and sources; a live
  Drive tab; **Send to car** for Google/Apple Maps links, coordinates and places; the car's apps;
  page, theme, night mode, brightness and screen off. Up to 4 phones, each can be forgotten from the
  phone or the car. Signed, replay-proof commands; rate-limited pairing with lock-outs.
- Dev server with a fake car (`scripts/remote-dev.sh`) and Node tests for the phone app.
- **Apps page:** favourite cards, a grid of installed apps from `theme.json`, an All apps sheet, and
  quick controls (brightness, volume, Wi-Fi, Bluetooth, night mode, screen off). Auto-dim per sun phase.
- README: a before-and-after comparison with the unit's stock home screen.
- Debug extra `FAKE_PLACE` ("lat,lon") pins the Drive page to a place, for screenshots that mustn't
  show where the car really is.

### Changed
- New gear estimate ranges (`gearBands` in `theme.json`): 2nd from 10 km/h, 3rd from 30, 4th from 50, 5th from 86.
- README screenshots show Badshahi Mosque, Lahore, instead of a blurred map.
- Favourite cards centre their icon and labels.

### Fixed
- Weather card: the details sat against the description instead of on the right edge, and the
  temperature's "°" could disappear when the description was shorter than the temperature.

### Removed
- The open web remote page and its endpoints (`/api/launch`, `/api/key`, `/api/vol`, `/api/status`):
  replaced by the paired phone remote.
- The old CarPlay-style home screen (replaced by the Apps page).

## [0.1.0] - 2026-12-07

First public version.

### Added
- Neon launcher shell: swipeable pages, a page pill, and a 1280×720 design canvas scaled to the screen.
- Themes that follow the sun (night, dawn, day, dusk), all driven by `theme.json`.
- **Drive page:** live OpenStreetMap map, place name, GPS speedometer, estimated gear, trip stats,
  clock, sunrise and sunset, Open-Meteo weather, and Wi-Fi and Bluetooth status.
- **Media page:** source switcher (Bluetooth, Spotify, YouTube, USB), now playing from media sessions,
  audio visualiser with a beat fallback, volume, and sound presets.
- Web remote on port 8080: launch apps, control playback and volume.
- `test.sh` (171 unit tests for the pure-Java core) and the Gradle-free `build.sh`.
- Repo setup: README with screenshots, MIT license, third-party notices, contributing guide, code of
  conduct, security policy, issue and pull request templates, and CI (tests, privacy check, APK build).
- `scripts/privacy-check.sh` and `scripts/blur-regions.py`, to keep personal data out of the repo.

### Changed
- Streaming source chips use generic Lucide icons instead of brand logos, and the remote's CarPlay
  tile uses a plain screen glyph (▣) instead of the Apple logo.

[Unreleased]: https://github.com/Dian-Us-Suqlain/car-screen/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/Dian-Us-Suqlain/car-screen/releases/tag/v0.1.0
