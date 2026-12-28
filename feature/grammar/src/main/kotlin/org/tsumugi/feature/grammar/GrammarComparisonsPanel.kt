package org.tsumugi.feature.grammar

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.text.SpanStyle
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
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.nlp.GrammarComparisonCatalog
import org.tsumugi.core.nlp.LessonCurriculumCatalog
import org.tsumugi.core.nlp.RussianGovernmentCatalog
import java.util.Locale

@Composable
internal fun GrammarComparisonsList(
    groups: List<GrammarComparisonCatalog.ComparisonGroup>,
    isRu: Boolean,
    onSpeak: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(groups, key = { it.id }) { group ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isRu) group.titleRu else group.titleEn,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        HankoBadge(text = "N${group.jlpt}")
                    }
                    group.items.forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = item.pattern,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (isRu) item.nuanceRu else item.nuanceEn,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Surface(
                                onClick = { onSpeak(item.exampleJp) },
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(text = "🔊 ${item.exampleJp}", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = item.exampleRu,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    if (group.constraints.isNotEmpty()) {
                        DbjgConstraintMatrix(group = group)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DbjgConstraintMatrix(
    group: GrammarComparisonCatalog.ComparisonGroup,
) {
    val semantics = LocalTsumugiColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = "МАТРИЦА ДОПУСТИМОСТИ (〇 можно · △ нюанс · × нельзя)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            // Column header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Контекст",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1.9f),
                )
                group.items.forEach { item ->
                    val shortPat = item.pattern
                        .substringBefore("（")
                        .substringBefore("(")
                        .trim()
                        .take(9)
                    Text(
                        text = shortPat,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            HorizontalDivider(color = semantics.subtleBorder)
            group.constraints.forEachIndexed { rIdx, row ->
                if (rIdx > 0) HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.55f))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = row.contextRu,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1.9f),
                    )
                    group.items.indices.forEach { colIdx ->
                        val mark = row.marks.getOrNull(colIdx) ?: "—"
                        val markColor = when (mark) {
                            "〇" -> semantics.knownMoss
                            "△" -> MaterialTheme.colorScheme.tertiary
                            "×" -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(
                            text = mark,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = markColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RussianGovernmentView(
    entries: List<RussianGovernmentCatalog.GovernmentEntry>,
    onSpeak: (String) -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val quizPool = remember { RussianGovernmentCatalog.entries }
    var quizIdx by remember { mutableIntStateOf(0) }
    var pickedParticle by remember { mutableStateOf<String?>(null) }
    var quizStreak by remember { mutableIntStateOf(0) }
    var showAspectSection by remember { mutableStateOf(false) }

    val currentQuiz = quizPool[quizIdx % quizPool.size]
    val quizOptions = remember(currentQuiz.id) {
        val extras = listOf("に", "を", "が", "で", "と", "へ", "から")
        (listOf(currentQuiz.requiredParticle) + currentQuiz.wrongParticles + extras)
            .distinct()
            .take(4)
            .sortedBy { (it.hashCode() * 31 + currentQuiz.id.hashCode()) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Interactive Quick Particle Quiz
        item(key = "gov_quick_quiz") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "БЫСТРЫЙ ТЕСТ ЧАСТИЦ · УПРАВЛЕНИЕ RU→JP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        HankoBadge(
                            text = "Серия: $quizStreak",
                            containerColor = semantics.knownMoss.copy(alpha = 0.18f),
                            contentColor = semantics.knownMoss,
                        )
                    }
                    Text(
                        text = "Какая частица нужна с глаголом 「${currentQuiz.verbJp} (${currentQuiz.reading})」?",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "«${currentQuiz.exampleRu}»",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        quizOptions.forEach { part ->
                            val answered = pickedParticle != null
                            val isCorrect = part == currentQuiz.requiredParticle
                            val isPicked = part == pickedParticle
                            val bg = when {
                                !answered -> MaterialTheme.colorScheme.surface
                                isCorrect -> semantics.knownMoss.copy(alpha = 0.22f)
                                isPicked -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.surface
                            }
                            Surface(
                                onClick = {
                                    if (!answered) {
                                        pickedParticle = part
                                        quizStreak = if (isCorrect) quizStreak + 1 else 0
                                        if (isCorrect) onSpeak(currentQuiz.exampleJp)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = bg,
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        !answered -> MaterialTheme.colorScheme.outlineVariant
                                        isCorrect -> semantics.knownMoss
                                        isPicked -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = part,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp),
                                )
                            }
                        }
                    }
                    if (pickedParticle != null) {
                        val ok = pickedParticle == currentQuiz.requiredParticle
                        Surface(
                            color = if (ok) semantics.knownMoss.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (ok) "✓ Верно! ${currentQuiz.requiredParticle} ${currentQuiz.verbJp}" else "✕ Нужна частица 「${currentQuiz.requiredParticle}」",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ok) semantics.knownMoss else MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = currentQuiz.explanationRu,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onErrorContainer,
                                )
                                TextButton(
                                    onClick = { onSpeak(currentQuiz.exampleJp) },
                                    contentPadding = PaddingValues(0.dp),
                                ) {
                                    Text("🔊 ${currentQuiz.exampleJp}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        Button(
                            onClick = {
                                pickedParticle = null
                                quizIdx = (quizIdx + 1) % quizPool.size
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Следующий глагол →")
                        }
                    }
                }
            }
        }

        // 2. Collapsible Russian Aspect vs 〜ている section
        item(key = "aspect_header") {
            Surface(
                onClick = { showAspectSection = !showAspectSection },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Русский вид глагола vs 〜ている (${RussianGovernmentCatalog.aspectContrasts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Почему 結婚している = «женат», а 知っている = «знаю»",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = if (showAspectSection) "Скрыть ▲" else "Открыть ▼",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (showAspectSection) {
            items(RussianGovernmentCatalog.aspectContrasts, key = { it.id }) { contrast ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = tsumugiCardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = contrast.titleRu,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "${contrast.japaneseForm}  ⇄  ${contrast.russianEquivalent}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(text = contrast.trapRu, style = MaterialTheme.typography.bodySmall)
                        Surface(
                            onClick = { onSpeak(contrast.exampleJp) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "🔊 ${contrast.exampleJp} — ${contrast.exampleRu}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }
                }
            }
        }

        // 3. Verb Government Reference Cards
        items(entries, key = { it.id }) { entry ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HankoBadge(
                            text = "〜${entry.requiredParticle}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${entry.verbJp} (${entry.reading})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        HankoBadge(text = "N${entry.jlpt}")
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "⚠️ ${entry.russianTrap}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    Text(
                        text = entry.explanationRu,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Surface(
                        onClick = { onSpeak(entry.exampleJp) },
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(text = "🔊 ${entry.exampleJp}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = entry.exampleRu,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

