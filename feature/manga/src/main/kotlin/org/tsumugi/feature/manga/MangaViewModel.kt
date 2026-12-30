package org.tsumugi.feature.manga

import androidx.compose.runtime.Stable

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.DictionaryHit
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.MangaBubble
import org.tsumugi.core.model.MediaKind
import org.tsumugi.core.model.MokuroPage
import org.tsumugi.core.model.TextToken
import org.tsumugi.core.nlp.KuromojiMorphologicalEngine
import org.tsumugi.core.ocr.MangaOcrEngine
import java.io.File
import java.util.zip.ZipFile
import javax.inject.Inject

private data class NormalizedCropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

@Stable
data class MangaUiState(
    val title: String = "",
    val totalPages: Int = 0,
    val currentPage: Int = 0,
    val pageBitmap: Bitmap? = null,
    val mokuroPage: MokuroPage? = null,
    val showBubblesOverlay: Boolean = true,
    val isOcrCropMode: Boolean = false,
    val isRunningOcr: Boolean = false,
    val isOcrModelInstalled: Boolean = false,
    val ocrHint: String? = null,
    val statusMap: Map<String, KnowledgeStatus> = emptyMap(),
    val lookupText: String = "",
    val lookupTokens: List<TextToken> = emptyList(),
    val selectedTokenSurface: String? = null,
    val lookupHits: List<DictionaryHit> = emptyList(),
    val minedKeys: Set<String> = emptySet(),
    val hasBubbleCrop: Boolean = false,
    val showLookupSheet: Boolean = false,
    val snackbar: String? = null,
    val error: String? = null,
)

@HiltViewModel
class MangaViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val dictionaryRepository: CoreDictionaryRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val mangaOcrEngine: MangaOcrEngine,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val mediaId: String = checkNotNull(savedStateHandle["mediaId"])
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val tokenizer = KuromojiMorphologicalEngine.shared
    private val sessionStartedAtMs = System.currentTimeMillis()
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val visitedPages: MutableSet<Int> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val countedMokuroPages: MutableSet<Int> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val recognizedCharsCount = java.util.concurrent.atomic.AtomicInteger(0)

    private val _uiState = MutableStateFlow(MangaUiState(isOcrModelInstalled = mangaOcrEngine.isModelInstalled()))
    val uiState: StateFlow<MangaUiState> = _uiState.asStateFlow()

    private val archiveLock = Any()
    private var isPdfMode = false
    private var cachedZipFile: File? = null
    private var cachedPdfFile: File? = null
    private var openZip: ZipFile? = null
    private var openPdfPfd: ParcelFileDescriptor? = null
    private var openPdfRenderer: PdfRenderer? = null
    private var pageEntryNames: List<String> = emptyList()
    private var pdfPageCount = 0
    private var mokuroPages: Map<Int, MokuroPage> = emptyMap()

    @Volatile
    private var activeCropRect: NormalizedCropRect? = null

    @Volatile
    private var activeCropPage: Int = -1

    init {
        loadManga()
        viewModelScope.launch {
            knowledgeRepository.lexemeStatusMap.collect { statusMap ->
                _uiState.update { cur ->
                    val refreshedTokens = cur.lookupTokens.map { tok ->
                        if (tok.isContentWord) {
                            tok.copy(status = statusMap[tok.resolvedKnowledgeKey] ?: KnowledgeStatus.NEW)
                        } else {
                            tok
                        }
                    }
                    cur.copy(
                        statusMap = statusMap,
                        lookupTokens = refreshedTokens,
                    )
                }
            }
        }
    }

    private fun closeArchiveHandles() {
        synchronized(archiveLock) {
            runCatching { openZip?.close() }
            openZip = null
            runCatching { openPdfRenderer?.close() }
            openPdfRenderer = null
            runCatching { openPdfPfd?.close() }
            openPdfPfd = null
        }
    }

    private fun pruneMangaCache(cacheDir: File, activeFileName: String) {
        pruneMangaCacheDir(cacheDir, activeFileName, MAX_MANGA_CACHE_BYTES, MAX_MANGA_CACHE_FILES)
    }

    private fun loadManga() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val item = knowledgeRepository.getMediaItem(mediaId) ?: error("Манга не найдена в библиотеке")
                prefsRepository.setLastOpenedMediaId(item.id)
                val uriStr = item.fileUri ?: error("Отсутствует путь к архиву манги")
                val cacheDir = File(context.cacheDir, "manga_cache").apply { mkdirs() }

                closeArchiveHandles()
                isPdfMode = item.kind == MediaKind.MANGA_PDF || uriStr.lowercase().endsWith(".pdf")

                if (isPdfMode) {
                    val localPdf = File(cacheDir, "$mediaId.pdf")
                    if (!localPdf.exists() || localPdf.length() == 0L) {
                        val partFile = File(cacheDir, "$mediaId.pdf.part")
                        try {
                            context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { input ->
                                copyStreamBounded(input, partFile, MAX_MANGA_ARCHIVE_BYTES, "PDF превышает лимит 512 МБ")
                            } ?: error("Не удалось открыть PDF-файл")
                            if (!partFile.renameTo(localPdf)) {
                                partFile.copyTo(localPdf, overwrite = true)
                                partFile.delete()
                            }
                        } catch (e: Throwable) {
                            partFile.delete()
                            throw e
                        }
                    }
                    localPdf.setLastModified(System.currentTimeMillis())
                    pruneMangaCache(cacheDir, localPdf.name)
                    cachedPdfFile = localPdf
                    synchronized(archiveLock) {
                        val pfd = ParcelFileDescriptor.open(localPdf, ParcelFileDescriptor.MODE_READ_ONLY)
                        val renderer = try {
                            PdfRenderer(pfd)
                        } catch (t: Throwable) {
                            runCatching { pfd.close() }
                            throw t
                        }
                        openPdfPfd = pfd
                        openPdfRenderer = renderer
                        pdfPageCount = renderer.pageCount
                    }
                    val startPage = item.progressPosition.coerceIn(0, (pdfPageCount - 1).coerceAtLeast(0))
                    _uiState.update {
                        it.copy(
                            title = item.titleJp,
                            totalPages = pdfPageCount,
                            currentPage = startPage,
                            isOcrModelInstalled = mangaOcrEngine.isModelInstalled(),
                        )
                    }
                    renderPage(startPage)
                } else {
                    val localZip = File(cacheDir, "$mediaId.cbz")
                    if (!localZip.exists() || localZip.length() == 0L) {
                        val partFile = File(cacheDir, "$mediaId.cbz.part")
                        try {
                            context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { input ->
                                copyStreamBounded(input, partFile, MAX_MANGA_ARCHIVE_BYTES, "Архив манги превышает лимит 512 МБ")
                            } ?: error("Не удалось открыть файл манги")
                            if (!partFile.renameTo(localZip)) {
                                partFile.copyTo(localZip, overwrite = true)
                                partFile.delete()
                            }
                        } catch (e: Throwable) {
                            partFile.delete()
                            throw e
                        }
                    }
                    localZip.setLastModified(System.currentTimeMillis())
                    pruneMangaCache(cacheDir, localZip.name)
                    cachedZipFile = localZip

                    synchronized(archiveLock) {
                        val zip = ZipFile(localZip)
                        openZip = zip
                        val entries = zip.entries().toList()
                        pageEntryNames = entries
                            .filter { !it.isDirectory && isImageName(it.name) }
                            .map { it.name }
                            .sortedWith(compareBy { naturalSortKey(it) })

                        entries.firstOrNull { it.name.endsWith(".mokuro", ignoreCase = true) }?.let { mkEntry ->
                            val raw = readTextBounded(
                                zip.getInputStream(mkEntry),
                                MAX_MOKURO_BYTES,
                                "Файл разметки .mokuro превышает лимит 16 МБ",
                            )
                            mokuroPages = parseMokuroJson(raw)
                        }
                    }

                    val startPage = item.progressPosition.coerceIn(0, (pageEntryNames.size - 1).coerceAtLeast(0))
                    _uiState.update {
                        it.copy(
                            title = item.titleJp,
                            totalPages = pageEntryNames.size,
                            currentPage = startPage,
                            isOcrModelInstalled = mangaOcrEngine.isModelInstalled(),
                        )
                    }
                    renderPage(startPage)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(error = err.localizedMessage ?: "Не удалось загрузить мангу") }
            }
        }
    }

    fun attachMokuroSidecar(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.let { stream ->
                    readTextBounded(stream, MAX_MOKURO_BYTES, "Файл .mokuro превышает лимит 16 МБ")
                } ?: return@runCatching
                mokuroPages = parseMokuroJson(raw)
                val cur = _uiState.value.currentPage
                _uiState.update { it.copy(mokuroPage = mokuroPages[cur]) }
            }.onFailure { err ->
                _uiState.update { it.copy(error = err.localizedMessage ?: "Не удалось прочитать .mokuro") }
            }
        }
    }

    private fun copyStreamBounded(
        input: java.io.InputStream,
        dest: File,
        maxBytes: Long,
        limitMessage: String,
    ) {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        dest.outputStream().use { out ->
            var read = input.read(buf)
            while (read != -1) {
                total += read
                if (total > maxBytes) error(limitMessage)
                out.write(buf, 0, read)
                read = input.read(buf)
            }
        }
    }

    private fun readTextBounded(
        input: java.io.InputStream,
        maxBytes: Long,
        limitMessage: String,
    ): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        input.use { stream ->
            var read = stream.read(buf)
            while (read != -1) {
                total += read
                if (total > maxBytes) error(limitMessage)
                out.write(buf, 0, read)
                read = stream.read(buf)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private var renderJob: kotlinx.coroutines.Job? = null

    fun goToPage(index: Int) {
        val total = if (isPdfMode) pdfPageCount else pageEntryNames.size
        val clamped = index.coerceIn(0, (total - 1).coerceAtLeast(0))
        if (clamped == _uiState.value.currentPage && _uiState.value.pageBitmap != null) return
        activeCropRect = null
        activeCropPage = -1
        renderJob?.cancel()
        renderJob = viewModelScope.launch(Dispatchers.IO) {
            renderPage(clamped)
            knowledgeRepository.updateMediaProgress(mediaId, clamped)
        }
    }

    fun toggleBubblesOverlay() {
        _uiState.update { it.copy(showBubblesOverlay = !it.showBubblesOverlay) }
    }

    fun toggleOcrCropMode() {
        val installed = mangaOcrEngine.isModelInstalled()
        _uiState.update {
            it.copy(
                isOcrCropMode = !it.isOcrCropMode,
                isOcrModelInstalled = installed,
                ocrHint = if (!installed) "Установите модель Manga-OCR INT8 в разделе «Граф → Каталог ресурсов»" else null,
            )
        }
    }

    /** Runs real offline ONNX Manga-OCR on a normalized crop box (`0f..1f`) of the current manga/PDF page! */
    fun recognizeCropRegion(normLeft: Float, normTop: Float, normRight: Float, normBottom: Float) {
        val stateSnap = _uiState.value
        val bmp = stateSnap.pageBitmap ?: return
        val cropPage = stateSnap.currentPage
        val nl = normLeft.coerceIn(0f, 1f)
        val nt = normTop.coerceIn(0f, 1f)
        val nr = normRight.coerceIn(0f, 1f)
        val nb = normBottom.coerceIn(0f, 1f)
        val x0 = (nl * bmp.width).toInt()
        val y0 = (nt * bmp.height).toInt()
        val x1 = (nr * bmp.width).toInt()
        val y1 = (nb * bmp.height).toInt()
        val w = (x1 - x0).coerceAtLeast(16).coerceAtMost(bmp.width - x0)
        val h = (y1 - y0).coerceAtLeast(16).coerceAtMost(bmp.height - y0)
        if (w < 16 || h < 16) return

        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isRunningOcr = true, ocrHint = null) }
            val crop = Bitmap.createBitmap(bmp, x0, y0, w, h)
            val result = try {
                mangaOcrEngine.recognize(crop)
            } finally {
                crop.recycle()
            }

            when (result) {
                is MangaOcrEngine.OcrResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isRunningOcr = false,
                            isOcrCropMode = false,
                            ocrHint = "OCR (${result.elapsedMs} мс): ${result.text}",
                        )
                    }
                    if (result.text.isNotBlank()) {
                        recognizedCharsCount.addAndGet(result.text.length)
                        activeCropRect = NormalizedCropRect(nl, nt, nr, nb)
                        activeCropPage = cropPage
                        lookupBubbleOrQuery(result.text, preserveCrop = true)
                    }
                }
                MangaOcrEngine.OcrResult.ModelNotInstalled -> {
                    _uiState.update {
                        it.copy(
                            isRunningOcr = false,
                            ocrHint = "Скачайте модель Manga-OCR INT8 в «Граф → Каталог ресурсов» (1 нажатие)",
                        )
                    }
                }
                is MangaOcrEngine.OcrResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isRunningOcr = false,
                            ocrHint = "Ошибка OCR: ${result.message}",
                        )
                    }
                }
            }
        }
    }

    /** Opens a Mokuro speech bubble and preserves its normalized bounding box for JPEG image mining. */
    fun lookupMokuroBubble(bubble: MangaBubble, page: MokuroPage) {
        val w = page.imgWidth.coerceAtLeast(1).toFloat()
        val h = page.imgHeight.coerceAtLeast(1).toFloat()
        activeCropRect = NormalizedCropRect(
            left = (bubble.xmin / w).coerceIn(0f, 1f),
            top = (bubble.ymin / h).coerceIn(0f, 1f),
            right = (bubble.xmax / w).coerceIn(0f, 1f),
            bottom = (bubble.ymax / h).coerceIn(0f, 1f),
        )
        activeCropPage = _uiState.value.currentPage
        lookupBubbleOrQuery(bubble.text, preserveCrop = true)
    }

    fun lookupBubbleOrQuery(text: String, preserveCrop: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!preserveCrop) {
            activeCropRect = null
            activeCropPage = -1
        }
        viewModelScope.launch(Dispatchers.IO) {
            val statusSnapshot = _uiState.value.statusMap
            val tokens = tokenizer.tokenize(
                text = clean,
                lookupExact = { dictionaryRepository.lookupExactSync(it) },
                knowledgeLookup = { statusSnapshot[it] ?: KnowledgeStatus.NEW },
                lookupWithReading = { expr, reading -> dictionaryRepository.lookupExactWithReadingSync(expr, reading) },
            )
            val merged = LinkedHashMap<String, DictionaryHit>()
            dictionaryRepository.search(clean, limit = 10).forEach { hit ->
                merged.putIfAbsent("${hit.lexeme.knowledgeKey}::${hit.lexeme.sourceDict}", hit)
            }
            // Multi-word OCR/Mokuro speech bubbles rarely match as one dictionary entry: merge Kuromoji content lemmas.
            if (merged.size < 6 && clean.length >= 2) {
                for (tok in tokens) {
                    if (!tok.isContentWord) continue
                    val q = tok.baseForm.ifBlank { tok.surface }
                    dictionaryRepository.lookupExactWithReadingSync(q, tok.reading.orEmpty())?.let { lex ->
                        merged.putIfAbsent("${lex.knowledgeKey}::${lex.sourceDict}", DictionaryHit(lex))
                    } ?: dictionaryRepository.search(q, limit = 2).forEach { hit ->
                        merged.putIfAbsent("${hit.lexeme.knowledgeKey}::${hit.lexeme.sourceDict}", hit)
                    }
                    if (merged.size >= 15) break
                }
            }
            _uiState.update { cur ->
                val latestStatus = cur.statusMap
                cur.copy(
                    lookupText = clean,
                    lookupTokens = tokens.map { tok ->
                        if (tok.isContentWord) {
                            tok.copy(status = latestStatus[tok.resolvedKnowledgeKey] ?: KnowledgeStatus.NEW)
                        } else {
                            tok
                        }
                    },
                    selectedTokenSurface = null,
                    lookupHits = merged.values.take(15),
                    minedKeys = emptySet(),
                    hasBubbleCrop = activeCropRect != null && activeCropPage == cur.currentPage,
                    showLookupSheet = true,
                )
            }
        }
    }

    /** Focuses dictionary hits on a single tapped Kuromoji token while preserving the full bubble context & crop. */
    fun selectBubbleToken(token: TextToken) {
        if (!token.isContentWord) return
        viewModelScope.launch(Dispatchers.IO) {
            val query = token.baseForm.ifBlank { token.surface }
            val merged = LinkedHashMap<String, DictionaryHit>()
            if (!token.reading.isNullOrBlank()) {
                dictionaryRepository.lookupExactWithReadingSync(query, token.reading.orEmpty())?.let { lex ->
                    merged.putIfAbsent("${lex.knowledgeKey}::${lex.sourceDict}", DictionaryHit(lex))
                }
            }
            dictionaryRepository.search(query, limit = 8).forEach { hit ->
                merged.putIfAbsent("${hit.lexeme.knowledgeKey}::${hit.lexeme.sourceDict}", hit)
            }
            if (merged.isEmpty() && query != token.surface) {
                dictionaryRepository.search(token.surface, limit = 8).forEach { hit ->
                    merged.putIfAbsent("${hit.lexeme.knowledgeKey}::${hit.lexeme.sourceDict}", hit)
                }
            }
            _uiState.update {
                it.copy(
                    selectedTokenSurface = token.surface,
                    lookupHits = merged.values.take(10),
                )
            }
        }
    }

    fun dismissLookup() {
        _uiState.update { it.copy(showLookupSheet = false) }
    }

    fun markStatus(lexeme: Lexeme, status: KnowledgeStatus) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.markLexemeStatus(lexeme, status)
        }
    }

    fun mineWord(lexeme: Lexeme, sentence: String) {
        val stateSnap = _uiState.value
        val cropRect = activeCropRect
        val cropPage = activeCropPage
        val bmp = if (cropRect != null && cropPage == stateSnap.currentPage) stateSnap.pageBitmap else null

        viewModelScope.launch(Dispatchers.IO) {
            val imagePath = if (bmp != null && cropRect != null) {
                saveBubbleCropToDisk(bmp, cropRect)
            } else {
                null
            }
            val bottomUpKanji = prefsRepository.preferences.first().jpdbBottomUpKanji
            knowledgeRepository.mineCardToFsrs(
                lexeme = lexeme,
                sentenceJp = sentence,
                mediaId = mediaId,
                imagePath = imagePath,
                bottomUpKanji = bottomUpKanji,
            )
            val suffix = if (imagePath != null) " (бабл сохранён)" else ""
            _uiState.update { cur ->
                cur.copy(
                    minedKeys = cur.minedKeys + lexeme.knowledgeKey,
                    snackbar = "${lexeme.expression} → FSRS$suffix",
                )
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbar = null) }
    }

    private fun saveBubbleCropToDisk(pageBitmap: Bitmap, rect: NormalizedCropRect): String? = runCatching {
        if (pageBitmap.isRecycled || pageBitmap.width <= 0 || pageBitmap.height <= 0) return@runCatching null
        // Add a small 2% breathing margin around speech bubbles so borders remain legible on the FSRS card.
        val pad = 0.02f
        val nl = (rect.left - pad).coerceIn(0f, 1f)
        val nt = (rect.top - pad).coerceIn(0f, 1f)
        val nr = (rect.right + pad).coerceIn(0f, 1f)
        val nb = (rect.bottom + pad).coerceIn(0f, 1f)

        val x0 = (nl * pageBitmap.width).toInt().coerceIn(0, (pageBitmap.width - 1).coerceAtLeast(0))
        val y0 = (nt * pageBitmap.height).toInt().coerceIn(0, (pageBitmap.height - 1).coerceAtLeast(0))
        val x1 = (nr * pageBitmap.width).toInt().coerceIn(x0 + 1, pageBitmap.width)
        val y1 = (nb * pageBitmap.height).toInt().coerceIn(y0 + 1, pageBitmap.height)
        val w = (x1 - x0).coerceAtLeast(1)
        val h = (y1 - y0).coerceAtLeast(1)

        val rawCrop = Bitmap.createBitmap(pageBitmap, x0, y0, w, h)
        var scaled: Bitmap? = null
        try {
            val maxDim = 720
            scaled = if (rawCrop.width > maxDim || rawCrop.height > maxDim) {
                val ratio = maxDim.toFloat() / maxOf(rawCrop.width, rawCrop.height).toFloat()
                Bitmap.createScaledBitmap(
                    rawCrop,
                    (rawCrop.width * ratio).toInt().coerceAtLeast(1),
                    (rawCrop.height * ratio).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                rawCrop
            }
            val dir = File(context.filesDir, "mined_media").apply { mkdirs() }
            val outFile = File(dir, "manga_${System.currentTimeMillis()}.jpg")
            outFile.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            outFile.absolutePath
        } finally {
            if (scaled != null && scaled !== rawCrop) scaled.recycle()
            rawCrop.recycle()
        }
    }.getOrNull()

    private fun renderPage(index: Int) {
        val bmp = if (isPdfMode) {
            val pdfFile = cachedPdfFile ?: return
            runCatching {
                synchronized(archiveLock) {
                    val renderer = openPdfRenderer ?: run {
                        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        val r = try {
                            PdfRenderer(pfd)
                        } catch (t: Throwable) {
                            runCatching { pfd.close() }
                            throw t
                        }
                        openPdfPfd = pfd
                        openPdfRenderer = r
                        r
                    }
                    if (index !in 0 until renderer.pageCount) return@synchronized null
                    renderer.openPage(index).use { page ->
                        val rawW = page.width.coerceAtLeast(1)
                        val rawH = page.height.coerceAtLeast(1)
                        val scaleW = 1440f / rawW
                        val scaleH = 2600f / rawH
                        val scale = minOf(scaleW, scaleH).coerceIn(0.4f, 2.2f)
                        val targetW = (rawW * scale).toInt().coerceAtLeast(1)
                        val targetH = (rawH * scale).toInt().coerceAtLeast(1)
                        val outBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        outBmp.eraseColor(Color.WHITE)
                        page.render(outBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        outBmp
                    }
                }
            }.getOrNull()
        } else {
            val zipFile = cachedZipFile ?: return
            val entryName = pageEntryNames.getOrNull(index) ?: return
            runCatching {
                synchronized(archiveLock) {
                    val zip = openZip ?: ZipFile(zipFile).also { openZip = it }
                    val entry = zip.getEntry(entryName) ?: return@synchronized null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    zip.getInputStream(entry).use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    val maxDim = 1600
                    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                        sample *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    zip.getInputStream(entry).use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                }
            }.getOrNull()
        }
        visitedPages.add(index)
        mokuroPages[index]?.let { mk ->
            if (countedMokuroPages.add(index)) {
                recognizedCharsCount.addAndGet(mk.blocks.sumOf { it.text.length })
            }
        }
        _uiState.update {
            it.copy(
                currentPage = index,
                pageBitmap = bmp,
                mokuroPage = mokuroPages[index],
                hasBubbleCrop = false,
            )
        }
    }

    override fun onCleared() {
        audioEngine.stop()
        val elapsedMs = System.currentTimeMillis() - sessionStartedAtMs
        val visitedCount = visitedPages.size
        val charsSnapshot = recognizedCharsCount.get()
        sessionScope.launch {
            try {
                closeArchiveHandles()
                if (elapsedMs >= 10_000L && visitedCount > 0) {
                    val estimatedChars = maxOf(charsSnapshot, visitedCount * 45)
                    knowledgeRepository.recordReadingSession(mediaId, estimatedChars, elapsedMs)
                }
            } finally {
                sessionScope.cancel()
            }
        }
        super.onCleared()
    }

    private fun parseMokuroJson(raw: String): Map<Int, MokuroPage> = parseMokuroJsonPure(raw, json)

    private fun isImageName(name: String): Boolean = isMangaImageName(name)

    private fun naturalSortKey(s: String): String = naturalMangaSortKey(s)

    companion object {
        private const val MAX_MANGA_ARCHIVE_BYTES = 512L * 1024 * 1024
        private const val MAX_MANGA_CACHE_BYTES = 512L * 1024 * 1024
        private const val MAX_MANGA_CACHE_FILES = 5
        private const val MAX_MOKURO_BYTES = 16L * 1024 * 1024
    }
}

internal fun parseMokuroJsonPure(
    raw: String,
    json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
): Map<Int, MokuroPage> {
    val out = HashMap<Int, MokuroPage>()
    runCatching {
        val root = json.parseToJsonElement(raw).jsonObject
        val pages = root["pages"]?.jsonArray ?: return out
        pages.forEachIndexed { idx, pEl ->
            val pObj = pEl.jsonObject
            val w = pObj["img_width"]?.jsonPrimitive?.intOrNull ?: 1000
            val h = pObj["img_height"]?.jsonPrimitive?.intOrNull ?: 1400
            val blocks = pObj["blocks"]?.jsonArray?.mapNotNull { bEl ->
                val bObj = bEl.jsonObject
                val box = bObj["box"]?.jsonArray ?: return@mapNotNull null
                if (box.size < 4) return@mapNotNull null
                val lines = bObj["lines"]?.jsonArray
                    ?.map { it.jsonPrimitive.content }
                    ?.joinToString("")
                    .orEmpty()
                if (lines.isBlank()) return@mapNotNull null
                MangaBubble(
                    xmin = box[0].jsonPrimitive.intOrNull ?: 0,
                    ymin = box[1].jsonPrimitive.intOrNull ?: 0,
                    xmax = box[2].jsonPrimitive.intOrNull ?: 0,
                    ymax = box[3].jsonPrimitive.intOrNull ?: 0,
                    text = lines,
                )
            }.orEmpty()
            out[idx] = MokuroPage(imgWidth = w, imgHeight = h, blocks = blocks)
        }
    }
    return out
}

internal fun isMangaImageName(name: String): Boolean {
    val lower = name.lowercase()
    return (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) &&
        !name.startsWith("__MACOSX")
}

internal fun naturalMangaSortKey(s: String): String =
    s.replace(Regex("\\d+")) { it.value.padStart(8, '0') }

internal fun pruneMangaCacheDir(
    cacheDir: File,
    activeFileName: String,
    maxBytes: Long,
    maxFiles: Int,
): Int {
    val files = cacheDir.listFiles()
        ?.filter { it.isFile && it.name != activeFileName && !it.name.endsWith(".part") }
        ?.sortedBy { it.lastModified() }
        ?: return 0
    var totalBytes = cacheDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    var remainingCount = files.size + if (File(cacheDir, activeFileName).isFile) 1 else 0
    var deleted = 0
    for (old in files) {
        if (totalBytes <= maxBytes && remainingCount <= maxFiles) break
        val sz = old.length()
        if (old.delete()) {
            totalBytes -= sz
            remainingCount -= 1
            deleted += 1
        }
    }
    return deleted
}
