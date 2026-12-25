package io.github.emadqi.familytracker

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import io.github.emadqi.familytracker.ui.AppHeader
import io.github.emadqi.familytracker.ui.FamilyTheme
import io.github.emadqi.familytracker.ui.Look
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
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

    /** نقش ترويسة الرملي يبقى داخلها: ما تحتها يبقى بلون المحتوى تمامًا (كان ينزل فوق الشاشة عند التمرير). */
    @Test fun sandHeaderPatternStaysInsideHeader() {
        open()
        scenario!!.onActivity { a ->
            a.setContent {
                FamilyTheme(dark = false, look = Look.Sand) {
                    Box(Modifier.fillMaxSize().background(Color.White).testTag("header-page")) {
                        Box(Modifier.testTag("header-box")) { AppHeader() }
                    }
                }
            }
        }
        ui.waitUntilAtLeastOneExists(hasTestTag("header-box"), 10_000)
        val bottom = ui.onNodeWithTag("header-box").fetchSemanticsNode().size.height
        val px = ui.onNodeWithTag("header-page").captureToImage().toPixelMap()
        assertTrue("الترويسة ظاهرة", px[2, bottom / 2] != Color.White)
        for (y in bottom + 1 until minOf(px.height, bottom + 150)) for (x in 0 until px.width)
            assertEquals("نقش تحت الترويسة عند $x,$y", Color.White, px[x, y])
    }
}
