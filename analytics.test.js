// تشغيل: node analytics.test.js  — أو افتح tests.html في المتصفح
(function () {
const isNode = typeof require === 'function' && typeof window === 'undefined';
const A = isNode ? require('./analytics.js') : window.Analytics;
const assert = isNode ? require('assert') : {
  ok(v, msg) { if (!v) throw new Error(msg || 'assert.ok failed'); },
  strictEqual(a, b) { if (a !== b) throw new Error(`expected ${b}, got ${a}`); },
  deepStrictEqual(a, b) { const x = JSON.stringify(a), y = JSON.stringify(b); if (x !== y) throw new Error(`expected ${y}\n got ${x}`); },
};

const data = {
  members: [{ id: 'm1', name: 'أ' }, { id: 'm2', name: 'ب' }],
  items: [
    { id: 'symptoms', type: 'text', sickIndicator: true },
    { id: 'clinicVisit', type: 'boolean', sickIndicator: true },
    { id: 'meds', type: 'text', sickIndicator: true },
    { id: 'sleep', type: 'number', sickIndicator: false },
    { id: 'notes', type: 'text', sickIndicator: false },
  ],
  entries: [
    { memberId: 'm1', date: '2026-01-01', itemId: 'symptoms', value: 'كحة' },
    { memberId: 'm1', date: '2026-01-02', itemId: 'clinicVisit', value: true },
    { memberId: 'm1', date: '2026-01-04', itemId: 'meds', value: 'بروفين' },     // مؤشر مرض
    { memberId: 'm1', date: '2026-01-10', itemId: 'clinicVisit', value: false }, // "لا" لا تُحتسب
    { memberId: 'm1', date: '2026-01-11', itemId: 'sleep', value: 8 },          // ليس مؤشر مرض
    { memberId: 'm1', date: '2026-01-12', itemId: 'symptoms', value: '   ' },   // فارغ
    { memberId: 'm1', date: '2026-01-13', itemId: 'notes', value: 'خاص' },      // ليس مؤشر
    { memberId: 'm2', date: '2026-02-05', itemId: 'symptoms', value: 'صداع' },
  ],
};

// اليوم المرضي — الحساسية لا تؤثر على التحليل
assert.deepStrictEqual(A.sickDays(data, 'm1'), ['2026-01-01', '2026-01-02', '2026-01-04']);
assert.deepStrictEqual(A.sickDays(data, 'm1', '2026-01-02', '2026-01-03'), ['2026-01-02']);

// الفترات
const d = A.sickDays(data, 'm1');
assert.strictEqual(A.sickPeriods(d, 0).length, 2);
assert.deepStrictEqual(A.sickPeriods(d, 1), [{ start: '2026-01-01', end: '2026-01-04', sickDays: 3, length: 4 }]);

// فترة تعبر حدود الشهر لا تُقطع
const cross = ['2026-01-30', '2026-01-31', '2026-02-01', '2026-02-02'];
assert.deepStrictEqual(A.periodsInRange(cross, '2026-02-01', '2026-02-28', 1), [{ start: '2026-01-30', end: '2026-02-02', sickDays: 4, length: 4 }]);
assert.deepStrictEqual(Object.fromEntries(A.countByMonth(cross)), { '2026-01': 2, '2026-02': 2 });

// الأشهر والمقارنة
assert.deepStrictEqual(A.sickMonths(data, ['m1', 'm2']), [{ month: '2026-01', count: 3 }, { month: '2026-02', count: 1 }]);
const cmp = A.compareMembers(data, data.members, null, null, 1);
assert.deepStrictEqual(cmp.map((c) => [c.sickDays, c.periods, c.longest]), [[3, 1, 4], [1, 1, 1]]);

// معيار القبول: عنصر مخصص جديد + مؤشر مرض => يدخل التحليل بلا أي تعديل كود
data.items.push({ id: 'temp_x7', type: 'number', sickIndicator: true });
data.entries.push({ memberId: 'm2', date: '2026-02-20', itemId: 'temp_x7', value: 38.5 });
assert.deepStrictEqual(A.sickDays(data, 'm2'), ['2026-02-05', '2026-02-20']);
data.items.find((i) => i.id === 'temp_x7').sickIndicator = false;
assert.deepStrictEqual(A.sickDays(data, 'm2'), ['2026-02-05']);

// ملخص الأنشطة: كل عنصر حسب نوعه
const st = A.itemStats(data, ['m1', 'm2'], '2026-01-01', '2026-01-31');
assert.strictEqual(st.get('clinicVisit').count, 1);           // "لا" لا تُحتسب
assert.strictEqual(st.get('sleep').avg, 8);
assert.strictEqual(st.get('symptoms').count, 1);              // الفارغ لا يُحتسب، وفبراير خارج الفترة
assert.deepStrictEqual(st.get('symptoms').top, [{ value: 'كحة', n: 1 }]);
assert.ok(!st.has('temp_x7'));
assert.strictEqual(A.itemStats(data, ['m2'], null, null).get('symptoms').count, 1);

// أنواع جديدة: اختيار متعدد ووقت من–إلى
const d2 = {
  items: [{ id: 'hob', type: 'multi' }, { id: 'sl', type: 'timerange' }],
  entries: [
    { memberId: 'm1', date: '2026-03-01', itemId: 'hob', value: ['⚽ كرة قدم', '📚 قراءة'] },
    { memberId: 'm1', date: '2026-03-02', itemId: 'hob', value: ['⚽ كرة قدم'] },
    { memberId: 'm1', date: '2026-03-03', itemId: 'hob', value: [] },
    { memberId: 'm1', date: '2026-03-01', itemId: 'sl', value: { from: '23:00', to: '07:00' } },
    { memberId: 'm1', date: '2026-03-02', itemId: 'sl', value: { from: '01:00', to: '07:00' } },
  ],
};
const st2 = A.itemStats(d2, ['m1'], null, null);
assert.deepStrictEqual(st2.get('hob').top, [{ value: '⚽ كرة قدم', n: 2 }, { value: '📚 قراءة', n: 1 }]);
assert.strictEqual(st2.get('hob').count, 2);                 // القائمة الفارغة لا تُحتسب
assert.strictEqual(st2.get('sl').avg, 420);                   // (8 ساعات + 6 ساعات) / 2 = 7 ساعات
assert.strictEqual(st2.get('sl').avgStart, 0);                // متوسط 23:00 و 01:00 = 00:00
assert.strictEqual(A.rangeMinutes({ from: '22:30', to: '06:00' }), 450);

console.log('✓ كل اختبارات التحليلات نجحت');
if (!isNode) document.getElementById('out').textContent = '✓ كل اختبارات التحليلات نجحت';
})();
