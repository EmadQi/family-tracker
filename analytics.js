/*
 * محرك التحليلات الصحية — دوال نقية بلا أي اعتماد على الواجهة.
 * لا يوجد أي اسم عنصر ثابت هنا: اليوم المرضي يُحدَّد بالعناصر التي فيها sickIndicator = true.
 * itemStats يلخّص كل العناصر (الأنشطة) أيًا كان نوعها، بدون أسماء ثابتة.
 * يعمل في المتصفح (window.Analytics) وفي Node (module.exports) للاختبار.
 */
(function (root) {
  'use strict';

  /** هل القيمة المسجّلة تُعتبر "قيمة موجودة"؟ (للتبديل نعم/لا: فقط "نعم" تُحتسب) */
  function isFilled(item, value) {
    if (value === null || value === undefined) return false;
    if (item.type === 'boolean') return value === true;
    if (item.type === 'multi' || item.type === 'members') return Array.isArray(value) && value.length > 0;
    if (item.type === 'timerange') return !!(value && /^\d{2}:\d{2}$/.test(value.from) && /^\d{2}:\d{2}$/.test(value.to));
    if (item.type === 'number') return String(value).trim() !== '' && !isNaN(Number(value));
    return String(value).trim() !== '';
  }

  function dayNum(date) {
    const [y, m, d] = date.split('-').map(Number);
    return Math.round(Date.UTC(y, m - 1, d) / 86400000);
  }

  const inRange = (date, from, to) => (!from || date >= from) && (!to || date <= to);
  const filterRange = (days, from, to) => days.filter((d) => inRange(d, from, to));

  function indicatorMap(data) {
    return new Map(data.items.filter((i) => i.sickIndicator).map((i) => [i.id, i]));
  }

  /** فهرس: لكل فرد مصفوفة مرتبة بكل أيامه المرضية (كل التاريخ). */
  function sickDaysByMember(data) {
    const ind = indicatorMap(data);
    const sets = new Map();
    for (const e of data.entries) {
      const item = ind.get(e.itemId);
      if (!item || !isFilled(item, e.value)) continue;
      if (!sets.has(e.memberId)) sets.set(e.memberId, new Set());
      sets.get(e.memberId).add(e.date);
    }
    const out = new Map();
    for (const [id, s] of sets) out.set(id, [...s].sort());
    return out;
  }

  /** الأيام المرضية لفرد ضمن نطاق. */
  function sickDays(data, memberId, from, to) {
    return filterRange(sickDaysByMember(data).get(memberId) || [], from, to);
  }

  /** العناصر التي جعلت اليوم مرضيًا (للعرض). */
  function sickReasons(data, memberId, date) {
    const ind = indicatorMap(data);
    return data.entries
      .filter((e) => e.memberId === memberId && e.date === date && ind.has(e.itemId) && isFilled(ind.get(e.itemId), e.value))
      .map((e) => ({ item: ind.get(e.itemId), value: e.value }));
  }

  /**
   * فترات المرض: تجميع الأيام المرضية المتتالية أو المتقاربة.
   * gap = عدد الأيام غير المرضية المسموح بها داخل نفس الفترة (0 = متتالية فقط).
   */
  function sickPeriods(days, gap) {
    const g = Math.max(0, Number(gap) || 0);
    const periods = [];
    let cur = null;
    for (const d of days) {
      const n = dayNum(d);
      if (cur && n - cur.endNum <= g + 1) {
        cur.end = d; cur.endNum = n; cur.sickDays++;
      } else {
        cur = { start: d, end: d, startNum: n, endNum: n, sickDays: 1 };
        periods.push(cur);
      }
    }
    return periods.map((p) => ({ start: p.start, end: p.end, sickDays: p.sickDays, length: p.endNum - p.startNum + 1 }));
  }

  /** الفترات (محسوبة على كامل التاريخ) التي تتقاطع مع النطاق — فلا تُقطع فترة عند حدود الشهر. */
  function periodsInRange(allDays, from, to, gap) {
    return sickPeriods(allDays, gap).filter((p) => (!to || p.start <= to) && (!from || p.end >= from));
  }

  /** عدد الأيام المرضية لكل شهر YYYY-MM. */
  function countByMonth(days) {
    const m = new Map();
    for (const d of days) { const k = d.slice(0, 7); m.set(k, (m.get(k) || 0) + 1); }
    return m;
  }

  /** عدد الأيام المرضية لكل شهر (مجموع الأفراد المحددين)، مرتبة تنازليًا. */
  function sickMonths(data, memberIds, from, to, idx) {
    idx = idx || sickDaysByMember(data);
    const counts = new Map();
    for (const id of memberIds) {
      for (const [k, n] of countByMonth(filterRange(idx.get(id) || [], from, to))) counts.set(k, (counts.get(k) || 0) + n);
    }
    return [...counts.entries()]
      .map(([month, count]) => ({ month, count }))
      .sort((a, b) => b.count - a.count || a.month.localeCompare(b.month));
  }

  /** مقارنة الأفراد لفترة زمنية. */
  function compareMembers(data, members, from, to, gap, idx) {
    idx = idx || sickDaysByMember(data);
    return members.map((m) => {
      const all = idx.get(m.id) || [];
      const periods = periodsInRange(all, from, to, gap);
      return {
        member: m,
        sickDays: filterRange(all, from, to).length,
        periods: periods.length,
        longest: periods.reduce((mx, p) => Math.max(mx, p.length), 0),
      };
    });
  }

  const toMin = (hhmm) => { const [h, m] = hhmm.split(':').map(Number); return h * 60 + m; };
  /** مدة النوم بالدقائق من وقت إلى وقت (يتجاوز منتصف الليل تلقائيًا). */
  const rangeMinutes = (r) => { let d = toMin(r.to) - toMin(r.from); if (d <= 0) d += 1440; return d; };
  /** متوسط وقت على مدار الساعة (مثلًا 23:30 و 00:30 => 00:00) — يُحسب حول الساعة 12 ظهرًا. */
  const avgClock = (mins) => { const shifted = mins.map((m) => (m < 720 ? m + 1440 : m)); const a = Math.round(shifted.reduce((x, y) => x + y, 0) / shifted.length) % 1440; return a; };

  /**
   * ملخص أي عنصر حسب نوعه للأفراد والفترة المحددة.
   * boolean: عدد أيام "نعم" — number: المتوسط/الأدنى/الأعلى — select/multi/text: تكرار كل قيمة —
   * timerange: متوسط المدة ومتوسط وقت البداية والنهاية.
   */
  function itemStats(data, memberIds, from, to) {
    const ids = new Set(memberIds);
    const items = new Map(data.items.map((i) => [i.id, i]));
    const out = new Map();
    for (const e of data.entries) {
      const it = items.get(e.itemId);
      if (!it || !ids.has(e.memberId) || !inRange(e.date, from, to) || !isFilled(it, e.value)) continue;
      let s = out.get(it.id);
      if (!s) { s = { item: it, count: 0, sum: 0, min: Infinity, max: -Infinity, values: new Map(), starts: [], ends: [] }; out.set(it.id, s); }
      s.count++;
      if (it.type === 'number' || it.type === 'timerange') {
        const v = it.type === 'number' ? Number(e.value) : rangeMinutes(e.value);
        s.sum += v; s.min = Math.min(s.min, v); s.max = Math.max(s.max, v);
        if (it.type === 'timerange') { s.starts.push(toMin(e.value.from)); s.ends.push(toMin(e.value.to)); }
      } else if (it.type !== 'boolean') {
        const parts = it.type === 'multi' || it.type === 'members' ? e.value : it.type === 'text' ? String(e.value).split(/[،,]/).map((x) => x.trim()).filter(Boolean) : [String(e.value)];
        for (const v of parts) s.values.set(v, (s.values.get(v) || 0) + 1);
      }
    }
    for (const s of out.values()) {
      s.avg = s.item.type === 'number' || s.item.type === 'timerange' ? s.sum / s.count : null;
      if (s.item.type === 'timerange') { s.avgStart = avgClock(s.starts); s.avgEnd = avgClock(s.ends); }
      s.top = [...s.values.entries()].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0])).map(([value, n]) => ({ value, n }));
      delete s.starts; delete s.ends;
    }
    return out;
  }

  const api = {
    isFilled, dayNum, filterRange, sickDaysByMember, sickDays, sickReasons,
    sickPeriods, periodsInRange, countByMonth, sickMonths, compareMembers, itemStats, rangeMinutes,
  };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.Analytics = api;
})(typeof window !== 'undefined' ? window : globalThis);
