#!/usr/bin/env bash
# One check for the native app: XML sanity, build, unit tests, androidTest compile,
# and the privacy rules (no INTERNET permission, allowBackup=false, no secrets files).
# Used by GitHub Actions (native.yml) before every APK, and by hand: bash scripts/check.sh
set -euo pipefail
cd "$(dirname "$0")/.."

echo "== XML files are well formed (no -- inside comments)"
python3 - <<'PY'
import glob, sys, xml.parsers.expat
bad = 0
for f in glob.glob("native/app/src/**/*.xml", recursive=True):
    try:
        p = xml.parsers.expat.ParserCreate(); p.Parse(open(f, "rb").read(), True)
    except Exception as e:
        print("BAD XML", f, e); bad = 1
sys.exit(bad)
PY

echo "== No early return inside composables"
python3 scripts/check-composables.py || { echo "use if/else instead of return (see CLAUDE.md)"; exit 1; }

echo "== No keys or APKs tracked in git"
if git ls-files | grep -E '\.(p12|jks|keystore|apk)$'; then echo "key or APK file is tracked"; exit 1; fi

echo "== Manifest privacy rules"
M=native/app/src/main/AndroidManifest.xml
if grep -q 'android.permission.INTERNET' "$M"; then echo "INTERNET permission is not allowed"; exit 1; fi
grep -q 'android:allowBackup="false"' "$M" || { echo "allowBackup must be false"; exit 1; }

echo "== Build and tests"
cd native
chmod +x gradlew
./gradlew --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest

echo "== APK has no INTERNET permission"
BT=$(ls -d "${ANDROID_HOME:-/home/user/android-sdk}"/build-tools/*/ | sort -V | tail -1)
if "${BT}aapt2" dump permissions app/build/outputs/apk/debug/app-debug.apk | grep -qi internet; then
  echo "built APK asks for INTERNET"; exit 1
fi
echo "ALL CHECKS PASSED"
