package org.tsumugi.core.knowledge

import androidx.room.withTransaction
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.tsumugi.core.model.CourseQueueState

/**
 * Handles transactional v8 JSON snapshot export, import, and conflict-free two-way WebDAV merge.
 * Extracted from [KnowledgeGraphRepository] to keep persistence responsibilities modular.
 */
internal class KnowledgeBackupManager(
    private val dao: KnowledgeDao,
    private val database: TsumugiUserDatabase,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    suspend fun exportSnapshotJson(
        nowMs: Long = System.currentTimeMillis(),
        preferences: PreferencesBackup? = null,
    ): String = database.withTransaction {
        val mediaProgress = dao.getAllMediaItemsSnapshot()
            .filter { it.currentChapterIndex > 0 || it.scrollPercent > 0f || it.progressPosition > 0 }
            .map {
                MediaProgressBackup(
                    mediaId = it.id,
                    currentChapterIndex = it.currentChapterIndex,
                    scrollPercent = it.scrollPercent,
                    progressPosition = it.progressPosition,
                )
            }
        val snapshot = KnowledgeBackupSnapshot(
            formatVersion = 9,
            exportedAtMs = nowMs,
            knowledge = dao.getAllKnowledgeSnapshot().map { it.toModel() },
            minedCards = dao.getAllMinedCardsSnapshot().map { it.toModel() },
            userNotes = dao.getAllNotesSnapshot().map { it.toModel() },
            completedLessons = dao.getAllCompletedLessonsSnapshot().map { it.toModel() },
            undoneReviews = dao.getUndoneReviews().map { it.key() },
            reviewLogs = dao.getAllReviewLogsSnapshot().map { it.toBackup() },
            readingSessions = dao.getAllReadingSessionsSnapshot().map { it.toBackup() },
            bookmarks = dao.getAllBookmarksSnapshot().map { it.toModel() },
            studySchedules = dao.getAllSchedulesSnapshot().map { it.toModel() },
            courseQueue = dao.getAllCourseQueueSnapshot().map { it.toModel() },
            mediaProgress = mediaProgress,
            preferences = preferences,
        )
        json.encodeToString(snapshot)
    }

    suspend fun importSnapshotJson(
        rawJson: String,
        onPreferencesRestored: (suspend (PreferencesBackup) -> Unit)? = null,
    ): Int = database.withTransaction {
        val snapshot = json.decodeFromString<KnowledgeBackupSnapshot>(rawJson)
        dao.upsertAllKnowledge(snapshot.knowledge.map { it.toEntity() })
        dao.upsertAllMinedCards(snapshot.minedCards.map { it.copy(id = 0L).toEntity() })
        if (snapshot.userNotes.isNotEmpty()) {
            dao.upsertAllNotes(snapshot.userNotes.map { it.toEntity() })
        }
        if (snapshot.completedLessons.isNotEmpty()) {
            dao.upsertAllCompletedLessons(snapshot.completedLessons.map { it.toEntity() })
        }
        mergeAuxiliarySnapshotData(snapshot)
        snapshot.preferences?.let { prefs -> onPreferencesRestored?.invoke(prefs) }
        snapshot.knowledge.size
    }

    /**
     * Conflict-free merge for WebDAV Sync:
     * Keeps the most recently updated / higher-rep FSRS entry per (entityType, entityId),
     * unions all mined cards, custom mnemonics/notes, completed lessons, review logs,
     * reading sessions, bookmarks, study schedules, course queue state, and furthest book positions
     * without discarding local progress.
     */
    suspend fun mergeRemoteSnapshotJson(
        remoteJson: String,
        localPreferences: PreferencesBackup? = null,
        onRemotePreferences: (suspend (PreferencesBackup) -> Unit)? = null,
    ): Pair<Int, String> = database.withTransaction {
        val remote = json.decodeFromString<KnowledgeBackupSnapshot>(remoteJson)
        val localKnowledge = dao.getAllKnowledgeSnapshot().map { it.toModel() }
            .associateBy { "${it.entityType.name}::${it.entityId}" }
            .toMutableMap()

        var mergedUpdates = 0
        for (rk in remote.knowledge) {
            val key = "${rk.entityType.name}::${rk.entityId}"
            val lk = localKnowledge[key]
            if (lk == null || rk.updatedAtMs > lk.updatedAtMs || (rk.updatedAtMs == lk.updatedAtMs && rk.fsrs.reps > lk.fsrs.reps)) {
                localKnowledge[key] = rk
                mergedUpdates += 1
            }
        }

        val localCards = dao.getAllMinedCardsSnapshot().map { it.toModel() }
            .associateBy { it.entityId }
            .toMutableMap()
        for (rc in remote.minedCards) {
            val lc = localCards[rc.entityId]
            if (lc == null) {
                localCards[rc.entityId] = rc.copy(id = 0L)
            } else if (lc.sentenceJp.isBlank() && rc.sentenceJp.isNotBlank()) {
                localCards[rc.entityId] = lc.copy(sentenceJp = rc.sentenceJp)
            }
        }

        val localNotes = dao.getAllNotesSnapshot().map { it.toModel() }
            .associateBy { it.itemKey }
            .toMutableMap()
        for (rn in remote.userNotes) {
            val ln = localNotes[rn.itemKey]
            if (ln == null || rn.updatedAtMs > ln.updatedAtMs) {
                localNotes[rn.itemKey] = rn
            }
        }

        val localLessons = dao.getAllCompletedLessonsSnapshot().map { it.toModel() }
            .associateBy { it.lessonId }
            .toMutableMap()
        for (rl in remote.completedLessons) {
            val ll = localLessons[rl.lessonId]
            if (ll == null) {
                localLessons[rl.lessonId] = rl
            } else {
                localLessons[rl.lessonId] = ll.copy(
                    completedAtMs = maxOf(ll.completedAtMs, rl.completedAtMs),
                    bestScorePercent = maxOf(ll.bestScorePercent, rl.bestScorePercent),
                    attempts = maxOf(ll.attempts, rl.attempts),
                )
            }
        }

        dao.upsertAllKnowledge(localKnowledge.values.map { it.toEntity() })
        dao.upsertAllMinedCards(localCards.values.map { it.toEntity() })
        if (localNotes.isNotEmpty()) {
            dao.upsertAllNotes(localNotes.values.map { it.toEntity() })
        }
        if (localLessons.isNotEmpty()) {
            dao.upsertAllCompletedLessons(localLessons.values.map { it.toEntity() })
        }
        mergedUpdates += mergeAuxiliarySnapshotData(remote)
        if (remote.preferences != null && localPreferences == null) {
            onRemotePreferences?.invoke(remote.preferences)
        }
        val unifiedJson = exportSnapshotJson(preferences = localPreferences ?: remote.preferences)
        mergedUpdates to unifiedJson
    }

    private suspend fun mergeAuxiliarySnapshotData(snapshot: KnowledgeBackupSnapshot): Int {
        var addedCount = 0

        val localLogs = dao.getAllReviewLogsSnapshot().map { it.toBackup() }
        val existing = localLogs.mapTo(hashSetOf()) { it.reviewKey() }
        val localUndone = dao.getUndoneReviews().mapTo(hashSetOf()) { it.key() }
        val remoteUndone = snapshot.undoneReviews.toSet()
        val cancelled = localUndone + remoteUndone
        val newCancellations = remoteUndone - localUndone
        if (newCancellations.isNotEmpty()) {
            dao.recordUndoneReviews(newCancellations.map {
                UndoneReviewEntity(it.entityType, it.entityId, it.reviewEpochMs)
            })
            addedCount += newCancellations.size
        }
        if (cancelled.isNotEmpty()) dao.removeUndoneLogs()
        val newLogs = snapshot.reviewLogs.newReviews(existing, cancelled)
        if (newLogs.isNotEmpty()) {
            dao.insertAllReviewLogs(newLogs.map { it.toEntity() })
            addedCount += newLogs.size
        }

        if (snapshot.readingSessions.isNotEmpty()) {
            val existingSessionKeys = dao.getAllReadingSessionsSnapshot()
                .mapTo(HashSet()) { "${it.mediaId}::${it.endedAtMs}" }
            val newSessions = snapshot.readingSessions
                .distinctBy { "${it.mediaId}::${it.endedAtMs}" }
                .filter { "${it.mediaId}::${it.endedAtMs}" !in existingSessionKeys }
                .map { it.toEntity() }
            if (newSessions.isNotEmpty()) {
                dao.insertAllReadingSessions(newSessions)
                addedCount += newSessions.size
            }
        }

        if (snapshot.bookmarks.isNotEmpty()) {
            val existingBookmarkKeys = dao.getAllBookmarksSnapshot()
                .mapTo(HashSet()) { "${it.mediaId}::${it.chapterIndex}::${(it.scrollPercent * 1000).toInt()}" }
            val newBookmarks = snapshot.bookmarks
                .distinctBy { "${it.mediaId}::${it.chapterIndex}::${(it.scrollPercent * 1000).toInt()}" }
                .filter { "${it.mediaId}::${it.chapterIndex}::${(it.scrollPercent * 1000).toInt()}" !in existingBookmarkKeys }
                .map { it.copy(id = 0L).toEntity() }
            if (newBookmarks.isNotEmpty()) {
                dao.insertAllBookmarks(newBookmarks)
                addedCount += newBookmarks.size
            }
        }

        if (snapshot.studySchedules.isNotEmpty()) {
            val localSchedules = dao.getAllSchedulesSnapshot().map { it.toModel() }
                .associateBy { it.id }
                .toMutableMap()
            var scheduleChanged = false
            for (rs in snapshot.studySchedules) {
                val ls = localSchedules[rs.id]
                if (ls == null) {
                    localSchedules[rs.id] = rs
                    scheduleChanged = true
                    addedCount += 1
                } else {
                    val merged = ls.copy(
                        completedCount = maxOf(ls.completedCount, rs.completedCount),
                        totalCount = maxOf(ls.totalCount, rs.totalCount),
                        isActive = ls.isActive || rs.isActive,
                    )
                    if (merged != ls) {
                        localSchedules[rs.id] = merged
                        scheduleChanged = true
                    }
                }
            }
            if (scheduleChanged) {
                dao.upsertAllSchedules(localSchedules.values.map { it.toEntity() })
            }
        }

        if (snapshot.courseQueue.isNotEmpty()) {
            val localQueue = dao.getAllCourseQueueSnapshot()
                .map { it.toModel() }
                .associateBy { "${it.itemType.name}::${it.itemKey}" }
                .toMutableMap()
            var queueChanged = false
            fun stateRank(s: CourseQueueState): Int = when (s) {
                CourseQueueState.QUEUED -> 0
                CourseQueueState.INTRODUCED -> 1
                CourseQueueState.KNOWN_SKIPPED -> 2
            }
            for (rq in snapshot.courseQueue) {
                val key = "${rq.itemType.name}::${rq.itemKey}"
                val lq = localQueue[key]
                if (lq == null) {
                    localQueue[key] = rq
                    queueChanged = true
                    addedCount += 1
                } else if (stateRank(rq.state) > stateRank(lq.state)) {
                    localQueue[key] = lq.copy(
                        state = rq.state,
                        introducedAtMs = maxOf(lq.introducedAtMs, rq.introducedAtMs),
                    )
                    queueChanged = true
                }
            }
            if (queueChanged) {
                dao.upsertCourseQueue(localQueue.values.map { it.toEntity() })
            }
        }

        if (snapshot.mediaProgress.isNotEmpty()) {
            val localMedia = dao.getAllMediaItemsSnapshot().associateBy { it.id }
            for (mp in snapshot.mediaProgress) {
                val lm = localMedia[mp.mediaId] ?: continue
                val remoteFurther = mp.currentChapterIndex > lm.currentChapterIndex ||
                    (mp.currentChapterIndex == lm.currentChapterIndex && mp.scrollPercent > lm.scrollPercent)
                if (remoteFurther) {
                    dao.updateBookPosition(mp.mediaId, mp.currentChapterIndex, mp.scrollPercent)
                    addedCount += 1
                }
                if (mp.progressPosition > lm.progressPosition) {
                    dao.updateMediaProgress(mp.mediaId, mp.progressPosition)
                }
            }
        }

        return addedCount
    }
}
