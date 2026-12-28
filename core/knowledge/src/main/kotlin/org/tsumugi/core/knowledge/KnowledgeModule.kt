package org.tsumugi.core.knowledge

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.tsumugi.core.model.KanjiEntry
import javax.inject.Singleton

/** Abstraction implemented by `:core:dictionary` to supply real Kanji meanings, readings & mnemonics to FSRS queueing. */
interface KanjiMetadataProvider {
    suspend fun lookupKanji(literals: List<String>): List<KanjiEntry>
}

@Module
@InstallIn(SingletonComponent::class)
object KnowledgeModule {

    @Provides
    @Singleton
    fun provideUserDatabase(@ApplicationContext context: Context): TsumugiUserDatabase =
        Room.databaseBuilder(
            context,
            TsumugiUserDatabase::class.java,
            "tsumugi_user.db",
        )
            .addMigrations(
                TsumugiUserDatabase.MIGRATION_2_3,
                TsumugiUserDatabase.MIGRATION_3_4,
                TsumugiUserDatabase.MIGRATION_4_5,
                TsumugiUserDatabase.MIGRATION_5_6,
                TsumugiUserDatabase.MIGRATION_6_7,
                TsumugiUserDatabase.MIGRATION_7_8,
            )
            .fallbackToDestructiveMigrationFrom(false, 1)
            .build()

    @Provides
    fun provideKnowledgeDao(db: TsumugiUserDatabase): KnowledgeDao = db.knowledgeDao()
}
