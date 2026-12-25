package io.github.emadqi.familytracker

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** شاشة الاستيراد كاملة من الواجهة: اختيار ملف، المعاينة، كلمة السر، والحفظ. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ImportScreenTest {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun setUp() { TestFiles.wipe(); Intents.init() }
    @After fun tearDown() { scenario?.close(); Intents.release() }

    /** بدل نافذة اختيار الملف في أندرويد: نرجّع ملف الاختبار مباشرة. */
    private fun pick(name: String) {
        val f = TestFiles.copyToCache(name)
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(f))))
    }

    private fun open() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        ui.waitUntilAtLeastOneExists(hasTestTag("tab-share"), 15_000)
        ui.onNodeWithTag("tab-share").performClick()
        ui.waitUntilAtLeastOneExists(hasText("الأفراد: 0"), 15_000)
    }

    @Test fun importDemoFamilyReplace() {
        open()
        pick("demo.json.gz")
        ui.onNodeWithTag("import").performClick()
        ui.waitUntilAtLeastOneExists(hasText("ما في الملف"), 15_000)
        ui.onNodeWithText("الأفراد: 5").assertExists()
        ui.onNodeWithText("السجلات: 18783").assertExists()
        ui.onNodeWithText("من 19 ديسمبر 2023 إلى 17 ديسمبر 2026").assertExists()
        ui.onNodeWithTag("replace").performClick()
        ui.onNodeWithTag("import-ok").performClick()
        ui.waitUntilAtLeastOneExists(hasText("تم استيراد 5 فرد و18783 سجل ✓"), 30_000)
        ui.onNodeWithText("السجلات: 18783").assertExists()
        // وصل للقاعدة فعلًا
        assertEquals(18783, TestFiles.reopen().readAll()!!.entries.size)
    }

    @Test fun lockedFileAsksForPassword() {
        open()
        pick("locked.json")
        ui.onNodeWithTag("import").performClick()
        ui.waitUntilAtLeastOneExists(hasText("الملف مقفول بكلمة سر"), 15_000)
        ui.onNodeWithTag("password").performTextInput("غلط")
        ui.onNodeWithTag("password-ok").performClick()
        ui.waitUntilAtLeastOneExists(hasText("كلمة السر غير صحيحة، حاول مرة أخرى."), 30_000)
        // الحقل فيه «غلط» من قبل: نكتب من جديد
        ui.onNodeWithTag("password").performTextClearance()
        ui.onNodeWithTag("password").performTextInput("كلمة-سر 123")
        ui.onNodeWithTag("password-ok").performClick()
        ui.waitUntilAtLeastOneExists(hasText("ما في الملف"), 30_000)
        ui.onNodeWithText("الأفراد: 2").assertExists()
        ui.onNodeWithTag("import-ok").performClick()
        ui.waitUntilAtLeastOneExists(hasText("تم استيراد 2 فرد و7 سجل ✓"), 30_000)
        assertEquals(listOf("أبو يوسف", "ليان"), TestFiles.reopen().readAll()!!.members.map { it.name })
    }

    @Test fun notOurFileChangesNothing() {
        open()
        val f = java.io.File(TestFiles.app.cacheDir, "other.json").apply { writeText("""{"app":"jadwali"}""") }
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(f))))
        ui.onNodeWithTag("import").performClick()
        ui.waitUntilAtLeastOneExists(hasText("هذا ليس ملف بيانات من سجل العائلة"), 15_000)
        ui.onNodeWithText("الأفراد: 0").assertExists()
    }

    @Test fun redBarStaysUntilRetry() {
        open()
        val store = Family.store(TestFiles.app)
        store.failWritesForTests = true
        pick("small.json")
        ui.onNodeWithTag("import").performClick()
        ui.waitUntilAtLeastOneExists(hasText("ما في الملف"), 15_000)
        ui.onNodeWithTag("import-ok").performClick()
        ui.waitUntilAtLeastOneExists(hasText("تعذّر حفظ آخر تعديل. بياناتك السابقة سليمة."), 15_000)
        Thread.sleep(4000)
        ui.onNodeWithTag("savebar").assertExists()
        store.failWritesForTests = false
        ui.onNodeWithText("إعادة المحاولة").performClick()
        ui.waitUntilDoesNotExist(androidx.compose.ui.test.hasTestTag("savebar"), 15_000)
        ui.onNodeWithText("الأفراد: 2").assertExists()
    }
}
