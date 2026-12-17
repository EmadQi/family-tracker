package io.github.emadqi.familytracker

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.util.zip.GZIPInputStream

/** ملفات الاختبار من src/test/resources (طلعت من النسخة السابقة). */
object Fixtures {
    fun text(name: String): String {
        val s = Fixtures::class.java.classLoader!!.getResourceAsStream(name) ?: error("ملف الاختبار مو موجود: $name")
        return (if (name.endsWith(".gz")) GZIPInputStream(s) else s).use { String(it.readBytes(), Charsets.UTF_8) }
    }
    fun obj(name: String): JsonObject = Json.parseToJsonElement(text(name)).jsonObject

    /**
     * شكل موحّد للمقارنة: الأرقام double، والهدف الغايب = null، وبدون app و version و exportedAt.
     * الترتيب يبقى زي ما هو (لازم يطلع نفس ترتيب النسخة القديمة).
     */
    fun norm(e: JsonElement?): Any? = when (e) {
        null, JsonNull -> null
        is JsonObject -> e.filterKeys { it !in setOf("app", "version", "exportedAt") }
            .mapValues { norm(it.value) }.filterValues { it != null }.toSortedMap()
        is JsonArray -> e.map { norm(it) }
        is JsonPrimitive -> if (e.isString) e.content else e.booleanOrNull ?: e.doubleOrNull
    }
}
