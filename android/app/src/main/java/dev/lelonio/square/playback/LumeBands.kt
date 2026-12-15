package dev.lelonio.square.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Only decoded audio destined for this player's output. Never changes the input buffer. */
internal object LumeBands {
    private val signal = MutableStateFlow(FloatArray(24))
    val levels = signal.asStateFlow()
    @Volatile private var epoch = 0
    @Volatile private var running = false

    fun listen(on: Boolean) {
        running = false
        epoch++
        signal.value = FloatArray(24)
        running = on
    }

    // Keep independent decoders on their own audio threads, with no locks on the sink.
    private class Analyzer(val rate: Int, val channels: Int, val floating: Boolean, val epoch: Int, val fft: SpectrumFft)
    private val analysis = ThreadLocal<Analyzer>()

    fun pcm(data: ByteBuffer, bytes: Int, rate: Int, channels: Int, floating: Boolean = false) {
        if (!running || rate !in 8000..384000 || channels !in 1..8) return
        val generation = epoch
        val active = analysis.get()?.takeIf { it.rate == rate && it.channels == channels && it.floating == floating && it.epoch == generation }
            ?: Analyzer(rate, channels, floating, generation, SpectrumFft(rate)).also { analysis.set(it) }
        val buffer = data.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val stride = channels * if (floating) 4 else 2
        val end = buffer.position() + minOf(buffer.remaining(), bytes)
        while (buffer.position() <= end - stride) {
            var value = 0f
            repeat(channels) { value += if (floating) buffer.float else buffer.short / 32768f }
            val frame = active.fft.push(if (value.isFinite()) value / channels else 0f)
            if (frame != null && running && epoch == generation) signal.value = frame
        }
    }
}
