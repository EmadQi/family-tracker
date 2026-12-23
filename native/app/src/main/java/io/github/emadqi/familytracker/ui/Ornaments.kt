package io.github.emadqi.familytracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// زخارف الشكل الرملي: نجمة هندسية في الترويسة، مثلثات نجدية، وإطار مزدوج بمعيّنات في الزوايا.
// ألوانها درجات Radix (برونزي) من `Palettes.kt`.

private val SandHeaderLight get() = Bronze[11]
private val SandHeaderDark get() = BronzeDark[2]

/** شكل الأزرار الصغيرة (الخيارات): الرملي بزوايا مقطوعة. */
@Composable
fun chipShape(): Shape = when (LocalLook.current) {
    Look.Sand -> CutCornerShape(8.dp)
    Look.Grouped -> RoundedCornerShape(8.dp)
    else -> RoundedCornerShape(8.dp)
}

@Composable
fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
)

/** بطاقة القسم: الكحلي إطار رفيع، والرملي إطار مزدوج بمعيّنات. */
@Composable
fun FamilyCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    if (LocalLook.current == Look.Sand) {
        val line = c.outline
        val accent = c.primary
        Column(
            modifier
                .background(c.surfaceContainerLow)
                .drawBehind {
                    val w = size.width; val h = size.height
                    drawRect(line, Offset(0f, 0f), Size(w, h), style = Stroke(1.dp.toPx()))
                    val i = 5.dp.toPx()
                    drawRect(line, Offset(i, i), Size(w - 2 * i, h - 2 * i), style = Stroke(1.dp.toPx()))
                    val d = 5.dp.toPx()
                    listOf(0f to 0f, w to 0f, 0f to h, w to h).forEach { (x, y) ->
                        val p = Path().apply { moveTo(x, y - d); lineTo(x + d, y); lineTo(x, y + d); lineTo(x - d, y); close() }
                        drawPath(p, accent)
                    }
                }
                .padding(6.dp),
            content = content,
        )
    } else if (LocalLook.current == Look.Grouped) {
        Card(
            colors = CardDefaults.cardColors(containerColor = c.surfaceContainerLow),
            shape = RoundedCornerShape(14.dp),
            modifier = modifier,
            content = content,
        )
    } else {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = BorderStroke(1.dp, c.outlineVariant),
            shape = RoundedCornerShape(12.dp),
            modifier = modifier,
            content = content,
        )
    }
}

/** ترويسة التطبيق: الكحلي عنوان بسيط، والرملي ترويسة بنقش نجمة ومثلثات نجدية تحتها. */
@Composable
fun AppHeader() {
    val look = LocalLook.current
    if (look != Look.Sand) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(64.dp), contentAlignment = Alignment.Center) {
            Text("سجل العائلة", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onBackground)
        }
    } else {
        val bg = if (LocalDark.current) SandHeaderDark else SandHeaderLight
        val star = Bronze[7].copy(alpha = 0.45f)
        val title = Bronze[1]
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier.fillMaxWidth().background(bg)
                    .clipToBounds() // آخر صف من النجوم أطول من الترويسة، وبدون القص ينزل فوق المحتوى
                    .drawBehind {
                        val t = 44.dp.toPx()
                        var y = 0f
                        while (y < size.height) {
                            var x = 0f
                            while (x < size.width) {
                                val s = Stroke(1.dp.toPx())
                                val a = 13.dp.toPx(); val cx = x + t / 2; val cy = y + t / 2
                                drawRect(star, Offset(cx - a, cy - a), Size(2 * a, 2 * a), style = s)
                                rotate(45f, Offset(cx, cy)) { drawRect(star, Offset(cx - a, cy - a), Size(2 * a, 2 * a), style = s) }
                                drawCircle(star, 4.dp.toPx(), Offset(cx, cy), style = s)
                                x += t
                            }
                            y += t
                        }
                    }
                    .windowInsetsPadding(WindowInsets.statusBars).height(72.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("سجل العائلة", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = title)
            }
            // شريط المثلثات النجدية تحت الترويسة
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                val w = 14.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    val p = Path().apply { moveTo(x, 0f); lineTo(x + w, 0f); lineTo(x + w / 2, size.height); close() }
                    drawPath(p, bg)
                    x += w
                }
            }
        }
    }
}
