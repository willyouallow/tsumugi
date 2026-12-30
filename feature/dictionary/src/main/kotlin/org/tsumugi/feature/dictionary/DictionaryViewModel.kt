package org.tsumugi.feature.dictionary

import androidx.compose.runtime.Immutable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.DictionaryHit
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.ExampleSentence
import org.tsumugi.core.model.KanjiEntry
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.nlp.HandwritingMatch
import org.tsumugi.core.nlp.KanaUtils
import org.tsumugi.core.nlp.KanjiStrokeEngine
import org.tsumugi.core.nlp.Point2D
import javax.inject.Inject

@Immutable
data class DictionaryUiState(
    val query: String = "",
    val hits: List<DictionaryHit> = emptyList(),
    val kanjiCards: List<KanjiEntry> = emptyList(),
    val statusMap: Map<String, KnowledgeStatus> = emptyMap(),
    val examplesByExpression: Map<String, List<org.tsumugi.core.nlp.RankedExampleSentence>> = emptyMap(),
    val showHandwritingPad: Boolean = false,
    val drawnStrokes: List<List<Point2D>> = emptyList(),
    val handwritingMatches: List<HandwritingMatch> = emptyList(),
    val strokeFilter: Int? = null,
    val strokeFilterKanji: List<KanjiEntry> = emptyList(),
    val pitchColorEnabled: Boolean = false,
)

@HiltViewModel
class DictionaryViewModel @Inject constructor(
    private val dictionaryRepository: CoreDictionaryRepository,
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val prefsRepository: UserPreferencesRepository,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val showHandwriting = MutableStateFlow(false)
    private val drawnStrokes = MutableStateFlow<List<List<Point2D>>>(emptyList())
    private val handwritingMatches = MutableStateFlow<List<HandwritingMatch>>(emptyList())
    private var lastHandwritingCanvasSize: Float = 300f
    private val strokeFilter = MutableStateFlow<Int?>(null)
    private val strokeFilterKanji = MutableStateFlow<List<KanjiEntry>>(emptyList())
    private val examplesCache = MutableStateFlow<Map<String, List<org.tsumugi.core.nlp.RankedExampleSentence>>>(emptyMap())
    private var preloadExamplesJob: kotlinx.coroutines.Job? = null

    private val searchResultsFlow = queryFlow
        .debounce(110L)
        .mapLatest { q ->
            if (q.isBlank()) {
                preloadExamplesJob?.cancel()
                emptyList<DictionaryHit>() to emptyList<KanjiEntry>()
            } else {
                val hits = dictionaryRepository.search(q)
                val kanjiList = dictionaryRepository.lookupKanji(extractLookupKanji(q, hits))
                // Return dictionary hits immediately; rank i+1 Tatoeba examples asynchronously so typing stays instant!
                preloadTopExamplesAsync(hits.take(2))
                hits to kanjiList
            }
        }

    private fun preloadTopExamplesAsync(topHits: List<DictionaryHit>) {
        preloadExamplesJob?.cancel()
        if (topHits.isEmpty()) return
        preloadExamplesJob = viewModelScope.launch(Dispatchers.IO) {
            val knownKeys = knowledgeRepository.lexemeStatusMap.first()
                .filterValues { it == KnowledgeStatus.KNOWN || it == KnowledgeStatus.IGNORED }
                .keys
            val loaded = mutableMapOf<String, List<org.tsumugi.core.nlp.RankedExampleSentence>>()
            topHits.forEach { hit ->
                val cacheKey = hit.lexeme.knowledgeKey
                if (!examplesCache.value.containsKey(cacheKey)) {
                    val ex = dictionaryRepository.getRankedExamplesForWord(
                        expression = hit.lexeme.expression,
                        reading = hit.lexeme.reading,
                        knownKeys = knownKeys,
                        limit = 3,
                        candidateLimit = 18,
                    )
                    if (ex.isNotEmpty()) loaded[cacheKey] = ex
                }
            }
            if (loaded.isNotEmpty()) {
                examplesCache.update { it + loaded }
            }
        }
    }

    val uiState: StateFlow<DictionaryUiState> = combine(
        queryFlow,
        searchResultsFlow,
        combine(knowledgeRepository.lexemeStatusMap, examplesCache) { s, e -> s to e },
        combine(showHandwriting, drawnStrokes, handwritingMatches) { a, b, c -> Triple(a, b, c) },
        combine(strokeFilter, strokeFilterKanji, prefsRepository.preferences) { f, list, p -> Triple(f, list, p.pitchColorEnabled) },
    ) { q, (hits, kanji), (statusMap, examples), (showPad, strokes, hwMatches), (sFilter, sKanji, pitchColor) ->
        DictionaryUiState(
            query = q,
            hits = hits,
            kanjiCards = kanji,
            statusMap = statusMap,
            examplesByExpression = examples,
            showHandwritingPad = showPad,
            drawnStrokes = strokes,
            handwritingMatches = hwMatches,
            strokeFilter = sFilter,
            strokeFilterKanji = sKanji,
            pitchColorEnabled = pitchColor,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DictionaryUiState())

    fun onQueryChange(newQuery: String) {
        queryFlow.value = newQuery
    }

    fun loadExamplesFor(lexeme: Lexeme) {
        val cacheKey = lexeme.knowledgeKey
        if (examplesCache.value.containsKey(cacheKey)) return
        viewModelScope.launch(Dispatchers.IO) {
            val knownKeys = knowledgeRepository.lexemeStatusMap.first()
                .filterValues { it == KnowledgeStatus.KNOWN || it == KnowledgeStatus.IGNORED }
                .keys
            val ex = dictionaryRepository.getRankedExamplesForWord(
                expression = lexeme.expression,
                reading = lexeme.reading,
                knownKeys = knownKeys,
                limit = 4,
                candidateLimit = 24,
            )
            examplesCache.update { it + (cacheKey to ex) }
        }
    }

    fun appendCharacterToQuery(ch: String) {
        queryFlow.value = queryFlow.value + ch
        clearHandwriting()
    }

    fun toggleHandwritingPad() {
        showHandwriting.value = !showHandwriting.value
        if (showHandwriting.value) strokeFilter.value = null
    }

    private var handwritingJob: kotlinx.coroutines.Job? = null
    private var strokeFilterJob: kotlinx.coroutines.Job? = null

    fun onHandwritingStrokeAdded(points: List<Point2D>, canvasSize: Float) {
        if (canvasSize > 0f) lastHandwritingCanvasSize = canvasSize
        val next = drawnStrokes.value + listOf(points)
        drawnStrokes.value = next
        handwritingJob?.cancel()
        handwritingJob = viewModelScope.launch(Dispatchers.Default) {
            val candidates = dictionaryRepository.loadHandwritingCandidates(next.size)
            handwritingMatches.value = KanjiStrokeEngine.recognizeCharacter(
                userStrokes = next,
                canvasSize = lastHandwritingCanvasSize,
                candidates = candidates,
                limit = 12,
            )
        }
    }

    fun undoHandwritingStroke(canvasSize: Float = lastHandwritingCanvasSize) {
        val cur = drawnStrokes.value
        if (cur.isEmpty()) return
        val next = cur.dropLast(1)
        drawnStrokes.value = next
        handwritingJob?.cancel()
        if (next.isEmpty()) {
            handwritingMatches.value = emptyList()
        } else {
            val effectiveSize = if (canvasSize > 0f) canvasSize else lastHandwritingCanvasSize
            handwritingJob = viewModelScope.launch(Dispatchers.Default) {
                val candidates = dictionaryRepository.loadHandwritingCandidates(next.size)
                handwritingMatches.value = KanjiStrokeEngine.recognizeCharacter(next, effectiveSize, candidates, limit = 12)
            }
        }
    }

    fun clearHandwriting() {
        handwritingJob?.cancel()
        drawnStrokes.value = emptyList()
        handwritingMatches.value = emptyList()
    }

    fun selectStrokeFilter(count: Int?) {
        val next = if (strokeFilter.value == count) null else count
        strokeFilter.value = next
        strokeFilterJob?.cancel()
        if (next == null) {
            strokeFilterKanji.value = emptyList()
            return
        }
        strokeFilterJob = viewModelScope.launch(Dispatchers.IO) {
            strokeFilterKanji.value = dictionaryRepository.lookupKanjiByStrokes(next)
        }
    }

    fun mineToFsrs(lexeme: Lexeme, exampleJp: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            val bottomUp = prefsRepository.preferences.first().jpdbBottomUpKanji
            knowledgeRepository.mineCardToFsrs(
                lexeme = lexeme,
                sentenceJp = exampleJp,
                bottomUpKanji = bottomUp,
            )
        }
    }

    fun toggleKnown(lexeme: Lexeme) {
        val current = uiState.value.statusMap[lexeme.knowledgeKey] ?: KnowledgeStatus.NEW
        val next = if (current == KnowledgeStatus.KNOWN) KnowledgeStatus.NEW else KnowledgeStatus.KNOWN
        val visibleTopHits = uiState.value.hits.take(2)
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.markLexemeStatus(lexeme, next)
            // Invalidate cached i+1 rankings and immediately re-score visible top hits
            preloadExamplesJob?.cancel()
            examplesCache.value = emptyMap()
            if (visibleTopHits.isNotEmpty()) {
                preloadTopExamplesAsync(visibleTopHits)
            }
        }
    }
}

internal fun extractLookupKanji(
    query: String,
    hits: List<DictionaryHit>,
    maxKanji: Int = 10,
): List<String> =
    (KanaUtils.extractUniqueKanji(query) +
        hits.take(3).flatMap { KanaUtils.extractUniqueKanji(it.lexeme.expression) })
        .distinct()
        .take(maxKanji)
