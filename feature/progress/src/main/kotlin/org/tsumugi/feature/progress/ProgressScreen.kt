package org.tsumugi.feature.progress

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.WabiSectionHeader
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.model.AppThemeMode
import org.tsumugi.core.model.GhostReviewMode
import org.tsumugi.core.model.RomajiMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@Composable
fun ProgressScreen(
    onLaunchPlacementTest: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val browserState by viewModel.browserState.collectAsStateWithLifecycle()
    val isRu = true
    val semantics = LocalTsumugiColors.current
    val context = androidx.compose.ui.platform.LocalContext.current

    // 0 = Overview (KPIs, FSRS Insights & Forecast, Heatmap), 1 = Card Browser, 2 = Settings
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    var proSettingsExpanded by rememberSaveable { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }
    var showWebDavDialog by remember { mutableStateOf(false) }
    var showCatalogDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    val yomitanPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importYomitanZip(uri)
    }
    val apkgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importApkgFile(uri)
    }
    val audioPackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importAudioPackZip(uri)
    }
    val exportBackupPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }
    val importBackupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importBackup(uri)
    }
    val exportApkgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) viewModel.exportAnkiApkg(uri)
    }
    val exportTsvPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/tab-separated-values")
    ) { uri ->
        if (uri != null) viewModel.exportAnkiTsv(uri)
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setSrsReminder(true, state.prefs.srsReminderHour)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        WabiSectionHeader(
            title = if (isRu) "Граф Знаний · 軌跡" else "Knowledge Graph · 軌跡",
        )

        val tabs = listOf(
            if (isRu) "Обзор" else "Overview",
            if (isRu) "Карточки" else "Cards",
            if (isRu) "Настройки" else "Settings",
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                    label = {
                        Text(
                            text = label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }

        state.bannerMessage?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                onClick = viewModel::clearBanner,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        when (subTab) {
            0 -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if ((state.isJapaneseVoiceMissing && !state.hasStudioVocabPack) || state.audioPackDownload.active) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (state.audioPackDownload.active) {
                                        state.audioPackDownload.detail.ifBlank { "Загрузка студийного аудиопака…" }
                                    } else if (isRu) {
                                        "Японский системный голос Android TTS не установлен. Диалоги, рассказы и тексты N3–N2 озвучены встроенно, а для ~3 000 слов и каны можно в 1 нажатие скачать студийный аудиопак Kokoro-82M (~9 МБ)."
                                    } else {
                                        "No Japanese TTS voice installed. Download the offline Kokoro-82M Vocab & Kana Audio Pack (~8 MB) or install Android Japanese TTS."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                if (state.audioPackDownload.active) {
                                    LinearProgressIndicator(
                                        progress = { state.audioPackDownload.progress },
                                        modifier = Modifier.fillMaxWidth().height(6.dp),
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Button(
                                            onClick = viewModel::downloadVocabKanaAudioPack,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(if (isRu) "Аудиопак (~9 МБ)" else "Audio Pack (~8 MB)")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        android.content.Intent("com.android.settings.TTS_SETTINGS")
                                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    )
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(if (isRu) "Android TTS" else "Android TTS")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2x2 KPIs
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            label = if (isRu) "Знаю слов" else "Known Words",
                            value = state.knownWordsCount.toString(),
                            sub = if (isRu) "Учится: ${state.learningWordsCount}" else "Learning: ${state.learningWordsCount}",
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = if (isRu) "Повторы" else "Reviews",
                            value = state.todayReviews.toString(),
                            sub = if (isRu) "Всего: ${state.totalReviews}" else "Total: ${state.totalReviews}",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            label = if (isRu) "Кандзи и грам." else "Kanji & Gram.",
                            value = "${state.masteredKanjiCount} / ${state.masteredGrammarCount}",
                            sub = if (isRu) "из ${state.dbStats.grammarCount} правил" else "of ${state.dbStats.grammarCount} rules",
                            modifier = Modifier.weight(1f),
                        )
                        val mins = (state.readingStats.totalReadingMs / 60_000L).toInt()
                        StatTile(
                            label = if (isRu) "Скорость чтения" else "Reading Speed",
                            value = if (state.readingStats.charsPerHour > 0) "${state.readingStats.charsPerHour}" else "—",
                            sub = if (isRu) "симв/ч · ${mins} мин" else "chars/h · ${mins}m",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // FSRS-5 Insights: Unified Streak + Freeze, Weak Spot, Retention, Maturity & 14-Day Forecast
                    FsrsInsightsCard(
                        insights = state.fsrsInsights,
                        desiredRetention = state.prefs.desiredRetention,
                        isRu = isRu,
                        onOpenBrowserFilter = { filter ->
                            viewModel.setBrowserStatusFilter(filter)
                            subTab = 1
                        },
                    )

                    // Mastery Progress Bars scaling smoothly all the way to JLPT N1 (10,000 words / 2,136 Joyo kanji)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val (vocabStage, vocabGoal) = when {
                            state.knownWordsCount < 800 -> "N5" to 800
                            state.knownWordsCount < 1500 -> "N4" to 1500
                            state.knownWordsCount < 3500 -> "N3" to 3500
                            state.knownWordsCount < 6000 -> "N2" to 6000
                            else -> "N1" to 10000
                        }
                        val (kanjiStage, kanjiGoal) = when {
                            state.masteredKanjiCount < 103 -> "N5" to 103
                            state.masteredKanjiCount < 284 -> "N4" to 284
                            state.masteredKanjiCount < 662 -> "N3" to 662
                            state.masteredKanjiCount < 1029 -> "N2" to 1029
                            else -> "N1 (Дзёё)" to 2136
                        }
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = if (isRu) "Вехи владения японским (N5 → N1)" else "Mastery Milestones (N5 → N1)",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            MilestoneBar(
                                label = if (isRu) {
                                    "Курс JLPT N5: пройдено уроков ${state.completedLessonsCount}/${state.totalLessonsCount}"
                                } else {
                                    "JLPT N5 Course: ${state.completedLessonsCount}/${state.totalLessonsCount} lessons"
                                },
                                progress = state.completedLessonsCount.toFloat() / state.totalLessonsCount.coerceAtLeast(1).toFloat(),
                            )
                            MilestoneBar(
                                label = if (isRu) {
                                    "Курс JLPT N4: пройдено уроков ${state.completedN4LessonsCount}/${state.totalN4LessonsCount}"
                                } else {
                                    "JLPT N4 Course: ${state.completedN4LessonsCount}/${state.totalN4LessonsCount} lessons"
                                },
                                progress = state.completedN4LessonsCount.toFloat() / state.totalN4LessonsCount.coerceAtLeast(1).toFloat(),
                            )
                            MilestoneBar(
                                label = if (isRu) {
                                    "Грамматика N3 · ${state.completedN3LessonsCount}/${state.totalN3LessonsCount} занятий"
                                } else {
                                    "N3 grammar · ${state.completedN3LessonsCount}/${state.totalN3LessonsCount} lessons"
                                },
                                progress = state.completedN3LessonsCount.toFloat() / state.totalN3LessonsCount,
                            )
                            MilestoneBar(
                                label = if (isRu) {
                                    "Словарь · веха $vocabStage: ${state.knownWordsCount} / $vocabGoal (финал N1: 10 000)"
                                } else {
                                    "Vocab · $vocabStage milestone: ${state.knownWordsCount} / $vocabGoal (N1: 10,000)"
                                },
                                progress = state.knownWordsCount.toFloat() / vocabGoal.toFloat(),
                            )
                            MilestoneBar(
                                label = if (isRu) {
                                    "Кандзи · веха $kanjiStage: ${state.masteredKanjiCount} / $kanjiGoal (Дзёё: 2 136)"
                                } else {
                                    "Kanji · $kanjiStage milestone: ${state.masteredKanjiCount} / $kanjiGoal (Joyo: 2,136)"
                                },
                                progress = state.masteredKanjiCount.toFloat() / kanjiGoal.toFloat(),
                            )
                            val gGoal = state.dbStats.grammarCount.takeIf { it > 0 } ?: 469
                            MilestoneBar(
                                label = if (isRu) "Энциклопедия грамматики N5–N1: ${state.masteredGrammarCount}/$gGoal" else "N5–N1 Grammar: ${state.masteredGrammarCount}/$gGoal",
                                progress = state.masteredGrammarCount.toFloat() / gGoal.toFloat(),
                            )
                        }
                    }

                    // 20-week Activity Heatmap
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (isRu) "Календарь активности (20 недель)" else "Activity Heatmap (20 Weeks)",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            ActivityHeatmap(heatmap = state.heatmap, modifier = Modifier.fillMaxWidth().height(112.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
            1 -> {
                KnowledgeBrowserPanel(
                    state = browserState,
                    isRu = isRu,
                    onQueryChange = viewModel::setBrowserQuery,
                    onStatusFilterChange = viewModel::setBrowserStatusFilter,
                    onTypeFilterChange = viewModel::setBrowserTypeFilter,
                    onSpeak = viewModel::speakBrowserItem,
                    onUpdateStatus = viewModel::updateBrowserItemStatus,
                    onResetProgress = viewModel::resetBrowserItemProgress,
                    onSaveEdits = viewModel::saveBrowserItemEdits,
                    onUnsuspendAll = viewModel::unsuspendAllBlacklisted,
                    modifier = Modifier.weight(1f),
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.isJapaneseVoiceMissing && !state.hasStudioVocabPack) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (isRu) {
                                    "Системный японский голос Android TTS не установлен. Скачайте студийный аудиопак Kokoro-82M ниже или установите японский голос в настройках Android."
                                } else {
                                    "No Japanese TTS voice installed. Download the offline Kokoro-82M Studio Audio Pack below or install Japanese in Android TTS Settings."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    // 1. Essential Appearance
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(text = if (isRu) "Оформление (Ваби-Саби)" else "Appearance (Wabi-Sabi)", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = state.prefs.themeMode == AppThemeMode.WASHI_LIGHT,
                                    onClick = { viewModel.setTheme(AppThemeMode.WASHI_LIGHT) },
                                    label = { Text(if (isRu) "Васи" else "Washi") },
                                )
                                FilterChip(
                                    selected = state.prefs.themeMode == AppThemeMode.SUMI_AMOLED,
                                    onClick = { viewModel.setTheme(AppThemeMode.SUMI_AMOLED) },
                                    label = { Text("AMOLED") },
                                )
                                FilterChip(
                                    selected = state.prefs.themeMode == AppThemeMode.E_INK,
                                    onClick = { viewModel.setTheme(AppThemeMode.E_INK) },
                                    label = { Text("E-Ink") },
                                )
                            }
                        }
                    }

                    // 2. Essential Pace, Anti-Burnout & Audio
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(text = if (isRu) "Темп обучения и Анти-выгорание" else "Study Pace & Anti-Burnout", style = MaterialTheme.typography.titleMedium)

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isRu) "Время в день (автонастройка лимитов):" else "Daily Time Budget:",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(10 to "10 мин", 20 to "20 мин", 40 to "40 мин").forEach { (mins, lbl) ->
                                        FilterChip(
                                            selected = state.prefs.dailyMinutesBudget == mins,
                                            onClick = { viewModel.setDailyMinutesBudget(mins) },
                                            label = { Text(lbl) },
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isRu) "Лимит повторений в день (Daily Review Cap):" else "Daily Review Cap:",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Text(
                                    text = if (isRu) "Мягко размазывает накопившийся бэклог без стресса" else "Smooths review backlogs gently without burnout",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        60 to "60",
                                        100 to "100",
                                        150 to "150",
                                        0 to (if (isRu) "Без лимита" else "Unlimited"),
                                    ).forEach { (cap, lbl) ->
                                        FilterChip(
                                            selected = state.prefs.dailyReviewCap == cap,
                                            onClick = { viewModel.setDailyReviewCap(cap) },
                                            label = { Text(lbl) },
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isRu) "Режим отпуска (пауза повторений)" else "Vacation Freeze", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = if (state.prefs.vacationModeEnabled) {
                                            if (isRu) "Активен — выключите при возвращении, чтобы сдвинуть график" else "Active — disable on return to shift schedule"
                                        } else {
                                            if (isRu) "Ставит повторения на паузу и сдвигает даты без завала" else "Pauses FSRS-5 and shifts due dates cleanly on return"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (state.prefs.vacationModeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.prefs.vacationModeEnabled,
                                    onCheckedChange = viewModel::toggleVacationMode,
                                )
                            }

                            HorizontalDivider()

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isRu) "Транскрипция / Ромадзи в уроках:" else "Lesson Reading Hints (Romaji):",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        RomajiMode.AUTO to (if (isRu) "Авто" else "Auto"),
                                        RomajiMode.ALWAYS to (if (isRu) "Всегда" else "Always"),
                                        RomajiMode.NEVER to (if (isRu) "Скрыть" else "Hide"),
                                    ).forEach { (mode, lbl) ->
                                        FilterChip(
                                            selected = state.prefs.romajiMode == mode,
                                            onClick = { viewModel.setRomajiMode(mode) },
                                            label = { Text(lbl) },
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(if (isRu) "Авто-озвучка карточек" else "Auto-play card audio", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = state.prefs.autoPlayCardAudio,
                                    onCheckedChange = { viewModel.updateAudioPrefs(it, state.prefs.ttsSpeed) },
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (isRu) "Скорость речи:" else "Speed:", style = MaterialTheme.typography.labelMedium)
                                listOf(0.75f to "0.75×", 0.95f to "1.0×", 1.15f to "1.15×").forEach { (spd, lbl) ->
                                    FilterChip(
                                        selected = kotlin.math.abs(state.prefs.ttsSpeed - spd) < 0.05f,
                                        onClick = { viewModel.updateAudioPrefs(state.prefs.autoPlayCardAudio, spd) },
                                        label = { Text(lbl) },
                                    )
                                }
                            }
                            if (state.bundledCourseAudioCount > 0) {
                                Text(
                                    text = if (isRu) {
                                        "Вшитые голоса курса: ${state.bundledCourseAudioCount} дорожек"
                                    } else {
                                        "Bundled Course Voices: ${state.bundledCourseAudioCount} tracks"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semantics.knownMoss,
                                )
                            }
                        }
                    }

                    // 2a. Studio Vocab & Kana Audio Pack (1-tap SHA-256 verified)
                    StudioVocabAudioPackCard(
                        bundledCourseAudioCount = state.bundledCourseAudioCount,
                        audioPackCount = state.audioPackCount,
                        hasStudioVocabPack = state.hasStudioVocabPack,
                        downloadState = state.audioPackDownload,
                        onDownloadOfficialPack = viewModel::downloadVocabKanaAudioPack,
                        onUninstallPack = viewModel::uninstallVocabKanaAudioPack,
                        onImportCustomZip = { audioPackPicker.launch(arrayOf("application/zip", "*/*")) },
                    )

                    // 2b. Local SRS Reminders & Home Screen Widget
                    SrsRemindersCard(
                        enabled = state.prefs.srsReminderEnabled,
                        hour = state.prefs.srsReminderHour,
                        onToggleReminder = { enabled ->
                            if (enabled && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    context,
                                    android.Manifest.permission.POST_NOTIFICATIONS,
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) {
                                notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.setSrsReminder(enabled, state.prefs.srsReminderHour)
                            }
                        },
                        onSelectHour = { hour -> viewModel.setSrsReminder(true, hour) },
                    )

                    // 3. Essential Backup & Placement Test
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(text = if (isRu) "Профиль, Тест уровня и Бэкап" else "Profile, Placement & Backup", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(
                                onClick = onLaunchPlacementTest,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isRu) "Пройти тест уровня (3 мин · Кана / N5 / N4 / N3)" else "Take 3-Min Placement Test")
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { exportBackupPicker.launch("tsumugi_backup.json") },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(if (isRu) "Экспорт JSON" else "Export JSON")
                                }
                                OutlinedButton(
                                    onClick = { importBackupPicker.launch(arrayOf("application/json", "*/*")) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(if (isRu) "Импорт JSON" else "Restore JSON")
                                }
                            }
                        }
                    }

                    // 4. Progressive Disclosure: Collapsible Pro Settings (15+ power-user controls tucked away cleanly)
                    Card(
                        onClick = { proSettingsExpanded = !proSettingsExpanded },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isRu) "Про-настройки" else "Pro Settings",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (isRu) "FSRS-5 Retention, Ghost Mode, Yomitan, Manga-OCR, Anki, WebDAV, BYOK AI"
                                    else "FSRS-5 Retention, Ghosts, Yomitan, Manga-OCR, Anki, WebDAV, BYOK AI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = if (proSettingsExpanded) "Скрыть ▲" else "Открыть ▼",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    if (proSettingsExpanded) {
                        // Pro: Advanced FSRS & Audio internals
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = tsumugiCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(text = if (isRu) "Тонкая настройка FSRS-5 и TTS" else "Advanced FSRS-5 & Audio", style = MaterialTheme.typography.titleMedium)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Сначала кандзи (при майнинге)", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = "При майнинге из книг ставит неизвестные кандзи первыми",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = state.prefs.jpdbBottomUpKanji,
                                        onCheckedChange = viewModel::setJpdbBottomUp,
                                    )
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(if (isRu) "Лимит новых/день:" else "New/day:", style = MaterialTheme.typography.labelMedium)
                                    listOf(8, 12, 20, 30).forEach { lim ->
                                        FilterChip(
                                            selected = state.prefs.dailyNewCardLimit == lim,
                                            onClick = { viewModel.setDailyNewCardLimit(lim) },
                                            label = { Text("$lim") },
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isRu) "Целевая запоминаемость FSRS-5:" else "FSRS-5 Desired Retention:",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(0.85 to "85%", 0.90 to "90%", 0.93 to "93%", 0.95 to "95%").forEach { (ret, lbl) ->
                                            FilterChip(
                                                selected = kotlin.math.abs(state.prefs.desiredRetention - ret) < 0.005,
                                                onClick = { viewModel.setDesiredRetention(ret) },
                                                label = { Text(lbl) },
                                            )
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isRu) "Доучивание (Learn Ahead):" else "Learn Ahead Window:",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(
                                            0 to (if (isRu) "Выкл" else "Off"),
                                            10 to (if (isRu) "10м" else "10m"),
                                            20 to (if (isRu) "20м" else "20m"),
                                            30 to (if (isRu) "30м" else "30m"),
                                        ).forEach { (mins, lbl) ->
                                            FilterChip(
                                                selected = state.prefs.learnAheadMinutes == mins,
                                                onClick = { viewModel.setLearnAheadMinutes(mins) },
                                                label = { Text(lbl) },
                                            )
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isRu) "Призраки (Ghost Reviews):" else "Ghost Reviews:",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(
                                            GhostReviewMode.OFF to (if (isRu) "Выкл" else "Off"),
                                            GhostReviewMode.REVIEWS_ONLY to (if (isRu) "Повторы" else "Reviews"),
                                            GhostReviewMode.ALL to (if (isRu) "Все" else "All"),
                                        ).forEach { (mode, lbl) ->
                                            FilterChip(
                                                selected = state.prefs.ghostReviewMode == mode,
                                                onClick = { viewModel.setGhostReviewMode(mode) },
                                                label = { Text(lbl) },
                                            )
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isRu) "Конвейер курса (слов / кандзи / грам.):" else "Course Drip Pace:",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        listOf(
                                            Triple(5, 2, 1) to "5/2/1",
                                            Triple(10, 3, 2) to "10/3/2",
                                            Triple(15, 5, 3) to "15/5/3",
                                        ).forEach { (triple, lbl) ->
                                            val (w, k, g) = triple
                                            FilterChip(
                                                selected = state.prefs.courseDailyWords == w && state.prefs.courseDailyKanji == k && state.prefs.courseDailyGrammar == g,
                                                onClick = { viewModel.setCourseDripLimits(w, k, g) },
                                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isRu) "Цвета питч-акцента (AJT)" else "Pitch Accent Colors (AJT)",
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(
                                            text = if (isRu) {
                                                "Подсветка 平板/頭高/中高/尾高 только в заголовках слов (Словарь, FSRS, Попап)"
                                            } else {
                                                "Tint 平板/頭高/中高/尾高 on isolated headwords only (Dictionary, FSRS, Popup)"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = state.prefs.pitchColorEnabled,
                                        onCheckedChange = viewModel::setPitchColorEnabled,
                                    )
                                }
                                Text(
                                    text = if (isRu) "Локальных аудио-файлов: ${state.audioPackCount}" else "Local audio clips: ${state.audioPackCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { audioPackPicker.launch(arrayOf("application/zip", "*/*")) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(if (isRu) "Аудио-пак .zip" else "Audio Pack .zip")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    android.content.Intent("com.android.settings.TTS_SETTINGS")
                                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(if (isRu) "Голос Android" else "Android TTS")
                                    }
                                }
                            }
                        }

                        // Pro: ML Catalog & Overlay
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = tsumugiCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (isRu) "Каталог моделей (Manga-OCR), Aozora и Оверлей" else "ML Catalog (Manga-OCR), Aozora & Overlay",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = if (state.isMangaOcrInstalled) {
                                        "Manga-OCR INT8 установлен (${String.format(Locale.US, "%.1f", state.mangaOcrSizeMb)} МБ) ✓"
                                    } else {
                                        "Офлайн Manga-OCR INT8 и дополнительная классика Aozora доступны в 1 нажатие в Каталоге."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (state.isMangaOcrInstalled) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (state.catalogProgress.active) {
                                    Text(
                                        "${state.catalogProgress.label} · ${state.catalogProgress.detail}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    LinearProgressIndicator(
                                        progress = { state.catalogProgress.progress },
                                        modifier = Modifier.fillMaxWidth().height(6.dp),
                                    )
                                }
                                Button(
                                    onClick = { showCatalogDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (isRu) "Каталог (Manga-OCR / Книги Aozora)" else "Open Catalog (OCR / Aozora)")
                                }
                                Text(
                                    text = if (isRu) {
                                        "Быстрый словарь поверх любых приложений: выделите японское слово → «Tsumugi · Словарь» (без лишних разрешений)."
                                    } else {
                                        "Quick lookup in any app: highlight Japanese text → \"Tsumugi · Словарь\" (zero overlay permissions)."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        // Pro: Offline Core DB v8 & Yomitan
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = tsumugiCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (isRu) "Офлайн-база v8 и словари Yomitan" else "Offline Core DB v8 & Yomitan",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${state.dbStats.lexemeCount} слов · ${state.dbStats.kanjiCount} кандзи · ${state.dbStats.sentenceCount} Tatoeba · ${state.dbStats.grammarCount} грам. · ${state.dbStats.starterTextCount} книг",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                state.importedDicts.forEach { d ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(text = "• $d", style = MaterialTheme.typography.bodyMedium, color = semantics.knownMoss)
                                        IconButton(onClick = { viewModel.deleteYomitanDict(d) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove dictionary")
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { yomitanPicker.launch(arrayOf("application/zip", "*/*")) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (isRu) "Импортировать словарь Yomitan (.zip)" else "Import Yomitan Dictionary (.zip)")
                                }
                            }
                        }

                        // Pro: Optional BYOK AI Sensei
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = tsumugiCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (isRu) "AI-Сенсей (BYOK / Локальный)" else "AI Sensei (Opt-in BYOK / Local)",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (state.prefs.aiEnabled) {
                                        "Активен: ${state.prefs.aiModelName}"
                                    } else {
                                        if (isRu) "Выключен по умолчанию (0 сетевых запросов)." else "Disabled by default (zero network calls)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(onClick = { showAiDialog = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (isRu) "Настроить AI-Сенсея" else "Configure AI Sensei")
                                }
                            }
                        }

                        // Pro: Anki (.apkg / TSV) & WebDAV Sync
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = tsumugiCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (isRu) "Anki (.apkg / TSV) и WebDAV Синхронизация" else "Anki (.apkg / TSV) & WebDAV Sync",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                OutlinedButton(
                                    onClick = { apkgPicker.launch(arrayOf("*/*")) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (isRu) "Импортировать колоду Anki (.apkg)" else "Import Anki Deck (.apkg)")
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { exportApkgPicker.launch("tsumugi_cards.apkg") },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(if (isRu) "Экспорт .apkg" else "Export .apkg")
                                    }
                                    OutlinedButton(
                                        onClick = { exportTsvPicker.launch("tsumugi_cards.tsv") },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(if (isRu) "Экспорт TSV" else "Export TSV")
                                    }
                                }

                                HorizontalDivider()

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = viewModel::syncWebDavNow, modifier = Modifier.weight(1f)) {
                                        Text(if (isRu) "WebDAV Синк" else "WebDAV Sync")
                                    }
                                    OutlinedButton(onClick = { showWebDavDialog = true }, modifier = Modifier.weight(1f)) {
                                        Text(if (isRu) "Настроить DAV" else "Config DAV")
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Автосинхронизация WebDAV (раз в 12 ч)",
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(
                                            text = "Синхронизирует граф, прогресс чтения и настройки (v9)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = state.prefs.webDavAutoSyncEnabled,
                                        onCheckedChange = viewModel::setWebDavAutoSync,
                                    )
                                }
                            }
                        }
                    }

                    UpdatesAndDiagnosticsCard(
                        isCheckingUpdate = state.isCheckingUpdate,
                        updateResult = state.updateCheckResult,
                        onCheckUpdates = viewModel::checkForUpdates,
                        onBuildDiagnostics = viewModel::buildDiagnosticsReport,
                    )

                    TextButton(
                        onClick = { showLicensesDialog = true },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(if (isRu) "Открытые лицензии и источники данных (GPL-3.0)" else "Open Licenses & Data Attribution (GPL-3.0)")
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    // Open Resource & ONNX Model Catalog Dialog
    if (showCatalogDialog) {
        AlertDialog(
            onDismissRequest = { showCatalogDialog = false },
            title = { Text(if (isRu) "Каталог открытых моделей и книг" else "Open Models & Aozora Catalog") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.catalogProgress.active) {
                        Text(
                            "${state.catalogProgress.label} · ${state.catalogProgress.detail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LinearProgressIndicator(
                            progress = { state.catalogProgress.progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                        )
                    }
                    state.bannerMessage?.let { msg ->
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    Text("Офлайн Manga-OCR INT8 (ONNX)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        if (state.isMangaOcrInstalled) "Установлена (${String.format(Locale.US, "%.1f", state.mangaOcrSizeMb)} МБ)"
                        else "Загружает encoder/decoder INT8 (~110 МБ) с HuggingFace для распознавания баблов в манге и PDF без интернета.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (state.isMangaOcrInstalled) {
                        OutlinedButton(onClick = viewModel::deleteMangaOcrModel, modifier = Modifier.fillMaxWidth()) {
                            Text("Удалить модель Manga-OCR")
                        }
                    } else {
                        Button(
                            enabled = !state.catalogProgress.active,
                            onClick = { viewModel.downloadMangaOcrModel() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Скачать Manga-OCR INT8")
                        }
                    }

                    HorizontalDivider()
                    Text("Студийный аудиопак слов N5–N3 и Каны (~9 МБ)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        if (state.hasStudioVocabPack) {
                            "Установлен (${state.audioPackCount} записей Kokoro-82M Opus, SHA-256 проверен)."
                        } else {
                            "~3 000 слов курса N5–N3 и вся хирагана/катакана (Kokoro-82M Opus). Работает полностью офлайн без Android TTS."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (state.audioPackDownload.active) {
                        Text(
                            state.audioPackDownload.detail.ifBlank { "Загрузка аудиопака…" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LinearProgressIndicator(
                            progress = { state.audioPackDownload.progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                        )
                    } else if (state.hasStudioVocabPack) {
                        OutlinedButton(onClick = viewModel::uninstallVocabKanaAudioPack, modifier = Modifier.fillMaxWidth()) {
                            Text("Удалить студийный аудиопак")
                        }
                    } else {
                        Button(
                            enabled = !state.catalogProgress.active,
                            onClick = viewModel::downloadVocabKanaAudioPack,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Скачать аудиопак N5–N3 и Каны")
                        }
                    }

                    HorizontalDivider()
                    Text("Системный японский голос (Android TTS)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Диалоги, рассказы, тексты N3–N2 и 聴解 курса озвучены встроенными студийными голосами Kokoro-82M Opus (${state.bundledCourseAudioCount} дорожек). Для произвольных книг можно включить системный офлайн-голос Android TTS:",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent("com.android.settings.TTS_SETTINGS")
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Открыть настройки голоса Android")
                    }

                    HorizontalDivider()
                    Text("Дополнительная классика Aozora Bunko (1 клик)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    viewModel.catalogManager.extraAozoraCatalog.forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${entry.titleJp} · ${entry.levelHint}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(entry.titleRu, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(
                                enabled = !state.catalogProgress.active,
                                onClick = { viewModel.downloadAozoraBook(entry) },
                            ) {
                                Text("Скачать")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCatalogDialog = false }) { Text("Закрыть") }
            },
        )
    }

    // WebDAV Sync Configuration Dialog
    if (showWebDavDialog) {
        var url by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(state.prefs.webDavUrl) }
        var user by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(state.prefs.webDavUser) }
        var pass by remember { mutableStateOf(state.prefs.webDavPass) }
        var showPass by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showWebDavDialog = false },
            title = { Text("WebDAV Синхронизация (Nextcloud / NAS)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.bannerMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("WebDAV URL папки") },
                        placeholder = { Text("https://cloud.site/remote.php/dav/files/user/Tsumugi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text("Логин") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Пароль приложения") },
                        singleLine = true,
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(
                                    imageVector = if (showPass) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showPass) "Hide password" else "Show password",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveWebDavConfig(url, user, pass)
                    showWebDavDialog = false
                }) { Text("Сохранить") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { viewModel.testWebDav(url, user, pass) }) { Text("Тест") }
                    TextButton(onClick = { showWebDavDialog = false }) { Text("Отмена") }
                }
            },
        )
    }

    if (showAiDialog) {
        var enabled by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(state.prefs.aiEnabled) }
        var endpoint by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(state.prefs.aiEndpointUrl) }
        var apiKey by remember { mutableStateOf(state.prefs.aiApiKey) }
        var model by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(state.prefs.aiModelName) }
        var showApiKey by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAiDialog = false },
            title = { Text(if (isRu) "Настройка AI-Сенсея (BYOK)" else "Configure AI Sensei (BYOK)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.bannerMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (isRu) "Включить AI-Сенсея" else "Enable AI Sensei")
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                    OutlinedTextField(
                        value = endpoint,
                        onValueChange = { endpoint = it },
                        label = { Text("OpenAI-compat Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model (gemini-2.5-flash, qwen2.5)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key (optional for Ollama)") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveAiConfig(enabled, endpoint, apiKey, model)
                    showAiDialog = false
                }) { Text(if (isRu) "Сохранить" else "Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { viewModel.testAiConnection(endpoint, apiKey, model) }) {
                        Text(if (isRu) "Тест" else "Test")
                    }
                    TextButton(onClick = { showAiDialog = false }) {
                        Text(if (isRu) "Отмена" else "Cancel")
                    }
                }
            },
        )
    }

    if (showLicensesDialog) {
        val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
        val appVersionName = remember(context) {
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull().orEmpty().ifBlank { "6.4.0" }
        }
        val licenseEntries = listOf(
            Triple("Исходный код Tsumugi", "GNU GPL-3.0-or-later · © Tsumugi Contributors. Предоставляется БЕЗ КАКИХ-ЛИБО ГАРАНТИЙ (WITHOUT ANY WARRANTY).", "https://www.gnu.org/licenses/gpl-3.0.html"),
            Triple("JMdict и KANJIDIC2 (EDRDG)", "CC BY-SA 4.0 · Electronic Dictionary Research and Development Group.", "https://www.edrdg.org/edrdg/licence.html"),
            Triple("Warodai (русские словарные статьи JMdict)", "CC BY-NC-ND 3.0 · Только для бесплатного некоммерческого использования.", "https://www.warodai.ru/"),
            Triple("KanjiVG (Ulrich Apel)", "CC BY-SA 3.0 · Отдельный ассет данных; SVG преобразованы в 4-точечные векторы штрихов.", "https://kanjivg.tagaini.net/"),
            Triple("Tatoeba и Tanaka Corpus", "CC BY 2.0 FR · Авторы предложений указаны по ссылкам Tatoeba #ID в словаре.", "https://tatoeba.org/"),
            Triple("Kanjium (питч-акцент)", "CC BY-SA 4.0 · mifunetoshiro/kanjium.", "https://github.com/mifunetoshiro/kanjium"),
            Triple("Аудио курса Kokoro-82M v1.0", "Apache 2.0 · hexgrad/Kokoro-82M (Ogg/Opus).", "https://huggingface.co/hexgrad/Kokoro-82M"),
            Triple("Aozora Bunko", "Общественное достояние (Public Domain).", "https://www.aozora.gr.jp/"),
            Triple("Движки: Kuromoji, Media3, ONNX, Manga-OCR, FSRS-5", "Apache 2.0 / MIT.", null),
            Triple("Учебный курс, грамматика, мнемоники и рассказы Tsumugi", "CC0 1.0 (Public Domain Dedication).", null),
        )
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Tsumugi (紡ぎ) v$appVersionName · Лицензии") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    licenseEntries.forEach { (name, desc, url) ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "• $name",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (url != null) {
                                Text(
                                    text = "$url ↗",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        runCatching { uriHandler.openUri(url) }
                                    },
                                )
                            }
                        }
                    }
                    Text(
                        text = "Треки совместимости с учебниками (Genki, Minna no Nihongo, Tobira) являются неофициальными и не аффилированы с их издателями.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Закрыть") }
            },
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = value, style = MaterialTheme.typography.headlineMedium)
            Text(text = label, style = MaterialTheme.typography.labelMedium)
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MilestoneBar(label: String, progress: Float) {
    val semantics = LocalTsumugiColors.current
    Column {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = semantics.knownMoss,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
private fun ActivityHeatmap(
    heatmap: Map<String, Int>,
    modifier: Modifier = Modifier,
) {
    val semantics = LocalTsumugiColors.current
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant
    val weeks = 20
    val days = 7
    val today = LocalDate.now(ZoneId.systemDefault())

    Canvas(modifier = modifier) {
        val gap = 3.dp.toPx()
        val cellW = (size.width - gap * (weeks - 1)) / weeks
        val cellH = (size.height - gap * (days - 1)) / days
        val side = minOf(cellW, cellH)
        val totalCells = weeks * days

        for (i in 0 until totalCells) {
            val offsetDays = (totalCells - 1 - i).toLong()
            val dateKey = today.minusDays(offsetDays).toString()
            val count = heatmap[dateKey] ?: 0
            val col = i / days
            val row = i % days
            val color = when {
                count <= 0 -> semantics.heatmapEmpty
                count <= 5 -> semantics.heatmapLow
                count <= 15 -> semantics.heatmapMid
                else -> semantics.heatmapHigh
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(col * (side + gap), row * (side + gap)),
                size = Size(side, side),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
        }
    }
}
