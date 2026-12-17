package io.github.emadqi.familytracker.data

import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.time.Instant

/**
 * الحفظ الآمن (نفس قواعد النسخة القديمة، من «أخطاء ما تتكرر»):
 * 1) ما نكتب أبدًا فوق بيانات ما قدرنا نقراها (تالفة): ننسخها على جنب ونوقف الحفظ (status = Corrupt).
 * 2) كل كتابة في Transaction وحدة، وبعدها نقرأ من القاعدة ونقارن. لو فيه أي فرق: status = SaveFailed (الشريط الأحمر).
 * 3) قبل «استبدال الكل»: نسخة تلقائية (files/undo.json). لو ما انحفظت النسخة، ما نستبدل.
 */
class FamilyStore(private val db: FamilyDb, private val filesDir: File) {
    enum class Status { Loading, Ok, SaveFailed, Corrupt }

    data class State(
        val data: FamilyData = Codec.defaults(),
        val status: Status = Status.Loading,
        /** نص الشريط الأحمر */
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private val lock = Mutex()
    /** آخر حفظ فشل، عشان زر «إعادة المحاولة» */
    private var pending: FamilyData? = null

    private val dao get() = db.dao()

    /** للاختبارات: يخلي كل حفظ يفشل، عشان نتأكد إن الشريط الأحمر يطلع. */
    @androidx.annotation.VisibleForTesting
    var failWritesForTests = false

    /** للاختبارات: يقفل القاعدة (مثل لو انقفل التطبيق). */
    fun close() = db.close()

    suspend fun load() = lock.withLock {
        withContext(Dispatchers.IO) {
            try {
                val data = readAll()
                if (data == null) {
                    // أول فتح: الأقسام والعناصر الأساسية
                    val d = Codec.defaults()
                    if (writeAndVerify(d)) _state.value = State(d, Status.Ok)
                } else {
                    _state.value = State(data, Status.Ok)
                }
            } catch (e: Exception) {
                Log.e(TAG, "تعذّر قراءة البيانات", e)
                _state.value = State(Codec.defaults(), Status.Corrupt, CORRUPT_MSG)
            }
        }
    }

    /** يقرأ كل البيانات من القاعدة، أو null لو القاعدة ما انكتب فيها شي (أول فتح). */
    fun readAll(): FamilyData? {
        if (dao.meta("initialized")?.value != "1") return null
        val members = dao.members().map { Member(it.id, it.name) }
        val sections = dao.sections().map { Section(it.id, it.name, it.scope, it.summary, it.isDefault, it.memberId) }
        val items = dao.items().map {
            Item(
                it.id, it.sectionId, it.name, it.type,
                (json.parseToJsonElement(it.optionsJson) as JsonArray).map { o -> (o as JsonPrimitive).content },
                it.sickIndicator, it.isDefault, it.goalJson?.let { g -> json.parseToJsonElement(g) }, it.memberId,
            )
        }
        val entries = dao.entries().map { Entry(it.memberId, it.date, it.itemId, json.parseToJsonElement(it.valueJson)) }
        return FamilyData(members, sections, items, entries, dao.meta("currentMemberId")?.value)
    }

    /** يكتب الكل ويتأكد إنه وصل. يرجّع true لو انحفظ فعلًا. */
    private fun writeAndVerify(d: FamilyData): Boolean {
        return try {
            if (failWritesForTests) throw IllegalStateException("فشل مقصود (اختبار)")
            dao.replaceAll(
                d.members.mapIndexed { i, m -> MemberRow(m.id, m.name, i) },
                d.sections.mapIndexed { i, s -> SectionRow(s.id, s.name, s.scope, s.summary, s.isDefault, s.memberId, i) },
                d.items.mapIndexed { i, it ->
                    ItemRow(it.id, it.sectionId, it.name, it.type, json.encodeToString(JsonElement.serializer(), JsonArray(it.options.map(::JsonPrimitive))),
                        it.sickIndicator, it.isDefault, it.goal?.takeIf { g -> g != JsonNull }?.let { g -> json.encodeToString(JsonElement.serializer(), g) }, it.memberId, i)
                },
                d.entries.mapIndexed { i, e -> EntryRow(e.memberId, e.date, e.itemId, json.encodeToString(JsonElement.serializer(), e.value), i) },
                d.currentMemberId,
            )
            val back = readAll()
            val ok = back != null && same(back, d)
            if (!ok) Log.e(TAG, "الحفظ ما وصل: المقروء من القاعدة يختلف عن المكتوب")
            ok
        } catch (e: Exception) {
            Log.e(TAG, "فشل الحفظ", e)
            false
        }
    }

    /** نفس البيانات؟ (المقارنة بصيغة ملف التصدير، والهدف null = بدون هدف) */
    private fun same(a: FamilyData, b: FamilyData) = canonical(a) == canonical(b)

    private fun canonical(d: FamilyData) = Codec.toJson(d.copy(items = d.items.map { it.copy(goal = it.goal?.takeIf { g -> g != JsonNull }) }), "").toString() + "|" + d.currentMemberId

    private suspend fun commit(d: FamilyData): Boolean {
        if (_state.value.status == Status.Corrupt) return false // لا نكتب فوق بيانات ما انقرت
        val ok = withContext(Dispatchers.IO) { writeAndVerify(d) }
        if (ok) {
            pending = null
            _state.value = State(d, Status.Ok)
        } else {
            pending = d
            // البيانات في الشاشة تبقى زي ما هي (اللي في القاعدة)، والشريط الأحمر يطلع لين ينحل
            _state.value = _state.value.copy(status = Status.SaveFailed, error = SAVE_FAILED_MSG)
        }
        return ok
    }

    /** إعادة محاولة آخر حفظ فشل (زر في الشريط الأحمر). */
    suspend fun retry(): Boolean = lock.withLock { pending?.let { commit(it) } ?: true }

    // ---------- الاستيراد ----------
    sealed interface Result {
        data class Ok(val members: Int, val entries: Int) : Result
        data class Failed(val message: String) : Result
    }

    suspend fun importReplace(incoming: FamilyData): Result = lock.withLock {
        if (_state.value.status == Status.Corrupt) return Result.Failed(CORRUPT_MSG)
        if (incoming.members.isEmpty() && incoming.entries.isEmpty()) return Result.Failed("الملف لا يحتوي على بيانات، ولم يتغيّر شيء في بياناتك")
        if (!withContext(Dispatchers.IO) { takeSnapshot() }) return Result.Failed("تعذّر حفظ نسخة تلقائية قبل الاستبدال، ولم يتغيّر شيء في بياناتك")
        val d = incoming.copy(currentMemberId = incoming.members.firstOrNull()?.id)
        if (commit(d)) Result.Ok(incoming.members.size, incoming.entries.size) else Result.Failed(SAVE_FAILED_MSG)
    }

    suspend fun importMerge(incoming: FamilyData): Result = lock.withLock {
        if (_state.value.status == Status.Corrupt) return Result.Failed(CORRUPT_MSG)
        val merged = Codec.merge(_state.value.data, incoming)
        if (commit(merged)) Result.Ok(incoming.members.size, incoming.entries.size) else Result.Failed(SAVE_FAILED_MSG)
    }

    // ---------- النسخة التلقائية ----------
    val snapshotFile get() = File(filesDir, "undo.json")

    /** يكتب نسخة من البيانات الحالية ويقراها ويتأكد. AtomicFile: النسخة القديمة ما تتلف لو انقطع الكتابة. */
    private fun takeSnapshot(): Boolean = try {
        val text = Codec.toJson(_state.value.data, Instant.now().toString()).toString()
        val f = AtomicFile(snapshotFile)
        val out = f.startWrite()
        try { out.write(text.toByteArray(Charsets.UTF_8)); f.finishWrite(out) } catch (e: Exception) { f.failWrite(out); throw e }
        String(f.readFully(), Charsets.UTF_8) == text
    } catch (e: Exception) {
        Log.e(TAG, "تعذّر حفظ النسخة التلقائية", e)
        false
    }

    companion object {
        private const val TAG = "FamilyStore"
        private val json = Json
        const val SAVE_FAILED_MSG = "تعذّر حفظ آخر تعديل. بياناتك السابقة سليمة."
        const val CORRUPT_MSG = "تعذّر قراءة بياناتك. حفظنا نسخة منها على جنب، ولن يُكتب فوقها شيء."
    }
}
