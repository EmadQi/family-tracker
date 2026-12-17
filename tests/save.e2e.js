// اختبار الحفظ الحقيقي في متصفح (Playwright + Chromium).
// تشغيل: node tests/save.e2e.js   (يحتاج playwright: npm install --no-save playwright)
// كل اختبار يحفظ من واجهة التطبيق نفسها، وبعدها يقرأ من localStorage ويتأكد إن البيانات وصلت.
'use strict';
const { chromium } = require('playwright');
const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const assert = require('assert');

const ROOT = path.resolve(__dirname, '..');
const KEY = 'family-tracker-v1';
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.webmanifest': 'application/manifest+json', '.png': 'image/png', '.ttf': 'font/ttf' };

function serve() {
  const srv = http.createServer((req, res) => {
    let p = decodeURIComponent(req.url.split('?')[0]);
    if (p.endsWith('/')) p += 'index.html';
    const file = path.join(ROOT, path.normalize(p));
    if (!file.startsWith(ROOT)) { res.writeHead(403); res.end(); return; }
    fs.readFile(file, (err, buf) => {
      if (err) { res.writeHead(404); res.end(); return; }
      res.writeHead(200, { 'content-type': TYPES[path.extname(file)] || 'application/octet-stream' });
      res.end(buf);
    });
  });
  return new Promise((ok) => srv.listen(0, '127.0.0.1', () => ok(srv)));
}

const stored = (page) => page.evaluate((k) => localStorage.getItem(k), KEY);
const storedNames = async (page) => { const raw = await stored(page); return raw ? JSON.parse(raw).members.map((m) => m.name) : []; };
const barText = (page) => page.evaluate(() => { const b = document.getElementById('savebar'); return b.hidden ? '' : b.textContent; });

async function open(ctx, url) {
  const page = await ctx.newPage();
  page.on('dialog', (d) => d.accept()); // نوافق على كل confirm
  page.on('pageerror', (e) => { throw e; });
  await page.goto(url);
  await page.waitForFunction(() => typeof db !== 'undefined');
  await page.evaluate(() => closeModal()); // شاشة الترحيب أو الجديد في التحديث
  return page;
}
async function addMember(page, name) {
  await page.click('#bottomnav [data-tab=settings]');
  const form = page.locator('#view form[data-form=add-member]').first();
  await form.locator('input[name=name]').fill(name);
  await form.locator('button').click();
}

const tests = [];
const test = (name, fn) => tests.push({ name, fn });

test('حفظ حقيقي: فرد جديد من الإعدادات يوصل للتخزين ويبقى بعد إعادة الفتح', async (ctx, url) => {
  const page = await open(ctx, url);
  await addMember(page, 'تجربة الحفظ');
  assert.deepStrictEqual(await storedNames(page), ['تجربة الحفظ']);
  assert.strictEqual(await barText(page), '');
  await page.reload(); await page.evaluate(() => closeModal());
  await page.click('#bottomnav [data-tab=settings]');
  assert.ok(await page.locator('#view input[data-rename=member]').first().inputValue() === 'تجربة الحفظ');
  // تعديل الاسم ينحفظ
  await page.locator('#view input[data-rename=member]').first().fill('اسم جديد');
  await page.locator('#view input[data-rename=member]').first().blur();
  assert.deepStrictEqual(await storedNames(page), ['اسم جديد']);
  await page.reload(); await page.evaluate(() => closeModal());
  assert.deepStrictEqual(await page.evaluate(() => db.members.map((m) => m.name)), ['اسم جديد']);
});

test('بيانات تالفة: ما نكتب فوقها، ونحفظ نسخة على جنب، ويطلع الشريط الأحمر', async (ctx, url) => {
  const page = await open(ctx, url);
  await addMember(page, 'أصلي');
  const broken = (await stored(page)).slice(0, -7);
  await page.evaluate(([k, v]) => localStorage.setItem(k, v), [KEY, broken]);
  await page.reload(); await page.evaluate(() => closeModal());
  assert.match(await barText(page), /تالفة/);
  await addMember(page, 'بعد التلف');
  assert.strictEqual(await stored(page), broken, 'البيانات التالفة انكتب فوقها!');
  const kept = await page.evaluate(() => JSON.parse(localStorage.getItem('family-tracker-broken')).raw);
  assert.strictEqual(kept, broken);
  // «ابدأ من جديد» بعد الموافقة: يرجع الحفظ يشتغل والنسخة التالفة باقية
  await page.click('#savebar [data-action=start-fresh]');
  assert.strictEqual(await barText(page), '');
  await addMember(page, 'جديد');
  // اللي سجّله المستخدم وقت الشريط الأحمر يبقى في الذاكرة وينحفظ بعد «ابدأ من جديد»، ما يضيع
  assert.deepStrictEqual(await storedNames(page), ['بعد التلف', 'جديد']);
  assert.strictEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('family-tracker-broken')).raw), broken);
});

test('المساحة ممتلئة: شريط أحمر ثابت، وإعادة المحاولة تحفظ بعد ما تفضى المساحة', async (ctx, url) => {
  const page = await open(ctx, url);
  await addMember(page, 'قبل الامتلاء');
  await page.evaluate(() => {
    // نعبّي المساحة لين ما يبقى ولا حرف: قطع كبيرة وبعدها أصغر فأصغر
    let n = 0;
    for (const size of [262144, 16384, 1024, 64, 1]) {
      const chunk = 'x'.repeat(size);
      try { for (;;) localStorage.setItem('filler-' + n++, chunk); } catch (e) { /* امتلأت لهذا الحجم */ }
    }
  });
  // تعديل يكبّر البيانات أكثر من المساحة الباقية
  await addMember(page, 'ب'.repeat(50));
  assert.match(await barText(page), /ممتلئة/);
  await page.waitForTimeout(3500);
  assert.match(await barText(page), /ممتلئة/, 'الشريط اختفى قبل ما ينحل');
  assert.ok(!(await stored(page)).includes('ب'.repeat(50)));
  await page.evaluate(() => { for (const k of Object.keys(localStorage)) if (k.startsWith('filler-')) localStorage.removeItem(k); });
  await page.click('#savebar [data-action=retry-save]');
  assert.strictEqual(await barText(page), '');
  assert.deepStrictEqual(await storedNames(page), ['قبل الامتلاء', 'ب'.repeat(50)]);
});

test('نافذتين: كل وحدة تحفظ، وما تمسح شغل الثانية', async (ctx, url) => {
  const a = await open(ctx, url);
  const b = await open(ctx, url);
  await addMember(a, 'من النافذة أ');
  await b.waitForTimeout(300);
  await addMember(b, 'من النافذة ب');
  assert.deepStrictEqual(await storedNames(a), ['من النافذة أ', 'من النافذة ب']);
  // لو فات حدث التحديث: الحفظ يرفض الكتابة فوق اللي تغيّر ويحدّث
  await b.evaluate(() => { localStorage.setItem('family-tracker-v1', JSON.stringify({ ...JSON.parse(localStorage.getItem('family-tracker-v1')), members: [...JSON.parse(localStorage.getItem('family-tracker-v1')).members, { id: 'outside1', name: 'من برا' }] })); });
  const ok = await b.evaluate(() => { db.members.push({ id: 'stale01', name: 'قديم' }); return save(); });
  assert.strictEqual(ok, false);
  assert.ok((await storedNames(b)).includes('من برا'), 'انكتب فوق تعديل النافذة الثانية');
});

test('استبدال الكل: نسخة تلقائية قبل، والتراجع يرجّع البيانات', async (ctx, url) => {
  const page = await open(ctx, url);
  await addMember(page, 'الأصلي 1');
  await addMember(page, 'الأصلي 2');
  const file = path.join(os.tmpdir(), `ft-import-${process.pid}.json`);
  fs.writeFileSync(file, JSON.stringify({ app: 'family-tracker', version: 5, members: [{ id: 'imp0001', name: 'من الملف' }], sections: [], items: [], entries: [] }));
  await page.click('#bottomnav [data-tab=share]');
  await page.setInputFiles('#view form[data-form=import] input[type=file]', file);
  assert.equal(await page.textContent('#view .filepick .filename'), path.basename(file), 'اسم الملف المختار يظهر بالعربي بدل زر المتصفح');
  await page.check('#view input[name=mode][value=replace]');
  await page.click('#view form[data-form=import] button');
  await page.waitForTimeout(300);
  assert.deepStrictEqual(await storedNames(page), ['من الملف']);
  await page.click('#view [data-action=undo-restore]');
  assert.deepStrictEqual(await storedNames(page), ['الأصلي 1', 'الأصلي 2']);
  fs.unlinkSync(file);
});

test('استيراد ملف تالف أو فاضي بالاستبدال ما يغيّر البيانات', async (ctx, url) => {
  const page = await open(ctx, url);
  await addMember(page, 'باقي');
  const before = await stored(page);
  const bad = path.join(os.tmpdir(), `ft-bad-${process.pid}.json`);
  for (const content of ['{"app":"family-tracker", "members": [', JSON.stringify({ app: 'family-tracker', members: [], items: [], entries: [] })]) {
    fs.writeFileSync(bad, content);
    await page.click('#bottomnav [data-tab=share]');
    await page.setInputFiles('#view form[data-form=import] input[type=file]', bad);
    await page.check('#view input[name=mode][value=replace]');
    await page.click('#view form[data-form=import] button');
    await page.waitForTimeout(300);
    assert.strictEqual(await stored(page), before);
  }
  fs.unlinkSync(bad);
});

test('مسح بياناتي: نسخة تلقائية والتراجع يرجّعها', async (ctx, url) => {
  const page = await open(ctx, url);
  await addMember(page, 'لا تضيع');
  await page.click('#bottomnav [data-tab=settings]');
  await page.click('#view [data-action=reset]');
  assert.deepStrictEqual(await storedNames(page), []);
  await page.click('#bottomnav [data-tab=share]');
  await page.click('#view [data-action=undo-restore]');
  assert.deepStrictEqual(await storedNames(page), ['لا تضيع']);
});

test('بيانات مستخدم قديم (v0.9.7) تفتح وتنحفظ بدون شريط أحمر', async (ctx, url) => {
  const page = await open(ctx, url);
  // نبني بيانات كبيرة (3 سنوات) بأسماء مختلفة عن العائلة التجريبية، ونحطها مثل ما كانت تنحفظ قبل
  await page.evaluate(() => { const d = buildSample(); d.members.forEach((m, i) => { m.name = 'فرد ' + (i + 1); }); localStorage.setItem('family-tracker-v1', JSON.stringify(d)); });
  await page.reload(); await page.evaluate(() => closeModal());
  assert.strictEqual(await barText(page), '');
  const n = await page.evaluate(() => db.entries.length);
  assert.ok(n > 1000, 'السجلات ما انقرت');
  await addMember(page, 'فرد 6');
  assert.strictEqual((await storedNames(page)).length, 6);
  assert.strictEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('family-tracker-v1')).entries.length), n);
});

test('التنظيف: بدون مهام ولا نصايح ولا ترحيب، 4 تبويبات، وزر الملاحظات آخر الإعدادات', async (ctx, url) => {
  const page = await ctx.newPage();
  page.on('pageerror', (e) => { throw e; });
  await page.goto(url);
  await page.evaluate(() => { localStorage.setItem('family-tracker-tester', '{"started":"2026-12-01","seen":true}'); localStorage.setItem('family-tracker-tip', '3'); });
  await page.reload();
  await page.waitForFunction(() => typeof db !== 'undefined');
  assert.strictEqual(await page.evaluate(() => document.getElementById('modal').innerHTML), '', 'طلعت نافذة عند الفتح');
  assert.strictEqual(await page.evaluate(() => localStorage.getItem('family-tracker-tester') || localStorage.getItem('family-tracker-tip')), null);
  assert.deepStrictEqual(await page.$$eval('#bottomnav [data-tab]', (b) => b.map((x) => x.dataset.tab)), ['entry', 'summary', 'share', 'settings']);
  assert.strictEqual(await page.locator('#tb-actions a, [data-action=open-add-item], .tester, .tip-card').count(), 0);
  await page.click('#bottomnav [data-tab=settings]');
  const last = await page.$eval('#view .card:last-child', (c) => c.textContent);
  assert.match(last, /راسل المبرمج/);
  assert.strictEqual(await page.locator('form[data-form=add-section], [data-action=open-goal], [data-flag]').count(), 0);
});

test('قسم أضافه المستخدم في نسخة قديمة يبقى، ويقدر يحذفه', async (ctx, url) => {
  const page = await open(ctx, url);
  await page.evaluate(() => {
    const d = defaultData(); d.members = [{ id: 'm000001', name: 'أنا' }];
    d.sections.push({ id: 'sport01', name: 'الرياضة', scope: 'member', summary: 'fun', isDefault: false });
    d.items.push({ id: 'run0001', sectionId: 'sport01', name: 'جري', type: 'boolean', options: [], sickIndicator: false, isDefault: false, goal: { kind: 'week', value: 3 } });
    localStorage.setItem('family-tracker-v1', JSON.stringify(d));
  });
  await page.reload(); await page.evaluate(() => closeModal());
  assert.ok(await page.locator('#view .sec-head', { hasText: 'الرياضة' }).count() === 1, 'القسم القديم ما ظهر في اليوم');
  // الهدف القديم يبقى محفوظ حتى لو انشال من الواجهة
  await addMember(page, 'ثاني');
  assert.deepStrictEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('family-tracker-v1')).items.find((i) => i.id === 'run0001').goal), { kind: 'week', value: 3 });
  await page.click('#view [data-action=del-section][data-id=sport01]');
  assert.ok(!(await stored(page)).includes('sport01'));
});

test('العائلة التجريبية منفصلة: تحميلها والرجوع ما يغيّر بياناتك', async (ctx, url) => {
  const page = await open(ctx, url);
  await addMember(page, 'بياناتي');
  const before = await stored(page);
  await page.evaluate(() => loadSample());
  assert.ok(await page.evaluate(() => JSON.parse(localStorage.getItem('family-tracker-demo')).members.length === 5));
  await page.evaluate(() => switchSpace('mine'));
  assert.strictEqual(await stored(page), before);
  assert.strictEqual(await barText(page), '');
});

test('نسخة بكلمة سر: الملف مقفول، وكلمة السر الغلط ترفض، والصحيحة ترجّع البيانات', async (ctx, url) => {
  const page = await open(ctx, url);
  await addMember(page, 'سري جدًا');
  await page.click('#bottomnav [data-tab=share]');
  await page.fill('#view form[data-form=export] input[name=pass]', 'كلمة-سر-1');
  await page.click('#view form[data-form=export] button[value=download]');
  // تأكيد كلمة السر: غلط أول مرة، ما يصدّر شي
  await page.fill('#modal input[name=pass]', 'غلط');
  await page.click('#modal button.btn:not(.ghost)');
  await page.waitForTimeout(200);
  await page.click('#view form[data-form=export] button[value=download]');
  await page.fill('#modal input[name=pass]', 'كلمة-سر-1');
  const [dl] = await Promise.all([page.waitForEvent('download'), page.click('#modal button.btn:not(.ghost)')]);
  assert.match(dl.suggestedFilename(), /-locked\.json$/);
  const file = path.join(os.tmpdir(), `ft-locked-${process.pid}.json`);
  await dl.saveAs(file);
  const text = fs.readFileSync(file, 'utf8');
  assert.ok(!text.includes('سري') && JSON.parse(text).enc === 'aes-gcm', 'الملف مو مقفول');
  // نمسح البيانات ونرجعها من الملف
  await page.evaluate(() => { db.members = []; save(); render(); });
  assert.deepStrictEqual(await storedNames(page), []);
  await page.click('#bottomnav [data-tab=share]');
  await page.setInputFiles('#view form[data-form=import] input[type=file]', file);
  await page.check('#view input[name=mode][value=merge]');
  await page.click('#view form[data-form=import] button');
  await page.fill('#modal input[name=pass]', 'غلط');
  await page.click('#modal button.btn:not(.ghost)');
  await page.waitForFunction(() => /غير صحيحة/.test(document.querySelector('#modal')?.textContent || ''));
  assert.deepStrictEqual(await storedNames(page), []);
  await page.fill('#modal input[name=pass]', 'كلمة-سر-1');
  await page.click('#modal button.btn:not(.ghost)');
  await page.waitForFunction(() => db.members.length === 1);
  assert.deepStrictEqual(await storedNames(page), ['سري جدًا']);
  // ملف مقفول بإعدادات ضخمة (يعلّق الجوال) ينرفض
  fs.writeFileSync(file, JSON.stringify({ ...JSON.parse(text), kdf: { name: 'pbkdf2-sha256', salt: 'AAAA', iter: 1e12 } }));
  await page.setInputFiles('#view form[data-form=import] input[type=file]', file);
  await page.click('#view form[data-form=import] button');
  await page.fill('#modal input[name=pass]', 'كلمة-سر-1');
  await page.click('#modal button.btn:not(.ghost)');
  await page.waitForFunction(() => /تالف/.test(document.getElementById('toast').textContent));
  assert.deepStrictEqual(await storedNames(page), ['سري جدًا']);
  fs.unlinkSync(file);
});

// أندرويد مزيّف في المتصفح: نختبر منطق النسخة الفورية (native.js) بدون محاكي.
// «الملفات» محفوظة في مفتاح __fake-mirror عشان تبقى بعد إعادة الفتح مثل ملف التطبيق
const FAKE_NATIVE = () => {
  const files = () => JSON.parse(localStorage.getItem('__fake-mirror') || '{}');
  const ok = (v) => Promise.resolve(v);
  window.__calls = [];
  window.__on = {};
  // التذكير: نفس منطق Reminders.kt المهم (الإعداد يبقى بعد إعادة الفتح، والمفاتيح الناقصة ما تتغيّر)
  const rem = () => JSON.parse(localStorage.getItem('__fake-reminders') || '{"on":false,"times":[],"days":[0,1,2,3,4,5,6],"filled":[]}');
  const remOut = (r) => ({ on: r.on, times: [...r.times].sort(), days: r.days, enabled: !!window.__notifyOk, next: r.on ? Date.now() + 3600e3 : undefined });
  window.Capacitor = {
    isNativePlatform: () => true,
    Plugins: {
      Family: {
        mirrorSave: ({ name, json, t }) => { const f = files(); f[name] = { json, t }; localStorage.setItem('__fake-mirror', JSON.stringify(f)); return ok(); },
        mirrorLoad: ({ name }) => ok(files()[name] || {}),
        saveToDownloads: (o) => { window.__calls.push(['downloads', o.name, o.text]); return ok(); },
        setWindowColor: (o) => { window.__calls.push(['window', o.color]); return ok(); },
        getReminders: () => ok(remOut(rem())),
        setReminders: (o) => { const r = rem(); for (const k of ['on', 'times', 'days', 'filled']) if (o[k] !== undefined) r[k] = o[k]; localStorage.setItem('__fake-reminders', JSON.stringify(r)); window.__calls.push(['reminders', JSON.parse(JSON.stringify(o))]); return ok(remOut(r)); },
        enableNotifications: () => { window.__calls.push(['askNotify']); window.__notifyOk = true; return ok({ enabled: true }); },
        addListener: (n, fn) => { window.__on[n] = fn; },
      },
      App: { getInfo: () => ok({ version: '0.11.99' }), addListener: (n, fn) => { window.__on[n] = fn; if (n === 'backButton') window.__back = fn; }, minimizeApp: () => { window.__calls.push(['minimize']); return ok(); } },
      SystemBars: { setStyle: (o) => { window.__calls.push(['bars', o.bar, o.style]); return ok(); } },
      Filesystem: { writeFile: (o) => { window.__calls.push(['cache', o.path]); return ok({ uri: 'file:///cache/' + o.path }); } },
      Share: { share: (o) => { window.__calls.push(['share', o.files[0]]); return ok(); } },
    },
  };
};

test('أندرويد (مزيّف): النسخة الفورية ترجّع آخر حفظ لو التطبيق انقفل قبل ما يكتب WebView', async (ctx, url) => {
  await ctx.addInitScript(FAKE_NATIVE);
  const page = await open(ctx, url);
  assert.ok(await page.evaluate(() => /أندرويد 0\.11\.99/.test(versionLabel())));
  await addMember(page, 'قبل');
  const old = await stored(page);
  const oldAt = await page.evaluate(() => localStorage.getItem('family-tracker-saved-at'));
  await addMember(page, 'آخر تعديل');
  const mirror = await page.evaluate(() => JSON.parse(localStorage.getItem('__fake-mirror')).mine);
  assert.ok(mirror.json.includes('آخر تعديل'));
  // كأن التطبيق انقتل قبل ما يكتب WebView آخر حفظ على القرص
  await page.evaluate(([o, at]) => { localStorage.setItem('family-tracker-v1', o); localStorage.setItem('family-tracker-saved-at', at); }, [old, oldAt]);
  await page.reload(); await page.waitForFunction(() => typeof db !== 'undefined');
  assert.deepStrictEqual(await storedNames(page), ['قبل', 'آخر تعديل']);
  assert.deepStrictEqual(await page.evaluate(() => db.members.map((m) => m.name)), ['قبل', 'آخر تعديل']);
  // نسخة أقدم من المحفوظ ما ترجع فوقه
  await page.evaluate(() => { const f = JSON.parse(localStorage.getItem('__fake-mirror')); f.mine.t = 1; f.mine.json = '{"members":[]}'; localStorage.setItem('__fake-mirror', JSON.stringify(f)); });
  await page.reload(); await page.waitForFunction(() => typeof db !== 'undefined');
  assert.deepStrictEqual(await storedNames(page), ['قبل', 'آخر تعديل']);
  // ملف تالف ما يطيّح التطبيق ولا يمسح شي
  await page.evaluate(() => { const f = JSON.parse(localStorage.getItem('__fake-mirror')); f.mine = { t: Date.now() + 1e6, json: 'garbage{' }; localStorage.setItem('__fake-mirror', JSON.stringify(f)); });
  await page.reload(); await page.waitForFunction(() => typeof db !== 'undefined');
  assert.deepStrictEqual(await storedNames(page), ['قبل', 'آخر تعديل']);
  // العائلة التجريبية بعد ما انمسحت ما ترجع من النسخة الفورية
  await page.evaluate(() => { loadSample(); clearDemo(); });
  await page.evaluate(() => localStorage.setItem('family-tracker-demo', '{"members":[]}')); // كأن المسح ما وصل القرص
  await page.evaluate(() => { const s = JSON.parse(localStorage.getItem('family-tracker-saved-at')); s['family-tracker-demo'] = 1; localStorage.setItem('family-tracker-saved-at', JSON.stringify(s)); });
  await page.reload(); await page.waitForFunction(() => typeof db !== 'undefined');
  assert.strictEqual(await page.evaluate(() => localStorage.getItem('family-tracker-demo')), null);
  assert.strictEqual(await barText(page), '');
});

test('أندرويد (مزيّف): الحفظ في التنزيلات والمشاركة وزر الرجوع وألوان الأشرطة', async (ctx, url) => {
  await ctx.addInitScript(FAKE_NATIVE);
  const page = await open(ctx, url);
  await addMember(page, 'ملف');
  await page.click('#bottomnav [data-tab=share]');
  assert.ok(!(await page.getAttribute('#view form[data-form=import] input[type=file]', 'accept')), 'أندرويد: كل الملفات (واتساب يرسل json بنوع غلط)');
  await page.click('#view form[data-form=export] button[value=download]');
  await page.waitForFunction(() => __calls.some((c) => c[0] === 'downloads'));
  const [, name, text] = await page.evaluate(() => __calls.find((c) => c[0] === 'downloads'));
  assert.match(name, /^family-tracker-\d{4}-\d{2}-\d{2}\.json$/);
  assert.deepStrictEqual(JSON.parse(text).members.map((m) => m.name), ['ملف']);
  await page.click('#view form[data-form=export] button[value=share]');
  await page.waitForFunction(() => __calls.some((c) => c[0] === 'share'));
  // الأشرطة تتبع الوضع
  await page.evaluate(() => setTheme('dark'));
  assert.ok(await page.evaluate(() => __calls.some((c) => c[0] === 'bars' && c[1] === 'StatusBar' && c[2] === 'DARK')));
  await page.evaluate(() => setTheme('light'));
  assert.ok(await page.evaluate(() => __calls.some((c) => c[0] === 'bars' && c[2] === 'LIGHT')));
  // زر الرجوع: يقفل النافذة، ثم يرجع لـ «اليوم»، ثم يطلع
  await page.evaluate(() => openAddOption(db.items[0].id));
  await page.evaluate(() => __back());
  assert.strictEqual(await page.evaluate(() => $('#modal').innerHTML), '');
  assert.strictEqual(await page.evaluate(() => ui.tab), 'share');
  await page.evaluate(() => __back());
  assert.strictEqual(await page.evaluate(() => ui.tab), 'entry');
  await page.evaluate(() => __back());
  assert.ok(await page.evaluate(() => __calls.some((c) => c[0] === 'minimize')));
});

test('أندرويد (مزيّف): التذكير يتفعّل ويطلب الإذن، والوقت والأيام تنحفظ، واليوم المعبّى يوصل لأندرويد', async (ctx, url) => {
  await ctx.addInitScript(FAKE_NATIVE);
  const page = await open(ctx, url);
  await addMember(page, 'ذكّرني');
  await page.click('#bottomnav [data-tab=settings]');
  assert.ok(await page.isVisible('#reminders'));
  assert.ok(!(await page.isVisible('#reminders input[type=time]')), 'قبل التفعيل ما فيه أوقات');
  await page.check('#reminders input[data-reminder=on]');
  await page.waitForSelector('#reminders input[type=time]');
  assert.ok(await page.evaluate(() => __calls.some((c) => c[0] === 'askNotify')), 'يطلب إذن التنبيهات');
  let r = await page.evaluate(() => JSON.parse(localStorage.getItem('__fake-reminders')));
  assert.strictEqual(r.on, true); assert.deepStrictEqual(r.times, ['21:00']); assert.strictEqual(r.days.length, 7);
  assert.match(await page.textContent('#reminders'), /التذكير القادم/);
  // تغيير الوقت، ووقت ثاني، وشيل يوم
  await page.fill('#reminders input[data-i="0"]', '07:30');
  if (await page.evaluate(() => JSON.parse(localStorage.getItem('__fake-reminders')).times[0] !== '07:30')) await page.locator('#reminders input[data-i="0"]').blur();
  await page.waitForFunction(() => JSON.parse(localStorage.getItem('__fake-reminders')).times[0] === '07:30');
  await page.click('#reminders [data-action=reminder-add-time]');
  await page.waitForFunction(() => JSON.parse(localStorage.getItem('__fake-reminders')).times.length === 2);
  await page.click('#reminders [data-action=reminder-day][data-day="5"]'); // الجمعة
  await page.waitForFunction(() => !JSON.parse(localStorage.getItem('__fake-reminders')).days.includes(5));
  // بعد إعادة الفتح الإعداد باقي (من أندرويد، مو من localStorage حق الصفحة)
  await page.reload(); await page.waitForFunction(() => typeof db !== 'undefined');
  await page.click('#bottomnav [data-tab=settings]');
  assert.strictEqual(await page.inputValue('#reminders input[data-i="0"]'), '07:30');
  assert.strictEqual(await page.locator('#reminders input[type=time]').count(), 2);
  assert.strictEqual(await page.getAttribute('#reminders [data-day="5"]', 'aria-pressed'), 'false');
  // تسجيل شي في اليوم يرسل اليوم المعبّى لأندرويد
  await page.click('#bottomnav [data-tab=entry]');
  await page.locator('form[data-form=entry] label.chip.check').first().click();
  await page.waitForFunction(() => (JSON.parse(localStorage.getItem('__fake-reminders')).filled || []).includes(today()));
  // العائلة التجريبية ما تغيّر الأيام المعبّاة
  await page.evaluate(() => { loadSample(); });
  await page.waitForTimeout(600);
  const filled = await page.evaluate(() => JSON.parse(localStorage.getItem('__fake-reminders')).filled);
  assert.deepStrictEqual(filled, [await page.evaluate(() => today())]);
  // الضغط على التنبيه يفتح تسجيل اليوم
  await page.evaluate(() => { ui.tab = 'summary'; render(); __on.openToday(); });
  assert.strictEqual(await page.evaluate(() => ui.tab), 'entry');
  // إقفال التذكير
  await page.evaluate(() => { switchSpace('mine'); ui.tab = 'settings'; render(); });
  await page.uncheck('#reminders input[data-reminder=on]');
  await page.waitForFunction(() => JSON.parse(localStorage.getItem('__fake-reminders')).on === false);
  assert.strictEqual(await barText(page), '');
});

test('بدون أندرويد ما يطلع قسم التذكير', async (ctx, url) => {
  const page = await open(ctx, url);
  await page.click('#bottomnav [data-tab=settings]');
  assert.ok(!(await page.isVisible('#reminders')));
});

(async () => {
  const srv = await serve();
  const url = `http://127.0.0.1:${srv.address().port}/`;
  const browser = await chromium.launch();
  let failed = 0;
  for (const t of tests) {
    const ctx = await browser.newContext();
    await ctx.route(/fonts\.(googleapis|gstatic)\.com/, (r) => r.abort());
    await ctx.route(/docs\.google\.com/, (r) => r.abort());
    try { await t.fn(ctx, url); console.log(`✓ ${t.name}`); } catch (e) { failed++; console.log(`✗ ${t.name}\n   ${e.message.split('\n').join('\n   ')}`); }
    await ctx.close();
  }
  await browser.close(); srv.close();
  console.log(failed ? `\n✗ فشل ${failed} من ${tests.length}` : `\n✓ كل اختبارات الحفظ نجحت (${tests.length})`);
  process.exit(failed ? 1 : 0);
})();
