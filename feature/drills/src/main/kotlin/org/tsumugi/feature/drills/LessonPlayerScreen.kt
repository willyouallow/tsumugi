package org.tsumugi.feature.drills

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.nlp.KanaUtils
import org.tsumugi.core.nlp.LessonCurriculumCatalog.ExerciseKind

import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Download

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LessonPlayerScreen(
    onBack: () -> Unit,
    onOpenNextLesson: (String) -> Unit,
    onOpenStory: (String) -> Unit,
    onOpenKanji: (String) -> Unit,
    viewModel: LessonPlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isVoiceMissing by viewModel.audioEngine.isJapaneseVoiceMissing.collectAsStateWithLifecycle()
    val hasStudioVocabPack by viewModel.audioEngine.hasStudioVocabPack.collectAsStateWithLifecycle()
    val packDownload by viewModel.audioPackDownloader.state.collectAsStateWithLifecycle()
    val semantics = LocalTsumugiColors.current
    val context = LocalContext.current
    val step = state.currentStep
    val scrollState = rememberScrollState()
    var showExitConfirm by remember { mutableStateOf(false) }
    var showCheatSheet by remember { mutableStateOf(false) }

    val needsExitConfirm = state.currentStepIndex > 0 && step !is LessonStep.Summary
    BackHandler(enabled = needsExitConfirm) {
        showExitConfirm = true
    }

    LaunchedEffect(state.currentStepIndex) {
        scrollState.scrollTo(0)
    }

    // Smooth auto-scroll during full dialogue playback so active line stays in view
    LaunchedEffect(state.activeDialogueLineIndex) {
        val idx = state.activeDialogueLineIndex
        val totalLines = state.lesson.dialogue.size
        if (step is LessonStep.Dialogue && idx >= 0 && totalLines > 1 && scrollState.maxValue > 0) {
            val targetPx = ((idx.toFloat() / (totalLines - 1).toFloat()) * scrollState.maxValue).toInt()
            scrollState.animateScrollTo(targetPx)
        }
    }

    // Section markers for the top quick-jump strip
    val sectionAnchors = remember(state.steps) {
        buildList<Pair<String, Int>> {
            val tIdx = state.steps.indexOfFirst { it is LessonStep.Theory }
            if (tIdx >= 0) add("Теория" to tIdx)
            val dIdx = state.steps.indexOfFirst { it is LessonStep.Dialogue }
            if (dIdx >= 0) add("Диалог" to dIdx)
            val vIdx = state.steps.indexOfFirst { it is LessonStep.VocabAndKanji }
            if (vIdx >= 0) add("Слова" to vIdx)
            val eIdx = state.steps.indexOfFirst { it is LessonStep.Exercise && !it.isRetry }
            if (eIdx >= 0) add("Практика" to eIdx)
        }
    }
    val activeSectionLabel = when (step) {
        is LessonStep.Theory -> "Теория"
        is LessonStep.Dialogue -> "Диалог"
        is LessonStep.VocabAndKanji -> "Слова"
        is LessonStep.Exercise -> "Практика"
        is LessonStep.Summary -> "Итог"
        null -> ""
    }
    val canShowCheatSheet = step is LessonStep.Exercise &&
        !state.lesson.isCheckpoint &&
        (state.lesson.theorySlides.isNotEmpty() || state.resolvedGrammar.isNotEmpty())

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = { if (needsExitConfirm) showExitConfirm = true else onBack() },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Закрыть урок")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val headerTitle = when {
                            state.lesson.isCheckpoint -> state.lesson.titleRu
                            state.lesson.id.startsWith("n3_bridge_") -> "N3 · Блок ${state.lesson.number}: ${state.lesson.titleRu}"
                            else -> {
                                val cleanTitle = state.lesson.titleRu.removePrefix("Урок ${state.lesson.number} · ")
                                "Урок ${state.lesson.number} · $cleanTitle"
                            }
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val stepCaption = if (step is LessonStep.Exercise && step.isRetry) {
                            "${state.lesson.stage} · Работа над ошибками (${state.currentRetryPosition}/${state.retryStepsTotal.coerceAtLeast(1)})"
                        } else {
                            val primaryIdx = (state.steps.take(state.currentStepIndex + 1).count { it !is LessonStep.Exercise || !it.isRetry })
                                .coerceAtLeast(1)
                            "${state.lesson.stage} · Шаг $primaryIdx из ${state.primaryStepCount.coerceAtLeast(1)}"
                        }
                        Text(
                            text = stepCaption,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (canShowCheatSheet) {
                        Surface(
                            onClick = { showCheatSheet = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.MenuBook,
                                    contentDescription = "Шпаргалка урока",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = "Шпаргалка",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    } else {
                        HankoBadge(text = state.lesson.stage)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { state.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (step is LessonStep.Exercise && step.isRetry) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                if (sectionAnchors.size >= 2 && step !is LessonStep.Summary && !state.isFocusedMistakePass) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        sectionAnchors.forEach { (label, anchorIdx) ->
                            val isCurrentSec = label == activeSectionLabel
                            Surface(
                                onClick = { viewModel.jumpToStep(anchorIdx) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isCurrentSec) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrentSec) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                ),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isCurrentSec) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrentSec) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (step !is LessonStep.Summary) {
                val canAdvance = step !is LessonStep.Exercise || state.isExerciseAnswered
                val isLastBeforeSummary = state.currentStepIndex == state.steps.size - 2
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                ) {
                    Column {
                        HorizontalDivider(color = semantics.subtleBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (state.currentStepIndex > 0) {
                                OutlinedButton(
                                    onClick = viewModel::goPreviousStep,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Назад")
                                }
                            }
                            Button(
                                onClick = viewModel::goNextStep,
                                enabled = canAdvance,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Text(
                                    when {
                                        isLastBeforeSummary -> "Завершить урок"
                                        step is LessonStep.Exercise -> "Следующее задание"
                                        else -> "Далее"
                                    }
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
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
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            state.resumedFromStep?.let { resumedStep ->
                Surface(
                    color = semantics.knownMoss.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, semantics.knownMoss.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Продолжаем с шага $resumedStep из ${state.primaryStepCount}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = viewModel::restartLessonFromBeginning,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text("С начала")
                        }
                        IconButton(
                            onClick = viewModel::dismissResumedNotice,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Скрыть", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Show 1-tap Studio Vocab Audio Pack CTA when system Japanese TTS is absent & pack isn't installed
            val needsVocabOrTtsAudio = step is LessonStep.VocabAndKanji ||
                step is LessonStep.Theory ||
                (step is LessonStep.Exercise && !state.lesson.isJsonN5) ||
                (step is LessonStep.Dialogue && !viewModel.audioEngine.hasBundledCourseAudio)
            if (isVoiceMissing && !hasStudioVocabPack && needsVocabOrTtsAudio) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Text(
                                text = "Японский голос Android TTS не установлен — скачайте офлайн-аудиопак слов и каны (9.1 МБ, 2 986 записей) в 1 нажатие.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (packDownload.active) {
                            LinearProgressIndicator(
                                progress = { packDownload.progress },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                            )
                            if (packDownload.detail.isNotBlank()) {
                                Text(
                                    text = packDownload.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        packDownload.error?.let { errMsg ->
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = viewModel::downloadStudioAudioPack,
                                enabled = !packDownload.active,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Скачать аудиопак")
                            }
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                },
                            ) {
                                Text("Android TTS")
                            }
                        }
                    }
                }
            }

            if (state.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Загружаем урок...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else when (step) {
                is LessonStep.Theory -> {
                    val slideNo = step.slideIndex + 1
                    TheoryStepContent(
                        slide = step.slide,
                        slideNumber = slideNo,
                        totalSlides = state.lesson.theorySlides.size,
                        canDoRu = if (step.slideIndex == 0) state.lesson.canDoRu else "",
                        annotatedBodyRu = state.theoryBodyAnnotated[slideNo],
                        annotatedFormulaBox = state.theoryFormulaAnnotated[slideNo],
                        showPhoneticHints = state.showPhoneticHints,
                        showUnknownKanjiRuby = state.showUnknownKanjiRuby,
                        knownKanji = state.knownKanji,
                        exampleTokensByKey = state.exampleTokensByKey,
                        peekedReadings = state.peekedReadings,
                        onToggleRuby = viewModel::toggleUnknownKanjiRuby,
                        onTogglePeek = viewModel::togglePeekReading,
                        onSpeak = { jp, reading -> viewModel.speak(jp, reading) },
                        onOpenSentenceXRay = viewModel::openSentenceXRay,
                    )
                }

                is LessonStep.Dialogue -> {
                    DialogueStepContent(
                        state = state,
                        onToggleLiteral = viewModel::toggleLiteralDialogue,
                        onToggleAllPhonetics = viewModel::toggleAllPhoneticHints,
                        onToggleRuby = viewModel::toggleUnknownKanjiRuby,
                        onToggleHideTranslation = viewModel::toggleHideDialogueTranslation,
                        onToggleAudioOnly = viewModel::toggleDialogueAudioOnlyMode,
                        onToggleSlowSpeed = viewModel::toggleDialogueSlowSpeed,
                        onToggleShadowPause = viewModel::toggleDialogueShadowPause,
                        onTogglePeek = viewModel::togglePeekReading,
                        onTogglePeekLine = viewModel::togglePeekDialogueLine,
                        onInspectToken = viewModel::inspectDialogueToken,
                        onPlayAll = viewModel::playFullDialogue,
                        onSpeakLine = { jp, reading, key, rate -> viewModel.speak(jp, reading, audioKey = key, rateOverride = rate) },
                        onOpenSentenceXRay = viewModel::openSentenceXRay,
                    )
                }

                is LessonStep.VocabAndKanji -> {
                    VocabKanjiStepContent(
                        state = state,
                        onSpeak = { jp, reading -> viewModel.speak(jp, reading) },
                        onInspectKanji = viewModel::inspectKanji,
                        onMarkKnown = viewModel::markLexemeKnown,
                        onMineWord = viewModel::mineInspectedWordToFsrs,
                        onToggleHideTranslations = viewModel::toggleHideVocabTranslations,
                        onTogglePeekVocab = viewModel::togglePeekVocab,
                    )
                }

                is LessonStep.Exercise -> {
                    val speakTarget = step.exercise.audioText?.ifBlank { step.exercise.promptJp } ?: step.exercise.promptJp
                    val hasStudioForEx = remember(step.stepKey, hasStudioVocabPack) {
                        viewModel.audioEngine.hasStudioAudio(audioKey = step.exercise.audioKey, text = speakTarget)
                    }
                    ExerciseStepContent(
                        state = state,
                        step = step,
                        isVoiceMissing = isVoiceMissing,
                        hasStudioAudioForExercise = hasStudioForEx,
                        onSelectOption = viewModel::selectOption,
                        onFillChange = viewModel::onFillInputChanged,
                        onSubmitFill = viewModel::submitFillBlank,
                        onTapAvailableTile = viewModel::tapAvailableTile,
                        onRemoveBuiltTile = viewModel::removeBuiltTile,
                        onCheckTiles = viewModel::checkTileOrder,
                        onSpeakExercise = { slow -> viewModel.speakExerciseAudio(step, slow = slow) },
                        onSpeakSentence = { jp -> viewModel.speak(jp) },
                        onOpenSentenceXRay = viewModel::openSentenceXRay,
                    )
                }

                is LessonStep.Summary -> {
                    LessonSummaryContent(
                        state = state,
                        onRetryMissedOnly = viewModel::retryMissedExercisesOnly,
                        onRetryPractice = viewModel::retryPracticeSection,
                        onQueueMissedGhosts = viewModel::queueMissedToGhosts,
                        onDripTodayBatch = viewModel::dripTodayCourseBatch,
                        onQueueFsrs = viewModel::queueLessonVocabToFsrs,
                        onMarkKnownLexeme = viewModel::markLexemeKnown,
                        onInspectKanji = viewModel::inspectKanji,
                        onOpenStory = onOpenStory,
                        onOpenNextLesson = onOpenNextLesson,
                        onFinish = onBack,
                    )
                }

                null -> Unit
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // Proper bottom sheet for tapped dialogue words (always visible right under the user's thumb)
    state.inspectedWord?.let { inspected ->
        InspectedWordBottomSheet(
            inspected = inspected,
            knownKanji = state.knownKanji,
            onDismiss = viewModel::dismissInspectedWord,
            onSpeak = { jp, reading -> viewModel.speak(jp, reading) },
            onInspectKanji = { ch ->
                viewModel.dismissInspectedWord()
                viewModel.inspectKanji(ch)
            },
            onMarkKnown = { viewModel.markLexemeKnown(inspected.lexeme) },
            onMineFsrs = { viewModel.mineInspectedWordToFsrs(inspected.lexeme) },
        )
    }

    if (showCheatSheet) {
        LessonCheatSheetModal(
            lesson = state.lesson,
            grammar = state.resolvedGrammar,
            onDismiss = { showCheatSheet = false },
        )
    }

    state.inspectedKanji?.let { detail ->
        InLessonKanjiBottomSheet(
            detail = detail,
            onDismiss = viewModel::dismissInspectedKanji,
            onSpeak = { jp, reading -> viewModel.speak(jp, reading) },
            onInspectTwin = viewModel::inspectKanji,
            onMarkKnown = { viewModel.markKanjiKnown(detail.entry) },
            onMineFsrs = { viewModel.mineKanjiToFsrs(detail.entry) },
            onOpenKanjiStudio = {
                viewModel.dismissInspectedKanji()
                onOpenKanji(detail.entry.literal)
            },
        )
    }

    state.sentenceXRay?.let { xray ->
        var expandedGrammar by remember(xray.sentenceJp) { mutableStateOf<org.tsumugi.core.model.GrammarPoint?>(null) }
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissSentenceXRay,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Офлайн-разбор фразы",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    HankoBadge(
                        text = "${xray.knownContentPercent}% знакомо",
                        containerColor = semantics.knownMoss.copy(alpha = 0.16f),
                        contentColor = semantics.knownMoss,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = xray.sentenceJp,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.speak(xray.sentenceJp) }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = "Озвучить фразу",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (xray.grammarMatches.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        xray.grammarMatches.forEach { gm ->
                            HankoBadge(
                                text = "${gm.grammar.titleJp} · N${gm.grammar.jlpt}",
                                containerColor = semantics.learningIndigo.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.clickable {
                                    expandedGrammar = if (expandedGrammar?.id == gm.grammar.id) null else gm.grammar
                                },
                            )
                        }
                    }
                    expandedGrammar?.let { g ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${g.titleJp} (${g.formation})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = g.summaryRu.ifBlank { g.summaryEn },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                val nuance = g.nuanceRu.ifBlank { g.nuanceEn }
                                if (nuance.isNotBlank()) {
                                    Text(
                                        text = nuance,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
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
                                style = MaterialTheme.typography.bodyLarge,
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
                            val gloss = tok.glossRu.ifBlank { tok.glossEn }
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

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("Выйти из урока?") },
            text = { Text("Прогресс сохранён автоматически — вы сможете продолжить с текущего шага позже.") },
            confirmButton = {
                Button(
                    onClick = {
                        showExitConfirm = false
                        viewModel.audioEngine.stop()
                        onBack()
                    },
                ) { Text("Выйти") }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) { Text("Остаться") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)

@Composable
internal fun RubyTokenText(
    surface: String,
    reading: String,
    showRuby: Boolean,
    knownKanji: Set<String>,
    textStyle: TextStyle,
) {
    val hiraReading = remember(reading) { KanaUtils.katakanaToHiragana(reading.trim()) }
    val needsRuby = remember(surface, hiraReading, showRuby, knownKanji) {
        if (!showRuby || hiraReading.isBlank() || hiraReading == surface) {
            false
        } else {
            val kanjiChars = KanaUtils.extractUniqueKanji(surface)
            kanjiChars.isNotEmpty() && kanjiChars.any { it !in knownKanji }
        }
    }
    if (needsRuby) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = hiraReading,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            Text(
                text = surface,
                style = textStyle,
                fontWeight = FontWeight.SemiBold,
            )
        }
    } else {
        Text(
            text = surface,
            style = textStyle,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

internal fun parseBoldMarkdown(raw: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < raw.length) {
        val boldStart = raw.indexOf("**", i)
        val codeStart = raw.indexOf('`', i)
        val nextMarker = when {
            boldStart < 0 && codeStart < 0 -> -1
            boldStart < 0 -> codeStart
            codeStart < 0 -> boldStart
            else -> minOf(boldStart, codeStart)
        }
        if (nextMarker < 0) {
            append(raw.substring(i))
            break
        }
        if (nextMarker == boldStart) {
            val end = raw.indexOf("**", boldStart + 2)
            if (end < 0) {
                append(raw.substring(i))
                break
            }
            append(raw.substring(i, boldStart))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(raw.substring(boldStart + 2, end))
            }
            i = end + 2
        } else {
            val end = raw.indexOf('`', codeStart + 1)
            if (end < 0) {
                append(raw.substring(i))
                break
            }
            append(raw.substring(i, codeStart))
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                append(raw.substring(codeStart + 1, end))
            }
            i = end + 1
        }
    }
}
