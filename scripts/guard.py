#!/usr/bin/env python3
"""الفحص الآلي السريع: يكشف الأخطاء المعروفة في ملفات المستودع دون بناء.
يعمل مع كل رفع (.github/workflows/guard.yml) وفي أول scripts/check.sh.
إن وجد خطأ فأصلحه أو اعرضه على عماد، ولا تستثنه لينجح الفحص. تجربته: scripts/guard_test.py"""
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
import xml.parsers.expat

# ---- إعدادات سجل العائلة ----
APP_ID = "io.github.emadqi.familytracker"
# كل صلاحية جديدة تحتاج موافقة عماد أولًا، ثم تُضاف هنا
# INTERNET: لإرسال التعليق فقط (عماد، 23 ديسمبر 2026)، والاتصال مسموح في ملف NETWORK_FILE وحده
PERMISSIONS = {"INTERNET", "POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED", "USE_EXACT_ALARM", "SCHEDULE_EXACT_ALARM"}
MANIFEST = "native/app/src/main/AndroidManifest.xml"
GRADLE = "native/app/build.gradle.kts"
MAIN = "native/app/src/main/"
# هنا الرموز بيانات محفوظة في ملفات المستخدمين (خيارات الأقسام)، والواجهة تخفيها أو تبدلها بصور. لا تُضف ملفات الشاشات
# وFeedback.kt فيه خيارات نموذج التعليقات كما هي مكتوبة في النموذج، ولا تظهر في الشاشة
EMOJI_DATA = ("data/Codec.kt", "data/Demo.kt", "data/Feedback.kt", "ui/HobbyIcons.kt")
NETWORK_FILE = MAIN + "java/io/github/emadqi/familytracker/data/Feedback.kt"
# قيم وهمية معلنة وليست أسرارًا: كلمة اختبار في مهارة gradle-run الجاهزة. القيمة وحدها مستثناة، لا ملفها
KNOWN_VALUES = {"secret-canary-274"}
# قرار عماد (23 ديسمبر 2026): هذه الملفات الـ21 من خط ثمانية تبقى في المستودع العام. أي ملف خط غيرها يحتاج قرارًا جديدًا
APPROVED_FONTS = {f"native/fonts/thmanyah/thmanyah{k}-{w}.otf" for k in ("sans", "serifdisplay", "seriftext") for w in ("Light", "Regular", "Medium", "Bold", "Black")} | {
    f"{MAIN}res/font/thmanyah_{n}.otf" for n in ("sans_regular", "sans_medium", "sans_bold", "sans_black", "display_bold", "display_black")}

A = "{http://schemas.android.com/apk/res/android}"
TOOLS = "{http://schemas.android.com/tools}"
SECRETS = {
    "مفتاح خاص": re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----"),
    "مفتاح خدمة": re.compile(r"AIza[0-9A-Za-z_-]{35}|AKIA[0-9A-Z]{16}|gh[pousr]_[0-9A-Za-z]{36}|github_pat_[0-9A-Za-z_]{40,}|sk-[A-Za-z0-9_-]{24,}|xox[abprs]-[0-9A-Za-z-]{20,}"),
}
ASSIGNED = re.compile(r"""(?i)[\w.-]*(?:password|passwd|secret|api_?key|access_?token|auth_?token)["']?\s*[:=]\s*["']([^"'$\s{}]{6,})["']""")
TRACKERS = re.compile(r"(?i)firebase|crashlytics|google-services|play-services-(?:ads|analytics|measurement)|sentry|appsflyer|mixpanel|amplitude|bugsnag|facebook-(?:core|android-sdk)")
NETWORK = re.compile(r"\bjava\.net\.|\bjavax\.net\.|\bandroid\.net\.(?!Uri\b)|URLConnection|\bSocket\(|\bDownloadManager\b|\bokhttp|\bretrofit|\bio\.ktor\b|\bvolley\b")
WEB = re.compile(r"\bandroid\.webkit\b|\bWebView\b")
# ✓ علامة نصية متفق عليها («تم الحفظ ✓») وليست رمزًا تعبيريًا
EMOJI = re.compile("[\U0001F300-\U0001FAFF\u2600-\u26FF\u2705\u274C\u2764\u2B50]")
PINNED = re.compile(r"^\s*(?:- )?uses:\s*(?!\./)\S+?@(?![0-9a-f]{40}\b)")


def main():
    os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
    out = subprocess.run(["git", "ls-files", "-co", "--exclude-standard", "-z"], capture_output=True, check=True).stdout
    files = [f for f in out.decode().split("\0") if f and os.path.isfile(f)]
    if not files:
        sys.exit("FAILED: لا توجد ملفات للفحص")
    bad = []

    def err(f, why, line=None):
        bad.append(f"{f}{f':{line}' if line else ''}: {why}")

    def read(f):
        with open(f, encoding="utf-8", errors="replace") as h:
            return h.read()

    main_ok = False
    for f in files:
        low = f.lower()
        name = os.path.basename(low)
        if low.endswith((".p12", ".pfx", ".jks", ".keystore", ".pem")) or name in (".env", "password.txt", "google-services.json"):
            err(f, "ملف مفتاح أو أسرار داخل المستودع")
        if low.endswith((".apk", ".aab")):
            err(f, "ملف تطبيق مبني داخل المستودع")
        if f.startswith("native/") and low.endswith((".html", ".js")):
            err(f, "ملف ويب داخل التطبيق الأصلي")
        with open(f, "rb") as h:
            if b"\0" in h.read(8192):
                continue  # صورة أو خط أو ملف مضغوط
        text = read(f)
        app_file = f.startswith(MAIN) and low.endswith((".kt", ".xml"))
        for n, line in enumerate(text.splitlines(), 1):
            for what, rx in SECRETS.items():  # القيمة نفسها لا تُطبع، حتى لا تظهر في السجل العام
                if rx.search(line):
                    err(f, f"{what} مكتوب في الملف", n)
            if any(v not in KNOWN_VALUES for v in ASSIGNED.findall(line)):
                err(f, "كلمة سر أو مفتاح مكتوب في الملف", n)
            if f.startswith("native/") and low.endswith((".kt", ".kts", ".toml", ".gradle")) and TRACKERS.search(line):
                err(f, "مكتبة تتبع أو إعلانات أو تقارير أعطال", n)
            if f != NETWORK_FILE and (app_file or f == GRADLE) and NETWORK.search(line):
                err(f, "اتصال بالإنترنت خارج إرسال التعليق", n)
            if app_file and WEB.search(line):
                err(f, "صفحة ويب داخل التطبيق الأصلي", n)
            if app_file and not f.endswith(EMOJI_DATA) and EMOJI.search(line):
                err(f, "رمز تعبيري بدل الأيقونة", n)
            if app_file and re.search(r"\.fallbackToDestructiveMigration", line):
                err(f, "ترقية تمسح بيانات المستخدم", n)
            if f.startswith(".github/workflows/") and PINNED.search(line):
                err(f, "أداة غير مثبتة على رقم محدد، ومفتاح التوقيع يمر من هنا", n)
        if not low.endswith(".xml"):
            continue
        try:
            xml.parsers.expat.ParserCreate().Parse(text.encode(), True)
        except xml.parsers.expat.ExpatError as e:
            err(f, f"ملف غير سليم، وقد يكون السبب شرطتين متتاليتين داخل تعليق ({e})")
            main_ok = main_ok or f == MANIFEST  # سُجّل السبب، فلا يُسجَّل مرتين
            continue
        if name == "androidmanifest.xml":
            root = ET.fromstring(text)
            for e in root.iter():
                if e.tag.startswith("uses-permission") and e.get(TOOLS + "node") != "remove":
                    p = e.get(A + "name") or ""
                    if p.removeprefix("android.permission.") not in PERMISSIONS:
                        err(f, f"صلاحية لم يوافق عليها عماد: {p}")
            app = root.find("application")
            if f == MANIFEST and app is not None:
                main_ok = True
                if app.get(A + "allowBackup") != "false" or app.get(A + "dataExtractionRules") is None:
                    err(f, "النسخ السحابي غير موقوف")
                if app.get(A + "supportsRtl") != "true":
                    err(f, "دعم الكتابة من اليمين غير مفعّل")

    if not main_ok:
        err(MANIFEST, "تعذّرت قراءة ملف التطبيق الرئيسي")
    if not os.path.isfile(GRADLE) or not re.search(rf'^\s*applicationId = "{re.escape(APP_ID)}"', read(GRADLE), re.M):
        err(GRADLE, "تغيّر معرّف التطبيق، فلن يُثبَّت التحديث فوق القديم")
    # قرار عماد (25 ديسمبر 2026): ملاحظات العمل وملفات المبادئ تبقى خارج المستودع العام
    private = subprocess.run(["git", "ls-files", "CLAUDE.md", "docs"], capture_output=True, text=True, encoding="utf-8").stdout.split()
    for f in private:
        err(f, "ملاحظات خاصة لا تُرفع إلى المستودع العام")

    # خلل الإغلاق: خروج من منتصف دالة شاشة
    r = subprocess.run([sys.executable, "scripts/check-composables.py"], capture_output=True, text=True, encoding="utf-8")
    if r.returncode:
        for line in r.stdout.splitlines() or [f"scripts/check-composables.py: تعذّر الفحص {r.stderr[-200:]}"]:
            bad.append(f"{line} ← خروج من منتصف دالة شاشة (خلل الإغلاق)")

    # خط ثمانية في مستودع عام. حالة المستودع تأتي من GitHub عند الرفع
    fonts = [f for f in files if f not in APPROVED_FONTS and "thmanyah" in f.lower() and f.lower().endswith((".otf", ".ttf", ".woff", ".woff2"))]
    private = os.environ.get("REPO_PRIVATE", "")
    if fonts and private == "false":
        err(fonts[0], f"خط ثمانية في مستودع عام دون قرار من عماد ({len(fonts)} ملفًا)")
    if fonts and private not in ("true", "false"):
        if os.environ.get("GUARD_NEEDS_REPO_STATE"):
            err(fonts[0], "لم تُعرف حالة المستودع: خاص أم عام")
        else:
            print("ملاحظة: وجود الخط في مستودع عام يُفحص عند الرفع فقط")

    if bad:
        print("\n".join(bad))
        sys.exit(f"FAILED: {len(bad)} خطأ")
    print(f"GUARD PASSED: {len(files)} ملفًا")


if __name__ == "__main__":
    main()
