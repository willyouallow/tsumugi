package org.tsumugi.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Unified offline-first Japanese Audio & TTS engine.
 *
 * Priority order:
 *   1. Explicit recorded clip file (e.g. mined video audio `.m4a` or `.apkg` embedded audio).
 *   2. Bundled multi-voice Kokoro-82M Opus course audio (`assets/course_audio/manifest.json`).
 *   3. Imported local audio pack (`filesDir/audio_packs/<expression>_<reading>.{mp3,ogg,m4a,wav}`).
 *   4. On-device Android AOSP `TextToSpeech` (`Locale.JAPANESE`) with real `UtteranceProgressListener`.
 */
@Singleton
class TsumugiAudioEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    @Volatile
    private var pendingMediaDone: CompletableDeferred<Unit>? = null
    @Volatile
    private var pendingColdStartSpeech: Pair<String, Float>? = null

    private val _isTtsReady = MutableStateFlow(false)
    val isTtsReady: StateFlow<Boolean> = _isTtsReady.asStateFlow()

    private val _isJapaneseVoiceMissing = MutableStateFlow(false)
    val isJapaneseVoiceMissing: StateFlow<Boolean> = _isJapaneseVoiceMissing.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speechRate = MutableStateFlow(0.95f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    @Volatile
    private var commuteOwnsPlayback: Boolean = false

    /** Lazily loaded lookup tables from `assets/course_audio/manifest.json` (key -> relative asset path). */
    private val bundledManifest: Pair<Map<String, String>, Map<String, String>> by lazy {
        loadBundledAudioManifest()
    }

    val bundledCourseAudioCount: Int
        get() = bundledManifest.first.size

    val hasBundledCourseAudio: Boolean
        get() = bundledManifest.first.isNotEmpty()

    private val audioPacksDir: File
        get() = File(context.filesDir, "audio_packs").apply { mkdirs() }

    private val minedAudioDir: File
        get() = File(context.filesDir, "mined_audio").apply { mkdirs() }

    init {
        initTts()
    }

    private fun loadBundledAudioManifest(): Pair<Map<String, String>, Map<String, String>> {
        return runCatching {
            val raw = context.assets.open("course_audio/manifest.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(raw)
            val byKey = HashMap<String, String>()
            val byHash = HashMap<String, String>()
            root.optJSONObject("byKey")?.let { obj ->
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val k = iter.next()
                    val v = obj.optString(k)
                    if (v.isNotBlank()) byKey[k] = "course_audio/$v"
                }
            }
            root.optJSONObject("byHash")?.let { obj ->
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val k = iter.next()
                    val v = obj.optString(k)
                    if (v.isNotBlank()) byHash[k] = "course_audio/$v"
                }
            }
            byKey to byHash
        }.getOrDefault(emptyMap<String, String>() to emptyMap())
    }

    fun findBundledCourseAsset(audioKey: String? = null, text: String = "", reading: String = ""): String? {
        val (byKey, byHash) = bundledManifest
        if (byKey.isEmpty() && byHash.isEmpty()) return null
        if (!audioKey.isNullOrBlank()) {
            byKey[audioKey]?.let { return it }
        }
        val candidates = listOf(text, reading).map { normalizeForHash(it) }.filter { it.isNotBlank() }.distinct()
        for (c in candidates) {
            val hash = sha256Prefix12(c)
            byHash[hash]?.let { return it }
        }
        return null
    }

    private val measuredPitch by lazy {
        runCatching {
            context.assets.open("course_audio/pitch.json").bufferedReader().use { JSONObject(it.readText()) }
        }.getOrNull()
    }

    fun referencePitch(text: String, reading: String): List<Float> {
        val path = findBundledCourseAsset(text = text, reading = reading) ?: return emptyList()
        val values = measuredPitch?.optJSONArray(path.substringAfterLast('/')) ?: return emptyList()
        return List(values.length()) { values.getDouble(it).toFloat() }
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    val res = engine?.setLanguage(Locale.JAPANESE) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    val ok = res != TextToSpeech.LANG_MISSING_DATA &&
                        res != TextToSpeech.LANG_NOT_SUPPORTED
                    _isTtsReady.value = ok
                    _isJapaneseVoiceMissing.value = !ok
                    engine?.setSpeechRate(_speechRate.value)
                    engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            if (utteranceId != null) pendingUtterances.remove(utteranceId)?.complete(Unit)
                        }

                        @Deprecated("Deprecated in Android API")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            if (utteranceId != null) pendingUtterances.remove(utteranceId)?.complete(Unit)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                            if (utteranceId != null) pendingUtterances.remove(utteranceId)?.complete(Unit)
                        }
                    })
                    if (ok) {
                        pendingColdStartSpeech?.let { (txt, rate) ->
                            pendingColdStartSpeech = null
                            speakWithAospTts(txt, rate)
                        }
                    }
                } else {
                    _isTtsReady.value = false
                    _isJapaneseVoiceMissing.value = true
                }
            }
        }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = clampSpeechRate(rate)
        _speechRate.value = clamped
        tts?.setSpeechRate(clamped)
    }

    companion object {
        internal fun normalizeForHash(raw: String): String =
            raw.trim()
                .replace(Regex("[\\s　「」『』（）()・]"), "")
                .replace("?", "？")
                .replace("!", "！")

        internal fun sha256Prefix12(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(12)
            for (i in 0 until 6) {
                sb.append(String.format(Locale.US, "%02x", digest[i]))
            }
            return sb.toString()
        }

        internal fun resolveAssetAudioKey(audioKey: String?, audioFilePath: String?): String? =
            if (audioKey.isNullOrBlank() && audioFilePath?.startsWith("asset:") == true) {
                audioFilePath.removePrefix("asset:").trim().takeIf { it.isNotBlank() }
            } else {
                audioKey?.trim()?.takeIf { it.isNotBlank() }
            }

        internal fun clampSpeechRate(rate: Float): Float = rate.coerceIn(0.55f, 1.45f)
    }

    /** Returns true if a bundled studio Kokoro-82M Opus track exists for the given key/text. */
    fun hasBundledAudio(audioKey: String? = null, text: String = "", reading: String = ""): Boolean =
        findBundledCourseAsset(audioKey, text, reading) != null

    /**
     * Plays Japanese audio for a word or sentence.
     * Priority: explicit clip / asset:<key> -> bundled Kokoro-82M Opus asset -> local audio pack -> AOSP Japanese TTS.
     */
    fun speak(
        text: String,
        reading: String = "",
        audioFilePath: String? = null,
        rateOverride: Float? = null,
        audioKey: String? = null,
        pauseCommute: Boolean = true,
        preferReadingForTts: Boolean = false,
    ) {
        if (pauseCommute) CommuteAudioController.onExternalAudioStarted()
        stop()
        val effectiveRate = (rateOverride ?: _speechRate.value).coerceIn(0.55f, 1.50f)
        val resolvedAudioKey = resolveAssetAudioKey(audioKey, audioFilePath)
        if (!audioFilePath.isNullOrBlank() && !audioFilePath.startsWith("asset:")) {
            val f = File(audioFilePath)
            if (f.exists() && f.length() > 0L) {
                playAudioFile(f, effectiveRate)
                return
            }
        }

        // Priority #1 for course audio: bundled studio multi-voice Kokoro-82M Opus tracks
        val bundledAsset = findBundledCourseAsset(resolvedAudioKey, text, reading)
        if (bundledAsset != null) {
            if (playAssetAudio(bundledAsset, effectiveRate)) return
        }

        // Check local imported audio packs (e.g., Forvo / Yomitan / Anki media)
        val packMatch = findAudioPackFile(text, reading)
        if (packMatch != null) {
            playAudioFile(packMatch, effectiveRate)
            return
        }

        val speakText = text.trim().ifBlank { reading.trim() }
        val aospText = if (preferReadingForTts && reading.isNotBlank()) reading.trim() else speakText
        if (aospText.isBlank()) return

        speakWithAospTts(aospText, effectiveRate)
    }

    /** Speaks a Japanese utterance and suspends cleanly until real audio/TTS completion (used by sequential dialogues & Podcast). */
    suspend fun speakAndAwait(
        text: String,
        reading: String = "",
        rateOverride: Float? = null,
        audioKey: String? = null,
        pauseCommute: Boolean = true,
        preferReadingForTts: Boolean = false,
    ) {
        if (pauseCommute) {
            commuteOwnsPlayback = false
            CommuteAudioController.onExternalAudioStarted()
        } else {
            commuteOwnsPlayback = true
        }
        val speakText = text.trim().ifBlank { reading.trim() }
        val aospText = if (preferReadingForTts && reading.isNotBlank()) reading.trim() else speakText
        val effectiveRate = (rateOverride ?: _speechRate.value).coerceIn(0.55f, 1.50f)

        try {
            val bundledAsset = findBundledCourseAsset(audioKey, text, reading)
            if (bundledAsset != null) {
                if (playAssetAudioAndAwait(bundledAsset, effectiveRate)) return
            }

            if (aospText.isBlank()) return
            val fallbackMs = ((1500L + aospText.length * 180L) / effectiveRate.coerceAtLeast(0.6f)).toLong().coerceIn(2200L, 9000L)

            val engine = tts
            if (engine == null || !_isTtsReady.value) {
                speak(
                    text = speakText,
                    reading = reading,
                    rateOverride = effectiveRate,
                    audioKey = audioKey,
                    pauseCommute = pauseCommute,
                    preferReadingForTts = preferReadingForTts,
                )
                kotlinx.coroutines.delay(fallbackMs)
                return
            }
            stopInternal()
            val id = "tsumugi_await_${System.nanoTime()}"
            val done = CompletableDeferred<Unit>()
            pendingUtterances[id] = done
            engine.setSpeechRate(effectiveRate)
            _isSpeaking.value = true
            val status = engine.speak(aospText, TextToSpeech.QUEUE_FLUSH, null, id)
            if (status != TextToSpeech.SUCCESS) {
                pendingUtterances.remove(id)
                _isSpeaking.value = false
                return
            }
            try {
                withTimeoutOrNull(fallbackMs + 3500L) {
                    done.await()
                }
            } finally {
                pendingUtterances.remove(id)
                if (!done.isCompleted) {
                    pendingColdStartSpeech = null
                    runCatching { engine.stop() }
                    _isSpeaking.value = false
                }
            }
        } finally {
            if (!pauseCommute) {
                commuteOwnsPlayback = false
            }
        }
    }

    private fun playAssetAudio(assetPath: String, rate: Float = 1.0f): Boolean {
        stop()
        var created: MediaPlayer? = null
        return runCatching {
            val mp = MediaPlayer().also { created = it }
            context.assets.openFd(assetPath).use { afd ->
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.setOnCompletionListener {
                _isSpeaking.value = false
                runCatching { it.release() }
                if (mediaPlayer === it) mediaPlayer = null
            }
            mp.setOnErrorListener { player, _, _ ->
                _isSpeaking.value = false
                runCatching { player.release() }
                if (mediaPlayer === player) mediaPlayer = null
                true
            }
            mp.prepare()
            if (kotlin.math.abs(rate - 1.0f) > 0.03f) {
                runCatching { mp.playbackParams = PlaybackParams().setSpeed(rate) }
            }
            mediaPlayer = mp
            _isSpeaking.value = true
            mp.start()
            true
        }.getOrElse {
            runCatching { created?.release() }
            if (mediaPlayer === created) mediaPlayer = null
            _isSpeaking.value = false
            false
        }
    }

    private suspend fun playAssetAudioAndAwait(assetPath: String, rate: Float = 1.0f): Boolean {
        stop()
        val done = CompletableDeferred<Unit>()
        pendingMediaDone = done
        var created: MediaPlayer? = null
        val started = runCatching {
            val mp = MediaPlayer().also { created = it }
            context.assets.openFd(assetPath).use { afd ->
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.setOnCompletionListener {
                _isSpeaking.value = false
                runCatching { it.release() }
                if (mediaPlayer === it) mediaPlayer = null
                done.complete(Unit)
            }
            mp.setOnErrorListener { player, _, _ ->
                _isSpeaking.value = false
                runCatching { player.release() }
                if (mediaPlayer === player) mediaPlayer = null
                done.complete(Unit)
                true
            }
            mp.prepare()
            if (kotlin.math.abs(rate - 1.0f) > 0.03f) {
                runCatching { mp.playbackParams = PlaybackParams().setSpeed(rate) }
            }
            mediaPlayer = mp
            _isSpeaking.value = true
            mp.start()
            true
        }.getOrElse {
            runCatching { created?.release() }
            if (mediaPlayer === created) mediaPlayer = null
            pendingMediaDone = null
            _isSpeaking.value = false
            false
        }
        if (!started) return false
        try {
            withTimeoutOrNull(35_000L) { done.await() }
        } finally {
            if (pendingMediaDone === done) pendingMediaDone = null
            if (!done.isCompleted) {
                runCatching {
                    created?.stop()
                    created?.release()
                }
                if (mediaPlayer === created) mediaPlayer = null
                _isSpeaking.value = false
            }
        }
        return true
    }

    private fun speakWithAospTts(speakText: String, rate: Float) {
        val engine = tts
        if (engine == null) {
            pendingColdStartSpeech = speakText to rate
            initTts()
            return
        }
        if (!_isTtsReady.value) {
            pendingColdStartSpeech = speakText to rate
            return
        }
        engine.setSpeechRate(rate)
        _isSpeaking.value = true
        val id = "tsumugi_${System.nanoTime()}"
        val status = engine.speak(speakText, TextToSpeech.QUEUE_FLUSH, null, id)
        if (status != TextToSpeech.SUCCESS) {
            _isSpeaking.value = false
        }
    }

    fun playAudioFile(file: File, rate: Float = 1.0f) {
        stop()
        var created: MediaPlayer? = null
        runCatching {
            val mp = MediaPlayer().also { created = it }.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    _isSpeaking.value = false
                    runCatching { release() }
                    if (mediaPlayer === it) mediaPlayer = null
                }
                setOnErrorListener { player, _, _ ->
                    _isSpeaking.value = false
                    runCatching { player.release() }
                    if (mediaPlayer === player) mediaPlayer = null
                    true
                }
                prepare()
                if (kotlin.math.abs(rate - 1.0f) > 0.03f) {
                    runCatching { playbackParams = PlaybackParams().setSpeed(rate) }
                }
            }
            mediaPlayer = mp
            _isSpeaking.value = true
            mp.start()
        }.onFailure {
            runCatching { created?.release() }
            if (mediaPlayer === created) mediaPlayer = null
            _isSpeaking.value = false
        }
    }

    fun stop(forceStopCommuteFallback: Boolean = false) {
        if (commuteOwnsPlayback && !forceStopCommuteFallback) return
        stopInternal()
    }

    private fun stopInternal() {
        pendingColdStartSpeech = null
        pendingMediaDone?.complete(Unit)
        pendingMediaDone = null
        pendingUtterances.values.forEach { it.complete(Unit) }
        pendingUtterances.clear()
        runCatching { tts?.stop() }
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _isSpeaking.value = false
    }

    fun getAudioPackCount(): Int =
        audioPacksDir.listFiles()?.count { it.isFile && it.length() > 0L } ?: 0

    /** Imports a ZIP archive of native Japanese `.mp3`/`.ogg`/`.m4a`/`.opus` word audio clips with zip-bomb caps. */
    suspend fun importAudioPackZip(uri: Uri): Int = withContext(Dispatchers.IO) {
        var count = 0
        var totalBytes = 0L
        val maxTotalBytes = 256L * 1024L * 1024L
        val maxClipBytes = 8L * 1024L * 1024L
        val maxClips = 20_000
        val allowed = setOf("mp3", "ogg", "m4a", "opus", "wav")
        val buf = ByteArray(16 * 1024)
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null && count < maxClips && totalBytes < maxTotalBytes) {
                    if (!entry.isDirectory) {
                        val baseName = File(entry.name).name
                        val ext = baseName.substringAfterLast('.', "").lowercase()
                        if (ext in allowed && baseName.isNotBlank()) {
                            val outFile = File(audioPacksDir, baseName)
                            var clipBytes = 0L
                            var exceeded = false
                            outFile.outputStream().use { out ->
                                while (true) {
                                    val read = zis.read(buf)
                                    if (read <= 0) break
                                    clipBytes += read
                                    totalBytes += read
                                    if (clipBytes > maxClipBytes || totalBytes > maxTotalBytes) {
                                        exceeded = true
                                        break
                                    }
                                    out.write(buf, 0, read)
                                }
                            }
                            if (exceeded) {
                                outFile.delete()
                            } else if (clipBytes > 0L) {
                                count += 1
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        count
    }

    fun getMinedAudioTargetFile(prefix: String, ext: String = "m4a"): File =
        File(minedAudioDir, "${prefix}_${System.currentTimeMillis()}.${ext.trimStart('.')}")

    private fun findAudioPackFile(expression: String, reading: String): File? {
        val exts = listOf("mp3", "ogg", "opus", "m4a", "wav")
        val candidates = buildList {
            if (expression.isNotBlank() && reading.isNotBlank()) {
                add("${expression}_$reading")
                add("${reading}_$expression")
            }
            if (expression.isNotBlank()) add(expression)
            if (reading.isNotBlank()) add(reading)
        }
        for (stem in candidates) {
            for (ext in exts) {
                val f = File(audioPacksDir, "$stem.$ext")
                if (f.exists() && f.length() > 0L) return f
            }
        }
        return null
    }
}
