package io.github.emadqi.familytracker.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.YearMonth

/**
 * أرقام الملخصات الثلاثة (المرض، الفعاليات والهوايات، النوم واليوميات) بنفس حسابات viewSummary في app.js.
 * بدون أي واجهة: الشاشة (ui/SummaryScreen.kt) تعرضها بس، و SummariesTest يقارنها بنتائج النسخة القديمة.
 */
object Summaries {
    enum class Mode { MONTH, YEAR, ALL, CUSTOM }

    /** الفترة المختارة: شهر (YYYY-MM) أو سنة أو كل الفترة أو من/إلى. */
    data class Pick(val mode: Mode, val month: String, val year: Int, val from: String? = null, val to: String? = null) {
        val range: Pair<String?, String?> get() = when (mode) {
            Mode.MONTH -> "$month-01" to monthEnd(month)
            Mode.YEAR -> "$year-01-01" to "$year-12-31"
            Mode.CUSTOM -> from to to
            Mode.ALL -> null to null
        }
    }

    fun shiftMonth(ym: String, n: Int): String = YearMonth.parse(ym).plusMonths(n.toLong()).toString()
    fun monthEnd(ym: String): String = YearMonth.parse(ym).atEndOfMonth().toString()

    /** الأشهر اللي تطلع في رسم «شهريًا» (trendMonths). */
    fun trendMonths(p: Pick, d: FamilyData, today: LocalDate): List<String> {
        when (p.mode) {
            Mode.MONTH -> return (0 until 12).map { shiftMonth(p.month, it - 11) }
            Mode.YEAR -> return (1..12).map { "${p.year}-${it.toString().padStart(2, '0')}" }
            else -> {}
        }
        val t = today.toString()
        val a: String; val b: String
        if (p.mode == Mode.CUSTOM) { a = (p.from ?: t).take(7); b = (p.to ?: t).take(7) }
        else { a = (d.entries.minOfOrNull { it.date }?.let { minOf(it, t) } ?: t).take(7); b = t.take(7) }
        val out = ArrayList<String>()
        var m = a
        while (m <= b && out.size < 120) { out += m; m = shiftMonth(m, 1) }
        return out
    }

    private fun isFamilyItem(d: FamilyData, it: Item) = d.sections.firstOrNull { s -> s.id == it.sectionId }?.scope == "family"

    // ---------- ملخص المرض ----------
    data class MemberPeriod(val member: Member, val period: Analytics.Period, val reasons: List<String>)

    class Illness(
        /** أيام التقويم اللي فيها أحد مريض (3 أفراد بنفس اليوم = يوم واحد). */
        val calDays: Int,
        /** مجموع أيام كل الأفراد. */
        val totalDays: Int,
        val sickMembers: List<Member>,
        /** الأحدث أول. */
        val periods: List<MemberPeriod>,
        val longest: Int,
        /** للشهري: أيام الشهر اللي قبله. */
        val prevDays: Int?,
        val topMonths: List<Analytics.MonthCount>,
        /** لكل شهر في الرسم: أيام كل فرد بترتيب scope. */
        val trend: List<Pair<String, List<Int>>>,
        val compare: List<Analytics.Compare>,
        /** للشهري: لكل يوم في الشهر، مين كان مريض. */
        val calendar: Map<String, List<Member>>,
        val indicators: List<Item>,
    )

    fun illness(d: FamilyData, scope: List<Member>, p: Pick, gap: Int, today: LocalDate): Illness {
        val (from, to) = p.range
        val idx = Analytics.sickDaysByMember(d)
        fun all(m: Member) = idx[m.id].orEmpty()
        fun daysOf(f: String?, t: String?): Int { val s = HashSet<String>(); scope.forEach { m -> s.addAll(Analytics.filterRange(all(m), f, t)) }; return s.size }
        val reasons = reasonIdx(d)
        val periods = scope.flatMap { m ->
            Analytics.periodsInRange(all(m), from, to, gap).map { per ->
                val why = LinkedHashSet<String>()
                var day = LocalDate.parse(per.start)
                val end = LocalDate.parse(per.end)
                while (!day.isAfter(end)) { reasons["${m.id}|$day"]?.let(why::addAll); day = day.plusDays(1) }
                MemberPeriod(m, per, why.toList())
            }
        }.sortedByDescending { it.period.start }
        val monthCounts = scope.map { Analytics.countByMonth(all(it)) }
        val calendar = LinkedHashMap<String, List<Member>>()
        if (p.mode == Mode.MONTH) {
            val sets = scope.map { it to all(it).toHashSet() }
            var day = LocalDate.parse("${p.month}-01")
            while (day.toString().startsWith(p.month)) {
                calendar[day.toString()] = sets.filter { day.toString() in it.second }.map { it.first }
                day = day.plusDays(1)
            }
        }
        return Illness(
            calDays = daysOf(from, to),
            totalDays = scope.sumOf { Analytics.filterRange(all(it), from, to).size },
            sickMembers = scope.filter { Analytics.filterRange(all(it), from, to).isNotEmpty() },
            periods = periods,
            longest = periods.maxOfOrNull { it.period.length } ?: 0,
            prevDays = if (p.mode == Mode.MONTH) shiftMonth(p.month, -1).let { pm -> daysOf("$pm-01", monthEnd(pm)) } else null,
            topMonths = Analytics.sickMonths(idx, scope.map { it.id }, from, to),
            trend = trendMonths(p, d, today).map { ym -> ym to monthCounts.map { it[ym] ?: 0 } },
            compare = Analytics.compareMembers(idx, d.members, from, to, gap).sortedByDescending { it.sickDays },
            calendar = calendar,
            indicators = d.items.filter { it.sickIndicator },
        )
    }

    /** ليش اليوم يوم مرض: لقوائم الاختيار القيمة نفسها (مثل إنفلونزا)، ولغيرها اسم العنصر (buildReasonIdx). */
    private fun reasonIdx(d: FamilyData): Map<String, Set<String>> {
        val ind = d.items.filter { it.sickIndicator }.associateBy { it.id }
        val r = HashMap<String, LinkedHashSet<String>>()
        for (e in d.entries) {
            val it = ind[e.itemId] ?: continue
            if (!Analytics.isFilled(it, e.value)) continue
            val s = r.getOrPut("${e.memberId}|${e.date}") { LinkedHashSet() }
            when (it.type) {
                "select" -> s += (e.value as JsonPrimitive).content
                "multi" -> (e.value as JsonArray).forEach { v -> s += (v as JsonPrimitive).content }
                else -> s += it.name
            }
        }
        return r
    }

    // ---------- ملخص الفعاليات والهوايات ----------
    class Attendance(val member: Member, val total: Int, val missed: Int) { val came get() = total - missed }
    class Event(val date: String, val values: List<String>, val absent: List<String>, val note: String?)

    class Fun(
        val totalEvents: Int,
        /** الأحدث أول. */
        val events: List<Event>,
        val topEvent: String?,
        val topHobby: String?,
        val eventTypes: List<Analytics.Count>,
        val attendance: List<Attendance>,
        val trend: List<Pair<String, Int>>,
        val memberHobbies: List<Pair<Member, Analytics.Stats?>>,
        val hobbies: Analytics.Stats?,
        /** للشهري: فعاليات كل يوم. */
        val calendar: Map<String, List<String>>,
    )

    private fun strings(v: kotlinx.serialization.json.JsonElement?): List<String> =
        (v as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()

    fun fun_(d: FamilyData, scope: List<Member>, p: Pick, today: LocalDate): Fun {
        val (from, to) = p.range
        fun inR(x: String) = (from == null || x >= from) && (to == null || x <= to)
        val famEv = d.entries.filter { it.memberId == FAMILY && it.itemId == "familyEvent" && strings(it.value).isNotEmpty() }
        val byDate = famEv.associate { it.date to strings(it.value) }
        val notes = d.entries.filter { it.memberId == FAMILY && it.itemId == "eventNote" }.associate { it.date to (it.value as? JsonPrimitive)?.content }
        val absent = d.entries.filter { it.memberId == FAMILY && it.itemId == "eventAbsent" }.associate { it.date to strings(it.value) }
        val events = famEv.filter { inR(it.date) }.sortedByDescending { it.date }
            .map { Event(it.date, strings(it.value), absent[it.date].orEmpty(), notes[it.date]) }
        val monthly = HashMap<String, Int>()
        for ((day, v) in byDate) monthly.merge(day.take(7), v.size, Int::plus)
        val evStats = Analytics.itemStats(d, listOf(FAMILY), from, to)["familyEvent"]
        val hobStats = Analytics.itemStats(d, scope.map { it.id }, from, to)["hobbies"]
        return Fun(
            totalEvents = events.sumOf { it.values.size },
            events = events,
            topEvent = evStats?.top?.firstOrNull()?.value,
            topHobby = hobStats?.top?.firstOrNull()?.value,
            eventTypes = evStats?.top.orEmpty(),
            attendance = scope.map { m -> Attendance(m, events.size, events.count { m.id in it.absent }) },
            trend = trendMonths(p, d, today).map { it to (monthly[it] ?: 0) },
            memberHobbies = scope.map { m -> m to Analytics.itemStats(d, listOf(m.id), from, to)["hobbies"] },
            hobbies = hobStats,
            calendar = if (p.mode == Mode.MONTH) byDate.filterKeys { it.startsWith(p.month) } else emptyMap(),
        )
    }

    // ---------- تفاصيل الأقسام (activitiesHtml) ----------
    class Cell(val item: Item, val stats: Analytics.Stats?, val family: Boolean, val spark: List<Pair<String, Double>>)
    class SectionCells(val section: Section, val cells: List<Cell>)

    /** قيمة شهرية لعنصر: للأرقام والأوقات المتوسط، ولغيرها عدد التسجيلات (monthlySeries). */
    fun monthlySeries(d: FamilyData, it: Item, owners: Collection<String>, months: List<String>): List<Double> {
        val ids = owners.toHashSet()
        val n = HashMap<String, Int>(); val sum = HashMap<String, Double>()
        val set = months.toHashSet()
        for (e in d.entries) {
            if (e.itemId != it.id || e.memberId !in ids) continue
            val m = e.date.take(7)
            if (m !in set || !Analytics.isFilled(it, e.value)) continue
            n.merge(m, 1, Int::plus)
            if (it.type == "number") sum.merge(m, Analytics.number(e.value), Double::plus)
            else if (it.type == "timerange") sum.merge(m, Analytics.rangeMinutes(e.value).toDouble(), Double::plus)
        }
        val avg = it.type == "number" || it.type == "timerange"
        return months.map { m -> val c = n[m] ?: 0; if (avg) (if (c > 0) (sum[m] ?: 0.0) / c else 0.0) else c.toDouble() }
    }

    fun activities(d: FamilyData, sections: List<Section>, scope: List<Member>, p: Pick, today: LocalDate, skip: Set<String> = emptySet()): List<SectionCells> {
        val (from, to) = p.range
        val owners = scope.map { it.id }
        val memberStats = Analytics.itemStats(d, owners, from, to)
        val familyStats = Analytics.itemStats(d, listOf(FAMILY), from, to)
        val months = trendMonths(p, d, today).takeLast(12)
        return sections.mapNotNull { sec ->
            if (sec.memberId != null && sec.memberId !in owners) return@mapNotNull null
            val items = d.items.filter { it.sectionId == sec.id && it.id !in skip && (it.memberId == null || it.memberId in owners) }
            if (items.isEmpty()) return@mapNotNull null
            SectionCells(sec, items.map { it ->
                val fam = isFamilyItem(d, it)
                val own = if (fam) listOf(FAMILY) else owners
                Cell(it, (if (fam) familyStats else memberStats)[it.id], fam, months.zip(monthlySeries(d, it, own, months)))
            })
        }
    }

    /** العناصر اللي ملخص الفعاليات يعرضها بطريقته، فما تتكرر في التفاصيل. */
    val FUN_SKIP = setOf("familyEvent", "eventAbsent", "eventNote", "hobbies")
}
