package org.tsumugi.feature.drills

import org.tsumugi.core.nlp.ChokaiAndOutputCatalog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.N5CourseRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.StudySchedule
import org.tsumugi.core.nlp.CrosswordGenerator
import org.tsumugi.core.nlp.KanaUtils
import org.tsumugi.core.nlp.ShiritoriEngine
import org.tsumugi.core.nlp.TextbookScheduleCatalog
import javax.inject.Inject

// ---------- 1. Shiritori Cat State ----------

data class ShiritoriTurn(
    val isBot: Boolean,
    val expression: String,
    val reading: String,
    val meaning: String,
    val nextRequiredChar: Char?,
)

@androidx.compose.runtime.Stable
data class ShiritoriUiState(
    val minJlpt: Int = 4, // 4 = N5-N4, 3 = N5-N3, 0 = All 255k
    val turns: List<ShiritoriTurn> = emptyList(),
    val requiredStart: Char = 'ご',
    val inputText: String = "",
    val statusText: String? = null,
    val isGameOver: Boolean = false,
    val chainCount: Int = 0,
    val hintText: String? = null,
)

// ---------- 2. J-Crosswords State ----------

@androidx.compose.runtime.Stable
data class CrosswordUiState(
    val levelFilter: Int = 5, // 0 = My FSRS words, 5 = N5, 4 = N4, 3 = N3
    val puzzle: CrosswordGenerator.CrosswordPuzzle? = null,
    val userCells: Map<Pair<Int, Int>, Char> = emptyMap(),
    val selectedCell: Pair<Int, Int>? = null,
    val isSolved: Boolean = false,
    val isLoading: Boolean = false,
    val statusText: String? = null,
)

// ---------- 3. JLPT Mock Exam State ----------

enum class JlptSection { VOCAB, GRAMMAR, READING, LISTENING }

data class JlptExamQuestion(
    val index: Int,
    val section: JlptSection,
    val promptJp: String,
    val subPromptRu: String,
    val passageJp: String? = null,
    val audioText: String? = null,
    val options: List<String>,
    val correctIndex: Int,
    val explanationRu: String,
    val mineLexeme: Lexeme? = null,
    val listeningTask: ChokaiAndOutputCatalog.ChokaiDialogue? = null,
)

@androidx.compose.runtime.Stable
data class JlptExamUiState(
    val selectedLevel: Int = 5,
    val isActive: Boolean = false,
    val isFinished: Boolean = false,
    val remainingSeconds: Int = 18 * 60,
    val questions: List<JlptExamQuestion> = emptyList(),
    val currentIndex: Int = 0,
    val answers: Map<Int, Int> = emptyMap(), // questionIndex -> chosenOptionIndex
    val isLoading: Boolean = false,
    val banner: String? = null,
) {
    val vocabScore: Int get() = sectionScore(JlptSection.VOCAB)
    val grammarScore: Int get() = sectionScore(JlptSection.GRAMMAR)
    val readingScore: Int get() = sectionScore(JlptSection.READING)
    val listeningScore: Int get() = sectionScore(JlptSection.LISTENING)
    val totalScore180: Int get() = vocabScore + grammarScore + readingScore + listeningScore
    val passed: Boolean
        get() = totalScore180 >= 95 &&
            vocabScore >= 14 &&
            grammarScore >= 14 &&
            readingScore >= 14 &&
            listeningScore >= 14

    private fun sectionScore(section: JlptSection): Int {
        val secQs = questions.filter { it.section == section }
        if (secQs.isEmpty()) return 0
        val ok = secQs.count { answers[it.index] == it.correctIndex }
        return ((ok.toFloat() / secQs.size) * 45f).toInt()
    }
}

@androidx.compose.runtime.Stable
data class ArcadeUiState(
    val shiritori: ShiritoriUiState = ShiritoriUiState(),
    val crossword: CrosswordUiState = CrosswordUiState(),
    val jlptExam: JlptExamUiState = JlptExamUiState(),
    val activeSchedules: Map<String, StudySchedule> = emptyMap(),
    val scheduleBanner: String? = null,
)

@HiltViewModel
class ArcadeAndExamViewModel @Inject constructor(
    private val dictionaryRepo: CoreDictionaryRepository,
    private val n5CourseRepo: N5CourseRepository,
    private val knowledgeRepo: KnowledgeGraphRepository,
    private val prefsRepo: UserPreferencesRepository,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val shiritoriFlow = MutableStateFlow(ShiritoriUiState())
    private val crosswordFlow = MutableStateFlow(CrosswordUiState())
    private val jlptFlow = MutableStateFlow(JlptExamUiState())
    private val scheduleBannerFlow = MutableStateFlow<String?>(null)
    private var examTimerJob: Job? = null
    private var listeningJob: Job? = null

    val uiState: StateFlow<ArcadeUiState> = combine(
        shiritoriFlow,
        crosswordFlow,
        jlptFlow,
        knowledgeRepo.studySchedules,
        scheduleBannerFlow,
    ) { sh, cw, ex, scheds, banner ->
        ArcadeUiState(
            shiritori = sh,
            crossword = cw,
            jlptExam = ex,
            activeSchedules = scheds.associateBy { it.id },
            scheduleBanner = banner,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArcadeUiState())

    // ==================== 1. SHIRITORI CAT ====================

    fun startNewShiritori(minJlpt: Int = shiritoriFlow.value.minJlpt) {
        shiritoriGeneration += 1L
        shiritoriSubmitting = false
        val gen = shiritoriGeneration
        viewModelScope.launch(Dispatchers.IO) {
            dictionaryRepo.ensureInitialized()
            if (shiritoriGeneration != gen) return@launch
            val starterPool = listOf(
                Triple("林檎", "りんご", "яблоко"),
                Triple("桜", "さくら", "сакура"),
                Triple("猫", "ねこ", "кошка"),
                Triple("音楽", "おんがく", "музыка"),
                Triple("電車", "でんしゃ", "электричка"),
                Triple("花火", "はなび", "фейерверк"),
            )
            val pick = starterPool.random()
            val tail = ShiritoriEngine.tailKanaChar(pick.second) ?: 'ご'
            shiritoriFlow.value = ShiritoriUiState(
                minJlpt = minJlpt,
                turns = listOf(
                    ShiritoriTurn(
                        isBot = true,
                        expression = pick.first,
                        reading = pick.second,
                        meaning = pick.third,
                        nextRequiredChar = tail,
                    )
                ),
                requiredStart = tail,
                inputText = "",
                statusText = "Кот начинает! Назовите слово на 「$tail」 (можно печатать латиницей).",
                isGameOver = false,
                chainCount = 0,
                hintText = null,
            )
        }
    }

    @Volatile
    private var shiritoriGeneration: Long = 0L
    @Volatile
    private var shiritoriSubmitting: Boolean = false

    fun onShiritoriInput(raw: String) {
        val converted = KanaUtils.romajiToHiraganaLive(raw)
        shiritoriFlow.update { it.copy(inputText = converted) }
    }

    fun requestShiritoriHint() {
        val cur = shiritoriFlow.value
        val gen = shiritoriGeneration
        if (cur.isGameOver) return
        viewModelScope.launch(Dispatchers.IO) {
            val used = cur.turns.map { ShiritoriEngine.normalizeReading(it.reading) }.toSet()
            val cand = dictionaryRepo.findShiritoriBotWord(cur.requiredStart, used, cur.minJlpt)
            val hint = if (cand != null) {
                val meaning = cand.glossRu.ifBlank { cand.glossEn }.take(45)
                "Подсказка на 「${cur.requiredStart}»: $meaning (${cand.reading.length} знаков)"
            } else {
                "Попробуйте любое существительное на 「${cur.requiredStart}»"
            }
            if (shiritoriGeneration == gen) {
                shiritoriFlow.update { it.copy(hintText = hint) }
            }
        }
    }

    fun submitShiritoriMove() {
        val cur = shiritoriFlow.value
        if (cur.isGameOver || shiritoriSubmitting) return
        val normalizedInput = KanaUtils.normalizeKanaAnswer(cur.inputText)
        if (normalizedInput.isBlank()) return
        shiritoriSubmitting = true
        val gen = shiritoriGeneration

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val lex = dictionaryRepo.lookupShiritoriWord(normalizedInput)
                    ?: dictionaryRepo.lookupShiritoriWord(cur.inputText.trim())
                if (shiritoriGeneration != gen) return@launch
                val used = cur.turns.map { ShiritoriEngine.normalizeReading(it.reading) }.toSet()
                val verdict = ShiritoriEngine.validateMove(lex?.reading, cur.requiredStart, used)

                when (verdict) {
                    is ShiritoriEngine.MoveVerdict.NotInDictionary -> {
                        shiritoriFlow.update { it.copy(statusText = "Слово «$normalizedInput» не найдено в словаре JMdict.") }
                    }
                    is ShiritoriEngine.MoveVerdict.TooShort -> {
                        shiritoriFlow.update { it.copy(statusText = "Слово должно быть длиннее 1 моры.") }
                    }
                    is ShiritoriEngine.MoveVerdict.WrongStart -> {
                        shiritoriFlow.update {
                            it.copy(statusText = "Нужно слово на 「${verdict.expected}», а у вас на 「${verdict.actual ?: "?"}」!")
                        }
                    }
                    is ShiritoriEngine.MoveVerdict.Duplicate -> {
                        shiritoriFlow.update { it.copy(statusText = "Слово 「${verdict.reading}」 уже было в этой партии!") }
                    }
                    is ShiritoriEngine.MoveVerdict.LostOnN -> {
                        val userTurn = ShiritoriTurn(
                            isBot = false,
                            expression = lex?.expression ?: normalizedInput,
                            reading = verdict.reading,
                            meaning = lex?.glossRu?.ifBlank { lex.glossEn }.orEmpty().take(50),
                            nextRequiredChar = null,
                        )
                        shiritoriFlow.update {
                            it.copy(
                                turns = it.turns + userTurn,
                                inputText = "",
                                isGameOver = true,
                                statusText = "Ой! Слово заканчивается на 「ん」 — по правилам Сиритори раунд окончен. Цепочка: ${it.chainCount}!",
                            )
                        }
                    }
                    is ShiritoriEngine.MoveVerdict.Accepted -> {
                        val playerLex = lex!!
                        val newChain = cur.chainCount + 1
                        val playerTurn = ShiritoriTurn(
                            isBot = false,
                            expression = playerLex.expression,
                            reading = playerLex.reading,
                            meaning = playerLex.glossRu.ifBlank { playerLex.glossEn }.take(50),
                            nextRequiredChar = verdict.nextRequiredStart,
                        )
                        val updatedUsed = used + verdict.normalizedReading
                        val botLex = dictionaryRepo.findShiritoriBotWord(verdict.nextRequiredStart, updatedUsed, cur.minJlpt)
                        if (shiritoriGeneration != gen) return@launch
                        if (botLex == null) {
                            shiritoriFlow.update {
                                it.copy(
                                    turns = it.turns + playerTurn,
                                    inputText = "",
                                    chainCount = newChain,
                                    isGameOver = true,
                                    statusText = "Вы победили кота! Он не нашёл слова на 「${verdict.nextRequiredStart}» · Цепочка: $newChain!",
                                )
                            }
                        } else {
                            val nextForPlayer = ShiritoriEngine.tailKanaChar(botLex.reading) ?: 'あ'
                            val botTurn = ShiritoriTurn(
                                isBot = true,
                                expression = botLex.expression,
                                reading = botLex.reading,
                                meaning = botLex.glossRu.ifBlank { botLex.glossEn }.take(50),
                                nextRequiredChar = nextForPlayer,
                            )
                            audioEngine.speak(botLex.expression, botLex.reading)
                            shiritoriFlow.update {
                                it.copy(
                                    turns = it.turns + playerTurn + botTurn,
                                    requiredStart = nextForPlayer,
                                    inputText = "",
                                    chainCount = newChain,
                                    hintText = null,
                                    statusText = "Отлично! Цепочка: $newChain · Теперь ваш ход на 「$nextForPlayer」",
                                )
                            }
                        }
                    }
                }
            } finally {
                if (shiritoriGeneration == gen) {
                    shiritoriSubmitting = false
                }
            }
        }
    }

    // ==================== 2. J-CROSSWORDS ====================

    fun generateCrossword(levelFilter: Int = crosswordFlow.value.levelFilter) {
        viewModelScope.launch(Dispatchers.IO) {
            crosswordFlow.value = crosswordFlow.value.copy(levelFilter = levelFilter, isLoading = true, statusText = null)
            dictionaryRepo.ensureInitialized()
            val seeds: List<CrosswordGenerator.WordSeed> = if (levelFilter == 0) {
                val mined = knowledgeRepo.getAllMinedCardsSnapshot()
                val fromUser = mined.map {
                    CrosswordGenerator.WordSeed(
                        expression = it.expression,
                        reading = it.reading,
                        clueRu = it.glossRu.ifBlank { it.glossEn }.substringBefore(';').take(46),
                        clueEn = it.glossEn.substringBefore(';').take(46),
                    )
                }
                if (fromUser.size >= 8) fromUser
                else fromUser + dictionaryRepo.loadLexemesByJlpt(5, 80).map { it.toCrosswordSeed() }
            } else {
                dictionaryRepo.loadLexemesByJlpt(levelFilter, 120).map { it.toCrosswordSeed() }
            }

            var puzzle: CrosswordGenerator.CrosswordPuzzle? = null
            for (attempt in 0 until 8) {
                puzzle = CrosswordGenerator.generate(seeds, maxWords = 5)
                if (puzzle != null && (puzzle.cluesAcross.size + puzzle.cluesDown.size) >= 4) break
            }
            val firstCell = puzzle?.let { p ->
                var found: Pair<Int, Int>? = null
                outer@ for (r in 0 until p.rows) {
                    for (c in 0 until p.cols) {
                        if (p.solutionGrid[r][c] != null) {
                            found = r to c
                            break@outer
                        }
                    }
                }
                found
            }
            crosswordFlow.value = CrosswordUiState(
                levelFilter = levelFilter,
                puzzle = puzzle,
                userCells = emptyMap(),
                selectedCell = firstCell,
                isSolved = false,
                isLoading = false,
                statusText = if (puzzle == null) "Не удалось собрать кроссворд, нажмите «Новый»." else null,
            )
        }
    }

    fun selectCrosswordCell(row: Int, col: Int) {
        val p = crosswordFlow.value.puzzle ?: return
        if (p.solutionGrid.getOrNull(row)?.getOrNull(col) == null) return
        crosswordFlow.value = crosswordFlow.value.copy(selectedCell = row to col)
    }

    fun placeCrosswordTile(ch: Char) {
        val cur = crosswordFlow.value
        val p = cur.puzzle ?: return
        val cell = cur.selectedCell ?: return
        if (cur.isSolved) return

        val updated = cur.userCells.toMutableMap()
        updated[cell] = ch

        val allFilledCorrectly = checkCrosswordSolved(p, updated)
        val nextEmpty = findNextEmptyCell(p, updated, cell)
        crosswordFlow.value = cur.copy(
            userCells = updated,
            selectedCell = nextEmpty ?: cell,
            isSolved = allFilledCorrectly,
            statusText = if (allFilledCorrectly) "Кроссворд решён! Отличная работа ✓" else null,
        )
    }

    fun clearSelectedCrosswordCell() {
        val cur = crosswordFlow.value
        val cell = cur.selectedCell ?: return
        if (cur.isSolved) return
        val updated = cur.userCells.toMutableMap()
        updated.remove(cell)
        crosswordFlow.value = cur.copy(userCells = updated)
    }

    fun revealSelectedCrosswordCell() {
        val cur = crosswordFlow.value
        val p = cur.puzzle ?: return
        val cell = cur.selectedCell ?: return
        val expected = p.solutionGrid[cell.first][cell.second] ?: return
        placeCrosswordTile(expected)
    }

    private fun checkCrosswordSolved(p: CrosswordGenerator.CrosswordPuzzle, filled: Map<Pair<Int, Int>, Char>): Boolean {
        for (r in 0 until p.rows) {
            for (c in 0 until p.cols) {
                val target = p.solutionGrid[r][c] ?: continue
                if (filled[r to c] != target) return false
            }
        }
        return true
    }

    private fun findNextEmptyCell(
        p: CrosswordGenerator.CrosswordPuzzle,
        filled: Map<Pair<Int, Int>, Char>,
        from: Pair<Int, Int>,
    ): Pair<Int, Int>? {
        // Try right, then down, then any remaining empty cell
        val neighbors = listOf(from.first to (from.second + 1), (from.first + 1) to from.second)
        for (nb in neighbors) {
            val target = p.solutionGrid.getOrNull(nb.first)?.getOrNull(nb.second)
            if (target != null && filled[nb] == null) return nb
        }
        for (r in 0 until p.rows) {
            for (c in 0 until p.cols) {
                if (p.solutionGrid[r][c] != null && filled[r to c] == null) return r to c
            }
        }
        return null
    }

    // ==================== 3. JLPT MOCK EXAM (N5–N1) ====================

    fun startJlptMockExam(level: Int) {
        listeningJob?.cancel()
        audioEngine.stop()
        examTimerJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            jlptFlow.value = JlptExamUiState(selectedLevel = level, isLoading = true)
            dictionaryRepo.ensureInitialized()

            val lexPool = dictionaryRepo.loadLexemesByJlpt(level, limit = 80).shuffled()
            val gramPool = dictionaryRepo.loadAllGrammarPoints()
                .filter { it.jlpt == level && it.examples.isNotEmpty() }
                .shuffled()
            val sentPool = if (level in 4..5) emptyList() else
                dictionaryRepo.loadListeningSentencesForJlpt(level, limit = 24).shuffled()

            val questions = mutableListOf<JlptExamQuestion>()
            var qIdx = 0

            // Section 1: Vocabulary & Kanji Readings (4 Qs)
            val vocabTargets = lexPool.filter { KanaUtils.containsKanji(it.expression) }.take(4)
            vocabTargets.forEachIndexed { idx, target ->
                val isReadingQ = idx % 2 == 0
                val distractors = lexPool.filter { it.id != target.id }
                    .map { if (isReadingQ) it.reading else it.glossRu.ifBlank { it.glossEn }.substringBefore(';').take(44) }
                    .filter { it.isNotBlank() && it != (if (isReadingQ) target.reading else target.glossRu.ifBlank { target.glossEn }.substringBefore(';').take(44)) }
                    .distinct()
                    .take(3)
                val correctAns = if (isReadingQ) target.reading else target.glossRu.ifBlank { target.glossEn }.substringBefore(';').take(44)
                val opts = (distractors + correctAns).shuffled()
                questions.add(
                    JlptExamQuestion(
                        index = qIdx++,
                        section = JlptSection.VOCAB,
                        promptJp = target.expression,
                        subPromptRu = if (isReadingQ) "Выберите правильное чтение слова (N$level):" else "Выберите правильное значение слова (N$level):",
                        options = opts,
                        correctIndex = opts.indexOf(correctAns),
                        explanationRu = "${target.expression}（${target.reading}）— ${target.glossRu.ifBlank { target.glossEn }.take(70)}",
                        mineLexeme = target,
                    )
                )
            }

            // Sample only exercises with a real span; preserve the inflected surface as the answer.
            val blanks = gramPool.mapNotNull { gp ->
                org.tsumugi.core.nlp.GrammarComparisonCatalog.buildFillBlankQuestion(gp)
            }.distinctBy { it.acceptedAnswers.first() }
            for (blank in blanks.take(4)) {
                val answer = blank.acceptedAnswers.first()
                val distractors = blanks.asSequence()
                    .map { it.acceptedAnswers.first() }
                    .filter { it !in blank.acceptedAnswers }
                    .distinct()
                    .toList()
                    .shuffled()
                    .take(3)
                val opts = (listOf(answer) + distractors).shuffled()
                questions.add(
                    JlptExamQuestion(
                        index = qIdx++,
                        section = JlptSection.GRAMMAR,
                        promptJp = blank.beforeBlank + "＿＿＿" + blank.afterBlank,
                        subPromptRu = "Выбери форму для пропуска.\n«${blank.translationRu}»",
                        options = opts,
                        correctIndex = opts.indexOf(answer),
                        explanationRu = "${blank.grammarTitle} · ${blank.hintRu}\n${blank.beforeBlank}$answer${blank.afterBlank}",
                    )
                )
            }

            // Section 3: Reading Comprehension (読解, 3 Qs from practical everyday notices/emails & stories)
            val practicalAll = n5CourseRepo.loadPracticalMiniTexts()
            val targetReadingJlpt = if (level >= 5) 5 else 4
            val readingPool = practicalAll.filter { it.jlpt == targetReadingJlpt }
                .ifEmpty { practicalAll }
                .shuffled()
            readingPool.take(3).forEach { mini ->
                val cq = mini.comprehensionQuestions.randomOrNull()?.shuffledForAttempt() ?: return@forEach
                val levelNote = if (level < 4) {
                    " (текст N4 для тренировки 読解)"
                } else ""
                questions.add(
                    JlptExamQuestion(
                        index = qIdx++,
                        section = JlptSection.READING,
                        promptJp = cq.questionJp,
                        subPromptRu = "${cq.questionRu}$levelNote",
                        passageJp = "【${mini.titleJp}】\n${mini.contentJp}",
                        options = cq.options,
                        correctIndex = cq.correctIndex,
                        explanationRu = "${cq.explanationRu}\nОтвет: ${cq.options.getOrNull(cq.correctIndex).orEmpty()}",
                    )
                )
            }

            val bank = ChokaiAndOutputCatalog.chokaiDialogues.filter { it.jlpt == level }
            val (brief, conversations) = bank.partition { it.lines.size == 1 }
            val chosen = brief.shuffled().take(1) + conversations.shuffled().take(3)
            chosen.shuffled().forEach { task ->
                val order = task.options.indices.shuffled()
                questions.add(
                    JlptExamQuestion(
                        index = qIdx++, section = JlptSection.LISTENING,
                        promptJp = "Аудирование N$level",
                        subPromptRu = task.questionRu,
                        audioText = task.lines.first().jp,
                        options = order.map { task.options[it] },
                        correctIndex = order.indexOf(task.correctIndex),
                        explanationRu = task.explanationRu,
                        listeningTask = task,
                    )
                )
            }
            // Only fall back to sentence corpus when no dedicated Chokai bank exists for the level
            if (chosen.isEmpty()) {
                sentPool.take(4).forEach { sent ->
                    val correctAns = sent.ru.ifBlank { sent.en }.take(64)
                    val distractors = sentPool.filter { it.id != sent.id }
                        .map { it.ru.ifBlank { it.en }.take(64) }
                        .filter { it.isNotBlank() && it != correctAns }
                        .distinct()
                        .take(3)
                    val opts = (distractors + correctAns).shuffled()
                    questions.add(
                        JlptExamQuestion(
                            index = qIdx++,
                            section = JlptSection.LISTENING,
                            promptJp = "Аудирование N$level",
                            subPromptRu = "Прослушайте фразу и выберите верный перевод:",
                            audioText = sent.jp,
                            options = opts,
                            correctIndex = opts.indexOf(correctAns),
                            explanationRu = "${sent.jp}\n→ ${sent.ru.ifBlank { sent.en }}",
                        )
                    )
                }
            }

            jlptFlow.value = JlptExamUiState(
                selectedLevel = level,
                isActive = true,
                isFinished = false,
                remainingSeconds = 18 * 60,
                questions = questions,
                currentIndex = 0,
                answers = emptyMap(),
                isLoading = false,
            )
            startExamTimer()
        }
    }

    private fun startExamTimer() {
        examTimerJob?.cancel()
        examTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val cur = jlptFlow.value
                if (!cur.isActive || cur.isFinished) break
                val nextSec = (cur.remainingSeconds - 1).coerceAtLeast(0)
                if (nextSec == 0) {
                    finishJlptExam()
                    break
                } else {
                    jlptFlow.update { it.copy(remainingSeconds = nextSec) }
                }
            }
        }
    }

    fun selectJlptOption(optionIdx: Int) {
        jlptFlow.update { cur ->
            if (!cur.isActive || cur.isFinished) return@update cur
            cur.copy(answers = cur.answers + (cur.currentIndex to optionIdx))
        }
    }

    fun playExamRecording(question: JlptExamQuestion) {
        listeningJob?.cancel()
        audioEngine.stop()
        val task = question.listeningTask
        if (task == null) {
            question.audioText?.let { audioEngine.speak(it) }
            return
        }
        listeningJob = viewModelScope.launch {
            task.lines.forEachIndexed { index, line ->
                audioEngine.speakAndAwait(line.jp, line.reading, audioKey = "chokai_${task.id}_$index")
                delay(280L)
            }
            audioEngine.speakAndAwait(task.questionJp, audioKey = "chokai_${task.id}_q")
        }
    }

    fun moveJlptQuestion(delta: Int) {
        val cur = jlptFlow.value
        if (cur.questions.isEmpty()) return
        val next = (cur.currentIndex + delta).coerceIn(0, cur.questions.lastIndex)
        jlptFlow.update { it.copy(currentIndex = next) }
        cur.questions.getOrNull(next)?.let { playExamRecording(it) }
    }

    fun finishJlptExam() {
        listeningJob?.cancel()
        audioEngine.stop()
        examTimerJob?.cancel()
        val cur = jlptFlow.value
        if (cur.isFinished || !cur.isActive) return
        val finished = cur.copy(isFinished = true)
        jlptFlow.value = finished
    }

    fun exitJlptExam() {
        listeningJob?.cancel()
        audioEngine.stop()
        examTimerJob?.cancel()
        jlptFlow.update { JlptExamUiState(selectedLevel = it.selectedLevel) }
    }

    fun mineExamLexeme(lex: Lexeme) {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepo.preferences.first()
            knowledgeRepo.mineCardToFsrs(lex, bottomUpKanji = prefs.jpdbBottomUpKanji)
            jlptFlow.update { it.copy(banner = "${lex.expression} → FSRS!") }
        }
    }

    // ==================== 4. TEXTBOOK SCHEDULES (Genki / Minna / Tobira) ====================

    fun subscribeAndQueueTextbook(preset: TextbookScheduleCatalog.SchedulePreset) {
        viewModelScope.launch(Dispatchers.IO) {
            dictionaryRepo.ensureInitialized()
            val prefs = prefsRepo.preferences.first()
            val limit = prefs.dailyNewCardLimit.coerceIn(5, 25)
            val existingKeys = knowledgeRepo.allKnowledge.first()
                .filter { it.entityType == EntityType.LEXEME }
                .map { it.entityId }
                .toSet()

            val freshSeeds = preset.seedWords
                .asSequence()
                .filter { spec ->
                    val canonical = if (spec.contains(":")) spec.replaceFirst(":", "::") else "$spec::"
                    canonical !in existingKeys
                }
                .mapNotNull { dictionaryRepo.lookupExactWithReadingSync(it) }
                .distinctBy { it.knowledgeKey }
                .filter { it.knowledgeKey !in existingKeys }
                .take(limit)
                .toList()
            val extraPool = if (freshSeeds.size < limit) {
                dictionaryRepo.loadLexemesByJlpt(preset.targetJlpt, limit = 160)
                    .filter { it.knowledgeKey !in existingKeys }
            } else emptyList()

            val batch = (freshSeeds + extraPool).distinctBy { it.knowledgeKey }.take(limit)
            val added = knowledgeRepo.queueLexemesBatch(
                lexemes = batch,
                mediaId = preset.id,
                bottomUpKanji = prefs.jpdbBottomUpKanji,
            )

            val prevSchedule = knowledgeRepo.studySchedules.first().find { it.id == preset.id }
            val totalTarget = maxOf(preset.seedWords.size, (prevSchedule?.completedCount ?: 0) + added)
            val newCompleted = ((prevSchedule?.completedCount ?: 0) + added).coerceAtMost(totalTarget)
            knowledgeRepo.upsertSchedule(
                StudySchedule(
                    id = preset.id,
                    titleRu = preset.titleRu,
                    titleEn = preset.titleEn,
                    sourceTag = preset.sourceTag,
                    levelHint = preset.levelHint,
                    dailyNewLimit = limit,
                    isActive = true,
                    completedCount = newCompleted,
                    totalCount = totalTarget,
                )
            )
            scheduleBannerFlow.value = if (added > 0) {
                "Трек «${preset.titleRu}»: добавлено $added новых слов (всего по треку: $newCompleted, лимит $limit/день)!"
            } else {
                "Трек «${preset.titleRu}»: все доступные слова этого уровня уже есть в вашем графике."
            }
        }
    }

    /** Unlocks a specific textbook chapter (words + kanji + grammar) cleanly into the Course Drip Queue. */
    fun unlockTextbookChapter(
        preset: TextbookScheduleCatalog.SchedulePreset,
        chapter: TextbookScheduleCatalog.ChapterPack,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            dictionaryRepo.ensureInitialized()
            val chapterKey = "${preset.id}_ch${chapter.chapterNumber}"
            val packItems = buildList {
                var order = 0
                chapter.grammarIds.distinct().forEach { gid ->
                    add(org.tsumugi.core.model.CoursePackItem(chapterKey, EntityType.GRAMMAR, gid, order++))
                }
                chapter.kanjiChars.distinct().forEach { ch ->
                    add(org.tsumugi.core.model.CoursePackItem(chapterKey, EntityType.KANJI_READ, ch, order++))
                }
                chapter.words.distinct().forEach { w ->
                    add(org.tsumugi.core.model.CoursePackItem(chapterKey, EntityType.LEXEME, w, order++))
                }
            }
            val newlyQueued = knowledgeRepo.unlockCoursePack(packItems)
            val prevSchedule = knowledgeRepo.studySchedules.first().find { it.id == preset.id }
            val totalTarget = maxOf(preset.seedWords.size, (prevSchedule?.completedCount ?: 0) + chapter.words.size)
            val newCompleted = ((prevSchedule?.completedCount ?: 0) + chapter.words.size).coerceAtMost(totalTarget)
            knowledgeRepo.upsertSchedule(
                StudySchedule(
                    id = preset.id,
                    titleRu = preset.titleRu,
                    titleEn = preset.titleEn,
                    sourceTag = preset.sourceTag,
                    levelHint = preset.levelHint,
                    dailyNewLimit = preset.defaultDailyLimit,
                    isActive = true,
                    completedCount = newCompleted,
                    totalCount = totalTarget,
                )
            )
            scheduleBannerFlow.value = if (newlyQueued > 0) {
                "Глава «${chapter.titleRu}»: добавлено $newlyQueued элементов (${chapter.words.size} сл. · ${chapter.kanjiChars.size} к. · ${chapter.grammarIds.size} пр.) в конвейер курса!"
            } else {
                "Глава «${chapter.titleRu}» уже открыта в конвейере курса или изучена ✓"
            }
        }
    }

    fun dismissScheduleBanner() {
        scheduleBannerFlow.value = null
    }

    override fun onCleared() {
        examTimerJob?.cancel()
        audioEngine.stop()
        super.onCleared()
    }
}

private fun Lexeme.toCrosswordSeed() = CrosswordGenerator.WordSeed(
    expression = expression,
    reading = reading,
    clueRu = glossRu.ifBlank { glossEn }.substringBefore(';').take(44),
    clueEn = glossEn.substringBefore(';').take(44),
)
