#!/bin/bash
# Runs the phone remote's dev server on the Mac with a fake car (no head unit needed).
# Usage: scripts/remote-dev.sh [port] [--speed=N] [--idle]   (default port 8080). Ctrl-C stops it.
#   --speed=N  hold the speed at N km/h (0 = parked, so the Go tab lets you type)
#   --idle     start with nothing playing
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"
OUT=build/remote-dev
rm -rf "$OUT"
mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" $(find app/src/com/carscreen/launcher/core -name '*.java') tests/RemoteDev.java
exec java -cp "$OUT" com.carscreen.launcher.tests.RemoteDev "$@"
