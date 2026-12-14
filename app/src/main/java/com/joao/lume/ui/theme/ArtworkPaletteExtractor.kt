package com.joao.lume.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Extracts a 60-30-10 AMOLED-safe palette from album artwork using AndroidX Palette API.
 * Uses golden-ratio dark tone derivation (brightness * 0.382) and analogous shift for mesh blobs.
 */
class ArtworkPaletteExtractor(
    private val context: Context,
    private val imageLoader: ImageLoader
) {
    private val cache = LruCache<String, DynamicArtworkPalette>(64)

    suspend fun extract(artworkModel: Any?, key: String): DynamicArtworkPalette {
        if (artworkModel == null) return DynamicArtworkPalette()
        cache.get(key)?.let { return it }

        val extracted = withContext(Dispatchers.Default) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkModel)
                    .size(200, 200)
                    .allowHardware(false)
                    .build()
                val result = imageLoader.execute(request)
                val bitmap: Bitmap = (result as? SuccessResult)?.image?.toBitmap()
                    ?: return@withContext DynamicArtworkPalette()

                val palette = Palette.from(bitmap)
                    .maximumColorCount(16)
                    .generate()

                buildHarmonyPalette(palette, key)
            } catch (_: Throwable) {
                DynamicArtworkPalette()
            }
        }

        cache.put(key, extracted)
        return extracted
    }

    private fun buildHarmonyPalette(palette: Palette, key: String): DynamicArtworkPalette {
        val vibrant = palette.vibrantSwatch?.rgb
        val lightVibrant = palette.lightVibrantSwatch?.rgb
        val darkVibrant = palette.darkVibrantSwatch?.rgb
        val muted = palette.mutedSwatch?.rgb
        val darkMuted = palette.darkMutedSwatch?.rgb
        val dominant = palette.dominantSwatch?.rgb

        val seedInt = vibrant ?: darkVibrant ?: dominant ?: muted
            ?: return DynamicArtworkPalette(sourceKey = key)

        val secondaryInt = darkVibrant ?: muted ?: darkMuted ?: shiftHue(seedInt, 28f)
        val accentCandidate = lightVibrant ?: vibrant ?: dominant ?: seedInt

        // 30% atmosphere layer: rich, deep, never washes out white lyrics/titles
        val ambientPrimary = Color(clampHsv(seedInt, minSat = 0.28f, maxSat = 0.78f, minVal = 0.24f, maxVal = 0.46f))
        val ambientSecondary = Color(
            clampHsv(
                shiftHue(secondaryInt, 24f),
                minSat = 0.22f,
                maxSat = 0.68f,
                minVal = 0.16f,
                maxVal = 0.34f
            )
        )
        // Golden ratio dark tone: brightness * 0.382 blending softly into pure #000000
        val ambientDeep = Color(scaleBrightness(seedInt, factor = 0.382f, maxVal = 0.16f))

        // 10% accent: bright enough to pop over pure black and glass pills
        val accent = Color(ensureReadableAccent(accentCandidate))
        val onAccent = if (accent.luminance() > 0.44f) Color(0xFF0A0A0C) else Color(0xFFFAF8F5)

        return DynamicArtworkPalette(
            ambientPrimary = ambientPrimary,
            ambientSecondary = ambientSecondary,
            ambientDeep = ambientDeep,
            accent = accent,
            onAccent = onAccent,
            sourceKey = key
        )
    }

    private fun shiftHue(argb: Int, degrees: Float): Int {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        hsv[0] = (hsv[0] + degrees + 360f) % 360f
        return AndroidColor.HSVToColor(hsv)
    }

    private fun clampHsv(
        argb: Int,
        minSat: Float,
        maxSat: Float,
        minVal: Float,
        maxVal: Float
    ): Int {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        if (hsv[1] > 0.06f) {
            hsv[1] = hsv[1].coerceIn(minSat, maxSat)
        }
        hsv[2] = hsv[2].coerceIn(minVal, maxVal)
        return AndroidColor.HSVToColor(hsv)
    }

    private fun scaleBrightness(argb: Int, factor: Float, maxVal: Float): Int {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        hsv[1] = (hsv[1] * 0.85f).coerceIn(0f, 0.7f)
        hsv[2] = (hsv[2] * factor).coerceIn(0.05f, maxVal)
        return AndroidColor.HSVToColor(hsv)
    }

    private fun ensureReadableAccent(argb: Int): Int {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        // If monochrome cover (very low saturation), provide a clean warm-ivory accent
        if (hsv[1] < 0.10f) {
            return Color(0xFFF2EFE9).toArgb()
        }
        hsv[1] = hsv[1].coerceIn(0.45f, 0.88f)
        hsv[2] = hsv[2].coerceIn(0.76f, 0.96f)
        return AndroidColor.HSVToColor(hsv)
    }
}
