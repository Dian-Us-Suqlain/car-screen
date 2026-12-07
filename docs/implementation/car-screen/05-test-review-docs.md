# Phase 5 — Test, review, docs, hand-over

## Test (test-feature skill)

- Run every automated check: `./test.sh` (Java core) and the XCTest suite; release builds of the
  APK and the iOS app. Capture real output in a test report under `docs/`.
- No simulators created; iOS build/install targets the connected iPhone 14 Pro.
- Record the owner-run on-device checklist results (from phases 1, 3, 4) in the report.

## Review (review-feature skill)

- Run `/code-review`, then check against these specs/plan and the general + project checklists.
- Verify findings, fix the real ones, re-test. Write the review report.

## Docs

- Feature pages: how the launcher works, how to install/update it, the iPhone app, pairing,
  re-enabling ADB after a reboot (see the private, git-ignored `private/head-unit-access.md`).
- Troubleshooting (default-Home reset, BLE not found, map offline, app expired).
- `docs/CHANGELOG.md`, a short project summary, and keep the private `private/cleanup-log.md`
  current.

## Hand-over & commit gate

- Tell the owner it's ready and exactly what to try in the car.
- Ask **"commit" or "commit and push"**; do exactly that (push → `main` unless a branch is named).
  Never force-push. Never add Claude as a contributor.
- The work lives in `~/Projects/car-screen` (git init if not already a repo — ask first).
