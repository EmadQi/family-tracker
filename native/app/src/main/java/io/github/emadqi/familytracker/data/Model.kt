package io.github.emadqi.familytracker.data

import kotlinx.serialization.json.JsonElement

/** معرّف السجلات المشتركة للعائلة كلها (مثل الفعاليات والجو). */
const val FAMILY = "family"

data class Member(val id: String, val name: String)

/** scope: family = يُسجَّل مرة للعائلة كلها، member = لكل فرد. summary: illness أو fun أو general. */
data class Section(
    val id: String,
    val name: String,
    val scope: String,
    val summary: String,
    val isDefault: Boolean,
    val memberId: String? = null,
)

/** type: multi أو select أو number أو boolean أو timerange أو members أو text.
 *  goal: الهدف القديم (انشال من الواجهة، وبياناته باقية). */
data class Item(
    val id: String,
    val sectionId: String,
    val name: String,
    val type: String,
    val options: List<String>,
    val sickIndicator: Boolean,
    val isDefault: Boolean,
    val goal: JsonElement? = null,
    val memberId: String? = null,
)

/** value بنفس شكلها في ملف التصدير (نص، رقم، true، قائمة، أو {from, to}). */
data class Entry(val memberId: String, val date: String, val itemId: String, val value: JsonElement) {
    val key get() = "$memberId|$date|$itemId"
}

data class FamilyData(
    val members: List<Member>,
    val sections: List<Section>,
    val items: List<Item>,
    val entries: List<Entry>,
    val currentMemberId: String?,
) {
    val firstDate get() = entries.minOfOrNull { it.date }
    val lastDate get() = entries.maxOfOrNull { it.date }
    val isEmpty get() = members.isEmpty() && entries.isEmpty()
}
