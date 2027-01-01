package org.tsumugi.feature.reader

import androidx.compose.runtime.Immutable

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.tsumugi.core.ai.AiEndpointConfig
import org.tsumugi.core.ai.AiSenseiClient
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.DictionaryHit
import org.tsumugi.core.dictionary.MediaComprehensionBundle
import org.tsumugi.core.dictionary.N5CourseRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferences
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.BookBookmark
import org.tsumugi.core.model.BookChapter
import org.tsumugi.core.model.ExampleSentence
import org.tsumugi.core.model.FuriganaMode
import org.tsumugi.core.model.GrammarMatch
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KanjiEntry
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.ReaderOrientation
import org.tsumugi.core.model.TextToken
import org.tsumugi.core.nlp.GrammarDetector
import org.tsumugi.core.nlp.KanaUtils
import org.tsumugi.core.nlp.KuromojiMorphologicalEngine
import org.tsumugi.core.sync.NhkEasyNewsClient
import javax.inject.Inject

data class DomStatusPatch(
    val seq: Long,
    val knowledgeKey: String,
    val status: KnowledgeStatus,
)

@androidx.compose.runtime.Stable
data class LookupPopupState(
    val tappedSurface: String,
    val sentenceContext: String,
    val hits: List<DictionaryHit>,
    val examples: List<org.tsumugi.core.nlp.RankedExampleSentence> = emptyList(),
    val kanjiBreakdown: List<KanjiEntry>,
    val grammarMatches: List<GrammarMatch>,
    val expandedGrammar: GrammarPoint? = null,
    val sentenceXRay: org.tsumugi.core.nlp.SentenceXRayResult? = null,
    val aiExplanation: String? = null,
    val isLoadingAi: Boolean = false,
    val minedKeys: Set<String> = emptySet(),
)

data class FluencySessionSummary(
    val durationSec: Int,
    val estimatedChars: Int,
    val charsPerMin: Int,
)

@androidx.compose.runtime.Stable
data class ReaderComprehensionState(
    val bundle: MediaComprehensionBundle? = null,
    val answers: Map<String, Int> = emptyMap(),
    val rewardClaimed: Boolean = false,
)

private data class RenderSnapshot(
    val media: MediaItem?,
    val chapters: List<BookChapter>,
    val chapterIndex: Int,
    val html: String,
    val prefs: UserPreferences,
    val coveragePercent: Float,
    val fluencyMode: Boolean,
    val hasStudioNarration: Boolean,
)

@Immutable
data class ReaderUiState(
    val media: MediaItem? = null,
    val isLoading: Boolean = true,
    val chapters: List<BookChapter> = emptyList(),
    val currentChapterIndex: Int = 0,
    val scrollPercent: Float = 0f,
    val bookmarks: List<BookBookmark> = emptyList(),
    val htmlDocument: String = "",
    val domStatusPatch: DomStatusPatch? = null,
    val prefs: UserPreferences = UserPreferences(),
    val statusMap: Map<String, KnowledgeStatus> = emptyMap(),
    val coveragePercent: Float = 0f,
    val fluencyMode: Boolean = false,
    val hasStudioNarration: Boolean = false,
    val fluencySummary: FluencySessionSummary? = null,
    val comprehension: ReaderComprehensionState = ReaderComprehensionState(),
    val popup: LookupPopupState? = null,
    val snackbarEvent: String? = null,
)

@HiltViewModel
class ReaderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val dictionaryRepository: CoreDictionaryRepository,
    private val n5CourseRepository: N5CourseRepository,
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val aiClient: AiSenseiClient,
    private val nhkNewsClient: NhkEasyNewsClient,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val mediaId: String = checkNotNull(savedStateHandle["mediaId"])
    private val tokenizer = KuromojiMorphologicalEngine.shared
    private val sessionStartedAtMs = System.currentTimeMillis()
    private var maxScrollSeen = 0f
    private var recordedSessionMs = 0L
    private var fluencyStartMs = 0L
    private var fluencyStartScroll = 0f
    private var fluencyMaxScroll = 0f
    private var readAloudJob: kotlinx.coroutines.Job? = null
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastTokens: List<TextToken> = emptyList()

    private val loadedMedia = MutableStateFlow<MediaItem?>(null)
    private val isLoadingMedia = MutableStateFlow(true)
    private val chaptersFlow = MutableStateFlow<List<BookChapter>>(emptyList())
    private val chapterIndexFlow = MutableStateFlow(0)
    private val scrollPercentFlow = MutableStateFlow(0f)
    private val fluencyModeFlow = MutableStateFlow(false)
    private val fluencySummaryFlow = MutableStateFlow<FluencySessionSummary?>(null)
    private val comprehensionFlow = MutableStateFlow(ReaderComprehensionState())
    private val popupState = MutableStateFlow<LookupPopupState?>(null)
    private val snackbarEvent = MutableStateFlow<String?>(null)
    private val domPatchFlow = MutableStateFlow<DomStatusPatch?>(null)
    private var patchSeq = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) {
            var media = knowledgeRepository.getMediaItem(mediaId)
            if (media == null || media.isStarter) {
                // Deep-link from a Lesson (including Lesson 20 offline news) before Library tab was visited.
                dictionaryRepository.ensureInitialized()
                val starters = dictionaryRepository.loadStarterTexts() + nhkNewsClient.builtInOfflineNews()
                for (starter in starters.filter { it.id == mediaId }) {
                    knowledgeRepository.refreshStarter(starter)
                }
                media = knowledgeRepository.getMediaItem(mediaId)
            }
            loadedMedia.value = media
            if (media != null) {
                prefsRepository.setLastOpenedMediaId(media.id)
                val savedChapters = knowledgeRepository.getBookChapters(media.id)
                val resolvedChapters = if (savedChapters.isNotEmpty() && !media.isStarter) {
                    savedChapters
                } else {
                    autoPartitionChapters(media)
                }
                chaptersFlow.value = resolvedChapters
                chapterIndexFlow.value = media.currentChapterIndex.coerceIn(0, (resolvedChapters.size - 1).coerceAtLeast(0))
                scrollPercentFlow.value = media.scrollPercent.coerceIn(0f, 1f)
            }
            val compBundle = n5CourseRepository.getComprehensionForMedia(mediaId)
            if (compBundle != null) {
                comprehensionFlow.value = ReaderComprehensionState(
                    bundle = compBundle.copy(questions = compBundle.questions.map { it.shuffledForAttempt() }),
                )
            }
            isLoadingMedia.value = false
        }
    }

    private fun autoPartitionChapters(media: MediaItem): List<BookChapter> {
        val text = media.content
        if (text.length <= 4200) {
            return listOf(BookChapter(media.id, 0, media.titleJp, text, text.length))
        }
        val paras = text.split("\n\n").filter { it.isNotBlank() }
        val chapters = mutableListOf<BookChapter>()
        val buf = StringBuilder()
        var idx = 0
        for (p in paras) {
            if (buf.length + p.length > 3600 && buf.isNotEmpty()) {
                val body = buf.toString().trim()
                chapters.add(BookChapter(media.id, idx, "Часть ${idx + 1}", body, body.length))
                idx += 1
                buf.clear()
            }
            if (buf.isNotEmpty()) buf.append("\n\n")
            buf.append(p)
        }
        if (buf.isNotEmpty()) {
            val body = buf.toString().trim()
            chapters.add(BookChapter(media.id, idx, "Часть ${idx + 1}", body, body.length))
        }
        return chapters
    }

    private val knownKanjiFlow = knowledgeRepository.kanjiWriteStatusMap
    private val renderPrefsFlow = combine(prefsRepository.preferences, fluencyModeFlow) { prefs, fluency ->
        prefs to fluency
    }

    // Rebuild full HTML only when chapter, reading preferences, fluency mode, or mastered kanji change — NOT on every word tap/status change,
    // which is applied in-place via window.__tsumugiPatchStatus() without blinking or losing WebView scroll!
    private val contentRenderFlow = combine(
        loadedMedia,
        chaptersFlow,
        chapterIndexFlow,
        knownKanjiFlow,
        renderPrefsFlow,
    ) { media, chapters, chIdx, kanjiMap, (prefs, fluency) ->
        val chapter = chapters.getOrNull(chIdx)
        val activeText = chapter?.content ?: media?.content.orEmpty()
        val activeTitle = if (chapters.size > 1 && chapter != null) {
            "${media?.titleJp.orEmpty()} — ${chapter.title}"
        } else {
            media?.titleJp.orEmpty()
        }
        val knownKanji = kanjiMap.filterValues { it == KnowledgeStatus.KNOWN }.keys
        val statusSnapshot = knowledgeRepository.lexemeStatusMap.first()
        var coveragePct = 0f
        val html = if (media != null && activeText.isNotEmpty()) {
            val tokens = tokenizer.tokenize(
                text = activeText,
                lookupExact = { dictionaryRepository.lookupExactSync(it) },
                knowledgeLookup = { statusSnapshot[it] ?: KnowledgeStatus.NEW },
                lookupWithReading = { expr, reading -> dictionaryRepository.lookupExactWithReadingSync(expr, reading) },
            )
            lastTokens = tokens
            val contentTokens = tokens.filter { it.isContentWord }
            if (contentTokens.isNotEmpty()) {
                val knownCount = contentTokens.count { it.status == KnowledgeStatus.KNOWN || it.status == KnowledgeStatus.IGNORED }
                coveragePct = (knownCount * 100f) / contentTokens.size
            }
            ReaderHtmlBuilder.buildHtml(
                titleJp = activeTitle,
                rawText = activeText,
                tokens = tokens,
                orientation = prefs.readerOrientation,
                furiganaMode = prefs.furiganaMode,
                themeMode = prefs.themeMode,
                fontSizeSp = prefs.readerFontSizeSp,
                highlightIPlusOne = prefs.highlightIPlusOne,
                initialScrollPercent = scrollPercentFlow.value,
                knownKanji = knownKanji,
                fluencyMode = fluency,
            )
        } else {
            lastTokens = emptyList()
            ""
        }
        val firstPara = splitReadAloudParagraphs(activeText).firstOrNull().orEmpty()
        val hasStudioAudio = media != null && firstPara.isNotBlank() && (
            audioEngine.hasBundledAudio(audioKey = "read_${media.id}_0", text = firstPara) ||
                audioEngine.hasBundledAudio(text = firstPara)
            )
        RenderSnapshot(
            media = media,
            chapters = chapters,
            chapterIndex = chIdx,
            html = html,
            prefs = prefs,
            coveragePercent = coveragePct,
            fluencyMode = fluency,
            hasStudioNarration = hasStudioAudio,
        )
    }.flowOn(Dispatchers.Default)

    private val metaUiFlow = combine(
        knowledgeRepository.lexemeStatusMap,
        scrollPercentFlow,
        isLoadingMedia,
        domPatchFlow,
        fluencySummaryFlow,
    ) { statusMap, scrollPct, loading, domPatch, summary ->
        Pair(Pair(statusMap, summary), Triple(scrollPct, loading, domPatch))
    }

    private val overlayFlow = combine(popupState, snackbarEvent, comprehensionFlow) { popup, snack, comp ->
        Triple(popup, snack, comp)
    }

    val uiState: StateFlow<ReaderUiState> = combine(
        contentRenderFlow,
        knowledgeRepository.observeBookmarks(mediaId),
        metaUiFlow,
        overlayFlow,
    ) { render, bookmarks, (statusAndSummary, scrollMeta), (popup, snack, comp) ->
        val (statusMap, summary) = statusAndSummary
        val (scrollPct, loading, domPatch) = scrollMeta
        ReaderUiState(
            media = render.media,
            isLoading = loading,
            chapters = render.chapters,
            currentChapterIndex = render.chapterIndex,
            scrollPercent = scrollPct,
            bookmarks = bookmarks,
            htmlDocument = render.html,
            domStatusPatch = domPatch,
            prefs = render.prefs,
            statusMap = statusMap,
            coveragePercent = render.coveragePercent,
            fluencyMode = render.fluencyMode,
            hasStudioNarration = render.hasStudioNarration,
            fluencySummary = summary,
            comprehension = comp,
            popup = popup,
            snackbarEvent = snack,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReaderUiState())

    private fun activeChapterText(): String {
        val chs = chaptersFlow.value
        val idx = chapterIndexFlow.value
        return chs.getOrNull(idx)?.content ?: loadedMedia.value?.content.orEmpty()
    }

    private var lookupJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var lookupGeneration: Long = 0L

    fun onWordTapped(offset: Int, sentence: String) {
        val text = activeChapterText()
        if (text.isEmpty()) return
        val tappedToken = lastTokens.firstOrNull { offset in it.startIndex until it.endIndex }
        lookupJob?.cancel()
        val myGen = ++lookupGeneration
        lookupJob = viewModelScope.launch(Dispatchers.IO) {
            val (surface, hits) = dictionaryRepository.lookupFromReaderOffset(
                text = text,
                startOffset = offset,
                preferredBase = tappedToken?.baseForm.orEmpty(),
                preferredSurface = tappedToken?.surface.orEmpty(),
                preferredReading = tappedToken?.reading.orEmpty(),
            )
            val primaryExpr = hits.firstOrNull()?.lexeme?.expression ?: surface
            val primaryReading = hits.firstOrNull()?.lexeme?.reading.orEmpty()
            val statusSnapshot = knowledgeRepository.lexemeStatusMap.first()
            val knownKeys = statusSnapshot
                .filterValues { it == KnowledgeStatus.KNOWN || it == KnowledgeStatus.IGNORED }
                .keys
            val examples = dictionaryRepository.getRankedExamplesForWord(
                expression = primaryExpr,
                reading = primaryReading,
                knownKeys = knownKeys,
                limit = 3,
            )
            val kanjiChars = KanaUtils.extractUniqueKanji(primaryExpr).ifEmpty { KanaUtils.extractUniqueKanji(surface) }
            val kanjiEntries = dictionaryRepository.lookupKanji(kanjiChars)
            val grammarCatalog = dictionaryRepository.loadAllGrammarPoints()
            val grammarHits = GrammarDetector.detect(sentence, grammarCatalog)
            if (lookupGeneration != myGen) return@launch
            popupState.value = LookupPopupState(
                tappedSurface = surface,
                sentenceContext = sentence,
                hits = hits,
                examples = examples,
                kanjiBreakdown = kanjiEntries,
                grammarMatches = grammarHits,
            )
        }
    }

    fun toggleSentenceXRay() {
        val cur = popupState.value ?: return
        if (cur.sentenceXRay != null) {
            popupState.value = cur.copy(sentenceXRay = null)
            return
        }
        val sentence = cur.sentenceContext.ifBlank { return }
        viewModelScope.launch(Dispatchers.IO) {
            val grammarCatalog = dictionaryRepository.loadAllGrammarPoints()
            val statusSnapshot = knowledgeRepository.lexemeStatusMap.first()
            val result = org.tsumugi.core.nlp.OfflineSentenceXRay.analyze(
                sentenceJp = sentence,
                grammarCatalog = grammarCatalog,
                lookupLexeme = { surf, base, reading ->
                    dictionaryRepository.lookupExactWithReadingSync(base, reading)
                        ?: dictionaryRepository.lookupExactSync(base)
                        ?: dictionaryRepository.lookupExactSync(surf)
                },
                statusLookup = { key -> statusSnapshot[key] ?: KnowledgeStatus.NEW },
            )
            popupState.value = popupState.value?.let { latest ->
                if (latest.sentenceContext == sentence) latest.copy(sentenceXRay = result) else latest
            }
        }
    }

    fun onScrollProgress(percent: Float) {
        val clamped = percent.coerceIn(0f, 1f)
        if (clamped > maxScrollSeen) maxScrollSeen = clamped
        if (fluencyModeFlow.value && clamped > fluencyMaxScroll) fluencyMaxScroll = clamped
        scrollPercentFlow.value = clamped
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.updateBookPosition(mediaId, chapterIndexFlow.value, clamped)
        }
    }

    fun toggleFluencyMode() {
        if (!fluencyModeFlow.value) {
            fluencyStartMs = System.currentTimeMillis()
            fluencyStartScroll = scrollPercentFlow.value
            fluencyMaxScroll = scrollPercentFlow.value
            fluencySummaryFlow.value = null
            fluencyModeFlow.value = true
            snackbarEvent.value = "Беглое чтение: без фуриганы · долгое нажатие — словарь"
        } else {
            finishFluencyMode()
        }
    }

    fun finishFluencyMode() {
        if (!fluencyModeFlow.value) return
        fluencyModeFlow.value = false
        val elapsedMs = (System.currentTimeMillis() - fluencyStartMs).coerceAtLeast(0L)
        if (elapsedMs >= 15_000L) {
            val chapterLen = activeChapterText().length
            val scrollDelta = (fluencyMaxScroll - fluencyStartScroll).coerceAtLeast(0.08f)
            val maxRealisticChars = ((elapsedMs / 1000.0) * 10.0).toInt().coerceAtLeast(40)
            val estimatedChars = (chapterLen * scrollDelta)
                .toInt()
                .coerceIn(30, maxRealisticChars)
            val durationSec = (elapsedMs / 1000L).toInt().coerceAtLeast(1)
            val charsPerMin = ((estimatedChars * 60.0) / durationSec).toInt().coerceAtLeast(10)
            fluencySummaryFlow.value = FluencySessionSummary(
                durationSec = durationSec,
                estimatedChars = estimatedChars,
                charsPerMin = charsPerMin,
            )
            recordedSessionMs += elapsedMs
            appScope.launch {
                knowledgeRepository.recordReadingSession(mediaId, estimatedChars, elapsedMs)
            }
        }
    }

    fun dismissFluencySummary() {
        fluencySummaryFlow.value = null
    }

    fun selectChapter(index: Int, targetScroll: Float = 0f) {
        val chs = chaptersFlow.value
        if (index !in chs.indices) return
        readAloudJob?.cancel()
        readAloudJob = null
        audioEngine.stop()
        scrollPercentFlow.value = targetScroll.coerceIn(0f, 1f)
        chapterIndexFlow.value = index
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.updateBookPosition(mediaId, index, targetScroll)
        }
    }

    fun addCurrentBookmark() {
        val text = activeChapterText()
        val chIdx = chapterIndexFlow.value
        val scroll = scrollPercentFlow.value
        val excerptStart = (text.length * scroll).toInt().coerceIn(0, (text.length - 1).coerceAtLeast(0))
        val excerpt = text.substring(excerptStart, (excerptStart + 50).coerceAtMost(text.length))
            .replace('\n', ' ')
            .trim()
            .ifBlank { chaptersFlow.value.getOrNull(chIdx)?.title ?: "Закладка" }
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.addBookmark(mediaId, chIdx, scroll, excerpt)
            snackbarEvent.value = "Закладка сохранена (${(scroll * 100).toInt()}%)"
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.deleteBookmark(id)
        }
    }

    fun toggleReadAloud() {
        if (readAloudJob?.isActive == true || audioEngine.isSpeaking.value) {
            readAloudJob?.cancel()
            readAloudJob = null
            audioEngine.stop()
            return
        }
        val text = activeChapterText()
        val paragraphs = splitReadAloudParagraphs(text)
        if (paragraphs.isEmpty()) return
        val startPara = startParagraphIndexForScroll(paragraphs, scrollPercentFlow.value)
        readAloudJob = viewModelScope.launch {
            for (idx in startPara until paragraphs.size) {
                val para = paragraphs[idx]
                audioEngine.speakAndAwait(
                    text = para,
                    audioKey = "read_${mediaId}_$idx",
                )
            }
        }
    }

    fun selectGrammarDetail(point: GrammarPoint) {
        popupState.value = popupState.value?.let { cur ->
            cur.copy(expandedGrammar = if (cur.expandedGrammar?.id == point.id) null else point)
        }
    }

    fun askAiSensei(isRu: Boolean) {
        val cur = popupState.value ?: return
        if (cur.isLoadingAi) return
        val targetSentence = cur.sentenceContext
        val targetSurface = cur.tappedSurface
        popupState.value = cur.copy(isLoadingAi = true, aiExplanation = null)
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepository.preferences.first()
            val cfg = AiEndpointConfig(
                enabled = prefs.aiEnabled,
                baseUrl = prefs.aiEndpointUrl,
                apiKey = prefs.aiApiKey,
                model = prefs.aiModelName,
            )
            val res = aiClient.explainSentence(
                config = cfg,
                sentenceJp = targetSentence.ifBlank { targetSurface },
                focusWord = targetSurface,
                russian = isRu,
            )
            popupState.value = popupState.value?.let { latest ->
                if (latest.sentenceContext == targetSentence && latest.tappedSurface == targetSurface) {
                    latest.copy(
                        isLoadingAi = false,
                        aiExplanation = res.getOrElse { "AI Error: ${it.localizedMessage}" },
                    )
                } else {
                    latest
                }
            }
        }
    }

    fun dismissPopup() {
        lookupGeneration++
        lookupJob?.cancel()
        lookupJob = null
        popupState.value = null
    }

    fun markStatus(lexeme: Lexeme, status: KnowledgeStatus) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.markLexemeStatus(lexeme, status)
            domPatchFlow.value = DomStatusPatch(++patchSeq, lexeme.knowledgeKey, status)
        }
    }

    fun mineToFsrs(lexeme: Lexeme, sentence: String) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.mineCardToFsrs(
                lexeme = lexeme,
                sentenceJp = sentence,
                mediaId = mediaId,
                bottomUpKanji = uiState.value.prefs.jpdbBottomUpKanji,
            )
            domPatchFlow.value = DomStatusPatch(++patchSeq, lexeme.knowledgeKey, KnowledgeStatus.LEARNING)
            popupState.value = popupState.value?.let { cur ->
                cur.copy(minedKeys = cur.minedKeys + lexeme.knowledgeKey)
            }
            snackbarEvent.value = "${lexeme.expression} → FSRS"
        }
    }

    fun toggleOrientation() {
        val cur = uiState.value.prefs.readerOrientation
        val next = if (cur == ReaderOrientation.VERTICAL_RL) {
            ReaderOrientation.HORIZONTAL_TB
        } else {
            ReaderOrientation.VERTICAL_RL
        }
        viewModelScope.launch { prefsRepository.setReaderOrientation(next) }
    }

    fun cycleFuriganaMode() {
        val next = when (uiState.value.prefs.furiganaMode) {
            FuriganaMode.SMART_ADAPTIVE -> FuriganaMode.SATORI_ADAPTIVE_KANJI
            FuriganaMode.SATORI_ADAPTIVE_KANJI -> FuriganaMode.ALWAYS
            FuriganaMode.ALWAYS -> FuriganaMode.NONE
            FuriganaMode.NONE -> FuriganaMode.SMART_ADAPTIVE
        }
        viewModelScope.launch { prefsRepository.setFuriganaMode(next) }
    }

    fun adjustFontSize(delta: Int) {
        viewModelScope.launch {
            prefsRepository.setReaderFontSize(uiState.value.prefs.readerFontSizeSp + delta)
        }
    }

    fun answerComprehensionQuestion(questionId: String, optionIndex: Int) {
        val cur = comprehensionFlow.value
        val bundle = cur.bundle ?: return
        if (questionId in cur.answers) return
        val updatedAnswers = cur.answers + (questionId to optionIndex)
        val allAnswered = updatedAnswers.size >= bundle.questions.size && bundle.questions.isNotEmpty()
        val correctCount = bundle.questions.count { q -> updatedAnswers[q.id] == q.correctIndex }
        val pct = if (bundle.questions.isNotEmpty()) (correctCount * 100) / bundle.questions.size else 0
        val shouldAward = allAnswered && pct >= 70 && !cur.rewardClaimed

        comprehensionFlow.value = cur.copy(
            answers = updatedAnswers,
            rewardClaimed = cur.rewardClaimed || shouldAward,
        )
        if (shouldAward) {
            snackbarEvent.value = "読解 пройдено ($correctCount/${bundle.questions.size})! Отличный результат ✓"
        }
    }

    fun resetComprehensionQuiz() {
        val cur = comprehensionFlow.value
        val bundle = cur.bundle ?: return
        comprehensionFlow.value = cur.copy(
            answers = emptyMap(),
            bundle = bundle.copy(questions = bundle.questions.map { it.shuffledForAttempt() }),
        )
    }

    fun consumeSnackbar() {
        snackbarEvent.value = null
    }

    override fun onCleared() {
        readAloudJob?.cancel()
        readAloudJob = null
        audioEngine.stop()
        val totalElapsedMs = System.currentTimeMillis() - sessionStartedAtMs
        val remainingElapsedMs = (totalElapsedMs - recordedSessionMs).coerceAtLeast(0L)
        val chars = activeChapterText().length
        val maxRealisticChars = ((remainingElapsedMs / 1000.0) * 8.0).toInt().coerceAtLeast(30)
        val estimatedCharsRead = (chars * maxScrollSeen.coerceAtLeast(0.05f))
            .toInt()
            .coerceIn(30, maxRealisticChars)
        if (remainingElapsedMs >= 15_000L && chars > 0) {
            appScope.launch {
                try {
                    knowledgeRepository.recordReadingSession(mediaId, estimatedCharsRead, remainingElapsedMs)
                } finally {
                    appScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
                }
            }
        } else {
            appScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }
        super.onCleared()
    }

    companion object {
        internal fun splitReadAloudParagraphs(text: String): List<String> =
            text.split(Regex("\\n+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }

        internal fun startParagraphIndexForScroll(paragraphs: List<String>, scrollPercent: Float): Int {
            if (paragraphs.size <= 1) return 0
            val clamped = scrollPercent.coerceIn(0f, 1f)
            val totalChars = paragraphs.sumOf { it.length }.coerceAtLeast(1)
            val targetOffset = (totalChars * clamped).toInt()
            var acc = 0
            for (i in paragraphs.indices) {
                acc += paragraphs[i].length
                if (acc > targetOffset) return i
            }
            return paragraphs.lastIndex
        }
    }
}
