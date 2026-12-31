package org.tsumugi.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import org.tsumugi.core.knowledge.FsrsAnalyticsEngine
import java.time.LocalDate
import java.time.ZoneId

/**
 * Daily local SRS review reminder worker.
 * Checks due review count and Vacation Mode locally (0 network calls), posts one quiet
 * notification only when reviews are actually waiting, refreshes the home screen widget,
 * and schedules the next day's reminder at the user's preferred hour.
 */
class SrsReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, TsumugiAppEntryPoint::class.java)
        val prefs = entry.prefsRepository().preferences.first()
        val knowledgeRepo = entry.knowledgeRepository()

        // Always keep home screen widget fresh
        TsumugiSrsWidgetProvider.requestUpdate(applicationContext)

        if (!prefs.srsReminderEnabled) {
            return Result.success()
        }

        try {
            if (!prefs.vacationModeEnabled) {
                val nowMs = System.currentTimeMillis()
                val breakdown = knowledgeRepo.observeDueReviewBreakdown(nowMs, prefs.learnAheadMinutes).first()
                val todayNew = knowledgeRepo.observeTodayNewCardCount().first()
                val todayReviews = knowledgeRepo.observeTodayReviews().first()
                val allowedNew = (prefs.dailyNewCardLimit - todayNew).coerceAtLeast(0)
                val eligibleNew = breakdown.newCardsCount.coerceAtMost(allowedNew)
                val totalEligible = breakdown.reviewsAndGhostsCount + eligibleNew
                val dueCount = if (prefs.dailyReviewCap <= 0) {
                    totalEligible
                } else {
                    totalEligible.coerceAtMost((prefs.dailyReviewCap - todayReviews).coerceAtLeast(0))
                }

                if (dueCount > 0) {
                    val heatmap = knowledgeRepo.observeHeatmapDays().first()
                    val streakDays = computeStreakDays(heatmap)
                    postReminderNotification(applicationContext, dueCount, streakDays)
                }
            }
        } finally {
            // Chain next day's occurrence at the user's preferred local hour
            entry.backgroundTaskScheduler().updateSrsReminder(enabled = true, hour = prefs.srsReminderHour)
        }
        return Result.success()
    }

    private fun computeStreakDays(heatmap: Map<String, Int>): Int {
        var day = LocalDate.now(ZoneId.systemDefault())
        if ((heatmap[day.toString()] ?: 0) <= 0) {
            day = day.minusDays(1)
        }
        var streak = 0
        while ((heatmap[day.toString()] ?: 0) > 0) {
            streak += 1
            day = day.minusDays(1)
        }
        return streak
    }

    private fun postReminderNotification(context: Context, dueCount: Int, streakDays: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Напоминания о повторениях",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Локальные напоминания Tsumugi о накопившихся карточках FSRS"
        }
        nm.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_SRS)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val estMinutes = ((dueCount * 8) / 60).coerceAtLeast(1)
        val body = buildString {
            append("$dueCount карточек ждут повторения · ~$estMinutes мин")
            if (streakDays > 0) append(" · серия $streakDays дн.")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_tsumugi)
            .setContentTitle("Пора повторить карточки · 紡ぎ")
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val WORK_NAME = "tsumugi_srs_daily_reminder"
        private const val CHANNEL_ID = "tsumugi_srs_reminders"
        private const val NOTIFICATION_ID = 4102
    }
}
