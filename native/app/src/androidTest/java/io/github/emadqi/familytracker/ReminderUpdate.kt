package io.github.emadqi.familytracker

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** يشتغل من emulator.sh بس: نشغّل التذكير، وبعد تحديث التطبيق نتأكد إن المنبّه رجع (dumpsys alarm). */
@RunWith(AndroidJUnit4::class)
class ReminderUpdate {
    @Test fun before() {
        Reminders.update(TestFiles.app, true, listOf("21:00", "08:00"), (0..6).toList(), emptyList())
        assertNotNull(Reminders.nextAt(TestFiles.app))
    }
}
