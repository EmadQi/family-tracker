#!/usr/bin/env bash
# اختبار التطبيق الأصلي على محاكي أندرويد حقيقي (GitHub Actions، أندرويد 15 و17).
# الاستخدام: bash native/tests/emulator.sh <مجلد فيه family-tracker-debug.apk و family-tracker-tests.apk>
set -euo pipefail
DIR=${1:-apk}
PKG=io.github.emadqi.familytracker
RUNNER=$PKG.test/androidx.test.runner.AndroidJUnitRunner
OUT=test-output
mkdir -p "$OUT"
fail() { echo "❌ $*"; exit 1; }
step() { echo; echo "▶ $*"; }

adb wait-for-device
adb shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 1; done'
adb shell input keyevent 82 || true

step "تثبيت التطبيق والاختبارات"
adb install -r -g "$DIR/family-tracker-debug.apk"
adb install -r -g "$DIR/family-tracker-tests.apk"

step "الخصوصية: بدون إنترنت، وبدون نسخ احتياطي لـ Google"
adb shell dumpsys package $PKG > "$OUT/package.txt"
grep -q "android.permission.INTERNET" "$OUT/package.txt" && fail "التطبيق يطلب صلاحية الإنترنت"
grep -E "^\s+(pkgFlags|flags)=" "$OUT/package.txt" | grep -q "ALLOW_BACKUP" && fail "النسخ الاحتياطي مفتوح"
echo "✓ ما فيه INTERNET ولا ALLOW_BACKUP"

instrument() { # يشغّل اختبارات ويتأكد إنها نجحت
  local log="$OUT/instrument-$1.txt"; shift
  adb shell am instrument -w -r "$@" $RUNNER | tee "$log" | grep -E "INSTRUMENTATION_STATUS: (test|stack)=|^OK|FAILURES|Tests run" || true
  grep -q "^OK (" "$log" || fail "فشلت الاختبارات، التفاصيل في $log"
}

step "اختبارات الحفظ والاستيراد (StoreTest و ImportScreenTest)"
instrument all -e notClass $PKG.KillTest

step "قتل التطبيق: نحفظ، نوقفه إجباريًا، ونفتح من جديد"
instrument kill-before -e class $PKG.KillTest#before
adb shell am start -n $PKG/.MainActivity >/dev/null
sleep 4
adb shell am force-stop $PKG
instrument kill-after -e class $PKG.KillTest#after

step "تحديث فوق النسخة نفسها: البيانات تبقى"
adb install -r "$DIR/family-tracker-debug.apk"
instrument update-after -e class $PKG.KillTest#after

step "صور النهاري والليلي (في test-output)"
for mode in no yes; do
  adb shell cmd uimode night $mode
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity >/dev/null
  sleep 5
  name=$([ $mode = no ] && echo light || echo dark)
  adb exec-out screencap -p > "$OUT/$name.png"
  echo "✓ $name.png"
done
adb shell cmd uimode night no

echo; echo "✅ كل اختبارات المحاكي نجحت"
