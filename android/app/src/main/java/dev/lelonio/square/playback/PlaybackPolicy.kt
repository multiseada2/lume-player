package dev.lelonio.square.playback

import dev.lelonio.square.backend.BackendId

/** A local file can be selected from either library. Remote control is Spotify only. */
internal object PlaybackPolicy {
    fun accepts(source: BackendId, id: String?): Boolean = when {
        id.isNullOrEmpty() -> false
        id.startsWith("local:track:") -> true
        source == BackendId.SPOTIFY -> id.startsWith("spotify:")
        else -> id.startsWith("ytmusic:")
    }

    fun remote(source: BackendId, active: Boolean) = source == BackendId.SPOTIFY && active

    fun queueKey(source: BackendId) = "state_" + source.name

    /** Media3 schedules this after the current item has buffered sufficiently. */
    fun preloadUs(local: Boolean, limited: Boolean, saver: Boolean): Long = when {
        local -> 2_000_000L
        saver -> 0L
        limited -> 1_500_000L
        else -> 4_000_000L
    }
}
