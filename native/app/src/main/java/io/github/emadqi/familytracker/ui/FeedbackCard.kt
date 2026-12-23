package io.github.emadqi.familytracker.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.emadqi.familytracker.data.Feedback
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** التعليق الذي يُكتب الآن. خارج الشاشة، حتى يبقى النص ويكتمل الإرسال لو انتقل المستخدم إلى تبويب آخر. */
object FeedbackDraft {
    enum class Status { Idle, Sending, Sent, Failed }

    var type by mutableStateOf(Feedback.TYPES.keys.first())
    var text by mutableStateOf("")
        private set
    var status by mutableStateOf(Status.Idle)
        private set
    private val scope = MainScope()

    fun write(value: String) {
        if (status == Status.Sending) return
        text = value.take(Feedback.MAX)
        status = Status.Idle
    }

    /** النص لا يُمسح إلا بعد أن يصل */
    fun send(version: String) {
        if (status == Status.Sending || text.isBlank()) return
        status = Status.Sending
        scope.launch {
            val ok = Feedback.send(type, text, version)
            if (ok) text = ""
            status = if (ok) Status.Sent else Status.Failed
        }
    }
}

@Composable
fun FeedbackCard(version: String) {
    val draft = FeedbackDraft
    val sending = draft.status == FeedbackDraft.Status.Sending
    PlainCard("feedback-card") {
        Text("راسل المبرمج", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Hint("يُرسل تعليقك ونوعه ورقم النسخة فقط. لا يُرسل شيء من سجلات عائلتك.")
        Feedback.TYPES.keys.forEach { t ->
            Row(
                Modifier.fillMaxWidth().selectable(draft.type == t, enabled = !sending, role = Role.RadioButton) { draft.type = t }.testTag("feedback-type-$t"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = draft.type == t, onClick = null)
                Text(t, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Hint("لا تكتب أسماء أو معلومات صحية في تعليقك.")
        OutlinedTextField(
            value = draft.text, onValueChange = draft::write, enabled = !sending, minLines = 3, maxLines = 8,
            label = { Text("اكتب تعليقك") }, modifier = Modifier.fillMaxWidth().testTag("feedback-text"),
        )
        Button(
            onClick = { draft.send(version) }, enabled = !sending && draft.text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().testTag("feedback-send"),
        ) { Text(if (sending) "جارٍ الإرسال…" else "إرسال") }
        when (draft.status) {
            FeedbackDraft.Status.Sent -> Text("وصل تعليقك، شكرًا لك ✓", modifier = Modifier.testTag("feedback-sent"))
            FeedbackDraft.Status.Failed -> Text(
                "لم يصل تعليقك، وما زال مكتوبًا هنا. تأكد من اتصالك بالإنترنت ثم حاول مرة أخرى.",
                color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("feedback-failed"),
            )
            else -> {}
        }
    }
}
