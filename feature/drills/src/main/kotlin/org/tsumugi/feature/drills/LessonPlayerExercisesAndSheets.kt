package org.tsumugi.feature.drills

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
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
import org.tsumugi.core.nlp.LessonDrillBuilder

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ExerciseStepContent(
    state: LessonPlayerUiState,
    step: LessonStep.Exercise,
    isVoiceMissing: Boolean,
    hasStudioAudioForExercise: Boolean,
    onSelectOption: (Int) -> Unit,
    onFillChange: (String) -> Unit,
    onSubmitFill: () -> Unit,
    onTapAvailableTile: (Pair<Int, String>) -> Unit,
    onRemoveBuiltTile: (Pair<Int, String>) -> Unit,
    onCheckTiles: () -> Unit,
    onSpeakExercise: (Boolean) -> Unit,
    onSpeakSentence: (String) -> Unit,
    onOpenSentenceXRay: (String) -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val ex = step.exercise
    val totalEx = state.firstPassExerciseCount.coerceAtLeast(1)
    var revealListeningFallback by remember(step.stepKey) { mutableStateOf(false) }
    var showHint by remember(step.stepKey) { mutableStateOf(false) }

    val phaseTag = when {
        step.isRetry && state.isFocusedMistakePass ->
            "ПОВТОР ОШИБОК · ${state.currentRetryPosition}/${state.retryStepsTotal.coerceAtLeast(1)}"
        step.isRetry ->
            "РАБОТА НАД ОШИБКАМИ · ${state.currentRetryPosition}/${state.retryStepsTotal.coerceAtLeast(1)}"
        ex.phase == "A" -> "練習A · АВТОМАТИЗМ · ${step.exerciseIndex + 1}/$totalEx"
        ex.phase == "C" -> "練習C · КОНТЕКСТ · ${step.exerciseIndex + 1}/$totalEx"
        else -> "練習B · ГРАММАТИКА · ${step.exerciseIndex + 1}/$totalEx"
    }
    val kindSuffix = when (ex.kind) {
        ExerciseKind.CHOICE -> "ВЫБОР"
        ExerciseKind.FILL_BLANK -> "ВВОД"
        ExerciseKind.TILE_ORDER -> "ПЛИТКИ"
        ExerciseKind.LISTENING -> "АУДИО"
    }
    val kindLabel = "$phaseTag · $kindSuffix"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HankoBadge(
            text = kindLabel,
            containerColor = if (step.isRetry) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (step.isRetry) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        )
        if (ex.hintRu.isNotBlank() && !state.isExerciseAnswered) {
            FilterChip(
                selected = showHint,
                onClick = { showHint = !showHint },
                leadingIcon = { Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Подсказка", style = MaterialTheme.typography.labelSmall) },
            )
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = ex.promptRu,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (showHint && ex.hintRu.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = ex.hintRu,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
            if (ex.promptJp.isNotBlank() && ex.kind != ExerciseKind.LISTENING) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = ex.promptJp,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (ex.kind == ExerciseKind.LISTENING) {
                val speakTarget = ex.audioText?.ifBlank { ex.promptJp } ?: ex.promptJp
                if (hasStudioAudioForExercise) {
                    HankoBadge(
                        text = "Студийное аудио",
                        containerColor = semantics.knownMoss.copy(alpha = 0.16f),
                        contentColor = semantics.knownMoss,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { onSpeakExercise(false) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Прослушать")
                    }
                    OutlinedButton(onClick = { onSpeakExercise(true) }) {
                        Text("0.7× Медленно")
                    }
                }
                if (isVoiceMissing && !hasStudioAudioForExercise && !state.isExerciseAnswered && speakTarget.isNotBlank()) {
                    if (!revealListeningFallback) {
                        OutlinedButton(
                            onClick = { revealListeningFallback = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Нет японского TTS — показать текст")
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = speakTarget,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
                if (state.isExerciseAnswered && speakTarget.isNotBlank()) {
                    Text(
                        text = "Текст записи: $speakTarget",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }

    when (ex.kind) {
        ExerciseKind.CHOICE, ExerciseKind.LISTENING -> {
            val shuffled = state.shuffledChoices[step.stepKey]
            val displayOptions = shuffled?.options ?: ex.options
            val correctIdx = shuffled?.correctIndex ?: ex.correctIndex
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                displayOptions.forEachIndexed { idx, opt ->
                    val answered = state.isExerciseAnswered
                    val isCorrectOpt = idx == correctIdx
                    val isPicked = idx == state.selectedOptionIndex
                    val bgColor = when {
                        !answered -> MaterialTheme.colorScheme.surface
                        isCorrectOpt -> semantics.knownMoss.copy(alpha = 0.22f)
                        isPicked -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surface
                    }
                    val borderColor = when {
                        !answered -> MaterialTheme.colorScheme.outlineVariant
                        isCorrectOpt -> semantics.knownMoss
                        isPicked -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    Surface(
                        onClick = { onSelectOption(idx) },
                        enabled = !answered,
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        border = BorderStroke(if (answered && (isCorrectOpt || isPicked)) 1.6.dp else 1.dp, borderColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "${'A' + idx}.",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = opt,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        ExerciseKind.FILL_BLANK -> {
            OutlinedTextField(
                value = state.fillInput,
                onValueChange = onFillChange,
                enabled = !state.isExerciseAnswered,
                singleLine = true,
                label = { Text("Ваш ответ (Romaji → ひらがな автоматически)") },
                placeholder = { Text("Печатайте латиницей или японским...") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmitFill() }),
                modifier = Modifier.fillMaxWidth(),
            )
            if (!state.isExerciseAnswered) {
                Button(
                    onClick = onSubmitFill,
                    enabled = state.fillInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Проверить ответ")
                }
            } else if (state.isCurrentAnswerCorrect == false) {
                Text(
                    text = "Правильный ответ: ${ex.acceptedFillAnswers.joinToString(" / ")}",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantics.knownMoss,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        ExerciseKind.TILE_ORDER -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FlowRow(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.builtTiles.isEmpty()) {
                        Text(
                            text = "Нажимайте на блоки ниже в правильном порядке...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.builtTiles.forEach { tile ->
                            Surface(
                                onClick = { onRemoveBuiltTile(tile) },
                                enabled = !state.isExerciseAnswered,
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = tile.second,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.availableTiles.forEach { tile ->
                    Surface(
                        onClick = { onTapAvailableTile(tile) },
                        enabled = !state.isExerciseAnswered,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = tile.second,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            if (!state.isExerciseAnswered) {
                Button(
                    onClick = onCheckTiles,
                    enabled = state.availableTiles.isEmpty(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Проверить порядок слов")
                }
            } else if (state.isCurrentAnswerCorrect == false) {
                Text(
                    text = "Правильный порядок: ${ex.orderedTiles.joinToString(" ")}",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantics.knownMoss,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    if (state.isExerciseAnswered) {
        val ok = state.isCurrentAnswerCorrect == true
        val resolvedSentence = remember(step.stepKey) { LessonDrillBuilder.resolveAudioText(ex) }
        Surface(
            color = if (ok) semantics.knownMoss.copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, if (ok) semantics.knownMoss else MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (ok) "Верно" else "Не совсем — разберём",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (ok) semantics.knownMoss else MaterialTheme.colorScheme.onErrorContainer,
                )
                if (!ok && !state.specificMistakeHint.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Ловушка: ${state.specificMistakeHint}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Text(
                    text = parseBoldMarkdown(ex.explanationRu),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onErrorContainer,
                )
                if (!resolvedSentence.isNullOrBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = { onSpeakSentence(resolvedSentence) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.VolumeUp,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Послушать фразу",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (resolvedSentence.length >= 4) {
                            Surface(
                                onClick = { onOpenSentenceXRay(resolvedSentence) },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                            ) {
                                Text(
                                    text = "Разбор фразы",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LessonSummaryContent(
    state: LessonPlayerUiState,
    onRetryMissedOnly: () -> Unit,
    onRetryPractice: () -> Unit,
    onQueueMissedGhosts: () -> Unit,
    onDripTodayBatch: () -> Unit,
    onQueueFsrs: () -> Unit,
    onMarkKnownLexeme: (org.tsumugi.core.model.Lexeme) -> Unit,
    onInspectKanji: (String) -> Unit,
    onOpenStory: (String) -> Unit,
    onOpenNextLesson: (String) -> Unit,
    onFinish: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val passed = state.isPassed
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.2.dp,
            if (passed) semantics.knownMoss.copy(alpha = 0.55f) else MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (passed) "修" else "道",
                fontSize = 54.sp,
                color = if (passed) semantics.knownMoss else MaterialTheme.colorScheme.error,
            )
            Text(
                text = when {
                    !passed -> "Порог ${state.lesson.passThresholdPercent}% не набран"
                    state.lesson.isCheckpoint -> "${state.lesson.titleRu} сдан!"
                    state.lesson.id.startsWith("n3_bridge_") -> "Блок N3 #${state.lesson.number} пройден!"
                    else -> "Урок ${state.lesson.number} пройден!"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (passed) {
                    state.lesson.titleRu
                } else {
                    "Результат: ${state.scorePercent}% (нужно ≥ ${state.lesson.passThresholdPercent}%). Можно отработать только ошибки — уже верные ответы сохранятся."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HankoBadge(
                    text = "Точность: ${state.scorePercent}% (${state.correctExerciseCount}/${state.firstPassExerciseCount.coerceAtLeast(1)})",
                    containerColor = if (passed) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (passed) semantics.knownMoss else MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }

    // Explicit Missed Exercises breakdown + 1-tap focused mistake retry & Ghost Review queue
    if (state.missedExercises.isNotEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Что стоит закрепить (${state.missedExercises.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                )
                state.missedExercises.take(6).forEach { miss ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = miss.exercise.promptJp.ifBlank { miss.exercise.promptRu },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Ваш ответ: ${miss.userInputSummary}  →  Верно: ${miss.correctSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
                if (!passed) {
                    Button(
                        onClick = onRetryMissedOnly,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Повторить только ошибки (${state.missedExercises.size})", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onRetryPractice,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Text("Пройти всю практику заново")
                    }
                } else {
                    val ghosts = state.ghostsQueuedCount
                    if (ghosts == null) {
                        OutlinedButton(
                            onClick = onQueueMissedGhosts,
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                        ) {
                            Text("Отправить ошибки в Призраки FSRS")
                        }
                    } else {
                        Text(
                            text = "Ошибки ($ghosts) отправлены в Призраки FSRS для прицельного повторения.",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantics.knownMoss,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    } else if (!passed) {
        Button(
            onClick = onRetryPractice,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
        ) {
            Text("Пройти практику заново", fontWeight = FontWeight.SemiBold)
        }
    }

    if (passed && state.lesson.usesCourseDripQueue) {
        // Course Drip Queue unlock + 1-tap daily drip CTA (now works for N5, N4, AND all 30 N3 Bridge units!)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = tsumugiCardBorder(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Конвейер курса (повторения без перегрузки)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                val unlocked = state.unlockedPackCount
                Text(
                    text = when {
                        unlocked == null -> "Открываем пакет урока в очередь курса..."
                        unlocked > 0 -> "В очередь курса добавлено $unlocked новых элементов (слова, кандзи и грамматика). Они будут вводиться в повторения порциями по дневному лимиту."
                        else -> "Пакет этого урока уже открыт в очереди курса или отмечен как изученный."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.resolvedKanji.isNotEmpty() || state.resolvedVocab.isNotEmpty()) {
                    Text(
                        text = "Вошло в пакет (нажмите на уже знакомые слова, чтобы пропустить их):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.resolvedKanji.take(8).forEach { k ->
                            val kKnown = k.literal in state.knownKanji
                            Surface(
                                onClick = { onInspectKanji(k.literal) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (kKnown) semantics.knownMoss.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (kKnown) semantics.knownMoss else MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    text = k.literal,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        state.resolvedVocab.take(10).forEach { lex ->
                            val isKnown = lex.knowledgeKey in state.knownLexemeKeys
                            Surface(
                                onClick = { if (!isKnown) onMarkKnownLexeme(lex) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isKnown) semantics.knownMoss.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (isKnown) semantics.knownMoss else MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    text = if (isKnown) "${lex.expression} ✓" else lex.expression,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isKnown) semantics.knownMoss else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                val drip = state.dripBatchResult
                if (drip == null) {
                    val isUnlocking = unlocked == null
                    Button(
                        onClick = onDripTodayBatch,
                        enabled = !isUnlocking,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(Icons.Outlined.PlaylistAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isUnlocking) "Подготавливаем пакет..." else "Ввести сегодняшнюю порцию в повторения")
                    }
                } else {
                    Surface(
                        color = semantics.knownMoss.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (drip.total > 0) {
                                "Введено в повторения: ${drip.wordsIntroduced} слов · ${drip.kanjiIntroduced} кандзи · ${drip.grammarIntroduced} правил"
                            } else {
                                "Дневная порция курса уже введена на сегодня"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = semantics.knownMoss,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }
    } else if (passed && state.resolvedVocab.isNotEmpty()) {
        val queued = state.fsrsQueuedCount
        if (queued == null) {
            Button(
                onClick = onQueueFsrs,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Icon(Icons.Outlined.PlaylistAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Добавить ${state.resolvedVocab.size} слов урока в повторения")
            }
        } else {
            Surface(
                color = semantics.knownMoss.copy(alpha = 0.18f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = semantics.knownMoss)
                    Text(
                        text = if (queued > 0) "Добавлено $queued слов урока в очередь повторений!" else "Все слова урока уже есть в вашей базе знаний!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantics.knownMoss,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (passed && state.lesson.linkedStoryId.isNotBlank()) {
        val storyLabel = if (!state.linkedStoryTitleRu.isNullOrBlank()) {
            val lvl = state.linkedStoryLevel?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            "Читать рассказ$lvl: «${state.linkedStoryTitleRu}»"
        } else {
            "Открыть связанный рассказ в читалке"
        }
        OutlinedButton(
            onClick = { onOpenStory(state.lesson.linkedStoryId) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(storyLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    if (passed) {
        state.nextLessonId?.let { nextId ->
            Button(
                onClick = { onOpenNextLesson(nextId) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(
                    text = state.nextLessonLabel
                        ?: if (state.lesson.isCheckpoint) "К следующему модулю"
                        else "Перейти к уроку ${state.lesson.number + 1}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }

    OutlinedButton(
        onClick = onFinish,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        Text("Вернуться к карте курса")
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun InspectedWordBottomSheet(
    inspected: InspectedDialogueWord,
    knownKanji: Set<String>,
    onDismiss: () -> Unit,
    onSpeak: (String, String) -> Unit,
    onInspectKanji: (String) -> Unit,
    onMarkKnown: () -> Unit,
    onMineFsrs: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val lex = inspected.lexeme
    val isKnown = inspected.status == org.tsumugi.core.model.KnowledgeStatus.KNOWN
    val isLearning = inspected.status == org.tsumugi.core.model.KnowledgeStatus.LEARNING
    val kanjiInWord = remember(lex.expression) { KanaUtils.extractUniqueKanji(lex.expression) }
    val pitchReading = lex.reading.ifBlank { lex.expression }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = lex.expression,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (inspected.surfaceForm.isNotBlank() && inspected.surfaceForm != lex.expression) {
                        Text(
                            text = "Форма в тексте: ${inspected.surfaceForm}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (lex.pitchPattern.isNotBlank()) {
                        PitchAccentDiagram(reading = pitchReading, pitchPattern = lex.pitchPattern)
                    } else if (lex.reading.isNotBlank() && lex.reading != lex.expression) {
                        Text(
                            text = lex.reading,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                IconButton(onClick = { onSpeak(lex.expression, lex.reading) }) {
                    Icon(
                        Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = "Озвучить слово",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                text = lex.glossRu.ifBlank { lex.glossEn },
                style = MaterialTheme.typography.bodyLarge,
            )
            if (kanjiInWord.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    kanjiInWord.forEach { ch ->
                        val kKnown = ch in knownKanji
                        Surface(
                            onClick = { onInspectKanji(ch) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (kKnown) semantics.knownMoss.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, if (kKnown) semantics.knownMoss else MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(text = ch, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onMarkKnown,
                    enabled = !isKnown,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (isKnown) "Знаю ✓" else "Уже знаю")
                }
                Button(
                    onClick = onMineFsrs,
                    enabled = !isKnown && !isLearning,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (isLearning) "В FSRS ✓" else "+ В FSRS")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LessonCheatSheetModal(
    lesson: ActiveLessonModel,
    grammar: List<org.tsumugi.core.model.GrammarPoint>,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Text(
                text = "Шпаргалка урока",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            lesson.theorySlides.forEach { slide ->
                if (slide.formulaBox.isNotBlank() || slide.headingRu.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = slide.headingRu,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (slide.formulaBox.isNotBlank()) {
                                Text(
                                    text = parseBoldMarkdown(slide.formulaBox),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (slide.commonMistakeRu.isNotBlank()) {
                                Text(
                                    text = parseBoldMarkdown(slide.commonMistakeRu),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            if (lesson.theorySlides.isEmpty() && grammar.isNotEmpty()) {
                grammar.forEach { gp ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(text = gp.titleJp, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(text = gp.formation, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            Text(text = gp.summaryRu, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}


/**
 * Renders a Japanese token with compact Ruby furigana strictly above tokens containing at least
 * one kanji not yet mastered in [knownKanji]. Already-known kanji stay clean without furigana.
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InLessonKanjiBottomSheet(
    detail: InspectedLessonKanji,
    onDismiss: () -> Unit,
    onSpeak: (String, String) -> Unit,
    onInspectTwin: (String) -> Unit,
    onMarkKnown: () -> Unit,
    onMineFsrs: () -> Unit,
    onOpenKanjiStudio: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val entry = detail.entry
    val scroll = rememberScrollState()

    var guideMode by remember(entry.literal) { mutableStateOf(PracticeGuideMode.GUIDED) }
    var completedStrokes by remember(entry.literal) { mutableIntStateOf(0) }
    var animateTrigger by remember(entry.literal) { mutableIntStateOf(0) }
    var strokeHint by remember(entry.literal) { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header: glyph, meanings, JLPT + stroke badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = entry.literal,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (entry.jlpt > 0) {
                            HankoBadge(
                                text = "N${entry.jlpt}",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        HankoBadge(
                            text = "${entry.strokes}画",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        if (detail.isKnown) {
                            HankoBadge(
                                text = "Знаю ✓",
                                containerColor = semantics.knownMoss.copy(alpha = 0.2f),
                                contentColor = semantics.knownMoss,
                            )
                        }
                    }
                    Text(
                        text = entry.meaningsRu.ifBlank { entry.meaningsEn },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (entry.meaningsRu.isNotBlank() && entry.meaningsEn.isNotBlank()) {
                        Text(
                            text = entry.meaningsEn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Readings (On / Kun)
            if (entry.onyomi.isNotEmpty() || entry.kunyomi.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = tsumugiCardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (entry.onyomi.isNotEmpty()) {
                            Text(
                                text = "Онъёми (в сочетаниях): ${entry.onyomi.take(4).joinToString("・")}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (entry.kunyomi.isNotEmpty()) {
                            Text(
                                text = "Кунъёми (корень): ${entry.kunyomi.take(4).joinToString("・")}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }

            // Hand-crafted Russian mnemonic
            val mnemonicText = entry.mnemonicRu.ifBlank { entry.mnemonicEn }
            if (mnemonicText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantics.knownMoss.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, semantics.knownMoss.copy(alpha = 0.32f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "МНЕМОНИКА",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = semantics.knownMoss,
                        )
                        Text(
                            text = mnemonicText,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }

            // Embedded KanjiVG stroke practice right inside the lesson
            detail.strokeData?.let { strokes ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = tsumugiCardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Пропись (${completedStrokes}/${strokes.strokeCount})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = guideMode == PracticeGuideMode.GUIDED,
                                    onClick = {
                                        guideMode = if (guideMode == PracticeGuideMode.GUIDED) {
                                            PracticeGuideMode.RECALL
                                        } else {
                                            PracticeGuideMode.GUIDED
                                        }
                                    },
                                    label = {
                                        Text(
                                            if (guideMode == PracticeGuideMode.GUIDED) "Трафарет" else "По памяти",
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                )
                                IconButton(
                                    onClick = {
                                        completedStrokes = 0
                                        strokeHint = null
                                        animateTrigger += 1
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = "Показать анимацию", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        completedStrokes = 0
                                        strokeHint = null
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Сбросить", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        KanjiPracticeCanvas(
                            strokeData = strokes,
                            guideMode = guideMode,
                            completedStrokes = completedStrokes,
                            animateTrigger = animateTrigger,
                            onStrokeEvaluated = { matched, wrongDir ->
                                if (matched) {
                                    completedStrokes = (completedStrokes + 1).coerceAtMost(strokes.strokeCount)
                                    strokeHint = if (completedStrokes >= strokes.strokeCount) {
                                        "Отлично! Все черты прописаны верно ✓"
                                    } else null
                                } else {
                                    strokeHint = if (wrongDir) {
                                        "Попробуй провести черту в другом направлении"
                                    } else {
                                        "Посмотри на выделенную точку начала черты"
                                    }
                                }
                            },
                            modifier = Modifier.size(188.dp),
                        )
                        strokeHint?.let { hint ->
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (completedStrokes >= strokes.strokeCount) semantics.knownMoss else MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Sample words containing this kanji
            if (detail.sampleWords.isNotEmpty()) {
                Text(
                    text = "Слова с кандзи «${entry.literal}»",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                detail.sampleWords.forEach { word ->
                    Surface(
                        onClick = { onSpeak(word.expression, word.reading) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${word.expression} (${word.reading})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = word.glossRu.ifBlank { word.glossEn },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = "Озвучить",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Look-alike twin kanji disambiguation (Stage 5C)
            if (detail.confusableGroups.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "НЕ ПУТАЙ С ДВОЙНИКАМИ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                        detail.confusableGroups.forEach { grp ->
                            Text(
                                text = grp.tipRu,
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = 19.sp,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                grp.chars.forEach { twin ->
                                    val isCurrent = twin == entry.literal
                                    Surface(
                                        onClick = { if (!isCurrent) onInspectTwin(twin) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                    ) {
                                        Text(
                                            text = twin,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Actions: Знаю ✓ / + В FSRS / В Студию кандзи
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onMarkKnown,
                    enabled = !detail.isKnown,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (detail.isKnown) "Изучен ✓" else "Знаю ✓")
                }
                Button(
                    onClick = onMineFsrs,
                    enabled = !detail.minedToFsrs,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (detail.minedToFsrs) "В FSRS ✓" else "+ В FSRS")
                }
            }
            TextButton(
                onClick = onOpenKanjiStudio,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("Открыть в Студии кандзи →")
            }
        }
    }
}

/** Parses lightweight `**bold**` and `` `code` `` Markdown spans cleanly into an [AnnotatedString]. */
