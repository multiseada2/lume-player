package com.joao.lume

import com.joao.lume.data.youtube.YouTubeLinkKind
import com.joao.lume.data.youtube.YouTubeLinkParser
import com.joao.lume.domain.model.TrackSource
import com.joao.lume.spotify.SpotifyCallbackParseResult
import com.joao.lume.spotify.SpotifyOAuthPkce
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V3ProvidersAndOAuthTest {

    @Test
    fun youtubeLinkParser_classifiesVideosPlaylistsAndInvalidUrls() {
        val vid = YouTubeLinkParser.parse("https://youtu.be/dQw4w9WgXcQ?si=abc")
        assertEquals(YouTubeLinkKind.VIDEO, vid.kind)
        assertEquals("dQw4w9WgXcQ", vid.videoId)
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", vid.normalizedUrl)

        val pl = YouTubeLinkParser.parse("https://music.youtube.com/playlist?list=PL1234567890abcd")
        assertEquals(YouTubeLinkKind.PLAYLIST, pl.kind)
        assertEquals("PL1234567890abcd", pl.playlistId)
        assertEquals("https://music.youtube.com/playlist?list=PL1234567890abcd", pl.normalizedUrl)

        val browsePl = YouTubeLinkParser.parse("https://music.youtube.com/browse/VLOLAK5uy_k1234567890")
        assertEquals(YouTubeLinkKind.PLAYLIST, browsePl.kind)
        assertEquals("OLAK5uy_k1234567890", browsePl.playlistId)

        val both = YouTubeLinkParser.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1234567890abcd")
        assertEquals(YouTubeLinkKind.VIDEO_IN_PLAYLIST, both.kind)
        assertEquals("dQw4w9WgXcQ", both.videoId)
        assertEquals("PL1234567890abcd", both.playlistId)

        val bare = YouTubeLinkParser.parse("dQw4w9WgXcQ")
        assertEquals(YouTubeLinkKind.VIDEO, bare.kind)
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", bare.normalizedUrl)

        val invalid = YouTubeLinkParser.parse("https://example.com/watch?v=dQw4w9WgXcQ")
        assertEquals(YouTubeLinkKind.INVALID, invalid.kind)
        assertNull(invalid.normalizedUrl)
    }

    @Test
    fun youtubePlaylistItemsParser_preservesOrderHandlesPaginationAndPrivateVideos() {
        val sampleJson = """
            {
              "nextPageToken": "PAGE_2_TOKEN",
              "pageInfo": { "totalResults": 42 },
              "items": [
                {
                  "snippet": {
                    "position": 0,
                    "title": "First &amp; Best Track",
                    "videoOwnerChannelTitle": "Artist A - Topic",
                    "resourceId": { "videoId": "aaaaaaaaaaa" },
                    "thumbnails": { "high": { "url": "https://img/1.jpg" } }
                  }
                },
                {
                  "snippet": {
                    "position": 1,
                    "title": "Private video",
                    "resourceId": { "videoId": "bbbbbbbbbbb" }
                  }
                },
                {
                  "snippet": {
                    "position": 2,
                    "title": "Deleted video",
                    "resourceId": { "videoId": "ccccccccccc" }
                  }
                },
                {
                  "snippet": {
                    "position": 3,
                    "title": "Second Valid Track",
                    "videoOwnerChannelTitle": "Artist B - Topic",
                    "resourceId": { "videoId": "ddddddddddd" },
                    "thumbnails": { "medium": { "url": "https://img/2.jpg" } }
                  }
                }
              ]
            }
        """.trimIndent()

        val page = YouTubeLinkParser.parsePlaylistItemsResponse(
            body = sampleJson,
            playlistId = "PL_TEST_123456",
            playlistTitle = "My Mix"
        )

        assertEquals(TrackSource.YOUTUBE_MUSIC, page.source)
        assertEquals(42, page.totalResults)
        assertEquals("PAGE_2_TOKEN", page.nextPageToken)
        assertTrue(page.hasMore)
        assertEquals(2, page.unavailableCount)
        assertEquals(2, page.items.size)
        assertEquals("First & Best Track", page.items[0].title)
        assertEquals("Artist A", page.items[0].artist)
        assertEquals("ytm:pl:PL_TEST_123456:0:aaaaaaaaaaa", page.items[0].id)
        assertEquals("Second Valid Track", page.items[1].title)
        assertEquals("Artist B", page.items[1].artist)
    }

    @Test
    fun spotifyOAuthPkce_generatesS256ChallengeAndValidatesCallbacks() {
        val c1 = SpotifyOAuthPkce.generateChallenge()
        val c2 = SpotifyOAuthPkce.generateChallenge()
        assertNotEquals(c1.codeVerifier, c2.codeVerifier)
        assertEquals(c1.codeChallenge, SpotifyOAuthPkce.computeS256Challenge(c1.codeVerifier))

        val url = SpotifyOAuthPkce.buildAuthorizeUrl("client_123", c1)
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("client_id=client_123"))
        assertTrue(url.contains("state=${c1.state}"))

        val ok = SpotifyOAuthPkce.parseCallbackUri(
            "lume://spotify-callback?code=AUTH_CODE_99&state=${c1.state}",
            expectedState = c1.state
        )
        assertTrue(ok is SpotifyCallbackParseResult.Success)
        assertEquals("AUTH_CODE_99", (ok as SpotifyCallbackParseResult.Success).code)

        val mismatch = SpotifyOAuthPkce.parseCallbackUri(
            "lume://spotify-callback?code=AUTH_CODE_99&state=WRONG",
            expectedState = c1.state
        )
        assertTrue(mismatch is SpotifyCallbackParseResult.InvalidState)

        val denied = SpotifyOAuthPkce.parseCallbackUri(
            "lume://spotify-callback?error=access_denied&state=${c1.state}",
            expectedState = c1.state
        )
        assertTrue(denied is SpotifyCallbackParseResult.Denied)
    }

    @Test
    fun spotifyWebApiParsers_parseTokensAndTracksSafely() {
        val tokenJson = """{"access_token":"tok_abc","refresh_token":"ref_xyz","expires_in":3600,"scope":"user-read-private"}"""
        val token = SpotifyOAuthPkce.parseTokenResponse(tokenJson)
        assertNotNull(token)
        assertEquals("tok_abc", token!!.accessToken)
        assertEquals("ref_xyz", token.refreshToken)
        assertEquals(3600L, token.expiresInSec)

        val searchJson = """
            {
              "tracks": {
                "items": [
                  {
                    "id": "sp123",
                    "name": "Midnight City",
                    "duration_ms": 243000,
                    "artists": [{"name": "M83"}],
                    "album": {
                      "name": "Hurry Up, We're Dreaming",
                      "images": [{"url": "https://i.scdn.co/image/cover.jpg"}]
                    },
                    "external_urls": {"spotify": "https://open.spotify.com/track/sp123"}
                  }
                ]
              }
            }
        """.trimIndent()

        val tracks = SpotifyOAuthPkce.parseSearchTracksResponse(searchJson)
        assertEquals(1, tracks.size)
        assertEquals("spotify:track:sp123", tracks[0].id)
        assertEquals("Midnight City", tracks[0].title)
        assertEquals("M83", tracks[0].artist)
        assertEquals(243000L, tracks[0].durationMs)
        assertFalse(tracks[0].isPlaylist)
        assertEquals(10, SpotifyOAuthPkce.MAX_SEARCH_LIMIT)
    }

    @Test
    fun spotifyWebApi2026Parsers_parseProfilePlaylistsSavedTracksAndErrors() {
        val profileJson = """
            {
              "id": "user_001",
              "display_name": "Lume Listener",
              "product": "premium",
              "images": [{"url": "https://i.scdn.co/image/avatar.jpg"}]
            }
        """.trimIndent()
        val profile = SpotifyOAuthPkce.parseUserProfileResponse(profileJson)
        assertNotNull(profile)
        assertEquals("user_001", profile!!.id)
        assertEquals("Lume Listener", profile.displayName)
        assertEquals("premium", profile.product)
        assertEquals("https://i.scdn.co/image/avatar.jpg", profile.avatarUrl)

        val playlistsJson = """
            {
              "items": [
                null,
                {
                  "id": "pl_a",
                  "name": "Night Drive",
                  "owner": {"display_name": "Lume"},
                  "items": {"total": 24},
                  "images": [{"url": "https://i.scdn.co/image/pl_a.jpg"}],
                  "external_urls": {"spotify": "https://open.spotify.com/playlist/pl_a"}
                },
                {
                  "id": "pl_b",
                  "name": "Focus Mix",
                  "tracks": {"total": 12}
                }
              ]
            }
        """.trimIndent()
        val playlists = SpotifyOAuthPkce.parseUserPlaylistsResponse(playlistsJson)
        assertEquals(2, playlists.size)
        assertEquals("spotify:playlist:pl_a", playlists[0].id)
        assertEquals("Night Drive", playlists[0].title)
        assertEquals("Lume • 24 faixas", playlists[0].artist)
        assertTrue(playlists[0].isPlaylist)
        assertEquals("https://open.spotify.com/playlist/pl_b", playlists[1].externalUrl)
        assertEquals("12 faixas", playlists[1].artist)

        val savedTracksJson = """
            {
              "items": [
                {
                  "added_at": "2026-12-01T10:00:00Z",
                  "track": {
                    "id": "trk_9",
                    "name": "Solaris",
                    "duration_ms": 198000,
                    "artists": [{"name": "Artist One"}, {"name": "Artist Two"}],
                    "album": {"name": "Orbit", "images": [{"url": "https://i.scdn.co/image/trk9.jpg"}]},
                    "external_urls": {"spotify": "https://open.spotify.com/track/trk_9"}
                  }
                }
              ]
            }
        """.trimIndent()
        val saved = SpotifyOAuthPkce.parseSavedTracksResponse(savedTracksJson)
        assertEquals(1, saved.size)
        assertEquals("spotify:track:trk_9", saved[0].id)
        assertEquals("Artist One, Artist Two", saved[0].artist)

        assertEquals(
            "Invalid redirect URI",
            SpotifyOAuthPkce.parseApiErrorMessage("""{"error":"invalid_grant","error_description":"Invalid redirect URI"}""")
        )
        assertEquals(
            "User not registered in the Developer Dashboard",
            SpotifyOAuthPkce.parseApiErrorMessage("""{"error":{"status":403,"message":"User not registered in the Developer Dashboard"}}""")
        )
    }

    @Test
    fun secureTokenStoreHelpers_sanitizeMaskAndValidateSpotifyClientId() {
        val sampleId = "0123456789abcdef0123456789abcdef"
        assertEquals(sampleId, com.joao.lume.data.settings.SecureTokenStore.sanitizeCredentialInput("  \"$sampleId\"\n "))
        assertEquals("0123••••cdef", com.joao.lume.data.settings.SecureTokenStore.maskCredentialPreview(sampleId))
        assertEquals("••••", com.joao.lume.data.settings.SecureTokenStore.maskCredentialPreview("short"))
        assertEquals("", com.joao.lume.data.settings.SecureTokenStore.maskCredentialPreview("   "))
        assertTrue(com.joao.lume.data.settings.SecureTokenStore.isLikelySpotifyClientId(sampleId))
        assertFalse(com.joao.lume.data.settings.SecureTokenStore.isLikelySpotifyClientId("not-a-valid-spotify-id"))
    }
}
