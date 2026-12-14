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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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
 * Follows the 60-30-10 AMOLED ratio: deep pure black base (60%), soft drifting ambient blobs
 * derived from the cover (30%), and subtle accent illumination behind the artwork (10%).
 * Freezes motion cleanly when system reduced-motion is enabled.
 */
@Composable
fun DynamicMeshBackground(
    palette: DynamicArtworkPalette,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val phase = if (reducedMotion || !isPlaying) {
        0.25f
    } else {
        val transition = rememberInfiniteTransition(label = "meshDrift")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "meshPhase"
        )
        value
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val width = size.width
                val height = size.height
                val baseGradient = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to palette.ambientDeep,
                        0.52f to LumePalette.PureBlack.copy(alpha = 0.94f),
                        1.0f to LumePalette.PureBlack
                    )
                )

                onDrawBehind {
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

                    // Subtle 10% accent halo near the artwork focal point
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
            }
    )
}
