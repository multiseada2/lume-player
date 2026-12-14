package com.joao.lume.ui.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joao.lume.data.settings.GlassQuality
import com.joao.lume.ui.theme.LocalGlassOpacity
import com.joao.lume.ui.theme.LocalGlassQuality
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalReducedMotion
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

private const val LIQUID_GLASS_EDGE_AGSL = """
uniform float2 uSize;
uniform float uRadius;
uniform float4 uAccent;
uniform float uIntensity;

float roundedBoxSdf(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float2 centered = fragCoord - halfSize;
    float safeRadius = min(uRadius, min(halfSize.x, halfSize.y));
    float d = roundedBoxSdf(centered, halfSize, safeRadius);

    if (d > 0.5) {
        return half4(0.0);
    }

    float edgeDist = abs(d);
    float2 normPos = centered / max(halfSize, float2(1.0));
    float2 lightDir = normalize(float2(-0.55, -0.83));
    float2 gradDir = normalize(normPos + float2(0.0001));
    float specularAlign = clamp(dot(gradDir, lightDir) * 0.5 + 0.5, 0.0, 1.0);
    float counterAlign = clamp(dot(gradDir, -lightDir) * 0.5 + 0.5, 0.0, 1.0);

    float crispRim = exp(-edgeDist * 0.90);
    float innerRefract = exp(-edgeDist * 0.16) * 0.20;

    float3 rimTint = float3(
        0.97 + 0.05 * specularAlign,
        0.96 + 0.03 * uAccent.g,
        0.95 + 0.05 * counterAlign
    );
    float3 accentMix = mix(rimTint, uAccent.rgb, 0.18);

    float topSheen = pow(specularAlign, 2.2) * crispRim * 0.36;
    float bottomSheen = pow(counterAlign, 2.6) * crispRim * 0.12;
    float topGradient = smoothstep(0.45, -1.0, normPos.y) * 0.045;

    float alpha = clamp((topSheen + bottomSheen + innerRefract * 0.35 + topGradient) * uIntensity, 0.0, 0.52);
    float3 finalRgb = accentMix * (topSheen * 1.25 + bottomSheen + innerRefract * 0.55 + topGradient);

    return half4(finalRgb, alpha);
}
"""

/**
 * Floating-only Adaptive Liquid Glass surface reactive to [LocalGlassQuality], [LocalGlassOpacity],
 * [LocalLumeColors], and [LocalReducedMotion]:
 * - FULL: Haze real-time blur + AGSL specular rim (API 33+)
 * - BALANCED: Reduced-radius Haze blur + clean gradient hairline border (no AGSL pass)
 * - LITE: High-contrast translucent gradient fill + crisp border (zero real-time blur cost)
 */
@Composable
fun Modifier.liquidGlass(
    hazeState: HazeState?,
    shape: Shape,
    cornerRadius: Dp,
    accentTint: Color,
    blurRadius: Dp = 22.dp,
    scrimAlpha: Float = 0.62f,
    rimIntensity: Float = 0.9f
): Modifier {
    val userOpacity = LocalGlassOpacity.current.coerceIn(0.45f, 1.0f)
    val colors = LocalLumeColors.current
    val reducedMotion = LocalReducedMotion.current
    val quality = LocalGlassQuality.current

    val effectiveAlpha = when (quality) {
        GlassQuality.LITE -> ((scrimAlpha * 0.35f) + (userOpacity * 0.65f) + 0.14f).coerceIn(0.84f, 0.98f)
        else -> ((scrimAlpha * 0.45f) + (userOpacity * 0.58f)).coerceIn(0.35f, 0.97f)
    }
    val baseGlassColor = colors.glassTint
    val baseModifier = this.clip(shape)

    val useRealTimeBlur = hazeState != null &&
        userOpacity < 0.96f &&
        !reducedMotion &&
        quality != GlassQuality.LITE

    val withBackdrop = if (useRealTimeBlur) {
        val blurScale = if (quality == GlassQuality.BALANCED) 0.65f else 1.0f
        val dynamicBlur = (blurRadius.value * blurScale * (1.15f - userOpacity * 0.35f)).coerceIn(6f, 26f).dp
        baseModifier.hazeEffect(state = hazeState) {
            this.blurRadius = dynamicBlur
            this.noiseFactor = if (quality == GlassQuality.FULL && colors.isDark) 0.025f else 0f
            this.tints = listOf(
                HazeTint(baseGlassColor.copy(alpha = effectiveAlpha)),
                HazeTint(accentTint.copy(alpha = if (colors.isDark) 0.045f else 0.03f))
            )
        }
    } else {
        val topSurface = if (colors.isDark) baseGlassColor else colors.surface
        val bottomSurface = colors.backgroundElevated
        baseModifier.background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    topSurface.copy(alpha = effectiveAlpha),
                    bottomSurface.copy(alpha = (effectiveAlpha + 0.06f).coerceAtMost(0.99f))
                )
            ),
            shape = shape
        )
    }

    val effectiveRim = if (colors.isDark) rimIntensity else rimIntensity * 0.55f
    val useAgslRim = quality == GlassQuality.FULL &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        colors.isDark &&
        !reducedMotion

    return if (useAgslRim) {
        val shader = remember { RuntimeShader(LIQUID_GLASS_EDGE_AGSL) }
        withBackdrop.drawWithCache {
            val radiusPx = cornerRadius.toPx()
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uRadius", radiusPx)
            val brush = ShaderBrush(shader)
            val strokeWidth = 0.85.dp.toPx()
            val fallbackBorder = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.22f * effectiveRim),
                    accentTint.copy(alpha = 0.14f * effectiveRim),
                    Color.White.copy(alpha = 0.06f * effectiveRim)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
            onDrawWithContent {
                drawContent()
                shader.setFloatUniform(
                    "uAccent",
                    accentTint.red,
                    accentTint.green,
                    accentTint.blue,
                    accentTint.alpha
                )
                shader.setFloatUniform("uIntensity", effectiveRim)
                drawRoundRect(
                    brush = brush,
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
                drawRoundRect(
                    brush = fallbackBorder,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokeWidth)
                )
            }
        }
    } else {
        val borderColorTop = if (colors.isDark) Color.White.copy(alpha = 0.22f * effectiveRim) else colors.divider
        val borderColorBottom = if (colors.isDark) Color.White.copy(alpha = 0.07f * effectiveRim) else colors.divider.copy(alpha = 0.6f)
        withBackdrop.border(
            width = 0.9.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    borderColorTop,
                    accentTint.copy(alpha = 0.12f * effectiveRim),
                    borderColorBottom
                )
            ),
            shape = shape
        )
    }
}
