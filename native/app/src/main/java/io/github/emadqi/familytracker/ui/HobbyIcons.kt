package io.github.emadqi.familytracker.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.emadqi.familytracker.R

/**
 * إيموجي الهوايات الجاهزة من Microsoft Fluent Emoji (رخصة MIT، النسخة الملوّنة، صور PNG في `drawable-nodpi`).
 * نفس الشكل على كل الجوالات. أي هواية أضافها المستخدم بإيموجي ثاني تبقى بإيموجي النظام.
 */
private val HOBBY_ICONS = mapOf(
    "⚽" to R.drawable.hobby_soccer, "🏊" to R.drawable.hobby_swim, "🚴" to R.drawable.hobby_bike, "🏃" to R.drawable.hobby_run,
    "📚" to R.drawable.hobby_books, "🎨" to R.drawable.hobby_art, "🎮" to R.drawable.hobby_game, "🧩" to R.drawable.hobby_puzzle,
    "🎵" to R.drawable.hobby_music, "🍳" to R.drawable.hobby_cook, "🌱" to R.drawable.hobby_plant, "📖" to R.drawable.hobby_quran,
    "🧸" to R.drawable.hobby_toy,
)

/** (الصورة، الاسم بدون الإيموجي) لو للهواية صورة جاهزة. */
fun hobbyIcon(option: String): Pair<Int, String>? {
    val head = option.substringBefore(' ').replace("\uFE0F", "")
    val res = HOBBY_ICONS[head] ?: return null
    return res to option.substringAfter(' ').trim()
}

/** هواية: صورة Fluent ثم الاسم. للقارئ الصوتي والاختبارات يبقى النص الأصلي كامل (مع الإيموجي). */
@Composable
fun HobbyLabel(option: String, style: TextStyle = LocalTextStyle.current, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    val icon = hobbyIcon(option)
    if (icon == null) {
        Text(option, style = style, modifier = modifier)
    } else {
        Row(modifier.clearAndSetSemantics { text = AnnotatedString(option) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(icon.first), contentDescription = null, modifier = Modifier.size(size))
            Text(icon.second, style = style)
        }
    }
}
