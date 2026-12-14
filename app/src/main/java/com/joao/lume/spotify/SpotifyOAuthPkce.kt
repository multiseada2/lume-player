package com.joao.lume.spotify

import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.TrackSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class SpotifyPkceChallenge(
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String
)

data class SpotifyTokenResponse(
    val accessToken: String,
    val refreshToken: String?,
    val expiresInSec: Long,
    val scope: String
)

data class SpotifyUserProfile(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val product: String? = null
)

data class SpotifyLibrarySnapshot(
    val profile: SpotifyUserProfile? = null,
    val playlists: List<ExternalMusicItem> = emptyList(),
    val savedTracks: List<ExternalMusicItem> = emptyList(),
    val errorMessage: String? = null
)

sealed interface SpotifyCallbackParseResult {
    data class Success(val code: String, val state: String) : SpotifyCallbackParseResult
    data class Denied(val error: String, val description: String?) : SpotifyCallbackParseResult
    data class InvalidState(val expected: String, val received: String?) : SpotifyCallbackParseResult
    data object InvalidUri : SpotifyCallbackParseResult
}

/**
 * Pure-JVM OAuth 2.0 Authorization Code with PKCE (RFC 7636) helper and
 * official Spotify Web API JSON parsers (updated for 2026 Web API Personal tier limits).
 */
object SpotifyOAuthPkce {

    const val REDIRECT_URI = "lume://spotify-callback"
    const val AUTHORIZE_ENDPOINT = "https://accounts.spotify.com/authorize"
    const val TOKEN_ENDPOINT = "https://accounts.spotify.com/api/token"
    const val ME_ENDPOINT = "https://api.spotify.com/v1/me"
    const val ME_PLAYLISTS_ENDPOINT = "https://api.spotify.com/v1/me/playlists"
    const val ME_TRACKS_ENDPOINT = "https://api.spotify.com/v1/me/tracks"
    const val SEARCH_ENDPOINT = "https://api.spotify.com/v1/search"

    /** Spotify Web API Personal tier caps GET /v1/search limit to 10 (Feb 2026 changelog). */
    const val MAX_SEARCH_LIMIT = 10

    val DEFAULT_SCOPES = listOf(
        "user-read-private",
        "user-library-read",
        "playlist-read-private",
        "playlist-read-collaborative",
        "user-read-playback-state"
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val secureRandom = SecureRandom()

    fun generateChallenge(): SpotifyPkceChallenge {
        val verifierBytes = ByteArray(48)
        secureRandom.nextBytes(verifierBytes)
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes)

        val stateBytes = ByteArray(16)
        secureRandom.nextBytes(stateBytes)
        val state = Base64.getUrlEncoder().withoutPadding().encodeToString(stateBytes)

        return SpotifyPkceChallenge(
            codeVerifier = verifier,
            codeChallenge = computeS256Challenge(verifier),
            state = state
        )
    }

    fun computeS256Challenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildAuthorizeUrl(
        clientId: String,
        challenge: SpotifyPkceChallenge,
        redirectUri: String = REDIRECT_URI,
        scopes: List<String> = DEFAULT_SCOPES
    ): String {
        val enc = { v: String -> URLEncoder.encode(v, "UTF-8") }
        return "$AUTHORIZE_ENDPOINT" +
            "?client_id=${enc(clientId)}" +
            "&response_type=code" +
            "&redirect_uri=${enc(redirectUri)}" +
            "&code_challenge_method=S256" +
            "&code_challenge=${enc(challenge.codeChallenge)}" +
            "&state=${enc(challenge.state)}" +
            "&scope=${enc(scopes.joinToString(" "))}"
    }

    fun parseCallbackUri(callbackUrl: String, expectedState: String): SpotifyCallbackParseResult {
        val query = callbackUrl.substringAfter("?", "").substringBefore("#")
        if (query.isEmpty()) return SpotifyCallbackParseResult.InvalidUri
        val params = query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) {
                null
            } else {
                val k = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }
                    .getOrDefault(pair.substring(0, idx))
                val v = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }
                    .getOrDefault(pair.substring(idx + 1))
                k to v
            }
        }.toMap()

        val error = params["error"]
        if (!error.isNullOrBlank()) {
            return SpotifyCallbackParseResult.Denied(error, params["error_description"])
        }

        val state = params["state"]
        if (state != expectedState) {
            return SpotifyCallbackParseResult.InvalidState(expectedState, state)
        }

        val code = params["code"]?.takeIf { it.isNotBlank() } ?: return SpotifyCallbackParseResult.InvalidUri
        return SpotifyCallbackParseResult.Success(code = code, state = state)
    }

    fun parseTokenResponse(body: String): SpotifyTokenResponse? {
        return runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            val accessToken = obj["access_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val expiresIn = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
            val scope = obj["scope"]?.jsonPrimitive?.contentOrNull.orEmpty()
            SpotifyTokenResponse(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresInSec = expiresIn,
                scope = scope
            )
        }.getOrNull()
    }

    fun parseApiErrorMessage(body: String): String? {
        if (body.isBlank()) return null
        return runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            val errDesc = obj["error_description"]?.jsonPrimitive?.contentOrNull
            if (!errDesc.isNullOrBlank()) return errDesc
            val errElem = obj["error"]
            when (errElem) {
                is JsonObject -> errElem["message"]?.jsonPrimitive?.contentOrNull
                is JsonPrimitive -> errElem.contentOrNull
                else -> null
            }
        }.getOrNull()
    }

    fun parseUserProfileResponse(body: String): SpotifyUserProfile? {
        return runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull
                ?: obj["account_id"]?.jsonPrimitive?.contentOrNull
                ?: return null
            val displayName = obj["display_name"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: id
            val avatarUrl = (obj["images"] as? JsonArray)
                ?.firstOrNull()
                ?.let { it as? JsonObject }
                ?.get("url")?.jsonPrimitive?.contentOrNull
            val product = obj["product"]?.jsonPrimitive?.contentOrNull
            SpotifyUserProfile(
                id = id,
                displayName = displayName,
                avatarUrl = avatarUrl,
                product = product
            )
        }.getOrNull()
    }

    fun parseUserPlaylistsResponse(body: String): List<ExternalMusicItem> {
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val items = root["items"] as? JsonArray ?: return emptyList()
            items.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val owner = (obj["owner"] as? JsonObject)
                    ?.get("display_name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val totalTracks = (obj["items"] as? JsonObject)?.get("total")?.jsonPrimitive?.intOrNull
                    ?: (obj["tracks"] as? JsonObject)?.get("total")?.jsonPrimitive?.intOrNull
                val artworkUrl = (obj["images"] as? JsonArray)
                    ?.firstOrNull()
                    ?.let { it as? JsonObject }
                    ?.get("url")?.jsonPrimitive?.contentOrNull
                val externalUrl = (obj["external_urls"] as? JsonObject)
                    ?.get("spotify")?.jsonPrimitive?.contentOrNull
                    ?: "https://open.spotify.com/playlist/$id"

                val subtitle = buildString {
                    if (owner.isNotBlank()) append(owner)
                    if (totalTracks != null) {
                        if (isNotEmpty()) append(" • ")
                        append("$totalTracks faixas")
                    }
                }.ifBlank { "Playlist do Spotify" }

                ExternalMusicItem(
                    id = "spotify:playlist:$id",
                    title = name.ifBlank { "Playlist no Spotify" },
                    artist = subtitle,
                    album = "Spotify Playlist",
                    artworkUrl = artworkUrl,
                    externalUrl = externalUrl,
                    source = TrackSource.SPOTIFY,
                    durationMs = 0L,
                    isPlaylist = true
                )
            }
        }.getOrDefault(emptyList())
    }

    fun parseSavedTracksResponse(body: String): List<ExternalMusicItem> {
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val items = root["items"] as? JsonArray ?: return emptyList()
            items.mapNotNull { elem ->
                val wrapper = elem as? JsonObject ?: return@mapNotNull null
                val trackObj = wrapper["track"] as? JsonObject ?: return@mapNotNull null
                parseTrackObject(trackObj)
            }
        }.getOrDefault(emptyList())
    }

    fun parseSearchTracksResponse(body: String): List<ExternalMusicItem> {
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val items = (root["tracks"] as? JsonObject)?.get("items") as? JsonArray ?: return emptyList()
            items.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                parseTrackObject(obj)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseTrackObject(obj: JsonObject): ExternalMusicItem? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val artists = (obj["artists"] as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }
            ?.joinToString(", ")
            .orEmpty()
        val albumObj = obj["album"] as? JsonObject
        val albumName = albumObj?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
        val artworkUrl = (albumObj?.get("images") as? JsonArray)
            ?.firstOrNull()
            ?.let { it as? JsonObject }
            ?.get("url")?.jsonPrimitive?.contentOrNull
        val durationMs = obj["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L
        val externalUrl = (obj["external_urls"] as? JsonObject)
            ?.get("spotify")?.jsonPrimitive?.contentOrNull
            ?: "https://open.spotify.com/track/$id"

        return ExternalMusicItem(
            id = "spotify:track:$id",
            title = name.ifBlank { "Faixa no Spotify" },
            artist = artists.ifBlank { "Spotify" },
            album = albumName,
            artworkUrl = artworkUrl,
            externalUrl = externalUrl,
            source = TrackSource.SPOTIFY,
            durationMs = durationMs,
            isPlaylist = false
        )
    }
}
