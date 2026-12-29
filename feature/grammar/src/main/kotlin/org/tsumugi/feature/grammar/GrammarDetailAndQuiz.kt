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
internal fun GrammarArticleSheetContent(
    point: GrammarPoint,
    status: KnowledgeStatus,
    linkedCourseLesson: LinkedCourseLesson?,
    isRu: Boolean,
    onSpeak: (String) -> Unit,
    onMineFsrs: () -> Unit,
    onToggleKnown: () -> Unit,
    onOpenLesson: (String) -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val legacyLesson = remember(point.titleJp, point.jlpt, linkedCourseLesson) {
        if (linkedCourseLesson != null) null
        else LessonCurriculumCatalog.findLessonForGrammarTitle(point.titleJp, point.jlpt)
    }
    val linkedSlides = linkedCourseLesson?.theorySlides ?: legacyLesson?.theorySlides.orEmpty()
    val linkedLessonNumberLabel = linkedCourseLesson?.let { "N${it.jlpt} Урока ${it.number}" }
        ?: legacyLesson?.let { "Урока ${it.number}" }
    val linkedLessonId = linkedCourseLesson?.lessonId ?: legacyLesson?.id
    val linkedLessonCta = when {
        linkedCourseLesson != null -> if (isRu) linkedCourseLesson.ctaRu else linkedCourseLesson.ctaEn
        legacyLesson != null -> if (isRu) "Пройти Урок ${legacyLesson.number} · ${legacyLesson.titleRu}" else "Open Lesson ${legacyLesson.number}"
        else -> null
    }
    val relatedCmps = remember(point.titleJp, point.jlpt) {
        GrammarComparisonCatalog.findComparisonsForGrammar(point.titleJp, point.jlpt)
    }
    val formationLegend = remember(point.formation) {
        parseFormationBreakdown(point.formation)
    }
    var minedToast by remember(point.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = point.titleJp,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (isRu) point.summaryRu else point.summaryEn,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            HankoBadge(
                text = "JLPT N${point.jlpt}",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }

        // 1. Attachment & Formation Table
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isRu) "КАК ПРИСОЕДИНЯЕТСЯ (ФОРМУЛА)" else "FORMATION",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = point.formation,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (formationLegend.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    formationLegend.forEach { (symbol, explanation) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = symbol,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "— $explanation",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 2. Deep Explanation & Nuance (+ Linked Lesson slide ONLY when that slide genuinely covers this rule!)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isRu) "Подробное объяснение и нюансы" else "Explanation & Nuance",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val nuanceText = if (isRu) point.nuanceRu else point.nuanceEn
                    if (nuanceText.isNotBlank()) {
                        Text(
                            text = nuanceText,
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 23.sp),
                        )
                    }
                    val coreTokens = remember(point.titleJp) {
                        point.titleJp
                            .replace("〜", "")
                            .replace("~", "")
                            .replace(Regex("\\([^)]*\\)|（[^）]*）"), "")
                            .split("/", "／", "・", " ")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                    }
                    val matchingSlide = linkedSlides.firstOrNull { slide ->
                        coreTokens.any { tok ->
                            slide.headingRu.contains(tok) || slide.formulaBox.contains(tok) || slide.bodyRu.contains(tok)
                        }
                    }
                    if (matchingSlide != null && linkedLessonNumberLabel != null && isRu) {
                        HorizontalDivider()
                        Text(
                            text = "Из $linkedLessonNumberLabel: ${matchingSlide.headingRu}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = parseGrammarBold(matchingSlide.bodyRu),
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                        )
                        if (matchingSlide.commonMistakeRu.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = parseGrammarBold("Частая ошибка: ${matchingSlide.commonMistakeRu}"),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Linked Course Lesson CTA
        if (linkedLessonId != null && linkedLessonCta != null) {
            Button(
                onClick = { onOpenLesson(linkedLessonId) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(
                    text = linkedLessonCta,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }

        // 4. Voiced Examples
        if (point.examples.isNotEmpty()) {
            Text(
                text = if (isRu) "Живые примеры (нажмите для озвучки)" else "Voiced Examples",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            point.examples.forEach { ex ->
                Surface(
                    onClick = { onSpeak(ex.jp) },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    border = tsumugiCardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ex.jp,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = "Озвучить",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (ex.reading.isNotBlank()) {
                            Text(
                                text = ex.reading,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = if (isRu) ex.ru else ex.en,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 5. Full Side-by-Side Nuance Comparisons
        if (relatedCmps.isNotEmpty()) {
            Text(
                text = if (isRu) "Отличия от похожих конструкций" else "Nuance Comparisons",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            relatedCmps.forEach { cmp ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)),
                    border = tsumugiCardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isRu) cmp.titleRu else cmp.titleEn,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        cmp.items.forEachIndexed { idx, item ->
                            if (idx > 0) HorizontalDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.pattern,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (isRu) item.nuanceRu else item.nuanceEn,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Surface(
                                    onClick = { onSpeak(item.exampleJp) },
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                ) {
                                    Text(
                                        text = "${item.exampleJp} — ${item.exampleRu}",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(8.dp),
                                    )
                                }
                            }
                        }
                        if (cmp.constraints.isNotEmpty()) {
                            DbjgConstraintMatrix(group = cmp)
                        }
                    }
                }
            }
        }

        // 6. Action Row
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    onMineFsrs()
                    minedToast = true
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    if (minedToast || status == KnowledgeStatus.LEARNING) {
                        if (isRu) "✓ Добавлено в FSRS" else "✓ Added to FSRS"
                    } else {
                        if (isRu) "+ В повторения" else "+ Mine FSRS"
                    }
                )
            }
            Button(
                onClick = onToggleKnown,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (status == KnowledgeStatus.KNOWN) semantics.knownMoss else MaterialTheme.colorScheme.secondary,
                ),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    if (status == KnowledgeStatus.KNOWN) {
                        if (isRu) "✓ Освоено" else "✓ Mastered"
                    } else {
                        if (isRu) "Пометить освоенным" else "Mark Known"
                    }
                )
            }
        }
    }
}

internal fun parseGrammarBold(raw: String) = buildAnnotatedString {
    var i = 0
    while (i < raw.length) {
        val start = raw.indexOf("**", i)
        if (start < 0) {
            append(raw.substring(i))
            break
        }
        val end = raw.indexOf("**", start + 2)
        if (end < 0) {
            append(raw.substring(i))
            break
        }
        append(raw.substring(i, start))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append(raw.substring(start + 2, end))
        }
        i = end + 2
    }
}

/** Parses standard Japanese grammar formation tokens into accurate Russian attachment hints. */
internal fun parseFormationBreakdown(formation: String): List<Pair<String, String>> {
    val result = mutableListOf<Pair<String, String>>()
    val checks = listOf(
        "V-volitional" to "волевая форма глагола (食べよう, 行こう, しよう)",
        "V-causative" to "побудительная форма глагола (食べさせる, 行かせる)",
        "V-stem" to "основа ます без самого ます (食べ-, 飲み-, 行き-)",
        "V-ば" to "условная ば-форма глагола (食べれば, 行けば)",
        "V-e" to "гласная ряда Э у глагола (Годан: У→Э; Итидан: без る)",
        "V-a" to "гласная ряда А / основа ない без ない (飲ま-, 行か-, 食べ-)",
        "V(て)" to "て-форма глагола (食べて, 飲んで, 書いて)",
        "V-て" to "て-форма глагола (食べて, 飲んで, 書いて)",
        "て形" to "て-форма глагола (食べて, 飲んで, 書いて)",
        "V(た)" to "прошедшая простая форма глагола (食べた, 行った)",
        "V-た" to "прошедшая простая форма глагола (食べた, 行った)",
        "た形" to "прошедшая простая форма глагола (食べた, 行った)",
        "V(ない)" to "отрицательная форма глагола (食べない, 行かない)",
        "V-ない" to "отрицательная форма глагола (食べない, 行かない)",
        "ない形" to "отрицательная форма глагола (食べない, 行かない)",
        "V(ます)" to "основа ます без самого ます (食べ-, 飲み-, 行き-)",
        "V-ます" to "основа ます без самого ます (食べ-, 飲み-, 行き-)",
        "V-dict" to "словарная форма глагола (食べる, 行く, する)",
        "V(dict)" to "словарная форма глагола (食べる, 行く, する)",
        "V(辞)" to "словарная форма глагола (食べる, 行く, する)",
        "辞書形" to "словарная форма глагола (食べる, 行く, する)",
        "V(plain)" to "простая форма глагола (食べる / 食べた / 食べない)",
        "Plain" to "простой стиль (словарная / た / ない форма)",
        "Negative" to "отрицательная форма сказуемого (〜ない / 〜くない / 〜じゃない)",
        "Clause" to "полное придаточное предложение в простом стиле",
        "い-Adj" to "い-прилагательное (高い, おいしい)",
        "I-adj" to "い-прилагательное (高い, おいしい)",
        "A-い" to "い-прилагательное (高い, おいしい)",
        "な-Adj" to "な-прилагательное (静か, 便利 — перед сущ. с な)",
        "Na-adj" to "な-прилагательное (静か, 便利 — перед сущ. с な)",
        "A-な" to "な-прилагательное (静か, 便利 — перед сущ. с な)",
        "N-の" to "существительное + частица の",
        "N + の" to "существительное + частица の",
        "N(の)" to "существительное + частица の",
    )
    val seenDesc = HashSet<String>()
    checks.forEach { (token, desc) ->
        if (formation.contains(token, ignoreCase = true) && seenDesc.add(desc)) {
            result.add(token to desc)
        }
    }
    // Only add standalone V if no hyphenated/parenthesized V-form was matched (prevents V-e / V-a false match)
    if (result.none { it.first.startsWith("V") } && Regex("""(?<![A-Za-z-])V(?![-(A-Za-z])|動詞""").containsMatchIn(formation)) {
        result.add("V" to "глагол в словарной/простой форме")
    }
    if (result.none { it.first.startsWith("N") } && Regex("""(?<![A-Za-z-])N(?![-(A-Za-z])|名詞""").containsMatchIn(formation)) {
        result.add("N" to "существительное (имя/предмет)")
    }
    return result.take(5)
}

@Composable
internal fun GrammarQuizView(
    quiz: GrammarQuizQuestion,
    streak: Int,
    isRu: Boolean,
    onSelect: (String) -> Unit,
    onNext: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = tsumugiCardBorder(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = if (isRu) "КОНТЕКСТНЫЙ КВИЗ · СЕРИЯ: $streak" else "CONTEXT QUIZ · STREAK: $streak",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = quiz.sentenceJp, style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isRu) quiz.translationRu else quiz.translationEn,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        quiz.options.forEach { opt ->
            val answered = quiz.selectedId != null
            val isCorrect = opt.id == quiz.target.id
            val isPicked = opt.id == quiz.selectedId
            val containerColor = when {
                !answered -> MaterialTheme.colorScheme.surface
                isCorrect -> semantics.knownMoss.copy(alpha = 0.22f)
                isPicked -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surface
            }
            OutlinedButton(
                onClick = { onSelect(opt.id) },
                colors = ButtonDefaults.outlinedButtonColors(containerColor = containerColor),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(text = "${opt.titleJp}  (N${opt.jlpt})", style = MaterialTheme.typography.titleMedium)
                    if (answered) {
                        Text(
                            text = if (isRu) opt.summaryRu else opt.summaryEn,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (quiz.selectedId != null) {
            Button(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (isRu) "Следующий вопрос →" else "Next Question →")
            }
        }
    }
}
