package io.github.emadqi.familytracker

import io.github.emadqi.familytracker.data.Analytics
import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.Summaries
import io.github.emadqi.familytracker.data.Summaries.Mode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * الملخصات لازم تطلع نفس أرقام النسخة القديمة بالضبط: 48 حالة (8 فترات × كل الأفراد وكل فرد لحاله)
 * من العائلة التجريبية، طلّعها native/tests/golden-summaries.cjs من analytics.js و app.js.
 * عند تعادل التكرار يختلف ترتيب الكلمات بين المتصفح وأندرويد، فنقارن المجموعات المتعادلة بدون ترتيب.
 */
class SummariesTest {
    private val golden = Fixtures.obj("summaries.json.gz")
    private val d = Codec.sanitize(Fixtures.obj("demoClean.json.gz"))
    private val today = LocalDate.parse(golden["today"]!!.jsonPrimitive.content)

    // ---------- تحويل نتائجنا لنفس شكل الملف ----------
    private fun arr(l: List<Any?>) = l.map(::j)
    private fun j(v: Any?): Any? = when (v) {
        null -> null
        is Int -> v.toDouble()
        is Long -> v.toDouble()
        is Double -> Math.round(v * 1e6) / 1e6
        is String, is Boolean -> v
        is List<*> -> arr(v)
        is Map<*, *> -> v.entries.associate { it.key.toString() to j(it.value) }.filterValues { it != null }.toSortedMap()
        is Analytics.Count -> mapOf("value" to v.value, "n" to v.n.toDouble())
        is Analytics.MonthCount -> mapOf("month" to v.month, "count" to v.count.toDouble())
        is Analytics.Stats -> j(mapOf("count" to v.count, "avg" to v.avg, "min" to v.min.takeIf { it.isFinite() }, "max" to v.max.takeIf { it.isFinite() },
            "avgStart" to v.avgStart, "avgEnd" to v.avgEnd, "top" to ties(v.top)))
        else -> error("نوع ما نعرفه: ${v::class}")
    }
    /** الترتيب: الأكثر أول، والمتعادلين بترتيب ثابت (عشان نقارن بدون ترتيب الكلمات). */
    private fun ties(l: List<Analytics.Count>) = l.sortedWith(compareByDescending<Analytics.Count> { it.n }.thenBy { it.value })

    private fun g(e: JsonElement?): Any? = when (e) {
        null, JsonNull -> null
        is JsonObject -> {
            val m = e.mapValues { (k, v) -> if (k == "top" || k == "eventTypes") gTop(v) else g(v) }.filterValues { it != null }
            m.toSortedMap()
        }
        is JsonArray -> e.map(::g)
        is JsonPrimitive -> if (e.isString) e.content else e.content.toBooleanStrictOrNull() ?: (Math.round(e.content.toDouble() * 1e6) / 1e6)
    }
    private fun gTop(v: JsonElement) = j(ties(v.jsonArray.map { Analytics.Count(it.jsonObject["value"]!!.jsonPrimitive.content, it.jsonObject["n"]!!.jsonPrimitive.int) }))

    /** الأكثر تكرار: أي وحدة من المتعادلين في الأول صحيحة. */
    private fun topOk(name: String, ours: String?, top: JsonElement?) {
        val list = (top as? JsonArray).orEmpty()
        if (list.isEmpty()) { assertEquals(name, null, ours); return }
        val first = list[0].jsonObject["n"]!!.jsonPrimitive.int
        val best = list.filter { it.jsonObject["n"]!!.jsonPrimitive.int == first }.map { it.jsonObject["value"]!!.jsonPrimitive.content }
        assertTrue("$name: $ours مو من الأكثر $best", ours in best)
    }

    @Test fun allSummariesMatchOldApp() {
        val cases = golden["cases"]!!.jsonArray
        assertEquals(48, cases.size)
        for (c in cases.map { it.jsonObject }) {
            val p = c["pick"]!!.jsonObject
            val mode = Mode.valueOf(p["mode"]!!.jsonPrimitive.content.uppercase())
            val pick = Summaries.Pick(mode, p["month"]!!.jsonPrimitive.content, p["year"]!!.jsonPrimitive.int,
                (p["from"] as? JsonPrimitive)?.content, (p["to"] as? JsonPrimitive)?.content)
            val gap = p["gap"]!!.jsonPrimitive.int
            val sid = c["scope"]!!.jsonPrimitive.content
            val scope = if (sid == "all") d.members else d.members.filter { it.id == sid }
            val at = "${pick.mode} ${pick.month} ${pick.year} gap=$gap scope=$sid"

            val il = Summaries.illness(d, scope, pick, gap, today)
            val ours = j(mapOf(
                "calDays" to il.calDays, "totalDays" to il.totalDays, "sickMembers" to il.sickMembers.map { it.id },
                "periods" to il.periods.map { mapOf("start" to it.period.start, "end" to it.period.end, "sickDays" to it.period.sickDays,
                    "length" to it.period.length, "member" to it.member.id, "reasons" to it.reasons) },
                "longest" to il.longest, "prevDays" to il.prevDays, "topMonths" to il.topMonths,
                "trend" to il.trend.map { listOf(it.first, it.second) },
                "compare" to il.compare.map { mapOf("member" to it.member.id, "sickDays" to it.sickDays, "periods" to it.periods, "longest" to it.longest) },
                "calendar" to if (mode == Mode.MONTH) il.calendar.mapValues { e -> e.value.map { it.id } } else null,
            ))
            assertEquals("ملخص المرض: $at", g(c["illness"]), ours)

            val f = Summaries.fun_(d, scope, pick, today)
            val gf = c["fun"]!!.jsonObject
            topOk("أكثر فعالية $at", f.topEvent, gf["eventTypes"])
            topOk("أكثر هواية $at", f.topHobby, (gf["hobbies"] as? JsonObject)?.get("top"))
            val oursFun = j(mapOf(
                "totalEvents" to f.totalEvents,
                "events" to f.events.map { mapOf("date" to it.date, "values" to it.values, "absent" to it.absent, "note" to it.note) },
                "eventTypes" to ties(f.eventTypes),
                "attendance" to f.attendance.map { mapOf("member" to it.member.id, "total" to it.total, "missed" to it.missed) },
                "trend" to f.trend.map { listOf(it.first, it.second) },
                "memberHobbies" to f.memberHobbies.map { listOf(it.first.id, it.second) },
                "hobbies" to f.hobbies, "calendar" to f.calendar,
            ))
            val gfun = (g(gf) as Map<*, *>).filterKeys { it != "topEvent" && it != "topHobby" }
            assertEquals("ملخص الفعاليات: $at", gfun, oursFun)

            for ((key, summary, skip) in listOf(Triple("actIllness", "illness", emptySet()), Triple("actFun", "fun", Summaries.FUN_SKIP), Triple("actGeneral", "general", emptySet()))) {
                val acts = Summaries.activities(d, d.sections.filter { it.summary == summary }, scope, pick, today, skip)
                val oursAct = j(acts.map { s -> mapOf("section" to s.section.id, "cells" to s.cells.map { cell ->
                    mapOf("item" to cell.item.id, "family" to cell.family, "stats" to cell.stats, "spark" to cell.spark.map { it.second }) }) })
                assertEquals("تفاصيل $summary: $at", g(c[key]), oursAct)
            }
        }
    }
}
