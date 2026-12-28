package org.tsumugi.feature.drills

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PitchAccentDiagram
import org.tsumugi.core.nlp.JapaneseCountersEngine

@Composable
fun DrillsStudioPanel(
    fixedStudioIndex: Int? = null,
    viewModel: DrillsViewModel = hiltViewModel(),
    arcadeViewModel: ArcadeAndExamViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val arcadeState by arcadeViewModel.uiState.collectAsStateWithLifecycle()
    var subTab by rememberSaveable { mutableIntStateOf(fixedStudioIndex ?: 0) } // 0=Conj, 1=Counters, 2=Pitch, 3=Shiritori, 4=Crossword, 5=JLPT
    val activeStudio = fixedStudioIndex ?: subTab

    LaunchedEffect(activeStudio) {
        if (activeStudio != 1 && viewModel.uiState.value.audioBlitzRunning) {
            viewModel.stopAudioBlitz()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (viewModel.uiState.value.audioBlitzRunning) {
                viewModel.stopAudioBlitz()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (fixedStudioIndex == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("Спряжения") })
                FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("Числа и счёт") })
                FilterChip(selected = subTab == 2, onClick = { subTab = 2 }, label = { Text("Питч и Shadowing") })
                FilterChip(selected = subTab == 3, onClick = { subTab = 3 }, label = { Text("Сиритори 🐱") })
                FilterChip(selected = subTab == 4, onClick = { subTab = 4 }, label = { Text("Кроссворд") })
                FilterChip(selected = subTab == 5, onClick = { subTab = 5 }, label = { Text("JLPT Экзамен") })
            }
        }

        when (activeStudio) {
            0 -> ConjugationDrillContent(state, viewModel)
            1 -> CountersDrillContent(state, viewModel)
            2 -> PitchAndShadowingContent(state, viewModel)
            3 -> ShiritoriGamePanel(arcadeState.shiritori, arcadeViewModel)
            4 -> CrosswordGamePanel(arcadeState.crossword, arcadeViewModel)
            else -> JlptMockExamPanel(arcadeState.jlptExam, arcadeViewModel)
        }
    }
}

@Composable
private fun ConjugationDrillContent(state: DrillsUiState, viewModel: DrillsViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Mode switcher: Conjugations vs 自動詞/他動詞 Pairs Blitz
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !state.transModeEnabled,
                onClick = { viewModel.setTransModeEnabled(false) },
                label = { Text("Спряжения", style = MaterialTheme.typography.labelMedium) },
            )
            FilterChip(
                selected = state.transModeEnabled,
                onClick = { viewModel.setTransModeEnabled(true) },
                label = { Text("Пары 自動/他動 (が/を)", style = MaterialTheme.typography.labelMedium) },
            )
        }

        if (state.transModeEnabled) {
            TransitivityBlitzBody(state, viewModel)
            return
        }

        // JLPT level filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(0 to "Все уровни", 5 to "N5", 4 to "N4", 3 to "N3").forEach { (lvl, lbl) ->
                FilterChip(
                    selected = state.conjJlptFilter == lvl,
                    onClick = { viewModel.setConjJlptFilter(lvl) },
                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        // Target conjugation form filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = state.conjFormFilter == null,
                onClick = { viewModel.setConjFormFilter(null) },
                label = { Text("Все формы", style = MaterialTheme.typography.labelSmall) },
            )
            org.tsumugi.core.nlp.JapaneseConjugator.TargetForm.entries.forEach { form ->
                FilterChip(
                    selected = state.conjFormFilter == form,
                    onClick = { viewModel.setConjFormFilter(form) },
                    label = { Text(form.labelRu, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HankoBadge(text = "${state.conjWord.wordClass.labelRu} · N${state.conjWord.jlpt}")
            Text(
                "Серия: ${state.conjStreak} · Верно: ${state.conjTotalCorrect}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    state.conjWord.kanji,
                    style = MaterialTheme.typography.displayMedium,
                )
                Text(
                    "${state.conjWord.reading} — ${state.conjWord.meaningRu}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    "Преобразуй в форму:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        state.conjForm.labelRu,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                Text(
                    state.conjForm.hintRu,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.conjOptions.forEach { option ->
                val answered = state.conjSelectedOption != null
                val isCorrect = option == state.conjAnswer.readingForm
                val isPicked = option == state.conjSelectedOption
                val container = when {
                    !answered -> MaterialTheme.colorScheme.surfaceContainerLow
                    isCorrect -> MaterialTheme.colorScheme.secondaryContainer
                    isPicked -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                val content = when {
                    !answered -> MaterialTheme.colorScheme.onSurface
                    isCorrect -> MaterialTheme.colorScheme.onSecondaryContainer
                    isPicked -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    onClick = { viewModel.answerConjugation(option) },
                    shape = RoundedCornerShape(14.dp),
                    color = container,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.titleMedium,
                        color = content,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    )
                }
            }
        }

        if (state.conjSelectedOption != null) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Ответ: ${state.conjAnswer.kanjiForm} (${state.conjAnswer.readingForm})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                viewModel.audioEngine.speak(state.conjAnswer.kanjiForm, state.conjAnswer.readingForm)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        state.conjAnswer.ruleNoteRu,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.mineCurrentConjugationWord() },
                            enabled = !state.conjMinedToFsrs,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (state.conjMinedToFsrs) "✓ В FSRS" else "+ В FSRS")
                        }
                        Button(
                            onClick = { viewModel.nextConjugation() },
                            modifier = Modifier.weight(1.4f),
                        ) {
                            Text("Следующий →")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TransitivityBlitzBody(state: DrillsUiState, viewModel: DrillsViewModel) {
    val pair = state.transPair
    val answered = state.transSelectedIsTransitive != null
    val semantics = LocalTsumugiColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(0 to "Все пары", 5 to "N5", 4 to "N4", 3 to "N3").forEach { (lvl, lbl) ->
            FilterChip(
                selected = state.transJlptFilter == lvl,
                onClick = { viewModel.setTransJlptFilter(lvl) },
                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }

    val intransHasGa = "が" in pair.intransitivePhraseJp
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HankoBadge(
            text = if (state.transAskTransitive) {
                "他動詞 · действие (を)"
            } else if (intransHasGa) {
                "自動詞 · само (が)"
            } else {
                "自動詞 · непереходный"
            },
            containerColor = (if (state.transAskTransitive) MaterialTheme.colorScheme.primary else semantics.learningIndigo).copy(alpha = 0.14f),
            contentColor = if (state.transAskTransitive) MaterialTheme.colorScheme.primary else semantics.learningIndigo,
        )
        Text(
            "Серия: ${state.transStreak} · Верно: ${state.transCorrectCount}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
        )
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (state.transAskTransitive) {
                    "Выберите переходный глагол (кто-то делает с を):"
                } else if (intransHasGa) {
                    "Выберите непереходный глагол (происходит само, が):"
                } else {
                    "Выберите непереходный глагол (действие субъекта без を-объекта):"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (state.transAskTransitive) pair.transitivePhraseRu else pair.intransitivePhraseRu,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (state.transAskTransitive) pair.transitiveMeaningRu else pair.intransitiveMeaningRu,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }

    val choices = if (state.transFlipOrder) {
        listOf(
            Triple(true, pair.transitiveKanji, pair.transitiveReading),
            Triple(false, pair.intransitiveKanji, pair.intransitiveReading),
        )
    } else {
        listOf(
            Triple(false, pair.intransitiveKanji, pair.intransitiveReading),
            Triple(true, pair.transitiveKanji, pair.transitiveReading),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        choices.forEach { (isTrans, kanji, reading) ->
            val isCorrect = isTrans == state.transAskTransitive
            val isPicked = state.transSelectedIsTransitive == isTrans
            val container = when {
                !answered -> MaterialTheme.colorScheme.surfaceContainerLow
                isCorrect -> MaterialTheme.colorScheme.secondaryContainer
                isPicked -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surface
            }
            Surface(
                onClick = { viewModel.answerTransitivity(isTrans) },
                shape = RoundedCornerShape(16.dp),
                color = container,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(text = kanji, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(text = reading, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (answered) {
                        HankoBadge(text = if (isTrans) "他動 (を)" else "自動 (が)")
                    }
                }
            }
        }
    }

    if (answered) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "自動 (が): ${pair.intransitivePhraseJp} — ${pair.intransitivePhraseRu}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "他動 (を): ${pair.transitivePhraseJp} — ${pair.transitivePhraseRu}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { viewModel.mineCurrentTransitivityPair() },
                        enabled = !state.transMinedToFsrs,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (state.transMinedToFsrs) "✓ Пара в FSRS" else "+ Пару в FSRS")
                    }
                    Button(
                        onClick = { viewModel.nextTransitivityPair() },
                        modifier = Modifier.weight(1.3f),
                    ) {
                        Text("Следующая →")
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun CountersDrillContent(state: DrillsUiState, viewModel: DrillsViewModel) {
    val q = state.counterQuestion
    val isVoiceMissing by viewModel.audioEngine.isJapaneseVoiceMissing.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Mode switcher: Classic Counters vs 60-sec Blind Audio Numbers Blitz
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !state.audioBlitzModeEnabled,
                onClick = { viewModel.setAudioBlitzModeEnabled(false) },
                label = { Text("Счётные суффиксы", style = MaterialTheme.typography.labelMedium) },
            )
            FilterChip(
                selected = state.audioBlitzModeEnabled,
                onClick = { viewModel.setAudioBlitzModeEnabled(true) },
                label = { Text("🎧 Аудиоблиц (60с)", style = MaterialTheme.typography.labelMedium) },
            )
        }

        if (state.audioBlitzModeEnabled) {
            AudioNumbersBlitzBody(state, viewModel, isVoiceMissing)
            return
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = state.selectedCounter == null,
                onClick = { viewModel.selectCounterFilter(null) },
                label = { Text("Все 16") },
            )
            JapaneseCountersEngine.CounterType.entries.forEach { ct ->
                FilterChip(
                    selected = state.selectedCounter == ct,
                    onClick = { viewModel.selectCounterFilter(ct) },
                    label = { Text(if (ct.suffix.isNotEmpty()) "〜${ct.suffix}" else "Числа") },
                )
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HankoBadge(text = q.type.titleRu)
                    Text("Серия: ${state.counterStreak}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                }
                Spacer(Modifier.height(6.dp))
                Text(q.displayKanji, style = MaterialTheme.typography.displayMedium)
                Text(q.promptRu, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(q.noteRu, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.counterOptions.forEach { option ->
                val answered = state.counterSelected != null
                val isCorrect = option == q.readingHiragana
                val isPicked = option == state.counterSelected
                val container = when {
                    !answered -> MaterialTheme.colorScheme.surfaceContainerLow
                    isCorrect -> MaterialTheme.colorScheme.secondaryContainer
                    isPicked -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                Surface(
                    onClick = { viewModel.answerCounter(option) },
                    shape = RoundedCornerShape(14.dp),
                    color = container,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    )
                }
            }
        }

        if (state.counterSelected != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { viewModel.audioEngine.speak(q.readingHiragana) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Озвучить")
                }
                Button(
                    onClick = { viewModel.nextCounter() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Дальше →")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AudioNumbersBlitzBody(
    state: DrillsUiState,
    viewModel: DrillsViewModel,
    isVoiceMissing: Boolean,
) {
    val semantics = LocalTsumugiColors.current
    if (isVoiceMissing) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Нужен японский голос для аудиоблица",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Установите офлайн-пакет японского языка в системных настройках Android TTS (Речь → Google/RHVoice → 日本語), чтобы тренировать числа, цены и время на слух.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    // Category filter row
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        org.tsumugi.core.nlp.NumberAudioBlitzEngine.Category.entries.forEach { cat ->
            FilterChip(
                selected = state.audioBlitzCategory == cat,
                onClick = { viewModel.setAudioBlitzCategory(cat) },
                label = { Text(cat.labelRu, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }

    if (!state.audioBlitzRunning && !state.audioBlitzFinished) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("🎧 Слепой аудиоблиц · 60 сек", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = "Слушайте японские цены (¥), время, даты и большие числа с группировкой 万 (10 000) и набирайте ответ на цифровой клавиатуре без подсказок на экране.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (state.audioBlitzBestScore > 0) {
                    HankoBadge(
                        text = "Личный рекорд: ${state.audioBlitzBestScore} за 60с",
                        containerColor = semantics.knownMoss.copy(alpha = 0.16f),
                        contentColor = semantics.knownMoss,
                    )
                }
                Button(
                    onClick = viewModel::startAudioBlitz,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                    Text(" Начать 60-секундный блиц")
                }
            }
        }
        return
    }

    if (state.audioBlitzFinished) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("⏱ Время вышло!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = "Верно: ${state.audioBlitzCorrect} из ${state.audioBlitzAttempts} · Рекорд: ${state.audioBlitzBestScore}",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantics.knownMoss,
                )
                if (state.audioBlitzHistory.isNotEmpty()) {
                    HorizontalDivider()
                    state.audioBlitzHistory.forEach { (hq, ok) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${if (ok) "✓" else "✕"} ${hq.displayAnswer} (${hq.readingKana})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) semantics.knownMoss else MaterialTheme.colorScheme.error,
                                )
                                hq.manBreakdown?.let { mb ->
                                    Text(mb, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            OutlinedButton(
                                onClick = { viewModel.audioEngine.speak(hq.displayKanji, hq.readingKana) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Button(
                    onClick = viewModel::startAudioBlitz,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Сыграть ещё раз (60с)")
                }
            }
        }
        return
    }

    // Active 60-second round
    val activeQ = state.audioBlitzQuestion
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HankoBadge(
            text = "⏱ ${state.audioBlitzSecondsLeft}с",
            containerColor = if (state.audioBlitzSecondsLeft <= 10) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (state.audioBlitzSecondsLeft <= 10) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            text = "Верно: ${state.audioBlitzCorrect}/${state.audioBlitzAttempts}",
            style = MaterialTheme.typography.labelLarge,
            color = semantics.knownMoss,
        )
        OutlinedButton(
            onClick = viewModel::stopAudioBlitz,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text("Стоп", style = MaterialTheme.typography.labelSmall)
        }
    }

    state.audioBlitzLastQuestion?.let { lastQ ->
        val lastOk = state.audioBlitzLastResult == true
        Surface(
            color = if (lastOk) semantics.knownMoss.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text(
                    text = "${if (lastOk) "✓" else "✕"} ${lastQ.displayAnswer} · ${lastQ.readingKana}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (lastOk) semantics.knownMoss else MaterialTheme.colorScheme.onErrorContainer,
                )
                lastQ.manBreakdown?.let { mb ->
                    Text(mb, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HankoBadge(text = activeQ.category.labelRu)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.replayAudioBlitz(slow = false) }) {
                    Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Повторить")
                }
                OutlinedButton(onClick = { viewModel.replayAudioBlitz(slow = true) }) {
                    Text("0.75×")
                }
            }
            Text(
                text = state.audioBlitzInput.ifEmpty { "___" },
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = activeQ.promptHintRu,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }

    // Tactile 3x4 on-screen numeric keypad (zero IME lag!)
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("⌫", "0", "✓"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { key ->
                    val isSubmit = key == "✓"
                    val isBack = key == "⌫"
                    if (isSubmit) {
                        Button(
                            onClick = viewModel::submitAudioBlitzAnswer,
                            enabled = state.audioBlitzInput.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp),
                        ) {
                            Text("✓", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                if (isBack) viewModel.onAudioBlitzBackspace()
                                else viewModel.onAudioBlitzDigit(key)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp),
                        ) {
                            Text(key, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun PitchAndShadowingContent(state: DrillsUiState, viewModel: DrillsViewModel) {
    val context = LocalContext.current
    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.toggleShadowingRecording()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Pitch Accent Minimal Pairs Ear Trainer
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Питч-акцент на слух (минимальные пары)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    HankoBadge(text = "Серия ${state.pitchStreak}")
                }
                Text(
                    "Обе фразы читаются как 「${state.pitchPair.reading}」, но различаются тоном!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { viewModel.playCurrentPitchTarget() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Прослушать слово")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PitchChoiceTile(
                        word = state.pitchPair.wordA,
                        reading = state.pitchPair.reading,
                        pitch = state.pitchPair.pitchA,
                        meaning = state.pitchPair.meaningARu,
                        revealed = state.pitchRevealed,
                        isTarget = state.pitchTargetIsA,
                        onClick = { viewModel.answerPitchPair(true) },
                        modifier = Modifier.weight(1f),
                    )
                    PitchChoiceTile(
                        word = state.pitchPair.wordB,
                        reading = state.pitchPair.reading,
                        pitch = state.pitchPair.pitchB,
                        meaning = state.pitchPair.meaningBRu,
                        revealed = state.pitchRevealed,
                        isTarget = !state.pitchTargetIsA,
                        onClick = { viewModel.answerPitchPair(false) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.pitchRevealed) {
                    OutlinedButton(
                        onClick = { viewModel.nextPitchPair() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Следующая пара →")
                    }
                }
            }
        }

        // 2. Shadowing Studio with Course Dialogues (Opus) + Tatoeba & Reference F0 Overlay
        val currentSentence = state.shadowingSentences.getOrNull(state.shadowingIndex)
        val semantics = LocalTsumugiColors.current
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Shadowing Студия (эталон F0 + анализ голоса)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(0 to "Диалоги курса", 5 to "N5", 4 to "N4", 3 to "N3").forEach { (lvl, lbl) ->
                        FilterChip(
                            selected = state.shadowingJlpt == lvl,
                            onClick = { viewModel.loadShadowingSentences(lvl) },
                            label = { Text(lbl) },
                        )
                    }
                }

                if (currentSentence != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(currentSentence.jp, style = MaterialTheme.typography.titleMedium)
                            if (currentSentence.reading.isNotBlank() && currentSentence.reading != currentSentence.jp) {
                                Text(
                                    currentSentence.reading,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (currentSentence.ru.isNotBlank()) {
                                Text(
                                    currentSentence.ru,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.speakShadowingSentence(slow = true) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" 0.75×", style = MaterialTheme.typography.labelMedium)
                        }
                        Button(
                            onClick = { viewModel.speakShadowingSentence(slow = false) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" 1.0×", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { viewModel.nextShadowingSentence() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Outlined.SkipNext, contentDescription = "Следующее")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm || state.isRecordingShadowing) {
                                    viewModel.toggleShadowingRecording()
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            colors = if (state.isRecordingShadowing) {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                if (state.isRecordingShadowing) Icons.Outlined.Stop else Icons.Outlined.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(if (state.isRecordingShadowing) " Стоп" else " Повторить вслух")
                        }
                        if (state.lastTake != null) {
                            OutlinedButton(
                                onClick = { viewModel.playLastShadowingTake() },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(" Своя запись")
                            }
                        }
                    }

                    // Always show Reference F0 Contour; overlay learner's recorded F0 right on top!
                    if (state.referencePitchContour.isNotEmpty() || state.lastTake != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val legendText = when {
                                state.referencePitchContour.isEmpty() -> "Ваш голос · у этой фразы нет записи для сравнения"
                                state.lastTake == null -> "Высота голоса диктора (F0)"
                                state.lastPitchSimilarity == null -> "Недостаточно звучащей речи для сравнения"
                                else -> "Диктор и ваша запись · интонация"
                            }
                            Text(
                                text = legendText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            state.lastPitchSimilarity?.let { sim ->
                                HankoBadge(
                                    text = "Сходство ≈ $sim%",
                                    containerColor = if (sim >= 65) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = if (sim >= 65) semantics.knownMoss else MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                        VoicePitchContourCanvas(
                            pitchContour = state.lastTake?.pitchContour.orEmpty(),
                            referenceContour = state.referencePitchContour,
                            waveformRms = state.lastTake?.waveformRms.orEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(94.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PitchChoiceTile(
    word: String,
    reading: String,
    pitch: String,
    meaning: String,
    revealed: Boolean,
    isTarget: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        !revealed -> MaterialTheme.colorScheme.surfaceContainerLow
        isTarget -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(word, style = MaterialTheme.typography.headlineSmall)
            Text(meaning, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            if (revealed) {
                PitchAccentDiagram(reading = reading, pitchPattern = pitch)
            }
        }
    }
}

@Composable
private fun VoicePitchContourCanvas(
    pitchContour: List<Float>,
    referenceContour: List<Float>,
    waveformRms: List<Float>,
    modifier: Modifier = Modifier,
) {
    val semantics = LocalTsumugiColors.current
    val lineColor = MaterialTheme.colorScheme.primary
    val refColor = semantics.knownMoss
    val waveColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f)
    val guideColor = MaterialTheme.colorScheme.outlineVariant
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, guideColor),
        modifier = modifier,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val w = size.width
            val h = size.height
            drawLine(guideColor, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.dp.toPx())

            if (waveformRms.isNotEmpty()) {
                val waveStep = w / waveformRms.size.coerceAtLeast(1)
                waveformRms.forEachIndexed { idx, amp ->
                    val x = idx * waveStep + waveStep / 2f
                    val barH = (amp * h * 0.85f).coerceAtLeast(4f)
                    drawLine(
                        color = waveColor,
                        start = Offset(x, (h - barH) / 2f),
                        end = Offset(x, (h + barH) / 2f),
                        strokeWidth = (waveStep * 0.45f).coerceAtLeast(2.5f),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // 1. Reference F0 curve (dashed moss-green prosodic target spanning full width)
            if (referenceContour.isNotEmpty()) {
                val refStep = if (referenceContour.size > 1) w / (referenceContour.size - 1) else w / 2f
                val refPath = Path()
                var penDown = false
                referenceContour.forEachIndexed { idx, v ->
                    if (!v.isNaN() && v >= 0f) {
                        val x = if (referenceContour.size > 1) idx * refStep else w / 2f
                        val y = h * (1f - v.coerceIn(0f, 1f))
                        if (!penDown) {
                            refPath.moveTo(x, y)
                            penDown = true
                        } else {
                            refPath.lineTo(x, y)
                        }
                    } else {
                        penDown = false
                    }
                }
                drawPath(
                    path = refPath,
                    color = refColor.copy(alpha = 0.78f),
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                    ),
                )
            }

            // 2. Learner's recorded F0 voice contour on top (normalized across full width for direct comparison)
            if (pitchContour.isNotEmpty()) {
                val userStep = if (pitchContour.size > 1) w / (pitchContour.size - 1) else w / 2f
                val path = Path()
                var penDown = false
                pitchContour.forEachIndexed { idx, v ->
                    if (!v.isNaN() && v >= 0f) {
                        val x = if (pitchContour.size > 1) idx * userStep else w / 2f
                        val y = h * (1f - v.coerceIn(0f, 1f))
                        if (!penDown) {
                            path.moveTo(x, y)
                            penDown = true
                        } else {
                            path.lineTo(x, y)
                        }
                        if (pitchContour.size <= 48 || idx % 3 == 0) {
                            drawCircle(lineColor, radius = 2.6.dp.toPx(), center = Offset(x, y))
                        }
                    } else {
                        penDown = false
                    }
                }
                drawPath(path, color = lineColor, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}
