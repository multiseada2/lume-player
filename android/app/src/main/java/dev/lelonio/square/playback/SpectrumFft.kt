package dev.lelonio.square.playback

import kotlin.math.*

/** One analyzer per decoder format. No allocations in the sample loop. */
internal class SpectrumFft(rate: Int) {
    private val n = 1024
    private val re = FloatArray(n)
    private val im = FloatArray(n)
    private val window = FloatArray(n) { (.5 - .5 * cos(2 * PI * it / (n - 1))).toFloat() }
    private val cosine = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val sine = FloatArray(n / 2) { -sin(2 * PI * it / n).toFloat() }
    private val reverse = IntArray(n) { Integer.reverse(it) ushr 22 }
    private val levels = FloatArray(24)
    private val bucket = IntArray(n / 2) {
        val hz = it.toDouble() * rate / n
        (ln(hz.coerceAtLeast(50.0) / 50) / ln(320.0) * levels.size).toInt().coerceIn(levels.indices)
    }
    private var index = 0
    private val interval = max(n, rate / 30)

    fun push(sample: Float): FloatArray? {
        if (index < n) re[reverse[index]] = sample * window[index]
        if (++index < interval) return null
        index = 0
        im.fill(0f)
        var half = 1
        while (half < n) {
            val stride = n / (2 * half)
            for (base in 0 until n step half * 2) {
                for (j in 0 until half) {
                    val a = base + j
                    val b = a + half
                    val c = cosine[j * stride]
                    val s = sine[j * stride]
                    val x = re[b] * c - im[b] * s
                    val y = re[b] * s + im[b] * c
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                }
            }
            half *= 2
        }
        val result = FloatArray(levels.size)
        for (k in 1 until n / 2) {
            val power = re[k] * re[k] + im[k] * im[k]
            val i = bucket[k]
            if (power > result[i]) result[i] = power
        }
        for (i in levels.indices) {
            val db = 10f * log10((result[i] * 16f / (n * n)).coerceAtLeast(1e-8f))
            val normalized = ((db + 68f) / 65f).coerceIn(0f, 1f)
            val previous = levels[i]
            levels[i] = previous + (normalized - previous) * if (normalized > previous) .86f else .23f
            result[i] = levels[i]
        }
        return result
    }

    fun reset() { index = 0; levels.fill(0f) }
}
