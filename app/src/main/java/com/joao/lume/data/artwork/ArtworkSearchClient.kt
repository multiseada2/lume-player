package com.joao.lume.data.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.joao.lume.data.settings.SecureTokenStore
import com.joao.lume.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ArtworkSearchSource(val label: String) {
    GOOGLE_CSE("Google Imagens"),
    ITUNES("iTunes"),
    DEEZER("Deezer"),
    DIRECT_URL("URL direta")
}

data class ArtworkCandidate(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String,
    val fullUrl: String,
    val width: Int = 0,
    val height: Int = 0,
    val source: ArtworkSearchSource
) {
    val isSquare: Boolean
        get() {
            if (width <= 0 || height <= 0) return true
            val maxDim = max(width, height).toFloat()
            return abs(width - height) / maxDim <= 0.15f
        }

    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "Alta resolução"
}

data class ArtworkSearchResponse(
    val query: String,
    val candidates: List<ArtworkCandidate>,
    val googleCseConfigured: Boolean,
    val errorMessage: String? = null
)

/**
 * Permitted cover & artist image search client.
 * - Uses official Google Programmable Search Engine (Custom Search JSON API, searchType=image)
 *   when configured via SecureTokenStore / local.properties.
 * - Supplements with permitted public metadata artwork APIs (iTunes & Deezer) so users always
 *   receive high-res square album/artist covers immediately, without ever scraping Google HTML.
 * - Prioritizes high-resolution square images and caches selected images locally.
 */
class ArtworkSearchClient(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val tokenStore: SecureTokenStore
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun isGoogleCseConfigured(): Boolean {
        return tokenStore.getGoogleCseApiKey().isNotBlank() && tokenStore.getGoogleCseCx().isNotBlank()
    }

    fun buildAutomaticSuggestions(track: Track): List<String> {
        val suggestions = LinkedHashSet<String>()
        val artist = track.displayArtist.takeUnless { Track.isUnknownMetadata(it) }
        val album = track.displayAlbum.takeUnless { Track.isUnknownMetadata(it) }
        val title = track.displayTitle.takeIf { it.isNotBlank() }

        if (artist != null && album != null) {
            suggestions.add("$artist $album album cover")
        }
        if (artist != null && title != null) {
            suggestions.add("$artist $title")
        }
        if (album != null) {
            suggestions.add("$album cover")
        }
        if (artist != null) {
            suggestions.add(artist)
        }
        if (title != null && suggestions.isEmpty()) {
            suggestions.add(title)
        }
        return suggestions.toList()
    }

    suspend fun searchImages(
        query: String,
        forArtist: Boolean = false
    ): ArtworkSearchResponse = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            return@withContext ArtworkSearchResponse(
                query = "",
                candidates = emptyList(),
                googleCseConfigured = isGoogleCseConfigured()
            )
        }

        val googleConfigured = isGoogleCseConfigured()
        val combined = mutableListOf<ArtworkCandidate>()
        var lastError: String? = null

        if (googleConfigured) {
            try {
                combined.addAll(searchGoogleCse(clean))
            } catch (t: Throwable) {
                lastError = "Google CSE: ${t.message}"
            }
        }

        try {
            combined.addAll(searchItunes(clean, forArtist))
        } catch (t: Throwable) {
            if (lastError == null) lastError = t.message
        }

        try {
            combined.addAll(searchDeezer(clean, forArtist))
        } catch (t: Throwable) {
            if (lastError == null) lastError = t.message
        }

        val sorted = combined
            .distinctBy { it.fullUrl }
            .sortedWith(
                compareByDescending<ArtworkCandidate> { it.isSquare }
                    .thenByDescending { min(it.width, it.height) >= 500 }
                    .thenByDescending { it.source == ArtworkSearchSource.GOOGLE_CSE }
                    .thenByDescending { max(it.width, it.height) }
            )

        ArtworkSearchResponse(
            query = clean,
            candidates = sorted,
            googleCseConfigured = googleConfigured,
            errorMessage = if (sorted.isEmpty()) lastError else null
        )
    }

    suspend fun downloadBitmap(imageUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(imageUrl)
                .header("User-Agent", USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val bytes = resp.body?.bytes() ?: return@withContext null
                if (bytes.size < 256) return@withContext null
                decodeBoundedBitmap(bytes, MAX_DECODE_DIM)
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun decodeFromUri(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null
            decodeBoundedBitmap(bytes, MAX_DECODE_DIM)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Crops [source] to a centered square adjusted by user [zoom] (1f..3f) and normalized pan
     * ([panXFraction], [panYFraction] in -0.5f..0.5f), scales to at most 1024x1024, and saves
     * atomically into app-private cover/artist cache.
     */
    suspend fun cropAndCacheBitmap(
        source: Bitmap,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float,
        filePrefix: String,
        isArtistImage: Boolean
    ): File? = withContext(Dispatchers.IO) {
        try {
            val safeZoom = zoom.coerceIn(1f, 3f)
            val minSide = min(source.width, source.height).toFloat()
            val cropSide = (minSide / safeZoom).roundToInt().coerceIn(64, min(source.width, source.height))

            val maxOffsetX = ((source.width - cropSide) / 2f).coerceAtLeast(0f)
            val maxOffsetY = ((source.height - cropSide) / 2f).coerceAtLeast(0f)

            val centerX = source.width / 2f - panXFraction.coerceIn(-1f, 1f) * maxOffsetX
            val centerY = source.height / 2f - panYFraction.coerceIn(-1f, 1f) * maxOffsetY

            val left = (centerX - cropSide / 2f).roundToInt().coerceIn(0, source.width - cropSide)
            val top = (centerY - cropSide / 2f).roundToInt().coerceIn(0, source.height - cropSide)

            val cropped = Bitmap.createBitmap(source, left, top, cropSide, cropSide)
            val finalBitmap = if (cropSide > OUTPUT_SIZE_PX) {
                Bitmap.createScaledBitmap(cropped, OUTPUT_SIZE_PX, OUTPUT_SIZE_PX, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            val dir = File(
                context.filesDir,
                if (isArtistImage) "artist_images" else "custom_covers"
            ).apply { mkdirs() }
            val safeName = filePrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val target = File(dir, "${safeName}_${System.currentTimeMillis()}.jpg")
            val tmp = File(dir, "${target.name}.tmp")

            FileOutputStream(tmp).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                out.flush()
            }
            if (finalBitmap !== source) finalBitmap.recycle()

            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            target
        } catch (_: Throwable) {
            null
        }
    }

    private fun searchGoogleCse(query: String): List<ArtworkCandidate> {
        val apiKey = tokenStore.getGoogleCseApiKey()
        val cx = tokenStore.getGoogleCseCx()
        if (apiKey.isBlank() || cx.isBlank()) return emptyList()

        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.googleapis.com/customsearch/v1" +
            "?key=$apiKey&cx=$cx&searchType=image&imgSize=large&safe=active&num=10&q=$encoded"
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).jsonObject
            val items = root["items"]?.jsonArray ?: return emptyList()
            return items.mapIndexedNotNull { idx, elem ->
                val obj = elem.jsonObject
                val link = obj["link"]?.jsonPrimitive?.content ?: return@mapIndexedNotNull null
                val imageObj = obj["image"]?.jsonObject
                val thumb = imageObj?.get("thumbnailLink")?.jsonPrimitive?.content ?: link
                val w = imageObj?.get("width")?.jsonPrimitive?.intOrNull ?: 0
                val h = imageObj?.get("height")?.jsonPrimitive?.intOrNull ?: 0
                val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
                val host = obj["displayLink"]?.jsonPrimitive?.content.orEmpty()
                ArtworkCandidate(
                    id = "gcse:$idx:$link",
                    title = title.ifBlank { query },
                    subtitle = host.ifBlank { "Google Imagens" },
                    thumbnailUrl = thumb,
                    fullUrl = link,
                    width = w,
                    height = h,
                    source = ArtworkSearchSource.GOOGLE_CSE
                )
            }
        }
    }

    private fun searchItunes(query: String, forArtist: Boolean): List<ArtworkCandidate> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val entity = if (forArtist) "album" else "album"
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=$entity&limit=12"
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return emptyList()
            return results.mapIndexedNotNull { idx, elem ->
                val obj = elem.jsonObject
                val art100 = obj["artworkUrl100"]?.jsonPrimitive?.content ?: return@mapIndexedNotNull null
                val art1000 = art100.replace("100x100bb", "1000x1000bb")
                val art300 = art100.replace("100x100bb", "300x300bb")
                val title = obj["collectionName"]?.jsonPrimitive?.content
                    ?: obj["trackName"]?.jsonPrimitive?.content
                    ?: query
                val artist = obj["artistName"]?.jsonPrimitive?.content.orEmpty()
                ArtworkCandidate(
                    id = "itunes:$idx:$art1000",
                    title = title,
                    subtitle = artist.ifBlank { "iTunes" },
                    thumbnailUrl = art300,
                    fullUrl = art1000,
                    width = 1000,
                    height = 1000,
                    source = ArtworkSearchSource.ITUNES
                )
            }
        }
    }

    private fun searchDeezer(query: String, forArtist: Boolean): List<ArtworkCandidate> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val endpoint = if (forArtist) {
            "https://api.deezer.com/search/artist?q=$encoded&limit=10"
        } else {
            "https://api.deezer.com/search/album?q=$encoded&limit=10"
        }
        val req = Request.Builder().url(endpoint).header("User-Agent", USER_AGENT).build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: return emptyList()
            return data.mapIndexedNotNull { idx, elem ->
                val obj = elem.jsonObject
                val full = if (forArtist) {
                    obj["picture_xl"]?.jsonPrimitive?.content ?: obj["picture_big"]?.jsonPrimitive?.content
                } else {
                    obj["cover_xl"]?.jsonPrimitive?.content ?: obj["cover_big"]?.jsonPrimitive?.content
                } ?: return@mapIndexedNotNull null
                val thumb = if (forArtist) {
                    obj["picture_medium"]?.jsonPrimitive?.content ?: full
                } else {
                    obj["cover_medium"]?.jsonPrimitive?.content ?: full
                }
                val title = if (forArtist) {
                    obj["name"]?.jsonPrimitive?.content ?: query
                } else {
                    obj["title"]?.jsonPrimitive?.content ?: query
                }
                val subtitle = if (forArtist) {
                    "Artista • Deezer"
                } else {
                    obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.content ?: "Deezer"
                }
                ArtworkCandidate(
                    id = "deezer:$idx:$full",
                    title = title,
                    subtitle = subtitle,
                    thumbnailUrl = thumb,
                    fullUrl = full,
                    width = 1000,
                    height = 1000,
                    source = ArtworkSearchSource.DEEZER
                )
            }
        }
    }

    private fun decodeBoundedBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    companion object {
        private const val USER_AGENT = "LumePlayer/2.0 (Android)"
        private const val MAX_DECODE_DIM = 1600
        private const val OUTPUT_SIZE_PX = 1024
    }
}
