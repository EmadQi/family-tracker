package io.github.emadqi.familytracker

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import io.github.emadqi.familytracker.ui.FamilyApp

class MainActivity : ComponentActivity() {
    /** نوافذ أندرويد الجاهزة (التاريخ والساعة) بالعربي دائمًا، حتى لو لغة الجوال إنجليزي. والأرقام مثل باقي التطبيق (1 2 3). */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        applyOverrideConfiguration(Configuration().apply {
            fontScale = 0f // 0 = يبقى حجم خط الجوال كما اختاره المستخدم
            setLocale(java.util.Locale.forLanguageTag("ar-u-nu-latn"))
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Family.start(this)
        Reminders.createChannel(this)
        // أول فتح بعد تحديث التطبيق: نتأكد إن منبّه التذكير محطوط
        Thread { runCatching { Reminders.run(applicationContext) } }.start()
        applyPrivacy(Family.hideRecents.value)
        opened(intent)
        setContent {
            val hide by Family.hideRecents.collectAsState()
            LaunchedEffect(hide) { applyPrivacy(hide) }
            val space by Family.space.collectAsState()
            val theme by Family.theme.collectAsState()
            val look by Family.look.collectAsState()
            val fontScale by Family.fontScale.collectAsState()
            // كل مساحة لها شاشتها: لما تتبدّل المساحة تبدأ الشاشة من جديد ببياناتها
            key(space) { FamilyApp(Family.store(this, space), space, theme, look, fontScale) }
        }
    }

    /**
     * إخفاء المحتوى في «التطبيقات الأخيرة». أندرويد 13 وأحدث: يخفيه هناك بس، والتصوير يبقى مسموح.
     * الأقدم ما فيه إلا FLAG_SECURE، وهو يمنع التصوير كذلك (والإعدادات توضّح هذا للمستخدم).
     */
    private fun applyPrivacy(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!hide)
        else if (hide) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    companion object {
        const val ACTION_SHARE = "io.github.emadqi.familytracker.OPEN_SHARE"
        const val ACTION_SUMMARY = "io.github.emadqi.familytracker.OPEN_SUMMARY"
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened(intent)
    }

    /** الضغط على تنبيه التذكير: يفتح تسجيل اليوم. الطلب ما فيه بيانات، فأي تطبيق يرسله ما يضر. */
    private fun opened(intent: Intent?) {
        val a = intent?.action
        if (a != Reminders.ACTION_OPEN && a != ACTION_SHARE && a != ACTION_SUMMARY) return
        // فتح من «التطبيقات الأخيرة» يعيد نفس الطلب القديم
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.action = Intent.ACTION_MAIN
        when (a) {
            ACTION_SHARE -> Family.requestTab(this, "share")
            ACTION_SUMMARY -> Family.requestTab(this, "summary")
            else -> Family.requestToday(this)
        }
    }
}
