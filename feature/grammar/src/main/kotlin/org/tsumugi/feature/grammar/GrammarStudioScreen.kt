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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrammarStudioPanel(
    onOpenLesson: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: GrammarViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    var articlePoint by remember { mutableStateOf<GrammarPoint?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        val knownCount = state.allPoints.count { state.statusMap[it.id] == KnowledgeStatus.KNOWN }
        val cmpTotal = GrammarComparisonCatalog.comparisons.size
        Text(
            text = if (isRu) {
                "Освоено: $knownCount / ${state.allPoints.size} · Таблиц нюансов: $cmpTotal · RU→JP: ${RussianGovernmentCatalog.entries.size}"
            } else {
                "Mastered: $knownCount / ${state.allPoints.size} · Nuance Tables: $cmpTotal"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Mode switcher: Rules | Bunpro Fill-in-Blank | Nuance Comparisons (36) | RU->JP Government | Context Quiz
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val modes = listOf(
                GrammarSubMode.GUIDE to (if (isRu) "Правила (${state.allPoints.size})" else "Rules (${state.allPoints.size})"),
                GrammarSubMode.BUNPRO_FILL to (if (isRu) "Ввод (${state.fillBankSize})" else "Fill (${state.fillBankSize})"),
                GrammarSubMode.COMPARISONS to (if (isRu) "Сравнения ($cmpTotal)" else "Nuances ($cmpTotal)"),
                GrammarSubMode.GOVERNMENT to (if (isRu) "Управление RU→JP" else "RU→JP Traps"),
                GrammarSubMode.CONTEXT_QUIZ to (if (isRu) "Квиз" else "Quiz"),
            )
            items(modes) { (mode, label) ->
                FilterChip(
                    selected = state.subMode == mode,
                    onClick = { viewModel.selectSubMode(mode) },
                    label = { Text(label) },
                )
            }
        }

        // JLPT level filter available on all modes
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val levels = listOf(0 to (if (isRu) "Все" else "All"), 5 to "N5", 4 to "N4", 3 to "N3", 2 to "N2", 1 to "N1")
            items(levels) { (lvl, label) ->
                FilterChip(
                    selected = state.jlptFilter == lvl,
                    onClick = { viewModel.selectJlpt(lvl) },
                    label = { Text(label) },
                )
            }
        }

        if (state.subMode == GrammarSubMode.GUIDE || state.subMode == GrammarSubMode.COMPARISONS || state.subMode == GrammarSubMode.GOVERNMENT) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = {
                    Text(
                        if (state.subMode == GrammarSubMode.GOVERNMENT) {
                            "Поиск глагола, частицы (に/を/が) или русской ловушки..."
                        } else if (isRu) {
                            "Поиск правила, паттерна (〜てしまう), значения..."
                        } else {
                            "Search grammar pattern, meaning, formation..."
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (state.subMode) {
            GrammarSubMode.BUNPRO_FILL -> {
                BunproFillBlankView(
                    fill = state.fillState,
                    isRu = isRu,
                    onInputChange = viewModel::onFillInputChanged,
                    onSubmit = viewModel::submitFillAnswer,
                    onNext = viewModel::nextFillQuestion,
                    onSpeak = { viewModel.audioEngine.speak(it) },
                )
            }
            GrammarSubMode.COMPARISONS -> {
                GrammarComparisonsList(
                    groups = state.filteredComparisons,
                    isRu = isRu,
                    onSpeak = { viewModel.audioEngine.speak(it) },
                )
            }
            GrammarSubMode.GOVERNMENT -> {
                RussianGovernmentView(
                    entries = state.filteredGovernment,
                    onSpeak = { viewModel.audioEngine.speak(it) },
                )
            }
            GrammarSubMode.CONTEXT_QUIZ -> {
                val quiz = state.quizQuestion
                if (quiz != null) {
                    GrammarQuizView(
                        quiz = quiz,
                        streak = state.quizCorrectStreak,
                        isRu = isRu,
                        onSelect = viewModel::answerQuiz,
                        onNext = viewModel::nextQuizQuestion,
                    )
                }
            }
            GrammarSubMode.GUIDE -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.filteredPoints, key = { it.id }) { point ->
                        val status = state.statusMap[point.id] ?: KnowledgeStatus.NEW
                        val expanded = state.expandedId == point.id
                        GrammarRuleCard(
                            point = point,
                            status = status,
                            linkedCourseLesson = state.grammarLessonLinks[point.id],
                            expanded = expanded,
                            isRu = isRu,
                            onToggleExpand = { articlePoint = point },
                            onOpenArticle = { articlePoint = point },
                            onToggleKnown = { viewModel.toggleKnown(point) },
                            onMineFsrs = { viewModel.mineToFsrs(point) },
                            onSpeak = { jp -> viewModel.audioEngine.speak(jp) },
                        )
                    }
                }
            }
        }
    }

    val openPoint = articlePoint
    if (openPoint != null) {
        ModalBottomSheet(
            onDismissRequest = { articlePoint = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            GrammarArticleSheetContent(
                point = openPoint,
                status = state.statusMap[openPoint.id] ?: KnowledgeStatus.NEW,
                linkedCourseLesson = state.grammarLessonLinks[openPoint.id],
                isRu = isRu,
                onSpeak = { jp -> viewModel.audioEngine.speak(jp) },
                onMineFsrs = { viewModel.mineToFsrs(openPoint) },
                onToggleKnown = { viewModel.toggleKnown(openPoint) },
                onOpenLesson = { lessonId ->
                    articlePoint = null
                    onOpenLesson(lessonId)
                },
            )
        }
    }
}

@Composable
private fun BunproFillBlankView(
    fill: FillBlankState,
    isRu: Boolean,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onNext: () -> Unit,
    onSpeak: (String) -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val q = fill.question
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HankoBadge(text = "N${q.jlpt} · ${q.grammarTitle}")
            Text(
                text = if (isRu) "Серия: ${fill.streak} · Верно: ${fill.totalCorrect}" else "Streak: ${fill.streak} · OK: ${fill.totalCorrect}",
                style = MaterialTheme.typography.labelMedium,
                color = semantics.knownMoss,
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = tsumugiCardBorder(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val blankDisplay = if (fill.evaluation != null) {
                    q.acceptedAnswers.first()
                } else {
                    fill.inputText.ifBlank { "＿＿＿" }
                }
                val sentenceAnnotated = buildAnnotatedString {
                    append(q.beforeBlank)
                    withStyle(
                        SpanStyle(
                            color = when {
                                fill.evaluation == null -> MaterialTheme.colorScheme.primary
                                fill.evaluation.isCorrect -> semantics.knownMoss
                                else -> MaterialTheme.colorScheme.error
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    ) {
                        append("【$blankDisplay】")
                    }
                    append(q.afterBlank)
                }
                Text(text = sentenceAnnotated, style = MaterialTheme.typography.titleLarge)

                Text(
                    text = if (isRu) q.translationRu else q.translationEn,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = "Подсказка: ${q.hintRu}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }

                OutlinedTextField(
                    value = fill.inputText,
                    onValueChange = onInputChange,
                    enabled = fill.evaluation == null,
                    singleLine = true,
                    label = { Text(if (isRu) "Ввод (Romaji → ひらがな на лету)" else "Type answer (auto Romaji→Kana)") },
                    placeholder = { Text("de / teimasu / youni...") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth(),
                )

                fill.evaluation?.let { eval ->
                    Surface(
                        color = if (eval.isCorrect) semantics.knownMoss.copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isRu) eval.feedbackRu else eval.feedbackEn,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (eval.isCorrect) semantics.knownMoss else MaterialTheme.colorScheme.onErrorContainer,
                            )
                            TextButton(
                                onClick = { onSpeak("${q.beforeBlank}${q.acceptedAnswers.first()}${q.afterBlank}") },
                            ) {
                                Text("Прослушать правильное предложение")
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onSubmit,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            if (fill.evaluation == null) {
                                if (isRu) "Проверить ответ" else "Check Answer"
                            } else {
                                if (isRu) "Следующее →" else "Next →"
                            }
                        )
                    }
                    if (fill.evaluation == null) {
                        OutlinedButton(onClick = onNext) {
                            Text(if (isRu) "Пропустить" else "Skip")
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun GrammarRuleCard(
    point: GrammarPoint,
    status: KnowledgeStatus,
    linkedCourseLesson: LinkedCourseLesson?,
    expanded: Boolean,
    isRu: Boolean,
    onToggleExpand: () -> Unit,
    onOpenArticle: () -> Unit,
    onToggleKnown: () -> Unit,
    onMineFsrs: () -> Unit,
    onSpeak: (String) -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val legacyLesson = remember(point.titleJp, point.jlpt, linkedCourseLesson) {
        if (linkedCourseLesson != null) null
        else LessonCurriculumCatalog.findLessonForGrammarTitle(point.titleJp, point.jlpt)
    }
    val badgeText = when {
        linkedCourseLesson != null -> if (isRu) linkedCourseLesson.badgeRu else linkedCourseLesson.badgeEn
        legacyLesson != null -> if (isRu) "Урок ${legacyLesson.number}" else "L${legacyLesson.number}"
        else -> null
    }
    val isInFsrs = status == KnowledgeStatus.LEARNING || status == KnowledgeStatus.KNOWN
    Card(
        onClick = onOpenArticle,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = point.titleJp, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = point.formation,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                HankoBadge(
                    text = "N${point.jlpt}" + if (status == KnowledgeStatus.KNOWN) " · ✓" else "",
                    containerColor = when (status) {
                        KnowledgeStatus.KNOWN -> semantics.knownMoss.copy(alpha = 0.18f)
                        KnowledgeStatus.LEARNING -> semantics.learningIndigo.copy(alpha = 0.18f)
                        else -> MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = if (isRu) point.summaryRu else point.summaryEn,
                style = MaterialTheme.typography.bodyMedium,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onOpenArticle,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isRu) "Подробный разбор" else "Full Guide")
                    }
                    if (badgeText != null) {
                        HankoBadge(
                            text = badgeText,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                TextButton(
                    onClick = onMineFsrs,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        if (isInFsrs) {
                            if (isRu) "✓ В FSRS" else "✓ In FSRS"
                        } else {
                            if (isRu) "+ В FSRS" else "+ FSRS"
                        }
                    )
                }
            }
        }
    }
}

