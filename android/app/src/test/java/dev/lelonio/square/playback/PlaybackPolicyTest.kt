package dev.lelonio.square.playback

import dev.lelonio.square.backend.BackendId.SPOTIFY
import dev.lelonio.square.backend.BackendId.YOUTUBE_MUSIC
import org.junit.Assert.*
import org.junit.Test

class PlaybackPolicyTest {
    @Test fun activeConnectCannotHijackYouTube() {
        assertTrue(PlaybackPolicy.remote(SPOTIFY, true))
        assertFalse(PlaybackPolicy.remote(YOUTUBE_MUSIC, true))
        assertFalse(PlaybackPolicy.remote(SPOTIFY, false))
    }

    @Test fun sourcesRejectStaleTracksInBothDirections() {
        for (source in listOf(SPOTIFY, YOUTUBE_MUSIC)) {
            assertEquals(source == SPOTIFY, PlaybackPolicy.accepts(source, "spotify:track:abc"))
            assertEquals(source == YOUTUBE_MUSIC, PlaybackPolicy.accepts(source, "ytmusic:track:abc"))
            assertTrue(PlaybackPolicy.accepts(source, "local:track:42"))
            assertFalse(PlaybackPolicy.accepts(source, null))
        }
    }

    @Test fun distinctResumeKeys() {
        assertNotEquals(PlaybackPolicy.queueKey(SPOTIFY), PlaybackPolicy.queueKey(YOUTUBE_MUSIC))
    }

    @Test fun networkBudgetRespectsSaverAndResourceLimits() {
        assertEquals(0L, PlaybackPolicy.preloadUs(false, false, true))
        assertEquals(0L, PlaybackPolicy.preloadUs(false, true, true))
        assertEquals(1_500_000L, PlaybackPolicy.preloadUs(false, true, false))
        assertEquals(4_000_000L, PlaybackPolicy.preloadUs(false, false, false))
        assertEquals(2_000_000L, PlaybackPolicy.preloadUs(true, true, true))
    }
}
