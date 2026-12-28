package org.tsumugi.core.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import org.tsumugi.core.nlp.SpeechPitch

/**
 * Pure-Kotlin Shadowing Voice Recorder & Pitch-Contour Analyzer.
 *
 * Captures 16 kHz mono 16-bit PCM speech, computes a normalized pitch contour (`0f..1f`)
 * using lightweight autocorrelation $F_0$ estimation (80 Hz – 420 Hz human voice band),
 * and plays back the learner's recording immediately for side-by-side shadowing comparison.
 */
@Singleton
class ShadowingRecorder @Inject constructor() {

    data class ShadowingTake(
        val pcmSamples: ShortArray,
        val durationMs: Long,
        val pitchContour: List<Float>, // Normalized 0f..1f across voiced frames
        val waveformRms: List<Float>,  // Normalized 0f..1f energy envelope
    )

    private val sampleRate = 16_000
    @Volatile
    private var recordingFlag = false
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    suspend fun recordUntilStopped(maxDurationMs: Long = 8_000L): ShadowingTake? =
        withContext(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

            val rec = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2,
                )
            }.getOrNull() ?: return@withContext null

            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                return@withContext null
            }

            audioRecord = rec
            recordingFlag = true
            val maxSamples = ((sampleRate * maxDurationMs) / 1000L).toInt()
            val collected = ShortArray(maxSamples)
            var totalRead = 0
            val chunk = ShortArray(1024)

            try {
                rec.startRecording()
                while (recordingFlag && kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive != false && totalRead < maxSamples) {
                    val toRead = minOf(chunk.size, maxSamples - totalRead)
                    val read = rec.read(chunk, 0, toRead)
                    if (read > 0) {
                        System.arraycopy(chunk, 0, collected, totalRead, read)
                        totalRead += read
                    } else if (read < 0) {
                        break
                    }
                }
            } finally {
                recordingFlag = false
                runCatching { rec.stop() }
                runCatching { rec.release() }
                audioRecord = null
            }

            if (totalRead < 1600) return@withContext null
            val trimmed = collected.copyOf(totalRead)
            val (contour, rms) = SpeechPitch.analyze(trimmed)
            ShadowingTake(
                pcmSamples = trimmed,
                durationMs = (trimmed.size * 1000L) / sampleRate,
                pitchContour = contour,
                waveformRms = rms,
            )
        }

    fun stopRecording() {
        recordingFlag = false
    }

    suspend fun playTake(take: ShadowingTake) = withContext(Dispatchers.IO) {
        if (take.pcmSamples.isEmpty()) return@withContext
        val byteCount = take.pcmSamples.size * 2
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteCount)
                .build()
        }.getOrNull() ?: return@withContext

        try {
            track.write(take.pcmSamples, 0, take.pcmSamples.size)
            track.play()
            kotlinx.coroutines.delay(take.durationMs + 120L)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    fun computePitchSimilarity(userContour: List<Float>, referenceContour: List<Float>): Int? =
        SpeechPitch.similarity(userContour, referenceContour)
}
