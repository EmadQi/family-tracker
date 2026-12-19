package io.github.emadqi.familytracker.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import io.github.emadqi.familytracker.R

/**
 * الشكل المعتمد (19 ديسمبر، «قوائم مجمّعة»): رمادي مزرق وبنفسجي هادئ، وأقسام كمجموعات صفوف.
 * الألوان كلها من Radix Colors الجاهزة (`Palettes.kt`) بدون تعديل باليد، وتقرأها الشاشات من
 * `MaterialTheme.colorScheme` فقط. لا تحط لون باليد.
 */
val LocalDark = staticCompositionLocalOf { false }

/** خط ثمانية الرسمي (ملفات OTF من `native/fonts/thmanyah`) داخل التطبيق: ما ينزل من أي سيرفر. */
val ThmanyahSans = FontFamily(
    Font(R.font.thmanyah_sans_regular, FontWeight.Normal),
    Font(R.font.thmanyah_sans_medium, FontWeight.Medium),
    Font(R.font.thmanyah_sans_bold, FontWeight.Bold),
    Font(R.font.thmanyah_sans_black, FontWeight.Black),
)
val ThmanyahDisplay = FontFamily(
    Font(R.font.thmanyah_display_bold, FontWeight.Bold),
    Font(R.font.thmanyah_display_black, FontWeight.Black),
)

// n = الرمادي أو الرملي (12 درجة)، a = لون التمييز (12 درجة)، e = الأحمر (للمرض والأخطاء).
private fun scheme(dark: Boolean, n: List<Color>, a: List<Color>, e: List<Color>, primary: Color, container: Color, onContainer: Color): ColorScheme {
    val onPrimary = Color.White
    return if (dark) darkColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = n[10], onSecondary = n[0], secondaryContainer = n[4], onSecondaryContainer = n[11],
        tertiary = a[10], onTertiary = n[0], tertiaryContainer = a[3], onTertiaryContainer = a[11],
        error = e[8], onError = Color.White, errorContainer = e[3], onErrorContainer = e[10],
        background = n[0], onBackground = n[11], surface = n[0], onSurface = n[11],
        surfaceVariant = n[3], onSurfaceVariant = n[10], outline = n[7], outlineVariant = n[5],
        inverseSurface = n[11], inverseOnSurface = n[1], inversePrimary = a[8],
        surfaceContainerLowest = n[0], surfaceContainerLow = n[2], surfaceContainer = n[2],
        surfaceContainerHigh = n[3], surfaceContainerHighest = n[4], surfaceDim = n[0], surfaceBright = n[4],
    ) else lightColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = n[10], onSecondary = Color.White, secondaryContainer = n[4], onSecondaryContainer = n[11],
        tertiary = a[10], onTertiary = Color.White, tertiaryContainer = a[3], onTertiaryContainer = a[11],
        error = e[8], onError = Color.White, errorContainer = e[2], onErrorContainer = e[10],
        background = n[1], onBackground = n[11], surface = n[1], onSurface = n[11],
        surfaceVariant = n[2], onSurfaceVariant = n[10], outline = n[7], outlineVariant = n[5],
        inverseSurface = n[11], inverseOnSurface = n[1], inversePrimary = a[8],
        surfaceContainerLowest = n[0], surfaceContainerLow = n[0], surfaceContainer = n[2],
        surfaceContainerHigh = n[3], surfaceContainerHighest = n[4], surfaceDim = n[3], surfaceBright = n[0],
    )
}

private val LightScheme = scheme(false, Slate, Iris, Red, primary = Iris[8], container = Iris[3], onContainer = Iris[11])
private val DarkScheme = scheme(true, SlateDark, IrisDark, RedDark, primary = IrisDark[8], container = IrisDark[4], onContainer = IrisDark[11])

private fun typography(): Typography {
    val t = Typography()
    fun body(s: TextStyle) = s.copy(fontFamily = ThmanyahSans)
    return Typography(
        displayLarge = body(t.displayLarge), displayMedium = body(t.displayMedium), displaySmall = body(t.displaySmall),
        headlineLarge = body(t.headlineLarge), headlineMedium = body(t.headlineMedium), headlineSmall = body(t.headlineSmall),
        titleLarge = body(t.titleLarge), titleMedium = body(t.titleMedium), titleSmall = body(t.titleSmall),
        bodyLarge = body(t.bodyLarge), bodyMedium = body(t.bodyMedium), bodySmall = body(t.bodySmall),
        labelLarge = body(t.labelLarge), labelMedium = body(t.labelMedium), labelSmall = body(t.labelSmall),
    )
}

/** نهاري وليلي، وكل الشاشات من اليمين لليسار. */
@Composable
fun FamilyTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, typography = typography()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDark provides dark, content = content)
    }
}
