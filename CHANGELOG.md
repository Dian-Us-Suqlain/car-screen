# Changelog

All notable changes to this project are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## [Unreleased]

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
