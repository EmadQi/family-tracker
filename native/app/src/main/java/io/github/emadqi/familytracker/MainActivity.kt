package io.github.emadqi.familytracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import io.github.emadqi.familytracker.ui.FamilyApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Family.start(this)
        Reminders.createChannel(this)
        // أول فتح بعد تحديث التطبيق: نتأكد إن منبّه التذكير محطوط
        Thread { runCatching { Reminders.run(applicationContext) } }.start()
        opened(intent)
        setContent {
            val space by Family.space.collectAsState()
            val theme by Family.theme.collectAsState()
            val look by Family.look.collectAsState()
            // كل مساحة لها شاشتها: لما تتبدّل المساحة تبدأ الشاشة من جديد ببياناتها
            key(space) { FamilyApp(Family.store(this, space), space, theme, look) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened(intent)
    }

    /** الضغط على تنبيه التذكير: يفتح تسجيل اليوم. الطلب ما فيه بيانات، فأي تطبيق يرسله ما يضر. */
    private fun opened(intent: Intent?) {
        if (intent?.action != Reminders.ACTION_OPEN) return
        // فتح من «التطبيقات الأخيرة» يعيد نفس الطلب القديم
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.action = Intent.ACTION_MAIN
        Family.requestToday(this)
    }
}
