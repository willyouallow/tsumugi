package org.tsumugi.core.knowledge

import org.tsumugi.core.model.FsrsCardState
import org.tsumugi.core.model.FsrsState
import org.tsumugi.core.model.GhostReviewMode
import org.tsumugi.core.model.ReviewRating
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin implementation of the FSRS-5 (Free Spaced Repetition Scheduler v5) algorithm.
 *
 * Uses the official FSRS-5 19 default parameters, power forgetting curve
 * R(t, S) = (1 + F * t / S)^C where F = 19/81 and C = -0.5, and short-term stability
 * updates for intra-day reviews.
 */
class FsrsScheduler(
    private val weights: DoubleArray = DEFAULT_WEIGHTS_V5,
    private val desiredRetention: Double = 0.90,
    private val maximumIntervalDays: Double = 36_500.0,
) {
    init {
        require(weights.size == 19) { "FSRS-5 requires exactly 19 weights" }
        require(desiredRetention in 0.70..0.99) { "desiredRetention must be in [0.70, 0.99]" }
    }

    data class SchedulingOutcome(
        val rating: ReviewRating,
        val nextState: FsrsState,
        val intervalMillis: Long,
        val nextGhostLevel: Int = 0,
    )

    fun previewAll(
        current: FsrsState,
        nowEpochMs: Long,
        ghostLevel: Int = 0,
        desiredRetention: Double = this.desiredRetention,
        ghostMode: GhostReviewMode = GhostReviewMode.REVIEWS_ONLY,
    ): Map<ReviewRating, SchedulingOutcome> =
        ReviewRating.entries.associateWith { rating ->
            review(current, rating, nowEpochMs, ghostLevel, desiredRetention, ghostMode)
        }

    fun review(
        current: FsrsState,
        rating: ReviewRating,
        nowEpochMs: Long,
        ghostLevel: Int = 0,
        desiredRetention: Double = this.desiredRetention,
        ghostMode: GhostReviewMode = GhostReviewMode.REVIEWS_ONLY,
    ): SchedulingOutcome {
        val effectiveRetention = desiredRetention.coerceIn(0.75, 0.97)
        val g = rating.value
        val elapsedDays = if (current.lastReviewEpochMs <= 0L || current.cardState == FsrsCardState.NEW) {
            0.0
        } else {
            max(0.0, (nowEpochMs - current.lastReviewEpochMs).toDouble() / MILLIS_PER_DAY)
        }

        val isNewCard = current.cardState == FsrsCardState.NEW || current.reps == 0

        // Configurable Bunpro Ghost Review lifecycle:
        // - OFF: never spawns ghosts (clears existing ghost smoothly on next review)
        // - REVIEWS_ONLY (default): AGAIN spawns 4-step ghost on reviewed cards, 0 on brand-new cards
        // - ALL: AGAIN spawns 2-step ghost on new cards and 4-step on reviewed cards
        // - Active ghost: HARD holds; GOOD exorcises 1 step; EASY exorcises 2 steps
        val nextGhostLevel = when {
            ghostMode == GhostReviewMode.OFF -> 0
            rating == ReviewRating.AGAIN -> when (ghostMode) {
                GhostReviewMode.REVIEWS_ONLY -> if (isNewCard) 0 else 4
                GhostReviewMode.ALL -> if (isNewCard) 2 else 4
                GhostReviewMode.OFF -> 0
            }
            ghostLevel > 0 && rating == ReviewRating.HARD -> ghostLevel
            ghostLevel > 0 && rating == ReviewRating.EASY -> (ghostLevel - 2).coerceAtLeast(0)
            ghostLevel > 0 -> (ghostLevel - 1).coerceAtLeast(0)
            else -> 0
        }

        val nextStability: Double
        val nextDifficulty: Double
        val nextCardState: FsrsCardState
        var nextLapses = current.lapses
        val nextReps = current.reps + 1

        if (ghostLevel > 0 && nextGhostLevel > 0) {
            // Active ghost exorcism step: do NOT compound short-term stability inflation on 2h intervals.
            val baseDifficulty = if (current.difficulty in 1.0..10.0) current.difficulty else initDifficulty(ReviewRating.AGAIN.value)
            nextDifficulty = clampDifficulty(nextDifficulty(baseDifficulty, g))
            if (rating == ReviewRating.AGAIN) {
                nextLapses += 1
                val baseS = if (current.stability > 0.01) current.stability else initStability(ReviewRating.AGAIN.value)
                nextStability = min(baseS, max(0.01, shortTermStability(baseS, g)))
            } else {
                // Keep stability anchored while working through remaining ghost steps
                nextStability = max(0.4, current.stability)
            }
            nextCardState = FsrsCardState.RELEARNING
        } else if (ghostLevel > 0 && nextGhostLevel == 0 && rating != ReviewRating.AGAIN) {
            // Final ghost exorcism rep: graduate gently into normal REVIEW without runaway stability
            val baseDifficulty = if (current.difficulty in 1.0..10.0) current.difficulty else initDifficulty(g)
            nextDifficulty = clampDifficulty(nextDifficulty(baseDifficulty, g))
            val baseS = if (current.stability > 0.01) current.stability else initStability(ReviewRating.HARD.value)
            val graduatedS = if (elapsedDays < 1.0) {
                max(baseS, shortTermStability(baseS, g))
            } else {
                val r = retrievability(elapsedDays, baseS)
                nextRecallStability(nextDifficulty, baseS, r, g)
            }
            // Cap graduated stability after exorcising a ghost to keep early re-tests honest
            nextStability = min(max(1.0, graduatedS), max(baseS * 1.5, 3.0))
            nextCardState = FsrsCardState.REVIEW
        } else if (isNewCard) {
            nextDifficulty = clampDifficulty(initDifficulty(g))
            nextStability = max(0.01, initStability(g))
            nextCardState = when (rating) {
                ReviewRating.AGAIN -> FsrsCardState.LEARNING
                ReviewRating.HARD -> FsrsCardState.LEARNING
                ReviewRating.GOOD -> FsrsCardState.REVIEW
                ReviewRating.EASY -> FsrsCardState.REVIEW
            }
        } else {
            val r = retrievability(elapsedDays, max(0.01, current.stability))
            nextDifficulty = clampDifficulty(nextDifficulty(current.difficulty, g))

            if (rating == ReviewRating.AGAIN) {
                nextLapses += 1
            }

            if (elapsedDays < 1.0) {
                // Same-day review: if a mature card (S > 2d) is forgotten early, apply full forget stability
                // so a 100d card drops sharply instead of staying near 50d via shortTermStability.
                nextStability = if (rating == ReviewRating.AGAIN && current.stability > 2.0) {
                    min(current.stability, max(0.01, nextForgetStability(nextDifficulty, current.stability, r)))
                } else {
                    val shortS = max(0.01, shortTermStability(current.stability, g))
                    if (rating == ReviewRating.AGAIN) min(current.stability, shortS) else shortS
                }
            } else {
                nextStability = if (rating == ReviewRating.AGAIN) {
                    max(0.01, nextForgetStability(nextDifficulty, current.stability, r))
                } else {
                    max(0.01, nextRecallStability(nextDifficulty, current.stability, r, g))
                }
            }

            nextCardState = when {
                rating == ReviewRating.AGAIN -> FsrsCardState.RELEARNING
                current.cardState == FsrsCardState.LEARNING && rating == ReviewRating.HARD -> FsrsCardState.LEARNING
                else -> FsrsCardState.REVIEW
            }
        }

        val intervalMillis: Long = when {
            rating == ReviewRating.AGAIN -> 10L * 60L * 1000L // 10 minutes
            nextGhostLevel > 0 -> when (nextGhostLevel) {
                // Expanding spacing across days instead of same-day cramming: 4h -> 12h -> 1d -> 2d
                4 -> 4L * 60L * 60L * 1000L
                3 -> 12L * 60L * 60L * 1000L
                2 -> 24L * 60L * 60L * 1000L
                else -> 48L * 60L * 60L * 1000L
            }
            (current.cardState == FsrsCardState.NEW || current.cardState == FsrsCardState.LEARNING) &&
                rating == ReviewRating.HARD -> 12L * 60L * 60L * 1000L // 12 hours
            else -> {
                val days = nextIntervalDays(nextStability, effectiveRetention)
                (days * MILLIS_PER_DAY).toLong()
            }
        }

        val scheduledDays = intervalMillis.toDouble() / MILLIS_PER_DAY

        val updated = FsrsState(
            stability = nextStability,
            difficulty = nextDifficulty,
            elapsedDays = elapsedDays,
            scheduledDays = scheduledDays,
            reps = nextReps,
            lapses = nextLapses,
            cardState = nextCardState,
            lastReviewEpochMs = nowEpochMs,
            dueEpochMs = nowEpochMs + intervalMillis,
        )
        return SchedulingOutcome(
            rating = rating,
            nextState = updated,
            intervalMillis = intervalMillis,
            nextGhostLevel = nextGhostLevel,
        )
    }

    fun retrievability(elapsedDays: Double, stability: Double): Double {
        if (stability <= 0.0) return 0.0
        return (1.0 + FACTOR * elapsedDays / stability).pow(DECAY)
    }

    private fun initStability(rating: Int): Double = weights[rating - 1]

    private fun initDifficulty(rating: Int): Double =
        weights[4] - exp(weights[5] * (rating - 1).toDouble()) + 1.0

    private fun nextDifficulty(d: Double, rating: Int): Double {
        val deltaD = -weights[6] * (rating - 3).toDouble()
        val dampedD = d + deltaD * (10.0 - d) / 9.0
        val d0Easy = initDifficulty(ReviewRating.EASY.value)
        // Mean reversion toward D0(4)
        return weights[7] * d0Easy + (1.0 - weights[7]) * dampedD
    }

    private fun shortTermStability(s: Double, rating: Int): Double =
        s * exp(weights[17] * ((rating - 3).toDouble() + weights[18]))

    private fun nextRecallStability(d: Double, s: Double, r: Double, rating: Int): Double {
        val hardPenalty = if (rating == ReviewRating.HARD.value) weights[15] else 1.0
        val easyBonus = if (rating == ReviewRating.EASY.value) weights[16] else 1.0
        val growth = exp(weights[8]) *
            (11.0 - d) *
            s.pow(-weights[9]) *
            (exp((1.0 - r) * weights[10]) - 1.0) *
            hardPenalty *
            easyBonus
        return s * (1.0 + growth)
    }

    private fun nextForgetStability(d: Double, s: Double, r: Double): Double {
        val raw = weights[11] *
            d.pow(-weights[12]) *
            ((s + 1.0).pow(weights[13]) - 1.0) *
            exp((1.0 - r) * weights[14])
        return min(raw, s)
    }

    private fun nextIntervalDays(stability: Double, retention: Double = this.desiredRetention): Double {
        val raw = (stability / FACTOR) * (retention.pow(1.0 / DECAY) - 1.0)
        return min(max(1.0, raw.roundToInt().toDouble()), maximumIntervalDays)
    }

    private fun clampDifficulty(d: Double): Double = min(10.0, max(1.0, d))

    companion object {
        const val MILLIS_PER_DAY = 86_400_000.0
        private const val DECAY = -0.5
        private const val FACTOR = 19.0 / 81.0

        /** Official FSRS-5 default 19-parameter weights. */
        val DEFAULT_WEIGHTS_V5 = doubleArrayOf(
            0.40255, 1.18385, 3.173, 15.69105,
            7.1949, 0.5345, 1.4604, 0.0046,
            1.54575, 0.1192, 1.01925,
            1.9395, 0.11, 0.29605, 2.2698,
            0.2315, 2.9898,
            0.51655, 0.6621,
        )

        fun formatIntervalCompact(intervalMillis: Long, russian: Boolean = false): String {
            val minutes = intervalMillis / 60_000L
            return when {
                minutes < 60L -> if (russian) "${max(1, minutes)}м" else "${max(1, minutes)}m"
                minutes < 24L * 60L -> {
                    val hours = minutes / 60L
                    if (russian) "${hours}ч" else "${hours}h"
                }
                minutes < 30L * 24L * 60L -> {
                    val days = (minutes.toDouble() / (24.0 * 60.0)).roundToInt().coerceAtLeast(1)
                    if (russian) "${days}д" else "${days}d"
                }
                minutes < 365L * 24L * 60L -> {
                    val months = (minutes.toDouble() / (30.0 * 24.0 * 60.0))
                    val formatted = String.format(java.util.Locale.US, "%.1f", months).removeSuffix(".0")
                    if (russian) "${formatted}мес" else "${formatted}mo"
                }
                else -> {
                    val years = (minutes.toDouble() / (365.0 * 24.0 * 60.0))
                    val formatted = String.format(java.util.Locale.US, "%.1f", years).removeSuffix(".0")
                    if (russian) "${formatted}г" else "${formatted}y"
                }
            }
        }
    }
}
