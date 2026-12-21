package dev.lelonio.square.data

import org.junit.Assert.*
import org.junit.Test

class PlaybackWindowTest {
    @Test fun emptyQueueStaysEmpty() {
        assertTrue(playbackWindow(0, 0).isEmpty())
    }

    @Test fun preservesEachOccurrenceEvenWhenUrisRepeat() {
        for (size in listOf(1, 199, 200, 201, 300, 1000)) {
            val tracks = List(size) { Pair("ytmusic:" + it % 3, it) }
            for (i in tracks.indices) {
                val range = playbackWindow(size, i)
                assertEquals(minOf(size, 200), range.count())
                val saved = tracks.subList(range.first, range.last + 1)
                assertSame(tracks[i], saved[i - range.first])
                if (i == 250) assertEquals(250, saved[i - range.first].second)
            }
        }
    }

    @Test fun shuffledIndicesStayAbsolute() {
        val order = (0 until 300).reversed().toList()
        for (index in order.indices) {
            assertEquals(order.indices, playbackWindow(order.size, index, true))
        }
    }
}
