package com.joao.lume.data.youtube

import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.TrackSource
import com.joao.lume.domain.provider.ExternalPlaylistPage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class YouTubeLinkKind {
    VIDEO,
    PLAYLIST,
    VIDEO_IN_PLAYLIST,
    INVALID
}

data class ParsedYouTubeLink(
    val kind: YouTubeLinkKind,
    val normalizedUrl: String?,
    val videoId: String? = null,
    val playlistId: String? = null
)

/**
 * Pure-JVM YouTube / YouTube Music URL parser, classifier, and official Data API v3
 * playlistItems JSON parser (preserving order, handling private/deleted videos and pagination).
 */
object YouTubeLinkParser {

    private val json = Json { ignoreUnknownKeys = true }
    private val videoIdRegex = Regex("^[a-zA-Z0-9_-]{11}$")
    private val playlistIdRegex = Regex("^[a-zA-Z0-9_-]{10,}$")

    fun parse(input: String): ParsedYouTubeLink {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ParsedYouTubeLink(YouTubeLinkKind.INVALID, null)

        // Bare 11-char video ID
        if (videoIdRegex.matches(trimmed)) {
            return ParsedYouTubeLink(
                kind = YouTubeLinkKind.VIDEO,
                normalizedUrl = "https://music.youtube.com/watch?v=$trimmed",
                videoId = trimmed
            )
        }

        // Bare playlist ID (PL..., OLAK5uy_..., RDCLAK..., UU...)
        if ((trimmed.startsWith("PL") || trimmed.startsWith("OLAK5uy_") || trimmed.startsWith("RDCLAK")) &&
            playlistIdRegex.matches(trimmed)
        ) {
            return ParsedYouTubeLink(
                kind = YouTubeLinkKind.PLAYLIST,
                normalizedUrl = "https://music.youtube.com/playlist?list=$trimmed",
                playlistId = trimmed
            )
        }

        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
            return ParsedYouTubeLink(YouTubeLinkKind.INVALID, null)
        }

        val lower = trimmed.lowercase()
        val isYouTubeHost = lower.contains("://music.youtube.com/") ||
            lower.contains("://www.youtube.com/") ||
            lower.contains("://youtube.com/") ||
            lower.contains("://m.youtube.com/") ||
            lower.contains("://youtu.be/")
        if (!isYouTubeHost) {
            return ParsedYouTubeLink(YouTubeLinkKind.INVALID, null)
        }

        val queryParams = extractQueryParams(trimmed)
        var videoId = queryParams["v"]?.takeIf { videoIdRegex.matches(it) }
        var playlistId = queryParams["list"]?.takeIf { playlistIdRegex.matches(it) }

        // Handle youtu.be/<videoId>
        if (videoId == null && lower.contains("://youtu.be/")) {
            val pathId = trimmed.substringAfter("youtu.be/")
                .substringBefore("?")
                .substringBefore("&")
                .substringBefore("/")
            if (videoIdRegex.matches(pathId)) {
                videoId = pathId
            }
        }

        // Handle music.youtube.com/browse/VL<playlistId>
        if (playlistId == null && trimmed.contains("/browse/VL")) {
            val vlId = trimmed.substringAfter("/browse/VL")
                .substringBefore("?")
                .substringBefore("&")
                .substringBefore("/")
            if (playlistIdRegex.matches(vlId)) {
                playlistId = vlId
            }
        }

        return when {
            videoId != null && playlistId != null -> ParsedYouTubeLink(
                kind = YouTubeLinkKind.VIDEO_IN_PLAYLIST,
                normalizedUrl = "https://music.youtube.com/watch?v=$videoId&list=$playlistId",
                videoId = videoId,
                playlistId = playlistId
            )
            playlistId != null -> ParsedYouTubeLink(
                kind = YouTubeLinkKind.PLAYLIST,
                normalizedUrl = "https://music.youtube.com/playlist?list=$playlistId",
                playlistId = playlistId
            )
            videoId != null -> ParsedYouTubeLink(
                kind = YouTubeLinkKind.VIDEO,
                normalizedUrl = "https://music.youtube.com/watch?v=$videoId",
                videoId = videoId
            )
            else -> ParsedYouTubeLink(
                kind = YouTubeLinkKind.VIDEO,
                normalizedUrl = trimmed
                    .replace("https://www.youtube.com/", "https://music.youtube.com/")
                    .replace("https://m.youtube.com/", "https://music.youtube.com/")
                    .replace("http://", "https://")
            )
        }
    }

    /**
     * Parses an official YouTube Data API v3 `playlistItems` JSON response.
     * - Preserves original playlist order
     * - Filters out "Private video" / "Deleted video" while counting them transparently
     * - Deduplicates repeated videoIds within the same page with stable namespaced IDs
     */
    fun parsePlaylistItemsResponse(
        body: String,
        playlistId: String,
        playlistTitle: String
    ): ExternalPlaylistPage {
        val root = json.parseToJsonElement(body).jsonObject
        val nextPageToken = root["nextPageToken"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        val totalResults = root["pageInfo"]?.jsonObject?.get("totalResults")?.jsonPrimitive?.intOrNull ?: 0
        val rawItems = root["items"]?.jsonArray ?: emptyList()

        val items = mutableListOf<ExternalMusicItem>()
        val seenPositions = mutableSetOf<String>()
        var unavailableCount = 0

        rawItems.forEachIndexed { idx, elem ->
            val obj = elem.jsonObject
            val snippet = obj["snippet"]?.jsonObject ?: return@forEachIndexed
            val titleRaw = decodeHtmlEntities(snippet["title"]?.jsonPrimitive?.content.orEmpty())
            val videoId = snippet["resourceId"]?.jsonObject?.get("videoId")?.jsonPrimitive?.content
                ?: obj["contentDetails"]?.jsonObject?.get("videoId")?.jsonPrimitive?.content

            val isUnavailable = videoId.isNullOrBlank() ||
                titleRaw.equals("Private video", ignoreCase = true) ||
                titleRaw.equals("Deleted video", ignoreCase = true)

            if (isUnavailable) {
                unavailableCount++
                return@forEachIndexed
            }

            val position = snippet["position"]?.jsonPrimitive?.intOrNull ?: idx
            val stableId = "ytm:pl:$playlistId:$position:$videoId"
            if (!seenPositions.add(stableId)) return@forEachIndexed

            val artistRaw = decodeHtmlEntities(
                snippet["videoOwnerChannelTitle"]?.jsonPrimitive?.content
                    ?: snippet["channelTitle"]?.jsonPrimitive?.content.orEmpty()
            ).removeSuffix(" - Topic")

            val thumbs = snippet["thumbnails"]?.jsonObject
            val thumbUrl = thumbs?.get("high")?.jsonObject?.get("url")?.jsonPrimitive?.content
                ?: thumbs?.get("medium")?.jsonObject?.get("url")?.jsonPrimitive?.content
                ?: thumbs?.get("default")?.jsonObject?.get("url")?.jsonPrimitive?.content

            items.add(
                ExternalMusicItem(
                    id = stableId,
                    title = titleRaw.ifBlank { "Faixa #${position + 1}" },
                    artist = artistRaw.ifBlank { "YouTube Music" },
                    album = playlistTitle,
                    artworkUrl = thumbUrl,
                    externalUrl = "https://music.youtube.com/watch?v=$videoId&list=$playlistId",
                    source = TrackSource.YOUTUBE_MUSIC,
                    isPlaylist = false
                )
            )
        }

        return ExternalPlaylistPage(
            source = TrackSource.YOUTUBE_MUSIC,
            playlistId = playlistId,
            title = playlistTitle,
            externalUrl = "https://music.youtube.com/playlist?list=$playlistId",
            items = items,
            nextPageToken = nextPageToken,
            totalResults = if (totalResults > 0) totalResults else items.size + unavailableCount,
            unavailableCount = unavailableCount
        )
    }

    fun decodeHtmlEntities(raw: String): String {
        return raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }

    private fun extractQueryParams(url: String): Map<String, String> {
        val query = url.substringAfter("?", "").substringBefore("#")
        if (query.isEmpty()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null else pair.substring(0, idx) to pair.substring(idx + 1)
        }.toMap()
    }
}
