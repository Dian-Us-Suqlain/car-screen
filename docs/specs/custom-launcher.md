# Spec: Custom UI + iPhone control for the car head unit

Status: **draft, awaiting approval**
Date: 2026-12-06
Project: `~/Projects/car-screen`

## 1. Goal

Replace the stock home screen of an owner-installed Android head unit with a clean, CarPlay-style launcher, make the unit feel faster, and let the owner control it from their iPhone over the car's local Wi-Fi.

## 2. The device (confirmed)

| Item | Value |
|---|---|
| SoC | Rockchip RK3326 (`RK3326_001_241223_V1.0.001`) |
| Model | `auto_rk_t10`, Kenwood-badged generic board |
| Android | 11 |
| RAM | 2 GB |
| MCU | `IAP90\|CM06.21.03.1M_241114` |
| Build | `V1.05.05-20241223` |
| Network | iPhone hotspot — screen `172.20.10.5`, Mac `172.20.10.2` |
| Google Play | Yes, signed in |

### Access situation (established through testing)
- **ADB: locked.** Port 5555 closed, no wireless-debugging broadcast, no open ports. USB-A ports are host-only, so a Mac↔unit cable does nothing (host-to-host). Tried on multiple ports.
- **Developer options: locked** behind a vendor password. Build-number prompt rejected `8888`, `8317`, `6244`, `1234`, `0000`, `3368`, `7890`. This password is separate from the factory-menu password.
- **Factory menu (code `8888`, now changed to `0000`):** 22 sections. No ADB/USB-debug toggle in any of them.
- **✅ Third-party app installation: now ENABLED.** Security → "Prohibit the installation of third-party applications" was unchecked by the owner. This unblocks sideloading our launcher.

**Consequence:** we build and install the launcher without ADB. Deep OS-level debloat (which needs ADB) is out of scope unless the dev password is ever found; everything else is achievable.

## 3. Chosen approach

### 3.1 Launcher — our own Android app (APK)
The home screen is just an app that declares the `HOME` intent. We build a lightweight launcher in **Kotlin + Jetpack Compose**, sized for this landscape screen (resolution measured on first run). Installed, then selected as default Home. Fully reversible: switch Home back or uninstall.

### 3.2 Install path — Wi-Fi browser download (no USB, no ADB)
1. Build a signed APK on the Mac.
2. Serve it from the Mac on the hotspot: `python3 -m http.server 8000`.
3. On the screen's Chrome, open `http://172.20.10.2:8000/car-launcher.apk`, download, install.
4. Press Home → pick our launcher → **Always**.
Updates repeat the same way; later the launcher can self-check the Mac for a new build.

### 3.3 iPhone control — web remote served BY the launcher
- The launcher runs a small embedded HTTP + WebSocket server (NanoHTTPD) on the head unit, e.g. `http://172.20.10.5:8080`.
- iPhone opens that page in Safari (same hotspot) → "Add to Home Screen" for an app-like icon (PWA). No Xcode, no App Store, no 7-day expiry.
- The page sends commands; the launcher executes anything a normal app may do: launch Maps/YouTube/Spotify/BT Music, media play/pause/next, switch launcher screens, change theme, trigger the guided-cleanup view.
- **Why not native iOS:** free-signed iOS apps expire weekly and need the phone tethered to Xcode each time; a web remote is far more robust for a car.

## 4. Home-screen design (CarPlay-style)

- Dark theme, rounded square tiles on a grid, large tap targets, minimal chrome, auto day/night dimming.
- **Top bar:** clock, date, signal/BT, (prayer-time countdown — optional, your call).
- **Primary tiles:** **Maps** (live/last-location card), **YouTube**, **Spotify**, **BT Music**, plus Radio, Phone, Settings.
- **Now-playing card:** art + play/pause/next for whatever is playing, via Android MediaSession (needs Notification-access, granted once in Settings).
- **App drawer:** all apps.
- **Always-present escape hatch:** a visible button to open the **stock launcher** and **system Settings**, so you're never trapped.

Open design choices (I'll default unless you say otherwise): include prayer times + Qibla? show GPS speed (if unit has GPS antenna)? wallpaper (solid dark vs image)?

## 5. Performance plan (honest, ADB-free)

What actually slows a 2 GB RK3326 unit: a heavy stock launcher, background apps, live widgets, constant GPS.

Achievable now:
1. **Lightweight launcher replaces the heavy stock one** — the biggest single win.
2. **Disable unused built-in shortcuts** in factory App Settings (LogManager, AUX, AV-IN, etc. as appropriate).
3. **Guided cleanup inside our app:** the launcher lists installed apps with sizes and deep-links to each app's disable/uninstall/force-stop screen. We can't disable system apps programmatically without ADB, but we can surface the offenders and walk you through it from the couch via the iPhone remote.
4. Tame background data/location on apps that don't need it.

Needs ADB (out of scope unless dev password found): `pm disable-user` of system bloat, animation-scale off, protected-app changes.

## 6. Risks & safeguards

| Risk | Safeguard |
|---|---|
| Default Home reverts on reboot (some units do) | Test APK checks this first; if it happens, use a "set as Home" helper or the unit's own default-launcher setting |
| Reversing camera | Drawn by MCU/system over any launcher — unaffected; verified on test install |
| Hotspot client isolation blocks iPhone↔screen | Verified early with a ping/port test; if isolated, fall back to the launcher's own Wi-Fi Direct or an on-screen control panel |
| Getting stuck in a broken launcher | Android Settings → Default apps always restores stock Home; launcher also has a visible stock-launcher button |
| Driver distraction | Big targets, no text entry while driving, night dimming |
| Bricking | None of this touches system/boot partitions, MCU, or firmware |

## 7. Toolchain to install on the Mac (needs your OK)

- **JDK 17** (`brew install openjdk@17`)
- **Android SDK** platform 30 (Android 11) + build-tools (via the existing `sdkmanager`) — ~1–2 GB total
- Kotlin + Jetpack Compose; NanoHTTPD for the embedded server
- Tests: unit tests (layout/command logic) + a release build check. On-device checks are manual (you try it in the car), since ADB isn't available.

## 8. Build order (after approval → becomes the plan)

0. **Smoke test:** a 1-screen test APK, installed via Wi-Fi, to confirm: install works, it can be set as Home, it survives reboot, and the embedded server is reachable from your iPhone. Go/no-go before real work.
1. Launcher shell + tile grid + app-launch intents.
2. Now-playing (MediaSession) + day/night theming.
3. Embedded server + iPhone web remote.
4. Guided cleanup view.
5. Optional extras (prayer times, GPS speed) if you want them.

## 9. Open questions

1. Prayer times + Qibla on the home screen — yes/no?
2. GPS speed readout — yes/no? (depends on the unit having a GPS antenna)
3. Wallpaper: solid dark, or an image you'll provide?
4. OK to install JDK 17 + Android SDK (~1–2 GB) on this Mac?
5. Confirm project location `~/Projects/car-screen`.
