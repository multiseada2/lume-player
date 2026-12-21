package dev.lelonio.square.playback

/** One snapshot per player. Never retain past queues after an edit. Main looper only. */
internal class QueueProjection<K : Any, T> {
    private var key: K? = null
    private var snapshot: List<T> = emptyList()

    fun get(next: K, build: () -> List<T>): List<T> {
        if (key != next) {
            snapshot = build()
            key = next
        }
        return snapshot
    }

    fun clear() {
        key = null
        snapshot = emptyList()
    }
}

internal object SpotifySkipPolicy {
    // A single press always goes through immediately. Group only rapid follow-ups.
    const val BURST_MS = 100L

    fun gatherMs(now: Long, lastSent: Long): Long =
        if (lastSent == 0L) 0L else (BURST_MS - (now - lastSent)).coerceIn(0L, BURST_MS)

    fun canUseQueuedNext(
        from: Int, to: Int, endExclusive: Int, position: Long,
        playing: Boolean, ready: Boolean, stale: Boolean, pending: Boolean,
    ) = playing && ready && !stale && !pending && position == 0L &&
        to == from + 1 && to < endExclusive
}
