package io.github.emadqi.familytracker

import io.github.emadqi.familytracker.data.Analytics
import io.github.emadqi.familytracker.data.Analytics.Count
import io.github.emadqi.familytracker.data.Analytics.MonthCount
import io.github.emadqi.familytracker.data.Analytics.Period
import io.github.emadqi.familytracker.data.Entry
import io.github.emadqi.familytracker.data.FamilyData
import io.github.emadqi.familytracker.data.Item
import io.github.emadqi.familytracker.data.Member
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** نفس اختبارات analytics.test.js في النسخة القديمة، حالة بحالة. */
class AnalyticsTest {
    private fun item(id: String, type: String, sick: Boolean = false) = Item(id, "s", id, type, emptyList(), sick, false)
    private fun e(m: String, date: String, item: String, v: JsonElement) = Entry(m, date, item, v)
    private fun s(v: String) = JsonPrimitive(v)
    private val members = listOf(Member("m1", "أ"), Member("m2", "ب"))
    private val items = mutableListOf(item("symptoms", "text", true), item("clinicVisit", "boolean", true), item("meds", "text", true), item("sleep", "number"), item("notes", "text"))
    private val entries = mutableListOf(
        e("m1", "2026-01-01", "symptoms", s("كحة")),
        e("m1", "2026-01-02", "clinicVisit", JsonPrimitive(true)),
        e("m1", "2026-01-04", "meds", s("بروفين")),
        e("m1", "2026-01-10", "clinicVisit", JsonPrimitive(false)),
        e("m1", "2026-01-11", "sleep", JsonPrimitive(8)),
        e("m1", "2026-01-12", "symptoms", s("   ")),
        e("m1", "2026-01-13", "notes", s("خاص")),
        e("m2", "2026-02-05", "symptoms", s("صداع")),
    )
    private fun data() = FamilyData(members, emptyList(), items.toList(), entries.toList(), null)
    private fun sick(id: String, from: String? = null, to: String? = null) = Analytics.filterRange(Analytics.sickDaysByMember(data())[id].orEmpty(), from, to)

    @Test fun sickDaysAndPeriods() {
        assertEquals(listOf("2026-01-01", "2026-01-02", "2026-01-04"), sick("m1"))
        assertEquals(listOf("2026-01-02"), sick("m1", "2026-01-02", "2026-01-03"))
        val days = sick("m1")
        assertEquals(2, Analytics.sickPeriods(days, 0).size)
        assertEquals(listOf(Period("2026-01-01", "2026-01-04", 3, 4)), Analytics.sickPeriods(days, 1))
        // فترة تعبر حدود الشهر ما تنقطع
        val cross = listOf("2026-01-30", "2026-01-31", "2026-02-01", "2026-02-02")
        assertEquals(listOf(Period("2026-01-30", "2026-02-02", 4, 4)), Analytics.periodsInRange(cross, "2026-02-01", "2026-02-28", 1))
        assertEquals(mapOf("2026-01" to 2, "2026-02" to 2), Analytics.countByMonth(cross))
    }

    @Test fun monthsAndCompare() {
        val idx = Analytics.sickDaysByMember(data())
        assertEquals(listOf(MonthCount("2026-01", 3), MonthCount("2026-02", 1)), Analytics.sickMonths(idx, listOf("m1", "m2"), null, null))
        assertEquals(listOf(listOf(3, 1, 4), listOf(1, 1, 1)), Analytics.compareMembers(idx, members, null, null, 1).map { listOf(it.sickDays, it.periods, it.longest) })
    }

    @Test fun newSickIndicatorCountsWithoutCodeChanges() {
        items += item("temp_x7", "number", true)
        entries += e("m2", "2026-02-20", "temp_x7", JsonPrimitive(38.5))
        assertEquals(listOf("2026-02-05", "2026-02-20"), sick("m2"))
        items[items.lastIndex] = item("temp_x7", "number", false)
        assertEquals(listOf("2026-02-05"), sick("m2"))
    }

    @Test fun itemStatsByType() {
        items += item("temp_x7", "number")
        entries += e("m2", "2026-02-20", "temp_x7", JsonPrimitive(38.5))
        val st = Analytics.itemStats(data(), listOf("m1", "m2"), "2026-01-01", "2026-01-31")
        assertEquals(1, st["clinicVisit"]!!.count)           // «لا» ما تنحسب
        assertEquals(8.0, st["sleep"]!!.avg)
        assertEquals(1, st["symptoms"]!!.count)              // الفاضي ما ينحسب، وفبراير برّا الفترة
        assertEquals(listOf(Count("كحة", 1)), st["symptoms"]!!.top)
        assertFalse(st.containsKey("temp_x7"))
        assertEquals(1, Analytics.itemStats(data(), listOf("m2"), null, null)["symptoms"]!!.count)
    }

    @Test fun multiAndTimeRange() {
        fun r(f: String, t: String) = buildJsonObject { put("from", f); put("to", t) }
        val d2 = FamilyData(members, emptyList(), listOf(item("hob", "multi"), item("sl", "timerange")), listOf(
            e("m1", "2026-03-01", "hob", JsonArray(listOf(s("⚽ كرة قدم"), s("📚 قراءة")))),
            e("m1", "2026-03-02", "hob", JsonArray(listOf(s("⚽ كرة قدم")))),
            e("m1", "2026-03-03", "hob", JsonArray(emptyList())),
            e("m1", "2026-03-01", "sl", r("23:00", "07:00")),
            e("m1", "2026-03-02", "sl", r("01:00", "07:00")),
        ), null)
        val st = Analytics.itemStats(d2, listOf("m1"), null, null)
        assertEquals(listOf(Count("⚽ كرة قدم", 2), Count("📚 قراءة", 1)), st["hob"]!!.top)
        assertEquals(2, st["hob"]!!.count)                    // القائمة الفاضية ما تنحسب
        assertEquals(420.0, st["sl"]!!.avg)                   // (8 ساعات + 6 ساعات) / 2 = 7 ساعات
        assertEquals(0, st["sl"]!!.avgStart)                  // متوسط 23:00 و 01:00 = 00:00
        assertEquals(450, Analytics.rangeMinutes("22:30", "06:00"))
    }
}
