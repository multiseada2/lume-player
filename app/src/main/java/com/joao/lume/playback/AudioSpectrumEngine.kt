package com.joao.lume.playback

import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.hypot
import kotlin.math.ln

enum class SpectrumSignalSource(val label: String) {
    IDLE("Parado"),
    REAL_LOCAL_VISUALIZER("Análise real (Media3 Visualizer)"),
    ESTIMATED_STATE("Modo estimado pelo estado de reprodução")
}

/**
 * Process-wide lifecycle-safe audio spectrum bridge for local Media3 playback.
 *
 * - Attaches Android [Visualizer] ONLY to our own ExoPlayer [audioSessionId] when local playback is
 *   playing and the OS/permissions allow it. NEVER captures audio from other apps.
 * - Automatically detaches and releases [Visualizer] when UI is hidden, disabled, or playback pauses.
 * - Falls back gracefully to [SpectrumSignalSource.ESTIMATED_STATE] when permission or hardware
 *   Visualizer is unavailable, always reporting the true [signalSource] honestly.
 */
object AudioSpectrumEngine {

    const val BAND_COUNT = 24

    private val _bands = MutableStateFlow(FloatArray(BAND_COUNT))
    val bands: StateFlow<FloatArray> = _bands.asStateFlow()

    private val _signalSource = MutableStateFlow(SpectrumSignalSource.IDLE)
    val signalSource: StateFlow<SpectrumSignalSource> = _signalSource.asStateFlow()

    @Volatile
    private var currentAudioSessionId: Int = 0

    @Volatile
    private var isLocalPlaying: Boolean = false

    @Volatile
    private var activeConsumers: Int = 0

    private var visualizer: Visualizer? = null
    private val lock = Any()

    fun updateMediaSession(audioSessionId: Int, isPlaying: Boolean) {
        synchronized(lock) {
            val sessionChanged = audioSessionId != currentAudioSessionId
            currentAudioSessionId = audioSessionId
            isLocalPlaying = isPlaying
            if (!isPlaying || activeConsumers <= 0) {
                releaseVisualizerLocked()
                _bands.value = FloatArray(BAND_COUNT)
                _signalSource.value = if (isPlaying) SpectrumSignalSource.ESTIMATED_STATE else SpectrumSignalSource.IDLE
            } else if (sessionChanged || visualizer == null) {
                attachVisualizerLocked()
            }
        }
    }

    fun registerUiConsumer() {
        synchronized(lock) {
            activeConsumers++
            if (isLocalPlaying) {
                attachVisualizerLocked()
            }
        }
    }

    fun unregisterUiConsumer() {
        synchronized(lock) {
            activeConsumers = (activeConsumers - 1).coerceAtLeast(0)
            if (activeConsumers == 0) {
                releaseVisualizerLocked()
            }
        }
    }

    fun release() {
        synchronized(lock) {
            activeConsumers = 0
            isLocalPlaying = false
            releaseVisualizerLocked()
            _bands.value = FloatArray(BAND_COUNT)
            _signalSource.value = SpectrumSignalSource.IDLE
        }
    }

    private fun attachVisualizerLocked() {
        releaseVisualizerLocked()
        val sessionId = currentAudioSessionId
        if (sessionId <= 0 || !isLocalPlaying || activeConsumers <= 0) {
            _signalSource.value = if (isLocalPlaying) SpectrumSignalSource.ESTIMATED_STATE else SpectrumSignalSource.IDLE
            return
        }

        try {
            val viz = Visualizer(sessionId).apply {
                val range = Visualizer.getCaptureSizeRange()
                captureSize = range[0].coerceAtLeast(128).coerceAtMost(range[1])
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft != null && fft.size >= 4) {
                                _bands.value = computeNormalizedBands(fft, BAND_COUNT)
                            }
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    false,
                    true
                )
                enabled = true
            }
            visualizer = viz
            _signalSource.value = SpectrumSignalSource.REAL_LOCAL_VISUALIZER
        } catch (_: Throwable) {
            // RECORD_AUDIO not granted or device HAL does not support Visualizer: honest estimated mode
            releaseVisualizerLocked()
            _signalSource.value = SpectrumSignalSource.ESTIMATED_STATE
        }
    }

    private fun releaseVisualizerLocked() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Throwable) {
            // Ignore teardown failures
        }
        visualizer = null
    }

    /**
     * Pure-JVM FFT byte array to logarithmic normalized [bandCount] buckets (0f..1f).
     */
    fun computeNormalizedBands(fft: ByteArray, bandCount: Int = BAND_COUNT): FloatArray {
        val result = FloatArray(bandCount)
        val binCount = (fft.size / 2).coerceAtLeast(1)
        val usableBins = (binCount / 2).coerceAtLeast(1)
        val step = (usableBins.toFloat() / bandCount.toFloat()).coerceAtLeast(1f)

        for (b in 0 until bandCount) {
            val start = (b * step).toInt().coerceIn(1, usableBins)
            val end = ((b + 1) * step).toInt().coerceIn(start, usableBins)
            var peak = 0.0
            for (k in start..end) {
                val idx = k * 2
                if (idx + 1 < fft.size) {
                    val re = fft[idx].toDouble()
                    val im = fft[idx + 1].toDouble()
                    val mag = hypot(re, im)
                    if (mag > peak) peak = mag
                }
            }
            val db = if (peak > 0.0) (ln(1.0 + peak) / ln(1.0 + 128.0)) else 0.0
            result[b] = db.toFloat().coerceIn(0f, 1f)
        }
        return result
    }
}
