package io.github.emadqi.familytracker

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** تحسينات 19 ديسمبر: تذكير النسخة الاحتياطية، شريط الأسبوع والتقدّم والنسخ من أمس، وحجم الخط. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ImprovementsTest {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val prefs get() = TestFiles.app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    @Before fun setUp() { TestFiles.wipe() }
    @After fun tearDown() { scenario?.close() }

    private fun open() { scenario = ActivityScenario.launch(MainActivity::class.java); ui.waitUntilAtLeastOneExists(hasText("سجل العائلة"), 15_000) }

    private fun seed(): String {
        val store = TestFiles.reopen()
        runBlocking { store.addMember("ليان") }
        return store.readAll()!!.members.single().id
    }

    @Test fun backupBannerShowsLaterHidesAndStatusToggles() {
        prefs.edit().putLong("backup_first", System.currentTimeMillis() - 20 * 86_400_000L).commit()
        seed()
        open()
        ui.waitUntilAtLeastOneExists(hasTestTag("backup-banner"), 10_000)
        ui.onNodeWithTag("backup-later").performClick()
        ui.waitUntilDoesNotExist(hasTestTag("backup-banner"), 5_000)
        assertTrue(prefs.getLong("backup_snooze", 0L) > System.currentTimeMillis())
        // المشاركة: الحالة، وإيقاف التذكير
        ui.onNodeWithTag("tab-share").performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("backup-status"), 5_000)
        ui.onNodeWithTag("backup-remind").performClick()
        ui.waitUntil(5_000) { !prefs.getBoolean("backup_remind", true) }
        // ما فيه بطاقة وهو مقفول حتى لو انتهى التأجيل
        prefs.edit().putLong("backup_snooze", 0L).commit()
        scenario?.close(); Family.resetForTests(); open() // يقرأ الإعدادات من جديد
        ui.waitForIdle()
        assertTrue(ui.onAllNodes(hasTestTag("backup-banner")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun noBannerForNewInstall() {
        seed(); open()
        ui.waitUntilAtLeastOneExists(hasTestTag("week-strip"), 10_000)
        assertTrue(ui.onAllNodes(hasTestTag("backup-banner")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun weekStripProgressAndCopyYesterday() {
        val me = seed()
        val yesterday = LocalDate.now().minusDays(1).toString()
        val today = LocalDate.now().toString()
        val sleep = buildJsonObject { put("from", "23:00"); put("to", "07:00") }
        val store = Family.store(TestFiles.app)
        runBlocking { assertTrue(store.setEntry(me, yesterday, "sleep", sleep)) }
        open()
        ui.waitUntilAtLeastOneExists(hasTestTag("week-strip"), 10_000)
        ui.onNodeWithTag("week-$today").assertExists()
        ui.onNodeWithTag("day-progress").assertExists()
        ui.waitUntilAtLeastOneExists(hasText("0 من 6 أقسام مسجّلة"), 5_000)
        // نسخ من أمس
        ui.onNodeWithTag("copy-yesterday-sleep").performScrollTo().performClick()
        val until = System.currentTimeMillis() + 10_000
        var ok = false
        while (System.currentTimeMillis() < until && !ok) {
            ui.waitForIdle()
            val d = store.readAll()
            ok = d?.entries?.any { it.memberId == me && it.date == today && it.itemId == "sleep" && it.value == sleep } == true
            if (!ok) Thread.sleep(200)
        }
        assertTrue("القيمة ما انتسخت", ok)
        ui.waitUntilAtLeastOneExists(hasText("1 من 6 أقسام مسجّلة"), 5_000)
        ui.waitUntilDoesNotExist(hasTestTag("copy-yesterday-sleep"), 5_000)
        // طي قسم يبيّن قيمته أو «لم تُسجَّل»
        ui.onNodeWithTag("fold-hobbies").performScrollTo().performClick()
        ui.waitUntilAtLeastOneExists(hasText("لم تُسجَّل"), 5_000)
    }

    @Test fun fontScaleIsSaved() {
        seed(); open()
        ui.onNodeWithTag("tab-settings").performClick()
        ui.onNodeWithTag("font-130").performScrollTo().performClick()
        ui.waitUntil(5_000) { prefs.getInt("font_scale", 100) == 130 }
        assertEquals(130, Family.fontScale.value)
        ui.onNodeWithTag("font-100").performScrollTo().performClick()
        ui.waitUntil(5_000) { prefs.getInt("font_scale", 0) == 100 }
        assertFalse(prefs.getInt("font_scale", 0) == 130)
    }

    /** الإخفاء مقفول افتراضيًا، والزر يحفظه، ويبقى بعد إعادة الفتح. مشغّل = الإخفاء ومنع التصوير معًا على كل النسخ. */
    @Test fun hideInRecentsIsOptionalAndSaved() {
        fun secure(): Boolean {
            var on = false
            scenario!!.onActivity { on = it.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0 }
            return on
        }
        seed(); open()
        assertFalse(Family.hideRecents.value)
        assertFalse(secure())
        ui.onNodeWithTag("tab-settings").performClick()
        ui.onNodeWithTag("hide-recents").performScrollTo().performClick()
        ui.waitUntil(5_000) { prefs.getBoolean("hide_recents", false) }
        ui.waitUntil(5_000) { secure() }
        scenario?.close(); Family.resetForTests(); open()
        assertTrue(Family.hideRecents.value)
        assertTrue(secure())
        ui.onNodeWithTag("tab-settings").performClick()
        ui.onNodeWithTag("hide-recents").performScrollTo().performClick()
        ui.waitUntil(5_000) { !prefs.getBoolean("hide_recents", true) }
        ui.waitUntil(5_000) { !secure() }
    }

    @Test fun settingsGroupTitlesAndSleepPreset() {
        val me = seed(); open()
        ui.onNodeWithTag("tab-settings").performClick()
        listOf("العائلة", "التذكير", "المظهر").forEach { ui.onNodeWithTag("group-$it").performScrollTo().assertExists() }
        ui.onNodeWithTag("tab-entry").performClick()
        ui.onNodeWithTag("field-sleep-preset-23").performScrollTo().performClick()
        val store = Family.store(TestFiles.app)
        ui.waitUntil(10_000) {
            store.state.value.data?.entries?.any { it.memberId == me && it.itemId == "sleep" && it.value.toString() == """{"from":"23:00","to":"07:00"}""" } == true
        }
    }
}
