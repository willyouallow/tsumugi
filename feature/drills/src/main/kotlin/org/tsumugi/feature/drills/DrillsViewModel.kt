package org.tsumugi.feature.drills

import androidx.compose.runtime.Immutable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.tsumugi.core.audio.ShadowingRecorder
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.N5CourseRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.ExampleSentence
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.nlp.JapaneseConjugator
import org.tsumugi.core.nlp.JapaneseCountersEngine
import javax.inject.Inject
import kotlin.random.Random

data class PitchMinimalPair(
    val wordA: String,
    val reading: String,
    val pitchA: String,
    val meaningARu: String,
    val wordB: String,
    val pitchB: String,
    val meaningBRu: String,
    val withParticleGa: Boolean = true,
)

@Immutable
data class DrillsUiState(
    val statusBanner: String? = null,
    // Conjugation drill + filters
    val conjJlptFilter: Int = 0, // 0 = All, 5 = N5, 4 = N4, 3 = N3
    val conjFormFilter: JapaneseConjugator.TargetForm? = null,
    val conjWord: JapaneseConjugator.DrillWord = JapaneseConjugator.DRILL_BANK.first(),
    val conjForm: JapaneseConjugator.TargetForm = JapaneseConjugator.TargetForm.TE_FORM,
    val conjAnswer: JapaneseConjugator.ConjugationResult = JapaneseConjugator.conjugate(
        JapaneseConjugator.DRILL_BANK.first(),
        JapaneseConjugator.TargetForm.TE_FORM,
    ),
    val conjOptions: List<String> = emptyList(),
    val conjSelectedOption: String? = null,
    val conjMinedToFsrs: Boolean = false,
    val conjStreak: Int = 0,
    val conjTotalCorrect: Int = 0,
    // Counters drill
    val selectedCounter: JapaneseCountersEngine.CounterType? = null,
    val counterQuestion: JapaneseCountersEngine.CounterQuestion = JapaneseCountersEngine.formatCounter(
        JapaneseCountersEngine.CounterType.HON, 3
    ),
    val counterOptions: List<String> = emptyList(),
    val counterSelected: String? = null,
    val counterStreak: Int = 0,
    // Pitch & Shadowing
    val pitchPair: PitchMinimalPair = PITCH_MINIMAL_PAIRS.first(),
    val pitchTargetIsA: Boolean = true,
    val pitchRevealed: Boolean = false,
    val pitchCorrect: Boolean? = null,
    val pitchStreak: Int = 0,
    val shadowingJlpt: Int = 0, // 0 = Studio Course Dialogues (Opus), 5/4/3 = Tatoeba
    val shadowingSentences: List<ExampleSentence> = emptyList(),
    val shadowingIndex: Int = 0,
    val referencePitchContour: List<Float> = emptyList(),
    val isRecordingShadowing: Boolean = false,
    val lastTake: ShadowingRecorder.ShadowingTake? = null,
    val lastPitchSimilarity: Int? = null,
    // Feature #4: 自動詞/他動詞 2-Button Blitz
    val transModeEnabled: Boolean = false,
    val transJlptFilter: Int = 0, // 0 = All, 5 = N5, 4 = N4, 3 = N3
    val transPair: org.tsumugi.core.nlp.TransitivityPairsCatalog.TransitivityPair = org.tsumugi.core.nlp.TransitivityPairsCatalog.pairs.first(),
    val transAskTransitive: Boolean = true,
    val transFlipOrder: Boolean = false,
    val transSelectedIsTransitive: Boolean? = null,
    val transMinedToFsrs: Boolean = false,
    val transStreak: Int = 0,
    val transCorrectCount: Int = 0,
    // Feature #7: Numbiro-style 60-sec Blind Audio Numbers Blitz
    val audioBlitzModeEnabled: Boolean = false,
    val audioBlitzCategory: org.tsumugi.core.nlp.NumberAudioBlitzEngine.Category = org.tsumugi.core.nlp.NumberAudioBlitzEngine.Category.MIXED,
    val audioBlitzRunning: Boolean = false,
    val audioBlitzFinished: Boolean = false,
    val audioBlitzSecondsLeft: Int = 60,
    val audioBlitzQuestion: org.tsumugi.core.nlp.NumberAudioBlitzEngine.BlitzQuestion = org.tsumugi.core.nlp.NumberAudioBlitzEngine.generatePrice(),
    val audioBlitzInput: String = "",
    val audioBlitzLastResult: Boolean? = null,
    val audioBlitzLastQuestion: org.tsumugi.core.nlp.NumberAudioBlitzEngine.BlitzQuestion? = null,
    val audioBlitzCorrect: Int = 0,
    val audioBlitzAttempts: Int = 0,
    val audioBlitzBestScore: Int = 0,
    val audioBlitzHistory: List<Pair<org.tsumugi.core.nlp.NumberAudioBlitzEngine.BlitzQuestion, Boolean>> = emptyList(),
)

@HiltViewModel
class DrillsViewModel @Inject constructor(
    private val dictionaryRepo: CoreDictionaryRepository,
    private val n5CourseRepo: N5CourseRepository,
    private val knowledgeRepo: KnowledgeGraphRepository,
    private val prefsRepo: UserPreferencesRepository,
    val audioEngine: TsumugiAudioEngine,
    private val shadowingRecorder: ShadowingRecorder,
) : ViewModel() {

    private val mutableUi = MutableStateFlow(DrillsUiState())
    val uiState: StateFlow<DrillsUiState> = mutableUi.asStateFlow()
    private var audioBlitzTimerJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            dictionaryRepo.ensureInitialized()
            val savedBest = knowledgeRepo.userNotesMap.first()["progress_audio_blitz_best"]
                ?.customNote?.trim()?.toIntOrNull() ?: 0
            if (savedBest > 0) {
                mutableUi.value = mutableUi.value.copy(
                    audioBlitzBestScore = maxOf(mutableUi.value.audioBlitzBestScore, savedBest),
                )
            }
            loadShadowingSentences(0)
        }
        nextConjugation()
        nextTransitivityPair()
        nextCounter()
        nextPitchPair()
    }

    private fun persistAudioBlitzBestIfHigher(score: Int) {
        val prevBest = mutableUi.value.audioBlitzBestScore
        val nextBest = maxOf(prevBest, score)
        if (nextBest > prevBest || (score > 0 && score == nextBest)) {
            viewModelScope.launch(Dispatchers.IO) {
                knowledgeRepo.saveUserNote("progress_audio_blitz_best", "", nextBest.toString())
            }
        }
    }

    fun dismissBanner() {
        mutableUi.value = mutableUi.value.copy(statusBanner = null)
    }

    // ---------- Feature #4: 自動詞 (が) ↔ 他動詞 (を) 2-Button Blitz ----------

    fun setTransModeEnabled(enabled: Boolean) {
        mutableUi.value = mutableUi.value.copy(transModeEnabled = enabled)
    }

    fun setTransJlptFilter(jlpt: Int) {
        mutableUi.value = mutableUi.value.copy(transJlptFilter = jlpt)
        nextTransitivityPair()
    }

    fun nextTransitivityPair() {
        val cur = mutableUi.value
        val pool = if (cur.transJlptFilter == 0) {
            org.tsumugi.core.nlp.TransitivityPairsCatalog.pairs
        } else {
            org.tsumugi.core.nlp.TransitivityPairsCatalog.pairs
                .filter { it.jlpt == cur.transJlptFilter }
                .ifEmpty { org.tsumugi.core.nlp.TransitivityPairsCatalog.pairs }
        }
        val next = pool.filter { it.id != cur.transPair.id }.ifEmpty { pool }.random()
        mutableUi.value = cur.copy(
            transPair = next,
            transAskTransitive = Random.nextBoolean(),
            transFlipOrder = Random.nextBoolean(),
            transSelectedIsTransitive = null,
            transMinedToFsrs = false,
        )
    }

    fun answerTransitivity(pickedTransitive: Boolean) {
        val cur = mutableUi.value
        if (cur.transSelectedIsTransitive != null) return
        val ok = pickedTransitive == cur.transAskTransitive
        val spokenPhrase = if (cur.transAskTransitive) cur.transPair.transitivePhraseJp else cur.transPair.intransitivePhraseJp
        audioEngine.speak(spokenPhrase)
        mutableUi.value = cur.copy(
            transSelectedIsTransitive = pickedTransitive,
            transStreak = if (ok) cur.transStreak + 1 else 0,
            transCorrectCount = if (ok) cur.transCorrectCount + 1 else cur.transCorrectCount,
        )
    }

    fun mineCurrentTransitivityPair() {
        val cur = mutableUi.value
        if (cur.transMinedToFsrs) return
        mutableUi.value = cur.copy(transMinedToFsrs = true)
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepo.preferences.first()
            val p = cur.transPair
            val intransLex = dictionaryRepo.lookupExactWithReadingSync(p.intransitiveKanji, p.intransitiveReading)
                ?: Lexeme(0L, p.intransitiveKanji, p.intransitiveReading, "intransitive verb", "", p.intransitiveMeaningRu, jlpt = p.jlpt)
            val transLex = dictionaryRepo.lookupExactWithReadingSync(p.transitiveKanji, p.transitiveReading)
                ?: Lexeme(0L, p.transitiveKanji, p.transitiveReading, "transitive verb", "", p.transitiveMeaningRu, jlpt = p.jlpt)
            knowledgeRepo.mineCardToFsrs(intransLex, sentenceJp = p.intransitivePhraseJp, mediaId = "transitivity_drill", bottomUpKanji = prefs.jpdbBottomUpKanji)
            knowledgeRepo.mineCardToFsrs(transLex, sentenceJp = p.transitivePhraseJp, mediaId = "transitivity_drill", bottomUpKanji = prefs.jpdbBottomUpKanji)
        }
    }

    // ---------- Feature #7: Numbiro-Style 60-Sec Blind Audio Numbers Blitz ----------

    fun setAudioBlitzModeEnabled(enabled: Boolean) {
        if (!enabled) stopAudioBlitz()
        mutableUi.value = mutableUi.value.copy(audioBlitzModeEnabled = enabled)
    }

    fun setAudioBlitzCategory(cat: org.tsumugi.core.nlp.NumberAudioBlitzEngine.Category) {
        mutableUi.value = mutableUi.value.copy(audioBlitzCategory = cat)
        if (mutableUi.value.audioBlitzRunning) {
            startAudioBlitz()
        }
    }

    fun startAudioBlitz() {
        audioBlitzTimerJob?.cancel()
        val cat = mutableUi.value.audioBlitzCategory
        val firstQ = org.tsumugi.core.nlp.NumberAudioBlitzEngine.generate(cat)
        mutableUi.value = mutableUi.value.copy(
            audioBlitzRunning = true,
            audioBlitzFinished = false,
            audioBlitzSecondsLeft = 60,
            audioBlitzQuestion = firstQ,
            audioBlitzInput = "",
            audioBlitzLastResult = null,
            audioBlitzLastQuestion = null,
            audioBlitzCorrect = 0,
            audioBlitzAttempts = 0,
            audioBlitzHistory = emptyList(),
        )
        audioEngine.speak(firstQ.displayKanji, firstQ.readingKana, preferReadingForTts = true)
        audioBlitzTimerJob = viewModelScope.launch {
            while (mutableUi.value.audioBlitzRunning && mutableUi.value.audioBlitzSecondsLeft > 0) {
                kotlinx.coroutines.delay(1_000L)
                if (!mutableUi.value.audioBlitzRunning) break
                // Pause countdown while TTS/Kokoro is actively synthesizing/speaking so slower devices aren't penalized
                if (audioEngine.isSpeaking.value) continue
                val nextSec = (mutableUi.value.audioBlitzSecondsLeft - 1).coerceAtLeast(0)
                if (nextSec == 0) {
                    val cur = mutableUi.value
                    val best = maxOf(cur.audioBlitzBestScore, cur.audioBlitzCorrect)
                    audioEngine.stop()
                    mutableUi.value = cur.copy(
                        audioBlitzSecondsLeft = 0,
                        audioBlitzRunning = false,
                        audioBlitzFinished = true,
                        audioBlitzBestScore = best,
                    )
                    persistAudioBlitzBestIfHigher(best)
                } else {
                    mutableUi.value = mutableUi.value.copy(audioBlitzSecondsLeft = nextSec)
                }
            }
        }
    }

    fun stopAudioBlitz() {
        audioBlitzTimerJob?.cancel()
        audioBlitzTimerJob = null
        audioEngine.stop()
        val cur = mutableUi.value
        val best = maxOf(cur.audioBlitzBestScore, cur.audioBlitzCorrect)
        mutableUi.value = cur.copy(
            audioBlitzRunning = false,
            audioBlitzBestScore = best,
        )
        if (best > cur.audioBlitzBestScore) {
            persistAudioBlitzBestIfHigher(best)
        }
    }

    fun replayAudioBlitz(slow: Boolean = false) {
        val q = mutableUi.value.audioBlitzQuestion
        audioEngine.speak(
            text = q.displayKanji,
            reading = q.readingKana,
            rateOverride = if (slow) 0.74f else 1.0f,
            preferReadingForTts = true,
        )
    }

    fun onAudioBlitzDigit(digit: String) {
        val cur = mutableUi.value
        if (!cur.audioBlitzRunning || cur.audioBlitzSecondsLeft <= 0 || cur.audioBlitzInput.length >= 8) return
        mutableUi.value = cur.copy(audioBlitzInput = cur.audioBlitzInput + digit)
    }

    fun onAudioBlitzBackspace() {
        val cur = mutableUi.value
        if (!cur.audioBlitzRunning || cur.audioBlitzSecondsLeft <= 0 || cur.audioBlitzInput.isEmpty()) return
        mutableUi.value = cur.copy(audioBlitzInput = cur.audioBlitzInput.dropLast(1))
    }

    fun submitAudioBlitzAnswer() {
        val cur = mutableUi.value
        if (!cur.audioBlitzRunning || cur.audioBlitzSecondsLeft <= 0 || cur.audioBlitzInput.isEmpty()) return
        val q = cur.audioBlitzQuestion
        val ok = org.tsumugi.core.nlp.NumberAudioBlitzEngine.isAnswerCorrect(q, cur.audioBlitzInput)
        val nextQ = org.tsumugi.core.nlp.NumberAudioBlitzEngine.generate(cur.audioBlitzCategory)
        val nextCorrect = if (ok) cur.audioBlitzCorrect + 1 else cur.audioBlitzCorrect
        val nextBest = maxOf(cur.audioBlitzBestScore, nextCorrect)
        mutableUi.value = cur.copy(
            audioBlitzQuestion = nextQ,
            audioBlitzInput = "",
            audioBlitzLastResult = ok,
            audioBlitzLastQuestion = q,
            audioBlitzCorrect = nextCorrect,
            audioBlitzAttempts = cur.audioBlitzAttempts + 1,
            audioBlitzBestScore = nextBest,
            audioBlitzHistory = (listOf(q to ok) + cur.audioBlitzHistory).take(8),
        )
        if (nextBest > cur.audioBlitzBestScore) {
            persistAudioBlitzBestIfHigher(nextBest)
        }
        if (mutableUi.value.audioBlitzRunning && mutableUi.value.audioBlitzSecondsLeft > 0) {
            audioEngine.speak(nextQ.displayKanji, nextQ.readingKana, preferReadingForTts = true)
        }
    }

    // ---------- Conjugation Drill (Level & Form Filters + Knowledge Graph Sync) ----------

    fun setConjJlptFilter(jlpt: Int) {
        mutableUi.value = mutableUi.value.copy(conjJlptFilter = jlpt)
        nextConjugation()
    }

    fun setConjFormFilter(form: JapaneseConjugator.TargetForm?) {
        mutableUi.value = mutableUi.value.copy(conjFormFilter = form)
        nextConjugation()
    }

    fun nextConjugation() {
        val cur = mutableUi.value
        val byLevel = if (cur.conjJlptFilter == 0) {
            JapaneseConjugator.DRILL_BANK
        } else {
            JapaneseConjugator.DRILL_BANK.filter { it.jlpt == cur.conjJlptFilter }
                .ifEmpty { JapaneseConjugator.DRILL_BANK }
        }
        val targetForm = cur.conjFormFilter
        val pool = if (targetForm != null) {
            byLevel.filter { targetForm in JapaneseConjugator.availableFormsFor(it) }
                .ifEmpty { JapaneseConjugator.DRILL_BANK.filter { targetForm in JapaneseConjugator.availableFormsFor(it) } }
                .ifEmpty { byLevel }
        } else {
            byLevel
        }

        val word = pool.random()
        val forms = JapaneseConjugator.availableFormsFor(word)
        val form = if (targetForm != null && targetForm in forms) targetForm else forms.random()
        val answer = JapaneseConjugator.conjugate(word, form)

        val distractors = forms
            .filter { it != form }
            .shuffled()
            .map { JapaneseConjugator.conjugate(word, it).readingForm }
            .filter { it != answer.readingForm }
            .distinct()
            .take(3)
        val options = (distractors + answer.readingForm).shuffled()

        mutableUi.value = cur.copy(
            conjWord = word,
            conjForm = form,
            conjAnswer = answer,
            conjOptions = options,
            conjSelectedOption = null,
            conjMinedToFsrs = false,
        )
    }

    fun answerConjugation(option: String) {
        val cur = mutableUi.value
        if (cur.conjSelectedOption != null) return
        val ok = option == cur.conjAnswer.readingForm
        audioEngine.speak(cur.conjAnswer.kanjiForm, cur.conjAnswer.readingForm)
        val nextStreak = if (ok) cur.conjStreak + 1 else 0
        mutableUi.value = cur.copy(
            conjSelectedOption = option,
            conjStreak = nextStreak,
            conjTotalCorrect = if (ok) cur.conjTotalCorrect + 1 else cur.conjTotalCorrect,
        )
    }

    fun mineCurrentConjugationWord() {
        val cur = mutableUi.value
        if (cur.conjMinedToFsrs) return
        mutableUi.value = cur.copy(conjMinedToFsrs = true)
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepo.preferences.first()
            val dictLex = dictionaryRepo.lookupExactWithReadingSync(cur.conjWord.kanji, cur.conjWord.reading)
            val lexeme = dictLex ?: Lexeme(
                id = 0L,
                expression = cur.conjWord.kanji,
                reading = cur.conjWord.reading,
                pos = cur.conjWord.wordClass.labelEn,
                glossEn = cur.conjWord.meaningEn,
                glossRu = cur.conjWord.meaningRu,
                jlpt = cur.conjWord.jlpt,
            )
            val example = "${cur.conjWord.kanji} → ${cur.conjAnswer.kanjiForm}（${cur.conjForm.labelRu}）"
            knowledgeRepo.mineCardToFsrs(
                lexeme = lexeme,
                sentenceJp = example,
                mediaId = "conjugation_drill",
                bottomUpKanji = prefs.jpdbBottomUpKanji,
            )
        }
    }

    // ---------- Counters & Numbers Drill ----------

    fun selectCounterFilter(type: JapaneseCountersEngine.CounterType?) {
        mutableUi.value = mutableUi.value.copy(selectedCounter = type)
        nextCounter(type)
    }

    fun nextCounter(overrideType: JapaneseCountersEngine.CounterType? = mutableUi.value.selectedCounter) {
        val type = overrideType ?: JapaneseCountersEngine.CounterType.entries.random()
        val n = if (type == JapaneseCountersEngine.CounterType.NUMBERS) {
            listOf(14, 38, 125, 300, 365, 600, 800, 1200, 3000, 4850, 8000, 12500).random()
        } else {
            Random.nextInt(type.minN, type.maxN + 1)
        }
        val q = JapaneseCountersEngine.formatCounter(type, n)

        val wrongPool = buildList {
            for (candN in type.minN..type.maxN) {
                if (candN != n && type != JapaneseCountersEngine.CounterType.NUMBERS) {
                    add(JapaneseCountersEngine.formatCounter(type, candN).readingHiragana)
                }
            }
            // Add plausible naive non-mutated traps for euphonic counters!
            val baseNum = JapaneseCountersEngine.numberToKana(n)
            when (type) {
                JapaneseCountersEngine.CounterType.HON -> add("${baseNum}ほん")
                JapaneseCountersEngine.CounterType.HIKI -> add("${baseNum}ひき")
                JapaneseCountersEngine.CounterType.HAI -> add("${baseNum}はい")
                JapaneseCountersEngine.CounterType.FUN -> add("${baseNum}ふん")
                JapaneseCountersEngine.CounterType.NIN -> add("${baseNum}にん")
                JapaneseCountersEngine.CounterType.NICHI -> add("${baseNum}にち")
                JapaneseCountersEngine.CounterType.NUMBERS -> {
                    add(JapaneseCountersEngine.numberToKana((n + 100).coerceAtMost(9999)))
                    add(JapaneseCountersEngine.numberToKana((n + 30).coerceAtMost(9999)))
                    add(JapaneseCountersEngine.numberToKana((n - 10).coerceAtLeast(12)))
                }
                else -> Unit
            }
        }.filter { it != q.readingHiragana }.distinct().shuffled().take(3)

        val options = (wrongPool + q.readingHiragana).shuffled()
        mutableUi.value = mutableUi.value.copy(
            counterQuestion = q,
            counterOptions = options,
            counterSelected = null,
        )
    }

    fun answerCounter(option: String) {
        val cur = mutableUi.value
        if (cur.counterSelected != null) return
        val ok = option == cur.counterQuestion.readingHiragana
        audioEngine.speak(
            text = cur.counterQuestion.displayKanji,
            reading = cur.counterQuestion.readingHiragana,
            preferReadingForTts = true,
        )
        val nextStreak = if (ok) cur.counterStreak + 1 else 0
        mutableUi.value = cur.copy(
            counterSelected = option,
            counterStreak = nextStreak,
        )
    }

    // ---------- Pitch Accent Minimal Pairs & Shadowing Studio ----------

    fun nextPitchPair() {
        val pair = PITCH_MINIMAL_PAIRS.random()
        val isA = Random.nextBoolean()
        mutableUi.value = mutableUi.value.copy(
            pitchPair = pair,
            pitchTargetIsA = isA,
            pitchRevealed = false,
            pitchCorrect = null,
        )
    }

    fun playCurrentPitchTarget() {
        val cur = mutableUi.value
        val targetWord = if (cur.pitchTargetIsA) cur.pitchPair.wordA else cur.pitchPair.wordB
        val spokenText = if (cur.pitchPair.withParticleGa) "${targetWord}が" else targetWord
        val spokenReading = if (cur.pitchPair.withParticleGa) "${cur.pitchPair.reading}が" else cur.pitchPair.reading
        audioEngine.speak(spokenText, spokenReading, rateOverride = 0.85f)
    }

    fun answerPitchPair(choseA: Boolean) {
        val cur = mutableUi.value
        if (cur.pitchRevealed) return
        val ok = choseA == cur.pitchTargetIsA
        val nextStreak = if (ok) cur.pitchStreak + 1 else 0
        mutableUi.value = cur.copy(
            pitchRevealed = true,
            pitchCorrect = ok,
            pitchStreak = nextStreak,
        )
    }

    fun loadShadowingSentences(jlpt: Int) {
        viewModelScope.launch {
            val list = if (jlpt == 0) {
                val lessons = n5CourseRepo.loadAllLessons() + n5CourseRepo.loadAllN4Lessons()
                lessons.flatMap { lesson ->
                    lesson.dialogue.mapIndexed { idx, line ->
                        ExampleSentence(
                            id = (lesson.number * 100L + idx),
                            jp = line.jp,
                            reading = line.reading,
                            en = "${line.speaker} (N${lesson.jlpt} L${lesson.number})",
                            ru = "${line.speaker}: ${line.naturalRu}",
                            jlptHint = lesson.jlpt,
                        )
                    }
                }.shuffled().take(36)
            } else {
                dictionaryRepo.getSampleSentences(jlptLevel = jlpt, limit = 30)
            }
            val first = list.firstOrNull()
            val refContour = kotlinx.coroutines.withContext(Dispatchers.IO) {
                first?.let { audioEngine.referencePitch(it.jp, it.reading) }.orEmpty()
            }
            mutableUi.value = mutableUi.value.copy(
                shadowingJlpt = jlpt,
                shadowingSentences = list,
                shadowingIndex = 0,
                referencePitchContour = refContour,
                lastTake = null,
                lastPitchSimilarity = null,
            )
        }
    }

    fun nextShadowingSentence() {
        val cur = mutableUi.value
        if (cur.shadowingSentences.isEmpty() || cur.isRecordingShadowing) return
        val nextIdx = (cur.shadowingIndex + 1) % cur.shadowingSentences.size
        val nextSent = cur.shadowingSentences[nextIdx]
        mutableUi.value = cur.copy(
            shadowingIndex = nextIdx,
            referencePitchContour = emptyList(),
            lastTake = null,
            lastPitchSimilarity = null,
        )
        viewModelScope.launch {
            val ref = kotlinx.coroutines.withContext(Dispatchers.IO) {
                audioEngine.referencePitch(nextSent.jp, nextSent.reading)
            }
            if (mutableUi.value.shadowingIndex == nextIdx) {
                mutableUi.value = mutableUi.value.copy(referencePitchContour = ref)
            }
        }
    }

    fun speakShadowingSentence(slow: Boolean) {
        val cur = mutableUi.value
        val sent = cur.shadowingSentences.getOrNull(cur.shadowingIndex) ?: return
        audioEngine.speak(sent.jp, sent.reading, rateOverride = if (slow) 0.72f else 0.96f)
    }

    fun toggleShadowingRecording() {
        if (mutableUi.value.isRecordingShadowing) {
            shadowingRecorder.stopRecording()
            return
        }
        viewModelScope.launch {
            mutableUi.value = mutableUi.value.copy(isRecordingShadowing = true, lastTake = null, lastPitchSimilarity = null)
            val take = shadowingRecorder.recordUntilStopped(maxDurationMs = 7_500L)
            val ref = mutableUi.value.referencePitchContour
            val similarity = take?.let { shadowingRecorder.computePitchSimilarity(it.pitchContour, ref) }
            mutableUi.value = mutableUi.value.copy(
                isRecordingShadowing = false,
                lastTake = take,
                lastPitchSimilarity = similarity,
            )
        }
    }

    fun playLastShadowingTake() {
        val take = mutableUi.value.lastTake ?: return
        viewModelScope.launch {
            shadowingRecorder.playTake(take)
        }
    }

    override fun onCleared() {
        audioBlitzTimerJob?.cancel()
        shadowingRecorder.stopRecording()
        audioEngine.stop()
        super.onCleared()
    }
}

val PITCH_MINIMAL_PAIRS = listOf(
    PitchMinimalPair("雨", "あめ", "1", "дождь [Аꜜмэ + га]", "飴", "0", "конфета [аМЭ + ГА]", withParticleGa = true),
    PitchMinimalPair("箸", "はし", "1", "палочки [ХАꜜси + га]", "橋", "2", "мост [хаСИꜜ + га]", withParticleGa = true),
    PitchMinimalPair("橋", "はし", "2", "мост [хаСИꜜ + га]", "端", "0", "край [хаСИ + ГА]", withParticleGa = true),
    PitchMinimalPair("牡蠣", "かき", "1", "устрица [КАꜜки + га]", "柿", "0", "хурма [каКИ + ГА]", withParticleGa = true),
    PitchMinimalPair("花", "はな", "2", "цветок [хаНАꜜ + га]", "鼻", "0", "нос [хаНА + ГА]", withParticleGa = true),
    PitchMinimalPair("鮭", "さけ", "1", "лосось [САꜜкэ + га]", "酒", "0", "саке [саКЭ + ГА]", withParticleGa = true),
    PitchMinimalPair("神", "かみ", "1", "божество [КАꜜми + га]", "紙", "2", "бумага [каМИꜜ + га]", withParticleGa = true),
    PitchMinimalPair("切る", "きる", "1", "резать [КИꜜру]", "着る", "0", "надевать [киРУ]", withParticleGa = false),
    PitchMinimalPair("帰る", "かえる", "1", "возвращаться [КАꜜэру]", "変える", "0", "менять [каЭРУ]", withParticleGa = false),
    PitchMinimalPair("熱い", "あつい", "2", "горячий [аЦУꜜй]", "厚い", "0", "толстый [аЦУЙ]", withParticleGa = false),
    PitchMinimalPair("今", "いま", "1", "сейчас [Иꜜма]", "居間", "2", "гостиная [иМАꜜ]", withParticleGa = false),
    PitchMinimalPair("今朝", "けさ", "1", "сегодня утром [КЭꜜса]", "袈裟", "0", "ряса монаха [кэСА]", withParticleGa = false),
    PitchMinimalPair("日本", "にほん", "2", "Япония [ниХОꜜн]", "二本", "1", "две штуки [НИꜜхон]", withParticleGa = false),
    PitchMinimalPair("朝", "あさ", "1", "утро [Аꜜса + га]", "麻", "2", "лён / конопля [аСАꜜ + га]", withParticleGa = true),
    PitchMinimalPair("秋", "あき", "1", "осень [Аꜜки + га]", "空き", "0", "свободное место [аКИ + ГА]", withParticleGa = true),
    PitchMinimalPair("亀", "かめ", "1", "черепаха [КАꜜмэ + га]", "瓶", "0", "кувшин [каМЭ + ГА]", withParticleGa = true),
    PitchMinimalPair("雲", "くも", "1", "облако [КУꜜмо + га]", "蜘蛛", "0", "паук [куМО + ГА]", withParticleGa = true),
    PitchMinimalPair("雪", "ゆき", "2", "снег [юКИꜜ + га]", "行き", "0", "поездка туда [юКИ + ГА]", withParticleGa = true),
    PitchMinimalPair("夜", "よる", "1", "ночь [Ёꜜру]", "寄る", "0", "заглядывать [ёРУ]", withParticleGa = false),
    PitchMinimalPair("書く", "かく", "1", "писать [КАꜜку]", "欠く", "0", "недоставать [каКУ]", withParticleGa = false),
)
