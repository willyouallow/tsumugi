package org.tsumugi.feature.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.DictionaryHit
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.GrammarMatch
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.SubtitleCue
import org.tsumugi.core.model.TextToken
import org.tsumugi.core.nlp.GrammarDetector
import org.tsumugi.core.nlp.KuromojiMorphologicalEngine
import org.tsumugi.core.nlp.SubtitleParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject

@Stable
data class VideoPopupState(
    val surface: String,
    val sentence: String,
    val cueStartMs: Long,
    val cueEndMs: Long,
    val hits: List<DictionaryHit>,
    val grammarMatches: List<GrammarMatch>,
    val isMiningMedia: Boolean = false,
    val minedKeys: Set<String> = emptySet(),
)

@Stable
data class VideoPlayerUiState(
    val title: String = "",
    val videoUri: String? = null,
    val cues: List<SubtitleCue> = emptyList(),
    val activeCue: SubtitleCue? = null,
    val activeTokens: List<TextToken> = emptyList(),
    val statusMap: Map<String, KnowledgeStatus> = emptyMap(),
    val playbackSpeed: Float = 1.0f,
    val isLoopingCue: Boolean = false,
    val hideSubtitlesUntilTap: Boolean = false,
    val revealedSpoiler: Boolean = false,
    val popup: VideoPopupState? = null,
    val snackbar: String? = null,
)

@HiltViewModel
class VideoPlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val dictionaryRepository: CoreDictionaryRepository,
    private val prefsRepository: UserPreferencesRepository,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val mediaId: String = checkNotNull(savedStateHandle["mediaId"])
    private val tokenizer = KuromojiMorphologicalEngine.shared
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var cueTokenizeJob: Job? = null
    private val seenCueIndices = HashSet<Int>()
    private var seenCueChars = 0
    private var activeWatchMs = 0L
    private var lastPollEpochMs = 0L

    private val _uiState = MutableStateFlow(VideoPlayerUiState())
    val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val item = knowledgeRepository.getMediaItem(mediaId) ?: return@launch
            prefsRepository.setLastOpenedMediaId(item.id)
            val cues = if (item.content.isNotBlank()) {
                SubtitleParser.parse(item.content, item.subtitleUri.orEmpty())
            } else {
                emptyList()
            }
            _uiState.update {
                it.copy(
                    title = item.titleJp,
                    videoUri = item.fileUri,
                    cues = cues,
                )
            }
        }
        viewModelScope.launch {
            knowledgeRepository.lexemeStatusMap.collect { statusMap ->
                _uiState.update { cur ->
                    val refreshedTokens = cur.activeTokens.map { tok ->
                        if (tok.isContentWord) {
                            tok.copy(status = statusMap[tok.resolvedKnowledgeKey] ?: KnowledgeStatus.NEW)
                        } else {
                            tok
                        }
                    }
                    cur.copy(
                        statusMap = statusMap,
                        activeTokens = refreshedTokens,
                    )
                }
            }
        }
    }

    fun attachSubtitleUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        require(total <= MAX_SUBTITLE_BYTES) {
                            "Файл субтитров превышает лимит 1.5 МБ"
                        }
                        out.write(buf, 0, n)
                    }
                    out.toString(Charsets.UTF_8.name())
                } ?: error("Не удалось открыть файл субтитров")
                val cues = SubtitleParser.parse(raw, uri.lastPathSegment.orEmpty())
                val item = knowledgeRepository.getMediaItem(mediaId)
                if (item != null) {
                    knowledgeRepository.upsertMediaItem(item.copy(content = raw, subtitleUri = uri.toString()))
                }
                _uiState.update {
                    it.copy(
                        cues = cues,
                        snackbar = "Загружено ${cues.size} строк субтитров",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(snackbar = err.message ?: "Ошибка загрузки субтитров")
                }
            }
        }
    }

    fun onPlaybackPosition(positionMs: Long, isPlaying: Boolean = true) {
        val now = System.currentTimeMillis()
        if (isPlaying && lastPollEpochMs > 0L) {
            val delta = (now - lastPollEpochMs).coerceIn(0L, 1_000L)
            activeWatchMs += delta
        }
        lastPollEpochMs = if (isPlaying) now else 0L

        val cur = _uiState.value
        val active = SubtitleParser.activeCueAt(cur.cues, positionMs)
        if (active?.index == cur.activeCue?.index) return
        if (active != null && seenCueIndices.add(active.index)) {
            seenCueChars += active.text.length
        }

        cueTokenizeJob?.cancel()
        cueTokenizeJob = viewModelScope.launch(Dispatchers.Default) {
            val statusSnapshot = _uiState.value.statusMap
            val tokens = if (active != null) {
                tokenizer.tokenize(
                    text = active.text,
                    lookupExact = { dictionaryRepository.lookupExactSync(it) },
                    knowledgeLookup = { statusSnapshot[it] ?: KnowledgeStatus.NEW },
                    lookupWithReading = { expr, reading -> dictionaryRepository.lookupExactWithReadingSync(expr, reading) },
                )
            } else {
                emptyList()
            }
            _uiState.update {
                val latestStatus = it.statusMap
                it.copy(
                    activeCue = active,
                    activeTokens = tokens.map { tok ->
                        if (tok.isContentWord) {
                            tok.copy(status = latestStatus[tok.resolvedKnowledgeKey] ?: KnowledgeStatus.NEW)
                        } else {
                            tok
                        }
                    },
                    revealedSpoiler = false,
                )
            }
        }
    }

    fun onSubtitleTokenTapped(token: TextToken, sentence: String) {
        val cue = _uiState.value.activeCue
        viewModelScope.launch(Dispatchers.IO) {
            val lookupQuery = token.baseForm.ifBlank { token.surface }
            val merged = LinkedHashMap<String, DictionaryHit>()
            if (!token.reading.isNullOrBlank()) {
                dictionaryRepository.lookupExactWithReadingSync(lookupQuery, token.reading.orEmpty())?.let { lex ->
                    merged.putIfAbsent("${lex.knowledgeKey}::${lex.sourceDict}", DictionaryHit(lex))
                }
            }
            dictionaryRepository.search(lookupQuery, limit = 8).forEach { hit ->
                merged.putIfAbsent("${hit.lexeme.knowledgeKey}::${hit.lexeme.sourceDict}", hit)
            }
            if (merged.isEmpty() && lookupQuery != token.surface) {
                dictionaryRepository.search(token.surface, limit = 8).forEach { hit ->
                    merged.putIfAbsent("${hit.lexeme.knowledgeKey}::${hit.lexeme.sourceDict}", hit)
                }
            }
            val hits = merged.values.take(8)
            val grammarCatalog = dictionaryRepository.loadAllGrammarPoints()
            val grammarHits = GrammarDetector.detect(sentence, grammarCatalog)
            _uiState.update {
                it.copy(
                    popup = VideoPopupState(
                        surface = token.surface,
                        sentence = sentence,
                        cueStartMs = cue?.startMs ?: 0L,
                        cueEndMs = cue?.endMs ?: 0L,
                        hits = hits,
                        grammarMatches = grammarHits,
                    ),
                )
            }
        }
    }

    fun markStatus(lexeme: Lexeme, status: KnowledgeStatus) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.markLexemeStatus(lexeme, status)
        }
    }

    fun cyclePlaybackSpeed() {
        _uiState.update { cur ->
            val next = when (cur.playbackSpeed) {
                1.0f -> 0.75f
                0.75f -> 0.5f
                0.5f -> 1.25f
                else -> 1.0f
            }
            cur.copy(playbackSpeed = next)
        }
    }

    fun dismissPopup() {
        _uiState.update { it.copy(popup = null) }
    }

    fun toggleLoop() {
        _uiState.update { it.copy(isLoopingCue = !it.isLoopingCue) }
    }

    fun toggleSpoilerMode() {
        _uiState.update {
            it.copy(
                hideSubtitlesUntilTap = !it.hideSubtitlesUntilTap,
                revealedSpoiler = false,
            )
        }
    }

    fun revealSpoiler() {
        _uiState.update { it.copy(revealedSpoiler = true) }
    }

    /**
     * Mines a word from video into FSRS-5 WITH automatic video frame snapshot (.jpg)
     * and exact subtitle audio clip (.m4a) extracted via AOSP MediaMetadataRetriever + MediaExtractor/MediaMuxer!
     */
    fun mineWordWithMedia(lexeme: Lexeme, sentence: String, cueStartMs: Long, cueEndMs: Long) {
        val uriStr = _uiState.value.videoUri
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(popup = it.popup?.copy(isMiningMedia = true)) }
            var framePath: String? = null
            var audioPath: String? = null

            if (!uriStr.isNullOrBlank() && cueEndMs > cueStartMs) {
                val uri = Uri.parse(uriStr)
                val midMs = (cueStartMs + cueEndMs) / 2L
                framePath = captureVideoFrame(uri, midMs)
                audioPath = extractAudioClip(uri, (cueStartMs - 150L).coerceAtLeast(0L), cueEndMs + 250L)
            }

            val bottomUpKanji = prefsRepository.preferences.first().jpdbBottomUpKanji
            knowledgeRepository.mineCardToFsrs(
                lexeme = lexeme,
                sentenceJp = sentence,
                mediaId = mediaId,
                imagePath = framePath,
                audioPath = audioPath,
                bottomUpKanji = bottomUpKanji,
            )

            val extras = buildList {
                if (framePath != null) add("кадр")
                if (audioPath != null) add("аудио")
            }.joinToString(" + ")
            val suffix = if (extras.isNotEmpty()) " ($extras)" else ""

            _uiState.update { cur ->
                cur.copy(
                    popup = cur.popup?.copy(
                        isMiningMedia = false,
                        minedKeys = cur.popup.minedKeys + lexeme.knowledgeKey,
                    ),
                    snackbar = "${lexeme.expression} → FSRS$suffix",
                )
            }
        }
    }

    private fun captureVideoFrame(uri: Uri, timeMs: Long): String? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@runCatching null
            var scaled: Bitmap? = null
            try {
                val targetW = frame.width.coerceAtMost(720)
                val targetH = ((frame.height.toFloat() / frame.width.coerceAtLeast(1)) * targetW).toInt().coerceAtLeast(1)
                scaled = if (frame.width > 720) Bitmap.createScaledBitmap(frame, targetW, targetH, true) else frame
                val dir = File(context.filesDir, "mined_frames").apply { mkdirs() }
                val outFile = File(dir, "frame_${System.currentTimeMillis()}.jpg")
                outFile.outputStream().use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                outFile.absolutePath
            } finally {
                if (scaled != null && scaled !== frame) scaled.recycle()
                frame.recycle()
            }
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    private fun extractAudioClip(uri: Uri, startMs: Long, endMs: Long): String? = runCatching {
        val maxSpanMs = (endMs - startMs).coerceIn(400L, 12_000L)
        val endUs = (startMs + maxSpanMs) * 1000L
        val startUs = startMs * 1000L

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || audioFormat == null) return@runCatching null

            val mime = audioFormat.getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
            val (muxFormat, supported) = when {
                mime == "audio/mp4a-latm" || mime == "audio/3gpp" || mime == "audio/amr-wb" ->
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 to true
                mime == "audio/opus" || mime == "audio/vorbis" ->
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM to true
                else -> MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 to false
            }
            if (!supported) return@runCatching null

            val ext = if (muxFormat == MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM) "webm" else "m4a"
            val outFile = audioEngine.getMinedAudioTargetFile("clip", ext)
            var succeeded = false
            try {
                extractor.selectTrack(audioTrackIdx)
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                muxer = MediaMuxer(outFile.absolutePath, muxFormat)
                val dstTrack = muxer.addTrack(audioFormat)
                muxer.start()

                val buffer = ByteBuffer.allocate(256 * 1024)
                val info = MediaCodec.BufferInfo()
                var firstPts = -1L
                var writtenSamples = 0

                while (true) {
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    val pts = extractor.sampleTime
                    if (pts > endUs) break
                    if (pts >= startUs - 500_000L) {
                        if (firstPts < 0L) firstPts = pts
                        info.offset = 0
                        info.size = sampleSize
                        info.presentationTimeUs = (pts - firstPts).coerceAtLeast(0L)
                        info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        muxer.writeSampleData(dstTrack, buffer, info)
                        writtenSamples += 1
                    }
                    extractor.advance()
                }

                muxer.stop()
                muxer.release()
                muxer = null

                if (writtenSamples > 0 && outFile.exists() && outFile.length() > 512L) {
                    succeeded = true
                    outFile.absolutePath
                } else {
                    null
                }
            } finally {
                if (!succeeded && outFile.exists()) {
                    runCatching { outFile.delete() }
                }
            }
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }.getOrNull()

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbar = null) }
    }

    override fun onCleared() {
        audioEngine.stop()
        cueTokenizeJob?.cancel()
        val elapsedMs = activeWatchMs
        if (elapsedMs >= 10_000L) {
            val chars = seenCueChars.coerceAtLeast(0)
            sessionScope.launch {
                try {
                    knowledgeRepository.recordReadingSession(mediaId, chars, elapsedMs)
                } finally {
                    sessionScope.cancel()
                }
            }
        } else {
            sessionScope.cancel()
        }
        super.onCleared()
    }

    companion object {
        private const val MAX_SUBTITLE_BYTES = 1_500_000
    }
}
