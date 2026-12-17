package io.github.emadqi.familytracker

import io.github.emadqi.familytracker.Fixtures.norm
import io.github.emadqi.familytracker.data.Codec
import io.github.emadqi.familytracker.data.FAMILY
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** قراءة الملفات لازم تطلع نفس اللي تطلعه النسخة السابقة (sanitize في app.js) بالضبط. */
class CodecTest {
    private fun same(expected: JsonObject, actual: JsonObject) {
        for (k in listOf("members", "sections", "items", "entries")) {
            assertEquals("الجزء $k يختلف عن النسخة السابقة", norm(expected[k]), norm(actual[k]))
        }
    }

    @Test fun smallFileMatchesOldApp() {
        val d = Codec.sanitize(Fixtures.obj("small.json"))
        same(Fixtures.obj("smallClean.json"), Codec.toJson(d, ""))
        // الأخطاء المقصودة انشالت: فرد مو موجود، تاريخ غلط، ملاحظة عائلة على فرد
        assertEquals(7, d.entries.size)
        assertEquals("m1", d.currentMemberId)
        // الرقم المكتوب نص صار رقم
        assertEquals("38.2", d.entries.first { it.itemId == "bodyTemp" }.value.toString())
    }

    @Test fun demoFamilyMatchesOldApp() {
        val d = Codec.sanitize(Fixtures.obj("demo.json.gz"))
        assertEquals(5, d.members.size)
        assertEquals(18783, d.entries.size)
        same(Fixtures.obj("demoClean.json.gz"), Codec.toJson(d, ""))
        // القسم القديم المخفي وهدفه باقيين
        assertTrue(d.sections.any { it.name == "الرياضة" && !it.isDefault })
        assertTrue(d.items.any { !it.isDefault && it.goal.toString().contains("week") })
    }

    @Test fun exportThenImportKeepsEverything() {
        val d = Codec.sanitize(Fixtures.obj("demo.json.gz"))
        val again = (Codec.parseFile(Codec.toJson(d, "2026-12-17T00:00:00Z").toString()) as Codec.Parsed.Data).data
        assertEquals(norm(Codec.toJson(d, "")), norm(Codec.toJson(again, "")))
    }

    @Test fun rejectsOtherFiles() {
        assertTrue(Codec.parseFile("not json") is Codec.Parsed.Bad)
        assertTrue(Codec.parseFile("[]") is Codec.Parsed.Bad)
        assertTrue(Codec.parseFile("""{"app":"jadwali","members":[],"items":[],"entries":[]}""") is Codec.Parsed.Bad)
        assertTrue(Codec.parseFile("""{"app":"family-tracker","members":[]}""") is Codec.Parsed.Bad)
        assertTrue(Codec.parseFile(Fixtures.text("locked.json")) is Codec.Parsed.Locked)
    }

    @Test fun mergeAddsAndFileWins() {
        val demo = Codec.sanitize(Fixtures.obj("demo.json.gz"))
        val small = Codec.sanitize(Fixtures.obj("small.json"))
        val m = Codec.merge(demo, small)
        assertEquals(demo.members.size + 2, m.members.size)
        // كل سجلات الملفين، والمكرر مرة وحدة
        val keys = (demo.entries + small.entries).map { it.key }.toSet()
        assertEquals(keys.size, m.entries.size)
        val e = m.entries.first { it.memberId == FAMILY && it.date == "2026-12-15" && it.itemId == "familyEvent" }
        assertEquals(small.entries.first { it.key == e.key }.value, e.value)
        assertEquals(demo.currentMemberId, m.currentMemberId)
    }

    @Test fun dates() {
        assertTrue(Codec.validDate("2024-02-29"))
        assertTrue(!Codec.validDate("2026-02-30"))
        assertTrue(!Codec.validDate("2026-1-05"))
    }
}
