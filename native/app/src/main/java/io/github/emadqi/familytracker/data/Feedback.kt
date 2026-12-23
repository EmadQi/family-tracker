package io.github.emadqi.familytracker.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * الاتصال الوحيد في التطبيق: يرسل تعليق المستخدم إلى نموذج عماد عند ضغط «إرسال» فقط.
 * يُرسل نوع التعليق ونصه ورقم النسخة، ولا شيء من بيانات العائلة ولا الهاتف.
 * الفحص الآلي (scripts/guard.py) يمنع أي اتصال خارج هذا الملف.
 */
object Feedback {
    /** ما يراه المستخدم، ثم الخيار كما هو مكتوب في النموذج (النموذج يرفض أي كتابة مختلفة) */
    val TYPES = linkedMapOf("مشكلة" to "🐞 مشكلة", "اقتراح" to "💡 اقتراح", "أعجبني" to "❤️ أعجبني")
    const val MAX = 2000
    private const val FORM = "https://docs.google.com/forms/d/e/1FAIpQLSdvOKFbNUWjHcQXXaq5EDgVQpU_YyMqjJhCyNOdOpZ43vLfqQ/formResponse"

    /** تبدّله الاختبارات وحدها حتى لا تصل رسائلها إلى عماد */
    @Volatile var send: suspend (type: String, text: String, version: String) -> Boolean = { t, x, v -> post(body(t, x, v)) }

    fun body(type: String, text: String, version: String): String =
        listOf("entry.800610000" to TYPES.getValue(type), "entry.458472622" to text.trim(), "entry.919540342" to version)
            .joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }

    /** صحيح إن قبل النموذج التعليق. الناقص يعيد 400، والنموذج المقفل أو طلب الدخول ينقل إلى صفحة أخرى */
    private suspend fun post(body: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(FORM).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 15_000
                c.readTimeout = 15_000
                c.setRequestProperty("User-Agent", "FamilyTracker") // الافتراضي يذكر طراز الهاتف
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
                c.outputStream.use { it.write(body.toByteArray()) }
                c.responseCode == 200 && c.url.host == "docs.google.com" && c.url.path.endsWith("/formResponse")
            } finally {
                c.disconnect()
            }
        }.getOrDefault(false)
    }
}
