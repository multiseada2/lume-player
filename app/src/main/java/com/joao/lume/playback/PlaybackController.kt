package com.joao.lume.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.joao.lume.data.repository.MusicRepository
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.RepeatMode
import com.joao.lume.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Bridges Compose UI with Media3 [LumePlaybackService] via [MediaController].
 * Synchronizes queue edits, playback state, play history persistence, and smooth scrubber ticks.
 */
class PlaybackController(
    private val context: Context,
    private val musicRepository: MusicRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var lastRecordedTrackId: String? = null

    private val trackLookup = LinkedHashMap<String, Track>()

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun connect() {
        if (controller != null) return
        scope.launch {
            try {
                val token = SessionToken(
                    context,
                    ComponentName(context, LumePlaybackService::class.java)
                )
                val mc = MediaController.Builder(context, token).buildAsync().await()
                controller = mc
                mc.addListener(playerListener)
                syncFromController(mc)
                if (mc.isPlaying) {
                    startPositionTicker()
                }
            } catch (_: Throwable) {
                _state.update { it.copy(isConnected = false) }
            }
        }
    }

    /**
     * Refreshes cached Track objects (e.g., when favorites or enriched artwork update in Room)
     * so the mini-player and Now Playing reflect updates immediately without interrupting audio.
     */
    fun updateLibrarySnapshot(tracks: List<Track>) {
        tracks.forEach { trackLookup[it.id] = it }
        controller?.let { syncFromController(it) }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        tracks.forEach { trackLookup[it.id] = it }
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)

        scope.launch {
            val mc = awaitController() ?: return@launch
            val items = tracks.map { it.toMediaItem() }
            mc.setMediaItems(items, safeIndex, 0L)
            mc.prepare()
            mc.play()
            syncFromController(mc)
            recordIfNew(tracks[safeIndex].id)
        }
    }

    fun playNext(track: Track) {
        trackLookup[track.id] = track
        scope.launch {
            val mc = awaitController() ?: return@launch
            if (mc.mediaItemCount == 0) {
                mc.setMediaItem(track.toMediaItem())
                mc.prepare()
                mc.play()
            } else {
                val insertIndex = (mc.currentMediaItemIndex + 1).coerceAtMost(mc.mediaItemCount)
                mc.addMediaItem(insertIndex, track.toMediaItem())
            }
            syncFromController(mc)
        }
    }

    fun addToQueue(track: Track) {
        trackLookup[track.id] = track
        scope.launch {
            val mc = awaitController() ?: return@launch
            if (mc.mediaItemCount == 0) {
                mc.setMediaItem(track.toMediaItem())
                mc.prepare()
                mc.play()
            } else {
                mc.addMediaItem(track.toMediaItem())
            }
            syncFromController(mc)
        }
    }

    fun removeFromQueue(index: Int) {
        val mc = controller ?: return
        if (index !in 0 until mc.mediaItemCount) return
        mc.removeMediaItem(index)
        syncFromController(mc)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mc = controller ?: return
        if (fromIndex !in 0 until mc.mediaItemCount || toIndex !in 0 until mc.mediaItemCount) return
        if (fromIndex == toIndex) return
        mc.moveMediaItem(fromIndex, toIndex)
        syncFromController(mc)
    }

    fun skipToQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index !in 0 until mc.mediaItemCount) return
        mc.seekTo(index, 0L)
        if (!mc.isPlaying) mc.play()
        syncFromController(mc)
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_ENDED && mc.mediaItemCount > 0) {
                mc.seekTo(0, 0L)
            }
            mc.play()
        }
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (mc.mediaItemCount > 0 && mc.repeatMode == Player.REPEAT_MODE_ALL) {
            mc.seekTo(0, 0L)
        }
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3500L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        val target = positionMs.coerceAtLeast(0L)
        mc.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
        syncFromController(mc)
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromController(mc)
    }

    fun setPlaybackSpeed(speed: Float) {
        val mc = controller ?: return
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mc.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    private suspend fun awaitController(): MediaController? {
        controller?.let { return it }
        return try {
            val token = SessionToken(
                context,
                ComponentName(context, LumePlaybackService::class.java)
            )
            val mc = MediaController.Builder(context, token).buildAsync().await()
            controller = mc
            mc.addListener(playerListener)
            syncFromController(mc)
            mc
        } catch (_: Throwable) {
            null
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            controller?.let { syncFromController(it) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startPositionTicker()
            } else {
                positionTickerJob?.cancel()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId
            if (!id.isNullOrBlank()) {
                recordIfNew(id)
            }
        }
    }

    private fun recordIfNew(trackId: String) {
        if (trackId == lastRecordedTrackId) return
        lastRecordedTrackId = trackId
        scope.launch(Dispatchers.IO) {
            musicRepository.recordPlayback(trackId)
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    val dur = mc.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = dur
                        )
                    }
                } else {
                    break
                }
                delay(250L)
            }
        }
    }

    private fun syncFromController(mc: MediaController) {
        val queue = buildList {
            for (i in 0 until mc.mediaItemCount) {
                val item = mc.getMediaItemAt(i)
                val known = trackLookup[item.mediaId]
                if (known != null) {
                    add(known)
                } else {
                    add(item.toFallbackTrack())
                }
            }
        }

        val currentIdx = mc.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val currentTrack = queue.getOrNull(currentIdx)
        val duration = mc.duration.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L
        val repeat = when (mc.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }

        _state.value = PlaybackState(
            currentTrack = currentTrack,
            queue = queue,
            currentIndex = currentIdx,
            isPlaying = mc.isPlaying,
            positionMs = mc.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            shuffleEnabled = mc.shuffleModeEnabled,
            repeatMode = repeat,
            playbackSpeed = mc.playbackParameters.speed,
            isConnected = true
        )
    }

    private fun Track.toMediaItem(): MediaItem {
        val artUri: Uri? = enrichedCoverPath?.let { path ->
            val file = File(path)
            if (file.exists()) Uri.fromFile(file) else null
        } ?: albumArtUri

        val metadata = MediaMetadata.Builder()
            .setTitle(displayTitle)
            .setArtist(displayArtist)
            .setAlbumTitle(displayAlbum)
            .setArtworkUri(artUri)
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(contentUri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun MediaItem.toFallbackTrack(): Track {
        val meta = mediaMetadata
        return Track(
            id = mediaId.ifBlank { localConfiguration?.uri?.toString().orEmpty() },
            mediaStoreId = 0L,
            contentUri = localConfiguration?.uri ?: Uri.EMPTY,
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            album = meta.albumTitle?.toString().orEmpty(),
            albumId = 0L,
            durationMs = 0L,
            trackNumber = 0,
            year = 0,
            dateAddedSec = 0L,
            albumArtUri = meta.artworkUri,
            hasValidArt = meta.artworkUri != null
        )
    }
}
