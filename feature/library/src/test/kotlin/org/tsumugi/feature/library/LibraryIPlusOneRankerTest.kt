package org.tsumugi.feature.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.BookCoverage
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind

class LibraryIPlusOneRankerTest {

    private fun card(
        id: String,
        coveragePct: Float,
        uniqueLexemes: Int = 50,
        iPlusOne: Int = 5,
        scrollPercent: Float = 0f,
        levelHint: String = "N5",
        kind: MediaKind = MediaKind.STARTER,
    ): LibraryCardUi = LibraryCardUi(
        item = MediaItem(
            id = id,
            kind = kind,
            titleJp = id,
            titleEn = id,
            titleRu = id,
            levelHint = levelHint,
            scrollPercent = scrollPercent,
            content = "日本語のテスト本文",
        ),
        coverage = BookCoverage(
            totalContentTokens = uniqueLexemes * 2,
            uniqueLexemes = uniqueLexemes,
            knownUniqueLexemes = ((uniqueLexemes * coveragePct) / 100f).toInt(),
            learningUniqueLexemes = 0,
            coveragePercent = coveragePct,
            iPlusOneSentenceCount = iPlusOne,
        ),
    )

    @Test
    fun `pickSweetSpot prioritizes unread 93-98_5 percent closest to 95_5`() {
        val picks = LibraryIPlusOneRanker.pickSweetSpot(
            cards = listOf(
                card("too_hard", 65f),
                card("finished_95", 95.5f, scrollPercent = 0.99f),
                card("opt_98", 98.0f),
                card("opt_95_5", 95.5f),
                card("opt_93_5", 93.5f),
                card("manga", 95.5f, kind = MediaKind.MANGA_CBZ),
                card("tiny", 95.5f, uniqueLexemes = 4),
            ),
            maxItems = 4,
        )

        assertEquals(listOf("opt_95_5", "opt_93_5", "opt_98", "finished_95"), picks.map { it.card.item.id })
        assertTrue(picks.all { it.tier == SweetSpotTier.OPTIMAL_93_98 })
    }

    @Test
    fun `pickSweetSpot fills with comfortable tier and falls back to beginner bridge`() {
        val midPicks = LibraryIPlusOneRanker.pickSweetSpot(
            cards = listOf(
                card("opt_95", 95f),
                card("comf_88", 88f),
                card("comf_82", 82f),
                card("hard_40", 40f),
            ),
            maxItems = 3,
        )
        assertEquals(listOf("opt_95", "comf_88", "comf_82"), midPicks.map { it.card.item.id })
        assertEquals(SweetSpotTier.OPTIMAL_93_98, midPicks[0].tier)
        assertEquals(SweetSpotTier.COMFORTABLE_80_93, midPicks[1].tier)

        val beginnerPicks = LibraryIPlusOneRanker.pickSweetSpot(
            cards = listOf(
                card("n4_50", 50f, levelHint = "N4"),
                card("n5_35", 35f, levelHint = "N5"),
                card("n5_60", 60f, levelHint = "N5"),
            ),
            maxItems = 5,
        )
        assertEquals(listOf("n5_60", "n5_35", "n4_50"), beginnerPicks.map { it.card.item.id })
        assertTrue(beginnerPicks.all { it.tier == SweetSpotTier.STARTER_BRIDGE })
    }

    @Test
    fun `estimateJlptLevel maps vocabulary counts honestly across N5 to N1`() {
        assertEquals("N5", LibraryIPlusOneRanker.estimateJlptLevel(0))
        assertEquals("N5", LibraryIPlusOneRanker.estimateJlptLevel(699))
        assertEquals("N4", LibraryIPlusOneRanker.estimateJlptLevel(700))
        assertEquals("N4", LibraryIPlusOneRanker.estimateJlptLevel(1_499))
        assertEquals("N3", LibraryIPlusOneRanker.estimateJlptLevel(1_500))
        assertEquals("N2", LibraryIPlusOneRanker.estimateJlptLevel(3_500))
        assertEquals("N1", LibraryIPlusOneRanker.estimateJlptLevel(6_000))
    }
}
