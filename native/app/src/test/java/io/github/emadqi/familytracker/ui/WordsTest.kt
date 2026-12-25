package io.github.emadqi.familytracker.ui

import io.github.emadqi.familytracker.data.Codec
import org.junit.Assert.assertEquals
import org.junit.Test

class WordsTest {
    @Test fun daysFollowTheLastTwoDigits() {
        val want = mapOf(0 to "0 يوم", 1 to "يوم", 2 to "يومين", 3 to "3 أيام", 10 to "10 أيام", 11 to "11 يومًا", 99 to "99 يومًا",
            100 to "100 يوم", 102 to "102 يوم", 103 to "103 أيام", 111 to "111 يومًا", 167 to "167 يومًا", 200 to "200 يوم")
        want.forEach { (n, w) -> assertEquals(w, daysWord(n)) }
    }

    /** الاسم الجديد للعرض فقط: الخيار المحفوظ لا يتغيّر، وما كتبه المستخدم بنفسه لا يتبدّل. */
    @Test fun weekendIsRenamedOnScreenOnly() {
        assertEquals("عطلة نهاية الأسبوع", plain(Codec.DAY_TYPES.last()))
        assertEquals("🛋️ ويكيند", Codec.DAY_TYPES.last())
        assertEquals("ويكيند", plain("ويكيند"))
    }
}
