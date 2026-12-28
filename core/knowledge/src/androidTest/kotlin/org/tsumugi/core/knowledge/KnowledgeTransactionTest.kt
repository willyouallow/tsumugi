package org.tsumugi.core.knowledge

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.KanjiEntry
import org.tsumugi.core.model.ReviewRating
import org.tsumugi.core.model.UserKnowledge

class KnowledgeTransactionTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: TsumugiUserDatabase
    private val provider = object : KanjiMetadataProvider {
        override suspend fun lookupKanji(literals: List<String>) = emptyList<KanjiEntry>()
    }

    private fun repository(store: TsumugiUserDatabase) =
        KnowledgeGraphRepository(store.knowledgeDao(), store, provider)

    @Before fun create() {
        db = Room.inMemoryDatabaseBuilder(context, TsumugiUserDatabase::class.java).build()
    }

    @After fun close() = db.close()

    @Test fun undoSurvivesTwoWaySyncAndRepeatedTaps() = runBlocking {
        val repo = repository(db)
        repo.restoreKnowledgeState(UserKnowledge(EntityType.LEXEME, "海:うみ", "海", "うみ"))
        val item = repo.allKnowledge.first().single()
        val token = requireNotNull(repo.submitReview(item, ReviewRating.GOOD, item.updatedAtMs + 1)).undoToken
        assertNull(repo.submitReview(item, ReviewRating.GOOD, item.updatedAtMs + 2))
        val stale = repo.exportSnapshotJson()
        val remote = Room.inMemoryDatabaseBuilder(context, TsumugiUserDatabase::class.java).build()
        try {
            val other = repository(remote)
            other.importSnapshotJson(stale)
            repo.undoReview(token)
            repo.undoReview(token)
            repo.mergeRemoteSnapshotJson(stale)
            other.mergeRemoteSnapshotJson(repo.exportSnapshotJson())
            repo.mergeRemoteSnapshotJson(other.exportSnapshotJson())
            for (store in listOf(db, remote)) {
                val dao = store.knowledgeDao()
                assertEquals(0, dao.getAllKnowledgeSnapshot().single().reps)
                assertTrue(dao.getAllReviewLogsSnapshot().isEmpty())
                assertEquals(1, dao.getUndoneReviews().size)
            }
        } finally {
            remote.close()
        }
    }

    @Test fun interruptedLessonRollsBackCompletionAndReward() = runBlocking {
        val repo = repository(db)
        val result = runCatching {
            repo.courseTransaction {
                repo.markLessonCompleted("n5_01", 100)
                error("Simulated interruption before unlocking the pack")
            }
        }
        assertTrue(result.isFailure)
        assertTrue(db.knowledgeDao().getAllCompletedLessonsSnapshot().isEmpty())
    }

    @Test fun upgradingSixToEightPreservesCardsAndLogs() = runBlocking {
        val name = "test-migrate-${java.util.UUID.randomUUID()}.db"
        try {
            val original = Room.databaseBuilder(context, TsumugiUserDatabase::class.java, name).build()
            try {
                val repo = repository(original)
                repo.restoreKnowledgeState(UserKnowledge(EntityType.LEXEME, "山:やま", "山", "やま"))
                val item = repo.allKnowledge.first().single()
                requireNotNull(repo.submitReview(item, ReviewRating.GOOD, item.updatedAtMs + 1))
            } finally {
                original.close()
            }
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use {
                it.execSQL("DROP TABLE undone_reviews")
                it.execSQL("CREATE TABLE IF NOT EXISTS zen_garden (id INTEGER NOT NULL PRIMARY KEY, coins INTEGER NOT NULL)")
                it.execSQL("DROP TABLE room_master_table")
                it.version = 6
            }
            val migrated = Room.databaseBuilder(context, TsumugiUserDatabase::class.java, name)
                .addMigrations(
                    TsumugiUserDatabase.MIGRATION_6_7,
                    TsumugiUserDatabase.MIGRATION_7_8,
                ).build()
            try {
                val dao = migrated.knowledgeDao()
                assertEquals("山", dao.getAllKnowledgeSnapshot().single().expression)
                assertEquals(1, dao.getAllReviewLogsSnapshot().size)
                assertTrue(dao.getUndoneReviews().isEmpty())
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
