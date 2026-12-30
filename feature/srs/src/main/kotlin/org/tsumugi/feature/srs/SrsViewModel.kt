package org.tsumugi.feature.srs

import androidx.compose.runtime.Immutable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.ReviewQueueItem
import org.tsumugi.core.knowledge.ReviewUndoToken
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.ExampleSentence
import org.tsumugi.core.model.FsrsReviewMode
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KanjiEntry
import org.tsumugi.core.model.KanjiStrokeData
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.ReviewRating
import org.tsumugi.core.model.UserKnowledge
import org.tsumugi.core.model.UserNote
import org.tsumugi.core.nlp.GrammarComparisonCatalog
import org.tsumugi.core.nlp.KanaUtils
import org.tsumugi.core.nlp.KuromojiMorphologicalEngine
import java.util.Locale
import javax.inject.Inject

enum class SrsQueueFilter {
    ALL,
    LEXEME,
    GRAMMAR,
    KANJI,
    GHOSTS,
}

data class QuizExtras(
    val entityId: String = "",
    val fallbackExample: ExampleSentence? = null,
    val extraExamples: List<ExampleSentence> = emptyList(),
    val hasStudioSentenceAudio: Boolean = false,
    val kanjiEntry: KanjiEntry? = null,
    val grammarPoint: GrammarPoint? = null,
    val grammarCloze: GrammarComparisonCatalog.FillBlankQuestion? = null,
    val strokeDataList: List<KanjiStrokeData> = emptyList(),
    val mcOptions: List<String> = emptyList(),
    val mcCorrectOption: String = "",
    val sentenceTokensOrdered: List<String> = emptyList(),
    val sentenceTokensShuffled: List<String> = emptyList(),
)

@Immutable
data class SrsUiState(
    val queue: List<ReviewQueueItem> = emptyList(),
    val totalDueCount: Int = 0,
    val queueFilter: SrsQueueFilter = SrsQueueFilter.ALL,
    val filterCounts: Map<SrsQueueFilter, Int> = emptyMap(),
    val isLearnAheadCard: Boolean = false,
    val todayReviews: Int = 0,
    val todayNewCards: Int = 0,
    val dailyNewCardLimit: Int = 20,
    val dailyReviewCap: Int = 100,
    val deferredReviewCount: Int = 0,
    val isReviewCapReached: Boolean = false,
    val vacationModeEnabled: Boolean = false,
    val vacationDaysElapsed: Int = 0,
    val hiddenNewCardsCount: Int = 0,
    val statusMessage: String? = null,
    val isAnswerVisible: Boolean = false,
    val canUndo: Boolean = false,
    val autoModeEnabled: Boolean = true,
    val reviewMode: FsrsReviewMode = FsrsReviewMode.READING,
    val autoPlayAudio: Boolean = true,
    val fallbackExample: ExampleSentence? = null,
    val extraExamples: List<ExampleSentence> = emptyList(),
    val hasStudioSentenceAudio: Boolean = false,
    val leechKanjiEntry: KanjiEntry? = null,
    val leechGrammarPoint: GrammarPoint? = null,
    val grammarCloze: GrammarComparisonCatalog.FillBlankQuestion? = null,
    val grammarClozeEval: GrammarComparisonCatalog.FillEvaluation? = null,
    val writingStrokeList: List<KanjiStrokeData> = emptyList(),
    val writingCharIndex: Int = 0,
    val writingStrokeData: KanjiStrokeData? = null,
    val writingCompletedStrokes: Int = 0,
    val intervalPreviews: Map<ReviewRating, Long> = emptyMap(),
    // v3.0 Renshuu Adaptive Quiz + Sentence Builder + User Notes
    val quizMcOptions: List<String> = emptyList(),
    val quizMcCorrect: String = "",
    val quizSelectedOption: String? = null,
    val quizTypedInput: String = "",
    val quizWasCorrect: Boolean? = null,
    val sentenceOrdered: List<String> = emptyList(),
    val sentenceAvailableTiles: List<Pair<Int, String>> = emptyList(),
    val sentenceBuiltTiles: List<Pair<Int, String>> = emptyList(),
    val sentenceWasCorrect: Boolean? = null,
    val userNotes: Map<String, UserNote> = emptyMap(),
    val estimatedMinutes: Int = 0,
    val canRetryTypo: Boolean = false,
    val pitchColorEnabled: Boolean = false,
)

@HiltViewModel
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SrsViewModel @Inject constructor(
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val dictionaryRepository: CoreDictionaryRepository,
    private val prefsRepository: UserPreferencesRepository,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private sealed interface SrsUndoAction {
        data class Review(val token: ReviewUndoToken) : SrsUndoAction
        data class Blacklist(val previous: UserKnowledge) : SrsUndoAction
    }

    private val tokenizer: KuromojiMorphologicalEngine
        get() = KuromojiMorphologicalEngine.shared
    private val tickFlow = MutableStateFlow(System.currentTimeMillis())
    private val answerVisible = MutableStateFlow(false)
    private val lastUndoAction = MutableStateFlow<SrsUndoAction?>(null)
    private val autoModeEnabledFlow = MutableStateFlow(true)
    private val reviewModeFlow = MutableStateFlow(FsrsReviewMode.READING)
    private val queueFilterFlow = MutableStateFlow(SrsQueueFilter.ALL)
    private val extrasFlow = MutableStateFlow(QuizExtras())
    private var extrasJob: kotlinx.coroutines.Job? = null
    private val writingStrokesDone = MutableStateFlow(0)
    private val writingCharIndexFlow = MutableStateFlow(0)
    private val extraNewAllowance = MutableStateFlow(0)
    private val extraReviewAllowance = MutableStateFlow(0)
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    // Interactive quiz / sentence builder ephemeral state per active card
    private val quizSelectedFlow = MutableStateFlow<String?>(null)
    private val quizTypedFlow = MutableStateFlow("")
    private val quizVerdictFlow = MutableStateFlow<Boolean?>(null)
    private val grammarClozeEvalFlow = MutableStateFlow<GrammarComparisonCatalog.FillEvaluation?>(null)
    private val typoRetriedFlow = MutableStateFlow(false)
    private val builtTilesFlow = MutableStateFlow<List<Pair<Int, String>>>(emptyList())
    private val sentenceVerdictFlow = MutableStateFlow<Boolean?>(null)

    init {
        // Periodic ticker ensures 10-minute lapses and 2-hour ghosts appear automatically in queue
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                tickFlow.value = System.currentTimeMillis()
            }
        }
    }

    private val quizStateFlow = combine(
        combine(quizSelectedFlow, quizTypedFlow, quizVerdictFlow, grammarClozeEvalFlow, typoRetriedFlow) { sel, typed, qOk, clozeEval, retried ->
            QuadQuiz(sel, typed, qOk, clozeEval, retried)
        },
        builtTilesFlow,
        sentenceVerdictFlow,
    ) { q, built, sOk ->
        QuizRuntimeState(q.selected, q.typed, q.quizOk, q.clozeEval, q.typoRetried, built, sOk)
    }

    private data class QuadQuiz(
        val selected: String?,
        val typed: String,
        val quizOk: Boolean?,
        val clozeEval: GrammarComparisonCatalog.FillEvaluation?,
        val typoRetried: Boolean,
    )

    private @androidx.compose.runtime.Stable
data class QuizRuntimeState(
        val selected: String?,
        val typed: String,
        val quizOk: Boolean?,
        val clozeEval: GrammarComparisonCatalog.FillEvaluation?,
        val typoRetried: Boolean,
        val builtTiles: List<Pair<Int, String>>,
        val sentenceOk: Boolean?,
    )

    private data class DailyStatsBundle(
        val todayReviews: Int,
        val todayNewCards: Int,
        val notes: Map<String, UserNote>,
        val extraNew: Int,
        val extraReviews: Int,
        val statusMessage: String?,
    )

    private data class SessionControlsBundle(
        val revealed: Boolean,
        val undoAct: SrsUndoAction?,
        val autoMode: Boolean,
        val mode: FsrsReviewMode,
        val filter: SrsQueueFilter,
    )

    private val dailyStatsFlow = combine(
        knowledgeRepository.observeTodayReviews(),
        knowledgeRepository.observeTodayNewCardCount(),
        knowledgeRepository.userNotesMap,
        combine(extraNewAllowance, extraReviewAllowance) { en, er -> en to er },
        statusMessageFlow,
    ) { todayRev, todayNew, notes, (extraNew, extraRev), status ->
        DailyStatsBundle(todayRev, todayNew, notes, extraNew, extraRev, status)
    }

    private val dueQueueFlow = combine(
        tickFlow,
        prefsRepository.preferences.map { it.learnAheadMinutes }.distinctUntilChanged(),
    ) { now, learnAhead -> now to learnAhead }
        .flatMapLatest { (now, learnAhead) -> knowledgeRepository.observeDueReviewQueue(now, learnAhead) }

    private data class ExtrasPrefsBundle(
        val extras: QuizExtras,
        val strokesDone: Int,
        val charIdx: Int,
        val prefs: org.tsumugi.core.knowledge.UserPreferences,
    )

    private data class CoreQueueSnapshot(
        val queue: List<ReviewQueueItem>,
        val totalDueCount: Int,
        val filterCounts: Map<SrsQueueFilter, Int>,
        val isLearnAhead: Boolean,
        val daily: DailyStatsBundle,
        val controls: SessionControlsBundle,
        val ep: ExtrasPrefsBundle,
        val effectiveNewLimit: Int,
        val effectiveReviewCap: Int,
        val deferredReviewCount: Int,
        val isReviewCapReached: Boolean,
        val vacationDays: Int,
        val hiddenNewCount: Int,
        val previews: Map<ReviewRating, Long>,
        val estimatedMins: Int,
    )

    private val coreQueueStateFlow = combine(
        dueQueueFlow,
        dailyStatsFlow,
        combine(answerVisible, lastUndoAction, autoModeEnabledFlow, reviewModeFlow, queueFilterFlow) { a, u, auto, m, f ->
            SessionControlsBundle(a, u, auto, m, f)
        },
        combine(extrasFlow, writingStrokesDone, writingCharIndexFlow, prefsRepository.preferences) { e, w, ci, p ->
            ExtrasPrefsBundle(e, w, ci, p)
        },
    ) { rawQueue, daily, controls, ep ->
        val prefs = ep.prefs
        val now = System.currentTimeMillis()
        // Reviews, relearning & ghosts are prioritized first; apply Daily Review Cap & New Card budget
        val reviewsAndGhosts = rawQueue.filter { it.knowledge.fsrs.reps > 0 || it.knowledge.ghostLevel > 0 }
        val newCards = rawQueue.filter { it.knowledge.fsrs.reps == 0 && it.knowledge.ghostLevel == 0 }
        val effectiveNewLimit = prefs.dailyNewCardLimit + daily.extraNew
        val remainingNewQuota = (effectiveNewLimit - daily.todayNewCards).coerceAtLeast(0)
        val effectiveReviewCap = if (prefs.dailyReviewCap > 0) prefs.dailyReviewCap + daily.extraReviews else 0

        val capResult = if (prefs.vacationModeEnabled) {
            org.tsumugi.core.knowledge.DailyReviewCapResult(
                visibleItems = emptyList<ReviewQueueItem>(),
                deferredReviewCount = reviewsAndGhosts.size,
                hiddenNewCount = newCards.size,
                isCapReached = false,
            )
        } else {
            org.tsumugi.core.knowledge.FsrsAnalyticsEngine.applyDailyReviewCap(
                reviewsAndGhosts = reviewsAndGhosts,
                newCards = newCards,
                todayReviews = daily.todayReviews,
                dailyReviewCap = effectiveReviewCap,
                remainingNewQuota = remainingNewQuota,
            )
        }
        val cappedQueue = capResult.visibleItems
        val vacationDays = if (prefs.vacationModeEnabled && prefs.vacationStartedEpochMs > 0L) {
            ((now - prefs.vacationStartedEpochMs).coerceAtLeast(0L) / 86_400_000L).toInt()
        } else 0

        val filterCounts = mapOf(
            SrsQueueFilter.ALL to cappedQueue.size,
            SrsQueueFilter.LEXEME to cappedQueue.count { it.knowledge.entityType == EntityType.LEXEME },
            SrsQueueFilter.GRAMMAR to cappedQueue.count { it.knowledge.entityType == EntityType.GRAMMAR },
            SrsQueueFilter.KANJI to cappedQueue.count {
                it.knowledge.entityType == EntityType.KANJI_WRITE || it.knowledge.entityType == EntityType.KANJI_READ
            },
            SrsQueueFilter.GHOSTS to cappedQueue.count { it.knowledge.ghostLevel > 0 },
        )

        val queue = when (controls.filter) {
            SrsQueueFilter.ALL -> cappedQueue
            SrsQueueFilter.LEXEME -> cappedQueue.filter { it.knowledge.entityType == EntityType.LEXEME }
            SrsQueueFilter.GRAMMAR -> cappedQueue.filter { it.knowledge.entityType == EntityType.GRAMMAR }
            SrsQueueFilter.KANJI -> cappedQueue.filter {
                it.knowledge.entityType == EntityType.KANJI_WRITE || it.knowledge.entityType == EntityType.KANJI_READ
            }
            SrsQueueFilter.GHOSTS -> cappedQueue.filter { it.knowledge.ghostLevel > 0 }
        }

        val current = queue.firstOrNull()
        val isLearnAhead = current != null && current.knowledge.fsrs.dueEpochMs > now
        val previews = if (current != null) {
            knowledgeRepository.scheduler.previewAll(
                current = current.knowledge.fsrs,
                nowEpochMs = now,
                ghostLevel = current.knowledge.ghostLevel,
                desiredRetention = prefs.desiredRetention,
                ghostMode = prefs.ghostReviewMode,
            ).mapValues { it.value.intervalMillis }
        } else {
            emptyMap()
        }
        val estSeconds = queue.sumOf { qItem ->
            if (qItem.knowledge.entityType == EntityType.KANJI_WRITE) 15 else 10
        }
        val estimatedMins = if (queue.isEmpty()) 0 else ((estSeconds + 59) / 60).coerceAtLeast(1)

        CoreQueueSnapshot(
            queue = queue,
            totalDueCount = cappedQueue.size,
            filterCounts = filterCounts,
            isLearnAhead = isLearnAhead,
            daily = daily,
            controls = controls,
            ep = ep,
            effectiveNewLimit = effectiveNewLimit,
            effectiveReviewCap = effectiveReviewCap,
            deferredReviewCount = capResult.deferredReviewCount,
            isReviewCapReached = capResult.isCapReached,
            vacationDays = vacationDays,
            hiddenNewCount = capResult.hiddenNewCount,
            previews = previews,
            estimatedMins = estimatedMins,
        )
    }

    val uiState: StateFlow<SrsUiState> = combine(
        coreQueueStateFlow,
        quizStateFlow,
    ) { core, qRun ->
        val queue = core.queue
        val current = queue.firstOrNull()
        val daily = core.daily
        val controls = core.controls
        val extras = core.ep.extras
        val wDone = core.ep.strokesDone
        val wCharIdx = core.ep.charIdx
        val prefs = core.ep.prefs

        val matchExtras = current != null && extras.entityId == current.card.entityId
        val strokeList = if (matchExtras) extras.strokeDataList else emptyList()
        val safeCharIdx = if (strokeList.isNotEmpty()) wCharIdx.coerceIn(0, strokeList.lastIndex) else 0
        val shuffledIndexed = if (matchExtras) {
            extras.sentenceTokensShuffled.mapIndexed { idx, tok -> idx to tok }
        } else emptyList()
        val usedIndices = qRun.builtTiles.map { it.first }.toSet()
        val availTiles = shuffledIndexed.filter { it.first !in usedIndices }

        val effectiveMode = if (controls.autoMode && current != null) {
            when (current.knowledge.entityType) {
                EntityType.KANJI_WRITE -> if (strokeList.isNotEmpty()) FsrsReviewMode.WRITING else FsrsReviewMode.READING
                EntityType.GRAMMAR -> FsrsReviewMode.QUIZ
                EntityType.KANJI_READ, EntityType.KANA, EntityType.LEXEME -> FsrsReviewMode.READING
            }
        } else {
            controls.mode
        }

        val wasTypedWrong = (qRun.clozeEval != null && !qRun.clozeEval.isCorrect) ||
            (qRun.quizOk == false && qRun.selected == null && qRun.typed.isNotBlank())
        val canRetryTypo = controls.revealed && wasTypedWrong && !qRun.typoRetried

        SrsUiState(
            queue = queue,
            totalDueCount = core.totalDueCount,
            queueFilter = controls.filter,
            filterCounts = core.filterCounts,
            isLearnAheadCard = core.isLearnAhead,
            todayReviews = daily.todayReviews,
            todayNewCards = daily.todayNewCards,
            dailyNewCardLimit = core.effectiveNewLimit,
            dailyReviewCap = core.effectiveReviewCap,
            deferredReviewCount = core.deferredReviewCount,
            isReviewCapReached = core.isReviewCapReached,
            vacationModeEnabled = prefs.vacationModeEnabled,
            vacationDaysElapsed = core.vacationDays,
            hiddenNewCardsCount = core.hiddenNewCount,
            statusMessage = daily.statusMessage,
            isAnswerVisible = controls.revealed,
            canUndo = controls.undoAct != null,
            autoModeEnabled = controls.autoMode,
            reviewMode = effectiveMode,
            autoPlayAudio = prefs.autoPlayCardAudio,
            fallbackExample = if (matchExtras) extras.fallbackExample else null,
            extraExamples = if (matchExtras) extras.extraExamples else emptyList(),
            hasStudioSentenceAudio = if (matchExtras) extras.hasStudioSentenceAudio else false,
            leechKanjiEntry = if (matchExtras) extras.kanjiEntry else null,
            leechGrammarPoint = if (matchExtras) extras.grammarPoint else null,
            grammarCloze = if (matchExtras) extras.grammarCloze else null,
            grammarClozeEval = qRun.clozeEval,
            writingStrokeList = strokeList,
            writingCharIndex = safeCharIdx,
            writingStrokeData = strokeList.getOrNull(safeCharIdx),
            writingCompletedStrokes = wDone,
            intervalPreviews = core.previews,
            quizMcOptions = if (matchExtras) extras.mcOptions else emptyList(),
            quizMcCorrect = if (matchExtras) extras.mcCorrectOption else "",
            quizSelectedOption = qRun.selected,
            quizTypedInput = qRun.typed,
            quizWasCorrect = qRun.quizOk,
            sentenceOrdered = if (matchExtras) extras.sentenceTokensOrdered else emptyList(),
            sentenceAvailableTiles = availTiles,
            sentenceBuiltTiles = qRun.builtTiles,
            sentenceWasCorrect = qRun.sentenceOk,
            userNotes = daily.notes,
            estimatedMinutes = core.estimatedMins,
            canRetryTypo = canRetryTypo,
            pitchColorEnabled = prefs.pitchColorEnabled,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SrsUiState())

    fun setQueueFilter(filter: SrsQueueFilter) {
        if (queueFilterFlow.value == filter) return
        queueFilterFlow.value = filter
        answerVisible.value = false
        resetInteractiveState()
    }

    fun allowMoreNewCards(delta: Int = 5) {
        extraNewAllowance.value += delta
        statusMessageFlow.value = null
    }

    fun allowMoreReviews(delta: Int = 20) {
        extraReviewAllowance.value += delta
        statusMessageFlow.value = null
    }

    fun resumeFromVacation() {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepository.preferences.first()
            val now = System.currentTimeMillis()
            val delta = if (prefs.vacationStartedEpochMs > 0L) {
                (now - prefs.vacationStartedEpochMs).coerceAtLeast(0L)
            } else 0L
            val shifted = knowledgeRepository.shiftScheduleForVacation(delta)
            prefsRepository.setVacationMode(enabled = false, startedAtMs = 0L)
            statusMessageFlow.value = "С возвращением! Сдвинуто $shifted карточек без завала ✓"
            tickFlow.value = now
        }
    }

    fun loadExtrasForCurrentCard(item: ReviewQueueItem) {
        if (extrasFlow.value.entityId == item.card.entityId) return
        extrasJob?.cancel()
        resetInteractiveState()
        extrasJob = viewModelScope.launch(Dispatchers.IO) {
            val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
            val extraExamples = if (item.knowledge.entityType == EntityType.LEXEME || item.knowledge.entityType == EntityType.KANJI_READ) {
                val knownKeys = knowledgeRepository.lexemeStatusMap.first()
                    .filterValues { it == KnowledgeStatus.KNOWN || it == KnowledgeStatus.IGNORED }
                    .keys
                dictionaryRepository.getRankedExamplesForWord(
                    expression = item.card.expression,
                    reading = item.card.reading,
                    knownKeys = knownKeys,
                    limit = 3,
                    candidateLimit = 20,
                ).map { it.sentence }
            } else emptyList()
            val example = if (item.card.sentenceJp.isBlank()) {
                extraExamples.firstOrNull()
            } else null
            val hasStudioSentence = item.card.sentenceJp.isNotBlank() && (
                (item.card.audioPath?.startsWith("asset:") == true &&
                    audioEngine.hasBundledAudio(audioKey = item.card.audioPath?.removePrefix("asset:")?.trim())) ||
                    audioEngine.hasBundledAudio(text = item.card.sentenceJp)
                )

            // Load stroke data for kanji/kana cards ONLY (never trace "〜" on GRAMMAR cards!)
            val strokeDataList = if (item.knowledge.entityType == EntityType.GRAMMAR) {
                emptyList()
            } else {
                val kanjiChars = item.card.expression
                    .filter { KanaUtils.isKanji(it) && it != '々' }
                    .map { it.toString() }
                    .ifEmpty {
                        item.card.expression
                            .filter { KanaUtils.isHiragana(it) || KanaUtils.isKatakana(it) }
                            .take(2)
                            .map { it.toString() }
                    }
                kanjiChars.mapNotNull { ch -> dictionaryRepository.getKanjiStrokes(ch) }
            }

            // Lookup kanji mnemonic / grammar point + Bunpro Cloze for active recall & Leech Rescue
            val kanjiEntry = if (item.knowledge.entityType == EntityType.KANJI_READ || item.knowledge.entityType == EntityType.KANJI_WRITE) {
                dictionaryRepository.lookupKanji(listOf(item.card.expression)).firstOrNull()
            } else null

            var grammarPoint: GrammarPoint? = null
            var grammarCloze: GrammarComparisonCatalog.FillBlankQuestion? = null

            // Build Multiple Choice distractors matched to EntityType and SAME JLPT level (locale-aware)
            val correctGloss = (if (isRu) item.card.glossRu.ifBlank { item.card.glossEn } else item.card.glossEn.ifBlank { item.card.glossRu })
                .substringBefore(';').trim().take(46)
            val rawCandidates: List<String> = when (item.knowledge.entityType) {
                EntityType.GRAMMAR -> {
                    val allGrammar = dictionaryRepository.loadAllGrammarPoints()
                    val matched = allGrammar.firstOrNull { it.id == item.card.entityId }
                        ?: allGrammar.firstOrNull { it.titleJp == item.card.expression }
                    grammarPoint = matched
                    grammarCloze = matched?.let { GrammarComparisonCatalog.buildFillBlankQuestion(it) }
                    val sameLevel = if (matched != null) {
                        allGrammar.filter { it.jlpt == matched.jlpt && it.id != matched.id }
                    } else allGrammar
                    sameLevel.ifEmpty { allGrammar }
                        .map { gp ->
                            (if (isRu) gp.summaryRu.ifBlank { gp.summaryEn } else gp.summaryEn.ifBlank { gp.summaryRu })
                                .substringBefore(';').trim().take(46)
                        }
                }
                EntityType.KANJI_WRITE, EntityType.KANJI_READ -> {
                    val kanjiPool = dictionaryRepository.browseKanji(org.tsumugi.core.dictionary.KanjiBrowseFilter.JLPT_N5) +
                        dictionaryRepository.browseKanji(org.tsumugi.core.dictionary.KanjiBrowseFilter.JLPT_N4)
                    kanjiPool.map { k ->
                        (if (isRu) k.meaningsRu.ifBlank { k.meaningsEn } else k.meaningsEn)
                            .substringBefore(';').trim().take(46)
                    }
                }
                EntityType.KANA -> listOf("shi", "tsu", "so", "n", "nu", "me", "wa", "re", "ne", "ru", "ro", "ku", "ke", "ta")
                else -> {
                    val targetJlpt = dictionaryRepository.lookupExactWithReadingSync(item.card.expression, item.card.reading)?.jlpt
                        ?.takeIf { it in 1..5 } ?: 5
                    val primary = dictionaryRepository.loadLexemesByJlpt(targetJlpt, limit = 60)
                    val fallback = if (primary.size < 10) dictionaryRepository.loadLexemesByJlpt(4, limit = 40) else emptyList()
                    (primary + fallback).map { lex ->
                        (if (isRu) lex.glossRu.ifBlank { lex.glossEn } else lex.glossEn.ifBlank { lex.glossRu })
                            .substringBefore(';').trim().take(46)
                    }
                }
            }
            val distractorPool = rawCandidates
                .filter { it.isNotBlank() && !it.equals(correctGloss, ignoreCase = true) }
                .distinct()
                .shuffled()
                .take(3)
            val mcOptions = if (correctGloss.isNotBlank() && distractorPool.size == 3) {
                (distractorPool + correctGloss).shuffled()
            } else emptyList()

            // Build Sentence Jumble tiles via Kuromoji without truncating long sentences
            val rawSentence = item.card.sentenceJp.ifBlank {
                grammarPoint?.examples?.firstOrNull()?.jp ?: example?.jp.orEmpty()
            }
            val orderedChunks = buildSentenceChunks(rawSentence)
            val shuffledChunks = if (orderedChunks.size >= 3) {
                var s = orderedChunks.shuffled()
                if (s == orderedChunks) s = orderedChunks.reversed()
                s
            } else emptyList()

            extrasFlow.value = QuizExtras(
                entityId = item.card.entityId,
                fallbackExample = example,
                extraExamples = extraExamples,
                hasStudioSentenceAudio = hasStudioSentence,
                kanjiEntry = kanjiEntry,
                grammarPoint = grammarPoint,
                grammarCloze = grammarCloze,
                strokeDataList = strokeDataList,
                mcOptions = mcOptions,
                mcCorrectOption = correctGloss,
                sentenceTokensOrdered = orderedChunks,
                sentenceTokensShuffled = shuffledChunks,
            )
        }
    }

    private fun buildSentenceChunks(sentence: String): List<String> {
        val clean = sentence.trim().trimEnd('。', '！', '？')
        if (clean.length < 4) return emptyList()
        val toks = tokenizer.tokenize(clean, lookupExact = { null }, knowledgeLookup = { KnowledgeStatus.NEW })
            .map { it.surface }
            .filter { it.isNotBlank() && it != "\n" }
        // Group small particles with preceding word to form natural bunsetsu tiles
        val chunks = mutableListOf<String>()
        for (t in toks) {
            if (chunks.isNotEmpty() && t.length == 1 && KanaUtils.isHiragana(t[0]) && chunks.last().length <= 4) {
                chunks[chunks.lastIndex] = chunks.last() + t
            } else {
                chunks.add(t)
            }
        }
        // Merge shortest adjacent pairs instead of dropping the end of longer sentences
        while (chunks.size > 7) {
            var bestIdx = 0
            var bestLen = Int.MAX_VALUE
            for (i in 0 until chunks.lastIndex) {
                val combined = chunks[i].length + chunks[i + 1].length
                if (combined < bestLen) {
                    bestLen = combined
                    bestIdx = i
                }
            }
            chunks[bestIdx] = chunks[bestIdx] + chunks[bestIdx + 1]
            chunks.removeAt(bestIdx + 1)
        }
        return chunks
    }

    private fun resetInteractiveState(clearTypoRetry: Boolean = true) {
        writingStrokesDone.value = 0
        writingCharIndexFlow.value = 0
        quizSelectedFlow.value = null
        quizTypedFlow.value = ""
        quizVerdictFlow.value = null
        grammarClozeEvalFlow.value = null
        if (clearTypoRetry) typoRetriedFlow.value = false
        builtTilesFlow.value = emptyList()
        sentenceVerdictFlow.value = null
    }

    fun retryTypoOnCurrentCard() {
        if (typoRetriedFlow.value) return
        typoRetriedFlow.value = true
        answerVisible.value = false
        quizVerdictFlow.value = null
        grammarClozeEvalFlow.value = null
    }

    fun enableAutoMode() {
        autoModeEnabledFlow.value = true
        resetInteractiveState(clearTypoRetry = false)
    }

    fun setReviewMode(mode: FsrsReviewMode) {
        autoModeEnabledFlow.value = false
        reviewModeFlow.value = mode
        resetInteractiveState(clearTypoRetry = false)
    }

    // ---------- Renshuu Adaptive Quiz + Bunpro Grammar Cloze actions ----------

    fun answerMultipleChoice(option: String) {
        if (quizSelectedFlow.value != null) return
        val ok = option == extrasFlow.value.mcCorrectOption
        quizSelectedFlow.value = option
        quizVerdictFlow.value = ok
        revealAnswer()
    }

    fun onQuizTypedChange(raw: String) {
        quizTypedFlow.value = KanaUtils.romajiToHiraganaLive(raw)
    }

    fun submitGrammarClozeAnswer() {
        val cloze = extrasFlow.value.grammarCloze ?: return
        if (quizTypedFlow.value.trim().isEmpty()) return
        val eval = GrammarComparisonCatalog.evaluateFillAnswer(quizTypedFlow.value, cloze)
        grammarClozeEvalFlow.value = eval
        quizVerdictFlow.value = eval.isCorrect
        revealAnswer()
    }

    fun submitTypedQuizAnswer() {
        val current = uiState.value.queue.firstOrNull() ?: return
        if (current.knowledge.entityType == EntityType.GRAMMAR && extrasFlow.value.grammarCloze != null) {
            submitGrammarClozeAnswer()
            return
        }
        val typedNorm = KanaUtils.normalizeKanaAnswer(quizTypedFlow.value)
        if (typedNorm.isBlank()) return
        val expectedRead = KanaUtils.normalizeKanaAnswer(current.card.reading)
        val expectedExpr = KanaUtils.normalizeKanaAnswer(current.card.expression)
        val ok = (expectedRead.isNotBlank() && typedNorm == expectedRead) || typedNorm == expectedExpr
        quizVerdictFlow.value = ok
        revealAnswer()
    }

    // ---------- Sentence Builder (Jumble) actions ----------

    fun tapAvailableSentenceTile(tile: Pair<Int, String>) {
        if (sentenceVerdictFlow.value != null) return
        builtTilesFlow.value = builtTilesFlow.value + tile
    }

    fun removeBuiltSentenceTile(tile: Pair<Int, String>) {
        if (sentenceVerdictFlow.value != null) return
        builtTilesFlow.value = builtTilesFlow.value.filterNot { it.first == tile.first }
    }

    fun checkSentenceBuilder() {
        val ordered = extrasFlow.value.sentenceTokensOrdered
        if (ordered.isEmpty()) return
        val userJoined = builtTilesFlow.value.joinToString("") { it.second }
        val targetJoined = ordered.joinToString("")
        val ok = userJoined == targetJoined
        sentenceVerdictFlow.value = ok
        audioEngine.speak(targetJoined)
        revealAnswer()
    }

    // ---------- Writing, Blacklist & Custom Notes ----------

    fun onWritingStrokeEvaluated(matched: Boolean) {
        if (!matched) return
        val state = uiState.value
        val total = state.writingStrokeData?.strokeCount ?: return
        val next = writingStrokesDone.value + 1
        if (next >= total) {
            val nextChar = state.writingCharIndex + 1
            if (nextChar < state.writingStrokeList.size) {
                writingCharIndexFlow.value = nextChar
                writingStrokesDone.value = 0
            } else {
                writingStrokesDone.value = next
                revealAnswer()
            }
        } else {
            writingStrokesDone.value = next
        }
    }

    fun blacklistCurrentCard() {
        val current = uiState.value.queue.firstOrNull() ?: return
        answerVisible.value = false
        resetInteractiveState()
        lastUndoAction.value = SrsUndoAction.Blacklist(current.knowledge)
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.blacklistKnowledge(current.knowledge)
            tickFlow.value = System.currentTimeMillis()
        }
    }

    fun saveCardNote(entityId: String, mnemonic: String) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.saveUserNote("card::$entityId", mnemonic)
        }
    }

    fun speakCurrentCard(item: ReviewQueueItem) {
        if (item.knowledge.entityType == EntityType.GRAMMAR) {
            val extras = extrasFlow.value.takeIf { it.entityId == item.card.entityId }
            val sentenceToSpeak = item.card.sentenceJp.ifBlank {
                extras?.grammarCloze?.let { "${it.beforeBlank}${it.acceptedAnswers.first()}${it.afterBlank}" }
                    ?: extras?.grammarPoint?.examples?.firstOrNull()?.jp
                    ?: item.card.expression
            }
            audioEngine.speak(
                text = sentenceToSpeak,
                reading = "",
                audioFilePath = item.card.audioPath,
            )
            return
        }
        // Speak the word itself (not a long dialogue asset); mined file clips still play if present.
        val wordClipPath = item.card.audioPath?.takeUnless { it.startsWith("asset:") }
        audioEngine.speak(
            text = item.card.expression,
            reading = item.card.reading,
            audioFilePath = wordClipPath,
        )
    }

    fun speakCardSentence(item: ReviewQueueItem, sentenceJp: String) {
        if (sentenceJp.isBlank()) return
        val matchedAudioPath = if (sentenceJp == item.card.sentenceJp) item.card.audioPath else null
        audioEngine.speak(
            text = sentenceJp,
            reading = "",
            audioFilePath = matchedAudioPath,
        )
    }

    fun revealAnswer() {
        answerVisible.value = true
        val current = uiState.value.queue.firstOrNull()
        if (current != null && uiState.value.autoPlayAudio) {
            speakCurrentCard(current)
        }
    }

    @Volatile
    private var isSubmittingReview: Boolean = false

    fun submitRating(rating: ReviewRating) {
        if (isSubmittingReview) return
        val current = uiState.value.queue.firstOrNull() ?: return
        isSubmittingReview = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val prefs = prefsRepository.preferences.first()
                val result = knowledgeRepository.submitReview(
                    item = current.knowledge,
                    rating = rating,
                    nowMs = System.currentTimeMillis(),
                    desiredRetention = prefs.desiredRetention,
                    ghostMode = prefs.ghostReviewMode,
                ) ?: return@launch
                lastUndoAction.value = SrsUndoAction.Review(result.undoToken)
                answerVisible.value = false
                resetInteractiveState()
                tickFlow.value = System.currentTimeMillis()
            } finally {
                isSubmittingReview = false
            }
        }
    }

    fun undoLastRating() {
        val action = lastUndoAction.value ?: return
        lastUndoAction.value = null
        answerVisible.value = false
        resetInteractiveState()
        viewModelScope.launch(Dispatchers.IO) {
            when (action) {
                is SrsUndoAction.Review -> knowledgeRepository.undoReview(action.token)
                is SrsUndoAction.Blacklist -> knowledgeRepository.restoreKnowledgeState(action.previous)
            }
            tickFlow.value = System.currentTimeMillis()
        }
    }

    fun loadJlptStarterDeck(jlptLevel: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepository.preferences.first()
            val existingKeys = knowledgeRepository.allKnowledge.first()
                .filter { it.entityType == EntityType.LEXEME }
                .map { it.entityId }
                .toSet()
            val freshPool = dictionaryRepository.loadJlptStarterLexemes(jlptLevel, limit = 250)
                .filter { it.knowledgeKey !in existingKeys }
                .take(prefs.dailyNewCardLimit)
            if (freshPool.isEmpty()) {
                statusMessageFlow.value = "Все слова стартового набора JLPT N$jlptLevel уже добавлены в график."
            } else {
                val added = knowledgeRepository.queueLexemesBatch(
                    lexemes = freshPool,
                    mediaId = "jlpt_n$jlptLevel",
                    bottomUpKanji = prefs.jpdbBottomUpKanji,
                )
                statusMessageFlow.value = "Загружено новых слов JLPT N$jlptLevel: $added"
            }
            tickFlow.value = System.currentTimeMillis()
        }
    }

    fun refreshQueue() {
        tickFlow.value = System.currentTimeMillis()
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.stop()
    }
}
