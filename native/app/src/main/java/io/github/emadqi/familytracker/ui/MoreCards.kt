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
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth().testTag(tag)) {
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
            Text("🧪 أنت في العائلة التجريبية، وبياناتك محفوظة بشكل منفصل", color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Bold)
            Button(onClick = onBack, modifier = Modifier.testTag("demo-leave")) { Text("العودة إلى بياناتي") }
        }
    }
}

/** العائلة التجريبية: تجربة الملخصات على 3 سنوات بدون ما تلمس بياناتك. */
@Composable
fun DemoCard(space: String, hasDemo: Boolean, onLoad: () -> Unit, onOpen: () -> Unit, onLeave: () -> Unit, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    PlainCard("demo-card") {
        Title("🧪 العائلة التجريبية")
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
        Title("🌓 المظهر")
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

private const val FORM = "https://docs.google.com/forms/d/e/1FAIpQLSdvOKFbNUWjHcQXXaq5EDgVQpU_YyMqjJhCyNOdOpZ43vLfqQ/viewform?usp=pp_url"

/** رابط نموذج الملاحظات: فيه اسم الصفحة ورقم النسخة بس، ولا شيء من بيانات العائلة. */
fun feedbackUrl(page: String, version: String): String =
    "$FORM&entry.1448504037=${Uri.encode(page)}&entry.919540342=${Uri.encode(version)}"

@Composable
fun FeedbackCard(onOpen: () -> Unit) {
    PlainCard("feedback-card") {
        Title("💬 رأيك في سجل العائلة")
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
        Title("↩️ نسخة تلقائية")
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
