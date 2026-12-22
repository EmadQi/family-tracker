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
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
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
    private val _look = MutableStateFlow("grouped")
    /** الشكل: grouped (قوائم مجمّعة) أو sand (رملي مزخرف) */
    val look: StateFlow<String> = _look.asStateFlow()
    /** آخر نسخة احتياطية (وقت بالملي ثانية، 0 = ما سُجّلت)، وهل التذكير شغّال، وتأجيل البطاقة. كله داخل الجوال. */
    data class Backup(val lastAt: Long = 0L, val remind: Boolean = true, val snoozeUntil: Long = 0L, val firstSeen: Long = 0L)
    private val _backup = MutableStateFlow(Backup())
    val backup: StateFlow<Backup> = _backup.asStateFlow()
    /** حجم الخط: 100 أو 115 أو 130 (نسبة مئوية فوق حجم النظام) */
    private val _fontScale = MutableStateFlow(100)
    val fontScale: StateFlow<Int> = _fontScale.asStateFlow()
    /** إخفاء المحتوى في «التطبيقات الأخيرة»: مقفول افتراضيًا، والمستخدم يشغّله من الإعدادات */
    private val _hideRecents = MutableStateFlow(false)
    val hideRecents: StateFlow<Boolean> = _hideRecents.asStateFlow()
    @Volatile private var started = false
    /** فيه عائلة تجريبية محمّلة؟ (الشاشة تراقبه، عشان يتحدّث بعد التحميل والمسح) */
    private val _demoExists = MutableStateFlow(false)
    val demoExists: StateFlow<Boolean> = _demoExists.asStateFlow()

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** يقرأ الإعدادات أول مرة (المساحة المفتوحة والمظهر). */
    fun start(c: Context): Unit = synchronized(this) {
        if (started) return
        val p = prefs(c)
        _demoExists.value = hasDemo(c)
        _space.value = if (p.getString("space", MINE) == DEMO && hasDemo(c)) DEMO else MINE
        _theme.value = p.getString("theme", "auto").takeIf { it in setOf("auto", "light", "dark") } ?: "auto"
        _look.value = p.getString("look", "grouped").takeIf { it in setOf("grouped", "sand") } ?: "grouped"
        // أول مرة يشتغل فيها التطبيق: نبدأ عدّ الأيام من هنا (ما نزعج المستخدم من أول يوم)
        val first = p.getLong("backup_first", 0L).takeIf { it > 0L } ?: System.currentTimeMillis().also { p.edit().putLong("backup_first", it).commit() }
        _backup.value = Backup(p.getLong("backup_at", 0L), p.getBoolean("backup_remind", true), p.getLong("backup_snooze", 0L), first)
        _fontScale.value = p.getInt("font_scale", 100).takeIf { it in FONT_SCALES } ?: 100
        _hideRecents.value = p.getBoolean("hide_recents", false)
        started = true
    }

    val FONT_SCALES = listOf(100, 115, 130)

    /** سجّل إن المستخدم صدّر نسخة (التنزيلات أو المشاركة). */
    fun markBackup(c: Context, now: Long = System.currentTimeMillis()) {
        prefs(c).edit().putLong("backup_at", now).putLong("backup_snooze", 0L).commit()
        _backup.value = _backup.value.copy(lastAt = now, snoozeUntil = 0L)
    }
    fun snoozeBackup(c: Context, until: Long) {
        prefs(c).edit().putLong("backup_snooze", until).commit()
        _backup.value = _backup.value.copy(snoozeUntil = until)
    }
    fun setBackupRemind(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("backup_remind", on).commit()
        _backup.value = _backup.value.copy(remind = on)
    }
    fun setHideRecents(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("hide_recents", on).commit()
        _hideRecents.value = on
    }
    fun setFontScale(c: Context, pct: Int) {
        val v = pct.takeIf { it in FONT_SCALES } ?: 100
        prefs(c).edit().putInt("font_scale", v).commit()
        _fontScale.value = v
    }

    fun store(c: Context, space: String = MINE): FamilyStore = synchronized(this) {
        stores.getOrPut(space) {
            val app = c.applicationContext
            if (space == DEMO) FamilyStore(FamilyDb.open(app, DEMO_DB), app.filesDir, "undo-demo.json")
            else FamilyStore(FamilyDb.open(app), app.filesDir).also { watchFilled(app, it) }
        }
    }

    /**
     * التذكير ما ينبّه في يوم فيه تسجيل: بعد كل حفظ في بياناتك (مو التجريبية) نرسل الأيام المعبّاة من أمس وطالع.
     */
    private fun watchFilled(app: Context, s: FamilyStore) {
        s.scope.launch {
            s.state
                .filter { it.status == FamilyStore.Status.Ok }
                .map { st -> filledDays(st.data) }
                .distinctUntilChanged()
                .collect { days -> withContext(Dispatchers.IO) { runCatching { Reminders.update(app, null, null, null, days) } } }
        }
    }

    fun filledDays(d: io.github.emadqi.familytracker.data.FamilyData, today: java.time.LocalDate = java.time.LocalDate.now()): List<String> {
        val from = today.minusDays(1).toString()
        return d.entries.asSequence().map { it.date }.filter { it >= from }.toSortedSet().toList().takeLast(60)
    }

    /** الضغط على تنبيه التذكير: يفتح تسجيل اليوم في بياناتك. */
    private val _openToday = MutableStateFlow(0)
    val openToday: StateFlow<Int> = _openToday.asStateFlow()
    /** آخر طلب انفتح (في التطبيق كله، مو في الشاشة) */
    var handledOpen = 0
    var handledTab = 0
    fun requestToday(c: Context) {
        Reminders.dismiss(c) // «سجّل الآن» زر داخل التنبيه، وأندرويد ما يقفل التنبيه معه لحاله
        if (_space.value != MINE) setSpace(c, MINE)
        _openToday.value++
    }

    /** من اختصار الأيقونة: يفتح تبويب معيّن (share أو summary) في بياناتك. */
    private val _wantTab = MutableStateFlow(0 to "")
    val wantTab: StateFlow<Pair<Int, String>> = _wantTab.asStateFlow()
    fun requestTab(c: Context, tab: String) {
        if (_space.value != MINE) setSpace(c, MINE)
        _wantTab.value = (_wantTab.value.first + 1) to tab
    }

    fun hasDemo(c: Context) = c.applicationContext.getDatabasePath(DEMO_DB).exists()

    fun setSpace(c: Context, s: String) {
        prefs(c).edit().putString("space", s).commit()
        _space.value = s
    }

    fun setLook(c: Context, l: String) {
        prefs(c).edit().putString("look", l).commit()
        _look.value = l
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
            _demoExists.value = true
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
        _demoExists.value = hasDemo(app)
    }

    /** للاختبارات بس: يقفل القواعد عشان الفتحة الجاية تقرأ من القرص من جديد. */
    fun resetForTests(): Unit = synchronized(this) {
        stores.values.forEach { it.close() }
        stores.clear()
        started = false
        _space.value = MINE
        _theme.value = "auto"
        _look.value = "grouped"
        _backup.value = Backup()
        _fontScale.value = 100
        _hideRecents.value = false
    }
}
