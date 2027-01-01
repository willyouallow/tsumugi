package org.tsumugi.core.audio

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Strictly opt-in downloader for the official Kokoro-82M Studio Vocabulary & Kana Audio Pack.
 * Zero background network calls — downloads only when explicitly triggered by the user,
 * verifies pinned SHA-256 integrity, and installs clips into `filesDir/audio_packs/`.
 */
@Singleton
class StudioAudioPackDownloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioEngine: TsumugiAudioEngine,
) {
    data class DownloadState(
        val active: Boolean = false,
        val progress: Float = 0f,
        val detail: String = "",
        val error: String? = null,
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val downloadMutex = Mutex()
    private val _state = MutableStateFlow(DownloadState())
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    suspend fun downloadAndInstallVocabKanaPack(): Result<Int> = withContext(Dispatchers.IO) {
        if (!downloadMutex.tryLock()) {
            return@withContext Result.failure(IllegalStateException("Загрузка аудиопака уже выполняется"))
        }
        val tempZip = File(context.cacheDir, "tsumugi_vocab_kana_audio_pack.zip.part")
        try {
            runCatching {
                _state.value = DownloadState(
                    active = true,
                    progress = 0.02f,
                    detail = "Подключение к GitHub Releases…",
                )
                val req = Request.Builder()
                    .url(VOCAB_KANA_AUDIO_PACK_URL)
                    .header("User-Agent", "Tsumugi/6.6")
                    .build()
                val digest = MessageDigest.getInstance("SHA-256")
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} при загрузке аудиопака")
                    val body = resp.body
                    val totalBytes = body.contentLength()
                    if (totalBytes > MAX_AUDIO_PACK_BYTES) {
                        error("Размер аудиопака превышает допустимый лимит")
                    }
                    var copied = 0L
                    var lastEmit = 0L
                    val buf = ByteArray(32 * 1024)
                    body.byteStream().use { input ->
                        tempZip.outputStream().use { out ->
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                copied += read
                                if (copied > MAX_AUDIO_PACK_BYTES) {
                                    error("Загрузка аудиопака превысила допустимый лимит")
                                }
                                out.write(buf, 0, read)
                                digest.update(buf, 0, read)
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 120L || copied == totalBytes) {
                                    lastEmit = now
                                    val frac = if (totalBytes > 0) {
                                        (copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0.45f
                                    }
                                    val mb = copied / (1024.0 * 1024.0)
                                    val tot = if (totalBytes > 0) {
                                        String.format(Locale.US, " / %.1f МБ", totalBytes / (1024.0 * 1024.0))
                                    } else {
                                        ""
                                    }
                                    _state.value = DownloadState(
                                        active = true,
                                        progress = (frac * 0.80f).coerceIn(0.02f, 0.80f),
                                        detail = String.format(Locale.US, "Загрузка: %.1f МБ%s", mb, tot),
                                    )
                                }
                            }
                        }
                    }
                }

                _state.value = DownloadState(
                    active = true,
                    progress = 0.85f,
                    detail = "Проверка SHA-256…",
                )
                val actualSha = bytesToHex(digest.digest())
                if (!verifySha256(actualSha, SHA256_VOCAB_KANA_AUDIO_PACK)) {
                    error("Нарушена контрольная сумма SHA-256 аудиопака: файл отклонён")
                }

                _state.value = DownloadState(
                    active = true,
                    progress = 0.90f,
                    detail = "Распаковка клипов…",
                )
                val installed = audioEngine.installAudioPackFromFile(tempZip)
                if (installed <= 0) error("Архив аудиопака пуст или повреждён")

                _state.value = DownloadState(
                    active = false,
                    progress = 1f,
                    detail = "Установлено $installed студийных записей (SHA-256 проверен)",
                )
                installed
            }.onFailure { err ->
                _state.value = DownloadState(
                    active = false,
                    progress = 0f,
                    error = err.message ?: "Не удалось загрузить аудиопак",
                )
            }
        } finally {
            tempZip.delete()
            downloadMutex.unlock()
        }
    }

    suspend fun uninstallVocabKanaPack(): Int = withContext(Dispatchers.IO) {
        val removed = audioEngine.clearAudioPack()
        _state.value = DownloadState(active = false, progress = 0f, detail = "")
        removed
    }

    companion object {
        const val VOCAB_KANA_AUDIO_PACK_URL =
            "https://github.com/willyouallow/tsumugi/releases/download/v6.6.0/tsumugi-vocab-kana-audio-v1.zip"

        const val MAX_AUDIO_PACK_BYTES = 32L * 1024L * 1024L

        const val SHA256_VOCAB_KANA_AUDIO_PACK =
            "a8874b5cdcd85429693de63d058d9f3539963df96d2c2bf8d3d18dc4ba26ab95"

        internal fun verifySha256(actualHex: String, expectedHex: String): Boolean =
            actualHex.length == 64 && expectedHex.length == 64 && actualHex.equals(expectedHex, ignoreCase = true)

        internal fun isTrustedPackUrl(url: String): Boolean =
            url.startsWith("https://github.com/willyouallow/tsumugi/releases/download/") &&
                url.endsWith(".zip")

        private fun bytesToHex(bytes: ByteArray): String {
            val sb = StringBuilder(bytes.size * 2)
            for (b in bytes) sb.append(String.format(Locale.US, "%02x", b))
            return sb.toString()
        }
    }
}
