package org.tsumugi.core.knowledge

import kotlinx.serialization.Serializable
import org.tsumugi.core.model.*

@Serializable
data class ReviewLogBackup(
    val entityType: String,
    val entityId: String,
    val rating: Int,
    val stabilityAfter: Double,
    val difficultyAfter: Double,
    val scheduledDays: Double,
    val reviewEpochMs: Long,
    val dayKey: String,
)

@Serializable
data class UndoneReview(val entityType: String, val entityId: String, val reviewEpochMs: Long)

internal fun ReviewLogBackup.reviewKey() = UndoneReview(entityType, entityId, reviewEpochMs)

internal fun List<ReviewLogBackup>.newReviews(
    existing: Set<UndoneReview>,
    cancelled: Set<UndoneReview>,
): List<ReviewLogBackup> = distinctBy { it.reviewKey() }.filter {
    it.reviewKey() !in cancelled && it.reviewKey() !in existing
}

@Serializable
data class ReadingSessionBackup(
    val mediaId: String,
    val charsRead: Int,
    val durationMs: Long,
    val endedAtMs: Long,
)

@Serializable
data class MediaProgressBackup(
    val mediaId: String,
    val currentChapterIndex: Int = 0,
    val scrollPercent: Float = 0f,
    val progressPosition: Int = 0,
)

/**
 * Non-secret study preferences synced across devices in v9 snapshots.
 * Never includes credentials (AI API keys or WebDAV passwords).
 */
@Serializable
data class PreferencesBackup(
    val themeMode: String = AppThemeMode.WASHI_LIGHT.name,
    val readerOrientation: String = ReaderOrientation.HORIZONTAL_TB.name,
    val furiganaMode: String = FuriganaMode.SMART_ADAPTIVE.name,
    val readerFontSizeSp: Int = 20,
    val highlightIPlusOne: Boolean = true,
    val dailyNewCardLimit: Int = 20,
    val dailyReviewCap: Int = 100,
    val studyGoal: String = "jlpt",
    val dailyMinutesBudget: Int = 20,
    val desiredRetention: Double = 0.90,
    val kanaGateSkipped: Boolean = false,
    val courseDailyWords: Int = 10,
    val courseDailyKanji: Int = 3,
    val courseDailyGrammar: Int = 2,
    val pitchColorEnabled: Boolean = false,
    val srsReminderEnabled: Boolean = false,
    val srsReminderHour: Int = 19,
)

@Serializable
data class KnowledgeBackupSnapshot(
    val formatVersion: Int = 9,
    val exportedAtMs: Long,
    val knowledge: List<UserKnowledge>,
    val minedCards: List<MinedCard>,
    val userNotes: List<UserNote> = emptyList(),
    val completedLessons: List<LessonCompletion> = emptyList(),
    val undoneReviews: List<UndoneReview> = emptyList(),
    val reviewLogs: List<ReviewLogBackup> = emptyList(),
    val readingSessions: List<ReadingSessionBackup> = emptyList(),
    val bookmarks: List<BookBookmark> = emptyList(),
    val studySchedules: List<StudySchedule> = emptyList(),
    val courseQueue: List<CourseQueueItem> = emptyList(),
    val mediaProgress: List<MediaProgressBackup> = emptyList(),
    val preferences: PreferencesBackup? = null,
)
