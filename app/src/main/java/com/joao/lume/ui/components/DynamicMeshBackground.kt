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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.joao.lume.ui.theme.DynamicArtworkPalette
import com.joao.lume.ui.theme.LocalReducedMotion
import com.joao.lume.ui.theme.LumePalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen animated mesh gradient synchronized with the active album cover palette.
 * V2 perf optimization: reads animated [phaseState] ONLY inside [drawBehind] so this
 * composable causes ZERO per-frame recompositions while still drifting smoothly at 60-120fps.
 */
@Composable
fun DynamicMeshBackground(
    palette: DynamicArtworkPalette,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val phaseState: State<Float> = if (reducedMotion || !isPlaying) {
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

    val baseGradient = remember(palette.ambientDeep) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to palette.ambientDeep,
                0.52f to LumePalette.PureBlack.copy(alpha = 0.94f),
                1.0f to LumePalette.PureBlack
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val width = size.width
                val height = size.height
                val phase = phaseState.value

                drawRect(color = LumePalette.PureBlack)
                drawRect(brush = baseGradient)

                val orb1Center = Offset(
                    x = width * (0.30f + 0.16f * cos(phase)),
                    y = height * (0.24f + 0.08f * sin(phase * 0.8f))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.ambientPrimary.copy(alpha = 0.72f),
                            palette.ambientPrimary.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = orb1Center,
                        radius = width * 0.95f
                    ),
                    center = orb1Center,
                    radius = width * 0.95f
                )

                val orb2Center = Offset(
                    x = width * (0.74f + 0.14f * sin(phase * 0.7f)),
                    y = height * (0.44f + 0.10f * cos(phase * 0.9f))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.ambientSecondary.copy(alpha = 0.62f),
                            palette.ambientSecondary.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = orb2Center,
                        radius = width * 0.88f
                    ),
                    center = orb2Center,
                    radius = width * 0.88f
                )

                val accentCenter = Offset(
                    x = width * (0.50f + 0.08f * sin(phase)),
                    y = height * 0.30f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.accent.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = accentCenter,
                        radius = width * 0.68f
                    ),
                    center = accentCenter,
                    radius = width * 0.68f
                )
            }
    )
}
