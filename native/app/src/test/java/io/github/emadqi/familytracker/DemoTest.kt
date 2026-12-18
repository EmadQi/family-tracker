package io.github.emadqi.familytracker

import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.Demo
import io.github.emadqi.familytracker.data.FAMILY
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * العائلة التجريبية الجديدة = نفس العائلة اللي تطلّعها النسخة القديمة (demo.json.gz انبنى فيها لين 17 ديسمبر 2026)،
 * بس بدون قسم «الرياضة» وسجلاته (قرار 18 ديسمبر).
 */
class DemoTest {
    private val day = LocalDate.parse("2026-12-17")

    /** السجل بأسماء الأفراد بدل المعرّفات (المعرّفات عشوائية في النسختين). */
    private fun rows(d: io.github.emadqi.familytracker.data.FamilyData): List<Any?> {
        val names = d.members.associate { it.id to it.name } + (FAMILY to FAMILY)
        fun v(e: io.github.emadqi.familytracker.data.Entry) =
            if (e.itemId == "eventAbsent") JsonArray((e.value as JsonArray).map { JsonPrimitive(names.getValue((it as JsonPrimitive).content)) }) else e.value
        return d.entries.map { listOf(names.getValue(it.memberId), it.date, it.itemId, Fixtures.norm(v(it))) }
    }

    @Test fun sameAsOldAppWithoutSports() {
        val old = Codec.sanitize(Fixtures.obj("demo.json.gz"))
        val defaultItems = old.items.filter { it.isDefault }.map { it.id }.toSet()
        val expected = rows(old.copy(entries = old.entries.filter { it.itemId in defaultItems }))
        val now = Demo.build(day)
        assertEquals(listOf("أنا", "الزوجة", "سارة", "عمر", "ليان"), now.members.map { it.name })
        assertEquals("كل السجلات بنفس القيم والترتيب", expected, rows(now))
        assertTrue("عدد السجلات ${now.entries.size}", now.entries.size > 15000)
    }

    @Test fun noSportsSection() {
        val d = Demo.build(day)
        assertTrue(d.sections.all { it.isDefault })
        assertTrue(d.items.all { it.isDefault })
        assertTrue(d.sections.none { it.name == "الرياضة" })
        assertEquals(Codec.defaults().sections, d.sections)
    }

    @Test fun endsTodayAndStartsThreeYearsBack() {
        val today = LocalDate.parse("2027-03-05")
        val d = Demo.build(today)
        assertEquals(today.toString(), d.lastDate)
        assertTrue(d.firstDate!! >= today.minusDays(365 * 3 - 1).toString())
        assertEquals(d.members.first().id, d.currentMemberId)
    }
}
