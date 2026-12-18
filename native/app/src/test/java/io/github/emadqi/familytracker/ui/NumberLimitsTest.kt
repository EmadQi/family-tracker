package io.github.emadqi.familytracker.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** حدود الحرارة: رقم لا نهائي أو برّا الحدود ما ينحفظ. */
class NumberLimitsTest {
    @Test fun bodyTemp() {
        assertNull(numberError("bodyTemp", "38.5"))
        assertNull(numberError("bodyTemp", "34"))
        assertNull(numberError("bodyTemp", "43"))
        assertNull(numberError("bodyTemp", ""))
        assertEquals("الرقم غير صحيح (من 34 إلى 43)", numberError("bodyTemp", "999"))
        assertNotNull(numberError("bodyTemp", "33.9"))
        assertNotNull(numberError("bodyTemp", "-"))
        assertNotNull(numberError("bodyTemp", "."))
        assertEquals("رقم عشري واحد فقط (مثل 38.5)", numberError("bodyTemp", "38.55"))
    }

    @Test fun airTemp() {
        assertNull(numberError("airTemp", "41"))
        assertNull(numberError("airTemp", "-10"))
        assertEquals("الرقم غير صحيح (من -10 إلى 55)", numberError("airTemp", "70"))
        assertEquals("اكتب رقمًا بدون كسور", numberError("airTemp", "41.5"))
    }

    @Test fun otherNumbersStillHaveALimit() {
        assertNull(numberError("custom", "12.5"))
        assertNotNull(numberError("custom", "99999999"))
    }

    @Test fun cleaning() {
        assertEquals("38.5", cleanNumber("٣٨٫٥"))
        assertEquals("-10", cleanNumber("-10"))
        assertEquals("105", cleanNumber("1-0-5"))
        assertEquals("1.25", cleanNumber("1.2.5"))
        assertEquals(8, cleanNumber("123456789012345").length)
    }
}
