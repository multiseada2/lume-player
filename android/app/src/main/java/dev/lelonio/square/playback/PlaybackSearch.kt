package dev.lelonio.square.playback

import android.content.Context
import dev.lelonio.square.R
import dev.lelonio.square.SquareApplication
import dev.lelonio.square.backend.SearchLabels
import dev.lelonio.square.data.CatalogTrack
import kotlinx.coroutines.CancellationException

internal suspend fun Context.playbackSearch(query: String, spotifyOnly: Boolean = false): List<CatalogTrack> {
    val app = applicationContext as SquareApplication
    val backend = if (spotifyOnly) app.spotifyBackend else app.activeBackend
    val labels = SearchLabels(
        artist = getString(R.string.artist),
        album = getString(R.string.album),
        playlist = getString(R.string.playlist),
    )
    return try {
        backend.search(query, labels, 0).tracks.take(25)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (failure: Exception) {
        android.util.Log.w("PlaybackSearch", "Search unavailable", failure)
        emptyList()
    }
}
