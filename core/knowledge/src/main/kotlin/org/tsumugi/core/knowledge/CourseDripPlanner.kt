package org.tsumugi.core.knowledge

import org.tsumugi.core.model.CoursePackItem
import org.tsumugi.core.model.CourseQueueItem
import org.tsumugi.core.model.CourseQueueState
import org.tsumugi.core.model.CourseQueueSummary
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.KnowledgeStatus

/**
 * Pure-Kotlin planner for the Course Drip Queue pipeline (`course_queue` -> FSRS-5).
 * Ensures learners who complete a lesson with ~32 words, 4-5 kanji, and 3-4 grammar rules
 * receive a smooth, sustainable daily dose (default 10 words / 3 kanji / 2 grammar per day)
 * without drowning in reviews, while automatically skipping anything already KNOWN or SUSPENDED.
 */
object CourseDripPlanner {

    fun classifyInitialState(existingStatus: KnowledgeStatus?): CourseQueueState = when (existingStatus) {
        KnowledgeStatus.KNOWN, KnowledgeStatus.SUSPENDED -> CourseQueueState.KNOWN_SKIPPED
        KnowledgeStatus.LEARNING -> CourseQueueState.INTRODUCED
        else -> CourseQueueState.QUEUED
    }

    /** Converts a course pack key (`expr:reading` or kanji/grammar id) to canonical `user_knowledge.entityId`. */
    fun toKnowledgeEntityId(itemType: EntityType, itemKey: String): String = when (itemType) {
        EntityType.KANJI_READ -> "kanji_read::$itemKey"
        EntityType.LEXEME -> when {
            itemKey.contains("::") -> itemKey
            itemKey.contains(":") -> itemKey.replaceFirst(":", "::")
            else -> "$itemKey::"
        }
        EntityType.KANA -> if (itemKey.startsWith("kana::")) itemKey else "kana::$itemKey"
        EntityType.KANJI_WRITE, EntityType.GRAMMAR -> itemKey
    }

    fun buildInitialQueueItems(
        packItems: List<CoursePackItem>,
        existingStatuses: Map<Pair<EntityType, String>, KnowledgeStatus>,
        unlockedAtMs: Long,
    ): List<CourseQueueItem> = packItems.map { pack ->
        val canonicalId = toKnowledgeEntityId(pack.itemType, pack.itemKey)
        val status = existingStatuses[pack.itemType to canonicalId]
            ?: existingStatuses[pack.itemType to pack.itemKey]
        val state = classifyInitialState(status)
        CourseQueueItem(
            itemKey = pack.itemKey,
            itemType = pack.itemType,
            lessonId = pack.lessonId,
            sortOrder = pack.sortOrder,
            state = state,
            unlockedAtMs = unlockedAtMs,
            introducedAtMs = if (state == CourseQueueState.INTRODUCED) unlockedAtMs else 0L,
        )
    }

    fun computeSummary(
        allItems: List<CourseQueueItem>,
        startOfTodayMs: Long,
        dailyWordLimit: Int,
        dailyKanjiLimit: Int,
        dailyGrammarLimit: Int,
    ): CourseQueueSummary {
        var qWords = 0
        var qKanji = 0
        var qGrammar = 0
        var tWords = 0
        var tKanji = 0
        var tGrammar = 0
        for (item in allItems) {
            when (item.state) {
                CourseQueueState.QUEUED -> when (item.itemType) {
                    EntityType.LEXEME -> qWords++
                    EntityType.KANJI_READ, EntityType.KANJI_WRITE -> qKanji++
                    EntityType.GRAMMAR -> qGrammar++
                    EntityType.KANA -> Unit
                }
                CourseQueueState.INTRODUCED -> if (item.introducedAtMs >= startOfTodayMs) {
                    when (item.itemType) {
                        EntityType.LEXEME -> tWords++
                        EntityType.KANJI_READ, EntityType.KANJI_WRITE -> tKanji++
                        EntityType.GRAMMAR -> tGrammar++
                        EntityType.KANA -> Unit
                    }
                }
                CourseQueueState.KNOWN_SKIPPED -> Unit
            }
        }
        return CourseQueueSummary(
            queuedWords = qWords,
            queuedKanji = qKanji,
            queuedGrammar = qGrammar,
            introducedTodayWords = tWords,
            introducedTodayKanji = tKanji,
            introducedTodayGrammar = tGrammar,
            dailyWordLimit = dailyWordLimit,
            dailyKanjiLimit = dailyKanjiLimit,
            dailyGrammarLimit = dailyGrammarLimit,
        )
    }

    /**
     * Selects the ordered batch of QUEUED items eligible to be introduced into FSRS-5 today
     * in pedagogical priority order: Grammar -> Kanji -> Vocabulary, respecting per-type daily caps.
     */
    fun selectTodayDripBatch(
        allItems: List<CourseQueueItem>,
        startOfTodayMs: Long,
        dailyWordLimit: Int,
        dailyKanjiLimit: Int,
        dailyGrammarLimit: Int,
    ): List<CourseQueueItem> {
        val summary = computeSummary(allItems, startOfTodayMs, dailyWordLimit, dailyKanjiLimit, dailyGrammarLimit)
        val queuedOrdered = allItems
            .filter { it.state == CourseQueueState.QUEUED }
            .sortedWith(
                compareBy<CourseQueueItem> { it.unlockedAtMs }
                    .thenBy { lessonSortWeight(it.lessonId) }
                    .thenBy { it.lessonId }
                    .thenBy { it.sortOrder }
            )

        val grammarBatch = queuedOrdered
            .filter { it.itemType == EntityType.GRAMMAR }
            .take(summary.remainingGrammarToday)
        val kanjiBatch = queuedOrdered
            .filter { it.itemType == EntityType.KANJI_READ || it.itemType == EntityType.KANJI_WRITE }
            .take(summary.remainingKanjiToday)
        val wordBatch = queuedOrdered
            .filter { it.itemType == EntityType.LEXEME }
            .take(summary.remainingWordsToday)

        return grammarBatch + kanjiBatch + wordBatch
    }

    private fun lessonSortWeight(lessonId: String): Int = when {
        lessonId.startsWith("n5_") -> 0
        lessonId.startsWith("n4_") -> 1
        lessonId.startsWith("n3_") -> 2
        else -> 3
    }
}
