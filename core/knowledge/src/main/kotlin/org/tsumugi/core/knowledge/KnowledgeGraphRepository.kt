package org.tsumugi.core.knowledge

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import androidx.room.withTransaction
import org.tsumugi.core.model.BookBookmark
import org.tsumugi.core.model.BookChapter
import org.tsumugi.core.model.CoursePackItem
import org.tsumugi.core.model.CourseQueueItem
import org.tsumugi.core.model.CourseQueueState
import org.tsumugi.core.model.CourseQueueSummary
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.FsrsCardState
import org.tsumugi.core.model.FsrsState
import org.tsumugi.core.model.GhostReviewMode
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KanjiEntry
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.LessonCompletion
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import org.tsumugi.core.model.MinedCard
import org.tsumugi.core.model.ReadingStats
import org.tsumugi.core.model.ReviewRating
import org.tsumugi.core.model.StudySchedule
import org.tsumugi.core.model.UserKnowledge
import org.tsumugi.core.model.UserNote
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class ReviewQueueItem(
    val knowledge: UserKnowledge,
    val card: MinedCard,
)

data class ReviewUndoToken(
    val previousKnowledge: UserKnowledge,
    val reviewLogId: Long,
    val reviewEpochMs: Long,
)

data class ReviewSubmissionResult(
    val outcome: FsrsScheduler.SchedulingOutcome,
    val undoToken: ReviewUndoToken,
)

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class KnowledgeGraphRepository @Inject constructor(
    private val dao: KnowledgeDao,
    private val database: TsumugiUserDatabase,
    private val kanjiMetadataProvider: KanjiMetadataProvider,
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val backupManager = KnowledgeBackupManager(dao, database)

    suspend fun <T> courseTransaction(block: suspend () -> T): T = database.withTransaction(block)

    suspend fun skipQueuedItem(itemKey: String, itemType: EntityType, nowMs: Long) {
        dao.updateCourseQueueState(itemKey, itemType.name, CourseQueueState.KNOWN_SKIPPED.name, nowMs)
    }

    val scheduler = FsrsScheduler()

    /** Re-emits whenever the local calendar date changes past midnight so daily stats stay accurate. */
    private val currentDayKeyFlow: Flow<String> = flow {
        while (true) {
            emit(todayDayKey())
            delay(60_000L)
        }
    }.distinctUntilChanged()

    /**
     * Shared hot flow backed by a single Room observer so multiple screens/projections
     * (`lexemeStatusMap`, `kanjiWriteStatusMap`, `grammarStatusMap`, insights, progress)
     * never trigger duplicate full-table SQLite scans.
     */
    val allKnowledge: Flow<List<UserKnowledge>> =
        dao.observeAllKnowledge()
            .map { list -> list.map { it.toModel() } }
            .flowOn(Dispatchers.Default)
            .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    val lexemeStatusMap: Flow<Map<String, KnowledgeStatus>> =
        allKnowledge.map { list ->
            list.filter { it.entityType == EntityType.LEXEME }
                .associate { it.entityId to it.status }
        }.distinctUntilChanged()

    val kanjiWriteStatusMap: Flow<Map<String, KnowledgeStatus>> =
        allKnowledge.map { list ->
            list.filter { it.entityType == EntityType.KANJI_WRITE }
                .associate { it.entityId to it.status }
        }.distinctUntilChanged()

    val kanjiReadStatusMap: Flow<Map<String, KnowledgeStatus>> =
        allKnowledge.map { list ->
            list.filter { it.entityType == EntityType.KANJI_READ }
                .associate { it.entityId.removePrefix("kanji_read::") to it.status }
        }.distinctUntilChanged()

    val grammarStatusMap: Flow<Map<String, KnowledgeStatus>> =
        allKnowledge.map { list ->
            list.filter { it.entityType == EntityType.GRAMMAR }
                .associate { it.entityId to it.status }
        }.distinctUntilChanged()

    val mediaItems: Flow<List<MediaItem>> =
        dao.observeMediaItems().map { list -> list.map { it.toModel() } }

    val allMinedCards: Flow<List<MinedCard>> =
        dao.observeAllMinedCards()
            .map { list -> list.map { it.toModel() } }
            .flowOn(Dispatchers.Default)
            .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    val importedDictionaryNames: Flow<List<String>> = dao.observeImportedDictNames()

    val readingStats: Flow<ReadingStats> =
        dao.observeReadingStats().map { row ->
            ReadingStats(
                totalCharsRead = row.totalChars,
                totalReadingMs = row.totalMs,
                sessionsCount = row.sessions,
            )
        }

    val userNotesMap: Flow<Map<String, UserNote>> =
        dao.observeAllNotes().map { rows ->
            rows.associate { row ->
                row.itemKey to UserNote(
                    itemKey = row.itemKey,
                    customMnemonic = row.customMnemonic,
                    customNote = row.customNote,
                    updatedAtMs = row.updatedAtMs,
                )
            }
        }

    val studySchedules: Flow<List<StudySchedule>> =
        dao.observeSchedules().map { rows -> rows.map { it.toModel() } }

    val completedLessons: Flow<Map<String, LessonCompletion>> =
        dao.observeCompletedLessons().map { rows ->
            rows.associate { it.lessonId to it.toModel() }
        }

    val allMinedCardsMap: Flow<Map<String, MinedCard>> =
        allMinedCards.map { rows -> rows.associateBy { it.entityId } }

    /** Uses SQL INNER JOIN instead of loading all `mined_cards` into memory. */
    fun observeDueReviewQueue(
        nowMs: Long = System.currentTimeMillis(),
        learnAheadMinutes: Int = 0,
    ): Flow<List<ReviewQueueItem>> {
        val learnAheadCutoffMs = nowMs + learnAheadMinutes.coerceAtLeast(0).toLong() * 60_000L
        return dao.observeDueReviewRows(nowMs, learnAheadCutoffMs).map { rows ->
            rows.map { row ->
                ReviewQueueItem(knowledge = row.knowledge.toModel(), card = row.card.toModel())
            }
        }
    }

    /** Lightweight SQL aggregate count for tab badges (zero entity hydration). */
    fun observeDueReviewBreakdown(
        nowMs: Long = System.currentTimeMillis(),
        learnAheadMinutes: Int = 0,
    ): Flow<DueReviewBreakdownRow> {
        val learnAheadCutoffMs = nowMs + learnAheadMinutes.coerceAtLeast(0).toLong() * 60_000L
        return dao.observeDueReviewBreakdown(nowMs, learnAheadCutoffMs).distinctUntilChanged()
    }

    fun observeHeatmapDays(weeks: Int = 20): Flow<Map<String, Int>> =
        currentDayKeyFlow.flatMapLatest { todayKey ->
            val since = LocalDate.parse(todayKey).minusWeeks(weeks.toLong()).toString()
            dao.observeHeatmapSince(since).map { rows ->
                rows.associate { it.dayKey to it.count }
            }
        }

    fun observeTodayReviews(): Flow<Int> =
        currentDayKeyFlow.flatMapLatest { dayKey -> dao.observeTodayReviewCount(dayKey) }

    fun observeTodayNewCardCount(): Flow<Int> =
        currentDayKeyFlow.flatMapLatest { dayKey -> dao.observeTodayNewCardCount(dayKey) }

    fun observeTodayReadingMs(): Flow<Long> =
        currentDayKeyFlow.flatMapLatest { dayKey ->
            val startOfDayMs = LocalDate.parse(dayKey)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
            dao.observeTodayReadingMs(startOfDayMs)
        }

    fun observeTotalReviews(): Flow<Int> =
        dao.observeTotalReviewCount()

    fun observeFsrsInsights(): Flow<FsrsInsights> =
        currentDayKeyFlow.flatMapLatest { todayKey ->
            val zone = ZoneId.systemDefault()
            val today = LocalDate.parse(todayKey)
            val since30dMs = today.minusDays(30).atStartOfDay(zone).toInstant().toEpochMilli()
            val extraActivityDaysFlow = combine(
                dao.observeActiveReadingTimestamps(),
                dao.observeCompletedLessonTimestamps(),
            ) { readingMs, lessonMs ->
                (readingMs + lessonMs).map { ms ->
                    Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toString()
                }.distinct()
            }
            combine(
                allKnowledge,
                dao.observeAllReviewDayKeys(),
                dao.observeRecentReviewDiagnostics(since30dMs),
                extraActivityDaysFlow,
            ) { knowledge, dayKeys, diagRows, extraDays ->
                val ratings30d = diagRows.map { it.rating }
                val typedDiag = diagRows.mapNotNull { row ->
                    runCatching { EntityType.valueOf(row.entityType) to row.rating }.getOrNull()
                }
                FsrsAnalyticsEngine.computeInsights(
                    knowledge = knowledge,
                    reviewDayKeys = dayKeys,
                    recent30dRatings = ratings30d,
                    today = today,
                    zone = zone,
                    extraActiveDayKeys = extraDays,
                    recentDiagnosticsByType = typedDiag,
                )
            }
        }

    suspend fun deleteImportedDict(dictName: String) {
        dao.deleteYomitanDict(dictName)
    }

    suspend fun markLexemeStatus(
        lexeme: Lexeme,
        status: KnowledgeStatus,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        upsertEntityStatus(
            entityType = EntityType.LEXEME,
            entityId = lexeme.knowledgeKey,
            expression = lexeme.expression,
            reading = lexeme.reading,
            status = status,
            nowMs = nowMs,
        )
    }

    suspend fun markKanjiWriteStatus(
        literal: String,
        reading: String,
        status: KnowledgeStatus,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        upsertEntityStatus(
            entityType = EntityType.KANJI_WRITE,
            entityId = literal,
            expression = literal,
            reading = reading,
            status = status,
            nowMs = nowMs,
        )
    }

    suspend fun markKanjiReadStatus(
        literal: String,
        reading: String,
        status: KnowledgeStatus,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        upsertEntityStatus(
            entityType = EntityType.KANJI_READ,
            entityId = "kanji_read::$literal",
            expression = literal,
            reading = reading,
            status = status,
            nowMs = nowMs,
        )
    }

    /**
     * Queues a kanji into FSRS-5 with separate Reading (KANJI_READ) and Writing (KANJI_WRITE) vectors
     * using distinct MinedCard keys so both schedules progress independently.
     */
    suspend fun mineKanjiToFsrs(
        entry: KanjiEntry,
        includeRead: Boolean = true,
        includeWrite: Boolean = true,
        anchorSentence: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        val onPart = entry.onyomi.take(2).joinToString("・")
        val kunPart = entry.kunyomi.take(2).joinToString("・")
        val combinedReading = listOf(onPart, kunPart).filter { it.isNotBlank() }.joinToString(" / ")
        val primaryReading = entry.kunyomi.firstOrNull() ?: entry.onyomi.firstOrNull().orEmpty()
        val sentenceHint = anchorSentence.ifBlank {
            entry.mnemonicRu.ifBlank { entry.mnemonicEn }
        }
        var queued = 0

        if (includeRead) {
            val readKey = "kanji_read::${entry.literal}"
            val existingCard = dao.getMinedCard(readKey)
            dao.upsertMinedCard(
                MinedCardEntity(
                    id = existingCard?.id ?: 0L,
                    entityId = readKey,
                    expression = entry.literal,
                    reading = combinedReading.ifBlank { primaryReading },
                    glossEn = entry.meaningsEn.ifBlank { "Kanji reading" },
                    glossRu = entry.meaningsRu.ifBlank { entry.meaningsEn.ifBlank { "Чтение кандзи" } },
                    pitchPattern = "",
                    sentenceJp = sentenceHint,
                    mediaId = "kanji_studio_read",
                    imagePath = existingCard?.imagePath,
                    audioPath = existingCard?.audioPath,
                    createdAtMs = existingCard?.createdAtMs ?: nowMs,
                )
            )
            upsertEntityStatus(
                entityType = EntityType.KANJI_READ,
                entityId = readKey,
                expression = entry.literal,
                reading = combinedReading.ifBlank { primaryReading },
                status = KnowledgeStatus.LEARNING,
                nowMs = nowMs,
                forceDueNow = false,
                scheduleInQueue = true,
            )
            queued += 1
        }

        if (includeWrite) {
            val writeKey = entry.literal
            val existingCard = dao.getMinedCard(writeKey)
            dao.upsertMinedCard(
                MinedCardEntity(
                    id = existingCard?.id ?: 0L,
                    entityId = writeKey,
                    expression = entry.literal,
                    reading = combinedReading.ifBlank { primaryReading },
                    glossEn = entry.meaningsEn.ifBlank { "Kanji writing" },
                    glossRu = entry.meaningsRu.ifBlank { entry.meaningsEn.ifBlank { "Пропись кандзи" } },
                    pitchPattern = "",
                    sentenceJp = sentenceHint,
                    mediaId = "kanji_studio_write",
                    imagePath = existingCard?.imagePath,
                    audioPath = existingCard?.audioPath,
                    createdAtMs = existingCard?.createdAtMs ?: nowMs,
                )
            )
            upsertEntityStatus(
                entityType = EntityType.KANJI_WRITE,
                entityId = writeKey,
                expression = entry.literal,
                reading = primaryReading,
                status = KnowledgeStatus.LEARNING,
                nowMs = nowMs,
                forceDueNow = false,
                scheduleInQueue = true,
            )
            queued += 1
        }

        return queued
    }

    suspend fun markGrammarStatus(
        point: GrammarPoint,
        status: KnowledgeStatus,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        upsertEntityStatus(
            entityType = EntityType.GRAMMAR,
            entityId = point.id,
            expression = point.titleJp,
            reading = point.formation,
            status = status,
            nowMs = nowMs,
        )
    }

    suspend fun mineGrammarToFsrs(
        point: GrammarPoint,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val firstEx = point.examples.firstOrNull()?.jp.orEmpty()
        val existingCard = dao.getMinedCard(point.id)
        dao.upsertMinedCard(
            MinedCardEntity(
                id = existingCard?.id ?: 0L,
                entityId = point.id,
                expression = point.titleJp,
                reading = point.formation,
                glossEn = point.summaryEn,
                glossRu = point.summaryRu,
                pitchPattern = "",
                sentenceJp = firstEx,
                mediaId = "grammar_studio",
                imagePath = existingCard?.imagePath,
                audioPath = existingCard?.audioPath,
                createdAtMs = existingCard?.createdAtMs ?: nowMs,
            )
        )
        upsertEntityStatus(
            entityType = EntityType.GRAMMAR,
            entityId = point.id,
            expression = point.titleJp,
            reading = point.formation,
            status = KnowledgeStatus.LEARNING,
            nowMs = nowMs,
            forceDueNow = false,
            scheduleInQueue = true,
        )
    }

    private suspend fun upsertEntityStatus(
        entityType: EntityType,
        entityId: String,
        expression: String,
        reading: String,
        status: KnowledgeStatus,
        nowMs: Long,
        forceDueNow: Boolean = false,
        scheduleInQueue: Boolean = false,
    ) {
        val existing = dao.getKnowledge(entityType.name, entityId)
        val updated = if (existing != null) {
            when {
                status == KnowledgeStatus.KNOWN || status == KnowledgeStatus.SUSPENDED -> existing.copy(
                    status = status.name,
                    dueEpochMs = 0L,
                    ghostLevel = 0,
                    exposuresCount = existing.exposuresCount + 1,
                    updatedAtMs = nowMs,
                )
                // Re-mining an item that was only manually marked KNOWN (never actually reviewed in FSRS):
                // reset synthetic 30d stability so it learns cleanly from NEW instead of leaping to 30d+!
                scheduleInQueue && existing.status == KnowledgeStatus.KNOWN.name && existing.dueEpochMs == 0L && existing.reps <= 1 ->
                    existing.copy(
                        status = KnowledgeStatus.LEARNING.name,
                        stability = 0.0,
                        difficulty = 0.0,
                        elapsedDays = 0.0,
                        scheduledDays = 0.0,
                        reps = 0,
                        lapses = 0,
                        cardState = FsrsCardState.NEW.name,
                        lastReviewEpochMs = 0L,
                        dueEpochMs = nowMs,
                        ghostLevel = 0,
                        exposuresCount = existing.exposuresCount + 1,
                        updatedAtMs = nowMs,
                    )
                else -> existing.copy(
                    status = status.name,
                    dueEpochMs = when {
                        forceDueNow -> nowMs
                        scheduleInQueue && status == KnowledgeStatus.LEARNING && existing.dueEpochMs == 0L -> nowMs
                        else -> existing.dueEpochMs
                    },
                    exposuresCount = existing.exposuresCount + 1,
                    updatedAtMs = nowMs,
                )
            }
        } else {
            UserKnowledgeEntity(
                entityType = entityType.name,
                entityId = entityId,
                expression = expression,
                reading = reading,
                status = status.name,
                stability = if (status == KnowledgeStatus.KNOWN) 30.0 else 0.0,
                difficulty = if (status == KnowledgeStatus.KNOWN) 4.0 else 0.0,
                elapsedDays = 0.0,
                scheduledDays = if (status == KnowledgeStatus.KNOWN) 30.0 else 0.0,
                reps = if (status == KnowledgeStatus.KNOWN) 1 else 0,
                lapses = 0,
                cardState = if (status == KnowledgeStatus.KNOWN) FsrsCardState.REVIEW.name else FsrsCardState.NEW.name,
                lastReviewEpochMs = if (status == KnowledgeStatus.KNOWN) nowMs else 0L,
                dueEpochMs = if (forceDueNow || (scheduleInQueue && status == KnowledgeStatus.LEARNING)) nowMs else 0L,
                exposuresCount = 1,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        }
        dao.upsertKnowledge(updated)
    }

    /** Mines a lexeme into FSRS-5 review queue with full sentence context + optional video frame, audio clip, and jpdb Bottom-Up kanji prerequisites. */
    suspend fun mineCardToFsrs(
        lexeme: Lexeme,
        sentenceJp: String = "",
        mediaId: String? = null,
        imagePath: String? = null,
        audioPath: String? = null,
        bottomUpKanji: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (bottomUpKanji) {
            queueUnknownKanjiPrerequisites(lexeme.expression, nowMs)
        }
        val existingCard = dao.getMinedCard(lexeme.knowledgeKey)
        dao.upsertMinedCard(
            MinedCardEntity(
                id = existingCard?.id ?: 0L,
                entityId = lexeme.knowledgeKey,
                expression = lexeme.expression,
                reading = lexeme.reading,
                glossEn = lexeme.glossEn,
                glossRu = lexeme.glossRu,
                pitchPattern = lexeme.pitchPattern,
                sentenceJp = sentenceJp.ifBlank { existingCard?.sentenceJp.orEmpty() },
                mediaId = mediaId ?: existingCard?.mediaId,
                imagePath = imagePath ?: existingCard?.imagePath,
                audioPath = audioPath ?: existingCard?.audioPath,
                createdAtMs = existingCard?.createdAtMs ?: nowMs,
            )
        )
        upsertEntityStatus(
            entityType = EntityType.LEXEME,
            entityId = lexeme.knowledgeKey,
            expression = lexeme.expression,
            reading = lexeme.reading,
            status = KnowledgeStatus.LEARNING,
            nowMs = nowMs,
            forceDueNow = false,
            scheduleInQueue = true,
        )
    }

    /** jpdb.io Bottom-Up logic: queues unknown kanji characters inside a mined word slightly ahead of the word itself. */
    private suspend fun queueUnknownKanjiPrerequisites(expression: String, nowMs: Long) {
        val uniqueKanji = expression.filter { ch ->
            ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF'
        }.map { it.toString() }.distinct()
        if (uniqueKanji.isEmpty()) return

        val kanjiMeta = runCatching { kanjiMetadataProvider.lookupKanji(uniqueKanji) }
            .getOrDefault(emptyList())
            .associateBy { it.literal }

        uniqueKanji.forEachIndexed { idx, literal ->
            val existing = dao.getKnowledge(EntityType.KANJI_WRITE.name, literal)
            if (existing == null || existing.status == KnowledgeStatus.NEW.name) {
                val meta = kanjiMeta[literal]
                val readingsText = buildList {
                    if (meta != null && meta.onyomi.isNotEmpty()) add(meta.onyomi.take(3).joinToString("・"))
                    if (meta != null && meta.kunyomi.isNotEmpty()) add(meta.kunyomi.take(3).joinToString("・"))
                }.joinToString(" / ")
                val enGloss = meta?.meaningsEn?.takeIf { it.isNotBlank() }
                    ?: "Kanji prerequisite for $expression"
                val ruBase = meta?.meaningsRu?.takeIf { it.isNotBlank() }
                    ?: meta?.meaningsEn?.takeIf { it.isNotBlank() }
                    ?: "Кандзи из слова $expression"
                val mnemonicHint = meta?.mnemonicRu?.takeIf { it.isNotBlank() }
                    ?: meta?.mnemonicEn?.takeIf { it.isNotBlank() }
                    ?: ""
                val ruGloss = if (mnemonicHint.isNotBlank()) "$ruBase — $mnemonicHint" else ruBase

                val card = dao.getMinedCard(literal)
                val shouldUpgradeStub = card != null && card.mediaId == "jpdb_bottom_up" && card.reading.isBlank()
                if (card == null || shouldUpgradeStub) {
                    dao.upsertMinedCard(
                        MinedCardEntity(
                            id = card?.id ?: 0L,
                            entityId = literal,
                            expression = literal,
                            reading = readingsText,
                            glossEn = enGloss,
                            glossRu = ruGloss,
                            pitchPattern = "",
                            sentenceJp = card?.sentenceJp?.ifBlank { expression } ?: expression,
                            mediaId = "jpdb_bottom_up",
                            createdAtMs = card?.createdAtMs ?: (nowMs - 2000L + idx),
                        )
                    )
                }
                upsertEntityStatus(
                    entityType = EntityType.KANJI_WRITE,
                    entityId = literal,
                    expression = literal,
                    reading = readingsText,
                    status = KnowledgeStatus.LEARNING,
                    nowMs = nowMs - 2000L + idx,
                    forceDueNow = false,
                    scheduleInQueue = true,
                )
            }
        }
    }

    /** Imports external MinedCard entries (e.g. from direct `.apkg` Anki deck import) into FSRS-5 atomically. */
    suspend fun importMinedCardsBatch(
        cards: List<MinedCard>,
        markDueNow: Boolean = true,
        nowMs: Long = System.currentTimeMillis(),
    ): Int = database.withTransaction {
        var imported = 0
        for ((idx, card) in cards.withIndex()) {
            val existingCard = dao.getMinedCard(card.entityId)
            dao.upsertMinedCard(
                MinedCardEntity(
                    id = existingCard?.id ?: 0L,
                    entityId = card.entityId,
                    expression = card.expression,
                    reading = card.reading,
                    glossEn = card.glossEn,
                    glossRu = card.glossRu,
                    pitchPattern = card.pitchPattern,
                    sentenceJp = card.sentenceJp.ifBlank { existingCard?.sentenceJp.orEmpty() },
                    mediaId = card.mediaId ?: existingCard?.mediaId,
                    imagePath = card.imagePath ?: existingCard?.imagePath,
                    audioPath = card.audioPath ?: existingCard?.audioPath,
                    createdAtMs = existingCard?.createdAtMs ?: (nowMs + idx),
                )
            )
            upsertEntityStatus(
                entityType = EntityType.LEXEME,
                entityId = card.entityId,
                expression = card.expression,
                reading = card.reading,
                status = KnowledgeStatus.LEARNING,
                nowMs = nowMs + idx,
                forceDueNow = markDueNow && existingCard == null,
                scheduleInQueue = true,
            )
            imported += 1
        }
        imported
    }

    /** Bulk-queues a list of lexemes into FSRS-5 atomically (used by JLPT Quick-Start, Guided Path, Textbooks & Pre-study). */
    suspend fun queueLexemesBatch(
        lexemes: List<Lexeme>,
        mediaId: String? = null,
        bottomUpKanji: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): Int = database.withTransaction {
        var added = 0
        for ((idx, lex) in lexemes.withIndex()) {
            val existing = dao.getKnowledge(EntityType.LEXEME.name, lex.knowledgeKey)
            if (existing != null && (existing.status == KnowledgeStatus.KNOWN.name || existing.status == KnowledgeStatus.SUSPENDED.name)) continue
            mineCardToFsrs(
                lexeme = lex,
                sentenceJp = "",
                mediaId = mediaId,
                bottomUpKanji = bottomUpKanji,
                nowMs = nowMs + idx,
            )
            added++
        }
        added
    }

    /** jpdb.io Blacklist / Suspend: permanently removes an item from review queues. */
    suspend fun blacklistKnowledge(item: UserKnowledge, nowMs: Long = System.currentTimeMillis()) {
        dao.upsertKnowledge(
            item.copy(
                status = KnowledgeStatus.SUSPENDED,
                fsrs = item.fsrs.copy(dueEpochMs = 0L),
                ghostLevel = 0,
                updatedAtMs = nowMs,
            ).toEntity()
        )
    }

    /** Bunpro Ghost Review: spawns a level-4 ghost card when a learner misses a grammar fill-in-the-blank drill. */
    suspend fun spawnGrammarGhostCard(
        grammarId: String,
        titleJp: String,
        hintRu: String,
        sentenceJp: String,
        translationRu: String,
        translationEn: String,
        ghostMode: GhostReviewMode = GhostReviewMode.REVIEWS_ONLY,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (ghostMode == GhostReviewMode.OFF) return
        val existingCard = dao.getMinedCard(grammarId)
        val combinedRu = listOf(translationRu.trim(), hintRu.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")
        dao.upsertMinedCard(
            MinedCardEntity(
                id = existingCard?.id ?: 0L,
                entityId = grammarId,
                expression = existingCard?.expression?.ifBlank { titleJp } ?: titleJp,
                // Keep reading clean (never dump Russian hint text into the Japanese reading field)
                reading = existingCard?.reading.orEmpty(),
                glossEn = existingCard?.glossEn?.ifBlank { translationEn } ?: translationEn,
                glossRu = existingCard?.glossRu?.ifBlank { combinedRu } ?: combinedRu,
                pitchPattern = existingCard?.pitchPattern.orEmpty(),
                sentenceJp = sentenceJp.ifBlank { existingCard?.sentenceJp.orEmpty() },
                mediaId = existingCard?.mediaId ?: "bunpro_ghost",
                imagePath = existingCard?.imagePath,
                audioPath = existingCard?.audioPath,
                createdAtMs = existingCard?.createdAtMs ?: nowMs,
            )
        )
        val existing = dao.getKnowledge(EntityType.GRAMMAR.name, grammarId)
        val entity = if (existing != null) {
            existing.copy(
                status = KnowledgeStatus.LEARNING.name,
                ghostLevel = 4,
                dueEpochMs = nowMs,
                updatedAtMs = nowMs,
            )
        } else {
            UserKnowledgeEntity(
                entityType = EntityType.GRAMMAR.name,
                entityId = grammarId,
                expression = titleJp,
                reading = "",
                status = KnowledgeStatus.LEARNING.name,
                stability = 0.0,
                difficulty = 6.0,
                elapsedDays = 0.0,
                scheduledDays = 0.0,
                reps = 0,
                lapses = 0,
                cardState = FsrsCardState.LEARNING.name,
                lastReviewEpochMs = nowMs,
                dueEpochMs = nowMs,
                exposuresCount = 1,
                ghostLevel = 4,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        }
        dao.upsertKnowledge(entity)
    }

    suspend fun submitReview(
        item: UserKnowledge,
        rating: ReviewRating,
        nowMs: Long = System.currentTimeMillis(),
        desiredRetention: Double = 0.90,
        ghostMode: GhostReviewMode = GhostReviewMode.REVIEWS_ONLY,
    ): ReviewSubmissionResult? = database.withTransaction {
        val stored = dao.getKnowledge(item.entityType.name, item.entityId)
        if (stored == null || stored.updatedAtMs != item.updatedAtMs ||
            stored.lastReviewEpochMs != item.fsrs.lastReviewEpochMs) return@withTransaction null
        val outcome = scheduler.review(
            current = item.fsrs,
            rating = rating,
            nowEpochMs = nowMs,
            ghostLevel = item.ghostLevel,
            desiredRetention = desiredRetention,
            ghostMode = ghostMode,
        )
        val next = outcome.nextState
        val nextGhost = outcome.nextGhostLevel
        val newStatus = when {
            rating == ReviewRating.AGAIN -> KnowledgeStatus.LEARNING
            nextGhost > 0 -> KnowledgeStatus.LEARNING
            next.stability >= 14.0 -> KnowledgeStatus.KNOWN
            else -> KnowledgeStatus.LEARNING
        }
        dao.upsertKnowledge(
            UserKnowledgeEntity(
                entityType = item.entityType.name,
                entityId = item.entityId,
                expression = item.expression,
                reading = item.reading,
                status = newStatus.name,
                stability = next.stability,
                difficulty = next.difficulty,
                elapsedDays = next.elapsedDays,
                scheduledDays = next.scheduledDays,
                reps = next.reps,
                lapses = next.lapses,
                cardState = next.cardState.name,
                lastReviewEpochMs = next.lastReviewEpochMs,
                dueEpochMs = next.dueEpochMs,
                exposuresCount = item.exposuresCount + 1,
                ghostLevel = nextGhost,
                createdAtMs = item.createdAtMs,
                updatedAtMs = nowMs,
            )
        )
        val logId = dao.insertReviewLog(
            ReviewLogEntity(
                entityType = item.entityType.name,
                entityId = item.entityId,
                rating = rating.value,
                stabilityAfter = next.stability,
                difficultyAfter = next.difficulty,
                scheduledDays = next.scheduledDays,
                reviewEpochMs = nowMs,
                dayKey = dayKeyFor(nowMs),
            )
        )
        ReviewSubmissionResult(
            outcome = outcome,
            undoToken = ReviewUndoToken(
                previousKnowledge = item,
                reviewLogId = logId,
                reviewEpochMs = nowMs,
            ),
        )
    }

    suspend fun undoReview(token: ReviewUndoToken) = database.withTransaction {
        val previous = token.previousKnowledge
        val type = previous.entityType.name
        val current = dao.getKnowledge(type, previous.entityId) ?: return@withTransaction
        if (current.lastReviewEpochMs != token.reviewEpochMs ||
            current.updatedAtMs != token.reviewEpochMs) return@withTransaction
        val key = UndoneReviewEntity(type, previous.entityId, token.reviewEpochMs)
        if (dao.deleteMatchingReview(token.reviewLogId, type, previous.entityId, token.reviewEpochMs) != 1) {
            return@withTransaction
        }
        dao.recordUndoneReviews(listOf(key))
        val modified = maxOf(System.currentTimeMillis(), current.updatedAtMs + 1)
        dao.upsertKnowledge(previous.copy(updatedAtMs = modified).toEntity())
    }

    suspend fun restoreKnowledgeState(previous: UserKnowledge) {
        dao.upsertKnowledge(previous.copy(updatedAtMs = System.currentTimeMillis()).toEntity())
    }

    /** Updates status from Knowledge Browser, ensuring a mined card exists if activated into LEARNING. */
    suspend fun updateKnowledgeStatus(
        item: UserKnowledge,
        newStatus: KnowledgeStatus,
        fallbackGlossRu: String = "",
        fallbackGlossEn: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val updated = when (newStatus) {
            KnowledgeStatus.KNOWN -> item.copy(
                status = KnowledgeStatus.KNOWN,
                ghostLevel = 0,
                fsrs = item.fsrs.copy(
                    stability = maxOf(item.fsrs.stability, 30.0),
                    difficulty = if (item.fsrs.difficulty in 1.0..10.0) item.fsrs.difficulty else 4.5,
                    cardState = FsrsCardState.REVIEW,
                    dueEpochMs = if (item.fsrs.dueEpochMs > nowMs) item.fsrs.dueEpochMs else 0L,
                ),
                updatedAtMs = nowMs,
            )
            KnowledgeStatus.LEARNING -> {
                ensureMinedCardForKnowledge(item, fallbackGlossRu, fallbackGlossEn, nowMs)
                item.copy(
                    status = KnowledgeStatus.LEARNING,
                    ghostLevel = 0,
                    fsrs = item.fsrs.copy(
                        cardState = if (item.fsrs.reps == 0) FsrsCardState.NEW else FsrsCardState.RELEARNING,
                        dueEpochMs = nowMs,
                    ),
                    updatedAtMs = nowMs,
                )
            }
            KnowledgeStatus.SUSPENDED, KnowledgeStatus.IGNORED -> item.copy(
                status = newStatus,
                ghostLevel = 0,
                fsrs = item.fsrs.copy(dueEpochMs = 0L),
                updatedAtMs = nowMs,
            )
            KnowledgeStatus.NEW -> item.copy(
                status = KnowledgeStatus.NEW,
                ghostLevel = 0,
                fsrs = FsrsState(),
                updatedAtMs = nowMs,
            )
        }
        dao.upsertKnowledge(updated.toEntity())
    }

    /** Resets FSRS history for a card (useful for stubborn leeches) and re-queues it for immediate review. */
    suspend fun resetKnowledgeProgress(
        item: UserKnowledge,
        fallbackGlossRu: String = "",
        fallbackGlossEn: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ) {
        ensureMinedCardForKnowledge(item, fallbackGlossRu, fallbackGlossEn, nowMs)
        val reset = item.copy(
            status = KnowledgeStatus.LEARNING,
            ghostLevel = 0,
            fsrs = FsrsState(
                stability = 0.0,
                difficulty = 0.0,
                elapsedDays = 0.0,
                scheduledDays = 0.0,
                reps = 0,
                lapses = 0,
                cardState = FsrsCardState.NEW,
                lastReviewEpochMs = 0L,
                dueEpochMs = nowMs,
            ),
            updatedAtMs = nowMs,
        )
        dao.upsertKnowledge(reset.toEntity())
    }

    /** Updates or creates the MinedCard associated with a UserKnowledge item from the Card Browser editor. */
    suspend fun updateMinedCardContent(
        item: UserKnowledge,
        glossRu: String,
        glossEn: String,
        sentenceJp: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val existing = dao.getMinedCard(item.entityId)
        val updated = if (existing != null) {
            existing.copy(
                glossRu = glossRu.trim(),
                glossEn = glossEn.trim(),
                sentenceJp = sentenceJp.trim(),
            )
        } else {
            MinedCardEntity(
                entityId = item.entityId,
                expression = item.expression,
                reading = item.reading,
                glossEn = glossEn.trim(),
                glossRu = glossRu.trim(),
                pitchPattern = "",
                sentenceJp = sentenceJp.trim(),
                mediaId = "browser",
                createdAtMs = nowMs,
            )
        }
        dao.upsertMinedCard(updated)
    }

    /** Unblocks all SUSPENDED (blacklisted) items back into LEARNING due now. */
    suspend fun unsuspendAllBlacklisted(nowMs: Long = System.currentTimeMillis()): Int {
        val suspended = dao.getAllKnowledgeSnapshot()
            .filter { it.status == KnowledgeStatus.SUSPENDED.name }
        if (suspended.isEmpty()) return 0
        for (entity in suspended) {
            ensureMinedCardForKnowledge(entity.toModel(), "", "", nowMs)
        }
        val restored = suspended.map { entity ->
            entity.copy(
                status = KnowledgeStatus.LEARNING.name,
                ghostLevel = 0,
                cardState = if (entity.reps == 0) FsrsCardState.NEW.name else FsrsCardState.RELEARNING.name,
                dueEpochMs = nowMs,
                updatedAtMs = nowMs,
            )
        }
        dao.upsertAllKnowledge(restored)
        return restored.size
    }

    private suspend fun ensureMinedCardForKnowledge(
        item: UserKnowledge,
        fallbackGlossRu: String,
        fallbackGlossEn: String,
        nowMs: Long,
    ) {
        if (dao.getMinedCard(item.entityId) != null) return
        dao.upsertMinedCard(
            MinedCardEntity(
                entityId = item.entityId,
                expression = item.expression,
                reading = item.reading,
                glossEn = fallbackGlossEn.trim(),
                glossRu = fallbackGlossRu.trim(),
                pitchPattern = "",
                sentenceJp = "",
                mediaId = "graph",
                createdAtMs = nowMs,
            )
        )
    }

    // ---------- v3.0: Custom User Mnemonics / Notes, Textbook Schedules & Wabi-Sabi Zen Garden ----------

    suspend fun saveUserNote(itemKey: String, customMnemonic: String, customNote: String = "") {
        dao.upsertNote(
            UserNoteEntity(
                itemKey = itemKey,
                customMnemonic = customMnemonic.trim(),
                customNote = customNote.trim(),
                updatedAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun upsertSchedule(schedule: StudySchedule) {
        dao.upsertSchedule(schedule.toEntity())
    }

    suspend fun markLessonCompleted(
        lessonId: String,
        scorePercent: Int,
        isCheckpoint: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val clamped = scorePercent.coerceIn(0, 100)
        val existing = dao.getCompletedLesson(lessonId)
        dao.upsertCompletedLesson(
            CompletedLessonEntity(
                lessonId = lessonId,
                completedAtMs = nowMs,
                bestScorePercent = maxOf(existing?.bestScorePercent ?: 0, clamped),
                attempts = (existing?.attempts ?: 0) + 1,
            )
        )
    }

    /**
     * Records a Hiragana/Katakana character under dedicated [EntityType.KANA] so Kana Gate
     * progress never inflates Kanji mastery counters. When [scheduleTrapReview] is true
     * (e.g. confusable pairs シ/ツ, ソ/ン, ぬ/め), lightly schedules it in FSRS-5 for 24h retention.
     */
    suspend fun recordKanaProgress(
        kana: String,
        romaji: String,
        mnemonicRu: String = "",
        scheduleTrapReview: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val clean = kana.trim()
        if (clean.isEmpty()) return
        val entityId = "kana::$clean"
        if (scheduleTrapReview) {
            val existingCard = dao.getMinedCard(entityId)
            dao.upsertMinedCard(
                MinedCardEntity(
                    id = existingCard?.id ?: 0L,
                    entityId = entityId,
                    expression = clean,
                    reading = romaji,
                    glossEn = "Kana trap · $romaji",
                    glossRu = if (mnemonicRu.isNotBlank()) "Кана-ловушка ($romaji): $mnemonicRu" else "Кана-ловушка · $romaji",
                    pitchPattern = "",
                    sentenceJp = clean,
                    mediaId = "kana_gate_trap",
                    createdAtMs = existingCard?.createdAtMs ?: nowMs,
                )
            )
            val existing = dao.getKnowledge(EntityType.KANA.name, entityId)
            if (existing == null) {
                dao.upsertKnowledge(
                    UserKnowledgeEntity(
                        entityType = EntityType.KANA.name,
                        entityId = entityId,
                        expression = clean,
                        reading = romaji,
                        status = KnowledgeStatus.LEARNING.name,
                        stability = 1.0,
                        difficulty = 4.5,
                        elapsedDays = 0.0,
                        scheduledDays = 1.0,
                        reps = 1,
                        lapses = 0,
                        cardState = FsrsCardState.REVIEW.name,
                        lastReviewEpochMs = nowMs,
                        dueEpochMs = nowMs + 86_400_000L, // first review gently in 24 hours
                        exposuresCount = 1,
                        createdAtMs = nowMs,
                        updatedAtMs = nowMs,
                    )
                )
            }
        } else {
            upsertEntityStatus(
                entityType = EntityType.KANA,
                entityId = entityId,
                expression = clean,
                reading = romaji,
                status = KnowledgeStatus.KNOWN,
                nowMs = nowMs,
            )
        }
    }

    // ---------- Course Drip Queue (`course_queue` -> FSRS-5) ----------

    val courseQueueItems: Flow<List<CourseQueueItem>> =
        dao.observeAllCourseQueue().map { rows -> rows.map { it.toModel() } }

    fun observeCourseQueueSummary(
        dailyWordLimit: Int,
        dailyKanjiLimit: Int,
        dailyGrammarLimit: Int,
    ): Flow<CourseQueueSummary> = currentDayKeyFlow.flatMapLatest { dayKey ->
        val startOfDayMs = LocalDate.parse(dayKey)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        courseQueueItems.map { items ->
            CourseDripPlanner.computeSummary(
                allItems = items,
                startOfTodayMs = startOfDayMs,
                dailyWordLimit = dailyWordLimit,
                dailyKanjiLimit = dailyKanjiLimit,
                dailyGrammarLimit = dailyGrammarLimit,
            )
        }
    }

    /**
     * Unlocks a lesson's curated pack (~30 words, 4-5 kanji, 3-4 grammar rules) into `course_queue`.
     * Existing rows are preserved via IGNORE; already-KNOWN or SUSPENDED items auto-classify as KNOWN_SKIPPED.
     * Returns the count of newly queued items waiting to drip into FSRS-5.
     */
    suspend fun unlockCoursePack(
        packItems: List<CoursePackItem>,
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        if (packItems.isEmpty()) return 0
        val existingKnowledge = dao.getAllKnowledgeSnapshot().associate { row ->
            val type = runCatching { EntityType.valueOf(row.entityType) }.getOrDefault(EntityType.LEXEME)
            val status = runCatching { KnowledgeStatus.valueOf(row.status) }.getOrDefault(KnowledgeStatus.NEW)
            (type to row.entityId) to status
        }
        val alreadyInQueue = dao.getAllCourseQueueSnapshot()
            .mapTo(HashSet()) { "${it.itemType}::${it.itemKey}" }
        val built = CourseDripPlanner.buildInitialQueueItems(
            packItems = packItems,
            existingStatuses = existingKnowledge,
            unlockedAtMs = nowMs,
        )
        val fresh = built.filter { "${it.itemType.name}::${it.itemKey}" !in alreadyInQueue }
        if (fresh.isNotEmpty()) {
            dao.insertCourseQueueIgnore(fresh.map { it.toEntity() })
        }
        return fresh.count { it.state == CourseQueueState.QUEUED }
    }

    suspend fun selectTodayCourseDripBatch(
        dailyWordLimit: Int,
        dailyKanjiLimit: Int,
        dailyGrammarLimit: Int,
    ): List<CourseQueueItem> {
        val startOfDayMs = LocalDate.now(ZoneId.systemDefault())
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val all = dao.getAllCourseQueueSnapshot().map { it.toModel() }
        return CourseDripPlanner.selectTodayDripBatch(
            allItems = all,
            startOfTodayMs = startOfDayMs,
            dailyWordLimit = dailyWordLimit,
            dailyKanjiLimit = dailyKanjiLimit,
            dailyGrammarLimit = dailyGrammarLimit,
        )
    }

    suspend fun markCourseQueueIntroduced(
        itemKey: String,
        itemType: EntityType,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        dao.updateCourseQueueState(
            itemKey = itemKey,
            itemType = itemType.name,
            state = CourseQueueState.INTRODUCED.name,
            introducedAtMs = nowMs,
        )
    }

    suspend fun markCourseItemKnownAndSkip(
        itemKey: String,
        itemType: EntityType,
        expression: String,
        reading: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        dao.updateCourseQueueState(
            itemKey = itemKey,
            itemType = itemType.name,
            state = CourseQueueState.KNOWN_SKIPPED.name,
            introducedAtMs = nowMs,
        )
        if (itemType == EntityType.LEXEME) {
            val pairKey = if (reading.isNotBlank()) "$expression:$reading" else expression
            if (pairKey != itemKey) {
                dao.updateCourseQueueState(
                    itemKey = pairKey,
                    itemType = itemType.name,
                    state = CourseQueueState.KNOWN_SKIPPED.name,
                    introducedAtMs = nowMs,
                )
            }
        }
        val entityId = when (itemType) {
            EntityType.KANJI_READ -> "kanji_read::$itemKey"
            EntityType.LEXEME -> "$expression::$reading"
            EntityType.KANJI_WRITE, EntityType.GRAMMAR, EntityType.KANA -> itemKey
        }
        upsertEntityStatus(
            entityType = itemType,
            entityId = entityId,
            expression = expression,
            reading = reading,
            status = KnowledgeStatus.KNOWN,
            nowMs = nowMs,
        )
    }

    // ---------- Media, Multi-Chapter Books, Bookmarks & Reading Speed ----------

    suspend fun refreshStarter(starter: MediaItem) = database.withTransaction {
        val saved = getMediaItem(starter.id)
        if (saved == null) {
            upsertMediaItem(starter)
        } else if (saved.isStarter && starter.isStarter &&
            (saved.content != starter.content || saved.titleRu != starter.titleRu ||
                saved.titleJp != starter.titleJp || saved.titleEn != starter.titleEn)) {
            upsertMediaItem(saved.copy(
                titleJp = starter.titleJp, titleEn = starter.titleEn, titleRu = starter.titleRu,
                content = starter.content, author = starter.author, levelHint = starter.levelHint,
                coveragePercent = 0f, knownTokens = 0, totalTokens = 0,
            ))
        }
    }

    suspend fun upsertMediaItem(item: MediaItem) {
        dao.upsertMediaItem(item.toEntity())
    }

    suspend fun saveBookChapters(mediaId: String, chapters: List<BookChapter>) {
        dao.deleteBookChapters(mediaId)
        dao.upsertBookChapters(
            chapters.map { ch ->
                BookChapterEntity(
                    mediaId = mediaId,
                    chapterIndex = ch.chapterIndex,
                    title = ch.title,
                    content = ch.content,
                    charCount = ch.charCount,
                )
            }
        )
    }

    suspend fun getBookChapters(mediaId: String): List<BookChapter> =
        dao.getBookChapters(mediaId).map {
            BookChapter(
                mediaId = it.mediaId,
                chapterIndex = it.chapterIndex,
                title = it.title,
                content = it.content,
                charCount = it.charCount,
            )
        }

    suspend fun getMediaItem(id: String): MediaItem? = dao.getMediaItem(id)?.toModel()

    suspend fun updateMediaProgress(id: String, position: Int) {
        dao.updateMediaProgress(id, position)
    }

    suspend fun updateBookPosition(id: String, chapterIndex: Int, scrollPercent: Float) {
        dao.updateBookPosition(id, chapterIndex, scrollPercent.coerceIn(0f, 1f))
    }

    suspend fun deleteMediaItem(id: String) {
        dao.deleteBookChapters(id)
        dao.deleteBookmarksForMedia(id)
        dao.deleteUserMediaItem(id)
    }

    fun observeBookmarks(mediaId: String): Flow<List<BookBookmark>> =
        dao.observeBookmarks(mediaId).map { rows ->
            rows.map {
                BookBookmark(
                    id = it.id,
                    mediaId = it.mediaId,
                    chapterIndex = it.chapterIndex,
                    scrollPercent = it.scrollPercent,
                    excerpt = it.excerpt,
                    note = it.note,
                    createdAtMs = it.createdAtMs,
                )
            }
        }

    suspend fun addBookmark(
        mediaId: String,
        chapterIndex: Int,
        scrollPercent: Float,
        excerpt: String,
        note: String = "",
    ) {
        dao.insertBookmark(
            BookBookmarkEntity(
                mediaId = mediaId,
                chapterIndex = chapterIndex,
                scrollPercent = scrollPercent.coerceIn(0f, 1f),
                excerpt = excerpt.take(140),
                note = note,
                createdAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteBookmark(id: Long) {
        dao.deleteBookmark(id)
    }

    /** Records a real immersion session (Reader, Manga, Video, or Web/YouTube). */
    suspend fun recordReadingSession(mediaId: String, charsRead: Int, durationMs: Long) {
        if (durationMs < 5_000L) return
        val safeChars = charsRead.coerceAtLeast(0)
        dao.insertReadingSession(
            ReadingSessionEntity(
                mediaId = mediaId,
                charsRead = safeChars,
                durationMs = durationMs,
                endedAtMs = System.currentTimeMillis(),
            )
        )
    }

    /** Shifts all active FSRS due dates forward by [deltaMs] when resuming from Vacation Mode. */
    suspend fun shiftScheduleForVacation(deltaMs: Long): Int {
        if (deltaMs <= 0L) return 0
        return dao.shiftDueDatesForVacation(deltaMs)
    }

    /** Marks baseline lexemes and kanji from an already-mastered JLPT level as KNOWN after Placement Test. */
    suspend fun markPlacementBaselineKnown(
        lexemes: List<Lexeme>,
        kanji: List<KanjiEntry>,
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        val existing = dao.getAllKnowledgeSnapshot().associateBy { it.entityType to it.entityId }
        val toInsert = mutableListOf<UserKnowledgeEntity>()
        lexemes.forEach { lex ->
            val key = EntityType.LEXEME.name to lex.knowledgeKey
            if (key !in existing) {
                toInsert += UserKnowledgeEntity(
                    entityType = EntityType.LEXEME.name,
                    entityId = lex.knowledgeKey,
                    expression = lex.expression,
                    reading = lex.reading,
                    status = KnowledgeStatus.KNOWN.name,
                    stability = 30.0,
                    difficulty = 4.0,
                    elapsedDays = 0.0,
                    scheduledDays = 30.0,
                    reps = 1,
                    lapses = 0,
                    cardState = FsrsCardState.REVIEW.name,
                    dueEpochMs = 0L,
                    lastReviewEpochMs = nowMs,
                    exposuresCount = 1,
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs,
                )
            }
        }
        kanji.forEach { k ->
            val readKey = EntityType.KANJI_READ.name to "kanji_read::${k.literal}"
            if (readKey !in existing) {
                val primaryReading = k.onyomi.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: k.kunyomi.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: ""
                toInsert += UserKnowledgeEntity(
                    entityType = EntityType.KANJI_READ.name,
                    entityId = "kanji_read::${k.literal}",
                    expression = k.literal,
                    reading = primaryReading,
                    status = KnowledgeStatus.KNOWN.name,
                    stability = 30.0,
                    difficulty = 4.0,
                    elapsedDays = 0.0,
                    scheduledDays = 30.0,
                    reps = 1,
                    lapses = 0,
                    cardState = FsrsCardState.REVIEW.name,
                    dueEpochMs = 0L,
                    lastReviewEpochMs = nowMs,
                    exposuresCount = 1,
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs,
                )
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.upsertAllKnowledge(toInsert)
        }
        return toInsert.size
    }

    // ---------- Backups & Conflict-Free WebDAV Snapshot Merge ----------

    suspend fun exportSnapshotJson(
        nowMs: Long = System.currentTimeMillis(),
        preferences: PreferencesBackup? = null,
    ): String = backupManager.exportSnapshotJson(nowMs, preferences)

    suspend fun importSnapshotJson(
        rawJson: String,
        onPreferencesRestored: (suspend (PreferencesBackup) -> Unit)? = null,
    ): Int = backupManager.importSnapshotJson(rawJson, onPreferencesRestored)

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
    ): Pair<Int, String> = backupManager.mergeRemoteSnapshotJson(remoteJson, localPreferences, onRemotePreferences)

    suspend fun importKnownExpressions(expressions: Collection<Pair<String, String>>, nowMs: Long = System.currentTimeMillis()): Int {
        val entities = expressions.map { (expr, read) ->
            UserKnowledgeEntity(
                entityType = EntityType.LEXEME.name,
                entityId = "$expr::$read",
                expression = expr,
                reading = read,
                status = KnowledgeStatus.KNOWN.name,
                stability = 30.0,
                difficulty = 4.5,
                elapsedDays = 0.0,
                scheduledDays = 30.0,
                reps = 1,
                lapses = 0,
                cardState = FsrsCardState.REVIEW.name,
                lastReviewEpochMs = nowMs,
                dueEpochMs = 0L,
                exposuresCount = 1,
                ghostLevel = 0,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        }
        dao.upsertAllKnowledge(entities)
        return entities.size
    }

    suspend fun getAllMinedCardsSnapshot(): List<MinedCard> =
        dao.getAllMinedCardsSnapshot().map { it.toModel() }

    private fun todayDayKey(): String = LocalDate.now(ZoneId.systemDefault()).toString()

    private fun dayKeyFor(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}
