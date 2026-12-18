package io.github.emadqi.familytracker.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * العائلة التجريبية: 5 أفراد لمدة 3 سنوات تنتهي اليوم. نفس طريقة buildSample في النسخة القديمة
 * (نفس الأرقام العشوائية الثابتة)، **بدون قسم «الرياضة»** (قرار 18 ديسمبر: المشي والسباحة والدراجة في «الهوايات» بس).
 */
object Demo {
    private class Person(val name: String, val born: String, val adult: Double?, val vit: List<Pair<String, Double>>, val hob: List<Pair<String, Double>>) {
        val id = FamilyStore.newId()
    }

    private class Kind(val len: IntRange, val fever: Double, val kids: Boolean = false, val sym: List<String>, val meds: List<String>)

    private val KINDS = linkedMapOf(
        "زكام" to Kind(3..6, 0.3, sym = listOf("🤧 رشح", "🤧 عطاس", "😷 كحة"), meds = listOf("💊 خافض حرارة", "👃 بخاخ أنف")),
        "إنفلونزا" to Kind(5..8, 0.9, sym = listOf("🌡️ حرارة", "💪 ألم جسم", "😷 كحة", "🥱 إرهاق"), meds = listOf("💊 باراسيتامول", "💊 بروفين")),
        "التهاب حلق" to Kind(3..6, 0.6, sym = listOf("😣 ألم حلق", "🌡️ حرارة", "🤕 صداع"), meds = listOf("💉 مضاد حيوي", "🧂 غرغرة")),
        "التهاب أذن" to Kind(4..7, 0.6, kids = true, sym = listOf("👂 ألم أذن", "🌡️ حرارة"), meds = listOf("💧 قطرة أذن", "💉 مضاد حيوي")),
        "نزلة معوية" to Kind(2..4, 0.4, sym = listOf("💧 إسهال", "🤢 ترجيع", "😖 مغص"), meds = listOf("🥤 محلول جفاف")),
        "حساسية" to Kind(2..5, 0.0, sym = listOf("🤧 عطاس", "👁️ حكة عين", "😷 كحة"), meds = listOf("🌿 مضاد حساسية")),
        "التهاب رئوي" to Kind(8..10, 1.0, sym = listOf("🌡️ حرارة", "😮‍💨 ضيق تنفس", "😷 كحة"), meds = listOf("💉 مضاد حيوي", "🫁 بخاخ تنفس", "💊 خافض حرارة")),
    )

    fun build(today: LocalDate = LocalDate.now()): FamilyData {
        var seed = 20261123L
        fun rnd(): Double { seed = (seed * 16807) % 2147483647; return seed / 2147483647.0 }
        fun <T> pick(a: List<T>): T = a[(rnd() * a.size).toInt()]
        fun between(a: Double, b: Double) = a + rnd() * (b - a)
        fun <T> weighted(pairs: List<Pair<T, Double>>): T {
            var r = rnd() * pairs.sumOf { it.second }
            for ((v, w) in pairs) { r -= w; if (r <= 0) return v }
            return pairs[0].first
        }
        fun pad(n: Int) = n.toString().padStart(2, '0')
        fun hm(min: Double): String {
            val m = ((Math.round(min / 5) * 5 + 1440) % 1440).toInt()
            return "${pad(m / 60 % 24)}:${pad(m % 60)}"
        }
        val d = Codec.defaults()

        val people = listOf(
            Person("أنا", "1987-04-10", 0.4, listOf("🐟 أوميغا 3" to 0.5), listOf("🏃 مشي وجري" to 3.0, "⚽ كرة قدم" to 2.0, "📚 قراءة" to 2.0, "🚴 دراجة" to 1.0)),
            Person("الزوجة", "1990-08-02", 0.5, listOf("☀️ فيتامين د" to 0.75, "🩸 حديد" to 0.3), listOf("📚 قراءة" to 3.0, "🍳 طبخ" to 3.0, "🌱 زراعة" to 2.0, "🏃 مشي وجري" to 2.0)),
            Person("سارة", "2016-02-14", null, listOf("💊 متعدد الفيتامينات" to 0.4), listOf("🎨 رسم" to 3.0, "📚 قراءة" to 2.0, "🏊 سباحة" to 2.0, "🎮 ألعاب إلكترونية" to 2.0, "📖 حفظ قرآن" to 2.0)),
            Person("عمر", "2020-09-03", null, listOf("💊 متعدد الفيتامينات" to 0.3), listOf("⚽ كرة قدم" to 3.0, "🎮 ألعاب إلكترونية" to 3.0, "🚴 دراجة" to 2.0, "🧩 ألغاز وتركيب" to 2.0)),
            Person("ليان", "2023-05-20", null, listOf("☀️ فيتامين د" to 0.85), listOf("🧸 لعب حر" to 4.0, "🧩 ألغاز وتركيب" to 1.0)),
        )

        val DAYS = 365 * 3
        val start = today.minusDays((DAYS - 1).toLong())
        val days = (0 until DAYS).map { start.plusDays(it.toLong()) }
        val dates = days.map { it.toString() }
        fun age(p: Person, t: LocalDate) = ChronoUnit.DAYS.between(LocalDate.parse(p.born), t) / 365.25
        fun frailty(p: Person, t: LocalDate): Double {
            p.adult?.let { return it }
            val a = age(p, t)
            return if (a < 1) 1.9 else if (a < 3) 1.6 else if (a < 6) 1.3 else 1.05
        }
        val SEASON = doubleArrayOf(2.3, 2.1, 1.5, 1.0, 0.8, 0.5, 0.6, 0.5, 1.7, 1.3, 1.6, 2.2)
        val out = LinkedHashMap<String, Entry>()
        fun put(memberId: String, date: String, itemId: String, value: JsonElement) {
            out["$memberId|$date|$itemId"] = Entry(memberId, date, itemId, value)
        }
        fun arr(l: Collection<String>) = JsonArray(l.map(::JsonPrimitive))
        val busyUntil = people.associate { it.id to -1 }.toMutableMap()
        data class Q(val t: Int, val p: Person, val k: String)
        val queued = mutableListOf<Q>()

        // سفر صيفي كل سنة (للعائلة كلها) في شهر يوليو
        val travel = HashMap<Int, String>()
        for (st in dates.indices.filter { dates[it].substring(5) == "07-01" }) {
            val s0 = st + (rnd() * 15).toInt(); val len = 7 + (rnd() * 4).toInt()
            val where = pick(listOf("أبها", "الطائف", "العلا", "دبي", "البحرين", "إسطنبول"))
            for (j in 0 until len) if (s0 + j < DAYS) travel[s0 + j] = where
        }
        // إجازات الكبار
        val leave = people.filter { it.adult != null }.associate { it.id to HashSet<Int>() }
        for (set in leave.values) for (y in 0 until 3) {
            val st = (rnd() * 330).toInt(); val len = 3 + (rnd() * 4).toInt()
            for (j in 0 until len) set.add(y * 365 + st + j)
        }
        fun dayTypeOf(p: Person, t: Int): String? {
            val dt = days[t]; val wd = dt.dayOfWeek.value % 7 // 0 = الأحد مثل getDay
            if (wd == 5 || wd == 6) return "🛋️ ويكيند"
            if (p.adult != null) return if (leave.getValue(p.id).contains(t) || travel.containsKey(t)) "🏖️ إجازة" else "💼 عمل"
            if (age(p, dt) < 4) return null
            val mo = dt.monthValue - 1; val day = dt.dayOfMonth
            val summer = (mo == 5 && day >= 15) || mo == 6 || (mo == 7 && day < 20)
            val midBreak = mo == 0 && day in 14..24
            return if (summer || midBreak || travel.containsKey(t)) "🏖️ إجازة" else "🎒 دراسة"
        }

        fun episode(p: Person, t: Int, kName: String, secondary: Boolean = false) {
            val k = KINDS.getValue(kName)
            val len = Math.round(between(k.len.first.toDouble(), k.len.last.toDouble())).toInt()
            busyUntil[p.id] = t + len + 3
            val visit = kName == "التهاب رئوي" || rnd() < (if (p.adult != null) 0.25 else 0.5)
            var j = 0
            while (j < len && t + j < DAYS) {
                val date = dates[t + j]
                if (j > 0 && j < len - 1 && rnd() < 0.12) { j++; continue } // يوم نُسي تسجيله
                val s = linkedSetOf(pick(k.sym)); if (rnd() < 0.5) s.add(pick(k.sym))
                put(p.id, date, "symptoms", arr(s))
                if (j == 0) put(p.id, date, "illnessType", JsonPrimitive(kName))
                if (j < len * 0.6 && rnd() < k.fever) {
                    val temp = Math.round((39.4 - j * 0.35 - rnd() * 0.8) * 10) / 10.0
                    put(p.id, date, "bodyTemp", JsonPrimitive(maxOf(37.6, temp)))
                }
                if (rnd() < 0.6) put(p.id, date, "meds", arr(listOf(pick(k.meds))))
                if (visit && (j == 1 || (kName == "التهاب رئوي" && j == 4))) put(p.id, date, "clinicVisit", JsonPrimitive(true))
                if (dayTypeOf(p, t + j) in setOf("💼 عمل", "🎒 دراسة") && j < 3 && rnd() < 0.7) put(p.id, date, "absent", JsonPrimitive(true))
                j++
            }
            if (!secondary) for (q in people) if (q !== p && rnd() < (if (q.adult != null) 0.2 else 0.35)) queued.add(Q(t + 2 + (rnd() * 3).toInt(), q, kName))
        }

        val lian = people[4]
        val pneumoniaT = dates.indices.firstOrNull { it > 400 && dates[it].substring(5, 7) == "01" } ?: -1
        for (t in 0 until DAYS) {
            val date = dates[t]; val month = days[t].monthValue - 1
            for (p in people) {
                if (date < p.born || busyUntil.getValue(p.id) >= t) continue
                if (p === lian && t == pneumoniaT) { episode(p, t, "التهاب رئوي"); continue }
                if (p === people[3] && t == DAYS - 6) { episode(p, t, "زكام"); continue }
                val q = queued.firstOrNull { it.p === p && it.t == t }
                if (q != null) {
                    val k = if (KINDS.getValue(q.k).kids && p.adult != null) "زكام" else if (q.k == "التهاب رئوي") "زكام" else q.k
                    episode(p, t, k, secondary = true); continue
                }
                if (rnd() < 0.0085 * SEASON[month] * frailty(p, days[t])) {
                    var k = pick(listOf("زكام", "زكام", "إنفلونزا", "التهاب حلق", "التهاب أذن", "نزلة معوية", "حساسية"))
                    if (KINDS.getValue(k).kids && p.adult != null) k = "زكام"
                    if (k == "حساسية" && month !in listOf(2, 3, 4) && rnd() < 0.7) k = "زكام"
                    episode(p, t, k)
                }
            }
        }

        // يوم كل فرد: نوع اليوم، النوم، الفيتامينات، الهوايات
        dates.forEachIndexed { t, date ->
            val mo = days[t].monthValue - 1
            for (p in people) {
                if (date < p.born) continue
                val sick = out.containsKey("${p.id}|$date|symptoms")
                val a = age(p, days[t])
                val type = dayTypeOf(p, t)
                if (type != null && rnd() < 0.94) put(p.id, date, "dayType", JsonPrimitive(type))
                val busy = type == "💼 عمل" || type == "🎒 دراسة"
                if (rnd() < 0.8) {
                    var bed: Double; var wake: Double
                    if (p.adult != null) {
                        bed = if (busy) between(22 * 60 + 30.0, 23 * 60 + 45.0) else between(23 * 60 + 30.0, 25 * 60.0)
                        wake = if (busy) between(5 * 60 + 45.0, 6 * 60 + 30.0) else between(7 * 60 + 30.0, 9 * 60 + 30.0)
                    } else if (a < 4) {
                        bed = between(19 * 60 + 30.0, 20 * 60 + 45.0); wake = between(6 * 60 + 30.0, 7 * 60 + 45.0)
                    } else {
                        bed = if (busy) between(20 * 60 + 30.0, 21 * 60 + 30.0) else between(21 * 60 + 30.0, 23 * 60.0)
                        wake = if (busy) between(6 * 60.0, 6 * 60 + 30.0) else between(8 * 60.0, 9 * 60 + 30.0)
                    }
                    if (sick) { bed -= 30; wake += 60 }
                    put(p.id, date, "sleep", buildJsonObject { put("from", hm(bed)); put("to", hm(wake)) })
                }
                val vits = p.vit.filter { (_, pr) -> rnd() < (if (p === lian && a > 1.5) pr * 0.35 else pr) }.map { it.first }.toMutableList()
                if (sick && rnd() < 0.5) vits.add("🍊 فيتامين سي")
                if (vits.isNotEmpty()) put(p.id, date, "vitamins", arr(vits))
                if (a >= 1.5) {
                    val chance = if (sick) 0.1 else if (busy) 0.35 else 0.7
                    if (rnd() < chance) {
                        val pool = p.hob.map { (h, w) -> h to (if (h == "🏊 سباحة" && mo in 5..7) w * 3 else w) }
                        val hs = linkedSetOf(weighted(pool)); if (rnd() < 0.35) hs.add(weighted(pool))
                        put(p.id, date, "hobbies", arr(hs))
                    }
                }
            }
        }

        // يوم العائلة: الجو والفعاليات
        val AVG = intArrayOf(14, 17, 21, 26, 32, 35, 36, 36, 33, 27, 20, 15)
        val SKY = listOf(
            listOf("❄️ بارد", "❄️ بارد", "🌤️ معتدل", "☀️ مشمس", "🌧️ ممطر"), listOf("❄️ بارد", "🌤️ معتدل", "☀️ مشمس", "🌧️ ممطر", "🌫️ غبار"), listOf("🌤️ معتدل", "☀️ مشمس", "🌫️ غبار", "🌧️ ممطر"),
            listOf("☀️ مشمس", "🌤️ معتدل", "🌫️ غبار", "🌧️ ممطر"), listOf("🔥 حار", "☀️ مشمس", "🌫️ غبار"), listOf("🔥 حار", "🔥 حار", "🌫️ غبار"), listOf("🔥 حار", "🔥 حار", "💧 رطب"), listOf("🔥 حار", "💧 رطب", "🌫️ غبار"),
            listOf("🔥 حار", "☀️ مشمس", "💧 رطب"), listOf("☀️ مشمس", "🌤️ معتدل", "🌫️ غبار"), listOf("🌤️ معتدل", "❄️ بارد", "🌧️ ممطر", "☀️ مشمس"), listOf("❄️ بارد", "❄️ بارد", "🌤️ معتدل", "🌧️ ممطر"),
        )
        val EIDS = listOf("2024-04-10", "2024-06-16", "2025-03-30", "2025-06-06", "2026-03-20", "2026-05-27").map(LocalDate::parse)
        val kids = people.filter { it.adult == null }
        dates.forEachIndexed { t, date ->
            val dt = days[t]; val mo = dt.monthValue - 1; val wd = dt.dayOfWeek.value % 7
            if (rnd() < 0.88) {
                val w = pick(SKY[mo])
                put(FAMILY, date, "weather", JsonPrimitive(w))
                val temp = Math.round(AVG[mo] + between(-4.0, 4.0) + (if (w == "🌧️ ممطر") -3 else if (w == "🔥 حار") 2 else 0)).toInt()
                put(FAMILY, date, "airTemp", JsonPrimitive(temp))
            }
            val anySick = people.any { out.containsKey("${it.id}|$date|symptoms") }
            val k = if (anySick) 0.5 else 1.0
            val ev = linkedSetOf<String>(); var note = ""
            val eid = EIDS.indexOfFirst { e -> ChronoUnit.DAYS.between(e, dt).let { it in 0..2 } }
            if (eid >= 0) { ev.add("🌙 عيد"); ev.add("🏠 زيارة الأهل"); if (dt == EIDS[eid]) note = "صلاة العيد ثم بيت الجد" }
            if (travel.containsKey(t)) { ev.add("✈️ سفر"); if (!travel.containsKey(t - 1)) note = "رحلة إلى ${travel[t]}" }
            else {
                if (wd == 5 && rnd() < 0.65 * k) { ev.add("🏠 زيارة الأهل"); if (note.isEmpty() && rnd() < 0.3) note = pick(listOf("غداء الجمعة عند بيت الجد", "عند بيت الخال", "عند بيت العمة")) }
                if ((wd == 4 || wd == 6) && rnd() < 0.22 * k) { ev.add("🍽️ مطعم"); if (note.isEmpty() && rnd() < 0.4) note = pick(listOf("مطعم إيطالي", "مشويات", "برجر", "مطعم بحري")) }
                if ((wd == 5 || wd == 6) && (mo >= 10 || mo <= 2) && rnd() < 0.3 * k) { ev.add("🏞️ نزهة وبرّ"); if (note.isEmpty() && rnd() < 0.4) note = pick(listOf("كشتة في البر", "نزهة في الحديقة", "شواء في الاستراحة")) }
                if (rnd() < 0.09 * k) ev.add("🛒 تسوق")
                if (rnd() < 0.05 * k) ev.add("👥 استقبال ضيوف")
                if ((wd == 5 || wd == 6) && rnd() < 0.06 * k) ev.add("🎡 ملاهي وترفيه")
                if (rnd() < 0.012) { ev.add("🎉 مناسبة"); note = pick(listOf("زواج قريب", "حفل تخرج", "عقيقة")) }
            }
            val bday = kids.firstOrNull { it.born.substring(5) == date.substring(5) && date > it.born }
            if (bday != null) { ev.add("🎂 عيد ميلاد"); if (note.isEmpty()) note = "عيد ميلاد ${bday.name}" }
            if (ev.isNotEmpty()) {
                put(FAMILY, date, "familyEvent", arr(ev))
                if ("✈️ سفر" !in ev && "🌙 عيد" !in ev) {
                    val away = mutableListOf<String>(); val reasons = mutableListOf<String>()
                    for (p in people) {
                        if (date < p.born) continue
                        if (out.containsKey("${p.id}|$date|symptoms") && rnd() < 0.7) {
                            away.add(p.id); reasons.add("${p.name} مريض${if (p.name == "أنا" || p.name == "عمر") "" else "ة"}")
                        } else if (p === people[0] && rnd() < 0.08) { away.add(p.id); reasons.add("أنا عندي عمل") }
                        else if (p === people[2] && rnd() < 0.05) { away.add(p.id); reasons.add("سارة عندها مذاكرة") }
                    }
                    // فعالية العائلة لا يغيب عنها أكثر من فردين
                    val a2 = away.take(2); val r2 = reasons.take(2)
                    if (a2.isNotEmpty()) {
                        put(FAMILY, date, "eventAbsent", arr(a2))
                        note = listOf(note, "غياب: ${r2.joinToString("، ")}").filter { it.isNotEmpty() }.joinToString(" — ")
                    }
                }
            }
            if (note.isNotEmpty()) put(FAMILY, date, "eventNote", JsonPrimitive(note))
        }
        // ما فيه قسم «الرياضة» هنا (قرار 18 ديسمبر)

        // نمرّرها على نفس تنظيف الملف (الأرقام مثل 38.0 تصير 38 مثل النسخة القديمة)
        val raw = d.copy(members = people.map { Member(it.id, it.name) }, entries = out.values.toList())
        return Codec.sanitize(Codec.toJson(raw, "")).copy(currentMemberId = people[0].id)
    }
}
