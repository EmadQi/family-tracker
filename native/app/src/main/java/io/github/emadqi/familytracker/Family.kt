package io.github.emadqi.familytracker

import android.content.Context
import io.github.emadqi.familytracker.data.Demo
import io.github.emadqi.familytracker.data.FamilyDb
import io.github.emadqi.familytracker.data.FamilyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * البيانات للتطبيق كله: مساحتين منفصلتين تمامًا، «بياناتي» (family.db) و«العائلة التجريبية» (demo.db)،
 * كل وحدة لها قاعدتها ونسختها التلقائية. والإعدادات الصغيرة (المساحة المفتوحة والمظهر) في SharedPreferences.
 */
object Family {
    const val MINE = "mine"
    const val DEMO = "demo"
    const val DEMO_DB = "demo.db"

    private val stores = HashMap<String, FamilyStore>()
    private val _space = MutableStateFlow(MINE)
    val space: StateFlow<String> = _space.asStateFlow()
    private val _theme = MutableStateFlow("auto")
    /** auto (حسب الجهاز) أو light أو dark */
    val theme: StateFlow<String> = _theme.asStateFlow()
    @Volatile private var started = false

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** يقرأ الإعدادات أول مرة (المساحة المفتوحة والمظهر). */
    fun start(c: Context): Unit = synchronized(this) {
        if (started) return
        val p = prefs(c)
        _space.value = if (p.getString("space", MINE) == DEMO && hasDemo(c)) DEMO else MINE
        _theme.value = p.getString("theme", "auto").takeIf { it in setOf("auto", "light", "dark") } ?: "auto"
        started = true
    }

    fun store(c: Context, space: String = MINE): FamilyStore = synchronized(this) {
        stores.getOrPut(space) {
            val app = c.applicationContext
            if (space == DEMO) FamilyStore(FamilyDb.open(app, DEMO_DB), app.filesDir, "undo-demo.json")
            else FamilyStore(FamilyDb.open(app), app.filesDir)
        }
    }

    fun hasDemo(c: Context) = c.applicationContext.getDatabasePath(DEMO_DB).exists()

    fun setSpace(c: Context, s: String) {
        prefs(c).edit().putString("space", s).commit()
        _space.value = s
    }

    fun setTheme(c: Context, t: String) {
        prefs(c).edit().putString("theme", t).commit()
        _theme.value = t
    }

    /** يبني العائلة التجريبية في قاعدتها الخاصة ويفتحها. بياناتك ما تتأثر أبدًا. */
    suspend fun loadDemo(c: Context): FamilyStore.Result {
        val s = store(c, DEMO)
        s.load()
        val demo = withContext(Dispatchers.Default) { Demo.build() }
        val r = s.importReplace(demo)
        if (r is FamilyStore.Result.Ok) {
            s.deleteSnapshot() // ما نحتاج «تراجع» عن تحميل التجريبية
            setSpace(c, DEMO)
        }
        return r
    }

    /** يمسح العائلة التجريبية بس (قاعدتها ونسختها)، ويرجع لبياناتك. */
    fun deleteDemo(c: Context): Unit = synchronized(this) {
        setSpace(c, MINE)
        stores.remove(DEMO)?.close()
        val app = c.applicationContext
        app.deleteDatabase(DEMO_DB)
        File(app.filesDir, "undo-demo.json").delete()
    }

    /** للاختبارات بس: يقفل القواعد عشان الفتحة الجاية تقرأ من القرص من جديد. */
    fun resetForTests(): Unit = synchronized(this) {
        stores.values.forEach { it.close() }
        stores.clear()
        started = false
        _space.value = MINE
        _theme.value = "auto"
    }
}
