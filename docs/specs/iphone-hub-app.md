# Spec: iPhone "hub" app (one app, many tools) — with the car remote as the first module

Status: **PARKED (2026-12-06)** — idea captured for later; finishing the on-screen launcher first.
Date: 2026-12-06
Project: `~/Projects/car-screen` → `ios/` (the hub app itself may later move to its own repo)
Supersedes the packaging approach in [iphone-remote-app.md](iphone-remote-app.md); the car-remote
design there still stands as the first module.

## 1. Why a hub app

The user is on a **free** Apple account: sideloaded apps expire after **7 days** and only **3** can
be installed at once. A single hub app that holds many tools as internal modules uses **one** app
slot and needs **one** weekly re-install, instead of one per tool.

## 2. The iOS reality (honest)

- iOS **cannot** run separately-built `.ipa` apps inside another app, nor launch downloaded native
  code (code-signing + sandbox). So "wrap 6 apps" literally is not possible.
- What is possible and gives the same result: merge each tool's **functionality** into the hub as a
  **module**. One icon, a home grid, tap a tool to open it.
- Two module kinds, mixable:
  - **Native module** — Swift, compiled into the hub. Full hardware access (CoreBluetooth, GPS).
    Updating it means rebuilding+reinstalling the one hub app.
  - **Web mini-app** — HTML/JS/CSS run in `WKWebView`, loaded from a local bundle or fetched from
    the Mac. **Updatable without rebuilding** (swap the JS). No direct hardware access — only
    through a native bridge the hub exposes (no Web Bluetooth in WKWebView).

## 3. Architecture

```
Hub app (single native shell, one app slot)
├── Home grid of tools  +  settings (which link, pairing, module list)
├── Native bridge:  BLE (CoreBluetooth), GPS, Bonjour/Wi-Fi, Keychain, local file store
├── Native module:  Car Remote  ← first module (needs BLE; see iphone-remote-app.md)
├── Native module:  <future tool>
└── Web mini-app host (WKWebView + JS↔native bridge)
    ├── mini-app: <tool A>  (updatable by swapping its JS bundle)
    └── mini-app: <tool B>
```

- **Module registry:** a small manifest lists installed modules (native + web) and renders the home
  grid. Web mini-apps can be added/updated at runtime by dropping a new bundle (served from the Mac
  or bundled); native modules change only when the hub is rebuilt.
- **Shared services** (auth, networking, storage, BLE) live in the shell so modules don't duplicate
  them.

## 4. Car Remote as the first module

Unchanged from [iphone-remote-app.md](iphone-remote-app.md): BLE + Wi-Fi/Bonjour discovery of the
head unit, one-time pairing code, signed commands, CarPlay-style control grid. It is a **native**
module because it needs CoreBluetooth. The launcher-side work (BLE GATT server, Bonjour, pairing)
is also unchanged.

## 5. What this does and does not solve

- ✅ 3-app limit → one app for everything.
- ✅ "Update just one tool" → true for **web mini-apps** (swap JS); native modules still need a hub
  rebuild (but that's the same weekly re-install you already do).
- ⚠️ Still expires every 7 days (that's the free account, not the architecture). Only a paid account
  removes that. One hub app means re-signing one app, not six.
- ❌ Not a way to run other developers' finished apps inside yours.

## 6. Folding in existing apps

If the "~6 apps" are ones we built and have source for, each becomes a module:
- Mostly-UI apps → quickest as **web mini-apps** (if they were web/React) or ported Swift views.
- Apps using device hardware → **native modules** with shell bridges.
- Effort is **per app** (integrate code, deduplicate dependencies, wire into the registry). Not an
  automatic import.
If this is forward-looking (future tools), we just build the shell + car remote now and add modules
later.

## 7. Risks

| Risk | Mitigation |
|---|---|
| Scope creep (a hub invites "just one more tool") | Build shell + car remote first; add modules only when asked |
| Web mini-app wants hardware | Expose a narrow, audited JS↔native bridge; keep hardware tools native |
| Re-signing weekly is tiring | Script the Xcode install; revisit paid account if it becomes routine |
| One crash takes down all tools | Isolate modules; a failing web mini-app can't crash the native shell |

## 8. Build order (becomes the plan after approval)

0. Hub shell: home grid + module registry + settings, installed once on the iPhone 14 Pro.
1. Native bridge: BLE, Bonjour, Keychain, local store (with Mac-side + XCTest tests, shared vectors).
2. Car Remote native module (per iphone-remote-app.md), end-to-end with the head unit.
3. Web mini-app host + one sample mini-app, to prove runtime updates.
4. Fold in existing tools as modules, one at a time (only those you choose).
5. test-feature + review-feature, then docs.

## 9. Open questions

1. The ~6 apps: **do we have their source** and do you want them folded in, or is the hub for the
   car remote + future tools? (Decides §6 effort.)
2. Hub name + icon (e.g. "Dian's Garage", "CarHub", or your call).
3. Build **shell + car remote first**, then add modules — agreed? (Recommended.)
4. Any tool you'd want as a **web mini-app** (so you can update it without a rebuild)?
5. Staying on the **free** account for now (7-day expiry), or moving to paid later?
