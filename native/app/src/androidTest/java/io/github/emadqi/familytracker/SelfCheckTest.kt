package io.github.emadqi.familytracker

import android.graphics.Bitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.emadqi.familytracker.data.FAMILY
import io.github.emadqi.familytracker.data.FamilyData
import io.github.emadqi.familytracker.data.FamilyStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * الفحص الذاتي قبل إرسال أي نسخة (قائمة الفحص محفوظة خارج المستودع): نستخدم التطبيق كما يستخدمه الناس ونصوّر الشاشات.
 * emulator.sh يشغّله وحده ويسحب الصور إلى test-output/selfcheck. التفاصيل الدقيقة لكل ميزة في بقية الاختبارات.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SelfCheckTest {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val today = LocalDate.now().toString()

    @Before fun setUp() = TestFiles.wipe()
    @After fun tearDown() { scenario?.close(); TestFiles.wipe() }

    private fun open() { scenario = ActivityScenario.launch(MainActivity::class.java); ui.waitUntilAtLeastOneExists(hasText("سجل العائلة"), 30_000) }
    /** إغلاق التطبيق وفتحه من جديد: البيانات والإعدادات تُقرأ من التخزين. */
    private fun reopen() { scenario?.close(); Family.resetForTests(); open() }
    private fun waitTag(t: String) = ui.waitUntilAtLeastOneExists(hasTestTag(t), 30_000)
    private fun tag(t: String): SemanticsNodeInteraction { waitTag(t); return ui.onNodeWithTag(t).performScrollTo() }
    private fun tab(t: String) { ui.onNodeWithTag("tab-$t").performClick(); ui.waitForIdle() }

    private fun shot(name: String) {
        ui.waitForIdle()
        Thread.sleep(600)
        val dir = File(TestFiles.app.filesDir, "selfcheck").apply { mkdirs() }
        val image = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()) { "تعذّرت الصورة $name" }
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun disk(what: String, ok: (FamilyData) -> Boolean): FamilyData {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            ui.waitForIdle()
            Family.store(TestFiles.app).readAll()?.let { if (ok(it)) return it }
            Thread.sleep(200)
        }
        throw AssertionError(what)
    }
    private fun FamilyData.value(owner: String, item: String) = entries.firstOrNull { it.memberId == owner && it.date == today && it.itemId == item }?.value

    /** أول يوم لمستخدم جديد، ومعه المدخلات الخاطئة، ثم إغلاق وفتح. */
    @Test fun firstDayWithWrongInputs() {
        open()
        waitTag("first-name")
        shot("01-first-open")
        // اسم فارغ أو مسافات فقط: لا يُضاف
        ui.onNodeWithTag("first-add").assertIsNotEnabled()
        ui.onNodeWithTag("first-name").performTextInput("   ")
        ui.onNodeWithTag("first-add").assertIsNotEnabled()
        ui.onNodeWithTag("first-name").performTextClearance()
        // اسم طويل جدًا: يقف عند 60 حرفًا ولا يكسر الشاشة
        val long = "نورة ".repeat(40)
        ui.onNodeWithTag("first-name").performTextInput(long)
        ui.onNodeWithTag("first-add").performClick()
        val me = disk("الاسم الطويل لم يُحفظ") { it.members.size == 1 }.members.single()
        assertEquals(long.take(60).trim(), me.name)
        waitTag("section-health")
        shot("02-long-name")

        // حرارة الجو: كل رقم خارج الحدود يظهر له سطر أحمر ولا يُحفظ
        for (bad in listOf("999", "-50", "-")) {
            tag("field-airTemp-input").performTextClearance()
            tag("field-airTemp-input").performTextInput(bad)
            ui.waitUntilAtLeastOneExists(hasText("الرقم غير صحيح (من -10 إلى 55)"), 5_000) // السطر الأحمر مدموج داخل الحقل، فنبحث عن نصه
            Thread.sleep(1_200) // الحفظ التلقائي بعد 0.8 ثانية
            assertEquals("حُفظ رقم خاطئ: $bad", null, disk("") { true }.value(FAMILY, "airTemp"))
        }
        shot("03-wrong-number")
        // الأرقام العربية مقبولة
        tag("field-airTemp-input").performTextClearance()
        tag("field-airTemp-input").performTextInput("٣١")
        disk("الرقم العربي لم يُحفظ") { it.value(FAMILY, "airTemp")?.toString() == "31" }

        // ملاحظة فيها رموز وأسطر وعلامات اقتباس: تُحفظ كما هي
        val note = "سطر أول\n\"اقتباس\" & <وسم> ' % ؟"
        tag("field-eventNote-input").performTextInput(note)
        disk("الملاحظة تغيّرت") { it.value(FAMILY, "eventNote") == JsonPrimitive(note) }

        // الأفراد: اسم فارغ لا يُضاف
        tab("settings")
        tag("member-new").performTextInput("  ")
        tag("member-add").assertIsNotEnabled()
        tag("member-new").performTextClearance()
        tag("member-new").performTextInput("عمر")
        tag("member-add").performClick()
        val before = disk("الفرد الثاني لم يُحفظ") { it.members.size == 2 }
        shot("04-members")

        // إغلاق وفتح: كل شيء باقٍ في التخزين وعلى الشاشة
        reopen()
        assertEquals(TestFiles.canonical(before), TestFiles.canonical(disk("") { it.members.size == 2 }))
        tag("field-airTemp-input").assertTextContains("31")
        tag("field-eventNote-input").assertTextContains(note)
        shot("05-after-reopen")
    }

    /** الشاشات الرئيسية وهي ممتلئة: الشكلان، نهاري وليلي، ثم أكبر حجم خط. */
    @Test fun mainScreensWithData() {
        runBlocking { assertTrue(Family.loadDemo(TestFiles.app) is FamilyStore.Result.Ok) }
        Family.setSpace(TestFiles.app, Family.DEMO)
        for (look in listOf("grouped", "sand")) for (theme in listOf("light", "dark")) {
            Family.setLook(TestFiles.app, look)
            Family.setTheme(TestFiles.app, theme)
            reopen()
            screens("$look-$theme")
        }
        Family.setLook(TestFiles.app, "grouped")
        Family.setTheme(TestFiles.app, "light")
        Family.setFontScale(TestFiles.app, 130)
        reopen()
        screens("large-font")
    }

    private fun screens(name: String) {
        waitTag("demo-banner")
        waitTag("week-strip") // بعد انتهاء «جارٍ التحميل»
        shot("$name-1-today")
        tag("section-health")
        shot("$name-2-health")
        tab("summary")
        waitTag("sum-period")
        ui.waitUntilDoesNotExist(hasTestTag("sum-busy"), 30_000)
        tag("sum-mode-year").performClick()
        ui.waitUntilDoesNotExist(hasTestTag("sum-busy"), 30_000)
        shot("$name-3-illness")
        tag("sum-view-fun").performClick()
        waitTag("sum-fun-types")
        shot("$name-4-fun")
        tab("share")
        shot("$name-5-share")
        tab("settings")
        shot("$name-6-settings")
        tag("feedback-send")
        shot("$name-7-feedback")
    }
}
