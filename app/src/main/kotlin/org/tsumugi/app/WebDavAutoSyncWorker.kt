package org.tsumugi.app

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import org.tsumugi.core.sync.WebDavSyncClient

/**
 * Optional periodic WebDAV background merge worker.
 * Only executes when the user explicitly configures WebDAV AND enables auto-sync.
 * Uses ETag/If-Match optimistic concurrency and silently skips when offline.
 */
class WebDavAutoSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, TsumugiAppEntryPoint::class.java)
        val prefsRepo = entry.prefsRepository()
        val prefs = prefsRepo.preferences.first()
        if (!prefs.webDavAutoSyncEnabled) return Result.success()

        val cfg = WebDavSyncClient.WebDavConfig(prefs.webDavUrl, prefs.webDavUser, prefs.webDavPass)
        if (!cfg.isConfigured) return Result.success()

        val client = entry.webDavSyncClient()
        val repo = entry.knowledgeRepository()
        val localPrefsBackup = prefs.toBackupPreferences()

        for (attempt in 1..2) {
            val remote = client.downloadRemoteSnapshotWithEtag(cfg).getOrNull()
                ?: return Result.success() // Offline or transient error; retry on next scheduled window
            val remoteJson = remote.json
            val (_, unifiedJson) = if (!remoteJson.isNullOrBlank()) {
                runCatching {
                    repo.mergeRemoteSnapshotJson(
                        remoteJson = remoteJson,
                        localPreferences = localPrefsBackup,
                    )
                }.getOrNull() ?: return Result.success()
            } else {
                0 to repo.exportSnapshotJson(preferences = localPrefsBackup)
            }
            when (client.uploadSnapshotChecked(cfg, unifiedJson, expectedEtag = remote.etag)) {
                is WebDavSyncClient.UploadOutcome.Success -> return Result.success()
                is WebDavSyncClient.UploadOutcome.PreconditionFailed -> if (attempt == 1) continue else return Result.success()
                is WebDavSyncClient.UploadOutcome.Error -> return Result.success()
            }
        }
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "tsumugi_webdav_auto_sync"
    }
}
