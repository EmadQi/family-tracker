package io.github.emadqi.familytracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.emadqi.familytracker.data.Analytics
import io.github.emadqi.familytracker.data.FamilyData
import io.github.emadqi.familytracker.data.Member
import io.github.emadqi.familytracker.data.Summaries
import io.github.emadqi.familytracker.data.Summaries.Mode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * تبويب «الملخص»: نفس الملخصات الثلاثة في النسخة القديمة (viewSummary في app.js).
 * الأرقام كلها من data/Summaries.kt (و SummariesTest يقارنها بالقديمة)، وهنا العرض بس.
 * الشكل مؤقت لين مرحلة التصميم.
 */
enum class SumView(val label: String) { Illness("🤒 المرض"), Fun("🎉 الفعاليات والهوايات") }

/** اختيارات الملخص: تبقى لو تنقّل المستخدم بين التبويبات. member = null يعني كل الأفراد. */
data class SumUi(
    val view: SumView = SumView.Illness,
    val mode: Mode = Mode.MONTH,
    val month: String = LocalDate.now().toString().take(7),
    val year: Int = LocalDate.now().year,
    val from: String = LocalDate.now().minusDays(29).toString(),
    val to: String = LocalDate.now().toString(),
    val member: String? = null,
    val gap: Int = 1,
    val allPeriods: Boolean = false,
    val allEvents: Boolean = false,
) {
    val pick get() = Summaries.Pick(mode, month, year, from, to)

    companion object {
        val Saver = listSaver<SumUi, Any?>(
            save = { listOf(it.view.name, it.mode.name, it.month, it.year, it.from, it.to, it.member, it.gap, it.allPeriods, it.allEvents) },
            restore = { SumUi(SumView.entries.firstOrNull { v -> v.name == it[0] } ?: SumView.Illness, Mode.valueOf(it[1] as String), it[2] as String, it[3] as Int, it[4] as String,
                it[5] as String, it[6] as String?, it[7] as Int, it[8] as Boolean, it[9] as Boolean) },
        )
    }
}

/** ألوان الأفراد في الرسوم: من Radix Colors (رخصة MIT، الدرجة 9 المخصصة للتعبئة)، بدون تعديل. */
private val COLORS = listOf(0xFF12A594, 0xFF6E56CF, 0xFF0090FF, 0xFFF76B15, 0xFFFFC53D, 0xFFE93D82, 0xFFAD7F58, 0xFF00A2C7).map { Color(it) }
private fun colorOf(d: FamilyData, id: String) = COLORS[maxOf(0, d.members.indexOfFirst { it.id == id }) % COLORS.size]

private val AR = Locale.forLanguageTag("ar")
private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", AR)
private val shortFormat = DateTimeFormatter.ofPattern("d MMMM", AR)
fun showMonth(ym: String): String = LocalDate.parse("$ym-01").format(monthFormat)
private fun showShort(iso: String) = LocalDate.parse(iso).format(shortFormat)

/** 1 يوم، 2 يومين، 3–10 أيام، 11+ يوم (daysWord في النسخة القديمة). */
fun daysWord(n: Int) = when { n == 1 -> "يوم"; n == 2 -> "يومين"; n in 3..10 -> "$n أيام"; else -> "$n يوم" }
/** دقائق إلى ساعات:دقائق (450 => 7:30) */
private fun digital(min: Double): String { val m = min.roundToInt(); return "${m / 60}:${(m % 60).toString().padStart(2, '0')}" }
private fun clockOf(min: Int) = "${(min / 60 % 24).toString().padStart(2, '0')}:${(min % 60).toString().padStart(2, '0')}"
private fun n1(x: Double): String { val r = (x * 10).roundToInt() / 10.0; return if (r == Math.floor(r)) r.toLong().toString() else r.toString() }
/** الإيموجي في أول الخيار (iconOf). */
private fun iconOf(o: String): String = o.substringBefore(' ').takeIf { f -> f.isNotEmpty() && f.codePoints().anyMatch { Character.getType(it) == Character.OTHER_SYMBOL.toInt() || it >= 0x1F000 } } ?: ""

private fun periodLabel(u: SumUi) = when (u.mode) {
    Mode.MONTH -> showMonth(u.month)
    Mode.YEAR -> "سنة ${u.year}"
    Mode.CUSTOM -> "${showShort(u.from)} – ${showDate(u.to)}"
    Mode.ALL -> "كل الفترة"
}

/** كل الحسابات مرة وحدة في الخلفية (18 ألف سجل) عشان ما تعلّق الشاشة. */
private class Computed(
    /** الاختيارات والأفراد اللي انحسبت لها الأرقام: نعرض بها هي، مو باللي على الشاشة الحين (لين يخلص الحساب الجديد). */
    val ui: SumUi,
    val scope: List<Member>,
    val illness: Summaries.Illness?,
    val fun_: Summaries.Fun?,
    val acts: List<Summaries.SectionCells>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SummaryScreen(d: FamilyData, u: SumUi, onUi: (SumUi) -> Unit, onOpenDay: (date: String, memberId: String?) -> Unit) {
    if (d.members.isEmpty()) {
        PlainCard("summary-empty") { Hint("أضف أفرادًا وسجّل بيانات أولًا.") }
        return
    }
    val today = LocalDate.now()
    val scope = if (u.member == null) d.members else d.members.filter { it.id == u.member }.ifEmpty { d.members }
    val single = scope.size == 1 && u.member != null
    val computed by produceState<Computed?>(null, d, u.view, u.pick, u.member, u.gap) {
        value = withContext(Dispatchers.Default) {
            val p = u.pick
            when (u.view) {
                SumView.Illness -> Computed(u, scope, Summaries.illness(d, scope, p, u.gap, today), null,
                    Summaries.activities(d, d.sections.filter { it.summary == "illness" }, scope, p, today))
                SumView.Fun -> Computed(u, scope, null, Summaries.fun_(d, scope, p, today),
                    Summaries.activities(d, d.sections.filter { it.summary == "fun" }, scope, p, today, Summaries.FUN_SKIP))
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("summary")) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SumView.entries.forEach { v ->
                FilterChip(selected = u.view == v, onClick = { onUi(u.copy(view = v)) }, label = { Text(v.label) },
                    modifier = Modifier.testTag("sum-view-${v.name.lowercase()}"))
            }
        }
        Controls(d, u, onUi, today)
        val c = computed
        if (c == null) Hint("جارٍ الحساب…", Modifier.testTag("sum-busy"))
        else {
            // نعرض بالاختيارات اللي انحسبت لها الأرقام (c.ui و c.scope) لين يخلص الحساب الجديد
            val cu = c.ui.copy(allPeriods = u.allPeriods, allEvents = u.allEvents)
            if (cu != u) Hint("جارٍ الحساب…", Modifier.testTag("sum-busy"))
            androidx.compose.runtime.key(cu.view) { Results(d, c, cu, onUi = { f -> onUi(u.f()) }, onOpenDay) }
        }
    }
}

@Composable
private fun Results(d: FamilyData, c: Computed, cu: SumUi, onUi: (SumUi.() -> SumUi) -> Unit, onOpenDay: (String, String?) -> Unit) {
    val cs = c.scope; val cSingle = cs.size == 1 && cu.member != null
    when (cu.view) {
        SumView.Illness -> IllnessSummary(d, cu, onUi, c.illness!!, cs, cSingle, onOpenDay)
        SumView.Fun -> FunSummary(d, cu, onUi, c.fun_!!, cs, cSingle, onOpenDay)
    }
    if (cu.view == SumView.Illness) Text("تفاصيل صحية — ${periodLabel(cu)}${if (cSingle) " · ${cs[0].name}" else ""}",
        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    Activities(d, cu, c.acts, onUi)
}

// ---------- اختيار الفترة والأفراد ----------
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun Controls(d: FamilyData, u: SumUi, onUi: (SumUi) -> Unit, today: LocalDate) {
    var more by remember { mutableStateOf(u.mode == Mode.CUSTOM) }
    var picking by remember { mutableStateOf<String?>(null) } // "from" أو "to"
    PlainCard("sum-controls") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Mode.MONTH to "شهري", Mode.YEAR to "سنوي", Mode.ALL to "كل الفترة").forEach { (m, t) ->
                FilterChip(selected = u.mode == m, onClick = { onUi(u.copy(mode = m)) }, label = { Text(t) }, modifier = Modifier.testTag("sum-mode-${m.name.lowercase()}"))
            }
        }
        val cur = today.toString().take(7)
        val stepper = u.mode == Mode.MONTH || u.mode == Mode.YEAR
        val atEnd = if (u.mode == Mode.MONTH) u.month >= cur else u.year >= today.year
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            if (stepper) TextButton(onClick = { onUi(if (u.mode == Mode.MONTH) u.copy(month = Summaries.shiftMonth(u.month, -1)) else u.copy(year = u.year - 1)) },
                modifier = Modifier.testTag("sum-prev")) { Text(if (u.mode == Mode.MONTH) "الشهر السابق" else "السنة السابقة") }
            Text(periodLabel(u), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).testTag("sum-period"))
            if (stepper) TextButton(enabled = !atEnd, onClick = { onUi(if (u.mode == Mode.MONTH) u.copy(month = Summaries.shiftMonth(u.month, 1)) else u.copy(year = u.year + 1)) },
                modifier = Modifier.testTag("sum-next")) { Text(if (u.mode == Mode.MONTH) "الشهر التالي" else "السنة التالية") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = u.member == null, onClick = { onUi(u.copy(member = null)) }, label = { Text("كل الأفراد") }, modifier = Modifier.testTag("sum-member-all"))
            d.members.forEach { m ->
                FilterChip(selected = u.member == m.id, onClick = { onUi(u.copy(member = m.id)) }, label = { Text(m.name) },
                    leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(colorOf(d, m.id))) }, modifier = Modifier.testTag("sum-member-${m.id}"))
            }
        }
        TextButton(onClick = { more = !more }, modifier = Modifier.testTag("sum-more")) { Text(if (more) "إخفاء الخيارات الإضافية" else "خيارات إضافية: فترة مخصصة") }
        if (more) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { picking = "from" }, modifier = Modifier.testTag("sum-from")) { Text("من ${showDate(u.from)}") }
                OutlinedButton(onClick = { picking = "to" }, modifier = Modifier.testTag("sum-to")) { Text("إلى ${showDate(u.to)}") }
            }
            if (u.mode != Mode.CUSTOM) TextButton(onClick = { onUi(u.copy(mode = Mode.CUSTOM)) }, modifier = Modifier.testTag("sum-custom")) { Text("عرض هذه الفترة") }
            if (u.view == SumView.Illness) {
                Hint("دمج حالات المرض إذا كان بينها أيام بدون مرض:")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 1, 2, 3, 5, 7).forEach { g ->
                        FilterChip(selected = u.gap == g, onClick = { onUi(u.copy(gap = g)) }, label = { Text(if (g == 0) "متتالية فقط" else "حتى ${daysWord(g)}") },
                            modifier = Modifier.testTag("sum-gap-$g"))
                    }
                }
            }
        }
    }
    picking?.let { which ->
        val zone = ZoneOffset.UTC
        val st = rememberDatePickerState(initialSelectedDateMillis = LocalDate.parse(if (which == "from") u.from else u.to).atStartOfDay(zone).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let {
                        val day = Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString()
                        onUi(if (which == "from") u.copy(from = day, mode = Mode.CUSTOM) else u.copy(to = day, mode = Mode.CUSTOM))
                    }
                    picking = null
                }) { Text("تم") }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("إلغاء") } },
        ) { DatePicker(st) }
    }
}

// ---------- قطع مشتركة ----------
@Composable
private fun Kpis(vararg k: Triple<String, String, String?>) {
    k.toList().chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            row.forEach { (big, label, small) ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.weight(1f).testTag("kpi")) {
                    Column(Modifier.padding(12.dp)) {
                        Text(big, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        small?.let { Hint(it) }
                    }
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SumCard(title: String, tag: String, content: @Composable () -> Unit) = PlainCard(tag) {
    Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    content()
}

/** أعمدة أفقية: الاسم والشريط والرقم. */
@Composable
private fun Bars(top: List<Analytics.Count>, limit: Int, color: Color = MaterialTheme.colorScheme.primary, onClick: ((String) -> Unit)? = null, label: (String) -> String = { it }) {
    val t = top.take(limit); val max = t.firstOrNull()?.n?.coerceAtLeast(1) ?: 1
    t.forEach { x ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick(x.value) } else Modifier)) {
            Text(label(x.value), modifier = Modifier.width(120.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                Box(Modifier.fillMaxWidth(x.n.toFloat() / max).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(color))
            }
            Text("${x.n}", fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
        }
    }
}

/** أعمدة شهرية (trendHtml): لكل شهر أجزاء ملوّنة، والضغط يفتح الشهر. */
@Composable
private fun Trend(months: List<Pair<String, List<Pair<Int, Color>>>>, u: SumUi, onUi: (SumUi.() -> SumUi) -> Unit, tag: String) {
    val totals = months.map { m -> m.second.sumOf { it.first } }
    val max = maxOf(1, totals.maxOrNull() ?: 0)
    val cur = LocalDate.now().toString().take(7)
    val showValues = months.size <= 13
    Row(Modifier.fillMaxWidth().height(150.dp).testTag(tag), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        months.forEachIndexed { i, (ym, segs) ->
            val sel = u.mode == Mode.MONTH && ym == u.month
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                    .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable(enabled = ym <= cur) { onUi { copy(mode = Mode.MONTH, month = ym) } }
                    .semantics { contentDescription = "${showMonth(ym)}: ${totals[i]}" }
                    .testTag("$tag-$ym"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (showValues && totals[i] > 0) "${totals[i]}" else "", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Column(Modifier.weight(1f).fillMaxWidth(0.7f)) {
                    val frac = totals[i].toFloat() / max
                    if (frac < 1f) Spacer(Modifier.weight(1f - frac))
                    segs.filter { it.first > 0 }.forEach { (n, c) -> Box(Modifier.fillMaxWidth().weight(n.toFloat() / max).background(c)) }
                }
                Text(ym.substring(5).toInt().toString() + if (ym.endsWith("-01") || (i == 0 && ym.substring(5).toInt() <= 10)) "\n${ym.take(4)}" else "",
                    style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
            }
        }
    }
}

/** لون خلفية اليوم ولون رقمه في التقويم: من ألوان النظام نفسها (مو باليد)، نهاري وليلي. */
private class DayColors(val bg: Color, val fg: Color)
@Composable
private fun dayColors(sick: Boolean): DayColors {
    val c = MaterialTheme.colorScheme
    val dark = c.background.luminance() < 0.5f
    // الليلي: «الحاوية» في Material غامقة وما تبان، فنستخدم اللون الأساسي الفاتح برقم غامق
    return when {
        sick && !dark -> DayColors(c.errorContainer, c.onErrorContainer)
        sick -> DayColors(c.error, c.onError)
        !dark -> DayColors(c.primaryContainer, c.onPrimaryContainer)
        else -> DayColors(c.primary, c.onPrimary)
    }
}

/** تقويم الشهر (calendarHtml): الأسبوع يبدأ السبت، والأيام الجاية مقفلة. */
@Composable
private fun Calendar(month: String, tag: String, cell: @Composable (date: String) -> Pair<DayColors?, @Composable () -> Unit>, onDay: (String) -> Unit) {
    val first = LocalDate.parse("$month-01")
    val lead = (first.dayOfWeek.value + 1) % 7 // السبت = 0
    val n = first.lengthOfMonth()
    val today = LocalDate.now().toString()
    Column(Modifier.testTag(tag), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row { listOf("س", "ح", "ن", "ث", "ر", "خ", "ج").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium) } }
        val cells = List(lead) { null } + (1..n).map { "$month-${it.toString().padStart(2, '0')}" }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { iso ->
                    if (iso == null) Spacer(Modifier.weight(1f)) else {
                    val (bg, inner) = cell(iso)
                    Column(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                            .background(bg?.bg ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .clickable(enabled = iso <= today) { onDay(iso) }.testTag("$tag-$iso"),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text(iso.substring(8).toInt().toString(), fontWeight = if (iso == today || bg != null) FontWeight.Bold else FontWeight.Normal,
                            color = bg?.fg ?: if (iso > today) MaterialTheme.colorScheme.outline else Color.Unspecified, style = MaterialTheme.typography.labelLarge)
                        inner()
                    }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(d: FamilyData, scope: List<Member>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        scope.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(colorOf(d, m.id))); Text(" ${m.name}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Dots(colors: List<Color>) = Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    colors.take(5).forEach { Box(Modifier.size(5.dp).clip(CircleShape).background(it)) }
}

// ---------- ملخص المرض ----------
@Composable
private fun IllnessSummary(d: FamilyData, u: SumUi, onUi: (SumUi.() -> SumUi) -> Unit, s: Summaries.Illness, scope: List<Member>, single: Boolean, onOpenDay: (String, String?) -> Unit) {
    val k4 = if (u.mode == Mode.MONTH) {
        val diff = s.calDays - (s.prevDays ?: 0)
        Triple(if (diff == 0) "بدون تغيير" else if (diff > 0) "$diff أكثر" else "${-diff} أقل",
            "مقارنة بالشهر السابق (${if ((s.prevDays ?: 0) > 0) daysWord(s.prevDays!!) else "ولا يوم"})", null)
    } else Triple(s.topMonths.firstOrNull()?.let { showMonth(it.month) } ?: "—", "أكثر شهر مرضًا", null)
    if (single) Kpis(Triple("${s.calDays}", "يوم مرض", null), Triple("${s.periods.size}", "حالة مرض", null), Triple("${s.longest}", "أطول حالة (يوم)", null), k4)
    else Kpis(
        Triple("${s.calDays}", "يوم فيه مرض", if (s.totalDays != s.calDays) "مجموع ${daysWord(s.totalDays)} لكل الأفراد" else null),
        Triple("${s.sickMembers.size}", if (s.sickMembers.size == 1) "فرد مرض" else "أفراد مرضوا", s.sickMembers.joinToString("، ") { it.name }.ifEmpty { null }),
        Triple("${s.periods.size}", "حالات مرض", if (s.periods.isNotEmpty()) "أطولها ${daysWord(s.longest)}" else null),
        k4,
    )
    Hint("🤒 يوم المرض = يوم سُجّل فيه للفرد أي عنصر عليه «علامة مرض»: ${s.indicators.joinToString("، ") { it.name }.ifEmpty { "لا يوجد" }}. الأدوية والفيتامينات لا تُحتسب.")

    if (u.mode == Mode.MONTH) SumCard("تقويم ${showMonth(u.month)}", "sum-ill-calendar") {
        val sick = dayColors(sick = true)
        Calendar(u.month, "ill-cal", cell = { iso ->
            val who = s.calendar[iso].orEmpty()
            (if (who.isNotEmpty()) sick else null) to { if (!single && who.isNotEmpty()) Dots(who.map { colorOf(d, it.id) }) }
        }, onDay = { iso -> onOpenDay(iso, if (single) scope[0].id else s.calendar[iso]?.firstOrNull()?.id) })
        if (!single) Legend(d, scope)
    }

    SumCard("أيام المرض شهريًا", "sum-ill-trend") {
        if (u.mode == Mode.MONTH) Hint("آخر 12 شهرًا. اضغط أي شهر لفتحه.")
        Trend(s.trend.map { (ym, counts) -> ym to counts.mapIndexed { i, n -> n to colorOf(d, scope[i].id) } }, u, onUi, "ill-trend")
        if (!single) Legend(d, scope)
    }

    if (u.mode != Mode.MONTH) SumCard("أكثر الأشهر مرضًا", "sum-ill-top") {
        if (s.topMonths.isEmpty()) Hint("لا توجد أيام مرض في هذه الفترة.")
        else Bars(s.topMonths.take(5).map { Analytics.Count(it.month, it.count) }, 5, MaterialTheme.colorScheme.error,
            onClick = { onUi { copy(mode = Mode.MONTH, month = it) } }, label = ::showMonth)
    }

    SumCard("مقارنة الأفراد — ${periodLabel(u)}", "sum-ill-compare") {
        val max = maxOf(1, s.compare.maxOfOrNull { it.sickDays } ?: 0)
        s.compare.forEach { c ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(c.member.name, modifier = Modifier.width(90.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxWidth(c.sickDays.toFloat() / max).fillMaxHeight().background(colorOf(d, c.member.id)))
                    }
                }
                Hint("${c.sickDays} يوم · ${c.periods} حالة${if (c.longest > 0) " · أطولها ${c.longest}" else ""}")
            }
        }
    }

    SumCard("حالات المرض", "sum-ill-periods") {
        if (s.periods.isEmpty()) Hint("لا توجد حالات مرض في هذه الفترة.") else Periods(d, cu = u, onUi = onUi, s = s, single = single, onOpenDay = onOpenDay)
    }
}

@Composable
private fun Periods(d: FamilyData, cu: SumUi, onUi: (SumUi.() -> SumUi) -> Unit, s: Summaries.Illness, single: Boolean, onOpenDay: (String, String?) -> Unit) {
    val u = cu
    run {
        val limit = 12
        (if (u.allPeriods) s.periods else s.periods.take(limit)).forEach { p ->
            val when_ = if (p.period.start == p.period.end) showDay(p.period.start) else "${showShort(p.period.start)} – ${showShort(p.period.end)} ${p.period.end.take(4)}"
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().clickable { onOpenDay(p.period.start, p.member.id) }.testTag("sum-period-row")) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(colorOf(d, p.member.id)))
                Column(Modifier.weight(1f)) {
                    Text((if (!single) "${p.member.name} · " else "") + when_, fontWeight = FontWeight.Bold)
                    if (p.reasons.isNotEmpty()) Hint(p.reasons.joinToString("، "))
                }
                Text(daysWord(p.period.length), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (s.periods.size > limit) TextButton(onClick = { onUi { copy(allPeriods = !allPeriods) } }, modifier = Modifier.testTag("sum-periods-all")) {
            Text(if (u.allPeriods) "عرض أقل" else "عرض الكل (${s.periods.size})")
        }
    }
}

// ---------- ملخص الفعاليات والهوايات ----------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FunSummary(d: FamilyData, u: SumUi, onUi: (SumUi.() -> SumUi) -> Unit, f: Summaries.Fun, scope: List<Member>, single: Boolean, onOpenDay: (String, String?) -> Unit) {
    val funColor = MaterialTheme.colorScheme.primary
    Kpis(
        Triple("${f.totalEvents}", "فعالية عائلية", null),
        Triple("${f.events.size}", "يوم فيه فعالية", null),
        Triple(f.topEvent ?: "—", "أكثر فعالية", null),
        Triple(f.topHobby ?: "—", "أكثر هواية${if (single) " لـ ${scope[0].name}" else ""}", null),
    )
    if (u.mode == Mode.MONTH) SumCard("تقويم الفعاليات — ${showMonth(u.month)}", "sum-fun-calendar") {
        val bg = dayColors(sick = false)
        Calendar(u.month, "fun-cal", cell = { iso ->
            val v = f.calendar[iso].orEmpty()
            (if (v.isNotEmpty()) bg else null) to { if (v.isNotEmpty()) Text(v.take(3).joinToString("") { iconOf(it).ifEmpty { "•" } }, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
        }, onDay = { onOpenDay(it, null) })
    }
    SumCard("الفعاليات العائلية شهريًا", "sum-fun-trend") {
        if (u.mode == Mode.MONTH) Hint("آخر 12 شهرًا. اضغط أي شهر لفتحه.")
        Trend(f.trend.map { (ym, n) -> ym to listOf(n to funColor) }, u, onUi, "fun-trend")
    }
    SumCard("أنواع الفعاليات", "sum-fun-types") {
        if (f.eventTypes.isEmpty()) Hint("لا توجد فعاليات مسجّلة في هذه الفترة.") else Bars(f.eventTypes, 10, funColor)
    }
    SumCard("حضور الفعاليات — ${periodLabel(u)}", "sum-fun-attendance") {
        if (f.events.isEmpty()) Hint("لا توجد فعاليات في هذه الفترة.")
        else f.attendance.forEach { a ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(a.member.name, modifier = Modifier.width(90.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxWidth(a.came.toFloat() / a.total).fillMaxHeight().background(colorOf(d, a.member.id)))
                    }
                }
                Hint("حضر ${a.came} من ${a.total}${if (a.missed > 0) " · غاب ${a.missed}" else ""}")
            }
        }
    }
    SumCard("سجل الفعاليات", "sum-fun-events") {
        val limit = 10
        val names = d.members.associate { it.id to it.name }
        if (f.events.isEmpty()) Hint("لا توجد فعاليات في هذه الفترة.")
        (if (u.allEvents) f.events else f.events.take(limit)).forEach { e ->
            Column(Modifier.fillMaxWidth().clickable { onOpenDay(e.date, null) }.padding(vertical = 4.dp).testTag("sum-event-row")) {
                Text(showDay(e.date), fontWeight = FontWeight.Bold)
                Text((e.values + e.absent.map { "🚫 ${names[it] ?: ""}" }).joinToString(" · "))
                e.note?.let { Hint(it) }
            }
        }
        if (f.events.size > limit) TextButton(onClick = { onUi { copy(allEvents = !allEvents) } }, modifier = Modifier.testTag("sum-events-all")) {
            Text(if (u.allEvents) "عرض أقل" else "عرض الكل (${f.events.size})")
        }
    }
    SumCard("هوايات كل فرد — ${periodLabel(u)}", "sum-fun-members") {
        f.memberHobbies.forEach { (m, s) ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(colorOf(d, m.id)))
                    Text(" ${m.name}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (s != null) Hint(daysWord(s.count))
                }
                if (s == null) Hint("لا توجد هوايات مسجّلة")
                else Text(s.top.take(6).joinToString("  ") { "${iconOf(it.value).ifEmpty { it.value }} ${it.n}" })
            }
        }
    }
    SumCard("أكثر الهوايات${if (single) " — ${scope[0].name}" else " في العائلة"}", "sum-fun-hobbies") {
        val h = f.hobbies
        if (h == null) Hint("لا توجد هوايات مسجّلة في هذه الفترة.") else Bars(h.top, 13, funColor)
    }
}

// ---------- تفاصيل الأقسام ----------
@Composable
private fun Activities(d: FamilyData, u: SumUi, acts: List<Summaries.SectionCells>, onUi: (SumUi.() -> SumUi) -> Unit) {
    val names = d.members.associate { it.id to it.name }
    acts.forEach { sec ->
        SumCard(sec.section.name + if (sec.section.scope == "family") "  · 🏠 مشترك للعائلة" else "", "sum-act-${sec.section.id}") {
            sec.cells.forEachIndexed { i, cell ->
                if (i > 0) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.testTag("sum-cell-${cell.item.id}")) {
                    Text(cell.item.name + if (cell.item.sickIndicator) "  · 🤒 علامة مرض" else "", fontWeight = FontWeight.Bold)
                    val s = cell.stats
                    if (s == null) Hint("لا توجد قيم مسجّلة في هذه الفترة.")
                    else when (cell.item.type) {
                        "boolean" -> Big("${s.count}", "يوم «نعم»")
                        "number" -> { Big(n1(s.avg!!), "المتوسط"); Hint("الأدنى ${n1(s.min)} · الأعلى ${n1(s.max)} · ${s.count} تسجيل") }
                        "timerange" -> {
                            Big(digital(s.avg!!), "ساعة في المتوسط")
                            Hint("من ${clock12(clockOf(s.avgStart!!))} إلى ${clock12(clockOf(s.avgEnd!!))} في المتوسط · الأقل ${digital(s.min)} · الأكثر ${digital(s.max)} · ${s.count} تسجيل")
                        }
                        "members" -> { Hint("${s.count} مرة"); Bars(s.top, 8, label = { names[it] ?: "؟" }) }
                        "text" -> Big("${s.count}", "يوم فيه ملاحظة")
                        else -> { Hint("${s.count} تسجيل"); Bars(s.top, 10) }
                    }
                    if (s != null) Spark(cell, u, onUi)
                }
            }
        }
    }
}

@Composable
private fun Big(value: String, label: String) = Row(verticalAlignment = Alignment.Bottom) {
    Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text("  $label")
}

/** رسم صغير لكل عنصر: المتوسط الشهري للأرقام والأوقات، وعدد التسجيلات لغيرها (sparkHtml). */
@Composable
private fun Spark(cell: Summaries.Cell, u: SumUi, onUi: (SumUi.() -> SumUi) -> Unit) {
    val max = cell.spark.maxOfOrNull { it.second } ?: 0.0
    if (max <= 0.0) return
    val color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    Row(Modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        cell.spark.forEach { (m, v) ->
            val sel = u.mode == Mode.MONTH && m == u.month
            Column(Modifier.weight(1f).fillMaxHeight().clickable { onUi { copy(mode = Mode.MONTH, month = m) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
                    val h = if (v > 0) maxOf(0.06f, (v / max).toFloat()) else 0f
                    if (h < 1f) Spacer(Modifier.weight(1f - h))
                    if (h > 0f) Box(Modifier.fillMaxWidth().weight(h).clip(RoundedCornerShape(2.dp)).background(if (sel) MaterialTheme.colorScheme.primary else color))
                }
                Text(m.substring(5).toInt().toString(), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
