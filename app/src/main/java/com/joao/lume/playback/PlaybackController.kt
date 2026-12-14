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
import com.joao.lume.data.settings.LumePreferencesRepository
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.RepeatMode
import com.joao.lume.domain.model.Track
import com.joao.lume.domain.model.TrackSource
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
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections

/**
 * Optimized V3.2 PlaybackController:
 * - Decouples 250ms scrubber [positionMs] from [state] to eliminate root Compose recompositions.
 * - Caches [MediaItem] instances by track metadata key and builds queue lists off the Main thread.
 * - Avoids rebuilding Media3 queue on library updates unless a queued track actually changed.
 * - Real Sleep Timer with smooth fade-out before pausing.
 * - Real Crossfade volume ramp for LOCAL tracks only (never applied to external streams).
 * - Persists last played track/position for Resume Last Playback.
 * - Zero synchronous File.exists() on Main Thread.
 */
class PlaybackController(
    private val context: Context,
    private val musicRepository: MusicRepository,
    private val preferencesRepository: LumePreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastRecordedTrackId: String? = null
    private var lastQueueMediaIds: List<String> = emptyList()
    private var cachedQueue: List<Track> = emptyList()
    private var hasRestoredLastSession: Boolean = false

    private val trackLookup = LinkedHashMap<String, Track>()
    private val mediaItemCache: MutableMap<String, MediaItem> = Collections.synchronizedMap(
        object : LinkedHashMap<String, MediaItem>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaItem>?): Boolean {
                return size > 2048
            }
        }
    )

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Dedicated high-frequency playback position stream (collected ONLY by scrubbers/progress bars). */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    /** Remaining sleep timer milliseconds, or null when inactive. */
    private val _sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingMs: StateFlow<Long?> = _sleepTimerRemainingMs.asStateFlow()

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
                syncFromController(mc, forceQueueRebuild = true)
                if (mc.isPlaying) {
                    startPositionTicker()
                }
            } catch (_: Throwable) {
                _state.update { it.copy(isConnected = false) }
            }
        }
    }

    fun updateLibrarySnapshot(tracks: List<Track>) {
        val queuedIdSet = if (lastQueueMediaIds.isEmpty()) emptySet() else lastQueueMediaIds.toHashSet()
        var queuedTrackChanged = false
        tracks.forEach { track ->
            val previous = trackLookup.put(track.id, track)
            if (queuedIdSet.contains(track.id) && previous != track) {
                queuedTrackChanged = true
            }
        }
        if (queuedTrackChanged) {
            controller?.let { syncFromController(it, forceQueueRebuild = true) }
        }

        // Restore last playback session once when library becomes available
        if (!hasRestoredLastSession && tracks.isNotEmpty()) {
            hasRestoredLastSession = true
            val settings = preferencesRepository.settings.value
            val lastId = settings.lastPlayedTrackId
            if (settings.resumeLastPlayback && !lastId.isNullOrBlank() && _state.value.currentTrack == null) {
                val idx = tracks.indexOfFirst { it.id == lastId }
                if (idx >= 0) {
                    prepareWithoutPlaying(tracks, idx, settings.lastPlayedPositionMs)
                }
            }
        }
    }

    private fun prepareWithoutPlaying(tracks: List<Track>, startIndex: Int, positionMs: Long) {
        scope.launch {
            val mc = awaitController() ?: return@launch
            if (mc.mediaItemCount > 0) return@launch
            val items = withContext(Dispatchers.Default) {
                tracks.map { it.toMediaItemCached() }
            }
            mc.setMediaItems(items, startIndex, positionMs.coerceAtLeast(0L))
            mc.prepare()
            _positionMs.value = positionMs.coerceAtLeast(0L)
            syncFromController(mc, forceQueueRebuild = true)
        }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        tracks.forEach { trackLookup[it.id] = it }
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)

        scope.launch {
            val mc = awaitController() ?: return@launch
            val items = withContext(Dispatchers.Default) {
                tracks.map { it.toMediaItemCached() }
            }
            mc.volume = 1f
            mc.setMediaItems(items, safeIndex, 0L)
            mc.prepare()
            mc.play()
            _positionMs.value = 0L
            syncFromController(mc, forceQueueRebuild = true)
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
            syncFromController(mc, forceQueueRebuild = true)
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
            syncFromController(mc, forceQueueRebuild = true)
        }
    }

    fun removeFromQueue(index: Int) {
        val mc = controller ?: return
        if (index !in 0 until mc.mediaItemCount) return
        mc.removeMediaItem(index)
        syncFromController(mc, forceQueueRebuild = true)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mc = controller ?: return
        if (fromIndex !in 0 until mc.mediaItemCount || toIndex !in 0 until mc.mediaItemCount) return
        if (fromIndex == toIndex) return
        mc.moveMediaItem(fromIndex, toIndex)
        syncFromController(mc, forceQueueRebuild = true)
    }

    fun skipToQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index !in 0 until mc.mediaItemCount) return
        mc.volume = 1f
        mc.seekTo(index, 0L)
        if (!mc.isPlaying) mc.play()
        _positionMs.value = 0L
        syncFromController(mc, forceQueueRebuild = false)
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
            persistSessionSnapshot(mc)
        } else {
            mc.volume = 1f
            if (mc.playbackState == Player.STATE_ENDED && mc.mediaItemCount > 0) {
                mc.seekTo(0, 0L)
            }
            mc.play()
        }
    }

    fun skipNext() {
        val mc = controller ?: return
        mc.volume = 1f
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (mc.mediaItemCount > 0 && mc.repeatMode == Player.REPEAT_MODE_ALL) {
            mc.seekTo(0, 0L)
        }
    }

    fun skipPrevious() {
        val mc = controller ?: return
        mc.volume = 1f
        if (mc.currentPosition > 3500L) {
            mc.seekTo(0L)
            _positionMs.value = 0L
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
            _positionMs.value = 0L
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        val target = positionMs.coerceAtLeast(0L)
        mc.seekTo(target)
        _positionMs.value = target
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
        syncFromController(mc, forceQueueRebuild = false)
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromController(mc, forceQueueRebuild = false)
    }

    fun setPlaybackSpeed(speed: Float) {
        val mc = controller ?: return
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mc.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun scheduleSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _sleepTimerRemainingMs.value = null
            return
        }
        val totalMs = minutes * 60_000L
        _sleepTimerRemainingMs.value = totalMs
        sleepTimerJob = scope.launch {
            var remaining = totalMs
            while (isActive && remaining > 0L) {
                delay(1000L)
                remaining = (remaining - 1000L).coerceAtLeast(0L)
                _sleepTimerRemainingMs.value = remaining
                // Smooth 3-second fade-out before pausing
                if (remaining in 1L..3000L) {
                    controller?.volume = (remaining / 3000f).coerceIn(0.05f, 1f)
                }
            }
            if (isActive) {
                controller?.let { mc ->
                    mc.pause()
                    mc.volume = 1f
                    persistSessionSnapshot(mc)
                }
                _sleepTimerRemainingMs.value = null
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerRemainingMs.value = null
        controller?.volume = 1f
    }

    private fun persistSessionSnapshot(mc: MediaController) {
        val trackId = mc.currentMediaItem?.mediaId
        preferencesRepository.saveLastPlaybackPosition(trackId, mc.currentPosition.coerceAtLeast(0L))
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
            syncFromController(mc, forceQueueRebuild = true)
            mc
        } catch (_: Throwable) {
            null
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val timelineChanged = events.contains(Player.EVENT_TIMELINE_CHANGED)
            val relevantChange = timelineChanged ||
                events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                events.contains(Player.EVENT_IS_PLAYING_CHANGED) ||
                events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) ||
                events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED) ||
                events.contains(Player.EVENT_REPEAT_MODE_CHANGED) ||
                events.contains(Player.EVENT_PLAYBACK_PARAMETERS_CHANGED)
            if (relevantChange) {
                controller?.let { syncFromController(it, forceQueueRebuild = timelineChanged) }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startPositionTicker()
            } else {
                positionTickerJob?.cancel()
                controller?.let { persistSessionSnapshot(it) }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            controller?.volume = 1f
            val id = mediaItem?.mediaId
            if (!id.isNullOrBlank()) {
                recordIfNew(id)
                preferencesRepository.saveLastPlaybackPosition(id, 0L)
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
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val dur = mc.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    _positionMs.value = pos

                    // Apply smooth crossfade volume ramp ONLY for local tracks
                    val crossfadeSec = preferencesRepository.settings.value.crossfadeDurationSec
                    val isLocal = _state.value.activeSource == TrackSource.LOCAL
                    if (isLocal && crossfadeSec > 0 && dur > crossfadeSec * 2000L && _sleepTimerRemainingMs.value == null) {
                        val fadeMs = crossfadeSec * 1000L
                        val remaining = dur - pos
                        val targetVolume = when {
                            remaining in 1L..fadeMs && mc.hasNextMediaItem() ->
                                (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0.08f, 1f)
                            pos in 0L..fadeMs ->
                                (pos.toFloat() / fadeMs.toFloat()).coerceIn(0.15f, 1f)
                            else -> 1f
                        }
                        if (kotlin.math.abs(mc.volume - targetVolume) > 0.02f) {
                            mc.volume = targetVolume
                        }
                    } else if (_sleepTimerRemainingMs.value == null && mc.volume < 0.99f) {
                        mc.volume = 1f
                    }
                } else {
                    break
                }
                delay(250L)
            }
        }
    }

    private fun syncFromController(mc: MediaController, forceQueueRebuild: Boolean) {
        val itemCount = mc.mediaItemCount
        val currentIds = if (forceQueueRebuild || itemCount != lastQueueMediaIds.size) {
            List(itemCount) { mc.getMediaItemAt(it).mediaId }
        } else {
            lastQueueMediaIds
        }

        val queue = if (forceQueueRebuild || currentIds != lastQueueMediaIds || cachedQueue.size != itemCount) {
            lastQueueMediaIds = currentIds
            buildList(itemCount) {
                for (i in 0 until itemCount) {
                    val item = mc.getMediaItemAt(i)
                    val known = trackLookup[item.mediaId]
                    add(known ?: item.toFallbackTrack())
                }
            }.also { cachedQueue = it }
        } else {
            cachedQueue
        }

        val currentIdx = mc.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val currentTrack = queue.getOrNull(currentIdx)
        val duration = mc.duration.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L
        val repeat = when (mc.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
        val pos = mc.currentPosition.coerceAtLeast(0L)
        _positionMs.value = pos

        _state.value = PlaybackState(
            currentTrack = currentTrack,
            queue = queue,
            currentIndex = currentIdx,
            isPlaying = mc.isPlaying,
            positionMs = pos,
            durationMs = duration,
            shuffleEnabled = mc.shuffleModeEnabled,
            repeatMode = repeat,
            playbackSpeed = mc.playbackParameters.speed,
            isConnected = true,
            activeSource = currentTrack?.source ?: TrackSource.LOCAL
        )
    }

    private fun Track.toMediaItemCached(): MediaItem {
        val artKey = if (hasValidEnrichedCover && !enrichedCoverPath.isNullOrBlank()) {
            enrichedCoverPath
        } else {
            albumArtUri?.toString().orEmpty()
        }
        val cacheKey = "$id|$displayTitle|$displayArtist|$displayAlbum|$artKey"
        mediaItemCache[cacheKey]?.let { return it }
        return toMediaItem().also { mediaItemCache[cacheKey] = it }
    }

    private fun Track.toMediaItem(): MediaItem {
        val artUri: Uri? = if (hasValidEnrichedCover && !enrichedCoverPath.isNullOrBlank()) {
            Uri.fromFile(File(enrichedCoverPath))
        } else {
            albumArtUri
        }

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
