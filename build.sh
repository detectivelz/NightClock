#!/usr/bin/env bash
# Builds NightClock.apk directly with aapt2 + javac + d8 + zipalign + apksigner (no Gradle needed).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd -W)"
SDK="${ANDROID_HOME:-C:/Android/Sdk}"
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-36/android.jar"
APP="$ROOT/app/src/main"
BUILD="$ROOT/build"
OUT="$ROOT/out"

rm -rf "$BUILD"
mkdir -p "$BUILD/res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$OUT"

echo "[1/6] aapt2 compile"
"$BT/aapt2.exe" compile --dir "$APP/res" -o "$BUILD/res/compiled.zip"

echo "[2/6] aapt2 link"
"$BT/aapt2.exe" link \
  -o "$BUILD/base.apk" \
  -I "$PLATFORM" \
  --manifest "$APP/AndroidManifest.xml" \
  -A "$APP/assets" \
  -R "$BUILD/res/compiled.zip" \
  --java "$BUILD/gen" \
  --min-sdk-version 19 \
  --target-sdk-version 35 \
  --version-code 12 \
  --version-name 1.7 \
  --auto-add-overlay

echo "[3/6] javac"
find "$APP/java" "$BUILD/gen" -name "*.java" | sed 's/.*/"&"/' > "$BUILD/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -nowarn \
  -bootclasspath "$PLATFORM" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "[4/6] d8"
jar cf "$BUILD/classes.jar" -C "$BUILD/classes" .
"$BT/d8.bat" --release --lib "$PLATFORM" --min-api 19 --output "$BUILD/dex" "$BUILD/classes.jar"

echo "[5/6] package + zipalign"
cp "$BUILD/base.apk" "$BUILD/unsigned.apk"
python "$ROOT/tools/add_dex.py" "$BUILD/unsigned.apk" "$BUILD/dex/classes.dex" "$BUILD/withdex.apk"
"$BT/zipalign.exe" -f -p 4 "$BUILD/withdex.apk" "$BUILD/aligned.apk"

echo "[6/6] sign"
# Signing key is NOT part of the repository. Point NC_KEYSTORE at your keystore (default: ./nightclock.keystore),
# set NC_KS_PASS (required) and optionally NC_KS_ALIAS (default: nightclock) / NC_KEY_PASS (default: NC_KS_PASS).
KS="${NC_KEYSTORE:-$ROOT/nightclock.keystore}"
KS_ALIAS="${NC_KS_ALIAS:-nightclock}"
if [ -z "${NC_KS_PASS:-}" ]; then
  echo "error: NC_KS_PASS is not set. Set it to your keystore password (see README: 重新编译)." >&2
  exit 1
fi
if [ ! -f "$KS" ]; then
  echo "error: keystore not found: $KS (generate one with keytool and set NC_KEYSTORE, see README: 重新编译)." >&2
  exit 1
fi
export NC_KEY_PASS="${NC_KEY_PASS:-$NC_KS_PASS}"
"$BT/apksigner.bat" sign \
  --ks "$KS" \
  --ks-key-alias "$KS_ALIAS" \
  --ks-pass env:NC_KS_PASS \
  --key-pass env:NC_KEY_PASS \
  --out "$OUT/NightClock.apk" \
  "$BUILD/aligned.apk"
"$BT/apksigner.bat" verify --verbose "$OUT/NightClock.apk" | head -5
ls -la "$OUT/NightClock.apk"
