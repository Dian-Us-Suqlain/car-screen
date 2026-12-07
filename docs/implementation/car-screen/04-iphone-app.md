# Phase 4 — Native iPhone app (standalone, no hub)

A SwiftUI app that finds the screen, pairs once, and controls it. New `ios/CarRemote/` (Xcode
project). Target iOS 17+, iPhone 14 Pro (paired to this Mac for install).

## Steps & files

1. **Xcode project** `ios/CarRemote.xcodeproj` + a build/install script
   `ios/install.sh` (xcodebuild → install on the connected iPhone; documents the free-account 7-day
   re-install).
2. **Transport layer**
   - `BleLink.swift` — CoreBluetooth central: scan for the Car Screen service UUID, connect,
     write commands, subscribe to status. Auto-reconnect to the known peripheral.
   - `WifiLink.swift` — `NWBrowser` for `_carscreen._tcp`, then the HTTP API.
   - `LinkManager.swift` — prefer BLE, fall back to Wi-Fi; publish a connection state.
3. **Protocol** — `CarProtocol/` from phase 2 (Pairing, CommandCodec, Hmac via CryptoKit).
4. **UI** (dark, CarPlay-style)
   - `ControlView` — grid: Home, Maps, YouTube, Spotify, BT Music, CarPlay, Radio, Phone, Music,
     Settings, All apps, Stock; transport (play/pause/next/prev); volume. Haptics.
   - `StatusBar` — Connected (BLE/Wi-Fi) / Searching.
   - `PairingView` — enter the 6-digit code shown on the screen.
   - `SettingsView` — forget car, preferred link, show the Safari-remote URL as backup.
5. **Permissions** — `NSBluetoothAlwaysUsageDescription`, local-network usage strings in Info.plist.

## Tests

- **XCTest** — protocol vectors (shared `protocol.json`), command encoder, link-state machine with a
  mocked transport (connect → drop → reconnect → fall back to Wi-Fi).
- Build: `xcodebuild` release succeeds and installs on the device.

## On-device verification (owner-run)

- Open app → it finds and connects to the screen with nothing typed.
- Every button drives the screen; status shows the active link.
- Turn Wi-Fi off → still works over BLE; turn Bluetooth off → falls back to Wi-Fi.
- Pairing: correct code pairs; wrong code is refused.
