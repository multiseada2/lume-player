package com.joao.lume

import com.joao.lume.data.backup.BackupFavorite
import com.joao.lume.data.backup.BackupPlaylist
import com.joao.lume.data.backup.LumeBackupDocument
import com.joao.lume.data.settings.AccentPreset
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.data.settings.ThemeMode
import com.joao.lume.data.youtube.YouTubeMusicProvider
import com.joao.lume.domain.model.MetadataIssue
import com.joao.lume.domain.model.Track
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiSourceAndBackupTest {

    @Test
    fun youtubeUrlNormalization_acceptsValidUrlsAndRejectsNonYouTube() {
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            YouTubeMusicProvider.normalizeYouTubeMusicUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            YouTubeMusicProvider.normalizeYouTubeMusicUrl("https://youtu.be/dQw4w9WgXcQ?si=abc")
        )
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            YouTubeMusicProvider.normalizeYouTubeMusicUrl("dQw4w9WgXcQ")
        )
        assertEquals(
            "https://music.youtube.com/playlist?list=PL12345",
            YouTubeMusicProvider.normalizeYouTubeMusicUrl("https://music.youtube.com/playlist?list=PL12345")
        )
        assertNull(YouTubeMusicProvider.normalizeYouTubeMusicUrl("https://example.com/song.mp3"))
        assertNull(YouTubeMusicProvider.normalizeYouTubeMusicUrl(""))
    }

    @Test
    fun backupDocumentAndSettings_roundTripJsonPreservesAllValues() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val customSettings = LumeSettings(
            themeMode = ThemeMode.LIGHT,
            accentPreset = AccentPreset.EMERALD,
            crossfadeDurationSec = 6,
            volumeNormalization = true,
            minTrackDurationSec = 15,
            showDuplicateTracks = false,
            ignoredFolders = listOf("Notifications", "Voice Notes")
        )
        val doc = LumeBackupDocument(
            settings = customSettings,
            favorites = listOf(BackupFavorite("local:101", 1700000000L)),
            playlists = listOf(BackupPlaylist("Favoritas", 1700000000L, listOf("local:101", "local:202")))
        )

        val serialized = json.encodeToString(doc)
        val restored = json.decodeFromString<LumeBackupDocument>(serialized)

        assertEquals(LumeBackupDocument.CURRENT_SCHEMA_VERSION, restored.schemaVersion)
        assertNotNull(restored.settings)
        assertEquals(ThemeMode.LIGHT, restored.settings?.themeMode)
        assertEquals(AccentPreset.EMERALD, restored.settings?.accentPreset)
        assertEquals(6, restored.settings?.crossfadeDurationSec)
        assertEquals(true, restored.settings?.volumeNormalization)
        assertEquals(1, restored.favorites.size)
        assertEquals(2, restored.playlists.first().trackIds.size)
    }

    @Test
    fun metadataIssues_detectsMissingArtAndUnknownTagsWithoutDiskIo() {
        val issues = Track.computeMetadataIssues(
            hasEnrichedCover = false,
            hasValidArt = false,
            artworkWidth = 0,
            artworkHeight = 0,
            enrichedArtist = null,
            artist = "<unknown>",
            enrichedAlbum = null,
            album = "Unknown Album"
        )
        assertTrue(MetadataIssue.MISSING_ARTWORK in issues)
        assertTrue(MetadataIssue.MISSING_ARTIST in issues)
        assertTrue(MetadataIssue.MISSING_ALBUM in issues)

        val resolved = Track.computeMetadataIssues(
            hasEnrichedCover = true,
            hasValidArt = false,
            artworkWidth = 0,
            artworkHeight = 0,
            enrichedArtist = "Daft Punk",
            artist = "<unknown>",
            enrichedAlbum = "Discovery",
            album = "Unknown Album"
        )
        assertTrue(resolved.isEmpty())
    }
}
