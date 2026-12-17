package io.github.emadqi.familytracker.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import io.github.emadqi.familytracker.R

// نفس ألوان النسخة السابقة (styles.css). التصميم النهائي بعدين.
private val Light = lightColorScheme(
    primary = Color(0xFF2E7D6B), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDEDE7), onPrimaryContainer = Color(0xFF1E2420),
    background = Color(0xFFF6F3EC), onBackground = Color(0xFF1E2420),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1E2420),
    surfaceVariant = Color(0xFFEFEAE0), onSurfaceVariant = Color(0xFF6B7369),
    outline = Color(0xFFE1DCCF),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFB3261E), onErrorContainer = Color.White,
)
private val Dark = darkColorScheme(
    primary = Color(0xFF4FA98C), onPrimary = Color(0xFF0C1210),
    primaryContainer = Color(0xFF1E3A32), onPrimaryContainer = Color(0xFFEDEFEA),
    background = Color(0xFF15181B), onBackground = Color(0xFFEDEFEA),
    surface = Color(0xFF1E2225), onSurface = Color(0xFFEDEFEA),
    surfaceVariant = Color(0xFF262B2E), onSurfaceVariant = Color(0xFF9AA39B),
    outline = Color(0xFF333937),
    error = Color(0xFFF2B8B5), onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18), onErrorContainer = Color.White,
)

/** خط Tajawal (رخصة OFL) داخل التطبيق: ما ينزل من أي سيرفر. */
val Tajawal = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_bold, FontWeight.Bold),
)

private fun typography(): Typography {
    val t = Typography()
    fun f(s: androidx.compose.ui.text.TextStyle) = s.copy(fontFamily = Tajawal)
    return Typography(
        displayLarge = f(t.displayLarge), displayMedium = f(t.displayMedium), displaySmall = f(t.displaySmall),
        headlineLarge = f(t.headlineLarge), headlineMedium = f(t.headlineMedium), headlineSmall = f(t.headlineSmall),
        titleLarge = f(t.titleLarge), titleMedium = f(t.titleMedium), titleSmall = f(t.titleSmall),
        bodyLarge = f(t.bodyLarge), bodyMedium = f(t.bodyMedium), bodySmall = f(t.bodySmall),
        labelLarge = f(t.labelLarge), labelMedium = f(t.labelMedium), labelSmall = f(t.labelSmall),
    )
}

/** نهاري وليلي حسب الجهاز (اختيار المظهر من الإعدادات في مرحلة لاحقة)، وكل الشاشات من اليمين لليسار. */
@Composable
fun FamilyTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = typography()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
}
