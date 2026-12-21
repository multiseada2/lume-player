package dev.lelonio.square.data

import dev.lelonio.square.backend.BackendId
import org.junit.Assert.*
import org.junit.Test

class RemoteCatalogTest {
    @Test fun youtubeBlocksDelayedConnectWorkBeforeNativeDispatch() {
        try {
            RemoteConnect.selectCatalog(BackendId.YOUTUBE_MUSIC)
            RemoteConnect.refresh()
            RemoteConnect.play("previous-device")
            RemoteConnect.transferTo("previous-device")
            assertNull(RemoteConnect.playback.value)
            assertFalse(RemoteConnect.elsewhereActive.value)
            assertTrue(RemoteConnect.devices.value.isEmpty())
        } finally {
            RemoteConnect.selectCatalog(BackendId.SPOTIFY)
        }
        assertNull(RemoteConnect.here.value)
    }
}
