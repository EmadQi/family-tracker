package io.github.emadqi.familytracker.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * ملف بكلمة سر (اختياري)، نفس صيغة النسخة القديمة بالضبط عشان ملفاتها تنفتح:
 * AES-GCM 256 بمفتاح من كلمة السر (PBKDF2-SHA256، 310 ألف مرة).
 * { app, enc: 'aes-gcm', kdf: { name: 'pbkdf2-sha256', salt, iter }, iv, data } (base64)
 * كلمة السر ما تنحفظ في أي مكان، ولو نسيها المستخدم ما ينفتح الملف.
 */
object Crypto {
    const val ITER = 310_000
    /** حد أعلى: ملف فيه رقم ضخم يعلّق الجوال */
    const val MAX_ITER = 5_000_000

    class BadFile : Exception("bad-file")

    private fun key(pass: String, salt: ByteArray, iter: Int): SecretKeySpec {
        val spec = PBEKeySpec(pass.toCharArray(), salt, iter, 256)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(raw, "AES")
    }

    fun encrypt(text: String, pass: String): JsonObject {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(pass, salt, ITER), GCMParameterSpec(128, iv))
        val data = c.doFinal(text.toByteArray(Charsets.UTF_8))
        val b64 = Base64.getEncoder()
        return buildJsonObject {
            put("app", Codec.APP)
            put("enc", "aes-gcm")
            put("kdf", buildJsonObject { put("name", "pbkdf2-sha256"); put("salt", b64.encodeToString(salt)); put("iter", ITER) })
            put("iv", b64.encodeToString(iv))
            put("data", b64.encodeToString(data))
        }
    }

    /** يرجّع النص، أو null لو كلمة السر غلط. يرمي BadFile لو الملف نفسه خربان. */
    fun decrypt(box: JsonObject, pass: String): String? {
        try {
            val kdf = box["kdf"] as? JsonObject ?: throw BadFile()
            val iterP = kdf["iter"] as? JsonPrimitive ?: throw BadFile()
            val iter = if (iterP.isString) throw BadFile() else iterP.intOrNull ?: throw BadFile()
            if (iter < 1000 || iter > MAX_ITER) throw BadFile()
            fun b64(el: Any?): ByteArray {
                val p = el as? JsonPrimitive ?: throw BadFile()
                if (!p.isString) throw BadFile()
                return Base64.getDecoder().decode(p.content)
            }
            val salt = b64(kdf["salt"])
            val iv = b64(box["iv"])
            val data = b64(box["data"])
            if (iv.isEmpty()) throw BadFile()
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(pass, salt, iter), GCMParameterSpec(128, iv))
            return try { String(c.doFinal(data), Charsets.UTF_8) } catch (e: AEADBadTagException) { null }
        } catch (e: BadFile) {
            throw e
        } catch (e: IllegalArgumentException) {
            throw BadFile()
        } catch (e: java.security.GeneralSecurityException) {
            throw BadFile()
        }
    }
}
