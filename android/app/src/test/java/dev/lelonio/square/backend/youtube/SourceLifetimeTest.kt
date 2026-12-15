package dev.lelonio.square.backend.youtube

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class SourceLifetimeTest {
    @Test fun releasePartialOpenBeforeRetry() {
        var inUse = false
        val timeout = IOException("timeout")
        val result = runCatching {
            openWithCleanup({ inUse = false }) {
                inUse = true
                throw timeout
            }
        }
        assertSame(timeout, result.exceptionOrNull())
        assertFalse(inUse)
        val length = openWithCleanup({ inUse = false }) {
            check(!inUse)
            inUse = true
            123L
        }
        assertEquals(123L, length)
        assertTrue(inUse)
    }

    @Test fun keepOriginalErrorIfCloseFails() {
        val result = runCatching {
            openWithCleanup({ error("close") }) { throw IOException("read") }
        }
        val error = checkNotNull(result.exceptionOrNull())
        assertEquals("read", error.message)
        assertEquals("close", error.suppressed.single().message)
    }
}
