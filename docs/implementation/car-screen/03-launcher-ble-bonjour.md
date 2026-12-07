# Phase 3 — Launcher: BLE server + Bonjour + pairing enforcement

Make the head unit discoverable and controllable over Bluetooth, announce it on Wi-Fi, and require
the phase-2 pairing on both links. All in `app/`.

## Steps & files

0. **BLE safety check first:** advertise + a GATT echo characteristic while BT music plays and
   during a call; confirm audio is undisturbed. Measured feasibility already good
   (`isMultipleAdvertisementSupported=true`). If audio is hit, reduce advertising rate / advertise
   only when no phone is connected (documented in the BLE probe we added).
1. **`BleRemote.java`** (started by `RemoteService`): a GATT server with the "Car Screen" service —
   a **command** characteristic (write, phase-2 envelope) and a **status** characteristic (notify).
   Advertise the service UUID. Stop advertising while a phone is connected; resume on disconnect.
2. **Bonjour:** register `_carscreen._tcp` on the HTTP port via `NsdManager`, so the app finds the
   screen on Wi-Fi with no IP. De-register on stop.
3. **Pairing enforcement:** route BLE and HTTP commands through the phase-2 verifier
   (`Router.Actions` stays the action sink). Add `/api/pair` + a BLE pairing characteristic. Add the
   **pairing-code overlay** on the car screen (shown on request from the app) and a "Forget phones"
   button in the launcher.
4. Permissions already added (`BLUETOOTH`, `BLUETOOTH_ADMIN`); Android 11 advertising works under
   these.

## Tests

- Mac: the verifier wiring (a command with a good tag calls the action; bad tag does not) — reuses
  phase-2 code, no Android needed.
- Keep the HTTP server tests green with pairing in front (test mode uses a known key).

## On-device verification (owner-run)

- App (phase 4) connects over BLE with Wi-Fi **off**.
- App finds the screen over Wi-Fi with **no IP typed**.
- BT music and phone calls are unaffected while connected.
- Unpaired/evil commands are ignored.
