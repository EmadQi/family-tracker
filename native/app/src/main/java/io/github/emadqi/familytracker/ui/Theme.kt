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
 * الشكلان اللي اعتمدهما عماد (19 ديسمبر): قوائم مجمّعة (الافتراضي)، ورملي مزخرف. الكحلي انشال.
 * الألوان كلها من Radix Colors الجاهزة (`Palettes.kt`) بدون تعديل باليد، وتقرأها الشاشات من
 * `MaterialTheme.colorScheme` فقط. لا تحط لون باليد.
 */
enum class Look(val key: String, val label: String) {
    Grouped("grouped", "قوائم مجمّعة"), Sand("sand", "رملي مزخرف");

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: Grouped }
}

val LocalLook = staticCompositionLocalOf { Look.Grouped }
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
        surfaceContainerLowest = n[0], surfaceContainerLow = n[1], surfaceContainer = n[2],
        surfaceContainerHigh = n[3], surfaceContainerHighest = n[4], surfaceDim = n[0], surfaceBright = n[4],
    ) else lightColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = n[10], onSecondary = Color.White, secondaryContainer = n[4], onSecondaryContainer = n[11],
        tertiary = a[10], onTertiary = Color.White, tertiaryContainer = a[3], onTertiaryContainer = a[11],
        error = e[8], onError = Color.White, errorContainer = e[2], onErrorContainer = e[10],
        background = n[0], onBackground = n[11], surface = n[0], onSurface = n[11],
        surfaceVariant = n[2], onSurfaceVariant = n[10], outline = n[7], outlineVariant = n[5],
        inverseSurface = n[11], inverseOnSurface = n[1], inversePrimary = a[8],
        surfaceContainerLowest = n[0], surfaceContainerLow = n[1], surfaceContainer = n[2],
        surfaceContainerHigh = n[3], surfaceContainerHighest = n[4], surfaceDim = n[3], surfaceBright = n[0],
    )
}

private val SandLightScheme = scheme(false, Sand, Bronze, Red, primary = Bronze[8], container = Bronze[3], onContainer = Bronze[11])
private val SandDarkScheme = scheme(true, BronzeDark, BronzeDark, RedDark, primary = BronzeDark[8], container = BronzeDark[4], onContainer = BronzeDark[11])

// قوائم مجمّعة: خلفية الرمادي الدرجة 2 والألواح الدرجة 1 (نهاري)، والليلي ألواح أفتح من الخلفية
private val GroupedLightScheme = scheme(false, Slate, Iris, Red, primary = Iris[8], container = Iris[3], onContainer = Iris[11])
    .copy(background = Slate[1], surface = Slate[1], surfaceContainerLow = Slate[0])
private val GroupedDarkScheme = scheme(true, SlateDark, IrisDark, RedDark, primary = IrisDark[8], container = IrisDark[4], onContainer = IrisDark[11])
    .copy(surfaceContainerLow = SlateDark[2])

private fun typography(look: Look): Typography {
    val t = Typography()
    fun body(s: TextStyle) = s.copy(fontFamily = ThmanyahSans)
    // الرملي: العناوين بخط ثمانية سيريف ديسبلاي، والكحلي: كل شي سانس
    fun head(s: TextStyle) = if (look == Look.Sand) s.copy(fontFamily = ThmanyahDisplay, fontWeight = FontWeight.Bold) else body(s)
    return Typography(
        displayLarge = head(t.displayLarge), displayMedium = head(t.displayMedium), displaySmall = head(t.displaySmall),
        headlineLarge = head(t.headlineLarge), headlineMedium = head(t.headlineMedium), headlineSmall = head(t.headlineSmall),
        titleLarge = head(t.titleLarge), titleMedium = head(t.titleMedium), titleSmall = body(t.titleSmall),
        bodyLarge = body(t.bodyLarge), bodyMedium = body(t.bodyMedium), bodySmall = body(t.bodySmall),
        labelLarge = body(t.labelLarge), labelMedium = body(t.labelMedium), labelSmall = body(t.labelSmall),
    )
}

/** نهاري وليلي، وشكل كحلي أو رملي، وكل الشاشات من اليمين لليسار. */
@Composable
fun FamilyTheme(dark: Boolean = isSystemInDarkTheme(), look: Look = Look.Grouped, fontScale: Int = 100, content: @Composable () -> Unit) {
    val base = androidx.compose.ui.platform.LocalDensity.current
    val colors = when (look) {
        Look.Sand -> if (dark) SandDarkScheme else SandLightScheme
        Look.Grouped -> if (dark) GroupedDarkScheme else GroupedLightScheme
    }
    MaterialTheme(colorScheme = colors, typography = typography(look)) {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density, base.fontScale * fontScale / 100f), LocalLayoutDirection provides LayoutDirection.Rtl, LocalLook provides look, LocalDark provides dark, content = content)
    }
}
