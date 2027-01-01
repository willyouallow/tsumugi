package org.tsumugi.feature.drills

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.KanjiPracticeCanvas
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.nlp.KanaCurriculum
import org.tsumugi.core.nlp.KanaCurriculum.KanaStep
import org.tsumugi.core.nlp.KanaCurriculum.QuestionType
import org.tsumugi.core.nlp.KanaCurriculum.Script

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanaGateScreen(
    onBack: () -> Unit,
    onContinueToCourse: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: KanaGateViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showSkipDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = when (state.phase) {
                                KanaGatePhase.HUB -> "Ворота Каны · かな入門"
                                KanaGatePhase.STUDY_CARDS -> state.sessionTitleRu
                                KanaGatePhase.QUIZ -> state.sessionTitleRu
                                KanaGatePhase.SUMMARY -> "Итоги · ${state.sessionTitleRu}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.phase == KanaGatePhase.HUB) {
                            Text(
                                text = "Хирагана (${state.hiraganaCompletedCount}/${org.tsumugi.core.nlp.KanaCurriculum.hiraganaSteps.size}) · Катакана (${state.katakanaCompletedCount}/${org.tsumugi.core.nlp.KanaCurriculum.katakanaSteps.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (state.phase == KanaGatePhase.HUB) onBack() else viewModel.returnToHub()
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
    ) { innerPadding ->
        androidx.activity.compose.BackHandler(enabled = state.phase != KanaGatePhase.HUB) {
            viewModel.returnToHub()
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if ((state.isJapaneseVoiceMissing && !state.hasStudioVocabPack) || state.audioPackDownload.active) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    border = tsumugiCardBorder(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.VolumeOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = if (state.audioPackDownload.active) {
                                    state.audioPackDownload.detail.ifBlank { "Загрузка студийного аудиопака…" }
                                } else {
                                    "Нет системного японского голоса TTS. Установите офлайн-аудиопак Kokoro-82M (~9 МБ) в 1 нажатие."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                        }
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
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text("Скачать аудиопак", style = MaterialTheme.typography.labelMedium)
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
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text("Android TTS", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.phase) {
                    KanaGatePhase.HUB -> KanaHubContent(
                        state = state,
                        onSelectScript = viewModel::selectScript,
                        onStartStep = { step -> viewModel.startStep(step, skipToQuiz = false) },
                        onStartExpressTest = viewModel::startExpressTest,
                        onStartTrapRound = viewModel::startTrapBossRound,
                        onRequestSkip = { showSkipDialog = true },
                        onResetSkip = viewModel::resetSkipGate,
                        onDismissBanner = viewModel::dismissBanner,
                    )

                    KanaGatePhase.STUDY_CARDS -> KanaStudyCardsContent(
                        state = state,
                        onSelectCard = viewModel::selectStudyCard,
                        onSpeak = viewModel::speak,
                        onToggleWritingPad = viewModel::toggleWritingPad,
                        onReplayAnimation = viewModel::replayStrokeAnimation,
                        onResetPad = viewModel::resetWritingPad,
                        onStrokeEvaluated = viewModel::onStrokeEvaluated,
                        onStartPractice = viewModel::beginQuizFromStudy,
                    )

                    KanaGatePhase.QUIZ -> KanaQuizContent(
                        state = state,
                        livePreview = { raw, expected -> viewModel.liveKanaPreview(raw, expected) },
                        onSpeak = viewModel::speak,
                        onSpeakSlow = viewModel::speakSlow,
                        onSelectOption = viewModel::selectOption,
                        onTypedChange = viewModel::onTypedInputChanged,
                        onSubmitTyped = viewModel::submitTypedAnswer,
                        onNext = viewModel::nextQuestion,
                    )

                    KanaGatePhase.SUMMARY -> KanaSummaryContent(
                        state = state,
                        onRetry = {
                            when (state.quizKind) {
                                KanaQuizKind.STEP -> state.activeStep?.let { viewModel.startStep(it, skipToQuiz = true) }
                                KanaQuizKind.EXPRESS_TEST -> viewModel.startExpressTest()
                                KanaQuizKind.TRAP_HIRAGANA -> viewModel.startTrapBossRound(Script.HIRAGANA)
                                KanaQuizKind.TRAP_KATAKANA -> viewModel.startTrapBossRound(Script.KATAKANA)
                                KanaQuizKind.TRAP_ALL -> viewModel.startTrapBossRound(null)
                            }
                        },
                        onNextStep = {
                            val next = state.nextStepId?.let { KanaCurriculum.stepById(it) }
                            if (next != null) viewModel.startStep(next) else viewModel.returnToHub()
                        },
                        onBackToHub = viewModel::returnToHub,
                        onContinueToCourse = onContinueToCourse,
                    )
                }
            }
        }
    }

    if (showSkipDialog) {
        AlertDialog(
            onDismissRequest = { showSkipDialog = false },
            title = { Text("Пропустить Ворота Каны?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Если ты уже уверенно читаешь хирагану и катакану, можно открыть курс N5 без прохождения ${state.totalStepCount} шагов.\n\n" +
                        "В режиме «Авто» транскрипция и ромадзи в уроках N5+ скроются (останется подсказка по тапу). Вернуться к тренажёру Каны можно в любой момент.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSkipDialog = false
                        viewModel.skipKanaGate()
                    },
                ) { Text("Да, я знаю кану") }
            },
            dismissButton = {
                TextButton(onClick = { showSkipDialog = false }) { Text("Отмена") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KanaHubContent(
    state: KanaGateUiState,
    onSelectScript: (Script) -> Unit,
    onStartStep: (KanaStep) -> Unit,
    onStartExpressTest: () -> Unit,
    onStartTrapRound: (Script?) -> Unit,
    onRequestSkip: () -> Unit,
    onResetSkip: () -> Unit,
    onDismissBanner: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val steps = if (state.selectedScript == Script.HIRAGANA) {
        KanaCurriculum.hiraganaSteps
    } else {
        KanaCurriculum.katakanaSteps
    }
    val progressFraction = (state.completedStepCount.toFloat() / state.totalStepCount.coerceAtLeast(1)).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.bannerMessage?.let { msg ->
            item(key = "banner") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantics.knownMoss.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, semantics.knownMoss.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(text = msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismissBanner, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = "Закрыть", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Gate status hero card
        item(key = "hero") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(
                    1.dp,
                    if (state.isGatePassed) semantics.knownMoss.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (state.isGatePassed) "ВОРОТА КАНЫ ОТКРЫТЫ ✓" else "СТУПЕНЬ 0 · АЗБУКА БЕЗ РОМАДЗИ",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isGatePassed) semantics.knownMoss else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = when {
                                    state.isExpressPassed -> "Экспресс-тест сдан · Ромадзи скрыт в N5+"
                                    state.completedStepCount == state.totalStepCount -> "Все ${state.totalStepCount} шагов пройдены!"
                                    state.kanaGateSkipped -> "Ворота пропущены (можно тренироваться в любое время)"
                                    else -> "Пройди ${state.totalStepCount} микро-шагов или сдай экспресс-тест"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        HankoBadge(
                            text = "${state.completedStepCount}/${state.totalStepCount}",
                            containerColor = if (state.isGatePassed) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = if (state.isGatePassed) semantics.knownMoss else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }

                    LinearProgressIndicator(
                        progress = { if (state.isGatePassed) 1f else progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = semantics.knownMoss,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )

                    val next = state.nextRecommendedStep
                    if (next != null) {
                        Button(
                            onClick = { onStartStep(next) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Шаг ${next.order}: ${next.titleRu}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onStartExpressTest,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Тест (40)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (!state.isGatePassed) {
                            OutlinedButton(
                                onClick = onRequestSkip,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Text("Уже знаю кану", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else if (state.kanaGateSkipped && !state.isExpressPassed && state.completedStepCount < state.totalStepCount) {
                            OutlinedButton(
                                onClick = onResetSkip,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Text("Снять пропуск", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // Boss Trap rounds
        item(key = "boss_traps") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Раунд ловушек и пар на слух",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "Тренировка самых коварных знаков (シ/ツ, ソ/ン, ぬ/め, わ/れ/ね, る/ろ) и долготы звука (おばさん/おばあさん).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val hBoss = state.completedMap["kana_boss_hiragana"]
                        val kBoss = state.completedMap["kana_boss_katakana"]
                        val allBoss = state.completedMap["kana_boss_all"]
                        FilterChip(
                            selected = hBoss != null,
                            onClick = { onStartTrapRound(Script.HIRAGANA) },
                            label = { Text(if (hBoss != null) "ぬ/め Хирагана ✓" else "ぬ/め Хирагана") },
                        )
                        FilterChip(
                            selected = kBoss != null,
                            onClick = { onStartTrapRound(Script.KATAKANA) },
                            label = { Text(if (kBoss != null) "シ/ツ Катакана ✓" else "シ/ツ Катакана") },
                        )
                        FilterChip(
                            selected = allBoss != null,
                            onClick = { onStartTrapRound(null) },
                            label = { Text(if (allBoss != null) "Все + аудио ✓" else "Все + аудио") },
                        )
                    }
                }
            }
        }

        // Script switcher
        item(key = "script_switch") {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val labels = listOf(
                    Script.HIRAGANA to "Хирагана (${state.hiraganaCompletedCount}/${org.tsumugi.core.nlp.KanaCurriculum.hiraganaSteps.size})",
                    Script.KATAKANA to "Катакана (${state.katakanaCompletedCount}/${org.tsumugi.core.nlp.KanaCurriculum.katakanaSteps.size})",
                )
                labels.forEachIndexed { idx, (script, label) ->
                    SegmentedButton(
                        selected = state.selectedScript == script,
                        onClick = { onSelectScript(script) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = labels.size),
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }

        // Steps list
        items(steps, key = { it.id }) { step ->
            val completion = state.completedMap[step.completionId]
            val isNext = state.nextRecommendedStep?.id == step.id
            KanaStepCard(
                step = step,
                completion = completion,
                isCurrent = isNext,
                onClick = { onStartStep(step) },
            )
        }
    }
}

@Composable
private fun KanaStepCard(
    step: KanaStep,
    completion: org.tsumugi.core.model.LessonCompletion?,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val isDone = completion != null

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        border = BorderStroke(
            width = if (isCurrent) 1.5.dp else 1.dp,
            color = when {
                isCurrent -> MaterialTheme.colorScheme.primary
                isDone -> semantics.knownMoss.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isDone -> semantics.knownMoss
                            isCurrent -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isDone) {
                    Icon(Icons.Outlined.Check, contentDescription = "Пройден", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                } else {
                    Text(
                        text = "${step.order}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = step.titleRu,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = step.subtitleRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (completion != null) {
                HankoBadge(
                    text = "✓ ${completion.bestScorePercent}%",
                    containerColor = semantics.knownMoss.copy(alpha = 0.2f),
                    contentColor = semantics.knownMoss,
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KanaStudyCardsContent(
    state: KanaGateUiState,
    onSelectCard: (Int) -> Unit,
    onSpeak: (String) -> Unit,
    onToggleWritingPad: () -> Unit,
    onReplayAnimation: () -> Unit,
    onResetPad: () -> Unit,
    onStrokeEvaluated: (Boolean, Boolean) -> Unit,
    onStartPractice: () -> Unit,
) {
    val step = state.activeStep ?: return
    val semantics = LocalTsumugiColors.current

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = step.subtitleRu,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (step.kind == KanaCurriculum.StepKind.SOKUON_LONG) {
                // Rule + minimal pairs listenable cards
                step.chars.forEach { info ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${info.kana}  ·  ${info.ruSound}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(text = info.mnemonicRu, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Text(
                    text = "Послушай разницу (нажми на слово):",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                val pairs = KanaCurriculum.minimalPairs.filter {
                    val isKata = it.a.kana.any { c -> c in '\u30A0'..'\u30FF' }
                    (step.script == Script.KATAKANA) == isKata
                }
                pairs.forEach { pair ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(pair.a, pair.b).forEach { w ->
                                    Surface(
                                        onClick = { onSpeak(w.kana) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(w.kana, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                                Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                            }
                                            Text("${w.romaji} — ${w.meaningRu}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            Text(pair.hintRu, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            } else {
                // Character selector chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    step.chars.forEachIndexed { idx, ch ->
                        val selected = idx == state.studyIndex
                        val traced = ch.kana in state.tracedChars
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCard(idx) },
                            label = {
                                Text(
                                    text = if (traced) "${ch.kana} ✓" else ch.kana,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                        )
                    }
                }

                // Active character study card
                val current = state.currentStudyChar
                if (current != null) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = current.kana,
                                fontSize = if (current.kana.length == 1) 76.sp else 56.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable { onSpeak(current.kana) },
                            )
                            Text(
                                text = "${current.romaji}  ·  «${current.ruSound}»",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                            if (current.mnemonicRu.isNotBlank()) {
                                Text(
                                    text = current.mnemonicRu,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(onClick = { onSpeak(current.kana) }) {
                                    Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Озвучить")
                                }
                                if (current.kana.length == 1) {
                                    OutlinedButton(onClick = onToggleWritingPad) {
                                        Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (state.showWritingPad) "Скрыть пропись" else "Пропись")
                                    }
                                }
                            }

                            if (state.showWritingPad && state.strokeData != null) {
                                Spacer(Modifier.height(4.dp))
                                KanjiPracticeCanvas(
                                    strokeData = state.strokeData,
                                    guideMode = state.guideMode,
                                    completedStrokes = state.completedStrokes,
                                    animateTrigger = state.animateTrigger,
                                    onStrokeEvaluated = onStrokeEvaluated,
                                    modifier = Modifier.fillMaxWidth(0.76f),
                                )
                                state.strokeFeedback?.let { fb ->
                                    Text(
                                        text = fb,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (fb.contains("✓")) semantics.knownMoss else MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = onReplayAnimation) {
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Анимация")
                                    }
                                    TextButton(onClick = onResetPad) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Сначала")
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        OutlinedButton(
                            onClick = { onSelectCard(state.studyIndex - 1) },
                            enabled = state.studyIndex > 0,
                        ) {
                            Text("← Предыдущий")
                        }
                        OutlinedButton(
                            onClick = { onSelectCard(state.studyIndex + 1) },
                            enabled = state.studyIndex < step.chars.lastIndex,
                        ) {
                            Text("Следующий →")
                        }
                    }
                }

                // Example words for this step
                if (step.words.isNotEmpty()) {
                    Text(
                        text = "Слова из пройденных знаков:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        step.words.forEach { w ->
                            Surface(
                                onClick = { onSpeak(w.kana) },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = tsumugiCardBorder(),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(w.kana, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${w.romaji} · ${w.meaningRu}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky bottom CTA
        Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onStartPractice,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .height(48.dp),
            ) {
                Text("Начать практику →", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun KanaQuizContent(
    state: KanaGateUiState,
    livePreview: (String, String) -> String,
    onSpeak: (String) -> Unit,
    onSpeakSlow: (String) -> Unit,
    onSelectOption: (Int) -> Unit,
    onTypedChange: (String) -> Unit,
    onSubmitTyped: () -> Unit,
    onNext: () -> Unit,
) {
    val q = state.currentQuestion ?: return
    val semantics = LocalTsumugiColors.current

    Column(modifier = Modifier.fillMaxSize()) {
        LinearProgressIndicator(
            progress = { state.quizProgressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp),
            color = if (state.isRetryPhase) MaterialTheme.colorScheme.tertiary else semantics.knownMoss,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HankoBadge(
                    text = when {
                        state.isRetryPhase -> "РАБОТА НАД ОШИБКАМИ"
                        q.type == QuestionType.TRAP -> "ЛОВУШКА"
                        q.type == QuestionType.LISTEN -> "АУДИРОВАНИЕ"
                        q.type == QuestionType.MINIMAL_PAIR -> "НА СЛУХ · ПАРА"
                        q.type == QuestionType.TYPE -> "ВВОД (ROMAJI / КАНА)"
                        else -> "ВОПРОС ${state.currentQuestionIndex + 1} / ${state.questions.size}"
                    },
                    containerColor = if (state.isRetryPhase || q.type == QuestionType.TRAP) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (state.isRetryPhase || q.type == QuestionType.TRAP) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                )
                Text(
                    text = "${state.currentQuestionIndex + 1} / ${state.questions.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = q.instructionRu,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            // Main prompt card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (q.prompt.isNotBlank()) {
                        Text(
                            text = q.prompt,
                            fontSize = when {
                                q.prompt.length <= 2 -> 64.sp
                                q.prompt.length <= 5 -> 40.sp
                                else -> 30.sp
                            },
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                    }
                    val audio = q.audioText
                    if (audio != null && (q.type == QuestionType.LISTEN || q.type == QuestionType.MINIMAL_PAIR || state.isAnswered)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { onSpeak(audio) }) {
                                Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Слушать")
                            }
                            if (q.type == QuestionType.MINIMAL_PAIR || q.type == QuestionType.LISTEN) {
                                OutlinedButton(onClick = { onSpeakSlow(audio) }) {
                                    Text("0.7×")
                                }
                            }
                        }
                    }
                }
            }

            // Answer controls
            if (q.isTyping) {
                val preview = livePreview(state.typedInput, q.expectedKana)
                OutlinedTextField(
                    value = state.typedInput,
                    onValueChange = onTypedChange,
                    enabled = !state.isAnswered,
                    singleLine = true,
                    label = { Text("Ромадзи или кана (напр. shi, koohii)") },
                    supportingText = if (preview.isNotBlank() && preview != state.typedInput) {
                        { Text("→ $preview") }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSubmitTyped() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!state.isAnswered) {
                    Button(
                        onClick = onSubmitTyped,
                        enabled = state.typedInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Text("Проверить", fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    q.options.forEachIndexed { idx, opt ->
                        val isSelected = state.selectedOptionIndex == idx
                        val isCorrectOpt = idx == q.correctIndex
                        val borderColor = when {
                            !state.isAnswered -> MaterialTheme.colorScheme.outlineVariant
                            isCorrectOpt -> semantics.knownMoss
                            isSelected -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                        val bgColor = when {
                            !state.isAnswered -> MaterialTheme.colorScheme.surface
                            isCorrectOpt -> semantics.knownMoss.copy(alpha = 0.16f)
                            isSelected -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.surface
                        }
                        Card(
                            onClick = { onSelectOption(idx) },
                            enabled = !state.isAnswered,
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = bgColor, disabledContainerColor = bgColor),
                            border = BorderStroke(if (state.isAnswered && (isCorrectOpt || isSelected)) 1.8.dp else 1.dp, borderColor),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = opt,
                                style = if (opt.length <= 3) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp, horizontal = 14.dp),
                            )
                        }
                    }
                }
            }

            // Explanation banner after answer
            if (state.isAnswered) {
                val ok = state.isCurrentCorrect == true
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (ok) semantics.knownMoss.copy(alpha = 0.15f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, if (ok) semantics.knownMoss else MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (ok) "Верно! ✓" else "Не совсем — вернёмся к этому знаку в конце",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (ok) semantics.knownMoss else MaterialTheme.colorScheme.error,
                        )
                        Text(text = q.explanationRu, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        if (state.isAnswered) {
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onNext,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(48.dp),
                ) {
                    Text(
                        text = if (state.currentQuestionIndex + 1 >= state.questions.size) "К итогам →" else "Дальше →",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun KanaSummaryContent(
    state: KanaGateUiState,
    onRetry: () -> Unit,
    onNextStep: () -> Unit,
    onBackToHub: () -> Unit,
    onContinueToCourse: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = if (state.passed) "花" else "道",
            fontSize = 54.sp,
            color = if (state.passed) semantics.knownMoss else MaterialTheme.colorScheme.primary,
        )
        Text(
            text = if (state.passed) "Отличный результат!" else "Нужно ещё немного практики",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Точность с первой попытки: ${state.scorePercent}% (${state.firstPassCorrect}/${state.firstPassTotal}) · Порог: ${state.passThresholdPercent}%",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        if (state.justUnlockedGate) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = semantics.knownMoss.copy(alpha = 0.16f)),
                border = BorderStroke(1.2.dp, semantics.knownMoss),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Ворота Каны открыты!",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = semantics.knownMoss,
                    )
                    Text(
                        text = "Ты читаешь кану самостоятельно. В уроках N5+ ромадзи теперь скрыт по умолчанию — остаётся фуригана и кнопка «Показать чтение» по тапу.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        if (state.justUnlockedGate || (state.passed && state.quizKind == KanaQuizKind.EXPRESS_TEST)) {
            Button(
                onClick = onContinueToCourse,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("Перейти к курсу N5 →", fontWeight = FontWeight.SemiBold)
            }
        } else if (state.passed && state.nextStepId != null && state.quizKind == KanaQuizKind.STEP) {
            val next = KanaCurriculum.stepById(state.nextStepId)
            Button(
                onClick = onNextStep,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("Следующий шаг: ${next?.titleRu ?: "Дальше"}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (!state.passed) {
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("Пройти ещё раз", fontWeight = FontWeight.SemiBold)
            }
        } else {
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Повторить раунд")
            }
        }

        TextButton(onClick = onBackToHub) {
            Text("К списку шагов Каны")
        }
    }
}
