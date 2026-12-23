#!/usr/bin/env bash
# One check for the native app: XML sanity, build, unit tests, androidTest compile,
# and the privacy rules (only approved permissions, allowBackup=false, no secrets files).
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

echo "== Known mistakes (scripts/guard.py)"
python3 scripts/guard.py

echo "== No keys or APKs tracked in git"
if git ls-files | grep -E '\.(p12|jks|keystore|apk)$'; then echo "key or APK file is tracked"; exit 1; fi

echo "== Manifest privacy rules"
M=native/app/src/main/AndroidManifest.xml
grep -q 'android:allowBackup="false"' "$M" || { echo "allowBackup must be false"; exit 1; }

echo "== Build and tests"
cd native
chmod +x gradlew
./gradlew --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest

echo "== APK asks only for approved permissions (libraries can add their own)"
BT=$(ls -d "${ANDROID_HOME:-/home/user/android-sdk}"/build-tools/*/ | sort -V | tail -1)
"${BT}aapt2" dump permissions app/build/outputs/apk/debug/app-debug.apk | python3 -c '
import re, sys
sys.path.insert(0, "../scripts")
from guard import PERMISSIONS
got = {p for p in re.findall(r"uses-permission[^\x27]*\x27([^\x27]+)\x27", sys.stdin.read()) if not p.endswith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")}
want = {"android.permission." + p for p in PERMISSIONS}
print("\n".join(sorted(got)))
if got != want: sys.exit(f"permissions differ from the approved list: {sorted(got ^ want)}")
'
echo "ALL CHECKS PASSED"
