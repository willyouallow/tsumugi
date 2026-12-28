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

/**
 * Migaku / jidoujisho inspired built-in Japanese Web & YouTube Immersion Browser.
 * Lets the user browse NHK Easy, Syosetsu web novels, JP Wikipedia, or YouTube Japan,
 * extract full articles into Tsumugi's Kuromoji reader, or fetch real YouTube `captionTracks[].baseUrl`
 * Japanese TimedText/JSON3 subtitles for live Kuromoji tokenization, dictionary lookup & FSRS-5 mining.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebImmersionScreen(
    onBack: () -> Unit,
    onOpenExtractedMedia: (MediaItem) -> Unit,
    viewModel: WebImmersionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantics = LocalTsumugiColors.current
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)

    val presets = remember {
        listOf(
            "NHK Easy" to "https://www3.nhk.or.jp/news/easy/",
            "Syosetsu" to "https://yomou.syosetu.com/",
            "JP Wiki" to "https://ja.m.wikipedia.org/",
            "YouTube JP" to "https://m.youtube.com/results?search_query=%E6%97%A5%E6%9C%AC%E8%AA%9E+%E3%83%9D%E3%83%83%E3%83%89%E3%82%AD%E3%83%A3%E3%82%B9%E3%83%88",
        )
    }
    var urlInput by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(presets.first().second) }
    var pageTitle by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Веб / YouTube Иммерсия") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.snackbar) {
        state.snackbar?.let { msg ->
            snackbar.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = canGoBack) {
        webViewRef?.goBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewRef = null
        }
    }

    fun navigateTo(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val full = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        urlInput = full
        webViewRef?.loadUrl(full)
    }

    fun seekVideoTo(startMs: Long) {
        val sec = startMs / 1000.0
        webViewRef?.evaluateJavascript(
            "(function(){ var v = document.querySelector('video'); if (v) { v.currentTime = $sec; v.play(); } })();",
            null,
        )
    }

    fun extractPageToKuromojiReader() {
        val wv = webViewRef ?: return
        val js = """
            (function() {
              var src = document.querySelector('.p-novel__body') || document.querySelector('#novel_honbun') || document.querySelector('#js-article-body') || document.querySelector('article') || document.querySelector('main') || document.body;
              var clone = src ? src.cloneNode(true) : document.body.cloneNode(true);
              clone.querySelectorAll('rt, rp, script, style, noscript, nav, aside').forEach(function(n) { n.remove(); });
              var txt = clone.innerText || clone.textContent || '';
              return JSON.stringify({ title: document.title || '', text: txt.slice(0, 28000) });
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { rawJson ->
            scope.launch {
                val decoded = unquoteJsJson(rawJson)
                if (decoded == null || decoded.second.length < 30) {
                    snackbar.showSnackbar("На этой странице не найден японский текст (откройте статью или главу).")
                } else {
                    val saved = viewModel.saveExtractedArticle(decoded.first, decoded.second)
                    onOpenExtractedMedia(saved)
                }
            }
        }
    }

    fun extractYoutubeCaptions() {
        val wv = webViewRef ?: return
        val currentUrl = wv.url ?: urlInput
        val parsedHost = runCatching { android.net.Uri.parse(currentUrl).host?.lowercase() }.getOrNull().orEmpty()
        val isYoutube = parsedHost == "youtube.com" || parsedHost.endsWith(".youtube.com") || parsedHost == "youtu.be"
        if (!isYoutube) {
            scope.launch { snackbar.showSnackbar("Откройте видео на YouTube, чтобы загрузить японские субтитры.") }
            return
        }
        val cookieHeader = runCatching { CookieManager.getInstance().getCookie(currentUrl) }.getOrNull()
        val ua = runCatching { wv.settings.userAgentString }.getOrNull()
        val js = """
            (function() {
              try {
                var href = window.location.href || '';
                var vid = '';
                try {
                  var u = new URL(href);
                  vid = u.searchParams.get('v') || '';
                  if (!vid) {
                    var m = u.pathname.match(/\/(?:shorts|live|embed)\/([A-Za-z0-9_-]{11})/);
                    if (m) vid = m[1];
                  }
                } catch (e) {}
                var pr = window.ytInitialPlayerResponse;
                var prVid = (pr && pr.videoDetails && pr.videoDetails.videoId) ? pr.videoDetails.videoId : '';
                var tracks = (pr && (!vid || !prVid || prVid === vid) && pr.captions && pr.captions.playerCaptionsTracklistRenderer && pr.captions.playerCaptionsTracklistRenderer.captionTracks) || [];
                var jaTracks = tracks.filter(function(t) { return (t.languageCode || '').toLowerCase().indexOf('ja') === 0; });
                var bestJa = jaTracks.find(function(t) { return t.kind !== 'asr'; }) || jaTracks[0] || null;
                var segs = Array.from(document.querySelectorAll('.ytp-caption-segment')).map(function(e){ return e.innerText || e.textContent || ''; }).filter(Boolean).join('\n');
                return JSON.stringify({
                  title: (pr && pr.videoDetails && pr.videoDetails.title) || document.title || 'YouTube JP',
                  videoId: vid || prVid || '',
                  trackUrl: bestJa ? (bestJa.baseUrl || '') : '',
                  trackLang: bestJa ? (bestJa.languageCode || 'ja') : '',
                  hasJapaneseTrack: !!bestJa,
                  domCaptions: segs,
                  url: href
                });
              } catch (e) {
                return JSON.stringify({
                  title: document.title || 'YouTube JP',
                  videoId: '',
                  trackUrl: '',
                  trackLang: '',
                  hasJapaneseTrack: false,
                  domCaptions: '',
                  url: window.location.href || ''
                });
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { rawJson ->
            viewModel.fetchYoutubeCaptions(rawJson, cookieHeader, ua)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Назад")
                    }
                },
                title = {
                    Text(pageTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                },
                actions = {
                    IconButton(onClick = { extractPageToKuromojiReader() }) {
                        Icon(Icons.Outlined.AutoStories, contentDescription = "Открыть в ридере Kuromoji")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Public, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text("https://...") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { navigateTo(urlInput) }),
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                presets.forEach { (label, url) ->
                    FilterChip(
                        selected = urlInput.startsWith(url.take(24)),
                        onClick = { navigateTo(url) },
                        label = { Text(label) },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { extractPageToKuromojiReader() },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.AutoStories, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("В Kuromoji-читалку")
                }
                OutlinedButton(
                    enabled = !state.isFetchingCaptions,
                    onClick = { extractYoutubeCaptions() },
                    modifier = Modifier.weight(1f),
                ) {
                    if (state.isFetchingCaptions) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Загрузка...")
                    } else {
                        Icon(Icons.Outlined.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("YouTube титры")
                    }
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowContentAccess = false
                        settings.allowFileAccess = false
                        settings.mediaPlaybackRequiresUserGesture = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: android.webkit.WebResourceRequest?,
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase()
                                return scheme != "http" && scheme != "https"
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) {
                                    urlInput = url
                                    viewModel.onWebPageVisited(url)
                                }
                                pageTitle = view?.title?.ifBlank { "Веб / YouTube" } ?: "Веб / YouTube"
                                canGoBack = view?.canGoBack() == true
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                if (!url.isNullOrBlank()) urlInput = url
                                canGoBack = view?.canGoBack() == true
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }
                        }
                        loadUrl(urlInput)
                        webViewRef = this
                    }
                },
            )
        }
    }

    if (state.showCaptionsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissCaptionsSheet,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.captionTitle.ifBlank { "YouTube титры" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                        )
                        Text(
                            text = "${state.captionLines.size} строк · [${state.captionLang}] · Нажмите на слово для словаря",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                val joined = state.captionLines.joinToString("\n\n") { it.text }
                                val saved = viewModel.saveExtractedArticle(state.captionTitle, joined)
                                viewModel.dismissCaptionsSheet()
                                onOpenExtractedMedia(saved)
                            }
                        },
                    ) {
                        Icon(Icons.Outlined.AutoStories, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isRu) "В читалку" else "Reader")
                    }
                }

                // Inline Dictionary Lookup & + FSRS Card when user taps a word in the captions
                val lookup = state.lookup
                if (lookup != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = lookup.surface, style = MaterialTheme.typography.titleLarge)
                                    IconButton(
                                        onClick = { viewModel.audioEngine.speak(lookup.surface) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Speak")
                                    }
                                }
                                IconButton(
                                    onClick = viewModel::dismissLookup,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Close lookup")
                                }
                            }
                            if (lookup.hits.isEmpty()) {
                                Text(
                                    text = if (isRu) "Совпадений в словаре не найдено." else "No dictionary matches.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                lookup.hits.take(2).forEachIndexed { idx, hit ->
                                    if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                    val lex = hit.lexeme
                                    val status = state.statusMap[lex.knowledgeKey] ?: KnowledgeStatus.NEW
                                    val isMined = lex.knowledgeKey in lookup.minedKeys
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${lex.expression} [${lex.reading}]",
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                            Text(
                                                text = if (isRu) lex.glossRu.ifBlank { lex.glossEn } else lex.glossEn,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 3,
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            if (lex.jlpt > 0) HankoBadge(text = "N${lex.jlpt}")
                                            if (lex.pitchPattern.isNotBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                PitchAccentDiagram(reading = lex.reading, pitchPattern = lex.pitchPattern)
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Button(
                                            onClick = { viewModel.mineWordToFsrs(lex, lookup.sentence) },
                                            modifier = Modifier.weight(1.2f),
                                        ) {
                                            Icon(
                                                if (isMined) Icons.Outlined.CheckCircle else Icons.Outlined.AddCard,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                when {
                                                    isMined && isRu -> "В FSRS ✓"
                                                    isMined -> "In FSRS ✓"
                                                    else -> "+ FSRS"
                                                }
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val next = if (status == KnowledgeStatus.KNOWN) KnowledgeStatus.NEW else KnowledgeStatus.KNOWN
                                                viewModel.markStatus(lex, next)
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                Icons.Outlined.CheckCircle,
                                                contentDescription = null,
                                                tint = if (status == KnowledgeStatus.KNOWN) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                when {
                                                    status == KnowledgeStatus.KNOWN && isRu -> "Знаю ✓"
                                                    status == KnowledgeStatus.KNOWN -> "Known ✓"
                                                    isRu -> "Знаю"
                                                    else -> "Known"
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.captionLines, key = { it.index }) { line ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.clickable { seekVideoTo(line.startMs) },
                                    ) {
                                        Text(
                                            text = formatCaptionTimestamp(line.startMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { viewModel.audioEngine.speak(line.text) }
                                            .padding(4.dp),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Outlined.VolumeUp,
                                            contentDescription = "Speak line",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    line.tokens.forEach { tok ->
                                        val liveStatus = if (tok.isContentWord) {
                                            state.statusMap[tok.resolvedKnowledgeKey] ?: tok.status
                                        } else {
                                            KnowledgeStatus.IGNORED
                                        }
                                        val txtColor = when {
                                            !tok.isContentWord -> MaterialTheme.colorScheme.onSurfaceVariant
                                            liveStatus == KnowledgeStatus.KNOWN -> semantics.knownMoss
                                            liveStatus == KnowledgeStatus.LEARNING -> semantics.learningIndigo
                                            liveStatus == KnowledgeStatus.IGNORED || liveStatus == KnowledgeStatus.SUSPENDED ->
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                        val bgColor = when {
                                            !tok.isContentWord -> Color.Transparent
                                            liveStatus == KnowledgeStatus.KNOWN -> semantics.knownMoss.copy(alpha = 0.14f)
                                            liveStatus == KnowledgeStatus.LEARNING -> semantics.learningIndigo.copy(alpha = 0.16f)
                                            liveStatus == KnowledgeStatus.NEW -> semantics.unknownVermilion.copy(alpha = 0.09f)
                                            else -> Color.Transparent
                                        }
                                        Text(
                                            text = tok.surface,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = txtColor,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(bgColor)
                                                .clickable(enabled = tok.isContentWord) {
                                                    viewModel.onCaptionTokenTapped(tok, line.text)
                                                }
                                                .padding(
                                                    horizontal = if (tok.isContentWord) 3.dp else 1.dp,
                                                    vertical = 1.dp,
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

