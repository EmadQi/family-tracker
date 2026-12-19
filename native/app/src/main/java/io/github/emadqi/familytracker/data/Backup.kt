package io.github.emadqi.familytracker.data

/** متى نذكّر بالنسخة الاحتياطية. الحساب كله داخل الجوال. */
object BackupPolicy {
    const val EVERY_DAYS = 14
    const val SNOOZE_DAYS = 3
    private const val DAY = 86_400_000L

    /** كم يوم مرّ منذ آخر نسخة، أو null لو ما صارت نسخة أبدًا. */
    fun daysSince(now: Long, lastAt: Long): Int? = if (lastAt <= 0L) null else maxOf(0L, (now - lastAt) / DAY).toInt()

    /**
     * نعرض بطاقة التذكير لو: التذكير شغّال، وفيه بيانات، وما انأجّلت، وإما ما صارت نسخة أبدًا أو مرّ 14 يومًا.
     * لو ما فيه نسخة سابقة، نبدأ العدّ من أول مرة تنفتح فيها البطاقة (firstSeen) عشان ما نزعج من أول يوم.
     */
    fun due(now: Long, lastAt: Long, snoozeUntil: Long, remind: Boolean, hasData: Boolean, firstData: Long = now): Boolean {
        if (!remind || !hasData || now < snoozeUntil) return false
        val since = daysSince(now, lastAt) ?: daysSince(now, firstData) ?: 0
        return since >= EVERY_DAYS
    }
}
