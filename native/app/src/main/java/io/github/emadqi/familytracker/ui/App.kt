package io.github.emadqi.familytracker.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.emadqi.familytracker.BuildConfigInfo
import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.Crypto
import io.github.emadqi.familytracker.data.FamilyData
import io.github.emadqi.familytracker.data.FamilyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ar"))
fun showDate(iso: String): String = LocalDate.parse(iso).format(dayFormat)

/** خطوات الاستيراد */
private sealed interface ImportStep {
    data object Reading : ImportStep
    data class Password(val box: JsonObject, val wrong: Boolean) : ImportStep
    data class Preview(val data: FamilyData) : ImportStep
    data object Saving : ImportStep
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyApp(store: FamilyStore) {
    FamilyTheme {
        val state by store.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val snack = remember { SnackbarHostState() }
        var step by remember { mutableStateOf<ImportStep?>(null) }

        LaunchedEffect(Unit) { store.load() }

        fun say(msg: String) { scope.launch { snack.showSnackbar(msg) } }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            step = ImportStep.Reading
            scope.launch {
                val text = withContext(Dispatchers.IO) { readText(context, uri) }
                if (text == null) { step = null; say("تعذّر فتح الملف، أو أنه أكبر من 25 ميجابايت"); return@launch }
                when (val p = withContext(Dispatchers.Default) { Codec.parseFile(text) }) {
                    is Codec.Parsed.Bad -> { step = null; say(p.message) }
                    is Codec.Parsed.Locked -> step = ImportStep.Password(p.box, wrong = false)
                    is Codec.Parsed.Data -> step = ImportStep.Preview(p.data)
                }
            }
        }

        Scaffold(
            topBar = { CenterAlignedTopAppBar(title = { Text("سجل العائلة", fontWeight = FontWeight.Bold) }) },
            snackbarHost = { SnackbarHost(snack) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { pad ->
            Column(
                Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SaveBar(state) { scope.launch { if (store.retry()) say("تم الحفظ ✓") } }
                DataCard(state)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("📥 استيراد ملف", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("اختر ملف بيانات من سجل العائلة (مع كلمة سر أو بدونها). قبل الحفظ نعرض لك ما في الملف.", style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            enabled = state.status != FamilyStore.Status.Loading && state.status != FamilyStore.Status.Corrupt && step == null,
                            modifier = Modifier.testTag("import"),
                        ) { Text("اختيار ملف") }
                    }
                }
                Text(
                    "النسخة ${BuildConfigInfo.versionName(context)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }

        when (val s = step) {
            null -> {}
            ImportStep.Reading, ImportStep.Saving -> Busy(if (s == ImportStep.Saving) "جارٍ الحفظ…" else "جارٍ قراءة الملف…")
            is ImportStep.Password -> PasswordDialog(
                wrong = s.wrong,
                onCancel = { step = null },
                onOk = { pass ->
                    step = ImportStep.Reading
                    scope.launch {
                        val r = withContext(Dispatchers.Default) {
                            try { Crypto.decrypt(s.box, pass)?.let { Codec.parseDecrypted(it) } } catch (e: Crypto.BadFile) { Codec.Parsed.Bad("الملف تالف، ولم يتغيّر شيء في بياناتك") }
                        }
                        step = when (r) {
                            null -> s.copy(wrong = true)
                            is Codec.Parsed.Data -> ImportStep.Preview(r.data)
                            is Codec.Parsed.Bad -> { say(r.message); null }
                            is Codec.Parsed.Locked -> { say("الملف تالف، ولم يتغيّر شيء في بياناتك"); null }
                        }
                    }
                },
            )
            is ImportStep.Preview -> PreviewDialog(
                data = s.data,
                onCancel = { step = null },
                onImport = { replace ->
                    step = ImportStep.Saving
                    scope.launch {
                        val r = if (replace) store.importReplace(s.data) else store.importMerge(s.data)
                        step = null
                        when (r) {
                            is FamilyStore.Result.Ok -> say("تم استيراد ${r.members} فرد و${r.entries} سجل ✓")
                            is FamilyStore.Result.Failed -> say(r.message)
                        }
                    }
                },
            )
        }
    }
}

/** الشريط الأحمر: يبقى ظاهر لين ينحل الحفظ (ما يختفي بعد ثواني). */
@Composable
private fun SaveBar(state: FamilyStore.State, onRetry: () -> Unit) {
    if (state.status != FamilyStore.Status.SaveFailed && state.status != FamilyStore.Status.Corrupt) return
    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().testTag("savebar")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("⚠️ ${state.error}", color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
            if (state.status == FamilyStore.Status.SaveFailed) {
                Button(onClick = onRetry) { Text("إعادة المحاولة") }
            }
        }
    }
}

@Composable
private fun DataCard(state: FamilyStore.State) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth().testTag("data")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🗂️ بياناتك", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (state.status == FamilyStore.Status.Loading) { Text("جارٍ التحميل…"); return@Column }
            val d = state.data
            Stats(d, Modifier.testTag("stats"))
            if (d.isEmpty) Text("لا توجد بيانات بعد. التسجيل اليومي في المرحلة القادمة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Stats(d: FamilyData, modifier: Modifier = Modifier) {
    val byMember = d.entries.groupingBy { it.memberId }.eachCount()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("الأفراد: ${d.members.size}")
        Text("السجلات: ${d.entries.size}")
        val first = d.firstDate; val last = d.lastDate
        if (first != null && last != null) Text("من ${showDate(first)} إلى ${showDate(last)}")
        if (d.entries.any { it.memberId == "family" }) Text("• يوم العائلة: ${byMember["family"] ?: 0} سجل", color = MaterialTheme.colorScheme.onSurfaceVariant)
        d.members.forEach { m -> Text("• ${m.name}: ${byMember[m.id] ?: 0} سجل", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun Busy(text: String) {
    AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator(); Text(text)
        }
    })
}

@Composable
private fun PasswordDialog(wrong: Boolean, onCancel: () -> Unit, onOk: (String) -> Unit) {
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("الملف مقفول بكلمة سر") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (wrong) "كلمة السر غير صحيحة، حاول مرة أخرى." else "اكتب كلمة السر التي وضعتها عند التصدير.",
                    color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it }, singleLine = true, label = { Text("كلمة السر") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.testTag("password"),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onOk(pass) }, enabled = pass.isNotEmpty(), modifier = Modifier.testTag("password-ok")) { Text("فتح") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("إلغاء") } },
    )
}

@Composable
private fun PreviewDialog(data: FamilyData, onCancel: () -> Unit, onImport: (replace: Boolean) -> Unit) {
    var replace by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("ما في الملف") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("preview"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Stats(data)
                Choice("دمج مع بياناتي", "يضيف ما في الملف، والسجل المكرر يأخذ قيمة الملف.", !replace) { replace = false }
                Choice("استبدال كل بياناتي", "يحذف بياناتك الحالية ويضع الملف مكانها. نأخذ نسخة تلقائية قبلها.", replace, Modifier.testTag("replace")) { replace = true }
            }
        },
        confirmButton = { TextButton(onClick = { onImport(replace) }, modifier = Modifier.testTag("import-ok")) { Text("استيراد") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("إلغاء") } },
    )
}

@Composable
private fun Choice(title: String, hint: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().selectable(selected, onClick = onClick, role = Role.RadioButton), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 8.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** يقرأ الملف المختار كنص، أو null لو ما انفتح أو أكبر من الحد. */
private fun readText(context: Context, uri: Uri): String? = try {
    val size = context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
    }
    if (size != null && size > Codec.MAX_FILE_BYTES) null
    else context.contentResolver.openInputStream(uri)?.use { input ->
        val bytes = input.readNBytesCompat(Codec.MAX_FILE_BYTES + 1)
        if (bytes.size > Codec.MAX_FILE_BYTES) null else String(bytes, Charsets.UTF_8)
    }
} catch (e: Exception) {
    null
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
