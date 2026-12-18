package io.github.emadqi.familytracker.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * حسابات صغيرة من analytics.js (بنفس السلوك). باقي الحسابات (الملخصات) تنتقل في المرحلة 3.
 */
object Analytics {
    private val TIME = Regex("^\\d{2}:\\d{2}$")

    /** هل القيمة معبّاة؟ (isFilled في analytics.js) */
    fun isFilled(item: Item, v: JsonElement?): Boolean {
        if (v == null || v is JsonNull) return false
        return when (item.type) {
            "boolean" -> v is JsonPrimitive && !v.isString && v.booleanOrNull == true
            "multi", "members" -> v is JsonArray && v.isNotEmpty()
            "timerange" -> v is JsonObject && (v["from"] as? JsonPrimitive)?.content?.let { TIME.matches(it) } == true &&
                (v["to"] as? JsonPrimitive)?.content?.let { TIME.matches(it) } == true
            "number" -> v is JsonPrimitive && (if (v.isString) v.content.trim().let { it.isNotEmpty() && it.toDoubleOrNull() != null } else v.doubleOrNull != null)
            else -> v is JsonPrimitive && v.content.trim().isNotEmpty()
        }
    }

    /** دقائق النوم من {from, to}، ولو الاستيقاظ قبل النوم فهو اليوم اللي بعده (rangeMinutes). */
    fun rangeMinutes(from: String, to: String): Int {
        fun m(t: String) = t.substring(0, 2).toInt() * 60 + t.substring(3, 5).toInt()
        var d = m(to) - m(from)
        if (d <= 0) d += 24 * 60
        return d
    }

    /** هل هذا اليوم يوم مرض للفرد؟ (أي عنصر «علامة مرض» معبّى) */
    fun isSick(d: FamilyData, memberId: String, date: String): Boolean {
        val ind = d.items.filter { it.sickIndicator }.associateBy { it.id }
        return d.entries.any { it.memberId == memberId && it.date == date && ind[it.itemId]?.let { i -> isFilled(i, it.value) } == true }
    }

    /** أيام المرض للفرد (لعلامة آخر السجلات). */
    fun sickDays(d: FamilyData, memberId: String): Set<String> {
        val ind = d.items.filter { it.sickIndicator }.associateBy { it.id }
        return d.entries.filter { it.memberId == memberId && ind[it.itemId]?.let { i -> isFilled(i, it.value) } == true }.map { it.date }.toSet()
    }
}
