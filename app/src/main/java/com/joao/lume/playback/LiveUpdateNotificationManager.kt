package com.joao.lume.playback

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.joao.lume.MainActivity
import com.joao.lume.R
import com.joao.lume.ui.components.formatDurationMs

/**
 * Manages Android 16 (API 36+) Live Updates promoted ongoing notifications using
 * `setRequestPromotedOngoing(true)` + `NotificationCompat.ProgressStyle` so playback appears
 * in the Now Bar / status bar chip (e.g. Galaxy S25 Ultra / One UI 8).
 *
 * On Android < 16 or devices without promoted notification support, this cleanly no-ops and
 * lets Media3's standard MediaSession notification remain the sole media notification.
 */
class LiveUpdateNotificationManager(private val context: Context) {

    private val notificationManager: NotificationManager =
        context.getSystemService(NotificationManager::class.java)

    private var channelInitialized = false

    fun supportsLiveUpdates(): Boolean {
        if (Build.VERSION.SDK_INT < ANDROID_16_API_LEVEL) return false
        return try {
            notificationManager.canPostPromotedNotifications()
        } catch (_: Throwable) {
            false
        }
    }

    private fun hasPostNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel() {
        if (channelInitialized || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_live_update),
            // Promoted ongoing notifications MUST NOT use IMPORTANCE_MIN
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_live_update_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
        channelInitialized = true
    }

    fun update(
        title: String,
        artist: String,
        positionMs: Long,
        durationMs: Long,
        isPlaying: Boolean,
        accentColorArgb: Int,
        artworkBitmap: Bitmap?
    ) {
        if (Build.VERSION.SDK_INT < ANDROID_16_API_LEVEL) return
        if (!hasPostNotificationPermission()) return
        if (!supportsLiveUpdates()) {
            cancel()
            return
        }

        ensureChannel()

        val safeDuration = durationMs.coerceAtLeast(1L)
        val clampedPosition = positionMs.coerceIn(0L, safeDuration)
        val progressValue = ((clampedPosition.toDouble() / safeDuration.toDouble()) * PROGRESS_MAX)
            .toInt()
            .coerceIn(0, PROGRESS_MAX)

        val remainingMs = (safeDuration - clampedPosition).coerceAtLeast(0L)
        val shortChipText = if (isPlaying) {
            formatDurationMs(remainingMs)
        } else {
            "Pausado"
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_PLAYER,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(context, LumePlaybackService::class.java).apply {
            action = LumePlaybackService.ACTION_TOGGLE_PLAY_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            context,
            REQ_TOGGLE_PLAY,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextIntent = Intent(context, LumePlaybackService::class.java).apply {
            action = LumePlaybackService.ACTION_SKIP_NEXT
        }
        val nextPendingIntent = PendingIntent.getService(
            context,
            REQ_NEXT,
            nextIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val progressStyle = NotificationCompat.ProgressStyle()
            .addProgressSegment(
                NotificationCompat.ProgressStyle.Segment(PROGRESS_MAX)
                    .setColor(accentColorArgb)
            )
            .setProgress(progressValue)
            .setStyledByProgress(true)

        val playPauseLabel = if (isPlaying) {
            context.getString(R.string.action_pause)
        } else {
            context.getString(R.string.action_play)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_lume_notification)
            .setContentTitle(title.ifBlank { context.getString(R.string.app_name) })
            .setContentText(artist)
            .setSubText("${formatDurationMs(clampedPosition)} / ${formatDurationMs(safeDuration)}")
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(accentColorArgb)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(shortChipText)
            .setStyle(progressStyle)
            .addAction(
                R.drawable.ic_lume_notification,
                playPauseLabel,
                togglePendingIntent
            )
            .addAction(
                R.drawable.ic_lume_notification,
                context.getString(R.string.action_next),
                nextPendingIntent
            )

        if (artworkBitmap != null) {
            builder.setLargeIcon(artworkBitmap)
        }

        try {
            notificationManager.notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked dynamically
        } catch (_: Throwable) {
            // Fall back cleanly to standard Media3 notification
        }
    }

    fun cancel() {
        try {
            notificationManager.cancel(NOTIFICATION_ID)
        } catch (_: Throwable) {
            // Ignore
        }
    }

    companion object {
        private const val ANDROID_16_API_LEVEL = 36
        private const val CHANNEL_ID = "lume_live_playback"
        private const val NOTIFICATION_ID = 42016
        private const val PROGRESS_MAX = 1000
        private const val REQ_OPEN_PLAYER = 1001
        private const val REQ_TOGGLE_PLAY = 1002
        private const val REQ_NEXT = 1003
    }
}
