package io.github.emadqi.familytracker.data

import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
class FamilyStore(private val db: FamilyDb, private val filesDir: File, private val undoName: String = "undo.json") {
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

    /**
     * الحفظ من الشاشة يمشي هنا، مو في الشاشة نفسها: لو انتقل المستخدم لشاشة ثانية قبل ما يخلص الحفظ، يكمل.
     * Main.immediate + Mutex (بالدور): التعديلات تنحفظ بنفس ترتيبها.
     */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** آخر حفظ فشل، عشان زر «إعادة المحاولة» */
    private var pending: (suspend () -> Boolean)? = null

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
    fun readAll(): FamilyData? = db.runInTransaction<FamilyData?> { readAllNow() }

    /**
     * داخل Transaction: كل الجداول من نفس اللحظة. بدونها، قراءة كبيرة (آلاف السجلات تنقرى على دفعات)
     * مع حفظ في نفس الوقت تطلّع بيانات مخلوطة أو SQLiteBlobTooBigException (صار في اختبار المحاكي 18 ديسمبر).
     */
    private fun readAllNow(): FamilyData? {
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

    private suspend fun commit(d: FamilyData): Boolean =
        apply(d, { writeAndVerify(d) }, retry = { lock.withLock { commit(d) } })

    /**
     * يكتب تعديل ويتأكد إنه وصل. لو نجح: الشاشة تاخذ البيانات الجديدة. لو فشل: الشاشة تبقى على اللي في القاعدة،
     * والشريط الأحمر يطلع ويبقى لين «إعادة المحاولة» تنجح.
     */
    private suspend fun apply(next: FamilyData, writeAndCheck: () -> Boolean, retry: suspend () -> Boolean): Boolean {
        if (_state.value.status == Status.Corrupt) return false // لا نكتب فوق بيانات ما انقرت
        val ok = withContext(Dispatchers.IO) {
            try {
                if (failWritesForTests) throw IllegalStateException("فشل مقصود (اختبار)")
                writeAndCheck()
            } catch (e: Exception) {
                Log.e(TAG, "فشل الحفظ", e)
                false
            }
        }
        if (ok) {
            pending = null
            _state.value = State(next, Status.Ok)
        } else {
            pending = retry
            _state.value = _state.value.copy(status = Status.SaveFailed, error = SAVE_FAILED_MSG)
        }
        return ok
    }

    /** تعديل صغير: كتابة في Transaction، وبعدها قراءة الصفوف اللي تغيّرت والتأكد منها. */
    private suspend fun small(next: (FamilyData) -> FamilyData?, write: (FamilyDao, FamilyData) -> Unit, check: (FamilyDao, FamilyData) -> Boolean): Boolean {
        val n = next(_state.value.data) ?: return true // ما فيه تغيير
        return apply(n, { db.runInTransaction { write(dao, n) }; check(dao, n) }, retry = { lock.withLock { small(next, write, check) } })
    }

    /** إعادة محاولة آخر حفظ فشل (زر في الشريط الأحمر). */
    suspend fun retry(): Boolean { val p = lock.withLock { pending } ?: return true; return p() }

    // ---------- تسجيل اليوم ----------
    /**
     * يحفظ قيمة عنصر في يوم (للعائلة أو لفرد). القيمة الفاضية (أو null) تمسح السجل، مثل الضغطة الثانية على خيار محدد.
     * القيمة تنظَّف بنفس قواعد الملف (Codec.cleanValue).
     */
    suspend fun setEntry(memberId: String, date: String, itemId: String, value: JsonElement?): Boolean =
        lock.withLock { setEntryLocked(memberId, date, itemId, value) }

    /**
     * يضيف خيار أو يشيله (اختيار متعدد، أو اختيار واحد والضغطة الثانية تلغيه، أو «مين حضر» بترتيب الأفراد).
     * الحساب هنا داخل القفل من آخر قيمة محفوظة، مو من الشاشة: لو ضغط خيارين بسرعة قبل ما يخلص حفظ الأول،
     * الثاني ينحسب فوق الأول وما يضيع (صار في اختبار المحاكي 18 ديسمبر).
     */
    suspend fun toggleEntry(memberId: String, date: String, itemId: String, option: String): Boolean = lock.withLock {
        val d = _state.value.data
        val item = d.items.firstOrNull { it.id == itemId } ?: return false
        val cur = d.entries.firstOrNull { it.memberId == memberId && it.date == date && it.itemId == itemId }?.value
        fun list(v: JsonElement?) = (v as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()
        fun arr(l: List<String>) = l.takeIf { it.isNotEmpty() }?.let { JsonArray(it.map(::JsonPrimitive)) }
        val next: JsonElement? = when (item.type) {
            "multi" -> list(cur).let { l -> arr(if (option in l) l - option else l + option) }
            "members" -> list(cur).let { l ->
                val chosen = if (option in l) l.toSet() - option else l.toSet() + option
                arr(d.members.map { it.id }.filter { it in chosen })
            }
            "select" -> if ((cur as? JsonPrimitive)?.content == option) null else JsonPrimitive(option)
            else -> return false
        }
        setEntryLocked(memberId, date, itemId, next)
    }

    private suspend fun setEntryLocked(memberId: String, date: String, itemId: String, value: JsonElement?): Boolean {
        val item = _state.value.data.items.firstOrNull { it.id == itemId } ?: return false
        if (!Codec.validDate(date)) return false
        val clean = value?.let { Codec.cleanValue(item.type, it, _state.value.data.members.map { m -> m.id }.toSet()) }
        val key = "$memberId|$date|$itemId"
        return small(
            next = { d ->
                val old = d.entries.indexOfFirst { it.key == key }
                when {
                    clean == null && old < 0 -> null
                    clean == null -> d.copy(entries = d.entries.filterIndexed { i, _ -> i != old })
                    old >= 0 && d.entries[old].value == clean -> null
                    old >= 0 -> d.copy(entries = d.entries.toMutableList().also { it[old] = Entry(memberId, date, itemId, clean) })
                    else -> d.copy(entries = d.entries + Entry(memberId, date, itemId, clean))
                }
            },
            write = { dao, _ -> writeEntry(dao, memberId, date, itemId, clean) },
            check = { dao, _ -> entryMatches(dao, memberId, date, itemId, clean) },
        )
    }

    private fun writeEntry(dao: FamilyDao, memberId: String, date: String, itemId: String, value: JsonElement?) {
        if (value == null) { dao.deleteEntry(memberId, date, itemId); return }
        val v = enc(value)
        if (dao.updateEntry(memberId, date, itemId, v) == 0) dao.insertEntries(listOf(EntryRow(memberId, date, itemId, v, dao.nextEntryPos())))
    }

    private fun entryMatches(dao: FamilyDao, memberId: String, date: String, itemId: String, value: JsonElement?): Boolean {
        val row = dao.entry(memberId, date, itemId)
        return if (value == null) row == null else row != null && json.parseToJsonElement(row.valueJson) == value
    }

    /** خيار جديد في قائمة («＋ إضافة»)، ويتحدد مباشرة لهذا اليوم. */
    suspend fun addOption(itemId: String, name: String, owner: String, date: String): Boolean = lock.withLock {
        val opt = name.trim().take(60)
        if (opt.isEmpty()) return false
        val item = _state.value.data.items.firstOrNull { it.id == itemId && (it.type == "multi" || it.type == "select") } ?: return false
        val options = if (opt in item.options) item.options else (item.options + opt).take(50)
        val key = "$owner|$date|$itemId"
        val current = _state.value.data.entries.firstOrNull { it.key == key }?.value
        val value: JsonElement = if (item.type == "multi") {
            val list = ((current as? JsonArray)?.map { (it as JsonPrimitive).content } ?: emptyList())
            JsonArray((list + opt).distinct().map(::JsonPrimitive))
        } else JsonPrimitive(opt)
        small(
            next = { d ->
                val items = d.items.map { if (it.id == itemId) it.copy(options = options) else it }
                val idx = d.entries.indexOfFirst { it.key == key }
                val e = Entry(owner, date, itemId, value)
                d.copy(items = items, entries = if (idx >= 0) d.entries.toMutableList().also { it[idx] = e } else d.entries + e)
            },
            write = { dao, _ -> dao.setOptions(itemId, enc(JsonArray(options.map(::JsonPrimitive)))); writeEntry(dao, owner, date, itemId, value) },
            check = { dao, _ ->
                dao.item(itemId)?.optionsJson?.let { json.parseToJsonElement(it) } == JsonArray(options.map(::JsonPrimitive)) &&
                    entryMatches(dao, owner, date, itemId, value)
            },
        )
    }

    // ---------- الأفراد ----------
    suspend fun addMember(name: String): Boolean = lock.withLock {
        val n = name.trim().take(60)
        if (n.isEmpty()) return false
        val id = newId()
        small(
            next = { d -> d.copy(members = d.members + Member(id, n), currentMemberId = d.currentMemberId ?: id) },
            write = { dao, d -> dao.insertMembers(listOf(MemberRow(id, n, dao.nextMemberPos()))); dao.putMeta(MetaRow("currentMemberId", d.currentMemberId)) },
            check = { dao, d -> dao.member(id)?.name == n && dao.meta("currentMemberId")?.value == d.currentMemberId },
        )
    }

    suspend fun renameMember(id: String, name: String): Boolean = lock.withLock {
        val n = name.trim().take(60)
        if (n.isEmpty()) return false
        small(
            next = { d -> if (d.members.none { it.id == id && it.name != n }) null else d.copy(members = d.members.map { if (it.id == id) it.copy(name = n) else it }) },
            write = { dao, _ -> dao.renameMember(id, n) },
            check = { dao, _ -> dao.member(id)?.name == n },
        )
    }

    /** يحذف الفرد وكل سجلاته (بعد تأكيد في الواجهة). أقسامه وعناصره الخاصة ترجع لكل الأفراد، مثل النسخة القديمة. */
    suspend fun deleteMember(id: String): Boolean = lock.withLock {
        small(
            next = { d ->
                if (d.members.none { it.id == id }) return@small null
                val members = d.members.filter { it.id != id }
                d.copy(
                    members = members,
                    entries = d.entries.filter { it.memberId != id },
                    sections = d.sections.map { if (it.memberId == id) it.copy(memberId = null) else it },
                    items = d.items.map { if (it.memberId == id) it.copy(memberId = null) else it },
                    currentMemberId = if (d.currentMemberId == id) members.firstOrNull()?.id else d.currentMemberId,
                )
            },
            write = { dao, d ->
                dao.deleteEntriesOf(id); dao.deleteMember(id); dao.releaseSections(id); dao.releaseItems(id)
                dao.putMeta(MetaRow("currentMemberId", d.currentMemberId))
            },
            check = { dao, d -> dao.member(id) == null && dao.countEntriesOf(id) == 0 && dao.meta("currentMemberId")?.value == d.currentMemberId },
        )
    }

    /** الفرد المختار في شاشة «اليوم». */
    suspend fun setCurrentMember(id: String): Boolean = lock.withLock {
        small(
            next = { d -> if (d.currentMemberId == id || d.members.none { it.id == id }) null else d.copy(currentMemberId = id) },
            write = { dao, _ -> dao.putMeta(MetaRow("currentMemberId", id)) },
            check = { dao, _ -> dao.meta("currentMemberId")?.value == id },
        )
    }

    private fun enc(e: JsonElement) = json.encodeToString(JsonElement.serializer(), e)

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
    val snapshotFile get() = File(filesDir, undoName)

    /** وقت النسخة التلقائية (exportedAt داخلها)، أو null لو ما فيه نسخة. */
    fun snapshotTime(): String? = try {
        if (!snapshotFile.exists()) null
        else (Codec.json.parseToJsonElement(snapshotFile.readText()) as? kotlinx.serialization.json.JsonObject)
            ?.get("exportedAt")?.let { (it as? JsonPrimitive)?.content } ?: ""
    } catch (e: Exception) { "" }

    /**
     * «استرجاع بياناتي»: يرجّع البيانات كما كانت قبل آخر «استبدال الكل». ما ياخذ نسخة جديدة فوقها،
     * ولو انحفظ وتأكد تنمسح النسخة (مثل النسخة القديمة).
     */
    suspend fun restoreSnapshot(): Result = lock.withLock {
        if (_state.value.status == Status.Corrupt) return Result.Failed(CORRUPT_MSG)
        val text = try { withContext(Dispatchers.IO) { snapshotFile.readText() } } catch (e: Exception) { return Result.Failed("النسخة التلقائية غير موجودة") }
        val d = when (val p = Codec.parseFile(text)) {
            is Codec.Parsed.Data -> p.data
            else -> return Result.Failed("النسخة التلقائية تالفة، وتعذّر استرجاعها")
        }
        if (!commit(d.copy(currentMemberId = d.members.firstOrNull()?.id))) return Result.Failed(SAVE_FAILED_MSG)
        withContext(Dispatchers.IO) { snapshotFile.delete() }
        Result.Ok(d.members.size, d.entries.size)
    }

    fun deleteSnapshot() = snapshotFile.delete()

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

        /** معرّف جديد بنفس شكل النسخة القديمة (حروف وأرقام، يقبله ملف التصدير). */
        fun newId(): String {
            val r = java.util.UUID.randomUUID().toString().replace("-", "").take(7)
            return r + java.lang.Long.toString(System.currentTimeMillis(), 36).takeLast(4)
        }
        private val json = Json
        const val SAVE_FAILED_MSG = "تعذّر حفظ آخر تعديل. بياناتك السابقة سليمة."
        const val CORRUPT_MSG = "تعذّر قراءة بياناتك. حفظنا نسخة منها على جنب، ولن يُكتب فوقها شيء."
    }
}
