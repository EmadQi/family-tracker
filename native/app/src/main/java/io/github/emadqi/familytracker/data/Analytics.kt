package io.github.emadqi.familytracker.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * حسابات analytics.js بنفس السلوك بالضبط (AnalyticsTest يقارنها بنتائج النسخة القديمة).
 */
object Analytics {
    private val TIME = Regex("^\\d{2}:\\d{2}$")

    /** هل القيمة معبّاة؟ (isFilled في analytics.js) */
    fun isFilled(item: Item, v: JsonElement?): Boolean {
        if (v == null || v is JsonNull) return false
        return when (item.type) {
            "boolean" -> v is JsonPrimitive && !v.isString && v.booleanOrNull == true
            "multi", "members" -> v is JsonArray && v.isNotEmpty()
            "timerange" -> v is JsonObject && (v["from"] as? JsonPrimitive)?.content?.let { TIME.matches(it) } == true &&
                (v["to"] as? JsonPrimitive)?.content?.let { TIME.matches(it) } == true
            "number" -> v is JsonPrimitive && (if (v.isString) v.content.trim().let { it.isNotEmpty() && it.toDoubleOrNull() != null } else v.doubleOrNull != null)
            else -> v is JsonPrimitive && v.content.trim().isNotEmpty()
        }
    }

    /** دقائق النوم من {from, to}، ولو الاستيقاظ قبل النوم فهو اليوم اللي بعده (rangeMinutes). */
    fun rangeMinutes(from: String, to: String): Int {
        fun m(t: String) = t.substring(0, 2).toInt() * 60 + t.substring(3, 5).toInt()
        var d = m(to) - m(from)
        if (d <= 0) d += 24 * 60
        return d
    }

    /** هل هذا اليوم يوم مرض للفرد؟ (أي عنصر «علامة مرض» معبّى) */
    fun isSick(d: FamilyData, memberId: String, date: String): Boolean {
        val ind = d.items.filter { it.sickIndicator }.associateBy { it.id }
        return d.entries.any { it.memberId == memberId && it.date == date && ind[it.itemId]?.let { i -> isFilled(i, it.value) } == true }
    }

    /** أيام المرض للفرد (لعلامة آخر السجلات). */
    fun sickDays(d: FamilyData, memberId: String): Set<String> {
        val ind = d.items.filter { it.sickIndicator }.associateBy { it.id }
        return d.entries.filter { it.memberId == memberId && ind[it.itemId]?.let { i -> isFilled(i, it.value) } == true }.map { it.date }.toSet()
    }

    // ---------- الملخصات (المرحلة 3) ----------

    data class Period(val start: String, val end: String, val sickDays: Int, val length: Int)
    data class MonthCount(val month: String, val count: Int)
    data class Compare(val member: Member, val sickDays: Int, val periods: Int, val longest: Int)
    data class Count(val value: String, val n: Int)

    /** ملخص عنصر واحد (itemStats): للأرقام والأوقات المتوسط، ولغيرها تكرار كل قيمة. */
    class Stats(val item: Item) {
        var count = 0; internal set
        var sum = 0.0; internal set
        var min = Double.POSITIVE_INFINITY; internal set
        var max = Double.NEGATIVE_INFINITY; internal set
        /** المتوسط للأرقام، والمدة بالدقائق للأوقات. */
        var avg: Double? = null; internal set
        var avgStart: Int? = null; internal set
        var avgEnd: Int? = null; internal set
        var top: List<Count> = emptyList(); internal set
        internal val values = LinkedHashMap<String, Int>()
        internal val starts = ArrayList<Int>()
        internal val ends = ArrayList<Int>()
    }

    /** ترتيب الكلمات عند التعادل (مثل localeCompare). */
    private val collator: java.text.Collator = java.text.Collator.getInstance(java.util.Locale.ROOT)
    val byCount: Comparator<Count> = Comparator { a, b -> if (a.n != b.n) b.n - a.n else collator.compare(a.value, b.value) }

    fun dayNum(date: String): Long = java.time.LocalDate.parse(date).toEpochDay()

    private fun inRange(date: String, from: String?, to: String?) = (from == null || date >= from) && (to == null || date <= to)
    fun filterRange(days: List<String>, from: String?, to: String?) = days.filter { inRange(it, from, to) }

    /** لكل فرد كل أيام مرضه مرتبة (كل التاريخ). */
    fun sickDaysByMember(d: FamilyData): Map<String, List<String>> {
        val ind = d.items.filter { it.sickIndicator }.associateBy { it.id }
        val sets = LinkedHashMap<String, MutableSet<String>>()
        for (e in d.entries) {
            val item = ind[e.itemId] ?: continue
            if (!isFilled(item, e.value)) continue
            sets.getOrPut(e.memberId) { HashSet() }.add(e.date)
        }
        return sets.mapValues { it.value.sorted() }
    }

    /** فترات المرض: أيام متتالية، أو بينها gap يوم بدون مرض أو أقل. */
    fun sickPeriods(days: List<String>, gap: Int): List<Period> {
        val g = maxOf(0, gap)
        val out = ArrayList<Period>()
        var start = ""; var end = ""; var startN = 0L; var endN = 0L; var n = 0
        for (day in days) {
            val num = dayNum(day)
            if (n > 0 && num - endN <= g + 1) { end = day; endN = num; n++ }
            else {
                if (n > 0) out += Period(start, end, n, (endN - startN + 1).toInt())
                start = day; end = day; startN = num; endN = num; n = 1
            }
        }
        if (n > 0) out += Period(start, end, n, (endN - startN + 1).toInt())
        return out
    }

    /** الفترات (من كل التاريخ) اللي تلمس النطاق، فما تنقطع فترة عند حدود الشهر. */
    fun periodsInRange(all: List<String>, from: String?, to: String?, gap: Int) =
        sickPeriods(all, gap).filter { (to == null || it.start <= to) && (from == null || it.end >= from) }

    fun countByMonth(days: List<String>): Map<String, Int> {
        val m = LinkedHashMap<String, Int>()
        for (d in days) m.merge(d.substring(0, 7), 1, Int::plus)
        return m
    }

    /** أيام المرض لكل شهر (مجموع الأفراد)، الأكثر أول. */
    fun sickMonths(idx: Map<String, List<String>>, memberIds: List<String>, from: String?, to: String?): List<MonthCount> {
        val counts = LinkedHashMap<String, Int>()
        for (id in memberIds) for ((k, n) in countByMonth(filterRange(idx[id].orEmpty(), from, to))) counts.merge(k, n, Int::plus)
        return counts.map { MonthCount(it.key, it.value) }.sortedWith(compareByDescending<MonthCount> { it.count }.thenBy { it.month })
    }

    fun compareMembers(idx: Map<String, List<String>>, members: List<Member>, from: String?, to: String?, gap: Int) = members.map { m ->
        val all = idx[m.id].orEmpty()
        val periods = periodsInRange(all, from, to, gap)
        Compare(m, filterRange(all, from, to).size, periods.size, periods.maxOfOrNull { it.length } ?: 0)
    }

    private fun toMin(t: String) = t.substring(0, 2).toInt() * 60 + t.substring(3, 5).toInt()
    private fun str(v: JsonElement): String = (v as JsonPrimitive).content
    fun rangeMinutes(v: JsonElement): Int { val o = v as JsonObject; return rangeMinutes(str(o["from"]!!), str(o["to"]!!)) }

    /** متوسط وقت على مدار الساعة (23:30 و 00:30 = 00:00): يُحسب حول الساعة 12 ظهرًا. */
    fun avgClock(mins: List<Int>): Int {
        val shifted = mins.map { if (it < 720) it + 1440 else it }
        return (Math.round(shifted.sum().toDouble() / shifted.size) % 1440).toInt()
    }

    /** رقم من قيمة الحقل (Number() في JavaScript). */
    fun number(v: JsonElement): Double = str(v).trim().toDouble()

    /** ملخص كل عنصر للأفراد والفترة (itemStats). */
    fun itemStats(d: FamilyData, memberIds: Collection<String>, from: String?, to: String?): Map<String, Stats> {
        val ids = memberIds.toHashSet()
        val items = d.items.associateBy { it.id }
        val out = LinkedHashMap<String, Stats>()
        for (e in d.entries) {
            val it = items[e.itemId] ?: continue
            if (e.memberId !in ids || !inRange(e.date, from, to) || !isFilled(it, e.value)) continue
            val s = out.getOrPut(it.id) { Stats(it) }
            s.count++
            when (it.type) {
                "number", "timerange" -> {
                    val v = if (it.type == "number") number(e.value) else rangeMinutes(e.value).toDouble()
                    s.sum += v; s.min = minOf(s.min, v); s.max = maxOf(s.max, v)
                    if (it.type == "timerange") { val o = e.value as JsonObject; s.starts += toMin(str(o["from"]!!)); s.ends += toMin(str(o["to"]!!)) }
                }
                "boolean" -> {}
                else -> {
                    val parts = when (it.type) {
                        "multi", "members" -> (e.value as JsonArray).map { x -> str(x) }
                        "text" -> str(e.value).split(Regex("[،,]")).map { x -> x.trim() }.filter { x -> x.isNotEmpty() }
                        else -> listOf(str(e.value))
                    }
                    for (v in parts) s.values.merge(v, 1, Int::plus)
                }
            }
        }
        for (s in out.values) {
            if (s.item.type == "number" || s.item.type == "timerange") s.avg = s.sum / s.count
            if (s.item.type == "timerange") { s.avgStart = avgClock(s.starts); s.avgEnd = avgClock(s.ends) }
            s.top = s.values.map { Count(it.key, it.value) }.sortedWith(byCount)
        }
        return out
    }
}
