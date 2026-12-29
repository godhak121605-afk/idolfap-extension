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

APKANALYZER="$(command -v apkanalyzer 2>/dev/null || true)"
if [ -z "$APKANALYZER" ]; then
  for base in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "/opt/homebrew/share/android-commandlinetools" "/usr/local/lib/android/sdk"; do
    if [ -n "$base" ] && [ -x "$base/cmdline-tools/latest/bin/apkanalyzer" ]; then
      APKANALYZER="$base/cmdline-tools/latest/bin/apkanalyzer"
      break
    fi
  done
fi
if [ -z "$APKANALYZER" ]; then
  echo "apkanalyzer not found (set ANDROID_HOME); cannot decode AndroidManifest.xml" >&2
  exit 1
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

# Tachimanga reads AndroidManifest.xml from the JAR as plain XML text.
"$APKANALYZER" manifest print "$APK" > "$TMP/manifest.printed.xml"
python3 - "$TMP/manifest.printed.xml" "$TMP/AndroidManifest.xml" <<'PY'
import sys
xml = open(sys.argv[1], encoding="utf-8").read()
extra = """        <meta-data
            android:name="tachiyomix.name"
            android:value="IdolFap" />

        <meta-data
            android:name="tachiyomix.contentWarning"
            android:value="2" />

        <meta-data
            android:name="tachiyomix.extensionLib"
            android:value="1.4" />

"""
marker = "    </application>"
if marker not in xml:
    raise SystemExit("Unexpected manifest format: no </application>")
xml = xml.replace(marker, extra + marker, 1)
app_marker = "    <application"
if app_marker not in xml:
    raise SystemExit("Unexpected manifest format: no <application>")
if 'android:name="tachiyomi.extension"' not in xml:
    feature = '    <uses-feature android:name="tachiyomi.extension" />\n\n'
    xml = xml.replace(app_marker, feature + app_marker, 1)
xml = xml.replace('android:label="IdolFap"', 'android:label="Tachiyomi: IdolFap"', 1)
open(sys.argv[2], "w", encoding="utf-8").write(xml)
PY

OUT_ABS="$(cd "$(dirname "$OUT")" && pwd)/$(basename "$OUT")"
rm -f "$OUT_ABS"
python3 - "$TMP/apk" "$TMP/classes.jar" "$TMP/AndroidManifest.xml" "$OUT_ABS" <<'PY'
import sys, zipfile
from pathlib import Path

apk_dir, classes_jar, manifest_xml, out_jar = Path(sys.argv[1]), sys.argv[2], Path(sys.argv[3]), sys.argv[4]
# Tachimanga supplies the Kotlin runtime, OkHttp, Jsoup and the extension API itself.
# Package only the extension classes, like the official Keiyoushi JARs; bundled
# kotlin-stdlib classes can clash with the runtime inside the app.
EXTENSION_PREFIX = "eu/kanade/tachiyomi/extension/all/idolfap/"
with zipfile.ZipFile(out_jar, "w", zipfile.ZIP_DEFLATED) as out:
    with zipfile.ZipFile(classes_jar) as z:
        for info in z.infolist():
            if info.is_dir() or not info.filename.startswith(EXTENSION_PREFIX):
                continue
            out.writestr(info.filename, z.read(info.filename))
    out.write(manifest_xml, "AndroidManifest.xml")
    arsc = apk_dir / "resources.arsc"
    if arsc.is_file():
        out.write(arsc, "resources.arsc")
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
