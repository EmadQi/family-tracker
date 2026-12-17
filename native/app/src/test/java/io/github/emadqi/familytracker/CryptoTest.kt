package io.github.emadqi.familytracker

import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.Crypto
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoTest {
    private val pass = "كلمة-سر 123"

    @Test fun opensFileLockedByOldApp() {
        val box = Fixtures.obj("locked.json")
        assertEquals(Fixtures.text("small.json"), Crypto.decrypt(box, pass))
        assertTrue(Codec.parseDecrypted(Crypto.decrypt(box, pass)!!) is Codec.Parsed.Data)
    }

    @Test fun wrongPasswordIsNull() {
        assertNull(Crypto.decrypt(Fixtures.obj("locked.json"), "غلط"))
    }

    @Test fun lockAndUnlock() {
        val text = Fixtures.text("small.json")
        val box = Crypto.encrypt(text, "سر")
        assertEquals("aes-gcm", (box["enc"] as JsonPrimitive).content)
        assertEquals(text, Crypto.decrypt(box, "سر"))
        assertTrue(Codec.parseFile(box.toString()) is Codec.Parsed.Locked)
    }

    @Test fun brokenFilesThrow() {
        val box = Fixtures.obj("locked.json")
        fun withKdf(iter: Any): JsonObject {
            val kdf = (box["kdf"] as JsonObject).toMutableMap()
            kdf["iter"] = if (iter is String) JsonPrimitive(iter) else JsonPrimitive(iter as Number)
            return JsonObject(box + ("kdf" to JsonObject(kdf)))
        }
        for (bad in listOf(withKdf(10_000_000), withKdf(10), withKdf("310000"), JsonObject(box + ("iv" to JsonPrimitive("%%%"))), JsonObject(box - "data"))) {
            try { Crypto.decrypt(bad, pass); error("كان لازم يرفض الملف") } catch (e: Crypto.BadFile) { /* صح */ }
        }
    }
}
