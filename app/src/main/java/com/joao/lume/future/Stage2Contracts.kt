package com.joao.lume.future

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Structural placeholders reserved for Stage 2 features explicitly scoped out of Stage 1
 * (per TASK.md: LRCLIB synced lyrics, Glance home widget, sleep timer, equalizer, crossfade).
 */

data class SyncedLyricLine(
    val timestampMs: Long,
    val text: String
)

interface LyricsProvider {
    suspend fun fetchSyncedLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): List<SyncedLyricLine>
}

class UnimplementedLyricsProvider : LyricsProvider {
    override suspend fun fetchSyncedLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): List<SyncedLyricLine> = emptyList()
}

interface SleepTimerController {
    val remainingMillis: Flow<Long?>
    fun scheduleMinutes(minutes: Int)
    fun cancel()
}

class NoOpSleepTimerController : SleepTimerController {
    override val remainingMillis: Flow<Long?> = flowOf(null)
    override fun scheduleMinutes(minutes: Int) = Unit
    override fun cancel() = Unit
}

data class AudioEffectsConfig(
    val crossfadeDurationMs: Int = 0,
    val equalizerSessionId: Int = 0
)

interface AudioEffectsController {
    fun currentConfig(): AudioEffectsConfig
    fun setCrossfadeDurationMs(durationMs: Int)
}

class NoOpAudioEffectsController : AudioEffectsController {
    override fun currentConfig(): AudioEffectsConfig = AudioEffectsConfig()
    override fun setCrossfadeDurationMs(durationMs: Int) = Unit
}
