package com.joao.lume.playback

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.joao.lume.LumeApplication
import com.joao.lume.MainActivity
import com.joao.lume.R
import com.joao.lume.data.settings.HeadsetDisconnectAction
import com.joao.lume.ui.theme.LumePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground Media3 playback service hosting ExoPlayer + MediaSession + Android 16 Live Updates.
 * V2 additions:
 * - Real LoudnessEnhancer volume normalization (strictly for local tracks)
 * - Gapless playback configuration
 * - Reactive settings integration (headset disconnect, Live Updates, volume normalization)
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class LumePlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private lateinit var liveUpdateManager: LiveUpdateNotificationManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var liveUpdateJob: Job? = null
    private var cachedArtUri: Uri? = null
    private var cachedArtBitmap: Bitmap? = null
    private var cachedAccentArgb: Int = LumePalette.DefaultAccent.toArgb()

    override fun onCreate() {
        super.onCreate()
        liveUpdateManager = LiveUpdateNotificationManager(this)
        val app = applicationContext as? LumeApplication
        val initialSettings = app?.container?.preferencesRepository?.settings?.value

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, initialSettings?.audioFocusEnabled ?: true)
            .setHandleAudioBecomingNoisy(
                (initialSettings?.onHeadsetDisconnect ?: HeadsetDisconnectAction.PAUSE) == HeadsetDisconnectAction.PAUSE
            )
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exoPlayer = player

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(MEDIA_CHANNEL_ID)
            .setChannelName(R.string.notification_channel_playback)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_lume_notification)
        setMediaNotificationProvider(notificationProvider)

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
        mediaSession = session

        // React to live settings changes (autoPlay, normalization, headset disconnect, Live Updates)
        app?.container?.preferencesRepository?.settings?.let { settingsFlow ->
            serviceScope.launch {
                settingsFlow.collect { settings ->
                    player.setHandleAudioBecomingNoisy(
                        settings.onHeadsetDisconnect == HeadsetDisconnectAction.PAUSE
                    )
                    player.pauseAtEndOfMediaItems = !settings.autoPlay
                    applyVolumeNormalization(player.audioSessionId, settings.volumeNormalization)
                    if (!settings.liveUpdatesEnabled) {
                        liveUpdateJob?.cancel()
                        liveUpdateManager.cancel()
                    }
                }
            }
        }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                val normalize = app?.container?.preferencesRepository?.settings?.value?.volumeNormalization ?: false
                applyVolumeNormalization(audioSessionId, normalize)
                AudioSpectrumEngine.updateMediaSession(audioSessionId, player.isPlaying)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                refreshArtAndPushLiveUpdate(player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                AudioSpectrumEngine.updateMediaSession(player.audioSessionId, isPlaying)
                pushLiveUpdateNow(player)
                if (isPlaying) {
                    startLiveUpdateTicker(player)
                } else {
                    liveUpdateJob?.cancel()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    AudioSpectrumEngine.updateMediaSession(player.audioSessionId, false)
                    liveUpdateJob?.cancel()
                    if (playbackState == Player.STATE_IDLE) {
                        liveUpdateManager.cancel()
                    }
                } else {
                    pushLiveUpdateNow(player)
                }
            }
        })
    }

    private fun applyVolumeNormalization(audioSessionId: Int, enabled: Boolean) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        try {
            if (!enabled) {
                loudnessEnhancer?.enabled = false
                return
            }
            val enhancer = loudnessEnhancer ?: LoudnessEnhancer(audioSessionId).also {
                loudnessEnhancer = it
            }
            enhancer.setTargetGain(NORMALIZATION_GAIN_MB)
            enhancer.enabled = true
        } catch (_: Throwable) {
            // Audio effect unavailable on this device/codec; degrade gracefully
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = mediaSession?.player
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> {
                if (player != null) {
                    if (player.isPlaying) player.pause() else player.play()
                }
            }
            ACTION_SKIP_NEXT -> {
                if (player != null && player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                }
            }
            ACTION_SKIP_PREVIOUS -> {
                if (player != null) {
                    if (player.currentPosition > 3500L) {
                        player.seekTo(0L)
                    } else if (player.hasPreviousMediaItem()) {
                        player.seekToPreviousMediaItem()
                    }
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val app = applicationContext as? LumeApplication
        val allowBackground = app?.container?.preferencesRepository?.settings?.value?.backgroundPlayback ?: true
        val player = mediaSession?.player
        if (!allowBackground || player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            player?.pause()
            liveUpdateManager.cancel()
            stopSelf()
        }
    }

    override fun onDestroy() {
        liveUpdateJob?.cancel()
        liveUpdateManager.cancel()
        AudioSpectrumEngine.release()
        serviceScope.cancel()
        try {
            loudnessEnhancer?.release()
        } catch (_: Throwable) {
            // Ignore
        }
        loudnessEnhancer = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        super.onDestroy()
    }

    private fun isLiveUpdatesAllowed(): Boolean {
        val app = applicationContext as? LumeApplication
        return Build.VERSION.SDK_INT >= 36 &&
            (app?.container?.preferencesRepository?.settings?.value?.liveUpdatesEnabled ?: true)
    }

    private fun startLiveUpdateTicker(player: Player) {
        if (!isLiveUpdatesAllowed()) return
        liveUpdateJob?.cancel()
        liveUpdateJob = serviceScope.launch {
            while (isActive && player.isPlaying) {
                pushLiveUpdateNow(player)
                delay(2000L)
            }
        }
    }

    private fun refreshArtAndPushLiveUpdate(player: Player) {
        if (!isLiveUpdatesAllowed()) return
        val artUri = player.currentMediaItem?.mediaMetadata?.artworkUri
        if (artUri == cachedArtUri) {
            pushLiveUpdateNow(player)
            return
        }
        cachedArtUri = artUri
        cachedArtBitmap = null
        cachedAccentArgb = LumePalette.DefaultAccent.toArgb()
        pushLiveUpdateNow(player)

        if (artUri == null) return
        val app = applicationContext as? LumeApplication ?: return
        serviceScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    val req = ImageRequest.Builder(this@LumePlaybackService)
                        .data(artUri)
                        .size(256, 256)
                        .allowHardware(false)
                        .build()
                    (app.container.imageLoader.execute(req) as? SuccessResult)?.image?.toBitmap()
                } catch (_: Throwable) {
                    null
                }
            }
            val palette = app.container.paletteExtractor.extract(artUri, artUri.toString())
            if (cachedArtUri == artUri) {
                cachedArtBitmap = bitmap
                cachedAccentArgb = palette.accent.toArgb()
                pushLiveUpdateNow(player)
            }
        }
    }

    private fun pushLiveUpdateNow(player: Player) {
        if (!isLiveUpdatesAllowed()) return
        val item = player.currentMediaItem
        if (item == null) {
            liveUpdateManager.cancel()
            return
        }
        val meta = item.mediaMetadata
        val title = meta.title?.toString().orEmpty()
        val artist = meta.artist?.toString().orEmpty()
        val duration = player.duration.takeIf { it > 0L } ?: 1L
        val position = player.currentPosition.coerceAtLeast(0L)

        liveUpdateManager.update(
            title = title,
            artist = artist,
            positionMs = position,
            durationMs = duration,
            isPlaying = player.isPlaying,
            accentColorArgb = cachedAccentArgb,
            artworkBitmap = cachedArtBitmap
        )
    }

    companion object {
        private const val MEDIA_CHANNEL_ID = "lume_media_playback"
        private const val NORMALIZATION_GAIN_MB = 350 // +3.5 dB subtle loudness leveling
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.joao.lume.action.TOGGLE_PLAY_PAUSE"
        const val ACTION_SKIP_NEXT = "com.joao.lume.action.SKIP_NEXT"
        const val ACTION_SKIP_PREVIOUS = "com.joao.lume.action.SKIP_PREVIOUS"
    }
}
