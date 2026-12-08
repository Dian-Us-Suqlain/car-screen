# Phone remote ("Car Remote")

A web app the launcher serves on the car's network. Open it once on your phone, add it to the Home
Screen, pair it with a code shown on the car, and the phone shows what the car shows and controls it.

<img src="../screenshots/remote.png" alt="Media tab" width="240"> <img src="../screenshots/remote-drive.png" alt="Drive tab" width="240">

Spec: [phone-remote.md](../specs/phone-remote.md) · Plan: [implementation/phone-remote](../implementation/phone-remote/00-overview.md)

## Set up

1. Turn on your phone's hotspot and let the head unit join it.
2. On the car, open the **Apps** page. The status row shows the address (for example
   `http://172.20.10.5:8080`); tap it for a QR code.
3. On the phone, open that address in Safari (Chrome on Android) and choose **Add to Home Screen**.
   Pair from the Home Screen app: on iPhone it keeps its own storage, separate from Safari.
4. Tap **Pair**. The launcher comes forward with a 6-digit code (valid for 2 minutes). Type it on the phone.

Up to 4 phones can be paired; pairing a fifth forgets the oldest. To unpair, use **Forget this phone** on the
phone, or the phone remote sheet on the car (Apps page status row).

## What it does

| Tab | What you get |
|---|---|
| **Media** | Now playing with artwork and progress, play/pause, skip, seek, shuffle and repeat (as the app's own buttons), volume and mute, sources (Bluetooth, Spotify, YouTube…), "Open the equaliser on the car" |
| **Drive** | Speed, gear range, average and top speed, trip time, where the car is, the weather outside |
| **Go** | **Send to car:** paste a Google or Apple Maps link, coordinates or a place name and Maps opens on the car. Typing is allowed only while parked |
| **Apps** | Open any of the car's apps |
| **Screen** | Page (Drive, Media, Apps), theme (auto or a sun phase), night mode, brightness, screen off, Home |

The phone stays live over a stream of changes. While a phone listens, the launcher keeps now
playing and GPS running even with another app in front (it's a location service for that reason).
With no phone listening, nothing extra runs. Measured on the head unit: no extra frame or CPU cost
with a phone connected.

## How it's kept safe

- Nothing on the hotspot can control the car without pairing. The old open page and endpoints are gone.
- The code is never sent: phone and car each derive a key from it (HKDF-SHA256). Every command is
  signed (HMAC-SHA256) with a counter, so a recorded command can't be replayed or altered.
- Pairing is rate-limited: one code per 10 s, a code can't replace another phone's live one,
  **Cancel** on the car holds off new codes for 5 minutes, and 5 wrong codes lock pairing for 1 minute,
  doubling up to 1 hour.
- **Known limit:** the link is plain HTTP (the hotspot can't give the car a trusted certificate).
  Someone on the same network who records a pairing could guess its code offline and so get that
  phone's key. Pair on your own phone's hotspot, with its password; see [SECURITY.md](../../SECURITY.md).

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| Phone says "Car not found" | The phone isn't on the car's network, or the address changed. Check the Apps page status row on the car for the current address |
| Paired phone stops working after a new hotspot or unit restart | The car's IP changed, so the saved address is old. Open the new address and pair again |
| "Another phone is pairing with the car right now" | Another phone's code is on screen. Wait 2 minutes or press Cancel on the car |
| "Pairing is paused for …" / "Too many wrong codes" | Too many codes asked for, or too many wrong ones. Wait for the time shown |
| Code doesn't appear on the car | The launcher needs **Display over other apps** to come forward over Maps. Grant it, or switch to the launcher by hand |
| Screen off does nothing | It dims the launcher's own window, so it works only with the launcher in front |
| Drive tab shows no speed with Maps in front | Location permission for the launcher is off, or Android stopped it; open the launcher once |

## For developers

- `scripts/remote-dev.sh [port] [--speed=N] [--idle]` runs the server on the Mac with a fake car, so the
  phone app can be built and tested without the head unit.
- `./test.sh` runs the Java tests and the Node tests for the phone's crypto and app logic
  (shared vectors keep the JavaScript and Java crypto in step).
- Code: `core/RemoteApi` (routes), `core/PhoneRegistry` (pairing, phones), `core/CommandCodec`
  (signed commands), `core/RemoteActions` (command → car call), `core/EventHub` (live stream),
  `RemoteHub` and `RemoteHost` (the Android side), `app/assets/remote/` (the phone app).
