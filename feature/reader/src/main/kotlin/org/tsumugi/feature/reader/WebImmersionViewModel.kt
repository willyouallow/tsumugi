package org.tsumugi.feature.reader

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AddCard
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PitchAccentDiagram
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.DictionaryHit
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import org.tsumugi.core.model.TextToken
import org.tsumugi.core.nlp.KanaUtils
import org.tsumugi.core.nlp.KuromojiMorphologicalEngine
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

data class RawYoutubeCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

data class YoutubeCaptionLine(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val tokens: List<TextToken>,
)

data class YoutubeLookupState(
    val surface: String,
    val sentence: String,
    val hits: List<DictionaryHit>,
    val minedKeys: Set<String> = emptySet(),
)

data class WebImmersionUiState(
    val isFetchingCaptions: Boolean = false,
    val captionTitle: String = "",
    val captionLang: String = "",
    val captionLines: List<YoutubeCaptionLine> = emptyList(),
    val showCaptionsSheet: Boolean = false,
    val lookup: YoutubeLookupState? = null,
    val statusMap: Map<String, KnowledgeStatus> = emptyMap(),
    val snackbar: String? = null,
)

internal data class JsYoutubePayload(
    val title: String,
    val videoId: String,
    val trackUrl: String,
    val trackLang: String,
    val hasJapaneseTrack: Boolean,
    val domCaptions: String,
    val url: String,
)

@HiltViewModel
class WebImmersionViewModel @Inject constructor(
    private val knowledgeRepository: KnowledgeGraphRepository,
    private val dictionaryRepository: CoreDictionaryRepository,
    private val prefsRepository: UserPreferencesRepository,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val tokenizer = KuromojiMorphologicalEngine.shared
    private val sessionStartedAtMs = System.currentTimeMillis()
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sessionChars = 0
    private var sessionMediaId = "web_immersion"
    private val _uiState = MutableStateFlow(WebImmersionUiState())
    val uiState: StateFlow<WebImmersionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            knowledgeRepository.lexemeStatusMap.collect { statusMap ->
                _uiState.update { cur ->
                    val updatedLines = if (cur.captionLines.isEmpty()) {
                        cur.captionLines
                    } else {
                        cur.captionLines.map { line ->
                            line.copy(
                                tokens = line.tokens.map { tok ->
                                    if (tok.isContentWord) {
                                        tok.copy(status = statusMap[tok.resolvedKnowledgeKey] ?: KnowledgeStatus.NEW)
                                    } else {
                                        tok
                                    }
                                }
                            )
                        }
                    }
                    cur.copy(
                        statusMap = statusMap,
                        captionLines = updatedLines,
                    )
                }
            }
        }
    }

    fun onWebPageVisited(url: String) {
        val host = runCatching { URL(url).host.orEmpty() }.getOrDefault("")
        if (host.isNotBlank()) {
            sessionMediaId = "web:$host"
        }
    }

    suspend fun saveExtractedArticle(title: String, body: String): MediaItem = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "Веб-статья" }.take(80)
        val cleanBody = body
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.length >= 2 }
            .joinToString("\n\n")
            .take(30_000)
        val estimatedLevel = estimateWebJlptLevel(cleanBody)
        val item = MediaItem(
            id = "web_${UUID.randomUUID()}",
            kind = MediaKind.WEB,
            titleJp = cleanTitle,
            titleRu = "Веб-иммерсия",
            titleEn = "Web Immersion",
            author = "Web / YouTube",
            levelHint = estimatedLevel,
            content = cleanBody,
            createdAtMs = System.currentTimeMillis(),
        )
        knowledgeRepository.upsertMediaItem(item)
        item
    }

    private fun estimateWebJlptLevel(text: String): String {
        val sample = text.take(1_500)
        if (sample.isBlank()) return "N4"
        val tokens = tokenizer.tokenize(
            text = sample,
            lookupExact = { dictionaryRepository.lookupExactSync(it) },
            knowledgeLookup = { KnowledgeStatus.NEW },
            lookupWithReading = { expr, reading -> dictionaryRepository.lookupExactWithReadingSync(expr, reading) },
        )
        val jlptCounts = IntArray(6)
        var classified = 0
        for (tok in tokens) {
            if (!tok.isContentWord) continue
            val lex = dictionaryRepository.lookupExactWithReadingSync(tok.baseForm, tok.reading.orEmpty())
                ?: dictionaryRepository.lookupExactSync(tok.baseForm)
                ?: continue
            if (lex.jlpt in 1..5) {
                jlptCounts[lex.jlpt]++
                classified++
            }
        }
        if (classified >= 10) {
            val n1n2Share = (jlptCounts[1] + jlptCounts[2]).toFloat() / classified
            val n3DownShare = (jlptCounts[1] + jlptCounts[2] + jlptCounts[3]).toFloat() / classified
            val n4DownShare = (classified - jlptCounts[5]).toFloat() / classified
            return when {
                n1n2Share >= 0.28f -> "N1"
                n1n2Share >= 0.14f -> "N2"
                n3DownShare >= 0.25f -> "N3"
                n4DownShare >= 0.24f -> "N4"
                else -> "N5"
            }
        }
        val jpChars = sample.count { KanaUtils.isJapaneseChar(it) }.coerceAtLeast(1)
        val kanjiChars = sample.count { KanaUtils.isKanji(it) }
        val kanjiRatio = kanjiChars.toFloat() / jpChars
        return when {
            kanjiRatio < 0.12f -> "N5"
            kanjiRatio < 0.22f -> "N4"
            kanjiRatio < 0.32f -> "N3"
            kanjiRatio < 0.42f -> "N2"
            else -> "N1"
        }
    }

    fun fetchYoutubeCaptions(
        rawJsJson: String?,
        cookieHeader: String?,
        userAgent: String?,
    ) {
        val payload = parseJsYoutubePayload(rawJsJson)
        if (payload == null) {
            _uiState.update { it.copy(snackbar = "Откройте видео на YouTube с японскими субтитрами [CC].") }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isFetchingCaptions = true) }
            try {
                val ua = userAgent?.takeIf { it.isNotBlank() }
                    ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

                var resolvedUrl = if (payload.hasJapaneseTrack && payload.trackUrl.isNotBlank()) {
                    payload.trackUrl
                } else {
                    ""
                }
                var resolvedLang = payload.trackLang
                var resolvedTitle = payload.title

                // Fallback: on m.youtube.com SPA navigation, window.ytInitialPlayerResponse may lag behind location.href.
                var watchNetworkError: IOException? = null
                if (resolvedUrl.isBlank() && payload.videoId.isNotBlank()) {
                    try {
                        val watchResult = fetchTrackFromWatchPage(payload.videoId, cookieHeader, ua)
                        if (watchResult != null) {
                            resolvedUrl = watchResult.first
                            resolvedLang = watchResult.second
                            if (watchResult.third.isNotBlank()) resolvedTitle = watchResult.third
                        }
                    } catch (e: IOException) {
                        watchNetworkError = e
                    }
                }

                val cues: List<RawYoutubeCue> = when {
                    resolvedUrl.isNotBlank() -> fetchAndParseCaptionTrack(resolvedUrl, cookieHeader, ua)
                    payload.domCaptions.isNotBlank() && KanaUtils.containsJapanese(payload.domCaptions) -> {
                        payload.domCaptions
                            .lines()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .mapIndexed { idx, line ->
                                RawYoutubeCue(startMs = idx * 3_000L, endMs = (idx + 1) * 3_000L, text = line)
                            }
                    }
                    watchNetworkError != null -> throw watchNetworkError
                    else -> emptyList()
                }

                if (cues.isEmpty()) {
                    val msg = if (payload.videoId.isBlank() && !payload.url.contains("youtu", ignoreCase = true)) {
                        "Откройте видео на YouTube (например, через вкладку YouTube JP), затем нажмите «YouTube титры»."
                    } else {
                        "У этого видео нет японских субтитров [ja]. Выберите видео с японскими субтитрами [CC]."
                    }
                    _uiState.update { it.copy(isFetchingCaptions = false, snackbar = msg) }
                    return@launch
                }

                val statusSnapshot = _uiState.value.statusMap
                val tokenizedLines = cues.mapIndexed { idx, cue ->
                    val tokens = tokenizer.tokenize(
                        text = cue.text,
                        lookupExact = { dictionaryRepository.lookupExactSync(it) },
                        knowledgeLookup = { statusSnapshot[it] ?: KnowledgeStatus.NEW },
                        lookupWithReading = { expr, reading -> dictionaryRepository.lookupExactWithReadingSync(expr, reading) },
                    )
                    YoutubeCaptionLine(
                        index = idx,
                        startMs = cue.startMs,
                        endMs = cue.endMs,
                        text = cue.text,
                        tokens = tokens,
                    )
                }

                sessionChars += tokenizedLines.sumOf { it.text.length }
                if (payload.videoId.isNotBlank()) {
                    sessionMediaId = "youtube:${payload.videoId}"
                }

                _uiState.update { cur ->
                    val latest = cur.statusMap
                    cur.copy(
                        isFetchingCaptions = false,
                        captionTitle = resolvedTitle.ifBlank { "YouTube JP" },
                        captionLang = resolvedLang.ifBlank { "ja" },
                        captionLines = tokenizedLines.map { line ->
                            line.copy(
                                tokens = line.tokens.map { tok ->
                                    if (tok.isContentWord) {
                                        tok.copy(status = latest[tok.resolvedKnowledgeKey] ?: KnowledgeStatus.NEW)
                                    } else {
                                        tok
                                    }
                                }
                            )
                        },
                        showCaptionsSheet = true,
                        lookup = null,
                    )
                }
            } catch (e: IOException) {
                _uiState.update {
                    it.copy(
                        isFetchingCaptions = false,
                        snackbar = "Ошибка сети при загрузке субтитров YouTube: ${e.message ?: "проверьте подключение"}",
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isFetchingCaptions = false,
                        snackbar = "Не удалось разобрать субтитры YouTube: ${e.localizedMessage ?: "ошибка"}",
                    )
                }
            }
        }
    }

    fun onCaptionTokenTapped(token: TextToken, sentence: String) {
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
                    lookup = YoutubeLookupState(
                        surface = token.surface,
                        sentence = sentence,
                        hits = merged.values.take(6),
                    ),
                )
            }
        }
    }

    fun markStatus(lexeme: Lexeme, status: KnowledgeStatus) {
        viewModelScope.launch(Dispatchers.IO) {
            knowledgeRepository.markLexemeStatus(lexeme, status)
        }
    }

    fun mineWordToFsrs(lexeme: Lexeme, sentence: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val bottomUpKanji = prefsRepository.preferences.first().jpdbBottomUpKanji
            knowledgeRepository.mineCardToFsrs(
                lexeme = lexeme,
                sentenceJp = sentence,
                mediaId = "youtube_web",
                bottomUpKanji = bottomUpKanji,
            )
            _uiState.update { cur ->
                cur.copy(
                    lookup = cur.lookup?.copy(minedKeys = cur.lookup.minedKeys + lexeme.knowledgeKey),
                    snackbar = "${lexeme.expression} → FSRS",
                )
            }
        }
    }

    fun dismissLookup() {
        _uiState.update { it.copy(lookup = null) }
    }

    fun dismissCaptionsSheet() {
        _uiState.update { it.copy(showCaptionsSheet = false, lookup = null) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbar = null) }
    }

    private fun isTrustedYoutubeUrl(rawUrl: String): Boolean {
        val uri = runCatching { android.net.Uri.parse(rawUrl) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtu.be" ||
            host == "googlevideo.com" ||
            host.endsWith(".googlevideo.com")
    }

    private fun fetchTrackFromWatchPage(
        videoId: String,
        cookieHeader: String?,
        userAgent: String,
    ): Triple<String, String, String>? {
        if (!Regex("^[A-Za-z0-9_-]{11}$").matches(videoId)) return null
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val html = httpGetText(watchUrl, cookieHeader, userAgent)
        val tracksJson = extractJsonArrayAfterMarker(html, "\"captionTracks\":") ?: return null
        val arr = runCatching { JSONArray(tracksJson) }.getOrNull() ?: return null

        var manualJa: Pair<String, String>? = null
        var asrJa: Pair<String, String>? = null
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val lang = obj.optString("languageCode", "")
            val baseUrl = obj.optString("baseUrl", "")
            if (baseUrl.isBlank() || !lang.lowercase(Locale.ROOT).startsWith("ja")) continue
            val kind = obj.optString("kind", "")
            if (kind != "asr" && manualJa == null) {
                manualJa = baseUrl to lang
            } else if (asrJa == null) {
                asrJa = baseUrl to lang
            }
        }
        val chosen = manualJa ?: asrJa ?: return null
        val titleMatch = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(html)
        val title = titleMatch?.groupValues?.get(1)
            ?.let { decodeHtmlEntities(it).removeSuffix(" - YouTube").trim() }
            .orEmpty()
        return Triple(chosen.first, chosen.second, title)
    }

    private fun fetchAndParseCaptionTrack(
        trackUrl: String,
        cookieHeader: String?,
        userAgent: String,
    ): List<RawYoutubeCue> {
        val normalizedUrl = if (trackUrl.startsWith("//")) "https:$trackUrl" else trackUrl
        if (!isTrustedYoutubeUrl(normalizedUrl)) {
            throw IOException("Blocked untrusted caption track host")
        }
        val candidates = buildList {
            // Try JSON3 first (cleanest segment timing & UTF-8 text), then default TimedText XML.
            if (!normalizedUrl.contains("fmt=")) {
                val sep = if (normalizedUrl.contains("?")) "&" else "?"
                add("${normalizedUrl}${sep}fmt=json3")
            }
            add(normalizedUrl)
        }

        var lastError: IOException? = null
        for (url in candidates) {
            try {
                val body = httpGetText(url, cookieHeader, userAgent)
                val parsed = parseYoutubeCaptionPayload(body)
                if (parsed.isNotEmpty()) return parsed
            } catch (e: IOException) {
                lastError = e
            }
        }
        if (lastError != null) throw lastError
        return emptyList()
    }

    private fun isYoutubeCookieHost(rawUrl: String): Boolean {
        val host = runCatching { android.net.Uri.parse(rawUrl).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return false
        return host == "youtube.com" || host.endsWith(".youtube.com")
    }

    private fun httpGetText(urlString: String, cookieHeader: String?, userAgent: String): String {
        if (!isTrustedYoutubeUrl(urlString)) {
            throw IOException("Blocked untrusted URL")
        }
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept-Language", "ja,en-US;q=0.8,en;q=0.6")
            if (!cookieHeader.isNullOrBlank() && isYoutubeCookieHost(urlString)) {
                setRequestProperty("Cookie", cookieHeader)
            }
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code")
            }
            val maxChars = 4 * 1024 * 1024
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(8192)
                while (true) {
                    val n = reader.read(buf)
                    if (n <= 0) break
                    if (sb.length + n > maxChars) {
                        throw IOException("Response exceeds 4 MB safety limit")
                    }
                    sb.append(buf, 0, n)
                }
                sb.toString()
            }
        } finally {
            conn.disconnect()
        }
    }

    override fun onCleared() {
        audioEngine.stop()
        val elapsedMs = System.currentTimeMillis() - sessionStartedAtMs
        if (elapsedMs >= 15_000L) {
            sessionScope.launch {
                knowledgeRepository.recordReadingSession(sessionMediaId, sessionChars, elapsedMs)
            }
        }
        super.onCleared()
    }
}


internal fun unquoteJsJson(raw: String?): Pair<String, String>? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return runCatching {
        val unquoted = JSONTokener(raw).nextValue().toString()
        val obj = JSONObject(unquoted)
        obj.optString("title", "") to obj.optString("text", "")
    }.getOrNull()
}

internal fun parseJsYoutubePayload(raw: String?): JsYoutubePayload? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return runCatching {
        val unquoted = JSONTokener(raw).nextValue().toString()
        val obj = JSONObject(unquoted)
        JsYoutubePayload(
            title = obj.optString("title", ""),
            videoId = obj.optString("videoId", ""),
            trackUrl = obj.optString("trackUrl", ""),
            trackLang = obj.optString("trackLang", ""),
            hasJapaneseTrack = obj.optBoolean("hasJapaneseTrack", false),
            domCaptions = obj.optString("domCaptions", ""),
            url = obj.optString("url", ""),
        )
    }.getOrNull()
}

internal fun parseYoutubeCaptionPayload(body: String): List<RawYoutubeCue> {
    val trimmed = body.trim()
    if (trimmed.isEmpty()) return emptyList()

    // 1. JSON3 format (`fmt=json3`)
    if (trimmed.startsWith("{")) {
        val jsonCues = runCatching {
            val root = JSONObject(trimmed)
            val events = root.optJSONArray("events") ?: return@runCatching emptyList()
            val out = mutableListOf<RawYoutubeCue>()
            for (i in 0 until events.length()) {
                val ev = events.optJSONObject(i) ?: continue
                val segs = ev.optJSONArray("segs") ?: continue
                val sb = StringBuilder()
                for (j in 0 until segs.length()) {
                    val seg = segs.optJSONObject(j) ?: continue
                    sb.append(seg.optString("utf8", ""))
                }
                val clean = normalizeCaptionText(decodeHtmlEntities(sb.toString()))
                if (clean.isEmpty()) continue
                val startMs = ev.optLong("tStartMs", 0L).coerceAtLeast(0L)
                val durMs = ev.optLong("dDurationMs", 2500L).coerceAtLeast(200L)
                if (out.lastOrNull()?.text != clean) {
                    out.add(RawYoutubeCue(startMs = startMs, endMs = startMs + durMs, text = clean))
                }
            }
            out
        }.getOrDefault(emptyList())
        if (jsonCues.isNotEmpty()) return jsonCues
    }

    // 2. Classic TimedText XML: <text start="1.23" dur="4.56">...</text>
    val xmlTextRegex = Regex("""<text\b([^>]*)>(.*?)</text>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    val xmlCues = mutableListOf<RawYoutubeCue>()
    for (m in xmlTextRegex.findAll(trimmed)) {
        val attrs = m.groupValues[1]
        val inner = m.groupValues[2].replace(Regex("<[^>]+>"), "")
        val clean = normalizeCaptionText(decodeHtmlEntities(inner))
        if (clean.isEmpty()) continue
        val startSec = extractXmlAttr(attrs, "start")?.toDoubleOrNull() ?: 0.0
        val durSec = extractXmlAttr(attrs, "dur")?.toDoubleOrNull() ?: 2.5
        val startMs = (startSec * 1000.0).toLong().coerceAtLeast(0L)
        val endMs = startMs + (durSec * 1000.0).toLong().coerceAtLeast(200L)
        if (xmlCues.lastOrNull()?.text != clean) {
            xmlCues.add(RawYoutubeCue(startMs = startMs, endMs = endMs, text = clean))
        }
    }
    if (xmlCues.isNotEmpty()) return xmlCues

    // 3. TimedText XML format 3: <p t="1230" d="4560"><s>...</s></p>
    val pRegex = Regex("""<p\b([^>]*)>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    for (m in pRegex.findAll(trimmed)) {
        val attrs = m.groupValues[1]
        val inner = m.groupValues[2].replace(Regex("<[^>]+>"), "")
        val clean = normalizeCaptionText(decodeHtmlEntities(inner))
        if (clean.isEmpty()) continue
        val startMs = extractXmlAttr(attrs, "t")?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val durMs = extractXmlAttr(attrs, "d")?.toLongOrNull()?.coerceAtLeast(200L) ?: 2500L
        if (xmlCues.lastOrNull()?.text != clean) {
            xmlCues.add(RawYoutubeCue(startMs = startMs, endMs = startMs + durMs, text = clean))
        }
    }
    return xmlCues
}

private fun extractXmlAttr(attrs: String, name: String): String? {
    val m = Regex("""\b$name\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(attrs)
    return m?.groupValues?.get(1)
}

private fun normalizeCaptionText(raw: String): String =
    raw.replace('\r', ' ')
        .replace('\n', ' ')
        .replace(Regex("\\s{2,}"), " ")
        .trim()

internal fun decodeHtmlEntities(raw: String): String {
    var current = raw
    repeat(2) {
        val prev = current
        current = Regex("&#x([0-9a-fA-F]+);").replace(current) { m ->
            val cp = m.groupValues[1].toIntOrNull(16)
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
        }
        current = Regex("&#(\\d+);").replace(current) { m ->
            val cp = m.groupValues[1].toIntOrNull()
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
        }
        current = current
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
        if (current == prev) return current
    }
    return current
}

private fun extractJsonArrayAfterMarker(source: String, marker: String): String? {
    val idx = source.indexOf(marker)
    if (idx < 0) return null
    val start = source.indexOf('[', idx + marker.length)
    if (start < 0) return null
    var depth = 0
    var inString = false
    var escaped = false
    for (i in start until source.length) {
        val ch = source[i]
        if (inString) {
            if (escaped) {
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == '"') {
                inString = false
            }
        } else {
            when (ch) {
                '"' -> inString = true
                '[' -> depth += 1
                ']' -> {
                    depth -= 1
                    if (depth == 0) return source.substring(start, i + 1)
                }
            }
        }
    }
    return null
}

internal fun formatCaptionTimestamp(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.ROOT, "%02d:%02d", mins, secs)
}
