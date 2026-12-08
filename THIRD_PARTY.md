# Third-party material

Car Screen's own code is MIT-licensed (see [LICENSE](LICENSE)). It bundles or uses the following.

| What | Where | License | Notes |
|---|---|---|---|
| **Inter** font | `app/assets/fonts/Inter.ttf` | SIL Open Font License 1.1 | Full text: [`Inter-OFL.txt`](app/assets/fonts/Inter-OFL.txt) |
| **Space Grotesk** font | `app/assets/fonts/SpaceGrotesk.ttf` | SIL Open Font License 1.1 | Full text: [`SpaceGrotesk-OFL.txt`](app/assets/fonts/SpaceGrotesk-OFL.txt) |
| **Lucide** icons | `app/res/drawable/ic_l_*.xml`, `scripts/icons.json` | ISC | © Lucide Contributors; converted to Android vector drawables by `scripts/icons-to-vectors.py` |
| **OpenStreetMap** map tiles | fetched at runtime from `tile.openstreetmap.org` | Map data: ODbL | "© OpenStreetMap contributors" is shown on the map. Heavy use should point `theme.json` → `map.tileUrl` at your own tile server ([tile usage policy](https://operations.osmfoundation.org/policies/tiles/)). |
| **Open-Meteo** weather | fetched at runtime from `api.open-meteo.com` | Data: CC BY 4.0 | Free API for non-commercial use ([terms](https://open-meteo.com/en/terms)). Credited on the weather card. |
| **Open-Meteo** air quality (US AQI) | fetched at runtime from `air-quality-api.open-meteo.com` | Data: CC BY 4.0 | Model data from the Copernicus Atmosphere Monitoring Service (CAMS), via Open-Meteo. Credited in the About sheet. |

No brand logos are bundled. Streaming sources use generic Lucide glyphs, and the launcher shows each
installed app's own icon from the system. App and brand names are trademarks of their owners.

## ISC License (Lucide)

```
ISC License

Copyright (c) for portions of Lucide are held by Cole Bemis 2013-2022 as part of Feather (MIT).
All other copyright (c) for Lucide are held by Lucide Contributors 2022.

Permission to use, copy, modify, and/or distribute this software for any purpose with or without
fee is hereby granted, provided that the above copyright notice and this permission notice appear
in all copies.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES WITH REGARD TO THIS
SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE
AUTHOR BE LIABLE FOR ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES
WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION OF CONTRACT,
NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE
OF THIS SOFTWARE.
```
