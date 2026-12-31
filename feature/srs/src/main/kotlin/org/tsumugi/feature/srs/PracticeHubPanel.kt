package org.tsumugi.feature.srs

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.feature.drills.ActiveOutputStudioPanel
import org.tsumugi.feature.drills.DrillsStudioPanel
import org.tsumugi.feature.drills.PodcastChokaiStudioPanel
import org.tsumugi.feature.grammar.GrammarStudioPanel

private enum class StudioTier(val titleRu: String) {
    CORE("База · ежедневная практика"),
    ADVANCED("Углубление и экзамен"),
    GAMES("Игры на лексику"),
}

private enum class PracticeStudio(
    val titleRu: String,
    val subtitleRu: String,
    val badge: String,
    val icon: ImageVector,
    val tier: StudioTier,
) {
    GRAMMAR(
        titleRu = "Грамматика",
        subtitleRu = "469 правил, ввод, 37 таблиц нюансов и RU→JP",
        badge = "N5–N1",
        icon = Icons.AutoMirrored.Outlined.MenuBook,
        tier = StudioTier.CORE,
    ),
    KANJI_STUDIO(
        titleRu = "Кандзи и пропись",
        subtitleRu = "2 136 Дзёё, 662 мнемоники N5–N3, 214 радикалов и каллиграфия",
        badge = "Пропись",
        icon = Icons.Outlined.Brush,
        tier = StudioTier.CORE,
    ),
    CONJUGATION(
        titleRu = "Спряжения · 自動/他動",
        subtitleRu = "Формы глаголов/прил. и 107 пар 自動詞↔他動詞",
        badge = "Формы · ペア",
        icon = Icons.Outlined.AutoFixHigh,
        tier = StudioTier.CORE,
    ),
    PODCAST_CHOKAI(
        titleRu = "Подкаст и 聴解",
        subtitleRu = "Плейлист 47 диалогов (фон), слепое слушание и 30 заданий JLPT",
        badge = "Аудио 聴解",
        icon = Icons.Outlined.Headphones,
        tier = StudioTier.CORE,
    ),
    PITCH(
        titleRu = "Питч и Shadowing",
        subtitleRu = "Тоновой акцент, эталон диктора и запись голоса",
        badge = "Интонация",
        icon = Icons.Outlined.GraphicEq,
        tier = StudioTier.ADVANCED,
    ),
    COUNTERS(
        titleRu = "Числа и Аудиоблиц",
        subtitleRu = "16 счётных суффиксов, даты 1–31日 и 60с блиц на слух",
        badge = "16 + 60с",
        icon = Icons.Outlined.Pin,
        tier = StudioTier.ADVANCED,
    ),
    ACTIVE_OUTPUT(
        titleRu = "Перевод и 日記",
        subtitleRu = "100 переводов RU→JP с автопроверкой и 10 дневников",
        badge = "Письмо",
        icon = Icons.Outlined.EditNote,
        tier = StudioTier.ADVANCED,
    ),
    JLPT_EXAM(
        titleRu = "Пробный JLPT",
        subtitleRu = "Экзамен N5 / N4 с таймером (лексика, грамматика, 読解 и 聴解)",
        badge = "N5 · N4",
        icon = Icons.Outlined.Quiz,
        tier = StudioTier.ADVANCED,
    ),
    SHIRITORI(
        titleRu = "Сиритори · しりとり",
        subtitleRu = "Словесная дуэль с ботом по словарю (N5–N3 и все слова)",
        badge = "Лексика",
        icon = Icons.Outlined.AutoFixHigh,
        tier = StudioTier.GAMES,
    ),
    CROSSWORD(
        titleRu = "Кроссворд · クロス",
        subtitleRu = "Японский кроссворд по вашим словам или JLPT N5–N3",
        badge = "Кроссворд",
        icon = Icons.Outlined.EditNote,
        tier = StudioTier.GAMES,
    ),
}

@Composable
fun PracticeHubPanel(
    onOpenLesson: (String) -> Unit,
    onOpenKanjiStudio: () -> Unit = {},
    initialStudioName: String? = null,
    onInitialStudioConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var activeStudioName by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(initialStudioName) {
        if (!initialStudioName.isNullOrBlank()) {
            activeStudioName = initialStudioName
            onInitialStudioConsumed()
        }
    }
    val activeStudio = activeStudioName?.let { name ->
        runCatching { PracticeStudio.valueOf(name) }.getOrNull()
    }

    BackHandler(enabled = activeStudio != null) {
        activeStudioName = null
    }

    if (activeStudio == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val selectStudio: (PracticeStudio) -> Unit = { studio ->
                if (studio == PracticeStudio.KANJI_STUDIO) {
                    onOpenKanjiStudio()
                } else {
                    activeStudioName = studio.name
                }
            }
            StudioTier.entries.forEachIndexed { idx, tier ->
                if (idx > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = tier.titleRu,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StudioCardGrid(
                    studios = PracticeStudio.entries.filter { it.tier == tier },
                    onSelect = selectStudio,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = { activeStudioName = null },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Назад",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Все тренажёры")
                    }
                    Text(
                        text = activeStudio.titleRu,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (activeStudio) {
                PracticeStudio.GRAMMAR -> GrammarStudioPanel(
                    onOpenLesson = onOpenLesson,
                    modifier = Modifier.fillMaxSize(),
                )
                PracticeStudio.KANJI_STUDIO -> Unit
                PracticeStudio.CONJUGATION -> DrillsStudioPanel(fixedStudioIndex = 0)
                PracticeStudio.COUNTERS -> DrillsStudioPanel(fixedStudioIndex = 1)
                PracticeStudio.PITCH -> DrillsStudioPanel(fixedStudioIndex = 2)
                PracticeStudio.PODCAST_CHOKAI -> PodcastChokaiStudioPanel(modifier = Modifier.fillMaxSize())
                PracticeStudio.ACTIVE_OUTPUT -> ActiveOutputStudioPanel(modifier = Modifier.fillMaxSize())
                PracticeStudio.JLPT_EXAM -> DrillsStudioPanel(fixedStudioIndex = 5)
                PracticeStudio.SHIRITORI -> DrillsStudioPanel(fixedStudioIndex = 3)
                PracticeStudio.CROSSWORD -> DrillsStudioPanel(fixedStudioIndex = 4)
            }
        }
    }
}

@Composable
private fun StudioCardGrid(
    studios: List<PracticeStudio>,
    onSelect: (PracticeStudio) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        studios.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { studio ->
                    PracticeStudioCard(
                        studio = studio,
                        onClick = { onSelect(studio) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PracticeStudioCard(
    studio: PracticeStudio,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                ) {
                    Icon(
                        imageVector = studio.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp),
                    )
                }
                HankoBadge(
                    text = studio.badge,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Text(
                text = studio.titleRu,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = studio.subtitleRu,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 2,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
