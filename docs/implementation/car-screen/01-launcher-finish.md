# Phase 1 — Launcher: demo → done

Close the gaps between the working demo and the launcher spec. All changes are in `app/`.

## Steps & files

1. **Now-playing card** (spec §4): a strip on the home screen showing title/artist + play/pause/
   next/prev for whatever is playing (BT Music, Spotify, YouTube).
   - New `app/src/.../NowPlaying.java`: wraps `MediaSessionManager.getActiveSessions(...)`, which
     needs Notification-access. Add a one-tap "Allow now-playing" pill (like the overlay pill) that
     opens `ACTION_NOTIFICATION_LISTENER_SETTINGS`.
   - New no-op `NotificationListenerService` subclass (the system requires one to grant the access).
   - `MainActivity`: add the card below the tiles; subscribe/unsubscribe in onResume/onPause.
   - Manifest: `BIND_NOTIFICATION_LISTENER_SERVICE` service + `MEDIA_CONTENT_CONTROL` note.
2. **Day/night dimming** (spec §4): auto-dim the whole UI by local time (e.g. 19:00–06:00), with the
   map matrix already handling the map. Pure function `Theme.dimFactor(hour)` → unit-tested.
3. **Reboot survival**: confirm `cmd package set-home-activity` sticks and `BootReceiver` starts the
   remote service. Add a tiny on-first-run check that re-asserts Home if another launcher grabbed it,
   and a visible "Make this the Home screen" path in the drawer (already present) as fallback.
4. **Reversing-camera coexistence**: verify the MCU camera overlay still appears over the launcher
   (owner test — put car in reverse). No code expected; documented either way.
5. **Polish**: tile press ripple consistency, long-press a tile → its app info (so the owner can
   swap which app a tile points to later), graceful "not installed" handling (already present),
   and a settings affordance to pick the Maps/Music app when several exist.

## Tests (Mac, `tests/AllTests.java`)

- `Theme.dimFactor`: boundaries (18:59 vs 19:00), wrap past midnight, clamp range.
- `NowPlaying` metadata formatting (title/artist/empty) via a small pure helper split out from the
  Android class.
- Existing 35 tests stay green.

## On-device verification (owner-run)

- Now-playing shows and controls BT Music + Spotify; buttons work.
- UI dims at night, brightens by day.
- After a full power-off/on of the car: launcher is still Home; remote reachable.
- Reverse gear still shows the camera over the launcher.
