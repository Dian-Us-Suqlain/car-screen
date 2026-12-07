# Phase 4: Apps page

## Steps

1. **App list:** `AppLauncher` (existing) gives installed launchable apps with real icons. Favourites (4 big
   cards) + an "All apps" grid of 12 from `theme.json` (package names, with subtitles), skipping missing ones; a
   "More" tile opens today's full app drawer (moved from `LegacyPage`). The remote's `launch` actions keep using
   the same ids.
2. **Quick controls card:**
   - Brightness `SliderView` → `Settings.System.SCREEN_BRIGHTNESS` (needs `WRITE_SETTINGS`: first tap opens
     the grant screen with a one-line explanation). Check whether the unit's MCU overrides it; fallback is
     window brightness (only while our launcher is showing).
   - Volume (shared with Media).
   - Wi-Fi tile → `Settings.Panel.ACTION_WIFI` (Android doesn't let apps switch Wi-Fi themselves); shows real
     state.
   - Bluetooth tile → `BluetoothAdapter.enable/disable`.
   - Night mode tile → forces the Night palette + lower brightness until morning (or tap again).
   - Screen off → black overlay + minimum brightness; tap to wake restores both.
3. **Auto-dim with the theme:** optional `theme.json` `brightnessByPhase` (e.g. Day 90, Dusk 60, Night 35); off by
   default, on in the owner's build.
4. **Retire `LegacyPage`:** its remaining pieces (drawer, stock-launcher escape, overlay-permission prompt) move to
   the Apps page; the file is deleted.

## Files

New: `page/AppsPage.java`, `src/SystemControls.java`. Changed: `AppLauncher.java`, `MainActivity.java`,
`AndroidManifest.xml` (`WRITE_SETTINGS`), `assets/theme.json`, `AllTests.java` (favourites parsing, brightnessByPhase).
Deleted: `page/LegacyPage.java`.

## Verify

Every tile launches its app; missing apps don't show; brightness slider visibly changes the screen (or falls back);
BT toggle works; Wi-Fi tile opens the panel; screen-off/wake; phone remote `launch_*` still works.
