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
data class KnowledgeBackupSnapshot(
    val formatVersion: Int = 8,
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
)
