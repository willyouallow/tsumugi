package org.tsumugi.core.knowledge

import org.tsumugi.core.model.BookBookmark
import org.tsumugi.core.model.CourseQueueItem
import org.tsumugi.core.model.CourseQueueState
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.FsrsCardState
import org.tsumugi.core.model.FsrsState
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.LessonCompletion
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import org.tsumugi.core.model.MinedCard
import org.tsumugi.core.model.StudySchedule
import org.tsumugi.core.model.UserKnowledge
import org.tsumugi.core.model.UserNote

internal fun UserKnowledgeEntity.toModel() = UserKnowledge(
    entityType = runCatching { EntityType.valueOf(entityType) }.getOrDefault(EntityType.LEXEME),
    entityId = entityId,
    expression = expression,
    reading = reading,
    status = runCatching { KnowledgeStatus.valueOf(status) }.getOrDefault(KnowledgeStatus.NEW),
    fsrs = FsrsState(
        stability = stability,
        difficulty = difficulty,
        elapsedDays = elapsedDays,
        scheduledDays = scheduledDays,
        reps = reps,
        lapses = lapses,
        cardState = runCatching { FsrsCardState.valueOf(cardState) }.getOrDefault(FsrsCardState.NEW),
        lastReviewEpochMs = lastReviewEpochMs,
        dueEpochMs = dueEpochMs,
    ),
    exposuresCount = exposuresCount,
    ghostLevel = ghostLevel,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
)

internal fun UserKnowledge.toEntity() = UserKnowledgeEntity(
    entityType = entityType.name,
    entityId = entityId,
    expression = expression,
    reading = reading,
    status = status.name,
    stability = fsrs.stability,
    difficulty = fsrs.difficulty,
    elapsedDays = fsrs.elapsedDays,
    scheduledDays = fsrs.scheduledDays,
    reps = fsrs.reps,
    lapses = fsrs.lapses,
    cardState = fsrs.cardState.name,
    lastReviewEpochMs = fsrs.lastReviewEpochMs,
    dueEpochMs = fsrs.dueEpochMs,
    exposuresCount = exposuresCount,
    ghostLevel = ghostLevel,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
)

internal fun UserNoteEntity.toModel() = UserNote(
    itemKey = itemKey,
    customMnemonic = customMnemonic,
    customNote = customNote,
    updatedAtMs = updatedAtMs,
)

internal fun UserNote.toEntity() = UserNoteEntity(
    itemKey = itemKey,
    customMnemonic = customMnemonic,
    customNote = customNote,
    updatedAtMs = updatedAtMs,
)

internal fun StudyScheduleEntity.toModel() = StudySchedule(
    id = id,
    titleRu = titleRu,
    titleEn = titleEn,
    sourceTag = sourceTag,
    levelHint = levelHint,
    dailyNewLimit = dailyNewLimit,
    isActive = isActive,
    completedCount = completedCount,
    totalCount = totalCount,
)

internal fun StudySchedule.toEntity() = StudyScheduleEntity(
    id = id,
    titleRu = titleRu,
    titleEn = titleEn,
    sourceTag = sourceTag,
    levelHint = levelHint,
    dailyNewLimit = dailyNewLimit,
    isActive = isActive,
    completedCount = completedCount,
    totalCount = totalCount,
)

internal fun MinedCardEntity.toModel() = MinedCard(
    id = id,
    entityId = entityId,
    expression = expression,
    reading = reading,
    glossEn = glossEn,
    glossRu = glossRu,
    pitchPattern = pitchPattern,
    sentenceJp = sentenceJp,
    mediaId = mediaId,
    imagePath = imagePath,
    audioPath = audioPath,
    createdAtMs = createdAtMs,
)

internal fun MinedCard.toEntity() = MinedCardEntity(
    id = id,
    entityId = entityId,
    expression = expression,
    reading = reading,
    glossEn = glossEn,
    glossRu = glossRu,
    pitchPattern = pitchPattern,
    sentenceJp = sentenceJp,
    mediaId = mediaId,
    imagePath = imagePath,
    audioPath = audioPath,
    createdAtMs = createdAtMs,
)

internal fun MediaItemEntity.toModel() = MediaItem(
    id = id,
    kind = runCatching { MediaKind.valueOf(kind) }.getOrDefault(MediaKind.TXT),
    titleJp = titleJp,
    titleEn = titleEn,
    titleRu = titleRu,
    author = author,
    levelHint = levelHint,
    content = content,
    fileUri = fileUri,
    subtitleUri = subtitleUri,
    coverPath = coverPath,
    chapterCount = chapterCount,
    currentChapterIndex = currentChapterIndex,
    scrollPercent = scrollPercent,
    progressPosition = progressPosition,
    coveragePercent = coveragePercent,
    totalTokens = totalTokens,
    knownTokens = knownTokens,
    isStarter = isStarter,
    createdAtMs = createdAtMs,
)

internal fun MediaItem.toEntity() = MediaItemEntity(
    id = id,
    kind = kind.name,
    titleJp = titleJp,
    titleEn = titleEn,
    titleRu = titleRu,
    author = author,
    levelHint = levelHint,
    content = content,
    fileUri = fileUri,
    subtitleUri = subtitleUri,
    coverPath = coverPath,
    chapterCount = chapterCount,
    currentChapterIndex = currentChapterIndex,
    scrollPercent = scrollPercent,
    progressPosition = progressPosition,
    coveragePercent = coveragePercent,
    totalTokens = totalTokens,
    knownTokens = knownTokens,
    isStarter = isStarter,
    createdAtMs = createdAtMs,
)

internal fun CompletedLessonEntity.toModel() = LessonCompletion(
    lessonId = lessonId,
    completedAtMs = completedAtMs,
    bestScorePercent = bestScorePercent,
    attempts = attempts,
)

internal fun LessonCompletion.toEntity() = CompletedLessonEntity(
    lessonId = lessonId,
    completedAtMs = completedAtMs,
    bestScorePercent = bestScorePercent,
    attempts = attempts,
)

internal fun ReviewLogEntity.toBackup() = ReviewLogBackup(
    entityType = entityType,
    entityId = entityId,
    rating = rating,
    stabilityAfter = stabilityAfter,
    difficultyAfter = difficultyAfter,
    scheduledDays = scheduledDays,
    reviewEpochMs = reviewEpochMs,
    dayKey = dayKey,
)

internal fun ReviewLogBackup.toEntity() = ReviewLogEntity(
    id = 0L,
    entityType = entityType,
    entityId = entityId,
    rating = rating,
    stabilityAfter = stabilityAfter,
    difficultyAfter = difficultyAfter,
    scheduledDays = scheduledDays,
    reviewEpochMs = reviewEpochMs,
    dayKey = dayKey,
)

internal fun ReadingSessionEntity.toBackup() = ReadingSessionBackup(
    mediaId = mediaId,
    charsRead = charsRead,
    durationMs = durationMs,
    endedAtMs = endedAtMs,
)

internal fun ReadingSessionBackup.toEntity() = ReadingSessionEntity(
    id = 0L,
    mediaId = mediaId,
    charsRead = charsRead,
    durationMs = durationMs,
    endedAtMs = endedAtMs,
)

internal fun BookBookmarkEntity.toModel() = BookBookmark(
    id = id,
    mediaId = mediaId,
    chapterIndex = chapterIndex,
    scrollPercent = scrollPercent,
    excerpt = excerpt,
    note = note,
    createdAtMs = createdAtMs,
)

internal fun BookBookmark.toEntity() = BookBookmarkEntity(
    id = id,
    mediaId = mediaId,
    chapterIndex = chapterIndex,
    scrollPercent = scrollPercent,
    excerpt = excerpt,
    note = note,
    createdAtMs = createdAtMs,
)

internal fun CourseQueueEntity.toModel() = CourseQueueItem(
    itemKey = itemKey,
    itemType = runCatching { EntityType.valueOf(itemType) }.getOrDefault(EntityType.LEXEME),
    lessonId = lessonId,
    sortOrder = sortOrder,
    state = runCatching { CourseQueueState.valueOf(state) }.getOrDefault(CourseQueueState.QUEUED),
    unlockedAtMs = unlockedAtMs,
    introducedAtMs = introducedAtMs,
)

internal fun CourseQueueItem.toEntity() = CourseQueueEntity(
    itemKey = itemKey,
    itemType = itemType.name,
    lessonId = lessonId,
    sortOrder = sortOrder,
    state = state.name,
    unlockedAtMs = unlockedAtMs,
    introducedAtMs = introducedAtMs,
)

internal fun UndoneReviewEntity.key() = UndoneReview(entityType, entityId, reviewEpochMs)
