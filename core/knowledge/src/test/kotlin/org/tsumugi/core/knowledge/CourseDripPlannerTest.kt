package org.tsumugi.core.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.CoursePackItem
import org.tsumugi.core.model.CourseQueueState
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.KnowledgeStatus

class CourseDripPlannerTest {

    @Test
    fun `unlocking a lesson pack skips KNOWN and SUSPENDED items and marks LEARNING as INTRODUCED`() {
        val pack = listOf(
            CoursePackItem("n5_01", EntityType.GRAMMAR, "n5_wa_topic", 0),
            CoursePackItem("n5_01", EntityType.KANJI_READ, "一", 1),
            CoursePackItem("n5_01", EntityType.LEXEME, "私:わたし", 2),
            CoursePackItem("n5_01", EntityType.LEXEME, "学生:がくせい", 3),
            CoursePackItem("n5_01", EntityType.LEXEME, "先生:せんせい", 4),
        )
        val existing = mapOf(
            (EntityType.LEXEME to "私::わたし") to KnowledgeStatus.KNOWN,
            (EntityType.LEXEME to "学生::がくせい") to KnowledgeStatus.SUSPENDED,
            (EntityType.KANJI_READ to "kanji_read::一") to KnowledgeStatus.LEARNING,
        )
        val built = CourseDripPlanner.buildInitialQueueItems(pack, existing, unlockedAtMs = 1_000L)
        assertEquals(CourseQueueState.QUEUED, built[0].state)
        assertEquals(CourseQueueState.INTRODUCED, built[1].state)
        assertEquals(CourseQueueState.KNOWN_SKIPPED, built[2].state)
        assertEquals(CourseQueueState.KNOWN_SKIPPED, built[3].state)
        assertEquals(CourseQueueState.QUEUED, built[4].state)
    }

    @Test
    fun `daily drip respects per-type caps and orders grammar before kanji before vocab`() {
        val now = 10_000L
        val startOfDay = 5_000L
        val items = buildList {
            repeat(4) { i -> add(CoursePackItem("n5_01", EntityType.GRAMMAR, "g$i", i)) }
            repeat(5) { i -> add(CoursePackItem("n5_01", EntityType.KANJI_READ, "k$i", 10 + i)) }
            repeat(20) { i -> add(CoursePackItem("n5_01", EntityType.LEXEME, "w$i:r$i", 20 + i)) }
        }.let { CourseDripPlanner.buildInitialQueueItems(it, emptyMap(), unlockedAtMs = 1_000L) }

        val summary = CourseDripPlanner.computeSummary(
            allItems = items,
            startOfTodayMs = startOfDay,
            dailyWordLimit = 10,
            dailyKanjiLimit = 3,
            dailyGrammarLimit = 2,
        )
        assertEquals(20, summary.queuedWords)
        assertEquals(5, summary.queuedKanji)
        assertEquals(4, summary.queuedGrammar)
        assertEquals(15, summary.totalReadyToDripToday)

        val batch = CourseDripPlanner.selectTodayDripBatch(
            allItems = items,
            startOfTodayMs = startOfDay,
            dailyWordLimit = 10,
            dailyKanjiLimit = 3,
            dailyGrammarLimit = 2,
        )
        assertEquals(15, batch.size)
        assertEquals(EntityType.GRAMMAR, batch[0].itemType)
        assertEquals(EntityType.GRAMMAR, batch[1].itemType)
        assertEquals(EntityType.KANJI_READ, batch[2].itemType)
        assertEquals(EntityType.LEXEME, batch[5].itemType)

        // Simulate introducing that batch today -> remaining ready drops to 0
        val batchKeys = batch.map { it.itemType to it.itemKey }.toSet()
        val after = items.map {
            if ((it.itemType to it.itemKey) in batchKeys) {
                it.copy(state = CourseQueueState.INTRODUCED, introducedAtMs = now)
            } else it
        }
        val afterSummary = CourseDripPlanner.computeSummary(after, startOfDay, 10, 3, 2)
        assertEquals(0, afterSummary.totalReadyToDripToday)
        assertEquals(10, afterSummary.queuedWords)
        assertEquals(2, afterSummary.queuedKanji)
        assertEquals(2, afterSummary.queuedGrammar)

        // Next day (startOfDay > now) -> remaining items become eligible again!
        val nextDayBatch = CourseDripPlanner.selectTodayDripBatch(after, startOfTodayMs = now + 1000L, 10, 3, 2)
        assertEquals(14, nextDayBatch.size)
        assertTrue(nextDayBatch.none { it.itemKey == "g0" })
    }

    @Test
    fun `kana entity type stays disjoint from kanji_read in course drip planner`() {
        val pack = listOf(
            CoursePackItem("kana_01", EntityType.KANA, "シ", 0),
            CoursePackItem("n5_01", EntityType.KANJI_READ, "一", 1),
        )
        val existing = mapOf(
            (EntityType.KANA to "kana::シ") to KnowledgeStatus.KNOWN,
        )
        val built = CourseDripPlanner.buildInitialQueueItems(pack, existing, unlockedAtMs = 1_000L)
        assertEquals(CourseQueueState.KNOWN_SKIPPED, built[0].state)
        assertEquals(CourseQueueState.QUEUED, built[1].state)
    }
}
