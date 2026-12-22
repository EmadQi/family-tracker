package io.github.emadqi.familytracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.emadqi.familytracker.data.FamilyData
import io.github.emadqi.familytracker.data.Member

/** الإعدادات: أفراد العائلة (إضافة وتعديل الاسم وحذف)، ثم البطاقات الباقية (العائلة التجريبية والمظهر و«راسل المبرمج»). */
@Composable
fun SettingsScreen(
    d: FamilyData,
    enabled: Boolean,
    version: String,
    onAdd: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    extra: @Composable () -> Unit = {},
) {
    var deleting by remember { mutableStateOf<Member?>(null) }
    var newName by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GroupTitle("العائلة")
        FamilyCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("أفراد العائلة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (d.members.isEmpty()) Hint("لا يوجد أفراد بعد.")
                d.members.forEachIndexed { i, m ->
                    androidx.compose.runtime.key(m.id) {
                        MemberRow(m, i, enabled, onRename = { onRename(m.id, it) }, onDelete = { deleting = m })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it.take(60) }, singleLine = true, label = { Text("اسم فرد جديد") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (newName.isNotBlank()) { onAdd(newName); newName = "" }; focus.clearFocus() }),
                        modifier = Modifier.weight(1f).testTag("member-new"),
                    )
                    Button(onClick = { onAdd(newName); newName = "" }, enabled = enabled && newName.isNotBlank(), modifier = Modifier.testTag("member-add")) { Text("إضافة") }
                }
            }
        }
        extra()
        Hint("النسخة $version", Modifier.align(Alignment.CenterHorizontally))
    }
    deleting?.let { m ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف \"${m.name}\" وكل سجلاته؟") },
            text = { Text("لا يمكن التراجع عن الحذف. إذا كنت تحتاج سجلاته، فصدّر نسخة احتياطية قبل الحذف.") },
            confirmButton = {
                TextButton(onClick = { onDelete(m.id); deleting = null }, modifier = Modifier.testTag("delete-ok")) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("إلغاء") } },
        )
    }
}

/** عنوان مجموعة في الإعدادات (العائلة، التذكير، المظهر…). */
@Composable
fun GroupTitle(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp).testTag("group-$text"))

/** اسم الفرد: يُحفظ لما يطلع من الحقل أو يضغط «تم» (مو مع كل حرف). */
@Composable
private fun MemberRow(m: Member, index: Int, enabled: Boolean, onRename: (String) -> Unit, onDelete: () -> Unit) {
    var name by remember { mutableStateOf(m.name) }
    LaunchedEffect(m.name) { name = m.name }
    val focus = LocalFocusManager.current
    fun commit() { if (name.isNotBlank() && name.trim() != m.name) onRename(name) else name = m.name }
    // لو انتقل لتبويب ثاني وهو يكتب: الاسم الجديد ينحفظ وما يضيع
    val leave by androidx.compose.runtime.rememberUpdatedState { if (name.isNotBlank() && name.trim() != m.name) onRename(name) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { leave() } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(60) }, singleLine = true, enabled = enabled,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }), // الطلعة من الحقل تحفظ
            modifier = Modifier.weight(1f).testTag("member-name-$index").onFocusChanged { if (!it.isFocused) commit() },
        )
        TextButton(onClick = onDelete, enabled = enabled, modifier = Modifier.testTag("member-delete-$index")) {
            Text("حذف", color = MaterialTheme.colorScheme.error)
        }
    }
}
