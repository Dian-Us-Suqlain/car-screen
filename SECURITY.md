# Security

## Reporting a problem

Please don't open a public issue. Use GitHub's private reporting:
**Security → Report a vulnerability**
([direct link](https://github.com/Dian-Us-Suqlain/car-screen/security/advisories/new)).

Include what you found, how to reproduce it, and which version or commit you tested. You'll get a reply
within a week. Fixes go into `main`, and are credited if you'd like.

## Supported versions

Only the latest `main` is supported. There are no release branches yet.

## Known limitations

- **The web remote has no pairing.** The launcher serves a control page on port 8080 to anyone on the
  same network. It can open apps (the Settings app among them), control playback and change the
  volume. It can't read files or install apps itself. Only use it on a network you control, such as your phone's
  hotspot. Pairing with signed commands (`core/Pairing`, `core/Hmac`, `core/CommandCodec`) is
  written and tested but not switched on yet. It's part of the [phone remote spec](docs/specs/phone-remote.md).
- The launcher fetches map tiles and weather over HTTPS. Tile requests show OpenStreetMap which area
  the map is showing. The weather request sends Open-Meteo the car's position rounded to three
  decimal places (about 100 m). The launcher itself sends nothing else off the unit. Place names
  come from Android's own `Geocoder`.
- Builds from CI are signed with a throw-away key. Install builds you made yourself, or keep using one key.
