# Step 3: Screenshots

Taken on the unit over wireless adb (already connected). Only the launcher is touched: no other apps,
no settings, no file pickers.

1. Install the build from step 1 with `adb install -r build/out/car-launcher.apk`. It's signed with the same
   key, so it installs as an update.
2. For each phase (`night`, `dawn`, `day`, `dusk`):
   - Launch the launcher in that phase:
     `adb shell am start -n com.carscreen.launcher/.MainActivity --es com.carscreen.launcher.THEME <phase>`.
   - Swipe to the page with `adb shell input swipe` and wait about 1.5 s for the animations to finish.
   - Capture it: `adb exec-out screencap -p > docs/screenshots/<page>-<phase>.png`.

   Two pages (Drive, Media) × 4 phases gives 8 images.
3. **Reset:** run the same launch command with `auto`, then press Home so the unit is back on the
   Drive page.
4. **Web remote:** render `app/assets/remote.html` at 390×844 in the browser, served locally by
   `serve.py` (no unit needed), and save it as `docs/screenshots/remote.png`.
5. **Blur:** use Pillow from a throw-away Python environment in the job's scratch folder.
   `scripts/blur-regions.py` is committed; the environment isn't. Measure the regions once per page
   on the 1280×720 design canvas: the map card and place name, the Wi-Fi network name, the Bluetooth
   device name, and the now-playing title, artist and artwork. Use a strong Gaussian blur (radius 20
   or more) so the text can't be recovered.
6. **Check by eye:** I open every image and confirm nothing personal shows. Anything doubtful is
   blurred again or dropped. Then shrink each with Pillow's PNG optimiser, aiming for under 400 KB.

**Verify:** all 9 images are present and each has been viewed. The unit is left on the `auto` theme.
