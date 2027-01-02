package org.tsumugi.feature.drills

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PitchAccentDiagram
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.nlp.KanaUtils

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun TheoryStepContent(
    slide: org.tsumugi.core.nlp.LessonCurriculumCatalog.TheorySlide,
    slideNumber: Int,
    totalSlides: Int,
    canDoRu: String = "",
    annotatedBodyRu: String? = null,
    annotatedFormulaBox: String? = null,
    showPhoneticHints: Boolean,
    showUnknownKanjiRuby: Boolean,
    knownKanji: Set<String>,
    exampleTokensByKey: Map<String, List<DialogueTokenChip>>,
    peekedReadings: Set<String>,
    onToggleRuby: () -> Unit,
    onTogglePeek: (String) -> Unit,
    onSpeak: (String, String) -> Unit,
    onOpenSentenceXRay: (String) -> Unit,
) {
    val hasAnyKanji = KanaUtils.containsKanji(slide.bodyRu) ||
        KanaUtils.containsKanji(slide.formulaBox) ||
        slide.examples.any { KanaUtils.containsKanji(it.jp) }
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
        if (hasAnyKanji) {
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
                text = "Цель урока: $canDoRu",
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

    val displayedBody = if (showUnknownKanjiRuby && !annotatedBodyRu.isNullOrBlank()) {
        annotatedBodyRu
    } else {
        slide.bodyRu
    }
    val paragraphs = remember(displayedBody) {
        displayedBody.split("\n\n", "\n").map { it.trim() }.filter { it.isNotEmpty() }
    }
    val isLongBody = displayedBody.length > 560 && paragraphs.size > 1
    var expandFullBody by remember(slideNumber, slide.headingRu) { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isLongBody && !expandFullBody) {
                Text(
                    text = parseBoldMarkdown(paragraphs.first()),
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                )
                TextButton(
                    onClick = { expandFullBody = true },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                ) {
                    Text("Показать подробное объяснение (${paragraphs.size - 1})")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            } else {
                paragraphs.forEach { para ->
                    Text(
                        text = parseBoldMarkdown(para),
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                    )
                }
                if (isLongBody) {
                    TextButton(
                        onClick = { expandFullBody = false },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text("Свернуть")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Outlined.ExpandLess, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (slide.formulaBox.isNotBlank()) {
        val displayedFormula = if (showUnknownKanjiRuby && !annotatedFormulaBox.isNullOrBlank()) {
            annotatedFormulaBox
        } else {
            slide.formulaBox
        }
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
                    text = parseBoldMarkdown(displayedFormula),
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
            val readingDuplicatesJp = ex.reading.isBlank() ||
                KanaUtils.katakanaToHiragana(ex.reading.trim()) == KanaUtils.katakanaToHiragana(ex.jp.trim())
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                onClick = { onOpenSentenceXRay(ex.jp) },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = "Разбор",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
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
                    if (!readingDuplicatesJp) {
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
                        text = "Нюанс и частая ошибка",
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
    onToggleHideTranslation: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onToggleSlowSpeed: () -> Unit,
    onToggleShadowPause: () -> Unit,
    onTogglePeek: (String) -> Unit,
    onTogglePeekLine: (Int) -> Unit,
    onInspectToken: (DialogueTokenChip) -> Unit,
    onPlayAll: () -> Unit,
    onSpeakLine: (String, String, String?, Float?) -> Unit,
    onOpenSentenceXRay: (String) -> Unit,
) {
    val slowRate = if (state.dialogueSlowSpeed) 0.75f else null
    HankoBadge(
        text = "МИНИ-ДИАЛОГ В КОНТЕКСТЕ",
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    )
    Text(
        text = if (state.dialogueAudioOnlyMode) {
            "Режим аудирования: слушайте реплики и открывайте текст по клику"
        } else {
            "Послушайте диалог — нажмите на любое слово для разбора"
        },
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
            selected = state.dialogueSlowSpeed,
            onClick = onToggleSlowSpeed,
            label = { Text(if (state.dialogueSlowSpeed) "0.75×" else "1.0×") },
        )
        FilterChip(
            selected = state.dialogueShadowPause,
            onClick = onToggleShadowPause,
            label = { Text("Пауза-повтор") },
        )
        FilterChip(
            selected = state.dialogueAudioOnlyMode,
            onClick = onToggleAudioOnly,
            leadingIcon = { Icon(Icons.Outlined.Headphones, contentDescription = null, modifier = Modifier.size(15.dp)) },
            label = { Text("Только аудио") },
        )
        FilterChip(
            selected = state.hideDialogueTranslation,
            onClick = onToggleHideTranslation,
            leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(15.dp)) },
            label = { Text("Без перевода") },
        )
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

    var lastSceneShown = ""
    state.lesson.dialogue.forEachIndexed { idx, line ->
        if (line.sceneRu.isNotBlank() && line.sceneRu != lastSceneShown) {
            lastSceneShown = line.sceneRu
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Сцена: ${line.sceneRu}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        val isActive = state.activeDialogueLineIndex == idx
        val peekKey = "dlg_$idx"
        val isLinePeeked = idx in state.peekedDialogueLines
        val showJpText = !state.dialogueAudioOnlyMode || isLinePeeked
        val showTranslation = !state.hideDialogueTranslation || isLinePeeked
        val revealReading = state.showPhoneticHints || peekKey in state.peekedReadings
        val readingDuplicatesJp = line.reading.isBlank() ||
            KanaUtils.katakanaToHiragana(line.reading.trim()) == KanaUtils.katakanaToHiragana(line.jp.trim())
        val chips = state.dialogueTokensByLine[idx].orEmpty()
        Card(
            onClick = { onSpeakLine(line.jp, line.reading, "dlg_${state.lesson.id}_$idx", slowRate) },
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
                        text = line.speaker.trim().take(1).uppercase(),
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
                            if (showJpText) {
                                Surface(
                                    onClick = { onOpenSentenceXRay(line.jp) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = "Разбор",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = "Озвучить реплику",
                                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (!showJpText) {
                        Surface(
                            onClick = { onTogglePeekLine(idx) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Нажмите на карточку, чтобы прослушать · или сюда, чтобы открыть текст",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    } else {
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
                        if (!readingDuplicatesJp) {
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
                        if (showTranslation) {
                            if (state.showLiteralDialogue && line.literalRu.isNotBlank()) {
                                Text(
                                    text = "Дословно: ${line.literalRu}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            Text(text = line.naturalRu, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Surface(
                                onClick = { onTogglePeekLine(idx) },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = "Показать перевод",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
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
internal fun VocabKanjiStepContent(
    state: LessonPlayerUiState,
    onSpeak: (String, String) -> Unit,
    onInspectKanji: (String) -> Unit,
    onMarkKnown: (org.tsumugi.core.model.Lexeme) -> Unit,
    onMineWord: (org.tsumugi.core.model.Lexeme) -> Unit,
    onToggleHideTranslations: () -> Unit,
    onTogglePeekVocab: (String) -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    var showBonusVocab by remember(state.lesson.id) { mutableStateOf(false) }

    val (coreVocab, bonusVocab) = remember(state.resolvedVocab, state.coreVocabContextByKey) {
        val core = state.resolvedVocab.filter { it.knowledgeKey in state.coreVocabContextByKey }
        val bonus = state.resolvedVocab.filter { it.knowledgeKey !in state.coreVocabContextByKey }
        if (core.size >= 4) core to bonus else state.resolvedVocab to emptyList()
    }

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
        text = if (state.lesson.usesCourseDripQueue) {
            "После сдачи урока (≥ ${state.lesson.passThresholdPercent}%) весь пакет откроется в очередь курса и будет поступать в повторения порциями. Знакомые слова отметьте «Знаю», а важные можно сразу отправить в FSRS."
        } else {
            "В конце урока все эти слова можно отправить в повторения для закрепления."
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (bonusVocab.isNotEmpty()) {
                    "Ключевые слова в уроке (${coreVocab.size})"
                } else {
                    "Слова урока (${state.resolvedVocab.size})"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = state.hideVocabTranslations,
                onClick = onToggleHideTranslations,
                leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Проверка себя", style = MaterialTheme.typography.labelSmall) },
            )
        }

        coreVocab.forEach { lex ->
            LessonVocabWordCard(
                lex = lex,
                contextSentence = state.coreVocabContextByKey[lex.knowledgeKey],
                isKnown = lex.knowledgeKey in state.knownLexemeKeys,
                isMined = lex.knowledgeKey in state.minedVocabKeys,
                hideTranslation = state.hideVocabTranslations && lex.knowledgeKey !in state.peekedVocabKeys,
                onSpeak = onSpeak,
                onTogglePeek = { onTogglePeekVocab(lex.knowledgeKey) },
                onMarkKnown = { onMarkKnown(lex) },
                onMineWord = { onMineWord(lex) },
            )
        }

        if (bonusVocab.isNotEmpty()) {
            Surface(
                onClick = { showBonusVocab = !showBonusVocab },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Дополнительные слова пакета (${bonusVocab.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Войдут в очередь курса после сдачи урока",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        if (showBonusVocab) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (showBonusVocab) {
                bonusVocab.forEach { lex ->
                    LessonVocabWordCard(
                        lex = lex,
                        contextSentence = null,
                        isKnown = lex.knowledgeKey in state.knownLexemeKeys,
                        isMined = lex.knowledgeKey in state.minedVocabKeys,
                        hideTranslation = state.hideVocabTranslations && lex.knowledgeKey !in state.peekedVocabKeys,
                        onSpeak = onSpeak,
                        onTogglePeek = { onTogglePeekVocab(lex.knowledgeKey) },
                        onMarkKnown = { onMarkKnown(lex) },
                        onMineWord = { onMineWord(lex) },
                    )
                }
            }
        }
    } else if (state.lesson.vocabWords.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.lesson.vocabWords.forEach { rawKey ->
                val cleanWord = rawKey.substringBefore(':').trim()
                val cleanReading = rawKey.substringAfter(':', "").trim()
                Surface(
                    onClick = { onSpeak(cleanWord, cleanReading) },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = tsumugiCardBorder(),
                ) {
                    Text(text = cleanWord, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun LessonVocabWordCard(
    lex: org.tsumugi.core.model.Lexeme,
    contextSentence: String?,
    isKnown: Boolean,
    isMined: Boolean,
    hideTranslation: Boolean,
    onSpeak: (String, String) -> Unit,
    onTogglePeek: () -> Unit,
    onMarkKnown: () -> Unit,
    onMineWord: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val pitchReading = lex.reading.ifBlank { lex.expression }
    val showPitch = lex.pitchPattern.isNotBlank() && pitchReading.isNotBlank()
    Card(
        onClick = {
            onSpeak(lex.expression, lex.reading)
            if (hideTranslation) onTogglePeek()
        },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isKnown) semantics.knownMoss.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(text = lex.expression, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (showPitch) {
                        PitchAccentDiagram(reading = pitchReading, pitchPattern = lex.pitchPattern)
                    } else if (lex.reading.isNotBlank() && lex.reading != lex.expression) {
                        Text(
                            text = lex.reading,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (hideTranslation) {
                        Text(
                            text = "Нажмите, чтобы проверить перевод и услышать слово",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            text = lex.glossRu.ifBlank { lex.glossEn },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(
                    Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = "Озвучить",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (!contextSentence.isNullOrBlank()) {
                Text(
                    text = "В уроке: $contextSentence",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = { if (!isKnown) onMarkKnown() },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isKnown) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = if (isKnown) "Знаю ✓" else "Уже знаю",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isKnown) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
                if (!isKnown) {
                    Surface(
                        onClick = { if (!isMined) onMineWord() },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isMined) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ) {
                        Text(
                            text = if (isMined) "В FSRS ✓" else "+ В FSRS",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMined) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

