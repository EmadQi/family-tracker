package io.github.emadqi.familytracker

import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.emadqi.familytracker.data.Summaries
import io.github.emadqi.familytracker.ui.daysWord
import io.github.emadqi.familytracker.ui.showLong
import io.github.emadqi.familytracker.ui.showMonth
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** المرحلة 3: تبويب «الملخص» يعرض أرقام Summaries (المقارَنة بالنسخة القديمة في SummariesTest)، والتنقل فيه يشتغل. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SummaryScreenTest {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun setUp() = TestFiles.wipe()
    @After fun tearDown() { scenario?.close() }

    private fun open() { scenario = ActivityScenario.launch(MainActivity::class.java); ui.waitUntilAtLeastOneExists(hasText("سجل العائلة"), 15_000) }
    /** ينتظر لين يخلص الحساب (ما فيه «جارٍ الحساب…») ويلقى العنصر، ثم ينزل له. */
    private fun tag(t: String): SemanticsNodeInteraction {
        settle()
        ui.waitUntilAtLeastOneExists(hasTestTag(t), 20_000)
        return ui.onNodeWithTag(t, useUnmergedTree = true).performScrollTo()
    }
    private fun settle() = ui.waitUntilDoesNotExist(hasTestTag("sum-busy"), 30_000)
    private fun waitText(t: String, ms: Long = 20_000) { settle(); ui.waitUntilAtLeastOneExists(hasText(t, substring = true), ms) }
    private fun waitTag(t: String, ms: Long = 20_000) = ui.waitUntilAtLeastOneExists(hasTestTag(t), ms)

    // الشهر الماضي (أيامه كلها فاتت) والشهر اللي قبله
    private val month = LocalDate.now().minusMonths(1).toString().take(7)
    private val before = LocalDate.now().minusMonths(2).toString().take(7)
    private fun cough() = JsonArray(listOf(JsonPrimitive("😷 كحة")))

    /** فردين: الأول مريض يوم 1 و 2، والثاني يوم 2، والأول مريض يوم 10 من الشهر اللي قبله. */
    private fun seed(): Pair<String, String> = runBlocking {
        val s = Family.store(TestFiles.app)
        s.load()
        assertTrue(s.addMember("أحمد")); assertTrue(s.addMember("هند"))
        val (a, b) = s.readAll()!!.members.map { it.id }
        assertTrue(s.setEntry(a, "$month-01", "symptoms", cough()))
        assertTrue(s.setEntry(a, "$month-02", "symptoms", cough()))
        assertTrue(s.setEntry(b, "$month-02", "illnessType", JsonPrimitive("زكام")))
        assertTrue(s.setEntry(a, "$before-10", "clinicVisit", JsonPrimitive(true)))
        a to b
    }

    @Test fun illnessNumbersAndNavigation() {
        val (a, _) = seed()
        open()
        ui.onNodeWithTag("tab-summary").performClick()
        waitTag("sum-period")
        tag("sum-prev").performClick()
        waitText(showMonth(month))
        // كل الأفراد: يومين فيهم مرض، ومجموعها 3 أيام، وفردين، وحالتين، والشهر اللي قبله يوم واحد
        waitText("مجموع ${daysWord(3)} لكل الأفراد")
        ui.onNodeWithText("أفراد مرضوا").assertExists()
        ui.onNodeWithText("أحمد، هند").assertExists()
        ui.onNodeWithText("1 أكثر").assertExists()
        ui.onNodeWithText("مقارنة بالشهر السابق (يوم)").assertExists()
        // سبب المرض في قائمة الحالات: «زكام» (قيمة الاختيار) و«😷 كحة»
        tag("sum-ill-periods")
        waitText("زكام")

        // فرد واحد
        tag("sum-member-$a").performClick()
        waitText("يوم مرض")
        ui.onNodeWithText("حالة مرض").assertExists()
        ui.onNodeWithText("أطول حالة (يوم)").assertExists()

        // التقويم انشال (طلب عماد 19 ديسمبر): ما فيه تحديد للأيام في الملخص
        ui.onNodeWithTag("sum-ill-calendar").assertDoesNotExist()

        // الضغط على حالة مرض يفتح أول يوم فيها في «اليوم» مع الفرد
        tag("sum-period-row").performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithTag("day-title", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(showLong("$month-01")).assertExists()
        val end = System.currentTimeMillis() + 10_000
        while (Family.store(TestFiles.app).state.value.data.currentMemberId != a && System.currentTimeMillis() < end) { ui.waitForIdle(); Thread.sleep(200) }
        assertEquals(a, Family.store(TestFiles.app).readAll()!!.currentMemberId)
    }

    @Test fun demoFamilyAllViews() {
        runBlocking { assertTrue(Family.loadDemo(TestFiles.app) is io.github.emadqi.familytracker.data.FamilyStore.Result.Ok) }
        Family.setSpace(TestFiles.app, Family.DEMO)
        val d = Family.store(TestFiles.app, Family.DEMO).readAll()!!
        open()
        waitTag("demo-banner", 30_000)
        ui.onNodeWithTag("tab-summary").performClick()
        waitTag("sum-period")

        // سنوي: الأرقام نفسها اللي يحسبها Summaries
        tag("sum-mode-year").performClick()
        waitText("سنة ${LocalDate.now().year}")
        val ill = Summaries.illness(d, d.members, Summaries.Pick(Summaries.Mode.YEAR, month, LocalDate.now().year), 1, LocalDate.now())
        assertTrue(ill.calDays > 0)
        ui.waitUntilAtLeastOneExists(hasText("${ill.periods.size}"), 20_000)
        ui.waitUntilAtLeastOneExists(hasText("${ill.calDays}"), 20_000)
        ill.topMonths.firstOrNull()?.let { waitText(showMonth(it.month)) }
        tag("sum-ill-compare")
        tag("sum-ill-periods")

        // الفعاليات والهوايات
        tag("sum-view-fun").performClick()
        waitTag("sum-fun-types")
        val f = Summaries.fun_(d, d.members, Summaries.Pick(Summaries.Mode.YEAR, month, LocalDate.now().year), LocalDate.now())
        ui.waitUntilAtLeastOneExists(hasText("${f.totalEvents}"), 20_000)
        ui.waitUntilAtLeastOneExists(hasText("${f.events.size}"), 20_000)
        tag("sum-fun-attendance"); tag("sum-fun-events"); tag("sum-fun-hobbies")

        // ملخص «النوم واليوميات» انشال (طلب عماد 18 ديسمبر): ملخصين بس
        ui.onNodeWithTag("sum-view-general").assertDoesNotExist()
        ui.onNodeWithText("📋 النوم واليوميات").assertDoesNotExist()

        // كل الفترة ثم الضغط على شهر في الرسم يفتح الشهر
        tag("sum-view-illness").performClick()
        tag("sum-mode-all").performClick()
        waitText("كل الفترة")
        tag("ill-trend-$month").performClick()
        waitText(showMonth(month))
    }
}
