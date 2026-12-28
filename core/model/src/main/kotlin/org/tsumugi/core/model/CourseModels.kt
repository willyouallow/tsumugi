package org.tsumugi.core.model

import kotlinx.serialization.Serializable

/**
 * Structured JSON-backed N5 (and future v4.1 N4) Course Content models.
 * Assets live under `app/src/main/assets/course/n5/`:
 *  - `lesson_01.json` .. `lesson_25.json` -> [N5CourseLesson]
 *  - `story_m1.json` .. `story_m5.json` -> [N5StoryAsset]
 *  - `checkpoint_m1.json` .. `checkpoint_m5.json` -> [N5CheckpointAsset]
 */
/** Passing a checkpoint skips its module in recommendations only. */
fun List<N5CourseLesson>.nextCourseLesson(
    completed: Set<String>,
    passedModules: Set<String>,
): N5CourseLesson? = firstOrNull { it.id !in completed && it.moduleId !in passedModules }

@Serializable
data class N5CourseLesson(
    val id: String,
    val number: Int,
    val moduleId: String,
    val moduleNumber: Int,
    val jlpt: Int = 5,
    val estimatedMinutes: Int = 12,
    val titleRu: String,
    val titleJp: String,
    val subtitleRu: String,
    val canDoRu: String = "",
    val grammarIds: List<String> = emptyList(),
    val vocabKeys: List<String> = emptyList(),
    val kanjiChars: List<String> = emptyList(),
    val linkedStoryId: String = "",
    val theorySlides: List<N5TheorySlide> = emptyList(),
    val dialogue: List<N5DialogueLine> = emptyList(),
    val conjugationDrillSpecs: List<N5ConjugationDrillSpec> = emptyList(),
    val exercises: List<N5Exercise> = emptyList(),
)

@Serializable
data class N5Example(
    val jp: String,
    val reading: String = "",
    val literalRu: String = "",
    val naturalRu: String,
    val speakerId: String = "",
    val sceneRu: String = "",
    val audioReading: String = "",
)

@Serializable
data class N5TheorySlide(
    val headingRu: String,
    val bodyRu: String,
    val formulaBox: String = "",
    val examples: List<N5Example> = emptyList(),
    val commonMistakeRu: String = "",
)

@Serializable
data class N5DialogueLine(
    val speaker: String,
    val jp: String,
    val reading: String = "",
    val literalRu: String = "",
    val naturalRu: String,
    val speakerId: String = "",
    val sceneRu: String = "",
    val audioReading: String = "",
)

/**
 * Declarative spec for Phase A (練習A) automatic conjugation/form transformation drills.
 * [wordType] maps to `JapaneseConjugator.WordType` (`GODAN`, `ICHIDAN`, `IRREGULAR_SURU`,
 * `IRREGULAR_KURU`, `I_ADJECTIVE`, `NA_ADJECTIVE`);
 * [targetForm] maps to `JapaneseConjugator.TargetForm` (`POLITE_MASU`, `NEGATIVE_NAI`,
 * `PAST_TA`, `PAST_NEGATIVE_NAKATTA`, `TE_FORM`, `POTENTIAL`, `VOLITIONAL`, `PASSIVE`,
 * `CAUSATIVE`, `CONDITIONAL_BA`).
 */
@Serializable
data class N5ConjugationDrillSpec(
    val dictionaryForm: String,
    val reading: String,
    val meaningRu: String,
    val wordType: String,
    val targetForm: String,
)

@Serializable
data class N5Exercise(
    /** Drill tier: "A" (form automation), "B" (Bunpro fill-in-the-blank / nuance), "C" (tiles / listening / context). */
    val phase: String = "B",
    /** Kind: "CHOICE", "FILL_BLANK", "TILE_ORDER", or "LISTENING". */
    val kind: String,
    val promptRu: String,
    val promptJp: String = "",
    val audioText: String? = null,
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val acceptedFillAnswers: List<String> = emptyList(),
    val orderedTiles: List<String> = emptyList(),
    val acceptedTileOrders: List<List<String>> = emptyList(),
    val explanationRu: String,
    val audioReading: String = "",
)

@Serializable
data class ComprehensionQuestion(
    val id: String,
    val questionJp: String,
    val questionRu: String = "",
    val options: List<String>,
    val correctIndex: Int,
    val explanationRu: String,
) {
    fun shuffledForAttempt(random: kotlin.random.Random = kotlin.random.Random.Default): ComprehensionQuestion {
        val order = options.indices.shuffled(random)
        require(correctIndex in options.indices) { "Invalid correct option for $id" }
        return copy(options = order.map { options[it] }, correctIndex = order.indexOf(correctIndex))
    }
}

@Serializable
data class N5StoryParagraph(
    val jp: String,
    val reading: String = "",
    val ru: String,
    val audioReading: String = "",
)

@Serializable
data class N5StoryAsset(
    val id: String,
    val moduleId: String,
    val moduleNumber: Int,
    val titleJp: String,
    val titleRu: String,
    val titleEn: String,
    val summaryRu: String = "",
    val paragraphs: List<N5StoryParagraph> = emptyList(),
    val comprehensionQuestions: List<ComprehensionQuestion> = emptyList(),
    val linkedCheckpointId: String = "",
) {
    fun fullJapaneseText(): String = paragraphs.joinToString("\n\n") { it.jp }
}

/** Authentic JLPT / Topics 25 practical everyday genre mini-text with 読解 comprehension questions. */
@Serializable
data class PracticalMiniText(
    val id: String,
    val genreRu: String,
    val genreJp: String,
    val jlpt: Int,
    val titleJp: String,
    val titleRu: String,
    val titleEn: String,
    val contentJp: String,
    val summaryRu: String = "",
    val comprehensionQuestions: List<ComprehensionQuestion> = emptyList(),
)

@Serializable
data class N5CheckpointAsset(
    val id: String,
    val moduleId: String,
    val moduleNumber: Int,
    val titleRu: String,
    val subtitleRu: String,
    val passPercent: Int = 80,
    val isFinalExam: Boolean = false,
    val questions: List<N5Exercise> = emptyList(),
)

/** Course Pack row stored in Core DB v5 `course_packs` table. */
@Serializable
data class CoursePackItem(
    val lessonId: String,
    val itemType: EntityType,
    val itemKey: String,
    val sortOrder: Int,
)

/** Lifecycle state of an unlocked item inside the Room v6 `course_queue` drip pipeline. */
@Serializable
enum class CourseQueueState {
    QUEUED,
    INTRODUCED,
    KNOWN_SKIPPED,
}

@Serializable
data class CourseQueueItem(
    val itemKey: String,
    val itemType: EntityType,
    val lessonId: String,
    val sortOrder: Int,
    val state: CourseQueueState = CourseQueueState.QUEUED,
    val unlockedAtMs: Long = 0L,
    val introducedAtMs: Long = 0L,
)

data class CourseQueueSummary(
    val queuedWords: Int = 0,
    val queuedKanji: Int = 0,
    val queuedGrammar: Int = 0,
    val introducedTodayWords: Int = 0,
    val introducedTodayKanji: Int = 0,
    val introducedTodayGrammar: Int = 0,
    val dailyWordLimit: Int = 10,
    val dailyKanjiLimit: Int = 3,
    val dailyGrammarLimit: Int = 2,
) {
    val totalQueued: Int get() = queuedWords + queuedKanji + queuedGrammar
    val totalIntroducedToday: Int get() = introducedTodayWords + introducedTodayKanji + introducedTodayGrammar
    val totalDailyLimit: Int get() = dailyWordLimit + dailyKanjiLimit + dailyGrammarLimit
    val remainingWordsToday: Int get() = (dailyWordLimit - introducedTodayWords).coerceAtLeast(0).coerceAtMost(queuedWords)
    val remainingKanjiToday: Int get() = (dailyKanjiLimit - introducedTodayKanji).coerceAtLeast(0).coerceAtMost(queuedKanji)
    val remainingGrammarToday: Int get() = (dailyGrammarLimit - introducedTodayGrammar).coerceAtLeast(0).coerceAtMost(queuedGrammar)
    val totalReadyToDripToday: Int get() = remainingWordsToday + remainingKanjiToday + remainingGrammarToday
}
