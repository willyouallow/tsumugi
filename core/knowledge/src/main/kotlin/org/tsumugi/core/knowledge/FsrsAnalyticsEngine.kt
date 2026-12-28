package org.tsumugi.core.knowledge

import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.ReviewRating
import org.tsumugi.core.model.UserKnowledge
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class DailyForecastPoint(
    val dayOffset: Int,
    val date: LocalDate,
    val dueCount: Int,
)

data class StreakSummary(
    val currentDays: Int = 0,
    val bestDays: Int = 0,
    val freezeUsedInCurrentStreak: Boolean = false,
)

data class WeakSpotDiagnosis(
    val entityType: EntityType,
    val labelRu: String,
    val labelEn: String,
    val accuracyPercent: Int,
    val reviewCount: Int,
    val leechCount: Int,
    val adviceRu: String,
    val adviceEn: String,
)

data class DailyReviewCapResult<T>(
    val visibleItems: List<T>,
    val deferredReviewCount: Int,
    val hiddenNewCount: Int,
    val isCapReached: Boolean,
)

data class FsrsInsights(
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val streakFreezeUsed: Boolean = false,
    val trueRetention30dPercent: Int? = null,
    val reviews30dCount: Int = 0,
    val matureCount: Int = 0,
    val youngLearningCount: Int = 0,
    val ghostCount: Int = 0,
    val leechCount: Int = 0,
    val suspendedCount: Int = 0,
    val weakSpot: WeakSpotDiagnosis? = null,
    val forecast14Days: List<DailyForecastPoint> = emptyList(),
) {
    val totalForecast14Days: Int
        get() = forecast14Days.sumOf { it.dueCount }

    val avgDailyForecast: Int
        get() = if (forecast14Days.isEmpty()) 0 else (totalForecast14Days.toDouble() / forecast14Days.size).roundToInt()
}

/**
 * Pure-Kotlin FSRS & Unified Habit analytics calculator:
 * - Unified current & best streaks across SRS + Course + Reading/Manga/Video with 1 automatic Streak Freeze per 7-day window
 * - 30-day True Retention % (recalled ratings >= HARD divided by total reviews)
 * - Weak-spot category diagnostics by EntityType (`LEXEME`, `KANJI`, `GRAMMAR`)
 * - Anti-burnout Daily Review Cap backlog smoothing (Ghosts > Due Reviews > New Cards)
 * - Deck maturity breakdown & 14-day due workload forecast
 */
object FsrsAnalyticsEngine {

    const val MATURE_STABILITY_DAYS = 21.0
    const val LEECH_LAPSES_THRESHOLD = 4
    const val FREEZE_WINDOW_DAYS = 7L

    /** Backwards-compatible strict streak computation (no freeze). */
    fun computeStreaks(dayKeys: Collection<String>, today: LocalDate): Pair<Int, Int> {
        val summary = computeUnifiedStreak(dayKeys, today, allowWeeklyFreeze = false)
        return summary.currentDays to summary.bestDays
    }

    /**
     * Unified habit streak across all Japanese activity (SRS, Course, Reading, Manga, Video).
     * When [allowWeeklyFreeze] is true, up to 1 missed day per 7-day window is automatically bridged
     * without breaking the streak, reducing burnout guilt while preserving consistency.
     */
    fun computeUnifiedStreak(
        dayKeys: Collection<String>,
        today: LocalDate,
        allowWeeklyFreeze: Boolean = true,
    ): StreakSummary {
        val sortedDates = dayKeys.mapNotNull { key ->
            runCatching { LocalDate.parse(key) }.getOrNull()
        }.distinct().sorted()

        if (sortedDates.isEmpty()) return StreakSummary()

        // Best historical streak (allowing at most 1 single-day gap per 7-day span if freeze enabled)
        var best = 1
        var run = 1
        var lastFreezeDate: LocalDate? = null
        var lastGapIndex = 0
        for (i in 1 until sortedDates.size) {
            val prev = sortedDates[i - 1]
            val curr = sortedDates[i]
            val gap = ChronoUnit.DAYS.between(prev, curr)
            when {
                gap == 1L -> {
                    run += 1
                }
                gap == 2L && allowWeeklyFreeze -> {
                    val missed = prev.plusDays(1)
                    // If the gaps conflict, retain the active suffix after the previous gap.
                    run = if (lastFreezeDate != null &&
                        ChronoUnit.DAYS.between(lastFreezeDate, missed) < FREEZE_WINDOW_DAYS
                    ) i - lastGapIndex + 1 else run + 1
                    lastGapIndex = i
                    lastFreezeDate = missed
                }
                else -> {
                    run = 1
                    lastFreezeDate = null
                }
            }
            if (run > best) best = run
        }

        val dateSet = sortedDates.toHashSet()
        // Current streak anchor: today, yesterday (grace), or 2 days ago if weekly freeze bridges yesterday
        var freezeUsedCurrent = false
        var lastCurrentFreeze: LocalDate? = null
        val anchor: LocalDate? = when {
            today in dateSet -> today
            today.minusDays(1) in dateSet -> today.minusDays(1)
            allowWeeklyFreeze && today.minusDays(2) in dateSet -> {
                freezeUsedCurrent = true
                lastCurrentFreeze = today.minusDays(1)
                today.minusDays(2)
            }
            else -> null
        }

        var current = 0
        var cursor = anchor
        while (cursor != null && cursor in dateSet) {
            current += 1
            val prevDay = cursor.minusDays(1)
            val twoDaysBack = cursor.minusDays(2)
            cursor = when {
                prevDay in dateSet -> prevDay
                allowWeeklyFreeze && twoDaysBack in dateSet &&
                    (lastCurrentFreeze == null || ChronoUnit.DAYS.between(prevDay, lastCurrentFreeze) >= FREEZE_WINDOW_DAYS) -> {
                    freezeUsedCurrent = true
                    lastCurrentFreeze = prevDay
                    twoDaysBack
                }
                else -> null
            }
        }

        if (current > best) best = current
        return StreakSummary(
            currentDays = current,
            bestDays = best,
            freezeUsedInCurrentStreak = freezeUsedCurrent,
        )
    }

    /**
     * Applies both the Daily Review Cap (anti-burnout backlog smoother) and the Daily New Card Limit.
     * Priority order when capping: Ghosts & urgent due reviews first, then new cards only if cap leaves room.
     */
    fun <T> applyDailyReviewCap(
        reviewsAndGhosts: List<T>,
        newCards: List<T>,
        todayReviews: Int,
        dailyReviewCap: Int,
        remainingNewQuota: Int,
    ): DailyReviewCapResult<T> {
        val visibleNewBase = newCards.take(remainingNewQuota.coerceAtLeast(0))
        val hiddenNewByNewLimit = (newCards.size - visibleNewBase.size).coerceAtLeast(0)

        if (dailyReviewCap <= 0) {
            return DailyReviewCapResult(
                visibleItems = reviewsAndGhosts + visibleNewBase,
                deferredReviewCount = 0,
                hiddenNewCount = hiddenNewByNewLimit,
                isCapReached = false,
            )
        }

        val remainingReviewBudget = (dailyReviewCap - todayReviews).coerceAtLeast(0)
        if (remainingReviewBudget == 0) {
            return DailyReviewCapResult(
                visibleItems = emptyList(),
                deferredReviewCount = reviewsAndGhosts.size,
                hiddenNewCount = newCards.size,
                isCapReached = reviewsAndGhosts.isNotEmpty() || newCards.isNotEmpty(),
            )
        }

        val visibleReviews = reviewsAndGhosts.take(remainingReviewBudget)
        val deferredReviews = (reviewsAndGhosts.size - visibleReviews.size).coerceAtLeast(0)
        val roomForNew = (remainingReviewBudget - visibleReviews.size).coerceAtLeast(0)
        val visibleNew = visibleNewBase.take(roomForNew)
        val totalHiddenNew = (newCards.size - visibleNew.size).coerceAtLeast(0)

        return DailyReviewCapResult(
            visibleItems = visibleReviews + visibleNew,
            deferredReviewCount = deferredReviews,
            hiddenNewCount = totalHiddenNew,
            isCapReached = false,
        )
    }

    fun computeWeakSpot(
        recentByType: List<Pair<EntityType, Int>>,
        knowledge: List<UserKnowledge>,
    ): WeakSpotDiagnosis? {
        if (recentByType.size < 8) return null
        val grouped = mapOf(
            EntityType.GRAMMAR to recentByType.filter { it.first == EntityType.GRAMMAR }.map { it.second },
            EntityType.KANJI_READ to recentByType.filter {
                it.first == EntityType.KANJI_READ || it.first == EntityType.KANJI_WRITE
            }.map { it.second },
            EntityType.LEXEME to recentByType.filter { it.first == EntityType.LEXEME }.map { it.second },
        )
        val activeLeeches = knowledge.filter {
            it.status != KnowledgeStatus.SUSPENDED && it.fsrs.lapses >= LEECH_LAPSES_THRESHOLD
        }
        val candidates = grouped.mapNotNull { (type, ratings) ->
            if (ratings.size < 5) return@mapNotNull null
            val acc = computeTrueRetentionPercent(ratings) ?: return@mapNotNull null
            val leeches = when (type) {
                EntityType.KANJI_READ -> activeLeeches.count {
                    it.entityType == EntityType.KANJI_READ || it.entityType == EntityType.KANJI_WRITE
                }
                else -> activeLeeches.count { it.entityType == type }
            }
            if (acc >= 85 && leeches == 0) return@mapNotNull null
            when (type) {
                EntityType.GRAMMAR -> WeakSpotDiagnosis(
                    entityType = EntityType.GRAMMAR,
                    labelRu = "Грамматика",
                    labelEn = "Grammar",
                    accuracyPercent = acc,
                    reviewCount = ratings.size,
                    leechCount = leeches,
                    adviceRu = "Совет: 5 минут контекстных подстановок или Сравнений в Грамматике.",
                    adviceEn = "Tip: spend 5 minutes on contextual fill-in-the-blank or Nuance Comparisons.",
                )
                EntityType.KANJI_READ -> WeakSpotDiagnosis(
                    entityType = EntityType.KANJI_READ,
                    labelRu = "Кандзи",
                    labelEn = "Kanji",
                    accuracyPercent = acc,
                    reviewCount = ratings.size,
                    leechCount = leeches,
                    adviceRu = "Совет: откройте мнемоники и пропись проблемных иероглифов в разделе Кандзи.",
                    adviceEn = "Tip: review mnemonics and stroke order for tricky kanji.",
                )
                else -> WeakSpotDiagnosis(
                    entityType = EntityType.LEXEME,
                    labelRu = "Лексика",
                    labelEn = "Vocabulary",
                    accuracyPercent = acc,
                    reviewCount = ratings.size,
                    leechCount = leeches,
                    adviceRu = "Совет: прочитайте рассказ уровня i+1, чтобы закрепить слова в живом контексте.",
                    adviceEn = "Tip: read an i+1 graded story to reinforce vocabulary in natural context.",
                )
            }
        }
        return candidates.minByOrNull { it.accuracyPercent - it.leechCount * 3 }
    }

    fun computeTrueRetentionPercent(ratings: Collection<Int>): Int? {
        if (ratings.isEmpty()) return null
        val passed = ratings.count { it >= ReviewRating.HARD.value }
        return ((passed * 100.0) / ratings.size).roundToInt().coerceIn(0, 100)
    }

    fun computeForecast(
        knowledge: List<UserKnowledge>,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
        days: Int = 14,
    ): List<DailyForecastPoint> {
        val counts = IntArray(days)
        for (item in knowledge) {
            val active = item.status == KnowledgeStatus.LEARNING || item.status == KnowledgeStatus.KNOWN
            if (!active || item.fsrs.dueEpochMs <= 0L) continue
            val dueDate = Instant.ofEpochMilli(item.fsrs.dueEpochMs).atZone(zone).toLocalDate()
            if (!dueDate.isAfter(today)) {
                counts[0] += 1
            } else {
                val offset = ChronoUnit.DAYS.between(today, dueDate).toInt()
                if (offset in 1 until days) {
                    counts[offset] += 1
                }
            }
        }
        return (0 until days).map { offset ->
            DailyForecastPoint(
                dayOffset = offset,
                date = today.plusDays(offset.toLong()),
                dueCount = counts[offset],
            )
        }
    }

    fun computeInsights(
        knowledge: List<UserKnowledge>,
        reviewDayKeys: Collection<String>,
        recent30dRatings: Collection<Int>,
        today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
        zone: ZoneId = ZoneId.systemDefault(),
        extraActiveDayKeys: Collection<String> = emptyList(),
        recentDiagnosticsByType: List<Pair<EntityType, Int>> = emptyList(),
    ): FsrsInsights {
        val unifiedDays = (reviewDayKeys + extraActiveDayKeys).distinct()
        val streak = computeUnifiedStreak(unifiedDays, today, allowWeeklyFreeze = true)
        val retention = computeTrueRetentionPercent(recent30dRatings)
        val activeItems = knowledge.filter {
            it.status != KnowledgeStatus.SUSPENDED && it.status != KnowledgeStatus.IGNORED
        }
        return FsrsInsights(
            currentStreakDays = streak.currentDays,
            bestStreakDays = streak.bestDays,
            streakFreezeUsed = streak.freezeUsedInCurrentStreak,
            trueRetention30dPercent = retention,
            reviews30dCount = recent30dRatings.size,
            matureCount = activeItems.count { it.status == KnowledgeStatus.KNOWN && it.fsrs.stability >= MATURE_STABILITY_DAYS },
            youngLearningCount = activeItems.count {
                it.status == KnowledgeStatus.LEARNING || (it.status == KnowledgeStatus.KNOWN && it.fsrs.stability < MATURE_STABILITY_DAYS)
            },
            ghostCount = activeItems.count { it.ghostLevel > 0 },
            leechCount = activeItems.count { it.fsrs.lapses >= LEECH_LAPSES_THRESHOLD },
            suspendedCount = knowledge.count { it.status == KnowledgeStatus.SUSPENDED },
            weakSpot = computeWeakSpot(recentDiagnosticsByType, knowledge),
            forecast14Days = computeForecast(knowledge, today, zone, days = 14),
        )
    }
}
