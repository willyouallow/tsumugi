package org.tsumugi.core.nlp

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** F0 estimates on 40 ms frames, 20 ms hop. Same lag range and scaling as the asset builder. */
object SpeechPitch {
    fun analyze(samples: ShortArray): Pair<List<Float>, List<Float>> {
        val pitch = mutableListOf<Float>()
        val rms = mutableListOf<Float>()
        val frame = DoubleArray(640)
        val scores = DoubleArray(190)
        for (start in 0..samples.size - frame.size step 320) {
            var mean = 0.0
            for (i in frame.indices) mean += samples[start + i].toDouble()
            mean /= frame.size
            for (i in frame.indices) frame[i] = (samples[start + i] - mean) / 32768.0
            val energy = frame.sumOf { it * it }
            val level = sqrt(energy / frame.size).toFloat()
            rms.add(level)
            if (level < 0.008f) continue
            for (lag in 37..189) {
                var numerator = 0.0
                var denominator = 0.0
                for (i in lag until frame.size) {
                    val x = frame[i]
                    val y = frame[i - lag]
                    numerator += 2 * x * y
                    denominator += x * x + y * y
                }
                scores[lag] = numerator / denominator.coerceAtLeast(1e-12)
            }
            val lag = (38..188).firstOrNull {
                scores[it] > 0.62 && scores[it] >= scores[it - 1] && scores[it] > scores[it + 1]
            } ?: continue
            pitch.add(ln(16000f / lag))
        }
        val ordered = pitch.sorted()
        val median = ordered.getOrNull(ordered.size / 2) ?: 0f
        val peak = (rms.maxOrNull() ?: 0f).coerceAtLeast(0.001f)
        return pitch.map { (0.5f + it - median).coerceIn(0f, 1f) } to rms.map { it / peak }
    }

    /** Banded dynamic time warping. Missing/too short voiced data yields no grade. */
    fun similarity(user: List<Float>, reference: List<Float>): Int? {
        if (minOf(user.size, reference.size) < 4) return null
        val n = user.size
        val m = reference.size
        val width = maxOf(3, m / 4)
        var previous = FloatArray(m + 1) { Float.POSITIVE_INFINITY }
        previous[0] = 0f
        for (i in 1..n) {
            val row = FloatArray(m + 1) { Float.POSITIVE_INFINITY }
            val mid = i * m / n
            for (j in maxOf(1, mid - width)..minOf(m, mid + width)) {
                val cost = abs(user[i - 1] - reference[j - 1])
                row[j] = cost + minOf(previous[j - 1], previous[j] + 0.025f, row[j - 1] + 0.025f)
            }
            previous = row
        }
        if (!previous[m].isFinite()) return null
        val mismatch = previous[m] / maxOf(n, m)
        val coverage = (2f * minOf(n, m) / maxOf(n, m)).coerceAtMost(1f)
        return ((1f - 2f * mismatch) * coverage * 100).roundToInt().coerceIn(0, 100)
    }
}
