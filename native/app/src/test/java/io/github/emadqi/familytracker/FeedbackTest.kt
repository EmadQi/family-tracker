package io.github.emadqi.familytracker

import io.github.emadqi.familytracker.data.Feedback
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.URLDecoder

class FeedbackTest {
    /** ثلاثة حقول لا غير: النوع والنص ورقم النسخة */
    @Test fun bodyHoldsOnlyThreeFields() {
        val sent = Feedback.body("اقتراح", " خط & صغير=جدًا\nشكرًا ", "0.22.1").split("&")
            .associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8") }
        assertEquals(
            mapOf("entry.800610000" to "\uD83D\uDCA1 اقتراح", "entry.458472622" to "خط & صغير=جدًا\nشكرًا", "entry.919540342" to "0.22.1"),
            sent,
        )
    }

    /** كما هي في النموذج حرفًا بحرف (قُرئت منه في 23 ديسمبر 2026) */
    @Test fun typesMatchTheForm() =
        assertEquals(listOf("\uD83D\uDC1E مشكلة", "\uD83D\uDCA1 اقتراح", "\u2764\uFE0F أعجبني"), Feedback.TYPES.values.toList())
}
