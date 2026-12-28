package org.tsumugi.feature.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.knowledge.DailyForecastPoint
import org.tsumugi.core.knowledge.FsrsInsights
import kotlin.math.roundToInt

@Composable
internal fun FsrsInsightsCard(
    insights: FsrsInsights,
    desiredRetention: Double,
    isRu: Boolean,
    onOpenBrowserFilter: (KnowledgeBrowserStatusFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = LocalTsumugiColors.current
    val targetPct = (desiredRetention * 100.0).roundToInt()

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isRu) "Аналитика FSRS-5 · Прогноз" else "FSRS-5 Insights & Forecast",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (isRu) "Цель: $targetPct%" else "Target: $targetPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 3 compact KPI tiles: Unified Streak (+ weekly Freeze), 30d True Retention, 14d Daily Workload
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InsightMiniTile(
                    label = if (isRu) {
                        if (insights.streakFreezeUsed) "🔥 Стрик 🛡️" else "🔥 Стрик"
                    } else {
                        if (insights.streakFreezeUsed) "🔥 Streak 🛡️" else "🔥 Streak"
                    },
                    value = if (isRu) "${insights.currentStreakDays} дн" else "${insights.currentStreakDays}d",
                    sub = if (isRu) "Рекорд: ${insights.bestStreakDays}" else "Best: ${insights.bestStreakDays}",
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                val retentionPct = insights.trueRetention30dPercent
                val retentionColor = when {
                    retentionPct == null -> MaterialTheme.colorScheme.onSurface
                    retentionPct >= targetPct - 3 -> semantics.knownMoss
                    retentionPct >= targetPct - 10 -> semantics.learningIndigo
                    else -> MaterialTheme.colorScheme.error
                }
                InsightMiniTile(
                    label = if (isRu) "🎯 Память 30д" else "🎯 30d Ret.",
                    value = retentionPct?.let { "$it%" } ?: "—",
                    sub = if (isRu) "${insights.reviews30dCount} повт." else "${insights.reviews30dCount} revs",
                    accentColor = retentionColor,
                    modifier = Modifier.weight(1f),
                )
                InsightMiniTile(
                    label = if (isRu) "📅 Прогноз" else "📅 14d Load",
                    value = if (isRu) "~${insights.avgDailyForecast}/д" else "~${insights.avgDailyForecast}/d",
                    sub = if (isRu) "14д: ${insights.totalForecast14Days}" else "14d: ${insights.totalForecast14Days}",
                    accentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }

            // Unified streak note + Weak Spot Diagnosis
            Text(
                text = if (isRu) {
                    "Единый стрик: FSRS, Курс, Чтение, Манга и Видео · 1 авто-заморозка в неделю"
                } else {
                    "Unified streak: FSRS, Course, Reading, Manga & Video · 1 auto-freeze/week"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            insights.weakSpot?.let { spot ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (isRu) {
                                "🔍 Слабое место: ${spot.labelRu} (${spot.accuracyPercent}% точности" +
                                    (if (spot.leechCount > 0) " · ${spot.leechCount} пиявок)" else ")")
                            } else {
                                "🔍 Focus area: ${spot.labelEn} (${spot.accuracyPercent}% accuracy" +
                                    (if (spot.leechCount > 0) " · ${spot.leechCount} leeches)" else ")")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = if (isRu) spot.adviceRu else spot.adviceEn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            // Clickable deck maturity pills -> jump straight into Knowledge Browser with filter applied
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AssistChip(
                    onClick = { onOpenBrowserFilter(KnowledgeBrowserStatusFilter.MATURE) },
                    label = {
                        Text(
                            if (isRu) "Зрелые ≥21д (${insights.matureCount})" else "Mature (${insights.matureCount})",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                )
                AssistChip(
                    onClick = { onOpenBrowserFilter(KnowledgeBrowserStatusFilter.LEARNING) },
                    label = {
                        Text(
                            if (isRu) "Учатся (${insights.youngLearningCount})" else "Learning (${insights.youngLearningCount})",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                )
                AssistChip(
                    onClick = { onOpenBrowserFilter(KnowledgeBrowserStatusFilter.GHOSTS) },
                    label = {
                        Text(
                            if (isRu) "👻 Призраки (${insights.ghostCount})" else "👻 Ghosts (${insights.ghostCount})",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                )
                AssistChip(
                    onClick = { onOpenBrowserFilter(KnowledgeBrowserStatusFilter.LEECHES) },
                    label = {
                        Text(
                            if (isRu) "🩸 Личи (${insights.leechCount})" else "🩸 Leeches (${insights.leechCount})",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                )
                AssistChip(
                    onClick = { onOpenBrowserFilter(KnowledgeBrowserStatusFilter.SUSPENDED) },
                    label = {
                        Text(
                            if (isRu) "🚫 Исключ. (${insights.suspendedCount})" else "🚫 Blocked (${insights.suspendedCount})",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                )
            }

            // 14-day Forecast Bar Chart
            if (insights.forecast14Days.isNotEmpty()) {
                val maxDue = insights.forecast14Days.maxOf { it.dueCount }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isRu) "Нагрузка повторений (14 дней)" else "Review Forecast (14 Days)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (isRu) "Пик: $maxDue/д" else "Peak: $maxDue/d",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ForecastBarChart(
                    points = insights.forecast14Days,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(88.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val ticks = if (isRu) listOf("Сегодня", "+3д", "+7д", "+10д", "+13д")
                    else listOf("Today", "+3d", "+7d", "+10d", "+13d")
                    ticks.forEach { tick ->
                        Text(
                            text = tick,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightMiniTile(
    label: String,
    value: String,
    sub: String,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ForecastBarChart(
    points: List<DailyForecastPoint>,
    modifier: Modifier = Modifier,
) {
    val semantics = LocalTsumugiColors.current
    val todayColor = MaterialTheme.colorScheme.primary
    val upcomingColor = semantics.knownMoss
    val emptyTickColor = MaterialTheme.colorScheme.surfaceVariant
    val guideColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Canvas(modifier = modifier) {
        val count = points.size.coerceAtLeast(1)
        val maxVal = points.maxOfOrNull { it.dueCount }?.coerceAtLeast(1) ?: 1
        val topPad = 4.dp.toPx()
        val bottomPad = 2.dp.toPx()
        val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val gap = 5.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

        // Subtle horizontal guides at 50% and 100%
        drawLine(
            color = guideColor,
            start = Offset(0f, topPad),
            end = Offset(size.width, topPad),
            strokeWidth = 1f,
            pathEffect = dash,
        )
        drawLine(
            color = guideColor,
            start = Offset(0f, topPad + usableHeight * 0.5f),
            end = Offset(size.width, topPad + usableHeight * 0.5f),
            strokeWidth = 1f,
            pathEffect = dash,
        )

        points.forEachIndexed { idx, pt ->
            val x = idx * (barWidth + gap)
            val fraction = pt.dueCount.toFloat() / maxVal.toFloat()
            val minBar = if (pt.dueCount > 0) 6.dp.toPx() else 3.dp.toPx()
            val barHeight = if (pt.dueCount > 0) (usableHeight * fraction).coerceAtLeast(minBar) else minBar
            val y = topPad + usableHeight - barHeight
            val color = when {
                pt.dueCount == 0 -> emptyTickColor
                idx == 0 -> todayColor
                else -> upcomingColor
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
        }
    }
}
