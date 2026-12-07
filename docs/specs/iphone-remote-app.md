# Spec: Native iPhone app to control the car screen (Bluetooth or hotspot)

Status: **draft, awaiting approval**
Date: 2026-12-06
Project: `~/Projects/car-screen` (new `ios/` folder beside `app/`)
Builds on: [custom-launcher.md](custom-launcher.md) — the launcher is installed, set as Home, and already serves a web remote on port 8080.

## 1. Goal

Replace "open Safari and type `http://172.20.10.5:8080`" with a real installed iPhone app that:
1. **Finds the car screen by itself** — no IP address, ever.
2. Connects over **Bluetooth** (no hotspot needed) **or** over the **hotspot Wi-Fi**, whichever is available.
3. Works the next time the car starts with nothing to set up: turn the car on, open the app, it connects.

## 2. What we confirmed on the hardware (2026-12-06)

| Check | Result |
|---|---|
| Head unit Bluetooth LE | `android.hardware.bluetooth_le` present, adapter on (name "Wagon R") |
| **Can it advertise as a BLE peripheral?** (needed for the iPhone to find it) | **Yes** — `isMultipleAdvertisementSupported=true`, LE advertiser available. Legacy adverts only (31 bytes) — enough for one 128-bit service UUID. |
| Launcher starts at boot | Yes — `BootReceiver` starts the remote service; it is also Home, so it runs after every start |
| Xcode on the Mac | Xcode 27.2 installed |
| iPhone | iPhone 14 Pro, paired with this Mac (USB/Wi-Fi), so the app can be installed directly from Xcode |
| Apple signing | An "Apple Development" identity exists. **Free vs paid team: unknown** (see §7) |

## 3. Why Bluetooth LE, not "normal" Bluetooth

Your iPhone is already paired with the car over classic Bluetooth for calls and music. iOS does **not** let third-party apps open their own data channels over classic Bluetooth (that needs Apple's MFi hardware program). iOS apps **can** freely use **Bluetooth Low Energy** (CoreBluetooth). So:

- The head unit's launcher adds a small **BLE GATT server** (a "Car Screen" service with a command channel and a status channel).
- The iPhone app scans for that service, connects, and sends commands. This runs **alongside** the existing calls/music connection; it doesn't replace it.

## 4. Design

### 4.1 Two transports, one app

```
iPhone app ──BLE (primary, no network needed)──────────► Launcher BLE GATT server
          └─Wi-Fi/hotspot (fallback, found via Bonjour)─► Launcher HTTP API :8080 (exists today)
```

- **Bluetooth:** the app scans for the Car Screen service UUID, connects automatically, and remembers the car. iOS reconnects to a known peripheral as soon as it's in range.
- **Hotspot:** the launcher announces itself on the network with **Bonjour/mDNS** (`_carscreen._tcp`, Android `NsdManager`); the app finds it with `NWBrowser`. No IP typing.
- The app uses whichever is up, preferring Bluetooth. The status bar in the app shows which link is active.

### 4.2 Commands (same set on both links)

Home, Maps, YouTube, Spotify, BT Music, CarPlay, Radio, Phone, Music, Settings, All apps, Stock screen; play/pause, next, previous; volume up/down. The launcher already implements these (`Router.Actions`); BLE just becomes a second way to call them.

### 4.3 Security (needed — Bluetooth reaches the street)

Today the web remote accepts anyone on the hotspot. Before it is reachable over Bluetooth:
- **One-time pairing:** the first time, the car screen shows a 6-digit code; you type it in the app. They agree a secret key, stored in the iPhone Keychain and the launcher's private storage.
- Every command is signed with that key (HMAC with a counter, so recorded commands can't be replayed). Unsigned or replayed commands are ignored.
- The HTTP API gets the same check; the Safari page keeps working only after pairing.
- "Forget this iPhone" button on the car screen.

### 4.4 iPhone app

- SwiftUI, iOS 17+, dark CarPlay-style grid matching the car screen; large buttons; haptics.
- Status: connected via Bluetooth / Wi-Fi / searching.
- Pairing screen (enter code). Settings: forget car, preferred link.
- Later options (not in this spec): Lock-screen widget / Control Center buttons, Siri Shortcuts ("Hey Siri, play music on the car").

### 4.5 Launcher changes (Android)

- `BleRemote`: GATT server + advertising, started by `RemoteService` (so it runs from boot).
- `NsdManager` registration for Bonjour.
- Pairing + HMAC check in the core (pure Java → testable on the Mac like `Router`).
- Pairing-code overlay on the car screen.
- Permission: `BLUETOOTH_ADVERTISE`-equivalent on Android 11 is covered by `BLUETOOTH`/`BLUETOOTH_ADMIN` (already added for the probe).

## 5. Risks

| Risk | Mitigation |
|---|---|
| BLE advertising on this Wi-Fi/BT combo chip may disturb BT music or calls | Test during playback and a call first (plan step 0). Low advertising rate; stop advertising while an iPhone is connected. |
| Vendor BT stack quirks (GATT server unstable) | Hotspot path is independent; app falls back automatically |
| iOS kills the app in the background | Control happens with the app open; state restoration reconnects quickly. Widgets/Shortcuts later if wanted. |
| **Free Apple ID: the app stops opening after 7 days** | See §7 — the biggest practical decision |
| Someone nearby tries to control the car | Pairing code + signed commands (§4.3) |

## 6. Testing

- Mac: pure-Java tests for pairing, HMAC signing, replay rejection, command decoding (extends `tests/AllTests.java`).
- iOS: unit tests (XCTest) for the command encoder and signer, using the same test vectors as Java so both sides provably agree.
- Device: install on your iPhone 14 Pro from Xcode; on the head unit over wireless ADB; check BLE connect, hotspot connect, fallback, pairing, and BT music/calls still fine while connected.

## 7. Open questions

1. **Apple account:** is your Apple ID in the paid Apple Developer Program ($99/yr)?
   - **Paid:** the app lasts a year per install (or use TestFlight). Recommended.
   - **Free:** works, but iOS stops the app after **7 days**; it must be re-installed from this Mac each week (one click in Xcode with the iPhone connected).
2. App name and icon: "Car Remote" with the four-tile icon, or something else?
3. Pairing code on screen OK, or skip security (anyone in Bluetooth range could then control the screen)? **Recommendation: keep it.**
4. Keep the Safari web remote as a backup? **Recommendation: yes** (behind the same pairing).

## 8. Build order (becomes the plan after approval)

0. BLE smoke test on the unit: advertise + a GATT echo; verify the iPhone sees it and BT music/calls are unaffected.
1. Core: pairing + signed commands (Java, tested) and the same in Swift (tested, shared vectors).
2. Launcher: BLE GATT server, Bonjour, pairing overlay.
3. iPhone app: discovery (BLE + Bonjour), pairing, control grid, status.
4. End-to-end on the car; then test-feature and review-feature runs.
