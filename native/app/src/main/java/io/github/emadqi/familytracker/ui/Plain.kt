package io.github.emadqi.familytracker.ui

/** True for emoji, pictographs, variation selectors and joiners (the old arrows block is kept: it has no emoji we show). */
private fun isEmoji(cp: Int): Boolean =
    cp >= 0x1F000 || cp in 0x2600..0x27BF && cp != 0x2713 || cp in 0x2B00..0x2BFF || cp in 0x2300..0x23FF ||
        cp == 0xFE0F || cp == 0x200D || cp == 0x20E3 || cp == 0x21A9

/**
 * خيارات تظهر باسم أوضح من المحفوظ (عماد، 25 ديسمبر). المحفوظ لا يتغيّر، فتبقى السجلات والملفات القديمة سليمة
 * ولا ينقسم الخيار إلى اثنين في الملخص.
 */
private val SHOWN_AS = mapOf(io.github.emadqi.familytracker.data.Codec.WEEKEND to "عطلة نهاية الأسبوع")

/**
 * يشيل الإيموجي من نص يظهر على الشاشة (قرار عماد 19 ديسمبر: الإيموجي مخفية إلا في الهوايات).
 * البيانات المحفوظة ما تتغيّر: الشيل للعرض بس.
 */
fun plain(s: String): String {
    SHOWN_AS[s]?.let { return it }
    val sb = StringBuilder(s.length)
    var i = 0
    while (i < s.length) {
        val cp = s.codePointAt(i)
        i += Character.charCount(cp)
        if (!isEmoji(cp)) sb.appendCodePoint(cp)
    }
    return sb.toString().replace(Regex("\\s{2,}"), " ").trim()
}
