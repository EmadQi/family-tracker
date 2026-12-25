package io.github.emadqi.familytracker.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * ملف بيانات سجل العائلة (نفس صيغة التصدير في النسخة القديمة):
 * { app: 'family-tracker', version: 4, exportedAt, members, sections, items, entries }
 * وقراءته بنفس قواعد sanitize في app.js بالضبط: أي شي غلط ينشال بصمت، والصح يبقى كله.
 */
object Codec {
    const val APP = "family-tracker"
    const val MAX_FILE_BYTES = 25 * 1024 * 1024

    /** النص المحفوظ في ملفات المستخدمين، لا يتغيّر. اسمه على الشاشة في ui/Plain.kt */
    const val WEEKEND = "🛋️ ويكيند"
    val DAY_TYPES = listOf("🎒 دراسة", "💼 عمل", "🏖️ إجازة", WEEKEND)
    val ILLNESSES = listOf("زكام", "إنفلونزا", "التهاب حلق", "التهاب أذن", "نزلة معوية", "حساسية", "التهاب رئوي")
    val SYMPTOMS = listOf("😷 كحة", "🤧 رشح", "🤧 عطاس", "🌡️ حرارة", "🤕 صداع", "😣 ألم حلق", "👂 ألم أذن", "🤢 ترجيع", "💧 إسهال", "😖 مغص", "🥱 إرهاق", "💪 ألم جسم", "😮‍💨 ضيق تنفس", "👁️ حكة عين")
    val MEDS = listOf("💊 خافض حرارة", "💊 باراسيتامول", "💊 بروفين", "💉 مضاد حيوي", "👃 بخاخ أنف", "🫁 بخاخ تنفس", "💧 قطرة أذن", "🥤 محلول جفاف", "🌿 مضاد حساسية", "🧂 غرغرة")
    val VITAMINS = listOf("☀️ فيتامين د", "🍊 فيتامين سي", "🐟 أوميغا 3", "🩸 حديد", "⚡ زنك", "🦴 كالسيوم", "💊 متعدد الفيتامينات")
    val HOBBIES = listOf("⚽ كرة قدم", "🏊 سباحة", "🚴 دراجة", "🏃 مشي وجري", "📚 قراءة", "🎨 رسم", "🎮 ألعاب إلكترونية", "🧩 ألغاز وتركيب", "🎵 إنشاد وموسيقى", "🍳 طبخ", "🌱 زراعة", "📖 حفظ قرآن", "🧸 لعب حر")
    val EVENTS = listOf("🏠 زيارة الأهل", "👥 استقبال ضيوف", "🍽️ مطعم", "🏞️ نزهة وبرّ", "🛒 تسوق", "🎡 ملاهي وترفيه", "🎉 مناسبة", "🎂 عيد ميلاد", "🌙 عيد", "✈️ سفر")
    val WEATHER = listOf("☀️ مشمس", "🔥 حار", "🌤️ معتدل", "❄️ بارد", "🌧️ ممطر", "🌫️ غبار", "💧 رطب")

    val TYPES = setOf("multi", "select", "number", "boolean", "timerange", "members", "text")
    val SUMMARIES = setOf("illness", "fun", "general")

    private fun base(id: String, sectionId: String, name: String, type: String, options: List<String> = emptyList(), sick: Boolean = false) =
        Item(id, sectionId, name, type, options, sick, isDefault = true)

    /** الأقسام والعناصر الأساسية (نفس defaultData في app.js). */
    fun defaults() = FamilyData(
        members = emptyList(),
        sections = listOf(
            Section("events", "الفعاليات العائلية", "family", "fun", true),
            Section("weather", "الجو", "family", "general", true),
            Section("day", "نوع اليوم", "member", "general", true),
            Section("health", "الصحة", "member", "illness", true),
            Section("sleep", "النوم", "member", "general", true),
            Section("hobbies", "الهوايات", "member", "fun", true),
        ),
        items = listOf(
            base("familyEvent", "events", "فعالية اليوم", "multi", EVENTS),
            base("eventAbsent", "events", "غاب عن الفعالية", "members"),
            base("eventNote", "events", "ملاحظات (مثل سبب الغياب)", "text"),
            base("weather", "weather", "حالة الجو", "select", WEATHER),
            base("airTemp", "weather", "درجة حرارة الجو", "number"),
            base("dayType", "day", "نوع اليوم", "select", DAY_TYPES),
            base("absent", "day", "غياب عن الدراسة/العمل", "boolean"),
            base("symptoms", "health", "الأعراض", "multi", SYMPTOMS, true),
            base("illnessType", "health", "نوع المرض", "select", ILLNESSES, true),
            base("bodyTemp", "health", "حرارة الجسم", "number"),
            base("clinicVisit", "health", "زيارة مستشفى أو عيادة", "boolean", sick = true),
            base("meds", "health", "الأدوية", "multi", MEDS),
            base("vitamins", "health", "الفيتامينات", "multi", VITAMINS),
            base("sleep", "sleep", "النوم", "timerange"),
            base("hobbies", "hobbies", "هوايات اليوم", "multi", HOBBIES),
        ),
        entries = emptyList(),
        currentMemberId = null,
    )

    // ---------- أدوات صغيرة بنفس سلوك JavaScript ----------
    private val ID_RE = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val TIME_RE = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
    private val DATE_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    private fun JsonElement?.obj() = this as? JsonObject
    private fun JsonElement?.arr() = this as? JsonArray
    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.s(k: String) = this[k].str()
    private fun JsonObject.truthy(k: String): Boolean = when (val v = this[k]) {
        null, JsonNull -> false
        is JsonPrimitive -> if (v.isString) v.content.isNotEmpty() else v.booleanOrNull ?: (v.doubleOrNull?.let { it != 0.0 && !it.isNaN() } ?: false)
        else -> true
    }
    private fun cleanStr(v: JsonElement?, max: Int): String = v.str()?.trim()?.take(max) ?: ""

    fun validDate(v: String?): Boolean {
        if (v == null || !DATE_RE.matches(v)) return false
        return try { LocalDate.parse(v).toString() == v } catch (e: DateTimeParseException) { false }
    }

    /** مثل new Map(a.map(x => [x.id, x])).values(): المكان من أول ظهور، والقيمة من آخر ظهور. */
    private fun <T> uniq(list: List<T>, id: (T) -> String): List<T> {
        val m = LinkedHashMap<String, T>()
        for (x in list) m[id(x)] = x
        return m.values.toList()
    }

    private fun validObjects(v: JsonElement?): List<JsonObject> =
        v.arr()?.mapNotNull { it.obj() }?.filter { o -> o.s("id")?.let { ID_RE.matches(it) && it != FAMILY } == true } ?: emptyList()

    private fun cleanGoal(i: JsonObject, type: String): JsonElement? {
        val g = i["goal"].obj() ?: return null
        val kind = g.s("kind")
        val v = when (val raw = g["value"]) {
            is JsonPrimitive -> if (raw.isString) raw.content.trim().let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() } else raw.doubleOrNull ?: raw.booleanOrNull?.let { if (it) 1.0 else 0.0 }
            null, JsonNull -> if (raw == null) null else 0.0
            else -> null
        } ?: return null
        fun goal(k: String, value: Double) = buildJsonObject { put("kind", k); put("value", num(value)) }
        return when (type) {
            "number" -> if (kind == "min" || kind == "max") v.takeIf { it.isFinite() }?.let { goal(kind, it) } else null
            "timerange" -> if (kind == "hours" && v >= 0.5 && v <= 16) goal("hours", Math.round(v * 2) / 2.0) else null
            else -> if (kind == "week" && v == Math.floor(v) && v >= 1 && v <= 7) goal("week", v) else null
        }
    }

    /** رقم بنفس شكل JSON.stringify: 3 مو 3.0 */
    private fun num(v: Double): JsonPrimitive = if (v == Math.floor(v) && Math.abs(v) < 1e15) JsonPrimitive(v.toLong()) else JsonPrimitive(v)

    /**
     * ينظّف البيانات بنفس قواعد sanitize في app.js. يقبل ملف التصدير أو البيانات المحفوظة.
     */
    fun sanitize(d: JsonObject): FamilyData {
        val base = defaults()
        val baseSec = base.sections.associateBy { it.id }
        val baseItem = base.items.associateBy { it.id }

        val members = uniq(validObjects(d["members"]).map { m -> Member(m.s("id")!!, cleanStr(m["name"], 60).ifEmpty { "بدون اسم" }) }) { it.id }
        val memberIds = members.map { it.id }.toSet()

        val sections = uniq(base.sections + validObjects(d["sections"]).map { s ->
            val family = s.s("scope") == "family"
            val mid = s.s("memberId")
            Section(
                id = s.s("id")!!,
                name = cleanStr(s["name"], 60).ifEmpty { "قسم" },
                scope = if (family) "family" else "member",
                summary = s.s("summary")?.takeIf { it in SUMMARIES } ?: "general",
                isDefault = false,
                memberId = if (!family && mid != null && mid in memberIds) mid else null,
            )
        }) { it.id }.map { s -> baseSec[s.id]?.let { b -> s.copy(scope = b.scope, summary = b.summary, isDefault = true) } ?: s }
        val secIds = sections.map { it.id }.toSet()

        val items = uniq(base.items + validObjects(d["items"])
            .filter { i -> i.s("type") in TYPES && i.s("sectionId") in secIds }
            .map { i ->
                val type = i.s("type")!!
                val sectionId = i.s("sectionId")!!
                val opts = if ((type == "select" || type == "multi") && i["options"] is JsonArray)
                    i["options"]!!.jsonArrayOrEmpty().map { cleanStr(it, 60) }.filter { it.isNotEmpty() }.distinct().take(50) else emptyList()
                val mid = i.s("memberId")
                val memberOk = mid != null && mid in memberIds &&
                    sections.any { x -> x.id == sectionId && x.scope != "family" && x.memberId == null }
                Item(
                    id = i.s("id")!!, sectionId = sectionId,
                    name = cleanStr(i["name"], 80).ifEmpty { "عنصر" }, type = type,
                    options = opts, sickIndicator = i.truthy("sickIndicator"), isDefault = false,
                    goal = cleanGoal(i, type) ?: JsonNull, memberId = if (memberOk) mid else null,
                )
            }) { it.id }.map { i ->
            val b = baseItem[i.id] ?: return@map i
            i.copy(type = b.type, sectionId = b.sectionId, isDefault = true, options = (b.options + i.options).distinct())
        }

        val scopeOf = sections.associate { it.id to it.scope }
        val byId = items.associateBy { it.id }
        val entries = LinkedHashMap<String, Entry>()
        for (el in d["entries"].arr() ?: JsonArray(emptyList())) {
            val e = el.obj() ?: continue
            val date = e.s("date")
            if (!validDate(date)) continue
            val it = byId[e.s("itemId")] ?: continue
            val memberId = e["memberId"].str()
            val family = scopeOf[it.sectionId] == "family"
            if (if (family) memberId != FAMILY else memberId == null || memberId !in memberIds) continue
            val value: JsonElement = cleanValue(it.type, e["value"], memberIds) ?: continue
            val entry = Entry(memberId!!, date!!, it.id, value)
            entries[entry.key] = entry
        }
        val current = d.s("currentMemberId")
        return FamilyData(
            members, sections, items, entries.values.toList(),
            currentMemberId = if (current != null && current in memberIds) current else members.firstOrNull()?.id,
        )
    }

    private fun JsonElement.jsonArrayOrEmpty(): List<JsonElement> = (this as? JsonArray) ?: emptyList()

    /** قيمة سجل حسب نوع العنصر، أو null لو غير صالحة (فينشال السجل). */
    fun cleanValue(type: String, v: JsonElement?, memberIds: Set<String>): JsonElement? = when (type) {
        "boolean" -> if (v is JsonPrimitive && !v.isString && v.booleanOrNull == true) JsonPrimitive(true) else null
        "number" -> {
            val p = v as? JsonPrimitive
            val d = when {
                p == null || p is JsonNull -> null
                p.isString -> p.content.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
                p.booleanOrNull != null -> null
                else -> p.doubleOrNull
            }
            if (d != null && d.isFinite()) num(d) else null
        }
        "multi" -> v.arr()?.map { cleanStr(it, 60) }?.filter { it.isNotEmpty() }?.distinct()?.take(20)
            ?.takeIf { it.isNotEmpty() }?.let { l -> buildJsonArray { l.forEach { add(JsonPrimitive(it)) } } }
        "timerange" -> v.obj()?.let { o ->
            val from = o.s("from"); val to = o.s("to")
            if (from != null && to != null && TIME_RE.matches(from) && TIME_RE.matches(to)) buildJsonObject { put("from", from); put("to", to) } else null
        }
        "members" -> v.arr()?.mapNotNull { it.str() }?.filter { it in memberIds }?.distinct()
            ?.takeIf { it.isNotEmpty() }?.let { l -> buildJsonArray { l.forEach { add(JsonPrimitive(it)) } } }
        else -> cleanStr(v, 1000).takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) }
    }

    // ---------- التصدير ----------
    fun toJson(d: FamilyData, exportedAt: String, memberIds: Set<String>? = null): JsonObject = buildJsonObject {
        fun keep(id: String) = memberIds == null || id in memberIds
        put("app", APP)
        put("version", 4)
        put("exportedAt", exportedAt)
        put("members", buildJsonArray { d.members.filter { keep(it.id) }.forEach { m -> add(buildJsonObject { put("id", m.id); put("name", m.name) }) } })
        put("sections", buildJsonArray {
            d.sections.forEach { s ->
                add(buildJsonObject {
                    put("id", s.id); put("name", s.name); put("scope", s.scope); put("summary", s.summary); put("isDefault", s.isDefault)
                    s.memberId?.let { put("memberId", it) }
                })
            }
        })
        put("items", buildJsonArray {
            d.items.forEach { i ->
                add(buildJsonObject {
                    put("id", i.id); put("sectionId", i.sectionId); put("name", i.name); put("type", i.type)
                    put("options", buildJsonArray { i.options.forEach { add(JsonPrimitive(it)) } })
                    put("sickIndicator", i.sickIndicator); put("isDefault", i.isDefault)
                    if (!i.isDefault || (i.goal != null && i.goal != JsonNull)) put("goal", i.goal ?: JsonNull)
                    i.memberId?.let { put("memberId", it) }
                })
            }
        })
        put("entries", buildJsonArray {
            d.entries.filter { keep(it.memberId) || it.memberId == FAMILY }.forEach { e ->
                add(buildJsonObject { put("memberId", e.memberId); put("date", e.date); put("itemId", e.itemId); put("value", e.value) })
            }
        })
    }

    // ---------- قراءة ملف ----------
    sealed interface Parsed {
        data class Data(val data: FamilyData) : Parsed
        data class Locked(val box: JsonObject) : Parsed
        data class Bad(val message: String) : Parsed
    }

    internal val json = Json { isLenient = false }

    fun parseFile(text: String): Parsed {
        val root = try { json.parseToJsonElement(text) } catch (e: Exception) { return Parsed.Bad("الملف غير صالح") }
        val o = root.obj() ?: return Parsed.Bad("هذا ليس ملف بيانات من سجل العائلة")
        if (o.s("app") == APP && o.s("enc") == "aes-gcm") return Parsed.Locked(o)
        return parseData(o)
    }

    fun parseData(o: JsonObject): Parsed {
        if (o.s("app") != APP || o["members"] !is JsonArray || o["items"] !is JsonArray || o["entries"] !is JsonArray)
            return Parsed.Bad("هذا ليس ملف بيانات من سجل العائلة")
        return try { Parsed.Data(sanitize(o)) } catch (e: Exception) { Parsed.Bad("الملف تالف، ولم يتغيّر شيء في بياناتك") }
    }

    fun parseDecrypted(text: String): Parsed {
        val o = try { json.parseToJsonElement(text).obj() } catch (e: Exception) { null } ?: return Parsed.Bad("الملف تالف، ولم يتغيّر شيء في بياناتك")
        return parseData(o)
    }

    /**
     * الدمج مثل app.js: الأفراد والأقسام والعناصر بالمعرّف (الجديد يكمّل القديم ويغلبه)، والسجلات بالمفتاح، وبعدها تنظيف.
     */
    fun merge(current: FamilyData, incoming: FamilyData): FamilyData {
        val a = toJson(current, "")
        val b = toJson(incoming, "")
        fun byId(k: String): JsonArray {
            val m = LinkedHashMap<String, JsonObject>()
            for (x in a[k]!!.jsonArrayOrEmpty()) m[x.obj()!!.s("id")!!] = x.obj()!!
            for (x in b[k]!!.jsonArrayOrEmpty()) { val o = x.obj()!!; val id = o.s("id")!!; m[id] = JsonObject((m[id] ?: JsonObject(emptyMap())) + o) }
            return JsonArray(m.values.toList())
        }
        val entries = LinkedHashMap<String, JsonElement>()
        for (x in a["entries"]!!.jsonArrayOrEmpty() + b["entries"]!!.jsonArrayOrEmpty()) {
            val o = x.obj()!!
            entries["${o.s("memberId")}|${o.s("date")}|${o.s("itemId")}"] = o
        }
        val merged = JsonObject(mapOf(
            "app" to JsonPrimitive(APP),
            "members" to byId("members"), "sections" to byId("sections"), "items" to byId("items"),
            "entries" to JsonArray(entries.values.toList()),
            "currentMemberId" to (current.currentMemberId?.let { JsonPrimitive(it) } ?: JsonNull),
        ))
        return sanitize(merged)
    }
}
