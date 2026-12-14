package com.joao.lume.spotify

import java.net.URI

enum class SpotifyEntityType(val pathSegment: String, val labelPt: String) {
    TRACK("track", "Faixa"),
    ALBUM("album", "Álbum"),
    PLAYLIST("playlist", "Playlist"),
    ARTIST("artist", "Artista"),
    EPISODE("episode", "Episódio"),
    SHOW("show", "Podcast");

    val supportsInAppPreview: Boolean
        get() = this == TRACK || this == ALBUM || this == PLAYLIST || this == ARTIST

    companion object {
        fun fromSegment(segment: String): SpotifyEntityType? =
            entries.firstOrNull { it.pathSegment.equals(segment, ignoreCase = true) }
    }
}

data class SpotifyParsedLink(
    val type: SpotifyEntityType,
    val id: String,
    val originalInput: String
) {
    val canonicalUrl: String
        get() = "https://open.spotify.com/${type.pathSegment}/$id"

    val spotifyUri: String
        get() = "spotify:${type.pathSegment}:$id"
}

sealed interface SpotifyLinkParseResult {
    data class Valid(val link: SpotifyParsedLink) : SpotifyLinkParseResult
    data class ShortLink(val url: String) : SpotifyLinkParseResult
    data class Invalid(val reason: String) : SpotifyLinkParseResult
}

/**
 * Clean-room Spotify URL & URI parser for Lume Player.
 * Supports:
 * - https://open.spotify.com/{track|album|playlist|artist|episode|show}/{id}?si=...
 * - https://open.spotify.com/intl-{locale}/{type}/{id}
 * - http://open.spotify.com/... and https://spotify.com/...
 * - spotify:{type}:{id}
 * - https://link.tospotify.com/... (short links)
 * - Extracting a Spotify link embedded inside shared text (ACTION_SEND).
 */
object SpotifyLinkParser {

    private val URL_EXTRACT_REGEX = Regex(
        """https?://(?:open\.)?(?:spotify\.com|link\.tospotify\.com)[^\s"'<>]+""",
        RegexOption.IGNORE_CASE
    )
    private val URI_EXTRACT_REGEX = Regex(
        """spotify:(track|album|playlist|artist|episode|show):([A-Za-z0-9]{10,40})""",
        RegexOption.IGNORE_CASE
    )
    private val ID_REGEX = Regex("""^[A-Za-z0-9]{10,40}$""")
    private val LOCALE_SEGMENT_REGEX = Regex("""^intl-[a-zA-Z]{2,5}(?:-[a-zA-Z]{2,4})?$""")

    fun containsSpotifyLink(rawText: String?): Boolean {
        if (rawText.isNullOrBlank()) return false
        return URL_EXTRACT_REGEX.containsMatchIn(rawText) || URI_EXTRACT_REGEX.containsMatchIn(rawText)
    }

    fun parse(rawInput: String?): SpotifyLinkParseResult {
        val trimmed = rawInput?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return SpotifyLinkParseResult.Invalid("Cole ou compartilhe um link válido do Spotify.")
        }

        // 1. Check native spotify: URI first
        URI_EXTRACT_REGEX.find(trimmed)?.let { match ->
            val type = SpotifyEntityType.fromSegment(match.groupValues[1])
                ?: return SpotifyLinkParseResult.Invalid("Tipo de URI do Spotify não suportado.")
            val id = match.groupValues[2]
            return SpotifyLinkParseResult.Valid(
                SpotifyParsedLink(type = type, id = id, originalInput = trimmed)
            )
        }

        // 2. Extract web URL from plain link or shared text
        val extractedUrl = URL_EXTRACT_REGEX.find(trimmed)?.value?.trimEnd('.', ',', ')', ']', ';')
            ?: return SpotifyLinkParseResult.Invalid("Nenhum link do Spotify encontrado no texto informado.")

        val uri = runCatching { URI(extractedUrl) }.getOrNull()
            ?: return SpotifyLinkParseResult.Invalid("Formato de URL inválido.")

        val host = uri.host?.lowercase().orEmpty()
        if (host == "link.tospotify.com" || host.endsWith(".tospotify.com")) {
            return SpotifyLinkParseResult.ShortLink(extractedUrl)
        }
        if (host != "open.spotify.com" && host != "spotify.com" && host != "play.spotify.com") {
            return SpotifyLinkParseResult.Invalid("Domínio não pertence ao Spotify ($host).")
        }

        val segments = uri.path
            .orEmpty()
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (segments.isEmpty()) {
            return SpotifyLinkParseResult.Invalid("Link do Spotify incompleto (sem tipo ou identificador).")
        }

        val cleaned = if (LOCALE_SEGMENT_REGEX.matches(segments.first())) {
            segments.drop(1)
        } else {
            segments
        }

        // Support legacy /user/{user}/playlist/{id}
        val normalized = if (cleaned.size >= 4 && cleaned[0].equals("user", ignoreCase = true)) {
            cleaned.drop(2)
        } else {
            cleaned
        }

        if (normalized.size < 2) {
            return SpotifyLinkParseResult.Invalid("Link do Spotify sem identificador de faixa, álbum, playlist ou artista.")
        }

        val type = SpotifyEntityType.fromSegment(normalized[0])
            ?: return SpotifyLinkParseResult.Invalid("Tipo de conteúdo Spotify não suportado: '${normalized[0]}'.")

        val id = normalized[1]
        if (!ID_REGEX.matches(id)) {
            return SpotifyLinkParseResult.Invalid("Identificador Spotify inválido ('$id').")
        }

        return SpotifyLinkParseResult.Valid(
            SpotifyParsedLink(type = type, id = id, originalInput = trimmed)
        )
    }
}
