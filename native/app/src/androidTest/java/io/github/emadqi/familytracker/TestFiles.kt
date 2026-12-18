package io.github.emadqi.familytracker

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.FamilyData
import io.github.emadqi.familytracker.data.FamilyDb
import io.github.emadqi.familytracker.data.FamilyStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File

/** ملفات الاختبار (نفس src/test/resources) وأدوات تفتح التطبيق من الصفر. */
object TestFiles {
    val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val testCtx: Context get() = InstrumentationRegistry.getInstrumentation().context

    /** أداة البناء تفك ملفات .gz في assets وتشيل الامتداد (demo.json.gz يصير demo.json). */
    fun text(name: String): String =
        testCtx.assets.open(name.removeSuffix(".gz")).use { String(it.readBytes(), Charsets.UTF_8) }
    fun data(name: String): FamilyData = Codec.sanitize(Json.parseToJsonElement(text(name)).jsonObject)

    /** ينسخ ملف الاختبار لمجلد التطبيق المؤقت (مكان يقدر التطبيق يقراه) ويرجّع مكانه. */
    fun copyToCache(name: String): File = File(app.cacheDir, name.removeSuffix(".gz")).also { it.writeText(text(name)) }

    /** يمسح كل بيانات التطبيق: مثل تثبيت جديد. */
    fun wipe() {
        Family.resetForTests()
        app.deleteDatabase(FamilyDb.MINE)
        app.deleteDatabase(Family.DEMO_DB)
        File(app.filesDir, "undo.json").delete()
        File(app.filesDir, "undo-demo.json").delete()
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit().clear().commit()
        androidx.core.app.NotificationManagerCompat.from(app).cancelAll()
        File(app.filesDir, "broken").deleteRecursively()
    }

    /** فتحة جديدة للبيانات من القرص (مثل لو انقفل التطبيق وانفتح). */
    fun reopen(): FamilyStore {
        Family.resetForTests()
        return Family.store(app).also { runBlocking { it.load() } }
    }

    fun canonical(d: FamilyData) = Codec.toJson(d.copy(items = d.items.map { it.copy(goal = it.goal?.takeIf { g -> g.toString() != "null" }) }), "").toString()
}
