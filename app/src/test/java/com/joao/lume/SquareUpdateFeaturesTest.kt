package com.joao.lume

import com.joao.lume.data.settings.GlassQuality
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.spotify.SpotifyEntityType
import com.joao.lume.spotify.SpotifyLinkParseResult
import com.joao.lume.spotify.SpotifyLinkParser
import com.joao.lume.spotify.SpotifyParsedLink
import com.joao.lume.spotify.SpotifyPreviewClient
import com.joao.lume.ui.LumeNavigationState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SquareUpdateFeaturesTest {

    @Test
    fun spotifyLinkParser_parsesStandardTrackAndStripsQuery() {
        val res = SpotifyLinkParser.parse("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=abcdef123")
        assertTrue(res is SpotifyLinkParseResult.Valid)
        val link = (res as SpotifyLinkParseResult.Valid).link
        assertEquals(SpotifyEntityType.TRACK, link.type)
        assertEquals("4cOdK2wGLETKBW3PvgPWqT", link.id)
        assertEquals("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT", link.canonicalUrl)
        assertEquals("spotify:track:4cOdK2wGLETKBW3PvgPWqT", link.spotifyUri)
    }

    @Test
    fun spotifyLinkParser_parsesLocalizedAlbumAndPlaylist() {
        val albumRes = SpotifyLinkParser.parse("https://open.spotify.com/intl-pt/album/1DFixLWuPkv3KT3TnV35m3?si=xyz")
        assertTrue(albumRes is SpotifyLinkParseResult.Valid)
        assertEquals(SpotifyEntityType.ALBUM, (albumRes as SpotifyLinkParseResult.Valid).link.type)
        assertEquals("1DFixLWuPkv3KT3TnV35m3", albumRes.link.id)

        val plRes = SpotifyLinkParser.parse("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M")
        assertTrue(plRes is SpotifyLinkParseResult.Valid)
        assertEquals(SpotifyEntityType.PLAYLIST, (plRes as SpotifyLinkParseResult.Valid).link.type)
    }

    @Test
    fun spotifyLinkParser_parsesNativeUriShortLinkAndSharedText() {
        val uriRes = SpotifyLinkParser.parse("spotify:artist:0OdUWJ0sBjDrqHygGUXeCF")
        assertTrue(uriRes is SpotifyLinkParseResult.Valid)
        assertEquals(SpotifyEntityType.ARTIST, (uriRes as SpotifyLinkParseResult.Valid).link.type)

        val shortRes = SpotifyLinkParser.parse("https://link.tospotify.com/xyz987")
        assertTrue(shortRes is SpotifyLinkParseResult.ShortLink)

        val sharedRes = SpotifyLinkParser.parse("Escute esta faixa incrível: https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=123.")
        assertTrue(sharedRes is SpotifyLinkParseResult.Valid)
        assertEquals("4cOdK2wGLETKBW3PvgPWqT", (sharedRes as SpotifyLinkParseResult.Valid).link.id)
    }

    @Test
    fun spotifyLinkParser_rejectsInvalidInputs() {
        assertTrue(SpotifyLinkParser.parse("") is SpotifyLinkParseResult.Invalid)
        assertTrue(SpotifyLinkParser.parse("https://example.com/track/4cOdK2wGLETKBW3PvgPWqT") is SpotifyLinkParseResult.Invalid)
        assertTrue(SpotifyLinkParser.parse("https://open.spotify.com/track/short") is SpotifyLinkParseResult.Invalid)
    }

    @Test
    fun spotifyPreviewClient_parsesOEmbedAndPlaylistWithUnavailableItem() {
        val link = SpotifyParsedLink(SpotifyEntityType.TRACK, "4cOdK2wGLETKBW3PvgPWqT", "")
        val oembed = SpotifyPreviewClient.parseOEmbedResponse(
            link,
            """{"title":"Sample Song","thumbnail_url":"https://i.scdn.co/image/abc","provider_name":"Spotify"}"""
        )
        assertNotNull(oembed)
        assertEquals("Sample Song", oembed!!.title)
        assertFalse(oembed.isAuthenticatedFetch)

        val plLink = SpotifyParsedLink(SpotifyEntityType.PLAYLIST, "37i9dQZF1DXcBWIGoYBM5M", "")
        val plJson = """
            {
              "name": "Mix Lume",
              "owner": {"display_name": "João"},
              "description": "Teste",
              "images": [{"url": "https://i.scdn.co/image/pl"}],
              "tracks": {
                "total": 3,
                "next": "https://api.spotify.com/v1/playlists/37i9dQZF1DXcBWIGoYBM5M/tracks?offset=2",
                "items": [
                  {
                    "track": {
                      "id": "track1",
                      "name": "Faixa 1",
                      "duration_ms": 210000,
                      "is_playable": true,
                      "artists": [{"name": "Artista A"}],
                      "album": {"name": "Álbum A", "images": [{"url": "https://i.scdn.co/image/a"}]}
                    }
                  },
                  {
                    "track": null
                  }
                ]
              }
            }
        """.trimIndent()
        val parsedPl = SpotifyPreviewClient.parsePlaylistDetail(plLink, plJson)
        assertNotNull(parsedPl)
        assertEquals("Mix Lume", parsedPl!!.title)
        assertEquals(2, parsedPl.tracks.size)
        assertTrue(parsedPl.tracks[0].isAvailable)
        assertFalse(parsedPl.tracks[1].isAvailable)
        assertEquals(2, parsedPl.nextOffset)
        assertTrue(parsedPl.hasMore)
    }

    @Test
    fun navigationState_popsSpotifyPreviewAndHelpBeforeSettingsWithoutResettingTab() {
        val initial = LumeNavigationState(
            selectedTabIndex = 2,
            isSettingsOpen = true,
            isHelpOpen = true,
            isSpotifyPreviewOpen = true
        )
        val (afterPreview, c1) = initial.handleBackPress()
        assertTrue(c1)
        assertFalse(afterPreview.isSpotifyPreviewOpen)
        assertTrue(afterPreview.isHelpOpen)
        assertEquals(2, afterPreview.selectedTabIndex)

        val (afterHelp, c2) = afterPreview.handleBackPress()
        assertTrue(c2)
        assertFalse(afterHelp.isHelpOpen)
        assertTrue(afterHelp.isSettingsOpen)

        val (afterSettings, c3) = afterHelp.handleBackPress()
        assertTrue(c3)
        assertFalse(afterSettings.isSettingsOpen)
        assertEquals(2, afterSettings.selectedTabIndex)
    }

    @Test
    fun lumeSettings_backwardsCompatibleDeserializationFromV31Json() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"themeMode":"DARK","glassOpacity":0.65}"""
        val decoded = json.decodeFromString<LumeSettings>(legacyJson)
        assertEquals(GlassQuality.AUTO, decoded.glassQuality)
        assertEquals("", decoded.tutorialVideoUrl)
        assertFalse(decoded.hasSeenOnboarding)
        assertEquals(0.65f, decoded.glassOpacity, 0.001f)
    }
}
