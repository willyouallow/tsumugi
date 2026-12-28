package org.tsumugi.core.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.FsrsCardState
import org.tsumugi.core.model.FsrsState
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.UserKnowledge
import java.time.LocalDate
import java.time.ZoneOffset

class FsrsAnalyticsEngineTest {
    @Test
    fun bestStreakSurvivesExpiryOfOverlappingRuns() {
        val history = listOf(1, 3, 5, 6).map { LocalDate.of(2026, 1, it).toString() }
        for (day in 6..14) {
            assertEquals(3, FsrsAnalyticsEngine.computeUnifiedStreak(history, LocalDate.of(2026, 1, day)).bestDays)
        }
    }


    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 25)

    private fun epochAt(date: LocalDate, hour: Int = 12): Long =
        date.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `streaks compute active, grace-period yesterday, and historical best accurately`() {
        assertEquals(0 to 0, FsrsAnalyticsEngine.computeStreaks(emptyList(), today))

        // Historical 4-day run + active 2-day run ending today
        val keys1 = listOf(
            "2026-12-10", "2026-12-11", "2026-12-12", "2026-12-13",
            "2026-12-24", "2026-12-25",
        )
        assertEquals(2 to 4, FsrsAnalyticsEngine.computeStreaks(keys1, today))

        // Grace period: reviewed yesterday & day before, not yet today -> current streak still 2
        val keysGrace = listOf("2026-12-23", "2026-12-24")
        assertEquals(2 to 2, FsrsAnalyticsEngine.computeStreaks(keysGrace, today))

        // Broken streak: last review 2 days ago -> current = 0, best = 3
        val keysBroken = listOf("2026-12-21", "2026-12-22", "2026-12-23")
        assertEquals(0 to 3, FsrsAnalyticsEngine.computeStreaks(keysBroken, today))
    }

    @Test
    fun `true retention returns null on empty and counts HARD, GOOD, EASY as recalled`() {
        assertNull(FsrsAnalyticsEngine.computeTrueRetentionPercent(emptyList()))
        // 1 AGAIN, 1 HARD, 2 GOOD, 1 EASY => 4/5 = 80%
        assertEquals(80, FsrsAnalyticsEngine.computeTrueRetentionPercent(listOf(1, 2, 3, 3, 4)))
        assertEquals(100, FsrsAnalyticsEngine.computeTrueRetentionPercent(listOf(2, 3, 4)))
        assertEquals(0, FsrsAnalyticsEngine.computeTrueRetentionPercent(listOf(1, 1)))
    }

    @Test
    fun `insights compute 14-day forecast buckets and maturity counts accurately`() {
        val items = listOf(
            // Overdue mature card -> bucket 0, mature
            UserKnowledge(
                entityType = EntityType.LEXEME,
                entityId = "猫::ねこ",
                expression = "猫",
                reading = "ねこ",
                status = KnowledgeStatus.KNOWN,
                fsrs = FsrsState(stability = 35.0, reps = 6, lapses = 0, cardState = FsrsCardState.REVIEW, dueEpochMs = epochAt(today.minusDays(2))),
            ),
            // Due today learning ghost leech -> bucket 0, youngLearning, ghost, leech
            UserKnowledge(
                entityType = EntityType.GRAMMAR,
                entityId = "gr_1",
                expression = "〜ながら",
                reading = "ながら",
                status = KnowledgeStatus.LEARNING,
                ghostLevel = 3,
                fsrs = FsrsState(stability = 1.2, reps = 5, lapses = 4, cardState = FsrsCardState.RELEARNING, dueEpochMs = epochAt(today)),
            ),
            // Due in 3 days young KNOWN -> bucket 3, youngLearning
            UserKnowledge(
                entityType = EntityType.LEXEME,
                entityId = "犬::いぬ",
                expression = "犬",
                reading = "いぬ",
                status = KnowledgeStatus.KNOWN,
                fsrs = FsrsState(stability = 15.0, reps = 3, lapses = 0, cardState = FsrsCardState.REVIEW, dueEpochMs = epochAt(today.plusDays(3))),
            ),
            // Due in 20 days mature -> outside 14d window, still counted in mature
            UserKnowledge(
                entityType = EntityType.KANJI_WRITE,
                entityId = "山",
                expression = "山",
                reading = "やま",
                status = KnowledgeStatus.KNOWN,
                fsrs = FsrsState(stability = 45.0, reps = 7, lapses = 0, cardState = FsrsCardState.REVIEW, dueEpochMs = epochAt(today.plusDays(20))),
            ),
            // Suspended leech -> excluded from forecast/leech/ghost, counted in suspended
            UserKnowledge(
                entityType = EntityType.LEXEME,
                entityId = "鳥::とり",
                expression = "鳥",
                reading = "とり",
                status = KnowledgeStatus.SUSPENDED,
                ghostLevel = 2,
                fsrs = FsrsState(stability = 2.0, reps = 5, lapses = 6, cardState = FsrsCardState.RELEARNING, dueEpochMs = epochAt(today)),
            ),
        )

        val insights = FsrsAnalyticsEngine.computeInsights(
            knowledge = items,
            reviewDayKeys = listOf("2026-12-24", "2026-12-25"),
            recent30dRatings = listOf(3, 3, 3, 3, 1, 2, 3, 4, 3, 3), // 9/10 = 90%
            today = today,
            zone = zone,
        )

        assertEquals(2, insights.currentStreakDays)
        assertEquals(2, insights.bestStreakDays)
        assertEquals(90, insights.trueRetention30dPercent)
        assertEquals(10, insights.reviews30dCount)
        assertEquals(2, insights.matureCount)
        assertEquals(2, insights.youngLearningCount)
        assertEquals(1, insights.ghostCount)
        assertEquals(1, insights.leechCount)
        assertEquals(1, insights.suspendedCount)
        assertEquals(14, insights.forecast14Days.size)
        assertEquals(2, insights.forecast14Days[0].dueCount)
        assertEquals(0, insights.forecast14Days[1].dueCount)
        assertEquals(1, insights.forecast14Days[3].dueCount)
        assertEquals(3, insights.totalForecast14Days)
    }

    @Test
    fun `unified streak bridges one missed day per 7-day window via weekly freeze`() {
        // Active Dec 21, 22, (missed 23 -> freeze!), 24, 25 => 4 active days kept alive!
        val withOneGap = listOf("2026-12-21", "2026-12-22", "2026-12-24", "2026-12-25")
        val s1 = FsrsAnalyticsEngine.computeUnifiedStreak(withOneGap, today, allowWeeklyFreeze = true)
        assertEquals(4, s1.currentDays)
        assertEquals(true, s1.freezeUsedInCurrentStreak)

        // Two missed days within 7-day window breaks before second gap: Dec 19, (20), 21, 22, (23), 24, 25 -> only 4
        val withTwoCloseGaps = listOf("2026-12-19", "2026-12-21", "2026-12-22", "2026-12-24", "2026-12-25")
        val s2 = FsrsAnalyticsEngine.computeUnifiedStreak(withTwoCloseGaps, today, allowWeeklyFreeze = true)
        assertEquals(4, s2.currentDays)

        // Two consecutive missed days (Dec 23 & 24) break the streak even with freeze
        val twoConsecutiveMissed = listOf("2026-12-21", "2026-12-22", "2026-12-25")
        val s3 = FsrsAnalyticsEngine.computeUnifiedStreak(twoConsecutiveMissed, today, allowWeeklyFreeze = true)
        assertEquals(1, s3.currentDays)
    }

    @Test
    fun `daily review cap smooths backlog prioritizing due reviews before new cards`() {
        val dueReviews = (1..40).map { "rev_$it" }
        val newCards = (1..20).map { "new_$it" }

        // Cap = 100, already reviewed 70 today => 30 slots left -> 30 reviews, 0 new, 10 deferred
        val r1 = FsrsAnalyticsEngine.applyDailyReviewCap(
            reviewsAndGhosts = dueReviews,
            newCards = newCards,
            todayReviews = 70,
            dailyReviewCap = 100,
            remainingNewQuota = 15,
        )
        assertEquals(30, r1.visibleItems.size)
        assertEquals(10, r1.deferredReviewCount)
        assertEquals(20, r1.hiddenNewCount)
        assertEquals(false, r1.isCapReached)

        // Already hit 100/100 => cap reached cleanly with 0 cards
        val r2 = FsrsAnalyticsEngine.applyDailyReviewCap(
            reviewsAndGhosts = dueReviews,
            newCards = newCards,
            todayReviews = 100,
            dailyReviewCap = 100,
            remainingNewQuota = 15,
        )
        assertEquals(0, r2.visibleItems.size)
        assertEquals(true, r2.isCapReached)
        assertEquals(40, r2.deferredReviewCount)
    }

    @Test
    fun `weak spot diagnostics flags lowest accuracy category with actionable advice`() {
        val diags = listOf(
            // Grammar: 3/6 = 50%
            EntityType.GRAMMAR to 1, EntityType.GRAMMAR to 1, EntityType.GRAMMAR to 1,
            EntityType.GRAMMAR to 3, EntityType.GRAMMAR to 3, EntityType.GRAMMAR to 3,
            // Lexeme: 5/5 = 100%
            EntityType.LEXEME to 3, EntityType.LEXEME to 3, EntityType.LEXEME to 4,
            EntityType.LEXEME to 3, EntityType.LEXEME to 3,
        )
        val spot = FsrsAnalyticsEngine.computeWeakSpot(diags, emptyList())
        assertEquals(EntityType.GRAMMAR, spot?.entityType)
        assertEquals(50, spot?.accuracyPercent)
    }
}
