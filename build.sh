#!/usr/bin/env bash
# Builds the Car Screen launcher APK straight from the Android SDK tools (no Gradle):
# aapt2 (resources + manifest) -> javac -> d8 (dex) -> zipalign -> apksigner.
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_SDK_ROOT:-/opt/homebrew/share/android-commandlinetools}"
# build-tools 37+ ships native Apple Silicon binaries (30.x is Intel-only and needs Rosetta).
BT="$SDK/build-tools/37.0.0"
JAR="$SDK/platforms/android-30/android.jar"
VERSION_NAME="${VERSION_NAME:-0.1.0}"
VERSION_CODE="${VERSION_CODE:-1}"

APP=app
B=build
# The signing key must stay the same between builds, or the screen refuses updates.
KS=keystore/car-launcher.keystore

rm -rf "$B/res" "$B/gen" "$B/classes" "$B/dex" "$B"/*.apk
mkdir -p "$B/res" "$B/gen" "$B/classes" "$B/dex" "$B/out" keystore

echo "==> resources"
"$BT/aapt2" compile --dir "$APP/res" -o "$B/res/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest "$APP/AndroidManifest.xml" -A "$APP/assets" \
  --min-sdk-version 26 --target-sdk-version 30 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --java "$B/gen" -o "$B/base.apk" "$B/res/res.zip"

echo "==> compile"
find "$APP/src" "$B/gen" -name '*.java' > "$B/sources.txt"
javac -source 8 -target 8 -bootclasspath "$JAR" -classpath "$JAR" -Xlint:-options \
  -encoding UTF-8 -d "$B/classes" @"$B/sources.txt"

echo "==> dex"
find "$B/classes" -name '*.class' > "$B/classes.txt"
"$BT/d8" --release --min-api 26 --lib "$JAR" --output "$B/dex" $(cat "$B/classes.txt")

echo "==> package + sign"
cp "$B/base.apk" "$B/unsigned.apk"
(cd "$B/dex" && zip -q -j ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 "$B/unsigned.apk" "$B/aligned.apk"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias carlauncher \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Car Screen Launcher" >/dev/null
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias carlauncher --out "$B/out/car-launcher.apk" "$B/aligned.apk"
"$BT/apksigner" verify "$B/out/car-launcher.apk"
rm -f "$B/out/car-launcher.apk.idsig"

echo "==> built $B/out/car-launcher.apk ($(du -h "$B/out/car-launcher.apk" | cut -f1))"
