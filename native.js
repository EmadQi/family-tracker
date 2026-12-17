// جسر تطبيق أندرويد (Capacitor). لو isNative = false كل دواله ما تسوي شي.
// الإضافات تنادى من window.Capacitor.Plugins مباشرة، عشان ما نحتاج خطوة بناء.
// app.js ما ينفتح إلا بعد nativeReady (شوف index.html)، عشان نرجّع آخر حفظ قبل ما تنقرى البيانات.
(function () {
  'use strict';
  const cap = window.Capacitor;
  const isNative = !!(cap && cap.isNativePlatform && cap.isNativePlatform());
  const P = isNative ? cap.Plugins : {};

  /* ---------- النسخة الفورية من الحفظ ----------
     localStorage في WebView يكتب على القرص بعد ثواني، فلو انقفل التطبيق فجأة يضيع آخر تعديل.
     فكل حفظ ينكتب فورًا في ملف داخل التطبيق (FamilyPlugin.mirrorSave)، ووقت الفتح لو الملف أحدث نرجّعه. */
  const SAVED_AT = 'family-tracker-saved-at';
  const MIRRORS = { 'family-tracker-v1': 'mine', 'family-tracker-demo': 'demo' };
  const savedAt = () => { try { return JSON.parse(localStorage.getItem(SAVED_AT)) || {}; } catch (e) { return {}; } };
  let lastT = 0;

  /** بعد كل كتابة ناجحة للبيانات. json = null يعني انمسحت */
  function afterWrite(key, json) {
    const name = MIRRORS[key];
    if (!isNative || !name) return;
    const t = lastT = Math.max(Date.now(), lastT + 1);
    const s = savedAt(); s[key] = t;
    try { localStorage.setItem(SAVED_AT, JSON.stringify(s)); } catch (e) { /* ما فيه مساحة: الملف يكفي */ }
    P.Family.mirrorSave({ name, json: json == null ? '' : json, t }).catch((e) => console.warn('تعذّرت النسخة الفورية', e));
  }

  async function restore() {
    const s = savedAt();
    let changed = false;
    for (const key of Object.keys(MIRRORS)) {
      let m = null;
      try { m = await P.Family.mirrorLoad({ name: MIRRORS[key] }); } catch (e) { continue; }
      if (!m || typeof m.t !== 'number' || typeof m.json !== 'string' || m.t <= (s[key] || 0)) continue;
      try {
        if (m.json === '') localStorage.removeItem(key);
        else { JSON.parse(m.json); localStorage.setItem(key, m.json); }
        s[key] = m.t; changed = true;
        console.info('رجّعنا آخر حفظ من النسخة الفورية', key);
      } catch (e) { /* ملف تالف أو ما فيه مساحة: نخلي المحفوظ مثل ما هو */ }
    }
    if (changed) { try { localStorage.setItem(SAVED_AT, JSON.stringify(s)); } catch (e) { /* تجاهل */ } }
  }

  /* ---------- الملفات ----------
     <a download> و navigator.share ما يشتغلون داخل WebView، فالحفظ والمشاركة يمرون من هنا. */
  /** يحفظ في مجلد «التنزيلات». يرمي خطأ لو ما انحفظ (أو الجهاز أقدم من أندرويد 10) */
  async function saveToDownloads(name, text, mime) {
    await P.Family.saveToDownloads({ name, mime: mime || 'application/json', text });
  }
  /** يرجع 'shared' أو 'cancelled'، ويرمي خطأ لو ما قدر يفتح المشاركة */
  async function shareFile(name, text, title) {
    const { uri } = await P.Filesystem.writeFile({ path: name, directory: 'CACHE', data: text, encoding: 'utf8' });
    try {
      await P.Share.share({ title, dialogTitle: title, files: [uri] });
      return 'shared';
    } catch (e) {
      if (/cancel/i.test((e && e.message) || '')) return 'cancelled';
      throw e;
    }
  }

  /** زر (أو سحبة) الرجوع: onBack يرجع true لو تصرّف، وإلا يطلع من التطبيق وهو شغّال بالخلفية */
  function onBack(fn) {
    if (isNative) P.App.addListener('backButton', () => { if (!fn()) P.App.minimizeApp(); });
  }

  /** لون أيقونات شريط الحالة وشريط التنقل ولون النافذة ورا الصفحة، حسب الوضع (نهاري/ليلي) */
  let lastBars = '';
  function setBars(dark, color) {
    if (!isNative) return;
    const k = dark + color;
    if (k === lastBars) return;
    lastBars = k;
    const style = dark ? 'DARK' : 'LIGHT'; // DARK = خلفية غامقة وأيقونات فاتحة
    P.SystemBars.setStyle({ bar: 'StatusBar', style }).catch(() => {});
    P.SystemBars.setStyle({ bar: 'NavigationBar', style }).catch(() => {});
    // بعد setStyle، لأنه يرجّع لون الثيم
    if (color) P.Family.setWindowColor({ color }).catch(() => {});
  }

  /* ---------- خط ثمانية (أندرويد بس) ----------
     رخصته شخصية وما تسمح نرفع ملفاته في مكان عام، والمستودع عام. فملفاته ما تنحفظ في المستودع (.gitignore):
     android.yml ينزلها وقت بناء APK ويتأكد من sha256. لو الملف ناقص يرجع لـ Tajawal لحاله. */
  if (isNative) {
    const face = (w, n) => `@font-face{font-family:'Thmanyah Sans';font-style:normal;font-weight:${w};font-display:swap;src:url(fonts/thmanyah-sans-${n}.woff2) format('woff2')}`;
    const st = document.createElement('style');
    st.textContent = face(400, 'Regular') + face(700, 'Bold');
    document.head.appendChild(st);
    document.documentElement.style.setProperty('--font', "'Thmanyah Sans', 'Tajawal', system-ui, sans-serif");
  }

  /* ---------- تذكير تعبئة اليوم ----------
     الإعداد محفوظ في أندرويد (Reminders.kt)، مو في localStorage، عشان ما يضيع لو انقفل التطبيق بسرعة.
     reminders = { on, times: ['21:00'], days: [0..6] (0 = الأحد)، enabled: التنبيهات مسموحة، next: وقت التذكير الجاي } */
  async function setReminders(o) {
    if (!isNative) return null;
    Native.reminders = await P.Family.setReminders(o);
    return Native.reminders;
  }
  async function refreshReminders() {
    if (!isNative) return null;
    try { Native.reminders = await P.Family.getReminders(); } catch (e) { console.warn('reminders', e); }
    return Native.reminders;
  }
  /** يطلب إذن التنبيهات، أو يفتح إعداداتها لو المستخدم رفض قبل. يرجّع true لو مسموحة */
  async function enableNotifications() {
    if (!isNative) return false;
    try { return !!(await P.Family.enableNotifications()).enabled; } catch (e) { return false; }
  }
  /** الضغط على تنبيه التذكير */
  function onOpenToday(fn) { if (isNative) P.Family.addListener('openToday', fn); }
  /** رجوع التطبيق قدّام (مثلًا بعد ما غيّر المستخدم إذن التنبيهات من إعدادات الجوال) */
  function onResume(fn) { if (isNative) P.App.addListener('resume', fn); }

  const Native = { isNative, afterWrite, saveToDownloads, shareFile, onBack, setBars, build: '',
    reminders: null, setReminders, refreshReminders, enableNotifications, onOpenToday, onResume };
  window.Native = Native;

  const timeout = (ms) => new Promise((ok) => setTimeout(ok, ms));
  // لو تعلّقت الإضافة لأي سبب ما نخلي التطبيق يعلّق: بعد 3 ثواني نكمل بالمحفوظ
  window.nativeReady = isNative
    ? Promise.race([
      Promise.all([restore(), P.App.getInfo().then((i) => { Native.build = i.version; }), refreshReminders()]),
      timeout(3000),
    ]).catch((e) => console.warn('native', e))
    : Promise.resolve();
})();
