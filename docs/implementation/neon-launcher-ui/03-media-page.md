# Phase 3: Media page

## Steps

1. **Pure core:** `Spectrum`:
   - `simulate(tSeconds, preset, gain)` → 64 levels (the demo's 118 BPM kick / mids / hats).
   - `fromFft(byte[] fft, preset, gain)` → 64 log-spaced bands, normalised.
   - `smooth(prev, target)`: fast attack 0.55, decay 0.9.
   - `FallbackDetector`: if playing and the real peak stays below a threshold for 3 s → simulated; switch back when
     real data returns.
2. **`src/AudioViz`:** `Visualizer(0)`, capture size 512, FFT listener at max rate. Needs `RECORD_AUDIO` +
   `MODIFY_AUDIO_SETTINGS` (runtime prompt once, explained on screen). Released when the Media page is hidden or the screen is off.
   On any exception it switches to simulated mode for the session.
3. **`ui/VisualizerView`:** one View draws all 64 mirrored rounded bars from a level array (one `drawRoundRect`
   each, a shared gradient shader). Driven by `Choreographer` only while visible.
4. **`ui/DiscView`:** vinyl disc as a cached bitmap, rotated in `onDraw` while playing (6 s/rev).
5. **Info + controls:** "Playing from <source> · <device>", title 48, artist; seek `SliderView` (horizontal,
   thumb glow) → `MediaController.getTransportControls().seekTo`; shuffle/repeat via `setShuffleMode`/
   `setRepeatMode` where the session supports them (hidden otherwise); prev / play 84 / next.
   Where there is no session, media key events are used as before.
6. **Volume:** vertical `SliderView` + mute → `AudioManager.setStreamVolume(STREAM_MUSIC, 0..30)`, listens to
   `VOLUME_CHANGED_ACTION` so hardware knobs move the slider. **Check by ear** that the speaker follows. If the
   MCU ignores it, fall back to `adjustStreamVolume` steps / the vendor broadcast found in `com.imotor.*`.
7. **Source switcher:** Bluetooth → `com.imotor.btmusic`, Spotify → `com.spotify.music`, YouTube, Radio
   (vendor package found on the unit), USB → `com.imotor.music`. Only installed ones are shown. The active source is
   taken from the active MediaSession package.
8. **Presets:** Flat / Bass+ / Vocal / Rock / Night weight the visualiser (as the demo). Long-press or a "Tune" chip opens
   `com.imotor.settings.SOUND_SETTINGS` (the unit's equaliser). Note in UI: real EQ is in the unit's equaliser app.
9. **Up next:** the next item from `MediaController.getQueue()` if present; hidden if not.
10. **Manifest:** add `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`.

## Files

New: `core/Spectrum.java`, `src/AudioViz.java`, `ui/VisualizerView.java`, `ui/DiscView.java`, `ui/SliderView.java`,
`page/MediaPage.java`. Changed: `NowPlaying.java` (expose controller, position, queue, shuffle/repeat),
`AndroidManifest.xml`, `AllTests.java`.

## Tests to add

Spectrum: simulate silent when gain 0; bass band peaks on the beat; presets scale the right bands; FFT banding of
a synthetic single-tone FFT lights the expected band; smoothing attack/decay; FallbackDetector timing both ways.

## Verify

With iPhone music over Bluetooth: bars follow the song (real mode; log line `viz=real`). Pause → bars settle. Radio →
fallback (log `viz=sim`). Volume slider ↔ car knob both ways. gfxinfo with the visualiser running ≤5% jank.

## Progress (2026-12-06)

Implemented and checked on the head unit with Spotify playing. Unit tests: 171 passed, 0 failed.

**Built:** `core/Spectrum` (+ tests), `data/AudioViz`, `ui/VisualizerView`, `ui/DiscView`, `ui/SliderView`,
`ui/Views` (shared builders, also used by DrivePage), `page/MediaPage`; NowPlaying gained art, seek, custom
actions, queue (+ `onQueueChanged`). Manifest: `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`.

**Verified on the unit**
- Real visualiser: `viz=capture started (size 1024, 20 Hz)` then `viz=real`; bars follow the song.
- Album art on the disc label; disc spins only while playing (GPU layer + setRotation).
- Spotify publishes "Toggle shuffle" / repeat as custom actions → both buttons shown; "Up next" from its queue.
- Volume both ways: slider → speaker volume (tap set 3, then 6); volume key → page shows 7 and back to 6.
  Note: `media volume --set` changes the *default* device, not the speaker, so use keys or the slider to test.
- 30 fps while playing: interval median 33.4 ms, 2/119 frames late, GPU median 6 ms. Idle (nothing playing)
  ~3 frames/s.
- Night and forced Day screenshots.

**Deviations from the plan**
- Package `data` (not `src`). Radio source removed at the user's request (the unit's app is `com.imotor.fmam`).
- Capture size 1024 (43 Hz bins) instead of 512, and bar edges give every low bar its own bin (512 made the
  lowest bars move in identical pairs).
- Per-bar AGC (reference decays over ~10 s, floor 0.18, contrast exponent 1.8): with a fixed dB scale the
  bass bars sat pinned at full height and the highs barely moved.
- The audio permission is asked only when the user taps the "Bars are simulated · tap to follow the music"
  chip, not automatically (no surprise system dialog while driving).
- Shuffle/repeat use the app's custom actions (the framework MediaController has no shuffle/repeat API);
  their on/off state isn't exposed, so the icons stay neutral.
- Icon generation bug fixed (`scripts/icons.json`): a joined path's opening `m` is now `M x y l …`; sun,
  cloud-sun, cloud-lightning, shuffle, repeat, volume-x and usb drew wrongly before.

**Left for the user / later:** seek and shuffle by hand (not tapped in testing, to avoid disturbing playback);
Bluetooth-from-phone playback through the visualiser; phase-5 finger-swipe jank pass.
