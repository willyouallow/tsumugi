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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.KanjiPracticeCanvas
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PitchAccentDiagram
import org.tsumugi.core.designsystem.PracticeGuideMode
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.nlp.KanaUtils
import org.tsumugi.core.nlp.LessonCurriculumCatalog.ExerciseKind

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
    val semantics = LocalTsumugiColors.current
    val context = LocalContext.current
    val step = state.currentStep
    val scrollState = rememberScrollState()
    var showExitConfirm by remember { mutableStateOf(false) }

    val needsExitConfirm = state.currentStepIndex > 0 && step !is LessonStep.Summary
    BackHandler(enabled = needsExitConfirm) {
        showExitConfirm = true
    }

    LaunchedEffect(state.currentStepIndex) {
        scrollState.scrollTo(0)
    }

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
                        val headerTitle = if (state.lesson.isCheckpoint) {
                            state.lesson.titleRu
                        } else {
                            val cleanTitle = state.lesson.titleRu.removePrefix("Урок ${state.lesson.number} · ")
                            "Урок ${state.lesson.number} · $cleanTitle"
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${state.lesson.stage} · Шаг ${state.currentStepIndex + 1} из ${state.steps.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HankoBadge(text = state.lesson.stage)
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { state.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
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
            if (isVoiceMissing && !viewModel.audioEngine.hasBundledCourseAudio && (step is LessonStep.Dialogue || (step is LessonStep.Exercise && step.exercise.kind == ExerciseKind.LISTENING))) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Text(
                            text = "На телефоне не установлен японский голос TTS.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            },
                        ) {
                            Text("Установить")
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
                    )
                }

                is LessonStep.Dialogue -> {
                    DialogueStepContent(
                        state = state,
                        onToggleLiteral = viewModel::toggleLiteralDialogue,
                        onToggleAllPhonetics = viewModel::toggleAllPhoneticHints,
                        onToggleRuby = viewModel::toggleUnknownKanjiRuby,
                        onTogglePeek = viewModel::togglePeekReading,
                        onInspectToken = viewModel::inspectDialogueToken,
                        onInspectKanji = viewModel::inspectKanji,
                        onDismissInspect = viewModel::dismissInspectedWord,
                        onMarkKnown = viewModel::markLexemeKnown,
                        onMineWord = viewModel::mineInspectedWordToFsrs,
                        onPlayAll = viewModel::playFullDialogue,
                        onSpeakLine = { jp, reading, key -> viewModel.speak(jp, reading, audioKey = key) },
                        onOpenSentenceXRay = viewModel::openSentenceXRay,
                    )
                }

                is LessonStep.VocabAndKanji -> {
                    VocabKanjiStepContent(
                        state = state,
                        onSpeak = { jp, reading -> viewModel.speak(jp, reading) },
                        onInspectKanji = viewModel::inspectKanji,
                        onMarkKnown = viewModel::markLexemeKnown,
                    )
                }

                is LessonStep.Exercise -> {
                    ExerciseStepContent(
                        state = state,
                        step = step,
                        isVoiceMissing = isVoiceMissing,
                        onSelectOption = viewModel::selectOption,
                        onFillChange = viewModel::onFillInputChanged,
                        onSubmitFill = viewModel::submitFillBlank,
                        onTapAvailableTile = viewModel::tapAvailableTile,
                        onRemoveBuiltTile = viewModel::removeBuiltTile,
                        onCheckTiles = viewModel::checkTileOrder,
                        onSpeak = { jp -> viewModel.speak(jp) },
                        onSpeakSlow = { jp -> viewModel.audioEngine.speak(jp, rateOverride = 0.72f) },
                    )
                }

                is LessonStep.Summary -> {
                    LessonSummaryContent(
                        state = state,
                        onRetryPractice = viewModel::retryPracticeSection,
                        onDripTodayBatch = viewModel::dripTodayCourseBatch,
                        onQueueFsrs = viewModel::queueLessonVocabToFsrs,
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
            title = { Text("Прервать урок?") },
            text = { Text("Текущие ответы этого прохождения не сохранятся. Выйти к карте курса?") },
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
                TextButton(onClick = { showExitConfirm = false }) { Text("Продолжить") }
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
