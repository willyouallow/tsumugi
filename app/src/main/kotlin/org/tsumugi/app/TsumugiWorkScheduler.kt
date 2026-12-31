package org.tsumugi.app

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.tsumugi.core.sync.BackgroundTaskScheduler
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TsumugiWorkScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : BackgroundTaskScheduler {

    override fun updateSrsReminder(enabled: Boolean, hour: Int) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(SrsReminderWorker.WORK_NAME)
            return
        }
        val delayMs = BackgroundTaskScheduler.computeNextReminderDelayMs(
            nowEpochMs = System.currentTimeMillis(),
            targetHour = hour,
        )
        val request = OneTimeWorkRequestBuilder<SrsReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniqueWork(
            SrsReminderWorker.WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun updateWebDavAutoSync(enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(WebDavAutoSyncWorker.WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<WebDavAutoSyncWorker>(12, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(
            WebDavAutoSyncWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    override fun refreshSrsWidget() {
        TsumugiSrsWidgetProvider.requestUpdate(context)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BackgroundSchedulerModule {
    @Binds
    @Singleton
    abstract fun bindBackgroundTaskScheduler(impl: TsumugiWorkScheduler): BackgroundTaskScheduler
}
