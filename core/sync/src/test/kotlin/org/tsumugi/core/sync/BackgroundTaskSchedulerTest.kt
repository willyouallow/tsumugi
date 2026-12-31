package org.tsumugi.core.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class BackgroundTaskSchedulerTest {

    @Test
    fun `computeNextReminderDelayMs schedules same day if target hour is still ahead`() {
        val now = ZonedDateTime.of(2026, 6, 15, 14, 30, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val delayMs = BackgroundTaskScheduler.computeNextReminderDelayMs(now, targetHour = 19, zoneId = ZoneOffset.UTC)
        assertEquals(4L * 3600_000L + 30L * 60_000L, delayMs)
    }

    @Test
    fun `computeNextReminderDelayMs rolls over to next day when target hour already passed`() {
        val now = ZonedDateTime.of(2026, 6, 15, 20, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val delayMs = BackgroundTaskScheduler.computeNextReminderDelayMs(now, targetHour = 19, zoneId = ZoneOffset.UTC)
        assertEquals(23L * 3600_000L, delayMs)
    }

    @Test
    fun `computeNextReminderDelayMs clamps invalid hours safely into 7 to 22 range`() {
        val now = ZonedDateTime.of(2026, 6, 15, 6, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val low = BackgroundTaskScheduler.computeNextReminderDelayMs(now, targetHour = 2, zoneId = ZoneOffset.UTC)
        assertEquals(3600_000L, low) // clamped to 07:00
        assertTrue(BackgroundTaskScheduler.computeNextReminderDelayMs(now, targetHour = 25, zoneId = ZoneOffset.UTC) > 0L)
    }
}
