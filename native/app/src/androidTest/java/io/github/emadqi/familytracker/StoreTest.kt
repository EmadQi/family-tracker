package io.github.emadqi.familytracker

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.emadqi.familytracker.TestFiles.app
import io.github.emadqi.familytracker.TestFiles.canonical
import io.github.emadqi.familytracker.TestFiles.reopen
import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.FamilyDb
import io.github.emadqi.familytracker.data.FamilyStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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
}
