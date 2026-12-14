package com.joao.lume.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LumePalette

/**
 * Geometric vector brand mark of LUME V3.1:
 * Faceted translucent crystal play-triangle crossed by a symmetric amber waveform.
 */
@Composable
fun LumeBrandMark(
    modifier: Modifier = Modifier,
    accent: Color = LocalLumeColors.current.accent,
    champagne: Color = LocalLumeColors.current.champagne,
    monochrome: Boolean = false
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val triangle = Path().apply {
            moveTo(w * 0.16f, h * 0.10f)
            lineTo(w * 0.90f, h * 0.50f)
            lineTo(w * 0.16f, h * 0.90f)
            close()
        }

        if (!monochrome) {
            val upperFacet = Path().apply {
                moveTo(w * 0.16f, h * 0.10f)
                lineTo(w * 0.90f, h * 0.50f)
                lineTo(w * 0.44f, h * 0.50f)
                close()
            }
            drawPath(path = triangle, color = accent.copy(alpha = 0.16f))
            drawPath(path = upperFacet, color = champagne.copy(alpha = 0.14f))
        }

        drawPath(
            path = triangle,
            color = if (monochrome) accent else champagne.copy(alpha = 0.92f),
            style = Stroke(
                width = (w * 0.085f).coerceAtLeast(1.2.dp.toPx()),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Symmetric waveform bars inside the crystal mark
        val xs = floatArrayOf(0.31f, 0.41f, 0.51f, 0.61f)
        val hs = floatArrayOf(0.22f, 0.44f, 0.34f, 0.18f)
        val strokeW = (w * 0.075f).coerceAtLeast(1.1.dp.toPx())
        for (i in xs.indices) {
            val barH = h * hs[i]
            val barColor = when {
                monochrome -> accent
                i == 1 -> LumePalette.AmberBright
                else -> accent
            }
            drawLine(
                color = barColor,
                start = Offset(w * xs[i], (h - barH) / 2f),
                end = Offset(w * xs[i], (h + barH) / 2f),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * LUME wordmark lockup (`symbol + LUME` with optional compact `PLAYER` descriptor).
 */
@Composable
fun LumeWordmark(
    modifier: Modifier = Modifier,
    showPlayerLabel: Boolean = false,
    iconSize: Dp = 18.dp
) {
    val colors = LocalLumeColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        LumeBrandMark(
            modifier = Modifier.size(iconSize),
            accent = colors.accent,
            champagne = colors.champagne
        )
        Text(
            text = if (showPlayerLabel) "LUME PLAYER" else "LUME",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.0.sp,
            color = colors.accent
        )
    }
}

/**
 * Proprietary Lume artwork placeholder (replaces generic music-note icon when cover art is missing).
 */
@Composable
fun LumeArtworkPlaceholder(
    shape: Shape,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalLumeColors.current
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colors.surfaceRaised,
                        colors.surface
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        LumeBrandMark(
            modifier = Modifier.size(iconSize),
            accent = colors.textMuted.copy(alpha = 0.7f),
            champagne = colors.textSecondary.copy(alpha = 0.5f)
        )
    }
}
