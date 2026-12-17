#!/bin/bash
# يسوّي مفتاح توقيع تطبيق أندرويد «سجل العائلة» مرة وحدة بس، على جهاز عماد (ماك).
# التشغيل من Terminal:  bash scripts/make-signing-key.sh
#   أو بدون المستودع:   curl -fsSLo make-signing-key.sh https://raw.githubusercontent.com/EmadQi/family-tracker/<الفرع>/scripts/make-signing-key.sh && bash make-signing-key.sh
#
# - المفتاح وكلمة سره يتحفظون في ~/Documents/family-tracker-key (خارج المستودع). خلّ عندك نسخة ثانية منهم.
# - لو ضاع المفتاح أو تغيّر: التحديث الجاي ما يتثبت فوق القديم، وتضيع بيانات اللي ثبّتوا التطبيق.
# - ما ينرفع المفتاح ولا كلمة السر لأي مكان، إلا لأسرار المستودع في GitHub (مشفّرة، وما يشوفها أحد).
set -euo pipefail

REPO="EmadQi/family-tracker"
DIR="$HOME/Documents/family-tracker-key"
KEY="$DIR/family-tracker.p12"

if [ -e "$KEY" ]; then
  echo "⚠️ فيه مفتاح من قبل في $KEY"
  echo "ما سوّينا مفتاح جديد عشان ما يضيع القديم. لو تبغى ترفعه لـ GitHub مرة ثانية شغّل:  bash $0 --upload"
  [ "${1:-}" = "--upload" ] || exit 1
else
  mkdir -p "$DIR" && chmod 700 "$DIR"
  cd "$DIR"
  umask 077
  openssl rand -base64 24 | tr -d '/+=' | head -c 28 > password.txt
  PASS=$(cat password.txt)
  # شهادة صالحة 30 سنة تقريبًا، والاسم المستعار family-tracker (نفسه في android/app/build.gradle)
  openssl req -x509 -newkey rsa:4096 -sha256 -days 11000 -nodes -subj "/CN=Family Tracker/O=EmadQi" \
    -keyout key.pem -out cert.pem 2>/dev/null
  openssl pkcs12 -export -name family-tracker -inkey key.pem -in cert.pem -out "$KEY" -passout "pass:$PASS"
  rm -f key.pem cert.pem
  openssl pkcs12 -in "$KEY" -noout -passin "pass:$PASS" 2>/dev/null && echo "✅ انسوّى المفتاح: $KEY"
  echo "   وكلمة سره في: $DIR/password.txt (لا ترسلها لأحد)"
fi

PASS=$(cat "$DIR/password.txt")
if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  base64 < "$KEY" | tr -d '\n' | gh secret set ANDROID_KEYSTORE_BASE64 --repo "$REPO"
  printf '%s' "$PASS" | gh secret set ANDROID_KEYSTORE_PASSWORD --repo "$REPO"
  echo "✅ انحط المفتاح في أسرار المستودع $REPO"
else
  echo
  echo "ما لقينا أداة gh على جهازك، فحطهم بيدك (مرة وحدة):"
  echo "1) افتح: https://github.com/$REPO/settings/secrets/actions/new"
  base64 < "$KEY" | tr -d '\n' | pbcopy
  echo "2) الاسم: ANDROID_KEYSTORE_BASE64  والقيمة: الصق (Cmd+V). نسخناها لك الحين. اضغط Add secret"
  read -r -p "   اضغط Enter بعد ما تحفظه عشان ننسخ كلمة السر..." _
  printf '%s' "$PASS" | pbcopy
  echo "3) سرّ جديد ثاني: الاسم ANDROID_KEYSTORE_PASSWORD  والقيمة: الصق (Cmd+V). اضغط Add secret"
  read -r -p "   اضغط Enter بعد ما تحفظه..." _
  printf '' | pbcopy
fi
echo
echo "خلاص. قل لـ Claude «حطيت المفتاح» عشان يبني النسخة الموقّعة."
