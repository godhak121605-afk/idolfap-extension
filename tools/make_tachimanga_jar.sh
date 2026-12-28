#!/usr/bin/env bash
# Build a Tachimanga (iOS) JAR from a Mihon extension APK.
#
# Usage: tools/make_tachimanga_jar.sh <input.apk> <output.jar>
#
# Converts classes.dex to JVM classes with dex2jar, repacks the APK manifest
# and resources, then signs the JAR with the same keystore as the APK.
# Environment overrides:
#   KEYSTORE      keystore path          (default ~/.android/debug.keystore)
#   KEYSTORE_PASS keystore password      (default android)
#   KEY_ALIAS     key alias              (default androiddebugkey)
#   KEY_PASS      key password           (default android)
#   DEX_TOOLS_DIR extracted dex-tools    (default /tmp/dex-tools-v2.4)

set -euo pipefail

APK="${1:?usage: make_tachimanga_jar.sh <input.apk> <output.jar>}"
OUT="${2:?usage: make_tachimanga_jar.sh <input.apk> <output.jar>}"

KEYSTORE="${KEYSTORE:-$HOME/.android/debug.keystore}"
KEYSTORE_PASS="${KEYSTORE_PASS:-android}"
KEY_ALIAS="${KEY_ALIAS:-androiddebugkey}"
KEY_PASS="${KEY_PASS:-android}"
DEX_TOOLS_DIR="${DEX_TOOLS_DIR:-/tmp/dex-tools-v2.4}"
DEX_TOOLS_URL="https://github.com/pxb1988/dex2jar/releases/download/v2.4/dex-tools-v2.4.zip"

if [ ! -x "$DEX_TOOLS_DIR/d2j-dex2jar.sh" ]; then
  echo "Downloading dex-tools to $DEX_TOOLS_DIR"
  TMP_ZIP="$DEX_TOOLS_DIR.zip"
  curl -fsSL -o "$TMP_ZIP" "$DEX_TOOLS_URL"
  rm -rf "$DEX_TOOLS_DIR" && mkdir -p "$(dirname "$DEX_TOOLS_DIR")"
  unzip -q -o "$TMP_ZIP" -d "$(dirname "$DEX_TOOLS_DIR")"
  rm -f "$TMP_ZIP"
  chmod +x "$DEX_TOOLS_DIR"/*.sh
fi

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

unzip -q -o "$APK" -d "$TMP/apk"
"$DEX_TOOLS_DIR/d2j-dex2jar.sh" -f -o "$TMP/classes.jar" "$TMP/apk/classes.dex"

mkdir -p "$TMP/jar"
(cd "$TMP/jar" && unzip -q -o "$TMP/classes.jar")
cp "$TMP/apk/AndroidManifest.xml" "$TMP/jar/"
for item in resources.arsc res kotlin; do
  if [ -e "$TMP/apk/$item" ]; then
    cp -R "$TMP/apk/$item" "$TMP/jar/"
  fi
done

OUT_ABS="$(cd "$(dirname "$OUT")" && pwd)/$(basename "$OUT")"
rm -f "$OUT_ABS"
(cd "$TMP/jar" && zip -q -r -X "$OUT_ABS" . -x 'META-INF/*')
OUT="$OUT_ABS"

jarsigner -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" -keypass "$KEY_PASS" \
  -sigalg SHA256withRSA -digestalg SHA-256 "$OUT" "$KEY_ALIAS" >/dev/null
jarsigner -verify "$OUT" >/dev/null

if command -v keytool >/dev/null 2>&1; then
  FINGERPRINT="$(keytool -printcert -jarfile "$OUT" 2>/dev/null | awk '/SHA256:/ {gsub(/:/, "", $2); print tolower($2); exit}')"
  echo "JAR ready: $OUT (cert SHA-256: ${FINGERPRINT:-unknown})"
else
  echo "JAR ready: $OUT"
fi
