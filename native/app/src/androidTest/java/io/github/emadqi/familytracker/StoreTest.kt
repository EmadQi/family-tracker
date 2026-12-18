package io.github.emadqi.familytracker

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.emadqi.familytracker.TestFiles.app
import io.github.emadqi.familytracker.TestFiles.canonical
import io.github.emadqi.familytracker.TestFiles.reopen
import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.FAMILY
import io.github.emadqi.familytracker.data.FamilyDb
import io.github.emadqi.familytracker.data.FamilyStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** حفظ حقيقي في قاعدة البيانات على الجوال: نكتب، نقفل، نفتح من جديد، ونتأكد إن كل شي وصل. */
@RunWith(AndroidJUnit4::class)
class StoreTest {
    @Before fun clean() = TestFiles.wipe()

    @Test fun firstOpenSavesDefaults() {
        val s = reopen()
        assertEquals(FamilyStore.Status.Ok, s.state.value.status)
        val back = reopen().readAll()
        assertNotNull("أول فتح لازم يحفظ الأقسام الأساسية", back)
        assertEquals(canonical(Codec.defaults()), canonical(back!!))
    }

    @Test fun replaceSurvivesReopen() = runBlocking {
        val demo = TestFiles.data("demo.json.gz")
        val r = reopen().importReplace(demo)
        assertTrue(r is FamilyStore.Result.Ok)
        val s = reopen()
        assertEquals(FamilyStore.Status.Ok, s.state.value.status)
        assertEquals(18783, s.state.value.data.entries.size)
        assertEquals(canonical(demo.copy(currentMemberId = demo.members.first().id)), canonical(s.state.value.data))
        // النسخة التلقائية قبل الاستبدال (كانت البيانات الأساسية بدون أفراد)
        val snap = File(app.filesDir, "undo.json")
        assertTrue(snap.exists())
        assertTrue(Codec.parseFile(snap.readText()) is Codec.Parsed.Data)
    }

    @Test fun mergeSurvivesReopen() = runBlocking {
        reopen().importReplace(TestFiles.data("demo.json.gz"))
        val small = TestFiles.data("small.json")
        assertTrue(reopen().importMerge(small) is FamilyStore.Result.Ok)
        val d = reopen().state.value.data
        assertEquals(7, d.members.size)
        assertTrue(small.entries.all { e -> d.entries.any { it.key == e.key && it.value == e.value } })
    }

    @Test fun emptyFileDoesNotReplace() = runBlocking {
        reopen().importReplace(TestFiles.data("demo.json.gz"))
        val r = reopen().importReplace(Codec.defaults())
        assertTrue(r is FamilyStore.Result.Failed)
        assertEquals(18783, reopen().state.value.data.entries.size)
    }

    /** أهم اختبار: ملف تالف ما ينمسح وما ينكتب فوقه أبدًا (أندرويد كان يمسحه ويبدأ فاضي). */
    @Test fun corruptDatabaseIsKept() = runBlocking {
        Family.resetForTests()
        val db = app.getDatabasePath(FamilyDb.MINE)
        db.parentFile!!.mkdirs()
        val garbage = ByteArray(8192) { (it * 31 % 251).toByte() }
        db.writeBytes(garbage)

        val s = reopen()
        assertEquals(FamilyStore.Status.Corrupt, s.state.value.status)
        assertEquals(FamilyStore.CORRUPT_MSG, s.state.value.error)
        assertTrue(s.importReplace(TestFiles.data("small.json")) is FamilyStore.Result.Failed)
        assertTrue(s.importMerge(TestFiles.data("small.json")) is FamilyStore.Result.Failed)
        Family.resetForTests()
        assertTrue("الملف التالف انمسح!", db.exists())
        assertArrayEquals("الملف التالف تغيّر!", garbage, db.readBytes())
        val kept = File(app.filesDir, "broken").listFiles().orEmpty()
        assertTrue("ما فيه نسخة على جنب", kept.any { it.name.startsWith(FamilyDb.MINE) && it.readBytes().contentEquals(garbage) })
    }

    @Test fun failedSaveShowsBarUntilRetryWorks() = runBlocking {
        val s = reopen()
        s.failWritesForTests = true
        val r = s.importReplace(TestFiles.data("small.json"))
        assertTrue(r is FamilyStore.Result.Failed)
        assertEquals(FamilyStore.Status.SaveFailed, s.state.value.status)
        assertTrue(s.state.value.data.members.isEmpty())
        // ما يختفي لحاله
        Thread.sleep(3000)
        assertEquals(FamilyStore.Status.SaveFailed, s.state.value.status)
        s.failWritesForTests = false
        assertTrue(s.retry())
        assertEquals(FamilyStore.Status.Ok, s.state.value.status)
        assertEquals(2, reopen().state.value.data.members.size)
    }

    // ---------- المرحلة 1: كل تعديل صغير ينحفظ ويتأكد ----------
    private val day = "2026-12-01"
    private fun js(t: String) = kotlinx.serialization.json.Json.parseToJsonElement(t)

    /** اللي في الشاشة = اللي في القاعدة بعد فتحة جديدة. */
    private fun assertSameAsDisk(s: FamilyStore) = assertEquals(canonical(s.state.value.data), canonical(reopen().state.value.data))

    /** ضغطات سريعة ورا بعض (قبل ما يخلص حفظ اللي قبلها): كلها تنحفظ، وما فيه وحدة تمسح الثانية. */
    @Test fun rapidTogglesAreAllKept() = runBlocking {
        val s = reopen()
        assertTrue(s.addMember("ليان")); assertTrue(s.addMember("يوسف"))
        val (a, b) = s.state.value.data.members.map { it.id }
        val jobs = listOf("📚 قراءة", "🎨 رسم", "⚽ كرة قدم").map { o -> s.scope.async { s.toggleEntry(a, day, "hobbies", o) } } +
            listOf(b, a).map { m -> s.scope.async { s.toggleEntry(FAMILY, day, "eventAbsent", m) } }
        assertTrue(jobs.awaitAll().all { it })
        val d = reopen().state.value.data
        assertEquals("""["📚 قراءة","🎨 رسم","⚽ كرة قدم"]""", d.entries.single { it.memberId == a && it.itemId == "hobbies" }.value.toString())
        // «مين ما حضر» بترتيب الأفراد مهما كان ترتيب الضغط
        assertEquals("""["$a","$b"]""", d.entries.single { it.memberId == FAMILY && it.itemId == "eventAbsent" }.value.toString())
        // الضغطة الثانية تشيل، واختيار واحد: الثانية على نفس الخيار تلغيه
        val s2 = reopen()
        assertTrue(s2.toggleEntry(a, day, "hobbies", "🎨 رسم"))
        assertTrue(s2.toggleEntry(a, day, "dayType", "🎒 دراسة"))
        assertTrue(s2.toggleEntry(a, day, "dayType", "🎒 دراسة"))
        val d2 = reopen().state.value.data
        assertEquals("""["📚 قراءة","⚽ كرة قدم"]""", d2.entries.single { it.memberId == a && it.itemId == "hobbies" }.value.toString())
        assertTrue(d2.entries.none { it.itemId == "dayType" })
    }

    @Test fun everyFieldTypeSurvivesReopen() = runBlocking {
        val s = reopen()
        assertTrue(s.addMember("ليان"))
        assertTrue(s.addMember("يوسف"))
        val (a, b) = s.state.value.data.members.map { it.id }
        assertEquals("أول فرد يصير المختار", a, s.state.value.data.currentMemberId)
        assertTrue(s.setEntry(a, day, "hobbies", js("""["📚 قراءة","🎨 رسم"]""")))
        assertTrue(s.setEntry(a, day, "dayType", js("\"🎒 دراسة\"")))
        assertTrue(s.setEntry(a, day, "bodyTemp", js("\"37.5\""))) // من حقل الكتابة يجي نص
        assertTrue(s.setEntry(a, day, "absent", js("true")))
        assertTrue(s.setEntry(a, day, "sleep", js("""{"from":"22:30","to":"06:15"}""")))
        assertTrue(s.setEntry(FAMILY, day, "familyEvent", js("""["🍽️ مطعم"]""")))
        assertTrue(s.setEntry(FAMILY, day, "eventAbsent", js("""["$b"]""")))
        assertTrue(s.setEntry(FAMILY, day, "eventNote", js("\"  عشاء عند الجدة  \"")))
        assertTrue(s.setEntry(FAMILY, day, "airTemp", js("41")))
        assertSameAsDisk(s)
        val back = reopen().state.value.data
        fun v(m: String, i: String) = back.entries.first { it.memberId == m && it.date == day && it.itemId == i }.value
        assertEquals(js("""["📚 قراءة","🎨 رسم"]"""), v(a, "hobbies"))
        assertEquals(js("37.5"), v(a, "bodyTemp")) // ينحفظ رقم، مثل النسخة القديمة
        assertEquals(js("true"), v(a, "absent"))
        assertEquals(js("""{"from":"22:30","to":"06:15"}"""), v(a, "sleep"))
        assertEquals(js("\"عشاء عند الجدة\""), v(FAMILY, "eventNote"))
        assertEquals(js("""["$b"]"""), v(FAMILY, "eventAbsent"))
        assertEquals(9, back.entries.size)
    }

    @Test fun changeAndClearSurviveReopen() = runBlocking {
        val s = reopen()
        s.addMember("ليان")
        val a = s.state.value.data.members.first().id
        s.setEntry(a, day, "dayType", js("\"🎒 دراسة\""))
        assertTrue(s.setEntry(a, day, "dayType", js("\"🏖️ إجازة\"")))
        assertEquals(js("\"🏖️ إجازة\""), reopen().state.value.data.entries.single().value)
        // الضغطة الثانية (null) والقيمة الفاضية يمسحون السجل
        val s2 = reopen()
        assertTrue(s2.setEntry(a, day, "dayType", null))
        s2.setEntry(a, day, "hobbies", js("[]"))
        s2.setEntry(a, day, "bodyTemp", js("\"\""))
        s2.setEntry(a, day, "absent", js("false"))
        assertTrue(reopen().state.value.data.entries.isEmpty())
        assertSameAsDisk(s2)
    }

    @Test fun badValuesAreRefused() = runBlocking {
        val s = reopen()
        s.addMember("ليان")
        val a = s.state.value.data.members.first().id
        assertFalse(s.setEntry(a, "2026-02-30", "dayType", js("\"🎒 دراسة\"")))
        assertFalse(s.setEntry(a, day, "notAnItem", js("\"x\"")))
        s.setEntry(a, day, "sleep", js("""{"from":"25:00","to":"06:00"}"""))
        s.setEntry(a, day, "bodyTemp", js("\"abc\""))
        assertTrue(reopen().state.value.data.entries.isEmpty())
    }

    @Test fun addOptionSurvivesReopen() = runBlocking {
        val s = reopen()
        s.addMember("ليان")
        val a = s.state.value.data.members.first().id
        s.setEntry(a, day, "hobbies", js("""["📚 قراءة"]"""))
        assertTrue(s.addOption("hobbies", "  🧗 تسلق ", a, day))
        val back = reopen().state.value.data
        assertEquals("🧗 تسلق", back.items.first { it.id == "hobbies" }.options.last())
        assertEquals(js("""["📚 قراءة","🧗 تسلق"]"""), back.entries.single().value)
        // خيار موجود ما يتكرر (reopen يقفل القاعدة القديمة، فنستخدم الجديدة)
        val s2 = reopen()
        assertTrue(s2.addOption("hobbies", "🧗 تسلق", a, "2026-12-02"))
        assertEquals(1, reopen().state.value.data.items.first { it.id == "hobbies" }.options.count { it == "🧗 تسلق" })
        assertSameAsDisk(s2)
    }

    @Test fun renameAndDeleteMemberSurviveReopen() = runBlocking {
        val s = reopen()
        s.importReplace(TestFiles.data("demo.json.gz"))
        val first = s.state.value.data.members.first()
        val second = s.state.value.data.members[1]
        val before = s.state.value.data.entries.count { it.memberId != first.id }
        assertTrue(s.renameMember(second.id, "اسم جديد"))
        assertTrue(s.deleteMember(first.id))
        val back = reopen().state.value.data
        assertEquals(4, back.members.size)
        assertEquals("اسم جديد", back.members.first { it.id == second.id }.name)
        assertTrue("سجلات المحذوف تنحذف", back.entries.none { it.memberId == first.id })
        assertEquals("سجلات الباقين ما تتأثر", before, back.entries.size)
        assertEquals("المختار ينتقل لفرد موجود", second.id, back.currentMemberId)
        assertSameAsDisk(s)
    }

    @Test fun smallSaveFailureShowsBarUntilRetry() = runBlocking {
        val s = reopen()
        s.addMember("ليان")
        val a = s.state.value.data.members.first().id
        s.failWritesForTests = true
        assertFalse(s.setEntry(a, day, "dayType", js("\"🎒 دراسة\"")))
        assertEquals(FamilyStore.Status.SaveFailed, s.state.value.status)
        assertTrue("الشاشة ما تعرض شي ما انحفظ", s.state.value.data.entries.isEmpty())
        s.failWritesForTests = false
        assertTrue(s.retry())
        assertEquals(FamilyStore.Status.Ok, s.state.value.status)
        assertEquals(1, reopen().state.value.data.entries.size)
    }

    @Test fun corruptDatabaseRefusesSmallSaves() = runBlocking {
        Family.resetForTests()
        val db = app.getDatabasePath(FamilyDb.MINE)
        db.parentFile!!.mkdirs()
        val garbage = ByteArray(8192) { (it * 31 % 251).toByte() }
        db.writeBytes(garbage)
        val s = Family.store(app).also { it.load() }
        assertEquals(FamilyStore.Status.Corrupt, s.state.value.status)
        assertFalse(s.addMember("ليان"))
        assertFalse(s.setEntry(FAMILY, day, "airTemp", js("40")))
        assertEquals(FamilyStore.Status.Corrupt, s.state.value.status)
        Family.resetForTests()
        assertArrayEquals("الملف التالف تغيّر!", garbage, db.readBytes())
    }
}
