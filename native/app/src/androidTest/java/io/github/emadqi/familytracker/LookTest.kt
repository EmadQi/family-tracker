package io.github.emadqi.familytracker

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.ui.test.assertIsSelected
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** الشكلان (كحلي ورملي): الاختيار من الإعدادات ينحفظ ويبقى بعد إعادة التشغيل، وكل التبويبات تفتح بكل شكل. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class LookTest {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun setUp() { TestFiles.wipe() }
    @After fun tearDown() { scenario?.close() }

    private fun open() { scenario = ActivityScenario.launch(MainActivity::class.java); ui.waitUntilAtLeastOneExists(hasText("سجل العائلة"), 15_000) }
    private fun tabs() {
        for (t in listOf("summary", "share", "entry", "settings")) {
            ui.onNodeWithTag("tab-$t").performClick()
            ui.waitForIdle()
        }
    }

    @Test fun lookIsSavedAndEveryTabOpens() {
        open()
        tabs() // قوائم مجمّعة هو الافتراضي
        ui.onNodeWithTag("look-grouped").performScrollTo().assertIsSelected()
        ui.onNodeWithTag("look-sand").performScrollTo().performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("look-sand"), 5_000)
        ui.onNodeWithTag("look-sand").assertIsSelected()
        assertEquals("sand", TestFiles.app.getSharedPreferences("settings", 0).getString("look", null))
        tabs() // الرملي: كل التبويبات تفتح بدون ما يطيح
        // إعادة التشغيل: الشكل باقي
        scenario?.close(); Family.resetForTests(); open()
        ui.onNodeWithTag("tab-settings").performClick()
        ui.onNodeWithTag("look-sand").performScrollTo().assertIsSelected()
        ui.onNodeWithTag("look-grouped").performScrollTo().performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("look-grouped"), 5_000)
        ui.onNodeWithTag("look-grouped").assertIsSelected()
        assertEquals("grouped", TestFiles.app.getSharedPreferences("settings", 0).getString("look", null))
        tabs()
    }
}
