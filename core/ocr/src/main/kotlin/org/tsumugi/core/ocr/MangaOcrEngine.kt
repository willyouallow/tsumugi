package org.tsumugi.core.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure FOSS on-device offline Japanese Manga-OCR engine powered by ONNX Runtime (`arm64-v8a`).
 *
 * Compatible with `onnx-community/manga-ocr-base-ONNX` (`encoder_model_quantized.onnx` +
 * `decoder_model_quantized.onnx`) and `mayocream/manga-ocr-onnx` (`vocab.txt`).
 *
 * Preprocessing follows ViTFeatureExtractor (`224x224`, grayscale -> 3-channel RGB,
 * rescale `1/255`, normalize `(x - 0.5) / 0.5` -> `[-1, 1]`, NCHW `[1, 3, 224, 224]`).
 */
@Singleton
class MangaOcrEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    sealed interface OcrResult {
        data class Success(val text: String, val elapsedMs: Long) : OcrResult
        data object ModelNotInstalled : OcrResult
        data class Error(val message: String) : OcrResult
    }

    private val sessionLock = Any()
    private var env: OrtEnvironment? = null
    private var encoderSession: OrtSession? = null
    private var decoderSession: OrtSession? = null
    private var vocab: List<String> = emptyList()

    val modelsDir: File
        get() = File(context.filesDir, "models/manga_ocr").apply { mkdirs() }

    val encoderFile: File get() = File(modelsDir, "encoder_model_quantized.onnx")
    val decoderFile: File get() = File(modelsDir, "decoder_model_quantized.onnx")
    val vocabFile: File get() = File(modelsDir, "vocab.txt")

    fun isModelInstalled(): Boolean =
        encoderFile.exists() && encoderFile.length() > 1_000_000L &&
            decoderFile.exists() && decoderFile.length() > 1_000_000L &&
            vocabFile.exists() && vocabFile.length() > 1_000L

    fun installedSizeMb(): Double {
        val total = listOf(encoderFile, decoderFile, vocabFile).sumOf { if (it.exists()) it.length() else 0L }
        return total / (1024.0 * 1024.0)
    }

    fun deleteModel() {
        synchronized(sessionLock) {
            releaseSessionsLocked()
            listOf(encoderFile, decoderFile, vocabFile).forEach { if (it.exists()) runCatching { it.delete() } }
        }
    }

    fun releaseSessions() {
        synchronized(sessionLock) {
            releaseSessionsLocked()
        }
    }

    private fun releaseSessionsLocked() {
        runCatching { encoderSession?.close() }
        runCatching { decoderSession?.close() }
        encoderSession = null
        decoderSession = null
        vocab = emptyList()
    }

    private fun ensureLoadedLocked(): Boolean {
        if (!isModelInstalled()) return false
        if (encoderSession != null && decoderSession != null && vocab.isNotEmpty()) return true

        val ortEnv = env ?: OrtEnvironment.getEnvironment().also { env = it }
        OrtSession.SessionOptions().use { opts ->
            opts.setIntraOpNumThreads(4)
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
            encoderSession = ortEnv.createSession(encoderFile.absolutePath, opts)
            decoderSession = ortEnv.createSession(decoderFile.absolutePath, opts)
        }
        vocab = vocabFile.readLines(Charsets.UTF_8)
        return vocab.isNotEmpty()
    }

    suspend fun recognize(bitmap: Bitmap): OcrResult = withContext(Dispatchers.Default) {
        if (!isModelInstalled()) return@withContext OcrResult.ModelNotInstalled
        val start = System.currentTimeMillis()
        val ctx = currentCoroutineContext()
        val pixelData = preprocessViT224(bitmap)
        ctx.ensureActive()

        try {
            val decoded = synchronized(sessionLock) {
                if (!ensureLoadedLocked()) return@synchronized null
                val ortEnv = env ?: return@synchronized null
                val enc = encoderSession ?: return@synchronized null
                val dec = decoderSession ?: return@synchronized null

                val pixelTensor = OnnxTensor.createTensor(
                    ortEnv,
                    FloatBuffer.wrap(pixelData),
                    longArrayOf(1L, 3L, 224L, 224L),
                )
                val encOutput = try {
                    val encInputName = enc.inputNames.firstOrNull() ?: "pixel_values"
                    enc.run(mapOf(encInputName to pixelTensor))
                } finally {
                    runCatching { pixelTensor.close() }
                }

                // Note: upstream `onnx-community/manga-ocr-base-ONNX` exports `decoder_model_quantized.onnx`
                // without `past_key_values` KV-cache inputs, so each step feeds the accumulated token prefix.
                // Guard against degenerate repetition loops on blank/noisy crops to avoid wasting CPU up to maxSteps.
                val tokenIds = mutableListOf(2L) // decoder_start_token_id = 2 ([CLS])
                val eosId = 3L                   // eos_token_id = 3 ([SEP])
                val maxSteps = 96

                try {
                    val hiddenTensor = encOutput[0] as OnnxTensor
                    val decInputNames = dec.inputNames
                    val idsName = decInputNames.firstOrNull { it.contains("input_ids") } ?: "input_ids"
                    val encStateName = decInputNames.firstOrNull { it.contains("encoder_hidden") } ?: "encoder_hidden_states"

                    for (step in 0 until maxSteps) {
                        ctx.ensureActive()
                        val idsArr = tokenIds.toLongArray()
                        val idsTensor = OnnxTensor.createTensor(
                            ortEnv,
                            LongBuffer.wrap(idsArr),
                            longArrayOf(1L, idsArr.size.toLong()),
                        )
                        val nextId = try {
                            val feed = LinkedHashMap<String, OnnxTensor>(2)
                            feed[idsName] = idsTensor
                            feed[encStateName] = hiddenTensor
                            dec.run(feed).use { decOut ->
                                extractLastTokenArgmax(decOut[0] as OnnxTensor)
                            }
                        } finally {
                            runCatching { idsTensor.close() }
                        }

                        if (nextId == eosId || nextId == 0L) break
                        tokenIds.add(nextId)
                        if (shouldStopOnRepetition(tokenIds)) break
                    }
                } finally {
                    runCatching { encOutput.close() }
                }

                decodeTokens(tokenIds.drop(1))
            } ?: return@withContext OcrResult.ModelNotInstalled

            OcrResult.Success(
                text = decoded,
                elapsedMs = System.currentTimeMillis() - start,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (err: Throwable) {
            OcrResult.Error(err.message ?: "ONNX inference error")
        }
    }

    private fun preprocessViT224(src: Bitmap): FloatArray {
        val scaled = Bitmap.createScaledBitmap(src, 224, 224, true)
        val pixels = IntArray(224 * 224)
        scaled.getPixels(pixels, 0, 224, 0, 0, 224, 224)
        if (scaled !== src) scaled.recycle()

        // Manga-OCR converts crop to L (luminance grayscale), then repeats across 3 channels,
        // rescales 1/255 and normalizes (x - 0.5) / 0.5 -> [-1, 1] in NCHW layout.
        val planeSize = 224 * 224
        val out = FloatArray(3 * planeSize)
        for (i in 0 until planeSize) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val gray = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val norm = (gray - 0.5f) / 0.5f
            out[i] = norm
            out[planeSize + i] = norm
            out[2 * planeSize + i] = norm
        }
        return out
    }

    private fun extractLastTokenArgmax(logitsTensor: OnnxTensor): Long {
        val shape = logitsTensor.info.shape
        val buf = logitsTensor.floatBuffer
        val vocabSize = shape.last().toInt()
        val seqLen = if (shape.size >= 3) shape[1].toInt() else 1
        val offset = (seqLen - 1) * vocabSize

        var bestIdx = 0
        var bestVal = Float.NEGATIVE_INFINITY
        for (v in 0 until vocabSize) {
            val score = buf.get(offset + v)
            if (score > bestVal) {
                bestVal = score
                bestIdx = v
            }
        }
        return bestIdx.toLong()
    }

    private fun decodeTokens(ids: List<Long>): String {
        val sb = StringBuilder()
        for (id in ids) {
            val idx = id.toInt()
            if (idx !in vocab.indices) continue
            val tok = vocab[idx]
            if (tok.startsWith("[") && tok.endsWith("]")) continue
            sb.append(tok.removePrefix("##"))
        }
        return sb.toString()
            .replace(" ", "")
            .replace("　", "")
            .replace("...", "…")
            .trim()
    }

    companion object {
        /**
         * Detects degenerate decoder repetition loops (6 identical consecutive tokens or
         * 4 consecutive identical bigrams) so noisy crops don't burn CPU for all 96 steps.
         */
        internal fun shouldStopOnRepetition(tokenIds: List<Long>): Boolean {
            val n = tokenIds.size
            if (n >= 7) {
                val last = tokenIds[n - 1]
                var same = 1
                var i = n - 2
                while (i >= 1 && tokenIds[i] == last) {
                    same += 1
                    if (same >= 6) return true
                    i -= 1
                }
            }
            if (n >= 9) {
                val a = tokenIds[n - 2]
                val b = tokenIds[n - 1]
                if (tokenIds[n - 4] == a && tokenIds[n - 3] == b &&
                    tokenIds[n - 6] == a && tokenIds[n - 5] == b &&
                    tokenIds[n - 8] == a && tokenIds[n - 7] == b
                ) {
                    return true
                }
            }
            return false
        }
    }
}
