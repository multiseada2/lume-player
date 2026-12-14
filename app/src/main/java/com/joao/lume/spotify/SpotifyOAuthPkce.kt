package com.joao.lume.spotify

import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.TrackSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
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

sealed interface SpotifyCallbackParseResult {
    data class Success(val code: String, val state: String) : SpotifyCallbackParseResult
    data class Denied(val error: String, val description: String?) : SpotifyCallbackParseResult
    data class InvalidState(val expected: String, val received: String?) : SpotifyCallbackParseResult
    data object InvalidUri : SpotifyCallbackParseResult
}

/**
 * Pure-JVM OAuth 2.0 Authorization Code with PKCE (RFC 7636) helper and
 * official Spotify Web API JSON parsers.
 */
object SpotifyOAuthPkce {

    const val REDIRECT_URI = "lume://spotify-callback"
    const val AUTHORIZE_ENDPOINT = "https://accounts.spotify.com/authorize"
    const val TOKEN_ENDPOINT = "https://accounts.spotify.com/api/token"
    const val SEARCH_ENDPOINT = "https://api.spotify.com/v1/search"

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
            if (idx <= 0) null else pair.substring(0, idx) to pair.substring(idx + 1)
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
            val accessToken = obj["access_token"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return null
            val refreshToken = obj["refresh_token"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            val expiresIn = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
            val scope = obj["scope"]?.jsonPrimitive?.content.orEmpty()
            SpotifyTokenResponse(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresInSec = expiresIn,
                scope = scope
            )
        }.getOrNull()
    }

    fun parseSearchTracksResponse(body: String): List<ExternalMusicItem> {
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val items = root["tracks"]?.jsonObject?.get("items")?.jsonArray ?: return emptyList()
            items.mapNotNull { elem ->
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                val artists = obj["artists"]?.jsonArray
                    ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }
                    ?.joinToString(", ")
                    .orEmpty()
                val albumObj = obj["album"]?.jsonObject
                val albumName = albumObj?.get("name")?.jsonPrimitive?.content.orEmpty()
                val artworkUrl = albumObj?.get("images")?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                val durationMs = obj["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L
                val externalUrl = obj["external_urls"]?.jsonObject?.get("spotify")?.jsonPrimitive?.content
                    ?: "https://open.spotify.com/track/$id"

                ExternalMusicItem(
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
        }.getOrDefault(emptyList())
    }
}
