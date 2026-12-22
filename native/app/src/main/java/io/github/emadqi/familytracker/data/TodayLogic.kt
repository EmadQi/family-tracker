package io.github.emadqi.familytracker.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** حسابات شاشة «اليوم»: الأسبوع، وتقدّم الأقسام، والنسخ من أمس. كلها بدون واجهة عشان تنختبر على الجهاز. */
object TodayLogic {
    /** لو تغيّر اليوم والشاشة كانت على «اليوم» القديم، تنتقل لليوم الجديد. لو المستخدم فاتح يوم ثاني يبقى عليه. */
    fun rollDate(date: String, seenToday: String, now: String): String = if (date == seenToday) now else date

    /** أيام الأسبوع اللي فيه التاريخ، من السبت للجمعة (بداية الأسبوع عندنا السبت). */
    fun weekOf(date: LocalDate): List<LocalDate> {
        val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))
        return List(7) { start.plusDays(it.toLong()) }
    }

    /** عناصر القسم اللي تنعرض لهذا المالك (العائلة أو فرد). */
    fun itemsOf(d: FamilyData, s: Section, owner: String): List<Item> =
        d.items.filter { it.sectionId == s.id && (owner == FAMILY || it.memberId == null || it.memberId == owner) }

    /** الأقسام اللي تنعرض لهذا الفرد: أقسام العائلة، وأقسامه. */
    fun sectionsFor(d: FamilyData, memberId: String): List<Pair<Section, String>> =
        d.sections.filter { it.scope == "family" }.map { it to FAMILY } +
            d.sections.filter { it.scope != "family" && (it.memberId == null || it.memberId == memberId) }.map { it to memberId }

    /** كم قسم فيه تسجيل في هذا اليوم، من كم قسم. */
    fun progress(d: FamilyData, memberId: String, date: String): Pair<Int, Int> {
        val byOwner = d.entries.asSequence().filter { it.date == date }.groupBy { it.memberId }
        val secs = sectionsFor(d, memberId)
        val filled = secs.count { (s, owner) ->
            val ids = itemsOf(d, s, owner).map { it.id }.toSet()
            byOwner[owner].orEmpty().any { it.itemId in ids }
        }
        return filled to secs.size
    }

    /** الأيام اللي فيها أي تسجيل للفرد أو للعائلة (للنقاط في شريط الأسبوع). */
    fun filledDates(d: FamilyData, memberId: String): Set<String> =
        d.entries.asSequence().filter { it.memberId == memberId || it.memberId == FAMILY }.map { it.date }.toSet()

    /** سجلات هذا القسم في يوم معيّن للمالك. */
    fun entriesOf(d: FamilyData, s: Section, owner: String, date: String): List<Entry> {
        val ids = itemsOf(d, s, owner).map { it.id }.toSet()
        return d.entries.filter { it.memberId == owner && it.date == date && it.itemId in ids }
    }

    /** نقدر ننسخ من أمس لو القسم فاضي اليوم وفيه سجلات أمس. */
    fun copyable(d: FamilyData, s: Section, owner: String, date: String): List<Entry> {
        if (entriesOf(d, s, owner, date).isNotEmpty()) return emptyList()
        return entriesOf(d, s, owner, LocalDate.parse(date).minusDays(1).toString())
    }
}
