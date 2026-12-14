package com.joao.lume.ui.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.ui.draw.drawWithCache
import com.joao.lume.data.settings.GlassQuality
import com.joao.lume.ui.theme.LocalGlassQuality
import com.joao.lume.ui.theme.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.sin

object ObsidianColors {
    val DeepBackdrop = Color(0xFF070708)
    val ContainerSurface = Color(0xFF0B0B0D)
    val CardMatte = Color(0xFF131316)
    val IconCircle = Color(0xFF1C1C21)
    val BorderSubtle = Color(0x0FFFFFFF) // white/6%
    val BorderPill = Color(0x12FFFFFF)   // white/7%
    val BorderGlass = Color(0x33FFFFFF)  // white/20%
    val GlassSurface = Color(0x1FFFFFFF) // white/12%
    val TextMuted = Color(0x73FFFFFF)    // white/45%
    val TextHigh = Color(0xF2FFFFFF)     // white/95%
}

/**
 * Android 13+ AGSL vertical fluted-glass refraction shader:
 * Simulates optical vertical cylindrical ribs (18px period) with subtle horizontal lens displacement
 * and specular highlight/shadow ridges matching the Fluted Glass reference.
 */
private const val FLUTED_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;

half4 main(float2 fragCoord) {
    float period = max(resolution.x / 22.0, 26.0);
    float phase = fract(fragCoord.x / period);
    // Cylindrical lens horizontal refraction offset
    float refractOffset = (phase - 0.5) * period * 0.42;
    float2 sampleCoord = float2(clamp(fragCoord.x + refractOffset, 0.0, resolution.x - 1.0), fragCoord.y);
    half4 color = content.eval(sampleCoord);

    // Specular ridge highlight & trough shadow
    float ridge = smoothstep(0.0, 0.22, phase) * (1.0 - smoothstep(0.22, 0.52, phase));
    float shadow = smoothstep(0.50, 0.88, phase);
    color.rgb += half3(0.095) * ridge;
    color.rgb *= (1.0 - 0.34 * shadow);
    return color;
}
"""

/**
 * Hero artwork surface with real vertical Fluted Glass refraction (AGSL on API 33+,
 * blur + repeating vertical rib gradient on API 29-32) and seamless bottom fade into #0B0B0D.
 */
@Composable
fun FlutedGlassArtworkHero(
    artworkModel: Any?,
    artistName: String,
    albumName: String,
    badgeLabel: String = "HI-RES",
    accentTint: Color = Color(0xFF2B2420),
    modifier: Modifier = Modifier,
    topOverlay: (@Composable BoxScope.() -> Unit)? = null
) {
    val glassQuality = LocalGlassQuality.current
    val flutedShader = remember(glassQuality) {
        if (glassQuality == GlassQuality.FULL && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            RuntimeShader(FLUTED_GLASS_AGSL)
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianColors.ContainerSurface)
    ) {
        // Underlying artwork (blurred + AGSL fluted refraction on API 33+ FULL; lighter on BALANCED; clean on LITE)
        val flutedModifier = when {
            flutedShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                Modifier
                    .fillMaxSize()
                    .blur(radius = 8.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                    .graphicsLayer {
                        flutedShader.setFloatUniform(
                            "resolution",
                            size.width.coerceAtLeast(1f),
                            size.height.coerceAtLeast(1f)
                        )
                        renderEffect = RenderEffect.createRuntimeShaderEffect(flutedShader, "content")
                            .asComposeRenderEffect()
                    }
            }
            glassQuality == GlassQuality.BALANCED -> {
                Modifier
                    .fillMaxSize()
                    .blur(radius = 8.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
            }
            else -> {
                Modifier.fillMaxSize()
            }
        }

        if (artworkModel != null) {
            AsyncImage(
                model = artworkModel,
                contentDescription = albumName,
                contentScale = ContentScale.Crop,
                modifier = flutedModifier
            )
        } else {
            Box(
                modifier = flutedModifier.background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentTint.copy(alpha = 0.85f),
                            Color(0xFF1A191D),
                            ObsidianColors.ContainerSurface
                        )
                    )
                )
            )
        }

        // Repeating vertical fluted-glass optical ribs overlay (cached once per layout size)
        if (glassQuality != GlassQuality.LITE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val ribWidthPx = 18.dp.toPx().coerceAtLeast(1f)
                        val ribCount = ((size.width / ribWidthPx).toInt() + 1).coerceAtMost(64)
                        val ribBrushes = List(ribCount) { idx ->
                            val x = idx * ribWidthPx
                            x to Brush.horizontalGradient(
                                0.0f to Color.White.copy(alpha = 0.09f),
                                0.33f to Color.Black.copy(alpha = 0.38f),
                                0.66f to Color.White.copy(alpha = 0.05f),
                                1.0f to Color.Black.copy(alpha = 0.50f),
                                startX = x,
                                endX = x + ribWidthPx
                            )
                        }
                        onDrawBehind {
                            ribBrushes.forEach { (x, brush) ->
                                drawRect(
                                    brush = brush,
                                    topLeft = Offset(x, 0f),
                                    size = Size(ribWidthPx, size.height)
                                )
                            }
                        }
                    }
            )
        }

        // Seamless bottom fade gradient into #0B0B0D
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.15f),
                            0.45f to Color.Transparent,
                            1.0f to ObsidianColors.ContainerSurface
                        )
                    )
                )
        )

        // Floating Glassmorphism Artist/Album Card (top-right)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 16.dp)
                .widthIn(min = 175.dp, max = 240.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ObsidianColors.GlassSurface)
                .border(1.dp, ObsidianColors.BorderGlass, RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = artistName.ifBlank { "Lume Audio" },
                        fontSize = 22.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Light,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = badgeLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.8.sp,
                        color = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = albumName.ifBlank { "Obsidian Matte Edition" },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (topOverlay != null) {
            topOverlay()
        }
    }
}

/**
 * Obsidian Matte card (`#131316`, `border white/6%`, `rounded-[28px]`) with optional subtle
 * ambient glow extracted from the active artwork color.
 */
@Composable
fun ObsidianMatteCard(
    modifier: Modifier = Modifier,
    ambientGlowColor: Color = Color.Transparent,
    cornerRadius: Dp = 28.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(ObsidianColors.CardMatte)
            .then(
                if (ambientGlowColor != Color.Transparent) {
                    Modifier.background(
                        Brush.radialGradient(
                            colors = listOf(
                                ambientGlowColor.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            radius = 520f
                        )
                    )
                } else {
                    Modifier
                }
            )
            .border(1.dp, ObsidianColors.BorderSubtle, shape),
        content = content
    )
}

/**
 * Bottom playback capsule (`h-14 rounded-full bg-[#131316] border-white/[0.07]`):
 * Exact left-to-right order:
 * 1. `<` Previous Track
 * 2. Left 12 ultra-thin 1.5dp white animated spectrum bars (60fps, zero recomposition via Canvas)
 * 3. Centered current track title (`max 150.dp`, truncated)
 * 4. Right 12 symmetric ultra-thin spectrum bars
 * 5. `>` Next Track
 */
@Composable
fun ObsidianSpectrumPill(
    trackTitle: String,
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClickTitle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val phaseState: State<Float> = if (reducedMotion || !isPlaying) {
        remember { mutableFloatStateOf(0.8f) }
    } else {
        val transition = rememberInfiniteTransition(label = "spectrum60fps")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "spectrumPhase"
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(CircleShape)
            .background(ObsidianColors.CardMatte)
            .border(1.dp, ObsidianColors.BorderPill, CircleShape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onPrevious, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Faixa anterior",
                tint = ObsidianColors.TextHigh,
                modifier = Modifier.size(20.dp)
            )
        }

        SpectrumBars12(
            phaseState = phaseState,
            isPlaying = isPlaying,
            mirrored = false,
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
        )

        Spacer(Modifier.width(8.dp))

        Text(
            text = trackTitle.ifBlank { "LUME PLAYER" }.uppercase(),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            color = ObsidianColors.TextHigh,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 148.dp)
                .clickable(onClick = onClickTitle)
                .padding(horizontal = 4.dp)
        )

        Spacer(Modifier.width(8.dp))

        SpectrumBars12(
            phaseState = phaseState,
            isPlaying = isPlaying,
            mirrored = true,
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
        )

        IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Próxima faixa",
                tint = ObsidianColors.TextHigh,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SpectrumBars12(
    phaseState: State<Float>,
    isPlaying: Boolean,
    mirrored: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val barCount = 12
        val barWidth = 1.5.dp.toPx()
        val spacing = if (barCount > 1) (size.width - barCount * barWidth) / (barCount - 1) else 0f
        val phase = phaseState.value
        val maxH = size.height
        val minH = maxH * 0.16f

        for (i in 0 until barCount) {
            val logicalIdx = if (mirrored) (barCount - 1 - i) else i
            val envelope = 0.35f + 0.65f * sin((logicalIdx + 1).toFloat() / (barCount + 1) * PI.toFloat())
            val wave = if (isPlaying) {
                val w1 = sin(phase + logicalIdx * 0.72f)
                val w2 = sin(phase * 1.7f - logicalIdx * 0.45f)
                ((w1 * 0.6f + w2 * 0.4f + 1f) * 0.5f)
            } else {
                0.28f
            }
            val h = (minH + (maxH - minH) * envelope * wave).coerceIn(minH, maxH)
            val x = i * (barWidth + spacing)
            val y = (maxH - h) / 2f
            val alpha = if (isPlaying) (0.35f + 0.65f * envelope) else 0.32f
            drawRoundRect(
                color = Color.White.copy(alpha = alpha),
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth, barWidth)
            )
        }
    }
}
