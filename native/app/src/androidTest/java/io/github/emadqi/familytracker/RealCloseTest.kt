package io.github.emadqi.familytracker

import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * إغلاق الشاشة كما يحدث على الجوال: بمحرّك Compose الحقيقي، دون أداة اختبار الشاشات (createEmptyComposeRule)
 * التي تبدّل المحرّك والساعة. الخطوات نفسها في EntryScreenTest.closingAfterFirstMemberNeverCrashes.
 */
@RunWith(AndroidJUnit4::class)
class RealCloseTest {
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private var scenario: ActivityScenario<MainActivity>? = null

    @After fun tearDown() { scenario?.close(); TestFiles.wipe() }

    private fun find(n: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.text?.toString() == label || n.contentDescription?.toString() == label) return n
        for (i in 0 until n.childCount) find(n.getChild(i), label)?.let { return it }
        return null
    }
    private fun waitFor(label: String): AccessibilityNodeInfo {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) { find(automation.rootInActiveWindow, label)?.let { return it }; Thread.sleep(50) }
        throw AssertionError("لم يظهر: $label")
    }
    private fun click(label: String) {
        var n: AccessibilityNodeInfo? = waitFor(label)
        while (n != null && !n.isClickable) n = n.parent
        assertTrue("لا يُضغط: $label", n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    @Test fun closingNeverCrashesWithTheRealRecomposer() {
        repeat(120) { round ->
            TestFiles.wipe()
            scenario = ActivityScenario.launch(MainActivity::class.java)
            waitFor("ابدأ بإضافة نفسك")
            runBlocking { assertTrue(Family.store(TestFiles.app).addMember("ليان")) }
            click("اليوم السابق")
            waitFor("العودة لليوم")
            click("العودة لليوم")
            // إغلاق فوري مرة، وبعد هدوء الشاشة مرة
            if (round % 2 == 1) Thread.sleep(300)
            scenario?.close(); scenario = null
        }
    }
}
