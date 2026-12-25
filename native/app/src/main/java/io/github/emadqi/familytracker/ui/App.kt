package io.github.emadqi.familytracker.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.github.emadqi.familytracker.Family
import io.github.emadqi.familytracker.Reminders
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.foundation.isSystemInDarkTheme
import io.github.emadqi.familytracker.R
import io.github.emadqi.familytracker.data.BackupPolicy
import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.Crypto
import io.github.emadqi.familytracker.data.FamilyData
import io.github.emadqi.familytracker.data.FamilyStore
import io.github.emadqi.familytracker.data.TodayLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.time.Instant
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

private enum class Tab(val label: String, val icon: Int) { Entry("اليوم", R.drawable.ic_today), Summary("الملخص", R.drawable.ic_summary), Share("المشاركة", R.drawable.ic_share), Settings("الإعدادات", R.drawable.ic_settings) }

/** حفظ إعداد التذكير بالدور (واحد بعد الثاني). */
private val REMINDER_IO = Dispatchers.IO.limitedParallelism(1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyApp(store: FamilyStore, space: String = Family.MINE, theme: String = "auto", look: String = "grouped", fontScale: Int = 100) {
    val dark = when (theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    FamilyTheme(dark = dark, look = Look.of(look), fontScale = fontScale) {
        val state by store.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val backup by Family.backup.collectAsStateWithLifecycle()
        val nowMs = System.currentTimeMillis()
        val backupDays = BackupPolicy.daysSince(nowMs, backup.lastAt)
        val snack = remember { SnackbarHostState() }
        var step by remember { mutableStateOf<ImportStep?>(null) }
        var tab by rememberSaveable { mutableStateOf(Tab.Entry) }
        var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
        var sum by rememberSaveable(stateSaver = SumUi.Saver) { mutableStateOf(SumUi()) }
        val enabled = state.status == FamilyStore.Status.Ok || state.status == FamilyStore.Status.SaveFailed
        var busy by remember { mutableStateOf<String?>(null) }
        // النسخة التلقائية: تتحدّث بعد كل تغيير في البيانات، وبعد «حذف النسخة» (snapTick)
        var snapTick by remember { mutableStateOf(0) }
        val snapTime = remember(state.data, snapTick) { store.snapshotTime() }
        val version = BuildConfigInfo.versionName(context)
        val demoExists by Family.demoExists.collectAsStateWithLifecycle()

        // الضغط على تنبيه التذكير: تسجيل اليوم
        val openToday by Family.openToday.collectAsStateWithLifecycle()
        val wantTab by Family.wantTab.collectAsStateWithLifecycle()
        // «انفتح الطلب؟» في Family مو في الشاشة: لو انفتح التطبيق من الاختصار نفسه، الطلب يوصل قبل ما تنرسم الشاشة
        LaunchedEffect(wantTab, space) {
            if (space == Family.MINE && wantTab.first != Family.handledTab) {
                Family.handledTab = wantTab.first
                Tab.entries.firstOrNull { it.name.lowercase() == wantTab.second }?.let { tab = it }
            }
        }
        LaunchedEffect(openToday, space) {
            if (space == Family.MINE && openToday != Family.handledOpen) { Family.handledOpen = openToday; tab = Tab.Entry; date = LocalDate.now().toString() }
        }

        // التطبيق بقي مفتوح من أمس: لو كان على «اليوم»، ينتقل ليوم اليوم الجديد (وإلا ينسجّل في تاريخ أمس)
        var seenToday by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
        LifecycleResumeEffect(Unit) {
            val now = LocalDate.now().toString()
            date = TodayLogic.rollDate(date, seenToday, now); seenToday = now
            onPauseOrDispose {}
        }

        // ساعة الجوال والبطارية فوق: فاتحة على الترويسة الغامقة (الليلي، والرملي في الحالتين)
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            (view.context as? android.app.Activity)?.window?.let { w ->
                val bars = androidx.core.view.WindowCompat.getInsetsController(w, view)
                bars.isAppearanceLightStatusBars = !dark && Look.of(look) != Look.Sand
                bars.isAppearanceLightNavigationBars = !dark
            }
        }

        // التذكير: الإعداد في أندرويد، ونقراه من جديد لما يرجع المستخدم للتطبيق (يمكن غيّر التنبيهات من الإعدادات)
        fun readReminders(): ReminderView = Reminders.config(context).let {
            ReminderView(it.on, it.times, it.days, Reminders.enabled(context), Reminders.nextAt(context), Reminders.todayFilled(context))
        }
        var reminders by remember { mutableStateOf(readReminders()) }
        LifecycleResumeEffect(Unit) { reminders = readReminders(); onPauseOrDispose {} }
        // الأيام المعبّاة تتحدّث بعد كل حفظ: نقراها من جديد لما تنفتح الإعدادات
        LaunchedEffect(tab) { if (tab == Tab.Settings) reminders = readReminders() }
        fun setReminders(on: Boolean? = null, times: List<String>? = null, days: List<Int>? = null) {
            // الشاشة تتحدّث على طول، والحفظ بالترتيب: ضغطتين سريعتين على يومين ما تضيع منها وحدة
            reminders = reminders.copy(on = on ?: reminders.on, times = times ?: reminders.times, days = days?.toSet() ?: reminders.days)
            scope.launch {
                val ok = withContext(REMINDER_IO) {
                    runCatching { Reminders.update(context, on, times, days, Family.filledDays(Family.store(context).state.value.data)) }.isSuccess
                }
                if (!ok) snack.showSnackbar("تعذّر حفظ إعداد التذكير، حاول مرة أخرى")
                reminders = readReminders()
            }
        }
        val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { reminders = readReminders() }
        /** يطلب إذن التنبيهات مرة، وبعدها (لو رفض) يفتح إعدادات التنبيهات للتطبيق. */
        fun enableNotifications() {
            val p = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
            val granted = android.os.Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val activity = context as? android.app.Activity
            val canAsk = !granted && (!p.getBoolean("asked", false) ||
                activity?.shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS) == true)
            if (canAsk) {
                p.edit().putBoolean("asked", true).apply()
                notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else if (!Reminders.enabled(context)) {
                runCatching {
                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }
        }

        LaunchedEffect(Unit) { store.load() }

        fun say(msg: String) { scope.launch { snack.showSnackbar(msg) } }
        /** الحفظ يمشي في store.scope: يكمل حتى لو تغيّرت الشاشة. لو فشل يطلع الشريط الأحمر. */
        fun save(block: suspend () -> Boolean) { store.scope.launch { block() } }

        BackHandler(enabled = tab != Tab.Entry) { tab = Tab.Entry }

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
            topBar = { AppHeader() },
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t, onClick = { tab = t },
                            icon = { androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(t.icon), contentDescription = null) }, label = { Text(t.label) },
                            modifier = Modifier.testTag("tab-${t.name.lowercase()}"),
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(snack) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { pad ->
            Column(
                // imePadding: الحقل الذي يُكتب فيه يبقى فوق لوحة المفاتيح
                Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding().verticalScroll(androidx.compose.runtime.key(tab, date) { rememberScrollState() }).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (space == Family.DEMO) DemoBanner { Family.setSpace(context, Family.MINE) }
                SaveBar(
                    state,
                    onRetry = { scope.launch { if (store.retry()) say("تم الحفظ ✓") } },
                    // نسخة احتياطية من اللي على الشاشة (حتى لو الحفظ فشل): قائمة المشاركة
                    onBackup = {
                        val text = Codec.toJson(state.data, Instant.now().toString()).toString()
                        if (!Export.share(context, "family-tracker-${LocalDate.now()}.json", text)) say("تعذّرت المشاركة")
                    },
                )
                if (state.status == FamilyStore.Status.Loading) Text("جارٍ التحميل…") else {
                val d = state.data
                if (tab == Tab.Entry && space == Family.MINE && enabled &&
                    BackupPolicy.due(nowMs, backup.lastAt, backup.snoozeUntil, backup.remind, !d.isEmpty, backup.firstSeen)) {
                    BackupBanner(BackupPolicy.daysSince(nowMs, backup.lastAt) ?: BackupPolicy.daysSince(nowMs, backup.firstSeen), onSave = { tab = Tab.Share }, onLater = { Family.snoozeBackup(context, snoozeUntil()) })
                }
                when (tab) {
                    Tab.Entry -> {
                      // اليوم وقت الرسم، مو وقت الحفظ: كتابة ما انحفظت بعد تنحفظ في يومها حتى لو انتقل المستخدم ليوم ثاني
                      val day = date
                      EntryScreen(
                        d, day, onDate = { date = it }, enabled = enabled,
                        act = EntryActions(
                            setEntry = { owner, itemId, v -> save { store.setEntry(owner, day, itemId, v) } },
                            toggle = { owner, itemId, o -> save { store.toggleEntry(owner, day, itemId, o) } },
                            addOption = { owner, itemId, name -> save { store.addOption(itemId, name, owner, day) } },
                            pickMember = { id -> save { store.setCurrentMember(id) } },
                            addMember = { name -> save { store.addMember(name) } },
                            gotoSettings = { tab = Tab.Settings },
                        ),
                      )
                    }
                    Tab.Summary -> SummaryScreen(
                        d, sum, onUi = { sum = it },
                        // الضغط على يوم في الملخص يفتحه في «اليوم» (ومع الفرد لو معروف)
                        onOpenDay = { day, memberId ->
                            if (memberId != null && memberId != d.currentMemberId && enabled) save { store.setCurrentMember(memberId) }
                            date = day; tab = Tab.Entry
                        },
                    )
                    Tab.Share -> ShareScreen(
                        d, enabled = enabled && step == null, backupDays = backupDays, remind = backup.remind, onRemind = { Family.setBackupRemind(context, it) },
                        undo = {
                            if (snapTime != null) UndoCard(
                                time = snapTime.takeIf { it.length >= 10 }?.let { showDate(it.take(10)) } ?: "وقت غير معروف",
                                enabled = enabled,
                                onRestore = {
                                    scope.launch {
                                        when (val r = store.restoreSnapshot()) {
                                            is FamilyStore.Result.Ok -> { snapTick++; say("تم استرجاع بياناتك ✓") }
                                            is FamilyStore.Result.Failed -> say(r.message)
                                        }
                                    }
                                },
                                onDelete = { store.deleteSnapshot(); snapTick++; say("تم حذف النسخة التلقائية") },
                            )
                        },
                        onImport = { picker.launch(arrayOf("*/*")) },
                        onExport = { ids, toDownloads, pass ->
                            scope.launch {
                                val plain = Codec.toJson(d, Instant.now().toString(), ids).toString()
                                // بكلمة سر: نفس صيغة النسخة القديمة (…-locked.json)
                                val name = "family-tracker-${LocalDate.now()}${if (pass.isEmpty()) "" else "-locked"}.json"
                                val text = if (pass.isEmpty()) plain else try {
                                    withContext(Dispatchers.Default) { Crypto.encrypt(plain, pass).toString() }
                                } catch (e: Exception) { say("تعذّر قفل الملف بكلمة السر"); return@launch }
                                if (toDownloads) {
                                    val ok = withContext(Dispatchers.IO) { Export.saveToDownloads(context, name, text) }
                                    if (ok && space == Family.MINE) markBackupDone(context)
                                    say(if (ok) "تم الحفظ في التنزيلات${if (pass.isEmpty()) "" else " بكلمة سر"} ✓ ($name)" else "تعذّر الحفظ في التنزيلات. جرّب «مشاركة».")
                                } else if (!Export.share(context, name, text)) {
                                    say("تعذّرت المشاركة")
                                } else if (space == Family.MINE) markBackupDone(context)
                            }
                        },
                    )
                    Tab.Settings -> SettingsScreen(
                        d, enabled = enabled, version = version,
                        extra = {
                            GroupTitle("التذكير")
                            ReminderCard(
                                reminders,
                                onTurn = { on ->
                                    if (on) {
                                        enableNotifications()
                                        setReminders(on = true, times = reminders.times.ifEmpty { listOf(Reminders.DEFAULT_TIME) },
                                            days = reminders.days.ifEmpty { (0..6).toSet() }.toList())
                                    } else { setReminders(on = false); say("تم إيقاف التذكير") }
                                },
                                onTimes = { setReminders(times = it) },
                                onDays = { setReminders(days = it.toList()) },
                                onTest = {
                                    if (!Reminders.showNow(context)) { enableNotifications(); reminders = readReminders() }
                                    else say("تم إرسال تنبيه تجريبي")
                                },
                                onEnable = { enableNotifications() },
                            )
                            GroupTitle("البيانات التجريبية")
                            DemoCard(
                                space = space, hasDemo = demoExists,
                                onLoad = {
                                    busy = "جارٍ تجهيز العائلة التجريبية…"
                                    scope.launch {
                                        val r = Family.loadDemo(context) // يغيّر المساحة: الشاشة كلها تنبني من جديد
                                        busy = null
                                        if (r is FamilyStore.Result.Failed) say(r.message)
                                    }
                                },
                                onOpen = { Family.setSpace(context, Family.DEMO) },
                                onLeave = { Family.setSpace(context, Family.MINE) },
                                onDelete = { Family.deleteDemo(context) },
                            )
                            GroupTitle("المظهر")
                            ThemeCard(theme) { Family.setTheme(context, it) }
                            FontScaleCard(fontScale) { Family.setFontScale(context, it) }
                            LookCard(look) { Family.setLook(context, it) }
                            GroupTitle("الخصوصية")
                            val hideRecents by Family.hideRecents.collectAsState()
                            PrivacyCard(hideRecents) { Family.setHideRecents(context, it) }
                            GroupTitle("الملاحظات")
                            FeedbackCard(version)
                        },
                        onAdd = { name -> save { store.addMember(name).also { if (it) scope.launch { snack.showSnackbar("تمت إضافة ${name.trim()} ✓") } } } },
                        onRename = { id, name -> save { store.renameMember(id, name) } },
                        onDelete = { id -> save { store.deleteMember(id) } },
                    )
                }
            } // else
            }
        }

        busy?.let { Busy(it) }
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
private fun SaveBar(state: FamilyStore.State, onRetry: () -> Unit, onBackup: () -> Unit) {
    if (state.status == FamilyStore.Status.SaveFailed || state.status == FamilyStore.Status.Corrupt) Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().testTag("savebar")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
            if (state.status == FamilyStore.Status.SaveFailed) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRetry, modifier = Modifier.testTag("savebar-retry")) { Text("إعادة المحاولة") }
                    androidx.compose.material3.OutlinedButton(onClick = onBackup, modifier = Modifier.testTag("savebar-backup")) { Text("نسخة احتياطية") }
                }
            }
        }
    }
}

@Composable
fun DataCard(d: FamilyData) {
    FamilyCard(modifier = Modifier.fillMaxWidth().testTag("data")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("بياناتك", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Stats(d, Modifier.testTag("stats"))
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
