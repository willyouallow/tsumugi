package org.tsumugi.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Lightweight Washi-dark home screen widget displaying due SRS reviews, current daily streak,
 * and a 1-tap Review button deep-linking directly into the SRS tab.
 */
class TsumugiSrsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidgetsNow(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val ids = manager.getAppWidgetIds(ComponentName(appCtx, TsumugiSrsWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { updateWidgetsNow(appCtx, manager, ids) }
            }
        }

        private suspend fun updateWidgetsNow(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray,
        ) {
            val entry = EntryPointAccessors.fromApplication(context, TsumugiAppEntryPoint::class.java)
            val prefs = entry.prefsRepository().preferences.first()
            val repo = entry.knowledgeRepository()

            val dueCount = if (prefs.vacationModeEnabled) {
                0
            } else {
                val nowMs = System.currentTimeMillis()
                val breakdown = repo.observeDueReviewBreakdown(nowMs, prefs.learnAheadMinutes).first()
                val todayNew = repo.observeTodayNewCardCount().first()
                val todayReviews = repo.observeTodayReviews().first()
                val allowedNew = (prefs.dailyNewCardLimit - todayNew).coerceAtLeast(0)
                val eligibleNew = breakdown.newCardsCount.coerceAtMost(allowedNew)
                val totalEligible = breakdown.reviewsAndGhostsCount + eligibleNew
                if (prefs.dailyReviewCap <= 0) {
                    totalEligible
                } else {
                    totalEligible.coerceAtMost((prefs.dailyReviewCap - todayReviews).coerceAtLeast(0))
                }
            }

            val heatmap = repo.observeHeatmapDays().first()
            var day = LocalDate.now(ZoneId.systemDefault())
            if ((heatmap[day.toString()] ?: 0) <= 0) day = day.minusDays(1)
            var streak = 0
            while ((heatmap[day.toString()] ?: 0) > 0) {
                streak += 1
                day = day.minusDays(1)
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_SRS)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                4109,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val dueLabel = when {
                prefs.vacationModeEnabled -> "Пауза (отпуск)"
                dueCount == 0 -> "Все повторено"
                else -> "Повторить: $dueCount"
            }
            val streakLabel = if (streak > 0) "Серия: $streak дн." else "Начните серию сегодня"

            for (id in widgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_tsumugi_srs).apply {
                    setTextViewText(R.id.widget_due_text, dueLabel)
                    setTextViewText(R.id.widget_streak_text, streakLabel)
                    setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                    setOnClickPendingIntent(R.id.widget_action_btn, pendingIntent)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}
