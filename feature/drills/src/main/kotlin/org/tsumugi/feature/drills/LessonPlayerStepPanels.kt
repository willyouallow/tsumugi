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
internal fun TheoryStepContent(
    slide: org.tsumugi.core.nlp.LessonCurriculumCatalog.TheorySlide,
    slideNumber: Int,
    totalSlides: Int,
    canDoRu: String = "",
    showPhoneticHints: Boolean,
    showUnknownKanjiRuby: Boolean,
    knownKanji: Set<String>,
    exampleTokensByKey: Map<String, List<DialogueTokenChip>>,
    peekedReadings: Set<String>,
    onToggleRuby: () -> Unit,
    onTogglePeek: (String) -> Unit,
    onSpeak: (String, String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HankoBadge(
            text = "ТЕОРИЯ $slideNumber / $totalSlides",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        if (slide.examples.any { KanaUtils.containsKanji(it.jp) }) {
            FilterChip(
                selected = showUnknownKanjiRuby,
                onClick = onToggleRuby,
                label = { Text("Фуригана", style = MaterialTheme.typography.labelSmall) },
            )
        }
    }

    if (canDoRu.isNotBlank()) {
        Surface(
            color = LocalTsumugiColors.current.knownMoss.copy(alpha = 0.14f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, LocalTsumugiColors.current.knownMoss.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "🎯 Цель урока: $canDoRu",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }

    Text(
        text = slide.headingRu,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = parseBoldMarkdown(slide.bodyRu),
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
            modifier = Modifier.padding(16.dp),
        )
    }

    if (slide.formulaBox.isNotBlank()) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "ФОРМУЛА И СХЕМА",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = slide.formulaBox,
                    style = MaterialTheme.typography.titleMedium.copy(lineHeight = 26.sp),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    if (slide.examples.isNotEmpty()) {
        Text(
            text = "Живые примеры (нажмите для озвучки)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        slide.examples.forEachIndexed { exIdx, ex ->
            val peekKey = "ex_${slideNumber}_$exIdx"
            val revealReading = showPhoneticHints || peekKey in peekedReadings
            val exTokens = exampleTokensByKey[peekKey].orEmpty()
            Card(
                onClick = { onSpeak(ex.jp, ex.reading) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (exTokens.isNotEmpty() && showUnknownKanjiRuby) {
                            FlowRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.Bottom,
                            ) {
                                exTokens.forEach { tok ->
                                    RubyTokenText(
                                        surface = tok.surface,
                                        reading = tok.reading,
                                        showRuby = true,
                                        knownKanji = knownKanji,
                                        textStyle = MaterialTheme.typography.titleLarge,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = ex.jp,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = "Озвучить",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (ex.reading.isNotBlank()) {
                        if (revealReading) {
                            Text(
                                text = ex.reading,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Surface(
                                onClick = { onTogglePeek(peekKey) },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = "Показать чтение",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    if (ex.literalRu.isNotBlank() && ex.literalRu != ex.naturalRu) {
                        Text(
                            text = "Дословно: ${ex.literalRu}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = ex.naturalRu,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }

    if (slide.commonMistakeRu.isNotBlank()) {
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Частая ошибка",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    Text(
                        text = parseBoldMarkdown(slide.commonMistakeRu),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DialogueStepContent(
    state: LessonPlayerUiState,
    onToggleLiteral: () -> Unit,
    onToggleAllPhonetics: () -> Unit,
    onToggleRuby: () -> Unit,
    onTogglePeek: (String) -> Unit,
    onInspectToken: (DialogueTokenChip) -> Unit,
    onInspectKanji: (String) -> Unit,
    onDismissInspect: () -> Unit,
    onMarkKnown: (org.tsumugi.core.model.Lexeme) -> Unit,
    onMineWord: (org.tsumugi.core.model.Lexeme) -> Unit,
    onPlayAll: () -> Unit,
    onSpeakLine: (String, String, String?) -> Unit,
    onOpenSentenceXRay: (String) -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    HankoBadge(
        text = "МИНИ-ДИАЛОГ В КОНТЕКСТЕ",
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    )
    Text(
        text = "Послушайте диалог — нажмите на любое слово для разбора",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Button(
            onClick = onPlayAll,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Icon(
                if (state.isPlayingFullDialogue) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (state.isPlayingFullDialogue) "Остановить" else "Слушать диалог")
        }
        FilterChip(
            selected = state.showUnknownKanjiRuby,
            onClick = onToggleRuby,
            label = { Text("Фуригана") },
        )
        FilterChip(
            selected = state.showLiteralDialogue,
            onClick = onToggleLiteral,
            label = { Text("Дословно") },
        )
        FilterChip(
            selected = state.showPhoneticHints,
            onClick = onToggleAllPhonetics,
            label = { Text("Строка каны") },
        )
    }

    state.inspectedWord?.let { inspected ->
        val lex = inspected.lexeme
        val isKnown = inspected.status == org.tsumugi.core.model.KnowledgeStatus.KNOWN
        val kanjiInWord = remember(lex.expression) { KanaUtils.extractUniqueKanji(lex.expression) }
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${lex.expression}  (${lex.reading})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = lex.glossRu.ifBlank { lex.glossEn },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismissInspect, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Закрыть", modifier = Modifier.size(18.dp))
                    }
                }
                if (kanjiInWord.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        kanjiInWord.forEach { ch ->
                            val kKnown = ch in state.knownKanji
                            Surface(
                                onClick = { onInspectKanji(ch) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (kKnown) semantics.knownMoss.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (kKnown) semantics.knownMoss else MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(text = ch, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onMarkKnown(lex) },
                        enabled = !isKnown,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(if (isKnown) "Знаю ✓" else "Уже знаю ✓")
                    }
                    Button(
                        onClick = { onMineWord(lex) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("+ В FSRS")
                    }
                }
            }
        }
    }

    state.lesson.dialogue.forEachIndexed { idx, line ->
        val isActive = state.activeDialogueLineIndex == idx
        val peekKey = "dlg_$idx"
        val revealReading = state.showPhoneticHints || peekKey in state.peekedReadings
        val chips = state.dialogueTokensByLine[idx].orEmpty()
        Card(
            onClick = { onSpeakLine(line.jp, line.reading, "dlg_${state.lesson.id}_$idx") },
            colors = CardDefaults.cardColors(
                containerColor = if (isActive) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            border = BorderStroke(
                width = if (isActive) 1.6.dp else 1.dp,
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (idx % 2 == 0) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.secondaryContainer
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = line.speaker.take(1).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = line.speaker,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                onClick = { onOpenSentenceXRay(line.jp) },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = "🔬 Разбор",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = "Озвучить реплику",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (chips.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.Bottom,
                        ) {
                            chips.forEach { chip ->
                                if (chip.isWord) {
                                    Surface(
                                        onClick = { onInspectToken(chip) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)) {
                                            RubyTokenText(
                                                surface = chip.surface,
                                                reading = chip.reading,
                                                showRuby = state.showUnknownKanjiRuby,
                                                knownKanji = state.knownKanji,
                                                textStyle = MaterialTheme.typography.titleMedium,
                                            )
                                        }
                                    }
                                } else {
                                    RubyTokenText(
                                        surface = chip.surface,
                                        reading = chip.reading,
                                        showRuby = state.showUnknownKanjiRuby,
                                        knownKanji = state.knownKanji,
                                        textStyle = MaterialTheme.typography.titleMedium,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(text = line.jp, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (line.reading.isNotBlank()) {
                        if (revealReading) {
                            Text(
                                text = line.reading,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Surface(
                                onClick = { onTogglePeek(peekKey) },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = "Показать чтение",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (state.showLiteralDialogue && line.literalRu.isNotBlank()) {
                        Text(
                            text = "Дословно: ${line.literalRu}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Text(text = line.naturalRu, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VocabKanjiStepContent(
    state: LessonPlayerUiState,
    onSpeak: (String, String) -> Unit,
    onInspectKanji: (String) -> Unit,
    onMarkKnown: (org.tsumugi.core.model.Lexeme) -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    HankoBadge(
        text = "ПАКЕТ УРОКА · ГРАММАТИКА, КАНДЗИ И СЛОВА",
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    )
    Text(
        text = "Материал для дозированного закрепления",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = if (state.lesson.isJsonN5) {
            "После сдачи урока (≥ ${state.lesson.passThresholdPercent}%) весь пакет откроется в очередь курса и будет поступать в FSRS-5 порциями по дневному лимиту. Знакомые слова можно сразу отметить «Знаю ✓»."
        } else {
            "В конце урока все эти слова можно отправить в FSRS-5 для закрепления."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (state.resolvedGrammar.isNotEmpty()) {
        Text(
            text = "Грамматические правила (${state.resolvedGrammar.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        state.resolvedGrammar.forEach { gp ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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

    if (state.resolvedKanji.isNotEmpty()) {
        Text(
            text = "Кандзи урока (нажмите: мнемоника, пропись и двойники)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.resolvedKanji.forEach { kanji ->
                val isKnown = kanji.literal in state.knownKanji
                Surface(
                    onClick = { onInspectKanji(kanji.literal) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isKnown) semantics.knownMoss.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isKnown) semantics.knownMoss.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(text = kanji.literal, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = kanji.meaningsRu.ifBlank { kanji.meaningsEn }.substringBefore(',').take(14),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(
                                if (isKnown) Icons.Outlined.CheckCircle else Icons.Outlined.Brush,
                                contentDescription = null,
                                modifier = Modifier.size(11.dp),
                                tint = if (isKnown) semantics.knownMoss else MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = if (isKnown) "Знаю" else "${kanji.strokes}画",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isKnown) semantics.knownMoss else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.resolvedVocab.isNotEmpty()) {
        Text(
            text = "Слова урока (${state.resolvedVocab.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        state.resolvedVocab.forEach { lex ->
            val isKnown = lex.knowledgeKey in state.knownLexemeKeys
            Card(
                onClick = { onSpeak(lex.expression, lex.reading) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (isKnown) semantics.knownMoss.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(text = lex.expression, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        if (lex.reading.isNotBlank() && lex.reading != lex.expression) {
                            PitchAccentDiagram(reading = lex.reading, pitchPattern = lex.pitchPattern)
                        }
                        Text(
                            text = lex.glossRu.ifBlank { lex.glossEn },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        onClick = { if (!isKnown) onMarkKnown(lex) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isKnown) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = if (isKnown) "Знаю ✓" else "Знаю",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isKnown) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = "Озвучить",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    } else if (state.lesson.vocabWords.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.lesson.vocabWords.forEach { w ->
                Surface(
                    onClick = { onSpeak(w, "") },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = tsumugiCardBorder(),
                ) {
                    Text(text = "🔊 $w", modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
    }
}
