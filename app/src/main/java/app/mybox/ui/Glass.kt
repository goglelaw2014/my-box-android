package app.mybox.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Reactive global glassmorphism settings (mirrored from [MainViewModel] / [Store]). */
object GlassStyle {
    var enabled by mutableStateOf(true)
    var blurDp by mutableFloatStateOf(18f)
    var alpha by mutableFloatStateOf(0.26f)
}

/**
 * Ambient gradient-orb backdrop that gives frosted-glass cards depth and color refraction.
 * The blur modifier is applied only to the background orbs so foreground text remains razor-sharp.
 */
@Composable
fun GlassBackdrop(
    bg: Color,
    accent: Color,
    good: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.fillMaxSize().background(bg)) {
        if (GlassStyle.enabled) {
            val blurMod = if (GlassStyle.blurDp > 0.5f) {
                Modifier.fillMaxSize().blur(GlassStyle.blurDp.dp)
            } else {
                Modifier.fillMaxSize()
            }
            Canvas(blurMod) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.34f), Color.Transparent),
                        center = Offset(w * 0.15f, h * 0.12f),
                        radius = w * 0.65f,
                    ),
                    center = Offset(w * 0.15f, h * 0.12f),
                    radius = w * 0.65f,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(good.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(w * 0.88f, h * 0.48f),
                        radius = w * 0.60f,
                    ),
                    center = Offset(w * 0.88f, h * 0.48f),
                    radius = w * 0.60f,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(w * 0.35f, h * 0.88f),
                        radius = w * 0.55f,
                    ),
                    center = Offset(w * 0.35f, h * 0.88f),
                    radius = w * 0.55f,
                )
            }
        }
        content()
    }
}

/** Frosted-glass surface modifier with configurable transparency and specular border. */
fun Modifier.glassCard(
    shape: Shape = RoundedCornerShape(16.dp),
    tint: Color,
    selected: Boolean = false,
    accent: Color = tint,
): Modifier {
    if (!GlassStyle.enabled) {
        return clip(shape).background(if (selected) accent.copy(alpha = 0.18f) else tint)
    }
    val baseAlpha = GlassStyle.alpha.coerceIn(0.08f, 0.85f)
    val topAlpha = (baseAlpha + 0.10f).coerceAtMost(0.92f)
    val fillBrush = if (selected) {
        Brush.verticalGradient(
            listOf(
                accent.copy(alpha = (topAlpha * 0.65f).coerceIn(0.14f, 0.45f)),
                tint.copy(alpha = baseAlpha),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                tint.copy(alpha = topAlpha),
                tint.copy(alpha = baseAlpha),
            ),
        )
    }
    val borderBrush = if (selected) {
        Brush.verticalGradient(
            listOf(accent.copy(alpha = 0.80f), accent.copy(alpha = 0.28f)),
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f)),
        )
    }
    return this
        .clip(shape)
        .background(fillBrush)
        .border(1.dp, borderBrush, shape)
}
