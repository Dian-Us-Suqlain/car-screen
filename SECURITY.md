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

- **Phone remote pairing over plain HTTP.** The remote on port 8080 needs pairing: a 6-digit code
  shown on the car, from which phone and car derive a key; every command is signed with a counter,
  so it can't be replayed or altered, and pairing attempts are rate-limited. The link itself is plain
  HTTP, because the hotspot can't give the car a trusted certificate. Someone on the same network who
  records one pairing could try every code offline and get that phone's key. Pair on your own phone's
  hotspot, with its password. A password-authenticated exchange (PAKE) would close this and is the
  planned fix if the remote is ever used on shared Wi-Fi. Details: [phone remote](docs/features/phone-remote.md).
- The launcher fetches map tiles and weather over HTTPS. Tile requests show OpenStreetMap which area
  the map is showing. The weather and air quality requests send Open-Meteo the car's position
  rounded to three decimal places (about 100 m), together about every 30 minutes or 10 km. The
  launcher itself sends nothing else off the unit. Place names
  come from Android's own `Geocoder`.
- Builds from CI are signed with a throw-away key. Install builds you made yourself, or keep using one key.
