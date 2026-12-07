# Step 1: Privacy scrub

1. **Private docs:** create a git-ignored `private/` folder and move `docs/head-unit-access.md` into it,
   so it stops being tracked. Update the docs that mention it
   (`docs/implementation/car-screen/00-overview.md`, `docs/specs/neon-launcher-ui.md`) to say it's
   "kept private".
2. **`.gitignore`:** add `private/`, `.claude/`, `*.apk`, `*.keystore` and `*.jks` (belt and braces).
3. **Brand icons:** remove `BRANDS` from `scripts/icons-to-vectors.py`. Give the Spotify and YouTube
   sources in `MediaPage.addSources` generic Lucide glyphs (`music` and `clapperboard`/`play`). If a
   glyph isn't in `icons.json` yet, add its Lucide path. Regenerate the vectors, and delete
   `ic_l_spotify.xml` and `ic_l_youtube.xml`. The chips still say "Spotify" and "YouTube" in plain text.
4. **Author identity (this repo only):**
   `git config user.email 61990548+Dian-Us-Suqlain@users.noreply.github.com`.
   Your global git config is not touched.
5. **`scripts/privacy-check.sh`:** fails if the tracked files (or, with `--history`, every commit's
   changes) contain any of these:
   - your email address or variants of your name in an address;
   - `/Users/` paths;
   - the developer-password formula (its variable name and any date + "OOO" value);
   - adb TLS service names or device serials;
   - `.keystore` or `.apk` files;
   - Simple Icons brand files.

   CI runs it, and it can be run by hand.

**Tests:** the existing tests must still pass (`./test.sh`). Build locally with `./build.sh`. Install on
the unit and look at the Media page's source chips. The privacy check passes.
