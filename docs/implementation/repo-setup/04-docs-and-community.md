# Step 4: Docs and community files

- **`README.md`:** pitch, a hero image (Drive page, night), the CI badge, a theme gallery
  (4 phases × Drive/Media), the web remote image, features, hardware, how it's built (no Gradle) and
  why, quick start, project layout, roadmap (Apps page, phone remote), a docs index, credits (pointing
  to NOTICE), and the license.
- **`LICENSE`:** MIT, "Copyright (c) 2026 Dian Us Suqlain". That's the name already on your GitHub
  profile and in your other MIT repos.
- **`NOTICE`:** credits for:
  - Inter and Space Grotesk (SIL OFL 1.1, licences in `app/assets/fonts/`);
  - Lucide icons (ISC);
  - map data © OpenStreetMap contributors (ODbL);
  - the Open-Meteo weather service (CC BY 4.0), if `Weather` uses it.
- **`CONTRIBUTING.md`:**
  - the spec → plan → build → test → review flow;
  - how to run `./test.sh`, `./build.sh` and `scripts/privacy-check.sh`;
  - style: Java 8 source level, no Gradle, no new dependencies without a spec;
  - commits: no AI attribution lines;
  - never commit `private/`, keystores or APKs.
- **`CODE_OF_CONDUCT.md`:** Contributor Covenant 2.1. Contact goes through GitHub (private
  vulnerability reporting or your profile), with **no email address**.
- **`SECURITY.md`:** report privately with GitHub's "Report a vulnerability" (turned on in step 5).
  Known limitation: the web remote has no pairing yet.
- **Templates:** `.github/pull_request_template.md`, plus `.github/ISSUE_TEMPLATE/bug_report.yml`,
  `feature_request.yml` and `config.yml`.
- **`CHANGELOG.md`** (Keep a Changelog format; 0.1.0 is this state) and **`.editorconfig`**.

**Verify:** every relative link in the new Markdown files resolves (a small link check in the review
step), and no file contains an email address (the privacy check).
