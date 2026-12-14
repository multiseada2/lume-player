package com.joao.lume.ui.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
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
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * AGSL optical refraction & directional specular rim shader for API 33+ (Android 13+).
 * Renders curved-glass Fresnel edge glow, top-left directional specular sheen, subtle prism
 * dispersion along the pill bevel, and gentle tinted rim reflection while keeping the center
 * optically clear so Haze's real backdrop blur remains crisp underneath.
 */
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

    // Mask strictly inside the rounded pill
    if (d > 0.5) {
        return half4(0.0);
    }

    float edgeDist = abs(d);

    // Compute approximate inward normal for curved-bevel specular reflection
    float2 normPos = centered / max(halfSize, float2(1.0));
    float2 lightDir = normalize(float2(-0.55, -0.83));
    float2 gradDir = normalize(normPos + float2(0.0001));
    float specularAlign = clamp(dot(gradDir, lightDir) * 0.5 + 0.5, 0.0, 1.0);
    float counterAlign = clamp(dot(gradDir, -lightDir) * 0.5 + 0.5, 0.0, 1.0);

    // Curved glass rim refraction band (outer 1px..8px bevel)
    float crispRim = exp(-edgeDist * 0.85);
    float innerRefract = exp(-edgeDist * 0.14) * 0.24;

    // Subtle prism chromatic offset across the curved bevel
    float3 rimTint = float3(
        0.96 + 0.08 * specularAlign,
        0.97 + 0.03 * uAccent.g,
        0.98 + 0.08 * counterAlign
    );
    float3 accentMix = mix(rimTint, uAccent.rgb, 0.22);

    // Top-left bright specular reflection + bottom-right soft counter-sheen
    float topSheen = pow(specularAlign, 2.2) * crispRim * 0.44;
    float bottomSheen = pow(counterAlign, 2.5) * crispRim * 0.16;
    float topGradient = smoothstep(0.45, -1.0, normPos.y) * 0.055;

    float alpha = clamp((topSheen + bottomSheen + innerRefract * 0.42 + topGradient) * uIntensity, 0.0, 0.65);
    float3 finalRgb = accentMix * (topSheen * 1.35 + bottomSheen + innerRefract * 0.65 + topGradient);

    return half4(finalRgb, alpha);
}
"""

/**
 * Liquid Glass surface for FLOATING chrome ONLY (tab pill, mini-player, Now Playing controls,
 * floating glass toast). Never apply to scrolling content or nest glass-on-glass.
 */
@Composable
fun Modifier.liquidGlass(
    hazeState: HazeState?,
    shape: Shape,
    cornerRadius: Dp,
    accentTint: Color,
    blurRadius: Dp = 24.dp,
    scrimAlpha: Float = 0.54f,
    rimIntensity: Float = 1.0f
): Modifier {
    val baseModifier = this.clip(shape)

    val withBackdrop = if (hazeState != null) {
        baseModifier.hazeEffect(state = hazeState) {
            this.blurRadius = blurRadius
            this.noiseFactor = 0.035f
            this.tints = listOf(
                HazeTint(Color(0xFF0A0A0D).copy(alpha = scrimAlpha)),
                HazeTint(accentTint.copy(alpha = 0.055f))
            )
        }
    } else {
        baseModifier.background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF1A1A20).copy(alpha = (scrimAlpha + 0.24f).coerceAtMost(0.86f)),
                    Color(0xFF0C0C0F).copy(alpha = (scrimAlpha + 0.30f).coerceAtMost(0.92f))
                )
            ),
            shape = shape
        )
    }

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(LIQUID_GLASS_EDGE_AGSL) }
        withBackdrop.drawWithCache {
            val radiusPx = cornerRadius.toPx()
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uRadius", radiusPx)
            val brush = ShaderBrush(shader)
            val strokeWidth = 0.85.dp.toPx()
            val fallbackBorder = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.26f * rimIntensity),
                    accentTint.copy(alpha = 0.14f * rimIntensity),
                    Color.White.copy(alpha = 0.08f * rimIntensity)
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
                shader.setFloatUniform("uIntensity", rimIntensity)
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
        // Clean Android 10-12 fallback: translucent frosted surface + directional specular border
        withBackdrop.border(
            width = 0.9.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.28f * rimIntensity),
                    accentTint.copy(alpha = 0.12f * rimIntensity),
                    Color.White.copy(alpha = 0.08f * rimIntensity)
                )
            ),
            shape = shape
        )
    }
}
