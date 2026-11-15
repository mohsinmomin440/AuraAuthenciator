package com.mohsinmomin440.auraauth.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohsinmomin440.auraauth.ui.theme.GlassPalette

/**
 * Small countdown ring with the remaining seconds centered inside — one per account
 * card (the "countdown arc").
 */
@Composable
fun SecondsRing(
    secondsRemaining: Long,
    fractionElapsed: Float,
    palette: GlassPalette,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 34.dp,
    textSize: TextUnit = 11.sp,
) {
    Box(
        modifier = modifier.size(sizeDp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(sizeDp)) {
            val stroke = 2.4.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            // Track
            drawArc(
                color = Color.White.copy(alpha = 0.14f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            // Elapsed arc
            val sweep = (fractionElapsed.coerceIn(0f, 1f)) * 360f
            if (sweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(palette.accentSoft, palette.accent, palette.accentSoft),
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = secondsRemaining.toString(),
            color = if (secondsRemaining <= 5L) palette.accentSoft else GlassColors.secondaryText,
            fontSize = textSize,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * Gradient circular avatar with the first letter of the issuer (Apple-style app icon).
 */
@Composable
fun GradientIconCircle(
    letter: String,
    palette: GlassPalette,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 46.dp,
    fontSize: TextUnit = 19.sp,
) {
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.accent, palette.secondary),
                    start = Offset(0f, 0f),
                    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * The large header ring in the top bar: shows seconds left in the 30s cycle with a
 * smooth sweep.
 */
@Composable
fun HeaderProgressRing(
    secondsRemaining: Long,
    fractionElapsed: Float,
    palette: GlassPalette,
    modifier: Modifier = Modifier,
) {
    SecondsRing(
        secondsRemaining = secondsRemaining,
        fractionElapsed = fractionElapsed,
        palette = palette,
        modifier = modifier,
        sizeDp = 34.dp,
        textSize = 11.sp,
    )
}
