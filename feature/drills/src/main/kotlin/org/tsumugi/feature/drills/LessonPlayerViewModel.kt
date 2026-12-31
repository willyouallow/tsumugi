package org.tsumugi.feature.drills

import androidx.compose.runtime.Immutable

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.N5CourseRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KanjiEntry
import org.tsumugi.core.model.KanjiStrokeData
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.N5CheckpointAsset
import org.tsumugi.core.model.N5CourseLesson
import org.tsumugi.core.nlp.KanaCurriculum
import org.tsumugi.core.nlp.KanaUtils
import org.tsumugi.core.nlp.KanjiConfusableCatalog
import org.tsumugi.core.nlp.KuromojiMorphologicalEngine
import org.tsumugi.core.nlp.LessonCurriculumCatalog
import org.tsumugi.core.nlp.N3BridgeCourse
import org.tsumugi.core.nlp.LessonCurriculumCatalog.DialogueLine
import org.tsumugi.core.nlp.LessonCurriculumCatalog.ExerciseKind
import org.tsumugi.core.nlp.LessonCurriculumCatalog.LessonExample
import org.tsumugi.core.nlp.LessonCurriculumCatalog.StructuredLesson
import org.tsumugi.core.nlp.LessonCurriculumCatalog.TheorySlide
import org.tsumugi.core.nlp.LessonDrillBuilder
import org.tsumugi.core.nlp.LessonDrillBuilder.BuiltExercise
import javax.inject.Inject
import kotlin.random.Random

/** Unified representation of JSON N5 lessons, JSON Module Checkpoints, and legacy v3 lessons. */
data class ActiveLessonModel(
    val id: String,
    val number: Int,
    val stage: String,
    val estimatedMinutes: Int,
    val titleRu: String,
    val titleJp: String,
    val subtitleRu: String,
    val canDoRu: String = "",
    val theorySlides: List<TheorySlide> = emptyList(),
    val dialogue: List<DialogueLine> = emptyList(),
    val vocabWords: List<String> = emptyList(),
    val kanjiChars: List<String> = emptyList(),
    val grammarIds: List<String> = emptyList(),
    val linkedStoryId: String = "",
    val passThresholdPercent: Int = LessonDrillBuilder.PASS_THRESHOLD_PERCENT,
    val isCheckpoint: Boolean = false,
    val isJsonN5: Boolean = false,
)

sealed interface LessonStep {
    data class Theory(val slideIndex: Int, val slide: TheorySlide) : LessonStep
    data object Dialogue : LessonStep
    data object VocabAndKanji : LessonStep
    data class Exercise(
        val stepKey: String,
        val exerciseIndex: Int,
        val exercise: BuiltExercise,
        val isRetry: Boolean = false,
    ) : LessonStep
    data object Summary : LessonStep
}

data class SavedExerciseAnswer(
    val isCorrect: Boolean,
    val selectedOptionIndex: Int? = null,
    val fillInput: String = "",
    val builtTiles: List<Pair<Int, String>> = emptyList(),
)

data class ShuffledChoice(
    val options: List<String>,
    val correctIndex: Int,
)

data class DialogueTokenChip(
    val surface: String,
    val reading: String,
    val lookupKey: String,
    val isWord: Boolean,
)

data class InspectedDialogueWord(
    val lexeme: Lexeme,
    val status: KnowledgeStatus,
)

data class InspectedLessonKanji(
    val entry: KanjiEntry,
    val strokeData: KanjiStrokeData?,
    val sampleWords: List<Lexeme>,
    val confusableGroups: List<KanjiConfusableCatalog.ConfusableGroup>,
    val isKnown: Boolean,
    val minedToFsrs: Boolean = false,
)

@Immutable
data class LessonPlayerUiState(
    val isLoading: Boolean = true,
    val lesson: ActiveLessonModel = legacyToActive(LessonCurriculumCatalog.allLessons.first()),
    val steps: List<LessonStep> = emptyList(),
    val currentStepIndex: Int = 0,
    val firstPassExerciseCount: Int = 0,
    val showLiteralDialogue: Boolean = false,
    val showPhoneticHints: Boolean = true,
    val showUnknownKanjiRuby: Boolean = true,
    val peekedReadings: Set<String> = emptySet(),
    val isPlayingFullDialogue: Boolean = false,
    val activeDialogueLineIndex: Int = -1,
    val dialogueTokensByLine: Map<Int, List<DialogueTokenChip>> = emptyMap(),
    val exampleTokensByKey: Map<String, List<DialogueTokenChip>> = emptyMap(),
    val theoryBodyAnnotated: Map<Int, String> = emptyMap(),
    val theoryFormulaAnnotated: Map<Int, String> = emptyMap(),
    val inspectedWord: InspectedDialogueWord? = null,
    val inspectedKanji: InspectedLessonKanji? = null,
    val sentenceXRay: org.tsumugi.core.nlp.SentenceXRayResult? = null,
    val resolvedVocab: List<Lexeme> = emptyList(),
    val resolvedKanji: List<KanjiEntry> = emptyList(),
    val resolvedGrammar: List<GrammarPoint> = emptyList(),
    val knownLexemeKeys: Set<String> = emptySet(),
    val knownKanji: Set<String> = emptySet(),
    // Shuffled options keyed by stepKey
    val shuffledChoices: Map<String, ShuffledChoice> = emptyMap(),
    // First-pass persisted answers keyed by exerciseIndex (0..firstPassExerciseCount-1)
    val firstPassAnswers: Map<Int, SavedExerciseAnswer> = emptyMap(),
    // Per-step answers keyed by stepKey (includes retry steps)
    val stepAnswers: Map<String, SavedExerciseAnswer> = emptyMap(),
    // Active exercise draft state
    val selectedOptionIndex: Int? = null,
    val fillInput: String = "",
    val availableTiles: List<Pair<Int, String>> = emptyList(),
    val builtTiles: List<Pair<Int, String>> = emptyList(),
    val isExerciseAnswered: Boolean = false,
    val isCurrentAnswerCorrect: Boolean? = null,
    // Completion & Course Drip Queue state
    val isReplay: Boolean = false,
    val isCompletionSaved: Boolean = false,
    val unlockedPackCount: Int? = null,
    val dripBatchResult: DripBatchResult? = null,
    val fsrsQueuedCount: Int? = null,
    val nextLessonId: String? = null,
) {
    val currentStep: LessonStep?
        get() = steps.getOrNull(currentStepIndex)

    val correctExerciseCount: Int
        get() = firstPassAnswers.values.count { it.isCorrect }

    val scorePercent: Int
        get() {
            val total = firstPassExerciseCount.coerceAtLeast(1)
            return ((correctExerciseCount * 100f) / total).toInt().coerceIn(0, 100)
        }

    val isPassed: Boolean
        get() = scorePercent >= lesson.passThresholdPercent

    val progressFraction: Float
        get() = if (steps.size <= 1) 1f else (currentStepIndex.toFloat() / (steps.size - 1).toFloat()).coerceIn(0f, 1f)
}

private fun legacyToActive(l: StructuredLesson): ActiveLessonModel = ActiveLessonModel(
    id = l.id,
    number = l.number,
    stage = l.stage,
    estimatedMinutes = l.estimatedMinutes,
    titleRu = l.titleRu,
    titleJp = l.titleJp,
    subtitleRu = l.subtitleRu,
    theorySlides = l.theorySlides,
    dialogue = l.dialogue,
    vocabWords = l.vocabWords,
    kanjiChars = l.kanjiChars,
    linkedStoryId = l.linkedStoryId,
    passThresholdPercent = LessonDrillBuilder.PASS_THRESHOLD_PERCENT,
    isCheckpoint = false,
    isJsonN5 = false,
)

private fun n5ToActive(l: N5CourseLesson): ActiveLessonModel = ActiveLessonModel(
    id = l.id,
    number = l.number,
    stage = "N${l.jlpt}",
    estimatedMinutes = l.estimatedMinutes,
    titleRu = l.titleRu,
    titleJp = l.titleJp,
    subtitleRu = l.subtitleRu,
    canDoRu = l.canDoRu,
    theorySlides = l.theorySlides.map { s ->
        TheorySlide(
            headingRu = s.headingRu,
            bodyRu = s.bodyRu,
            formulaBox = s.formulaBox,
            examples = s.examples.map { e -> LessonExample(e.jp, e.reading, e.literalRu, e.naturalRu) },
            commonMistakeRu = s.commonMistakeRu,
        )
    },
    dialogue = l.dialogue.map { d -> DialogueLine(listOf(d.sceneRu, d.speaker).filter { it.isNotBlank() }.joinToString(" · "), d.jp, d.reading, d.literalRu, d.naturalRu) },
    vocabWords = l.vocabKeys,
    kanjiChars = l.kanjiChars,
    grammarIds = l.grammarIds,
    linkedStoryId = l.linkedStoryId,
    passThresholdPercent = LessonDrillBuilder.PASS_THRESHOLD_PERCENT,
    isCheckpoint = false,
    isJsonN5 = true,
)

private fun checkpointToActive(c: N5CheckpointAsset): ActiveLessonModel {
    val isN4 = c.id.startsWith("checkpoint_n4_") || c.moduleId.startsWith("n4_")
    val levelTag = if (isN4) "N4" else "N5"
    return ActiveLessonModel(
        id = c.id,
        number = c.moduleNumber,
        stage = levelTag,
        estimatedMinutes = if (c.isFinalExam) 25 else 12,
        titleRu = c.titleRu,
        titleJp = if (c.isFinalExam) "$levelTag 総まとめ試験" else "$levelTag モジュール${c.moduleNumber} 確認テスト",
        subtitleRu = c.subtitleRu,
        passThresholdPercent = c.passPercent,
        isCheckpoint = true,
        isJsonN5 = true,
    )
}

@HiltViewModel
class LessonPlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val dictRepo: CoreDictionaryRepository,
    private val n5CourseRepo: N5CourseRepository,
    private val knowledgeRepo: KnowledgeGraphRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val dripCoordinator: CourseDripCoordinator,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val requestedLessonId: String = savedStateHandle["lessonId"] ?: "n5_01"

    private val _uiState = MutableStateFlow(LessonPlayerUiState(isLoading = true))
    val uiState: StateFlow<LessonPlayerUiState> = _uiState.asStateFlow()

    private var dialoguePlaybackJob: Job? = null
    private var unlockPackJob: Job? = null
    private var finalizeStarted: Boolean = false
    private var cachedFirstPassExercises: List<BuiltExercise> = emptyList()

    init {
        loadLesson(requestedLessonId)
    }

    private fun loadLesson(id: String) {
        viewModelScope.launch {
            dictRepo.ensureInitialized()
            val completedMap = knowledgeRepo.completedLessons.first()
            val prefs = prefsRepo.preferences.first()
            val lexStatusMap = knowledgeRepo.lexemeStatusMap.first()
            val kanjiReadMap = knowledgeRepo.kanjiReadStatusMap.first()
            val kanjiWriteMap = knowledgeRepo.kanjiWriteStatusMap.first()

            val n5Lesson = n5CourseRepo.getLessonById(id)
            val checkpoint = if (n5Lesson == null) n5CourseRepo.getCheckpointById(id) else null
            val n3Unit = N3BridgeCourse.units.firstOrNull { it.id == id }
            val legacyLesson = if (n5Lesson == null && checkpoint == null && n3Unit == null) {
                LessonCurriculumCatalog.getLessonById(id) ?: LessonCurriculumCatalog.allLessons.first()
            } else null

            val active: ActiveLessonModel
            val builtExercises: List<BuiltExercise>
            val linkedGrammar: List<GrammarPoint>
            val nextId: String?

            when {
                n5Lesson != null -> {
                    active = n5ToActive(n5Lesson)
                    linkedGrammar = dictRepo.getGrammarPointsByIds(n5Lesson.grammarIds)
                    builtExercises = LessonDrillBuilder.buildForN5Lesson(n5Lesson, linkedGrammar)
                    val sameLevelLessons = if (n5Lesson.jlpt == 4) {
                        n5CourseRepo.loadAllN4Lessons()
                    } else {
                        n5CourseRepo.loadAllLessons()
                    }
                    nextId = sameLevelLessons.firstOrNull { it.number == n5Lesson.number + 1 }?.id
                        ?: if (n5Lesson.jlpt == 4) N3BridgeCourse.units.first().id else "n4_01"
                }
                checkpoint != null -> {
                    active = checkpointToActive(checkpoint)
                    linkedGrammar = emptyList()
                    builtExercises = LessonDrillBuilder.buildForCheckpoint(checkpoint.questions, checkpoint.id)
                    nextId = when (checkpoint.id) {
                        "checkpoint_n5_m1" -> "n5_06"
                        "checkpoint_n5_m2" -> "n5_11"
                        "checkpoint_n5_m3" -> "n5_16"
                        "checkpoint_n5_m4" -> "n5_21"
                        "checkpoint_n5_m5" -> "n4_01"
                        "checkpoint_n4_m1" -> "n4_06"
                        "checkpoint_n4_m2" -> "n4_11"
                        "checkpoint_n4_m3" -> "n4_16"
                        "checkpoint_n4_m4" -> "n4_21"
                        "checkpoint_n4_m5" -> N3BridgeCourse.units.first().id
                        else -> null
                    }
                }
                n3Unit != null -> {
                    val allN3Grammar = dictRepo.loadAllGrammarPoints().filter { it.jlpt == 3 }
                    linkedGrammar = dictRepo.getGrammarPointsByIds(n3Unit.ruleIds)
                    val packItems = dictRepo.getCoursePack(n3Unit.id)
                    val n3Vocab = packItems
                        .filter { it.itemType == org.tsumugi.core.model.EntityType.LEXEME }
                        .map { it.itemKey }
                    val n3Kanji = packItems
                        .filter { it.itemType == org.tsumugi.core.model.EntityType.KANJI_READ }
                        .map { it.itemKey }
                    val lesson = withContext(Dispatchers.Default) {
                        N3BridgeCourse.lesson(
                            unit = n3Unit,
                            rules = linkedGrammar,
                            vocabWords = n3Vocab,
                            kanjiChars = n3Kanji,
                            distractorPool = allN3Grammar,
                        )
                    }
                    active = legacyToActive(lesson).copy(grammarIds = n3Unit.ruleIds)
                    builtExercises = LessonDrillBuilder.fromLegacyLesson(lesson)
                    nextId = N3BridgeCourse.roadmap.getOrNull(n3Unit.number)?.id
                }
                else -> {
                    val leg = legacyLesson!!
                    active = legacyToActive(leg)
                    linkedGrammar = emptyList()
                    builtExercises = LessonDrillBuilder.fromLegacyLesson(leg)
                    nextId = LessonCurriculumCatalog.allLessons.firstOrNull { it.number == leg.number + 1 }?.id
                }
            }

            cachedFirstPassExercises = builtExercises

            val kanaGatePassed = prefs.kanaGateSkipped || KanaCurriculum.isGatePassed(completedMap.keys)
            val showPhonetics = if (active.stage == "KANA") true else prefs.romajiMode.shouldShow(kanaGatePassed)

            val knownKanjiSet = buildSet {
                kanjiReadMap.forEach { (k, st) ->
                    if (st == KnowledgeStatus.KNOWN || st == KnowledgeStatus.SUSPENDED) add(k)
                }
                kanjiWriteMap.forEach { (k, st) ->
                    if (st == KnowledgeStatus.KNOWN || st == KnowledgeStatus.SUSPENDED) add(k)
                }
            }

            data class LoadedLessonTokens(
                val vocab: List<Lexeme>,
                val kanji: List<KanjiEntry>,
                val dialogueTokens: Map<Int, List<DialogueTokenChip>>,
                val exampleTokens: Map<String, List<DialogueTokenChip>>,
                val theoryBodyAnnotated: Map<Int, String>,
                val theoryFormulaAnnotated: Map<Int, String>,
            )

            val loaded = withContext(Dispatchers.IO) {
                val lexemes = active.vocabWords
                    .mapNotNull { spec -> dictRepo.lookupExactWithReadingSync(spec) }
                    .distinctBy { it.knowledgeKey }
                val kanjiList = if (active.kanjiChars.isNotEmpty()) {
                    dictRepo.lookupKanji(active.kanjiChars)
                } else emptyList()

                val engine = KuromojiMorphologicalEngine.shared
                fun tokenizeToChips(sentence: String): List<DialogueTokenChip> {
                    if (sentence.isBlank()) return emptyList()
                    val tokens = engine.tokenize(
                        text = sentence,
                        lookupExact = { dictRepo.lookupExactSync(it) },
                        knowledgeLookup = { key -> lexStatusMap[key] ?: KnowledgeStatus.NEW },
                        lookupWithReading = { base, reading ->
                            dictRepo.lookupExactWithReadingSync(base, reading)
                        },
                    )
                    return tokens.map { tok ->
                        val readingStr = tok.reading.orEmpty()
                        DialogueTokenChip(
                            surface = tok.surface,
                            reading = readingStr,
                            lookupKey = if (readingStr.isNotBlank()) "${tok.baseForm}:$readingStr" else tok.baseForm,
                            isWord = tok.isContentWord,
                        )
                    }
                }

                val jpRunRegex = Regex("[\u4E00-\u9FFF\u3400-\u4DBF\u3040-\u309F\u30A0-\u30FF々ヶ]+")
                fun annotateInlineKanji(raw: String): String {
                    if (!KanaUtils.containsKanji(raw)) return raw
                    val sb = StringBuilder(raw.length + 32)
                    var lastEnd = 0
                    for (match in jpRunRegex.findAll(raw)) {
                        val run = match.value
                        sb.append(raw, lastEnd, match.range.first)
                        val afterIdx = match.range.last + 1
                        val alreadyAnnotated = afterIdx < raw.length && (raw[afterIdx] == '(' || raw[afterIdx] == '（')
                        if (!KanaUtils.containsKanji(run) || alreadyAnnotated) {
                            sb.append(run)
                        } else {
                            val chips = tokenizeToChips(run)
                            for (chip in chips) {
                                val hasUnknown = KanaUtils.containsKanji(chip.surface) &&
                                    KanaUtils.extractUniqueKanji(chip.surface).any { it !in knownKanjiSet }
                                if (hasUnknown && chip.reading.isNotBlank() && chip.reading != chip.surface) {
                                    sb.append(chip.surface).append('（').append(chip.reading).append('）')
                                } else {
                                    sb.append(chip.surface)
                                }
                            }
                        }
                        lastEnd = afterIdx
                    }
                    sb.append(raw, lastEnd, raw.length)
                    return sb.toString()
                }

                val tokenizedDialogue = if (active.dialogue.isNotEmpty()) {
                    active.dialogue.mapIndexed { idx, line -> idx to tokenizeToChips(line.jp) }.toMap()
                } else emptyMap()

                val tokenizedExamples = buildMap {
                    active.theorySlides.forEachIndexed { sIdx, slide ->
                        slide.examples.forEachIndexed { eIdx, ex ->
                            if (KanaUtils.containsKanji(ex.jp)) {
                                put("ex_${sIdx + 1}_$eIdx", tokenizeToChips(ex.jp))
                            }
                        }
                    }
                }
                val bodyAnnotated = buildMap {
                    active.theorySlides.forEachIndexed { sIdx, slide ->
                        if (KanaUtils.containsKanji(slide.bodyRu)) {
                            put(sIdx + 1, annotateInlineKanji(slide.bodyRu))
                        }
                    }
                }
                val formulaAnnotated = buildMap {
                    active.theorySlides.forEachIndexed { sIdx, slide ->
                        if (KanaUtils.containsKanji(slide.formulaBox)) {
                            put(sIdx + 1, annotateInlineKanji(slide.formulaBox))
                        }
                    }
                }

                LoadedLessonTokens(lexemes, kanjiList, tokenizedDialogue, tokenizedExamples, bodyAnnotated, formulaAnnotated)
            }

            val steps = buildSteps(active, builtExercises)
            val shuffledChoices = buildShuffledChoices(active.number, steps)

            val knownKeys = lexStatusMap.filterValues {
                it == KnowledgeStatus.KNOWN || it == KnowledgeStatus.SUSPENDED
            }.keys

            _uiState.value = LessonPlayerUiState(
                isLoading = false,
                lesson = active,
                steps = steps,
                currentStepIndex = 0,
                firstPassExerciseCount = builtExercises.size,
                showPhoneticHints = showPhonetics,
                showUnknownKanjiRuby = true,
                dialogueTokensByLine = loaded.dialogueTokens,
                exampleTokensByKey = loaded.exampleTokens,
                theoryBodyAnnotated = loaded.theoryBodyAnnotated,
                theoryFormulaAnnotated = loaded.theoryFormulaAnnotated,
                resolvedVocab = loaded.vocab,
                resolvedKanji = loaded.kanji,
                resolvedGrammar = linkedGrammar,
                knownLexemeKeys = knownKeys,
                knownKanji = knownKanjiSet,
                shuffledChoices = shuffledChoices,
                isReplay = completedMap.containsKey(active.id),
                nextLessonId = nextId,
            )

            // If checkpoint starts directly on an exercise, prepare its interactive tiles
            steps.firstOrNull()?.let { firstStep ->
                if (firstStep is LessonStep.Exercise) {
                    prepareStepState(0, firstStep)
                }
            }
        }
    }

    private fun buildSteps(active: ActiveLessonModel, exercises: List<BuiltExercise>): List<LessonStep> = buildList {
        active.theorySlides.forEachIndexed { idx, slide ->
            add(LessonStep.Theory(idx, slide))
        }
        if (active.dialogue.isNotEmpty()) {
            add(LessonStep.Dialogue)
        }
        if (active.vocabWords.isNotEmpty() || active.kanjiChars.isNotEmpty() || active.grammarIds.isNotEmpty()) {
            add(LessonStep.VocabAndKanji)
        }
        exercises.forEachIndexed { idx, ex ->
            add(LessonStep.Exercise(stepKey = "ex_$idx", exerciseIndex = idx, exercise = ex, isRetry = false))
        }
        add(LessonStep.Summary)
    }

    private fun buildShuffledChoices(seedBase: Int, steps: List<LessonStep>): Map<String, ShuffledChoice> = buildMap {
        val minuteSeed = (System.currentTimeMillis() / 60_000L).toInt()
        steps.filterIsInstance<LessonStep.Exercise>().forEach { st ->
            val ex = st.exercise
            if (ex.kind == ExerciseKind.CHOICE || ex.kind == ExerciseKind.LISTENING) {
                val rng = Random(seedBase * 997 + st.exerciseIndex * 37 + minuteSeed)
                val indexed = ex.options.mapIndexed { idx, text -> idx to text }.shuffled(rng)
                val newCorrect = indexed.indexOfFirst { it.first == ex.correctIndex }.coerceAtLeast(0)
                put(st.stepKey, ShuffledChoice(options = indexed.map { it.second }, correctIndex = newCorrect))
            }
        }
    }

    fun speak(jp: String, reading: String = "", audioKey: String? = null) {
        dialoguePlaybackJob?.cancel()
        _uiState.update { it.copy(isPlayingFullDialogue = false, activeDialogueLineIndex = -1) }
        audioEngine.speak(jp, reading, audioKey = audioKey)
    }

    fun toggleLiteralDialogue() {
        _uiState.update { it.copy(showLiteralDialogue = !it.showLiteralDialogue) }
    }

    fun toggleAllPhoneticHints() {
        _uiState.update { it.copy(showPhoneticHints = !it.showPhoneticHints) }
    }

    fun toggleUnknownKanjiRuby() {
        _uiState.update { it.copy(showUnknownKanjiRuby = !it.showUnknownKanjiRuby) }
    }

    fun togglePeekReading(key: String) {
        _uiState.update { cur ->
            val next = if (key in cur.peekedReadings) cur.peekedReadings - key else cur.peekedReadings + key
            cur.copy(peekedReadings = next)
        }
    }

    fun inspectDialogueToken(chip: DialogueTokenChip) {
        if (!chip.isWord) return
        viewModelScope.launch {
            val lex = withContext(Dispatchers.IO) {
                dictRepo.lookupExactWithReadingSync(chip.lookupKey)
                    ?: dictRepo.lookupExactWithReadingSync(chip.surface)
            } ?: return@launch
            val status = knowledgeRepo.lexemeStatusMap.first()[lex.knowledgeKey] ?: KnowledgeStatus.NEW
            audioEngine.speak(lex.expression, lex.reading)
            _uiState.update { it.copy(inspectedWord = InspectedDialogueWord(lex, status)) }
        }
    }

    fun dismissInspectedWord() {
        _uiState.update { it.copy(inspectedWord = null) }
    }

    fun inspectKanji(literal: String) {
        val clean = literal.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val detail = withContext(Dispatchers.IO) {
                val entry = dictRepo.lookupKanji(listOf(clean)).firstOrNull() ?: return@withContext null
                val strokeData = dictRepo.getKanjiStrokes(clean)
                val lessonMatches = _uiState.value.resolvedVocab.filter { it.expression.contains(clean) }
                val dictMatches = dictRepo.getWordsContainingKanji(clean, limit = 6)
                val combined = (lessonMatches + dictMatches)
                    .distinctBy { it.knowledgeKey }
                    .take(3)
                val groups = KanjiConfusableCatalog.groupsFor(clean)
                InspectedLessonKanji(
                    entry = entry,
                    strokeData = strokeData,
                    sampleWords = combined,
                    confusableGroups = groups,
                    isKnown = clean in _uiState.value.knownKanji,
                )
            } ?: return@launch
            _uiState.update { it.copy(inspectedKanji = detail) }
        }
    }

    fun dismissInspectedKanji() {
        _uiState.update { it.copy(inspectedKanji = null) }
    }

    fun markKanjiKnown(entry: KanjiEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            val primaryReading = entry.kunyomi.firstOrNull() ?: entry.onyomi.firstOrNull().orEmpty()
            knowledgeRepo.markKanjiReadStatus(entry.literal, primaryReading, KnowledgeStatus.KNOWN)
            knowledgeRepo.markKanjiWriteStatus(entry.literal, primaryReading, KnowledgeStatus.KNOWN)
            _uiState.update { cur ->
                cur.copy(
                    knownKanji = cur.knownKanji + entry.literal,
                    inspectedKanji = cur.inspectedKanji?.let {
                        if (it.entry.literal == entry.literal) it.copy(isKnown = true) else it
                    },
                )
            }
        }
    }

    fun mineKanjiToFsrs(entry: KanjiEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepo.mineKanjiToFsrs(
                entry = entry,
                includeRead = true,
                includeWrite = true,
            )
            _uiState.update { cur ->
                cur.copy(
                    inspectedKanji = cur.inspectedKanji?.let {
                        if (it.entry.literal == entry.literal) it.copy(minedToFsrs = true) else it
                    },
                )
            }
        }
    }

    fun markLexemeKnown(lex: Lexeme) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepo.markCourseItemKnownAndSkip(
                itemKey = if (lex.reading.isNotBlank()) "${lex.expression}:${lex.reading}" else lex.expression,
                itemType = EntityType.LEXEME,
                expression = lex.expression,
                reading = lex.reading,
            )
            _uiState.update { cur ->
                cur.copy(
                    knownLexemeKeys = cur.knownLexemeKeys + lex.knowledgeKey,
                    inspectedWord = cur.inspectedWord?.let {
                        if (it.lexeme.knowledgeKey == lex.knowledgeKey) it.copy(status = KnowledgeStatus.KNOWN) else it
                    },
                )
            }
        }
    }

    fun mineInspectedWordToFsrs(lex: Lexeme) {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepo.preferences.first()
            val lesson = _uiState.value.lesson
            val dlgIdx = lesson.dialogue.indexOfFirst { d ->
                d.jp.contains(lex.expression) || (lex.reading.length >= 3 && d.jp.contains(lex.reading))
            }
            val sentenceJp = if (dlgIdx >= 0) lesson.dialogue[dlgIdx].jp else ""
            val audioKey = if (dlgIdx >= 0) "dlg_${lesson.id}_$dlgIdx" else null
            val audioPath = if (audioKey != null && audioEngine.hasBundledAudio(audioKey = audioKey)) "asset:$audioKey" else null
            knowledgeRepo.mineCardToFsrs(
                lexeme = lex,
                sentenceJp = sentenceJp,
                mediaId = "course_${lesson.id}",
                audioPath = audioPath,
                bottomUpKanji = prefs.jpdbBottomUpKanji,
            )
            _uiState.update { cur ->
                cur.copy(
                    inspectedWord = cur.inspectedWord?.let {
                        if (it.lexeme.knowledgeKey == lex.knowledgeKey) it.copy(status = KnowledgeStatus.LEARNING) else it
                    },
                )
            }
        }
    }

    fun openSentenceXRay(sentenceJp: String) {
        if (sentenceJp.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val grammarCatalog = dictRepo.loadAllGrammarPoints()
            val statusMap = knowledgeRepo.lexemeStatusMap.first()
            val result = org.tsumugi.core.nlp.OfflineSentenceXRay.analyze(
                sentenceJp = sentenceJp,
                grammarCatalog = grammarCatalog,
                lookupLexeme = { surf, base, reading ->
                    dictRepo.lookupExactWithReadingSync(base, reading)
                        ?: dictRepo.lookupExactSync(base)
                        ?: dictRepo.lookupExactSync(surf)
                },
                statusLookup = { key -> statusMap[key] ?: KnowledgeStatus.NEW },
            )
            _uiState.update { it.copy(sentenceXRay = result) }
        }
    }

    fun dismissSentenceXRay() {
        _uiState.update { it.copy(sentenceXRay = null) }
    }

    fun playFullDialogue() {
        val lines = _uiState.value.lesson.dialogue
        if (lines.isEmpty()) return
        if (_uiState.value.isPlayingFullDialogue) {
            dialoguePlaybackJob?.cancel()
            audioEngine.stop()
            _uiState.update { it.copy(isPlayingFullDialogue = false, activeDialogueLineIndex = -1) }
            return
        }
        dialoguePlaybackJob?.cancel()
        dialoguePlaybackJob = viewModelScope.launch {
            _uiState.update { it.copy(isPlayingFullDialogue = true) }
            for (idx in lines.indices) {
                val line = lines[idx]
                _uiState.update { it.copy(activeDialogueLineIndex = idx) }
                audioEngine.speakAndAwait(
                    text = line.jp,
                    reading = line.reading,
                    audioKey = "dlg_${_uiState.value.lesson.id}_$idx",
                )
                delay(320L)
            }
            _uiState.update { it.copy(isPlayingFullDialogue = false, activeDialogueLineIndex = -1) }
        }
    }

    fun goPreviousStep() {
        dialoguePlaybackJob?.cancel()
        audioEngine.stop()
        val cur = _uiState.value
        if (cur.currentStepIndex > 0) {
            val prevIdx = cur.currentStepIndex - 1
            prepareStepState(prevIdx, cur.steps[prevIdx])
        }
    }

    fun goNextStep() {
        dialoguePlaybackJob?.cancel()
        audioEngine.stop()
        val cur = _uiState.value
        val nextIdx = cur.currentStepIndex + 1
        if (nextIdx < cur.steps.size) {
            val target = cur.steps[nextIdx]
            prepareStepState(nextIdx, target)
            if (target is LessonStep.Summary && !cur.isCompletionSaved) {
                finalizeLessonOnSummary()
            }
        }
    }

    /** Restarts just the practice phases (A->B->C) when the learner scored < 80%. */
    fun retryPracticeSection() {
        finalizeStarted = false
        unlockPackJob?.cancel()
        val cur = _uiState.value
        val firstExIdx = cur.steps.indexOfFirst { it is LessonStep.Exercise }.coerceAtLeast(0)
        val cleanSteps = buildSteps(cur.lesson, cachedFirstPassExercises)
        val freshChoices = buildShuffledChoices(cur.lesson.number + 17, cleanSteps)
        _uiState.update {
            it.copy(
                steps = cleanSteps,
                shuffledChoices = freshChoices,
                firstPassAnswers = emptyMap(),
                stepAnswers = emptyMap(),
                isCompletionSaved = false,
                unlockedPackCount = null,
                dripBatchResult = null,
            )
        }
        prepareStepState(firstExIdx, cleanSteps[firstExIdx])
    }

    private fun prepareStepState(index: Int, step: LessonStep) {
        val cur = _uiState.value
        if (step is LessonStep.Exercise) {
            val saved = cur.stepAnswers[step.stepKey]
            val tiles = if (step.exercise.kind == ExerciseKind.TILE_ORDER) {
                val indexed = step.exercise.orderedTiles.mapIndexed { idx, token -> idx to token }
                val rng = Random(cur.lesson.number * 131 + step.exerciseIndex * 31 + (if (step.isRetry) 500 else 0))
                val shuffled = indexed.shuffled(rng)
                if (shuffled.map { it.second } == step.exercise.orderedTiles && indexed.size > 1) {
                    shuffled.reversed()
                } else shuffled
            } else emptyList()

            val available = if (saved != null) emptyList() else tiles
            val built = saved?.builtTiles ?: emptyList()

            _uiState.update {
                it.copy(
                    currentStepIndex = index,
                    isPlayingFullDialogue = false,
                    activeDialogueLineIndex = -1,
                    inspectedWord = null,
                    selectedOptionIndex = saved?.selectedOptionIndex,
                    fillInput = saved?.fillInput.orEmpty(),
                    availableTiles = available,
                    builtTiles = built,
                    isExerciseAnswered = saved != null,
                    isCurrentAnswerCorrect = saved?.isCorrect,
                )
            }
            if (saved == null && step.exercise.kind == ExerciseKind.LISTENING) {
                val text = step.exercise.audioText ?: step.exercise.promptJp
                if (text.isNotBlank()) audioEngine.speak(text)
            }
        } else {
            _uiState.update {
                it.copy(
                    currentStepIndex = index,
                    isPlayingFullDialogue = false,
                    activeDialogueLineIndex = -1,
                    inspectedWord = null,
                    isExerciseAnswered = false,
                    isCurrentAnswerCorrect = null,
                )
            }
        }
    }

    fun selectOption(optionIndex: Int) {
        val cur = _uiState.value
        val step = cur.currentStep as? LessonStep.Exercise ?: return
        if (cur.isExerciseAnswered) return
        val effectiveCorrect = cur.shuffledChoices[step.stepKey]?.correctIndex ?: step.exercise.correctIndex
        val isCorrect = optionIndex == effectiveCorrect
        recordExerciseResult(
            step = step,
            answer = SavedExerciseAnswer(isCorrect = isCorrect, selectedOptionIndex = optionIndex),
        )
        if (isCorrect) {
            (step.exercise.audioText ?: step.exercise.promptJp.takeIf { it.isNotBlank() && !it.contains("＿") })?.let {
                audioEngine.speak(it)
            }
        }
    }

    fun onFillInputChanged(raw: String) {
        if (_uiState.value.isExerciseAnswered) return
        val converted = KanaUtils.romajiToHiraganaLive(raw)
        _uiState.update { it.copy(fillInput = converted) }
    }

    fun submitFillBlank() {
        val cur = _uiState.value
        val step = cur.currentStep as? LessonStep.Exercise ?: return
        if (cur.isExerciseAnswered) return
        val normalized = KanaUtils.normalizeKanaAnswer(cur.fillInput)
        val rawTrimmed = cur.fillInput.trim()
        val accepted = step.exercise.acceptedFillAnswers.map { it.trim() }
        val isCorrect = normalized.isNotBlank() && accepted.any { ans ->
            ans == normalized ||
                ans == rawTrimmed ||
                KanaUtils.katakanaToHiragana(ans) == KanaUtils.katakanaToHiragana(normalized) ||
                KanaUtils.normalizeKanaAnswer(ans) == normalized
        }
        recordExerciseResult(
            step = step,
            answer = SavedExerciseAnswer(isCorrect = isCorrect, fillInput = cur.fillInput),
        )
        if (isCorrect) {
            step.exercise.audioText?.let { audioEngine.speak(it) }
        }
    }

    fun tapAvailableTile(tile: Pair<Int, String>) {
        val cur = _uiState.value
        if (cur.isExerciseAnswered) return
        _uiState.update {
            it.copy(
                availableTiles = it.availableTiles - tile,
                builtTiles = it.builtTiles + tile,
            )
        }
    }

    fun removeBuiltTile(tile: Pair<Int, String>) {
        val cur = _uiState.value
        if (cur.isExerciseAnswered) return
        _uiState.update {
            it.copy(
                builtTiles = it.builtTiles - tile,
                availableTiles = it.availableTiles + tile,
            )
        }
    }

    fun checkTileOrder() {
        val cur = _uiState.value
        val step = cur.currentStep as? LessonStep.Exercise ?: return
        if (cur.isExerciseAnswered) return
        val actual = cur.builtTiles.joinToString("") { it.second }
        val allAccepted = (listOf(step.exercise.orderedTiles) + step.exercise.acceptedTileOrders)
            .map { it.joinToString("") }
        val isCorrect = actual in allAccepted
        recordExerciseResult(
            step = step,
            answer = SavedExerciseAnswer(isCorrect = isCorrect, builtTiles = cur.builtTiles),
        )
        if (isCorrect) {
            audioEngine.speak(actual)
        }
    }

    private fun recordExerciseResult(step: LessonStep.Exercise, answer: SavedExerciseAnswer) {
        _uiState.update { cur ->
            val updatedFirstPass = if (!step.isRetry && step.exerciseIndex !in cur.firstPassAnswers) {
                cur.firstPassAnswers + (step.exerciseIndex to answer)
            } else cur.firstPassAnswers

            // Mistake-retry loop: append missed exercise right before Summary (capped at 2 retries per exercise)
            val existingRetriesForExercise = cur.steps.count {
                it is LessonStep.Exercise && it.isRetry && it.exerciseIndex == step.exerciseIndex
            }
            val shouldQueueRetry = !answer.isCorrect && !cur.lesson.isCheckpoint && existingRetriesForExercise < 2
            var updatedSteps = cur.steps
            var updatedShuffled = cur.shuffledChoices
            if (shouldQueueRetry) {
                val retryKey = "retry_${step.exerciseIndex}_${cur.steps.size}"
                val retryStep = LessonStep.Exercise(
                    stepKey = retryKey,
                    exerciseIndex = step.exerciseIndex,
                    exercise = step.exercise,
                    isRetry = true,
                )
                val summaryIdx = cur.steps.indexOfLast { it is LessonStep.Summary }
                updatedSteps = if (summaryIdx >= 0) {
                    cur.steps.toMutableList().apply { add(summaryIdx, retryStep) }
                } else {
                    cur.steps + retryStep
                }
                if (step.exercise.kind == ExerciseKind.CHOICE || step.exercise.kind == ExerciseKind.LISTENING) {
                    val rng = Random(System.currentTimeMillis().toInt() + step.exerciseIndex * 53)
                    val indexed = step.exercise.options.mapIndexed { idx, text -> idx to text }.shuffled(rng)
                    val newCorrect = indexed.indexOfFirst { it.first == step.exercise.correctIndex }.coerceAtLeast(0)
                    updatedShuffled = updatedShuffled + (retryKey to ShuffledChoice(indexed.map { it.second }, newCorrect))
                }
            }

            cur.copy(
                steps = updatedSteps,
                shuffledChoices = updatedShuffled,
                firstPassAnswers = updatedFirstPass,
                stepAnswers = cur.stepAnswers + (step.stepKey to answer),
                selectedOptionIndex = answer.selectedOptionIndex,
                isExerciseAnswered = true,
                isCurrentAnswerCorrect = answer.isCorrect,
            )
        }
    }

    private fun finalizeLessonOnSummary() {
        if (finalizeStarted) return
        finalizeStarted = true
        val state = _uiState.value
        if (!state.isPassed) {
            _uiState.update { it.copy(isCompletionSaved = true) }
            return
        }

        unlockPackJob = viewModelScope.launch {
            val pack = if ((state.lesson.isJsonN5 || state.lesson.id.startsWith("n3_bridge_")) && !state.lesson.isCheckpoint) {
                dripCoordinator.loadLessonPack(
                    lessonId = state.lesson.id,
                    fallbackVocabKeys = state.lesson.vocabWords,
                    fallbackKanji = state.lesson.kanjiChars,
                    fallbackGrammarIds = state.lesson.grammarIds,
                )
            } else emptyList()
            val newlyQueued = knowledgeRepo.courseTransaction {
                knowledgeRepo.markLessonCompleted(
                    lessonId = state.lesson.id,
                    scorePercent = state.scorePercent,
                    isCheckpoint = state.lesson.isCheckpoint,
                )
                knowledgeRepo.unlockCoursePack(pack)
            }
            _uiState.update { it.copy(unlockedPackCount = newlyQueued, isCompletionSaved = true) }
        }
    }

    fun dripTodayCourseBatch() {
        if (_uiState.value.dripBatchResult != null) return
        viewModelScope.launch {
            unlockPackJob?.join()
            val res = dripCoordinator.dripTodayBatchToFsrs()
            _uiState.update { it.copy(dripBatchResult = res) }
        }
    }

    fun queueLessonVocabToFsrs() {
        val state = _uiState.value
        if (state.fsrsQueuedCount != null) return
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepo.preferences.first()
            val statusMap = knowledgeRepo.lexemeStatusMap.first()
            var added = 0
            val indexedDialogue = state.lesson.dialogue.mapIndexed { i, d -> i to d.jp }
            val exampleLines = state.lesson.theorySlides.flatMap { s -> s.examples.map { it.jp } }
            for ((idx, lex) in state.resolvedVocab.withIndex()) {
                val existingStatus = statusMap[lex.knowledgeKey]
                if (existingStatus == KnowledgeStatus.KNOWN || existingStatus == KnowledgeStatus.SUSPENDED) {
                    continue
                }
                val dlgHit = indexedDialogue.firstOrNull { (_, line) ->
                    line.contains(lex.expression) || (lex.reading.length >= 3 && line.contains(lex.reading))
                }
                val contextSentence = dlgHit?.second ?: exampleLines.firstOrNull { line ->
                    line.contains(lex.expression) || (lex.reading.length >= 3 && line.contains(lex.reading))
                }.orEmpty()
                val dlgKey = dlgHit?.let { "dlg_${state.lesson.id}_${it.first}" }
                val audioPath = if (dlgKey != null && audioEngine.hasBundledAudio(audioKey = dlgKey)) "asset:$dlgKey" else null
                knowledgeRepo.mineCardToFsrs(
                    lexeme = lex,
                    sentenceJp = contextSentence,
                    mediaId = "course_${state.lesson.id}",
                    audioPath = audioPath,
                    bottomUpKanji = prefs.jpdbBottomUpKanji,
                    nowMs = System.currentTimeMillis() + idx,
                )
                added += 1
            }
            _uiState.update { it.copy(fsrsQueuedCount = added) }
        }
    }

    override fun onCleared() {
        dialoguePlaybackJob?.cancel()
        audioEngine.stop()
        super.onCleared()
    }
}
