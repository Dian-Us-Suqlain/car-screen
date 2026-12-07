#!/usr/bin/env bash
# Fails if anything personal or confidential is about to be published.
# Usage: scripts/privacy-check.sh            # files tracked by git (what a push would publish)
#        scripts/privacy-check.sh --history  # also every commit's changes and its author/committer
# Run by CI on every push. See CONTRIBUTING.md.
set -euo pipefail
cd "$(dirname "$0")/.."

SELF="scripts/privacy-check.sh"
fail=0
report() { echo "privacy-check: $1"; fail=1; }

# Content that must never be published. Extended regexes, matched case-insensitively.
PATTERNS=(
  '/Users/[A-Za-z]'                      # local home-folder paths
  'PASSWORD_DEVELOP|[0-9]{8}OOO'         # head unit developer-password formula (kept in private/)
  '_adb-tls-connect|adb-[0-9A-Z]{8,}'    # wireless-adb service names and device serials
  "[A-Za-z]+['’]s (iPhone|iPad|Galaxy|Pixel)"  # personal device names (hotspot / Bluetooth)
  'BEGIN [A-Z ]*PRIVATE KEY'
)
# Brand logos stay out of the public build. Only checked where icons live, so docs can discuss them.
BRAND='<!-- Simple Icons|"si:[a-z]'
BRAND_PATHS='^(app/|scripts/icons\.json$)'
# Any email address except GitHub no-reply and example addresses.
EMAIL='[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}'
EMAIL_OK='users\.noreply\.github\.com|@example\.(com|org)|noreply@|@users\.noreply'

files=$(git ls-files | grep -vxF "$SELF" || true)

# 1. Files that must never be tracked.
bad_files=$(printf '%s\n' "$files" | grep -E '(^|/)private/|\.(apk|keystore|jks|p12|pyc)$|(^|/)keystore$' || true)
[ -z "$bad_files" ] || report "tracked file(s) that must stay out of git:
$bad_files"

# 2. File contents.
if [ -n "$files" ]; then
  for p in "${PATTERNS[@]}"; do
    hits=$(printf '%s\n' "$files" | tr '\n' '\0' | xargs -0 grep -nIiE -- "$p" 2>/dev/null || true)
    [ -z "$hits" ] || report "pattern '$p' found:
$hits"
  done
  brand_files=$(printf '%s\n' "$files" | grep -E "$BRAND_PATHS" || true)
  if [ -n "$brand_files" ]; then
    hits=$(printf '%s\n' "$brand_files" | tr '\n' '\0' | xargs -0 grep -nIE -- "$BRAND" 2>/dev/null || true)
    [ -z "$hits" ] || report "brand logo(s) found:
$hits"
  fi
  hits=$(printf '%s\n' "$files" | tr '\n' '\0' | xargs -0 grep -noIE -- "$EMAIL" 2>/dev/null \
    | grep -vE "$EMAIL_OK" | grep -vE '@[0-9]+x\.|@(2|3)x' || true)
  [ -z "$hits" ] || report "email address(es) found:
$hits"
fi

# 3. History: every commit's author and committer, and every line ever added.
if [ "${1:-}" = "--history" ]; then
  ids=$(git log --format='%ae%n%ce' | sort -u | grep -vE "$EMAIL_OK" || true)
  [ -z "$ids" ] || report "commit author/committer address(es) are not GitHub no-reply:
$ids"
  added=$(git log -p --format= -- . ":(exclude)$SELF" | grep -E '^\+' || true)
  for p in "${PATTERNS[@]}"; do
    hits=$(printf '%s\n' "$added" | grep -iE -- "$p" || true)
    [ -z "$hits" ] || report "pattern '$p' found in history:
$hits"
  done
  hits=$(printf '%s\n' "$added" | grep -oE -- "$EMAIL" | grep -vE "$EMAIL_OK" | sort -u || true)
  [ -z "$hits" ] || report "email address(es) found in history:
$hits"
  hits=$(git log -p --format= -- app scripts/icons.json | grep -E '^\+' | grep -E -- "$BRAND" || true)
  [ -z "$hits" ] || report "brand logo(s) found in history:
$hits"
  gone=$(git log --format= --name-only | sort -u | grep -E '(^|/)private/|\.(apk|keystore|jks|p12)$' || true)
  [ -z "$gone" ] || report "file(s) that must stay out of git appear in history:
$gone"
fi

if [ "$fail" -ne 0 ]; then
  echo "privacy-check: FAILED"
  exit 1
fi
echo "privacy-check: OK ($(printf '%s\n' "$files" | grep -c . ) files${1:+, with history})"
