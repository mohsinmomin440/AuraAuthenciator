package com.mohsinmomin440.auraauth.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.withFrameNanos
import com.mohsinmomin440.auraauth.ui.theme.GlassPalette
import kotlinx.coroutines.isActive
import kotlin.math.sin

/**
 * The "iOS wallpaper" backdrop: slow-moving ambient gradient blobs (blue / purple /
 * pink / teal) drifting on gentle Lissajous paths over a near-black base.
 *
 * Implementation notes:
 *  - Radial-gradient fills with alpha falloff read as soft-focus glow without paying
 *    for a real Gaussian blur every frame (heavy BlurMaskFilter at 60fps would burn
 *    battery on every phone, not just low-end ones).
 *  - The frame clock drives a single float state; only the Canvas redraws.
 */
@Composable
fun AmbientBackground(
    palette: GlassPalette,
    modifier: Modifier = Modifier,
) {
    var frameNanos by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { nanos -> frameNanos = nanos }
        }
    }

    Box(modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(Color(0xFF05060B))

            val w = size.width
            val h = size.height
            val t = frameNanos / 1_000_000_000.0

            data class Blob(
                val color: Color,
                val baseX: Float,
                val baseY: Float,
                val rangeX: Float,
                val rangeY: Float,
                val speed: Double,
                val phase: Double,
                val radiusFactor: Float,
                val alpha: Float,
            )

            val blobs = listOf(
                Blob(palette.accent, 0.22f, 0.24f, 0.14f, 0.11f, 0.053, 0.0, 0.62f, 0.34f),
                Blob(palette.secondary, 0.78f, 0.20f, 0.16f, 0.13f, 0.041, 1.7, 0.58f, 0.28f),
                Blob(palette.tertiary, 0.16f, 0.74f, 0.13f, 0.10f, 0.047, 3.1, 0.55f, 0.26f),
                Blob(Color(0xFFE75A9C), 0.82f, 0.78f, 0.15f, 0.12f, 0.037, 4.4, 0.60f, 0.22f),
                Blob(palette.accentDeep, 0.50f, 0.50f, 0.20f, 0.16f, 0.029, 2.2, 0.80f, 0.20f),
            )

            for (blob in blobs) {
                val cx = (blob.baseX + blob.rangeX * sin(t * blob.speed + blob.phase).toFloat()) * w
                val cy = (blob.baseY + blob.rangeY * sin(t * blob.speed * 0.8 + blob.phase * 1.35).toFloat()) * h
                val radius = blob.radiusFactor * maxOf(w, h)
                val brush = Brush.radialGradient(
                    colors = listOf(
                        blob.color.copy(alpha = blob.alpha),
                        blob.color.copy(alpha = blob.alpha * 0.55f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = radius,
                )
                drawCircle(brush = brush, radius = radius, center = Offset(cx, cy))
            }

            // Vertical readability scrim: slightly darker at the very top and bottom.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF05060B).copy(alpha = 0.55f),
                        Color.Transparent,
                        Color.Transparent,
                        Color(0xFF05060B).copy(alpha = 0.65f),
                    ),
                    startY = 0f,
                    endY = h,
                ),
            )
        }
    }
}
