#!/usr/bin/env bash
# Runs the Mac-side tests for the launcher's pure-Java core (HTTP server, phone remote, map maths).
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf build/test-classes
mkdir -p build/test-classes
javac -encoding UTF-8 -d build/test-classes \
  $(find app/src/com/carscreen/launcher/core tests -name '*.java')
java -cp build/test-classes com.carscreen.launcher.tests.AllTests
# The phone remote's JavaScript (crypto and app logic). GitHub's runners have Node; locally it's optional.
if command -v node >/dev/null 2>&1; then
  for t in tests/remote/*.test.mjs; do
    node "$t" | grep -E '^(FAIL|[0-9]+ passed)'
    test "${PIPESTATUS[0]}" -eq 0
  done
else
  echo "remote JS tests skipped: node not installed"
fi
