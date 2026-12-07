# Contributing

Thanks for wanting to help. Car Screen is small on purpose: plain Java, no Gradle, no libraries.
Please keep it that way.

## How work is done

Every change, a bug fix included, goes through the same steps:

1. **Spec** in `docs/specs/<task>.md`: the problem, how others solve it, options with trade-offs,
   risks and open questions. For a bug: the symptom, the cause with evidence, and the fix.
2. **Plan** in `docs/implementation/<task>/`: steps, files to change, tests to add, how it's verified.
3. **Build** it once the spec and plan are agreed. Open an issue first for anything bigger than a typo.
4. **Test** it: `./test.sh`, `scripts/privacy-check.sh`, and on a real head unit if it touches the UI.
5. **Review** the change before asking for a merge.
6. **Docs**: update the README, the [changelog](CHANGELOG.md) and any spec the change affects.

## Setup

- JDK 17, and the Android SDK command-line tools with `build-tools;37.0.0` and `platforms;android-30`.
  Set `JAVA_HOME` and `ANDROID_SDK_ROOT` if yours aren't at the Homebrew paths.
- `./test.sh` runs the unit tests for `core/` (pure Java, no Android needed).
- `./build.sh` builds `build/out/car-launcher.apk`, then `adb install -r build/out/car-launcher.apk`.
- `scripts/privacy-check.sh` must pass. CI runs it with `--history`.

## Code rules

- Java 8 source level (`build.sh` compiles with `-source 8`), Android API 26–30.
- No Gradle, no new dependencies, and no WebView UI without a spec that argues for it.
- Logic that doesn't need Android goes in `core/` and gets a test in `tests/AllTests.java`.
- Sizes are in 1280×720 design pixels and scaled by `DesignFrame`. Colours come from `theme.json`.
- Mind the hardware: 4 small cores and an entry-level GPU. Cache blurs and glows, and redraw only
  what changed.
- Icons: Lucide only (add the path to `scripts/icons.json`, run `python3 scripts/icons-to-vectors.py`).
  No brand logos.

## Never commit

- `keystore/` or any `*.keystore` / `*.jks` file: the signing key decides who can update the app.
- `build/` or APKs.
- `private/`: notes about a specific unit, passwords and device details.
- Personal data: email addresses, home paths, device names, locations. Screenshots go through
  `scripts/blur-regions.py` (`--preset drive` blurs the map, place name, Wi-Fi and Bluetooth names),
  and every screenshot is checked by eye.

`.gitignore` and `scripts/privacy-check.sh` catch the common cases, not all of them.

## Commits and pull requests

- Small commits, with the message saying what changed and why. No AI attribution or co-author lines.
- **Commit with your GitHub no-reply address** (`git config user.email <id>+<login>@users.noreply.github.com`,
  shown under GitHub → Settings → Emails). CI's privacy check rejects any other commit address, so
  nobody's personal email ends up in the public history.
- Use the pull request template: link the spec, paste `./test.sh` output, and say how you checked it on a unit.
- `main` is protected. Pull requests need the `test` and `build` checks to pass. No force-pushes.

## Maintainers: branch protection

`main`'s protection was set up with this command (and can be re-applied with it):

```sh
gh api -X PUT repos/Dian-Us-Suqlain/car-screen/branches/main/protection --input - <<'EOF'
{
  "required_status_checks": { "strict": false, "contexts": ["test", "build"] },
  "enforce_admins": false,
  "required_pull_request_reviews": null,
  "restrictions": null,
  "allow_force_pushes": false,
  "allow_deletions": false
}
EOF
```

## Conduct and security

This project follows the [Code of Conduct](CODE_OF_CONDUCT.md). Report security problems privately,
as described in [SECURITY.md](SECURITY.md), not in a public issue.
