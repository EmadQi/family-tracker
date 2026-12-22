package io.github.emadqi.familytracker.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.emadqi.familytracker.Family
import io.github.emadqi.familytracker.data.BackupPolicy

/** نص حالة آخر نسخة احتياطية. */
fun backupStatus(days: Int?): String = when (days) {
    null -> "لم تحفظ نسخة احتياطية بعد."
    0 -> "آخر نسخة: اليوم."
    1 -> "آخر نسخة: أمس."
    else -> "آخر نسخة: قبل ${daysWord(days)}."
}

/** بطاقة التنبيه في «اليوم» لما يمرّ وقت طويل بدون نسخة احتياطية. */
@Composable
fun BackupBanner(days: Int?, onSave: () -> Unit, onLater: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer),
        modifier = Modifier.fillMaxWidth().testTag("backup-banner"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (days == null) "لم تحفظ نسخة احتياطية بعد" else "لم تحفظ نسخة احتياطية منذ ${daysWord(days)}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            Text("بياناتك على هذا الجوال فقط. إذا ضاع الجوال أو حُذف التطبيق، ضاعت معه.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSave, modifier = Modifier.testTag("backup-save")) { Text("احفظ نسخة الآن") }
                OutlinedButton(onClick = onLater, modifier = Modifier.testTag("backup-later")) { Text("ذكّرني لاحقًا") }
            }
        }
    }
}

/** في «المشاركة»: كم يوم مرّ، وتشغيل أو إيقاف التذكير. */
@Composable
fun BackupStatusCard(days: Int?, remind: Boolean, onRemind: (Boolean) -> Unit) {
    PlainCard("backup-card") {
        Text("النسخة الاحتياطية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(backupStatus(days), modifier = Modifier.testTag("backup-status"))
        Row(
            Modifier.fillMaxWidth().toggleable(remind, role = Role.Switch) { onRemind(it) }.testTag("backup-remind"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("ذكّرني كل ${BackupPolicy.EVERY_DAYS} يومًا", modifier = Modifier.weight(1f))
            Switch(checked = remind, onCheckedChange = null)
        }
    }
}

/** حجم الخط (فوق حجم خط النظام): للكبار. */
/** الخصوصية: إخفاء المحتوى في «التطبيقات الأخيرة» (مقفول افتراضيًا). */
@Composable
fun PrivacyCard(hide: Boolean, blocksScreenshots: Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU, onHide: (Boolean) -> Unit) {
    PlainCard("privacy-card") {
        Row(
            Modifier.fillMaxWidth().toggleable(hide, role = Role.Switch) { onHide(it) }.testTag("hide-recents"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("إخفاء المحتوى في التطبيقات الأخيرة", modifier = Modifier.weight(1f))
            Switch(checked = hide, onCheckedChange = null)
        }
        Hint(
            if (blocksScreenshots) "لا تظهر بيانات العائلة عند التنقل بين التطبيقات. في هذا الجوال يمنع تشغيله تصوير الشاشة داخل التطبيق أيضًا."
            else "لا تظهر بيانات العائلة عند التنقل بين التطبيقات. تصوير الشاشة يبقى مسموحًا."
        )
    }
}

@Composable
fun FontScaleCard(pct: Int, onPick: (Int) -> Unit) {
    PlainCard("font-card") {
        Text("حجم الخط", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        listOf(100 to "عادي", 115 to "كبير", 130 to "كبير جدًا").forEach { (v, label) ->
            Row(
                Modifier.fillMaxWidth().selectable(pct == v, role = Role.RadioButton) { onPick(v) }.testTag("font-$v"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = pct == v, onClick = null)
                Text(label, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** تأجيل التذكير: وقت الانتهاء بالملي ثانية. */
fun snoozeUntil(now: Long = System.currentTimeMillis()): Long = now + BackupPolicy.SNOOZE_DAYS * 86_400_000L

/** مكتوبة هنا عشان الشاشة تناديها بدون ما تعرف تفاصيل Family. */
fun markBackupDone(c: android.content.Context) = Family.markBackup(c)
