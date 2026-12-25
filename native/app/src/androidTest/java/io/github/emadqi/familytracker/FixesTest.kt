package io.github.emadqi.familytracker

import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** أخطاء 22 ديسمبر (مراجعة ما قبل تجربة عماد). */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class FixesTest {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val app get() = TestFiles.app

    @Before fun setUp() {
        TestFiles.wipe()
        runBlocking { TestFiles.reopen().addMember("ليان") }
    }
    @After fun tearDown() { scenario?.close(); TestFiles.wipe() }

    private fun open() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        ui.waitUntilAtLeastOneExists(hasTestTag("tab-entry"), 15_000)
    }
    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) { ui.waitForIdle(); if (ok()) return; Thread.sleep(200) }
        throw AssertionError(what)
    }

    /** اختصار الأيقونة والتطبيق مقفول: كان يفتح «اليوم» بدل المطلوب. */
    @Test fun shortcutOpensItsTabOnColdStart() {
        // startActivity مثل الجوال: ActivityScenario يتعرّف على الشاشة من نفس الطلب، والتطبيق يغيّره بعد ما يقراه
        val monitor = InstrumentationRegistry.getInstrumentation().addMonitor(MainActivity::class.java.name, null, false)
        app.startActivity(Intent(app, MainActivity::class.java).setAction(MainActivity.ACTION_SHARE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        val activity = InstrumentationRegistry.getInstrumentation().waitForMonitorWithTimeout(monitor, 15_000)
        try {
            ui.waitUntilAtLeastOneExists(hasTestTag("backup-status"), 15_000)
        } finally {
            activity?.let { a -> a.runOnUiThread { a.finish() } }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        }
    }

    /** كتب ملاحظة وانتقل لأمس على طول قبل ما تنحفظ: تنحفظ في اليوم اللي انكتبت فيه. */
    @Test fun textTypedJustBeforeChangingDayStaysInItsDay() {
        open()
        ui.waitUntilAtLeastOneExists(hasTestTag("field-eventNote-input"), 10_000)
        ui.onNodeWithTag("field-eventNote-input").performScrollTo().performTextInput("رحلة")
        ui.onNodeWithTag("day-prev").performScrollTo().performClick()
        until("الملاحظة ما انحفظت") { Family.store(app).readAll()!!.entries.isNotEmpty() }
        Thread.sleep(1500)
        assertEquals(listOf(LocalDate.now().toString()), Family.store(app).readAll()!!.entries.filter { it.itemId == "eventNote" }.map { it.date })
    }

    /** غيّر الاسم وانتقل لتبويب ثاني بدون «تم»: الاسم ينحفظ. */
    @Test fun renameIsKeptWhenLeavingSettings() {
        open()
        ui.onNodeWithTag("tab-settings").performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("member-name-0"), 10_000)
        ui.onNodeWithTag("member-name-0").performTextClearance()
        ui.onNodeWithTag("member-name-0").performTextInput("ليان الكبيرة")
        ui.onNodeWithTag("tab-entry").performClick()
        until("الاسم ما انحفظ") { Family.store(app).readAll()!!.members.single().name == "ليان الكبيرة" }
    }

    /** يومين ورا بعض بسرعة في التذكير: الاثنين ينحفظون. */
    @Test fun quickReminderDayTapsAreAllKept() {
        Reminders.update(app, true, listOf("21:00"), (0..6).toList(), emptyList())
        open()
        ui.onNodeWithTag("tab-settings").performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("reminder-day-5"), 10_000)
        ui.onNodeWithTag("reminder-day-5").performScrollTo().performClick()
        ui.onNodeWithTag("reminder-day-6").performClick()
        until("يوم من الاثنين ضاع") { Reminders.config(app).days == setOf(0, 1, 2, 3, 4) }
    }

    /** «ذكّرني بعد ساعة» ثم أوقف التذكير: ما ينبّه. */
    @Test fun snoozeIsSilentWhenReminderIsOff() {
        Reminders.update(app, false, listOf("21:00"), (0..6).toList(), emptyList())
        Reminders.snoozeFired(app)
        Thread.sleep(1500)
        assertTrue(app.getSystemService(android.app.NotificationManager::class.java).activeNotifications.isEmpty())
    }

    /** ساعة الجوال فوق كانت غامقة على ترويسة الرملي الغامقة. وحجم خط الجوال ما ينلغي، والنوافذ بالعربي. */
    @Test fun statusBarIsReadableAndSystemWindowsAreArabic() {
        open()
        fun lightBars(): Boolean {
            var r = false
            scenario!!.onActivity { r = WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars }
            return r
        }
        Family.setTheme(app, "light")
        Family.setLook(app, "grouped"); until("قوائم مجمّعة") { lightBars() }
        Family.setLook(app, "sand"); until("الرملي") { !lightBars() }
        scenario!!.onActivity {
            assertEquals("ar", it.resources.configuration.locales[0].language)
            assertEquals(app.resources.configuration.fontScale, it.resources.configuration.fontScale, 0.001f)
        }
    }
}
