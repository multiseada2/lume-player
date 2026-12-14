package com.joao.lume.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.joao.lume.data.settings.AccentPreset
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.data.settings.ThemeMode

/**
 * Pure AMOLED dark palette (60% black/dark neutral, 30% dynamic cover atmosphere, 10% accent).
 * Also supports V2 Light and System theme modes + customizable accent presets.
 */
object LumePalette {
    val PureBlack = Color(0xFF050505)         // background AMOLED (design.md)
    val SurfaceLowest = Color(0xFF0B0B0B)     // backgroundElevated
    val SurfaceLow = Color(0xFF151515)        // surface (rows, lists, panels)
    val SurfaceMedium = Color(0xFF1C1C1F)
    val SurfaceHigh = Color(0xFF242429)
    val SurfaceGlass = Color(0xAD24211D)      // #24211D ~68% opacity
    val Hairline = Color(0xFF292929)          // divider (design.md)

    val TextPrimary = Color(0xFFF5F5F5)
    val TextSecondary = Color(0xFFA7A7A7)
    val TextTertiary = Color(0xFF777777)

    val LightBackground = Color(0xFFF7F6F3)
    val LightSurfaceLow = Color(0xFFFFFFFF)
    val LightSurfaceMedium = Color(0xFFECEAE4)
    val LightTextPrimary = Color(0xFF161513)
    val LightTextSecondary = Color(0xFF5D5952)

    val DefaultAccent = Color(0xFFF4A64A)     // accent amber (design.md)
    val AccentBright = Color(0xFFFFB85C)      // accentBright
    val AccentMuted = Color(0xFF9A6330)       // accentMuted
    val DefaultOnAccent = Color(0xFF140D05)
    val DefaultAmbientPrimary = Color(0xFF472E16)
    val DefaultAmbientSecondary = Color(0xFF241B14)
    val DefaultAmbientDeep = Color(0xFF0B0907)

    val Positive = Color(0xFF63D495)
    val Warning = Color(0xFFF2B866)
    val Danger = Color(0xFFEF6B6B)
}

object LumeSpacing {
    val xs = androidx.compose.ui.unit.Dp(4f)
    val sm = androidx.compose.ui.unit.Dp(8f)
    val md = androidx.compose.ui.unit.Dp(12f)
    val lg = androidx.compose.ui.unit.Dp(16f)
    val xl = androidx.compose.ui.unit.Dp(20f)
    val xxl = androidx.compose.ui.unit.Dp(24f)
}

object LumeShapes {
    val Control = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(14f))
    val Card = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(22f))
    val SurfaceLarge = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(28f))
    val Pill = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(999f))
}

@Immutable
data class DynamicArtworkPalette(
    val ambientPrimary: Color = LumePalette.DefaultAmbientPrimary,
    val ambientSecondary: Color = LumePalette.DefaultAmbientSecondary,
    val ambientDeep: Color = LumePalette.DefaultAmbientDeep,
    val accent: Color = LumePalette.DefaultAccent,
    val onAccent: Color = LumePalette.DefaultOnAccent,
    val sourceKey: String = "default"
)

/**
 * V2 perf fix: uses [compositionLocalOf] instead of [staticCompositionLocalOf] so animated
 * palette transitions only recompose composables that actually read [LocalDynamicPalette],
 * eliminating full-tree recomposition on every animation frame.
 */
val LocalDynamicPalette = compositionLocalOf { DynamicArtworkPalette() }
val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalShowArtwork = compositionLocalOf { true }
val LocalGlassOpacity = compositionLocalOf { 0.82f }

fun isReducedMotionEnabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale == 0f
    } catch (_: Throwable) {
        false
    }
}

@Composable
fun rememberAnimatedDynamicPalette(
    target: DynamicArtworkPalette,
    reducedMotion: Boolean
): DynamicArtworkPalette {
    val spec = remember(reducedMotion) {
        if (reducedMotion) snap<Color>() else tween<Color>(durationMillis = 820, easing = FastOutSlowInEasing)
    }

    val ambientPrimary = animateColorAsState(target.ambientPrimary, spec, label = "ambientPrimary")
    val ambientSecondary = animateColorAsState(target.ambientSecondary, spec, label = "ambientSecondary")
    val ambientDeep = animateColorAsState(target.ambientDeep, spec, label = "ambientDeep")
    val accent = animateColorAsState(target.accent, spec, label = "accent")
    val onAccent = animateColorAsState(target.onAccent, spec, label = "onAccent")

    return DynamicArtworkPalette(
        ambientPrimary = ambientPrimary.value,
        ambientSecondary = ambientSecondary.value,
        ambientDeep = ambientDeep.value,
        accent = accent.value,
        onAccent = onAccent.value,
        sourceKey = target.sourceKey
    )
}

private val LumeTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.sp
    )
)

@Composable
fun LumeTheme(
    dynamicPalette: DynamicArtworkPalette = DynamicArtworkPalette(),
    settings: LumeSettings = LumeSettings(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemReducedMotion = remember(context) { isReducedMotionEnabled(context) }
    val reducedMotion = systemReducedMotion || !settings.animationsEnabled

    val resolvedTargetPalette = remember(dynamicPalette, settings.accentPreset) {
        if (settings.accentPreset == AccentPreset.DYNAMIC_ARTWORK) {
            dynamicPalette
        } else {
            val fixedAccent = Color(settings.accentPreset.colorHex)
            dynamicPalette.copy(
                accent = fixedAccent,
                onAccent = LumePalette.DefaultOnAccent
            )
        }
    }

    val animatedPalette = rememberAnimatedDynamicPalette(resolvedTargetPalette, reducedMotion)
    val useDarkTheme = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDarkTheme) {
        darkColorScheme(
            primary = animatedPalette.accent,
            onPrimary = animatedPalette.onAccent,
            primaryContainer = animatedPalette.ambientPrimary,
            onPrimaryContainer = LumePalette.TextPrimary,
            secondary = animatedPalette.ambientSecondary,
            onSecondary = LumePalette.TextPrimary,
            background = LumePalette.PureBlack,
            onBackground = LumePalette.TextPrimary,
            surface = LumePalette.PureBlack,
            onSurface = LumePalette.TextPrimary,
            surfaceVariant = LumePalette.SurfaceLow,
            onSurfaceVariant = LumePalette.TextSecondary,
            surfaceContainerLowest = LumePalette.PureBlack,
            surfaceContainerLow = LumePalette.SurfaceLowest,
            surfaceContainer = LumePalette.SurfaceLow,
            surfaceContainerHigh = LumePalette.SurfaceMedium,
            surfaceContainerHighest = LumePalette.SurfaceHigh,
            outline = LumePalette.Hairline,
            outlineVariant = Color(0x14FFFFFF),
            error = LumePalette.Danger,
            onError = LumePalette.PureBlack
        )
    } else {
        lightColorScheme(
            primary = animatedPalette.accent,
            onPrimary = LumePalette.LightTextPrimary,
            primaryContainer = animatedPalette.accent.copy(alpha = 0.18f),
            onPrimaryContainer = LumePalette.LightTextPrimary,
            background = LumePalette.LightBackground,
            onBackground = LumePalette.LightTextPrimary,
            surface = LumePalette.LightBackground,
            onSurface = LumePalette.LightTextPrimary,
            surfaceVariant = LumePalette.LightSurfaceMedium,
            onSurfaceVariant = LumePalette.LightTextSecondary,
            outline = Color(0x22000000),
            error = LumePalette.Danger,
            onError = Color.White
        )
    }

    CompositionLocalProvider(
        LocalDynamicPalette provides animatedPalette,
        LocalReducedMotion provides reducedMotion,
        LocalShowArtwork provides settings.showArtwork,
        LocalGlassOpacity provides settings.glassOpacity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LumeTypography,
            content = content
        )
    }
}

object LumeThemeAccess {
    val dynamicPalette: DynamicArtworkPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalDynamicPalette.current

    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReducedMotion.current
}
