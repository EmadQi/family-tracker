package io.github.emadqi.familytracker

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.provider.MediaStore
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.FAMILY
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * الاستخدام اليومي من الواجهة: أول فرد، تسجيل اليوم بكل أنواع الحقول، التنقل بين الأيام، الأفراد، والتصدير.
 * بعد كل خطوة نفتح القاعدة من جديد ونتأكد إن التعديل وصل فعلًا.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class EntryScreenTest {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val today = LocalDate.now().toString()

    @Before fun setUp() { TestFiles.wipe(); Intents.init() }
    @After fun tearDown() { scenario?.close(); Intents.release() }

    private fun open() { scenario = ActivityScenario.launch(MainActivity::class.java); ui.waitUntilAtLeastOneExists(hasText("سجل العائلة"), 15_000) }
    private fun tag(t: String): SemanticsNodeInteraction = ui.onNodeWithTag(t, useUnmergedTree = false).performScrollTo()
    private fun text(t: String): SemanticsNodeInteraction = ui.onNodeWithText(t).performScrollTo()
    /** القائمة اللي تطلع من تحت: نفتحها من صف الحقل، ونختار الأزرار، وبعدها «تم». */
    private fun openSheet(id: String) { tag("field-$id-row").performClick(); ui.waitUntilAtLeastOneExists(hasTestTag("field-$id-done"), 5_000); ui.waitForIdle(); Thread.sleep(400) }
    private fun opt(id: String, o: String): SemanticsNodeInteraction { ui.waitUntilAtLeastOneExists(hasTestTag("field-$id-opt-$o"), 5_000); ui.waitForIdle(); return ui.onNodeWithTag("field-$id-opt-$o") }
    private fun closeSheet(id: String) { ui.onNodeWithTag("field-$id-done").performClick(); ui.waitUntilDoesNotExist(hasTestTag("field-$id-done"), 5_000) }
    private fun choose(id: String, o: String) { openSheet(id); opt(id, o).performClick(); closeSheet(id) }

    /** نقرأ القاعدة من القرص بعد ما يخلص الحفظ (الحفظ يمشي في الخلفية). */
    private fun disk(check: (io.github.emadqi.familytracker.data.FamilyData) -> Boolean): io.github.emadqi.familytracker.data.FamilyData {
        var last: io.github.emadqi.familytracker.data.FamilyData? = null
        val until = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < until) {
            ui.waitForIdle()
            // readAll يقرأ من القاعدة نفسها، و state هو اللي في الشاشة: ننتظر الاثنين
            val store = Family.store(TestFiles.app)
            last = store.readAll()
            if (last != null && check(last) && check(store.state.value.data)) { ui.waitForIdle(); return last }
            Thread.sleep(200)
        }
        throw AssertionError("ما وصل للقاعدة: $last")
    }
    private fun value(d: io.github.emadqi.familytracker.data.FamilyData, owner: String, item: String, date: String = today) =
        d.entries.firstOrNull { it.memberId == owner && it.date == date && it.itemId == item }?.value

    private fun addFirst(name: String) {
        ui.waitUntilAtLeastOneExists(hasText("ابدأ بإضافة نفسك"), 15_000)
        ui.onNodeWithTag("first-name").performTextInput(name)
        ui.onNodeWithTag("first-add").performClick()
        ui.waitUntilAtLeastOneExists(hasText("يوم العائلة"), 15_000)
    }

    @Test fun dailyEntryEveryFieldType() {
        open()
        addFirst("ليان")
        val me = disk { it.members.size == 1 }.members.single().id

        // اختيار متعدد، والضغطة الثانية تلغي
        openSheet("hobbies")
        opt("hobbies", "📚 قراءة").performClick(); opt("hobbies", "🎨 رسم").performClick()
        disk { value(it, me, "hobbies").toString() == """["📚 قراءة","🎨 رسم"]""" }
        opt("hobbies", "🎨 رسم").performClick()
        disk { value(it, me, "hobbies").toString() == """["📚 قراءة"]""" }
        closeSheet("hobbies")
        // الصف يبيّن اللي انختار بدون ما تنفتح القائمة
        assertTrue(ui.onAllNodes(hasTestTag("field-hobbies-chosen"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())

        // اختيار واحد، والضغطة الثانية تمسح
        choose("dayType", "🎒 دراسة")
        disk { value(it, me, "dayType").toString() == "\"🎒 دراسة\"" }
        choose("dayType", "🏖️ إجازة")
        disk { value(it, me, "dayType").toString() == "\"🏖️ إجازة\"" }
        openSheet("dayType")
        opt("dayType", "🏖️ إجازة").assertIsSelected().performClick()
        disk { value(it, me, "dayType") == null }
        closeSheet("dayType")

        // نعم / لا
        tag("field-absent-switch").assertIsOff().performClick()
        disk { value(it, me, "absent").toString() == "true" }
        tag("field-absent-switch").assertIsOn()

        // رقم: ينحفظ بعد الكتابة بدون زر
        tag("field-bodyTemp-input").performTextInput("38.5")
        disk { value(it, me, "bodyTemp").toString() == "38.5" }
        // رقم برّا الحدود (34 إلى 43): سطر أحمر وما ينحفظ، والمحفوظ يبقى 38.5
        tag("field-bodyTemp-input").performTextClearance()
        tag("field-bodyTemp-input").performTextInput("999")
        ui.waitUntilAtLeastOneExists(hasText("الرقم غير صحيح (من 34 إلى 43)"), 5_000)
        Thread.sleep(1500)
        disk { value(it, me, "bodyTemp").toString() == "38.5" }
        tag("field-bodyTemp-input").performTextClearance()
        tag("field-bodyTemp-input").performTextInput("39.2")
        disk { value(it, me, "bodyTemp").toString() == "39.2" }
        ui.onNodeWithTag("number-error", useUnmergedTree = true).assertDoesNotExist()

        // النوم: يبدأ 10 م إلى 6 ص
        tag("field-sleep-start").performClick()
        disk { value(it, me, "sleep").toString() == """{"from":"22:00","to":"06:00"}""" }
        tag("field-sleep-total").assertExists()
        ui.onNodeWithText("مدة النوم: 8 ساعات").assertExists()

        // يوم مرض: الأعراض علامة مرض
        choose("symptoms", "🤧 رشح")
        ui.waitUntilAtLeastOneExists(hasTestTag("sick-note"), 10_000)

        // يوم العائلة: فعالية، غياب، ملاحظة، حرارة الجو
        choose("familyEvent", "🍽️ مطعم")
        disk { value(it, FAMILY, "familyEvent").toString() == """["🍽️ مطعم"]""" }
        tag("field-eventNote-input").performTextInput("عشاء عند الجدة")
        tag("field-airTemp-input").performClick() // الطلعة من حقل الملاحظة تحفظه
        disk { value(it, FAMILY, "eventNote").toString() == "\"عشاء عند الجدة\"" }
        tag("field-airTemp-input").performTextInput("41")
        disk { value(it, FAMILY, "airTemp").toString() == "41" }
        tag("field-airTemp-input").performTextClearance()
        tag("field-airTemp-input").performTextInput("70")
        ui.waitUntilAtLeastOneExists(hasText("الرقم غير صحيح (من -10 إلى 55)"), 5_000)
        Thread.sleep(1500)
        disk { value(it, FAMILY, "airTemp").toString() == "41" }
        tag("field-airTemp-input").performTextClearance()
        tag("field-airTemp-input").performTextInput("42")
        disk { value(it, FAMILY, "airTemp").toString() == "42" }

        // خيار جديد: ينضاف للقائمة ويتحدد
        openSheet("hobbies")
        ui.onNodeWithTag("field-hobbies-add").performClick()
        ui.onNodeWithTag("name-input").performTextInput("🧗 تسلق")
        ui.onNodeWithTag("name-ok").performClick()
        val d = disk { value(it, me, "hobbies").toString() == """["📚 قراءة","🧗 تسلق"]""" }
        assertTrue(d.items.first { it.id == "hobbies" }.options.contains("🧗 تسلق"))
        opt("hobbies", "🧗 تسلق").assertIsSelected()
        closeSheet("hobbies")

        // آخر السجلات فيها اليوم
        ui.onNodeWithTag("recent").performScrollTo()
        ui.onNodeWithText("• هوايات اليوم: 📚 قراءة، 🧗 تسلق").assertExists()
    }

    @Test fun dayNavigationKeepsEachDay() {
        open()
        addFirst("ليان")
        val me = disk { it.members.size == 1 }.members.single().id
        val yesterday = LocalDate.now().minusDays(1).toString()
        tag("day-next").assertIsNotEnabled()
        tag("day-prev").performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("day-today"), 5_000)
        tag("day-next").assertIsEnabled()
        choose("hobbies", "⚽ كرة قدم")
        disk { value(it, me, "hobbies", yesterday).toString() == """["⚽ كرة قدم"]""" }
        tag("day-today").performClick()
        assertTrue(ui.onAllNodes(hasTestTag("field-hobbies-chosen"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertEquals("اليوم ما تغيّر", null, value(disk { true }, me, "hobbies"))
        // من آخر السجلات نرجع لأمس
        ui.onNodeWithTag("recent").performScrollTo()
        ui.onNodeWithText("• هوايات اليوم: ⚽ كرة قدم").assertExists()
    }

    /** إغلاق الشاشة بعد أول فرد والتنقل، مرات كثيرة: Compose كان يطيح أحيانًا وقت الإغلاق (23 ديسمبر). */
    @Test fun closingAfterFirstMemberNeverCrashes() {
        repeat(15) {
            scenario?.close(); TestFiles.wipe(); open()
            addFirst("ليان")
            disk { it.members.size == 1 }
            tag("day-prev").performClick()
            ui.waitUntilAtLeastOneExists(hasTestTag("day-today"), 5_000)
            tag("day-today").performClick()
            ui.waitForIdle()
        }
    }

    @Test fun membersAddRenameDeleteAndPick() {
        open()
        addFirst("ليان")
        ui.onNodeWithText("+ فرد").performScrollTo().performClick()
        ui.onNodeWithTag("member-new").performTextInput("يوسف")
        ui.onNodeWithTag("member-add").performClick()
        disk { d -> d.members.map { it.name } == listOf("ليان", "يوسف") }
        // رسالة «تمت إضافة…» تحت الشاشة: ننتظرها تختفي عشان ما تغطي الأزرار
        ui.waitUntilDoesNotExist(hasText("تمت إضافة يوسف ✓"), 10_000)

        ui.onNodeWithTag("member-name-1").performTextClearance()
        ui.onNodeWithTag("member-name-1").performTextInput("يوسف الصغير")
        ui.onNodeWithTag("member-name-1").performImeAction()
        ui.waitForIdle()
        val d = disk { d -> d.members.map { it.name } == listOf("ليان", "يوسف الصغير") }
        val yousef = d.members[1].id

        // نختار يوسف من شاشة اليوم ونسجّل له
        ui.onNodeWithTag("tab-entry").performClick()
        // الكيبورد ينقفل بحركة وتتحرك الشاشة معه: ننتظر لين يختفي، عشان الضغطة تجي على الزر
        Thread.sleep(1500); ui.waitForIdle()
        val chip = hasText("يوسف الصغير") and hasAnyAncestor(hasTestTag("members-strip"))
        ui.onNode(chip).performScrollTo().performClick()
        ui.waitUntilAtLeastOneExists(hasText("آخر السجلات لـ يوسف الصغير"), 10_000)
        disk { it.currentMemberId == yousef }
        choose("hobbies", "🏃 مشي وجري")
        disk { value(it, yousef, "hobbies") != null }

        // الحذف بعد التأكيد يمسح سجلاته
        ui.onNodeWithTag("tab-settings").performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("member-delete-1"), 10_000)
        Thread.sleep(500); ui.waitForIdle()
        tag("member-delete-1").performClick()
        ui.waitUntilAtLeastOneExists(hasText("حذف \"يوسف الصغير\" وكل سجلاته؟"), 10_000)
        ui.onNodeWithTag("delete-ok").performClick()
        val after = disk { d2 -> d2.members.size == 1 }
        assertTrue(after.entries.none { it.memberId == yousef })
        assertEquals(after.members.single().id, after.currentMemberId)
    }

    @Test fun exportToDownloadsMatchesData() {
        if (android.os.Build.VERSION.SDK_INT < 29) return
        open()
        addFirst("ليان")
        choose("hobbies", "📚 قراءة")
        val d = disk { it.entries.size == 1 }
        ui.onNodeWithTag("tab-share").performClick()
        val name = "family-tracker-$today.json"
        deleteDownload(name)
        tag("export-downloads").performClick()
        val text = waitDownload(name)
        assertNotNull("الملف ما انحفظ في التنزيلات", text)
        // الملف ينفتح في التطبيق بنفس البيانات
        val parsed = Codec.parseFile(text!!) as Codec.Parsed.Data
        assertEquals(TestFiles.canonical(d.copy(currentMemberId = null)), TestFiles.canonical(parsed.data.copy(currentMemberId = null)))
        assertEquals("family-tracker", Json.parseToJsonElement(text).let { (it as kotlinx.serialization.json.JsonObject)["app"].toString().trim('"') })
        deleteDownload(name)
    }

    @Test fun shareOpensAndroidShareSheet() {
        open()
        addFirst("ليان")
        intending(hasAction(Intent.ACTION_CHOOSER)).respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
        ui.onNodeWithTag("tab-share").performClick()
        ui.onNodeWithTag("export-share").performClick()
        val until = System.currentTimeMillis() + 10_000
        while (Intents.getIntents().none { it.action == Intent.ACTION_CHOOSER } && System.currentTimeMillis() < until) Thread.sleep(200)
        val chooser = Intents.getIntents().firstOrNull { it.action == Intent.ACTION_CHOOSER }
        assertNotNull("قائمة المشاركة ما انفتحت", chooser)
        val send = androidx.core.content.IntentCompat.getParcelableExtra(chooser!!, Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("application/json", send.type)
    }

    @Test fun backReturnsToToday() {
        open()
        addFirst("ليان")
        ui.onNodeWithTag("tab-settings").performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("member-new"), 5_000)
        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ui.waitUntilAtLeastOneExists(hasText("يوم العائلة"), 5_000)
    }

    @Test fun exportWithPasswordOpensOnlyWithIt() {
        if (android.os.Build.VERSION.SDK_INT < 29) return
        open()
        addFirst("ليان")
        choose("hobbies", "📚 قراءة")
        val d = disk { it.entries.size == 1 }
        ui.onNodeWithTag("tab-share").performClick()
        val name = "family-tracker-$today-locked.json"
        deleteDownload(name)
        tag("export-pass").performTextInput("سر-العائلة 2026")
        tag("export-pass-again").performTextInput("غلط")
        tag("export-downloads").assertIsNotEnabled() // كلمتا السر غير متطابقتين
        tag("export-pass-again").performTextClearance()
        tag("export-pass-again").performTextInput("سر-العائلة 2026")
        tag("export-downloads").performClick()
        val text = waitDownload(name)
        assertNotNull("الملف ما انحفظ في التنزيلات", text)
        assertTrue("الملف مو مقفول", !text!!.contains("ليان") && text.contains("aes-gcm"))
        val box = (Codec.parseFile(text) as Codec.Parsed.Locked).box
        assertEquals(null, io.github.emadqi.familytracker.data.Crypto.decrypt(box, "غلط"))
        val parsed = Codec.parseDecrypted(io.github.emadqi.familytracker.data.Crypto.decrypt(box, "سر-العائلة 2026")!!) as Codec.Parsed.Data
        assertEquals(TestFiles.canonical(d.copy(currentMemberId = null)), TestFiles.canonical(parsed.data.copy(currentMemberId = null)))
        deleteDownload(name)
    }

    /** ننتظر الملف في التنزيلات نفسها (مو رسالة الشاشة)، ثم رسالة «تم الحفظ». */
    private fun waitDownload(name: String): String? {
        val end = System.currentTimeMillis() + 30_000
        var t: String? = null
        while (System.currentTimeMillis() < end) {
            t = readDownload(name)
            if (t != null && t.endsWith("}")) break
            Thread.sleep(300)
        }
        ui.waitUntilAtLeastOneExists(hasText("تم الحفظ في التنزيلات", substring = true), 10_000)
        return t
    }

    private fun readDownload(name: String): String? {
        val r = TestFiles.app.contentResolver
        r.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.DISPLAY_NAME} = ?", arrayOf(name), null)?.use { c ->
            if (!c.moveToFirst()) return null
            val uri = android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0))
            return r.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
        }
        return null
    }

    private fun deleteDownload(name: String) {
        TestFiles.app.contentResolver.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "${MediaStore.MediaColumns.DISPLAY_NAME} = ?", arrayOf(name))
    }
}
