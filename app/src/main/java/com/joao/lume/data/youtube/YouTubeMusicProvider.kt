package com.joao.lume.data.youtube

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.joao.lume.data.local.LumeDao
import com.joao.lume.data.local.YouTubeMusicLinkEntity
import com.joao.lume.data.settings.ExternalOpenBehavior
import com.joao.lume.data.settings.LumePreferencesRepository
import com.joao.lume.data.settings.SecureTokenStore
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.TrackSource
import com.joao.lume.domain.provider.MusicProvider
import com.joao.lume.domain.provider.ProviderCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

data class YouTubeMusicEnvironmentStatus(
    val isAppInstalled: Boolean,
    val isDataApiConfigured: Boolean,
    val openBehavior: ExternalOpenBehavior
)

/**
 * Official, policy-compliant YouTube Music integration provider.
 *
 * Uses ONLY permitted mechanisms:
 * - Official Android Intents & App Links (music.youtube.com)
 * - Official YouTube Data API v3 (when user configures an API key)
 * - Official YouTube oEmbed endpoint for link metadata resolution
 *
 * Strictly NEVER scrapes accounts, extracts audio streams, downloads unauthorized media,
 * or bypasses ads/subscriptions/background playback restrictions.
 */
class YouTubeMusicProvider(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val dao: LumeDao,
    private val tokenStore: SecureTokenStore,
    private val preferencesRepository: LumePreferencesRepository
) : MusicProvider {

    private val json = Json { ignoreUnknownKeys = true }

    override val source: TrackSource = TrackSource.YOUTUBE_MUSIC
    override val displayName: String = "YouTube Music"

    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        canPlayInApp = false,
        canQueueInApp = false,
        canEditMetadata = false,
        canSearch = true,
        canOpenExternal = true,
        supportsAudioEffects = false,
        supportsOffline = false
    )

    val savedLinks: Flow<List<ExternalMusicItem>> = dao.observeYouTubeMusicLinks().map { entities ->
        entities.map { entity ->
            ExternalMusicItem(
                id = entity.id,
                title = entity.title,
                artist = entity.artist,
                artworkUrl = entity.thumbnailUrl,
                externalUrl = entity.url,
                source = TrackSource.YOUTUBE_MUSIC,
                isPlaylist = entity.isPlaylist,
                linkedLocalTrackId = entity.linkedLocalTrackId
            )
        }
    }

    override fun isAvailable(): Boolean = isYouTubeMusicAppInstalled() || isDataApiConfigured()

    fun isYouTubeMusicAppInstalled(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    YOUTUBE_MUSIC_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(YOUTUBE_MUSIC_PACKAGE, 0)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun isDataApiConfigured(): Boolean = tokenStore.getYouTubeApiKey().isNotBlank()

    fun currentStatus(): YouTubeMusicEnvironmentStatus {
        return YouTubeMusicEnvironmentStatus(
            isAppInstalled = isYouTubeMusicAppInstalled(),
            isDataApiConfigured = isDataApiConfigured(),
            openBehavior = preferencesRepository.settings.value.youtubeOpenBehavior
        )
    }

    fun openYouTubeMusicHome(): Boolean {
        val behavior = preferencesRepository.settings.value.youtubeOpenBehavior
        if (behavior == ExternalOpenBehavior.APP_FIRST && isYouTubeMusicAppInstalled()) {
            val launch = context.packageManager.getLaunchIntentForPackage(YOUTUBE_MUSIC_PACKAGE)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return try {
                    context.startActivity(launch)
                    true
                } catch (_: Throwable) {
                    openExternally(YOUTUBE_MUSIC_WEB_HOME)
                }
            }
        }
        return openExternally(YOUTUBE_MUSIC_WEB_HOME)
    }

    fun openSearchInYouTubeMusic(query: String): Boolean {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return openExternally("https://music.youtube.com/search?q=$encoded")
    }

    override fun openExternally(urlOrId: String): Boolean {
        val normalizedUrl = normalizeYouTubeMusicUrl(urlOrId) ?: return false
        val behavior = preferencesRepository.settings.value.youtubeOpenBehavior
        val uri = Uri.parse(normalizedUrl)

        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (behavior == ExternalOpenBehavior.APP_FIRST && isYouTubeMusicAppInstalled()) {
                    setPackage(YOUTUBE_MUSIC_PACKAGE)
                }
            }
            if (behavior == ExternalOpenBehavior.ASK) {
                val chooser = Intent.createChooser(intent, "Abrir com").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            } else {
                try {
                    context.startActivity(intent)
                } catch (_: Throwable) {
                    // Fallback to system browser if package intent fails
                    val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallback)
                }
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Searches music using the official YouTube Data API v3 (videoCategoryId=10) when configured.
     * Returns empty list gracefully if no API key is configured (UI offers direct official search button).
     */
    override suspend fun search(query: String): List<ExternalMusicItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val apiKey = tokenStore.getYouTubeApiKey()
        if (clean.isEmpty() || apiKey.isBlank()) return@withContext emptyList()

        try {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://www.googleapis.com/youtube/v3/search" +
                "?part=snippet&type=video&videoCategoryId=10&maxResults=12&q=$encoded&key=$apiKey"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string().orEmpty()
                val items = json.parseToJsonElement(body).jsonObject["items"]?.jsonArray ?: return@withContext emptyList()

                items.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val videoId = obj["id"]?.jsonObject?.get("videoId")?.jsonPrimitive?.content
                        ?: return@mapNotNull null
                    val snippet = obj["snippet"]?.jsonObject ?: return@mapNotNull null
                    val title = decodeHtmlEntities(snippet["title"]?.jsonPrimitive?.content.orEmpty())
                    val channel = decodeHtmlEntities(snippet["channelTitle"]?.jsonPrimitive?.content.orEmpty())
                        .removeSuffix(" - Topic")
                    val thumbs = snippet["thumbnails"]?.jsonObject
                    val thumbUrl = thumbs?.get("high")?.jsonObject?.get("url")?.jsonPrimitive?.content
                        ?: thumbs?.get("medium")?.jsonObject?.get("url")?.jsonPrimitive?.content
                        ?: thumbs?.get("default")?.jsonObject?.get("url")?.jsonPrimitive?.content

                    ExternalMusicItem(
                        id = "ytm:$videoId",
                        title = title.ifBlank { "Faixa no YouTube Music" },
                        artist = channel.ifBlank { "YouTube Music" },
                        artworkUrl = thumbUrl,
                        externalUrl = "https://music.youtube.com/watch?v=$videoId",
                        source = TrackSource.YOUTUBE_MUSIC,
                        isPlaylist = false
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Resolves public metadata for a pasted YouTube / YouTube Music URL using the official
     * YouTube oEmbed endpoint (no API key needed, no scraping), then persists it to Room.
     */
    suspend fun saveLink(
        rawUrl: String,
        customTitle: String? = null,
        customArtist: String? = null,
        linkedLocalTrackId: String? = null
    ): ExternalMusicItem? = withContext(Dispatchers.IO) {
        val normalized = normalizeYouTubeMusicUrl(rawUrl) ?: return@withContext null
        val isPlaylist = normalized.contains("list=") && !normalized.contains("watch?v=")

        val oembed = fetchOEmbedMetadata(normalized)
        val title = customTitle?.takeIf { it.isNotBlank() }
            ?: oembed?.first?.takeIf { it.isNotBlank() }
            ?: if (isPlaylist) "Playlist do YouTube Music" else "Música do YouTube Music"
        val artist = customArtist?.takeIf { it.isNotBlank() }
            ?: oembed?.second?.removeSuffix(" - Topic")?.takeIf { it.isNotBlank() }
            ?: "YouTube Music"
        val thumb = oembed?.third

        val id = "ytm_link:${normalized.hashCode().toUInt()}"
        val entity = YouTubeMusicLinkEntity(
            id = id,
            title = title,
            artist = artist,
            url = normalized,
            thumbnailUrl = thumb,
            isPlaylist = isPlaylist,
            linkedLocalTrackId = linkedLocalTrackId,
            addedAt = System.currentTimeMillis()
        )
        dao.upsertYouTubeMusicLink(entity)

        ExternalMusicItem(
            id = entity.id,
            title = entity.title,
            artist = entity.artist,
            artworkUrl = entity.thumbnailUrl,
            externalUrl = entity.url,
            source = TrackSource.YOUTUBE_MUSIC,
            isPlaylist = entity.isPlaylist,
            linkedLocalTrackId = entity.linkedLocalTrackId
        )
    }

    suspend fun removeSavedLink(id: String) = withContext(Dispatchers.IO) {
        dao.deleteYouTubeMusicLink(id)
    }

    suspend fun unlinkLocalTrack(trackId: String) = withContext(Dispatchers.IO) {
        dao.unlinkYouTubeMusicForTrack(trackId)
    }

    private fun fetchOEmbedMetadata(url: String): Triple<String, String, String?>? {
        return try {
            val encoded = URLEncoder.encode(url, "UTF-8")
            val oembedUrl = "https://www.youtube.com/oembed?url=$encoded&format=json"
            val req = Request.Builder().url(oembedUrl).header("User-Agent", USER_AGENT).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
                val author = obj["author_name"]?.jsonPrimitive?.content.orEmpty()
                val thumb = obj["thumbnail_url"]?.jsonPrimitive?.content
                Triple(title, author, thumb)
            }
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        const val YOUTUBE_MUSIC_PACKAGE = "com.google.android.apps.youtube.music"
        const val YOUTUBE_MUSIC_WEB_HOME = "https://music.youtube.com"
        private const val USER_AGENT = "LumePlayer/2.0 (Android)"

        fun normalizeYouTubeMusicUrl(input: String): String? {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
                val lower = trimmed.lowercase()
                val isYouTube = lower.contains("music.youtube.com") ||
                    lower.contains("youtube.com") ||
                    lower.contains("youtu.be/")
                if (!isYouTube) return null
                return trimmed
                    .replace("https://www.youtube.com/", "https://music.youtube.com/")
                    .replace("https://m.youtube.com/", "https://music.youtube.com/")
                    .let { url ->
                        if (url.contains("youtu.be/")) {
                            val id = url.substringAfter("youtu.be/").substringBefore("?").substringBefore("&")
                            if (id.isNotBlank()) "https://music.youtube.com/watch?v=$id" else url
                        } else {
                            url
                        }
                    }
            }
            // Allow bare 11-char video ID
            if (trimmed.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) {
                return "https://music.youtube.com/watch?v=$trimmed"
            }
            return null
        }

        private fun decodeHtmlEntities(raw: String): String {
            return raw
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
        }
    }
}
