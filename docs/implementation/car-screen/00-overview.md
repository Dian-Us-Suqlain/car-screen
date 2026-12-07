# Implementation plan: finish the car screen project

Status: **draft, awaiting approval**
Date: 2026-12-06
Specs: [custom-launcher.md](../../specs/custom-launcher.md), [iphone-remote-app.md](../../specs/iphone-remote-app.md)
Parked (not in this plan): [iphone-hub-app.md](../../specs/iphone-hub-app.md)

## Scope (decided with the owner)

Finish = **(A)** bring the on-screen launcher from demo to done, and **(B)** build a **standalone
native iPhone app** that finds and controls the screen over Bluetooth **or** Wi-Fi, with a pairing
code. **No hub wrapper.**

## Where we are now

- Launcher installed on the unit over wireless ADB, set as Home. Dark live map (OpenStreetMap,
  night-styled), clock/date, 10 tiles with real app icons (incl. CarPlay), app drawer, stock-launcher
  escape, overlay-permission prompt.
- iPhone control today = Safari/PWA web remote served by the launcher on `:8080` (works; stays as a
  backup).
- 35 Mac-side tests pass. APK builds by hand from the SDK (no Gradle), ~40 KB.
- Performance cleanup done (see the private `private/cleanup-log.md`). Dev password known
  (date-based; kept in the private, git-ignored `private/head-unit-access.md`).

## Phases (each file has steps, files, tests, verification)

1. [01-launcher-finish.md](01-launcher-finish.md) — close the gaps between the demo and the launcher
   spec: now-playing card, day/night dimming, reboot survival, reversing-camera check, small polish.
2. [02-remote-protocol.md](02-remote-protocol.md) — shared pairing + signed-command protocol (pure
   Java on the unit, Swift on the phone, **same test vectors both sides**). Security for BLE.
3. [03-launcher-ble-bonjour.md](03-launcher-ble-bonjour.md) — launcher advertises over BLE (GATT
   server) and Wi-Fi (Bonjour), enforces pairing on both BLE and the existing HTTP API.
4. [04-iphone-app.md](04-iphone-app.md) — the native SwiftUI app: discovery, pairing, control grid,
   connection status, link preference.
5. [05-test-review-docs.md](05-test-review-docs.md) — full test-feature + review-feature runs, docs,
   changelog, and the commit/push gate.

## Verification spine (how we know it's done)

- **Automated:** Mac Java tests (`./test.sh`) + XCTest for the iOS core, sharing identical pairing/
  command vectors so both ends provably agree. Release build of both the APK and the app.
- **On-device (owner-run, since ADB can't drive the car/phone UI):** a checklist per phase — e.g.
  BLE connects with Wi-Fi off; app finds the screen with no IP typed; pairing rejects a wrong code;
  BT music/calls unaffected while connected; reversing camera still overlays; default Home survives
  a reboot.

## Order of work & approval gates

Build 1 → 2 → 3 → 4, test + review after each of (1) and (4) at minimum, then 5. I'll pause for your
go-ahead before starting implementation, and again before any commit/push.

## Risks carried from the specs

- Free Apple account → app expires every 7 days (re-install from Xcode). Scripted in phase 4.
- BLE on this Wi-Fi/BT combo chip might disturb audio → phase 3 step 0 tests during playback/call.
- Reboot resets wireless debugging → re-pair via the private `private/head-unit-access.md` when needed.
