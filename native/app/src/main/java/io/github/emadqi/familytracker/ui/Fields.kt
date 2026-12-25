package io.github.emadqi.familytracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.emadqi.familytracker.data.Analytics
import io.github.emadqi.familytracker.data.Item
import io.github.emadqi.familytracker.data.Member
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * حقل واحد في شاشة «اليوم» حسب نوع العنصر. كل تغيير يرسل القيمة الجديدة (أو null = مسح) لـ onChange،
 * والحفظ نفسه يصير في FamilyStore ويتأكد إنه وصل.
 */
@Composable
fun Field(
    item: Item,
    value: JsonElement?,
    members: List<Member>,
    onChange: (JsonElement?) -> Unit,
    onAddOption: () -> Unit,
    onToggle: (String) -> Unit = {},
) {
    val tag = "field-${item.id}"
    when (item.type) {
        "boolean" -> Row(Modifier.fillMaxWidth().testTag(tag), verticalAlignment = Alignment.CenterVertically) {
            Label(item, Modifier.weight(1f))
            val on = value is JsonPrimitive && !value.isString && value.content == "true"
            Switch(checked = on, onCheckedChange = { onChange(if (it) JsonPrimitive(true) else null) }, modifier = Modifier.testTag("$tag-switch"))
        }
        "number" -> Row(Modifier.fillMaxWidth().testTag(tag), verticalAlignment = Alignment.CenterVertically) {
            Label(item, Modifier.weight(1f))
            TypedText(
                saved = (value as? JsonPrimitive)?.content ?: "",
                number = true,
                onSave = { t -> onChange(t.trim().takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) }) },
                check = { t -> numberError(item.id, t) },
                modifier = Modifier.width(120.dp).testTag("$tag-input"),
            )
        }
        "timerange" -> Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Label(item)
            TimeRangeField(item, value as? JsonObject, onChange)
        }
        "members" -> Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(item)
            val chosen = (value as? JsonArray)?.map { (it as JsonPrimitive).content }?.toSet() ?: emptySet()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                members.forEach { m ->
                    FilterChip(shape = chipShape(), colors = chipColors(), selected = m.id in chosen,
                        // الإضافة والشيل يتحسبون داخل الحفظ من آخر قيمة محفوظة (ضغطتين سريعتين ما يضيع منها شي)
                        onClick = { onToggle(m.id) },
                        label = { Text(m.name) },
                    )
                }
            }
            Hint("اترك الكل بدون تحديد إذا حضرت العائلة كاملة")
        }
        "multi", "select" -> ChoiceRow(item, value, onAddOption, onToggle)
        else -> Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(item)
            TypedText(
                saved = (value as? JsonPrimitive)?.content ?: "",
                number = false,
                onSave = { t -> onChange(t.trim().takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) }) },
                modifier = Modifier.fillMaxWidth().testTag("$tag-input"),
            )
        }
    }
}

/**
 * خيار واحد أو أكثر: صف فيه الاسم والقيمة المختارة وسهم. الضغط يفتح قائمة من تحت فيها كل الأزرار وزر «تم».
 * الوسوم: `field-<id>-row` للصف، و`field-<id>-opt-<الخيار>` لكل زر، و`field-<id>-done` للإغلاق.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceRow(item: Item, value: JsonElement?, onAddOption: () -> Unit, onToggle: (String) -> Unit) {
    val tag = "field-${item.id}"
    val multi = item.type == "multi"
    val chosen: List<String> = if (multi) (value as? JsonArray)?.map { (it as JsonPrimitive).content } ?: emptyList()
    else listOfNotNull((value as? JsonPrimitive)?.content)
    // خيار محفوظ وما عاد في القائمة (من ملف قديم) يبقى ظاهر عشان ما يضيع
    val shown = item.options + chosen.filter { it !in item.options }
    var open by rememberSaveable(item.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 4.dp).testTag("$tag-row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(item)
        // القيمة تأخذ الباقي كله، فيبقى السهم على الحافة مهما كان طولها
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (chosen.isEmpty()) Text("اختر", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else if (item.id == "hobbies") {
                chosen.take(3).forEach { o -> HobbyLabel(o, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("$tag-chosen")) }
                if (chosen.size > 3) Text("+${chosen.size - 3}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text(chosen.joinToString("، ") { plain(it) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.testTag("$tag-chosen"))
        }
        androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(io.github.emadqi.familytracker.R.drawable.ic_chevron_left), contentDescription = null,
            modifier = Modifier.testTag("$tag-arrow"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Label(item)
                // القائمة الطويلة أو الخط الكبير: الأزرار تنزلق، و«تم» يبقى ظاهر
                FlowRow(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    shown.forEach { o ->
                        FilterChip(shape = chipShape(), colors = chipColors(), selected = o in chosen,
                            // الضغطة الثانية على نفس الخيار تلغيه. الحساب داخل الحفظ من آخر قيمة محفوظة.
                            onClick = { onToggle(o) },
                            label = { if (item.id == "hobbies") HobbyLabel(o) else Text(plain(o)) },
                            modifier = Modifier.testTag("$tag-opt-$o"),
                        )
                    }
                    FilterChip(shape = chipShape(), colors = chipColors(), selected = false, onClick = onAddOption, label = { Text("＋ إضافة") }, modifier = Modifier.testTag("$tag-add"))
                }
                androidx.compose.material3.Button(onClick = { open = false }, modifier = Modifier.testTag("$tag-done")) { Text("تم") }
            }
        }
    }
}

@Composable
private fun Label(item: Item, modifier: Modifier = Modifier) =
    Text(plain(item.name), modifier = modifier, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/**
 * نص أو رقم: ينحفظ بعد ما يوقف المستخدم عن الكتابة بشوي، ولما يطلع من الحقل، ولما تنقفل الشاشة.
 * (ما ننتظر زر «حفظ»: كل تغيير يُحفظ تلقائيًا.)
 */
@Composable
private fun TypedText(saved: String, number: Boolean, onSave: (String) -> Unit, modifier: Modifier, check: (String) -> String? = { null }) {
    var text by remember { mutableStateOf(saved) }
    var dirty by remember { mutableStateOf(false) }
    val save by rememberUpdatedState(onSave)
    // مؤقت بوقت حقيقي (Main)، مو بساعة الشاشة
    val timer = rememberCoroutineScope { Dispatchers.Main }
    var job by remember { mutableStateOf<Job?>(null) }
    val error = check(text)
    // الرقم الغلط ما ينحفظ: يبقى على الشاشة مع سطر أحمر لين يتصلّح
    fun flush() { job?.cancel(); if (dirty && check(text) == null) { save(text); dirty = false } }
    // لو تغيّرت القيمة المحفوظة من مكان ثاني (استيراد مثلًا) والحقل ما فيه كتابة جديدة
    LaunchedEffect(saved) { if (!dirty) text = saved }
    // الحقل كله مع سطره الأحمر يبقى فوق لوحة المفاتيح: عند ظهورها، وعند ظهور السطر وهي مفتوحة
    val view = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(focused, error != null) {
        if (number && focused) snapshotFlow { ime.getBottom(density) }.collectLatest { withFrameNanos {}; view.bringIntoView() }
    }
    val latest by rememberUpdatedState(text to dirty)
    DisposableEffect(Unit) { onDispose { if (latest.second && check(latest.first) == null) save(latest.first) } }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = if (number) cleanNumber(it) else it
            dirty = true
            job?.cancel()
            job = timer.launch { delay(800); flush() }
        },
        singleLine = number,
        isError = error != null,
        supportingText = error?.let { e -> { Text(e, modifier = Modifier.testTag("number-error")) } },
        minLines = if (number) 1 else 2,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text,
            imeAction = if (number) ImeAction.Done else ImeAction.Default,
        ),
        modifier = modifier.bringIntoViewRequester(view).onFocusChanged { focused = it.isFocused; if (!it.isFocused) flush() },
    )
}

/** النوم: «⏰ تحديد وقت النوم» يحط 10 م إلى 6 ص، وبعدها كل وقت ينفتح باختيار الساعة. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeRangeField(item: Item, value: JsonObject?, onChange: (JsonElement?) -> Unit) {
    val from = (value?.get("from") as? JsonPrimitive)?.content
    val to = (value?.get("to") as? JsonPrimitive)?.content
    if (value == null || from == null || to == null || !Analytics.isFilled(item, value)) {
        OutlinedButton(
            onClick = { onChange(range("22:00", "06:00")) },
            modifier = Modifier.testTag("field-${item.id}-start"),
        ) { Text("تحديد وقت ${plain(item.name)}") }
        // أوقات شائعة: ضغطة وحدة تحدد النوم والاستيقاظ
        Hint("أو اختر وقتًا شائعًا:")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            COMMON_RANGES.forEach { (a, b) ->
                FilterChip(shape = chipShape(), colors = chipColors(), selected = false, onClick = { onChange(range(a, b)) },
                    label = { Text("${clockWord(a)} إلى ${clockWord(b)}") },
                    modifier = Modifier.testTag("field-${item.id}-preset-${a.take(2)}"))
            }
        }
    } else RangeSet(item, from, to, onChange)
}

/** وقت محدد: الصندوقان والمدة والمسح ونافذة الساعة. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeSet(item: Item, from: String, to: String, onChange: (JsonElement?) -> Unit) {
    var editing by remember { mutableStateOf<String?>(null) } // "from" أو "to"
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TimeBox("وقت النوم", from, Modifier.weight(1f).testTag("field-${item.id}-from")) { editing = "from" }
        TimeBox("وقت الاستيقاظ", to, Modifier.weight(1f).testTag("field-${item.id}-to")) { editing = "to" }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("مدة ${plain(item.name)}: ${duration(Analytics.rangeMinutes(from, to))}", modifier = Modifier.weight(1f).testTag("field-${item.id}-total"), fontWeight = FontWeight.Bold)
        TextButton(onClick = { onChange(null) }, modifier = Modifier.testTag("field-${item.id}-clear")) { Text("مسح") }
    }
    editing?.let { part ->
        val cur = if (part == "from") from else to
        val st = rememberTimePickerState(cur.substring(0, 2).toInt(), cur.substring(3, 5).toInt(), is24Hour = false)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (part == "from") "وقت النوم" else "وقت الاستيقاظ") },
            text = { TimePicker(st) },
            confirmButton = {
                TextButton(onClick = {
                    val t = "%02d:%02d".format(java.util.Locale.ROOT, st.hour, st.minute)
                    onChange(if (part == "from") range(t, to) else range(from, t)); editing = null
                }, modifier = Modifier.testTag("time-ok")) { Text("تم") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("إلغاء") } },
        )
    }
}

private val COMMON_RANGES = listOf("21:00" to "05:00", "22:00" to "06:00", "23:00" to "07:00", "00:00" to "08:00")

private fun clockWord(t: String): String {
    val h = t.take(2).toInt()
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "$h12 ${if (h in 5..11) "ص" else if (h == 0) "ص" else "م"}"
}

private fun range(from: String, to: String) = buildJsonObject { put("from", from); put("to", to) }

@Composable
internal fun TimeBox(title: String, time: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant, modifier = modifier) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            Text(clock12(time), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

/** 22:30 => 10:30 م */
fun clock12(t: String): String {
    val h = t.substring(0, 2).toInt(); val m = t.substring(3, 5)
    return "${if (h % 12 == 0) 12 else h % 12}:$m ${if (h < 12) "ص" else "م"}"
}

/** 450 => 7 ساعات و30 دقيقة */
fun duration(min: Int): String {
    val h = min / 60; val m = min % 60
    val hs = when (h) { 0 -> ""; 1 -> "ساعة"; 2 -> "ساعتان"; in 3..10 -> "$h ساعات"; else -> "$h ساعة" }
    val ms = if (m == 0) "" else "$m دقيقة"
    return listOf(hs, ms).filter { it.isNotEmpty() }.joinToString(" و").ifEmpty { "0 دقيقة" }
}

/** حدود الأرقام: أي رقم برّاها ما ينحفظ. */
private class Limit(val min: Double, val max: Double, val decimals: Int)
private val LIMITS = mapOf(
    "bodyTemp" to Limit(34.0, 43.0, 1),
    "airTemp" to Limit(-10.0, 55.0, 0),
)
/** أي حقل رقم ثاني (من بيانات قديمة): رقم عادي بحد أقصى معقول. */
private val ANY = Limit(-99999.0, 99999.0, 2)

private fun fmt(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/** يخلي أرقام بس، والسالب في البداية، وفاصلة عشرية وحدة، وبطول معقول. */
internal fun cleanNumber(raw: String): String {
    val t = raw.replace('٫', '.').map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")
    val sb = StringBuilder()
    t.forEachIndexed { i, c ->
        when {
            c.isDigit() -> sb.append(c)
            c == '-' && i == 0 -> sb.append(c)
            c == '.' && '.' !in sb -> sb.append(c)
        }
    }
    return sb.toString().take(8)
}

/** رسالة الخطأ لو الرقم غلط أو برّا الحدود، أو null لو سليم (الفاضي سليم: يمسح القيمة). */
internal fun numberError(itemId: String, text: String): String? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val l = LIMITS[itemId] ?: ANY
    val v = t.toDoubleOrNull()
    val range = "من ${fmt(l.min)} إلى ${fmt(l.max)}"
    if (v == null || !v.isFinite() || v < l.min || v > l.max) return "الرقم غير صحيح ($range)"
    val dec = t.substringAfter('.', "").length
    if (dec > l.decimals) return if (l.decimals == 0) "اكتب رقمًا بدون كسور" else "رقم عشري واحد فقط (مثل 38.5)"
    return null
}
