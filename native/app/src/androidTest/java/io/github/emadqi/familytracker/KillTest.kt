package io.github.emadqi.familytracker

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.emadqi.familytracker.data.FAMILY
import io.github.emadqi.familytracker.data.FamilyStore
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * قتل التطبيق فعلًا (tests/emulator.sh): before يحفظ، بعدها `am force-stop`، وafter يفتح من جديد ويتأكد.
 * ما يشتغلون مع باقي الاختبارات (ينادون بالاسم بس).
 */
@RunWith(AndroidJUnit4::class)
class KillTest {
    @Test fun before() = runBlocking {
        TestFiles.wipe()
        val s = TestFiles.reopen()
        assertTrue(s.importReplace(TestFiles.data("demo.json.gz")) is FamilyStore.Result.Ok)
        // وتعديلات صغيرة مثل اللي من شاشة «اليوم»، وبعدها القتل على طول
        assertTrue(s.renameMember(s.state.value.data.members.first().id, "اختبار القتل"))
        assertTrue(s.setEntry(FAMILY, "2026-12-18", "eventNote", JsonPrimitive("بعد القتل")))
    }

    @Test fun after() {
        val s = TestFiles.reopen()
        assertEquals(FamilyStore.Status.Ok, s.state.value.status)
        assertEquals(5, s.state.value.data.members.size)
        assertEquals(18784, s.state.value.data.entries.size)
        assertEquals("اختبار القتل", s.state.value.data.members.first().name)
        assertEquals(JsonPrimitive("بعد القتل"), s.state.value.data.entries.first { it.memberId == FAMILY && it.date == "2026-12-18" && it.itemId == "eventNote" }.value)
    }
}
