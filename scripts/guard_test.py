#!/usr/bin/env python3
"""يضع خطأً مقصودًا واحدًا في كل مرة داخل نسخة مؤقتة، ويتأكد أن guard.py يكشفه هو وحده ولسببه. لا يمس المستودع."""
import os
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
MAIN = "native/app/src/main/"
M, G, K = MAIN + "AndroidManifest.xml", "native/app/build.gradle.kts", MAIN + "java/io/github/emadqi/familytracker/ui/Planted.kt"
PERM = '<uses-permission android:name="android.permission.CAMERA" />'


def swap(f, a, b):
    def go(d):
        p = os.path.join(d, f)
        with open(p, encoding="utf-8") as h:
            t = h.read()
        assert a in t, (f, a)
        with open(p, "w", encoding="utf-8") as h:
            h.write(t.replace(a, b, 1))
    return go


def add(f, text):
    def go(d):
        p = os.path.join(d, f)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w", encoding="utf-8") as h:
            h.write(text)
    return go


def forced(f):  # .gitignore يتجاهل ملفات المفاتيح، والخطر أن تُضاف قسرًا
    def go(d):
        add(f, "x")(d)
        subprocess.run(["git", "-C", d, "add", "-f", f], check=True)
    return go


def nothing(d):
    pass


# القيم المزيفة مقطّعة حتى لا يراها الفحص أسرارًا في هذا الملف
CASES = [
    ("سليم", nothing, {}, None),
    ("سليم في مستودع خاص", nothing, {"REPO_PRIVATE": "true"}, None),
    ("صلاحية جديدة", swap(M, "<application", PERM + "\n<application"), {}, "صلاحية لم يوافق عليها"),
    ("صلاحية في نسخة الاختبار", add("native/app/src/debug/AndroidManifest.xml", f'<manifest xmlns:android="http://schemas.android.com/apk/res/android">{PERM}</manifest>'), {}, "صلاحية لم يوافق عليها"),
    ("كلمة سر", add(K, 'val pass' + 'word = "Planted' + '12345"\n'), {}, "كلمة سر أو مفتاح"),
    ("مفتاح خدمة", add("docs/notes.md", "gh" + "p_" + "a1B2" * 9), {}, "مفتاح خدمة"),
    ("مفتاح خاص", add("docs/notes.md", "-----BEGIN " + "PRIVATE KEY-----"), {}, "مفتاح خاص"),
    ("ملف مفتاح", forced("native/key.p12"), {}, "ملف مفتاح"),
    ("ملف تطبيق مبني", forced("native/app.apk"), {}, "تطبيق مبني"),
    ("الخط الموافق عليه في مستودع عام", nothing, {"REPO_PRIVATE": "false"}, None),
    ("ملف خط ثمانية جديد", forced("native/fonts/thmanyah/thmanyahsans-New.otf"), {"REPO_PRIVATE": "false"}, "خط ثمانية"),
    ("حالة مستودع مجهولة", forced("native/fonts/thmanyah/thmanyahsans-New.otf"), {"GUARD_NEEDS_REPO_STATE": "1"}, "لم تُعرف حالة المستودع"),
    ("مكتبة تتبع", swap(G, "dependencies {", 'dependencies {\n    implementation("com.google.fire' + 'base:x:1")'), {}, "مكتبة تتبع"),
    ("اتصال خارج إرسال التعليق", add(K, "val a = java.net.URL(b).openConnection()\n"), {}, "اتصال بالإنترنت"),
    ("مكتبة اتصال", swap(G, "dependencies {", 'dependencies {\n    implementation("com.squareup.okhttp3:okhttp:5.0.0")'), {}, "اتصال بالإنترنت"),
    ("صفحة ويب", add(K, "import android.web" + "kit.WebView\n"), {}, "صفحة ويب"),
    ("ملف ويب", add(MAIN + "assets/index.html", "<p>x</p>"), {}, "ملف ويب"),
    ("رمز تعبيري", add(K, 'val a = "' + chr(0x1F381) + '"\n'), {}, "رمز تعبيري"),
    ("ملف غير سليم", swap(M, "<application", "<!-- a -- b -->\n<application"), {}, "غير سليم"),
    ("نسخ سحابي", swap(M, 'allowBackup="false"', 'allowBackup="true"'), {}, "النسخ السحابي"),
    ("نقل تلقائي لجوال جديد", swap(M, 'android:dataExtractionRules="@xml/data_extraction_rules"', ""), {}, "النسخ السحابي"),
    ("كتابة من اليمين", swap(M, 'supportsRtl="true"', 'supportsRtl="false"'), {}, "من اليمين"),
    ("معرّف التطبيق", swap(G, 'applicationId = "io.', 'applicationId = "com.'), {}, "معرّف التطبيق"),
    ("ملاحظات العمل", forced("CLAUDE.md"), {}, "ملاحظات خاصة"),
    ("ملفات المبادئ", forced("docs/PRODUCT.md"), {}, "ملاحظات خاصة"),
    ("خلل الإغلاق", add(K, "@Composable\nfun Planted(x: Boolean) {\n    if (x) return\n    Other()\n}\n"), {}, "خلل الإغلاق"),
    ("ترقية تمسح البيانات", add(K, "val a = b.fallbackTo" + "DestructiveMigration(true)\n"), {}, "تمسح بيانات"),
    ("أداة غير مثبتة", add(".github/workflows/planted.yml", "    - uses: actions/checkout@v7\n"), {}, "غير مثبتة"),
]


def copy_repo(d):
    names = subprocess.run(["git", "-C", ROOT, "ls-files", "-co", "--exclude-standard", "-z"], capture_output=True, check=True).stdout.decode().split("\0")
    for f in names:
        src = os.path.join(ROOT, f)
        if f and os.path.isfile(src):
            os.makedirs(os.path.dirname(os.path.join(d, f)), exist_ok=True)
            shutil.copy(src, os.path.join(d, f))
    subprocess.run(["git", "init", "-q", d], check=True)


failed = 0
for name, plant, env, want in CASES:
    with tempfile.TemporaryDirectory() as d:
        copy_repo(d)
        plant(d)
        e = {k: v for k, v in os.environ.items() if k not in ("REPO_PRIVATE", "GUARD_NEEDS_REPO_STATE")}
        e.update(env, PYTHONIOENCODING="utf-8")
        r = subprocess.run([sys.executable, os.path.join(d, "scripts/guard.py")], capture_output=True, text=True, encoding="utf-8", env=e)
        out = r.stdout + r.stderr
        ok = r.returncode == 0 if want is None else r.returncode == 1 and want in out and "FAILED: 1 " in out
        print("OK   " if ok else "WRONG", name)
        if not ok:
            failed += 1
            print(out)
if failed:
    sys.exit(f"FAILED: {failed} حالة لم تعمل كما يجب")
print(f"GUARD TEST PASSED: {sum(c[3] is not None for c in CASES)} خطأً مقصودًا كُشفت كلها")
