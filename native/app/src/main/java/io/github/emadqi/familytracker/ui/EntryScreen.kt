package io.github.emadqi.familytracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.emadqi.familytracker.R
import io.github.emadqi.familytracker.data.Analytics
import io.github.emadqi.familytracker.data.FAMILY
import io.github.emadqi.familytracker.data.FamilyData
import io.github.emadqi.familytracker.data.Item
import io.github.emadqi.familytracker.data.Section
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val longFormat = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.forLanguageTag("ar"))
private val shortFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("ar"))
fun showLong(iso: String): String = LocalDate.parse(iso).format(longFormat)
fun showDay(iso: String): String = LocalDate.parse(iso).format(shortFormat)

/** أفعال شاشة «اليوم»، والحفظ نفسه في FamilyStore. */
class EntryActions(
    val setEntry: (owner: String, itemId: String, value: JsonElement?) -> Unit,
    /** خيار في اختيار متعدد أو واحد أو «مين حضر»: يضيفه أو يشيله. */
    val toggle: (owner: String, itemId: String, option: String) -> Unit,
    val addOption: (owner: String, itemId: String, name: String) -> Unit,
    val pickMember: (String) -> Unit,
    val addMember: (String) -> Unit,
    val gotoSettings: () -> Unit,
)

/** شاشة «اليوم»: يوم العائلة، ثم يوم كل فرد، ثم آخر السجلات. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(d: FamilyData, date: String, onDate: (String) -> Unit, enabled: Boolean, act: EntryActions) {
    if (d.members.isEmpty()) { FirstMember(enabled, act.addMember, act.gotoSettings); return }
    val today = LocalDate.now().toString()
    val m = d.members.firstOrNull { it.id == d.currentMemberId } ?: d.members.first()
    var adding by remember { mutableStateOf<Pair<String, Item>?>(null) } // (لمين، العنصر)
    var picking by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // التنقل بين الأيام (في RTL: السابق يمين والتالي يسار)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onDate(LocalDate.parse(date).minusDays(1).toString()) },
                modifier = Modifier.testTag("day-prev").semantics { contentDescription = "اليوم السابق" }) { androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_chevron_right), contentDescription = null) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = { picking = true }, modifier = Modifier.testTag("day-pick")) {
                    Text(showLong(date), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("day-title"))
                }
                if (date < today) TextButton(onClick = { onDate(today) }, modifier = Modifier.testTag("day-today")) { Text("العودة لليوم") }
            }
            IconButton(onClick = { onDate(LocalDate.parse(date).plusDays(1).toString()) }, enabled = date < today,
                modifier = Modifier.testTag("day-next").semantics { contentDescription = "اليوم التالي" }) { androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_chevron_left), contentDescription = null) }
        }

        Part("يوم العائلة", "مشترك، يُسجَّل مرة واحدة لكل العائلة")
        d.sections.filter { it.scope == "family" }.forEach { s -> SectionCard(d, s, FAMILY, date, enabled, act) { adding = FAMILY to it } }

        Part("يوم كل فرد", "اختر الفرد ثم سجّل يومه")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("members-strip")) {
            d.members.forEach { x -> FilterChip(shape = chipShape(), colors = chipColors(), selected = x.id == m.id, onClick = { act.pickMember(x.id) }, label = { Text(x.name) }) }
            FilterChip(shape = chipShape(), colors = chipColors(), selected = false, onClick = act.gotoSettings, label = { Text("+ فرد") })
        }
        if (Analytics.isSick(d, m.id, date)) Text("هذا اليوم محسوب يوم مرض لـ ${m.name}", color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("sick-note"))
        if (d.members.size == 1) Hint("أضف بقية أفراد عائلتك من زر «+ فرد» أو من الإعدادات.")
        d.sections.filter { it.scope != "family" && (it.memberId == null || it.memberId == m.id) }
            .forEach { s -> SectionCard(d, s, m.id, date, enabled, act) { adding = m.id to it } }
        Hint("✓ يُحفظ كل تغيير تلقائيًا", Modifier.padding(top = 4.dp))

        Text("آخر السجلات لـ ${m.name}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Recent(d, m.id, onDate)
    }

    adding?.let { (owner, item) ->
        NameDialog(
            title = "خيار جديد في «${item.name}»",
            label = "اسم الخيار",
            ok = "إضافة",
            onCancel = { adding = null },
            onOk = { act.addOption(owner, item.id, it); adding = null },
        )
    }
    if (picking) {
        val zone = ZoneOffset.UTC
        val st = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    Instant.ofEpochMilli(utcTimeMillis).atZone(zone).toLocalDate() <= LocalDate.now()
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString()) }
                    picking = false
                }) { Text("تم") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("إلغاء") } },
        ) { DatePicker(st) }
    }
}

@Composable
private fun Part(title: String, hint: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Column(Modifier.padding(start = 10.dp)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            Hint(hint)
        }
    }
}

@Composable
private fun SectionCard(d: FamilyData, s: Section, owner: String, date: String, enabled: Boolean, act: EntryActions, onAdd: (Item) -> Unit) {
    val items = d.items.filter { it.sectionId == s.id && (owner == FAMILY || it.memberId == null || it.memberId == owner) }
    FamilyCard(modifier = Modifier.fillMaxWidth().testTag("section-${s.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(plain(s.name), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (items.isEmpty()) Hint("لا توجد عناصر بعد.")
            items.forEachIndexed { i, it ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val value = d.entries.firstOrNull { e -> e.memberId == owner && e.date == date && e.itemId == it.id }?.value
                // المفتاح: لو تغيّر اليوم أو الفرد، الحقل يبدأ من جديد بقيمته
                androidx.compose.runtime.key(owner, date, it.id) {
                    Field(it, value, d.members, onChange = { v -> if (enabled) act.setEntry(owner, it.id, v) }, onAddOption = { if (enabled) onAdd(it) },
                        onToggle = { o -> if (enabled) act.toggle(owner, it.id, o) })
                }
            }
        }
    }
}

/** آخر 7 أيام فيها سجلات للفرد. الضغط على اليوم يفتحه. */
@Composable
private fun Recent(d: FamilyData, memberId: String, onDate: (String) -> Unit) {
    val items = d.items.associateBy { it.id }
    val byDate = d.entries.filter { it.memberId == memberId && it.itemId in items }.groupBy { it.date }
    val dates = byDate.keys.sortedDescending().take(7)
    FamilyCard(modifier = Modifier.fillMaxWidth().testTag("recent")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (dates.isEmpty()) { Hint("لا توجد سجلات بعد."); return@Column }
            val sick = Analytics.sickDays(d, memberId)
            dates.forEach { date ->
                Column {
                    TextButton(onClick = { onDate(date) }) { Text(showDay(date) + if (date in sick) "  (مرض)" else "", fontWeight = FontWeight.Bold) }
                    byDate.getValue(date).forEach { e ->
                        val it = items.getValue(e.itemId)
                        Text("• ${plain(it.name)}: ${formatValue(it, e.value, d).let { v -> if (it.id == "hobbies") v else plain(v) }}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
}

/** القيمة للعرض (formatValue في النسخة القديمة). */
fun formatValue(it: Item, v: JsonElement, d: FamilyData): String = when (it.type) {
    "boolean" -> if ((v as? JsonPrimitive)?.content == "true") "نعم" else "لا"
    "multi" -> (v as? JsonArray)?.joinToString("، ") { (it as JsonPrimitive).content } ?: ""
    "members" -> (v as? JsonArray)?.joinToString("، ") { id -> d.members.firstOrNull { m -> m.id == (id as JsonPrimitive).content }?.name ?: "؟" } ?: ""
    "timerange" -> (v as? JsonObject)?.let { o ->
        val f = (o["from"] as? JsonPrimitive)?.content; val t = (o["to"] as? JsonPrimitive)?.content
        if (f != null && t != null) "${clock12(f)} – ${clock12(t)} (${duration(Analytics.rangeMinutes(f, t))})" else ""
    } ?: ""
    else -> (v as? JsonPrimitive)?.content ?: ""
}

/** أول فتح: ما فيه أفراد. */
@Composable
private fun FirstMember(enabled: Boolean, onAdd: (String) -> Unit, onTryDemo: () -> Unit) {
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("", style = MaterialTheme.typography.displayMedium)
        Text("ابدأ بإضافة نفسك", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("اكتب اسمك للبدء، ثم أضف بقية أفراد عائلتك من الإعدادات، وسجّل فعاليات العائلة وهوايات كل فرد وصحته ونومه.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = name, onValueChange = { name = it }, singleLine = true, label = { Text("اسمك") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("first-name"),
        )
        Button(onClick = { onAdd(name); name = "" }, enabled = enabled && name.isNotBlank(), modifier = Modifier.fillMaxWidth().testTag("first-add")) { Text("إضافة") }
        TextButton(onClick = onTryDemo, modifier = Modifier.testTag("first-demo")) { Text("أو جرّب العائلة التجريبية (من الإعدادات)") }
    }
}

/** نافذة فيها حقل اسم واحد (خيار جديد، فرد جديد). */
@Composable
fun NameDialog(title: String, label: String, ok: String, initial: String = "", onCancel: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, singleLine = true, label = { Text(label) },
                modifier = Modifier.fillMaxWidth().testTag("name-input"))
        },
        confirmButton = { TextButton(onClick = { onOk(name.trim()) }, enabled = name.isNotBlank(), modifier = Modifier.testTag("name-ok")) { Text(ok) } },
        dismissButton = { TextButton(onClick = onCancel) { Text("إلغاء") } },
    )
}

