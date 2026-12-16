/* سجل العائلة — الواجهة والتخزين (localStorage). التحليلات في analytics.js
 *
 * الفكرة: كل يوم له جزءان
 *   1) يوم العائلة (مشترك): الفعاليات العائلية والجو — يُسجَّل مرة واحدة للعائلة كلها.
 *   2) يوم كل فرد: نوع اليوم، الصحة، النوم، الهوايات — يُسجَّل لكل فرد على حدة.
 */
'use strict';

const STORE_KEY = 'family-tracker-v1';
const APP_VERSION = 'v0.9.8';
// مساحتان منفصلتان تمامًا: بياناتك الشخصية، والعائلة التجريبية (لتجربة الملخصات بدون ما تختلط ببياناتك)
const DEMO_KEY = 'family-tracker-demo';
const SPACE_KEY = 'family-tracker-space';
const SAMPLE_NAMES = ['أنا', 'الزوجة', 'سارة', 'عمر', 'ليان'];
let space = (() => { try { return localStorage.getItem(SPACE_KEY) === 'demo' && localStorage.getItem(DEMO_KEY) ? 'demo' : 'mine'; } catch (e) { return 'mine'; } })();
const spaceKey = () => (space === 'demo' ? DEMO_KEY : STORE_KEY);
// الملخصات الثلاثة — كل قسم يختار واحد منها
const SUMMARIES = { illness: '🤒 المرض', fun: '🎉 الفعاليات والهوايات', general: '📋 النوم واليوميات' };

/* ---------- تجربة المختبرين ---------- */
// نموذج الملاحظات (Google Forms): الصفحة ورقم النسخة يتعبّون تلقائيًا
const FEEDBACK_FORM = 'https://docs.google.com/forms/d/e/1FAIpQLSdvOKFbNUWjHcQXXaq5EDgVQpU_YyMqjJhCyNOdOpZ43vLfqQ/viewform';
const FEEDBACK_FIELDS = { page: 'entry.1448504037', version: 'entry.919540342' };
const TESTER_KEY = 'family-tracker-tester';
const TASKS = [
  'افتح تبويب «💡 الفكرة» واقرأ كيف يشتغل التطبيق، وبعدها حمّل العائلة التجريبية وتجوّل في الملخصات.',
  'ارجع لبياناتك، أضف أفراد عائلتك، وسجّل فعالية عائلية اليوم ونوع يوم كل فرد.',
  'سجّل نوم كل فرد (من – إلى)، وشوف النتيجة في ملخص «📋 النوم واليوميات».',
  'من الإعدادات: أضف قسم جديد يهمك (مثل الرياضة أو القراءة)، واختر لمين (كل الأفراد أو فرد معيّن)، وخله في ملخص الفعاليات والهوايات عشان تحط له هدف 🎯.',
  'جرّب زر «＋ إضافة» وأضف خيار جديد لقائمة (هواية، فيتامين، أو فعالية).',
  'افتح الملخص اللي اخترته لقسمك الجديد: هل حققتوا الهدف؟ جرّب فرد واحد وبدّل بين شهري وسنوي.',
  'آخر يوم: أرسل لنا رأيك العام 💬، وإذا ما تحتاج العائلة التجريبية امسحها من الإعدادات.',
];
/* مهام الأسبوع المتجددة: بعد أسبوع التجربة الأول، كل جمعة تطلع مجموعة جديدة (7 مهام، يوم لكل مهمة).
   الأسبوع يبدأ الجمعة. بعد آخر مجموعة ترجع للأولى (لوب). لإضافة أسابيع: زد مجموعة في آخر القائمة. */
const WEEKS_START = '2026-12-11'; // جمعة: بداية المجموعة الأولى
const WEEK_SEEN_KEY = 'family-tracker-seen-week';
const WEEKLY_TASKS = [
  { title: '🤒 أسبوع الصحة', tasks: [
    'سجّل صحة كل فرد اليوم، ولو أحد تعبان حدد الأعراض ونوع المرض.',
    'سجّل الفيتامين أو الدواء اللي ياخذه أحد في البيت، ولو ما لقيته أضفه من «＋ إضافة».',
    'سجّل حرارة الجسم لأي فرد قستها له، حتى لو كانت طبيعية.',
    'افتح ملخص «🤒 المرض» وشوف تقويم الشهر: مين أكثر واحد مرض؟',
    'في ملخص المرض اختر فرد واحد، وبدّل بين شهري وسنوي.',
    'ارجع لأي يوم فات من الأسبوع وكمّل تسجيله لو ناقص.',
    'أرسل لنا رأيك عن قسم الصحة من زر 💬.',
  ] },
  { title: '🎉 أسبوع الفعاليات', tasks: [
    'سجّل فعالية عائلية اليوم، حتى لو كانت قعدة في البيت.',
    'لو أحد غاب عن الفعالية، حدد مين غاب واكتب السبب في الملاحظات.',
    'فعالية تسوونها كثير وما لقيتها في القائمة؟ أضفها من «＋ إضافة».',
    'سجّل حالة الجو ودرجة حرارته اليوم.',
    'افتح ملخص «🎉 الفعاليات والهوايات» وشوف مين أكثر واحد حضر.',
    'في الرسم تحت أي عنصر، اضغط على شهر عشان تفتحه.',
    'أرسل لنا رأيك 💬: وش الفعالية اللي تتمنى التطبيق يتابعها أكثر؟',
  ] },
  { title: '😴 أسبوع النوم', tasks: [
    'سجّل نوم كل فرد (من – إلى).',
    'سجّل نوع يوم كل فرد: دراسة، عمل، إجازة، أو ويكيند.',
    'لو أحد غاب عن الدراسة أو العمل، سجّل غيابه.',
    'افتح ملخص «📋 النوم واليوميات» وشوف متوسط ساعات النوم.',
    'في الملخص اختر فرد واحد وشوف نومه هذا الشهر.',
    'جرّب الوضع الليلي 🌙 من الزر فوق وسجّل نوم الليلة.',
    'أرسل لنا رأيك 💬: هل تسجيل النوم سهل ولا يبي له تعديل؟',
  ] },
  { title: '🎯 أسبوع الهوايات والأهداف', tasks: [
    'سجّل هوايات كل فرد اليوم.',
    'هواية يحبها أحد في البيت وما هي في القائمة؟ أضفها من «＋ إضافة».',
    'حط هدف لهواية، مثل القراءة 3 أيام بالأسبوع، من «🎯 حدد هدف» في الإعدادات.',
    'سجّل الهوايات اليوم بعد، عشان يبان تقدمك في الهدف.',
    'افتح ملخص «🎉 الفعاليات والهوايات» وشوف نسبة تحقيق الهدف.',
    'بدّل الملخص بين شهري وكل الفترة وقارن.',
    'أرسل لنا رأيك 💬: هل الأهداف واضحة ومفيدة؟',
  ] },
  { title: '🗂️ أسبوع قسمك الخاص', tasks: [
    'من الإعدادات أضف قسم جديد يهمك، مثل القراءة أو القرآن أو الرياضة.',
    'أضف عنصر في قسمك واختر نوعه: أيقونات، رقم، نعم/لا، أو وقت من – إلى.',
    'سجّل في قسمك الجديد اليوم.',
    'غيّر اسم أي عنصر أو قسم من الإعدادات لو تبي اسم أوضح.',
    'اختر تحت أي ملخص يطلع قسمك.',
    'افتح الملخص وشوف كيف طلع قسمك.',
    'أرسل لنا رأيك 💬: وش القسم اللي تتمنى يكون جاهز في التطبيق؟',
  ] },
  { title: '📊 أسبوع المراجعة', tasks: [
    'افتح الملخص على «كل الفترة» وشوف كم سجّلت من أول ما بديت.',
    'ارجع للأسبوع اللي فات وكمّل أي يوم ناقص.',
    'شوف تقويم الفعاليات للشهر: وش أكثر نوع فعالية عندكم؟',
    'في ملخص المرض قارن بين الأفراد: مين أقل واحد مرض؟',
    'احذف من الإعدادات أي عنصر ما تستخدمه، عشان تصير القوائم أخف.',
    'افتح العائلة التجريبية وقارن ملخصاتها بملخصاتك، وبعدها ارجع لبياناتك.',
    'أرسل لنا رأيك العام 💬 عن التطبيق بعد هالأسابيع.',
  ] },
];
function testerState() {
  try { const s = JSON.parse(localStorage.getItem(TESTER_KEY)); if (s && s.started) return s; } catch (e) { /* تخزين غير متاح */ }
  return { started: null, seen: false, done: [] };
}
function saveTester(s) { try { localStorage.setItem(TESTER_KEY, JSON.stringify(s)); } catch (e) { /* تجاهل */ } }
const FAMILY = 'family'; // معرّف السجلات المشتركة للعائلة
const TYPES = { multi: 'اختيار متعدد (أيقونات)', select: 'اختيار واحد', number: 'رقم', boolean: 'نعم / لا', timerange: 'وقت من – إلى', members: 'اختيار أفراد', text: 'نص (ملاحظات)' };
const COLORS = ['#2E7D6B', '#8E24AA', '#1E88E5', '#F4511E', '#C9A227', '#D81B60', '#6D4C41', '#00897B'];
const TAB_TITLES = { entry: 'التسجيل اليومي', summary: 'الملخص', guide: 'فكرة التطبيق', share: 'المشاركة والتصدير', settings: 'الإعدادات' };
const WEEKDAYS = ['س', 'ح', 'ن', 'ث', 'ر', 'خ', 'ج']; // الأسبوع يبدأ السبت

const DAY_TYPES = ['🎒 دراسة', '💼 عمل', '🏖️ إجازة', '🛋️ ويكيند'];
const ILLNESSES = ['زكام', 'إنفلونزا', 'التهاب حلق', 'التهاب أذن', 'نزلة معوية', 'حساسية', 'التهاب رئوي'];
const SYMPTOMS = ['😷 كحة', '🤧 رشح', '🤧 عطاس', '🌡️ حرارة', '🤕 صداع', '😣 ألم حلق', '👂 ألم أذن', '🤢 ترجيع', '💧 إسهال', '😖 مغص', '🥱 إرهاق', '💪 ألم جسم', '😮‍💨 ضيق تنفس', '👁️ حكة عين'];
const MEDS = ['💊 خافض حرارة', '💊 باراسيتامول', '💊 بروفين', '💉 مضاد حيوي', '👃 بخاخ أنف', '🫁 بخاخ تنفس', '💧 قطرة أذن', '🥤 محلول جفاف', '🌿 مضاد حساسية', '🧂 غرغرة'];
const VITAMINS = ['☀️ فيتامين د', '🍊 فيتامين سي', '🐟 أوميغا 3', '🩸 حديد', '⚡ زنك', '🦴 كالسيوم', '💊 متعدد الفيتامينات'];
const HOBBIES = ['⚽ كرة قدم', '🏊 سباحة', '🚴 دراجة', '🏃 مشي وجري', '📚 قراءة', '🎨 رسم', '🎮 ألعاب إلكترونية', '🧩 ألغاز وتركيب', '🎵 إنشاد وموسيقى', '🍳 طبخ', '🌱 زراعة', '📖 حفظ قرآن', '🧸 لعب حر'];
const EVENTS = ['🏠 زيارة الأهل', '👥 استقبال ضيوف', '🍽️ مطعم', '🏞️ نزهة وبرّ', '🛒 تسوق', '🎡 ملاهي وترفيه', '🎉 مناسبة', '🎂 عيد ميلاد', '🌙 عيد', '✈️ سفر'];
const WEATHER = ['☀️ مشمس', '🔥 حار', '🌤️ معتدل', '❄️ بارد', '🌧️ ممطر', '🌫️ غبار', '💧 رطب'];

const uid = () => Math.random().toString(36).slice(2, 9) + Date.now().toString(36).slice(-4);
const pad = (n) => String(n).padStart(2, '0');
const isoDate = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const today = () => isoDate(new Date());
const toDate = (iso) => { const [y, m, d] = iso.split('-').map(Number); return new Date(y, m - 1, d); };
const addDays = (iso, n) => { const d = toDate(iso); d.setDate(d.getDate() + n); return isoDate(d); };
const shiftMonth = (ym, n) => { const [y, m] = ym.split('-').map(Number); const d = new Date(y, m - 1 + n, 1); return `${d.getFullYear()}-${pad(d.getMonth() + 1)}`; };
const monthEnd = (ym) => { const [y, m] = ym.split('-').map(Number); return isoDate(new Date(y, m, 0)); };
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const $ = (sel) => document.querySelector(sel);
const clock = (min) => `${pad(Math.floor(min / 60) % 24)}:${pad(Math.round(min) % 60)}`;
const dur = (min) => { const h = Math.floor(min / 60), m = Math.round(min % 60); return `${h} س${m ? ` ${m} د` : ''}`; };
const daysWord = (n) => (n === 1 ? 'يوم' : n === 2 ? 'يومين' : n >= 3 && n <= 10 ? `${n} أيام` : `${n} يوم`); // صيغة عربية صحيحة
const digital = (min) => `${Math.floor(min / 60)}:${pad(Math.round(min % 60))}`;
const clock12 = (hhmm) => { const [h, m] = hhmm.split(':').map(Number); return `${((h + 11) % 12) + 1}:${pad(m)} ${h < 12 ? 'ص' : 'م'}`; };
const iconOf = (opt) => { const f = String(opt).split(' ')[0]; return /\p{Extended_Pictographic}/u.test(f) ? f : ''; };

const fmtDay = new Intl.DateTimeFormat('ar-u-nu-latn', { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' });
const fmtShort = new Intl.DateTimeFormat('ar-u-nu-latn', { day: 'numeric', month: 'short' });
const fmtLong = new Intl.DateTimeFormat('ar-u-nu-latn', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
const fmtMonth = new Intl.DateTimeFormat('ar-u-nu-latn', { month: 'long', year: 'numeric' });
const showDay = (iso) => fmtDay.format(toDate(iso));
const showShort = (iso) => fmtShort.format(toDate(iso));
const showLong = (iso) => fmtLong.format(toDate(iso));
const showMonth = (ym) => fmtMonth.format(toDate(ym + '-01'));

/* ---------- البيانات ---------- */
function defaultData() {
  const it = (id, sectionId, name, type, options = [], sickIndicator = false) => ({ id, sectionId, name, type, options, sickIndicator, isDefault: true });
  return {
    version: 5,
    members: [],
    // scope: family = يُسجَّل مرة واحدة للعائلة كلها، member = لكل فرد على حدة
    sections: [
      { id: 'events', name: 'الفعاليات العائلية', scope: 'family', summary: 'fun', isDefault: true },
      { id: 'weather', name: 'الجو', scope: 'family', summary: 'general', isDefault: true },
      { id: 'day', name: 'نوع اليوم', scope: 'member', summary: 'general', isDefault: true },
      { id: 'health', name: 'الصحة', scope: 'member', summary: 'illness', isDefault: true },
      { id: 'sleep', name: 'النوم', scope: 'member', summary: 'general', isDefault: true },
      { id: 'hobbies', name: 'الهوايات', scope: 'member', summary: 'fun', isDefault: true },
    ],
    // sickIndicator ("علامة مرض"): أي قيمة فيه تجعل اليوم يوم مرض لهذا الفرد. الأدوية والفيتامينات ليست علامة مرض.
    items: [
      it('familyEvent', 'events', 'فعالية اليوم', 'multi', EVENTS),
      it('eventAbsent', 'events', 'غاب عن الفعالية', 'members'),
      it('eventNote', 'events', 'ملاحظات (مثل سبب الغياب)', 'text'),
      it('weather', 'weather', 'حالة الجو', 'select', WEATHER),
      it('airTemp', 'weather', 'درجة حرارة الجو', 'number'),
      it('dayType', 'day', 'نوع اليوم', 'select', DAY_TYPES),
      it('absent', 'day', 'غياب عن الدراسة/العمل', 'boolean'),
      it('symptoms', 'health', 'الأعراض', 'multi', SYMPTOMS, true),
      it('illnessType', 'health', 'نوع المرض', 'select', ILLNESSES, true),
      it('bodyTemp', 'health', 'حرارة الجسم', 'number'),
      it('clinicVisit', 'health', 'زيارة مستشفى أو عيادة', 'boolean', [], true),
      it('meds', 'health', 'الأدوية', 'multi', MEDS),
      it('vitamins', 'health', 'الفيتامينات', 'multi', VITAMINS),
      it('sleep', 'sleep', 'النوم', 'timerange'),
      it('hobbies', 'hobbies', 'هوايات اليوم', 'multi', HOBBIES),
    ],
    entries: [],
    currentMemberId: null,
  };
}

/** ترقية البيانات القديمة. */
function migrate(d) {
  d.sections = d.sections || [];
  if (!d.version || d.version < 2) {
    for (const i of d.items) if (i.sickIndicator === undefined) i.sickIndicator = !!i.sensitive;
    for (const e of d.entries) delete e.id;
  }
  if (!d.version || d.version < 3) {
    for (const i of d.items) delete i.sensitive;
    const drop = new Set(d.items.filter((i) => !i.isDefault && i.name === 'المزاج').map((i) => i.id));
    d.items = d.items.filter((i) => !drop.has(i.id));
    d.entries = d.entries.filter((e) => !drop.has(e.itemId));
  }
  if (!d.version || d.version < 4) {
    const withIcon = new Map(DAY_TYPES.map((t) => [t.split(' ')[1], t]));
    for (const e of d.entries) if (e.itemId === 'dayType' && withIcon.has(e.value)) e.value = withIcon.get(e.value);
    for (const i of d.items) if (i.name === 'الأدوية') i.sickIndicator = false; // أخذ الدواء ليس علامة مرض
  }
  if (!d.version || d.version < 5) migrateV5(d);
  delete d.includesSensitive;
  d.version = 5;
  return d;
}

/**
 * v5: دمج العناصر القديمة المكررة في العناصر الأساسية (بدون فقد بيانات):
 * درجة الحرارة → حرارة الجسم، نوع المرض، الأدوية، حالة الجو/درجة حرارة الجو (تصير مشتركة للعائلة)، الغياب.
 * الأعراض والأدوية صارت أيقونات: النص القديم يتحول لخيارات. ويُحذف قسم «اليوميات» القديم.
 */
function migrateV5(d) {
  const base = defaultData();
  const byId = new Map(d.items.map((i) => [i.id, i]));
  for (const b of base.items) if (!byId.has(b.id)) { const c = { ...b, options: [...b.options] }; d.items.push(c); byId.set(b.id, c); }
  for (const b of base.items) { const i = byId.get(b.id); i.type = b.type; i.sectionId = b.sectionId; i.options = [...new Set([...(b.options || []), ...(i.options || [])])]; }
  const familyItems = new Set(base.items.filter((i) => ['events', 'weather'].includes(i.sectionId)).map((i) => i.id));
  const NAME_MAP = { 'درجة الحرارة': 'bodyTemp', 'حرارة الجسم': 'bodyTemp', 'نوع المرض': 'illnessType', 'الأدوية': 'meds', 'الأعراض': 'symptoms', 'حالة الجو': 'weather', 'درجة حرارة الجو': 'airTemp', 'غياب عن المدرسة/العمل': 'absent', 'غياب عن الدراسة/العمل': 'absent', 'الفيتامينات': 'vitamins' };
  const remap = new Map();
  for (const i of d.items) if (!i.isDefault && !base.items.some((b) => b.id === i.id) && NAME_MAP[i.name]) remap.set(i.id, NAME_MAP[i.name]);
  // تحويل قيمة نصية إلى خيار موجود (مع أيقونته) أو إضافتها كخيار جديد
  const toOption = (target, raw) => {
    const t = byId.get(target); const v = String(raw).trim(); if (!v) return null;
    const hit = t.options.find((o) => o === v || o.split(' ').slice(1).join(' ') === v || o.includes(v));
    if (hit) return hit;
    t.options.push(v); return v;
  };
  const out = [];
  for (const e of d.entries) {
    const target = remap.get(e.itemId) || (byId.get(e.itemId)?.isDefault || base.items.some((b) => b.id === e.itemId) ? e.itemId : null);
    if (!target) { out.push(e); continue; }
    const t = byId.get(target); let v = e.value;
    if (t.type === 'multi' && !Array.isArray(v)) v = String(v).split(/[،,]/).map((x) => toOption(target, x)).filter(Boolean);
    else if (t.type === 'select' && typeof v === 'string') v = toOption(target, v);
    out.push({ ...e, itemId: target, value: v, memberId: familyItems.has(target) ? 'family' : e.memberId });
  }
  d.entries = out;
  d.items = d.items.filter((i) => !remap.has(i.id));
  // حذف قسم «اليوميات» القديم وعناصره (اتفقنا على الاكتفاء بالفعاليات العائلية)
  const dropSec = new Set(d.sections.filter((s) => !s.isDefault && s.name === 'اليوميات').map((s) => s.id));
  const dropItems = new Set(d.items.filter((i) => dropSec.has(i.sectionId) || (!i.isDefault && i.name === 'ساعات النوم')).map((i) => i.id));
  d.sections = d.sections.filter((s) => !dropSec.has(s.id));
  d.items = d.items.filter((i) => !dropItems.has(i.id));
  d.entries = d.entries.filter((e) => !dropItems.has(e.itemId));
  // أقسام قديمة صارت فارغة وتحمل نفس اسم قسم أساسي (مثل «الجو» و«النوم» القديمين)
  const baseNames = new Set(base.sections.map((s) => s.name));
  d.sections = d.sections.filter((s) => s.isDefault || base.sections.some((b) => b.id === s.id) || !baseNames.has(s.name) || d.items.some((i) => i.sectionId === s.id));
}

/**
 * تنظيف وتحقق صارم لأي بيانات قادمة من التخزين أو من ملف استيراد:
 * معرّفات بصيغة آمنة فقط، تواريخ حقيقية، أنواع معروفة، وقيم تطابق نوع العنصر. أي سجل لا يطابق يُتجاهل.
 */
const ID_RE = /^[A-Za-z0-9_-]{1,64}$/;
const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/;
const validDate = (v) => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v) && isoDate(toDate(v)) === v;
const cleanStr = (v, max) => (typeof v === 'string' ? v.trim().slice(0, max) : '');
const MAX_IMPORT_BYTES = 25 * 1024 * 1024;

/** الهدف (المعيار) لعنصر حسب نوعه — أو null. */
function cleanGoal(i) {
  const g = i && i.goal; if (!g || typeof g !== 'object') return null;
  const v = Number(g.value);
  if (i.type === 'number') return ['min', 'max'].includes(g.kind) && Number.isFinite(v) ? { kind: g.kind, value: v } : null;
  if (i.type === 'timerange') return g.kind === 'hours' && v >= 0.5 && v <= 16 ? { kind: 'hours', value: Math.round(v * 2) / 2 } : null;
  return g.kind === 'week' && Number.isInteger(v) && v >= 1 && v <= 7 ? { kind: 'week', value: v } : null;
}

function sanitize(d) {
  const base = defaultData();
  const list = (a) => (Array.isArray(a) ? a.filter((x) => x && typeof x === 'object' && ID_RE.test(x.id) && x.id !== FAMILY) : []);
  const uniq = (a) => [...new Map(a.map((x) => [x.id, x])).values()];
  const baseSec = new Map(base.sections.map((s) => [s.id, s]));
  const baseItem = new Map(base.items.map((i) => [i.id, i]));

  const members = uniq(list(d.members).map((m) => ({ id: m.id, name: cleanStr(m.name, 60) || 'بدون اسم' })));
  const memberIds = new Set(members.map((m) => m.id));
  const sections = uniq([...base.sections, ...list(d.sections).map((s) => ({
    id: s.id, name: cleanStr(s.name, 60) || 'قسم', scope: s.scope === 'family' ? 'family' : 'member',
    summary: Object.hasOwn(SUMMARIES, s.summary) ? s.summary : 'general', isDefault: false,
    // قسم خاص بفرد واحد (لو انحذف الفرد يرجع القسم لكل الأفراد)
    ...(s.scope !== 'family' && memberIds.has(s.memberId) ? { memberId: s.memberId } : {}),
  }))]).map((s) => (baseSec.has(s.id) ? { ...s, scope: baseSec.get(s.id).scope, summary: baseSec.get(s.id).summary, isDefault: true } : s));
  const secIds = new Set(sections.map((s) => s.id));
  const items = uniq([...base.items, ...list(d.items)
    .filter((i) => Object.hasOwn(TYPES, i.type) && secIds.has(i.sectionId))
    .map((i) => ({
      id: i.id, sectionId: i.sectionId, name: cleanStr(i.name, 80) || 'عنصر', type: i.type,
      options: (i.type === 'select' || i.type === 'multi') && Array.isArray(i.options) ? [...new Set(i.options.map((o) => cleanStr(o, 60)).filter(Boolean))].slice(0, 50) : [],
      sickIndicator: !!i.sickIndicator, goal: cleanGoal(i), isDefault: false,
      ...(memberIds.has(i.memberId) && sections.some((x) => x.id === i.sectionId && x.scope !== 'family' && !x.memberId) ? { memberId: i.memberId } : {}),
    }))]).map((i) => {
    const b = baseItem.get(i.id);
    return b ? { ...i, type: b.type, sectionId: b.sectionId, isDefault: true, options: [...new Set([...b.options, ...i.options])] } : i;
  });

  const scopeOf = new Map(sections.map((s) => [s.id, s.scope]));
  const byId = new Map(items.map((i) => [i.id, i]));
  const entries = new Map();
  for (const e of Array.isArray(d.entries) ? d.entries : []) {
    if (!e || typeof e !== 'object' || !validDate(e.date)) continue;
    const it = byId.get(e.itemId); if (!it) continue;
    const family = scopeOf.get(it.sectionId) === 'family';
    if (family ? e.memberId !== FAMILY : !memberIds.has(e.memberId)) continue;
    let v = e.value;
    if (it.type === 'boolean') { if (v !== true) continue; }
    else if (it.type === 'number') { v = typeof v === 'string' && v.trim() !== '' ? Number(v) : v; if (typeof v !== 'number' || !Number.isFinite(v)) continue; }
    else if (it.type === 'multi') { v = Array.isArray(v) ? [...new Set(v.map((x) => cleanStr(x, 60)).filter(Boolean))].slice(0, 20) : []; if (!v.length) continue; }
    else if (it.type === 'timerange') { if (!v || !TIME_RE.test(v.from) || !TIME_RE.test(v.to)) continue; v = { from: v.from, to: v.to }; }
    else if (it.type === 'members') { v = Array.isArray(v) ? [...new Set(v.filter((x) => memberIds.has(x)))] : []; if (!v.length) continue; }
    else { v = cleanStr(v, 1000); if (!v) continue; }
    entries.set(`${e.memberId}|${e.date}|${e.itemId}`, { memberId: e.memberId, date: e.date, itemId: e.itemId, value: v });
  }
  return {
    version: 5, members, sections, items, entries: [...entries.values()],
    currentMemberId: memberIds.has(d.currentMemberId) ? d.currentMemberId : members[0]?.id || null,
  };
}

/* ---------- الحفظ الآمن ----------
 * 1) ما نكتب أبدًا فوق بيانات ما قدرنا نقراها (تالفة): ننسخها على جنب ونوقف الحفظ لين يقرر المستخدم.
 * 2) بعد كل حفظ نقرأ البيانات ونتأكد إنها وصلت.
 * 3) لو فشل الحفظ يطلع شريط أحمر ثابت (#savebar) فيه «إعادة المحاولة» و«نسخة احتياطية»، وما يختفي لين ينحل.
 * 4) لو نافذة ثانية غيّرت البيانات، ما نكتب فوقها: نحدّث من التخزين أول. */
const BROKEN_KEY = 'family-tracker-broken'; // نسخة من بيانات تالفة — ما تنمسح إلا يدويًا
const UNDO_KEY = 'family-tracker-undo'; // نسخة تلقائية قبل «استبدال الكل» و«مسح بياناتي»
// lastRaw: آخر نص قريناه أو كتبناه · status: ok | failed · blocked: null | 'corrupt' | 'unavailable'
const store = { lastRaw: null, status: 'ok', error: null, blocked: null };

function load() {
  store.blocked = null; store.status = 'ok'; store.error = null;
  let raw;
  try { raw = localStorage.getItem(spaceKey()); } catch (e) { store.blocked = 'unavailable'; store.lastRaw = null; return defaultData(); }
  store.lastRaw = raw;
  if (!raw) return defaultData();
  try { return sanitize(migrate(JSON.parse(raw))); } catch (e) {
    store.blocked = 'corrupt';
    try {
      let prev = null; try { prev = JSON.parse(localStorage.getItem(BROKEN_KEY)); } catch (e2) { /* نسخة قديمة تالفة */ }
      if (!prev || prev.raw !== raw) localStorage.setItem(BROKEN_KEY, JSON.stringify({ at: new Date().toISOString(), space, raw }));
    } catch (e2) { /* ما فيه مساحة: البيانات التالفة باقية في مكانها لأننا ما نكتب فوقها */ }
    return defaultData();
  }
}
// ترقية: لو بياناتك الشخصية هي العائلة التجريبية القديمة (قبل v0.9)، ننقلها لمساحة التجربة.
// ما نمسح شي إلا بعد ما ننقله، ولو فيه عائلة تجريبية من قبل نخلي بياناتك مكانها.
(() => {
  try {
    const raw = localStorage.getItem(STORE_KEY); if (!raw) return;
    const names = (JSON.parse(raw).members || []).map((m) => m.name);
    if (names.length === SAMPLE_NAMES.length && SAMPLE_NAMES.every((n) => names.includes(n)) && !localStorage.getItem(DEMO_KEY)) {
      localStorage.setItem(DEMO_KEY, raw);
      if (localStorage.getItem(DEMO_KEY) === raw) localStorage.removeItem(STORE_KEY);
    }
  } catch (e) { /* تجاهل */ }
})();
let db = load();
let persistAsked = false;

/** يحفظ ويتأكد إن الحفظ وصل. يرجّع true بس لو انحفظ فعلًا.
 *  force: كتابة مقصودة فوق المحفوظ (مثل تحميل العائلة التجريبية أو «ابدأ من جديد»). */
function save(opts = {}) {
  if (store.blocked) { renderSaveBar(); return false; }
  const key = spaceKey();
  const json = JSON.stringify(db);
  try {
    if (!opts.force && localStorage.getItem(key) !== store.lastRaw) {
      // نافذة ثانية غيّرت البيانات بعد ما قريناها: ما نكتب فوقها
      reloadFromStorage('تعدّلت البيانات من نافذة ثانية، وحدّثناها هنا. أعد آخر تعديل لو ما ظهر.');
      return false;
    }
    localStorage.setItem(key, json);
    if (localStorage.getItem(key) !== json) throw new Error('verify-failed');
    store.lastRaw = json;
    setSaveStatus('ok');
    if (!persistAsked) { persistAsked = true; askPersist(); }
    return true;
  } catch (e) {
    setSaveStatus('failed', e);
    return false;
  }
}
function setSaveStatus(status, err = null) { store.status = status; store.error = err; renderSaveBar(); }
const isQuotaError = (e) => !!e && (e.name === 'QuotaExceededError' || e.name === 'NS_ERROR_DOM_QUOTA_REACHED' || e.code === 22 || e.code === 1014);

/** نطلب من المتصفح ما يمسح بياناتنا لحاله لو امتلأت مساحة الجهاز */
let persistState = null; // null: ما نعرف · true · false
async function askPersist() {
  try {
    if (!navigator.storage?.persist) return;
    persistState = await navigator.storage.persisted();
    if (!persistState) persistState = await navigator.storage.persist();
  } catch (e) { /* غير مدعوم */ }
}
(async () => { try { if (navigator.storage?.persisted) persistState = await navigator.storage.persisted(); } catch (e) { /* غير مدعوم */ } })();

function reloadFromStorage(msg) {
  db = load(); renderSaveBar();
  if (typeof render === 'function') keepScroll(render);
  if (msg) toast(msg);
}
// نافذة ثانية حفظت: نقرأ اللي حفظته عشان ما نكتب فوقه
window.addEventListener('storage', (ev) => {
  if (ev.key === null || ev.key === spaceKey()) reloadFromStorage('تحدّثت البيانات من نافذة ثانية');
});

/** الشريط الأحمر: يطلع لو البيانات تالفة أو التخزين ممنوع أو فشل آخر حفظ */
function renderSaveBar() {
  const bar = document.getElementById('savebar'); if (!bar) return;
  let msg = ''; let btns = '';
  const backupBtn = '<button class="btn small" data-action="backup-now">⬇️ نسخة احتياطية</button>';
  if (store.blocked === 'corrupt') {
    msg = '⚠️ بياناتك المحفوظة تالفة وما قدرنا نقراها. وقّفنا الحفظ عشان ما نكتب فوقها.';
    btns = '<button class="btn small" data-action="dl-broken">⬇️ نزّل البيانات التالفة</button><button class="btn small" data-action="start-fresh">ابدأ من جديد</button>';
  } else if (store.blocked === 'unavailable') {
    msg = '⚠️ المتصفح مانع الحفظ (ممكن لأنه تصفح خفي). أي شي تسجّله يضيع لما تقفل الصفحة.';
    btns = backupBtn;
  } else if (store.status === 'failed') {
    const full = isQuotaError(store.error);
    msg = full ? '⚠️ ما انحفظ آخر تعديل: مساحة المتصفح ممتلئة.' : '⚠️ ما انحفظ آخر تعديل.';
    btns = '<button class="btn small" data-action="retry-save">إعادة المحاولة</button>' + backupBtn
      + (full && space === 'mine' && hasDemo() ? '<button class="btn small" data-action="clear-demo">امسح العائلة التجريبية</button>' : '');
  }
  bar.hidden = !msg;
  bar.innerHTML = msg ? `<span class="savebar-msg">${msg}</span><span class="savebar-btns">${btns}</span>` : '';
}

/** نسخة تلقائية قبل عملية تمسح البيانات (استبدال أو مسح). ترجّع false لو ما فيه مساحة. */
function takeSnapshot(reason) {
  try {
    localStorage.setItem(UNDO_KEY, JSON.stringify({ at: new Date().toISOString(), space, reason, raw: localStorage.getItem(spaceKey()) }));
    return true;
  } catch (e) { return false; }
}
function readSnapshot() {
  try { const s = JSON.parse(localStorage.getItem(UNDO_KEY)); return s && s.space === space ? s : null; } catch (e) { return null; }
}
/** قبل أي عملية تمسح البيانات: نسخة تلقائية، ولو ما فيه مساحة ننزّل ملف نسخة احتياطية */
function protectBefore(reason) {
  if (takeSnapshot(reason)) return true;
  if (!confirm('ما فيه مساحة لنسخة تلقائية. بننزّل لك ملف نسخة احتياطية أول، بعدها نكمل. موافق؟')) return false;
  downloadBackup();
  return true;
}
function restoreSnapshot() {
  const s = readSnapshot(); if (!s) return;
  let data;
  try { data = s.raw ? sanitize(migrate(JSON.parse(s.raw))) : defaultData(); } catch (e) { toast('النسخة التلقائية تالفة، ما قدرنا نرجعها'); return; }
  const before = db; db = data;
  if (save({ force: true })) {
    try { localStorage.removeItem(UNDO_KEY); } catch (e) { /* تجاهل */ }
    render(); toast('رجّعنا بياناتك مثل ما كانت ✓');
  } else { db = before; render(); }
}

/** التبديل بين بياناتك والعائلة التجريبية — كل مساحة محفوظة لحالها. */
function switchSpace(to) {
  save(); space = to;
  try { localStorage.setItem(SPACE_KEY, to); } catch (e) { /* تجاهل */ }
  db = load(); renderSaveBar(); ui.date = today(); ui.sumMember = 'all'; render(); toTop();
}
function clearDemo() {
  try { localStorage.removeItem(DEMO_KEY); } catch (e) { /* تجاهل */ }
  if (space === 'demo') { space = 'mine'; try { localStorage.setItem(SPACE_KEY, 'mine'); } catch (e) { /* تجاهل */ } db = load(); }
  // لو كان الحفظ فاشل لأن المساحة ممتلئة، نجرّب مرة ثانية بعد ما فضت مساحة
  if (store.status === 'failed') save();
  renderSaveBar(); render(); toast('انمسحت العائلة التجريبية — بياناتك ما تأثرت');
}
const hasDemo = () => { try { return !!localStorage.getItem(DEMO_KEY); } catch (e) { return false; } };

const member = (id) => db.members.find((m) => m.id === id);
const section = (id) => db.sections.find((s) => s.id === id);
const item = (id) => db.items.find((i) => i.id === id);
const itemsOf = (sectionId) => db.items.filter((i) => i.sectionId === sectionId);
const isFamilyItem = (it) => section(it.sectionId)?.scope === 'family';
const familySections = () => db.sections.filter((s) => s.scope === 'family');
const memberSections = () => db.sections.filter((s) => s.scope !== 'family');
/** هل القسم يظهر لهذا الفرد؟ (القسم الخاص بفرد يظهر له بس) */
const sectionFor = (s, memberId) => !s.memberId || s.memberId === memberId;
/** هل العنصر يظهر لهذا الفرد؟ (العنصر الخاص بفرد يظهر له بس) */
const itemFor = (it, memberId) => !it.memberId || it.memberId === memberId;
const itemScopeLabel = (it) => (it.memberId && member(it.memberId) ? `👤 خاص بـ ${member(it.memberId).name}` : '');
const scopeLabel = (s) => (s.scope === 'family' ? '🏠 مشترك للعائلة' : s.memberId && member(s.memberId) ? `👤 خاص بـ ${member(s.memberId).name}` : '👤 لكل الأفراد');
/** الأهداف للفعاليات والهوايات فقط: عناصر الأقسام اللي تظهر في ملخص الفعاليات والهوايات */
const sectionCanGoal = (s) => s?.summary === 'fun';
const canGoal = (it) => !!goalKindOf(it.type) && sectionCanGoal(section(it.sectionId));
const ownerOf = (it) => (isFamilyItem(it) ? FAMILY : db.currentMemberId);
const entryFor = (memberId, date, itemId) => db.entries.find((e) => e.memberId === memberId && e.date === date && e.itemId === itemId);
const colorOf = (id) => COLORS[Math.max(0, db.members.findIndex((m) => m.id === id)) % COLORS.length];
const avatar = (m, cls = '') => `<span class="avatar ${cls}" style="background:${colorOf(m.id)}">${esc(m.name.trim().replace(/^ال(?=..)/, '').charAt(0))}</span>`;
const entryKey = (e) => `${e.memberId}|${e.date}|${e.itemId}`;

function setEntry(memberId, date, itemId, value) {
  const it = item(itemId);
  const existing = entryFor(memberId, date, itemId);
  if (!Analytics.isFilled(it, value)) { if (existing) db.entries.splice(db.entries.indexOf(existing), 1); return; }
  if (existing) existing.value = value;
  else db.entries.push({ memberId, date, itemId, value });
}

function formatValue(it, v) {
  if (it.type === 'boolean') return v === true ? 'نعم' : 'لا';
  if (it.type === 'multi') return v.join('، ');
  if (it.type === 'members') return v.map((id) => member(id)?.name || '؟').join('، ');
  if (it.type === 'timerange') return `${v.from} – ${v.to} (${dur(Analytics.rangeMinutes(v))})`;
  return String(v);
}
const SICK_BADGE = '<span class="badge ind" title="أي قيمة في هذا العنصر تجعل اليوم يوم مرض لهذا الفرد">🤒 علامة مرض</span>';
const itemBadges = (it) => (it.sickIndicator ? SICK_BADGE : '');

/* ---------- حالة الواجهة ---------- */
const ui = {
  tab: 'entry',
  date: today(),
  view: 'illness',          // illness | fun | general — نوع الملخص
  sumMember: 'all',
  mode: 'month',            // month | year | all | custom
  month: today().slice(0, 7),
  year: Number(today().slice(0, 4)),
  from: addDays(today(), -29),
  to: today(),
  gap: 1,
  showAllPeriods: false,
  showAllEvents: false,
};

/* ---------- الوضع النهاري والليلي ---------- */
// الافتراضي «حسب الجهاز». لو اختار المستخدم نهاري أو ليلي نحفظ اختياره في المتصفح.
// الألوان نفسها في styles.css (:root و [data-theme="dark"])، وindex.html يطبّق الاختيار المحفوظ قبل الرسم.
const THEME_KEY = 'family-tracker-theme';
const THEMES = [['auto', '📱 حسب الجهاز'], ['light', '☀️ نهاري'], ['dark', '🌙 ليلي']];
const darkQuery = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;
let themePref = (() => { try { const t = localStorage.getItem(THEME_KEY); return t === 'light' || t === 'dark' ? t : 'auto'; } catch (e) { return 'auto'; } })();
const deviceTheme = () => (darkQuery && darkQuery.matches ? 'dark' : 'light');
const effectiveTheme = () => (themePref === 'auto' ? deviceTheme() : themePref);
function applyTheme() {
  const root = document.documentElement;
  if (themePref === 'auto') delete root.dataset.theme; else root.dataset.theme = themePref;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.content = getComputedStyle(root).getPropertyValue('--surface').trim() || '#FFFFFF';
}
function setTheme(t) {
  themePref = t === 'light' || t === 'dark' ? t : 'auto';
  try { if (themePref === 'auto') localStorage.removeItem(THEME_KEY); else localStorage.setItem(THEME_KEY, themePref); } catch (e) { /* تجاهل */ }
  applyTheme();
}
/** زر الشريط العلوي: يقلب للوضع الثاني. لو صار نفس وضع الجهاز يرجع «حسب الجهاز». */
function toggleTheme() {
  const next = effectiveTheme() === 'dark' ? 'light' : 'dark';
  setTheme(next === deviceTheme() ? 'auto' : next);
}
applyTheme();
if (darkQuery) {
  const onDeviceChange = () => { if (themePref === 'auto') { applyTheme(); render(); } };
  if (darkQuery.addEventListener) darkQuery.addEventListener('change', onDeviceChange); else if (darkQuery.addListener) darkQuery.addListener(onDeviceChange);
}

/** التطبيق مفتوح من الشاشة الرئيسية (مو داخل المتصفح)؟ */
const isStandalone = () => { try { return window.matchMedia('(display-mode: standalone)').matches || navigator.standalone === true; } catch (e) { return false; } };
const isIOS = () => /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);

/* ---------- العرض ---------- */
function render() {
  if (db.currentMemberId && !member(db.currentMemberId)) db.currentMemberId = null;
  if (!db.currentMemberId && db.members.length) db.currentMemberId = db.members[0].id;
  if (ui.sumMember !== 'all' && !member(ui.sumMember)) ui.sumMember = 'all';

  $('#tb-title').textContent = TAB_TITLES[ui.tab];
  $('#tb-actions').innerHTML = `<a class="iconbtn fb" href="${esc(feedbackUrl())}" target="_blank" rel="noopener" title="أرسل ملاحظة" aria-label="أرسل ملاحظة">💬</a>`
    + (effectiveTheme() === 'dark'
      ? '<button class="iconbtn" data-action="toggle-theme" title="الوضع النهاري" aria-label="التبديل للوضع النهاري">☀️</button>'
      : '<button class="iconbtn" data-action="toggle-theme" title="الوضع الليلي" aria-label="التبديل للوضع الليلي">🌙</button>')
    + (ui.tab === 'entry' && db.members.length ? '<button class="iconbtn" data-action="open-add-item" title="إضافة عنصر جديد" aria-label="إضافة عنصر جديد">＋</button>' : '');
  document.querySelectorAll('#bottomnav button').forEach((b) => b.classList.toggle('active', b.dataset.tab === ui.tab));
  const html = ui.tab === 'entry' ? viewEntry() : ui.tab === 'summary' ? viewSummary() : ui.tab === 'guide' ? viewGuide() : ui.tab === 'share' ? viewShare() : viewSettings();
  const banner = space === 'demo' ? `<div class="demo-banner"><span>🧪 أنت في <b>العائلة التجريبية</b> — بياناتك محفوظة لحالها</span><button class="btn small" data-action="use-mine">رجوع لبياناتي</button></div>` : '';
  $('#view').innerHTML = `<div class="view-inner">${banner}${html}</div>`;
  renderSaveBar();
}
const toTop = () => $('#view').scrollTo({ top: 0, behavior: 'smooth' });

/** اسم الصفحة الحالية بالعربي — يُرسل مع الملاحظة حتى نعرف وين كان المختبر. */
function pageLabel() {
  const tabs = { entry: 'صفحة اليوم', summary: 'الملخص', guide: 'فكرة التطبيق', share: 'المشاركة', settings: 'الإعدادات' };
  const views = { illness: 'المرض', fun: 'الفعاليات والهوايات', general: 'النوم واليوميات' };
  return ui.tab === 'summary' ? `${tabs.summary} - ${views[ui.view]}` : tabs[ui.tab];
}
const feedbackUrl = () => `${FEEDBACK_FORM}?usp=pp_url&${FEEDBACK_FIELDS.page}=${encodeURIComponent(pageLabel())}&${FEEDBACK_FIELDS.version}=${encodeURIComponent(APP_VERSION)}`;

/** رقم يوم التجربة (1–7) من أول فتح للتطبيق. */
function testerDay(s) {
  if (!s.started) return 1;
  return Math.max(1, Math.round((toDate(today()) - toDate(s.started)) / 86400000) + 1);
}

/** رقم أسبوع المهام المتجددة (يبدأ كل جمعة) ورقم اليوم فيه (الجمعة = 1). */
function weekInfo() {
  const days = Math.max(0, Math.round((toDate(today()) - toDate(WEEKS_START)) / 86400000));
  return { week: Math.floor(days / 7), day: (days % 7) + 1 };
}
/** المهام المعروضة الآن: أسبوع التجربة الأول للمستخدم الجديد، وبعده مجموعة الأسبوع اللي تتجدد كل جمعة. */
function currentTasks() {
  const s = testerState();
  const tday = testerDay(s);
  if (tday <= TASKS.length) return { trial: true, title: 'تجربة الأسبوع الأول', list: TASKS, day: tday, done: s.done };
  const { week, day } = weekInfo();
  const set = WEEKLY_TASKS[week % WEEKLY_TASKS.length];
  return { trial: false, week, title: set.title, list: set.tasks, day, done: s.weekId === week ? (s.weekDone || []) : [] };
}

/** بطاقة مهمة اليوم أعلى صفحة اليوم. */
function testerCard() {
  const c = currentTasks();
  const idx = Math.min(c.day, c.list.length) - 1;
  return `<details class="tester" ${ui.testerOpen ? 'open' : ''}>
    <summary data-action="toggle-tester">
      <span class="tester-ic">🧪</span>
      <span class="grow"><b>${esc(c.title)} · مهمة اليوم ${c.day} من ${c.list.length}</b>
        <span class="hint">${esc(c.list[idx])}</span></span>
      <span class="badge muted">${c.done.length}/${c.list.length}</span>
    </summary>
    <ol class="tasks">${c.list.map((t, i) => `<li class="${i === idx ? 'now' : ''}">
      <label class="check"><input type="checkbox" data-task="${i}" ${c.done.includes(i) ? 'checked' : ''}> <span>${esc(t)}</span></label></li>`).join('')}</ol>
    ${c.trial ? '' : '<p class="hint">تتجدد المهام كل جمعة 🗓️</p>'}
    <a class="btn ghost small" href="${esc(feedbackUrl())}" target="_blank" rel="noopener">💬 أرسل ملاحظة</a>
  </details>`;
}

/* تنبيه «الجديد في التحديث»: يظهر مرة وحدة لكل نسخة، للي استخدم التطبيق قبل (مو أول مرة) */
const SEEN_VERSION_KEY = 'family-tracker-seen-version';
const WHATS_NEW = [
  ['🛡️', '<b>حماية بياناتك:</b> لو صار أي خطأ في الحفظ يطلع شريط أحمر واضح فيه «إعادة المحاولة» و«نسخة احتياطية»، وما يختفي لين ينحل.'],
  ['↩️', '<b>تراجع:</b> قبل «استبدال الكل» في الاستيراد أو «مسح بياناتي» ناخذ نسخة تلقائية، وتقدر ترجعها من تبويب «📤 المشاركة».'],
  ['🪟', 'لو فتحت التطبيق في أكثر من نافذة، ما تمسح وحدة شغل الثانية.'],
];
/* نصايح المختبرين: كل ما يفتح الصفحة أو يحدّثها تطلع النصيحة اللي بعدها، وبعد الأخيرة ترجع للأولى (لوب) */
const TIP_KEY = 'family-tracker-tip';
const TIPS = [
  '📲 <b>أضف التطبيق للشاشة الرئيسية:</b> في الآيفون من زر المشاركة في Safari، وفي أندرويد من قائمة Chrome، اختر «إضافة إلى الشاشة الرئيسية». في الآيفون صدّر بياناتك أول واستوردها داخل التطبيق، لأن له تخزين منفصل عن Safari.',
  '🕶️ <b>لا تستخدم التصفح الخفي:</b> في التصفح الخفي (Private) تنمسح بياناتك أول ما تقفل النافذة.',
  '🌐 <b>خلك على نفس المتصفح:</b> بياناتك محفوظة في المتصفح اللي سجلت فيه بس. لو فتحت الرابط من متصفح أو جهاز ثاني ما بتلقاها، إلا إذا نقلتها بالتصدير والاستيراد.',
  '⏱️ <b>سجّل أول بأول:</b> دقيقة وحدة آخر اليوم تكفي، والملخص يطلع أدق كل ما سجلت يوميًا.',
  '＋ <b>القوائم تتغير على كيفك:</b> ما لقيت الهواية أو الفعالية اللي تبيها؟ اضغط «＋ إضافة» وأضفها للقائمة.',
  '🎯 <b>حط هدف للفعاليات والهوايات:</b> مثلًا رياضة 3 أيام بالأسبوع، والملخص يحسب لك كم مرة حققته.',
  '🗂️ <b>سوّ قسمك الخاص:</b> من الإعدادات أضف قسم يهمك، مثل القراءة أو القرآن أو الرياضة، واختر لمين ونوع ملخصه.',
  '📊 <b>قارن الأوقات:</b> في الملخص اختر فرد واحد، وبدّل بين شهري وسنوي عشان تشوف الأنماط.',
  '😴 <b>سجّل النوم من – إلى:</b> التطبيق يحسب المدة بنفسه، وتشوف النتيجة في «النوم واليوميات».',
  '🧪 <b>العائلة التجريبية منفصلة عن بياناتك:</b> جرّب فيها براحتك، وامسحها من الإعدادات إذا ما تحتاجها.',
  '💬 <b>رأيك يفرق:</b> أي شي يضايقك أو فكرة تخطر لك، اضغط 💬 فوق. أغلب التحديثات طلعت من ملاحظاتكم 🙏',
];
/** رقم نصيحة هذي الزيارة: نزيده مرة وحدة مع كل فتح للصفحة */
const tipIndex = (() => {
  try {
    const last = Number(localStorage.getItem(TIP_KEY));
    const i = Number.isInteger(last) && localStorage.getItem(TIP_KEY) !== null ? (last + 1) % TIPS.length : 0;
    localStorage.setItem(TIP_KEY, String(i)); return i;
  } catch (e) { return Math.floor(Math.random() * TIPS.length); }
})();
function tipCard() {
  if (ui.tipHidden) return '';
  return `<div class="tip-card"><div><b>💡 نصيحة</b> <span class="hint">${tipIndex + 1} من ${TIPS.length}</span><p>${TIPS[tipIndex]}</p></div>
    <button class="iconbtn sm" data-action="hide-tip" title="إخفاء" aria-label="إخفاء النصيحة">✕</button></div>`;
}
function openWhatsNew() {
  modal(`<div class="dialog welcome" role="dialog" aria-label="الجديد في التحديث">
    <div class="welcome-ic">🆕</div>
    <h2>الجديد في التحديث ${APP_VERSION}</h2>
    <ul class="welcome-list">${WHATS_NEW.map(([ic, t]) => `<li>${ic} ${t}</li>`).join('')}</ul>
    <button class="btn ghost block" data-action="whatsnew-backup">📤 خذ نسخة احتياطية</button>
    <div class="actions">
      <button class="btn ghost" data-action="whatsnew-guide">شوف تبويب الفكرة</button>
      <button class="btn" data-action="close-modal-btn">تمام</button>
    </div>
  </div>`);
}

/** تنبيه مهام الأسبوع الجديدة: يطلع مرة وحدة كل جمعة (أو أول فتح بعدها). */
function openWeekNotice() {
  const c = currentTasks();
  modal(`<div class="dialog welcome" role="dialog" aria-label="مهام الأسبوع الجديدة">
    <div class="welcome-ic">🗓️</div>
    <h2>مهام الأسبوع الجديدة: ${esc(c.title)}</h2>
    <p>كل جمعة تتجدد المهام. مهمة وحدة لكل يوم، وتلقاها أعلى صفحة «اليوم».</p>
    <ol class="welcome-list">${c.list.map((t) => `<li>${esc(t)}</li>`).join('')}</ol>
    <div class="actions">
      <button class="btn" data-action="week-start">يلا نبدأ</button>
    </div>
  </div>`);
}
function markWeekSeen() { try { localStorage.setItem(WEEK_SEEN_KEY, String(weekInfo().week)); } catch (e) { /* تجاهل */ } }

/** شاشة الترحيب: تظهر أول مرة فقط، وتنفتح مرة ثانية من الإعدادات. */
function openWelcome() {
  modal(`<div class="dialog welcome" role="dialog" aria-label="أهلاً بك">
    <div class="welcome-ic">👨‍👩‍👧‍👦</div>
    <h2>أهلاً بك في تجربة «سجل العائلة»</h2>
    <p>تطبيق يساعدك تتابع يوم عائلتك: <b>الفعاليات العائلية</b> والجو، و<b>يوم كل فرد</b> (صحته ونومه وهواياته)، وتشوف الأنماط في الملخص.</p>
    <ul class="welcome-list">
      <li>👨‍👩‍👧 ابدأ بإضافة نفسك، وبعدها أضف باقي أفراد عائلتك من ⚙️ الإعدادات.</li>
      <li>💡 تبويب «الفكرة» يشرح كيف تبني التطبيق على كيفك: أقسامك وعناصرك وأهدافك.</li>
      <li>🧪 التجربة أسبوع: كل يوم مهمة صغيرة تطلع لك أعلى صفحة «اليوم».</li>
      <li>💬 أي مشكلة أو فكرة؟ اضغط زر 💬 في الأعلى في أي وقت.</li>
      <li>🔒 بياناتك تنحفظ في جوالك بس، ولا توصل لأحد. ونرجو ما تكتب معلومات صحية حقيقية.</li>
    </ul>
    <div class="actions">
      <button class="btn ghost" data-action="welcome-sample">جرّب العائلة التجريبية</button>
      <button class="btn" data-action="welcome-start">يلا نبدأ</button>
    </div>
    <p class="hint center">النسخة ${APP_VERSION}</p>
  </div>`);
}
const keepScroll = (fn) => { const y = $('#view').scrollTop; fn(); $('#view').scrollTop = y; };

/* --- التسجيل اليومي --- */
function viewEntry() {
  if (!db.members.length) {
    return `${testerCard()}${tipCard()}<div class="emptystate"><div class="em">👨‍👩‍👧‍👦</div><h2>ابدأ بإضافة نفسك</h2><p>اكتب اسمك وابدأ. بعدها تقدر تضيف باقي أفراد عائلتك من ⚙️ الإعدادات، وتسجّل فعاليات العائلة وهوايات وصحة ونوم كل فرد.</p></div>
    <div class="card">
      <form class="row" data-form="add-member">
        <label>اسمك <input name="name" required placeholder="اكتب اسمك"></label>
        <button class="btn">إضافة</button>
      </form>
    </div>
    ${hasDemo() ? '<button class="btn ghost block" data-action="use-demo">أو افتح العائلة التجريبية</button>' : '<button class="btn ghost block" data-action="load-sample">أو جرّب العائلة التجريبية (3 سنوات)</button>'}
    <p class="hint center">العائلة التجريبية منفصلة عن بياناتك، وتمسحها متى ما بغيت.</p>
    ${isStandalone() && isIOS() ? '<div class="tip-card"><div><b>📲 عندك بيانات في Safari؟</b><p>في الآيفون، التطبيق من الشاشة الرئيسية له تخزين منفصل عن Safari. افتح الرابط في Safari وصدّر بياناتك من «📤 المشاركة»، وبعدها استوردها هنا من نفس التبويب.</p></div></div>' : ''}`;
  }
  const m = member(db.currentMemberId);
  const d = ui.date;
  const isToday = d >= today();
  const sick = Analytics.sickDays(db, m.id, d, d).length > 0;
  const secCard = (s, owner) => {
    const items = itemsOf(s.id).filter((it) => owner === FAMILY || itemFor(it, owner));
    return `<div class="sec-card">
      <div class="sec-head"><span>${esc(s.name)}</span><button type="button" class="btn ghost sm" data-action="open-add-item" data-section="${esc(s.id)}">+ عنصر</button></div>
      <div class="sec-body">${items.length ? items.map((it) => fieldHtml(it, entryFor(owner, d, it.id)?.value)).join('') : '<p class="empty">لا توجد عناصر بعد.</p>'}</div>
    </div>`;
  };
  return `${testerCard()}${tipCard()}
  <div class="daynav">
    <button class="iconbtn" data-action="day-step" data-dir="-1" title="اليوم السابق" aria-label="اليوم السابق">▶</button>
    <div class="daynav-mid">
      <div class="daynav-date">${showLong(d)}</div>
      ${!isToday ? '<button class="btn ghost sm" data-action="day-today">العودة لليوم</button>' : ''}
    </div>
    <button class="iconbtn" data-action="day-step" data-dir="1" ${isToday ? 'disabled' : ''} title="اليوم التالي" aria-label="اليوم التالي">◀</button>
  </div>
  <input type="date" id="entryDate" class="daypick" value="${esc(d)}" max="${today()}" aria-label="اختيار التاريخ">
  <form data-form="entry">
    <div class="part">
      <div class="part-head"><span class="part-ic">🏠</span><div><b>يوم العائلة</b><span>مشترك — يُسجَّل مرة واحدة لكل العائلة</span></div></div>
      ${familySections().map((s) => secCard(s, FAMILY)).join('')}
    </div>
    <div class="part">
      <div class="part-head"><span class="part-ic">👤</span><div><b>يوم كل فرد</b><span>اختر الفرد ثم سجّل يومه</span></div></div>
      <div class="members-strip">
        ${db.members.map((x) => `<button type="button" class="chip ${x.id === m.id ? 'active' : ''}" data-action="pick-member" data-id="${esc(x.id)}">${avatar(x, 'sm')}${esc(x.name)}</button>`).join('')}
        <button type="button" class="chip" data-action="goto-settings">+ فرد</button>
      </div>
      ${sick ? `<p class="sick-note">🤒 هذا اليوم محسوب يوم مرض لـ ${esc(m.name)}</p>` : ''}
      ${db.members.length === 1 ? '<p class="hint">💡 سجّلت نفسك؟ الحين أضف باقي أفراد عائلتك من زر «+ فرد» أو من ⚙️ الإعدادات.</p>' : ''}
      ${memberSections().filter((s) => sectionFor(s, m.id)).map((s) => secCard(s, m.id)).join('')}
    </div>
    <p class="hint center">✓ يُحفظ كل تغيير تلقائيًا</p>
  </form>
  <div class="section-title" style="margin-top:18px">آخر السجلات لـ ${esc(m.name)}</div>
  <div class="card">${recentHtml(m.id)}</div>`;
}

function fieldHtml(it, val) {
  const name = `f_${it.id}`;
  const label = `<span class="label">${esc(it.name)} ${itemBadges(it)}</span>`;
  if (it.type === 'boolean') {
    return `<div class="field-row">${label}<label class="switch"><input type="checkbox" name="${name}" ${val === true ? 'checked' : ''} aria-label="${esc(it.name)}"><span class="track"></span></label></div>`;
  }
  if (it.type === 'number') {
    return `<div class="field-row">${label}<input type="number" step="any" inputmode="decimal" class="num-input" name="${name}" value="${esc(val ?? '')}" aria-label="${esc(it.name)}"></div>`;
  }
  if (it.type === 'timerange') {
    if (!Analytics.isFilled(it, val)) {
      return `<div class="field-block">${label}<button type="button" class="btn ghost" data-action="tr-start" data-id="${esc(it.id)}">⏰ تحديد وقت ${esc(it.name)}</button></div>`;
    }
    const part = (key, title) => {
      const [h, m] = val[key].split(':');
      return `<div class="tpick"><span class="tpick-t">${title}</span>
        <div class="tpick-row">
          <div class="tstep"><button type="button" data-action="tr-step" data-id="${esc(it.id)}" data-part="${key}" data-unit="h" data-dir="1" aria-label="${title}: ساعة +">▲</button><b>${Number(h) % 12 || 12}</b><button type="button" data-action="tr-step" data-id="${esc(it.id)}" data-part="${key}" data-unit="h" data-dir="-1" aria-label="${title}: ساعة −">▼</button></div>
          <span class="tcolon">:</span>
          <div class="tstep"><button type="button" data-action="tr-step" data-id="${esc(it.id)}" data-part="${key}" data-unit="m" data-dir="1" aria-label="${title}: دقائق +">▲</button><b>${m}</b><button type="button" data-action="tr-step" data-id="${esc(it.id)}" data-part="${key}" data-unit="m" data-dir="-1" aria-label="${title}: دقائق −">▼</button></div>
          <button type="button" class="ampm" data-action="tr-step" data-id="${esc(it.id)}" data-part="${key}" data-unit="h" data-dir="12">${Number(h) < 12 ? 'ص' : 'م'}</button>
        </div></div>`;
    };
    return `<div class="field-block">${label}
      <div class="tpicks">${part('from', '😴 نمت')}${part('to', '☀️ صحيت')}</div>
      <div class="digital"><span class="digital-n">${digital(Analytics.rangeMinutes(val))}</span><span class="digital-l">ساعة ${esc(it.name)}<br><small>${clock12(val.from)} ← ${clock12(val.to)}</small></span>
        <button type="button" class="btn ghost sm" data-action="tr-clear" data-id="${esc(it.id)}">مسح</button></div>
    </div>`;
  }
  if (it.type === 'members') {
    const chosen = new Set(val || []);
    return `<div class="field-block">${label}
      <div class="chips" role="group" aria-label="${esc(it.name)}">${db.members.map((m) => `<label class="chip check"><input type="checkbox" name="${name}" value="${esc(m.id)}" ${chosen.has(m.id) ? 'checked' : ''}>${avatar(m, 'sm')}${esc(m.name)}</label>`).join('')}</div>
      <span class="hint">اترك الكل بدون تحديد إذا حضرت العائلة كاملة</span>
    </div>`;
  }
  if (it.type === 'multi' || it.type === 'select') {
    const multi = it.type === 'multi';
    const chosen = multi ? new Set(val || []) : new Set(val ? [val] : []);
    return `<div class="field-block">${label}
      <div class="chips" role="${multi ? 'group' : 'radiogroup'}" aria-label="${esc(it.name)}">${it.options.map((o) => `<label class="chip check"><input type="${multi ? 'checkbox' : 'radio'}" name="${name}" value="${esc(o)}" ${chosen.has(o) ? 'checked' : ''}>${esc(o)}</label>`).join('')}<button type="button" class="chip add" data-action="add-option" data-id="${esc(it.id)}">＋ إضافة</button></div>
    </div>`;
  }
  return `<div class="field-block">${label}<textarea name="${name}" rows="2" aria-label="${esc(it.name)}">${esc(val ?? '')}</textarea></div>`;
}

/** قراءة قيمة عنصر من نموذج التسجيل حسب نوعه. */
function readField(form, it) {
  const name = `f_${it.id}`;
  if (it.type === 'boolean') return !!form.elements[name]?.checked;
  if (it.type === 'timerange') {
    const from = form.elements[`${name}_from`]?.value, to = form.elements[`${name}_to`]?.value;
    return from && to ? { from, to } : '';
  }
  if (it.type === 'multi' || it.type === 'members') return [...form.querySelectorAll(`input[name="${name}"]:checked`)].map((x) => x.value);
  if (it.type === 'select' && form.querySelector(`input[name="${name}"]`)) return form.querySelector(`input[name="${name}"]:checked`)?.value || '';
  const el = form.elements[name];
  if (!el) return undefined;
  return it.type === 'number' && el.value !== '' ? Number(el.value) : el.value;
}

function recentHtml(memberId) {
  const byDate = new Map();
  for (const e of db.entries) {
    if (e.memberId !== memberId || !item(e.itemId)) continue;
    if (!byDate.has(e.date)) byDate.set(e.date, []);
    byDate.get(e.date).push(e);
  }
  const dates = [...byDate.keys()].sort().reverse().slice(0, 7);
  if (!dates.length) return '<p class="empty">لا توجد سجلات بعد.</p>';
  const sick = new Set(Analytics.sickDays(db, memberId));
  return dates.map((d) => `<div class="day-group">
    <button class="link" data-action="open-day" data-date="${esc(d)}">${showDay(d)}</button>${sick.has(d) ? '<span class="sick-dot" title="يوم مرض"></span>' : ''}
    <ul>${byDate.get(d).map((e) => { const it = item(e.itemId); return `<li>${esc(it.name)}: ${esc(formatValue(it, e.value))}</li>`; }).join('')}</ul>
  </div>`).join('');
}

/* --- الملخص --- */
function range() {
  if (ui.mode === 'month') return { from: ui.month + '-01', to: monthEnd(ui.month) };
  if (ui.mode === 'year') return { from: `${ui.year}-01-01`, to: `${ui.year}-12-31` };
  if (ui.mode === 'custom') return { from: ui.from || null, to: ui.to || null };
  return { from: null, to: null };
}

function periodLabel() {
  if (ui.mode === 'month') return showMonth(ui.month);
  if (ui.mode === 'year') return `سنة ${ui.year}`;
  if (ui.mode === 'custom') return `${ui.from ? showShort(ui.from) : '…'} – ${ui.to ? showDay(ui.to) : '…'}`;
  return 'كل الفترة';
}

function trendMonths() {
  if (ui.mode === 'month') return Array.from({ length: 12 }, (_, i) => shiftMonth(ui.month, i - 11));
  if (ui.mode === 'year') return Array.from({ length: 12 }, (_, i) => `${ui.year}-${pad(i + 1)}`);
  let a, b;
  if (ui.mode === 'custom') { a = (ui.from || today()).slice(0, 7); b = (ui.to || today()).slice(0, 7); }
  else { a = db.entries.reduce((mn, e) => (e.date < mn ? e.date : mn), today()).slice(0, 7); b = today().slice(0, 7); }
  const out = [];
  for (let m = a; m <= b && out.length < 120; m = shiftMonth(m, 1)) out.push(m);
  return out;
}

function buildReasonIdx() {
  const ind = new Map(db.items.filter((i) => i.sickIndicator).map((i) => [i.id, i]));
  const r = new Map();
  for (const e of db.entries) {
    const it = ind.get(e.itemId);
    if (!it || !Analytics.isFilled(it, e.value)) continue;
    const k = `${e.memberId}|${e.date}`;
    if (!r.has(k)) r.set(k, new Set());
    if (it.type === 'select') r.get(k).add(e.value); // لقوائم الاختيار نعرض القيمة (مثل: إنفلونزا)
    else if (it.type === 'multi') e.value.forEach((v) => r.get(k).add(v));
    else r.get(k).add(it.name);
  }
  return r;
}

function viewSummary() {
  if (!db.members.length) return '<section class="card"><p class="empty">أضف أفرادًا وسجّل بيانات أولًا.</p></section>';
  const scope = ui.sumMember === 'all' ? db.members : db.members.filter((m) => m.id === ui.sumMember);
  const single = ui.sumMember !== 'all';
  const { from, to } = range();
  const cur = today().slice(0, 7);
  const atEnd = ui.mode === 'month' ? ui.month >= cur : ui.mode === 'year' ? ui.year >= Number(cur.slice(0, 4)) : true;
  const unit = ui.mode === 'year' ? 'السنة' : 'الشهر';
  const views = [['illness', '🤒 المرض'], ['fun', '🎉 الفعاليات والهوايات'], ['general', '📋 النوم واليوميات']];
  const body = ui.view === 'fun' ? funSummary(scope, single, from, to) : ui.view === 'general' ? generalSummary(scope, single, from, to) : illnessSummary(scope, single, from, to);

  return `
  <div class="seg views" role="tablist">
    ${views.map(([k, v]) => `<button data-action="view" data-view="${k}" class="${ui.view === k ? 'active' : ''}">${v}</button>`).join('')}
  </div>
  <section class="card controls">
    <div class="seg" role="tablist">
      ${[['month', 'شهري'], ['year', 'سنوي'], ['all', 'كل الفترة']].map(([k, v]) => `<button data-action="mode" data-mode="${k}" class="${ui.mode === k ? 'active' : ''}">${v}</button>`).join('')}
    </div>
    <div class="stepper">
      ${ui.mode === 'month' || ui.mode === 'year' ? `<button class="btn ghost small" data-action="step" data-dir="-1">${unit} السابق${ui.mode === 'year' ? 'ة' : ''}</button>` : '<span></span>'}
      <strong>${periodLabel()}</strong>
      ${ui.mode === 'month' || ui.mode === 'year' ? `<button class="btn ghost small" data-action="step" data-dir="1" ${atEnd ? 'disabled' : ''}>${unit} التالي${ui.mode === 'year' ? 'ة' : ''}</button>` : '<span></span>'}
    </div>
    <div class="members-strip" style="margin:0;padding-bottom:2px">
      <button class="chip ${ui.sumMember === 'all' ? 'active' : ''}" data-action="sum-member" data-id="all">كل الأفراد</button>
      ${db.members.map((m) => `<button class="chip ${m.id === ui.sumMember ? 'active' : ''}" data-action="sum-member" data-id="${esc(m.id)}">${avatar(m, 'sm')}${esc(m.name)}</button>`).join('')}
    </div>
    <details class="side" ${ui.mode === 'custom' ? 'open' : ''}>
      <summary>خيارات إضافية: نطاق أيام مخصص</summary>
      <div class="row">
        <label>من <input type="date" id="sumFrom" value="${esc(ui.from)}"></label>
        <label>إلى <input type="date" id="sumTo" value="${esc(ui.to)}"></label>
      </div>
      ${ui.view === 'illness' ? `<label title="عدد الأيام غير المرضية المسموح بها بين يومي مرض ليُعتبرا نفس الفترة">دمج فترات المرض إذا كانت الفجوة ≤
        <select id="sumGap">${[0, 1, 2, 3, 5, 7].map((g) => `<option value="${g}" ${g === ui.gap ? 'selected' : ''}>${g === 0 ? 'متتالية فقط' : g + ' يوم'}</option>`).join('')}</select></label>` : ''}
    </details>
  </section>
  ${body}`;
}

/* ملخص المرض */
function illnessSummary(scope, single, from, to) {
  const idx = Analytics.sickDaysByMember(db);
  const all = (m) => idx.get(m.id) || [];
  const totalDays = scope.reduce((n, m) => n + Analytics.filterRange(all(m), from, to).length, 0); // مجموع أيام كل الأفراد
  // أيام التقويم اللي فيها أحد مريض: 3 أفراد مرضوا نفس اليوم = يوم واحد
  const daysOf = (f, t) => { const set = new Set(); scope.forEach((m) => Analytics.filterRange(all(m), f, t).forEach((d) => set.add(d))); return set.size; };
  const calDays = daysOf(from, to);
  const sickMembers = scope.filter((m) => Analytics.filterRange(all(m), from, to).length);
  const periods = scope
    .flatMap((m) => Analytics.periodsInRange(all(m), from, to, ui.gap).map((p) => ({ ...p, member: m })))
    .sort((a, b) => b.start.localeCompare(a.start));
  const longest = periods.reduce((mx, p) => Math.max(mx, p.length), 0);
  const monthCounts = scope.map((m) => ({ m, counts: Analytics.countByMonth(all(m)) }));
  const totalIn = (ym) => monthCounts.reduce((n, x) => n + (x.counts.get(ym) || 0), 0);
  const top = Analytics.sickMonths(db, scope.map((m) => m.id), from, to, idx);
  const indicators = db.items.filter((i) => i.sickIndicator);

  let kpi4;
  if (ui.mode === 'month') {
    const pm = shiftMonth(ui.month, -1);
    const prev = daysOf(pm + '-01', monthEnd(pm));
    const diff = calDays - prev;
    kpi4 = `<b class="text">${diff === 0 ? 'بدون تغيير' : diff > 0 ? `${diff} أكثر` : `${-diff} أقل`}</b><span>مقارنة بالشهر السابق (${prev ? daysWord(prev) : 'ولا يوم'})</span>`;
  } else {
    kpi4 = `<b class="text">${top[0] ? showMonth(top[0].month) : '—'}</b><span>أكثر شهر مرضًا</span>`;
  }
  const sets = scope.map((m) => ({ m, s: new Set(all(m)) }));

  return `
  <div class="kpis">
    ${single ? `
    <div class="kpi"><b>${calDays}</b><span>يوم مرض</span></div>
    <div class="kpi"><b>${periods.length}</b><span>حالة مرض</span></div>
    <div class="kpi"><b>${longest}</b><span>أطول حالة (يوم)</span></div>` : `
    <div class="kpi"><b>${calDays}</b><span>يوم فيه مرض</span>${totalDays !== calDays ? `<small>مجموع ${daysWord(totalDays)} لكل الأفراد</small>` : ''}</div>
    <div class="kpi"><b>${sickMembers.length}</b><span>${sickMembers.length === 1 ? 'فرد مرض' : 'أفراد مرضوا'}</span>${sickMembers.length ? `<small>${esc(sickMembers.map((m) => m.name).join('، '))}</small>` : ''}</div>
    <div class="kpi"><b>${periods.length}</b><span>حالات مرض</span>${periods.length ? `<small>كل فرد حالة · أطولها ${daysWord(longest)}</small>` : ''}</div>`}
    <div class="kpi">${kpi4}</div>
  </div>
  <p class="hint explain">🤒 <b>يوم المرض</b> = يوم سُجّل فيه للفرد أي عنصر عليه «علامة مرض»: ${indicators.map((i) => esc(i.name)).join('، ') || 'لا يوجد'}. الأدوية والفيتامينات لا تُحتسب.</p>

  ${ui.mode === 'month' ? `<section class="card">
    <h2>تقويم ${showMonth(ui.month)}</h2>
    ${calendarHtml((iso) => {
      const sick = sets.filter((x) => x.s.has(iso));
      return { cls: sick.length ? 'sick' : '', member: single ? scope[0].id : sick[0]?.m.id || '', title: sick.map((x) => x.m.name).join('، '),
        inner: single ? '' : `<span class="dots">${sick.map((x) => `<i style="background:${colorOf(x.m.id)}"></i>`).join('')}</span>` };
    })}
    ${single ? '' : legendHtml(scope)}
  </section>` : ''}

  <section class="card">
    <h2>أيام المرض شهريًا ${ui.mode === 'month' ? '<span class="hint">(آخر 12 شهرًا — اضغط أي شهر لفتحه)</span>' : ''}</h2>
    ${trendHtml(trendMonths(), (ym) => monthCounts.map((x) => ({ n: x.counts.get(ym) || 0, color: colorOf(x.m.id) })))}
    ${single ? '' : legendHtml(scope)}
  </section>

  ${ui.mode !== 'month' ? `<section class="card">
    <h2>أكثر الأشهر مرضًا</h2>
    ${top.length ? `<div class="bars">${top.slice(0, 5).map((x) => `<button class="bar" data-action="goto-month" data-month="${esc(x.month)}"><span>${showMonth(x.month)}</span><span class="track"><span class="fill" style="width:${(x.count / top[0].count) * 100}%"></span></span><span class="n">${x.count}</span></button>`).join('')}</div>` : '<p class="empty">لا توجد أيام مرض في هذه الفترة.</p>'}
  </section>` : ''}

  <section class="card">
    <h2>مقارنة الأفراد — ${periodLabel()}</h2>
    ${compareHtml(idx, from, to)}
  </section>

  <section class="card">
    <h2>حالات المرض</h2>
    ${periodsHtml(periods, !single)}
  </section>

  <div class="section-title">تفاصيل صحية — ${periodLabel()}${single ? ` · ${esc(scope[0].name)}` : ''}</div>
  ${activitiesHtml(db.sections.filter((x) => x.summary === 'illness'), scope, from, to)}`;
}

/* ملخص الفعاليات والهوايات */
function funSummary(scope, single, from, to) {
  const inR = (d) => (!from || d >= from) && (!to || d <= to);
  const famEv = db.entries.filter((e) => e.memberId === FAMILY && e.itemId === 'familyEvent' && Array.isArray(e.value) && e.value.length);
  const events = famEv.filter((e) => inR(e.date)).sort((a, b) => b.date.localeCompare(a.date));
  const byDate = new Map(famEv.map((e) => [e.date, e.value]));
  const notes = new Map(db.entries.filter((e) => e.memberId === FAMILY && e.itemId === 'eventNote').map((e) => [e.date, e.value]));
  const absent = new Map(db.entries.filter((e) => e.memberId === FAMILY && e.itemId === 'eventAbsent').map((e) => [e.date, e.value]));
  const attendance = scope.map((m) => {
    const missed = events.filter((e) => (absent.get(e.date) || []).includes(m.id)).length;
    return { m, total: events.length, missed, came: events.length - missed };
  });
  const evStats = Analytics.itemStats(db, [FAMILY], from, to).get('familyEvent');
  const hobStats = Analytics.itemStats(db, scope.map((m) => m.id), from, to).get('hobbies');
  const totalEvents = events.reduce((n, e) => n + e.value.length, 0);
  const monthly = new Map();
  for (const [d, v] of byDate) monthly.set(d.slice(0, 7), (monthly.get(d.slice(0, 7)) || 0) + v.length);

  const LIMIT = 10;
  const shown = ui.showAllEvents ? events : events.slice(0, LIMIT);
  const memberHob = scope.map((m) => ({ m, s: Analytics.itemStats(db, [m.id], from, to).get('hobbies') }));

  return `
  <div class="kpis">
    <div class="kpi"><b>${totalEvents}</b><span>فعالية عائلية</span></div>
    <div class="kpi"><b>${events.length}</b><span>يوم فيه فعالية</span></div>
    <div class="kpi"><b class="text">${evStats?.top[0] ? esc(evStats.top[0].value) : '—'}</b><span>أكثر فعالية</span></div>
    <div class="kpi"><b class="text">${hobStats?.top[0] ? esc(hobStats.top[0].value) : '—'}</b><span>أكثر هواية${single ? ` لـ ${esc(scope[0].name)}` : ''}</span></div>
  </div>

  ${ui.mode === 'month' ? `<section class="card">
    <h2>تقويم الفعاليات — ${showMonth(ui.month)}</h2>
    ${calendarHtml((iso) => {
      const v = byDate.get(iso) || [];
      return { cls: v.length ? 'fun' : '', member: '', title: v.join('، '), inner: `<span class="ics">${v.slice(0, 3).map((o) => iconOf(o) || '•').join('')}</span>` };
    })}
  </section>` : ''}

  <section class="card">
    <h2>الفعاليات العائلية شهريًا ${ui.mode === 'month' ? '<span class="hint">(آخر 12 شهرًا — اضغط أي شهر لفتحه)</span>' : ''}</h2>
    ${trendHtml(trendMonths(), (ym) => [{ n: monthly.get(ym) || 0, color: 'var(--fun)' }])}
  </section>

  <section class="card">
    <h2>أنواع الفعاليات</h2>
    ${evStats ? barsHtml(evStats.top, 10) : '<p class="empty">لا توجد فعاليات مسجّلة في هذه الفترة.</p>'}
  </section>

  <section class="card">
    <h2>حضور الفعاليات — ${periodLabel()}</h2>
    ${events.length ? `<div class="cmp">${attendance.map((a) => `<div class="cmp-row">
      <span class="who">${avatar(a.m, 'sm')}${esc(a.m.name)}</span>
      <span class="track"><span class="fill" style="width:${(a.came / a.total) * 100}%;background:${colorOf(a.m.id)}"></span></span>
      <span class="nums">حضر <b>${a.came}</b> من ${a.total}${a.missed ? ` · غاب ${a.missed}` : ''}</span>
    </div>`).join('')}</div>` : '<p class="empty">لا توجد فعاليات في هذه الفترة.</p>'}
  </section>

  <section class="card">
    <h2>سجل الفعاليات</h2>
    ${events.length ? `<div class="plist">${shown.map((e) => `<button class="prow evrow" data-action="open-entry" data-date="${esc(e.date)}">
      <span class="evdate">${showDay(e.date)}</span>
      <span class="grow"><span class="pills">${e.value.map((o) => `<span class="pill">${esc(o)}</span>`).join('')}${(absent.get(e.date) || []).map((id) => `<span class="pill absent">🚫 ${esc(member(id)?.name || '')}</span>`).join('')}</span>${notes.get(e.date) ? `<span class="hint">${esc(notes.get(e.date))}</span>` : ''}</span>
    </button>`).join('')}</div>
    ${events.length > LIMIT ? `<button class="btn ghost small" data-action="toggle-events" style="margin-top:8px">${ui.showAllEvents ? 'عرض أقل' : `عرض الكل (${events.length})`}</button>` : ''}` : '<p class="empty">لا توجد فعاليات في هذه الفترة.</p>'}
  </section>

  <section class="card">
    <h2>هوايات كل فرد — ${periodLabel()}</h2>
    <div class="hob-list">${memberHob.map(({ m, s }) => `<div class="hob-row">
      <span class="who">${avatar(m, 'sm')}${esc(m.name)}</span>
      <span class="pills">${s ? s.top.slice(0, 6).map((x) => `<span class="pill" title="${esc(x.value)}">${esc(iconOf(x.value) || x.value)} <b>${x.n}</b></span>`).join('') : '<span class="hint">لا توجد هوايات مسجّلة</span>'}</span>
      <span class="hint">${s ? `${s.count} يوم` : ''}</span>
    </div>`).join('')}</div>
  </section>

  <section class="card">
    <h2>أكثر الهوايات${single ? ` — ${esc(scope[0].name)}` : ' في العائلة'}</h2>
    ${hobStats ? barsHtml(hobStats.top, 13) : '<p class="empty">لا توجد هوايات مسجّلة في هذه الفترة.</p>'}
    ${sparkHtml(item('hobbies'), scope.map((m) => m.id))}
  </section>
  ${activitiesHtml(db.sections.filter((x) => x.summary === 'fun'), scope, from, to, new Set(['familyEvent', 'eventAbsent', 'eventNote', 'hobbies']))}`;
}

/* ملخص النوم واليوميات: كل الأقسام الأخرى (نوع اليوم، النوم، الجو، والأقسام المخصصة) */
function generalSummary(scope, single, from, to) {
  const secs = db.sections.filter((x) => x.summary === 'general');
  return `<div class="section-title">${periodLabel()}${single ? ` · ${esc(scope[0].name)}` : ' · كل الأفراد'}</div>${activitiesHtml(secs, scope, from, to)}`;
}

const barsHtml = (top, limit = 8) => {
  const t = top.slice(0, limit); const max = t[0]?.n || 1;
  return `<div class="bars">${t.map((x) => `<div class="bar"><span>${esc(x.value)}</span><span class="track"><span class="fill" style="width:${(x.n / max) * 100}%"></span></span><span class="n">${x.n}</span></div>`).join('')}</div>`;
};

/** قيمة شهرية لعنصر: للأرقام والأوقات المتوسط، ولغيرها عدد التسجيلات. */
function monthlySeries(it, owners, months) {
  const ids = new Set(owners); const acc = new Map(months.map((m) => [m, { n: 0, sum: 0 }]));
  for (const e of db.entries) {
    if (e.itemId !== it.id || !ids.has(e.memberId)) continue;
    const a = acc.get(e.date.slice(0, 7)); if (!a || !Analytics.isFilled(it, e.value)) continue;
    a.n++; if (it.type === 'number') a.sum += Number(e.value); else if (it.type === 'timerange') a.sum += Analytics.rangeMinutes(e.value);
  }
  const avg = it.type === 'number' || it.type === 'timerange';
  return months.map((m) => { const a = acc.get(m); return avg ? (a.n ? a.sum / a.n : 0) : a.n; });
}

function sparkHtml(it, owners) {
  const months = trendMonths().slice(-12);
  const vals = monthlySeries(it, owners, months);
  const max = Math.max(...vals); if (!max) return '';
  const lbl = (v) => (it.type === 'timerange' ? digital(v) : it.type === 'number' ? (Math.round(v * 10) / 10) : v);
  return `<div class="spark" title="${it.type === 'number' || it.type === 'timerange' ? 'المتوسط الشهري' : 'عدد التسجيلات شهريًا'}">${months.map((m, i) => `<button class="sp ${ui.mode === 'month' && m === ui.month ? 'sel' : ''}" data-action="goto-month" data-month="${m}" title="${showMonth(m)}: ${lbl(vals[i])}"><i style="height:${Math.max(vals[i] ? 6 : 0, (vals[i] / max) * 100)}%"></i><span>${Number(m.slice(5))}</span></button>`).join('')}</div>`;
}

/** ملخص عناصر الأقسام حسب نوع كل عنصر — أي عنصر أو خيار جديد يظهر هنا تلقائيًا كقيمة محسوبة. */
function activitiesHtml(sections, scope, from, to, skip = new Set()) {
  const owners = scope.map((m) => m.id);
  const memberStats = Analytics.itemStats(db, owners, from, to);
  const familyStats = Analytics.itemStats(db, [FAMILY], from, to);
  const n1 = (x) => (Math.round(x * 10) / 10).toLocaleString('en');
  const cell = (it) => {
    const fam = isFamilyItem(it);
    const s = (fam ? familyStats : memberStats).get(it.id);
    const head = `<div class="act-head"><b>${esc(it.name)}</b>${itemBadges(it)}</div>`;
    if (!s) return `<div class="act">${head}<p class="hint">لا توجد قيم مسجّلة في هذه الفترة.</p>${it.goal && canGoal(it) ? `<div class="hint">🎯 الهدف: ${esc(goalText(it))}</div>` : ''}</div>`;
    let body;
    if (it.type === 'boolean') body = `<div class="act-big"><b>${s.count}</b> يوم «نعم»</div>`;
    else if (it.type === 'number') body = `<div class="act-big"><b>${n1(s.avg)}</b> المتوسط</div><div class="hint">الأدنى ${n1(s.min)} · الأعلى ${n1(s.max)} · ${s.count} تسجيل</div>`;
    else if (it.type === 'timerange') body = `<div class="act-big"><b class="dig">${digital(s.avg)}</b> ساعة في المتوسط</div><div class="hint">من ${clock12(clock(s.avgStart))} إلى ${clock12(clock(s.avgEnd))} في المتوسط · الأقل ${digital(s.min)} · الأكثر ${digital(s.max)} · ${s.count} تسجيل</div>`;
    else if (it.type === 'members') body = `<div class="hint">${s.count} مرة</div>${barsHtml(s.top.map((x) => ({ ...x, value: member(x.value)?.name || '؟' })))}`;
    else if (it.type === 'text') body = `<div class="act-big"><b>${s.count}</b> يوم فيه ملاحظة</div>`;
    else body = `<div class="hint">${s.count} تسجيل</div>${barsHtml(s.top, 10)}`;
    return `<div class="act">${head}${body}${goalHtml(it, fam ? [FAMILY] : owners, from, to)}${sparkHtml(it, fam ? [FAMILY] : owners)}</div>`;
  };
  return sections.filter(Boolean).map((sec) => {
    if (sec.memberId && !owners.includes(sec.memberId)) return '';
    const items = itemsOf(sec.id).filter((i) => !skip.has(i.id) && (!i.memberId || owners.includes(i.memberId)));
    if (!items.length) return '';
    return `<section class="card"><h2>${esc(sec.name)}${sec.scope === 'family' || sec.memberId ? ` <span class="badge muted">${esc(scopeLabel(sec))}</span>` : ''}</h2><div class="acts">${items.map(cell).join('')}</div></section>`;
  }).join('');
}

/** تقويم الشهر؛ cellFn(iso) تعيد {cls, member, title, inner}. */
function calendarHtml(cellFn) {
  const [y, m] = ui.month.split('-').map(Number);
  const lead = (new Date(y, m - 1, 1).getDay() + 1) % 7;
  const n = new Date(y, m, 0).getDate();
  const t = today();
  let cells = WEEKDAYS.map((w) => `<div class="wd">${w}</div>`).join('') + '<div></div>'.repeat(lead);
  for (let d = 1; d <= n; d++) {
    const iso = `${ui.month}-${pad(d)}`;
    const c = cellFn(iso);
    cells += `<button class="day ${c.cls} ${iso === t ? 'today' : ''}" ${iso > t ? 'disabled' : ''}
      data-action="open-entry" data-date="${iso}" data-member="${esc(c.member)}" title="${esc(c.title)}"><span>${d}</span>${c.inner}</button>`;
  }
  return `<div class="cal">${cells}</div>`;
}

const legendHtml = (scope) => `<div class="legend">${scope.map((m) => `<span><i class="dot" style="background:${colorOf(m.id)}"></i>${esc(m.name)}</span>`).join('')}</div>`;

/** أعمدة شهرية؛ segsFn(ym) تعيد [{n, color}]. */
function trendHtml(months, segsFn) {
  const segs = months.map(segsFn);
  const totals = segs.map((s) => s.reduce((a, x) => a + x.n, 0));
  const max = Math.max(1, ...totals);
  const cur = today().slice(0, 7);
  const showValues = months.length <= 13;
  return `<div class="cols">${months.map((ym, i) => {
    const [y, m] = ym.split('-');
    return `<button class="col ${ui.mode === 'month' && ym === ui.month ? 'sel' : ''}" data-action="goto-month" data-month="${ym}" ${ym > cur ? 'disabled' : ''} title="${showMonth(ym)}: ${totals[i]}">
      <span class="v">${showValues && totals[i] ? totals[i] : ''}</span>
      <span class="plot"><span class="stack" style="height:${(totals[i] / max) * 100}%">${segs[i].map((x) => (x.n ? `<i style="flex:${x.n};background:${x.color}"></i>` : '')).join('')}</span></span>
      <span class="lbl">${Number(m)}${m === '01' || (i === 0 && Number(m) <= 10) ? `<b>${y}</b>` : ''}</span>
    </button>`;
  }).join('')}</div>`;
}

function compareHtml(idx, from, to) {
  const cmp = Analytics.compareMembers(db, db.members, from, to, ui.gap, idx).sort((a, b) => b.sickDays - a.sickDays);
  const max = Math.max(1, ...cmp.map((c) => c.sickDays));
  return `<div class="cmp">${cmp.map((c) => `<div class="cmp-row">
    <span class="who">${avatar(c.member, 'sm')}${esc(c.member.name)}</span>
    <span class="track"><span class="fill" style="width:${(c.sickDays / max) * 100}%;background:${colorOf(c.member.id)}"></span></span>
    <span class="nums"><b>${c.sickDays}</b> يوم · ${c.periods} حالة${c.longest ? ` · أطولها ${c.longest}` : ''}</span>
  </div>`).join('')}</div>`;
}

function periodsHtml(periods, showMember) {
  if (!periods.length) return '<p class="empty">لا توجد حالات مرض في هذه الفترة.</p>';
  const reasons = buildReasonIdx();
  const why = (p) => {
    const s = new Set();
    for (let d = p.start; d <= p.end; d = addDays(d, 1)) (reasons.get(`${p.member.id}|${d}`) || []).forEach((x) => s.add(x));
    return [...s].join('، ');
  };
  const LIMIT = 12;
  const shown = ui.showAllPeriods ? periods : periods.slice(0, LIMIT);
  const when = (p) => (p.start === p.end ? showDay(p.start) : `${showShort(p.start)} – ${showShort(p.end)} ${p.end.slice(0, 4)}`);
  return `<div class="plist">${shown.map((p) => `<div class="prow">
      ${avatar(p.member, 'sm')}
      <div class="grow">
        <div>${showMember ? `<b>${esc(p.member.name)}</b> · ` : ''}${when(p)}</div>
        <div class="hint">${esc(why(p))}</div>
      </div>
      <span class="badge muted">${p.length} يوم</span>
    </div>`).join('')}</div>
    ${periods.length > LIMIT ? `<button class="btn ghost small" data-action="toggle-periods" style="margin-top:8px">${ui.showAllPeriods ? 'عرض أقل' : `عرض الكل (${periods.length})`}</button>` : ''}`;
}

/* --- 💡 فكرة التطبيق: شرح الأفكار للمختبرين --- */
function viewGuide() {
  const c = currentTasks();
  return `
  <section class="card guide">
    <h2>💡 الفكرة باختصار</h2>
    <p>«سجل العائلة» يسجّل كل يوم بجزأين:</p>
    <div class="two">
      <div><b>🏠 يوم العائلة</b><span>مشترك للكل: الفعاليات العائلية ومن غاب عنها، والجو.</span></div>
      <div><b>👤 يوم كل فرد</b><span>لكل واحد: نوع يومه، صحته، نومه، وهواياته.</span></div>
    </div>
    <p>ومع الأيام، الملخص يطلع لك الأنماط: متى تمرضون؟ كم فعالية تسوون؟ كم ساعة تنامون؟</p>
  </section>

  <section class="card guide">
    <h2>🧩 أنت اللي تبني التطبيق</h2>
    <p>الأقسام والعناصر <b>مو ثابتة</b>. التطبيق مبني على أفكار، وأنت تحدد وش يهمك تتابعه:</p>
    <ul>
      <li><b>أضف قسم جديد</b> من الإعدادات، مثل: الرياضة، القراءة، الدراسة، الأكل الصحي.</li>
      <li><b>اختر نوع كل عنصر:</b> أيقونات تختار منها، رقم، نعم/لا، وقت من–إلى، أفراد، أو ملاحظة.</li>
      <li><b>زِد الخيارات بنفسك:</b> أي قائمة فيها زر «＋ إضافة» — هوايات، فعاليات، فيتامينات، أمراض…</li>
    </ul>
    <button class="btn ghost small" data-action="goto-settings">روح للإعدادات وأضف قسم</button>
  </section>

  <section class="card guide">
    <h2>🎯 أهداف للفعاليات والهوايات</h2>
    <p><b>المقياس</b> يجي من نوع العنصر (عدد مرات، رقم، مدة…). و<b>المعيار</b> هو الهدف اللي تحدده للفعاليات والهوايات، مثل:</p>
    <ul>
      <li>رياضة <b>3 أيام بالأسبوع</b> على الأقل.</li>
      <li>طلعة عائلية <b>يوم بالأسبوع</b>.</li>
      <li>قراءة <b>4 أيام بالأسبوع</b>.</li>
    </ul>
    <p class="hint">الهدف يتحدد لعناصر الأقسام اللي تظهر في ملخص ${SUMMARIES.fun}.</p>
    <p>والملخص يحسب لك: <b>كم مرة حققتوا الهدف</b> ونسبته، ورسم لآخر 12 شهر.</p>
  </section>

  <section class="card guide">
    <h2>📊 الملخصات الثلاثة</h2>
    <ul class="sums">
      <li><b>${SUMMARIES.illness}</b> أيام المرض وفتراته، والأعراض والأدوية والفيتامينات.</li>
      <li><b>${SUMMARIES.fun}</b> الفعاليات العائلية والحضور، وهوايات كل فرد.</li>
      <li><b>${SUMMARIES.general}</b> النوم ونوع اليوم والجو، وأي قسم يناسبه.</li>
    </ul>
    <p>لما تضيف قسم جديد <b>تختار هو تحت أي ملخص يطلع</b>، وتقدر تغيّر رأيك بعدين.</p>
  </section>

  <section class="card guide">
    <h2>🧪 العائلة التجريبية</h2>
    <p>عشان تشوف الملخصات مليانة من أول يوم، حمّل <b>عائلة تجريبية</b> فيها 5 أفراد و3 سنوات. تنحفظ <b>منفصلة تمامًا</b> عن بياناتك، وتمسحها متى ما بغيت.</p>
    <div class="row">
      ${space === 'demo' ? '<button class="btn small" data-action="use-mine">رجوع لبياناتي</button>' : hasDemo() ? '<button class="btn small" data-action="use-demo">افتح العائلة التجريبية</button>' : '<button class="btn small" data-action="load-sample">حمّل العائلة التجريبية</button>'}
      ${hasDemo() ? '<button class="btn danger small" data-action="clear-demo">امسح التجريبية</button>' : ''}
    </div>
  </section>

  <section class="card guide">
    <h2>🗓️ مهام الأسبوع: ${esc(c.title)} (اليوم ${c.day} من ${c.list.length})</h2>
    <ol class="tasks">${c.list.map((t, i) => `<li class="${i === c.day - 1 ? 'now' : ''}"><label class="check"><input type="checkbox" data-task="${i}" ${c.done.includes(i) ? 'checked' : ''}> <span>${esc(t)}</span></label></li>`).join('')}</ol>
    ${c.trial ? '' : '<p class="hint">تتجدد المهام كل جمعة.</p>'}
    <a class="btn block" href="${esc(feedbackUrl())}" target="_blank" rel="noopener">💬 أرسل ملاحظتك</a>
    <p class="hint center">النسخة ${APP_VERSION}</p>
  </section>`;
}

/** بطاقة البيانات: بياناتك والعائلة التجريبية منفصلتين، مع التبديل والتحميل والمسح. */
function dataSpacesHtml() {
  const demo = hasDemo();
  return `<section class="card">
    <h2>🗂️ بياناتك والعائلة التجريبية</h2>
    <p class="hint">عندك مساحتين منفصلتين تمامًا: <b>بياناتك</b> الحقيقية، و<b>عائلة تجريبية</b> فيها 3 سنوات جاهزة عشان تجرب الملخصات. اللي تسويه في وحدة ما يأثر على الثانية. وكلها محفوظة في جوالك بس.</p>
    <div class="spaces">
      <div class="space-box ${space === 'mine' ? 'on' : ''}">
        <b>👤 بياناتي</b>
        <span class="hint">${space === 'mine' ? 'أنت فيها الحين' : 'محفوظة كما هي'}</span>
        ${space === 'mine' ? '' : '<button class="btn small" data-action="use-mine">الرجوع لبياناتي</button>'}
      </div>
      <div class="space-box ${space === 'demo' ? 'on' : ''}">
        <b>🧪 العائلة التجريبية</b>
        <span class="hint">${space === 'demo' ? 'أنت فيها الحين' : demo ? 'محمّلة ومحفوظة' : 'غير محمّلة'}</span>
        ${space === 'demo' ? '' : demo ? '<button class="btn small ghost" data-action="use-demo">افتحها</button>' : '<button class="btn small ghost" data-action="load-sample">حمّلها</button>'}
      </div>
    </div>
    <div class="row" style="margin-top:10px">
      ${demo ? '<button class="btn ghost small" data-action="load-sample">إعادة تحميل التجريبية من جديد</button><button class="btn danger small" data-action="clear-demo">مسح العائلة التجريبية</button>' : ''}
      ${space === 'mine' ? '<button class="btn danger small" data-action="reset">مسح بياناتي</button>' : ''}
    </div>
  </section>`;
}

/* --- الإعدادات --- */
function viewSettings() {
  return `
  <section class="card">
    <h2>الأفراد</h2>
    <div class="list">${db.members.map((m) => `<div class="list-row">
      ${avatar(m)}
      <input type="text" value="${esc(m.name)}" data-rename="member" data-id="${esc(m.id)}">
      <button class="btn danger small" data-action="del-member" data-id="${esc(m.id)}">حذف</button>
    </div>`).join('') || '<p class="empty">لا يوجد أفراد.</p>'}</div>
    <form class="row" data-form="add-member" style="margin-top:12px">
      <label>فرد جديد <input name="name" required placeholder="الاسم"></label>
      <button class="btn">إضافة</button>
    </form>
  </section>

  <section class="card">
    <h2>الأقسام والعناصر</h2>
    <div class="explain-box">
      <p><span class="badge muted">🏠 مشترك للعائلة</span> يُسجَّل مرة واحدة في اليوم للعائلة كلها (مثل الفعاليات والجو).</p>
      <p><span class="badge muted">👤 لكل الأفراد</span> يُسجَّل لكل فرد على حدة (مثل الصحة والنوم والهوايات).</p>
      <p><span class="badge muted">👤 خاص بفرد</span> يظهر لفرد واحد بس (مثل دراسة ولد معيّن).</p>
      <p>🎯 <b>الأهداف</b> للفعاليات والهوايات: تقدر تحدد هدف لعناصر الأقسام اللي تظهر في ملخص ${SUMMARIES.fun}.</p>
      <p>${SICK_BADGE} إذا سُجّلت أي قيمة في هذا العنصر لفرد، يُحسب ذلك اليوم <b>يوم مرض</b> له في ملخص المرض. مثل: الأعراض ونوع المرض وزيارة الطبيب. أما الأدوية والفيتامينات فليست علامة مرض.</p>
    </div>
    ${db.sections.map((s) => `
      <div class="list-row section-row">
        <input type="text" value="${esc(s.name)}" data-rename="section" data-id="${esc(s.id)}" style="font-weight:700">
        <span class="badge muted">${esc(scopeLabel(s))}</span>
        ${s.isDefault ? `<span class="badge muted">يظهر في: ${SUMMARIES[s.summary]}</span>` : `<label class="inline">يظهر في <select data-secsum="${esc(s.id)}">${Object.entries(SUMMARIES).map(([k, v]) => `<option value="${k}" ${s.summary === k ? 'selected' : ''}>${v}</option>`).join('')}</select></label>`}
        ${s.isDefault ? '' : `<button class="btn danger small" data-action="del-section" data-id="${esc(s.id)}">حذف القسم</button>`}
        <button class="btn ghost small" data-action="open-add-item" data-section="${esc(s.id)}">+ عنصر</button>
      </div>
      <div class="list nested">
        ${itemsOf(s.id).map((it) => `<div class="list-row">
          <input type="text" value="${esc(it.name)}" data-rename="item" data-id="${esc(it.id)}">
          <span class="badge muted">${TYPES[it.type]}${it.options.length ? ': ' + esc(it.options.join('، ')) : ''}</span>
          ${itemScopeLabel(it) ? `<span class="badge muted">${esc(itemScopeLabel(it))}</span>` : ''}
          ${s.scope === 'family' ? '' : `<div class="switches"><label class="switch"><input type="checkbox" data-flag="sickIndicator" data-id="${esc(it.id)}" ${it.sickIndicator ? 'checked' : ''}><span class="track"></span>🤒 علامة مرض</label></div>`}
          ${!canGoal(it) ? '' : `<button class="btn ghost small" data-action="open-goal" data-id="${esc(it.id)}">🎯 ${it.goal ? esc(goalText(it)) : 'حدد هدف'}</button>`}
          ${it.isDefault ? '' : `<button class="btn danger small" data-action="del-item" data-id="${esc(it.id)}">حذف</button>`}
        </div>`).join('') || '<p class="hint">لا توجد عناصر.</p>'}
      </div>`).join('')}
    <form class="add-section" data-form="add-section">
      <h3>➕ قسم جديد</h3>
      <p class="hint">أنت تحدد وش تتابع: رياضة، قراءة، دراسة، أكل صحي… وتختار لمين: لكل الأفراد، للعائلة كلها مرة وحدة، أو لفرد معيّن. لو تبي تحط له هدف 🎯، خله يظهر في ملخص ${SUMMARIES.fun}.</p>
      <div class="row">
        <label>اسم القسم <input name="name" required maxlength="60" placeholder="مثال: الرياضة"></label>
        <label>لمين؟ <select name="scope"><option value="member">👤 لكل الأفراد</option><option value="family">🏠 مرة للعائلة كلها</option>${db.members.length ? `<optgroup label="فرد معيّن">${db.members.map((m) => `<option value="m:${esc(m.id)}">👤 ${esc(m.name)} بس</option>`).join('')}</optgroup>` : ''}</select></label>
        <label>يظهر في ملخص <select name="summary">${Object.entries(SUMMARIES).map(([k, v]) => `<option value="${k}" ${k === 'general' ? 'selected' : ''}>${v}</option>`).join('')}</select></label>
      </div>
      <button class="btn block">إضافة القسم</button>
    </form>
  </section>

  <section class="card">
    <h2>🌓 المظهر</h2>
    <div class="seg" role="radiogroup" aria-label="المظهر">
      ${THEMES.map(([k, v]) => `<button data-action="set-theme" data-theme="${k}" role="radio" aria-checked="${themePref === k}" class="${themePref === k ? 'active' : ''}">${v}</button>`).join('')}
    </div>
    <p class="hint">«حسب الجهاز» يتبع إعداد جوالك تلقائيًا. وتقدر تبدّل بسرعة من زر ${effectiveTheme() === 'dark' ? '☀️' : '🌙'} أعلى الشاشة.</p>
  </section>

  <section class="card">
    <h2>🧪 مهام الأسبوع</h2>
    <p class="hint">النسخة <b>${APP_VERSION}</b> · ${esc(currentTasks().title)} · اليوم ${currentTasks().day} من ${currentTasks().list.length} · أنجزت ${currentTasks().done.length} مهمة</p>
    <div class="row" style="margin-top:8px">
      <a class="btn" href="${esc(feedbackUrl())}" target="_blank" rel="noopener">💬 أرسل ملاحظة</a>
      <button class="btn ghost" data-action="open-welcome">شاشة الترحيب</button>
      <button class="btn ghost" data-action="open-whatsnew">🆕 الجديد في التحديث</button>
    </div>
  </section>

  ${dataSpacesHtml()}`;
}

/* --- النوافذ --- */
function modal(inner) {
  $('#modal').innerHTML = `<div class="overlay" data-action="close-modal">${inner}</div>`;
  $('#modal input:not([type=checkbox]):not([type=radio]):not([type=hidden])')?.focus();
}
const closeModal = () => { $('#modal').innerHTML = ''; };
const cancelBtn = '<button type="button" class="btn ghost" data-action="close-modal">إلغاء</button>';

/* --- الهدف (المعيار) لكل عنصر --- */
const goalKindOf = (type) => (type === 'number' ? 'num' : type === 'timerange' ? 'hours' : type === 'text' ? null : 'week');
function goalText(it) {
  const g = it.goal; if (!g) return '';
  if (g.kind === 'week') return g.value === 1 ? 'مرة بالأسبوع على الأقل' : `${g.value} مرات بالأسبوع على الأقل`;
  if (g.kind === 'min') return `${g.value} أو أكثر`;
  if (g.kind === 'max') return `${g.value} أو أقل`;
  if (g.kind === 'hours') return `${g.value} ساعة أو أكثر`;
  return '';
}
/** حقول الهدف داخل نموذج — تظهر المناسبة لنوع العنصر فقط. */
function goalFieldsHtml(type, g) {
  const k = goalKindOf(type);
  return `<div class="option-box goal-box" data-goalbox>
    <b>🎯 الهدف (المعيار) — اختياري</b>
    <p class="hint">على أساسه يحسب الملخص: هل حققتوا الهدف؟ وكم مرة؟</p>
    <label data-goal="week" ${k === 'week' ? '' : 'hidden'}>عدد الأيام في الأسبوع
      <select name="goalWeek"><option value="">بدون هدف</option>${[1, 2, 3, 4, 5, 6, 7].map((n) => `<option value="${n}" ${g?.kind === 'week' && g.value === n ? 'selected' : ''}>${n === 7 ? 'كل يوم' : `${n} ${n === 1 ? 'يوم' : 'أيام'} أو أكثر`}</option>`).join('')}</select></label>
    <div class="row" data-goal="num" ${k === 'num' ? '' : 'hidden'}>
      <label>الشرط <select name="goalDir"><option value="min" ${g?.kind === 'max' ? '' : 'selected'}>يكون أو أكثر من</option><option value="max" ${g?.kind === 'max' ? 'selected' : ''}>يكون أو أقل من</option></select></label>
      <label>الرقم <input type="number" step="any" name="goalNum" value="${g && (g.kind === 'min' || g.kind === 'max') ? esc(g.value) : ''}" placeholder="مثال: 8"></label>
    </div>
    <label data-goal="hours" ${k === 'hours' ? '' : 'hidden'}>المدة على الأقل (بالساعات)
      <input type="number" step="0.5" min="0.5" max="16" name="goalHours" value="${g?.kind === 'hours' ? esc(g.value) : ''}" placeholder="مثال: 8"></label>
  </div>`;
}
function readGoal(f, type) {
  const k = goalKindOf(type);
  if (k === 'week') return cleanGoal({ type, goal: { kind: 'week', value: Number(f.get('goalWeek')) } });
  if (k === 'num') return f.get('goalNum') === '' ? null : cleanGoal({ type, goal: { kind: f.get('goalDir'), value: Number(f.get('goalNum')) } });
  if (k === 'hours') return f.get('goalHours') === '' ? null : cleanGoal({ type, goal: { kind: 'hours', value: Number(f.get('goalHours')) } });
  return null;
}
function openGoal(itemId) {
  const it = item(itemId);
  modal(`<form class="dialog" data-form="set-goal" role="dialog" aria-label="هدف العنصر">
    <h2>🎯 هدف «${esc(it.name)}»</h2>
    <input type="hidden" name="itemId" value="${esc(it.id)}">
    ${goalFieldsHtml(it.type, it.goal)}
    <div class="actions"><button class="btn">حفظ</button>${cancelBtn}</div>
  </form>`);
}

/**
 * قياس الهدف خلال الفترة: للعدد بالأسبوع نحسب الأسابيع اللي تحقق فيها،
 * وللأرقام والمدة نحسب الأيام المسجّلة اللي حققت الشرط.
 */
const weekStart = (iso) => addDays(iso, -((toDate(iso).getDay() + 1) % 7)); // الأسبوع يبدأ السبت
function goalProgress(it, owners, from, to) {
  const g = it.goal; if (!g) return null;
  const ids = new Set(owners);
  const end = !to || to > today() ? today() : to;
  const list = db.entries.filter((e) => e.itemId === it.id && ids.has(e.memberId) && (!from || e.date >= from) && e.date <= end && Analytics.isFilled(it, e.value));
  if (g.kind === 'week') {
    const start = from || list.reduce((mn, e) => (e.date < mn ? e.date : mn), end);
    const weeks = [];
    for (let w = weekStart(start); w <= end; w = addDays(w, 7)) weeks.push(w);
    const per = new Map();
    for (const e of list) { const k = `${e.memberId}|${weekStart(e.date)}`; if (!per.has(k)) per.set(k, new Set()); per.get(k).add(e.date); }
    const total = weeks.length * owners.length;
    const hit = owners.reduce((n, o) => n + weeks.filter((w) => (per.get(`${o}|${w}`)?.size || 0) >= g.value).length, 0);
    return { hit, total, unit: owners.length > 1 ? `(${weeks.length} أسبوع × ${owners.length} أفراد)` : weeks.length === 1 ? 'أسبوع' : 'أسابيع' };
  }
  const ok = (e) => (g.kind === 'min' ? Number(e.value) >= g.value : g.kind === 'max' ? Number(e.value) <= g.value : Analytics.rangeMinutes(e.value) >= g.value * 60);
  return { hit: list.filter(ok).length, total: list.length, unit: 'يوم مسجّل' };
}
function goalHtml(it, owners, from, to) {
  if (!canGoal(it)) return '';
  const p = goalProgress(it, owners, from, to); if (!p) return '';
  const pct = p.total ? Math.round((p.hit / p.total) * 100) : 0;
  return `<div class="goal"><span class="goal-t">🎯 ${esc(goalText(it))}</span>
    <span class="track"><i style="width:${pct}%" class="${pct >= 70 ? 'good' : pct >= 40 ? 'mid' : 'low'}"></i></span><b>${pct}%</b></div>
    <div class="hint">تحقق ${p.hit} من ${p.total} ${p.unit}</div>`;
}

/** «لمين؟» للعنصر: family = مرة للعائلة كلها، member = لكل الأفراد، m:<id> = لفرد واحد بس */
const scopeOptionsHtml = (sel) => `<option value="member" ${sel === 'member' ? 'selected' : ''}>👤 لكل الأفراد</option>
  <option value="family" ${sel === 'family' ? 'selected' : ''}>🏠 مرة للعائلة كلها</option>
  ${db.members.length ? `<optgroup label="فرد معيّن">${db.members.map((m) => `<option value="m:${esc(m.id)}" ${sel === `m:${m.id}` ? 'selected' : ''}>👤 ${esc(m.name)} بس</option>`).join('')}</optgroup>` : ''}`;
/** الأقسام اللي تناسب الاختيار: العائلة ← أقسام العائلة، الكل ← الأقسام العامة للأفراد، فرد ← أقسام الأفراد العامة + أقسامه الخاصة */
const sectionsForScope = (sc) => db.sections.filter((s) => (sc === 'family' ? s.scope === 'family'
  : sc === 'member' ? s.scope !== 'family' && !s.memberId
  : s.scope !== 'family' && sectionFor(s, sc.slice(2))));
function newItemSectionsHtml(sc, sel) {
  return sectionsForScope(sc).map((s) => `<option value="${esc(s.id)}" ${s.id === sel ? 'selected' : ''}>${esc(s.name)}${s.memberId ? ` — ${esc(scopeLabel(s))}` : ''}</option>`).join('');
}
function openAddItem(sectionId) {
  const sel = sectionId || memberSections()[0]?.id;
  const s0 = section(sel);
  const sc = s0?.scope === 'family' ? 'family' : s0?.memberId ? `m:${s0.memberId}` : 'member';
  modal(`<form class="dialog" data-form="add-item" role="dialog" aria-label="إضافة عنصر جديد">
    <h2>إضافة عنصر جديد</h2>
    <label>اسم العنصر <input name="name" required placeholder="مثال: الواجبات المدرسية"></label>
    <label>لمين؟ <select name="scope" id="newItemScope">${scopeOptionsHtml(sc)}</select></label>
    <label>القسم <select name="sectionId" id="newItemSection">${newItemSectionsHtml(sc, sel)}</select></label>
    <label>نوع القيمة <select name="type" id="newItemType">${Object.entries(TYPES).map(([k, v]) => `<option value="${k}">${v}</option>`).join('')}</select></label>
    <label id="optionsWrap" hidden>الخيارات (كل خيار في سطر — يمكن بدء الخيار بأيقونة) <textarea name="options" rows="4" placeholder="⚽ كرة قدم&#10;📚 قراءة&#10;🎨 رسم"></textarea></label>
    ${goalFieldsHtml('multi', null)}
    <p class="hint" id="noGoalHint">🎯 الأهداف للفعاليات والهوايات بس: أقسام ملخص ${SUMMARIES.fun}.</p>
    <div class="option-box" id="sickBox">
      <label class="switch"><input type="checkbox" name="sickIndicator"><span class="track"></span>🤒 علامة مرض</label>
      <p class="hint">فعّلها فقط إذا كان وجود قيمة في هذا العنصر يعني أن الفرد مريض ذلك اليوم (مثل: الأعراض). لا تفعّلها للأدوية أو الفيتامينات.</p>
    </div>
    <div class="actions"><button class="btn">إضافة</button>${cancelBtn}</div>
  </form>`);
  syncNewItemGoal();
}
/** نافذة العنصر الجديد: نوري حقول الهدف المناسبة، وبس لأقسام الفعاليات والهوايات */
function syncNewItemGoal() {
  const type = $('#newItemType')?.value; if (!type) return;
  const fun = sectionCanGoal(section($('#newItemSection').value));
  const k = fun ? goalKindOf(type) : null;
  $('[data-goalbox]').hidden = !k;
  document.querySelectorAll('[data-goal]').forEach((el) => { el.hidden = el.dataset.goal !== k; });
  $('#noGoalHint').hidden = fun || !goalKindOf(type);
  $('#sickBox').hidden = $('#newItemScope').value === 'family'; // علامة المرض للأفراد بس
}

function openAddOption(itemId) {
  const it = item(itemId);
  modal(`<form class="dialog" data-form="add-option" role="dialog" aria-label="إضافة خيار">
    <h2>إضافة خيار إلى «${esc(it.name)}»</h2>
    <input type="hidden" name="itemId" value="${esc(it.id)}">
    <label>الخيار الجديد <input name="name" required maxlength="60" placeholder="مثال: 🧴 فيتامين ب12"></label>
    <p class="hint">يمكنك بدء الخيار بأيقونة. سيُحدَّد مباشرة لهذا اليوم ويظهر في الملخص مثل باقي الخيارات.</p>
    <div class="actions"><button class="btn">إضافة</button>${cancelBtn}</div>
  </form>`);
}

const canShareFiles = () => {
  try { return !!(navigator.canShare && navigator.canShare({ files: [new File(['{}'], 'x.json', { type: 'application/json' })] })); } catch (e) { return false; }
};

/** بطاقات الأمان في تبويب المشاركة: النسخة التلقائية، والبيانات التالفة المحفوظة على جنب، وحالة الحماية */
function safetyCardsHtml() {
  const fmt = (iso) => { try { return new Date(iso).toLocaleString('ar-SA-u-nu-latn', { dateStyle: 'medium', timeStyle: 'short' }); } catch (e) { return iso.slice(0, 16).replace('T', ' '); } };
  const snap = readSnapshot();
  let broken = null; try { broken = JSON.parse(localStorage.getItem(BROKEN_KEY)); } catch (e) { /* تجاهل */ }
  const why = { import: 'قبل «استبدال الكل»', reset: 'قبل «مسح بياناتي»' };
  return (snap ? `<div class="card safety">
    <h2>↩️ نسخة تلقائية</h2>
    <p class="hint">أخذناها ${why[snap.reason] || ''} · ${esc(fmt(snap.at))}</p>
    <div class="row"><button class="btn small" data-action="undo-restore">رجّع بياناتي مثل ما كانت</button><button class="btn danger small" data-action="undo-dismiss">احذف النسخة</button></div>
  </div>` : '')
  + (broken?.raw && !store.blocked ? `<div class="card safety">
    <h2>🧩 بيانات تالفة محفوظة على جنب</h2>
    <p class="hint">من ${esc(fmt(broken.at))}. نزّلها وأرسلها لنا لو تبغى نحاول نرجّعها.</p>
    <div class="row"><button class="btn small" data-action="dl-broken-old">⬇️ نزّلها</button><button class="btn danger small" data-action="broken-dismiss">احذفها</button></div>
  </div>` : '')
  + (space === 'mine' && persistState !== null ? `<p class="hint persist-note">${persistState
    ? '🔒 المتصفح ما راح يمسح بياناتك لحاله لو امتلأت مساحة الجوال.'
    : '⚠️ المتصفح ممكن يمسح بياناتك لحاله لو امتلأت مساحة الجوال. أضف التطبيق للشاشة الرئيسية، وخذ نسخة احتياطية بين فترة وفترة.'}</p>` : '');
}

function viewShare() {
  return `${safetyCardsHtml()}
  <div class="card">
    <h2>📤 تصدير / مشاركة</h2>
    <form data-form="export" class="stack-form">
      <div>
        <div class="section-title">الأفراد المشمولون</div>
        <div class="members-strip wrap">${db.members.map((m) => `<label class="chip check"><input type="checkbox" name="m" value="${esc(m.id)}" checked>${avatar(m, 'sm')}${esc(m.name)}</label>`).join('') || '<p class="muted">لا يوجد أفراد.</p>'}</div>
        <p class="hint">الفعاليات العائلية والجو تُضمَّن دائمًا لأنها مشتركة.</p>
      </div>
      <div class="row">
        <button class="btn" name="act" value="download">⬇️ تنزيل الملف</button>
        ${canShareFiles() ? '<button class="btn ghost" name="act" value="share">مشاركة</button>' : ''}
      </div>
    </form>
  </div>
  <div class="card">
    <h2>📥 استيراد</h2>
    <form data-form="import" class="stack-form">
      <label>ملف البيانات (JSON) <input type="file" name="file" accept=".json,application/json" required></label>
      <div class="members-strip wrap">
        <label class="chip check"><input type="radio" name="mode" value="merge" checked>دمج مع الحالية</label>
        <label class="chip check"><input type="radio" name="mode" value="replace">استبدال الكل</label>
      </div>
      <button class="btn block">استيراد</button>
    </form>
  </div>`;
}

/** بيانات التصدير: كل الأفراد، أو الأفراد المختارين بس */
function exportData(ids = null) {
  const keep = (id) => !ids || ids.has(id);
  return {
    app: 'family-tracker', version: 4, exportedAt: new Date().toISOString(),
    members: db.members.filter((m) => keep(m.id)),
    sections: db.sections,
    items: db.items,
    entries: db.entries.filter((e) => keep(e.memberId) || e.memberId === FAMILY),
  };
}
function downloadFile(name, text, type = 'application/json') {
  const a = document.createElement('a');
  a.href = URL.createObjectURL(new Blob([text], { type })); a.download = name;
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
}
/** نسخة احتياطية كاملة من اللي في الذاكرة الحين (تشتغل حتى لو الحفظ فاشل) */
function downloadBackup() {
  downloadFile(`family-tracker-${today()}.json`, JSON.stringify(exportData()));
  toast('نزّلنا نسخة احتياطية');
}

function doExport(f, submitter) {
  const ids = new Set(f.getAll('m'));
  if (!ids.size) { toast('اختر فردًا واحدًا على الأقل'); return; }
  const name = `family-tracker-${today()}.json`;
  const text = JSON.stringify(exportData(ids));
  if (submitter?.value === 'share') {
    navigator.share({ files: [new File([text], name, { type: 'application/json' })], title: 'بيانات سجل العائلة' }).catch(() => {});
    return;
  }
  downloadFile(name, text);
  toast('تم التصدير');
}

const mergeById = (a, b) => {
  const m = new Map(a.map((x) => [x.id, x]));
  for (const x of b || []) m.set(x.id, { ...m.get(x.id), ...x });
  return [...m.values()];
};

async function doImport(f) {
  const file = f.get('file');
  if (!file || !file.size) { toast('اختر ملفًا'); return; }
  if (file.size > MAX_IMPORT_BYTES) { toast('الملف كبير جدًا (الحد 25 ميجابايت)'); return; }
  let data;
  try { data = JSON.parse(await file.text()); } catch (e) { toast('الملف غير صالح'); return; }
  if (data?.app !== 'family-tracker' || !Array.isArray(data.members) || !Array.isArray(data.items) || !Array.isArray(data.entries)) {
    toast('هذا ليس ملف بيانات من سجل العائلة'); return;
  }
  try { data = sanitize(migrate(data)); } catch (e) { toast('الملف تالف، وما غيّرنا شي في بياناتك'); return; }
  const entries = data.entries;
  if (f.get('mode') === 'replace') {
    if (!data.members.length && !entries.length) { toast('الملف ما فيه بيانات، وما غيّرنا شي في بياناتك'); return; }
    if (!confirm('سيتم استبدال كل البيانات الحالية بمحتوى الملف. بناخذ نسخة تلقائية قبل، وتقدر ترجعها من تبويب «المشاركة». متابعة؟')) return;
    if (!protectBefore('import')) return;
    db = { ...data, currentMemberId: data.members[0]?.id || null };
  } else {
    db.members = mergeById(db.members, data.members);
    db.sections = mergeById(db.sections, data.sections);
    db.items = mergeById(db.items, data.items);
    const map = new Map(db.entries.map((e) => [entryKey(e), e]));
    for (const e of entries) map.set(entryKey(e), e);
    db.entries = [...map.values()];
    db = sanitize(db);
  }
  const ok = save(); closeModal(); render();
  if (ok) toast(`تم استيراد ${data.members.length} فرد و${entries.length} سجل`);
}

/* ---------- بيانات تجريبية: عائلة من 5 أفراد لمدة 3 سنوات ---------- */
function buildSample() {
  let seed = 20261123;
  const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  const pick = (a) => a[Math.floor(rnd() * a.length)];
  const between = (a, b) => a + rnd() * (b - a);
  const weighted = (pairs) => { const tot = pairs.reduce((n, p) => n + p[1], 0); let r = rnd() * tot; for (const [v, w] of pairs) { if ((r -= w) <= 0) return v; } return pairs[0][0]; };
  const hm = (min) => clock((Math.round(min / 5) * 5 + 1440) % 1440);
  const d = defaultData();

  const people = [
    { name: 'أنا', born: '1987-04-10', adult: 0.4, vit: [['🐟 أوميغا 3', 0.5]], hob: [['🏃 مشي وجري', 3], ['⚽ كرة قدم', 2], ['📚 قراءة', 2], ['🚴 دراجة', 1]] },
    { name: 'الزوجة', born: '1990-08-02', adult: 0.5, vit: [['☀️ فيتامين د', 0.75], ['🩸 حديد', 0.3]], hob: [['📚 قراءة', 3], ['🍳 طبخ', 3], ['🌱 زراعة', 2], ['🏃 مشي وجري', 2]] },
    { name: 'سارة', born: '2016-02-14', vit: [['💊 متعدد الفيتامينات', 0.4]], hob: [['🎨 رسم', 3], ['📚 قراءة', 2], ['🏊 سباحة', 2], ['🎮 ألعاب إلكترونية', 2], ['📖 حفظ قرآن', 2]] },
    { name: 'عمر', born: '2020-09-03', vit: [['💊 متعدد الفيتامينات', 0.3]], hob: [['⚽ كرة قدم', 3], ['🎮 ألعاب إلكترونية', 3], ['🚴 دراجة', 2], ['🧩 ألغاز وتركيب', 2]] },
    { name: 'ليان', born: '2023-05-20', vit: [['☀️ فيتامين د', 0.85]], hob: [['🧸 لعب حر', 4], ['🧩 ألغاز وتركيب', 1]] },
  ].map((p) => ({ ...p, id: uid() }));
  d.members = people.map(({ id, name }) => ({ id, name }));

  const KINDS = {
    'زكام': { len: [3, 6], fever: 0.3, sym: ['🤧 رشح', '🤧 عطاس', '😷 كحة'], meds: ['💊 خافض حرارة', '👃 بخاخ أنف'] },
    'إنفلونزا': { len: [5, 8], fever: 0.9, sym: ['🌡️ حرارة', '💪 ألم جسم', '😷 كحة', '🥱 إرهاق'], meds: ['💊 باراسيتامول', '💊 بروفين'] },
    'التهاب حلق': { len: [3, 6], fever: 0.6, sym: ['😣 ألم حلق', '🌡️ حرارة', '🤕 صداع'], meds: ['💉 مضاد حيوي', '🧂 غرغرة'] },
    'التهاب أذن': { len: [4, 7], fever: 0.6, kids: true, sym: ['👂 ألم أذن', '🌡️ حرارة'], meds: ['💧 قطرة أذن', '💉 مضاد حيوي'] },
    'نزلة معوية': { len: [2, 4], fever: 0.4, sym: ['💧 إسهال', '🤢 ترجيع', '😖 مغص'], meds: ['🥤 محلول جفاف'] },
    'حساسية': { len: [2, 5], fever: 0, sym: ['🤧 عطاس', '👁️ حكة عين', '😷 كحة'], meds: ['🌿 مضاد حساسية'] },
    'التهاب رئوي': { len: [8, 10], fever: 1, sym: ['🌡️ حرارة', '😮‍💨 ضيق تنفس', '😷 كحة'], meds: ['💉 مضاد حيوي', '🫁 بخاخ تنفس', '💊 خافض حرارة'] },
  };

  const DAYS = 365 * 3;
  const start = addDays(today(), -(DAYS - 1));
  const dates = Array.from({ length: DAYS }, (_, t) => addDays(start, t));
  const age = (p, iso) => (toDate(iso) - toDate(p.born)) / (365.25 * 86400000);
  const frailty = (p, iso) => { if (p.adult) return p.adult; const a = age(p, iso); return a < 1 ? 1.9 : a < 3 ? 1.6 : a < 6 ? 1.3 : 1.05; };
  const SEASON = [2.3, 2.1, 1.5, 1.0, 0.8, 0.5, 0.6, 0.5, 1.7, 1.3, 1.6, 2.2]; // شتاء + بداية الدراسة
  const out = new Map();
  const put = (memberId, date, itemId, value) => out.set(`${memberId}|${date}|${itemId}`, { memberId, date, itemId, value });
  const busyUntil = new Map(people.map((p) => [p.id, -1]));
  const queued = [];

  // سفر صيفي كل سنة (للعائلة كلها) في شهر يوليو — الكبار في إجازة أثناءه
  const travel = new Map(); // t -> وجهة
  const julyStarts = dates.map((x, i) => (x.slice(5) === '07-01' ? i : -1)).filter((i) => i >= 0);
  for (const st of julyStarts) {
    const s0 = st + Math.floor(rnd() * 15), len = 7 + Math.floor(rnd() * 4), where = pick(['أبها', 'الطائف', 'العلا', 'دبي', 'البحرين', 'إسطنبول']);
    for (let j = 0; j < len && s0 + j < DAYS; j++) travel.set(s0 + j, where);
  }
  // نوع اليوم لكل فرد: الكبار عمل/إجازة، الأطفال (من 4 سنوات) دراسة/إجازة، والجمعة والسبت ويكيند
  const leave = new Map(people.filter((p) => p.adult).map((p) => [p.id, new Set()]));
  for (const set of leave.values()) {
    for (let y = 0; y < 3; y++) { const st = Math.floor(rnd() * 330), len = 3 + Math.floor(rnd() * 4); for (let j = 0; j < len; j++) set.add(y * 365 + st + j); }
  }
  const dayTypeOf = (p, t) => {
    const dt = toDate(dates[t]); const wd = dt.getDay();
    if (wd === 5 || wd === 6) return '🛋️ ويكيند';
    if (p.adult) return leave.get(p.id).has(t) || travel.has(t) ? '🏖️ إجازة' : '💼 عمل';
    if (age(p, dates[t]) < 4) return null; // رضيع: لا عمل ولا دراسة
    const mo = dt.getMonth(), day = dt.getDate();
    const summer = (mo === 5 && day >= 15) || mo === 6 || (mo === 7 && day < 20);
    const midBreak = mo === 0 && day >= 14 && day <= 24;
    return summer || midBreak || travel.has(t) ? '🏖️ إجازة' : '🎒 دراسة';
  };

  const episode = (p, t, kName, secondary) => {
    const K = KINDS[kName];
    const len = Math.round(between(K.len[0], K.len[1]));
    busyUntil.set(p.id, t + len + 3);
    const visit = kName === 'التهاب رئوي' || rnd() < (p.adult ? 0.25 : 0.5);
    for (let j = 0; j < len && t + j < DAYS; j++) {
      const date = dates[t + j];
      if (j > 0 && j < len - 1 && rnd() < 0.12) continue; // يوم نُسي تسجيله
      const s = new Set([pick(K.sym)]); if (rnd() < 0.5) s.add(pick(K.sym));
      put(p.id, date, 'symptoms', [...s]);
      if (j === 0) put(p.id, date, 'illnessType', kName);
      if (j < len * 0.6 && rnd() < K.fever) put(p.id, date, 'bodyTemp', Math.max(37.6, Number((39.4 - j * 0.35 - rnd() * 0.8).toFixed(1))));
      if (rnd() < 0.6) put(p.id, date, 'meds', [pick(K.meds)]);
      if (visit && (j === 1 || (kName === 'التهاب رئوي' && j === 4))) put(p.id, date, 'clinicVisit', true);
      if (['💼 عمل', '🎒 دراسة'].includes(dayTypeOf(p, t + j)) && j < 3 && rnd() < 0.7) put(p.id, date, 'absent', true);
    }
    // العدوى تنتقل من الحالة الأولى فقط (بدون سلسلة لا نهائية)
    if (!secondary) for (const q of people) if (q !== p && rnd() < (q.adult ? 0.2 : 0.35)) queued.push({ t: t + 2 + Math.floor(rnd() * 3), p: q, k: kName });
  };

  const lian = people[4];
  const pneumoniaT = dates.findIndex((x, i) => i > 400 && x.slice(5, 7) === '01'); // التهاب رئوي لليان في شتاء السنة الثانية
  for (let t = 0; t < DAYS; t++) {
    const date = dates[t];
    const month = toDate(date).getMonth();
    for (const p of people) {
      if (date < p.born || busyUntil.get(p.id) >= t) continue;
      if (p === lian && t === pneumoniaT) { episode(p, t, 'التهاب رئوي'); continue; }
      if (p === people[3] && t === DAYS - 6) { episode(p, t, 'زكام'); continue; } // حالة حديثة ليظهر الشهر الحالي
      const q = queued.find((x) => x.p === p && x.t === t);
      if (q) { episode(p, t, KINDS[q.k].kids && p.adult ? 'زكام' : q.k === 'التهاب رئوي' ? 'زكام' : q.k, true); continue; }
      if (rnd() < 0.0085 * SEASON[month] * frailty(p, date)) {
        let k = pick(['زكام', 'زكام', 'إنفلونزا', 'التهاب حلق', 'التهاب أذن', 'نزلة معوية', 'حساسية']);
        if (KINDS[k].kids && p.adult) k = 'زكام';
        if (k === 'حساسية' && ![2, 3, 4].includes(month) && rnd() < 0.7) k = 'زكام';
        episode(p, t, k);
      }
    }
  }

  // يوم كل فرد: نوع اليوم، النوم (من–إلى)، الفيتامينات، الهوايات
  dates.forEach((date, t) => {
    const mo = toDate(date).getMonth();
    for (const p of people) {
      if (date < p.born) continue;
      const sick = out.has(`${p.id}|${date}|symptoms`);
      const a = age(p, date);
      const type = dayTypeOf(p, t);
      if (type && rnd() < 0.94) put(p.id, date, 'dayType', type);
      const busy = type === '💼 عمل' || type === '🎒 دراسة';
      if (rnd() < 0.8) {
        let bed, wake;
        if (p.adult) { bed = busy ? between(22 * 60 + 30, 23 * 60 + 45) : between(23 * 60 + 30, 25 * 60); wake = busy ? between(5 * 60 + 45, 6 * 60 + 30) : between(7 * 60 + 30, 9 * 60 + 30); }
        else if (a < 4) { bed = between(19 * 60 + 30, 20 * 60 + 45); wake = between(6 * 60 + 30, 7 * 60 + 45); }
        else { bed = busy ? between(20 * 60 + 30, 21 * 60 + 30) : between(21 * 60 + 30, 23 * 60); wake = busy ? between(6 * 60, 6 * 60 + 30) : between(8 * 60, 9 * 60 + 30); }
        if (sick) { bed -= 30; wake += 60; }
        put(p.id, date, 'sleep', { from: hm(bed), to: hm(wake) });
      }
      const vits = p.vit.filter(([, pr]) => rnd() < (p === lian && a > 1.5 ? pr * 0.35 : pr)).map(([v]) => v);
      if (sick && rnd() < 0.5) vits.push('🍊 فيتامين سي');
      if (vits.length) put(p.id, date, 'vitamins', vits);
      if (a >= 1.5) {
        const chance = sick ? 0.1 : busy ? 0.35 : 0.7;
        if (rnd() < chance) {
          const pool = p.hob.map(([h, w]) => [h, h === '🏊 سباحة' && mo >= 5 && mo <= 7 ? w * 3 : w]);
          const hs = new Set([weighted(pool)]); if (rnd() < 0.35) hs.add(weighted(pool));
          put(p.id, date, 'hobbies', [...hs]);
        }
      }
    }
  });

  // يوم العائلة (مشترك): الجو والفعاليات — سجل واحد في اليوم للعائلة كلها
  const AVG = [14, 17, 21, 26, 32, 35, 36, 36, 33, 27, 20, 15];
  const SKY = [
    ['❄️ بارد', '❄️ بارد', '🌤️ معتدل', '☀️ مشمس', '🌧️ ممطر'], ['❄️ بارد', '🌤️ معتدل', '☀️ مشمس', '🌧️ ممطر', '🌫️ غبار'], ['🌤️ معتدل', '☀️ مشمس', '🌫️ غبار', '🌧️ ممطر'],
    ['☀️ مشمس', '🌤️ معتدل', '🌫️ غبار', '🌧️ ممطر'], ['🔥 حار', '☀️ مشمس', '🌫️ غبار'], ['🔥 حار', '🔥 حار', '🌫️ غبار'], ['🔥 حار', '🔥 حار', '💧 رطب'], ['🔥 حار', '💧 رطب', '🌫️ غبار'],
    ['🔥 حار', '☀️ مشمس', '💧 رطب'], ['☀️ مشمس', '🌤️ معتدل', '🌫️ غبار'], ['🌤️ معتدل', '❄️ بارد', '🌧️ ممطر', '☀️ مشمس'], ['❄️ بارد', '❄️ بارد', '🌤️ معتدل', '🌧️ ممطر'],
  ];
  const EIDS = ['2024-04-10', '2024-06-16', '2025-03-30', '2025-06-06', '2026-03-20', '2026-05-27'];
  const kids = people.filter((p) => !p.adult);
  dates.forEach((date, t) => {
    const dt = toDate(date); const mo = dt.getMonth(); const wd = dt.getDay();
    if (rnd() < 0.88) {
      const w = pick(SKY[mo]);
      put(FAMILY, date, 'weather', w);
      put(FAMILY, date, 'airTemp', Math.round(AVG[mo] + between(-4, 4) + (w === '🌧️ ممطر' ? -3 : w === '🔥 حار' ? 2 : 0)));
    }
    const anySick = people.some((p) => out.has(`${p.id}|${date}|symptoms`));
    const k = anySick ? 0.5 : 1;
    const ev = new Set(); let note = '';
    const eid = EIDS.findIndex((e) => { const diff = Math.round((dt - toDate(e)) / 86400000); return diff >= 0 && diff < 3; });
    if (eid >= 0) { ev.add('🌙 عيد'); ev.add('🏠 زيارة الأهل'); if (date === EIDS[eid]) note = 'صلاة العيد ثم بيت الجد'; }
    if (travel.has(t)) { ev.add('✈️ سفر'); if (!travel.has(t - 1)) note = `رحلة إلى ${travel.get(t)}`; }
    else {
      if (wd === 5 && rnd() < 0.65 * k) { ev.add('🏠 زيارة الأهل'); if (!note && rnd() < 0.3) note = pick(['غداء الجمعة عند بيت الجد', 'عند بيت الخال', 'عند بيت العمة']); }
      if ((wd === 4 || wd === 6) && rnd() < 0.22 * k) { ev.add('🍽️ مطعم'); if (!note && rnd() < 0.4) note = pick(['مطعم إيطالي', 'مشويات', 'برجر', 'مطعم بحري']); }
      if ((wd === 5 || wd === 6) && (mo >= 10 || mo <= 2) && rnd() < 0.3 * k) { ev.add('🏞️ نزهة وبرّ'); if (!note && rnd() < 0.4) note = pick(['كشتة في البر', 'نزهة في الحديقة', 'شواء في الاستراحة']); }
      if (rnd() < 0.09 * k) ev.add('🛒 تسوق');
      if (rnd() < 0.05 * k) ev.add('👥 استقبال ضيوف');
      if ((wd === 5 || wd === 6) && rnd() < 0.06 * k) ev.add('🎡 ملاهي وترفيه');
      if (rnd() < 0.012) { ev.add('🎉 مناسبة'); note = pick(['زواج قريب', 'حفل تخرج', 'عقيقة']); }
    }
    const bday = kids.find((p) => p.born.slice(5) === date.slice(5) && date > p.born);
    if (bday) { ev.add('🎂 عيد ميلاد'); note = note || `عيد ميلاد ${bday.name}`; }
    if (ev.size) {
      put(FAMILY, date, 'familyEvent', [...ev]);
      // من غاب عن فعالية اليوم: المريض، وأحيانًا الأب بسبب العمل — مع ذكر السبب في الملاحظات
      if (!ev.has('✈️ سفر') && !ev.has('🌙 عيد')) {
        const away = [];
        const reasons = [];
        for (const p of people) {
          if (date < p.born) continue;
          if (out.has(`${p.id}|${date}|symptoms`) && rnd() < 0.7) { away.push(p.id); reasons.push(`${p.name} مريض${p.name === 'أنا' || p.name === 'عمر' ? '' : 'ة'}`); }
          else if (p === people[0] && rnd() < 0.08) { away.push(p.id); reasons.push('أنا عندي عمل'); }
          else if (p === people[2] && rnd() < 0.05) { away.push(p.id); reasons.push('سارة عندها مذاكرة'); }
        }
        away.splice(2); reasons.splice(2); // فعالية العائلة لا يغيب عنها أكثر من فردين
        if (away.length) { put(FAMILY, date, 'eventAbsent', away); note = [note, `غياب: ${reasons.join('، ')}`].filter(Boolean).join(' — '); }
      }
    }
    if (note) put(FAMILY, date, 'eventNote', note);
  });

  // مثال لقسم أضافه المستخدم بنفسه: «الرياضة» بهدف 3 أيام بالأسبوع، يظهر في ملخص الفعاليات والهوايات
  const sport = { id: uid(), name: 'الرياضة', scope: 'member', summary: 'fun', isDefault: false };
  d.sections.push(sport);
  const workout = { id: uid(), sectionId: sport.id, name: 'تمرين اليوم', type: 'multi', options: ['🏃 مشي', '🏋️ نادي', '🚴 دراجة', '🏊 سباحة'], sickIndicator: false, goal: { kind: 'week', value: 3 }, isDefault: false };
  d.items.push(workout);
  dates.forEach((date) => {
    for (const p of people) {
      if (date < p.born || age(p, date) < 5 || out.has(`${p.id}|${date}|symptoms`)) continue;
      if (rnd() < (p.adult ? 0.4 : 0.3)) put(p.id, date, workout.id, [pick(p.adult ? ['🏃 مشي', '🏋️ نادي', '🚴 دراجة'] : ['🚴 دراجة', '🏊 سباحة', '🏃 مشي'])]);
    }
  });

  d.entries = [...out.values()];
  d.currentMemberId = people[0].id;
  return d;
}

/** تحميل العائلة التجريبية في مساحتها الخاصة — بياناتك الشخصية ما تتأثر أبدًا. */
function loadSample() {
  if (space === 'mine') save();
  space = 'demo';
  try { localStorage.setItem(SPACE_KEY, 'demo'); } catch (e) { /* تجاهل */ }
  db = buildSample(); store.blocked = null; store.lastRaw = null; // مساحة التجربة تنكتب من جديد عمدًا
  ui.mode = 'month'; ui.month = today().slice(0, 7); ui.sumMember = 'all'; ui.date = today();
  save({ force: true }); render(); toTop(); toast('حمّلنا عائلة تجريبية من 5 أفراد لـ 3 سنوات — بياناتك محفوظة لحالها');
}

/* ---------- الأحداث ---------- */
function toast(msg) {
  const t = $('#toast'); t.textContent = msg; t.hidden = false;
  clearTimeout(toast._t); toast._t = setTimeout(() => { t.hidden = true; }, 2600);
}

// الضغط على خيار مختار مسبقًا (اختيار واحد) يلغي اختياره
document.addEventListener('pointerdown', (ev) => {
  const r = ev.target.closest('form[data-form=entry] label.chip.check')?.querySelector('input[type=radio]');
  if (r) r.dataset.was = r.checked ? '1' : '';
}, true);

document.addEventListener('click', (ev) => {
  const radio = ev.target.closest('form[data-form=entry] label.chip.check')?.querySelector('input[type=radio]');
  if (radio && radio.dataset.was === '1') {
    ev.preventDefault(); radio.checked = false; radio.dataset.was = '';
    radio.dispatchEvent(new Event('change', { bubbles: true }));
    return;
  }
  const tab = ev.target.closest('[data-tab]');
  if (tab) { ui.tab = tab.dataset.tab; render(); $('#view').scrollTop = 0; return; }
  const el = ev.target.closest('[data-action]');
  if (!el || el.disabled) return;
  const { action, id } = el.dataset;
  if (action === 'close-modal' && ev.target !== el) return; // نقرة داخل النافذة
  switch (action) {
    case 'pick-member': db.currentMemberId = id; save(); render(); break;
    case 'goto-settings': ui.tab = 'settings'; render(); $('#view').scrollTop = 0; break;
    case 'day-step': { const n = addDays(ui.date, Number(el.dataset.dir)); if (n <= today()) ui.date = n; render(); break; }
    case 'day-today': ui.date = today(); render(); break;
    case 'sum-member': ui.sumMember = id; render(); break;
    case 'view': ui.view = el.dataset.view; render(); break;
    case 'toggle-tester': ui.testerOpen = !el.parentElement.open; break; // نترك المتصفح يفتح/يقفل البطاقة
    case 'open-welcome': openWelcome(); break;
    case 'welcome-start': closeModal(); break;
    case 'close-modal-btn': closeModal(); break;
    case 'whatsnew-backup': closeModal(); ui.tab = 'share'; render(); toTop(); break;
    case 'week-start': closeModal(); ui.tab = 'entry'; ui.testerOpen = true; render(); toTop(); break;
    case 'whatsnew-guide': closeModal(); ui.tab = 'guide'; render(); toTop(); break;
    case 'open-whatsnew': openWhatsNew(); break;
    case 'toggle-theme': toggleTheme(); keepScroll(render); break;
    case 'set-theme': setTheme(el.dataset.theme); keepScroll(render); break;
    case 'hide-tip': ui.tipHidden = true; keepScroll(render); break;
    case 'welcome-sample': closeModal(); loadSample(); break;
    case 'add-option': openAddOption(id); break;
    case 'open-goal': openGoal(id); break;
    case 'tr-start': case 'tr-step': case 'tr-clear': {
      const it = item(id); const owner = ownerOf(it);
      let v = entryFor(owner, ui.date, id)?.value;
      if (action === 'tr-start') v = { from: '22:00', to: '06:00' };
      else if (action === 'tr-clear') v = '';
      else {
        const dir = Number(el.dataset.dir); const [h, m] = v[el.dataset.part].split(':').map(Number);
        let t = h * 60 + m + (el.dataset.unit === 'h' ? dir * 60 : dir * 5);
        t = ((t % 1440) + 1440) % 1440;
        v = { ...v, [el.dataset.part]: clock(t) };
      }
      setEntry(owner, ui.date, id, v); save(); keepScroll(render);
      break;
    }
    case 'open-add-item': openAddItem(el.dataset.section); break;
    case 'close-modal': closeModal(); break;
    case 'open-day': ui.date = el.dataset.date; render(); toTop(); break;
    case 'open-entry':
      ui.date = el.dataset.date; ui.tab = 'entry';
      if (el.dataset.member) db.currentMemberId = el.dataset.member;
      render(); toTop();
      break;
    case 'mode':
      if (el.dataset.mode === 'year' && ui.mode === 'month') ui.year = Number(ui.month.slice(0, 4));
      if (el.dataset.mode === 'month' && ui.mode === 'year') ui.month = ui.year === Number(today().slice(0, 4)) ? today().slice(0, 7) : `${ui.year}-12`;
      ui.mode = el.dataset.mode; ui.showAllPeriods = false; ui.showAllEvents = false; render();
      break;
    case 'step': {
      const dir = Number(el.dataset.dir);
      if (ui.mode === 'month') ui.month = shiftMonth(ui.month, dir); else ui.year += dir;
      ui.showAllPeriods = false; ui.showAllEvents = false; render();
      break;
    }
    case 'goto-month': ui.mode = 'month'; ui.month = el.dataset.month; ui.showAllPeriods = false; ui.showAllEvents = false; render(); break;
    case 'toggle-periods': ui.showAllPeriods = !ui.showAllPeriods; render(); break;
    case 'toggle-events': ui.showAllEvents = !ui.showAllEvents; render(); break;
    case 'load-sample': loadSample(); break;
    case 'use-demo': switchSpace('demo'); break;
    case 'use-mine': switchSpace('mine'); break;
    case 'backup-now': downloadBackup(); break;
    case 'retry-save': if (save()) toast('انحفظ ✓'); break;
    case 'dl-broken': {
      let raw = null;
      try { raw = localStorage.getItem(spaceKey()) || JSON.parse(localStorage.getItem(BROKEN_KEY))?.raw || null; } catch (e) { /* تجاهل */ }
      if (raw) downloadFile(`family-tracker-broken-${today()}.txt`, raw, 'text/plain'); else toast('ما لقينا البيانات التالفة');
      break;
    }
    case 'start-fresh': {
      let kept = false;
      try { kept = !!JSON.parse(localStorage.getItem(BROKEN_KEY))?.raw; } catch (e) { /* تجاهل */ }
      const msg = kept
        ? 'نبدأ من جديد؟ البيانات التالفة تبقى محفوظة على جنب، وتقدر تنزّلها بعدين من تبويب «المشاركة».'
        : 'ما قدرنا نحفظ نسخة من البيانات التالفة، فبننزّلها لك ملف قبل ما نبدأ من جديد. موافق؟';
      if (!confirm(msg)) break;
      if (!kept) { try { const raw = localStorage.getItem(spaceKey()); if (raw) downloadFile(`family-tracker-broken-${today()}.txt`, raw, 'text/plain'); } catch (e) { /* تجاهل */ } }
      store.blocked = null;
      if (save({ force: true })) { toast('بدأنا من جديد ✓'); render(); }
      break;
    }
    case 'undo-restore':
      if (confirm('نرجّع بياناتك مثل ما كانت قبل آخر استبدال أو مسح؟ أي شي سجّلته بعدها بيروح.')) restoreSnapshot();
      break;
    case 'undo-dismiss':
      if (confirm('نحذف النسخة التلقائية؟ بعدها ما تقدر ترجع لها.')) { try { localStorage.removeItem(UNDO_KEY); } catch (e) { /* تجاهل */ } render(); }
      break;
    case 'dl-broken-old': {
      try { const b = JSON.parse(localStorage.getItem(BROKEN_KEY)); if (b?.raw) downloadFile(`family-tracker-broken-${b.at.slice(0, 10)}.txt`, b.raw, 'text/plain'); } catch (e) { toast('ما لقينا البيانات التالفة'); }
      break;
    }
    case 'broken-dismiss':
      if (confirm('نحذف نسخة البيانات التالفة نهائيًا؟')) { try { localStorage.removeItem(BROKEN_KEY); } catch (e) { /* تجاهل */ } render(); }
      break;
    case 'clear-demo':
      if (confirm('مسح العائلة التجريبية؟ بياناتك الشخصية ما راح تتأثر.')) clearDemo();
      break;
    case 'reset':
      if (confirm('مسح كل بياناتك الشخصية (الأفراد والعناصر والسجلات)؟ بناخذ نسخة تلقائية قبل، وتقدر ترجعها من تبويب «المشاركة». العائلة التجريبية ما تتأثر.') && protectBefore('reset')) {
        db = defaultData(); if (save()) toast('انمسحت بياناتك. تقدر ترجعها من تبويب «المشاركة»'); render();
      }
      break;
    case 'del-member': {
      const m = member(id);
      if (confirm(`حذف "${m.name}" وكل سجلاته؟`)) {
        db.members = db.members.filter((x) => x.id !== id); db.entries = db.entries.filter((e) => e.memberId !== id);
        db.sections.forEach((s) => { if (s.memberId === id) delete s.memberId; }); // أقسامه الخاصة ترجع لكل الأفراد
        db.items.forEach((i) => { if (i.memberId === id) delete i.memberId; }); // وعناصره الخاصة كذلك
        save(); render();
      }
      break;
    }
    case 'del-item': {
      const it = item(id); const n = db.entries.filter((e) => e.itemId === id).length;
      if (confirm(`حذف العنصر "${it.name}"${n ? ` و${n} سجل مرتبط به` : ''}؟`)) { db.items = db.items.filter((x) => x.id !== id); db.entries = db.entries.filter((e) => e.itemId !== id); save(); render(); }
      break;
    }
    case 'del-section': {
      const s = section(id); const ids = new Set(itemsOf(id).map((i) => i.id));
      if (confirm(`حذف القسم "${s.name}" مع ${ids.size} عنصر وكل سجلاتها؟`)) {
        db.sections = db.sections.filter((x) => x.id !== id); db.items = db.items.filter((i) => !ids.has(i.id)); db.entries = db.entries.filter((e) => !ids.has(e.itemId)); save(); render();
      }
      break;
    }
  }
});

document.addEventListener('submit', (ev) => {
  const form = ev.target; const kind = form.dataset.form; if (!kind) return;
  ev.preventDefault();
  const f = new FormData(form);
  if (kind === 'export') { doExport(f, ev.submitter); return; }
  if (kind === 'import') { doImport(f); return; }
  if (kind === 'entry') return; // الحفظ تلقائي
  if (kind === 'set-goal') {
    const it = item(f.get('itemId')); if (!it) return;
    it.goal = readGoal(f, it.type); save(); closeModal(); keepScroll(render);
    toast(it.goal ? `🎯 الهدف: ${goalText(it)}` : 'انشال الهدف');
    return;
  }
  if (kind === 'add-option') {
    const it = item(f.get('itemId')); const name = cleanStr(f.get('name'), 60); if (!it || !name) return;
    if (!it.options.includes(name)) it.options.push(name);
    const owner = ownerOf(it); const cur = entryFor(owner, ui.date, it.id)?.value;
    setEntry(owner, ui.date, it.id, it.type === 'multi' ? [...new Set([...(cur || []), name])] : name);
    save(); closeModal(); keepScroll(render); toast(`تمت إضافة «${name}»`);
    return;
  }
  if (kind === 'add-member') {
    const name = f.get('name').trim(); if (!name) return;
    const m = { id: uid(), name }; db.members.push(m);
    if (!db.currentMemberId) db.currentMemberId = m.id;
    const ok = save(); render();
    if (ok) toast(db.members.length === 1 ? `أهلاً ${name} 👋 أضف باقي عائلتك من الإعدادات` : `تمت إضافة ${name}`);
  } else if (kind === 'add-section') {
    const name = f.get('name').trim(); if (!name) return;
    const sc = String(f.get('scope') || ''); const only = sc.startsWith('m:') && member(sc.slice(2)) ? sc.slice(2) : null;
    const sec = { id: uid(), name, scope: sc === 'family' ? 'family' : 'member', summary: Object.hasOwn(SUMMARIES, f.get('summary')) ? f.get('summary') : 'general', isDefault: false, ...(only ? { memberId: only } : {}) };
    db.sections.push(sec); save(); render();
    toast(`انضاف قسم «${name}» — أضف أول عنصر فيه`); openAddItem(sec.id);
  } else if (kind === 'add-item') {
    const name = f.get('name').trim(); if (!name) return;
    const type = f.get('type');
    const options = type === 'select' || type === 'multi' ? String(f.get('options') || '').split('\n').map((s) => s.trim()).filter(Boolean) : [];
    if ((type === 'select' || type === 'multi') && !options.length) { toast('أضف خيارًا واحدًا على الأقل'); return; }
    const sc = String(f.get('scope') || 'member');
    const sec = sectionsForScope(sc.startsWith('m:') && member(sc.slice(2)) ? sc : sc === 'family' ? 'family' : 'member').find((x) => x.id === f.get('sectionId'));
    if (!sec) { toast('اختر القسم'); return; }
    const only = sc.startsWith('m:') && !sec.memberId ? sc.slice(2) : null; // في قسم خاص بفرد، العنصر أصلاً له بس
    db.items.push({ id: uid(), sectionId: sec.id, name, type, options, sickIndicator: sec.scope !== 'family' && f.get('sickIndicator') === 'on', goal: sectionCanGoal(sec) ? readGoal(f, type) : null, isDefault: false, ...(only ? { memberId: only } : {}) });
    save(); closeModal(); render(); toast(`تمت إضافة "${name}"`);
  }
});

document.addEventListener('change', (ev) => {
  const t = ev.target;
  const entryForm = t.closest('form[data-form=entry]');
  if (entryForm && t.name?.startsWith('f_')) {
    // حفظ تلقائي للعنصر الذي تغيّر فقط، لصاحبه الصحيح (العائلة أو الفرد المختار)
    const it = item(t.name.slice(2).replace(/_(from|to)$/, ''));
    if (!it) return;
    setEntry(ownerOf(it), ui.date, it.id, readField(entryForm, it)); save();
    if (it.sickIndicator) keepScroll(render);
    return;
  }
  if (t.id === 'entryDate') { ui.date = t.value || today(); render(); }
  else if (t.id === 'sumFrom' || t.id === 'sumTo') { ui[t.id === 'sumFrom' ? 'from' : 'to'] = t.value; ui.mode = 'custom'; render(); }
  else if (t.id === 'sumGap') { ui.gap = Number(t.value); render(); }
  else if (t.dataset.task !== undefined) {
    const st = testerState(); const i = Number(t.dataset.task); const c = currentTasks();
    const toggle = (arr) => (t.checked ? [...new Set([...arr, i])] : arr.filter((x) => x !== i));
    let done;
    if (c.trial) done = st.done = toggle(st.done);
    else { done = st.weekDone = toggle(c.done); st.weekId = c.week; }
    saveTester(st);
    const b = t.closest('details')?.querySelector('summary .badge'); if (b) b.textContent = `${done.length}/${c.list.length}`;
    if (t.checked) toast('أحسنت! ✓');
  }
  else if (t.id === 'newItemType') {
    $('#optionsWrap').hidden = !['select', 'multi'].includes(t.value);
    syncNewItemGoal();
  }
  else if (t.id === 'newItemSection') syncNewItemGoal();
  else if (t.id === 'newItemScope') { $('#newItemSection').innerHTML = newItemSectionsHtml(t.value, $('#newItemSection').value); syncNewItemGoal(); }
  else if (t.dataset.secsum) {
    const sec = section(t.dataset.secsum); sec.summary = t.value; save();
    toast(`«${sec.name}» صار يظهر في ملخص ${SUMMARIES[t.value]}`);
  }
  else if (t.dataset.flag) {
    item(t.dataset.id)[t.dataset.flag] = t.checked; save();
    toast(t.checked ? 'صار العنصر علامة مرض' : 'لم يعد العنصر علامة مرض');
  } else if (t.dataset.rename) {
    const name = t.value.trim(); const coll = { member: db.members, section: db.sections, item: db.items }[t.dataset.rename];
    const obj = coll.find((x) => x.id === t.dataset.id);
    if (name) { obj.name = name; save(); render(); toast('تم التعديل'); } else t.value = obj.name;
  }
});

document.addEventListener('keydown', (ev) => { if (ev.key === 'Escape') closeModal(); });

/* لو نزلت نسخة أحدث، نعيد فتح الصفحة على رابط جديد (?v=) عشان المتصفح ما يستخدم الملفات القديمة المحفوظة عنده */
function checkForUpdate() {
  fetch(`version.json?t=${Date.now()}`, { cache: 'no-store' }).then((r) => (r.ok ? r.json() : null)).then((j) => {
    const v = j && typeof j.version === 'string' ? j.version : null;
    if (!v || v === APP_VERSION) return;
    try { if (sessionStorage.getItem('family-tracker-reloaded') === v) return; sessionStorage.setItem('family-tracker-reloaded', v); } catch (e) { /* تجاهل */ }
    location.replace(`${location.pathname}?v=${encodeURIComponent(v.replace(/^v/, ''))}${location.hash}`);
  }).catch(() => { /* بدون نت: نكمل بالنسخة الحالية */ });
}
checkForUpdate();
document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') checkForUpdate(); });

// أول فتح: نبدأ عدّاد أيام التجربة ونعرض شاشة الترحيب مرة وحدة
(() => {
  const st = testerState();
  if (!st.started) st.started = today();
  const first = !st.seen; st.seen = true; saveTester(st);
  let seenVersion = null;
  try { seenVersion = localStorage.getItem(SEEN_VERSION_KEY); localStorage.setItem(SEEN_VERSION_KEY, APP_VERSION); } catch (e) { /* تجاهل */ }
  render();
  let seenWeek = null;
  try { seenWeek = localStorage.getItem(WEEK_SEEN_KEY); } catch (e) { /* تجاهل */ }
  const newWeek = !currentTasks().trial && seenWeek !== String(weekInfo().week);
  if (first) { openWelcome(); markWeekSeen(); }
  else if (seenVersion !== APP_VERSION) { openWhatsNew(); markWeekSeen(); }
  else if (newWeek) { openWeekNotice(); markWeekSeen(); }
})();
