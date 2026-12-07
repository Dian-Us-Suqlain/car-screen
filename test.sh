#!/usr/bin/env bash
# Runs the Mac-side tests for the launcher's pure-Java core (HTTP server, router, map maths, remote page).
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf build/test-classes
mkdir -p build/test-classes
javac -encoding UTF-8 -d build/test-classes \
  $(find app/src/com/carscreen/launcher/core tests -name '*.java')
java -cp build/test-classes com.carscreen.launcher.tests.AllTests app/assets/remote.html
