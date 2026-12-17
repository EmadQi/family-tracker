package io.github.emadqi.familytracker

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.emadqi.familytracker.data.FamilyStore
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
        assertTrue(TestFiles.reopen().importReplace(TestFiles.data("demo.json.gz")) is FamilyStore.Result.Ok)
    }

    @Test fun after() {
        val s = TestFiles.reopen()
        assertEquals(FamilyStore.Status.Ok, s.state.value.status)
        assertEquals(5, s.state.value.data.members.size)
        assertEquals(18783, s.state.value.data.entries.size)
    }
}
