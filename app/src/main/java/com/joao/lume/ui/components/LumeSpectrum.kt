package com.joao.lume.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joao.lume.data.settings.SpectrumStyle
import com.joao.lume.playback.AudioSpectrumEngine
import com.joao.lume.playback.SpectrumSignalSource
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalLumeSettings
import com.joao.lume.ui.theme.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * Global, reusable, zero-recomposition-loop Spectrum visualizer for Lume 3.1.
 *
 * - Supports 4 modes: BARS, WAVEFORM, DOTS, OFF.
 * - Driven by [AudioSpectrumEngine] real Media3 FFT bands when available, or smooth estimated
 *   ambient waves strictly tied to [isPlaying] (completely still when paused or reducedMotion).
 * - Automatically registers/unregisters UI consumer lifecycle so Visualizer pauses when off-screen.
 */
@Composable
fun LumeSpectrum(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    styleOverride: SpectrumStyle? = null,
    heightOverride: Dp? = null,
    intensityOverride: Float? = null,
    accentOverride: Color? = null,
    allowRealAudioCapture: Boolean = true,
    isVisible: Boolean = true
) {
    val settings = LocalLumeSettings.current
    val colors = LocalLumeColors.current
    val reducedMotion = LocalReducedMotion.current

    val style = styleOverride ?: if (settings.spectrumEnabled) settings.spectrumStyle else SpectrumStyle.OFF
    if (style == SpectrumStyle.OFF) return

    val height = heightOverride ?: settings.spectrumHeightDp.coerceIn(16, 48).dp
    val intensity = (intensityOverride ?: settings.spectrumIntensity).coerceIn(0.25f, 1.0f)
    val accent = accentOverride ?: colors.accent
    val activePlayback = isPlaying && isVisible

    if (allowRealAudioCapture && activePlayback && !reducedMotion) {
        DisposableEffect(Unit) {
            AudioSpectrumEngine.registerUiConsumer()
            onDispose { AudioSpectrumEngine.unregisterUiConsumer() }
        }
    }

    val signalSourceState = AudioSpectrumEngine.signalSource.collectAsStateWithLifecycle()
    val realBandsState = AudioSpectrumEngine.bands.collectAsStateWithLifecycle()
    val waveformPath = remember { Path() }

    val phaseState: State<Float> = if (reducedMotion || !activePlayback) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        val transition = rememberInfiniteTransition(label = "lumeSpectrumPhase")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "spectrumPhase"
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val count = AudioSpectrumEngine.BAND_COUNT
        val maxH = size.height
        val minH = (maxH * 0.14f).coerceAtLeast(2.dp.toPx())
        val phase = phaseState.value
        val useReal = allowRealAudioCapture &&
            activePlayback &&
            signalSourceState.value == SpectrumSignalSource.REAL_LOCAL_VISUALIZER
        val realBands = realBandsState.value

        fun bandLevel(index: Int): Float {
            if (!activePlayback) return 0.14f
            if (useReal && index < realBands.size) {
                return (0.14f + realBands[index] * intensity).coerceIn(0.14f, 1f)
            }
            if (reducedMotion) return 0.35f * intensity
            val norm = (index + 1).toFloat() / (count + 1).toFloat()
            val envelope = 0.30f + 0.70f * sin(norm * PI.toFloat())
            val w1 = sin(phase + index * 0.58f)
            val w2 = sin(phase * 1.65f - index * 0.37f)
            val wave = ((w1 * 0.58f + w2 * 0.42f + 1f) * 0.5f)
            return (0.14f + envelope * wave * intensity).coerceIn(0.14f, 1f)
        }

        when (style) {
            SpectrumStyle.BARS -> {
                val barWidth = 2.2.dp.toPx()
                val spacing = if (count > 1) (size.width - count * barWidth) / (count - 1) else 0f
                for (i in 0 until count) {
                    val lvl = bandLevel(i)
                    val h = (minH + (maxH - minH) * lvl).coerceIn(minH, maxH)
                    val x = i * (barWidth + spacing)
                    val y = (maxH - h) / 2f
                    val alpha = if (activePlayback) (0.30f + 0.70f * lvl) else 0.24f
                    drawRoundRect(
                        color = accent.copy(alpha = alpha),
                        topLeft = Offset(x, y),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth, barWidth)
                    )
                }
            }

            SpectrumStyle.WAVEFORM -> {
                waveformPath.rewind()
                val stepX = size.width / (count - 1).coerceAtLeast(1)
                val midY = maxH / 2f
                for (i in 0 until count) {
                    val lvl = bandLevel(i)
                    val sign = if (i % 2 == 0) 1f else -1f
                    val amp = (maxH * 0.44f) * lvl * sign
                    val x = i * stepX
                    val y = midY + amp
                    if (i == 0) {
                        waveformPath.moveTo(x, y)
                    } else {
                        val prevX = (i - 1) * stepX
                        val cx = (prevX + x) / 2f
                        waveformPath.quadraticTo(cx, midY + amp * 0.6f, x, y)
                    }
                }
                drawPath(
                    path = waveformPath,
                    color = accent.copy(alpha = if (activePlayback) 0.88f else 0.32f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            SpectrumStyle.DOTS -> {
                val spacing = size.width / (count - 1).coerceAtLeast(1)
                val baseRadius = 1.8.dp.toPx()
                for (i in 0 until count) {
                    val lvl = bandLevel(i)
                    val x = i * spacing
                    val radius = baseRadius + baseRadius * 1.15f * lvl
                    val offsetY = (maxH * 0.32f) * (lvl - 0.4f) * (if (i % 2 == 0) -1f else 1f)
                    drawCircle(
                        color = accent.copy(alpha = if (activePlayback) (0.30f + 0.70f * lvl) else 0.26f),
                        radius = radius,
                        center = Offset(x, (maxH / 2f) + offsetY)
                    )
                }
            }

            SpectrumStyle.OFF -> Unit
        }
    }
}
