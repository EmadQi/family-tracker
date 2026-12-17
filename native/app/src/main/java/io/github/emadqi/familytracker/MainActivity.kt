package io.github.emadqi.familytracker

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.emadqi.familytracker.data.FamilyDb
import io.github.emadqi.familytracker.data.FamilyStore
import io.github.emadqi.familytracker.ui.FamilyApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Family.store(this)
        setContent { FamilyApp(store) }
    }
}

/** نسخة وحدة من البيانات للتطبيق كله (تبقى لو تدوّرت الشاشة). */
object Family {
    @Volatile private var store: FamilyStore? = null

    fun store(c: Context): FamilyStore = store ?: synchronized(this) {
        store ?: FamilyStore(FamilyDb.open(c), c.applicationContext.filesDir).also { store = it }
    }

    /** للاختبارات بس: يقفل القاعدة عشان الفتحة الجاية تقرأ من القرص من جديد. */
    fun resetForTests() = synchronized(this) { store?.close(); store = null }
}
