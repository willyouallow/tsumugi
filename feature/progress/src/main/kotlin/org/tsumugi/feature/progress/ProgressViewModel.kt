package org.tsumugi.feature.progress

import androidx.compose.runtime.Immutable

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.tsumugi.core.ai.AiEndpointConfig
import org.tsumugi.core.ai.AiSenseiClient
import org.tsumugi.core.anki.ApkgExporter
import org.tsumugi.core.anki.ApkgImporter
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDbStats
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.YomitanImporter
import org.tsumugi.core.knowledge.FsrsAnalyticsEngine
import org.tsumugi.core.knowledge.FsrsInsights
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferences
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.AppThemeMode
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.GhostReviewMode
import org.tsumugi.core.model.RomajiMode
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import org.tsumugi.core.model.MinedCard
import org.tsumugi.core.model.ReadingStats
import org.tsumugi.core.model.UserKnowledge
import org.tsumugi.core.model.UserNote
import org.tsumugi.core.ocr.MangaOcrEngine
import org.tsumugi.core.ocr.ModelCatalogManager
import org.tsumugi.core.sync.BackgroundTaskScheduler
import org.tsumugi.core.sync.GitHubReleaseChecker
import org.tsumugi.core.sync.ReleaseCheckResult
import org.tsumugi.core.sync.WebDavSyncClient
import javax.inject.Inject

enum class KnowledgeBrowserStatusFilter {
    ALL,
    LEARNING,
    KNOWN,
    MATURE,
    GHOSTS,
    LEECHES,
    SUSPENDED,
}

enum class KnowledgeBrowserTypeFilter {
    ALL,
    LEXEME,
    GRAMMAR,
    KANJI,
}

@Immutable
data class BrowserKnowledgeItem(
    val knowledge: UserKnowledge,
    val card: MinedCard? = null,
    val note: UserNote? = null,
)

@Immutable
data class KnowledgeBrowserUiState(
    val items: List<BrowserKnowledgeItem> = emptyList(),
    val totalGraphCount: Int = 0,
    val query: String = "",
    val statusFilter: KnowledgeBrowserStatusFilter = KnowledgeBrowserStatusFilter.ALL,
    val typeFilter: KnowledgeBrowserTypeFilter = KnowledgeBrowserTypeFilter.ALL,
    val statusCounts: Map<KnowledgeBrowserStatusFilter, Int> = emptyMap(),
)

@Immutable
data class ProgressUiState(
    val knownWordsCount: Int = 0,
    val learningWordsCount: Int = 0,
    val masteredKanjiCount: Int = 0,
    val masteredGrammarCount: Int = 0,
    val completedLessonsCount: Int = 0,
    val totalLessonsCount: Int = 25,
    val completedN4LessonsCount: Int = 0,
    val totalN4LessonsCount: Int = 22,
    val completedN3LessonsCount: Int = 0,
    val totalN3LessonsCount: Int = 30,
    val todayReviews: Int = 0,
    val totalReviews: Int = 0,
    val readingStats: ReadingStats = ReadingStats(),
    val fsrsInsights: FsrsInsights = FsrsInsights(),
    val heatmap: Map<String, Int> = emptyMap(),
    val prefs: UserPreferences = UserPreferences(),
    val dbStats: CoreDbStats = CoreDbStats("full", 0, 0, 0, 0),
    val importedDicts: List<String> = emptyList(),
    val audioPackCount: Int = 0,
    val hasStudioVocabPack: Boolean = false,
    val audioPackDownload: org.tsumugi.core.audio.StudioAudioPackDownloader.DownloadState =
        org.tsumugi.core.audio.StudioAudioPackDownloader.DownloadState(),
    val bundledCourseAudioCount: Int = 0,
    val isJapaneseVoiceMissing: Boolean = false,
    val isMangaOcrInstalled: Boolean = false,
    val mangaOcrSizeMb: Double = 0.0,
    val catalogProgress: ModelCatalogManager.DownloadProgress = ModelCatalogManager.DownloadProgress(),
    val isCheckingUpdate: Boolean = false,
    val updateCheckResult: ReleaseCheckResult? = null,
    val bannerMessage: String? = null,
)

@HiltViewModel
class ProgressViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val dictionaryRepository: CoreDictionaryRepository,
    private val yomitanImporter: YomitanImporter,
    private val apkgImporter: ApkgImporter,
    private val apkgExporter: ApkgExporter,
    private val aiClient: AiSenseiClient,
    private val audioEngine: TsumugiAudioEngine,
    private val audioPackDownloader: org.tsumugi.core.audio.StudioAudioPackDownloader,
    private val mangaOcrEngine: MangaOcrEngine,
    val catalogManager: ModelCatalogManager,
    private val webDavClient: WebDavSyncClient,
    private val releaseChecker: GitHubReleaseChecker,
    private val taskScheduler: BackgroundTaskScheduler,
) : ViewModel() {

    private val dbStatsFlow = MutableStateFlow(CoreDbStats("full", 0, 0, 0, 0))
    private val bannerFlow = MutableStateFlow<String?>(null)
    private val mediaMetaRefresh = MutableStateFlow(0)
    private val updateCheckFlow = MutableStateFlow<Pair<Boolean, ReleaseCheckResult?>>(false to null)

    private val browserQueryFlow = MutableStateFlow("")
    private val browserStatusFilterFlow = MutableStateFlow(KnowledgeBrowserStatusFilter.ALL)
    private val browserTypeFilterFlow = MutableStateFlow(KnowledgeBrowserTypeFilter.ALL)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            dictionaryRepository.ensureInitialized()
            dbStatsFlow.value = dictionaryRepository.getDbStats()
        }
    }

    private val audioPackMetaFlow = combine(
        audioEngine.audioPackCount,
        audioEngine.hasStudioVocabPack,
        audioPackDownloader.state,
    ) { cnt, hasPack, dlState -> Triple(cnt, hasPack, dlState) }

    val uiState: StateFlow<ProgressUiState> = combine(
        combine(
            knowledgeRepository.allKnowledge,
            knowledgeRepository.observeTodayReviews(),
            knowledgeRepository.observeTotalReviews(),
            knowledgeRepository.readingStats,
        ) { all, today, total, rStats -> Quad(all, today, total, rStats) },
        combine(
            knowledgeRepository.observeHeatmapDays(20),
            knowledgeRepository.completedLessons,
            knowledgeRepository.observeFsrsInsights(),
        ) { h, lessons, insights ->
            val n5Done = lessons.keys.count { it.startsWith("n5_") }
            val n4Done = lessons.keys.count { it.startsWith("n4_") }
            val n3Done = lessons.keys.count { it.startsWith("n3_bridge_") }
            Triple(h, Triple(n5Done, n4Done, n3Done), insights)
        },
        prefsRepository.preferences,
        combine(
            dbStatsFlow,
            knowledgeRepository.importedDictionaryNames,
            bannerFlow,
        ) { a, b, c -> Triple(a, b, c) },
        combine(
            catalogManager.progress,
            audioEngine.isJapaneseVoiceMissing,
            mediaMetaRefresh,
            updateCheckFlow,
            audioPackMetaFlow,
        ) { prog, jpMissing, _, upd, audioMeta -> Pair(Triple(prog, jpMissing, upd), audioMeta) },
    ) { core, analytics, prefs, (dbStats, importedDicts, banner), (catMeta, audioMeta) ->
        val (all, today, total, rStats) = core
        val (heat, lessonsPair, insights) = analytics
        val (n5Done, n4Done, n3Done) = lessonsPair
        val (catProg, jpMissing, upd) = catMeta
        val (isCheckingUpd, updResult) = upd
        val (packCount, hasPack, packDl) = audioMeta
        ProgressUiState(
            knownWordsCount = all.count { it.entityType == EntityType.LEXEME && it.status == KnowledgeStatus.KNOWN },
            learningWordsCount = all.count { it.entityType == EntityType.LEXEME && it.status == KnowledgeStatus.LEARNING },
            // Count only real CJK Kanji — exclude Hiragana/Katakana practice entries!
            masteredKanjiCount = all.count { item ->
                item.entityType == EntityType.KANJI_WRITE &&
                    item.status == KnowledgeStatus.KNOWN &&
                    item.entityId.any { ch -> ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF' }
            },
            masteredGrammarCount = all.count { it.entityType == EntityType.GRAMMAR && it.status == KnowledgeStatus.KNOWN },
            completedLessonsCount = n5Done,
            totalLessonsCount = 25,
            completedN4LessonsCount = n4Done,
            totalN4LessonsCount = 22,
            completedN3LessonsCount = n3Done,
            todayReviews = today,
            totalReviews = total,
            readingStats = rStats,
            fsrsInsights = insights,
            heatmap = heat,
            prefs = prefs,
            dbStats = dbStats,
            importedDicts = importedDicts,
            audioPackCount = packCount,
            hasStudioVocabPack = hasPack,
            audioPackDownload = packDl,
            bundledCourseAudioCount = audioEngine.bundledCourseAudioCount,
            isJapaneseVoiceMissing = jpMissing,
            isMangaOcrInstalled = mangaOcrEngine.isModelInstalled(),
            mangaOcrSizeMb = mangaOcrEngine.installedSizeMb(),
            catalogProgress = catProg,
            isCheckingUpdate = isCheckingUpd,
            updateCheckResult = updResult,
            bannerMessage = banner,
        )
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState())

    val browserState: StateFlow<KnowledgeBrowserUiState> = combine(
        knowledgeRepository.allKnowledge,
        knowledgeRepository.allMinedCardsMap,
        knowledgeRepository.userNotesMap,
        combine(browserQueryFlow, browserStatusFilterFlow, browserTypeFilterFlow) { q, sf, tf -> Triple(q, sf, tf) },
    ) { allKnowledge, cardsMap, notesMap, (query, statusFilter, typeFilter) ->
        val joined = allKnowledge.map { k ->
            BrowserKnowledgeItem(
                knowledge = k,
                card = cardsMap[k.entityId],
                note = notesMap["card::${k.entityId}"] ?: notesMap[k.entityId],
            )
        }

        val typeFiltered = when (typeFilter) {
            KnowledgeBrowserTypeFilter.ALL -> joined
            KnowledgeBrowserTypeFilter.LEXEME -> joined.filter { it.knowledge.entityType == EntityType.LEXEME }
            KnowledgeBrowserTypeFilter.GRAMMAR -> joined.filter { it.knowledge.entityType == EntityType.GRAMMAR }
            KnowledgeBrowserTypeFilter.KANJI -> joined.filter {
                it.knowledge.entityType == EntityType.KANJI_WRITE || it.knowledge.entityType == EntityType.KANJI_READ
            }
        }

        val statusCounts = mapOf(
            KnowledgeBrowserStatusFilter.ALL to typeFiltered.size,
            KnowledgeBrowserStatusFilter.LEARNING to typeFiltered.count { it.knowledge.status == KnowledgeStatus.LEARNING },
            KnowledgeBrowserStatusFilter.KNOWN to typeFiltered.count { it.knowledge.status == KnowledgeStatus.KNOWN },
            KnowledgeBrowserStatusFilter.MATURE to typeFiltered.count {
                it.knowledge.status == KnowledgeStatus.KNOWN && it.knowledge.fsrs.stability >= FsrsAnalyticsEngine.MATURE_STABILITY_DAYS
            },
            KnowledgeBrowserStatusFilter.GHOSTS to typeFiltered.count {
                it.knowledge.status != KnowledgeStatus.SUSPENDED && it.knowledge.ghostLevel > 0
            },
            KnowledgeBrowserStatusFilter.LEECHES to typeFiltered.count {
                it.knowledge.status != KnowledgeStatus.SUSPENDED && it.knowledge.fsrs.lapses >= FsrsAnalyticsEngine.LEECH_LAPSES_THRESHOLD
            },
            KnowledgeBrowserStatusFilter.SUSPENDED to typeFiltered.count { it.knowledge.status == KnowledgeStatus.SUSPENDED },
        )

        val statusFiltered = when (statusFilter) {
            KnowledgeBrowserStatusFilter.ALL -> typeFiltered
            KnowledgeBrowserStatusFilter.LEARNING -> typeFiltered.filter { it.knowledge.status == KnowledgeStatus.LEARNING }
            KnowledgeBrowserStatusFilter.KNOWN -> typeFiltered.filter { it.knowledge.status == KnowledgeStatus.KNOWN }
            KnowledgeBrowserStatusFilter.MATURE -> typeFiltered.filter {
                it.knowledge.status == KnowledgeStatus.KNOWN && it.knowledge.fsrs.stability >= FsrsAnalyticsEngine.MATURE_STABILITY_DAYS
            }
            KnowledgeBrowserStatusFilter.GHOSTS -> typeFiltered.filter {
                it.knowledge.status != KnowledgeStatus.SUSPENDED && it.knowledge.ghostLevel > 0
            }
            KnowledgeBrowserStatusFilter.LEECHES -> typeFiltered.filter {
                it.knowledge.status != KnowledgeStatus.SUSPENDED && it.knowledge.fsrs.lapses >= FsrsAnalyticsEngine.LEECH_LAPSES_THRESHOLD
            }
            KnowledgeBrowserStatusFilter.SUSPENDED -> typeFiltered.filter { it.knowledge.status == KnowledgeStatus.SUSPENDED }
        }

        val q = query.trim().lowercase()
        val finalItems = (if (q.isEmpty()) {
            statusFiltered
        } else {
            statusFiltered.filter { item ->
                item.knowledge.expression.lowercase().contains(q) ||
                    item.knowledge.reading.lowercase().contains(q) ||
                    item.card?.glossRu?.lowercase()?.contains(q) == true ||
                    item.card?.glossEn?.lowercase()?.contains(q) == true ||
                    item.card?.sentenceJp?.lowercase()?.contains(q) == true ||
                    item.note?.customMnemonic?.lowercase()?.contains(q) == true
            }
        }).sortedWith(
            compareByDescending<BrowserKnowledgeItem> { it.knowledge.ghostLevel > 0 }
                .thenByDescending { it.knowledge.updatedAtMs }
                .thenBy { it.knowledge.expression }
        )

        KnowledgeBrowserUiState(
            items = finalItems,
            totalGraphCount = joined.size,
            query = query,
            statusFilter = statusFilter,
            typeFilter = typeFilter,
            statusCounts = statusCounts,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), KnowledgeBrowserUiState())

    fun setBrowserQuery(query: String) {
        browserQueryFlow.value = query
    }

    fun setBrowserStatusFilter(filter: KnowledgeBrowserStatusFilter) {
        browserStatusFilterFlow.value = filter
    }

    fun setBrowserTypeFilter(filter: KnowledgeBrowserTypeFilter) {
        browserTypeFilterFlow.value = filter
    }

    fun speakBrowserItem(item: BrowserKnowledgeItem) {
        audioEngine.speak(
            text = item.knowledge.expression,
            reading = item.knowledge.reading,
            audioFilePath = item.card?.audioPath,
        )
    }

    fun updateBrowserItemStatus(item: BrowserKnowledgeItem, newStatus: KnowledgeStatus) {
        viewModelScope.launch(Dispatchers.IO) {
            var glossRu = item.card?.glossRu.orEmpty()
            var glossEn = item.card?.glossEn.orEmpty()
            if (newStatus == KnowledgeStatus.LEARNING && item.card == null) {
                when (item.knowledge.entityType) {
                    EntityType.LEXEME -> {
                        val lex = dictionaryRepository.lookupExactWithReadingSync(item.knowledge.expression, item.knowledge.reading)
                        if (lex != null) {
                            glossRu = lex.glossRu
                            glossEn = lex.glossEn
                        }
                    }
                    EntityType.KANJI_WRITE, EntityType.KANJI_READ -> {
                        val kanji = dictionaryRepository.lookupKanji(listOf(item.knowledge.expression)).firstOrNull()
                        if (kanji != null) {
                            glossRu = kanji.meaningsRu
                            glossEn = kanji.meaningsEn
                        }
                    }
                    EntityType.GRAMMAR, EntityType.KANA -> Unit
                }
            }
            knowledgeRepository.updateKnowledgeStatus(
                item = item.knowledge,
                newStatus = newStatus,
                fallbackGlossRu = glossRu,
                fallbackGlossEn = glossEn,
            )
            val statusLabel = when (newStatus) {
                KnowledgeStatus.KNOWN -> "помечено «Известно»"
                KnowledgeStatus.LEARNING -> "возвращено в повторы FSRS"
                KnowledgeStatus.SUSPENDED -> "добавлено в чёрный список"
                else -> "обновлено"
            }
            bannerFlow.value = "«${item.knowledge.expression}» $statusLabel"
        }
    }

    fun resetBrowserItemProgress(item: BrowserKnowledgeItem) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.resetKnowledgeProgress(
                item = item.knowledge,
                fallbackGlossRu = item.card?.glossRu.orEmpty(),
                fallbackGlossEn = item.card?.glossEn.orEmpty(),
            )
            bannerFlow.value = "Прогресс FSRS для «${item.knowledge.expression}» сброшен — карточка в очереди"
        }
    }

    fun saveBrowserItemEdits(
        item: BrowserKnowledgeItem,
        glossRu: String,
        glossEn: String,
        sentenceJp: String,
        mnemonic: String,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.updateMinedCardContent(
                item = item.knowledge,
                glossRu = glossRu,
                glossEn = glossEn,
                sentenceJp = sentenceJp,
            )
            knowledgeRepository.saveUserNote("card::${item.knowledge.entityId}", mnemonic)
            bannerFlow.value = "Карточка «${item.knowledge.expression}» обновлена"
        }
    }

    fun unsuspendAllBlacklisted() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = knowledgeRepository.unsuspendAllBlacklisted()
            bannerFlow.value = if (count > 0) {
                "Разблокировано карточек из чёрного списка: $count"
            } else {
                "Чёрный список уже пуст"
            }
        }
    }

    fun setTheme(mode: AppThemeMode) {
        viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    }

    fun updateAudioPrefs(autoPlay: Boolean, speed: Float) {
        audioEngine.setSpeechRate(speed)
        viewModelScope.launch { prefsRepository.setAudioSettings(autoPlay, speed) }
    }

    fun setJpdbBottomUp(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setJpdbBottomUpKanji(enabled) }
    }

    fun setDailyNewCardLimit(limit: Int) {
        viewModelScope.launch { prefsRepository.setDailyNewCardLimit(limit) }
    }

    fun setDailyReviewCap(cap: Int) {
        viewModelScope.launch {
            prefsRepository.setDailyReviewCap(cap)
            bannerFlow.value = if (cap > 0) {
                "Лимит повторений установлен: $cap/день (защита от выгорания)"
            } else {
                "Лимит повторений снят (без ограничений)"
            }
        }
    }

    fun setDailyMinutesBudget(minutes: Int) {
        viewModelScope.launch {
            val goal = prefsRepository.preferences.first().studyGoal
            prefsRepository.setStudyProfile(goal, minutes)
            bannerFlow.value = "Темп обновлён под $minutes мин/день ✓"
        }
    }

    fun toggleVacationMode(enable: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepository.preferences.first()
            val now = System.currentTimeMillis()
            if (enable) {
                prefsRepository.setVacationMode(enabled = true, startedAtMs = now)
                bannerFlow.value = "Режим отпуска включён. Расписание повторений заморожено."
            } else {
                val delta = if (prefs.vacationStartedEpochMs > 0L) {
                    (now - prefs.vacationStartedEpochMs).coerceAtLeast(0L)
                } else 0L
                val shifted = knowledgeRepository.shiftScheduleForVacation(delta)
                prefsRepository.setVacationMode(enabled = false, startedAtMs = 0L)
                bannerFlow.value = "Отпуск завершён! Сдвинуто $shifted карточек без завала ✓"
            }
        }
    }

    fun setDesiredRetention(retention: Double) {
        viewModelScope.launch { prefsRepository.setDesiredRetention(retention) }
    }

    fun setLearnAheadMinutes(minutes: Int) {
        viewModelScope.launch { prefsRepository.setLearnAheadMinutes(minutes) }
    }

    fun setGhostReviewMode(mode: GhostReviewMode) {
        viewModelScope.launch { prefsRepository.setGhostReviewMode(mode) }
    }

    fun setRomajiMode(mode: RomajiMode) {
        viewModelScope.launch { prefsRepository.setRomajiMode(mode) }
    }

    fun setCourseDripLimits(words: Int, kanji: Int, grammar: Int) {
        viewModelScope.launch { prefsRepository.setCourseDripLimits(words, kanji, grammar) }
    }

    fun importAudioPackZip(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            bannerFlow.value = "Импорт аудио-пака..."
            runCatching { audioEngine.importAudioPackZip(uri) }
                .onSuccess { count ->
                    mediaMetaRefresh.value += 1
                    bannerFlow.value = "Импортировано $count аудиофайлов произношения!"
                }
                .onFailure { err ->
                    bannerFlow.value = "Ошибка импорта аудио: ${err.localizedMessage}"
                }
        }
    }

    fun downloadVocabKanaAudioPack() {
        viewModelScope.launch {
            audioPackDownloader.downloadAndInstallVocabKanaPack().onSuccess { count ->
                mediaMetaRefresh.value += 1
                bannerFlow.value = "Студийный аудиопак Kokoro-82M установлен ($count записей, SHA-256 проверен)."
            }.onFailure { err ->
                bannerFlow.value = "Не удалось установить аудиопак: ${err.message ?: "ошибка сети"}"
            }
        }
    }

    fun uninstallVocabKanaAudioPack() {
        viewModelScope.launch {
            val removed = audioPackDownloader.uninstallVocabKanaPack()
            mediaMetaRefresh.value += 1
            bannerFlow.value = "Локальный аудиопак удалён ($removed файлов)."
        }
    }

    fun importApkgFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            bannerFlow.value = "Импорт колоды Anki (.apkg)..."
            apkgImporter.importApkg(uri).onSuccess { res ->
                val count = knowledgeRepository.importMinedCardsBatch(res.cards, markDueNow = true)
                bannerFlow.value = "Колода .apkg: импортировано $count карточек (медиа: ${res.extractedMediaFiles}) в FSRS-5!"
            }.onFailure { err ->
                bannerFlow.value = "Ошибка .apkg: ${err.localizedMessage}"
            }
        }
    }

    fun downloadMangaOcrModel() {
        viewModelScope.launch {
            catalogManager.downloadMangaOcrModel().onSuccess {
                mediaMetaRefresh.value += 1
                bannerFlow.value = "Офлайн-модель Manga-OCR INT8 готова к работе!"
            }.onFailure { err ->
                bannerFlow.value = "Не удалось скачать Manga-OCR: ${err.localizedMessage}"
            }
        }
    }

    fun deleteMangaOcrModel() {
        viewModelScope.launch(Dispatchers.IO) {
            mangaOcrEngine.deleteModel()
            mediaMetaRefresh.value += 1
            bannerFlow.value = "Модель Manga-OCR удалена"
        }
    }

    fun downloadAozoraBook(entry: ModelCatalogManager.AozoraCatalogEntry) {
        viewModelScope.launch {
            catalogManager.fetchAozoraBook(entry).onSuccess { content ->
                knowledgeRepository.upsertMediaItem(
                    MediaItem(
                        id = entry.id,
                        kind = MediaKind.STARTER,
                        titleJp = entry.titleJp,
                        titleEn = entry.titleRu,
                        titleRu = entry.titleRu,
                        author = entry.authorJp,
                        levelHint = entry.levelHint,
                        content = content,
                        isStarter = false,
                        createdAtMs = System.currentTimeMillis(),
                    )
                )
                bannerFlow.value = "Книга «${entry.titleJp}» добавлена в Библиотеку!"
            }.onFailure { err ->
                bannerFlow.value = "Ошибка загрузки Aozora: ${err.localizedMessage}"
            }
        }
    }

    fun setPitchColorEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setPitchColorEnabled(enabled) }
    }

    fun setSrsReminder(enabled: Boolean, hour: Int) {
        viewModelScope.launch {
            val safeHour = hour.coerceIn(7, 22)
            prefsRepository.setSrsReminder(enabled, safeHour)
            taskScheduler.updateSrsReminder(enabled, safeHour)
            taskScheduler.refreshSrsWidget()
            bannerFlow.value = if (enabled) {
                "Ежедневное напоминание о повторениях включено (${"%02d:00".format(safeHour)})"
            } else {
                "Напоминания о повторениях отключены"
            }
        }
    }

    fun setWebDavAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setWebDavAutoSyncEnabled(enabled)
            taskScheduler.updateWebDavAutoSync(enabled)
            bannerFlow.value = if (enabled) {
                "Автосинхронизация WebDAV включена (раз в 12 ч)"
            } else {
                "Автосинхронизация WebDAV выключена"
            }
        }
    }

    fun saveWebDavConfig(url: String, user: String, pass: String) {
        viewModelScope.launch {
            runCatching { prefsRepository.setWebDavConfig(url, user, pass) }
                .onSuccess { bannerFlow.value = "Настройки WebDAV сохранены (зашифровано AndroidKeyStore)" }
                .onFailure { err -> bannerFlow.value = "Ошибка шифрования WebDAV: ${err.localizedMessage}" }
        }
    }

    fun testWebDav(url: String, user: String, pass: String) {
        viewModelScope.launch {
            bannerFlow.value = "Проверка WebDAV..."
            val res = webDavClient.testConnection(WebDavSyncClient.WebDavConfig(url, user, pass))
            bannerFlow.value = res.fold(
                onSuccess = { it },
                onFailure = { "Ошибка WebDAV: ${it.localizedMessage}" },
            )
        }
    }

    private val webDavSyncInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    fun syncWebDavNow() {
        if (!webDavSyncInFlight.compareAndSet(false, true)) {
            bannerFlow.value = "Синхронизация WebDAV уже выполняется..."
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val prefs = prefsRepository.preferences.first()
                val cfg = WebDavSyncClient.WebDavConfig(prefs.webDavUrl, prefs.webDavUser, prefs.webDavPass)
                if (!cfg.isConfigured) {
                    bannerFlow.value = "Сначала настройте WebDAV (URL, логин, пароль)"
                    return@launch
                }
                bannerFlow.value = "Синхронизация WebDAV..."
                val localPrefsBackup = prefs.toBackupPreferences()
                var totalMerged = 0
                for (attempt in 1..2) {
                    val remoteRes = webDavClient.downloadRemoteSnapshotWithEtag(cfg)
                    val remote = remoteRes.getOrElse { err ->
                        bannerFlow.value = "WebDAV скачивание не удалось: ${err.localizedMessage}"
                        return@launch
                    }
                    val remoteJson = remote.json
                    val (mergedCount, unifiedJson) = if (!remoteJson.isNullOrBlank()) {
                        val merged = runCatching {
                            knowledgeRepository.mergeRemoteSnapshotJson(
                                remoteJson = remoteJson,
                                localPreferences = localPrefsBackup,
                                onRemotePreferences = { restored -> prefsRepository.applyBackupPreferences(restored) },
                            )
                        }
                        merged.getOrElse { err ->
                            bannerFlow.value = "Удалённый бэкап WebDAV повреждён или несовместим — отправка отменена, чтобы не перезаписать его (${err.localizedMessage})"
                            return@launch
                        }
                    } else {
                        0 to knowledgeRepository.exportSnapshotJson(preferences = localPrefsBackup)
                    }
                    totalMerged += mergedCount
                    when (val putRes = webDavClient.uploadSnapshotChecked(cfg, unifiedJson, expectedEtag = remote.etag)) {
                        is WebDavSyncClient.UploadOutcome.Success -> {
                            taskScheduler.refreshSrsWidget()
                            bannerFlow.value = "WebDAV синхронизирован (v9: граф, прогресс чтения и настройки). Объединено: $totalMerged"
                            return@launch
                        }
                        is WebDavSyncClient.UploadOutcome.PreconditionFailed -> {
                            if (attempt == 1) {
                                bannerFlow.value = "Обнаружено параллельное обновление WebDAV — повторное слияние..."
                                continue
                            } else {
                                bannerFlow.value = "Конфликт параллельной записи WebDAV (HTTP 412). Повторите синхронизацию через несколько секунд."
                                return@launch
                            }
                        }
                        is WebDavSyncClient.UploadOutcome.Error -> {
                            bannerFlow.value = "WebDAV отправка не удалась: ${putRes.message}"
                            return@launch
                        }
                    }
                }
            } finally {
                webDavSyncInFlight.set(false)
            }
        }
    }

    fun saveAiConfig(enabled: Boolean, endpoint: String, apiKey: String, model: String) {
        viewModelScope.launch {
            runCatching { prefsRepository.setAiConfig(enabled, endpoint, apiKey, model) }
                .onSuccess {
                    bannerFlow.value = if (enabled) "BYOK AI-сенсей сохранён и включён" else "AI-сенсей выключен (0 сетевых запросов)"
                }
                .onFailure { err ->
                    bannerFlow.value = "Ошибка шифрования ключа AI: ${err.localizedMessage}"
                }
        }
    }

    fun testAiConnection(endpoint: String, apiKey: String, model: String) {
        viewModelScope.launch(Dispatchers.IO) {
            bannerFlow.value = "Проверка AI-эндпоинта..."
            val res = aiClient.testConnection(
                AiEndpointConfig(enabled = true, baseUrl = endpoint, apiKey = apiKey, model = model)
            )
            bannerFlow.value = res.fold(
                onSuccess = { "AI подключён: $it" },
                onFailure = { "Ошибка AI: ${it.localizedMessage}" },
            )
        }
    }

    fun importYomitanZip(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            bannerFlow.value = "Импорт словаря Yomitan..."
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    yomitanImporter.importZip(stream)
                } ?: error("Не удалось открыть выбранный файл")
            }.onSuccess { res ->
                bannerFlow.value = "${res.dictName}: импортировано ${res.importedEntries} статей"
            }.onFailure { err ->
                bannerFlow.value = "Ошибка импорта: ${err.localizedMessage}"
            }
        }
    }

    fun deleteYomitanDict(dictName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.deleteImportedDict(dictName)
            bannerFlow.value = "Словарь удалён: $dictName"
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val prefs = prefsRepository.preferences.first()
                val json = knowledgeRepository.exportSnapshotJson(preferences = prefs.toBackupPreferences())
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Не удалось открыть файл для записи")
            }.onSuccess {
                bannerFlow.value = "JSON-бэкап v9 (граф, прогресс чтения и настройки) сохранён"
            }.onFailure { err ->
                bannerFlow.value = "Ошибка бэкапа: ${err.localizedMessage}"
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    var read = stream.read(buf)
                    while (read != -1) {
                        total += read
                        if (total > MAX_BACKUP_BYTES) error("Файл бэкапа превышает лимит 50 МБ")
                        out.write(buf, 0, read)
                        read = stream.read(buf)
                    }
                    out.toString(Charsets.UTF_8.name())
                } ?: error("Не удалось прочитать файл бэкапа")
                knowledgeRepository.importSnapshotJson(raw) { restoredPrefs ->
                    prefsRepository.applyBackupPreferences(restoredPrefs)
                    taskScheduler.updateSrsReminder(restoredPrefs.srsReminderEnabled, restoredPrefs.srsReminderHour)
                }
            }.onSuccess { count ->
                taskScheduler.refreshSrsWidget()
                bannerFlow.value = "Восстановлено $count записей Графа Знаний"
            }.onFailure { err ->
                bannerFlow.value = "Ошибка восстановления: ${err.localizedMessage}"
            }
        }
    }

    fun exportAnkiApkg(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            bannerFlow.value = "Экспорт колоды Anki (.apkg)..."
            runCatching {
                val cards = knowledgeRepository.getAllMinedCardsSnapshot()
                if (cards.isEmpty()) error("Нет карточек для экспорта")
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    apkgExporter.exportApkg(context, cards, out)
                } ?: error("Не удалось открыть файл для записи")
            }.onSuccess { res ->
                bannerFlow.value = "Экспортировано в .apkg: ${res.exportedCards} карт (медиафайлов: ${res.bundledMediaFiles})"
            }.onFailure { err ->
                bannerFlow.value = "Ошибка экспорта .apkg: ${err.localizedMessage}"
            }
        }
    }

    fun exportAnkiTsv(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val cards = knowledgeRepository.getAllMinedCardsSnapshot()
                if (cards.isEmpty()) error("Нет карточек для экспорта")
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    apkgExporter.exportTsv(cards, out)
                } ?: error("Не удалось открыть файл для записи")
            }.onSuccess { count ->
                bannerFlow.value = "Экспортировано в TSV (Anki): $count карт"
            }.onFailure { err ->
                bannerFlow.value = "Ошибка экспорта TSV: ${err.localizedMessage}"
            }
        }
    }

    fun checkForUpdates() {
        if (updateCheckFlow.value.first) return
        viewModelScope.launch(Dispatchers.IO) {
            updateCheckFlow.value = true to null
            val currentVersion = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull().orEmpty().ifBlank { "6.5.0" }
            val result = releaseChecker.checkLatestRelease(currentVersion)
            updateCheckFlow.value = false to result
            bannerFlow.value = when (result) {
                is ReleaseCheckResult.UpToDate -> "Установлена актуальная версия v${result.currentVersion}"
                is ReleaseCheckResult.UpdateAvailable -> "Доступно обновление Tsumugi v${result.latestVersion}"
                is ReleaseCheckResult.Error -> "Проверка обновлений: ${result.message}"
            }
        }
    }

    fun buildDiagnosticsReport(): String {
        val st = uiState.value
        val pkgInfo = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        val versionName = pkgInfo?.versionName ?: "unknown"
        val versionCode = pkgInfo?.longVersionCode ?: 0L
        return buildDiagnosticsText(
            versionName = versionName,
            versionCode = versionCode,
            androidSdk = android.os.Build.VERSION.SDK_INT,
            abi = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            dbStats = st.dbStats,
            knownWords = st.knownWordsCount,
            learningWords = st.learningWordsCount,
            totalReviews = st.totalReviews,
            isJapaneseVoiceMissing = st.isJapaneseVoiceMissing,
            isMangaOcrInstalled = st.isMangaOcrInstalled,
            bundledCourseAudioCount = st.bundledCourseAudioCount,
            reminderEnabled = st.prefs.srsReminderEnabled,
            reminderHour = st.prefs.srsReminderHour,
        )
    }

    fun clearBanner() {
        bannerFlow.value = null
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    companion object {
        private const val MAX_BACKUP_BYTES = 50L * 1024 * 1024

        internal fun buildDiagnosticsText(
            versionName: String,
            versionCode: Long,
            androidSdk: Int,
            abi: String,
            dbStats: CoreDbStats,
            knownWords: Int,
            learningWords: Int,
            totalReviews: Int,
            isJapaneseVoiceMissing: Boolean,
            isMangaOcrInstalled: Boolean,
            bundledCourseAudioCount: Int,
            reminderEnabled: Boolean,
            reminderHour: Int,
        ): String = buildString {
            appendLine("Tsumugi Diagnostics (no private data)")
            appendLine("App: v$versionName (code=$versionCode)")
            appendLine("Android API: $androidSdk · ABI: $abi")
            appendLine("Core DB: mode=${dbStats.buildMode}, lexemes=${dbStats.lexemeCount}, kanji=${dbStats.kanjiCount}, grammar=${dbStats.grammarCount}, texts=${dbStats.starterTextCount}")
            appendLine("Graph: known=$knownWords, learning=$learningWords, reviews=$totalReviews")
            appendLine("Audio: bundled=$bundledCourseAudioCount, jpTtsMissing=$isJapaneseVoiceMissing")
            appendLine("Manga-OCR: installed=$isMangaOcrInstalled")
            appendLine("SRS Reminder: enabled=$reminderEnabled (${"%02d:00".format(reminderHour)})")
        }.trim()
    }
}
