package org.tsumugi.feature.reader

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AddCard
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PitchAccentDiagram
import org.tsumugi.core.model.FuriganaMode
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.ReaderOrientation
import java.util.Locale

private class TsumugiJsBridge(
    private val onTap: (Int, String) -> Unit,
    private val onScroll: (Float) -> Unit,
) {
    @JavascriptInterface
    fun onWordTap(offset: Int, sentence: String) {
        onTap(offset, sentence)
    }

    @JavascriptInterface
    fun onScrollProgress(pct: Float) {
        onScroll(pct)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ReaderScreen(
    onBack: () -> Unit,
    onOpenKanjiPractice: (String) -> Unit = {},
    onOpenLesson: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ReaderViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.audioEngine.isSpeaking.collectAsStateWithLifecycle()
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    val snackbarHostState = remember { SnackbarHostState() }
    var showTocSheet by remember { mutableStateOf(false) }
    var showReaderSettingsSheet by remember { mutableStateOf(false) }
    var showComprehensionSheet by remember { mutableStateOf(false) }
    var dismissedFluencyHint by remember { mutableStateOf(false) }
    var fluencyElapsedSec by remember(state.fluencyMode) { mutableIntStateOf(0) }

    LaunchedEffect(state.fluencyMode) {
        if (!state.fluencyMode) return@LaunchedEffect
        fluencyElapsedSec = 0
        while (true) {
            delay(1_000L)
            fluencyElapsedSec += 1
        }
    }

    LaunchedEffect(state.snackbarEvent) {
        state.snackbarEvent?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = state.media?.titleJp ?: "紡ぎ",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                        )
                        val furiLabel = if (state.fluencyMode) {
                            if (isRu) "Беглое" else "Fluency"
                        } else {
                            when (state.prefs.furiganaMode) {
                                FuriganaMode.SMART_ADAPTIVE -> "Умная"
                                FuriganaMode.SATORI_ADAPTIVE_KANJI -> "Кандзи"
                                FuriganaMode.ALWAYS -> "Вся"
                                FuriganaMode.NONE -> "Выкл"
                            }
                        }
                        val dirLabel = if (state.prefs.readerOrientation == ReaderOrientation.VERTICAL_RL) "縦" else "横"
                        val chInfo = if (state.chapters.size > 1) " · ${state.currentChapterIndex + 1}/${state.chapters.size}" else ""
                        val audioTag = if (state.hasStudioNarration) " · Аудио" else ""
                        Text(
                            text = "$dirLabel · $furiLabel · ${(state.scrollPercent * 100).toInt()}%$chInfo$audioTag",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.fluencyMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::toggleReadAloud) {
                        Icon(
                            Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = if (state.hasStudioNarration) "Студийная озвучка" else "Read aloud",
                            tint = when {
                                isSpeaking -> MaterialTheme.colorScheme.primary
                                state.hasStudioNarration -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                    IconButton(onClick = { showReaderSettingsSheet = true }) {
                        Icon(
                            Icons.Outlined.FormatSize,
                            contentDescription = if (isRu) "Настройки чтения" else "Reader settings",
                            tint = if (state.fluencyMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showTocSheet = true }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.FormatListBulleted,
                            contentDescription = "Chapters & Bookmarks",
                        )
                    }
                },
            )
        },
        bottomBar = {
            val compBundle = state.comprehension.bundle
            if (state.chapters.size > 1 || compBundle != null) {
                Surface(
                    tonalElevation = 2.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (compBundle != null) {
                            val totalQs = compBundle.questions.size
                            val answeredQs = state.comprehension.answers.size
                            val correctQs = compBundle.questions.count { q -> state.comprehension.answers[q.id] == q.correctIndex }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showComprehensionSheet = true }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        Icons.Outlined.Quiz,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Column {
                                        Text(
                                            text = if (isRu) "Проверка понимания (読解)" else "Comprehension Check (読解)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = if (answeredQs == totalQs && totalQs > 0) {
                                                "Результат: $correctQs / $totalQs · нажми для разбора"
                                            } else {
                                                "$totalQs вопр. по сюжету · зачёт при ≥70%"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                HankoBadge(
                                    text = if (answeredQs > 0) "$correctQs/$totalQs" else "読解",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        if (state.chapters.size > 1) {
                            if (compBundle != null) HorizontalDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    enabled = state.currentChapterIndex > 0,
                                    onClick = { viewModel.selectChapter(state.currentChapterIndex - 1) },
                                ) {
                                    Text("← Пред. глава")
                                }
                                Text(
                                    text = state.chapters.getOrNull(state.currentChapterIndex)?.title.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                )
                                TextButton(
                                    enabled = state.currentChapterIndex < state.chapters.lastIndex,
                                    onClick = { viewModel.selectChapter(state.currentChapterIndex + 1) },
                                ) {
                                    Text("След. глава →")
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.fluencyMode) {
                val targetSec = 300
                val mins = fluencyElapsedSec / 60
                val secs = fluencyElapsedSec % 60
                val goalDone = fluencyElapsedSec >= targetSec
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isRu) {
                                        "Беглое чтение · %02d:%02d / 05:00".format(mins, secs)
                                    } else {
                                        "Fluency Sprint · %02d:%02d / 05:00".format(mins, secs)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (goalDone) LocalTsumugiColors.current.knownMoss else MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = if (isRu) "Долгое нажатие — открыть словарь" else "Long-press a word for dictionary",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = viewModel::finishFluencyMode) {
                                Text(
                                    if (goalDone) {
                                        if (isRu) "Итог ✓" else "Summary ✓"
                                    } else {
                                        if (isRu) "Завершить" else "Finish"
                                    }
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (fluencyElapsedSec.toFloat() / targetSec).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = if (goalDone) LocalTsumugiColors.current.knownMoss else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            } else if (!state.isLoading && state.coveragePercent >= 95f && !dismissedFluencyHint) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isRu) {
                                "Понятно ${state.coveragePercent.toInt()}% · Режим беглого чтения (5 мин)?"
                            } else {
                                "${state.coveragePercent.toInt()}% known · Try 5-min Fluency Mode?"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::toggleFluencyMode) {
                            Text(if (isRu) "Включить" else "Start")
                        }
                        IconButton(onClick = { dismissedFluencyHint = true }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
            var webViewRef by remember { mutableStateOf<WebView?>(null) }
            LaunchedEffect(state.domStatusPatch) {
                val patch = state.domStatusPatch ?: return@LaunchedEffect
                val keyJson = org.json.JSONObject.quote(patch.knowledgeKey)
                val statusJson = org.json.JSONObject.quote(patch.status.name)
                webViewRef?.evaluateJavascript(
                    "window.__tsumugiPatchStatus && window.__tsumugiPatchStatus($keyJson, $statusJson);",
                    null,
                )
            }
            DisposableEffect(Unit) {
                onDispose {
                    webViewRef?.apply {
                        stopLoading()
                        removeJavascriptInterface("TsumugiBridge")
                        loadUrl("about:blank")
                        destroy()
                    }
                    webViewRef = null
                }
            }

            when {
                state.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                state.media == null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = if (isRu) "Текст не найден в библиотеке." else "Text not found in library.",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Button(onClick = onBack) {
                            Text(if (isRu) "Вернуться назад" else "Go Back")
                        }
                    }
                }
                state.htmlDocument.isNotEmpty() -> {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = android.view.ViewGroup.LayoutParams(
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                settings.javaScriptEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.blockNetworkLoads = true
                                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                webViewClient = object : android.webkit.WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: android.webkit.WebResourceRequest?,
                                    ): Boolean = true
                                }
                                addJavascriptInterface(
                                    TsumugiJsBridge(
                                        onTap = { offset, sentence -> post { viewModel.onWordTapped(offset, sentence) } },
                                        onScroll = { pct -> post { viewModel.onScrollProgress(pct) } },
                                    ),
                                    "TsumugiBridge",
                                )
                                webViewRef = this
                            }
                        },
                        update = { webView ->
                            val tag = webView.tag as? Int
                            val hash = state.htmlDocument.hashCode()
                            if (tag != hash) {
                                webView.tag = hash
                                webView.loadDataWithBaseURL(
                                    "https://tsumugi.local/",
                                    state.htmlDocument,
                                    "text/html",
                                    "UTF-8",
                                    null,
                                )
                            }
                        },
                    )
                }
            }
            }
        }
    }

    state.fluencySummary?.let { summary ->
        val mins = summary.durationSec / 60
        val secs = summary.durationSec % 60
        AlertDialog(
            onDismissRequest = viewModel::dismissFluencySummary,
            title = {
                Text(
                    text = if (isRu) "Спринт беглого чтения · 読了" else "Fluency Sprint Complete · 読了",
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isRu) {
                            "Время: %02d:%02d\nПройдено: ~%d знаков\nТемп чтения: ~%d зн./мин".format(
                                mins, secs, summary.estimatedChars, summary.charsPerMin
                            )
                        } else {
                            "Duration: %02d:%02d\nRead: ~%d chars\nSpeed: ~%d chars/min".format(
                                mins, secs, summary.estimatedChars, summary.charsPerMin
                            )
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = if (isRu) {
                            "Сессия засчитана в ежедневный стрик и цель иммерсии."
                        } else {
                            "Session logged toward your daily streak and immersion goal."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(onClick = viewModel::dismissFluencySummary) {
                    Text(if (isRu) "Отлично" else "Great")
                }
            },
        )
    }

    if (showReaderSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showReaderSettingsSheet = false },
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (isRu) "Настройки чтения (Aa)" else "Reader Settings (Aa)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = viewModel::toggleOrientation,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (state.prefs.readerOrientation == ReaderOrientation.VERTICAL_RL) {
                                if (isRu) "Вертикально (縦)" else "Vertical (縦)"
                            } else {
                                if (isRu) "Горизонтально (横)" else "Horizontal (横)"
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = viewModel::cycleFuriganaMode,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            when (state.prefs.furiganaMode) {
                                FuriganaMode.SMART_ADAPTIVE -> "Фуригана: Умная"
                                FuriganaMode.SATORI_ADAPTIVE_KANJI -> "Фуригана: Кандзи"
                                FuriganaMode.ALWAYS -> "Фуригана: Вся"
                                FuriganaMode.NONE -> "Фуригана: Выкл"
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isRu) "Шрифт: ${state.prefs.readerFontSizeSp}sp" else "Font: ${state.prefs.readerFontSizeSp}sp",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = { viewModel.adjustFontSize(-2) }) {
                        Text("A−")
                    }
                    OutlinedButton(onClick = { viewModel.adjustFontSize(2) }) {
                        Text("A+")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.toggleFluencyMode()
                            showReaderSettingsSheet = false
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (state.fluencyMode) {
                                if (isRu) "Выйти из Беглого" else "Exit Fluency"
                            } else {
                                if (isRu) "Беглое чтение" else "Fluency Mode"
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.addCurrentBookmark()
                            showReaderSettingsSheet = false
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isRu) "Закладка" else "Bookmark")
                    }
                }
            }
        }
    }

    // Stage 5C: Interactive 読解 Comprehension Check Sheet
    val compBundle = state.comprehension.bundle
    if (showComprehensionSheet && compBundle != null) {
        val semantics = LocalTsumugiColors.current
        val totalQs = compBundle.questions.size
        val answeredQs = state.comprehension.answers.size
        val correctQs = compBundle.questions.count { q -> state.comprehension.answers[q.id] == q.correctIndex }
        val allAnswered = totalQs > 0 && answeredQs >= totalQs
        val passed = allAnswered && (correctQs * 100 / totalQs) >= 70
        ModalBottomSheet(
            onDismissRequest = { showComprehensionSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isRu) "Проверка понимания · 読解" else "Comprehension Check · 読解",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = compBundle.titleRu,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val levelTag = state.media?.levelHint?.ifBlank { "読解" } ?: "読解"
                    HankoBadge(
                        text = "$levelTag · $correctQs/$totalQs",
                        containerColor = if (passed) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (passed) semantics.knownMoss else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }

                compBundle.questions.forEachIndexed { qIdx, q ->
                    val chosen = state.comprehension.answers[q.id]
                    val answered = chosen != null
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "${qIdx + 1}. ${q.questionJp}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = q.questionRu,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            q.options.forEachIndexed { optIdx, optText ->
                                val isCorrectOpt = optIdx == q.correctIndex
                                val isPicked = chosen == optIdx
                                val bg = when {
                                    !answered -> MaterialTheme.colorScheme.surfaceContainerLow
                                    isCorrectOpt -> semantics.knownMoss.copy(alpha = 0.2f)
                                    isPicked -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                }
                                val border = when {
                                    !answered -> MaterialTheme.colorScheme.outlineVariant
                                    isCorrectOpt -> semantics.knownMoss
                                    isPicked -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                                Surface(
                                    onClick = { viewModel.answerComprehensionQuestion(q.id, optIdx) },
                                    enabled = !answered,
                                    shape = RoundedCornerShape(10.dp),
                                    color = bg,
                                    border = BorderStroke(if (answered && (isCorrectOpt || isPicked)) 1.5.dp else 1.dp, border),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "${'A' + optIdx}. $optText",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    )
                                }
                            }
                            if (answered) {
                                val ok = chosen == q.correctIndex
                                Surface(
                                    color = if (ok) semantics.knownMoss.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = (if (ok) "✓ Верно: " else "✕ Пояснение: ") + q.explanationRu,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (allAnswered) {
                    Surface(
                        color = if (passed) semantics.knownMoss.copy(alpha = 0.16f) else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (passed) semantics.knownMoss else MaterialTheme.colorScheme.tertiary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (passed) "読解 пройдено: $correctQs из $totalQs ✓" else "Результат: $correctQs из $totalQs (для зачёта нужно ≥ 70%)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (passed) semantics.knownMoss else MaterialTheme.colorScheme.tertiary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::resetComprehensionQuiz,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Заново")
                                }
                                compBundle.linkedCheckpointId?.let { checkpointId ->
                                    Button(
                                        onClick = {
                                            showComprehensionSheet = false
                                            onOpenLesson(checkpointId)
                                        },
                                        modifier = Modifier.weight(1.4f),
                                    ) {
                                        Text("К контрольной")
                                        Spacer(Modifier.width(4.dp))
                                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Chapters & Bookmarks Sheet
    if (showTocSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Оглавление (${state.chapters.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                state.chapters.forEach { ch ->
                    val active = ch.chapterIndex == state.currentChapterIndex
                    Surface(
                        onClick = {
                            viewModel.selectChapter(ch.chapterIndex)
                            showTocSheet = false
                        },
                        shape = MaterialTheme.shapes.medium,
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "${ch.chapterIndex + 1}. ${ch.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                            Text("${ch.charCount} симв.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                if (state.bookmarks.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text("Закладки (${state.bookmarks.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    state.bookmarks.forEach { bm ->
                        Surface(
                            onClick = {
                                viewModel.selectChapter(bm.chapterIndex, bm.scrollPercent)
                                showTocSheet = false
                            },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Гл. ${bm.chapterIndex + 1} · ${(bm.scrollPercent * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(bm.excerpt, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                                IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // 1-Tap Dictionary + Grammar + Audio + Tatoeba Examples Popup
    val popup = state.popup
    if (popup != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val semantics = LocalTsumugiColors.current
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissPopup,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                if (popup.grammarMatches.isNotEmpty()) {
                    Text(
                        text = if (isRu) "Грамматика в предложении (нажмите для разбора)" else "Grammar Detected in Sentence",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        popup.grammarMatches.forEach { gm ->
                            HankoBadge(
                                text = "${gm.grammar.titleJp} · N${gm.grammar.jlpt}",
                                containerColor = semantics.learningIndigo.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.clickable { viewModel.selectGrammarDetail(gm.grammar) },
                            )
                        }
                    }

                    popup.expandedGrammar?.let { g ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(text = "${g.titleJp} (${g.formation})", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(text = if (isRu) g.summaryRu else g.summaryEn, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isRu) g.nuanceRu else g.nuanceEn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                }

                if (popup.hits.isEmpty()) {
                    Text(text = popup.tappedSurface, style = MaterialTheme.typography.headlineMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isRu) "Точного совпадения в словаре не найдено." else "No exact dictionary match found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    popup.hits.take(4).forEachIndexed { idx, hit ->
                        val lex = hit.lexeme
                        val status = state.statusMap[lex.knowledgeKey] ?: KnowledgeStatus.NEW
                        val transMatch = remember(lex.expression, lex.reading) {
                            org.tsumugi.core.nlp.TransitivityPairsCatalog.findMatch(lex.expression, lex.reading)
                        }
                        val posTrans = remember(lex.pos) {
                            org.tsumugi.core.nlp.TransitivityPairsCatalog.detectPosTransitivity(lex.pos)
                        }
                        val freqTag = when (lex.freqRank) {
                            in 1..1000 -> "★★★ 1k"
                            in 1001..3000 -> "★★ 3k"
                            in 3001..10000 -> "★ 10k"
                            else -> null
                        }
                        val pitchHeadColor = org.tsumugi.core.designsystem.pitchAccentTintColor(
                            reading = lex.reading,
                            pitchPattern = lex.pitchPattern,
                            enabled = state.prefs.pitchColorEnabled,
                        )
                        if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = lex.expression,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = if (pitchHeadColor != androidx.compose.ui.graphics.Color.Unspecified) {
                                            pitchHeadColor
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    IconButton(
                                        onClick = { viewModel.audioEngine.speak(lex.expression, lex.reading) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Outlined.VolumeUp,
                                            contentDescription = "Speak word",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                if (lex.reading != lex.expression) {
                                    Text(
                                        text = lex.reading,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (hit.deinflectionReasons.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "← ${hit.deinflectionReasons.joinToString(" ← ")}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = semantics.learningIndigo,
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (freqTag != null) {
                                        HankoBadge(
                                            text = freqTag,
                                            containerColor = semantics.knownMoss.copy(alpha = 0.14f),
                                            contentColor = semantics.knownMoss,
                                        )
                                    }
                                    if (lex.jlpt > 0) HankoBadge(text = "N${lex.jlpt}")
                                }
                                if (lex.pitchPattern.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    PitchAccentDiagram(
                                        reading = lex.reading,
                                        pitchPattern = lex.pitchPattern,
                                        showPitchColor = state.prefs.pitchColorEnabled,
                                    )
                                }
                            }
                        }

                        val transTag = when {
                            transMatch != null -> if (transMatch.isTransitive) "他動 (を)" else "自動 (が)"
                            posTrans == org.tsumugi.core.nlp.TransitivityPairsCatalog.PosTransitivity.TRANSITIVE -> "他動 (を)"
                            posTrans == org.tsumugi.core.nlp.TransitivityPairsCatalog.PosTransitivity.INTRANSITIVE -> "自動 (が)"
                            else -> null
                        }
                        if (transTag != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val partnerHint = transMatch?.let { m ->
                                " · ↔ ${m.partnerKanji}（${m.partnerReading}）"
                            }.orEmpty()
                            Text(
                                text = "$transTag$partnerHint",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (transTag.startsWith("他")) MaterialTheme.colorScheme.primary else semantics.learningIndigo,
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        if (isRu && lex.glossRu.isNotBlank()) {
                            val formatted = remember(lex.expression, lex.reading, lex.glossRu) {
                                org.tsumugi.core.dictionary.WarodaiGlossFormatter.format(lex.expression, lex.reading, lex.glossRu)
                            }
                            if (!formatted.modernHint.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Совр.: ${formatted.modernHint}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            if (formatted.senses.size >= 3) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    formatted.senses.forEachIndexed { idx, sense ->
                                        val tagPrefix = if (sense.tags.isNotEmpty()) {
                                            "[${sense.tags.joinToString(", ")}] "
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "${idx + 1}. $tagPrefix${sense.text}",
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                }
                            } else {
                                Text(text = lex.glossRu, style = MaterialTheme.typography.bodyLarge)
                            }
                            if (lex.glossEn.isNotBlank()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = lex.glossEn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            Text(text = lex.glossEn.ifBlank { lex.glossRu }, style = MaterialTheme.typography.bodyLarge)
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val isMined = lex.knowledgeKey in popup.minedKeys
                            Button(
                                onClick = { viewModel.mineToFsrs(lex, popup.sentenceContext) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    if (isMined) Icons.Outlined.CheckCircle else Icons.Outlined.AddCard,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    when {
                                        isMined && isRu -> "В FSRS ✓"
                                        isMined -> "In FSRS ✓"
                                        isRu -> "В FSRS"
                                        else -> "Mine FSRS"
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
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    when {
                                        status == KnowledgeStatus.KNOWN && isRu -> "Знаю ✓"
                                        status == KnowledgeStatus.KNOWN -> "Known ✓"
                                        isRu -> "Знаю"
                                        else -> "Mark Known"
                                    }
                                )
                            }
                        }
                    }
                }

                // Live Personally-Ranked i+1 Tatoeba Example Sentences
                if (popup.examples.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Text(
                        text = if (isRu) "Примеры из Tatoeba (подбор i+1)" else "Tatoeba Examples (i+1)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    popup.examples.forEach { ranked ->
                        val ex = ranked.sentence
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clickable { viewModel.audioEngine.speak(ex.jp) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(ex.jp, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    if (ranked.isIdealIPlusOne) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        HankoBadge(
                                            text = "i+1 ★",
                                            containerColor = semantics.knownMoss.copy(alpha = 0.18f),
                                            contentColor = semantics.knownMoss,
                                        )
                                    }
                                }
                                val tr = if (isRu) ex.ru.ifBlank { ex.en } else ex.en.ifBlank { ex.ru }
                                if (tr.isNotBlank()) {
                                    Text(tr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (ex.id > 0L) {
                                    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                                    Text(
                                        text = "Tatoeba #${ex.id} · CC BY 2.0 FR ↗",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .clickable {
                                                runCatching {
                                                    uriHandler.openUri("https://tatoeba.org/sentences/show/${ex.id}")
                                                }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }

                if (popup.kanjiBreakdown.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Text(
                        text = if (isRu) "Кандзи (нажмите для прописи и мнемоники)" else "Kanji (tap for Calligraphy & Mnemonic)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        popup.kanjiBreakdown.forEach { k ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.clickable {
                                    viewModel.dismissPopup()
                                    onOpenKanjiPractice(k.literal)
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(text = k.literal, style = MaterialTheme.typography.titleLarge)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = (if (isRu) k.meaningsRu.ifBlank { k.meaningsEn } else k.meaningsEn)
                                            .substringBefore(';'),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }

                if (popup.sentenceContext.isNotBlank()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isRu) "Контекст предложения" else "Sentence Context",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { viewModel.audioEngine.speak(popup.sentenceContext) }) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isRu) "Озвучить" else "Listen")
                        }
                    }
                    Text(text = popup.sentenceContext, style = MaterialTheme.typography.bodyMedium)

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = viewModel::toggleSentenceXRay,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (popup.sentenceXRay != null) {
                                if (isRu) "Скрыть офлайн-разбор (X-Ray)" else "Hide Offline Sentence X-Ray"
                            } else {
                                if (isRu) "Офлайн-разбор фразы (частицы и формы)" else "Offline Sentence X-Ray"
                            }
                        )
                    }

                    popup.sentenceXRay?.let { xray ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (isRu) "Морфология и роли частиц" else "Morphology & Particles",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    HankoBadge(
                                        text = "${xray.knownContentPercent}%",
                                        containerColor = semantics.knownMoss.copy(alpha = 0.16f),
                                        contentColor = semantics.knownMoss,
                                    )
                                }
                                xray.tokens.forEach { tok ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = buildString {
                                                    append(tok.surface)
                                                    if (tok.readingHira.isNotBlank() && tok.readingHira != tok.surface) {
                                                        append(" (${tok.readingHira})")
                                                    }
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (tok.isParticle) semantics.learningIndigo else MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = tok.posRu + if (tok.jlpt > 0) " · N${tok.jlpt}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        val detail = buildList {
                                            if (tok.particleRoleRu.isNotBlank()) add(tok.particleRoleRu)
                                            if (tok.inflectionNoteRu.isNotBlank()) add(tok.inflectionNoteRu)
                                            val gloss = if (isRu) tok.glossRu.ifBlank { tok.glossEn } else tok.glossEn.ifBlank { tok.glossRu }
                                            if (gloss.isNotBlank()) add(gloss)
                                        }.joinToString(" · ")
                                        if (detail.isNotBlank()) {
                                            Text(
                                                text = detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }

                    if (state.prefs.aiEnabled) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            enabled = !popup.isLoadingAi,
                            onClick = { viewModel.askAiSensei(isRu) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (popup.isLoadingAi) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isRu) "AI-сенсей: разобрать предложение" else "AI Sensei: Explain Sentence")
                        }
                        popup.aiExplanation?.let { exp ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = exp, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
