package org.tsumugi.feature.kanji

import androidx.compose.runtime.Immutable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.designsystem.PracticeGuideMode
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.KanjiBrowseFilter
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.KanjiEntry
import org.tsumugi.core.model.KanjiStrokeData
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.nlp.KanaUtils
import javax.inject.Inject

@androidx.compose.runtime.Stable
data class KanjiPracticeState(
    val entry: KanjiEntry,
    val strokeData: KanjiStrokeData?,
    val relatedWords: List<Lexeme>,
    val dependentKanji: List<KanjiEntry> = emptyList(),
    val phoneticFamily: org.tsumugi.core.nlp.KeiseiPhoneticEngine.PhoneticFamily? = null,
    val confusableGroups: List<org.tsumugi.core.nlp.KanjiConfusableCatalog.ConfusableGroup> = emptyList(),
    val guideMode: PracticeGuideMode = PracticeGuideMode.GUIDED,
    val completedStrokes: Int = 0,
    val animateCounter: Int = 1,
    val feedbackText: String? = null,
)

@Immutable
data class KanjiStudioUiState(
    val selectedFilter: KanjiBrowseFilter = KanjiBrowseFilter.JLPT_N5,
    val searchQuery: String = "",
    val items: List<KanjiEntry> = emptyList(),
    val masteredMap: Map<String, KnowledgeStatus> = emptyMap(),
    val readMasteredMap: Map<String, KnowledgeStatus> = emptyMap(),
    val activePractice: KanjiPracticeState? = null,
    val selectedRadicals: Set<String> = emptySet(),
    val userNotes: Map<String, org.tsumugi.core.model.UserNote> = emptyMap(),
    val srsFeedback: String? = null,
)

@HiltViewModel
class KanjiStudioViewModel @Inject constructor(
    private val dictionaryRepository: CoreDictionaryRepository,
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val prefsRepository: UserPreferencesRepository,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(KanjiBrowseFilter.JLPT_N5)
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedRadicals = MutableStateFlow<Set<String>>(emptySet())
    private val activePractice = MutableStateFlow<KanjiPracticeState?>(null)
    private val srsFeedbackFlow = MutableStateFlow<String?>(null)

    private data class QuerySpec(
        val filter: KanjiBrowseFilter,
        val query: String,
        val rads: Set<String>,
        val media: List<org.tsumugi.core.model.MediaItem>,
    )

    private val itemsFlow = combine(
        selectedFilter,
        searchQueryFlow,
        selectedRadicals,
        knowledgeRepository.mediaItems,
    ) { filter, query, rads, media ->
        QuerySpec(filter, query, rads, media)
    }.flatMapLatest { (filter, query, rads, media) ->
        flow {
            if (query.isNotBlank()) {
                emit(dictionaryRepository.searchKanji(query, limit = 140))
                return@flow
            }
            if (rads.isNotEmpty()) {
                emit(dictionaryRepository.searchKanjiByRadicals(rads, limit = 160))
                return@flow
            }
            val customLiterals = if (filter == KanjiBrowseFilter.FROM_MY_BOOKS) {
                val freq = HashMap<String, Int>()
                for (m in media) {
                    for (ch in m.content) {
                        if (KanaUtils.isKanji(ch) && ch != '々') {
                            val s = ch.toString()
                            freq[s] = (freq[s] ?: 0) + 1
                        }
                    }
                }
                freq.entries.sortedByDescending { it.value }.map { it.key }
            } else {
                emptyList()
            }
            emit(dictionaryRepository.browseKanji(filter, customLiterals))
        }
    }.flowOn(Dispatchers.IO)

    val uiState: StateFlow<KanjiStudioUiState> = combine(
        combine(selectedFilter, searchQueryFlow, selectedRadicals) { f, q, r -> Triple(f, q, r) },
        itemsFlow,
        combine(knowledgeRepository.kanjiWriteStatusMap, knowledgeRepository.kanjiReadStatusMap) { w, r -> w to r },
        activePractice,
        combine(knowledgeRepository.userNotesMap, srsFeedbackFlow) { n, fb -> n to fb },
    ) { (filter, query, rads), items, (writeMap, readMap), practice, (notes, fb) ->
        KanjiStudioUiState(
            selectedFilter = filter,
            searchQuery = query,
            items = items,
            masteredMap = writeMap,
            readMasteredMap = readMap,
            activePractice = practice,
            selectedRadicals = rads,
            userNotes = notes,
            srsFeedback = fb,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), KanjiStudioUiState())

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
        if (query.isNotBlank() && selectedRadicals.value.isNotEmpty()) {
            selectedRadicals.value = emptySet()
        }
    }

    fun selectFilter(filter: KanjiBrowseFilter) {
        searchQueryFlow.value = ""
        selectedRadicals.value = emptySet()
        selectedFilter.value = filter
    }

    fun toggleRadical(radical: String) {
        searchQueryFlow.value = ""
        val cur = selectedRadicals.value.toMutableSet()
        if (radical in cur) cur.remove(radical) else if (cur.size < 3) cur.add(radical)
        selectedRadicals.value = cur
    }

    fun clearRadicals() {
        selectedRadicals.value = emptySet()
    }

    fun saveCustomMnemonic(literal: String, mnemonic: String, note: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.saveUserNote("kanji::$literal", mnemonic, note)
        }
    }

    private var openPracticeJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var practiceGeneration: Long = 0L

    fun openPractice(literal: String) {
        srsFeedbackFlow.value = null
        openPracticeJob?.cancel()
        val myGen = ++practiceGeneration
        openPracticeJob = viewModelScope.launch(Dispatchers.IO) {
            val entry = dictionaryRepository.lookupKanji(listOf(literal)).firstOrNull()
                ?: KanjiEntry(
                    literal = literal,
                    strokes = dictionaryRepository.getKanjiStrokes(literal)?.strokeCount ?: 0,
                    grade = 0,
                    jlpt = 5,
                    freq = 0,
                    onyomi = emptyList(),
                    kunyomi = listOf(KanaUtils.katakanaToHiragana(literal)),
                    meaningsEn = "Character",
                    meaningsRu = "Символ",
                    radicals = emptyList(),
                )
            val strokeData = dictionaryRepository.getKanjiStrokes(literal)
            val isKanji = KanaUtils.containsKanji(literal)
            val words = if (isKanji) {
                dictionaryRepository.getWordsContainingKanji(literal, limit = 8)
            } else {
                emptyList()
            }
            val dependents = if (isKanji) {
                dictionaryRepository.getKanjiUsingComponent(literal, limit = 12)
            } else {
                emptyList()
            }
            val confusables = if (isKanji) {
                org.tsumugi.core.nlp.KanjiConfusableCatalog.groupsFor(literal)
            } else {
                emptyList()
            }
            val phoneticFamily = if (isKanji) {
                val components = org.tsumugi.core.nlp.KeiseiPhoneticEngine.candidatePhoneticComponents(entry).take(5)
                val byComp = LinkedHashMap<String, List<KanjiEntry>>()
                for (comp in components) {
                    val baseSelf = dictionaryRepository.lookupKanji(listOf(comp))
                    val derived = dictionaryRepository.getKanjiUsingComponent(comp, limit = 36)
                    byComp[comp] = (baseSelf + derived).distinctBy { it.literal }
                }
                org.tsumugi.core.nlp.KeiseiPhoneticEngine.buildBestFamily(entry, byComp, maxMembers = 6)
            } else {
                null
            }
            if (practiceGeneration != myGen) return@launch
            activePractice.value = KanjiPracticeState(
                entry = entry,
                strokeData = strokeData,
                relatedWords = words,
                dependentKanji = dependents,
                phoneticFamily = phoneticFamily,
                confusableGroups = confusables,
                guideMode = PracticeGuideMode.GUIDED,
                completedStrokes = 0,
                animateCounter = 1,
                feedbackText = null,
            )
        }
    }

    fun closePractice() {
        practiceGeneration++
        openPracticeJob?.cancel()
        openPracticeJob = null
        activePractice.value = null
        srsFeedbackFlow.value = null
    }

    fun replayAnimation() {
        activePractice.value = activePractice.value?.let {
            it.copy(animateCounter = it.animateCounter + 1, feedbackText = null)
        }
    }

    fun resetDrawing() {
        activePractice.value = activePractice.value?.copy(completedStrokes = 0, feedbackText = null)
    }

    fun setGuideMode(mode: PracticeGuideMode) {
        activePractice.value = activePractice.value?.copy(
            guideMode = mode,
            completedStrokes = 0,
            feedbackText = null,
        )
    }

    fun onStrokeEvaluated(matched: Boolean, wrongDirection: Boolean, isRu: Boolean) {
        val cur = activePractice.value ?: return
        val total = cur.strokeData?.strokeCount ?: return
        if (total <= 0 || cur.completedStrokes >= total) return
        if (matched) {
            val next = (cur.completedStrokes + 1).coerceAtMost(total)
            val done = next >= total
            activePractice.value = cur.copy(
                completedStrokes = next,
                feedbackText = if (done) {
                    if (isRu) "Идеально! Все $total черт освоены ✓" else "Mastered! All $total strokes complete ✓"
                } else {
                    if (isRu) "Отлично · черта $next / $total" else "Nice · stroke $next / $total"
                },
            )
            if (done) {
                viewModelScope.launch(Dispatchers.IO) {
                    knowledgeRepository.markKanjiWriteStatus(
                        literal = cur.entry.literal,
                        reading = cur.entry.kunyomi.firstOrNull() ?: cur.entry.onyomi.firstOrNull().orEmpty(),
                        status = KnowledgeStatus.KNOWN,
                    )
                }
            }
        } else {
            activePractice.value = cur.copy(
                feedbackText = when {
                    wrongDirection -> if (isRu) "Попробуйте провести черту в обратном направлении" else "Try drawing this stroke in the opposite direction"
                    else -> if (isRu) "Почти! Следуйте красной точке начала черты" else "Almost! Follow the vermilion start dot"
                },
            )
        }
    }

    fun queueKanjiToFsrs(
        entry: KanjiEntry,
        includeRead: Boolean = true,
        includeWrite: Boolean = true,
        isRu: Boolean = true,
    ) {
        val anchor = activePractice.value?.relatedWords?.firstOrNull()?.let { w ->
            "${w.expression}（${w.reading}）"
        }.orEmpty()
        viewModelScope.launch(Dispatchers.IO) {
            val count = knowledgeRepository.mineKanjiToFsrs(
                entry = entry,
                includeRead = includeRead,
                includeWrite = includeWrite,
                anchorSentence = anchor,
            )
            srsFeedbackFlow.value = when {
                includeRead && includeWrite -> if (isRu) "«${entry.literal}» добавлен в FSRS: Чтение + Пропись ($count)" else "「${entry.literal}」 queued to FSRS: Read + Write"
                includeRead -> if (isRu) "«${entry.literal}» добавлен в FSRS: Чтение" else "「${entry.literal}」 queued to FSRS: Read"
                else -> if (isRu) "«${entry.literal}» добавлен в FSRS: Пропись" else "「${entry.literal}」 queued to FSRS: Write"
            }
        }
    }

    fun toggleReadMastered(entry: KanjiEntry) {
        val current = uiState.value.readMasteredMap[entry.literal] ?: KnowledgeStatus.NEW
        val next = if (current == KnowledgeStatus.KNOWN) KnowledgeStatus.NEW else KnowledgeStatus.KNOWN
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.markKanjiReadStatus(
                literal = entry.literal,
                reading = entry.kunyomi.firstOrNull() ?: entry.onyomi.firstOrNull().orEmpty(),
                status = next,
            )
        }
    }

    fun mineWord(lexeme: Lexeme) {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepository.preferences.first()
            knowledgeRepository.mineCardToFsrs(lexeme, bottomUpKanji = prefs.jpdbBottomUpKanji)
            srsFeedbackFlow.value = "«${lexeme.expression}» добавлено в FSRS ✓"
        }
    }

    fun toggleMastered(entry: KanjiEntry) {
        val current = uiState.value.masteredMap[entry.literal] ?: KnowledgeStatus.NEW
        val next = if (current == KnowledgeStatus.KNOWN) KnowledgeStatus.NEW else KnowledgeStatus.KNOWN
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.markKanjiWriteStatus(
                literal = entry.literal,
                reading = entry.kunyomi.firstOrNull() ?: entry.onyomi.firstOrNull().orEmpty(),
                status = next,
            )
        }
    }
}
