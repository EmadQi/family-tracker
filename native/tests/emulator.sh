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

step "الخصوصية: بدون نسخ احتياطي لـ Google (الصلاحيات تُفحص في scripts/check.sh)"
adb shell dumpsys package $PKG > "$OUT/package.txt"
grep -E "^\s+(pkgFlags|flags)=" "$OUT/package.txt" | grep -q "ALLOW_BACKUP" && fail "النسخ الاحتياطي مفتوح"
echo "✓ ما فيه ALLOW_BACKUP"

instrument() { # يشغّل اختبارات ويتأكد إنها نجحت
  local name=$1 log="$OUT/instrument-$1.txt"; shift
  adb logcat -c || true
  # حد زمني: اختبار عالق يفشل بعد 15 دقيقة بدل أن يبقى التشغيل ساعات، واسمه آخر اسم في السجل
  timeout 900 adb shell am instrument -w -r "$@" $RUNNER | tee "$log" | grep --line-buffered -E "INSTRUMENTATION_STATUS: (test|stack)=|^OK|FAILURES|Tests run" || true
  if ! grep -q "^OK (" "$log"; then
    # كل خطأ كامل (أول سطور من مكانه) عشان نعرف السبب من سجل Actions
    awk '/INSTRUMENTATION_STATUS: stack=/{p=1;n=0} p{print substr($0,1,300); if(++n>25)p=0} /INSTRUMENTATION_STATUS_CODE/{p=0}' "$log" | grep -vE "^\s+at (androidx\.test|org\.junit)" | head -150
    # طيحة التطبيق نفسه: سببها كامل من سجل أندرويد (أسطر النظام كلها، لأن الطيحة ممكن تكون داخل أندرويد)
    adb logcat -d -b crash > "$OUT/crash-$name.txt" 2>/dev/null || true
    adb logcat -d | grep -A40 -E "FATAL EXCEPTION|AndroidRuntime" | head -80 || true
    fail "فشلت الاختبارات، التفاصيل في $log"
  fi
}

step "إغلاق الشاشة 120 مرة بمحرّك الجوال الحقيقي (RealCloseTest)"
instrument close -e class $PKG.RealCloseTest

step "اختبارات الحفظ والاستيراد وشاشة اليوم والمرحلة 2 والتذكير والملخص (StoreTest و ImportScreenTest و EntryScreenTest و Phase2Test و ReminderTest و SummaryScreenTest و LookTest)"
instrument all -e notClass $PKG.KillTest,$PKG.ReminderUpdate,$PKG.SelfCheckTest,$PKG.RealCloseTest

step "الفحص الذاتي: استخدام التطبيق كمستخدم جديد، ومدخلات خاطئة، وصور الشاشات"
adb shell "run-as $PKG rm -rf files/selfcheck"
# نافذة «لا يستجيب» لتطبيقات المحاكي نفسه (مثل الشاشة الرئيسية) تغطي الصور. انهيار تطبيقنا يُفشل الاختبار بدونها.
adb shell settings put global hide_error_dialogs 1
adb shell am force-stop com.google.android.apps.nexuslauncher || true
instrument selfcheck -e class $PKG.SelfCheckTest
adb shell settings put global hide_error_dialogs 0
adb exec-out run-as $PKG tar -cf - -C files selfcheck | tar -xf - -C "$OUT"
shots=$(find "$OUT/selfcheck" -name '*.png' -size +10k | wc -l)
[ "$shots" = 40 ] || fail "صور الفحص الذاتي ناقصة: $shots من 40"
echo "✓ $shots صورة في test-output/selfcheck"

step "قتل التطبيق: نحفظ (استيراد وتعديلات صغيرة)، نوقفه إجباريًا، ونفتح من جديد"
instrument kill-before -e class $PKG.KillTest#before
adb shell am start -n $PKG/.MainActivity >/dev/null
sleep 4
adb shell am force-stop $PKG
instrument kill-after -e class $PKG.KillTest#after

step "تحديث فوق النسخة نفسها: البيانات تبقى"
adb install -r "$DIR/family-tracker-debug.apk"
instrument update-after -e class $PKG.KillTest#after

step "التذكير يرجع بعد التحديث (بدون force-stop قبل التثبيت)"
instrument reminder-before -e class $PKG.ReminderUpdate#before
adb install -r "$DIR/family-tracker-debug.apk"
ok=0
for i in $(seq 1 20); do
  if adb shell dumpsys alarm | grep -q "$PKG"; then ok=1; break; fi
  sleep 1
done
[ $ok = 1 ] || fail "منبّه التذكير ما رجع بعد التحديث"
echo "✓ المنبّه رجع بعد التحديث"

step "صور الشكلين (قوائم مجمّعة ورملي) نهاري وليلي (في test-output)"
for look in grouped sand; do
for mode in no yes; do
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs; echo \"<map><string name=\\\"look\\\">$look</string></map>\" > shared_prefs/settings.xml'"
  adb shell cmd uimode night $mode
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity >/dev/null
  sleep 5
  name=$look-$([ $mode = no ] && echo light || echo dark)
  adb exec-out screencap -p > "$OUT/$name.png"
  echo "✓ $name.png"
  # باقي التبويبات (الشريط تحت فيه 4 من اليمين: اليوم، الملخص، المشاركة، الإعدادات)
  read -r W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -1)
  adb shell input tap $((W * 5 / 8)) $((H - H / 16)); sleep 3
  adb exec-out screencap -p > "$OUT/$name-summary.png"
  adb shell input tap $((W * 3 / 8)) $((H - H / 16)); sleep 2
  adb exec-out screencap -p > "$OUT/$name-share.png"
  adb shell input tap $((W / 8)) $((H - H / 16)); sleep 2
  adb exec-out screencap -p > "$OUT/$name-settings.png"
done
done
adb shell cmd uimode night no

if [ -f "$DIR/family-tracker-minified.apk" ]; then
  step "النسخة المصغّرة (R8): تثبيت وفتح، وما فيه طيحة (Room يحمّل كلاساته بالاسم)"
  adb uninstall $PKG >/dev/null 2>&1 || true
  adb install -r -g "$DIR/family-tracker-minified.apk"
  adb logcat -c || true
  adb shell am start -n $PKG/.MainActivity >/dev/null
  sleep 10
  adb exec-out screencap -p > "$OUT/minified.png" || true
  adb logcat -d > "$OUT/minified-logcat.txt" 2>/dev/null || true
  if grep -E "FATAL EXCEPTION|ClassNotFoundException|NoSuchMethodError" "$OUT/minified-logcat.txt" | grep -q .; then
    grep -B2 -A25 -E "FATAL EXCEPTION|ClassNotFoundException|NoSuchMethodError" "$OUT/minified-logcat.txt" | head -80
    fail "النسخة المصغّرة طاحت: أضف قاعدة -keep في native/app/proguard-rules.pro"
  fi
  adb shell pidof $PKG >/dev/null || fail "النسخة المصغّرة ما اشتغلت (التطبيق مو شغال)"
  echo "✓ النسخة المصغّرة تفتح وتشتغل"
fi

echo; echo "✅ كل اختبارات المحاكي نجحت"
