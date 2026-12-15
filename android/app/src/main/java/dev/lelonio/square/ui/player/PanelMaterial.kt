package dev.lelonio.square.ui.player

import dev.lelonio.square.data.GlassProfile
import kotlin.math.roundToInt

/** Only the full-screen background is stepped. Panel movement and tint follow every frame. */
internal enum class PanelMaterial(val blurDp: Int, val steps: Int, val dim: Float, val landscapeDp: Int) {
    Film(0, 0, 0.62f, 0),
    Soft(16, 6, 0.34f, 30),
    Full(26, 16, 0.26f, 70);

    fun step(progress: Float): Int = (progress.coerceIn(0f, 1f) * steps).roundToInt()

    companion object {
        fun resolve(profile: GlassProfile, sdk: Int): PanelMaterial = when {
            sdk < 31 || profile == GlassProfile.Performance -> Film
            profile == GlassProfile.Balanced -> Soft
            else -> Full
        }
    }
}
