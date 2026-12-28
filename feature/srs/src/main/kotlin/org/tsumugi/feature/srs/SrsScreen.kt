package org.tsumugi.feature.srs

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.KanjiPracticeCanvas
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PitchAccentDiagram
import org.tsumugi.core.designsystem.PracticeGuideMode
import org.tsumugi.core.designsystem.WabiSectionHeader
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.knowledge.FsrsScheduler
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.FsrsReviewMode
import org.tsumugi.core.model.ReviewRating
import org.tsumugi.feature.drills.CourseHomePanel
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SrsScreen(
    onOpenLesson: (String) -> Unit = {},
    onOpenStory: (String) -> Unit = {},
    onOpenKanjiPractice: (String) -> Unit = {},
    onOpenKanaGate: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SrsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    val semantics = LocalTsumugiColors.current
    // 0 = Structured Course (Kana Gate + lessons + textbooks), 1 = FSRS-5 Review, 2 = Practice Hub
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    var requestedPracticeStudio by rememberSaveable { mutableStateOf<String?>(null) }
    var editingNoteEntityId by rememberSaveable { mutableStateOf<String?>(null) }
    var noteDraft by rememberSaveable { mutableStateOf("") }
    var confirmBlacklist by rememberSaveable { mutableStateOf(false) }
    var showLeechDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshQueue()
    }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshQueue()
        onPauseOrDispose { }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WabiSectionHeader(
                title = if (isRu) "Учёба · 学習" else "Study · 学習",
            )
            if (subTab == 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.queue.isNotEmpty()) {
                        IconButton(onClick = { confirmBlacklist = true }) {
                            Icon(
                                Icons.Outlined.Block,
                                contentDescription = "Исключить (Blacklist)",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (state.canUndo) {
                        IconButton(onClick = viewModel::undoLastRating) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val reviewLabel = if (isRu) {
            if (state.totalDueCount > 0) "Повтор (${state.totalDueCount})" else "Повтор"
        } else {
            if (state.totalDueCount > 0) "Review (${state.totalDueCount})" else "Review"
        }
        val tabs = listOf(
            if (isRu) "Курс" else "Course",
            reviewLabel,
            if (isRu) "Практика" else "Practice",
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                    label = {
                        Text(
                            text = label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (subTab) {
            0 -> {
                CourseHomePanel(
                    dueFsrsCount = state.totalDueCount,
                    todayReviews = state.todayReviews,
                    onOpenLesson = onOpenLesson,
                    onStartFsrs = { subTab = 1 },
                    onOpenKanaGate = onOpenKanaGate,
                    onOpenStory = onOpenStory,
                    onOpenGrammar = {
                        requestedPracticeStudio = "GRAMMAR"
                        subTab = 2
                    },
                )
                return
            }
            2 -> {
                PracticeHubPanel(
                    onOpenLesson = onOpenLesson,
                    onOpenKanjiStudio = { onOpenKanjiPractice("") },
                    initialStudioName = requestedPracticeStudio,
                    onInitialStudioConsumed = { requestedPracticeStudio = null },
                    modifier = Modifier.fillMaxSize(),
                )
                return
            }
        }

        // Queue type filter bar (All / Words / Grammar / Kanji / Ghosts)
        if (state.totalDueCount > 0 || state.queueFilter != SrsQueueFilter.ALL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val filterOptions = listOf(
                    SrsQueueFilter.ALL to (if (isRu) "Все" else "All"),
                    SrsQueueFilter.LEXEME to (if (isRu) "Слова" else "Words"),
                    SrsQueueFilter.GRAMMAR to (if (isRu) "Грамматика" else "Grammar"),
                    SrsQueueFilter.KANJI to (if (isRu) "Кандзи" else "Kanji"),
                    SrsQueueFilter.GHOSTS to (if (isRu) "👻 Призраки" else "👻 Ghosts"),
                )
                filterOptions.forEach { (filter, baseLabel) ->
                    val count = state.filterCounts[filter] ?: 0
                    val chipText = if (count > 0 || filter == SrsQueueFilter.ALL) "$baseLabel ($count)" else baseLabel
                    FilterChip(
                        selected = state.queueFilter == filter,
                        onClick = { viewModel.setQueueFilter(filter) },
                        label = {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        val current = state.queue.firstOrNull()
        if (current == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = tsumugiCardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (state.vacationModeEnabled) {
                            Text(text = "休", fontSize = 48.sp, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (isRu) "Режим отпуска активен" else "Vacation Freeze Active",
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isRu) {
                                    "Повторения поставлены на паузу (${state.vacationDaysElapsed} дн.). При возвращении расписание всех карточек аккуратно сдвинется вперёд — никакого завала!"
                                } else {
                                    "Reviews are paused (${state.vacationDaysElapsed}d). Resuming shifts all due dates forward cleanly with zero backlog."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = viewModel::resumeFromVacation,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isRu) "Вернуться из отпуска (сдвинуть график)" else "Resume & Shift Schedule")
                            }
                        } else if (state.totalDueCount > 0 && state.queueFilter != SrsQueueFilter.ALL) {
                            Text(text = "整", fontSize = 44.sp, color = semantics.knownMoss)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (isRu) "В этом фильтре карточек нет" else "No Cards in This Filter",
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isRu) {
                                    "В общей очереди FSRS-5 ещё ${state.totalDueCount} карточек других типов."
                                } else {
                                    "${state.totalDueCount} cards of other types remain in your FSRS-5 queue."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = { viewModel.setQueueFilter(SrsQueueFilter.ALL) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (isRu) "Показать все карточки (${state.totalDueCount})"
                                    else "Show All Cards (${state.totalDueCount})",
                                )
                            }
                        } else if (state.isReviewCapReached) {
                            Text(text = "和", fontSize = 48.sp, color = semantics.knownMoss)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (isRu) "На сегодня всё! Отличная работа" else "All Done for Today!",
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isRu) {
                                    "Дневной лимит защиты от выгорания выполнен (${state.todayReviews}/${state.dailyReviewCap}). Ещё ${state.deferredReviewCount} повторений мягко перенесены на завтра. Сейчас лучше почитать живой текст!"
                                } else {
                                    "Daily anti-burnout cap reached (${state.todayReviews}/${state.dailyReviewCap}). ${state.deferredReviewCount} remaining reviews are smoothed to tomorrow. Enjoy 5 minutes of reading instead!"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onOpenLibrary,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isRu) "Почитать 5 мин в Библиотеке" else "Read 5 Min in Library")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { subTab = 0 },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isRu) "Перейти к урокам курса" else "Go to Course Lessons")
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            TextButton(onClick = { viewModel.allowMoreReviews(20) }) {
                                Text(
                                    if (isRu) "Хочу повторить ещё +20 карточек" else "Review +20 More Anyway",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            Text(text = "静", fontSize = 48.sp, color = semantics.knownMoss)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (state.hiddenNewCardsCount > 0 || state.todayReviews > 0) {
                                    if (isRu) "На сегодня всё! Повторы закрыты" else "All Done for Today!"
                                } else {
                                    if (isRu) "Очередь FSRS-5 пуста" else "FSRS-5 Queue Clear"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (state.hiddenNewCardsCount > 0) {
                                    if (isRu) {
                                        "Сегодня повторено: ${state.todayReviews} · новых: ${state.todayNewCards}/${state.dailyNewCardLimit}. В запасе ещё ${state.hiddenNewCardsCount} новых карточек — они спокойно подождут до завтра, чтобы память не перегружалась."
                                    } else {
                                        "Reviewed today: ${state.todayReviews} · new: ${state.todayNewCards}/${state.dailyNewCardLimit}. ${state.hiddenNewCardsCount} new cards will wait calmly for tomorrow."
                                    }
                                } else if (isRu) {
                                    "Сегодня повторено: ${state.todayReviews}. Лучшее закрепление сейчас — 5 минут живого чтения в Библиотеке или следующий урок курса."
                                } else {
                                    "Reviewed today: ${state.todayReviews}. Best next step: 5 minutes of reading in Library or your next Course lesson."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            if (!state.statusMessage.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                HankoBadge(
                                    text = state.statusMessage!!,
                                    containerColor = semantics.knownMoss.copy(alpha = 0.16f),
                                    contentColor = semantics.knownMoss,
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onOpenLibrary,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isRu) "Перейти к чтению (Библиотека)" else "Read in Library")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { subTab = 0 },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isRu) "Перейти к урокам курса" else "Go to Course Lessons")
                            }
                            if (state.todayReviews == 0 && state.hiddenNewCardsCount == 0) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(5, 4, 3, 2).forEach { lvl ->
                                        OutlinedButton(
                                            onClick = { viewModel.loadJlptStarterDeck(lvl) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("N$lvl", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                            if (state.hiddenNewCardsCount > 0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                TextButton(onClick = { viewModel.allowMoreNewCards(5) }) {
                                    Text(
                                        if (isRu) "Изучить сверх лимита (+5)" else "Study +5 Extra Anyway",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            return
        }

        LaunchedEffect(current.card.entityId, state.reviewMode) {
            viewModel.loadExtrasForCurrentCard(current)
            if (state.reviewMode == FsrsReviewMode.LISTENING && !state.isAnswerVisible) {
                viewModel.speakCurrentCard(current)
            }
        }

        // Top meta row: Type + Learn Ahead + Ghost Badge + Leech Rescue + Auto/Manual FSRS modes
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val typeLabel = when (current.knowledge.entityType) {
                EntityType.GRAMMAR -> if (isRu) "ГРАММАТИКА" else "GRAMMAR"
                EntityType.KANJI_READ -> if (isRu) "КАНДЗИ · ЧТЕНИЕ" else "KANJI · READ"
                EntityType.KANJI_WRITE -> if (isRu) "КАНДЗИ · ПРОПИСЬ" else "KANJI · WRITE"
                EntityType.KANA -> if (isRu) "КАНА · ЛОВУШКА" else "KANA · TRAP"
                EntityType.LEXEME -> if (isRu) "ЛЕКСИКА" else "VOCAB"
            }
            HankoBadge(text = typeLabel)
            if (state.estimatedMinutes > 0) {
                HankoBadge(
                    text = if (isRu) "${state.queue.size} · ≈${state.estimatedMinutes} мин" else "${state.queue.size} · ≈${state.estimatedMinutes}m",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isLearnAheadCard) {
                HankoBadge(
                    text = if (isRu) "⏱ Доучивание" else "⏱ Learn Ahead",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            if (current.knowledge.ghostLevel > 0) {
                HankoBadge(
                    text = "👻 ×${current.knowledge.ghostLevel}",
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            if (current.knowledge.fsrs.lapses >= 4) {
                Surface(
                    onClick = { showLeechDialog = true },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = if (isRu) "🩸 Пиявка (${current.knowledge.fsrs.lapses}) · Разобрать" else "🩸 Leech (${current.knowledge.fsrs.lapses})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            FilterChip(
                selected = state.autoModeEnabled,
                onClick = viewModel::enableAutoMode,
                label = { Text(if (isRu) "✨ Авто" else "✨ Auto", style = MaterialTheme.typography.labelSmall) },
            )
            listOf(
                FsrsReviewMode.READING to (if (isRu) "Чтение" else "Read"),
                FsrsReviewMode.QUIZ to (if (isRu) "Квиз" else "Quiz"),
                FsrsReviewMode.SENTENCE_BUILD to (if (isRu) "Сборка" else "Build"),
                FsrsReviewMode.LISTENING to (if (isRu) "Слух" else "Audio"),
                FsrsReviewMode.WRITING to (if (isRu) "Пропись" else "Write"),
            ).forEach { (m, lbl) ->
                FilterChip(
                    selected = !state.autoModeEnabled && state.reviewMode == m,
                    onClick = { viewModel.setReviewMode(m) },
                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val frameBitmap = remember(current.card.imagePath) {
            current.card.imagePath?.let { p ->
                runCatching { File(p).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) } }.getOrNull()
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = tsumugiCardBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (frameBitmap != null && (state.isAnswerVisible || state.reviewMode == FsrsReviewMode.READING)) {
                    Image(
                        bitmap = frameBitmap.asImageBitmap(),
                        contentDescription = "Mined Video Frame",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                }

                // Front face depends on active FSRS / Renshuu Mastery mode
                when {
                    state.reviewMode == FsrsReviewMode.LISTENING && !state.isAnswerVisible -> {
                        Button(
                            onClick = { viewModel.speakCurrentCard(current) },
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isRu) "Прослушать слово" else "Play Audio")
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (isRu) "Режим аудирования: вспомните слово и значение на слух"
                            else "Listening mode: recall the word & meaning by ear",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    state.reviewMode == FsrsReviewMode.WRITING && !state.isAnswerVisible && state.writingStrokeData != null -> {
                        Text(
                            text = if (isRu && current.card.glossRu.isNotBlank()) current.card.glossRu.take(48) else current.card.glossEn.take(48),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        if (state.writingStrokeList.size > 1) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                state.writingStrokeList.forEachIndexed { idx, sData ->
                                    val done = idx < state.writingCharIndex
                                    val active = idx == state.writingCharIndex
                                    HankoBadge(
                                        text = when {
                                            done -> "✓ ${sData.literal}"
                                            active -> "● ${idx + 1}/${state.writingStrokeList.size}"
                                            else -> "□"
                                        },
                                        containerColor = when {
                                            done -> semantics.knownMoss.copy(alpha = 0.2f)
                                            active -> MaterialTheme.colorScheme.primaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        contentColor = when {
                                            done -> semantics.knownMoss
                                            active -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                        val stepHint = if (state.writingStrokeList.size > 1) {
                            if (isRu) "кандзи ${state.writingCharIndex + 1}/${state.writingStrokeList.size} · "
                            else "kanji ${state.writingCharIndex + 1}/${state.writingStrokeList.size} · "
                        } else ""
                        Text(
                            text = "${current.card.reading} · ${stepHint}${state.writingCompletedStrokes}/${state.writingStrokeData!!.strokeCount}画",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        KanjiPracticeCanvas(
                            strokeData = state.writingStrokeData!!,
                            guideMode = PracticeGuideMode.HINTS,
                            completedStrokes = state.writingCompletedStrokes,
                            animateTrigger = 0,
                            onStrokeEvaluated = { matched, _ -> viewModel.onWritingStrokeEvaluated(matched) },
                            modifier = Modifier.fillMaxWidth(0.70f),
                        )
                    }
                    state.reviewMode == FsrsReviewMode.QUIZ && !state.isAnswerVisible &&
                        current.knowledge.entityType == EntityType.GRAMMAR && state.grammarCloze != null -> {
                        val cloze = state.grammarCloze!!
                        Text(
                            text = if (isRu) "ГРАММАТИКА · АКТИВНАЯ ПОДСТАНОВКА (Cloze)" else "GRAMMAR · ACTIVE CLOZE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(8.dp))
                        val clozeSentence = buildAnnotatedString {
                            append(cloze.beforeBlank)
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)) {
                                append("【${state.quizTypedInput.ifBlank { "＿＿＿" }}】")
                            }
                            append(cloze.afterBlank)
                        }
                        Text(
                            text = clozeSentence,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (isRu) cloze.translationRu.ifBlank { cloze.translationEn } else cloze.translationEn.ifBlank { cloze.translationRu },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (cloze.hintRu.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = "💡 ${cloze.hintRu}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = state.quizTypedInput,
                            onValueChange = viewModel::onQuizTypedChange,
                            singleLine = true,
                            label = { Text(if (isRu) "Вставьте конструкцию (Romaji → ひらがな)" else "Fill blank (Romaji→Kana)") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { viewModel.submitGrammarClozeAnswer() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = viewModel::submitGrammarClozeAnswer,
                            enabled = state.quizTypedInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (isRu) "Проверить конструкцию" else "Check Pattern")
                        }
                    }
                    state.reviewMode == FsrsReviewMode.QUIZ && !state.isAnswerVisible -> {
                        val canTypeReading = current.knowledge.entityType == EntityType.LEXEME &&
                            current.card.reading.isNotBlank() &&
                            current.card.expression != current.card.reading &&
                            org.tsumugi.core.nlp.KanaUtils.containsKanji(current.card.expression)
                        val useTypingVector = canTypeReading && (current.knowledge.fsrs.reps >= 2 || state.quizMcOptions.isEmpty())
                        Text(
                            text = when {
                                useTypingVector -> "ВЕКТОР ВВОДА (Mastery ≥ 2 · Romaji→ひらがな)"
                                state.quizMcOptions.isNotEmpty() -> "АДАПТИВНЫЙ КВИЗ"
                                else -> "САМОПРОВЕРКА (чтение / значение)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = current.card.expression,
                            fontSize = if (current.card.expression.length <= 6) 42.sp else 28.sp,
                            style = MaterialTheme.typography.headlineLarge,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        if (useTypingVector) {
                            OutlinedTextField(
                                value = state.quizTypedInput,
                                onValueChange = viewModel::onQuizTypedChange,
                                singleLine = true,
                                label = { Text(if (isRu) "Введите чтение (латиницей или каной)" else "Type reading (Romaji or Kana)") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { viewModel.submitTypedQuizAnswer() }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = viewModel::submitTypedQuizAnswer,
                                enabled = state.quizTypedInput.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isRu) "Проверить чтение" else "Check Reading")
                            }
                        } else if (state.quizMcOptions.isNotEmpty()) {
                            state.quizMcOptions.forEach { opt ->
                                OutlinedButton(
                                    onClick = { viewModel.answerMultipleChoice(opt) },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                ) {
                                    Text(opt, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 2.dp))
                                }
                            }
                        } else {
                            Text(
                                text = if (isRu) "Вспомните значение и нажмите «Показать ответ»" else "Recall the meaning and tap Show Answer",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    state.reviewMode == FsrsReviewMode.SENTENCE_BUILD && !state.isAnswerVisible && state.sentenceOrdered.size >= 3 -> {
                        Text(
                            text = if (isRu) "СБОРКА ПРЕДЛОЖЕНИЯ (Jumble)" else "SENTENCE BUILDER",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        val hintTr = state.fallbackExample?.let { ex -> if (isRu) ex.ru.ifBlank { ex.en } else ex.en }
                            ?: if (isRu) current.card.glossRu else current.card.glossEn
                        Text(
                            text = "Соберите фразу со словом 「${current.card.expression}」:\n$hintTr",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            FlowRow(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (state.sentenceBuiltTiles.isEmpty()) {
                                    Text(
                                        text = if (isRu) "Нажимайте на плитки ниже..." else "Tap tiles below...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    state.sentenceBuiltTiles.forEach { tile ->
                                        Surface(
                                            onClick = { viewModel.removeBuiltSentenceTile(tile) },
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                        ) {
                                            Text(tile.second, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.sentenceAvailableTiles.forEach { tile ->
                                Surface(
                                    onClick = { viewModel.tapAvailableSentenceTile(tile) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Text(tile.second, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            enabled = state.sentenceAvailableTiles.isEmpty(),
                            onClick = viewModel::checkSentenceBuilder,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (isRu) "Проверить порядок" else "Check Order")
                        }
                    }
                    else -> {
                        if (!state.isAnswerVisible && state.reviewMode == FsrsReviewMode.WRITING && state.writingStrokeData == null) {
                            Text(
                                text = if (isRu) "Пропись недоступна для этой карточки — показан режим чтения" else "Stroke data unavailable — showing Read mode",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(6.dp))
                        } else if (!state.isAnswerVisible && state.reviewMode == FsrsReviewMode.SENTENCE_BUILD && state.sentenceOrdered.size < 3) {
                            Text(
                                text = if (isRu) "Нет примера предложения для сборки — показан режим чтения" else "No example sentence available — showing Read mode",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = current.card.expression,
                                fontSize = if (current.card.expression.length <= 6) 44.sp else 30.sp,
                                style = MaterialTheme.typography.headlineLarge,
                                textAlign = TextAlign.Center,
                            )
                            IconButton(onClick = { viewModel.speakCurrentCard(current) }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.VolumeUp,
                                    contentDescription = "Pronounce",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

                // Quiz / Grammar Cloze / Sentence Builder verdict banner
                val clozeEval = state.grammarClozeEval
                val verdict = state.quizWasCorrect ?: state.sentenceWasCorrect
                if (state.isAnswerVisible && clozeEval != null) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = if (clozeEval.isCorrect) semantics.knownMoss.copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (isRu) clozeEval.feedbackRu else clozeEval.feedbackEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (clozeEval.isCorrect) semantics.knownMoss else MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    if (state.canRetryTypo) {
                        TextButton(onClick = viewModel::retryTypoOnCurrentCard) {
                            Text(
                                text = if (isRu) "↩ Опечатка · переввести" else "↩ Typo · retype",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                } else if (state.isAnswerVisible && verdict != null) {
                    Spacer(Modifier.height(8.dp))
                    HankoBadge(
                        text = if (verdict) "✓ Верно! Выберите «Хорошо»" else "✕ Ошибка — выберите «Снова» (👻 Призрак)",
                        containerColor = if (verdict) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.errorContainer,
                        contentColor = if (verdict) semantics.knownMoss else MaterialTheme.colorScheme.onErrorContainer,
                    )
                    if (state.canRetryTypo) {
                        TextButton(onClick = viewModel::retryTypoOnCurrentCard) {
                            Text(
                                text = if (isRu) "↩ Опечатка · переввести" else "↩ Typo · retype",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

                // Sentence context (either mined sentence or live Tatoeba fallback example!)
                val displaySentence = current.card.sentenceJp.ifBlank { state.fallbackExample?.jp.orEmpty() }
                if (displaySentence.isNotBlank() && (state.isAnswerVisible || state.reviewMode == FsrsReviewMode.READING)) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val highlighted = buildAnnotatedString {
                        val target = current.card.expression
                        val idx = displaySentence.indexOf(target)
                        if (idx >= 0) {
                            append(displaySentence.substring(0, idx))
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)) {
                                append(target)
                            }
                            append(displaySentence.substring(idx + target.length))
                        } else {
                            append(displaySentence)
                        }
                    }
                    val hasStudioAudio = state.hasStudioSentenceAudio && displaySentence == current.card.sentenceJp
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.speakCardSentence(current, displaySentence) },
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (hasStudioAudio) {
                                HankoBadge(
                                    text = if (isRu) "🎧 Студийное аудио" else "🎧 Studio Audio",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            Text(
                                text = highlighted,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                            if (state.isAnswerVisible && state.fallbackExample != null) {
                                val tr = if (isRu) state.fallbackExample!!.ru.ifBlank { state.fallbackExample!!.en } else state.fallbackExample!!.en
                                if (tr.isNotBlank()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = tr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.isAnswerVisible) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(14.dp))

                    if (current.knowledge.entityType == EntityType.GRAMMAR) {
                        Text(
                            text = current.card.reading,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (current.card.reading.isNotBlank()) {
                        PitchAccentDiagram(
                            reading = current.card.reading,
                            pitchPattern = current.card.pitchPattern,
                            showPitchColor = state.pitchColorEnabled,
                        )
                    }

                    val transMatch = remember(current.card.expression, current.card.reading) {
                        if (current.knowledge.entityType == EntityType.LEXEME) {
                            org.tsumugi.core.nlp.TransitivityPairsCatalog.findMatch(current.card.expression, current.card.reading)
                        } else null
                    }
                    if (transMatch != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val tag = if (transMatch.isTransitive) "他動 (を)" else "自動 (が)"
                        val partnerRole = if (transMatch.isTransitive) "自動" else "他動"
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "$tag · ${transMatch.selfPhraseJp}\n↔ $partnerRole: ${transMatch.partnerKanji}（${transMatch.partnerReading}）· ${transMatch.partnerPhraseJp}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (isRu && current.card.glossRu.isNotBlank()) {
                        Text(
                            text = current.card.glossRu,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        if (current.card.glossEn.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = current.card.glossEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        Text(
                            text = current.card.glossEn.ifBlank { current.card.glossRu },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }

                    // Personal user mnemonic / note
                    val userNote = state.userNotes["card::${current.card.entityId}"]?.customMnemonic.orEmpty()
                    Spacer(modifier = Modifier.height(6.dp))
                    if (userNote.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "★ $userNote",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            noteDraft = userNote
                            editingNoteEntityId = current.card.entityId
                        },
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (userNote.isBlank()) "Добавить свою заметку" else "Изменить заметку", style = MaterialTheme.typography.labelSmall)
                    }

                    Text(
                        text = if (isRu) {
                            "S: ${String.format(Locale.US, "%.1f", current.knowledge.fsrs.stability)}д · Повторов: ${current.knowledge.fsrs.reps} · Сегодня: ${state.todayReviews}"
                        } else {
                            "S: ${String.format(Locale.US, "%.1f", current.knowledge.fsrs.stability)}d · Reps: ${current.knowledge.fsrs.reps} · Today: ${state.todayReviews}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (!state.isAnswerVisible) {
            Button(
                onClick = viewModel::revealAnswer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(if (isRu) "Показать ответ" else "Show Answer")
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val ratings = listOf(
                    Triple(ReviewRating.AGAIN, if (isRu) "Снова" else "Again", semantics.unknownVermilion),
                    Triple(ReviewRating.HARD, if (isRu) "Трудно" else "Hard", MaterialTheme.colorScheme.onSurfaceVariant),
                    Triple(ReviewRating.GOOD, if (isRu) "Хорошо" else "Good", semantics.knownMoss),
                    Triple(ReviewRating.EASY, if (isRu) "Легко" else "Easy", semantics.learningIndigo),
                )
                ratings.forEach { (rating, label, accent) ->
                    val intervalMs = state.intervalPreviews[rating] ?: 0L
                    val intervalStr = FsrsScheduler.formatIntervalCompact(intervalMs, russian = isRu)
                    OutlinedButton(
                        onClick = { viewModel.submitRating(rating) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = intervalStr,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLeechDialog && state.queue.isNotEmpty()) {
        val target = state.queue.first()
        val userNote = state.userNotes["card::${target.card.entityId}"]?.customMnemonic.orEmpty()
        val leechConfusables = remember(target.card.expression) {
            org.tsumugi.core.nlp.KanaUtils.extractUniqueKanji(target.card.expression)
                .flatMap { org.tsumugi.core.nlp.KanjiConfusableCatalog.groupsFor(it) }
                .distinctBy { it.chars }
        }
        AlertDialog(
            onDismissRequest = { showLeechDialog = false },
            title = {
                Text(
                    text = if (isRu) "🩸 Разбор «пиявки»: ${target.card.expression}" else "🩸 Leech Rescue: ${target.card.expression}",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (isRu) {
                            "Промахов: ${target.knowledge.fsrs.lapses} · Повторов: ${target.knowledge.fsrs.reps}. Попробуйте связать карточку с образом или контекстом:"
                        } else {
                            "Lapses: ${target.knowledge.fsrs.lapses} · Reps: ${target.knowledge.fsrs.reps}. Anchor it with a mnemonic or fresh context:"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val mnemonic = state.leechKanjiEntry?.mnemonicRu?.ifBlank { state.leechKanjiEntry?.mnemonicEn.orEmpty() }
                        ?: state.leechGrammarPoint?.nuanceRu?.ifBlank { state.leechGrammarPoint?.nuanceEn.orEmpty() }
                        ?: ""
                    if (mnemonic.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "💡 $mnemonic",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    if (leechConfusables.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (isRu) "👀 Похожие кандзи (частая причина промахов):" else "👀 Look-Alike Kanji Twins:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                leechConfusables.forEach { grp ->
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        grp.chars.forEach { ch ->
                                            HankoBadge(
                                                text = ch,
                                                containerColor = MaterialTheme.colorScheme.surface,
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.clickable {
                                                    showLeechDialog = false
                                                    onOpenKanjiPractice(ch)
                                                },
                                            )
                                        }
                                    }
                                    Text(
                                        text = grp.tipRu,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                    if (state.extraExamples.isNotEmpty()) {
                        Text(
                            text = if (isRu) "Примеры в контексте (нажмите для озвучки):" else "Context examples (tap to listen):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        state.extraExamples.forEach { ex ->
                            Surface(
                                onClick = { viewModel.audioEngine.speak(ex.jp) },
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("🔊 ${ex.jp}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    val tr = if (isRu) ex.ru.ifBlank { ex.en } else ex.en
                                    if (tr.isNotBlank()) {
                                        Text(tr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showLeechDialog = false
                            noteDraft = userNote
                            editingNoteEntityId = target.card.entityId
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (isRu) "✏️ Написать свою ассоциацию" else "✏️ Edit Personal Mnemonic")
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showLeechDialog = false }) {
                    Text(if (isRu) "Понятно" else "Got It")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showLeechDialog = false
                        confirmBlacklist = true
                    },
                ) {
                    Text(if (isRu) "Отложить карточку" else "Suspend")
                }
            },
        )
    }

    if (confirmBlacklist && state.queue.isNotEmpty()) {
        val target = state.queue.first()
        AlertDialog(
            onDismissRequest = { confirmBlacklist = false },
            title = { Text(if (isRu) "Исключить карточку?" else "Suspend Card?") },
            text = {
                Text(
                    if (isRu) {
                        "Карточка «${target.card.expression}» будет исключена из очереди повторений FSRS-5. Вы сможете отменить это действие кнопкой отмены."
                    } else {
                        "\"${target.card.expression}\" will be suspended from FSRS-5 reviews. You can still undo immediately after."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmBlacklist = false
                        viewModel.blacklistCurrentCard()
                    },
                ) { Text(if (isRu) "Исключить" else "Suspend") }
            },
            dismissButton = {
                TextButton(onClick = { confirmBlacklist = false }) { Text(if (isRu) "Отмена" else "Cancel") }
            },
        )
    }

    val editId = editingNoteEntityId
    if (editId != null) {
        AlertDialog(
            onDismissRequest = { editingNoteEntityId = null },
            title = { Text(if (isRu) "Личная заметка / мнемоника" else "Personal Mnemonic / Note") },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    label = { Text(if (isRu) "Ваша ассоциация" else "Your note") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCardNote(editId, noteDraft)
                        editingNoteEntityId = null
                    },
                ) { Text(if (isRu) "Сохранить" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteEntityId = null }) { Text(if (isRu) "Отмена" else "Cancel") }
            },
        )
    }
}
