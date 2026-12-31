package org.tsumugi.app

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.sync.BackgroundTaskScheduler
import org.tsumugi.core.sync.WebDavSyncClient

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TsumugiAppEntryPoint {
    fun knowledgeRepository(): KnowledgeGraphRepository
    fun prefsRepository(): UserPreferencesRepository
    fun webDavSyncClient(): WebDavSyncClient
    fun backgroundTaskScheduler(): BackgroundTaskScheduler
}
