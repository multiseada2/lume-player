package com.joao.lume.playback

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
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
 * Supports lock screen controls, headset/Bluetooth buttons, Android Auto media session discovery,
 * gapless local playback, and automatic fallback when Live Updates are unsupported.
 */
class LumePlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var liveUpdateManager: LiveUpdateNotificationManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var liveUpdateJob: Job? = null
    private var cachedArtUri: Uri? = null
    private var cachedArtBitmap: Bitmap? = null
    private var cachedAccentArgb: Int = LumePalette.DefaultAccent.toArgb()

    override fun onCreate() {
        super.onCreate()
        liveUpdateManager = LiveUpdateNotificationManager(this)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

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

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                refreshArtAndPushLiveUpdate(player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                pushLiveUpdateNow(player)
                if (isPlaying) {
                    startLiveUpdateTicker(player)
                } else {
                    liveUpdateJob?.cancel()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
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
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            liveUpdateManager.cancel()
            stopSelf()
        }
    }

    override fun onDestroy() {
        liveUpdateJob?.cancel()
        liveUpdateManager.cancel()
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun startLiveUpdateTicker(player: Player) {
        if (Build.VERSION.SDK_INT < 36) return
        liveUpdateJob?.cancel()
        liveUpdateJob = serviceScope.launch {
            while (isActive && player.isPlaying) {
                pushLiveUpdateNow(player)
                delay(2000L)
            }
        }
    }

    private fun refreshArtAndPushLiveUpdate(player: Player) {
        if (Build.VERSION.SDK_INT < 36) return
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
        if (Build.VERSION.SDK_INT < 36) return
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
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.joao.lume.action.TOGGLE_PLAY_PAUSE"
        const val ACTION_SKIP_NEXT = "com.joao.lume.action.SKIP_NEXT"
        const val ACTION_SKIP_PREVIOUS = "com.joao.lume.action.SKIP_PREVIOUS"
    }
}
