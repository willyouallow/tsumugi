package org.tsumugi.core.ocr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-demand Open Resource & ML Model Catalog downloader.
 * Zero background network activity — downloads strictly when user taps Download.
 */
@Singleton
class ModelCatalogManager @Inject constructor(
    private val mangaOcrEngine: MangaOcrEngine,
) {
    data class DownloadProgress(
        val active: Boolean = false,
        val label: String = "",
        val progress: Float = 0f,
        val detail: String = "",
        val error: String? = null,
    )

    data class AozoraCatalogEntry(
        val id: String,
        val titleJp: String,
        val titleRu: String,
        val authorJp: String,
        val levelHint: String,
        val url: String,
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _progress = MutableStateFlow(DownloadProgress())
    val progress: StateFlow<DownloadProgress> = _progress.asStateFlow()
    private val downloadMutex = Mutex()

    val extraAozoraCatalog: List<AozoraCatalogEntry> = listOf(
        AozoraCatalogEntry(
            id = "aozora_botchan_ch1",
            titleJp = "坊っちゃん (抜粋)",
            titleRu = "Мальчуган (Нацумэ Сосэки)",
            authorJp = "夏目漱石",
            levelHint = "N2",
            url = "https://www.aozora.gr.jp/cards/000148/files/752_14964.html",
        ),
        AozoraCatalogEntry(
            id = "aozora_kokoro_ch1",
            titleJp = "こころ (上・抜粋)",
            titleRu = "Сердце (Нацумэ Сосэки)",
            authorJp = "夏目漱石",
            levelHint = "N2",
            url = "https://www.aozora.gr.jp/cards/000148/files/773_14560.html",
        ),
        AozoraCatalogEntry(
            id = "aozora_wagahai_ch1",
            titleJp = "吾輩は猫である (第一章)",
            titleRu = "Ваш покорный слуга кот (Нацумэ Сосэки)",
            authorJp = "夏目漱石",
            levelHint = "N1",
            url = "https://www.aozora.gr.jp/cards/000148/files/789_14547.html",
        ),
        AozoraCatalogEntry(
            id = "aozora_ginga",
            titleJp = "銀河鉄道の夜 (抜粋)",
            titleRu = "Ночь на Галактической железной дороге (Миядзава Кэндзи)",
            authorJp = "宮沢賢治",
            levelHint = "N2",
            url = "https://www.aozora.gr.jp/cards/000081/files/456_15050.html",
        ),
        AozoraCatalogEntry(
            id = "aozora_ningen_shikkaku",
            titleJp = "人間失格 (抜粋)",
            titleRu = "Исповедь «неполноценного» человека (Дадзай Осаму)",
            authorJp = "太宰治",
            levelHint = "N1",
            url = "https://www.aozora.gr.jp/cards/000035/files/301_14912.html",
        ),
    )

    /**
     * Downloads quantized INT8 Manga-OCR encoder + decoder + vocab.txt from pinned immutable
     * HuggingFace commit revisions into app-private `filesDir/models/manga_ocr/`, enforcing
     * streaming max-byte limits and pinned SHA-256 digests on every file.
     */
    suspend fun downloadMangaOcrModel(): Result<Unit> = withContext(Dispatchers.IO) {
        if (!downloadMutex.tryLock()) {
            return@withContext Result.failure(IllegalStateException("Загрузка модели уже выполняется"))
        }
        try {
            data class ModelArtifact(
                val label: String,
                val url: String,
                val target: File,
                val expectedSha256: String,
                val maxBytes: Long,
            )
            val items = listOf(
                ModelArtifact(
                    label = "Словарь токенов (vocab.txt)",
                    url = "https://huggingface.co/mayocream/manga-ocr-onnx/resolve/$HF_REV_MAYOCREAM_VOCAB/vocab.txt",
                    target = mangaOcrEngine.vocabFile,
                    expectedSha256 = SHA256_MANGA_OCR_VOCAB,
                    maxBytes = MAX_VOCAB_BYTES,
                ),
                ModelArtifact(
                    label = "Manga-OCR Encoder INT8",
                    url = "https://huggingface.co/onnx-community/manga-ocr-base-ONNX/resolve/$HF_REV_ONNX_MANGA_OCR/onnx/encoder_model_quantized.onnx",
                    target = mangaOcrEngine.encoderFile,
                    expectedSha256 = SHA256_MANGA_OCR_ENCODER,
                    maxBytes = MAX_ONNX_MODEL_BYTES,
                ),
                ModelArtifact(
                    label = "Manga-OCR Decoder INT8",
                    url = "https://huggingface.co/onnx-community/manga-ocr-base-ONNX/resolve/$HF_REV_ONNX_MANGA_OCR/onnx/decoder_model_quantized.onnx",
                    target = mangaOcrEngine.decoderFile,
                    expectedSha256 = SHA256_MANGA_OCR_DECODER,
                    maxBytes = MAX_ONNX_MODEL_BYTES,
                ),
            )
            runCatching {
                mangaOcrEngine.releaseSessions()
                items.forEachIndexed { idx, item ->
                    downloadFileWithProgress(
                        label = item.label,
                        url = item.url,
                        target = item.target,
                        expectedSha256 = item.expectedSha256,
                        maxBytes = item.maxBytes,
                        stepIdx = idx,
                        totalSteps = items.size,
                    )
                }
                _progress.value = DownloadProgress(active = false, progress = 1f, detail = "Manga-OCR INT8 установлен (SHA-256 проверен)!")
            }.onFailure { err ->
                _progress.value = DownloadProgress(active = false, error = err.message ?: "Ошибка загрузки")
            }
        } finally {
            downloadMutex.unlock()
        }
    }

    /** Downloads and cleans a Public Domain Aozora Bunko Shift-JIS HTML classic into clean UTF-8 text (capped at 8 MB). */
    suspend fun fetchAozoraBook(entry: AozoraCatalogEntry): Result<String> = withContext(Dispatchers.IO) {
        if (!downloadMutex.tryLock()) {
            return@withContext Result.failure(IllegalStateException("Загрузка уже выполняется"))
        }
        try {
            runCatching {
                _progress.value = DownloadProgress(active = true, label = entry.titleJp, progress = 0.2f)
                val req = Request.Builder().url(entry.url).header("User-Agent", "Tsumugi/6.4").build()
                val bytes = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body
                    val contentLen = body.contentLength()
                    if (contentLen > MAX_AOZORA_BYTES) error("Файл Aozora превышает лимит 8 МБ")
                    readStreamBounded(body.byteStream(), MAX_AOZORA_BYTES, "Файл Aozora превышает лимит 8 МБ")
                }
                val html = String(bytes, Charset.forName("Shift_JIS"))
                val clean = cleanAozoraHtml(html)
                _progress.value = DownloadProgress(active = false, progress = 1f)
                if (clean.length < 100) error("Пустой текст Aozora")
                clean
            }.onFailure { err ->
                _progress.value = DownloadProgress(active = false, error = err.message)
            }
        } finally {
            downloadMutex.unlock()
        }
    }

    private fun downloadFileWithProgress(
        label: String,
        url: String,
        target: File,
        expectedSha256: String,
        maxBytes: Long,
        stepIdx: Int,
        totalSteps: Int,
    ) {
        val temp = File(target.parentFile, "${target.name}.part")
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val req = Request.Builder().url(url).header("User-Agent", "Tsumugi/6.3").build()
        try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} ($label)")
                val body = resp.body
                val totalBytes = body.contentLength()
                if (totalBytes > maxBytes) error("Размер файла $label превышает лимит")
                var copied = 0L
                val buf = ByteArray(32 * 1024)
                body.byteStream().use { input ->
                    temp.outputStream().use { out ->
                        var read = input.read(buf)
                        while (read != -1) {
                            copied += read
                            if (copied > maxBytes) error("Загрузка $label превысила допустимый размер")
                            out.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            val stepFrac = if (totalBytes > 0) (copied.toFloat() / totalBytes).coerceIn(0f, 1f) else 0.5f
                            val overall = (stepIdx + stepFrac) / totalSteps
                            val mb = copied / (1024.0 * 1024.0)
                            val totMb = if (totalBytes > 0) String.format("/ %.1f МБ", totalBytes / (1024.0 * 1024.0)) else ""
                            _progress.value = DownloadProgress(
                                active = true,
                                label = "$label (${stepIdx + 1}/$totalSteps)",
                                progress = overall,
                                detail = String.format("%.1f МБ %s", mb, totMb).trim(),
                            )
                            read = input.read(buf)
                        }
                    }
                }
            }
            val actualSha256 = bytesToHex(digest.digest())
            if (!verifySha256(actualSha256, expectedSha256)) {
                temp.delete()
                error("Нарушена контрольная сумма SHA-256 ($label): файл отклонён")
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    companion object {
        const val HF_REV_MAYOCREAM_VOCAB = "24b12778d85800835e2ca409236de281b8ab7b9f"
        const val HF_REV_ONNX_MANGA_OCR = "f9023406bb2f6b17df67bc4a327c56ecd20611f0"

        const val MAX_VOCAB_BYTES = 5L * 1024 * 1024
        const val MAX_ONNX_MODEL_BYTES = 250L * 1024 * 1024
        const val MAX_AOZORA_BYTES = 8L * 1024 * 1024

        const val SHA256_MANGA_OCR_VOCAB =
            "5cb5c5586d98a2f331d9f8828e4586479b0611bfba5d8c3b6dadffc84d6a36a3"
        const val SHA256_MANGA_OCR_ENCODER =
            "ddd1af56963093795705fa38da6ce7e6567d1658e7c7359db7e13fcd37dbf279"
        const val SHA256_MANGA_OCR_DECODER =
            "2e7177d2b0a59f1c612b694ed70c13971bee765cc2b2bc7bc9376e4753652f27"

        internal fun readStreamBounded(
            input: java.io.InputStream,
            maxBytes: Long,
            limitMessage: String,
        ): ByteArray {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            input.use { stream ->
                var read = stream.read(buf)
                while (read != -1) {
                    total += read
                    if (total > maxBytes) error(limitMessage)
                    out.write(buf, 0, read)
                    read = stream.read(buf)
                }
            }
            return out.toByteArray()
        }

        internal fun bytesToHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
            for (b in bytes) {
                append(String.format(java.util.Locale.US, "%02x", b))
            }
        }

        internal fun verifySha256(actualHex: String, expectedHex: String): Boolean {
            val a = actualHex.trim().lowercase(java.util.Locale.US)
            val e = expectedHex.trim().lowercase(java.util.Locale.US)
            return e.length == 64 && a == e
        }

        internal fun cleanAozoraHtml(html: String): String {
            val main = Regex("""<div class="main_text">(.*?)<div class="bibliographical_information">""", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.getOrNull(1) ?: html
            return main
                .replace(Regex("<rp>.*?</rp>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("<rt>.*?</rt>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("</p>|</div>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("<[^>]+>"), "")
                .replace(Regex("［＃[^］]*］"), "")
                .replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .lines()
                .map { it.trim(' ', '\t', '\u3000') }
                .filter { it.isNotEmpty() }
                .joinToString("\n\n")
                .take(24_000)
        }
    }
}
