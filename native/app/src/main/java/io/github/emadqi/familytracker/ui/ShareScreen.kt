package io.github.emadqi.familytracker.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Text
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
import io.github.emadqi.familytracker.data.FamilyData

/** «المشاركة»: البيانات، والتصدير (نسخة احتياطية)، والاستيراد. */
@Composable
fun ShareScreen(d: FamilyData, enabled: Boolean, undo: @Composable () -> Unit = {}, onImport: () -> Unit, onExport: (memberIds: Set<String>, toDownloads: Boolean, pass: String) -> Unit) {
    // الأفراد اللي ما ينصدّرون (الافتراضي: الكل ينصدّر، والفرد الجديد ينصدّر تلقائيًا)
    var skip by remember { mutableStateOf(emptySet<String>()) }
    val ids = d.members.map { it.id }.filter { it !in skip }.toSet()
    var pass by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val passOk = pass.isEmpty() || pass == again
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth().testTag("export-card")) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("📤 تصدير نسخة احتياطية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Hint("ملف فيه بياناتك تحفظه عندك. تقدر تستورده في أي وقت، أو تنقله لجوال جديد. يوم العائلة ينصدّر دائمًا.")
                d.members.forEachIndexed { i, m ->
                    Row(
                        Modifier.fillMaxWidth().toggleable(m.id !in skip, role = Role.Checkbox) { on -> skip = if (on) skip - m.id else skip + m.id }
                            .testTag("export-member-$i"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = m.id !in skip, onCheckedChange = null)
                        Text(m.name, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it.take(200) }, singleLine = true,
                    label = { Text("🔒 كلمة سر للملف (اختياري)") }, placeholder = { Text("اتركها فارغة لملف بدون كلمة سر") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth().testTag("export-pass"),
                )
                if (pass.isNotEmpty()) {
                    OutlinedTextField(
                        value = again, onValueChange = { again = it.take(200) }, singleLine = true,
                        label = { Text("أكّد كلمة السر") }, isError = again.isNotEmpty() && !passOk,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth().testTag("export-pass-again"),
                    )
                    Hint(if (again.isNotEmpty() && !passOk) "كلمتا السر غير متطابقتين." else "لن يُفتح الملف إلا بكلمة السر. إذا نسيتها فلا توجد أي طريقة لفتح الملف.")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Button(onClick = { onExport(ids, true, pass) }, enabled = enabled && !d.isEmpty && passOk, modifier = Modifier.fillMaxWidth().testTag("export-downloads")) {
                        Text("⬇️ حفظ في التنزيلات")
                    }
                }
                OutlinedButton(onClick = { onExport(ids, false, pass) }, enabled = enabled && !d.isEmpty && passOk, modifier = Modifier.fillMaxWidth().testTag("export-share")) {
                    Text("مشاركة")
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("📥 استيراد ملف", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Hint("اختر ملف بيانات من سجل العائلة (مع كلمة سر أو بدونها). قبل الحفظ نعرض لك ما في الملف.")
                Button(onClick = onImport, enabled = enabled, modifier = Modifier.testTag("import")) { Text("اختيار ملف") }
            }
        }
        undo()
        DataCard(d)
    }
}
