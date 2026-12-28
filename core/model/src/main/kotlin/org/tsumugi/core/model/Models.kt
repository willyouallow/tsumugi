package org.tsumugi.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class EntityType {
    LEXEME,
    KANJI_READ,
    KANJI_WRITE,
    GRAMMAR,
    KANA,
}

@Serializable
enum class KnowledgeStatus {
    NEW,
    LEARNING,
    KNOWN,
    IGNORED,
    SUSPENDED,
}

@Serializable
enum class ReviewRating(val value: Int) {
    AGAIN(1),
    HARD(2),
    GOOD(3),
    EASY(4),
}

@Serializable
enum class FsrsCardState {
    NEW,
    LEARNING,
    REVIEW,
    RELEARNING,
}

@Serializable
enum class FsrsReviewMode {
    READING,
    LISTENING,
    WRITING,
    QUIZ,
    SENTENCE_BUILD,
}

@Serializable
enum class GhostReviewMode {
    OFF,
    REVIEWS_ONLY,
    ALL,
}

@Serializable
data class FsrsState(
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val elapsedDays: Double = 0.0,
    val scheduledDays: Double = 0.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val cardState: FsrsCardState = FsrsCardState.NEW,
    val lastReviewEpochMs: Long = 0L,
    val dueEpochMs: Long = 0L,
)

@Serializable
data class UserKnowledge(
    val entityType: EntityType,
    val entityId: String,
    val expression: String,
    val reading: String,
    val status: KnowledgeStatus = KnowledgeStatus.NEW,
    val fsrs: FsrsState = FsrsState(),
    val exposuresCount: Int = 0,
    val ghostLevel: Int = 0,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

@Serializable
data class UserNote(
    val itemKey: String,
    val customMnemonic: String = "",
    val customNote: String = "",
    val updatedAtMs: Long = 0L,
)

@Serializable
data class StudySchedule(
    val id: String,
    val titleRu: String,
    val titleEn: String,
    val sourceTag: String, // GENKI_1 | GENKI_2 | MINNA_1 | MINNA_2 | TOBIRA | JLPT_N5..N1
    val levelHint: String,
    val dailyNewLimit: Int = 10,
    val isActive: Boolean = false,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
)

@Serializable
data class LessonCompletion(
    val lessonId: String,
    val completedAtMs: Long = 0L,
    val bestScorePercent: Int = 0,
    val attempts: Int = 1,
)

@Serializable
data class Lexeme(
    val id: Long,
    val expression: String,
    val reading: String,
    val pos: String,
    val glossEn: String,
    val glossRu: String,
    val freqRank: Int = 999_999,
    val jlpt: Int = 0,
    val pitchPattern: String = "",
    val sourceDict: String = "JMdict",
) {
    /** Stable canonical key for the Unified Knowledge Graph. */
    val knowledgeKey: String
        get() = "$expression::$reading"
}

@Serializable
data class ExampleSentence(
    val id: Long,
    val jp: String,
    val reading: String = "",
    val en: String = "",
    val ru: String = "",
    val jlptHint: Int = 0,
)

@Serializable
data class KanjiEntry(
    val literal: String,
    val strokes: Int,
    val grade: Int,
    val jlpt: Int,
    val freq: Int,
    val onyomi: List<String>,
    val kunyomi: List<String>,
    val meaningsEn: String,
    val meaningsRu: String,
    val radicals: List<String>,
    val prereqKanji: List<String> = emptyList(),
    val mnemonicEn: String = "",
    val mnemonicRu: String = "",
)

@Serializable
data class KanjiStrokeData(
    val literal: String,
    val strokeCount: Int,
    val category: String, // HIRAGANA | KATAKANA | KANJI
    val svgPaths: List<String>,
    val vectors: List<List<Int>>, // Each stroke: 8 ints [x0,y0,x1,y1,x2,y2,x3,y3] in 0..100
)

@Serializable
data class GrammarExample(
    val jp: String,
    val reading: String,
    val en: String,
    val ru: String,
)

@Serializable
data class GrammarPoint(
    val id: String,
    val jlpt: Int,
    val titleJp: String,
    val formation: String,
    val category: String,
    val summaryEn: String,
    val summaryRu: String,
    val nuanceEn: String,
    val nuanceRu: String,
    val patternRegex: String,
    val examples: List<GrammarExample>,
)

data class GrammarMatch(
    val grammar: GrammarPoint,
    val matchedText: String,
    val startIndex: Int,
    val endIndex: Int,
)

@Serializable
data class MinedCard(
    val id: Long = 0L,
    val entityId: String,
    val expression: String,
    val reading: String,
    val glossEn: String,
    val glossRu: String,
    val pitchPattern: String = "",
    val sentenceJp: String = "",
    val mediaId: String? = null,
    val imagePath: String? = null,
    val audioPath: String? = null,
    val createdAtMs: Long = 0L,
)

@Serializable
enum class MediaKind {
    STARTER,
    EPUB,
    TXT,
    CLIPBOARD,
    SHARE,
    MANGA_CBZ,
    MANGA_PDF,
    VIDEO,
    AI_STORY,
    NEWS,
    WEB,
}

@Serializable
data class MediaItem(
    val id: String,
    val kind: MediaKind,
    val titleJp: String,
    val titleEn: String = "",
    val titleRu: String = "",
    val author: String = "",
    val levelHint: String = "",
    val content: String = "",
    val fileUri: String? = null,
    val subtitleUri: String? = null,
    val coverPath: String? = null,
    val chapterCount: Int = 1,
    val currentChapterIndex: Int = 0,
    val scrollPercent: Float = 0f,
    val progressPosition: Int = 0,
    val coveragePercent: Float = 0f,
    val totalTokens: Int = 0,
    val knownTokens: Int = 0,
    val isStarter: Boolean = false,
    val createdAtMs: Long = 0L,
)

@Serializable
data class BookChapter(
    val mediaId: String,
    val chapterIndex: Int,
    val title: String,
    val content: String,
    val charCount: Int = content.length,
)

@Serializable
data class BookBookmark(
    val id: Long = 0L,
    val mediaId: String,
    val chapterIndex: Int,
    val scrollPercent: Float,
    val excerpt: String,
    val note: String = "",
    val createdAtMs: Long = 0L,
)

@Serializable
data class ReadingStats(
    val totalCharsRead: Long = 0L,
    val totalReadingMs: Long = 0L,
    val sessionsCount: Int = 0,
) {
    val charsPerHour: Int
        get() = if (totalReadingMs < 5_000L) 0 else ((totalCharsRead * 3_600_000.0) / totalReadingMs).toInt()
}

@Serializable
data class SubtitleCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

@Serializable
data class MangaBubble(
    val xmin: Int,
    val ymin: Int,
    val xmax: Int,
    val ymax: Int,
    val text: String,
)

@Serializable
data class MokuroPage(
    val imgWidth: Int,
    val imgHeight: Int,
    val blocks: List<MangaBubble>,
)

data class DeinflectionCandidate(
    val term: String,
    val reasons: List<String> = emptyList(),
    val rulesMask: Int = ALL_RULES,
) {
    companion object {
        const val RULE_V1 = 1 shl 0         // Ichidan verb (る-verb)
        const val RULE_V5 = 1 shl 1         // Godan verb (う-verb)
        const val RULE_VS = 1 shl 2         // Suru verb
        const val RULE_VK = 1 shl 3         // Kuru verb
        const val RULE_ADJ_I = 1 shl 4      // i-adjective
        const val RULE_IRU = 1 shl 5        // -iru auxiliary
        const val ALL_RULES = 0x3F
    }
}

data class TextToken(
    val surface: String,
    val baseForm: String,
    val reading: String?,
    val startIndex: Int,
    val endIndex: Int,
    val isContentWord: Boolean,
    val status: KnowledgeStatus = KnowledgeStatus.NEW,
    val knowledgeKey: String = "",
) {
    val resolvedKnowledgeKey: String
        get() = knowledgeKey.ifBlank { "$baseForm::${reading.orEmpty()}" }
}

data class BookCoverage(
    val totalContentTokens: Int,
    val uniqueLexemes: Int,
    val knownUniqueLexemes: Int,
    val learningUniqueLexemes: Int,
    val coveragePercent: Float,
    val iPlusOneSentenceCount: Int,
)

@Serializable
enum class AppThemeMode {
    WASHI_LIGHT,
    SUMI_AMOLED,
    E_INK,
}

@Serializable
enum class ReaderOrientation {
    VERTICAL_RL,
    HORIZONTAL_TB,
}

@Serializable
enum class FuriganaMode {
    SMART_ADAPTIVE,
    ALWAYS,
    NONE,
    SATORI_ADAPTIVE_KANJI,
}

@Serializable
enum class RomajiMode {
    /** Automatically hides Romaji / Cyrillic reading crutches in N5+ lessons once the Kana Gate is passed. */
    AUTO,
    /** Always shows phonetic reading hints in lessons. */
    ALWAYS,
    /** Always hides phonetic reading hints (tap-to-peek remains available). */
    NEVER;

    fun shouldShow(kanaGatePassed: Boolean): Boolean = when (this) {
        ALWAYS -> true
        NEVER -> false
        AUTO -> !kanaGatePassed
    }
}

