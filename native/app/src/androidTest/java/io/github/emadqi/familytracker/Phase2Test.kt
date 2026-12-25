package io.github.emadqi.familytracker

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.emadqi.familytracker.data.FAMILY
import io.github.emadqi.familytracker.data.FamilyData
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performTextInput
import io.github.emadqi.familytracker.data.Feedback
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** المرحلة 2: العائلة التجريبية منفصلة، المظهر، التراجع بعد «استبدال الكل»، و«نسخة احتياطية» في الشريط الأحمر. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class Phase2Test {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val today = LocalDate.now().toString()

    @Before fun setUp() { TestFiles.wipe(); Intents.init() }
    @After fun tearDown() { scenario?.close(); Intents.release() }

    private fun open() { scenario = ActivityScenario.launch(MainActivity::class.java); ui.waitUntilAtLeastOneExists(hasText("سجل العائلة"), 15_000) }
    private fun tag(t: String): SemanticsNodeInteraction = ui.onNodeWithTag(t).performScrollTo()
    private fun waitTag(t: String, ms: Long = 10_000) = ui.waitUntilAtLeastOneExists(hasTestTag(t), ms)
    private fun until(ms: Long = 10_000, what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { ui.waitForIdle(); if (ok()) return; Thread.sleep(200) }
        throw AssertionError(what)
    }

    /** بياناتي: فرد واحد وسجل واحد (قبل فتح الشاشة). */
    private fun seedMine(): FamilyData = runBlocking {
        val s = Family.store(TestFiles.app)
        s.load()
        assertTrue(s.addMember("عماد"))
        assertTrue(s.setEntry(FAMILY, today, "eventNote", JsonPrimitive("يوم في بياناتي")))
        s.readAll()!!
    }

    @Test fun demoIsSeparateFromMyData() {
        val mine = seedMine()
        open()
        ui.onNodeWithTag("tab-settings").performClick()
        tag("demo-load").performClick()
        waitTag("demo-banner", 60_000)
        // التجريبية في قاعدتها، وبياناتي ما تغيّرت
        val demo = Family.store(TestFiles.app, Family.DEMO).readAll()!!
        assertTrue("العائلة التجريبية فاضية", demo.entries.size > 10_000)
        assertTrue("قسم الرياضة رجع", demo.sections.none { it.name == "الرياضة" })
        assertEquals(TestFiles.canonical(mine), TestFiles.canonical(Family.store(TestFiles.app).readAll()!!))
        assertFalse("ما ينحفظ تراجع عن تحميل التجريبية", File(TestFiles.app.filesDir, "undo-demo.json").exists())

        // تعديل في التجريبية ما يوصل لبياناتي
        runBlocking { assertTrue(Family.store(TestFiles.app, Family.DEMO).setEntry(FAMILY, today, "eventNote", JsonPrimitive("تعديل تجريبي"))) }
        assertEquals(TestFiles.canonical(mine), TestFiles.canonical(Family.store(TestFiles.app).readAll()!!))

        // نقفل التطبيق ونفتحه: يرجع للتجريبية (المساحة محفوظة)
        scenario!!.close(); Family.resetForTests()
        open()
        waitTag("demo-banner")
        // العودة لبياناتي
        ui.onNodeWithTag("demo-leave").performClick()
        ui.waitUntilAtLeastOneExists(hasText("يوم العائلة"), 10_000)
        until(what = "ما رجع لبياناتي") { Family.space.value == Family.MINE && ui.onAllNodes(hasTestTag("demo-banner")).fetchSemanticsNodes().isEmpty() }

        // مسح التجريبية: قاعدتها تنمسح وبياناتي تبقى
        ui.onNodeWithTag("tab-settings").performClick()
        tag("demo-delete").performClick()
        ui.onNodeWithTag("demo-delete-ok").performClick()
        until(what = "قاعدة التجريبية ما انمسحت") { !Family.hasDemo(TestFiles.app) }
        waitTag("demo-load")
        assertEquals(TestFiles.canonical(mine), TestFiles.canonical(TestFiles.reopen().readAll()!!))
    }

    @Test fun themeChoiceSurvivesRestart() {
        seedMine()
        open()
        ui.onNodeWithTag("tab-settings").performClick()
        tag("theme-dark").performClick()
        until(what = "المظهر ما تغيّر") { Family.theme.value == "dark" }
        scenario!!.close(); Family.resetForTests()
        open()
        assertEquals("dark", Family.theme.value)
        ui.onNodeWithTag("tab-settings").performClick()
        tag("theme-auto").performClick()
        until(what = "المظهر ما رجع") { Family.theme.value == "auto" }
    }

    @Test fun undoRestoresDataBeforeReplaceAll() {
        val mine = seedMine()
        val r = runBlocking { Family.store(TestFiles.app).importReplace(TestFiles.data("demo.json.gz")) }
        assertTrue(r is io.github.emadqi.familytracker.data.FamilyStore.Result.Ok)
        open()
        ui.onNodeWithTag("tab-share").performClick()
        tag("undo-restore").performClick()
        ui.onNodeWithTag("undo-ok").performClick()
        until(what = "ما رجعت البيانات") {
            Family.store(TestFiles.app).readAll()?.let { TestFiles.canonical(it) == TestFiles.canonical(mine) } == true
        }
        until(what = "النسخة التلقائية ما انمسحت بعد الاسترجاع") { !File(TestFiles.app.filesDir, "undo.json").exists() }
        until(what = "بطاقة التراجع باقية") { ui.onAllNodes(hasTestTag("undo-card")).fetchSemanticsNodes().isEmpty() }
        assertEquals(TestFiles.canonical(mine), TestFiles.canonical(TestFiles.reopen().readAll()!!))
    }

    @Test fun saveBarOffersBackup() {
        seedMine()
        open()
        val store = Family.store(TestFiles.app)
        store.failWritesForTests = true
        runBlocking { assertFalse(store.setEntry(FAMILY, today, "eventNote", JsonPrimitive("ما ينحفظ"))) }
        waitTag("savebar")
        intending(hasAction(Intent.ACTION_CHOOSER)).respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
        tag("savebar-backup").performClick()
        until(what = "قائمة المشاركة ما انفتحت") { Intents.getIntents().any { it.action == Intent.ACTION_CHOOSER } }
        val chooser = Intents.getIntents().first { it.action == Intent.ACTION_CHOOSER }
        val send = androidx.core.content.IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)
        assertNotNull(send)
        store.failWritesForTests = false
        tag("savebar-retry").performClick()
        until(what = "الشريط الأحمر ما اختفى") { ui.onAllNodes(hasTestTag("savebar")).fetchSemanticsNodes().isEmpty() }
    }

    /** لوحة المفاتيح ترتفع بحركة والشاشة تنكمش معها: ننتظر حتى يثبت الزر نصف ثانية، وإلا وقعت الضغطة خارجه. */
    private fun settled(t: String) {
        var last = -1f; var same = 0
        val end = System.currentTimeMillis() + 10_000
        while (same < 5 && System.currentTimeMillis() < end) {
            val y = tag(t).fetchSemanticsNode().positionInWindow.y
            same = if (y == last) same + 1 else 0
            last = y; Thread.sleep(100)
        }
        assertTrue("الزر $t لم يثبت", same >= 5)
    }

    @Test fun feedbackIsSentFromInsideTheApp() {
        seedMine()
        val real = Feedback.send
        val got = java.util.concurrent.CopyOnWriteArrayList<Triple<String, String, String>>()
        var works = false
        Feedback.send = { t, x, v -> got += Triple(t, x, v); works } // لا يصل شيء إلى النموذج الحقيقي
        try {
            open()
            ui.onNodeWithTag("tab-settings").performClick()
            tag("feedback-send").assertIsNotEnabled()
            tag("feedback-type-اقتراح").performClick()
            tag("feedback-text").performTextInput("الخط صغير")
            settled("feedback-send")
            tag("feedback-send").performClick()
            waitTag("feedback-failed")
            tag("feedback-text").assertTextContains("الخط صغير")
            // النص يبقى بعد الانتقال إلى تبويب آخر
            ui.onNodeWithTag("tab-entry").performClick()
            ui.onNodeWithTag("tab-settings").performClick()
            waitTag("feedback-text")
            tag("feedback-text").assertTextContains("الخط صغير")
            works = true
            settled("feedback-send")
            tag("feedback-send").performClick()
            waitTag("feedback-sent")
            tag("feedback-send").assertIsNotEnabled()
            val version = TestFiles.app.packageManager.getPackageInfo(TestFiles.app.packageName, 0).versionName!!
            assertEquals(List(2) { Triple("اقتراح", "الخط صغير", version) }, got.toList())
            assertTrue("انفتح تطبيق آخر", Intents.getIntents().none { it.action == Intent.ACTION_VIEW })
        } finally {
            Feedback.send = real
        }
    }
}
