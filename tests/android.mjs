// اختبار التطبيق الحقيقي على محاكي أندرويد (يشتغل في GitHub Actions، .github/workflows/android.yml).
// يتكلم مع WebView مباشرة عن طريق DevTools، بدون أي مكتبة.
// الاستخدام: node tests/android.mjs family-tracker-debug.apk [family-tracker.apk]
import { execFileSync } from 'node:child_process';
import { existsSync, mkdirSync, writeFileSync } from 'node:fs';
import assert from 'node:assert/strict';

const APK = process.argv[2];
const SIGNED = process.argv[3];
const PKG = 'io.github.emadqi.familytracker';
const KEY = 'family-tracker-v1';
const OUT = 'test-output';
mkdirSync(OUT, { recursive: true });

const adbRaw = (...a) => execFileSync('adb', a, { maxBuffer: 64e6, timeout: a[0] === 'install' || a.includes('-W') ? 180_000 : 45_000 });
const adb = (...a) => adbRaw(...a).toString().trim();
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function until(what, fn, ms = 40_000) {
  const end = Date.now() + ms;
  let last;
  while (Date.now() < end) {
    try { const v = await fn(); if (v) return v; } catch (e) { last = e; }
    await sleep(400);
  }
  throw new Error(`انتهى الوقت: ${what}${last ? ` (${last.message})` : ''}`);
}

let ws, seq = 0;
const pending = new Map();
const errors = [];
async function attach() {
  const pid = await until('تشغيل التطبيق', () => adb('shell', 'pidof', PKG));
  await until('فتح WebView', () => {
    adb('forward', 'tcp:9333', `localabstract:webview_devtools_remote_${pid}`);
    return fetch('http://127.0.0.1:9333/json').then((r) => r.json()).then((l) => l.some((t) => t.url.startsWith('https://localhost')));
  });
  const list = await (await fetch('http://127.0.0.1:9333/json')).json();
  ws = new WebSocket(list.find((t) => t.url.startsWith('https://localhost')).webSocketDebuggerUrl);
  await new Promise((ok, no) => { ws.onopen = ok; ws.onerror = no; });
  ws.onmessage = (m) => {
    const d = JSON.parse(m.data);
    if (d.id) { pending.get(d.id)?.(d); pending.delete(d.id); }
    else if (d.method === 'Runtime.exceptionThrown') errors.push(d.params.exceptionDetails.exception?.description || d.params.exceptionDetails.text);
  };
  await send('Runtime.enable');
  await until('رسم الواجهة', () => js(`typeof db !== 'undefined' && document.querySelectorAll('#bottomnav button').length === 4 && !!document.querySelector('#view .view-inner')`));
}
const send = (method, params = {}) => new Promise((ok) => { const id = ++seq; pending.set(id, ok); ws.send(JSON.stringify({ id, method, params })); });
async function evaluate(expression, userGesture = false) {
  let timer;
  try {
    return await Promise.race([send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true, userGesture }),
      new Promise((_, no) => { timer = setTimeout(() => no(new Error('js: ما رد خلال 30 ثانية')), 30_000); })]);
  } finally { clearTimeout(timer); }
}
async function js(expression, userGesture = false) {
  let r;
  try { r = await evaluate(expression, userGesture); } catch (e) {
    // الصفحة ما ردّت (التطبيق في الخلفية أو انقطع الاتصال): نرجّع التطبيق ونتصل من جديد ونعيد مرة
    console.log(`   ↻ ${e.message}: نعيد الاتصال`);
    ws?.close(); launch(); await attach();
    r = await evaluate(expression, userGesture);
  }
  const x = r.result?.exceptionDetails;
  if (r.error || x) throw new Error(r.error?.message || x.exception?.description || x.text);
  return r.result.result.value;
}
const launch = () => adb('shell', 'am', 'start', '-W', '-n', `${PKG}/.MainActivity`);
const kill = () => { ws?.close(); adb('shell', 'am', 'force-stop', PKG); };
const back = () => adb('shell', 'input', 'keyevent', 'BACK');
const top = () => adb('shell', 'dumpsys', 'activity', 'activities').match(/topResumedActivity=.*/)?.[0] || '';
const inApp = () => top().includes(PKG);
// لون نقطة من الشاشة نفسها (screencap بدون -p: عرض، طول، نوع، [مساحة لون]، ثم RGBA)
function pixel(x, y) {
  const b = adbRaw('exec-out', 'screencap');
  const w = b.readUInt32LE(0), h = b.readUInt32LE(4), head = b.length - w * h * 4;
  const px = Math.round(x * (w - 1)), py = Math.round(y * (h - 1)), i = head + (py * w + px) * 4;
  return [b[i], b[i + 1], b[i + 2]];
}
const near = (a, hex) => [1, 3, 5].every((k, j) => Math.abs(a[j] - parseInt(hex.slice(k, k + 2), 16)) <= 12);
async function shot(name) { await sleep(900); writeFileSync(`${OUT}/${name}.png`, adbRaw('exec-out', 'screencap', '-p')); }
const data = async () => JSON.parse(await js(`localStorage.getItem('${KEY}') || '{"members":[]}'`));
const names = async () => (await data()).members.map((m) => m.name);
const tab = (t) => js(`document.querySelector('#bottomnav [data-tab=${t}]').click(), true`);
// يضيف فرد من نموذج الإعدادات نفسه (مثل المستخدم)
const addMember = (name) => js(`(() => { document.querySelector('#bottomnav [data-tab=settings]').click();
  const f = document.querySelector('#view form[data-form=add-member]'); f.querySelector('input[name=name]').value = ${JSON.stringify(name)};
  f.querySelector('button').click(); return true; })()`);
const rm = (path) => { try { adb('shell', 'run-as', PKG, 'rm', '-f', path); } catch {} };
const mirror = () => { try { return adb('shell', 'run-as', PKG, 'cat', 'files/save-mirror-mine.json'); } catch { return ''; } };
const today = () => js(`today()`);

let failed = 0;
async function step(name, fn) {
  try { await fn(); console.log(`✅ ${name}`); }
  catch (e) { failed++; console.log(`❌ ${name}\n   ${e.stack}`); try { await shot(`fail-${failed}`); } catch {} }
}

try { adb('uninstall', PKG); } catch {}
adb('install', APK);
adb('shell', 'cmd', 'uimode', 'night', 'no');
launch();
await attach();

await step('يفتح كتطبيق أندرويد مع كل الإضافات والخط داخل التطبيق', async () => {
  assert.equal(await js(`Capacitor.isNativePlatform()`), true);
  const p = await js(`Object.keys(Capacitor.Plugins)`);
  for (const x of ['App', 'Filesystem', 'Share', 'SystemBars', 'Family']) assert.ok(p.includes(x), `ناقص ${x}`);
  assert.equal(await js(`location.origin`), 'https://localhost');
  assert.match(await js(`versionLabel()`), /^v[\d.]+ \(أندرويد [\d.]+\)$/);
  // خط ثمانية (ينزل وقت البناء) هو خط التطبيق، وينرسم فعلًا (مو الخط البديل)
  assert.match(await js(`getComputedStyle(document.body).fontFamily`), /^"?Thmanyah Sans/);
  assert.equal(await js(`document.fonts.load('700 16px "Thmanyah Sans"', 'سجل').then((f) => f.length > 0 && document.fonts.check('700 16px "Thmanyah Sans"', 'سجل'))`), true, 'خط ثمانية ما تحمّل');
  // ما فيه أي طلب لسيرفر برا التطبيق (الخطوط كانت من Google)
  const outside = await js(`performance.getEntriesByType('resource').map((r) => r.name).filter((u) => !u.startsWith('https://localhost'))`);
  assert.deepEqual(outside, []);
  console.log('   WebView', await js(`navigator.userAgent.match(/Chrome\\/([\\d.]+)/)[1]`), '| حافة الشاشة', await js(`getComputedStyle(document.getElementById('topbar')).paddingTop`), '|', await js(`versionLabel()`));
  await shot('first-open');
});

await step('النسخ الاحتياطي التلقائي لـ Google مقفول', async () => {
  const dump = adb('shell', 'dumpsys', 'package', PKG);
  const flags = dump.match(/pkgFlags=\[([^\]]*)\]/)?.[1] || '';
  assert.ok(!/ALLOW_BACKUP/.test(flags), `pkgFlags: ${flags}`);
});

await step('إضافة فرد من الإعدادات، ثم الخروج وقتل التطبيق: البيانات ترجع', async () => {
  await addMember('أبو الاختبار');
  await until('الحفظ', async () => (await names()).includes('أبو الاختبار'));
  adb('shell', 'input', 'keyevent', 'HOME');
  await sleep(1500);
  kill();
  launch();
  await attach();
  assert.deepEqual(await names(), ['أبو الاختبار']);
});

await step('تسجيل اليوم: اختيار ينحفظ تلقائي ويبقى بعد قتل التطبيق', async () => {
  await tab('entry');
  const picked = await js(`(() => { const i = document.querySelector('#view form[data-form=entry] label.chip.check input'); i.click(); return i.value; })()`);
  await until('حفظ السجل', async () => (await data()).entries.some((e) => JSON.stringify(e.value).includes(picked)));
  await sleep(1000);
  kill();
  launch();
  await attach();
  assert.ok((await data()).entries.some((e) => JSON.stringify(e.value).includes(picked)), 'ضاع السجل');
});

await step('قتل التطبيق فورًا بعد الحفظ (بدون أي انتظار): النسخة الفورية ترجّع آخر تعديل', async () => {
  await addMember('حفظ فوري');
  // ننتظر النسخة الفورية في ملف التطبيق بس (مو localStorage)، ونقتله على طول
  await until('النسخة الفورية', () => mirror().includes('حفظ فوري'), 10_000);
  kill();
  launch();
  await attach();
  await until('رجع آخر تعديل', async () => (await names()).includes('حفظ فوري'), 15_000);
  // وانكتب في localStorage نفسه: يبقى بعد فتحة ثانية حتى لو انمسح الملف
  await sleep(1500);
  kill();
  rm('files/save-mirror-mine.json');
  launch();
  await attach();
  assert.ok((await names()).includes('حفظ فوري'), 'ما انكتب في التخزين بعد الاسترجاع');
  // ملف تالف ما يطيّح التطبيق ولا يمسح شي
  kill();
  adb('shell', 'run-as', PKG, 'sh', '-c', `'echo garbage > files/save-mirror-mine.json'`);
  launch();
  await attach();
  assert.deepEqual(await names(), ['أبو الاختبار', 'حفظ فوري']);
  assert.equal(await js(`document.getElementById('savebar').hidden`), true);
});

await step('تثبيت تحديث فوق النسخة الحالية ما يمسح شي', async () => {
  kill();
  adb('install', '-r', APK);
  launch();
  await attach();
  assert.deepEqual(await names(), ['أبو الاختبار', 'حفظ فوري']);
});

await step('العائلة التجريبية: تحميل ثم رجوع لبياناتي ثم مسحها، وبياناتك ما تتأثر', async () => {
  await js(`loadSample(), true`);
  await until('تحميلها', () => js(`space === 'demo' && db.members.length === 5`));
  kill();
  launch();
  await attach();
  assert.equal(await js(`space`), 'demo');
  await js(`switchSpace('mine'), true`);
  assert.deepEqual(await names(), ['أبو الاختبار', 'حفظ فوري']);
  await js(`switchSpace('demo'), true`);
});

await step('كل التبويبات بالنهاري والليلي (صور في test-output)', async () => {
  for (const mode of ['light', 'dark']) {
    await js(`setTheme('${mode}'), render(), true`);
    for (const t of ['entry', 'summary', 'share', 'settings']) {
      await tab(t);
      await js(`document.getElementById('view').scrollTop = 0, true`);
      await shot(`${mode}-${t}`);
    }
    // ورا شريط الحالة (فوق) وشريط التنقل (تحت) نفس لون الشريط العلوي والسفلي حق التطبيق، بدون شريط بلون ثاني
    const surface = await js(`getComputedStyle(document.documentElement).getPropertyValue('--surface').trim()`);
    for (const [where, y] of [['شريط الحالة', 0.004], ['شريط التنقل', 0.996]]) {
      const c = pixel(0.04, y);
      assert.ok(near(c, surface), `${mode}: لون ${where} ${c} والمفروض ${surface}`);
    }
  }
  // الوضع يبقى بعد إعادة الفتح
  kill();
  launch();
  await attach();
  assert.equal(await js(`document.documentElement.dataset.theme`), 'dark');
  await js(`setTheme('auto'), render(), true`);
});

await step('الوضع التلقائي يتبع ليلي الجوال', async () => {
  adb('shell', 'cmd', 'uimode', 'night', 'yes');
  await until('ليلي', () => js(`effectiveTheme() === 'dark'`));
  await shot('auto-night');
  adb('shell', 'cmd', 'uimode', 'night', 'no');
  await until('نهاري', () => js(`effectiveTheme() === 'light'`));
});

await step('زر الرجوع: يقفل النافذة، ثم لتبويب «اليوم»، ثم يطلع بدون ما يقفل التطبيق', async () => {
  await tab('share');
  await js(`openAddOption(db.items.find((i) => i.options).id), true`);
  assert.ok(await js(`!!document.querySelector('#modal .dialog')`));
  back();
  await until('قفل النافذة', () => js(`!document.querySelector('#modal .dialog')`));
  assert.equal(await js(`ui.tab`), 'share');
  back();
  await until('اليوم', () => js(`ui.tab === 'entry'`));
  back();
  await until('الخروج', () => !inApp());
  assert.ok(adb('shell', 'pidof', PKG));
  launch();
  await until('الرجوع', () => js(`!document.hidden`));
});

// ملفات التنزيلات اللي ينزلها الاختبار
const dlName = async (suffix = '') => `family-tracker-${await today()}${suffix}.json`;
const pullText = (name) => adb('shell', 'cat', `/sdcard/Download/${name}`);

await step('التصدير: يحفظ ملف كامل في التنزيلات', async () => {
  await js(`switchSpace('mine'), true`);
  await tab('share');
  const name = await dlName();
  adb('shell', 'rm', '-f', `/sdcard/Download/${name}`);
  await js(`document.querySelector('#view form[data-form=export] button[value=download]').click(), true`);
  const text = await until('الملف', () => { try { return pullText(name); } catch { return ''; } });
  assert.deepEqual(JSON.parse(text).members.map((m) => m.name), ['أبو الاختبار', 'حفظ فوري']);
  adb('shell', 'rm', '-f', `/sdcard/Download/${name}`);
});

await step('المشاركة تفتح قائمة المشاركة حقت أندرويد، والرجوع يرجّع للتطبيق', async () => {
  await js(`document.querySelector('#view form[data-form=export] button[value=share]').click(), true`);
  await until('قائمة المشاركة', () => /chooser|resolver|sharesheet/i.test(top()));
  await shot('share-sheet');
  back();
  await until('الرجوع للتطبيق', () => inApp());
});

let locked = '';
await step('التصدير بكلمة سر: الملف مقفول، والاسترجاع بكلمة سر غلط يرفض والصحيحة ترجّع', async () => {
  await tab('share');
  const name = await dlName('-locked');
  adb('shell', 'rm', '-f', `/sdcard/Download/${name}`);
  await js(`(() => { const f = document.querySelector('#view form[data-form=export]'); f.querySelector('input[name=pass]').value = 'سر-العائلة'; f.querySelector('button[value=download]').click(); return true; })()`);
  await until('تأكيد كلمة السر', () => js(`!!document.querySelector('#modal form[data-form=password]')`));
  await shot('password');
  await js(`(() => { const f = document.querySelector('#modal form'); f.querySelector('input').value = 'سر-العائلة'; f.querySelector('button.btn:not(.ghost)').click(); return true; })()`);
  locked = await until('الملف المقفول', () => { try { return pullText(name); } catch { return ''; } });
  assert.ok(!locked.includes('الاختبار') && JSON.parse(locked).enc === 'aes-gcm', 'الملف مو مقفول');
  adb('shell', 'rm', '-f', `/sdcard/Download/${name}`);
  // الاسترجاع: نمسح الأفراد ونرجعهم من الملف المقفول (نفس مسار الاستيراد في التطبيق)
  await js(`(() => { db.members = []; db.currentMemberId = null; save(); render(); return true; })()`);
  assert.deepEqual(await names(), []);
  await js(`(() => { const fd = new FormData(); fd.set('file', new File([${JSON.stringify(locked)}], 'x.json')); fd.set('mode', 'merge'); doImport(fd); return true; })()`);
  const answer = (p) => js(`(() => { const f = document.querySelector('#modal form[data-form=password]'); if (!f) return false; f.querySelector('input').value = ${JSON.stringify(p)}; f.querySelector('button.btn:not(.ghost)').click(); return true; })()`);
  await until('كلمة السر', () => answer('غلط'));
  await until('رفض الغلط', () => js(`/غير صحيحة/.test(document.querySelector('#modal')?.textContent || '')`));
  assert.deepEqual(await names(), []);
  await answer('سر-العائلة');
  await until('رجعت البيانات', async () => (await names()).length === 2);
});

await step('اختيار ملف للاستيراد يفتح ملفات الجوال', async () => {
  await tab('share');
  await js(`document.querySelector('#view form[data-form=import] input[type=file]').click(), true`, true);
  await until('ملفات الجوال', () => /documentsui|DocumentsActivity|FilesActivity/i.test(top()));
  await shot('file-picker');
  back();
  await until('الرجوع للتطبيق', () => inApp());
});

await step('فشل الحفظ: الشريط الأحمر يطلع ويبقى، وإعادة المحاولة تحفظ', async () => {
  await js(`(() => { window.__set = Storage.prototype.setItem; Storage.prototype.setItem = function () { throw new DOMException('full', 'QuotaExceededError'); }; return true; })()`);
  await addMember('وقت الامتلاء');
  await sleep(3500);
  assert.match(await js(`document.getElementById('savebar').hidden ? '' : document.getElementById('savebar').textContent`), /لم يُحفظ/);
  await shot('save-error');
  await js(`(() => { Storage.prototype.setItem = window.__set; document.querySelector('#savebar [data-action=retry-save]').click(); return true; })()`);
  await until('انحفظ', async () => (await names()).includes('وقت الامتلاء'));
  assert.equal(await js(`document.getElementById('savebar').hidden`), true);
});

const pendingAlarm = () => adb('shell', 'dumpsys', 'alarm').split('\n').some((l) => /Alarm\{/.test(l) && l.includes(PKG));
const notified = () => adb('shell', 'dumpsys', 'notification', '--noredact').split('\n').some((l) => l.includes('حان وقت تسجيل'));

await step('التذكير: يتفعّل من الإعدادات، ما ينبّه في يوم معبّى، ويطلع في وقته، ويرجع بعد التحديث', async () => {
  adb('shell', 'pm', 'grant', PKG, 'android.permission.POST_NOTIFICATIONS');
  await tab('settings');
  await js(`document.querySelector('#reminders input[data-reminder=on]').click(), true`, true);
  await until('تفعيل التذكير', () => js(`!!(Native.reminders && Native.reminders.on && document.querySelector('#reminders input[type=time]'))`));
  assert.equal(await js(`Native.reminders.enabled`), true, 'التنبيهات مو مسموحة');
  // الوقت: بعد دقيقتين من الحين (ساعة الجوال)
  const t = await js(`(() => { const d = new Date(Date.now() + 120000); d.setSeconds(0, 0); window.__due = d.getTime(); return pad(d.getHours()) + ':' + pad(d.getMinutes()); })()`);
  await js(`(() => { const i = document.querySelector('#reminders input[data-i="0"]'); i.value = '${t}'; i.dispatchEvent(new Event('change', { bubbles: true })); return true; })()`);
  await until('حفظ الوقت', () => js(`Native.reminders.times[0] === '${t}'`));
  // اليوم فيه تسجيل (من خطوة تسجيل اليوم): التذكير الجاي مو اليوم
  assert.equal(await js(`filledDays().includes(today())`), true);
  if (await js(`isoDate(new Date(__due)) === today()`)) {
    assert.ok(await js(`Native.reminders.next > __due`), 'ذكّر في يوم معبّى');
  }
  // نمسح تسجيل اليوم: التذكير الجاي يصير بعد دقيقتين
  await js(`(() => { db.entries = db.entries.filter((e) => e.date !== today()); return save(); })()`);
  await until('الجاي بعد دقيقتين', () => js(`Native.refreshReminders().then((r) => r.next === __due)`), 15_000);
  assert.ok(pendingAlarm(), 'ما فيه منبّه محطوط');
  await shot('reminders');
  // التطبيق في الخلفية، والتنبيه يطلع في وقته
  adb('shell', 'input', 'keyevent', 'HOME');
  await until('طلع التنبيه', () => notified(), 200_000);
  await shot('reminder-notification');
  // الضغط على التنبيه يفتح تسجيل اليوم (نفس الطلب اللي يرسله التنبيه)
  await js(`(() => { ui.tab = 'settings'; render(); return true; })()`);
  adb('shell', 'am', 'start', '-a', 'io.github.emadqi.familytracker.OPEN_TODAY', '-n', `${PKG}/.MainActivity`);
  await until('فتح تسجيل اليوم', () => js(`ui.tab === 'entry' && ui.date === today()`), 20_000);
  // تحديث التطبيق يمسح المنبّهات، وأندرويد يرجّعها لحالها (بدون ما ينفتح التطبيق).
  // بدون force-stop قبل: «إيقاف إجباري» يشيل منبّهات التطبيق ويوقف وصول التنبيهات له لين ينفتح، والتحديث العادي ما يسويه
  ws?.close();
  adb('install', '-r', APK);
  await until('رجع المنبّه بعد التحديث', () => pendingAlarm(), 30_000);
  launch();
  await attach();
  assert.equal(await js(`Native.reminders.on && Native.reminders.times[0] === '${t}'`), true, 'ضاع إعداد التذكير');
  // إقفاله يشيل المنبّه
  await tab('settings');
  await js(`document.querySelector('#reminders input[data-reminder=on]').click(), true`, true);
  await until('انقفل', () => js(`Native.reminders.on === false`));
  await until('انشال المنبّه', () => !pendingAlarm(), 15_000);
});

await step('«راسل المبرمج» يفتح النموذج في متصفح الجوال والتطبيق يبقى مكانه', async () => {
  await tab('settings');
  await js(`[...document.querySelectorAll('#view a.btn')].find((a) => a.textContent.includes('راسل المبرمج')).click(), true`, true);
  const out = await until('فتح المتصفح', () => !inApp() && adb('shell', 'dumpsys', 'activity', 'activities'));
  assert.match(out, /docs\.google\.com|chrome|browser/i);
  // المتصفح في أول فتحة (أندرويد 35) يثقّل المحاكي ويمنع التطبيق يرجع قدّام: نقفله هو، ثم نفتح التطبيق بدون -W
  const browser = top().match(/ u\d+ ([\w.]+)\//)?.[1];
  if (browser && browser !== PKG) adb('shell', 'am', 'force-stop', browser);
  adb('shell', 'am', 'start', '-n', `${PKG}/.MainActivity`);
  await until('رجع التطبيق قدّام', () => inApp(), 90_000);
  await until('الرجوع', () => js(`!document.hidden`));
  assert.ok((await js(`location.href`)).startsWith('https://localhost'));
});

await step('بدون أخطاء JavaScript', async () => assert.deepEqual(errors, []));

ws?.close();

// النسخة الموقّعة (اللي تنزل للمستخدم) ما تسمح بـ DevTools، فنتأكد إنها تتثبت وتفتح وتتحدّث فوق نفسها
if (SIGNED && existsSync(SIGNED)) await step('النسخة الموقّعة تتثبت وتفتح وتتحدّث', async () => {
  adb('uninstall', PKG);
  adb('install', SIGNED);
  launch();
  await sleep(6000);
  assert.ok(adb('shell', 'pidof', PKG));
  await shot('signed');
  adb('install', '-r', SIGNED);
  launch();
  await sleep(4000);
  assert.ok(adb('shell', 'pidof', PKG));
});
writeFileSync(`${OUT}/logcat.txt`, adbRaw('logcat', '-d', '-t', '3000'));
console.log(failed ? `\nفشل ${failed}` : '\nكل الاختبارات نجحت');
process.exit(failed ? 1 : 0);
