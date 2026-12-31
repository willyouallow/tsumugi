package org.tsumugi.core.knowledge

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "user_knowledge",
    primaryKeys = ["entityType", "entityId"],
    indices = [
        Index(value = ["status"]),
        Index(value = ["dueEpochMs"]),
    ],
)
data class UserKnowledgeEntity(
    val entityType: String,
    val entityId: String,
    val expression: String,
    val reading: String,
    val status: String,
    val stability: Double,
    val difficulty: Double,
    val elapsedDays: Double,
    val scheduledDays: Double,
    val reps: Int,
    val lapses: Int,
    val cardState: String,
    val lastReviewEpochMs: Long,
    val dueEpochMs: Long,
    val exposuresCount: Int,
    val ghostLevel: Int = 0,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "undone_reviews", primaryKeys = ["entityType", "entityId", "reviewEpochMs"])
data class UndoneReviewEntity(val entityType: String, val entityId: String, val reviewEpochMs: Long)

@Entity(
    tableName = "review_logs",
    indices = [Index(value = ["dayKey"])],
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entityType: String,
    val entityId: String,
    val rating: Int,
    val stabilityAfter: Double,
    val difficultyAfter: Double,
    val scheduledDays: Double,
    val reviewEpochMs: Long,
    val dayKey: String,
)

@Entity(
    tableName = "mined_cards",
    indices = [Index(value = ["entityId"], unique = true)],
)
data class MinedCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entityId: String,
    val expression: String,
    val reading: String,
    val glossEn: String,
    val glossRu: String,
    val pitchPattern: String,
    val sentenceJp: String,
    val mediaId: String?,
    val imagePath: String? = null,
    val audioPath: String? = null,
    val createdAtMs: Long,
)

@Entity(tableName = "media_items")
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val titleJp: String,
    val titleEn: String,
    val titleRu: String,
    val author: String,
    val levelHint: String,
    val content: String,
    val fileUri: String?,
    val subtitleUri: String? = null,
    val coverPath: String? = null,
    val chapterCount: Int = 1,
    val currentChapterIndex: Int = 0,
    val scrollPercent: Float = 0f,
    val progressPosition: Int,
    val coveragePercent: Float,
    val totalTokens: Int,
    val knownTokens: Int,
    val isStarter: Boolean,
    val createdAtMs: Long,
)

@Entity(
    tableName = "book_chapters",
    primaryKeys = ["mediaId", "chapterIndex"],
    indices = [Index(value = ["mediaId"])],
)
data class BookChapterEntity(
    val mediaId: String,
    val chapterIndex: Int,
    val title: String,
    val content: String,
    val charCount: Int,
)

@Entity(
    tableName = "book_bookmarks",
    indices = [Index(value = ["mediaId"])],
)
data class BookBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val chapterIndex: Int,
    val scrollPercent: Float,
    val excerpt: String,
    val note: String,
    val createdAtMs: Long,
)

@Entity(tableName = "reading_sessions")
data class ReadingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val charsRead: Int,
    val durationMs: Long,
    val endedAtMs: Long,
)

@Entity(
    tableName = "yomitan_terms",
    indices = [
        Index(value = ["expression"]),
        Index(value = ["reading"]),
        Index(value = ["dictName"]),
    ],
)
data class YomitanTermEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dictName: String,
    val expression: String,
    val reading: String,
    val pos: String,
    val definition: String,
    val score: Int,
)

@Entity(tableName = "user_notes")
data class UserNoteEntity(
    @PrimaryKey val itemKey: String,
    val customMnemonic: String,
    val customNote: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "study_schedules")
data class StudyScheduleEntity(
    @PrimaryKey val id: String,
    val titleRu: String,
    val titleEn: String,
    val sourceTag: String,
    val levelHint: String,
    val dailyNewLimit: Int,
    val isActive: Boolean,
    val completedCount: Int,
    val totalCount: Int,
)

@Entity(tableName = "completed_lessons")
data class CompletedLessonEntity(
    @PrimaryKey val lessonId: String,
    val completedAtMs: Long,
    val bestScorePercent: Int,
    val attempts: Int,
)

@Entity(
    tableName = "course_queue",
    primaryKeys = ["itemKey", "itemType"],
    indices = [
        Index(value = ["state", "sortOrder"]),
        Index(value = ["lessonId"]),
    ],
)
data class CourseQueueEntity(
    val itemKey: String,
    val itemType: String,
    val lessonId: String,
    val sortOrder: Int,
    val state: String, // QUEUED | INTRODUCED | KNOWN_SKIPPED
    val unlockedAtMs: Long,
    val introducedAtMs: Long = 0L,
)

data class DayReviewCount(
    val dayKey: String,
    val count: Int,
)

data class ReadingStatsRow(
    val totalChars: Long,
    val totalMs: Long,
    val sessions: Int,
)

data class ReviewDiagnosticRow(
    val entityType: String,
    val rating: Int,
)

data class DueReviewJoinedRow(
    @Embedded(prefix = "uk_") val knowledge: UserKnowledgeEntity,
    @Embedded(prefix = "mc_") val card: MinedCardEntity,
)

data class DueReviewBreakdownRow(
    val reviewsAndGhostsCount: Int,
    val newCardsCount: Int,
)

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM user_knowledge")
    fun observeAllKnowledge(): Flow<List<UserKnowledgeEntity>>

    @Query("SELECT * FROM user_knowledge")
    suspend fun getAllKnowledgeSnapshot(): List<UserKnowledgeEntity>

    @Query("SELECT * FROM user_knowledge WHERE entityType = :type AND entityId = :id LIMIT 1")
    suspend fun getKnowledge(type: String, id: String): UserKnowledgeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnowledge(entity: UserKnowledgeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllKnowledge(entities: List<UserKnowledgeEntity>)

    @Query(
        """
        SELECT
            uk.entityType AS uk_entityType,
            uk.entityId AS uk_entityId,
            uk.expression AS uk_expression,
            uk.reading AS uk_reading,
            uk.status AS uk_status,
            uk.stability AS uk_stability,
            uk.difficulty AS uk_difficulty,
            uk.elapsedDays AS uk_elapsedDays,
            uk.scheduledDays AS uk_scheduledDays,
            uk.reps AS uk_reps,
            uk.lapses AS uk_lapses,
            uk.cardState AS uk_cardState,
            uk.lastReviewEpochMs AS uk_lastReviewEpochMs,
            uk.dueEpochMs AS uk_dueEpochMs,
            uk.exposuresCount AS uk_exposuresCount,
            uk.ghostLevel AS uk_ghostLevel,
            uk.createdAtMs AS uk_createdAtMs,
            uk.updatedAtMs AS uk_updatedAtMs,
            mc.id AS mc_id,
            mc.entityId AS mc_entityId,
            mc.expression AS mc_expression,
            mc.reading AS mc_reading,
            mc.glossEn AS mc_glossEn,
            mc.glossRu AS mc_glossRu,
            mc.pitchPattern AS mc_pitchPattern,
            mc.sentenceJp AS mc_sentenceJp,
            mc.mediaId AS mc_mediaId,
            mc.imagePath AS mc_imagePath,
            mc.audioPath AS mc_audioPath,
            mc.createdAtMs AS mc_createdAtMs
        FROM user_knowledge uk
        INNER JOIN mined_cards mc ON uk.entityId = mc.entityId
        WHERE uk.status IN ('LEARNING', 'KNOWN')
          AND uk.dueEpochMs > 0
          AND (
              uk.dueEpochMs <= :nowMs
              OR (uk.cardState IN ('LEARNING', 'RELEARNING') AND uk.dueEpochMs <= :learnAheadCutoffMs)
          )
        ORDER BY
          CASE WHEN uk.dueEpochMs <= :nowMs THEN 0 ELSE 1 END ASC,
          CASE WHEN uk.ghostLevel > 0 THEN 0 ELSE 1 END ASC,
          uk.dueEpochMs ASC
        """
    )
    fun observeDueReviewRows(nowMs: Long, learnAheadCutoffMs: Long = nowMs): Flow<List<DueReviewJoinedRow>>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN uk.reps > 0 OR uk.ghostLevel > 0 THEN 1 ELSE 0 END), 0) AS reviewsAndGhostsCount,
            COALESCE(SUM(CASE WHEN uk.reps = 0 AND uk.ghostLevel = 0 THEN 1 ELSE 0 END), 0) AS newCardsCount
        FROM user_knowledge uk
        INNER JOIN mined_cards mc ON uk.entityId = mc.entityId
        WHERE uk.status IN ('LEARNING', 'KNOWN')
          AND uk.dueEpochMs > 0
          AND (
              uk.dueEpochMs <= :nowMs
              OR (uk.cardState IN ('LEARNING', 'RELEARNING') AND uk.dueEpochMs <= :learnAheadCutoffMs)
          )
        """
    )
    fun observeDueReviewBreakdown(nowMs: Long, learnAheadCutoffMs: Long = nowMs): Flow<DueReviewBreakdownRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReviewLog(log: ReviewLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllReviewLogs(logs: List<ReviewLogEntity>)

    @Query("SELECT * FROM review_logs ORDER BY reviewEpochMs ASC")
    suspend fun getAllReviewLogsSnapshot(): List<ReviewLogEntity>

    @Query("DELETE FROM review_logs WHERE id = :id")
    suspend fun deleteReviewLogById(id: Long)

    @Query("DELETE FROM review_logs WHERE id=:id AND entityType=:type AND entityId=:entity AND reviewEpochMs=:stamp")
    suspend fun deleteMatchingReview(id: Long, type: String, entity: String, stamp: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun recordUndoneReviews(items: List<UndoneReviewEntity>)

    @Query("SELECT * FROM undone_reviews")
    suspend fun getUndoneReviews(): List<UndoneReviewEntity>

    @Query("""DELETE FROM review_logs WHERE EXISTS (
        SELECT 1 FROM undone_reviews u WHERE u.entityType=review_logs.entityType
        AND u.entityId=review_logs.entityId AND u.reviewEpochMs=review_logs.reviewEpochMs)""")
    suspend fun removeUndoneLogs()

    @Query("SELECT dayKey, COUNT(*) AS count FROM review_logs WHERE dayKey >= :sinceDayKey GROUP BY dayKey")
    fun observeHeatmapSince(sinceDayKey: String): Flow<List<DayReviewCount>>

    @Query("SELECT COUNT(*) FROM review_logs WHERE dayKey = :todayKey")
    fun observeTodayReviewCount(todayKey: String): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM (
            SELECT entityType, entityId, MIN(dayKey) AS firstDay
            FROM review_logs
            GROUP BY entityType, entityId
            HAVING firstDay = :todayKey
        )
        """
    )
    fun observeTodayNewCardCount(todayKey: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM review_logs")
    fun observeTotalReviewCount(): Flow<Int>

    @Query("SELECT DISTINCT dayKey FROM review_logs ORDER BY dayKey ASC")
    fun observeAllReviewDayKeys(): Flow<List<String>>

    @Query("SELECT rating FROM review_logs WHERE reviewEpochMs >= :sinceEpochMs")
    fun observeRecentReviewRatings(sinceEpochMs: Long): Flow<List<Int>>

    @Query("SELECT entityType, rating FROM review_logs WHERE reviewEpochMs >= :sinceEpochMs")
    fun observeRecentReviewDiagnostics(sinceEpochMs: Long): Flow<List<ReviewDiagnosticRow>>

    @Query("UPDATE user_knowledge SET dueEpochMs = dueEpochMs + :deltaMs WHERE status IN ('LEARNING', 'KNOWN') AND dueEpochMs > 0")
    suspend fun shiftDueDatesForVacation(deltaMs: Long): Int

    @Query("SELECT endedAtMs FROM reading_sessions WHERE durationMs >= 30000")
    fun observeActiveReadingTimestamps(): Flow<List<Long>>

    @Query("SELECT completedAtMs FROM completed_lessons")
    fun observeCompletedLessonTimestamps(): Flow<List<Long>>

    @Query("SELECT * FROM mined_cards ORDER BY createdAtMs DESC")
    fun observeAllMinedCards(): Flow<List<MinedCardEntity>>

    @Query("SELECT * FROM mined_cards WHERE entityId = :entityId LIMIT 1")
    suspend fun getMinedCard(entityId: String): MinedCardEntity?

    @Query("SELECT * FROM mined_cards")
    suspend fun getAllMinedCardsSnapshot(): List<MinedCardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMinedCard(card: MinedCardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllMinedCards(cards: List<MinedCardEntity>)

    @Query("SELECT * FROM media_items ORDER BY isStarter DESC, createdAtMs DESC")
    fun observeMediaItems(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items")
    suspend fun getAllMediaItemsSnapshot(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getMediaItem(id: String): MediaItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMediaItem(item: MediaItemEntity)

    @Query("UPDATE media_items SET progressPosition = :pos WHERE id = :id")
    suspend fun updateMediaProgress(id: String, pos: Int)

    @Query("UPDATE media_items SET currentChapterIndex = :chapterIdx, scrollPercent = :scrollPct WHERE id = :id")
    suspend fun updateBookPosition(id: String, chapterIdx: Int, scrollPct: Float)

    @Query("DELETE FROM media_items WHERE id = :id AND isStarter = 0")
    suspend fun deleteUserMediaItem(id: String)

    @Query("DELETE FROM book_bookmarks WHERE mediaId = :mediaId")
    suspend fun deleteBookmarksForMedia(mediaId: String)

    // Multi-chapter EPUB support
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookChapters(chapters: List<BookChapterEntity>)

    @Query("SELECT * FROM book_chapters WHERE mediaId = :mediaId ORDER BY chapterIndex ASC")
    suspend fun getBookChapters(mediaId: String): List<BookChapterEntity>

    @Query("DELETE FROM book_chapters WHERE mediaId = :mediaId")
    suspend fun deleteBookChapters(mediaId: String)

    // Bookmarks & highlights
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookBookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllBookmarks(bookmarks: List<BookBookmarkEntity>)

    @Query("SELECT * FROM book_bookmarks ORDER BY createdAtMs ASC")
    suspend fun getAllBookmarksSnapshot(): List<BookBookmarkEntity>

    @Query("SELECT * FROM book_bookmarks WHERE mediaId = :mediaId ORDER BY chapterIndex ASC, scrollPercent ASC")
    fun observeBookmarks(mediaId: String): Flow<List<BookBookmarkEntity>>

    @Query("DELETE FROM book_bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)

    // Reading timer & chars/hour stats
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReadingSession(session: ReadingSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllReadingSessions(sessions: List<ReadingSessionEntity>)

    @Query("SELECT * FROM reading_sessions ORDER BY endedAtMs ASC")
    suspend fun getAllReadingSessionsSnapshot(): List<ReadingSessionEntity>

    @Query(
        """
        SELECT COALESCE(SUM(charsRead), 0) AS totalChars,
               COALESCE(SUM(durationMs), 0) AS totalMs,
               COUNT(*) AS sessions
        FROM reading_sessions
        """
    )
    fun observeReadingStats(): Flow<ReadingStatsRow>

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM reading_sessions WHERE endedAtMs >= :startOfDayMs")
    fun observeTodayReadingMs(startOfDayMs: Long): Flow<Long>

    // Yomitan dictionaries
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertYomitanTerms(terms: List<YomitanTermEntity>)

    @Query("SELECT * FROM yomitan_terms WHERE expression = :term OR reading = :term ORDER BY score DESC LIMIT 20")
    suspend fun lookupYomitanExact(term: String): List<YomitanTermEntity>

    @Query("SELECT DISTINCT dictName FROM yomitan_terms ORDER BY dictName ASC")
    fun observeImportedDictNames(): Flow<List<String>>

    @Query("DELETE FROM yomitan_terms WHERE dictName = :dictName")
    suspend fun deleteYomitanDict(dictName: String)

    // v3.0: User custom mnemonics & notes
    @Query("SELECT * FROM user_notes")
    fun observeAllNotes(): Flow<List<UserNoteEntity>>

    @Query("SELECT * FROM user_notes")
    suspend fun getAllNotesSnapshot(): List<UserNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: UserNoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllNotes(notes: List<UserNoteEntity>)

    // v3.0: Renshuu/Bunpro Textbook Mastery Schedules
    @Query("SELECT * FROM study_schedules ORDER BY isActive DESC, id ASC")
    fun observeSchedules(): Flow<List<StudyScheduleEntity>>

    @Query("SELECT * FROM study_schedules")
    suspend fun getAllSchedulesSnapshot(): List<StudyScheduleEntity>

    @Query("SELECT * FROM study_schedules WHERE id = :id LIMIT 1")
    suspend fun getSchedule(id: String): StudyScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(schedule: StudyScheduleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllSchedules(schedules: List<StudyScheduleEntity>)

    // v3.5: Structured Course Completed Lessons
    @Query("SELECT * FROM completed_lessons ORDER BY completedAtMs DESC")
    fun observeCompletedLessons(): Flow<List<CompletedLessonEntity>>

    @Query("SELECT * FROM completed_lessons")
    suspend fun getAllCompletedLessonsSnapshot(): List<CompletedLessonEntity>

    @Query("SELECT * FROM completed_lessons WHERE lessonId = :lessonId LIMIT 1")
    suspend fun getCompletedLesson(lessonId: String): CompletedLessonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompletedLesson(lesson: CompletedLessonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllCompletedLessons(lessons: List<CompletedLessonEntity>)

    // Course Drip Queue (Room v6)
    @Query("SELECT * FROM course_queue ORDER BY unlockedAtMs ASC, lessonId ASC, sortOrder ASC")
    fun observeAllCourseQueue(): Flow<List<CourseQueueEntity>>

    @Query("SELECT * FROM course_queue ORDER BY unlockedAtMs ASC, lessonId ASC, sortOrder ASC")
    suspend fun getAllCourseQueueSnapshot(): List<CourseQueueEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCourseQueueIgnore(items: List<CourseQueueEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCourseQueue(items: List<CourseQueueEntity>)

    @Query(
        """
        UPDATE course_queue
        SET state = :state, introducedAtMs = :introducedAtMs
        WHERE itemKey = :itemKey AND itemType = :itemType
        """
    )
    suspend fun updateCourseQueueState(itemKey: String, itemType: String, state: String, introducedAtMs: Long)
}

@Database(
    entities = [
        UserKnowledgeEntity::class,
        ReviewLogEntity::class,
        UndoneReviewEntity::class,
        MinedCardEntity::class,
        MediaItemEntity::class,
        BookChapterEntity::class,
        BookBookmarkEntity::class,
        ReadingSessionEntity::class,
        YomitanTermEntity::class,
        UserNoteEntity::class,
        StudyScheduleEntity::class,
        CompletedLessonEntity::class,
        CourseQueueEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class TsumugiUserDatabase : RoomDatabase() {
    abstract fun knowledgeDao(): KnowledgeDao

    companion object {
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS zen_garden")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS undone_reviews (
                    entityType TEXT NOT NULL, entityId TEXT NOT NULL, reviewEpochMs INTEGER NOT NULL,
                    PRIMARY KEY(entityType, entityId, reviewEpochMs))""")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE mined_cards ADD COLUMN imagePath TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE mined_cards ADD COLUMN audioPath TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE media_items ADD COLUMN coverPath TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE media_items ADD COLUMN chapterCount INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE media_items ADD COLUMN currentChapterIndex INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE media_items ADD COLUMN scrollPercent REAL NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS book_chapters (
                        mediaId TEXT NOT NULL,
                        chapterIndex INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        charCount INTEGER NOT NULL,
                        PRIMARY KEY(mediaId, chapterIndex)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_book_chapters_mediaId ON book_chapters(mediaId)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS book_bookmarks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        mediaId TEXT NOT NULL,
                        chapterIndex INTEGER NOT NULL,
                        scrollPercent REAL NOT NULL,
                        excerpt TEXT NOT NULL,
                        note TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_book_bookmarks_mediaId ON book_bookmarks(mediaId)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS reading_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        mediaId TEXT NOT NULL,
                        charsRead INTEGER NOT NULL,
                        durationMs INTEGER NOT NULL,
                        endedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_knowledge ADD COLUMN ghostLevel INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_notes (
                        itemKey TEXT NOT NULL PRIMARY KEY,
                        customMnemonic TEXT NOT NULL,
                        customNote TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS study_schedules (
                        id TEXT NOT NULL PRIMARY KEY,
                        titleRu TEXT NOT NULL,
                        titleEn TEXT NOT NULL,
                        sourceTag TEXT NOT NULL,
                        levelHint TEXT NOT NULL,
                        dailyNewLimit INTEGER NOT NULL,
                        isActive INTEGER NOT NULL,
                        completedCount INTEGER NOT NULL,
                        totalCount INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS zen_garden (
                        id INTEGER NOT NULL PRIMARY KEY,
                        coins INTEGER NOT NULL,
                        bonsaiStage INTEGER NOT NULL,
                        unlockedDecorCsv TEXT NOT NULL,
                        equippedDecorCsv TEXT NOT NULL,
                        totalGamesWon INTEGER NOT NULL,
                        shiritoriBestChain INTEGER NOT NULL,
                        crosswordsSolved INTEGER NOT NULL,
                        jlptBestScore INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS completed_lessons (
                        lessonId TEXT NOT NULL PRIMARY KEY,
                        completedAtMs INTEGER NOT NULL,
                        bestScorePercent INTEGER NOT NULL,
                        attempts INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS course_queue (
                        itemKey TEXT NOT NULL,
                        itemType TEXT NOT NULL,
                        lessonId TEXT NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        state TEXT NOT NULL,
                        unlockedAtMs INTEGER NOT NULL,
                        introducedAtMs INTEGER NOT NULL,
                        PRIMARY KEY(itemKey, itemType)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_course_queue_state_sortOrder ON course_queue(state, sortOrder)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_course_queue_lessonId ON course_queue(lessonId)")
            }
        }
    }
}
