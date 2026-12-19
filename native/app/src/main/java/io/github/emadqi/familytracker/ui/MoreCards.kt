package io.github.emadqi.familytracker.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.emadqi.familytracker.Family

@Composable
fun PlainCard(tag: String, content: @Composable () -> Unit) {
    FamilyCard(modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

/** شريط ثابت فوق لما تكون في العائلة التجريبية. */
@Composable
fun DemoBanner(onBack: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().testTag("demo-banner")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("أنت في العائلة التجريبية، وبياناتك محفوظة بشكل منفصل", color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Bold)
            Button(onClick = onBack, modifier = Modifier.testTag("demo-leave")) { Text("العودة إلى بياناتي") }
        }
    }
}

/** العائلة التجريبية: تجربة الملخصات على 3 سنوات بدون ما تلمس بياناتك. */
@Composable
fun DemoCard(space: String, hasDemo: Boolean, onLoad: () -> Unit, onOpen: () -> Unit, onLeave: () -> Unit, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    PlainCard("demo-card") {
        Title("العائلة التجريبية")
        Hint("عائلة من 5 أفراد فيها سجلات 3 سنوات، لتجربة التطبيق والملخصات. محفوظة بشكل منفصل، ولا تلمس بياناتك.")
        if (space == Family.DEMO) {
            Button(onClick = onLeave, modifier = Modifier.fillMaxWidth().testTag("demo-leave-settings")) { Text("العودة إلى بياناتي") }
        } else if (hasDemo) {
            Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().testTag("demo-open")) { Text("فتح العائلة التجريبية") }
        } else {
            Button(onClick = onLoad, modifier = Modifier.fillMaxWidth().testTag("demo-load")) { Text("تحميل العائلة التجريبية (3 سنوات)") }
        }
        if (hasDemo) {
            OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().testTag("demo-delete")) { Text("مسح العائلة التجريبية") }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("مسح العائلة التجريبية؟") },
            text = { Text("تُمسح العائلة التجريبية فقط، وبياناتك تبقى كما هي. تقدر تحمّلها مرة ثانية في أي وقت.") },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete() }, modifier = Modifier.testTag("demo-delete-ok")) { Text("مسح", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } },
        )
    }
}

private val THEMES = listOf("auto" to "حسب الجهاز", "light" to "نهاري", "dark" to "ليلي")

@Composable
fun ThemeCard(theme: String, onTheme: (String) -> Unit) {
    PlainCard("theme-card") {
        Title("المظهر")
        THEMES.forEach { (key, label) ->
            Row(
                Modifier.fillMaxWidth().selectable(theme == key, role = Role.RadioButton) { onTheme(key) }.testTag("theme-$key"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = theme == key, onClick = null)
                Text(label, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
fun LookCard(look: String, onLook: (String) -> Unit) {
    PlainCard("look-card") {
        Title("الشكل")
        Look.entries.forEach { l ->
            Row(
                Modifier.fillMaxWidth().selectable(look == l.key, role = Role.RadioButton) { onLook(l.key) }.testTag("look-${l.key}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = look == l.key, onClick = null)
                Text(l.label, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

private const val FORM = "https://docs.google.com/forms/d/e/1FAIpQLSdvOKFbNUWjHcQXXaq5EDgVQpU_YyMqjJhCyNOdOpZ43vLfqQ/viewform?usp=pp_url"

/** رابط نموذج الملاحظات: فيه اسم الصفحة ورقم النسخة بس، ولا شيء من بيانات العائلة. */
fun feedbackUrl(page: String, version: String): String =
    "$FORM&entry.1448504037=${Uri.encode(page)}&entry.919540342=${Uri.encode(version)}"

@Composable
fun FeedbackCard(onOpen: () -> Unit) {
    PlainCard("feedback-card") {
        Title("رأيك في سجل العائلة")
        Hint("لا يُرسل معه أي شيء من بيانات عائلتك، فقط اسم الصفحة ورقم النسخة.")
        OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth().testTag("feedback")) { Text("راسل المبرمج") }
    }
}

fun openFeedback(c: Context, version: String): Boolean = try {
    c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(feedbackUrl("الإعدادات", version))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (e: Exception) { false }

/** النسخة التلقائية قبل «استبدال الكل»: تقدر ترجع لها أو تحذفها. */
@Composable
fun UndoCard(time: String, enabled: Boolean, onRestore: () -> Unit, onDelete: () -> Unit) {
    var ask by remember { mutableStateOf<String?>(null) }
    PlainCard("undo-card") {
        Title("نسخة تلقائية")
        Hint("أخذنا نسخة من بياناتك قبل آخر «استبدال الكل» ($time). تقدر ترجع لها إذا ما كان الاستيراد صحيحًا.")
        Button(onClick = { ask = "restore" }, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("undo-restore")) { Text("استرجاع بياناتي") }
        OutlinedButton(onClick = { ask = "delete" }, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("undo-delete")) { Text("حذف النسخة") }
    }
    ask?.let { a ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(if (a == "restore") "استرجاع بياناتك من النسخة التلقائية؟" else "حذف النسخة التلقائية؟") },
            text = { Text(if (a == "restore") "ترجع بياناتك كما كانت قبل آخر «استبدال الكل»، وأي تعديل بعدها يُلغى." else "لن تقدر بعدها تتراجع عن آخر «استبدال الكل».") },
            confirmButton = {
                TextButton(onClick = { ask = null; if (a == "restore") onRestore() else onDelete() }, modifier = Modifier.testTag("undo-ok")) {
                    Text(if (a == "restore") "استرجاع" else "حذف")
                }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("إلغاء") } },
        )
    }
}

private val WEEK_ORDER = listOf(6, 0, 1, 2, 3, 4, 5) // السبت أول، والأرقام 0 = الأحد
private val DAY_NAMES = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")

/** «اليوم 9:00 م» أو «غدًا …» أو اسم اليوم. */
fun nextReminderText(ms: Long): String {
    val t = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
    val today = java.time.LocalDate.now()
    val day = when (t.toLocalDate()) { today -> "اليوم"; today.plusDays(1) -> "غدًا"; else -> DAY_NAMES[t.dayOfWeek.value % 7] }
    return "$day ${clock12("%02d:%02d".format(java.util.Locale.ROOT, t.hour, t.minute))}"
}

/** حالة التذكير للشاشة (من SharedPreferences حق أندرويد). */
data class ReminderView(val on: Boolean, val times: List<String>, val days: Set<Int>, val enabled: Boolean, val next: Long?, val todayFilled: Boolean = false)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ReminderCard(r: ReminderView, onTurn: (Boolean) -> Unit, onTimes: (List<String>) -> Unit, onDays: (Set<Int>) -> Unit, onEnable: () -> Unit, onTest: () -> Unit) {
    var editing by remember { mutableStateOf<Int?>(null) } // رقم الوقت اللي ينعدّل (أو times.size لوقت جديد)
    val times = r.times.ifEmpty { listOf(io.github.emadqi.familytracker.Reminders.DEFAULT_TIME) }
    PlainCard("reminder-card") {
        Title("التذكير")
        Row(
            Modifier.fillMaxWidth().toggleableRow(r.on, onTurn).testTag("reminder-on"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("تذكير يومي بالتسجيل", modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = r.on, onCheckedChange = null)
        }
        if (!r.on) {
            Hint("تنبيه يومي في الوقت الذي تختاره، حتى لا يفوتك تسجيل يوم عائلتك.")
            return@PlainCard
        }
        times.forEachIndexed { i, t ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeBox("الوقت", t, Modifier.weight(1f).testTag("reminder-time-$i")) { editing = i }
                if (times.size > 1) TextButton(onClick = { onTimes(times.filterIndexed { j, _ -> j != i }) }, modifier = Modifier.testTag("reminder-del-$i")) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (times.size < io.github.emadqi.familytracker.Reminders.MAX_TIMES) {
            TextButton(onClick = { editing = times.size }, modifier = Modifier.testTag("reminder-add")) { Text("＋ إضافة وقت") }
        }
        Hint("أيام التذكير")
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("reminder-days")) {
            WEEK_ORDER.forEach { d ->
                androidx.compose.material3.FilterChip(shape = chipShape(), colors = chipColors(), selected = d in r.days,
                    onClick = { onDays(if (d in r.days) r.days - d else r.days + d) },
                    label = { Text(DAY_NAMES[d]) },
                    modifier = Modifier.testTag("reminder-day-$d"),
                )
            }
        }
        if (!r.enabled) {
            Text("التنبيهات متوقفة لتطبيق سجل العائلة من إعدادات الجوال، لذلك لن يصلك التذكير.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button(onClick = onEnable, modifier = Modifier.fillMaxWidth().testTag("reminder-enable")) { Text("السماح بالتنبيهات") }
        }
        Hint(
            (if (r.next != null) "التذكير القادم: ${nextReminderText(r.next)}. " else if (r.days.isEmpty()) "اختر يومًا واحدًا على الأقل. " else "") +
                "إذا سجّلت قبل موعد التذكير، فلن يصلك تذكير في ذلك اليوم.",
            Modifier.testTag("reminder-next"),
        )
        if (r.todayFilled) Text("✓ سجّلت يوم اليوم في بياناتك، لذلك لن يصلك تذكير اليوم.", style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("reminder-today-filled"))
        androidx.compose.material3.OutlinedButton(onClick = onTest, modifier = Modifier.fillMaxWidth().testTag("reminder-test")) { Text("جرّب التنبيه الآن") }
    }
    editing?.let { i ->
        val cur = times.getOrNull(i) ?: io.github.emadqi.familytracker.Reminders.DEFAULT_TIME
        val st = androidx.compose.material3.rememberTimePickerState(cur.substring(0, 2).toInt(), cur.substring(3, 5).toInt(), is24Hour = false)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("وقت التذكير") },
            text = { androidx.compose.material3.TimePicker(st) },
            confirmButton = {
                TextButton(onClick = {
                    val t = "%02d:%02d".format(java.util.Locale.ROOT, st.hour, st.minute)
                    onTimes(if (i < times.size) times.mapIndexed { j, x -> if (j == i) t else x } else times + t)
                    editing = null
                }, modifier = Modifier.testTag("time-ok")) { Text("تم") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("إلغاء") } },
        )
    }
}

private fun Modifier.toggleableRow(on: Boolean, onChange: (Boolean) -> Unit) =
    this.then(Modifier.selectable(on, role = Role.Switch) { onChange(!on) })
