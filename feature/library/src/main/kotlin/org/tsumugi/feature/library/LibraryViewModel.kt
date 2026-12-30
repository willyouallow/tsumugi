package org.tsumugi.feature.library

import androidx.compose.runtime.Immutable

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.tsumugi.core.ai.AiEndpointConfig
import org.tsumugi.core.ai.AiSenseiClient
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.BookCoverage
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import org.tsumugi.core.nlp.KuromojiMorphologicalEngine
import org.tsumugi.core.sync.NhkEasyNewsClient
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.inject.Inject

enum class LibraryFilter {
    ALL,
    MY_BOOKS,
    COURSE,
    AOZORA,
    NEWS,
    MANGA,
    VIDEO,
}

data class PreStudyCandidate(
    val lexeme: Lexeme,
    val occurrencesInText: Int,
    val textsInLibraryCount: Int,
)

@Immutable
data class PreStudyPreviewState(
    val item: MediaItem,
    val isLoading: Boolean = true,
    val totalContentTokens: Int = 0,
    val knownContentTokens: Int = 0,
    val candidates: List<PreStudyCandidate> = emptyList(),
    val selectedKeys: Set<String> = emptySet(),
    val markedKnownKeys: Set<String> = emptySet(),
) {
    private val effectiveKnownTokens: Int
        get() {
            val newlyKnown = candidates
                .filter { it.lexeme.knowledgeKey in markedKnownKeys }
                .sumOf { it.occurrencesInText }
            return knownContentTokens + newlyKnown
        }

    val currentPercent: Float
        get() = if (totalContentTokens <= 0) 0f else (effectiveKnownTokens * 100f / totalContentTokens).coerceIn(0f, 100f)

    val projectedPercent: Float
        get() {
            if (totalContentTokens <= 0) return 0f
            val selectedGain = candidates
                .filter { it.lexeme.knowledgeKey in selectedKeys && it.lexeme.knowledgeKey !in markedKnownKeys }
                .sumOf { it.occurrencesInText }
            return ((effectiveKnownTokens + selectedGain) * 100f / totalContentTokens).coerceIn(0f, 100f)
        }

    val deltaPercent: Float
        get() = (projectedPercent - currentPercent).coerceAtLeast(0f)
}

@Immutable
data class LibraryCardUi(
    val item: MediaItem,
    val coverage: BookCoverage,
)

@Immutable
data class LibraryUiState(
    val cards: List<LibraryCardUi> = emptyList(),
    val sweetSpotPicks: List<SweetSpotPick> = emptyList(),
    val continueCard: LibraryCardUi? = null,
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val aiEnabled: Boolean = false,
    val isGeneratingStory: Boolean = false,
    val isLoading: Boolean = true,
    val statusMessage: String? = null,
    val preStudyPreview: PreStudyPreviewState? = null,
)

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dictionaryRepository: CoreDictionaryRepository,
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val aiClient: AiSenseiClient,
    private val nhkNewsClient: NhkEasyNewsClient,
) : ViewModel() {

    private val tokenizer = KuromojiMorphologicalEngine.shared
    private val coverageCache = LibraryCoverageCache()
    private val selectedFilter = MutableStateFlow(LibraryFilter.ALL)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val isGeneratingStory = MutableStateFlow(false)
    private val preStudyPreviewFlow = MutableStateFlow<PreStudyPreviewState?>(null)
    private var preStudyJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var preStudyGen: Long = 0L

    init {
        viewModelScope.launch {
            ensureStarterTextsSeeded()
        }
    }

    // Per-text Kuromoji tokenization is cached in LibraryCoverageCache, so lexemeStatusMap updates
    // recompute coverage in pure RAM (<1 ms) and mapLatest cancels any superseded pass immediately.
    private val enrichedCardsFlow: kotlinx.coroutines.flow.Flow<List<LibraryCardUi>> = combine(
        knowledgeRepository.mediaItems,
        knowledgeRepository.lexemeStatusMap,
    ) { items, statusMap -> items to statusMap }
        .debounce(250L)
        .let { debounced ->
            kotlinx.coroutines.flow.channelFlow {
                debounced.collectLatest { (items, statusMap) ->
                    val levelOrder = mapOf("N5" to 1, "N4" to 2, "N3" to 3, "N2" to 4, "N1" to 5)
                    fun categoryRank(item: MediaItem): Int = when {
                        !item.isStarter && !item.id.startsWith("news_offline_") && item.kind != MediaKind.NEWS -> 0
                        item.kind == MediaKind.STARTER && !item.id.startsWith("aozora_") -> 1
                        item.kind == MediaKind.NEWS -> 2
                        else -> 3
                    }
                    send(
                        items.map { item ->
                            val coverage = if (item.kind == MediaKind.MANGA_CBZ || item.kind == MediaKind.MANGA_PDF || item.content.isBlank()) {
                                BookCoverage(0, 0, 0, 0, 0f, 0)
                            } else {
                                coverageCache.analyze(
                                    mediaId = item.id,
                                    content = item.content,
                                    tokenizer = tokenizer,
                                    lookupExact = { dictionaryRepository.lookupExactSync(it) },
                                    lookupWithReading = { expr, reading -> dictionaryRepository.lookupExactWithReadingSync(expr, reading) },
                                    statusMap = statusMap,
                                )
                            }
                            LibraryCardUi(item = item, coverage = coverage)
                        }.sortedWith(
                            compareBy<LibraryCardUi> { categoryRank(it.item) }
                                .thenBy { levelOrder[it.item.levelHint] ?: 99 }
                                .thenByDescending { it.item.createdAtMs }
                        )
                    )
                }
            }
        }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<LibraryUiState> = combine(
        enrichedCardsFlow,
        prefsRepository.preferences,
        selectedFilter,
        combine(statusMessage, isGeneratingStory) { m, g -> m to g },
        preStudyPreviewFlow,
    ) { sortedEnriched, prefs, filter, (msg, generating), preview ->
        val filtered = when (filter) {
            LibraryFilter.ALL -> sortedEnriched
            LibraryFilter.MY_BOOKS -> sortedEnriched.filter {
                !it.item.isStarter && !it.item.id.startsWith("news_offline_")
            }
            LibraryFilter.COURSE -> sortedEnriched.filter {
                !it.item.id.startsWith("aozora_") &&
                    it.item.kind in setOf(MediaKind.STARTER, MediaKind.EPUB, MediaKind.TXT, MediaKind.CLIPBOARD, MediaKind.SHARE, MediaKind.AI_STORY, MediaKind.WEB)
            }
            LibraryFilter.AOZORA -> sortedEnriched.filter { it.item.id.startsWith("aozora_") }
            LibraryFilter.NEWS -> sortedEnriched.filter { it.item.kind == MediaKind.NEWS }
            LibraryFilter.MANGA -> sortedEnriched.filter { it.item.kind == MediaKind.MANGA_CBZ || it.item.kind == MediaKind.MANGA_PDF }
            LibraryFilter.VIDEO -> sortedEnriched.filter { it.item.kind == MediaKind.VIDEO }
        }

        val continueItem = prefs.lastOpenedMediaId?.let { lastId ->
            sortedEnriched.firstOrNull { it.item.id == lastId }
        }
        val sweetSpotCandidates = sortedEnriched.filter { it.item.id != continueItem?.item?.id }
        val hasRealCoverage = sweetSpotCandidates.any {
            it.coverage.knownUniqueLexemes > 0
        }
        val showSweetSpot = filter == LibraryFilter.ALL || filter == LibraryFilter.COURSE
        val sweetSpot = if (hasRealCoverage && showSweetSpot) {
            LibraryIPlusOneRanker.pickSweetSpot(sweetSpotCandidates, maxItems = 5)
        } else {
            emptyList()
        }
        val hiddenIds = buildSet {
            if (filter == LibraryFilter.ALL && continueItem != null) add(continueItem.item.id)
            sweetSpot.forEach { add(it.card.item.id) }
        }
        val displayCards = if (hiddenIds.isEmpty()) filtered else filtered.filter { it.item.id !in hiddenIds }

        LibraryUiState(
            cards = displayCards,
            sweetSpotPicks = sweetSpot,
            continueCard = if (filter == LibraryFilter.ALL) continueItem else null,
            selectedFilter = filter,
            aiEnabled = prefs.aiEnabled && prefs.aiEndpointUrl.isNotBlank(),
            isGeneratingStory = generating,
            isLoading = false,
            statusMessage = msg,
            preStudyPreview = preview,
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    private suspend fun ensureStarterTextsSeeded() = withContext(Dispatchers.IO) {
        dictionaryRepository.ensureInitialized()
        val starters = dictionaryRepository.loadStarterTexts()
        for (starter in starters) {
            knowledgeRepository.refreshStarter(starter)
        }
        // Seed 6 offline Easy-Japanese news articles (NHK Easy format) so News tab works 100% offline
        for (article in nhkNewsClient.builtInOfflineNews()) {
            if (knowledgeRepository.getMediaItem(article.id) == null) {
                knowledgeRepository.upsertMediaItem(article)
            }
        }
    }

    fun selectFilter(filter: LibraryFilter) {
        selectedFilter.value = filter
    }

    /** Opens a jpdb-style Pre-Study Preview sheet with live comprehension gain (+X%) and cross-library frequency. */
    fun openPreStudyPreview(item: MediaItem) {
        preStudyJob?.cancel()
        val myGen = ++preStudyGen
        preStudyPreviewFlow.value = PreStudyPreviewState(item = item, isLoading = true)
        preStudyJob = viewModelScope.launch(Dispatchers.IO) {
            val statusMap = knowledgeRepository.lexemeStatusMap.first()
            val allMedia = knowledgeRepository.mediaItems.first()
            val chapters = knowledgeRepository.getBookChapters(item.id)
            val textSample = (chapters.getOrNull(item.currentChapterIndex)?.content ?: item.content).take(6000)
            val tokens = tokenizer.tokenize(
                text = textSample,
                lookupExact = { dictionaryRepository.lookupExactSync(it) },
                knowledgeLookup = { statusMap[it] ?: KnowledgeStatus.NEW },
                lookupWithReading = { expr, reading -> dictionaryRepository.lookupExactWithReadingSync(expr, reading) },
            )
            var totalContent = 0
            var knownContent = 0
            val freqMap = LinkedHashMap<String, Pair<Lexeme, Int>>()
            for (tok in tokens) {
                if (!tok.isContentWord) continue
                totalContent++
                if (tok.status == KnowledgeStatus.KNOWN || tok.status == KnowledgeStatus.IGNORED) {
                    knownContent++
                    continue
                }
                if (tok.status == KnowledgeStatus.LEARNING || tok.status == KnowledgeStatus.SUSPENDED) {
                    continue
                }
                val lex = dictionaryRepository.lookupExactWithReadingSync(tok.baseForm, tok.reading.orEmpty())
                    ?: dictionaryRepository.lookupExactSync(tok.baseForm)
                    ?: continue
                val prev = freqMap[lex.knowledgeKey]?.second ?: 0
                freqMap[lex.knowledgeKey] = lex to (prev + 1)
            }
            val otherTexts = allMedia
                .filter { it.id != item.id && it.content.isNotBlank() }
                .map { it.content.take(4000) }
            val topCandidates = freqMap.values
                .sortedWith(compareByDescending<Pair<Lexeme, Int>> { it.second }.thenBy { it.first.freqRank })
                .take(10)
                .map { (lex, count) ->
                    val crossCount = if (lex.expression.length >= 2) {
                        1 + otherTexts.count { txt -> lex.expression in txt }
                    } else {
                        1
                    }
                    PreStudyCandidate(
                        lexeme = lex,
                        occurrencesInText = count,
                        textsInLibraryCount = crossCount,
                    )
                }
            if (preStudyGen != myGen) return@launch
            preStudyPreviewFlow.value = PreStudyPreviewState(
                item = item,
                isLoading = false,
                totalContentTokens = totalContent,
                knownContentTokens = knownContent,
                candidates = topCandidates,
                selectedKeys = topCandidates.map { it.lexeme.knowledgeKey }.toSet(),
            )
        }
    }

    fun togglePreStudySelection(knowledgeKey: String) {
        val cur = preStudyPreviewFlow.value ?: return
        if (knowledgeKey in cur.markedKnownKeys) return
        val next = if (knowledgeKey in cur.selectedKeys) cur.selectedKeys - knowledgeKey else cur.selectedKeys + knowledgeKey
        preStudyPreviewFlow.value = cur.copy(selectedKeys = next)
    }

    fun markPreStudyCandidateKnown(lexeme: Lexeme) {
        val cur = preStudyPreviewFlow.value ?: return
        val key = lexeme.knowledgeKey
        preStudyPreviewFlow.value = cur.copy(
            selectedKeys = cur.selectedKeys - key,
            markedKnownKeys = cur.markedKnownKeys + key,
        )
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.markLexemeStatus(lexeme, KnowledgeStatus.KNOWN)
        }
    }

    fun confirmPreStudySelection(isRu: Boolean) {
        val cur = preStudyPreviewFlow.value ?: return
        val chosen = cur.candidates.filter { it.lexeme.knowledgeKey in cur.selectedKeys }.map { it.lexeme }
        val beforePct = kotlin.math.round(cur.currentPercent).toInt()
        val afterPct = kotlin.math.round(cur.projectedPercent).toInt()
        preStudyGen++
        preStudyJob?.cancel()
        preStudyJob = null
        preStudyPreviewFlow.value = null
        if (chosen.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepository.preferences.first()
            val added = knowledgeRepository.queueLexemesBatch(
                lexemes = chosen,
                mediaId = cur.item.id,
                bottomUpKanji = prefs.jpdbBottomUpKanji,
            )
            statusMessage.value = if (isRu) {
                "Добавлено $added слов из «${cur.item.titleJp}» в FSRS ($beforePct% → $afterPct%)"
            } else {
                "Queued $added words from '${cur.item.titleJp}' into FSRS ($beforePct% → $afterPct%)"
            }
        }
    }

    fun dismissPreStudyPreview() {
        preStudyGen++
        preStudyJob?.cancel()
        preStudyJob = null
        preStudyPreviewFlow.value = null
    }

    fun generateAiStory(isRu: Boolean, onCreated: (MediaItem) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            isGeneratingStory.value = true
            val prefs = prefsRepository.preferences.first()
            val allKnowledge = knowledgeRepository.allKnowledge.first()
            val known = allKnowledge
                .filter { it.entityType == EntityType.LEXEME && it.status == KnowledgeStatus.KNOWN }
                .map { it.expression }
            val learning = allKnowledge
                .filter { it.entityType == EntityType.LEXEME && it.status == KnowledgeStatus.LEARNING }
                .map { it.expression }
            val estimatedLevel = LibraryIPlusOneRanker.estimateJlptLevel(known.size)
            val config = AiEndpointConfig(
                enabled = prefs.aiEnabled,
                baseUrl = prefs.aiEndpointUrl,
                apiKey = prefs.aiApiKey,
                model = prefs.aiModelName,
            )
            val result = aiClient.generateIPlusOneStory(
                config = config,
                knownWords = known,
                targetWords = learning,
                levelHint = estimatedLevel,
                russian = isRu,
            )
            isGeneratingStory.value = false
            result.onSuccess { (title, body) ->
                val item = MediaItem(
                    id = "ai_${UUID.randomUUID().toString().take(8)}",
                    kind = MediaKind.AI_STORY,
                    titleJp = title,
                    titleEn = "AI i+1 Story ($estimatedLevel)",
                    titleRu = "История i+1 · $estimatedLevel (AI)",
                    levelHint = estimatedLevel,
                    content = body,
                    createdAtMs = System.currentTimeMillis(),
                )
                knowledgeRepository.upsertMediaItem(item)
                withContext(Dispatchers.Main) { onCreated(item) }
            }.onFailure { err ->
                statusMessage.value = err.localizedMessage ?: "AI generation error"
            }
        }
    }

    fun importClipboardText(title: String, content: String, onImported: (MediaItem) -> Unit) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        val cleanText = if (trimmed.length > MAX_CLIPBOARD_CHARS) trimmed.take(MAX_CLIPBOARD_CHARS) else trimmed
        viewModelScope.launch(Dispatchers.IO) {
            val id = "clip_${UUID.randomUUID().toString().take(8)}"
            val resolvedTitle = title.trim().ifBlank { cleanText.lineSequence().first().take(24) }
            val (storedContent, chapterCount) = if (cleanText.length > 250_000) {
                val chunks = cleanText.chunked(30_000).mapIndexed { idx, part ->
                    org.tsumugi.core.model.BookChapter(id, idx, "Часть ${idx + 1}", part, part.length)
                }
                knowledgeRepository.saveBookChapters(id, chunks)
                cleanText.take(16_000) to chunks.size
            } else {
                cleanText to 1
            }
            val item = MediaItem(
                id = id,
                kind = MediaKind.CLIPBOARD,
                titleJp = resolvedTitle,
                titleEn = resolvedTitle,
                titleRu = resolvedTitle,
                content = storedContent,
                chapterCount = chapterCount,
                createdAtMs = System.currentTimeMillis(),
            )
            knowledgeRepository.upsertMediaItem(item)
            withContext(Dispatchers.Main) { onImported(item) }
        }
    }

    companion object {
        private const val MAX_CLIPBOARD_CHARS = 4_000_000
    }

    fun importFileUri(uri: Uri, onImported: (MediaItem) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val displayName = resolveDisplayName(uri) ?: "Imported File"
                val lower = displayName.lowercase()
                val id = "file_${UUID.randomUUID().toString().take(8)}"

                val item = when {
                    lower.endsWith(".pdf") -> {
                        val title = displayName.substringBeforeLast('.')
                        MediaItem(
                            id = id,
                            kind = MediaKind.MANGA_PDF,
                            titleJp = title,
                            titleEn = title,
                            titleRu = title,
                            levelHint = "PDF",
                            fileUri = uri.toString(),
                            createdAtMs = System.currentTimeMillis(),
                        )
                    }
                    lower.endsWith(".cbz") || lower.endsWith(".zip") -> {
                        val title = displayName.substringBeforeLast('.')
                        MediaItem(
                            id = id,
                            kind = MediaKind.MANGA_CBZ,
                            titleJp = title,
                            titleEn = title,
                            titleRu = title,
                            levelHint = "CBZ",
                            fileUri = uri.toString(),
                            createdAtMs = System.currentTimeMillis(),
                        )
                    }
                    lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".webm") || lower.endsWith(".mov") -> {
                        val title = displayName.substringBeforeLast('.')
                        MediaItem(
                            id = id,
                            kind = MediaKind.VIDEO,
                            titleJp = title,
                            titleEn = title,
                            titleRu = title,
                            levelHint = "VIDEO",
                            fileUri = uri.toString(),
                            createdAtMs = System.currentTimeMillis(),
                        )
                    }
                    lower.endsWith(".epub") -> {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val book = EpubExtractor.extractFromZip(stream, id, displayName.substringBeforeLast('.'), context.cacheDir)
                            val coverPath = book.coverBytes?.let { bytes ->
                                EpubExtractor.saveCoverToDisk(context.filesDir, id, bytes, book.coverExt)
                            }
                            knowledgeRepository.saveBookChapters(id, book.chapters)
                            MediaItem(
                                id = id,
                                kind = MediaKind.EPUB,
                                titleJp = book.title,
                                titleEn = book.title,
                                titleRu = book.title,
                                author = book.author,
                                levelHint = "EPUB",
                                // Full book text is persisted chapter-by-chapter in book_chapters; keep compact sample here to prevent CursorWindow >2MB SQLiteBlobTooBigException.
                                content = book.plainText.take(16_000),
                                fileUri = uri.toString(),
                                coverPath = coverPath,
                                chapterCount = book.chapters.size,
                                createdAtMs = System.currentTimeMillis(),
                            )
                        } ?: error("Не удалось открыть EPUB-файл")
                    }
                    else -> {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val maxTxtBytes = 16 * 1024 * 1024
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(16 * 1024)
                            var total = 0
                            while (true) {
                                val read = stream.read(buf)
                                if (read < 0) break
                                total += read
                                require(total <= maxTxtBytes) { "Текстовый файл превышает лимит 16 МБ" }
                                out.write(buf, 0, read)
                            }
                            val text = out.toString(Charsets.UTF_8.name())
                            val title = displayName.substringBeforeLast('.')
                            val cappedContent = if (text.length > 250_000) {
                                val chunks = text.chunked(30_000).mapIndexed { idx, part ->
                                    org.tsumugi.core.model.BookChapter(id, idx, "Часть ${idx + 1}", part, part.length)
                                }
                                knowledgeRepository.saveBookChapters(id, chunks)
                                text.take(16_000)
                            } else {
                                text
                            }
                            MediaItem(
                                id = id,
                                kind = MediaKind.TXT,
                                titleJp = title,
                                titleEn = title,
                                titleRu = title,
                                levelHint = "TXT",
                                content = cappedContent,
                                fileUri = uri.toString(),
                                chapterCount = if (text.length > 250_000) (text.length + 29_999) / 30_000 else 1,
                                createdAtMs = System.currentTimeMillis(),
                            )
                        } ?: error("Не удалось открыть текстовый файл")
                    }
                }

                knowledgeRepository.upsertMediaItem(item)
                withContext(Dispatchers.Main) { onImported(item) }
            }.onFailure { err ->
                statusMessage.value = err.localizedMessage ?: "Ошибка импорта"
            }
        }
    }

    fun deleteItem(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.deleteMediaItem(id)
            runCatching {
                val mangaDir = java.io.File(context.cacheDir, "manga_cache")
                java.io.File(mangaDir, "$id.cbz").delete()
                java.io.File(mangaDir, "$id.pdf").delete()
                val coversDir = java.io.File(context.filesDir, "book_covers")
                coversDir.listFiles()?.filter { it.name.startsWith("$id.") }?.forEach { it.delete() }
            }
        }
    }

    fun clearMessage() {
        statusMessage.value = null
    }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment
    }
}
