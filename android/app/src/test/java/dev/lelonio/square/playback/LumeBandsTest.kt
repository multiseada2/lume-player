package dev.lelonio.square.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class LumeBandsTest {
    @Test fun musicMovesWithPitchAndNeverChangesOutput() {
        LumeBands.listen(true)
        try {
            fun peak(hz: Int, floating: Boolean): Int {
                val pcm = ByteBuffer.allocate(2000 * 2 * if (floating) 4 else 2).order(ByteOrder.LITTLE_ENDIAN)
                repeat(2000) { t ->
                    val value = sin(t * hz * 2.0 * Math.PI / 48000)
                    repeat(2) {
                        if (floating) pcm.putFloat(value.toFloat()) else pcm.putShort((value * 24000).toInt().toShort())
                    }
                }
                pcm.flip()
                val copy = pcm.array().copyOf()
                LumeBands.pcm(pcm, pcm.remaining(), 48000, 2, floating)
                assertEquals(0, pcm.position())
                assertArrayEquals(copy, pcm.array())
                val frame = LumeBands.levels.value
                assertTrue(frame.all { it in 0f..1f })
                assertTrue(frame.max() > .5f)
                return frame.indices.maxBy { frame[it] }
            }
            assertTrue(peak(200, false) < peak(4000, true))
        } finally {
            LumeBands.listen(false)
        }
        assertTrue(LumeBands.levels.value.all { it == 0f })
    }
}
