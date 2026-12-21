package dev.lelonio.square.playback

import org.junit.Assert.*
import org.junit.Test

class QueueProjectionTest {
    @Test fun positionTicksReuseTheEntireQueue() {
        val cache = QueueProjection<Int, String>()
        var built = 0
        fun read(version: Int) = cache.get(version) {
            List(500) { built++; "track-$it" }
        }
        val first = read(1)
        repeat(60) { assertSame(first, read(1)) }
        assertEquals(500, built)
        assertNotSame(first, read(2))
        cache.clear()
        read(2)
        assertEquals(1500, built)
    }

    @Test fun editedOrderAndDuplicateTracksArePreserved() {
        val cache = QueueProjection<List<String>, String>()
        val original = listOf("a", "b", "a")
        cache.get(original) { original }
        val edited = listOf("a", "a", "b")
        assertEquals(edited, cache.get(edited) { edited })
    }

    @Test fun firstTapIsImmediateAndRapidTapsAreBounded() {
        assertEquals(0L, SpotifySkipPolicy.gatherMs(10, 0))
        assertEquals(0L, SpotifySkipPolicy.gatherMs(1200, 1000))
        assertEquals(60L, SpotifySkipPolicy.gatherMs(1040, 1000))
        assertEquals(100L, SpotifySkipPolicy.gatherMs(1010, 1100))
    }

    @Test fun directAdvanceRequiresConfirmedAdjacentPlayback() {
        fun direct(to: Int = 5, end: Int = 6, ms: Long = 0, playing: Boolean = true,
                   ready: Boolean = true, stale: Boolean = false, pending: Boolean = false) =
            SpotifySkipPolicy.canUseQueuedNext(4, to, end, ms, playing, ready, stale, pending)
        assertTrue(direct())
        assertFalse(direct(to = 3))
        assertFalse(direct(to = 6, end = 9))
        assertFalse(direct(end = 5))
        assertFalse(direct(ms = 10))
        assertFalse(direct(playing = false))
        assertFalse(direct(ready = false))
        assertFalse(direct(stale = true))
        assertFalse(direct(pending = true))
    }
}
