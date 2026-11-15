package com.mohsinmomin440.auraauth.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ---------------------------------------------------------------------------
// Palette constants for the glass material itself (independent of accent theme).
// ---------------------------------------------------------------------------

object GlassColors {
    val panelTop = Color.White.copy(alpha = 0.13f)     // 12% white fill (top half)
    val panelBottom = Color.White.copy(alpha = 0.07f)
    val borderStrong = Color.White.copy(alpha = 0.25f) // 1dp border, 25% white
    val borderSoft = Color.White.copy(alpha = 0.10f)
    val highlight = Color.White.copy(alpha = 0.16f)    // inner top highlight
    val primaryText = Color.White
    val secondaryText = Color.White.copy(alpha = 0.60f) // white 60% secondary text
    val tertiaryText = Color.White.copy(alpha = 0.40f)
    val scrim = Color.Black.copy(alpha = 0.55f)
    val destructive = Color(0xFFFF453A)                // iOS red
}

/** The corner radius every glass panel uses. */
val GlassRadius = 28.dp

/**
 * Frosted-glass panel — the core surface the whole app is built from:
 *  - 12% white translucent fill with a vertical falloff (top brighter),
 *  - 1dp white-25% border,
 *  - inner top highlight,
 *  - soft shadow,
 *  - 28dp corner radius.
 *
 * The "frosted blur" read comes from the blurred ambient backdrop showing through the
 * translucent fill. A real-time backdrop blur (RenderEffect) is deliberately not used:
 * it needs API 31+ and would double GPU cost at 60fps for marginal visual gain.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = GlassRadius,
    tint: Color = Color.White,
    fillTopAlpha: Float = 0.13f,
    fillBottomAlpha: Float = 0.07f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .shadow(
                elevation = 16.dp,
                shape = shape,
                clip = false,
                ambientColor = Color(0x46000000),
                spotColor = Color(0x5A000000),
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        tint.copy(alpha = fillTopAlpha),
                        tint.copy(alpha = fillBottomAlpha),
                    )
                )
            )
            .drawBehind {
                drawGlassStrokes(cornerRadius)
            }
    ) {
        // Inner top highlight.
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                GlassColors.highlight,
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = size.height * 0.45f,
                        )
                    )
                }
        )
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/** Border stroke + nothing else; shared by panels that need the same edge treatment. */
private fun DrawScope.drawGlassStrokes(cornerRadius: Dp) {
    val stroke = 1.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(GlassColors.borderStrong, GlassColors.borderSoft),
            startY = 0f,
            endY = size.height,
        ),
        topLeft = Offset(stroke / 2f, stroke / 2f),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
        style = Stroke(width = stroke),
    )
}

/**
 * A reusable border stroke modifier for custom glass surfaces (sheets, dock, etc.)
 * that assemble their own fill.
 */
fun Modifier.glassBorder(cornerRadius: Dp): Modifier = this.drawBehind {
    drawGlassStrokes(cornerRadius)
}

/** Pill-shaped border stroke with a custom color (buttons, toasts, inputs). */
fun Modifier.glassBorderOutlined(color: Color): Modifier = this.drawBehind {
    val stroke = 1.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2f, stroke / 2f),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
        style = Stroke(width = stroke),
    )
}
