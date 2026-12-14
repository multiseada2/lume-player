package com.joao.lume.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joao.lume.data.settings.AccentPreset
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.data.settings.ThemeMode

/**
 * LUME Brand & Product Design System V3.1 color tokens (`design.md`).
 */
object LumePalette {
    val LumeBlack = Color(0xFF050506)         // Fundo AMOLED principal
    val LumeInk = Color(0xFF0B0C0E)           // Fundo secundário
    val Graphite = Color(0xFF151619)          // Superfícies de apoio
    val GraphiteRaised = Color(0xFF202124)    // Painéis elevados
    val GlassTint = Color(0xFF29231F)         // Vidro quente translúcido

    val Amber = Color(0xFFF3A35B)             // Cor principal de ação
    val AmberBright = Color(0xFFFFC078)       // Destaque pontual e progresso
    val Champagne = Color(0xFFF5D8B4)         // Highlight de marca

    val TextPrimary = Color(0xFFF5F3F0)
    val TextSecondary = Color(0xFFAAA6A1)
    val TextMuted = Color(0xFF77736F)
    val Divider = Color(0xFF2A2928)

    val Success = Color(0xFF67B88A)
    val Warning = Color(0xFFE7B56B)
    val Error = Color(0xFFE27B72)

    // Backwards-compatible aliases used across existing composables
    val PureBlack = LumeBlack
    val SurfaceLowest = LumeInk
    val SurfaceLow = Graphite
    val SurfaceMedium = GraphiteRaised
    val SurfaceHigh = Color(0xFF2B2C30)
    val SurfaceGlass = Color(0xB829231F)
    val Hairline = Divider
    val TextTertiary = TextMuted

    // Curated Warm-Paper Light palette (never crude color inversion)
    val LightBackground = Color(0xFFF6F3EE)
    val LightInk = Color(0xFFEEE9E1)
    val LightSurfaceLow = Color(0xFFFFFFFF)
    val LightSurfaceMedium = Color(0xFFE7E2D9)
    val LightSurfaceHigh = Color(0xFFDAD4C9)
    val LightDivider = Color(0xFFD8D2C8)
    val LightTextPrimary = Color(0xFF171513)
    val LightTextSecondary = Color(0xFF5A554E)
    val LightTextMuted = Color(0xFF7F786E)
    val LightAccent = Color(0xFFC9782E)

    val DefaultAccent = Amber
    val AccentBright = AmberBright
    val AccentMuted = Color(0xFF9A6330)
    val DefaultOnAccent = Color(0xFF160E06)
    val DefaultAmbientPrimary = Color(0xFF472E16)
    val DefaultAmbientSecondary = Color(0xFF241B14)
    val DefaultAmbientDeep = Color(0xFF0C0A08)

    val Positive = Success
    val Danger = Error
}

/**
 * Semantic theme surface & text tokens reactive to ThemeMode (DARK / LIGHT / SYSTEM).
 * Every screen should consume [LocalLumeColors.current] instead of hardcoding dark hexes.
 */
@Immutable
data class LumeSemanticColors(
    val isDark: Boolean,
    val background: Color,
    val backgroundElevated: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val glassTint: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val accent: Color,
    val accentBright: Color,
    val champagne: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val error: Color
)

object LumeSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}

object LumeShapes {
    val SmallControl = RoundedCornerShape(10.dp)
    val Control = RoundedCornerShape(14.dp)
    val Row = RoundedCornerShape(16.dp)
    val Card = RoundedCornerShape(22.dp)
    val SurfaceLarge = RoundedCornerShape(26.dp)
    val Pill = RoundedCornerShape(999.dp)
}

object LumeMotion {
    const val QUICK_MS = 120
    const val FAST_MS = 140
    const val STANDARD_MS = 200
    const val EMPHASIZED_MS = 280
    const val AMBIENT_COLOR_MS = 520

    val QuickEasing = FastOutSlowInEasing
    val StandardEasing = FastOutSlowInEasing
    val EmphasizedEasing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)

    fun <T> quickSpec(reducedMotion: Boolean) =
        if (reducedMotion) snap<T>() else tween<T>(durationMillis = QUICK_MS, easing = QuickEasing)

    fun <T> standardSpec(reducedMotion: Boolean) =
        if (reducedMotion) snap<T>() else tween<T>(durationMillis = STANDARD_MS, easing = StandardEasing)

    fun <T> emphasizedSpec(reducedMotion: Boolean) =
        if (reducedMotion) snap<T>() else tween<T>(durationMillis = EMPHASIZED_MS, easing = EmphasizedEasing)

    fun <T> springSpec(reducedMotion: Boolean) =
        if (reducedMotion) snap<T>() else androidx.compose.animation.core.spring<T>(
            dampingRatio = 0.84f,
            stiffness = 420f
        )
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

private val DefaultDarkSemanticColors = LumeSemanticColors(
    isDark = true,
    background = LumePalette.LumeBlack,
    backgroundElevated = LumePalette.LumeInk,
    surface = LumePalette.Graphite,
    surfaceRaised = LumePalette.GraphiteRaised,
    glassTint = LumePalette.GlassTint,
    textPrimary = LumePalette.TextPrimary,
    textSecondary = LumePalette.TextSecondary,
    textMuted = LumePalette.TextMuted,
    divider = LumePalette.Divider,
    accent = LumePalette.Amber,
    accentBright = LumePalette.AmberBright,
    champagne = LumePalette.Champagne,
    onAccent = LumePalette.DefaultOnAccent,
    success = LumePalette.Success,
    warning = LumePalette.Warning,
    error = LumePalette.Error
)

val LocalDynamicPalette = compositionLocalOf { DynamicArtworkPalette() }
val LocalLumeColors = compositionLocalOf { DefaultDarkSemanticColors }
val LocalLumeSettings = compositionLocalOf { LumeSettings() }
val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalHapticsEnabled = compositionLocalOf { true }
val LocalShowArtwork = compositionLocalOf { true }
val LocalGlassOpacity = compositionLocalOf { 0.72f }
val LocalGlassQuality = compositionLocalOf { com.joao.lume.data.settings.GlassQuality.BALANCED }

fun resolveEffectiveGlassQuality(
    context: Context,
    requested: com.joao.lume.data.settings.GlassQuality,
    reducedMotion: Boolean
): com.joao.lume.data.settings.GlassQuality {
    if (reducedMotion) return com.joao.lume.data.settings.GlassQuality.LITE
    if (requested != com.joao.lume.data.settings.GlassQuality.AUTO) return requested
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
    val isLowRam = am?.isLowRamDevice == true
    val memoryClass = am?.memoryClass ?: 256
    return when {
        isLowRam || memoryClass < 192 || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ->
            com.joao.lume.data.settings.GlassQuality.LITE
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && memoryClass >= 256 ->
            com.joao.lume.data.settings.GlassQuality.FULL
        else ->
            com.joao.lume.data.settings.GlassQuality.BALANCED
    }
}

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
        if (reducedMotion) snap<Color>() else tween<Color>(durationMillis = 620, easing = FastOutSlowInEasing)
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
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.35).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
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

    val useDarkTheme = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val resolvedTargetPalette = remember(dynamicPalette, settings.accentPreset, useDarkTheme) {
        val baseAccent = when {
            settings.accentPreset == AccentPreset.DYNAMIC_ARTWORK -> dynamicPalette.accent
            !useDarkTheme && settings.accentPreset == AccentPreset.AMBER -> LumePalette.LightAccent
            else -> Color(settings.accentPreset.colorHex)
        }
        dynamicPalette.copy(
            accent = baseAccent,
            onAccent = if (useDarkTheme) LumePalette.DefaultOnAccent else Color.White
        )
    }

    val animatedPalette = rememberAnimatedDynamicPalette(resolvedTargetPalette, reducedMotion)

    val semanticColors = if (useDarkTheme) {
        LumeSemanticColors(
            isDark = true,
            background = LumePalette.LumeBlack,
            backgroundElevated = LumePalette.LumeInk,
            surface = LumePalette.Graphite,
            surfaceRaised = LumePalette.GraphiteRaised,
            glassTint = LumePalette.GlassTint,
            textPrimary = LumePalette.TextPrimary,
            textSecondary = LumePalette.TextSecondary,
            textMuted = LumePalette.TextMuted,
            divider = LumePalette.Divider,
            accent = animatedPalette.accent,
            accentBright = LumePalette.AmberBright,
            champagne = LumePalette.Champagne,
            onAccent = animatedPalette.onAccent,
            success = LumePalette.Success,
            warning = LumePalette.Warning,
            error = LumePalette.Error
        )
    } else {
        LumeSemanticColors(
            isDark = false,
            background = LumePalette.LightBackground,
            backgroundElevated = LumePalette.LightInk,
            surface = LumePalette.LightSurfaceLow,
            surfaceRaised = LumePalette.LightSurfaceMedium,
            glassTint = Color(0xFFEBE4DA),
            textPrimary = LumePalette.LightTextPrimary,
            textSecondary = LumePalette.LightTextSecondary,
            textMuted = LumePalette.LightTextMuted,
            divider = LumePalette.LightDivider,
            accent = animatedPalette.accent,
            accentBright = animatedPalette.accent,
            champagne = Color(0xFF9A6330),
            onAccent = Color.White,
            success = Color(0xFF2B8A57),
            warning = Color(0xFFB5771F),
            error = Color(0xFFC44B42)
        )
    }

    val colorScheme = if (useDarkTheme) {
        darkColorScheme(
            primary = semanticColors.accent,
            onPrimary = semanticColors.onAccent,
            primaryContainer = animatedPalette.ambientPrimary,
            onPrimaryContainer = semanticColors.textPrimary,
            secondary = animatedPalette.ambientSecondary,
            onSecondary = semanticColors.textPrimary,
            background = semanticColors.background,
            onBackground = semanticColors.textPrimary,
            surface = semanticColors.background,
            onSurface = semanticColors.textPrimary,
            surfaceVariant = semanticColors.surface,
            onSurfaceVariant = semanticColors.textSecondary,
            surfaceContainerLowest = semanticColors.background,
            surfaceContainerLow = semanticColors.backgroundElevated,
            surfaceContainer = semanticColors.surface,
            surfaceContainerHigh = semanticColors.surfaceRaised,
            surfaceContainerHighest = LumePalette.SurfaceHigh,
            outline = semanticColors.divider,
            outlineVariant = Color(0x18FFFFFF),
            error = semanticColors.error,
            onError = LumePalette.LumeBlack
        )
    } else {
        lightColorScheme(
            primary = semanticColors.accent,
            onPrimary = Color.White,
            primaryContainer = semanticColors.accent.copy(alpha = 0.14f),
            onPrimaryContainer = semanticColors.textPrimary,
            background = semanticColors.background,
            onBackground = semanticColors.textPrimary,
            surface = semanticColors.background,
            onSurface = semanticColors.textPrimary,
            surfaceVariant = semanticColors.surface,
            onSurfaceVariant = semanticColors.textSecondary,
            surfaceContainerLowest = semanticColors.surface,
            surfaceContainerLow = semanticColors.background,
            surfaceContainer = semanticColors.backgroundElevated,
            surfaceContainerHigh = semanticColors.surfaceRaised,
            surfaceContainerHighest = LumePalette.LightSurfaceHigh,
            outline = semanticColors.divider,
            outlineVariant = Color(0x18000000),
            error = semanticColors.error,
            onError = Color.White
        )
    }

    val effectiveGlassQuality = remember(context, settings.glassQuality, reducedMotion) {
        resolveEffectiveGlassQuality(context, settings.glassQuality, reducedMotion)
    }

    CompositionLocalProvider(
        LocalDynamicPalette provides animatedPalette,
        LocalLumeColors provides semanticColors,
        LocalLumeSettings provides settings,
        LocalReducedMotion provides reducedMotion,
        LocalHapticsEnabled provides settings.hapticsEnabled,
        LocalShowArtwork provides settings.showArtwork,
        LocalGlassOpacity provides settings.glassOpacity,
        LocalGlassQuality provides effectiveGlassQuality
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

    val colors: LumeSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalLumeColors.current

    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReducedMotion.current

    val glassQuality: com.joao.lume.data.settings.GlassQuality
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassQuality.current
}
