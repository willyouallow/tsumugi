package org.tsumugi.feature.drills

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.nlp.ChokaiAndOutputCatalog

// ============================================================================
// 1. PODCAST / BLIND LISTENING & EXAM 聴解 STUDIO
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PodcastChokaiStudioPanel(
    viewModel: PodcastChokaiViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = state.activeTab) {
            Tab(
                selected = state.activeTab == 0,
                onClick = { viewModel.selectTab(0) },
                text = { Text("Подкаст (${state.tracks.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
            Tab(
                selected = state.activeTab == 1,
                onClick = { viewModel.selectTab(1) },
                text = { Text("Экзамен 聴解 (${ChokaiAndOutputCatalog.chokaiDialogues.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.activeTab == 0) {
                PodcastPlaylistTab(state = state, viewModel = viewModel)
            } else {
                ExamChokaiTab(state = state, viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PodcastPlaylistTab(
    state: PodcastChokaiUiState,
    viewModel: PodcastChokaiViewModel,
) {
    val semantics = LocalTsumugiColors.current

    // Header badge + category filter
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Плейлист курса (Офлайн)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (state.bundledAudioCount > 0) {
                    HankoBadge(
                        text = "Аудио · ${state.bundledAudioCount}",
                        containerColor = semantics.knownMoss.copy(alpha = 0.16f),
                        contentColor = semantics.knownMoss,
                    )
                }
            }

            // Category chips: N5 / N4 / Рассказы / N3–N2
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "N5" to "N5 (25)",
                    "N4" to "N4 (22)",
                    "STORY" to "Рассказы (10)",
                    "N3_N2" to "N3–N2 (12)",
                ).forEach { (cat, label) ->
                    FilterChip(
                        selected = state.categoryFilter == cat,
                        onClick = { viewModel.setCategoryFilter(cat) },
                        label = { Text(label) },
                    )
                }
            }

            // Speed & training toggles
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(0.75f to "0.75×", 1.0f to "1.0×", 1.25f to "1.25×").forEach { (spd, lbl) ->
                    FilterChip(
                        selected = kotlin.math.abs(state.playbackSpeed - spd) < 0.05f,
                        onClick = { viewModel.setPlaybackSpeed(spd) },
                        label = { Text(lbl) },
                    )
                }
                FilterChip(
                    selected = state.blindListeningMode,
                    onClick = viewModel::toggleBlindMode,
                    leadingIcon = {
                        Icon(
                            if (state.blindListeningMode) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Слепое слушание") },
                )
                FilterChip(
                    selected = state.shadowingPauseMode,
                    onClick = viewModel::toggleShadowingPause,
                    label = { Text("Пауза +3с") },
                )
                FilterChip(
                    selected = state.repeatLineMode,
                    onClick = viewModel::toggleRepeatLine,
                    label = { Text("Повтор строки") },
                )
            }
        }
    }

    // Horizontal track selector strip
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.filteredTracks.forEach { track ->
            val selected = track.id == state.activeTrack?.id
            FilterChip(
                selected = selected,
                onClick = { viewModel.selectTrack(track.id) },
                label = { Text(track.badge) },
            )
        }
    }

    val activeTrack = state.activeTrack
    val context = androidx.compose.ui.platform.LocalContext.current
    val commuteState by org.tsumugi.core.audio.CommuteAudioController.state.collectAsStateWithLifecycle()
    val notifPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.toggleBackgroundCommute(context, notificationsDenied = !granted)
    }
    if (activeTrack != null) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = tsumugiCardBorder(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = activeTrack.titleRu,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = activeTrack.subtitleRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = viewModel::togglePlayTrack,
                        enabled = !commuteState.isActive || state.isPlaying,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (state.isPlaying) "Стоп"
                            else if (state.blindListeningMode) "Вслепую"
                            else "Слушать",
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (commuteState.isActive) {
                                viewModel.toggleBackgroundCommute(context)
                            } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    context,
                                    android.Manifest.permission.POST_NOTIFICATIONS,
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) {
                                notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.toggleBackgroundCommute(context)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            if (commuteState.isActive) Icons.Outlined.Stop else Icons.Outlined.Headphones,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (commuteState.isActive) {
                                "Стоп фон (${commuteState.lineIndex + 1}/${commuteState.totalLines})"
                            } else {
                                "Фон · Плейлист"
                            },
                            maxLines = 1,
                        )
                    }
                }
                if (commuteState.isActive && commuteState.currentJp.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${if (commuteState.isPaused) "На паузе" else "Играет в фоне"} · ${commuteState.trackTitle}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = commuteState.currentJp,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                state.statusNotice?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.labelMedium,
                        color = semantics.knownMoss,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Track lines
        activeTrack.lines.forEachIndexed { idx, line ->
            val isActive = state.activeLineIndex == idx
            val isRevealed = !state.blindListeningMode || idx in state.revealedBlindLines
            Card(
                onClick = {
                    if (state.blindListeningMode && idx !in state.revealedBlindLines) {
                        viewModel.revealBlindLine(idx)
                    } else {
                        viewModel.playSingleLine(idx)
                    }
                },
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(
                    width = if (isActive) 1.5.dp else 1.dp,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${idx + 1}. ${line.speaker}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (isRevealed) {
                            Text(
                                text = line.jp,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            if (line.reading.isNotBlank() && line.reading != line.jp) {
                                Text(
                                    text = line.reading,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = line.ru,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = "Текст скрыт — прослушайте и нажмите, чтобы открыть расшифровку",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.playSingleLine(idx) }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = "Озвучить",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamChokaiTab(
    state: PodcastChokaiUiState,
    viewModel: PodcastChokaiViewModel,
) {
    val semantics = LocalTsumugiColors.current

    // Filter + progress summary
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Экзаменационное аудирование 聴解",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                HankoBadge(
                    text = "${state.chokaiCorrectIds.size}/${ChokaiAndOutputCatalog.chokaiDialogues.size} ✓",
                    containerColor = semantics.knownMoss.copy(alpha = 0.16f),
                    contentColor = semantics.knownMoss,
                )
            }
            Text(
                text = "Диалоги и быстрые ответы JLPT. Слушайте, как меняются планы собеседников. Текст откроется после ответа.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val chokaiAll = ChokaiAndOutputCatalog.chokaiDialogues
            val chokaiN5 = chokaiAll.count { it.jlpt == 5 }
            val chokaiN4 = chokaiAll.count { it.jlpt == 4 }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Все (${chokaiAll.size})", 5 to "N5 ($chokaiN5)", 4 to "N4 ($chokaiN4)").forEach { (lvl, lbl) ->
                    FilterChip(
                        selected = state.chokaiLevelFilter == lvl,
                        onClick = { viewModel.setChokaiLevelFilter(lvl) },
                        label = { Text(lbl) },
                    )
                }
            }
        }
    }

    // Dialogue selector chips
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.filteredChokai.forEachIndexed { idx, dlg ->
            val done = dlg.id in state.chokaiCorrectIds
            FilterChip(
                selected = idx == state.activeChokaiIndex,
                onClick = { viewModel.selectChokaiDialogue(idx) },
                label = { Text("N${dlg.jlpt} #${idx + 1}${if (done) " ✓" else ""}") },
            )
        }
    }

    val dlg = state.currentChokai ?: return
    val isAnswered = state.chokaiSelectedOption != null

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dlg.titleRu,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                HankoBadge(text = "JLPT N${dlg.jlpt}")
            }
            Text(
                text = dlg.settingRu,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = viewModel::playChokaiDialogue,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        if (state.isChokaiPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            state.chokaiCountdownSeconds > 0 -> "Подумайте: ${state.chokaiCountdownSeconds}…"
                            state.isChokaiPlaying -> "Реплика ${state.chokaiActiveLineIndex + 1}/${dlg.lines.size + 1} · Стоп"
                            else -> "Слушать задание 聴解"
                        }
                    )
                }
                if (!state.chokaiOptionsReady && !state.isChokaiPlaying) {
                    OutlinedButton(onClick = viewModel::unlockChokaiOptionsNow) {
                        Text("К вопросу")
                    }
                }
            }

            if (state.chokaiCountdownSeconds > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "⏳ Пауза на осмысление (как на реальном JLPT): ${state.chokaiCountdownSeconds} сек…",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (state.chokaiOptionsReady) {
                HorizontalDivider()
                Text(
                    text = "Вопрос: ${dlg.questionJp}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = dlg.questionRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                dlg.options.forEachIndexed { optIdx, optText ->
                    val isSelected = state.chokaiSelectedOption == optIdx
                    val isCorrect = optIdx == dlg.correctIndex
                    val borderColor = when {
                        !isAnswered -> MaterialTheme.colorScheme.outlineVariant
                        isCorrect -> semantics.knownMoss
                        isSelected -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    val bgColor = when {
                        !isAnswered -> MaterialTheme.colorScheme.surfaceContainerLowest
                        isCorrect -> semantics.knownMoss.copy(alpha = 0.14f)
                        isSelected -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                        else -> MaterialTheme.colorScheme.surface
                    }
                    Surface(
                        onClick = { viewModel.submitChokaiOption(optIdx) },
                        enabled = !isAnswered,
                        shape = RoundedCornerShape(12.dp),
                        color = bgColor,
                        border = BorderStroke(if (isSelected || (isAnswered && isCorrect)) 1.5.dp else 1.dp, borderColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "${optIdx + 1}) $optText",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isAnswered && isCorrect) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }

            if (isAnswered) {
                val won = state.chokaiSelectedOption == dlg.correctIndex
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (won) semantics.knownMoss.copy(alpha = 0.14f) else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (won) "✓ Верно!" else "✕ Ошибка — разберём ловушку",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (won) semantics.knownMoss else MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = "Ловушка JLPT: ${dlg.trapRu}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = dlg.explanationRu,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                TextButton(
                    onClick = viewModel::toggleChokaiTranscript,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Text(if (state.chokaiTranscriptExpanded) "Скрыть расшифровку ▲" else "Показать полный скрипт диалога ▼")
                }

                if (state.chokaiTranscriptExpanded) {
                    dlg.lines.forEachIndexed { idx, line ->
                        Surface(
                            onClick = { viewModel.speakChokaiLine(idx) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(line.speaker, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    val parts = remember(line) { line.rubyParts() }
                                    if (parts.isEmpty()) {
                                        Text(line.jp, style = MaterialTheme.typography.bodyMedium)
                                        if (line.jp != line.reading) {
                                            Text(line.reading, style = MaterialTheme.typography.bodySmall)
                                        }
                                    } else {
                                        FlowRow(itemVerticalAlignment = Alignment.Bottom) {
                                            parts.forEach { part ->
                                                RubyTokenText(
                                                    surface = part.surface,
                                                    reading = part.reading,
                                                    showRuby = true,
                                                    knownKanji = emptySet(),
                                                    textStyle = MaterialTheme.typography.bodyMedium,
                                                )
                                            }
                                        }
                                    }
                                    Text(line.ru, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2. ACTIVE OUTPUT STUDIO (RU -> JP + MINI-DIARY 日記 + BYOK AI ROLEPLAY)
// ============================================================================

@Composable
fun ActiveOutputStudioPanel(
    viewModel: ActiveOutputViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val visibleTabIndex = if (!state.aiEnabled && state.activeTab >= 2) 0 else state.activeTab

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = visibleTabIndex) {
            Tab(
                selected = visibleTabIndex == 0,
                onClick = { viewModel.selectTab(0) },
                text = { Text("Перевод RU→JP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
            Tab(
                selected = visibleTabIndex == 1,
                onClick = { viewModel.selectTab(1) },
                text = { Text("Дневник 日記", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
            if (state.aiEnabled) {
                Tab(
                    selected = visibleTabIndex == 2,
                    onClick = { viewModel.selectTab(2) },
                    text = { Text("AI Диалог", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (visibleTabIndex) {
                0 -> RuToJpTranslationTab(state = state, viewModel = viewModel)
                1 -> MiniDiaryTab(state = state, viewModel = viewModel)
                else -> AiRoleplayTab(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun RuToJpTranslationTab(
    state: ActiveOutputUiState,
    viewModel: ActiveOutputViewModel,
) {
    val semantics = LocalTsumugiColors.current

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Активный перевод RU → JP (Офлайн)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                HankoBadge(
                    text = "${state.drillCompletedIds.size}/${ChokaiAndOutputCatalog.translationDrills.size} ✓",
                    containerColor = semantics.knownMoss.copy(alpha = 0.16f),
                    contentColor = semantics.knownMoss,
                )
            }
            val drillsAll = ChokaiAndOutputCatalog.translationDrills
            val drillsN5 = drillsAll.count { it.jlpt == 5 }
            val drillsN4 = drillsAll.count { it.jlpt == 4 }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0 to "Все (${drillsAll.size})", 5 to "N5 ($drillsN5)", 4 to "N4 ($drillsN4)").forEach { (lvl, lbl) ->
                    FilterChip(
                        selected = state.drillJlptFilter == lvl,
                        onClick = { viewModel.setDrillJlptFilter(lvl) },
                        label = { Text(lbl) },
                    )
                }
                FilterChip(
                    selected = state.convertRomajiLive,
                    onClick = viewModel::toggleRomajiLive,
                    label = { Text("Ромадзи→かな") },
                )
            }
        }
    }

    val drill = state.currentDrill ?: return

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${drill.moduleTitleRu} · #${state.activeDrillIndex + 1}/${state.filteredDrills.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                HankoBadge(text = "N${drill.jlpt}")
            }
            Text(
                text = drill.promptRu,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Подсказка: ${drill.grammarHintRu}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = state.drillInput,
                onValueChange = viewModel::updateDrillInput,
                label = { Text("Введите перевод по-японски (ромадзи или кана/кандзи)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { viewModel.stepDrill(-1) },
                    enabled = state.activeDrillIndex > 0,
                ) {
                    Text("◀")
                }
                Button(
                    onClick = viewModel::checkCurrentDrill,
                    enabled = state.drillInput.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Проверить перевод")
                }
                OutlinedButton(
                    onClick = { viewModel.stepDrill(1) },
                    enabled = state.activeDrillIndex < state.filteredDrills.lastIndex,
                ) {
                    Text("▶")
                }
            }

            state.drillEvaluation?.let { eval ->
                val passed = eval.scorePercent >= 70
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (passed) semantics.knownMoss.copy(alpha = 0.14f) else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = when {
                                eval.isExactMatch -> "★ Идеальное совпадение! 100%"
                                passed -> "✓ Отлично! Чек-лист: ${eval.scorePercent}%"
                                else -> "Почти готово — чек-лист: ${eval.scorePercent}%"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (passed) semantics.knownMoss else MaterialTheme.colorScheme.tertiary,
                        )
                        eval.passedChecks.forEach { (label, ok) ->
                            Text(
                                text = "${if (ok) "✓" else "✕"} $label",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ok) semantics.knownMoss else MaterialTheme.colorScheme.error,
                            )
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Эталон:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(drill.modelJp, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                                Text(drill.modelReading, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.speakJapanese(drill.modelJp, drill.modelReading) }) {
                                Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Озвучить эталон")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniDiaryTab(
    state: ActiveOutputUiState,
    viewModel: ActiveOutputViewModel,
) {
    val semantics = LocalTsumugiColors.current
    val prompt = state.currentDiaryPrompt
    val checks = ChokaiAndOutputCatalog.evaluateDiaryChecklist(state.diaryText, prompt)
    val passedCount = checks.count { it.second }

    // Module picker strip
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChokaiAndOutputCatalog.diaryPrompts.forEachIndexed { idx, p ->
            val hasSaved = state.savedDiaries[p.moduleId]?.isNotBlank() == true
            FilterChip(
                selected = idx == state.activeDiaryIndex,
                onClick = { viewModel.selectDiaryPrompt(idx) },
                label = { Text("${p.moduleId.uppercase().replace("_", " ")}${if (hasSaved) " ✓" else ""}") },
            )
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = prompt.titleRu,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                HankoBadge(
                    text = "$passedCount/${checks.size} ✓",
                    containerColor = if (passedCount == checks.size) semantics.knownMoss.copy(alpha = 0.18f) else MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = if (passedCount == checks.size) semantics.knownMoss else MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Text(
                text = prompt.promptRu,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Live checklist
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Чек-лист целевых конструкций (обновляется в реальном времени):",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    checks.forEach { (item, ok) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = if (ok) semantics.knownMoss else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = item.labelRu,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ok) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (ok) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.diaryText,
                onValueChange = viewModel::updateDiaryText,
                label = { Text("Ваша запись в дневник 日記 (2–4 предложения)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                maxLines = 8,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = viewModel::saveCurrentDiary,
                    enabled = state.diaryText.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Сохранить 日記")
                }
                OutlinedButton(onClick = viewModel::toggleModelDiary) {
                    Text(if (state.showModelDiary) "Скрыть пример" else "Пример")
                }
            }

            state.diaryNotice?.let { notice ->
                Text(
                    text = notice,
                    style = MaterialTheme.typography.labelMedium,
                    color = semantics.knownMoss,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (state.showModelDiary) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Образец дневника:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(prompt.modelDiaryJp, style = MaterialTheme.typography.bodyMedium)
                            Text(prompt.modelDiaryRu, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { viewModel.speakJapanese(prompt.modelDiaryJp) }) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Озвучить пример")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiRoleplayTab(
    state: ActiveOutputUiState,
    viewModel: ActiveOutputViewModel,
) {
    if (!state.aiEnabled) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = tsumugiCardBorder(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "AI Ролевой диалог с Юки (BYOK Opt-in)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "Tsumugi работает полностью офлайн без телеметрии и подписок. Этот режим добровольный: если хотите тренировать живую переписку по лексике любого урока N5/N4 с мягким разбором ошибок, подключите свой OpenAI-совместимый ключ или локальный Ollama в разделе Прогресс → Настройки → Про-настройки → AI Сэнсэй (BYOK).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Пока AI выключен — сетевые запросы не выполняются, а вкладки «Перевод RU→JP» и «Дневник 日記» полностью работают 100% офлайн!",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        return
    }

    // Lesson topic picker
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.roleplayLessons.forEach { opt ->
            FilterChip(
                selected = opt.id == state.currentRoleplayLesson?.id,
                onClick = { viewModel.selectRoleplayLesson(opt.id) },
                label = { Text(opt.labelRu, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }

    // Chat turns
    state.roleplayMessages.forEach { turn ->
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (turn.isUser) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = tsumugiCardBorder(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (turn.isUser) "Вы" else "Юки (AI Собеседник)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(text = turn.text, style = MaterialTheme.typography.bodyMedium)
                }
                if (!turn.isUser) {
                    IconButton(
                        onClick = {
                            val firstJp = turn.text.lines().firstOrNull { !it.trim().startsWith("Разбор:") && !it.trim().startsWith("✏️") }.orEmpty()
                            viewModel.speakJapanese(firstJp)
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Озвучить")
                    }
                }
            }
        }
    }

    state.roleplayError?.let { err ->
        Text(
            text = "$err",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = state.roleplayInput,
            onValueChange = viewModel::updateRoleplayInput,
            label = { Text("Ответьте Юки по-японски…") },
            modifier = Modifier.weight(1f),
            maxLines = 3,
        )
        Button(
            onClick = viewModel::sendRoleplayMessage,
            enabled = state.roleplayInput.isNotBlank() && !state.isRoleplaySending,
            contentPadding = PaddingValues(14.dp),
        ) {
            if (state.isRoleplaySending) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Отправить")
            }
        }
    }
}
