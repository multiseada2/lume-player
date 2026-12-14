package com.joao.lume.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import com.joao.lume.data.settings.GlassQuality
import com.joao.lume.ui.theme.DynamicArtworkPalette
import com.joao.lume.ui.theme.LocalGlassQuality
import com.joao.lume.ui.theme.LocalReducedMotion
import com.joao.lume.ui.theme.LumePalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen animated mesh gradient synchronized with the active album cover palette.
 * V3.2 perf optimization:
 * - Prebuilds radial orb [Brush]es once in [drawWithCache] and moves them via [translate],
 *   causing ZERO per-frame Brush allocations and ZERO per-frame recompositions.
 * - Adapts automatically to [LocalGlassQuality]: LITE renders static ambient gradient only,
 *   BALANCED renders static orbs, FULL enables gentle drift while playing.
 */
@Composable
fun DynamicMeshBackground(
    palette: DynamicArtworkPalette,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val glassQuality = LocalGlassQuality.current
    val animateDrift = glassQuality == GlassQuality.FULL && isPlaying && !reducedMotion

    val phaseState: State<Float> = if (!animateDrift) {
        remember { mutableFloatStateOf(0.25f) }
    } else {
        val transition = rememberInfiniteTransition(label = "meshDrift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "meshPhase"
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val width = size.width.coerceAtLeast(1f)
                val height = size.height.coerceAtLeast(1f)

                val baseGradient = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to palette.ambientDeep,
                        0.52f to LumePalette.PureBlack.copy(alpha = 0.94f),
                        1.0f to LumePalette.PureBlack
                    )
                )

                val orb1Radius = width * 0.95f
                val orb2Radius = width * 0.88f
                val accentRadius = width * 0.68f

                val orb1Brush = Brush.radialGradient(
                    colors = listOf(
                        palette.ambientPrimary.copy(alpha = 0.72f),
                        palette.ambientPrimary.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = orb1Radius
                )
                val orb2Brush = Brush.radialGradient(
                    colors = listOf(
                        palette.ambientSecondary.copy(alpha = 0.62f),
                        palette.ambientSecondary.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = orb2Radius
                )
                val accentBrush = Brush.radialGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = accentRadius
                )

                onDrawBehind {
                    drawRect(color = LumePalette.PureBlack)
                    drawRect(brush = baseGradient)

                    if (glassQuality == GlassQuality.LITE) return@onDrawBehind

                    val phase = phaseState.value
                    val orb1X = width * (0.30f + 0.16f * cos(phase))
                    val orb1Y = height * (0.24f + 0.08f * sin(phase * 0.8f))
                    translate(left = orb1X, top = orb1Y) {
                        drawCircle(brush = orb1Brush, center = Offset.Zero, radius = orb1Radius)
                    }

                    val orb2X = width * (0.74f + 0.14f * sin(phase * 0.7f))
                    val orb2Y = height * (0.44f + 0.10f * cos(phase * 0.9f))
                    translate(left = orb2X, top = orb2Y) {
                        drawCircle(brush = orb2Brush, center = Offset.Zero, radius = orb2Radius)
                    }

                    val accentX = width * (0.50f + 0.08f * sin(phase))
                    val accentY = height * 0.30f
                    translate(left = accentX, top = accentY) {
                        drawCircle(brush = accentBrush, center = Offset.Zero, radius = accentRadius)
                    }
                }
            }
    )
}
