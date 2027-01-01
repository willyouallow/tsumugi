package org.tsumugi.feature.drills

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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.designsystem.PracticeGuideMode
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.KanjiStrokeData
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.LessonCompletion
import org.tsumugi.core.model.RomajiMode
import org.tsumugi.core.nlp.KanaCurriculum
import org.tsumugi.core.nlp.KanaCurriculum.KanaChar
import org.tsumugi.core.nlp.KanaCurriculum.KanaQuestion
import org.tsumugi.core.nlp.KanaCurriculum.KanaStep
import org.tsumugi.core.nlp.KanaCurriculum.QuestionType
import org.tsumugi.core.nlp.KanaCurriculum.Script
import org.tsumugi.core.nlp.KanaUtils
import javax.inject.Inject
import kotlin.random.Random

enum class KanaGatePhase {
    HUB,
    STUDY_CARDS,
    QUIZ,
    SUMMARY,
}

enum class KanaQuizKind {
    STEP,
    TRAP_HIRAGANA,
    TRAP_KATAKANA,
    TRAP_ALL,
    EXPRESS_TEST,
}

@androidx.compose.runtime.Stable
data class KanaGateUiState(
    val phase: KanaGatePhase = KanaGatePhase.HUB,
    val selectedScript: Script = Script.HIRAGANA,
    val completedMap: Map<String, LessonCompletion> = emptyMap(),
    val kanaGateSkipped: Boolean = false,
    val romajiMode: RomajiMode = RomajiMode.AUTO,
    val isJapaneseVoiceMissing: Boolean = false,
    val hasStudioVocabPack: Boolean = false,
    val audioPackDownload: org.tsumugi.core.audio.StudioAudioPackDownloader.DownloadState =
        org.tsumugi.core.audio.StudioAudioPackDownloader.DownloadState(),
    // Active step / quiz
    val quizKind: KanaQuizKind = KanaQuizKind.STEP,
    val activeStep: KanaStep? = null,
    val sessionTitleRu: String = "",
    // Phase 1: Study & Stroke Practice
    val studyIndex: Int = 0,
    val showWritingPad: Boolean = false,
    val strokeData: KanjiStrokeData? = null,
    val guideMode: PracticeGuideMode = PracticeGuideMode.GUIDED,
    val completedStrokes: Int = 0,
    val animateTrigger: Int = 0,
    val strokeFeedback: String? = null,
    val tracedChars: Set<String> = emptySet(),
    // Phase 2: Quiz & Mistake Retry
    val questions: List<KanaQuestion> = emptyList(),
    val currentQuestionIndex: Int = 0,
    val firstPassTotal: Int = 0,
    val firstPassCorrect: Int = 0,
    val missedIds: Set<String> = emptySet(),
    val isRetryPhase: Boolean = false,
    val selectedOptionIndex: Int? = null,
    val typedInput: String = "",
    val isAnswered: Boolean = false,
    val isCurrentCorrect: Boolean? = null,
    // Phase 3: Summary
    val passed: Boolean = false,
    val scorePercent: Int = 0,
    val justUnlockedGate: Boolean = false,
    val nextStepId: String? = null,
    val bannerMessage: String? = null,
) {
    val completedStepCount: Int
        get() = KanaCurriculum.completedStepCount(completedMap.keys)

    val totalStepCount: Int
        get() = KanaCurriculum.allSteps.size

    val hiraganaCompletedCount: Int
        get() {
            val expanded = KanaCurriculum.expandLegacyCompletedIds(completedMap.keys)
            return KanaCurriculum.hiraganaSteps.count { it.completionId in expanded }
        }

    val katakanaCompletedCount: Int
        get() {
            val expanded = KanaCurriculum.expandLegacyCompletedIds(completedMap.keys)
            return KanaCurriculum.katakanaSteps.count { it.completionId in expanded }
        }

    val isGatePassed: Boolean
        get() = kanaGateSkipped || KanaCurriculum.isGatePassed(completedMap.keys)

    val isExpressPassed: Boolean
        get() = KanaCurriculum.EXPRESS_TEST_ID in completedMap

    val nextRecommendedStep: KanaStep?
        get() = KanaCurriculum.nextStep(completedMap.keys)

    val currentStudyChar: KanaChar?
        get() = activeStep?.chars?.getOrNull(studyIndex)

    val currentQuestion: KanaQuestion?
        get() = questions.getOrNull(currentQuestionIndex)

    val passThresholdPercent: Int
        get() = if (quizKind == KanaQuizKind.EXPRESS_TEST) {
            KanaCurriculum.EXPRESS_PASS_PERCENT
        } else {
            KanaCurriculum.STEP_PASS_PERCENT
        }

    val quizProgressFraction: Float
        get() = if (questions.isEmpty()) 0f
        else ((currentQuestionIndex + if (isAnswered) 1 else 0).toFloat() / questions.size.toFloat()).coerceIn(0f, 1f)
}

@HiltViewModel
class KanaGateViewModel @Inject constructor(
    private val dictRepo: CoreDictionaryRepository,
    private val knowledgeRepo: KnowledgeGraphRepository,
    private val prefsRepo: UserPreferencesRepository,
    val audioEngine: TsumugiAudioEngine,
    private val audioPackDownloader: org.tsumugi.core.audio.StudioAudioPackDownloader,
) : ViewModel() {

    private val localState = MutableStateFlow(KanaGateUiState())

    private val audioStatusFlow = combine(
        audioEngine.isJapaneseVoiceMissing,
        audioEngine.hasStudioVocabPack,
        audioPackDownloader.state,
    ) { jpMissing, hasPack, dl ->
        Triple(jpMissing, hasPack, dl)
    }

    val uiState: StateFlow<KanaGateUiState> = combine(
        localState,
        knowledgeRepo.completedLessons,
        prefsRepo.preferences,
        audioStatusFlow,
    ) { local, completed, prefs, (jpMissing, hasPack, dl) ->
        local.copy(
            completedMap = completed,
            kanaGateSkipped = prefs.kanaGateSkipped,
            romajiMode = prefs.romajiMode,
            isJapaneseVoiceMissing = jpMissing,
            hasStudioVocabPack = hasPack,
            audioPackDownload = dl,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), KanaGateUiState())

    fun downloadVocabKanaAudioPack() {
        viewModelScope.launch {
            audioPackDownloader.downloadAndInstallVocabKanaPack().onSuccess { count ->
                localState.update {
                    it.copy(bannerMessage = "Студийный аудиопак установлен: $count записей Kokoro-82M (вся кана и слова N5–N3).")
                }
            }.onFailure { err ->
                localState.update {
                    it.copy(bannerMessage = "Не удалось скачать аудиопак: ${err.message ?: "ошибка сети"}")
                }
            }
        }
    }

    fun selectScript(script: Script) {
        localState.update { it.copy(selectedScript = script) }
    }

    fun dismissBanner() {
        localState.update { it.copy(bannerMessage = null) }
    }

    fun speak(text: String) {
        if (text.isNotBlank()) audioEngine.speak(text)
    }

    fun speakSlow(text: String) {
        if (text.isNotBlank()) audioEngine.speak(text, rateOverride = 0.72f)
    }

    fun returnToHub() {
        audioEngine.stop()
        localState.update {
            it.copy(
                phase = KanaGatePhase.HUB,
                activeStep = null,
                questions = emptyList(),
                currentQuestionIndex = 0,
                selectedOptionIndex = null,
                typedInput = "",
                isAnswered = false,
                isCurrentCorrect = null,
                strokeData = null,
                showWritingPad = false,
            )
        }
    }

    fun startStep(step: KanaStep, skipToQuiz: Boolean = false) {
        audioEngine.stop()
        if (skipToQuiz) {
            launchStepQuiz(step)
            return
        }
        localState.update {
            it.copy(
                phase = KanaGatePhase.STUDY_CARDS,
                quizKind = KanaQuizKind.STEP,
                activeStep = step,
                sessionTitleRu = step.titleRu,
                studyIndex = 0,
                showWritingPad = false,
                strokeData = null,
                completedStrokes = 0,
                animateTrigger = 0,
                strokeFeedback = null,
                tracedChars = emptySet(),
            )
        }
        step.chars.firstOrNull()?.let { ch ->
            if (step.kind != KanaCurriculum.StepKind.SOKUON_LONG) {
                audioEngine.speak(ch.kana)
                loadStrokeDataFor(ch.kana)
            }
        }
    }

    fun selectStudyCard(index: Int) {
        val step = localState.value.activeStep ?: return
        val clamped = index.coerceIn(0, (step.chars.size - 1).coerceAtLeast(0))
        localState.update {
            it.copy(
                studyIndex = clamped,
                completedStrokes = 0,
                strokeFeedback = null,
                strokeData = null,
            )
        }
        step.chars.getOrNull(clamped)?.let { ch ->
            if (step.kind != KanaCurriculum.StepKind.SOKUON_LONG) {
                audioEngine.speak(ch.kana)
                loadStrokeDataFor(ch.kana)
            }
        }
    }

    fun toggleWritingPad() {
        val next = !localState.value.showWritingPad
        localState.update {
            it.copy(
                showWritingPad = next,
                completedStrokes = 0,
                strokeFeedback = null,
            )
        }
        if (next && localState.value.strokeData == null) {
            localState.value.currentStudyChar?.let { loadStrokeDataFor(it.kana) }
        }
    }

    fun replayStrokeAnimation() {
        localState.update {
            it.copy(
                completedStrokes = 0,
                animateTrigger = it.animateTrigger + 1,
                strokeFeedback = null,
            )
        }
    }

    fun resetWritingPad() {
        localState.update {
            it.copy(
                completedStrokes = 0,
                strokeFeedback = null,
            )
        }
    }

    fun onStrokeEvaluated(matched: Boolean, wrongDirection: Boolean) {
        val cur = localState.value
        val strokeData = cur.strokeData ?: return
        val ch = cur.currentStudyChar ?: return
        if (matched) {
            val next = cur.completedStrokes + 1
            val done = next >= strokeData.strokeCount
            localState.update {
                it.copy(
                    completedStrokes = next,
                    tracedChars = if (done) it.tracedChars + ch.kana else it.tracedChars,
                    strokeFeedback = if (done) {
                        "Отлично! Знак ${ch.kana} прописан ✓"
                    } else {
                        "Черта $next / ${strokeData.strokeCount} ✓"
                    },
                )
            }
            if (done) {
                audioEngine.speak(ch.kana)
                viewModelScope.launch(Dispatchers.IO) {
                    knowledgeRepo.recordKanaProgress(
                        kana = ch.kana,
                        romaji = ch.romaji,
                        mnemonicRu = ch.mnemonicRu,
                        scheduleTrapReview = ch.kana in KANA_TRAP_CHARS,
                    )
                }
            }
        } else {
            localState.update {
                it.copy(
                    strokeFeedback = if (wrongDirection) {
                        "Попробуй провести черту в обратном направлении"
                    } else {
                        "Почти! Начинай с красной точки"
                    },
                )
            }
        }
    }

    private fun loadStrokeDataFor(kana: String) {
        if (kana.length != 1) {
            localState.update { it.copy(strokeData = null) }
            return
        }
        viewModelScope.launch {
            dictRepo.ensureInitialized()
            val data = withContext(Dispatchers.IO) { dictRepo.getKanjiStrokes(kana) }
            if (localState.value.currentStudyChar?.kana == kana) {
                localState.update { it.copy(strokeData = data) }
            }
        }
    }

    fun beginQuizFromStudy() {
        val step = localState.value.activeStep ?: return
        launchStepQuiz(step)
    }

    private fun launchStepQuiz(step: KanaStep) {
        val rng = Random(System.currentTimeMillis())
        val qs = KanaCurriculum.buildStepQuiz(step, rng)
        startQuizSession(
            kind = KanaQuizKind.STEP,
            step = step,
            titleRu = step.titleRu,
            questions = qs,
        )
    }

    fun startTrapBossRound(script: Script?) {
        val rng = Random(System.currentTimeMillis())
        val (kind, title) = when (script) {
            Script.HIRAGANA -> KanaQuizKind.TRAP_HIRAGANA to "Ловушки Хираганы · ぬ/め, わ/れ/ね, る/ろ"
            Script.KATAKANA -> KanaQuizKind.TRAP_KATAKANA to "Ловушки Катаканы · シ/ツ, ソ/ン, ク/ケ/タ"
            null -> KanaQuizKind.TRAP_ALL to "Все ловушки + минимальные пары"
        }
        val qs = KanaCurriculum.buildTrapRound(script, rng, size = 16)
        startQuizSession(kind = kind, step = null, titleRu = title, questions = qs)
    }

    fun startExpressTest() {
        val rng = Random(System.currentTimeMillis())
        val qs = KanaCurriculum.buildExpressTest(rng)
        startQuizSession(
            kind = KanaQuizKind.EXPRESS_TEST,
            step = null,
            titleRu = "Экспресс-тест Каны · 40 вопросов",
            questions = qs,
        )
    }

    private fun startQuizSession(
        kind: KanaQuizKind,
        step: KanaStep?,
        titleRu: String,
        questions: List<KanaQuestion>,
    ) {
        audioEngine.stop()
        localState.update {
            it.copy(
                phase = KanaGatePhase.QUIZ,
                quizKind = kind,
                activeStep = step,
                sessionTitleRu = titleRu,
                questions = questions,
                currentQuestionIndex = 0,
                firstPassTotal = questions.size,
                firstPassCorrect = 0,
                missedIds = emptySet(),
                isRetryPhase = false,
                selectedOptionIndex = null,
                typedInput = "",
                isAnswered = false,
                isCurrentCorrect = null,
            )
        }
        maybeAutoSpeakQuestion(questions.firstOrNull())
    }

    fun selectOption(index: Int) {
        val cur = localState.value
        val q = cur.currentQuestion ?: return
        if (cur.isAnswered || q.isTyping) return
        val isCorrect = index == q.correctIndex
        recordAnswer(
            question = q,
            isCorrect = isCorrect,
            selectedOptionIndex = index,
            typedInput = cur.typedInput,
        )
    }

    fun onTypedInputChanged(raw: String) {
        val cur = localState.value
        if (cur.isAnswered) return
        // Keep raw Latin or Kana cleanly without mutating mid-word Latin so user can type either Romaji or Kana
        localState.update { it.copy(typedInput = raw) }
    }

    fun submitTypedAnswer() {
        val cur = localState.value
        val q = cur.currentQuestion ?: return
        if (cur.isAnswered || !q.isTyping) return
        val isCorrect = KanaCurriculum.isTypedAnswerCorrect(q, cur.typedInput)
        recordAnswer(
            question = q,
            isCorrect = isCorrect,
            selectedOptionIndex = null,
            typedInput = cur.typedInput,
        )
    }

    private fun recordAnswer(
        question: KanaQuestion,
        isCorrect: Boolean,
        selectedOptionIndex: Int?,
        typedInput: String,
    ) {
        val cur = localState.value
        val inFirstPass = cur.currentQuestionIndex < cur.firstPassTotal
        val newFirstPassCorrect = if (inFirstPass && isCorrect) cur.firstPassCorrect + 1 else cur.firstPassCorrect
        val shouldQueueRetry = !isCorrect && cur.quizKind != KanaQuizKind.EXPRESS_TEST
        val nextQuestions = if (shouldQueueRetry) {
            cur.questions + question.copy(id = "${question.id}_retry_${cur.questions.size}")
        } else {
            cur.questions
        }
        localState.update {
            it.copy(
                questions = nextQuestions,
                firstPassCorrect = newFirstPassCorrect,
                missedIds = if (!isCorrect) it.missedIds + question.id else it.missedIds,
                selectedOptionIndex = selectedOptionIndex,
                typedInput = typedInput,
                isAnswered = true,
                isCurrentCorrect = isCorrect,
            )
        }
        question.audioText?.let { audioEngine.speak(it) }
    }

    fun nextQuestion() {
        val cur = localState.value
        val nextIdx = cur.currentQuestionIndex + 1
        if (nextIdx >= cur.questions.size) {
            finishQuiz()
            return
        }
        val nextQ = cur.questions[nextIdx]
        localState.update {
            it.copy(
                currentQuestionIndex = nextIdx,
                isRetryPhase = nextIdx >= it.firstPassTotal,
                selectedOptionIndex = null,
                typedInput = "",
                isAnswered = false,
                isCurrentCorrect = null,
            )
        }
        maybeAutoSpeakQuestion(nextQ)
    }

    private fun maybeAutoSpeakQuestion(q: KanaQuestion?) {
        if (q == null) return
        if (q.type == QuestionType.LISTEN || q.type == QuestionType.MINIMAL_PAIR) {
            q.audioText?.let { audioEngine.speak(it) }
        }
    }

    private fun finishQuiz() {
        val cur = uiState.value
        val total = cur.firstPassTotal.coerceAtLeast(1)
        val score = ((cur.firstPassCorrect * 100f) / total).toInt().coerceIn(0, 100)
        val threshold = cur.passThresholdPercent
        val passed = score >= threshold

        val completionKey = when (cur.quizKind) {
            KanaQuizKind.STEP -> cur.activeStep?.completionId
            KanaQuizKind.EXPRESS_TEST -> KanaCurriculum.EXPRESS_TEST_ID
            KanaQuizKind.TRAP_HIRAGANA -> "kana_boss_hiragana"
            KanaQuizKind.TRAP_KATAKANA -> "kana_boss_katakana"
            KanaQuizKind.TRAP_ALL -> "kana_boss_all"
        }

        val wasGatePassedBefore = cur.isGatePassed
        val simulatedAfter = if (passed && completionKey != null) {
            cur.completedMap.keys + completionKey
        } else {
            cur.completedMap.keys
        }
        val nowGatePassed = cur.kanaGateSkipped || KanaCurriculum.isGatePassed(simulatedAfter)
        val justUnlocked = !wasGatePassedBefore && nowGatePassed
        val nextStep = KanaCurriculum.nextStep(simulatedAfter)

        localState.update {
            it.copy(
                phase = KanaGatePhase.SUMMARY,
                scorePercent = score,
                passed = passed,
                justUnlockedGate = justUnlocked,
                nextStepId = nextStep?.id,
            )
        }

        if (passed && completionKey != null) {
            viewModelScope.launch(Dispatchers.IO) {
                knowledgeRepo.markLessonCompleted(
                    lessonId = completionKey,
                    scorePercent = score,
                )
                if (cur.quizKind == KanaQuizKind.STEP) {
                    cur.activeStep?.chars?.forEach { ch ->
                        if (ch.kana.length == 1 && ch.kana !in setOf("っ", "ッ", "ー")) {
                            knowledgeRepo.recordKanaProgress(
                                kana = ch.kana,
                                romaji = ch.romaji,
                                mnemonicRu = ch.mnemonicRu,
                                scheduleTrapReview = ch.kana in KANA_TRAP_CHARS,
                            )
                        }
                    }
                }
            }
        }
    }

    fun skipKanaGate() {
        viewModelScope.launch {
            prefsRepo.setKanaGateSkipped(true)
            localState.update {
                it.copy(
                    bannerMessage = "Ворота Каны открыты. Ромадзи в уроках N5+ скрыт автоматически (режим «Авто»).",
                )
            }
        }
    }

    fun resetSkipGate() {
        viewModelScope.launch {
            prefsRepo.setKanaGateSkipped(false)
            localState.update {
                it.copy(
                    bannerMessage = "Пропуск снят — можно спокойно пройти шаги Каны или экспресс-тест.",
                )
            }
        }
    }

    fun liveKanaPreview(raw: String, expectedKana: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hira = KanaUtils.romajiToHiraganaLive(trimmed)
        val isExpectedKatakana = expectedKana.any { KanaUtils.isKatakana(it) && it != 'ー' }
        return if (isExpectedKatakana) KanaUtils.hiraganaToKatakana(hira) else hira
    }

    override fun onCleared() {
        audioEngine.stop()
        super.onCleared()
    }

    companion object {
        /** Visual trap kana pairs/triplets that benefit from 24h FSRS retention reviews. */
        private val KANA_TRAP_CHARS = setOf(
            "シ", "ツ", "ソ", "ン",
            "ぬ", "め", "わ", "れ", "ね", "る", "ろ",
            "ク", "ケ", "タ",
        )
    }
}
