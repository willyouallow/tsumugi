package org.tsumugi.feature.library

import org.tsumugi.core.model.MediaKind
import kotlin.math.abs

enum class SweetSpotTier {
    /** Nation/Krashen optimal extensive reading window: 93%–98.5% known words. */
    OPTIMAL_93_98,
    /** Comfortable stretching zone: 80%–93% (or 98.5%–99.5% fluency). */
    COMFORTABLE_80_93,
    /** Beginner starter bridge when user's vocabulary hasn't reached 80% on any text yet. */
    STARTER_BRIDGE,
}

data class SweetSpotPick(
    val card: LibraryCardUi,
    val tier: SweetSpotTier,
)

/**
 * Pure-Kotlin extensive-reading i+1 recommender and honest JLPT vocabulary tier estimator.
 */
object LibraryIPlusOneRanker {

    private const val MIN_UNIQUE_LEXEMES = 10
    private const val TARGET_COVERAGE = 95.5f

    /**
     * Estimates JLPT level honestly from mastered lexeme count (matches Stage 5B N5→N1 milestones).
     */
    fun estimateJlptLevel(knownWordCount: Int): String = when {
        knownWordCount < 700 -> "N5"
        knownWordCount < 1_500 -> "N4"
        knownWordCount < 3_500 -> "N3"
        knownWordCount < 6_000 -> "N2"
        else -> "N1"
    }

    /**
     * Picks up to [maxItems] texts that sit in the learner's comprehensible input (i+1) sweet spot.
     */
    fun pickSweetSpot(
        cards: List<LibraryCardUi>,
        maxItems: Int = 5,
    ): List<SweetSpotPick> {
        if (maxItems <= 0) return emptyList()
        val eligible = cards.filter { card ->
            card.item.kind != MediaKind.MANGA_CBZ &&
                card.item.kind != MediaKind.MANGA_PDF &&
                card.item.kind != MediaKind.VIDEO &&
                card.coverage.uniqueLexemes >= MIN_UNIQUE_LEXEMES
        }
        if (eligible.isEmpty()) return emptyList()

        val optimal = eligible
            .filter { it.coverage.coveragePercent in 93.0f..98.5f }
            .sortedWith(
                compareBy<LibraryCardUi> { it.item.scrollPercent >= 0.95f }
                    .thenBy { abs(it.coverage.coveragePercent - TARGET_COVERAGE) }
                    .thenByDescending { it.coverage.iPlusOneSentenceCount }
            )
            .map { SweetSpotPick(it, SweetSpotTier.OPTIMAL_93_98) }

        if (optimal.size >= maxItems) {
            return optimal.take(maxItems)
        }

        val optimalIds = optimal.mapTo(HashSet()) { it.card.item.id }
        val comfortable = eligible
            .filter { card ->
                card.item.id !in optimalIds &&
                    card.coverage.coveragePercent in 80.0f..99.5f
            }
            .sortedWith(
                compareBy<LibraryCardUi> { card -> card.item.scrollPercent >= 0.95f }
                    .thenBy { card -> abs(card.coverage.coveragePercent - 93.0f) }
                    .thenByDescending { card -> card.coverage.iPlusOneSentenceCount }
            )
            .map { SweetSpotPick(it, SweetSpotTier.COMFORTABLE_80_93) }

        val combined = (optimal + comfortable).take(maxItems)
        if (combined.isNotEmpty()) {
            return combined
        }

        // Beginner bridge: recommend the most accessible starter texts (N5 prioritized, highest coverage first).
        return eligible
            .sortedWith(
                compareBy<LibraryCardUi> { it.item.scrollPercent >= 0.95f }
                    .thenBy { if (it.item.levelHint == "N5") 0 else 1 }
                    .thenByDescending { it.coverage.coveragePercent }
                    .thenByDescending { it.coverage.iPlusOneSentenceCount }
            )
            .take(minOf(maxItems, 3))
            .map { SweetSpotPick(it, SweetSpotTier.STARTER_BRIDGE) }
    }
}
