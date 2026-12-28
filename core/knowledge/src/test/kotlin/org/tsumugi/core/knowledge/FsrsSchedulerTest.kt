package org.tsumugi.core.knowledge

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.BookBookmark
import org.tsumugi.core.model.FsrsCardState
import org.tsumugi.core.model.FsrsState
import org.tsumugi.core.model.GhostReviewMode
import org.tsumugi.core.model.ReviewRating
import org.tsumugi.core.model.StudySchedule

class FsrsSchedulerTest {

    private val scheduler = FsrsScheduler()
    private val t0 = 1_750_000_000_000L

    @Test
    fun `initial review orders stability and intervals monotonically`() {
        val previews = scheduler.previewAll(FsrsState(), t0)
        val sAgain = previews.getValue(ReviewRating.AGAIN).nextState.stability
        val sHard = previews.getValue(ReviewRating.HARD).nextState.stability
        val sGood = previews.getValue(ReviewRating.GOOD).nextState.stability
        val sEasy = previews.getValue(ReviewRating.EASY).nextState.stability

        assertTrue(sAgain < sHard && sHard < sGood && sGood < sEasy)
        assertTrue(previews.getValue(ReviewRating.AGAIN).intervalMillis < previews.getValue(ReviewRating.GOOD).intervalMillis)
        assertTrue(previews.getValue(ReviewRating.GOOD).intervalMillis < previews.getValue(ReviewRating.EASY).intervalMillis)
    }

    @Test
    fun `repeated good reviews grow stability smoothly and stay bounded in difficulty`() {
        var state = FsrsState()
        var now = t0

        repeat(5) {
            val out = scheduler.review(state, ReviewRating.GOOD, now)
            assertTrue("Difficulty out of bounds: ${out.nextState.difficulty}", out.nextState.difficulty in 1.0..10.0)
            assertTrue("Stability should grow on recall", out.nextState.stability >= state.stability)
            state = out.nextState
            now = state.dueEpochMs
        }
        assertTrue("After 5 good reviews stability should exceed 30 days, got ${state.stability}", state.stability > 30.0)
    }

    @Test
    fun `lapse reduces stability and increments lapses counter`() {
        val first = scheduler.review(FsrsState(), ReviewRating.GOOD, t0).nextState
        val second = scheduler.review(first, ReviewRating.GOOD, first.dueEpochMs).nextState
        val lapsed = scheduler.review(second, ReviewRating.AGAIN, second.dueEpochMs).nextState

        assertEquals(FsrsCardState.RELEARNING, lapsed.cardState)
        assertEquals(1, lapsed.lapses)
        assertTrue("Stability must drop on lapse", lapsed.stability < second.stability)
    }

    @Test
    fun `retrievability is 1 at t=0 and decays to 0_9 at t=stability`() {
        assertEquals(1.0, scheduler.retrievability(0.0, 10.0), 1e-6)
        assertEquals(0.9, scheduler.retrievability(10.0, 10.0), 1e-3)
    }

    @Test
    fun `interval formatter supports EN and RU compact units`() {
        assertEquals("10m", FsrsScheduler.formatIntervalCompact(10 * 60_000L, russian = false))
        assertEquals("10м", FsrsScheduler.formatIntervalCompact(10 * 60_000L, russian = true))
        assertEquals("3d", FsrsScheduler.formatIntervalCompact(3L * 86_400_000L, russian = false))
        assertEquals("3д", FsrsScheduler.formatIntervalCompact(3L * 86_400_000L, russian = true))
    }

    @Test
    fun `same-day again increments lapses and never raises stability`() {
        val first = scheduler.review(FsrsState(), ReviewRating.GOOD, t0).nextState
        val sameDay = scheduler.review(first, ReviewRating.AGAIN, t0 + 60L * 60_000L).nextState

        assertEquals(1, sameDay.lapses)
        assertEquals(FsrsCardState.RELEARNING, sameDay.cardState)
        assertTrue("Same-day AGAIN must not raise stability", sameDay.stability <= first.stability)
    }

    @Test
    fun `ghost modes control spawning and ghost steps anchor stability`() {
        // Default REVIEWS_ONLY: new card AGAIN spawns 0 ghost, reviewed card AGAIN spawns 4-step ghost
        val newFailedReviewsOnly = scheduler.review(FsrsState(), ReviewRating.AGAIN, t0, ghostMode = GhostReviewMode.REVIEWS_ONLY)
        assertEquals(0, newFailedReviewsOnly.nextGhostLevel)

        // ALL mode: new card AGAIN spawns 2-step ghost
        val newFailedAll = scheduler.review(FsrsState(), ReviewRating.AGAIN, t0, ghostMode = GhostReviewMode.ALL)
        assertEquals(2, newFailedAll.nextGhostLevel)

        // Reviewed card lapse spawns 4-step ghost
        val firstGood = scheduler.review(FsrsState(), ReviewRating.GOOD, t0).nextState
        val lapsed = scheduler.review(firstGood, ReviewRating.AGAIN, firstGood.dueEpochMs, ghostMode = GhostReviewMode.REVIEWS_ONLY)
        assertEquals(4, lapsed.nextGhostLevel)

        var state = lapsed.nextState
        var ghost = lapsed.nextGhostLevel
        var now = state.dueEpochMs
        val expectedGhostHours = listOf(12L, 24L, 48L)
        expectedGhostHours.forEach { expectedHours ->
            val out = scheduler.review(state, ReviewRating.GOOD, now, ghostLevel = ghost)
            assertEquals(ghost - 1, out.nextGhostLevel)
            assertEquals(expectedHours * 60L * 60L * 1000L, out.intervalMillis)
            assertEquals(FsrsCardState.RELEARNING, out.nextState.cardState)
            assertTrue("Ghost steps must not inflate stability", out.nextState.stability <= kotlin.math.max(0.4, state.stability) + 1e-9)
            state = out.nextState
            ghost = out.nextGhostLevel
            now = state.dueEpochMs
        }

        val graduated = scheduler.review(state, ReviewRating.GOOD, now, ghostLevel = ghost)
        assertEquals(0, graduated.nextGhostLevel)
        assertEquals(FsrsCardState.REVIEW, graduated.nextState.cardState)
        assertTrue("Graduated stability is capped", graduated.nextState.stability <= kotlin.math.max(state.stability * 1.5, 3.0) + 1e-9)

        // EASY reduces ghost level by 2 steps
        val easyExorcise = scheduler.review(lapsed.nextState, ReviewRating.EASY, lapsed.nextState.dueEpochMs, ghostLevel = 4)
        assertEquals(2, easyExorcise.nextGhostLevel)

        // OFF mode never spawns ghosts and handles AGAIN as normal RELEARNING lapse
        val offReviewedAgain = scheduler.review(firstGood, ReviewRating.AGAIN, firstGood.dueEpochMs, ghostMode = GhostReviewMode.OFF)
        assertEquals(0, offReviewedAgain.nextGhostLevel)
        assertEquals(FsrsCardState.RELEARNING, offReviewedAgain.nextState.cardState)

        val offActiveGhostAgain = scheduler.review(lapsed.nextState, ReviewRating.AGAIN, lapsed.nextState.dueEpochMs, ghostLevel = 3, ghostMode = GhostReviewMode.OFF)
        assertEquals(0, offActiveGhostAgain.nextGhostLevel)
        assertEquals(FsrsCardState.RELEARNING, offActiveGhostAgain.nextState.cardState)

        val offActiveGhostGood = scheduler.review(lapsed.nextState, ReviewRating.GOOD, lapsed.nextState.dueEpochMs, ghostLevel = 3, ghostMode = GhostReviewMode.OFF)
        assertEquals(0, offActiveGhostGood.nextGhostLevel)
        assertEquals(FsrsCardState.REVIEW, offActiveGhostGood.nextState.cardState)
    }

    @Test
    fun `higher desired retention schedules strictly shorter intervals`() {
        val mature = FsrsState(
            stability = 30.0,
            difficulty = 5.0,
            reps = 4,
            lapses = 0,
            cardState = FsrsCardState.REVIEW,
            lastReviewEpochMs = t0,
            dueEpochMs = t0 + 30L * 86_400_000L,
        )
        val reviewAt = t0 + 30L * 86_400_000L
        val out85 = scheduler.review(mature, ReviewRating.GOOD, reviewAt, desiredRetention = 0.85)
        val out90 = scheduler.review(mature, ReviewRating.GOOD, reviewAt, desiredRetention = 0.90)
        val out95 = scheduler.review(mature, ReviewRating.GOOD, reviewAt, desiredRetention = 0.95)

        assertTrue("95% retention (${out95.intervalMillis}) must be shorter than 90% (${out90.intervalMillis})", out95.intervalMillis < out90.intervalMillis)
        assertTrue("90% retention (${out90.intervalMillis}) must be shorter than 85% (${out85.intervalMillis})", out90.intervalMillis < out85.intervalMillis)
    }

    @Test
    fun `backup snapshot v6 round-trips all fields and reads legacy v5 snapshots cleanly`() {
        val codec = Json { ignoreUnknownKeys = true }
        val v8 = KnowledgeBackupSnapshot(
            formatVersion = 8,
            exportedAtMs = t0,
            knowledge = emptyList(),
            minedCards = emptyList(),
            reviewLogs = listOf(
                ReviewLogBackup("LEXEME", "猫::ねこ", 3, 3.2, 5.1, 3.0, t0, "2026-12-25"),
            ),
            readingSessions = listOf(
                ReadingSessionBackup("story_1", 420, 90_000L, t0),
            ),
            bookmarks = listOf(
                BookBookmark(id = 7L, mediaId = "book_1", chapterIndex = 2, scrollPercent = 0.45f, excerpt = "吾輩は猫である", note = "начало", createdAtMs = t0),
            ),
            studySchedules = listOf(
                StudySchedule("genki_1", "Генки 1", "Genki 1", "genki1", "N5", 15, true, 12, 100),
            ),
        )
        val encoded = codec.encodeToString(v8)
        val decoded = codec.decodeFromString<KnowledgeBackupSnapshot>(encoded)
        assertEquals(8, decoded.formatVersion)
        assertEquals(1, decoded.reviewLogs.size)
        assertEquals("猫::ねこ", decoded.reviewLogs.first().entityId)
        assertEquals(420, decoded.readingSessions.first().charsRead)
        assertEquals(0.45f, decoded.bookmarks.first().scrollPercent, 1e-4f)
        assertEquals("genki_1", decoded.studySchedules.first().id)

        // Legacy v6 snapshot with retired zenGarden JSON field must still deserialize cleanly
        val legacyV6Json = """{"formatVersion":6,"exportedAtMs":1750000000000,"knowledge":[],"minedCards":[],"zenGarden":{"coins":125,"bonsaiStage":2}}"""
        val legacyDecoded = codec.decodeFromString<KnowledgeBackupSnapshot>(legacyV6Json)
        assertEquals(6, legacyDecoded.formatVersion)
        assertTrue(legacyDecoded.reviewLogs.isEmpty())
        assertTrue(legacyDecoded.readingSessions.isEmpty())
        assertTrue(legacyDecoded.bookmarks.isEmpty())
        assertTrue(legacyDecoded.studySchedules.isEmpty())
    }

    @Test
    fun `early same-day again on mature card drops stability via forget formula`() {
        val mature = FsrsState(
            stability = 100.0,
            difficulty = 5.0,
            reps = 8,
            lapses = 0,
            cardState = FsrsCardState.REVIEW,
            lastReviewEpochMs = t0,
            dueEpochMs = t0 + 100L * 86_400_000L,
        )
        val earlyFail = scheduler.review(mature, ReviewRating.AGAIN, t0 + 3L * 3_600_000L)
        assertEquals(1, earlyFail.nextState.lapses)
        assertEquals(FsrsCardState.RELEARNING, earlyFail.nextState.cardState)
        assertTrue("Mature 100d card failing early must drop stability sharply, got ${earlyFail.nextState.stability}", earlyFail.nextState.stability < 25.0)
    }

    @Test
    fun `hard on learning card stays learning with 12h interval`() {
        val learning = scheduler.review(FsrsState(), ReviewRating.HARD, t0)
        assertEquals(FsrsCardState.LEARNING, learning.nextState.cardState)
        assertEquals(12L * 60L * 60L * 1000L, learning.intervalMillis)

        val again = scheduler.review(learning.nextState, ReviewRating.HARD, learning.nextState.dueEpochMs)
        assertEquals(FsrsCardState.LEARNING, again.nextState.cardState)
        assertEquals(12L * 60L * 60L * 1000L, again.intervalMillis)
    }
}
