package io.github.emadqi.familytracker

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * تذكير تعبئة اليوم (منقول من نسخة Capacitor بنفس المنطق). الإعداد (الأوقات والأيام) في SharedPreferences. نحط منبّه واحد دقيق للتذكير الجاي، ولما يطلق نعرض التنبيه ونحط اللي بعده،
 * فيستمر للأبد حتى لو ما انفتح التطبيق. (مثل جدولي: ما نستخدم إضافة LocalNotifications، تتأخر وقت خمول الجوال.)
 *
 * الأيام: 0 = الأحد … 6 = السبت (نفس getDay في JavaScript).
 * filled: الأيام اللي فيها تسجيل في بياناتك (Family يرسلها بعد كل حفظ). اليوم المعبّى ما نذكّر فيه.
 */
object Reminders {
    const val ACTION_ALARM = "io.github.emadqi.familytracker.REMIND"
    const val ACTION_OPEN = "io.github.emadqi.familytracker.OPEN_TODAY"
    /** زر «ذكّرني بعد ساعة» في التنبيه، ثم المنبّه اللي يعرضه من جديد */
    const val ACTION_SNOOZE = "io.github.emadqi.familytracker.SNOOZE"
    const val ACTION_SNOOZE_FIRE = "io.github.emadqi.familytracker.SNOOZE_FIRE"
    const val SNOOZE_MS = 3_600_000L
    const val CHANNEL = "daily"
    private const val TAG = "FamilyReminders"
    private const val NOTIFICATION_ID = 1
    // لو الجوال كان مقفل وقت التذكير، نعرضه بعد التشغيل إذا ما فات عليه أكثر من كذا
    private const val CATCH_UP = 2 * 3_600_000L
    const val MAX_TIMES = 3
    const val DEFAULT_TIME = "21:00"
    private val TIME = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

    private fun prefs(c: Context) = c.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    data class Config(val on: Boolean, val times: List<String>, val days: Set<Int>, val filled: Set<String>)

    fun config(c: Context): Config {
        val p = prefs(c)
        fun arr(k: String, d: String) = try { JSONArray(p.getString(k, d)) } catch (e: Exception) { JSONArray(d) }
        val t = arr("times", "[]"); val d = arr("days", "[0,1,2,3,4,5,6]"); val f = arr("filled", "[]")
        return Config(
            p.getBoolean("on", false),
            List(t.length()) { t.getString(it) }.filter { TIME.matches(it) }.distinct().sorted(),
            List(d.length()) { d.getInt(it) }.filter { it in 0..6 }.toSet(),
            List(f.length()) { f.getString(it) }.toSet(),
        )
    }

    /** وقت التذكير الجاي (للشاشة)، أو null. */
    fun nextAt(c: Context): Long? = next(config(c), System.currentTimeMillis())

    private fun millis(date: LocalDate, time: String) =
        LocalDateTime.of(date, LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    /** كل التذكيرات من يوم first لمدة n يوم، بالترتيب (ما عدا الأيام المعبّاة). */
    private fun occurrences(cfg: Config, first: LocalDate, n: Long) =
        (0 until n).asSequence().map { first.plusDays(it) }
            .filter { it.dayOfWeek.value % 7 in cfg.days && it.toString() !in cfg.filled }
            .flatMap { d -> cfg.times.asSequence().map { millis(d, it) } }

    private fun next(cfg: Config, now: Long): Long? =
        if (!cfg.on) null else occurrences(cfg, day(now), 9).firstOrNull { it > now }

    /** يعرض التذكير لو استحق من آخر مرة، ويحط منبّه للجاي. */
    @Synchronized
    fun run(c: Context) {
        val now = System.currentTimeMillis()
        val cfg = config(c)
        val last = minOf(prefs(c).getLong("last", now), now)
        val from = maxOf(last, now - CATCH_UP)
        if (cfg.on && occurrences(cfg, day(from), 2).any { it > from && it <= now }) show(c)
        prefs(c).edit().putLong("last", now).commit()
        arm(c, cfg, now)
    }

    /** إعداد جديد أو أيام معبّاة جديدة من الواجهة. أي قيمة null تبقى مثل ما هي. */
    @Synchronized
    fun update(c: Context, on: Boolean?, times: List<String>?, days: List<Int>?, filled: List<String>?) {
        // المستحق بالإعداد القديم أول، عشان ما يضيع تذكير لو تزامن مع الحفظ
        run(c)
        val e = prefs(c).edit()
        on?.let { e.putBoolean("on", it) }
        times?.let { l -> e.putString("times", JSONArray(l.filter { TIME.matches(it) }.distinct().sorted().take(MAX_TIMES)).toString()) }
        days?.let { l -> e.putString("days", JSONArray(l.filter { it in 0..6 }.distinct()).toString()) }
        // نخلي أيام قريبة بس (أمس وطالع)
        filled?.let { l ->
            val min = LocalDate.now().minusDays(1).toString()
            e.putString("filled", JSONArray(l.filter { it >= min }.distinct().take(60)).toString())
        }
        e.commit()
        val cfg = config(c)
        // التنبيه الظاهر ما له داعي لو اليوم انعبّى أو انقفل التذكير
        if (!cfg.on || LocalDate.now().toString() in cfg.filled) NotificationManagerCompat.from(c).cancel(NOTIFICATION_ID)
        arm(c, cfg, System.currentTimeMillis())
    }

    private fun arm(c: Context, cfg: Config, now: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, 0, Intent(c, ReminderReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = next(cfg, now) ?: return am.cancel(pi)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** «ذكّرني بعد ساعة»: يقفل التنبيه ويضبط منبّه واحد بعد ساعة. */
    fun snooze(c: Context, now: Long = System.currentTimeMillis()) {
        NotificationManagerCompat.from(c).cancel(NOTIFICATION_ID)
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(c, 3, Intent(c, ReminderReceiver::class.java).setAction(ACTION_SNOOZE_FIRE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val at = now + SNOOZE_MS
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** المنبّه المؤجّل وصل: نعرض التنبيه لو التذكير شغّال واليوم لسه ما انعبّى. */
    fun snoozeFired(c: Context) { if (config(c).on && !todayFilled(c)) show(c) }

    /** يقفل التنبيه الظاهر. */
    fun dismiss(c: Context) = NotificationManagerCompat.from(c).cancel(NOTIFICATION_ID)

    fun createChannel(c: Context) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "التذكير اليومي", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    /** التنبيهات مسموحة للتطبيق، وقناة التذكير مو مقفلة. */
    fun enabled(c: Context) = NotificationManagerCompat.from(c).run {
        areNotificationsEnabled() && getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** «جرّب التنبيه الآن» من الإعدادات: يعرض التنبيه على طول. false لو التنبيهات مقفولة. */
    fun showNow(c: Context): Boolean = enabled(c) && show(c)

    /** اليوم فيه تسجيل في بياناتي، فما راح ينبّه اليوم. */
    fun todayFilled(c: Context) = LocalDate.now().toString() in config(c).filled

    // الإذن نتأكد منه في أول سطر
    @SuppressLint("MissingPermission")
    private fun show(c: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        createChannel(c)
        val open = Intent(c, MainActivity::class.java).setAction(ACTION_OPEN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val b = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(c.getColor(R.color.ic_launcher_background))
            .setContentTitle("سجل العائلة")
            .setContentText("حان وقت تسجيل يوم العائلة")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            // النص عام وما فيه شي من بيانات العائلة، فيظهر كامل على شاشة القفل
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .addAction(0, "سجّل الآن", PendingIntent.getActivity(c, 1, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .addAction(0, "ذكّرني بعد ساعة", PendingIntent.getBroadcast(c, 2, Intent(c, ReminderReceiver::class.java).setAction(ACTION_SNOOZE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
        return try {
            NotificationManagerCompat.from(c).notify(NOTIFICATION_ID, b.build())
            true
        } catch (e: Exception) {
            Log.e(TAG, "notify failed", e)
            false
        }
    }
}

/** المنبّه، وإعادة تشغيل الجوال، وتغيير الوقت، وتحديث التطبيق: كلها تعرض المستحق وتحط اللي بعده. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = when (intent.action) {
        Reminders.ACTION_SNOOZE -> Reminders.snooze(context)
        Reminders.ACTION_SNOOZE_FIRE -> Reminders.snoozeFired(context)
        else -> Reminders.run(context)
    }
}
