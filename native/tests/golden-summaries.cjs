// يطلّع نتائج الملخصات من النسخة القديمة (analytics.js وحسابات viewSummary في app.js) على العائلة التجريبية،
// عشان SummariesTest يتأكد إن التطبيق الجديد يطلع نفس الأرقام بالضبط.
// التشغيل (من جذر المستودع): node native/tests/golden-summaries.cjs
// الناتج: native/app/src/test/resources/summaries.json.gz
'use strict';
const fs = require('fs');
const zlib = require('zlib');
const path = require('path');
const A = require('../../analytics.js');

const RES = path.join(__dirname, '../app/src/test/resources');
const db = JSON.parse(zlib.gunzipSync(fs.readFileSync(path.join(RES, 'demoClean.json.gz'))));
const TODAY = '2026-12-17'; // آخر يوم في الملف
const FAMILY = 'family';

// نفس الأدوات في app.js
const pad = (n) => String(n).padStart(2, '0');
const isoDate = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const shiftMonth = (ym, n) => { const [y, m] = ym.split('-').map(Number); const d = new Date(y, m - 1 + n, 1); return `${d.getFullYear()}-${pad(d.getMonth() + 1)}`; };
const monthEnd = (ym) => { const [y, m] = ym.split('-').map(Number); return isoDate(new Date(y, m, 0)); };
const addDays = (iso, n) => { const [y, m, d] = iso.split('-').map(Number); return isoDate(new Date(y, m - 1, d + n)); };
const section = (id) => db.sections.find((s) => s.id === id);
const isFamilyItem = (it) => section(it.sectionId)?.scope === 'family';
const itemsOf = (sectionId) => db.items.filter((i) => i.sectionId === sectionId);

function range(ui) {
  if (ui.mode === 'month') return { from: ui.month + '-01', to: monthEnd(ui.month) };
  if (ui.mode === 'year') return { from: `${ui.year}-01-01`, to: `${ui.year}-12-31` };
  if (ui.mode === 'custom') return { from: ui.from || null, to: ui.to || null };
  return { from: null, to: null };
}
function trendMonths(ui) {
  if (ui.mode === 'month') return Array.from({ length: 12 }, (_, i) => shiftMonth(ui.month, i - 11));
  if (ui.mode === 'year') return Array.from({ length: 12 }, (_, i) => `${ui.year}-${pad(i + 1)}`);
  let a, b;
  if (ui.mode === 'custom') { a = (ui.from || TODAY).slice(0, 7); b = (ui.to || TODAY).slice(0, 7); }
  else { a = db.entries.reduce((mn, e) => (e.date < mn ? e.date : mn), TODAY).slice(0, 7); b = TODAY.slice(0, 7); }
  const out = [];
  for (let m = a; m <= b && out.length < 120; m = shiftMonth(m, 1)) out.push(m);
  return out;
}
function buildReasonIdx() {
  const ind = new Map(db.items.filter((i) => i.sickIndicator).map((i) => [i.id, i]));
  const r = new Map();
  for (const e of db.entries) {
    const it = ind.get(e.itemId);
    if (!it || !A.isFilled(it, e.value)) continue;
    const k = `${e.memberId}|${e.date}`;
    if (!r.has(k)) r.set(k, new Set());
    if (it.type === 'select') r.get(k).add(e.value);
    else if (it.type === 'multi') e.value.forEach((v) => r.get(k).add(v));
    else r.get(k).add(it.name);
  }
  return r;
}
const stats = (s) => (s ? { count: s.count, avg: s.avg, min: s.count && isFinite(s.min) ? s.min : null, max: s.count && isFinite(s.max) ? s.max : null, avgStart: s.avgStart ?? null, avgEnd: s.avgEnd ?? null, top: s.top } : null);

function illness(ui, scope) {
  const { from, to } = range(ui);
  const idx = A.sickDaysByMember(db);
  const all = (m) => idx.get(m.id) || [];
  const daysOf = (f, t) => { const set = new Set(); scope.forEach((m) => A.filterRange(all(m), f, t).forEach((d) => set.add(d))); return set.size; };
  const reasons = buildReasonIdx();
  const periods = scope.flatMap((m) => A.periodsInRange(all(m), from, to, ui.gap).map((p) => ({ ...p, member: m.id })))
    .sort((a, b) => b.start.localeCompare(a.start))
    .map((p) => { const s = new Set(); for (let d = p.start; d <= p.end; d = addDays(d, 1)) (reasons.get(`${p.member}|${d}`) || []).forEach((x) => s.add(x)); return { ...p, reasons: [...s] }; });
  const monthCounts = scope.map((m) => A.countByMonth(all(m)));
  let calendar = null;
  if (ui.mode === 'month') {
    calendar = {};
    for (let d = ui.month + '-01'; d.startsWith(ui.month); d = addDays(d, 1)) calendar[d] = scope.filter((m) => all(m).includes(d)).map((m) => m.id);
  }
  const pm = shiftMonth(ui.month, -1);
  return {
    calDays: daysOf(from, to),
    totalDays: scope.reduce((n, m) => n + A.filterRange(all(m), from, to).length, 0),
    sickMembers: scope.filter((m) => A.filterRange(all(m), from, to).length).map((m) => m.id),
    periods, longest: periods.reduce((mx, p) => Math.max(mx, p.length), 0),
    prevDays: ui.mode === 'month' ? daysOf(pm + '-01', monthEnd(pm)) : null,
    topMonths: A.sickMonths(db, scope.map((m) => m.id), from, to, idx),
    trend: trendMonths(ui).map((ym) => [ym, monthCounts.map((c) => c.get(ym) || 0)]),
    compare: A.compareMembers(db, db.members, from, to, ui.gap, idx).sort((a, b) => b.sickDays - a.sickDays).map((c) => ({ member: c.member.id, sickDays: c.sickDays, periods: c.periods, longest: c.longest })),
    calendar,
  };
}

function fun(ui, scope) {
  const { from, to } = range(ui);
  const inR = (d) => (!from || d >= from) && (!to || d <= to);
  const famEv = db.entries.filter((e) => e.memberId === FAMILY && e.itemId === 'familyEvent' && Array.isArray(e.value) && e.value.length);
  const events = famEv.filter((e) => inR(e.date)).sort((a, b) => b.date.localeCompare(a.date));
  const byDate = new Map(famEv.map((e) => [e.date, e.value]));
  const notes = new Map(db.entries.filter((e) => e.memberId === FAMILY && e.itemId === 'eventNote').map((e) => [e.date, e.value]));
  const absent = new Map(db.entries.filter((e) => e.memberId === FAMILY && e.itemId === 'eventAbsent').map((e) => [e.date, e.value]));
  const evStats = A.itemStats(db, [FAMILY], from, to).get('familyEvent');
  const hobStats = A.itemStats(db, scope.map((m) => m.id), from, to).get('hobbies');
  const monthly = new Map();
  for (const [d, v] of byDate) monthly.set(d.slice(0, 7), (monthly.get(d.slice(0, 7)) || 0) + v.length);
  return {
    totalEvents: events.reduce((n, e) => n + e.value.length, 0),
    events: events.map((e) => ({ date: e.date, values: e.value, absent: absent.get(e.date) || [], note: notes.get(e.date) ?? null })),
    topEvent: evStats?.top[0]?.value ?? null,
    topHobby: hobStats?.top[0]?.value ?? null,
    eventTypes: evStats ? evStats.top : [],
    attendance: scope.map((m) => ({ member: m.id, total: events.length, missed: events.filter((e) => (absent.get(e.date) || []).includes(m.id)).length })),
    trend: trendMonths(ui).map((ym) => [ym, monthly.get(ym) || 0]),
    memberHobbies: scope.map((m) => [m.id, stats(A.itemStats(db, [m.id], from, to).get('hobbies'))]),
    hobbies: stats(hobStats),
    calendar: ui.mode === 'month' ? Object.fromEntries([...byDate].filter(([d]) => d.startsWith(ui.month))) : {},
  };
}

function monthlySeries(it, owners, months) {
  const ids = new Set(owners); const acc = new Map(months.map((m) => [m, { n: 0, sum: 0 }]));
  for (const e of db.entries) {
    if (e.itemId !== it.id || !ids.has(e.memberId)) continue;
    const a = acc.get(e.date.slice(0, 7)); if (!a || !A.isFilled(it, e.value)) continue;
    a.n++; if (it.type === 'number') a.sum += Number(e.value); else if (it.type === 'timerange') a.sum += A.rangeMinutes(e.value);
  }
  const avg = it.type === 'number' || it.type === 'timerange';
  return months.map((m) => { const a = acc.get(m); return avg ? (a.n ? a.sum / a.n : 0) : a.n; });
}

function activities(ui, scope, summary, skip = new Set()) {
  const { from, to } = range(ui);
  const owners = scope.map((m) => m.id);
  const memberStats = A.itemStats(db, owners, from, to);
  const familyStats = A.itemStats(db, [FAMILY], from, to);
  const months = trendMonths(ui).slice(-12);
  return db.sections.filter((x) => x.summary === summary).map((sec) => {
    if (sec.memberId && !owners.includes(sec.memberId)) return null;
    const items = itemsOf(sec.id).filter((i) => !skip.has(i.id) && (!i.memberId || owners.includes(i.memberId)));
    if (!items.length) return null;
    return { section: sec.id, cells: items.map((it) => {
      const fam = isFamilyItem(it);
      return { item: it.id, family: fam, stats: stats((fam ? familyStats : memberStats).get(it.id)), spark: monthlySeries(it, fam ? [FAMILY] : owners, months) };
    }) };
  }).filter(Boolean);
}

const picks = [
  { mode: 'month', month: '2026-12', year: 2026, gap: 1 },
  { mode: 'month', month: '2026-01', year: 2026, gap: 1 },
  { mode: 'month', month: '2025-07', year: 2025, gap: 0 },
  { mode: 'month', month: '2024-02', year: 2024, gap: 3 },
  { mode: 'year', month: '2025-12', year: 2025, gap: 1 },
  { mode: 'year', month: '2024-12', year: 2024, gap: 7 },
  { mode: 'all', month: '2026-12', year: 2026, gap: 1 },
  { mode: 'custom', month: '2026-12', year: 2026, from: '2025-10-15', to: '2026-02-10', gap: 2 },
];
const scopes = [['all', db.members], ...db.members.map((m) => [m.id, [m]])];
const out = [];
for (const ui of picks) for (const [sid, scope] of scopes) {
  out.push({ pick: ui, scope: sid,
    illness: illness(ui, scope), fun: fun(ui, scope),
    actIllness: activities(ui, scope, 'illness'),
    actFun: activities(ui, scope, 'fun', new Set(['familyEvent', 'eventAbsent', 'eventNote', 'hobbies'])),
    actGeneral: activities(ui, scope, 'general') });
}
fs.writeFileSync(path.join(RES, 'summaries.json.gz'), zlib.gzipSync(JSON.stringify({ today: TODAY, cases: out })));
console.log(`✓ ${out.length} حالة في summaries.json.gz`);
