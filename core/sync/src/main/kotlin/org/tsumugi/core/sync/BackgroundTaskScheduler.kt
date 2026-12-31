package org.tsumugi.core.sync

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Clean boundary between feature modules and `:app` WorkManager / AppWidget implementations.
 * Keeps `feature:*` modules free of WorkManager and AppWidget platform wiring.
 */
interface BackgroundTaskScheduler {
    fun updateSrsReminder(enabled: Boolean, hour: Int)
    fun updateWebDavAutoSync(enabled: Boolean)
    fun refreshSrsWidget()

    companion object {
        /**
         * Computes the positive delay in milliseconds until the next local occurrence of [targetHour]:00.
         * Always schedules at least 60 seconds into the future to avoid immediate re-fire loops.
         */
        fun computeNextReminderDelayMs(
            nowEpochMs: Long,
            targetHour: Int,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): Long {
            val safeHour = targetHour.coerceIn(7, 22)
            val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowEpochMs), zoneId)
            var next = now.withHour(safeHour).withMinute(0).withSecond(0).withNano(0)
            if (!next.isAfter(now.plusMinutes(1))) {
                next = next.plusDays(1)
            }
            return (next.toInstant().toEpochMilli() - nowEpochMs).coerceAtLeast(60_000L)
        }
    }
}
