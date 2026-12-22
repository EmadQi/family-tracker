package io.github.emadqi.familytracker

import io.github.emadqi.familytracker.data.BackupPolicy
import io.github.emadqi.familytracker.data.Entry
import io.github.emadqi.familytracker.data.FAMILY
import io.github.emadqi.familytracker.data.FamilyData
import io.github.emadqi.familytracker.data.Item
import io.github.emadqi.familytracker.data.Member
import io.github.emadqi.familytracker.data.Section
import io.github.emadqi.familytracker.data.TodayLogic
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class TodayLogicTest {
    private val me = Member("m1", "أنا")
    private val sections = listOf(
        Section("fam", "العائلة", "family", "fun", true),
        Section("sleep", "النوم", "member", "general", true),
        Section("health", "الصحة", "member", "illness", true),
    )
    private val items = listOf(
        Item("event", "fam", "فعالية", "text", emptyList(), false, true),
        Item("sleepTime", "sleep", "النوم", "text", emptyList(), false, true),
        Item("symptoms", "health", "الأعراض", "text", emptyList(), true, true),
    )
    private fun data(vararg e: Entry) = FamilyData(listOf(me), sections, items, e.toList(), "m1")
    private fun e(owner: String, date: String, item: String, v: String = "x") = Entry(owner, date, item, JsonPrimitive(v))

    @Test fun openAppMovesToNewDay() {
        // بقي مفتوح من أمس على «اليوم»: ينتقل
        assertEquals("2026-12-22", TodayLogic.rollDate("2026-12-21", "2026-12-21", "2026-12-22"))
        // فاتح يوم قديم بنفسه: يبقى عليه
        assertEquals("2026-12-10", TodayLogic.rollDate("2026-12-10", "2026-12-21", "2026-12-22"))
        // نفس اليوم: ما يتغيّر شي
        assertEquals("2026-12-22", TodayLogic.rollDate("2026-12-22", "2026-12-22", "2026-12-22"))
    }

    @Test fun weekStartsOnSaturdayAndHasSevenDays() {
        // الجمعة 25 ديسمبر 2026 آخر يوم في الأسبوع، والسبت 19 أوله
        val w = TodayLogic.weekOf(LocalDate.parse("2026-12-25"))
        assertEquals(7, w.size)
        assertEquals(LocalDate.parse("2026-12-19"), w.first())
        assertEquals(DayOfWeek.SATURDAY, w.first().dayOfWeek)
        assertEquals(DayOfWeek.FRIDAY, w.last().dayOfWeek)
        // السبت نفسه أول الأسبوع
        assertEquals(LocalDate.parse("2026-12-19"), TodayLogic.weekOf(LocalDate.parse("2026-12-19")).first())
    }

    @Test fun progressCountsSectionsWithEntries() {
        assertEquals(0 to 3, TodayLogic.progress(data(), "m1", "2026-12-19"))
        val d = data(e(FAMILY, "2026-12-19", "event"), e("m1", "2026-12-19", "sleepTime"), e("m1", "2026-12-18", "symptoms"))
        // اليوم: قسمين (العائلة والنوم). الأعراض كانت أمس بس
        assertEquals(2 to 3, TodayLogic.progress(d, "m1", "2026-12-19"))
        assertEquals(1 to 3, TodayLogic.progress(d, "m1", "2026-12-18"))
    }

    @Test fun otherMemberDoesNotCount() {
        val d = data(e("m2", "2026-12-19", "sleepTime"))
        assertEquals(0 to 3, TodayLogic.progress(d, "m1", "2026-12-19"))
    }

    @Test fun filledDatesIncludesFamilyAndMember() {
        val d = data(e(FAMILY, "2026-12-10", "event"), e("m1", "2026-12-11", "sleepTime"), e("m2", "2026-12-12", "sleepTime"))
        assertEquals(setOf("2026-12-10", "2026-12-11"), TodayLogic.filledDates(d, "m1"))
    }

    @Test fun copyOnlyWhenTodayEmptyAndYesterdayHasData() {
        val sleep = sections[1]
        val d = data(e("m1", "2026-12-18", "sleepTime", "11"))
        assertEquals(1, TodayLogic.copyable(d, sleep, "m1", "2026-12-19").size)
        // اليوم فيه سجل: ما ننسخ فوقه
        val d2 = data(e("m1", "2026-12-18", "sleepTime", "11"), e("m1", "2026-12-19", "sleepTime", "12"))
        assertTrue(TodayLogic.copyable(d2, sleep, "m1", "2026-12-19").isEmpty())
        // أمس فاضي
        assertTrue(TodayLogic.copyable(data(), sleep, "m1", "2026-12-19").isEmpty())
    }

    @Test fun backupPolicy() {
        val day = 86_400_000L
        val now = 100 * day
        assertNull(BackupPolicy.daysSince(now, 0))
        assertEquals(12, BackupPolicy.daysSince(now, now - 12 * day))
        // نسخة قبل 12 يوم: لسه
        assertFalse(BackupPolicy.due(now, now - 12 * day, 0, true, true))
        // قبل 14 يوم: نذكّر
        assertTrue(BackupPolicy.due(now, now - 14 * day, 0, true, true))
        // التذكير مقفول، أو ما فيه بيانات، أو مؤجّل
        assertFalse(BackupPolicy.due(now, now - 30 * day, 0, false, true))
        assertFalse(BackupPolicy.due(now, now - 30 * day, 0, true, false))
        assertFalse(BackupPolicy.due(now, now - 30 * day, now + day, true, true))
        // ما صارت نسخة أبدًا: نعدّ من أول تشغيل
        assertFalse(BackupPolicy.due(now, 0, 0, true, true, firstData = now - 5 * day))
        assertTrue(BackupPolicy.due(now, 0, 0, true, true, firstData = now - 15 * day))
    }
}
