package dev.lelonio.square.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A queue and where playback had got to in it. */
@Serializable
data class SavedPlayback(
    /** In the queue's *original* order, before any shuffle. */
    val tracks: List<CatalogTrack>,
    /**
     * The shuffle permutation in force, or null when not shuffled.
     *
     * Saved as a permutation rather than a boolean because re-enabling shuffle
     * on restore would draw a new random order, losing the queue the user had.
     */
    val shuffleOrder: List<Int>? = null,
    /** Index into the *current* (possibly shuffled) order. */
    val index: Int,
    val positionMs: Long,
    val repeatMode: Int = 0,
    /** The playlist or album the queue came from, when it came from one. */
    val contextUri: String? = null,
    /** Whether the queue is that context in its own order. */
    val contextOrdered: Boolean = false,
    /** What the player shows as the source: "Playlist · Estate 2025". */
    val contextLabel: String = "",
    val smartShuffle: Boolean = false,
)

/**
 * Persists the playing queue so a restart resumes where the user left off.
 *
 * Deliberately never records that playback was *running*: an app that starts
 * playing music by itself when opened is worse than one that forgets. The
 * restored session is always paused, ready at the right position.
 */
class PlaybackStore(context: Context, private val source: dev.lelonio.square.backend.BackendId) {
    private val key = dev.lelonio.square.playback.PlaybackPolicy.queueKey(source)

    private val prefs = context.applicationContext
        .getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    private val json = Json { ignoreUnknownKeys = true }

    fun save(state: SavedPlayback) {
        if (state.tracks.isEmpty()) {
            clear()
            return
        }
        // Trimmed: a queue can be hundreds of tracks, and writing all of them a
        // few times a minute is a lot of I/O for something only the first screen
        // of which is ever seen again.
        // Trimming a shuffled queue would invalidate the permutation, so the
        // cap only applies when there is no order to keep consistent.
        val window = playbackWindow(state.tracks.size, state.index, state.shuffleOrder != null)
        val trimmed = if (window.count() == state.tracks.size) state else state.copy(
            tracks = state.tracks.subList(window.first, window.last + 1),
            index = state.index - window.first,
        )
        prefs.edit()
            .putString(key, json.encodeToString(SavedPlayback.serializer(), trimmed))
            .apply()
    }

    fun load(): SavedPlayback? {
        // Read the legacy snapshot only for its owning catalogue. Never resurrect a cleared queue.
        val raw = prefs.getString(key, null) ?: prefs.getString(KEY_STATE, null) ?: return null
        if (raw.isEmpty()) return null
        return runCatching { json.decodeFromString(SavedPlayback.serializer(), raw) }
            .getOrNull()
            ?.takeIf { state ->
                state.tracks.isNotEmpty() && state.tracks.all {
                    dev.lelonio.square.playback.PlaybackPolicy.accepts(source, it.uri)
                }
            }
    }

    fun clear() = prefs.edit().putString(key, "").apply()

    private companion object {
        const val FILE_NAME = "square_playback"
        const val KEY_STATE = "state"
    }
}

/** Absolute indices. Preserve the active occurrence even when URIs repeat. */
internal fun playbackWindow(size: Int, current: Int, shuffled: Boolean = false): IntRange {
    val limit = 200
    if (shuffled || size <= limit) return 0 until size
    val start = (current - limit / 2).coerceIn(0, size - limit)
    return start until start + limit
}
