package io.github.emadqi.familytracker

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.emadqi.familytracker.data.FAMILY
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

/** التذكير: التشغيل من الإعدادات، الأيام المعبّاة ما ينبّه فيها، والتنبيه يطلع بنصه العام. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ReminderTest {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val app get() = TestFiles.app
    private val today = LocalDate.now().toString()

    @Before fun setUp() {
        TestFiles.wipe()
        // نعطي إذن التنبيهات مسبقًا (نافذة النظام ما نقدر نضغطها من اختبار Compose)
        if (Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(app.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
    }
    @After fun tearDown() { scenario?.close(); TestFiles.wipe() }

    private fun until(ms: Long = 10_000, what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { ui.waitForIdle(); if (ok()) return; Thread.sleep(200) }
        throw AssertionError(what)
    }

    private fun notifications() = app.getSystemService(NotificationManager::class.java).activeNotifications.filter { it.packageName == app.packageName }

    @Test fun turnOnFromSettingsAndPickDays() {
        runBlocking { Family.store(app).also { it.load(); it.addMember("عماد") } }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        ui.waitUntilAtLeastOneExists(hasText("يوم العائلة"), 15_000)
        ui.onNodeWithTag("tab-settings").performClick()
        ui.onNodeWithTag("reminder-on").performScrollTo().performClick()
        until(what = "التذكير ما اشتغل") { Reminders.config(app).on }
        val cfg = Reminders.config(app)
        assertEquals(listOf("21:00"), cfg.times)
        assertEquals((0..6).toSet(), cfg.days)
        assertNotNull("ما انحط منبّه للتذكير الجاي", Reminders.nextAt(app))
        ui.waitUntilAtLeastOneExists(hasText("التذكير القادم", substring = true), 5_000)

        // نشيل الجمعة (5)
        ui.onNodeWithTag("reminder-day-5").performScrollTo().performClick()
        until(what = "اليوم ما انشال") { 5 !in Reminders.config(app).days }

        // نقفل التطبيق ونفتحه: الإعداد باقي
        scenario!!.close(); Family.resetForTests()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        ui.waitUntilAtLeastOneExists(hasText("يوم العائلة"), 15_000)
        assertTrue(Reminders.config(app).on)
        assertFalse(5 in Reminders.config(app).days)

        ui.onNodeWithTag("tab-settings").performClick()
        ui.onNodeWithTag("reminder-on").performScrollTo().performClick()
        until(what = "التذكير ما وقف") { !Reminders.config(app).on }
        assertEquals(null, Reminders.nextAt(app))
    }

    /** وقت قبل دقيقتين: run() يشوف إنه استحق من آخر مرة وينبّه. */
    private fun dueNow() {
        val t = LocalTime.now().minusMinutes(2)
        // قريب من منتصف الليل: نتجاهل (اليوم يتغيّر)
        org.junit.Assume.assumeTrue(t.isBefore(LocalTime.now()))
        Reminders.update(app, true, listOf("%02d:%02d".format(t.hour, t.minute)), (0..6).toList(), emptyList())
        app.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit()
            .putLong("last", System.currentTimeMillis() - 5 * 60_000).commit()
    }

    @Test fun dueReminderShowsGenericNotification() {
        dueNow()
        Reminders.run(app)
        until(what = "التنبيه ما طلع") { notifications().isNotEmpty() }
        val n = notifications().first().notification
        assertEquals("حان وقت تسجيل يوم العائلة", n.extras.getCharSequence("android.text").toString())
        assertEquals(android.app.Notification.VISIBILITY_PUBLIC, n.visibility)
    }

    @Test fun filledDayGetsNoReminder() {
        runBlocking {
            val s = Family.store(app); s.load()
            assertTrue(s.setEntry(FAMILY, today, "eventNote", JsonPrimitive("سجّلنا اليوم")))
        }
        until(what = "الأيام المعبّاة ما وصلت للتذكير") { today in Reminders.config(app).filled }
        dueNow()
        // dueNow يرسل filled فاضي: نرجّع اليوم المعبّى مثل ما يسوي التطبيق بعد الحفظ
        Reminders.update(app, null, null, null, Family.filledDays(Family.store(app).state.value.data))
        app.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit().putLong("last", System.currentTimeMillis() - 5 * 60_000).commit()
        Reminders.run(app)
        Thread.sleep(1500)
        assertTrue("نبّه في يوم معبّى", notifications().isEmpty())
        assertEquals(listOf(today), Family.filledDays(Family.store(app).state.value.data))
    }

    /** «جرّب التنبيه الآن» يطلّع التنبيه على طول، و«سجّلت يوم اليوم» يطلع لو اليوم معبّى. */
    @Test fun testButtonShowsNotificationNow() {
        runBlocking { Family.store(app).also { it.load(); it.addMember("عماد") } }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        ui.waitUntilAtLeastOneExists(hasText("يوم العائلة"), 15_000)
        ui.onNodeWithTag("tab-settings").performClick()
        ui.onNodeWithTag("reminder-on").performScrollTo().performClick()
        until(what = "التذكير ما اشتغل") { Reminders.config(app).on }
        // الإعداد ينحفظ قبل ما ترسم الشاشة باقي البطاقة: ننتظر الزر نفسه
        ui.waitUntilAtLeastOneExists(hasTestTag("reminder-test"), 10_000)
        ui.onNodeWithTag("reminder-test").performScrollTo().performClick()
        until(what = "التنبيه التجريبي ما طلع") { notifications().isNotEmpty() }
        assertEquals("حان وقت تسجيل يوم العائلة", notifications().first().notification.extras.getCharSequence("android.text").toString())
        ui.onNodeWithTag("reminder-today-filled").assertDoesNotExist()

        // نسجّل اليوم: يطلع «سجّلت يوم اليوم…» لما نرجع للإعدادات
        runBlocking { assertTrue(Family.store(app).setEntry(FAMILY, today, "eventNote", JsonPrimitive("سجّلنا"))) }
        until(what = "الأيام المعبّاة ما وصلت للتذكير") { today in Reminders.config(app).filled }
        ui.onNodeWithTag("tab-entry").performClick()
        ui.onNodeWithTag("tab-settings").performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("reminder-today-filled"), 10_000)
    }

    @Test fun tappingNotificationOpensToday() {
        runBlocking { Family.store(app).also { it.load(); it.addMember("عماد") } }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        ui.waitUntilAtLeastOneExists(hasText("يوم العائلة"), 15_000)
        ui.onNodeWithTag("day-prev").performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("day-today"), 5_000)
        ui.onNodeWithTag("tab-settings").performClick()
        val before = Family.openToday.value
        scenario!!.onActivity {
            it.startActivity(android.content.Intent(it, MainActivity::class.java).setAction(Reminders.ACTION_OPEN)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        until(what = "التنبيه ما فتح اليوم") { Family.openToday.value > before }
        ui.waitUntilAtLeastOneExists(hasText("يوم العائلة"), 10_000)
        until(what = "ما رجع لليوم") { ui.onAllNodes(hasTestTag("day-today")).fetchSemanticsNodes().isEmpty() }
    }
}
