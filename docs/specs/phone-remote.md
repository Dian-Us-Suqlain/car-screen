# Spec: Phone remote for the neon car screen (iPhone first, Android next)

Status: **draft, awaiting approval**
Date: 2026-12-07
Project: `~/Projects/car-screen`
Builds on: [neon-launcher-ui.md](neon-launcher-ui.md) (Drive and Media pages are live).
Replaces, if approved: [iphone-remote-app.md](iphone-remote-app.md) (native app over BLE + Bonjour, still a draft).
Related: [iphone-hub-app.md](iphone-hub-app.md) (parked).

## 1. Goal

A phone remote for the new launcher. It does three things:

1. **Control** everything the car screen does: media, volume, sources, pages, theme and apps.
2. **Show** what the car shows: now playing, speed, trip and weather. A passenger can be the "DJ" or
   the navigator without reaching over.
3. **Send to car:** pick a destination on the phone and the car screen opens navigation to it.

It is designed once, with an iPhone look and feel, and runs on Android phones too. The big decision
for you is *what kind of app* it is (§5). The features and screens (§3, §6) stay the same whichever
you pick.

## 2. Where we are

| Piece | State |
|---|---|
| Web remote on the unit | `http://172.20.10.5:8080`. Launch apps, play/pause/next/prev, volume up/down, status. **No pairing**: anyone on the hotspot can use it. |
| Unit HTTP API | `/api/status`, `/api/launch`, `/api/key`, `/api/vol` (`core/Router`) |
| Pairing + signed commands | `core/Pairing`, `core/Hmac`, `core/CommandCodec` exist and are tested, but **not connected** to anything |
| iOS project | None yet. Xcode is installed. Signing is a **free** Apple ID (7-day expiry, max 3 apps). |
| Network in the car | The head unit joins the **iPhone's hotspot** (172.20.10.x), so the phone and the unit share a network whenever the hotspot is on |
| New launcher state the remote can use | Now playing (with art, queue, shuffle/repeat), volume (both directions), sources, presets, theme phase, speed/gear/trip, weather, place name |

## 3. Features

Grouped by what you'd reach for. A ✱ marks a new unit API that the remote needs.

**Now playing** (the main screen)
- Album art, title, artist, source ("Spotify · this screen"), progress with **seek** ✱
- Play/pause, next, previous; **shuffle / repeat** when the app offers them ✱
- **Volume slider** set to an exact level, plus mute ✱. It follows the car's knob live ✱.
- **Up next** (from the app's queue) ✱
- **Source switch:** Bluetooth / Spotify / YouTube / USB ✱
- Sound preset (Flat, Bass+ …) and "Open equaliser on the screen" ✱

**Drive** (read-only glance, mainly for a passenger)
- Speed, estimated gear, mode (City/Cruise/Highway), trip AVG/MAX/time, street and area, weather ✱

**Send to car** ✱
- Type or paste an address, or a Google/Apple Maps link → the car opens Google Maps navigation to it.
- With a native iPhone app, this can also come from the iOS **Share** sheet ("Share → Car Screen").
  A web page can't add itself to the Share sheet.

**Apps**
- Your favourites plus every installed app on the unit ✱ (list and icons served by the unit). Tap to open it on the car.

**Screen**
- Go to page: Drive / Media / Apps ✱
- Theme: Auto / Dawn / Day / Dusk / Night ✱
- Brightness ✱ *(to verify: needs the unit to allow apps to change brightness)*
- Home

**Not included:** typing into the car's apps, or screen mirroring. A "touchpad" mode is possible
later. It would be one way around the dead touch strip, if that turns out to be hardware.

**Driving safety:** big targets, no typing needed while moving. "Send to car" asks for typing, so
it's meant for a passenger or for use before you set off. Optional: grey out typing when the car
reports speed > 10 km/h (§10, question 4).

## 4. How others do it

- **Car makers' apps** (Tesla, BMW, Hyundai Bluelink) work through the **internet**: phone →
  maker's cloud → car modem. They need a server, an account and mobile data in the car.
- **Android Auto / CarPlay:** the phone is the computer and the car is just a screen. Not
  possible here (CarPlay is the vendor's app; we can't extend it).
- **Smart TV / speaker remotes** (Chromecast, Sonos, Kodi's Kore app) work on the **local
  network**: they discover the device (mDNS/Bonjour), pair once, then talk directly to it with
  instant response and no cloud. **Our situation matches this model:** the phone and the unit share
  the hotspot network.

## 5. What kind of app: the options

### What the browser allows (researched 2026-12-07)

- A page hosted on the internet (**Vercel**, HTTPS) **cannot simply call the car**
  (`http://172.20.10.5`):
  - Safari blocks HTTP requests from HTTPS pages as mixed content, including to local devices
    (WebKit bugs [171934](https://bugs.webkit.org/show_bug.cgi?id=171934),
    [279249](https://bugs.webkit.org/show_bug.cgi?id=279249)).
  - Chrome (142+) also asks a "Local Network Access" permission before a public site can reach a
    private IP ([Chrome blog](https://developer.chrome.com/blog/local-network-access)).
- **Safari on iPhone has no Web Bluetooth** ([caniuse](https://caniuse.com/web-bluetooth)), so a
  web page can't use Bluetooth LE on the iPhone at all. Android Chrome does have Web Bluetooth, but
  only on secure (HTTPS) pages, and the unit's page is plain HTTP.

### The options

| | A. Web app served **by the car** (recommended) | B. Native iPhone app (+ native Android later) | C. Vercel app + internet relay |
|---|---|---|---|
| How it reaches the car | Directly, on the hotspot | Directly: hotspot (found by Bonjour) **or Bluetooth LE** with no hotspot | Phone → internet → relay server → car (the car keeps a connection open to the relay) |
| Install | Open once in Safari/Chrome → **Add to Home Screen**. Full-screen icon, no App Store. | Xcode install from the Mac. **Free account: reinstall every 7 days**, max 3 apps. $99/yr removes that. | Add to Home Screen from a normal web address |
| iPhone + Android | **Both from one codebase**, today | Two codebases (Swift, then Kotlin) | Both |
| Works with no hotspot | No | Yes, over Bluetooth LE | No (the car needs internet) |
| Share sheet, widgets, Siri, lock-screen now-playing | No | **Yes** | No |
| Finding the car | Bookmark; `carscreen.local` name *(to verify)* | Automatic (Bonjour / BLE) | Account / link |
| Server, accounts, cost | None | None (or $99/yr) | Relay service + accounts. Car location and speed would pass through a server. |
| Latency | ~10 ms | ~10 ms | 100–500 ms, needs mobile data |
| Effort | Small: the unit already serves a page | Large | Medium, plus a service to run |
| Open-source friendliness | High: anyone with the launcher gets it | Medium (Xcode, signing) | Low (needs someone's server) |

**Vercel's good use here** is the project's public page for the open-source release: a demo of
the launcher and the remote, screenshots and install steps. It is not the control path.

### Recommendation: A now, B later only for what A can't do

1. **Build the full remote as a web app the car serves (A).** One codebase covers iPhone and
   Android. It adds to the Home Screen as a full-screen app, with no 7-day expiry and no App Store.
   It has every feature in §3 except the Share sheet and Bluetooth.
2. **Then decide on a native iPhone app (B)** after living with A. It's worth it only if you want
   the extras: Share → Car Screen, a lock-screen/Control Center widget, Siri ("next song on the
   car"), or control with no hotspot. On a free account, that app needs reinstalling weekly. It
   could also become the first module of the parked hub app, to save one of the 3 app slots.
3. **A native Android app isn't needed.** A covers Android phones fully.

## 6. UI draft (iPhone portrait; the same layout on Android)

The look matches the car: the same neon palette and fonts (Space Grotesk numbers, Inter text). It
**follows the car's theme phase**, so it's dark at night and light by day. Big touch targets
(≥ 56 pt) and haptics where available.

```
┌───────────────────────────────┐   Header: car name, link status
│ ● Wagon R      Night · 31°C   │   (● green = connected)
├───────────────────────────────┤
│        ┌───────────────┐      │
│        │   album art   │      │   NOW PLAYING (default tab)
│        │  (spinning    │      │
│        │   disc edge)  │      │
│        └───────────────┘      │
│  Lat Lag Gayee                │
│  Benny Dayal · Spotify        │
│  1:20 ━━━━━━●──────── 4:40    │   seek (drag)
│   ⤮    ⏮    ( ⏸ )    ⏭    ⟲   │   shuffle prev PLAY next repeat
│  🔈 ━━━━━━━━●────────  6      │   volume 0–30, follows the knob
│  [Bluetooth][Spotify][YouTube]│   source chips
│  Up next: Andaz E Karam       │
├───────────────────────────────┤
│  ♪ Media  ◎ Drive  ➤ Go  ▦ Apps  ⚙ │   tab bar
└───────────────────────────────┘

DRIVE (glance)                    GO (send to car)
┌─────────────────────────┐       ┌─────────────────────────┐
│      46  km/h           │       │ Where to?               │
│   CITY · gear 3 (est.)  │       │ [ address or link     ] │
│ AVG 44  MAX 80  0:34    │       │ Recent: Home · Office   │
│ 📍 Gulberg III, Lahore   │       │ Saved:  ➕ add          │
│ ☾ 13° Clear · wind 5    │       │ [  Navigate on car  ]   │
└─────────────────────────┘       └─────────────────────────┘

APPS                              SCREEN (in ⚙)
┌─────────────────────────┐       ┌─────────────────────────┐
│ Favourites (big tiles)  │       │ Page: Drive Media Apps  │
│ All apps (grid, icons   │       │ Theme: Auto D Day Dusk N│
│ from the car)           │       │ Brightness ━━━●──       │
└─────────────────────────┘       │ Pairing · forget phone  │
                                  └─────────────────────────┘
```

**First run (pairing):** open the remote → "Enter the code shown on the car screen" → the car shows
a 6-digit code for 2 minutes → done. The phone keeps a key, and "Forget this phone" sits in the
Screen tab and on the car.

**States:**
- **Not connected:** "Car not found. Is the hotspot on and the car screen awake?" with a retry button.
- **Nothing playing:** the source chips become the main action.

## 7. What the head unit needs (Android side)

- **Live state:**
  - `GET /api/state`: one JSON snapshot of now playing (title, artist, source, position,
    duration, playing, canSeek, shuffle/repeat available, up next), volume and max, page, theme
    phase, speed/gear/mode/trip, place, weather, sources and favourites.
  - `GET /api/events`: Server-Sent Events push changes straight away (knob turned, track changed),
    with no polling.
- **Art and icons:** `GET /api/art` (current album art, JPEG) and `GET /api/icon?pkg=` (app icons).
- **Commands:** media (play/pause/next/prev/seek/shuffle/repeat), volume set and mute, source,
  preset, page, theme, launch app, open equaliser, navigate (destination → Google Maps intent),
  brightness.
- **Pairing:** a code shown on the car screen. The phone gets a key, and every command is signed
  with the existing `core/Hmac` + counter (replays rejected). This uses the code already written,
  and the same scheme protects a future Bluetooth link.
- **Finding the car:**
  - Keep `172.20.10.5:8080` working.
  - Try answering `carscreen.local` (a small mDNS responder on the unit), so the bookmark survives
    the hotspot handing out a different address. *To verify on iOS and Android.*
- **Web app:** `remote.html` becomes a small installable web app (manifest, icons, offline shell).
  The phone UI uses the same theme tokens as the launcher, read from `/api/state`.

## 8. Risks

| Risk | Mitigation |
|---|---|
| Hotspot gives the unit a different IP | `carscreen.local`; the page also remembers the last address; the car's Settings page shows the address |
| `.local` names not resolved on some Android phones | Fall back to the IP bookmark; a QR code on the car screen to open the remote |
| Two controllers at once (car screen + phone) | The unit is the single source of truth; the phone only sends commands and shows pushed state |
| Someone else on the hotspot | Pairing code + signed commands; unpaired requests rejected |
| Battery/CPU on the unit | The event stream sends only changes; nothing runs while no phone is connected |
| Driver distraction | Large controls; typing only on Go (optional lock while moving) |
| iOS Home Screen web-app limits (no background, no Share sheet) | Accepted for A. That's exactly what B would add. |

## 9. Testing

- **Mac (Java):** state JSON builder, command parsing, pairing and signing (extending the existing
  tests), navigate-intent building, and theme/state mapping.
- **Device (unit):**
  - each command over HTTP with `curl`;
  - pairing rejects a wrong code and replays;
  - events arrive within 300 ms of turning the knob;
  - no extra frame cost on the launcher while a phone is connected.
- **Phone:** you test it on your iPhone (Add to Home Screen) and on an Android phone if you have one.
  I'll also run the page in desktop Safari/Chrome at phone size for layout.

## 10. Open questions

1. **Which path:** A (recommended), B (native iPhone now), or C (Vercel + relay)?
2. Is **Send to car** (navigation) wanted in the first version? (Recommended: yes. It's the most
   useful thing a passenger can do.)
3. Is **Brightness** wanted? It depends on what the unit allows; I'll check before the plan.
4. **Lock typing while moving** (> 10 km/h)? (Recommended: yes, for the Go tab only.)
5. Name on the Home Screen: "Car Remote", or something else?
6. Mark [iphone-remote-app.md](iphone-remote-app.md) as superseded by this spec? (Recommended: yes.
   Its Bluetooth design returns only if you pick B.)
