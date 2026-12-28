#!/usr/bin/env bash
# Build a Tachimanga (iOS) JAR from a Mihon extension APK.
#
# Usage: tools/make_tachimanga_jar.sh <input.apk> <output.jar>
#
# Converts classes.dex to JVM classes with dex2jar, repacks the APK manifest
# and resources, then signs the JAR with the same keystore as the APK.
# Needs: java, jarsigner, keytool, python3, curl, unzip (or python3 zipfile).
# Environment overrides:
#   KEYSTORE      keystore path          (default ~/.android/debug.keystore)
#   KEYSTORE_PASS keystore password      (default android)
#   KEY_ALIAS     key alias              (default androiddebugkey)
#   KEY_PASS      key password           (default android)
#   DEX_TOOLS_DIR extracted dex-tools    (default /tmp/dex-tools-v2.4)

set -euo pipefail

APK="${1:?usage: make_tachimanga_jar.sh <input.apk> <output.jar>}"
OUT="${2:?usage: make_tachimanga_jar.sh <input.apk> <output.jar>}"

KEYSTORE_SET="${KEYSTORE:+1}"
KEYSTORE="${KEYSTORE:-$HOME/.android/debug.keystore}"
KEYSTORE_PASS="${KEYSTORE_PASS:-android}"
KEY_ALIAS="${KEY_ALIAS:-androiddebugkey}"
KEY_PASS="${KEY_PASS:-android}"
DEX_TOOLS_DIR="${DEX_TOOLS_DIR:-/tmp/dex-tools-v2.4}"
DEX_TOOLS_URL="https://github.com/pxb1988/dex2jar/releases/download/v2.4/dex-tools-v2.4.zip"

if [ ! -x "$DEX_TOOLS_DIR/d2j-dex2jar.sh" ]; then
  echo "Downloading dex-tools to $DEX_TOOLS_DIR"
  TMP_ZIP="$(mktemp -d)/dex-tools.zip"
  curl -fsSL --retry 3 --retry-delay 2 -o "$TMP_ZIP" "$DEX_TOOLS_URL"
  rm -rf "$DEX_TOOLS_DIR"
  python3 - "$TMP_ZIP" "$(dirname "$DEX_TOOLS_DIR")" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    z.extractall(sys.argv[2])
PY
  rm -f "$TMP_ZIP"
  chmod +x "$DEX_TOOLS_DIR"/*.sh
fi

if [ ! -f "$KEYSTORE" ]; then
  if [ -n "$KEYSTORE_SET" ]; then
    echo "Keystore not found: $KEYSTORE" >&2
    exit 1
  fi
  # Default debug keystore does not exist yet: create one (same defaults as Android Studio).
  mkdir -p "$(dirname "$KEYSTORE")"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" -keypass "$KEY_PASS" \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

mkdir -p "$TMP/apk"
python3 - "$APK" "$TMP/apk" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    z.extractall(sys.argv[2])
PY

"$DEX_TOOLS_DIR/d2j-dex2jar.sh" -f -o "$TMP/classes.jar" "$TMP/apk/classes.dex"

OUT_ABS="$(cd "$(dirname "$OUT")" && pwd)/$(basename "$OUT")"
rm -f "$OUT_ABS"
python3 - "$TMP/apk" "$TMP/classes.jar" "$OUT_ABS" <<'PY'
import sys, zipfile
from pathlib import Path

apk_dir, classes_jar, out_jar = Path(sys.argv[1]), sys.argv[2], sys.argv[3]
with zipfile.ZipFile(out_jar, "w", zipfile.ZIP_DEFLATED) as out:
    with zipfile.ZipFile(classes_jar) as z:
        for info in z.infolist():
            if info.is_dir() or info.filename.startswith("META-INF/"):
                continue
            out.writestr(info.filename, z.read(info.filename))
    for name in ("AndroidManifest.xml", "resources.arsc"):
        path = apk_dir / name
        if path.is_file():
            out.write(path, name)
    for folder in ("res", "kotlin"):
        root = apk_dir / folder
        if root.is_dir():
            for path in sorted(root.rglob("*")):
                if path.is_file():
                    out.write(path, path.relative_to(apk_dir).as_posix())
PY

jarsigner -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" -keypass "$KEY_PASS" \
  -sigalg SHA256withRSA -digestalg SHA-256 "$OUT_ABS" "$KEY_ALIAS" >/dev/null
jarsigner -verify "$OUT_ABS" >/dev/null

if command -v keytool >/dev/null 2>&1; then
  FINGERPRINT="$(keytool -printcert -jarfile "$OUT_ABS" 2>/dev/null | awk '/SHA256:/ {gsub(/:/, "", $2); print tolower($2); exit}')"
  echo "JAR ready: $OUT_ABS (cert SHA-256: ${FINGERPRINT:-unknown})"
else
  echo "JAR ready: $OUT_ABS"
fi
