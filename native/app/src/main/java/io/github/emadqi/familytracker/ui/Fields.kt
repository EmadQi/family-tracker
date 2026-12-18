package io.github.emadqi.familytracker.ui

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
                    FilterChip(
                        selected = m.id in chosen,
                        onClick = {
                            val next = if (m.id in chosen) chosen - m.id else chosen + m.id
                            // بنفس ترتيب الأفراد
                            onChange(members.map { it.id }.filter { it in next }.takeIf { it.isNotEmpty() }?.let { l -> JsonArray(l.map(::JsonPrimitive)) })
                        },
                        label = { Text(m.name) },
                    )
                }
            }
            Hint("اترك الكل بدون تحديد إذا حضرت العائلة كاملة")
        }
        "multi", "select" -> Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(item)
            val multi = item.type == "multi"
            val chosen: List<String> = if (multi) (value as? JsonArray)?.map { (it as JsonPrimitive).content } ?: emptyList()
            else listOfNotNull((value as? JsonPrimitive)?.content)
            // خيار محفوظ وما عاد في القائمة (من ملف قديم) يبقى ظاهر عشان ما يضيع
            val shown = item.options + chosen.filter { it !in item.options }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEach { o ->
                    FilterChip(
                        selected = o in chosen,
                        onClick = {
                            if (multi) {
                                val next = if (o in chosen) chosen - o else chosen + o
                                onChange(next.takeIf { it.isNotEmpty() }?.let { l -> JsonArray(l.map(::JsonPrimitive)) })
                            } else {
                                // الضغطة الثانية على نفس الخيار تلغيه
                                onChange(if (o in chosen) null else JsonPrimitive(o))
                            }
                        },
                        label = { Text(o) },
                    )
                }
                FilterChip(selected = false, onClick = onAddOption, label = { Text("＋ إضافة") }, modifier = Modifier.testTag("$tag-add"))
            }
        }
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

@Composable
private fun Label(item: Item, modifier: Modifier = Modifier) =
    Text(item.name, modifier = modifier, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/**
 * نص أو رقم: ينحفظ بعد ما يوقف المستخدم عن الكتابة بشوي، ولما يطلع من الحقل، ولما تنقفل الشاشة.
 * (ما ننتظر زر «حفظ»: كل تغيير يُحفظ تلقائيًا.)
 */
@Composable
private fun TypedText(saved: String, number: Boolean, onSave: (String) -> Unit, modifier: Modifier) {
    var text by remember { mutableStateOf(saved) }
    var dirty by remember { mutableStateOf(false) }
    val save by rememberUpdatedState(onSave)
    // مؤقت بوقت حقيقي (Main)، مو بساعة الشاشة
    val timer = rememberCoroutineScope { Dispatchers.Main }
    var job by remember { mutableStateOf<Job?>(null) }
    fun flush() { job?.cancel(); if (dirty) { save(text); dirty = false } }
    // لو تغيّرت القيمة المحفوظة من مكان ثاني (استيراد مثلًا) والحقل ما فيه كتابة جديدة
    LaunchedEffect(saved) { if (!dirty) text = saved }
    val latest by rememberUpdatedState(text to dirty)
    DisposableEffect(Unit) { onDispose { if (latest.second) save(latest.first) } }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = if (number) it.filter { c -> c.isDigit() || c == '.' || c == '-' || c == '٫' }.replace('٫', '.') else it
            dirty = true
            job?.cancel()
            job = timer.launch { delay(800); flush() }
        },
        singleLine = number,
        minLines = if (number) 1 else 2,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text,
            imeAction = if (number) ImeAction.Done else ImeAction.Default,
        ),
        modifier = modifier.onFocusChanged { if (!it.isFocused) flush() },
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
        ) { Text("⏰ تحديد وقت ${item.name}") }
        return
    }
    var editing by remember { mutableStateOf<String?>(null) } // "from" أو "to"
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TimeBox("😴 وقت النوم", from, Modifier.weight(1f).testTag("field-${item.id}-from")) { editing = "from" }
        TimeBox("☀️ وقت الاستيقاظ", to, Modifier.weight(1f).testTag("field-${item.id}-to")) { editing = "to" }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("مدة ${item.name}: ${duration(Analytics.rangeMinutes(from, to))}", modifier = Modifier.weight(1f).testTag("field-${item.id}-total"), fontWeight = FontWeight.Bold)
        TextButton(onClick = { onChange(null) }, modifier = Modifier.testTag("field-${item.id}-clear")) { Text("مسح") }
    }
    editing?.let { part ->
        val cur = if (part == "from") from else to
        val st = rememberTimePickerState(cur.substring(0, 2).toInt(), cur.substring(3, 5).toInt(), is24Hour = false)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (part == "from") "😴 وقت النوم" else "☀️ وقت الاستيقاظ") },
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
