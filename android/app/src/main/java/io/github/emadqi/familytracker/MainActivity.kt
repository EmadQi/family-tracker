package io.github.emadqi.familytracker

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import com.getcapacitor.BridgeActivity

class MainActivity : BridgeActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        registerPlugin(FamilyPlugin::class.java)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // حجم الخط من التطبيق نفسه، عشان المقاسات تطلع مثل نسخة الويب
        bridge.webView.settings.textZoom = 100
    }
}
