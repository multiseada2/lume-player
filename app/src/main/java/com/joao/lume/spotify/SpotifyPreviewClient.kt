package com.joao.lume.spotify

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

data class SpotifyPreviewTrackItem(
    val position: Int,
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val externalUrl: String,
    val isAvailable: Boolean = true
)

data class SpotifyPreviewData(
    val link: SpotifyParsedLink,
    val title: String,
    val subtitle: String,
    val description: String = "",
    val artworkUrl: String? = null,
    val tracks: List<SpotifyPreviewTrackItem> = emptyList(),
    val totalTracks: Int = 0,
    val nextOffset: Int? = null,
    val isAuthenticatedFetch: Boolean = false,
    val sourceLabel: String = "Spotify oEmbed (sem login)"
) {
    val hasMore: Boolean get() = nextOffset != null
}

sealed interface SpotifyPreviewState {
    data object Idle : SpotifyPreviewState
    data class Loading(val rawInput: String) : SpotifyPreviewState
    data class Ready(
        val data: SpotifyPreviewData,
        val isLoadingMore: Boolean = false,
        val loadMoreError: String? = null
    ) : SpotifyPreviewState
    data class ShortLinkNotice(val url: String) : SpotifyPreviewState
    data class Error(
        val rawInput: String,
        val message: String,
        val fallbackUrl: String? = null
    ) : SpotifyPreviewState
}

/**
 * Fetches Spotify link previews honestly:
 * - Pre-OAuth: uses public `https://open.spotify.com/oembed?url=...` (title + artwork).
 * - With OAuth PKCE token: uses official Spotify Web API (`/v1/tracks`, `/v1/albums`, `/v1/playlists`, `/v1/artists`)
 *   including paginated tracklists (`/items` with `/tracks` fallback).
 */
class SpotifyPreviewClient(
    private val httpClient: OkHttpClient
) {
    suspend fun fetchPreview(
        link: SpotifyParsedLink,
        accessToken: String?
    ): Result<SpotifyPreviewData> = withContext(Dispatchers.IO) {
        if (!link.type.supportsInAppPreview) {
            return@withContext fetchOEmbed(link)
        }

        if (!accessToken.isNullOrBlank()) {
            val authedResult = when (link.type) {
                SpotifyEntityType.TRACK -> fetchTrackAuthed(link, accessToken)
                SpotifyEntityType.ALBUM -> fetchAlbumAuthed(link, accessToken)
                SpotifyEntityType.PLAYLIST -> fetchPlaylistAuthed(link, accessToken)
                SpotifyEntityType.ARTIST -> fetchArtistAuthed(link, accessToken)
                else -> fetchOEmbed(link)
            }
            if (authedResult.isSuccess) {
                return@withContext authedResult
            }
            // Fall back to public oEmbed if Web API fails (e.g., 403 personal tier / expired token)
            val oembed = fetchOEmbed(link)
            if (oembed.isSuccess) {
                val errMsg = authedResult.exceptionOrNull()?.message.orEmpty()
                return@withContext Result.success(
                    oembed.getOrThrow().copy(
                        description = if (errMsg.isNotBlank()) {
                            "Prévia pública via oEmbed (Web API retornou: $errMsg)."
                        } else {
                            "Prévia pública via oEmbed."
                        }
                    )
                )
            }
            return@withContext authedResult
        }

        fetchOEmbed(link)
    }

    suspend fun fetchMoreTracks(
        current: SpotifyPreviewData,
        accessToken: String?
    ): Result<SpotifyPreviewData> = withContext(Dispatchers.IO) {
        val offset = current.nextOffset ?: return@withContext Result.success(current)
        if (accessToken.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Conecte sua conta Spotify para carregar mais faixas."))
        }
        when (current.link.type) {
            SpotifyEntityType.ALBUM -> {
                val page = executeGet(
                    "https://api.spotify.com/v1/albums/${current.link.id}/tracks?limit=50&offset=$offset",
                    accessToken
                )
                page.map { body ->
                    val parsed = parseAlbumTracksPage(body, offset, current.title, current.artworkUrl)
                    current.copy(
                        tracks = current.tracks + parsed.items,
                        totalTracks = parsed.total.coerceAtLeast(current.tracks.size + parsed.items.size),
                        nextOffset = parsed.nextOffset
                    )
                }
            }
            SpotifyEntityType.PLAYLIST -> {
                val primary = executeGet(
                    "https://api.spotify.com/v1/playlists/${current.link.id}/items?limit=50&offset=$offset",
                    accessToken
                )
                val response = if (primary.isSuccess) {
                    primary
                } else {
                    executeGet(
                        "https://api.spotify.com/v1/playlists/${current.link.id}/tracks?limit=50&offset=$offset",
                        accessToken
                    )
                }
                response.map { body ->
                    val parsed = parsePlaylistItemsPage(body, offset)
                    current.copy(
                        tracks = current.tracks + parsed.items,
                        totalTracks = parsed.total.coerceAtLeast(current.tracks.size + parsed.items.size),
                        nextOffset = parsed.nextOffset
                    )
                }
            }
            else -> Result.success(current)
        }
    }

    private fun fetchOEmbed(link: SpotifyParsedLink): Result<SpotifyPreviewData> {
        val encoded = URLEncoder.encode(link.canonicalUrl, Charsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://open.spotify.com/oembed?url=$encoded")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Spotify oEmbed HTTP ${resp.code}")
                }
                parseOEmbedResponse(link, body)
                    ?: throw IllegalStateException("Resposta oEmbed do Spotify incompleta.")
            }
        }
    }

    private fun fetchTrackAuthed(link: SpotifyParsedLink, token: String): Result<SpotifyPreviewData> {
        return executeGet("https://api.spotify.com/v1/tracks/${link.id}", token).mapCatching { body ->
            parseTrackDetail(link, body)
                ?: throw IllegalStateException("Não foi possível ler os dados da faixa.")
        }
    }

    private fun fetchAlbumAuthed(link: SpotifyParsedLink, token: String): Result<SpotifyPreviewData> {
        return executeGet("https://api.spotify.com/v1/albums/${link.id}", token).mapCatching { body ->
            parseAlbumDetail(link, body)
                ?: throw IllegalStateException("Não foi possível ler os dados do álbum.")
        }
    }

    private fun fetchPlaylistAuthed(link: SpotifyParsedLink, token: String): Result<SpotifyPreviewData> {
        val metaRes = executeGet("https://api.spotify.com/v1/playlists/${link.id}", token)
        return metaRes.mapCatching { body ->
            val base = parsePlaylistDetail(link, body)
                ?: throw IllegalStateException("Não foi possível ler os dados da playlist.")
            if (base.tracks.isNotEmpty()) {
                base
            } else {
                // Explicitly query /items (2026 endpoint) or /tracks fallback
                val itemsBody = executeGet(
                    "https://api.spotify.com/v1/playlists/${link.id}/items?limit=50&offset=0",
                    token
                ).getOrNull() ?: executeGet(
                    "https://api.spotify.com/v1/playlists/${link.id}/tracks?limit=50&offset=0",
                    token
                ).getOrNull()
                if (itemsBody != null) {
                    val page = parsePlaylistItemsPage(itemsBody, 0)
                    base.copy(
                        tracks = page.items,
                        totalTracks = page.total.coerceAtLeast(page.items.size),
                        nextOffset = page.nextOffset
                    )
                } else {
                    base
                }
            }
        }
    }

    private fun fetchArtistAuthed(link: SpotifyParsedLink, token: String): Result<SpotifyPreviewData> {
        return executeGet("https://api.spotify.com/v1/artists/${link.id}", token).mapCatching { body ->
            parseArtistDetail(link, body)
                ?: throw IllegalStateException("Não foi possível ler os dados do artista.")
        }
    }

    private fun executeGet(url: String, token: String): Result<String> {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val apiErr = SpotifyOAuthPkce.parseApiErrorMessage(body)
                    val detail = apiErr?.let { " — $it" }.orEmpty()
                    throw IllegalStateException("HTTP ${resp.code}$detail")
                }
                body
            }
        }
    }

    internal data class TracksPage(
        val items: List<SpotifyPreviewTrackItem>,
        val total: Int,
        val nextOffset: Int?
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parseOEmbedResponse(link: SpotifyParsedLink, rawJson: String): SpotifyPreviewData? {
            return runCatching {
                val root = json.parseToJsonElement(rawJson).jsonObject
                val title = root["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return null
                val thumbnail = root["thumbnail_url"]?.jsonPrimitive?.contentOrNull
                val author = root["author_name"]?.jsonPrimitive?.contentOrNull
                    ?: root["provider_name"]?.jsonPrimitive?.contentOrNull
                    ?: "Spotify"
                SpotifyPreviewData(
                    link = link,
                    title = title,
                    subtitle = "${link.type.labelPt} • $author",
                    description = "Conecte sua conta Spotify via OAuth PKCE para visualizar lista completa de faixas de álbuns e playlists.",
                    artworkUrl = thumbnail,
                    isAuthenticatedFetch = false,
                    sourceLabel = "Spotify oEmbed (prévia pública)"
                )
            }.getOrNull()
        }

        fun parseTrackDetail(link: SpotifyParsedLink, rawJson: String): SpotifyPreviewData? {
            return runCatching {
                val obj = json.parseToJsonElement(rawJson).jsonObject
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
                val artists = extractArtists(obj["artists"])
                val albumObj = obj["album"] as? JsonObject
                val albumName = albumObj?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val artUrl = extractFirstImage(albumObj?.get("images"))
                val durationMs = obj["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L
                val externalUrl = (obj["external_urls"] as? JsonObject)
                    ?.get("spotify")?.jsonPrimitive?.contentOrNull ?: link.canonicalUrl
                val item = SpotifyPreviewTrackItem(
                    position = 1,
                    id = obj["id"]?.jsonPrimitive?.contentOrNull ?: link.id,
                    title = title,
                    artist = artists,
                    album = albumName,
                    durationMs = durationMs,
                    artworkUrl = artUrl,
                    externalUrl = externalUrl,
                    isAvailable = obj["is_playable"]?.jsonPrimitive?.booleanOrNull ?: true
                )
                SpotifyPreviewData(
                    link = link,
                    title = title,
                    subtitle = listOf(artists, albumName).filter { it.isNotBlank() }.joinToString(" • "),
                    artworkUrl = artUrl,
                    tracks = listOf(item),
                    totalTracks = 1,
                    isAuthenticatedFetch = true,
                    sourceLabel = "Spotify Web API"
                )
            }.getOrNull()
        }

        fun parseAlbumDetail(link: SpotifyParsedLink, rawJson: String): SpotifyPreviewData? {
            return runCatching {
                val obj = json.parseToJsonElement(rawJson).jsonObject
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
                val artists = extractArtists(obj["artists"])
                val releaseDate = obj["release_date"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val artUrl = extractFirstImage(obj["images"])
                val tracksObj = obj["tracks"] as? JsonObject
                val page = if (tracksObj != null) {
                    parseAlbumTracksPageObj(tracksObj, 0, title, artUrl)
                } else {
                    TracksPage(emptyList(), 0, null)
                }
                val total = obj["total_tracks"]?.jsonPrimitive?.intOrNull ?: page.total
                SpotifyPreviewData(
                    link = link,
                    title = title,
                    subtitle = listOf(artists, releaseDate.take(4)).filter { it.isNotBlank() }.joinToString(" • "),
                    description = "$total faixas no álbum",
                    artworkUrl = artUrl,
                    tracks = page.items,
                    totalTracks = total,
                    nextOffset = page.nextOffset,
                    isAuthenticatedFetch = true,
                    sourceLabel = "Spotify Web API"
                )
            }.getOrNull()
        }

        internal fun parseAlbumTracksPage(
            rawJson: String,
            offset: Int,
            albumTitle: String,
            albumArtworkUrl: String?
        ): TracksPage {
            return runCatching {
                val obj = json.parseToJsonElement(rawJson).jsonObject
                parseAlbumTracksPageObj(obj, offset, albumTitle, albumArtworkUrl)
            }.getOrDefault(TracksPage(emptyList(), 0, null))
        }

        private fun parseAlbumTracksPageObj(
            obj: JsonObject,
            offset: Int,
            albumTitle: String,
            albumArtworkUrl: String?
        ): TracksPage {
            val itemsArray = obj["items"] as? JsonArray ?: JsonArray(emptyList())
            val total = obj["total"]?.jsonPrimitive?.intOrNull ?: (offset + itemsArray.size)
            val hasNext = obj["next"]?.jsonPrimitive?.contentOrNull != null
            val parsed = itemsArray.mapIndexedNotNull { idx, elem ->
                val t = elem as? JsonObject ?: return@mapIndexedNotNull null
                val id = t["id"]?.jsonPrimitive?.contentOrNull ?: "album_track_${offset + idx}"
                val name = t["name"]?.jsonPrimitive?.contentOrNull ?: "Faixa indisponível"
                val artists = extractArtists(t["artists"])
                val duration = t["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L
                val url = (t["external_urls"] as? JsonObject)?.get("spotify")?.jsonPrimitive?.contentOrNull
                    ?: "https://open.spotify.com/track/$id"
                SpotifyPreviewTrackItem(
                    position = offset + idx + 1,
                    id = id,
                    title = name,
                    artist = artists,
                    album = albumTitle,
                    durationMs = duration,
                    artworkUrl = albumArtworkUrl,
                    externalUrl = url,
                    isAvailable = t["is_playable"]?.jsonPrimitive?.booleanOrNull ?: true
                )
            }
            val nextOffset = if (hasNext && offset + parsed.size < total) offset + parsed.size else null
            return TracksPage(parsed, total, nextOffset)
        }

        fun parsePlaylistDetail(link: SpotifyParsedLink, rawJson: String): SpotifyPreviewData? {
            return runCatching {
                val obj = json.parseToJsonElement(rawJson).jsonObject
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
                val owner = (obj["owner"] as? JsonObject)?.get("display_name")?.jsonPrimitive?.contentOrNull
                    ?: "Spotify"
                val desc = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val artUrl = extractFirstImage(obj["images"])
                val tracksObj = (obj["items"] as? JsonObject) ?: (obj["tracks"] as? JsonObject)
                val page = if (tracksObj != null && tracksObj["items"] is JsonArray) {
                    parsePlaylistItemsPageObj(tracksObj, 0)
                } else {
                    val totalOnly = tracksObj?.get("total")?.jsonPrimitive?.intOrNull ?: 0
                    TracksPage(emptyList(), totalOnly, null)
                }
                SpotifyPreviewData(
                    link = link,
                    title = title,
                    subtitle = "Playlist • por $owner",
                    description = desc,
                    artworkUrl = artUrl,
                    tracks = page.items,
                    totalTracks = page.total,
                    nextOffset = page.nextOffset,
                    isAuthenticatedFetch = true,
                    sourceLabel = "Spotify Web API"
                )
            }.getOrNull()
        }

        internal fun parsePlaylistItemsPage(rawJson: String, offset: Int): TracksPage {
            return runCatching {
                val obj = json.parseToJsonElement(rawJson).jsonObject
                parsePlaylistItemsPageObj(obj, offset)
            }.getOrDefault(TracksPage(emptyList(), 0, null))
        }

        private fun parsePlaylistItemsPageObj(obj: JsonObject, offset: Int): TracksPage {
            val itemsArray = obj["items"] as? JsonArray ?: JsonArray(emptyList())
            val total = obj["total"]?.jsonPrimitive?.intOrNull ?: (offset + itemsArray.size)
            val hasNext = obj["next"]?.jsonPrimitive?.contentOrNull != null
            val parsed = itemsArray.mapIndexed { idx, elem ->
                val wrapper = elem as? JsonObject
                val trackObj = (wrapper?.get("track") as? JsonObject)
                    ?: (wrapper?.get("item") as? JsonObject)
                if (trackObj == null) {
                    SpotifyPreviewTrackItem(
                        position = offset + idx + 1,
                        id = "unavailable_${offset + idx}",
                        title = "Faixa indisponível ou removida",
                        artist = "Indisponível no catálogo",
                        album = "",
                        durationMs = 0L,
                        artworkUrl = null,
                        externalUrl = "",
                        isAvailable = false
                    )
                } else {
                    val id = trackObj["id"]?.jsonPrimitive?.contentOrNull ?: "pl_track_${offset + idx}"
                    val name = trackObj["name"]?.jsonPrimitive?.contentOrNull ?: "Faixa indisponível"
                    val artists = extractArtists(trackObj["artists"])
                    val albumObj = trackObj["album"] as? JsonObject
                    val albumName = albumObj?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val artUrl = extractFirstImage(albumObj?.get("images"))
                    val duration = trackObj["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L
                    val url = (trackObj["external_urls"] as? JsonObject)?.get("spotify")?.jsonPrimitive?.contentOrNull
                        ?: "https://open.spotify.com/track/$id"
                    val isLocal = trackObj["is_local"]?.jsonPrimitive?.booleanOrNull == true
                    val isPlayable = (trackObj["is_playable"]?.jsonPrimitive?.booleanOrNull ?: true) && !isLocal
                    SpotifyPreviewTrackItem(
                        position = offset + idx + 1,
                        id = id,
                        title = name,
                        artist = artists,
                        album = albumName,
                        durationMs = duration,
                        artworkUrl = artUrl,
                        externalUrl = url,
                        isAvailable = isPlayable
                    )
                }
            }
            val nextOffset = if (hasNext && offset + parsed.size < total) offset + parsed.size else null
            return TracksPage(parsed, total, nextOffset)
        }

        fun parseArtistDetail(link: SpotifyParsedLink, rawJson: String): SpotifyPreviewData? {
            return runCatching {
                val obj = json.parseToJsonElement(rawJson).jsonObject
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
                val genres = (obj["genres"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    ?.take(3)
                    ?.joinToString(" • ")
                    .orEmpty()
                val followers = (obj["followers"] as? JsonObject)?.get("total")?.jsonPrimitive?.intOrNull
                val artUrl = extractFirstImage(obj["images"])
                val sub = listOfNotNull(
                    "Artista",
                    followers?.let { "$it seguidores" }
                ).joinToString(" • ")
                SpotifyPreviewData(
                    link = link,
                    title = name,
                    subtitle = sub,
                    description = genres,
                    artworkUrl = artUrl,
                    isAuthenticatedFetch = true,
                    sourceLabel = "Spotify Web API"
                )
            }.getOrNull()
        }

        private fun extractArtists(element: JsonElement?): String {
            val arr = element as? JsonArray ?: return ""
            return arr.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }
                .joinToString(", ")
        }

        private fun extractFirstImage(element: JsonElement?): String? {
            val arr = element as? JsonArray ?: return null
            return (arr.firstOrNull() as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull
        }
    }
}
