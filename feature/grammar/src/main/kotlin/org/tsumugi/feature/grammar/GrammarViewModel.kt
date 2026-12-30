package org.tsumugi.feature.grammar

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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.N5CourseRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.nlp.GrammarComparisonCatalog
import org.tsumugi.core.nlp.N3BridgeCourse
import org.tsumugi.core.nlp.KanaUtils
import org.tsumugi.core.nlp.LessonCurriculumCatalog
import org.tsumugi.core.nlp.RussianGovernmentCatalog
import javax.inject.Inject

data class LinkedCourseLesson(
    val lessonId: String,
    val number: Int,
    val jlpt: Int,
    val titleRu: String,
    val badgeRu: String,
    val badgeEn: String,
    val ctaRu: String,
    val ctaEn: String,
    val theorySlides: List<LessonCurriculumCatalog.TheorySlide> = emptyList(),
)

enum class GrammarSubMode {
    GUIDE,
    BUNPRO_FILL,
    COMPARISONS,
    GOVERNMENT,
    CONTEXT_QUIZ,
}

data class GrammarQuizQuestion(
    val target: GrammarPoint,
    val sentenceJp: String,
    val translationEn: String,
    val translationRu: String,
    val options: List<GrammarPoint>,
    val selectedId: String? = null,
)

@androidx.compose.runtime.Stable
data class FillBlankState(
    val index: Int = 0,
    val question: GrammarComparisonCatalog.FillBlankQuestion = GrammarComparisonCatalog.fillBlankDrills.first(),
    val inputText: String = "",
    val evaluation: GrammarComparisonCatalog.FillEvaluation? = null,
    val streak: Int = 0,
    val totalCorrect: Int = 0,
)

@Immutable
data class GrammarUiState(
    val subMode: GrammarSubMode = GrammarSubMode.GUIDE,
    val jlptFilter: Int = 0, // 0 = All, 5..1
    val searchQuery: String = "",
    val allPoints: List<GrammarPoint> = emptyList(),
    val filteredPoints: List<GrammarPoint> = emptyList(),
    val filteredComparisons: List<GrammarComparisonCatalog.ComparisonGroup> = GrammarComparisonCatalog.comparisons,
    val filteredGovernment: List<RussianGovernmentCatalog.GovernmentEntry> = RussianGovernmentCatalog.entries,
    val statusMap: Map<String, KnowledgeStatus> = emptyMap(),
    val grammarLessonLinks: Map<String, LinkedCourseLesson> = emptyMap(),
    val expandedId: String? = null,
    val quizQuestion: GrammarQuizQuestion? = null,
    val quizCorrectStreak: Int = 0,
    val fillState: FillBlankState = FillBlankState(),
    val fillBankSize: Int = GrammarComparisonCatalog.fillBlankDrills.size,
)

@HiltViewModel
class GrammarViewModel @Inject constructor(
    private val dictionaryRepository: CoreDictionaryRepository,
    private val n5CourseRepository: N5CourseRepository,
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val prefsRepository: org.tsumugi.core.knowledge.UserPreferencesRepository,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val subModeFlow = MutableStateFlow(GrammarSubMode.GUIDE)
    private val allPointsFlow = MutableStateFlow<List<GrammarPoint>>(emptyList())
    private val fullFillBankFlow = MutableStateFlow(GrammarComparisonCatalog.fillBlankDrills)
    private val grammarLessonLinksFlow = MutableStateFlow<Map<String, LinkedCourseLesson>>(emptyMap())
    private val jlptFilterFlow = MutableStateFlow(0)
    private val searchQueryFlow = MutableStateFlow("")
    private val expandedIdFlow = MutableStateFlow<String?>(null)
    private val quizFlow = MutableStateFlow<GrammarQuizQuestion?>(null)
    private val streakFlow = MutableStateFlow(0)
    private val fillStateFlow = MutableStateFlow(FillBlankState())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = dictionaryRepository.loadAllGrammarPoints()
            allPointsFlow.value = loaded
            fullFillBankFlow.value = GrammarComparisonCatalog.buildFullFillBlankBank(loaded)

            val courseLessons = n5CourseRepository.loadAllLessons() + n5CourseRepository.loadAllN4Lessons()
            val linkMap = buildMap<String, LinkedCourseLesson> {
                courseLessons.forEach { lesson ->
                    val slides = lesson.theorySlides.map { s ->
                        LessonCurriculumCatalog.TheorySlide(
                            headingRu = s.headingRu,
                            bodyRu = s.bodyRu,
                            formulaBox = s.formulaBox,
                            examples = s.examples.map { e ->
                                LessonCurriculumCatalog.LessonExample(e.jp, e.reading, e.literalRu, e.naturalRu)
                            },
                            commonMistakeRu = s.commonMistakeRu,
                        )
                    }
                    val link = LinkedCourseLesson(
                        lessonId = lesson.id,
                        number = lesson.number,
                        jlpt = lesson.jlpt,
                        titleRu = lesson.titleRu,
                        badgeRu = "N${lesson.jlpt} · Урок ${lesson.number}",
                        badgeEn = "N${lesson.jlpt} · L${lesson.number}",
                        ctaRu = "Пройти N${lesson.jlpt} Урок ${lesson.number} · ${lesson.titleRu}",
                        ctaEn = "Open N${lesson.jlpt} Lesson ${lesson.number}",
                        theorySlides = slides,
                    )
                    lesson.grammarIds.forEach { gid ->
                        putIfAbsent(gid, link)
                    }
                }
                val index = loaded.associateBy { it.id }
                N3BridgeCourse.units.forEach { unit ->
                    val link = LinkedCourseLesson(
                        lessonId = unit.id, number = unit.number, jlpt = 3, titleRu = unit.titleRu,
                        badgeRu = "N3 · Занятие ${unit.number}", badgeEn = "N3 · Lesson ${unit.number}",
                        ctaRu = "Перейти к занятию · ${unit.titleRu}",
                        ctaEn = "Open N3 lesson ${unit.number}",
                        theorySlides = unit.ruleIds.mapNotNull { id ->
                            index[id]?.let { point ->
                                LessonCurriculumCatalog.TheorySlide(
                                    headingRu = point.titleJp, bodyRu = point.summaryRu, formulaBox = point.formation,
                                    examples = point.examples.map {
                                        LessonCurriculumCatalog.LessonExample(it.jp, it.reading, "", it.ru)
                                    },
                                )
                            }
                        },
                    )
                    unit.ruleIds.forEach { putIfAbsent(it, link) }
                }
            }
            grammarLessonLinksFlow.value = linkMap
        }
    }

    private data class FilterHeaderBundle(
        val mode: GrammarSubMode,
        val all: List<GrammarPoint>,
        val jlpt: Int,
        val query: String,
    )

    val uiState: StateFlow<GrammarUiState> = combine(
        combine(subModeFlow, allPointsFlow, jlptFilterFlow, searchQueryFlow) { m, a, j, q ->
            FilterHeaderBundle(m, a, j, q)
        },
        combine(knowledgeRepository.grammarStatusMap, grammarLessonLinksFlow) { st, links -> st to links },
        expandedIdFlow,
        combine(quizFlow, streakFlow) { q, s -> q to s },
        combine(fillStateFlow, fullFillBankFlow) { fs, bank -> fs to bank.size },
    ) { hdr, (statusMap, lessonLinks), expanded, (quiz, streak), (fill, bankSize) ->
        val q = hdr.query.trim().lowercase()
        val filtered = filterGrammarPointsPure(hdr.all, hdr.jlpt, hdr.query)
        val cmpByJlpt = if (hdr.jlpt == 0) {
            GrammarComparisonCatalog.comparisons
        } else {
            GrammarComparisonCatalog.comparisons.filter { it.jlpt == hdr.jlpt }.ifEmpty { GrammarComparisonCatalog.comparisons }
        }
        val filteredCmp = if (q.isEmpty()) {
            cmpByJlpt
        } else {
            cmpByJlpt.filter { grp ->
                grp.titleRu.lowercase().contains(q) ||
                    grp.titleEn.lowercase().contains(q) ||
                    grp.keywords.any { it.lowercase().contains(q) } ||
                    grp.items.any { it.pattern.lowercase().contains(q) || it.nuanceRu.lowercase().contains(q) }
            }
        }
        val govByJlpt = if (hdr.jlpt == 0) {
            RussianGovernmentCatalog.entries
        } else {
            RussianGovernmentCatalog.entries.filter { it.jlpt == hdr.jlpt }.ifEmpty { RussianGovernmentCatalog.entries }
        }
        val filteredGov = if (q.isEmpty()) {
            govByJlpt
        } else {
            govByJlpt.filter { e ->
                e.verbJp.lowercase().contains(q) ||
                    e.reading.lowercase().contains(q) ||
                    e.requiredParticle.contains(q) ||
                    e.russianTrap.lowercase().contains(q) ||
                    e.explanationRu.lowercase().contains(q) ||
                    e.exampleJp.lowercase().contains(q) ||
                    e.exampleRu.lowercase().contains(q)
            }
        }
        GrammarUiState(
            subMode = hdr.mode,
            jlptFilter = hdr.jlpt,
            searchQuery = hdr.query,
            allPoints = hdr.all,
            filteredPoints = filtered,
            filteredComparisons = filteredCmp,
            filteredGovernment = filteredGov,
            statusMap = statusMap,
            grammarLessonLinks = lessonLinks,
            expandedId = expanded,
            quizQuestion = quiz,
            quizCorrectStreak = streak,
            fillState = fill,
            fillBankSize = bankSize,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GrammarUiState())

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun selectSubMode(mode: GrammarSubMode) {
        subModeFlow.value = mode
        if (mode == GrammarSubMode.CONTEXT_QUIZ && quizFlow.value == null) {
            nextQuizQuestion()
        }
    }

    fun selectJlpt(level: Int) {
        jlptFilterFlow.value = level
        if (subModeFlow.value == GrammarSubMode.CONTEXT_QUIZ) nextQuizQuestion()
        if (subModeFlow.value == GrammarSubMode.BUNPRO_FILL) nextFillQuestion()
    }

    fun toggleExpand(id: String) {
        expandedIdFlow.value = if (expandedIdFlow.value == id) null else id
    }

    fun toggleKnown(point: GrammarPoint) {
        val current = uiState.value.statusMap[point.id] ?: KnowledgeStatus.NEW
        val next = if (current == KnowledgeStatus.KNOWN) KnowledgeStatus.NEW else KnowledgeStatus.KNOWN
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.markGrammarStatus(point, next)
        }
    }

    fun mineToFsrs(point: GrammarPoint) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.mineGrammarToFsrs(point)
        }
    }

    // ---------- Bunpro Fill-in-the-Blank active recall + Ghost Reviews ----------

    fun onFillInputChanged(raw: String) {
        val converted = KanaUtils.romajiToHiraganaLive(raw)
        fillStateFlow.value = fillStateFlow.value.copy(inputText = converted)
    }

    fun submitFillAnswer() {
        val cur = fillStateFlow.value
        if (cur.evaluation != null) {
            nextFillQuestion()
            return
        }
        if (cur.inputText.trim().isEmpty()) return

        val eval = GrammarComparisonCatalog.evaluateFillAnswer(cur.inputText, cur.question)
        fillStateFlow.value = cur.copy(
            evaluation = eval,
            streak = if (eval.isCorrect) cur.streak + 1 else 0,
            totalCorrect = cur.totalCorrect + if (eval.isCorrect) 1 else 0,
        )
        val fullSentence = "${cur.question.beforeBlank}${cur.question.acceptedAnswers.first()}${cur.question.afterBlank}"
        val matchedPoint = cur.question.sourceGrammarId?.let { gid ->
            allPointsFlow.value.firstOrNull { it.id == gid }
        } ?: allPointsFlow.value.firstOrNull { pt ->
            pt.jlpt == cur.question.jlpt && cur.question.acceptedAnswers.any { ans -> pt.titleJp.contains(ans) }
        }

        if (eval.isCorrect) {
            audioEngine.speak(fullSentence)
            viewModelScope.launch(Dispatchers.IO) {
                // Record exposure / mark grammar active in Knowledge Graph on correct recall
                if (matchedPoint != null && uiState.value.statusMap[matchedPoint.id] == null) {
                    knowledgeRepository.markGrammarStatus(matchedPoint, KnowledgeStatus.LEARNING)
                }
            }
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                val ghostMode = prefsRepository.preferences.first().ghostReviewMode
                knowledgeRepository.spawnGrammarGhostCard(
                    grammarId = matchedPoint?.id ?: "ghost_${cur.question.id}",
                    titleJp = matchedPoint?.titleJp ?: "${cur.question.grammarTitle}: 「${cur.question.acceptedAnswers.first()}」",
                    hintRu = cur.question.hintRu,
                    sentenceJp = fullSentence,
                    translationRu = cur.question.translationRu,
                    translationEn = cur.question.translationEn,
                    ghostMode = ghostMode,
                )
            }
        }
    }

    fun nextFillQuestion() {
        val jlpt = jlptFilterFlow.value
        val bank = fullFillBankFlow.value
        val drills = if (jlpt == 0) {
            bank
        } else {
            bank.filter { it.jlpt == jlpt }.ifEmpty { bank }
        }
        val curIdx = drills.indexOfFirst { it.id == fillStateFlow.value.question.id }
        val nextIdx = (curIdx + 1) % drills.size
        fillStateFlow.value = fillStateFlow.value.copy(
            index = nextIdx,
            question = drills[nextIdx],
            inputText = "",
            evaluation = null,
        )
    }

    // ---------- Classic Context Quiz (Cloze-Masked!) ----------

    fun startQuiz() {
        subModeFlow.value = GrammarSubMode.CONTEXT_QUIZ
        nextQuizQuestion()
    }

    fun exitQuiz() {
        subModeFlow.value = GrammarSubMode.GUIDE
        quizFlow.value = null
    }

    fun nextQuizQuestion() {
        val pool = uiState.value.filteredPoints.ifEmpty {
            GrammarComparisonCatalog.guideEntries(uiState.value.allPoints)
        }
        val (target, gap) = pool.shuffled().firstNotNullOfOrNull { point ->
            GrammarComparisonCatalog.buildFillBlankQuestion(point)?.let { point to it }
        } ?: return
        val maskedSentence = gap.beforeBlank + "＿＿＿" + gap.afterBlank
        val original = gap.beforeBlank + gap.acceptedAnswers.first() + gap.afterBlank
        val distractors = GrammarComparisonCatalog.guideEntries(uiState.value.allPoints)
            .filter { point ->
                point.id != target.id && point.titleJp != target.titleJp &&
                    (point.patternRegex.isBlank() ||
                        runCatching { !Regex(point.patternRegex).containsMatchIn(original) }.getOrDefault(false))
            }
            .shuffled().sortedBy { it.jlpt != target.jlpt }.distinctBy { it.titleJp }.take(3)
        if (distractors.size != 3) return

        quizFlow.value = GrammarQuizQuestion(
            target = target,
            sentenceJp = maskedSentence,
            translationEn = gap.translationEn,
            translationRu = gap.translationRu,
            options = (distractors + target).shuffled(),
            selectedId = null,
        )
    }

    fun answerQuiz(chosenId: String) {
        val q = quizFlow.value ?: return
        if (q.selectedId != null) return
        val correct = chosenId == q.target.id
        streakFlow.value = if (correct) streakFlow.value + 1 else 0
        quizFlow.value = q.copy(selectedId = chosenId)
    }
}

internal fun filterGrammarPointsPure(
    all: List<GrammarPoint>,
    jlptFilter: Int,
    query: String,
): List<GrammarPoint> {
    val byJlpt = GrammarComparisonCatalog.guideEntries(
        if (jlptFilter == 0) all else all.filter { it.jlpt == jlptFilter }
    )
    val q = query.trim().lowercase()
    if (q.isEmpty()) return byJlpt
    return byJlpt.filter { pt ->
        pt.titleJp.lowercase().contains(q) ||
            pt.formation.lowercase().contains(q) ||
            pt.category.lowercase().contains(q) ||
            pt.summaryRu.lowercase().contains(q) ||
            pt.summaryEn.lowercase().contains(q) ||
            pt.nuanceRu.lowercase().contains(q) ||
            pt.nuanceEn.lowercase().contains(q) ||
            pt.examples.any { ex ->
                ex.jp.lowercase().contains(q) || ex.ru.lowercase().contains(q)
            }
    }
}
