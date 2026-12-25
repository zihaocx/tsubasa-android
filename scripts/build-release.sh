#!/usr/bin/env bash
# Build a signed release APK and the data needed for update.json.
# Usage: scripts/build-release.sh [--bump]
# Optional signing env:
#   TSUBASA_KEYSTORE, TSUBASA_KEYSTORE_PASSWORD, TSUBASA_KEY_ALIAS,
#   TSUBASA_KEY_PASSWORD
# Without them the local build uses the existing debug certificate so current
# installs can update in place. CI should provide a fixed release keystore.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

BUMP=0
for arg in "$@"; do
    case "$arg" in
        --bump) BUMP=1 ;;
        -h|--help)
            echo "Usage: $0 [--bump]"
            echo "  --bump  increment app versionCode/versionName before building"
            exit 0
            ;;
        *) echo "Unknown argument: $arg" >&2; exit 2 ;;
    esac
done

if [ "$BUMP" -eq 1 ]; then
    python3 scripts/bump-version.py
fi

VERSION_NAME=$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -1)
VERSION_CODE=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)
CORE_VERSION=$(tr -d '[:space:]' < third_party/tsubasa/tools/release/LAST)
[ -n "$VERSION_NAME" ] && [ -n "$VERSION_CODE" ] || { echo "Cannot read app version" >&2; exit 1; }

export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
if [ -n "${TSUBASA_KEYSTORE:-}" ]; then
    echo "Signing with fixed release keystore from TSUBASA_KEYSTORE"
else
    echo "TSUBASA_KEYSTORE not set; using existing debug certificate for compatibility"
fi

./gradlew clean :app:assembleRelease :app:lintDebug --no-daemon --console=plain
APK="app/build/outputs/apk/release/app-release.apk"
if [ ! -f "$APK" ]; then
    # Some AGP versions leave the signed file named app-release.apk; fail clearly otherwise.
    APK=$(find app/build/outputs/apk/release -maxdepth 1 -name '*.apk' | head -1)
fi
[ -f "$APK" ] || { echo "Release APK was not produced" >&2; exit 1; }

APKSIGNER=$(find "$ANDROID_HOME/build-tools" -maxdepth 2 -type f -name apksigner 2>/dev/null | sort -V | tail -1)
if [ -n "$APKSIGNER" ]; then
    "$APKSIGNER" verify --print-certs "$APK" >/dev/null
fi

mkdir -p dist
OUT="dist/Tsubasa-${VERSION_NAME}-arm64-release.apk"
cp "$APK" "$OUT"
SHA=$(sha256sum "$OUT" | awk '{print $1}')
CERT=$( [ -n "$APKSIGNER" ] && "$APKSIGNER" verify --print-certs "$OUT" 2>/dev/null | sed -n 's/V2 Signer: certificate SHA-256 digest: //p' | head -1 || true)

if [ -n "${TSUBASA_EXPECTED_CERT:-}" ] && [ "$CERT" != "$TSUBASA_EXPECTED_CERT" ]; then
    echo "Signing certificate mismatch: got $CERT expected $TSUBASA_EXPECTED_CERT" >&2
    exit 1
fi

RELEASE_BASE_URL="${RELEASE_BASE_URL:-https://github.com/zihaocx/tsubasa-android/releases/download/v${VERSION_NAME}}"
APK_NAME=$(basename "$OUT")
NOTES="${RELEASE_NOTES:-Tsubasa ${VERSION_NAME}}"
python3 - "$VERSION_NAME" "$VERSION_CODE" "$CORE_VERSION" "$RELEASE_BASE_URL/$APK_NAME" "$SHA" "$NOTES" <<'PY'
import json, sys
version, code, core, url, sha, notes = sys.argv[1:]
with open("dist/update.json", "w", encoding="utf-8") as f:
    json.dump({
        "versionName": version,
        "versionCode": int(code),
        "coreVersion": core,
        "apkUrl": url,
        "sha256": sha,
        "notes": notes,
    }, f, ensure_ascii=False, indent=2)
    f.write("\n")
PY

echo
echo "APK: $OUT"
echo "SHA256: $SHA"
[ -n "$CERT" ] && echo "Signing certificate SHA256: $CERT"
echo "Manifest: dist/update.json"
