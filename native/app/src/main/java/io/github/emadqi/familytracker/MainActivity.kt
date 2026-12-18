package io.github.emadqi.familytracker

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
        setContent {
            val space by Family.space.collectAsState()
            val theme by Family.theme.collectAsState()
            // كل مساحة لها شاشتها: لما تتبدّل المساحة تبدأ الشاشة من جديد ببياناتها
            key(space) { FamilyApp(Family.store(this, space), space, theme) }
        }
    }
}
