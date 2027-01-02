package org.tsumugi.feature.drills

import org.tsumugi.core.model.nextCourseLesson
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.dictionary.N5CourseRepository
import org.tsumugi.core.dictionary.N5ModuleMeta
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.CourseQueueSummary
import org.tsumugi.core.model.LessonCompletion
import org.tsumugi.core.model.N5CheckpointAsset
import org.tsumugi.core.model.N5CourseLesson
import org.tsumugi.core.model.N5StoryAsset
import org.tsumugi.core.nlp.KanaCurriculum
import org.tsumugi.core.nlp.N3BridgeCourse
import org.tsumugi.core.nlp.LessonCurriculumCatalog.StructuredLesson
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class LoadedCourseAssets(
    val n5Lessons: List<N5CourseLesson> = emptyList(),
    val n5Stories: Map<String, N5StoryAsset> = emptyMap(),
    val n5Checkpoints: Map<String, N5CheckpointAsset> = emptyMap(),
    val n4Lessons: List<N5CourseLesson> = emptyList(),
    val n4Stories: Map<String, N5StoryAsset> = emptyMap(),
    val n4Checkpoints: Map<String, N5CheckpointAsset> = emptyMap(),
)

@androidx.compose.runtime.Stable
data class CourseHomeUiState(
    val completedLessons: Map<String, LessonCompletion> = emptyMap(),
    val knownLexemeKeys: Set<String> = emptySet(),
    val todayReadingMs: Long = 0L,
    val todayNewCards: Int = 0,
    val dailyNewCardLimit: Int = 20,
    val kanaGateSkipped: Boolean = false,
    val queueSummary: CourseQueueSummary = CourseQueueSummary(),
    val n5Modules: List<N5ModuleMeta> = emptyList(),
    val n5Lessons: List<N5CourseLesson> = emptyList(),
    val n5Stories: Map<String, N5StoryAsset> = emptyMap(),
    val n5Checkpoints: Map<String, N5CheckpointAsset> = emptyMap(),
    val n4Modules: List<N5ModuleMeta> = emptyList(),
    val n4Lessons: List<N5CourseLesson> = emptyList(),
    val n4Stories: Map<String, N5StoryAsset> = emptyMap(),
    val n4Checkpoints: Map<String, N5CheckpointAsset> = emptyMap(),
    val activeDrafts: Map<String, LessonDraftSnapshot> = emptyMap(),
    val dripBanner: String? = null,
) {
    val isKanaGatePassed: Boolean
        get() = kanaGateSkipped || KanaCurriculum.isGatePassed(completedLessons.keys)

    val kanaCompletedSteps: Int
        get() = KanaCurriculum.completedStepCount(completedLessons.keys)

    val kanaTotalSteps: Int
        get() = KanaCurriculum.allSteps.size

    val todayReadingMinutes: Int
        get() = (todayReadingMs / 60_000L).toInt()

    /** Stage 5B: realistic daily reading habit goal raised to 5 minutes. */
    val hasReadToday: Boolean
        get() = todayReadingMs >= 5 * 60_000L

    fun knownPercentForLesson(vocabKeys: List<String>): Int {
        if (vocabKeys.isEmpty() || knownLexemeKeys.isEmpty()) return 0
        val knownCount = vocabKeys.count { raw ->
            val canonical = if (raw.contains(":")) raw.replaceFirst(":", "::") else "$raw::"
            canonical in knownLexemeKeys
        }
        return (knownCount * 100) / vocabKeys.size
    }

    fun hasCourseStepCompletedToday(): Boolean {
        val startOfDayMs = LocalDate.now(ZoneId.systemDefault())
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        return completedLessons.values.any { it.completedAtMs >= startOfDayMs }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CourseHomeViewModel @Inject constructor(
    knowledgeRepo: KnowledgeGraphRepository,
    prefsRepo: UserPreferencesRepository,
    private val n5CourseRepo: N5CourseRepository,
    private val dripCoordinator: CourseDripCoordinator,
    progressStore: LessonProgressStore,
) : ViewModel() {

    private val courseAssetsFlow = MutableStateFlow(LoadedCourseAssets())
    private val dripBannerFlow = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            courseAssetsFlow.value = LoadedCourseAssets(
                n5Lessons = n5CourseRepo.loadAllLessons(),
                n5Stories = n5CourseRepo.loadAllStories().associateBy { it.id },
                n5Checkpoints = n5CourseRepo.loadAllCheckpoints().associateBy { it.id },
                n4Lessons = n5CourseRepo.loadAllN4Lessons(),
                n4Stories = n5CourseRepo.loadAllN4Stories().associateBy { it.id },
                n4Checkpoints = n5CourseRepo.loadAllN4Checkpoints().associateBy { it.id },
            )
        }
    }

    private val queueSummaryFlow = prefsRepo.preferences.flatMapLatest { prefs ->
        knowledgeRepo.observeCourseQueueSummary(
            dailyWordLimit = prefs.courseDailyWords,
            dailyKanjiLimit = prefs.courseDailyKanji,
            dailyGrammarLimit = prefs.courseDailyGrammar,
        )
    }

    private val knownKeysFlow = knowledgeRepo.lexemeStatusMap.combine(knowledgeRepo.completedLessons) { statusMap, completed ->
        val known = statusMap.filterValues {
            it == org.tsumugi.core.model.KnowledgeStatus.KNOWN
        }.keys
        completed to known
    }

    val uiState: StateFlow<CourseHomeUiState> = combine(
        combine(
            knownKeysFlow,
            knowledgeRepo.observeTodayReadingMs(),
            knowledgeRepo.observeTodayNewCardCount(),
            prefsRepo.preferences,
        ) { a, b, c, d -> Quad4(a, b, c, d) },
        queueSummaryFlow,
        courseAssetsFlow,
        dripBannerFlow,
        progressStore.drafts,
    ) { core, qSummary, assets, banner, drafts ->
        val (completed, knownKeys) = core.a
        CourseHomeUiState(
            completedLessons = completed,
            knownLexemeKeys = knownKeys,
            todayReadingMs = core.b,
            todayNewCards = core.c,
            dailyNewCardLimit = core.d.dailyNewCardLimit,
            kanaGateSkipped = core.d.kanaGateSkipped,
            queueSummary = qSummary,
            n5Modules = n5CourseRepo.modules,
            n5Lessons = assets.n5Lessons,
            n5Stories = assets.n5Stories,
            n5Checkpoints = assets.n5Checkpoints,
            n4Modules = n5CourseRepo.n4Modules,
            n4Lessons = assets.n4Lessons,
            n4Stories = assets.n4Stories,
            n4Checkpoints = assets.n4Checkpoints,
            activeDrafts = drafts,
            dripBanner = banner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CourseHomeUiState(),
    )

    fun dripTodayCourseBatch() {
        viewModelScope.launch {
            val res = dripCoordinator.dripTodayBatchToFsrs()
            dripBannerFlow.value = if (res.total > 0) {
                "Введено в повторения: ${res.wordsIntroduced} слов · ${res.kanjiIntroduced} кандзи · ${res.grammarIntroduced} правил ✓"
            } else {
                "Все доступные на сегодня элементы курса уже введены ✓"
            }
        }
    }

    fun dismissDripBanner() {
        dripBannerFlow.value = null
    }

    private data class Quad4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}

@Composable
fun CourseHomePanel(
    dueFsrsCount: Int,
    todayReviews: Int,
    onOpenLesson: (String) -> Unit,
    onStartFsrs: () -> Unit,
    onOpenKanaGate: () -> Unit = {},
    onOpenStory: (String) -> Unit = {},
    onOpenGrammar: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: CourseHomeViewModel = hiltViewModel(),
) {
    val home by viewModel.uiState.collectAsStateWithLifecycle()
    val completedMap = home.completedLessons
    val semantics = LocalTsumugiColors.current

    val n5Lessons = home.n5Lessons
    val n4Lessons = home.n4Lessons
    val passedModules = (home.n5Modules + home.n4Modules)
        .filter { it.checkpointId in completedMap }.mapTo(mutableSetOf()) { it.id }
    val nextN5Lesson = n5Lessons.nextCourseLesson(completedMap.keys, passedModules)
    val nextN4Lesson = n4Lessons.nextCourseLesson(completedMap.keys, passedModules)
    val allN5Completed = n5Lessons.isNotEmpty() && nextN5Lesson == null
    val bridgeN3N1Lessons = N3BridgeCourse.roadmap
    val nextLegacyLesson = bridgeN3N1Lessons.firstOrNull { it.id !in completedMap }

    var selectedCourseLevel by rememberSaveable { mutableIntStateOf(5) }
    var autoSwitchedToN4 by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(allN5Completed) {
        if (allN5Completed && !autoSwitchedToN4) {
            selectedCourseLevel = 4
            autoSwitchedToN4 = true
        }
    }

    val nextActiveLesson = when {
        selectedCourseLevel == 4 -> nextN4Lesson ?: nextN5Lesson
        allN5Completed -> nextN4Lesson ?: nextN5Lesson
        else -> nextN5Lesson
    }

    val nextKanaStep = KanaCurriculum.nextStep(completedMap.keys)
    val recommendedStoryId = nextActiveLesson?.linkedStoryId?.ifBlank {
        if (nextActiveLesson.jlpt == 4) "story_n4_m1" else "graded_n5_intro"
    } ?: nextLegacyLesson?.linkedStoryId?.ifBlank { "graded_n5_intro" } ?: "story_n4_m5"

    val qSummary = home.queueSummary
    val fsrsDoneToday = dueFsrsCount == 0 && todayReviews > 0
    val courseStepDoneToday = home.hasCourseStepCompletedToday()
    val newCardsDoneToday = if (qSummary.totalQueued > 0) {
        qSummary.totalReadyToDripToday == 0 && qSummary.totalIntroducedToday > 0
    } else {
        home.todayNewCards >= home.dailyNewCardLimit || (home.todayNewCards > 0 && dueFsrsCount == 0)
    }
    val readingDoneToday = home.hasReadToday
    val dailyStepsDone = listOf(fsrsDoneToday, courseStepDoneToday, newCardsDoneToday, readingDoneToday).count { it }

    var pendingSoftGateLessonId by remember { mutableStateOf<String?>(null) }

    fun handleN5OrLegacyClick(lessonId: String, stage: String) {
        if (!home.isKanaGatePassed && stage != "KANA") {
            pendingSoftGateLessonId = lessonId
        } else {
            onOpenLesson(lessonId)
        }
    }

    var collapsedCsv by rememberSaveable { mutableStateOf("legacy_n4_n1") }
    val collapsedSet = collapsedCsv.split(',').filter { it.isNotBlank() }.toSet()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. 4-Step Daily Routine Hero Card («План дня»)
        item(key = "today_hero") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ПЛАН НА СЕГОДНЯ · 今日の学習",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (dailyStepsDone == 4) {
                                    "Все 4 шага дня выполнены!"
                                } else {
                                    "Ежедневный маршрут ($dailyStepsDone / 4)"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        HankoBadge(
                            text = "$dailyStepsDone / 4",
                            containerColor = if (dailyStepsDone == 4) {
                                semantics.knownMoss.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (dailyStepsDone == 4) {
                                semantics.knownMoss
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        )
                    }

                    LinearProgressIndicator(
                        progress = { (dailyStepsDone / 4f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = semantics.knownMoss,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )

                    DailyRoutineStepRow(
                        stepNumber = 1,
                        title = "Повторения карточек",
                        subtitle = when {
                            dueFsrsCount > 0 -> "В очереди: $dueFsrsCount · сегодня: $todayReviews"
                            todayReviews > 0 -> "Выполнено · $todayReviews повторов сегодня"
                            else -> "Очередь пуста — добавь слова из урока или чтения"
                        },
                        isDone = fsrsDoneToday,
                        onClick = onStartFsrs,
                    )
                    HorizontalDivider(color = semantics.subtleBorder)
                    DailyRoutineStepRow(
                        stepNumber = 2,
                        title = when {
                            !home.isKanaGatePassed -> "Ворота Каны"
                            nextActiveLesson != null -> "N${nextActiveLesson.jlpt} Урок ${nextActiveLesson.number} · ${nextActiveLesson.titleRu}"
                            nextLegacyLesson != null -> "${nextLegacyLesson.stage} · Урок ${nextLegacyLesson.number} · ${nextLegacyLesson.titleRu}"
                            else -> "Все уроки пройдены"
                        },
                        subtitle = when {
                            !home.isKanaGatePassed -> nextKanaStep?.let { "Шаг ${it.order}/${home.kanaTotalSteps}: ${it.titleRu}" }
                                ?: "Сдай экспресс-тест или открой курс"
                            courseStepDoneToday -> "Шаг курса сегодня выполнен ✓"
                            nextActiveLesson != null -> "~${nextActiveLesson.estimatedMinutes} мин · ${nextActiveLesson.subtitleRu}"
                            nextLegacyLesson != null -> "~${nextLegacyLesson.estimatedMinutes} мин · ${nextLegacyLesson.subtitleRu}"
                            else -> "Перейти к чтению"
                        },
                        isDone = courseStepDoneToday,
                        onClick = {
                            when {
                                !home.isKanaGatePassed -> onOpenKanaGate()
                                nextActiveLesson != null -> onOpenLesson(nextActiveLesson.id)
                                nextLegacyLesson != null -> onOpenLesson(nextLegacyLesson.id)
                                else -> onOpenStory(recommendedStoryId)
                            }
                        },
                    )
                    HorizontalDivider(color = semantics.subtleBorder)
                    DailyRoutineStepRow(
                        stepNumber = 3,
                        title = "Конвейер новых карточек",
                        subtitle = if (qSummary.totalQueued > 0 || qSummary.totalIntroducedToday > 0) {
                            "Введено сегодня: ${qSummary.totalIntroducedToday}/${qSummary.totalDailyLimit} · в запасе: ${qSummary.totalQueued}"
                        } else {
                            "${home.todayNewCards} / ${home.dailyNewCardLimit} новых карточек сегодня"
                        },
                        isDone = newCardsDoneToday,
                        onClick = {
                            if (qSummary.totalReadyToDripToday > 0) viewModel.dripTodayCourseBatch() else onStartFsrs()
                        },
                    )
                    HorizontalDivider(color = semantics.subtleBorder)
                    DailyRoutineStepRow(
                        stepNumber = 4,
                        title = "Чтение по уровню (цель: 5 мин)",
                        subtitle = if (home.hasReadToday) {
                            "Прочитано сегодня: ${home.todayReadingMinutes} мин ✓"
                        } else if (home.todayReadingMs > 0L) {
                            "Сегодня: ${home.todayReadingMinutes} / 5 мин — осталось чуть-чуть!"
                        } else {
                            "5 минут живого чтения в Читалке для ежедневного стрика"
                        },
                        isDone = readingDoneToday,
                        onClick = { onOpenStory(recommendedStoryId) },
                    )

                    if (qSummary.totalReadyToDripToday > 0) {
                        OutlinedButton(
                            onClick = viewModel::dripTodayCourseBatch,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Ввести порцию курса (+${qSummary.totalReadyToDripToday}: ${qSummary.remainingWordsToday} сл · ${qSummary.remainingKanjiToday} к · ${qSummary.remainingGrammarToday} гр)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    home.dripBanner?.let { banner ->
                        Surface(
                            onClick = viewModel::dismissDripBanner,
                            shape = RoundedCornerShape(10.dp),
                            color = semantics.knownMoss.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = banner,
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.knownMoss,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }

                    Button(
                        onClick = {
                            when {
                                dueFsrsCount > 0 -> onStartFsrs()
                                !home.isKanaGatePassed -> onOpenKanaGate()
                                nextActiveLesson != null -> onOpenLesson(nextActiveLesson.id)
                                nextLegacyLesson != null -> onOpenLesson(nextLegacyLesson.id)
                                else -> onOpenStory(recommendedStoryId)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                dueFsrsCount > 0 -> "Повторить карточки ($dueFsrsCount)"
                                !home.isKanaGatePassed -> "Открыть Ворота Каны (${home.kanaCompletedSteps}/${home.kanaTotalSteps})"
                                nextActiveLesson != null -> "Продолжить: N${nextActiveLesson.jlpt} Урок ${nextActiveLesson.number}"
                                nextLegacyLesson != null -> "Продолжить · ${nextLegacyLesson.stage} · Урок ${nextLegacyLesson.number}"
                                else -> "Перейти к чтению"
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // 2. Stage 0: Dedicated Interactive Kana Mastery Gate Card
        item(key = "kana_gate_card") {
            val kanaFraction = (home.kanaCompletedSteps.toFloat() / home.kanaTotalSteps.coerceAtLeast(1)).coerceIn(0f, 1f)
            Card(
                onClick = onOpenKanaGate,
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (home.isKanaGatePassed) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.36f)
                    },
                ),
                border = BorderStroke(
                    width = if (home.isKanaGatePassed) 1.dp else 1.4.dp,
                    color = if (home.isKanaGatePassed) semantics.knownMoss.copy(alpha = 0.45f) else MaterialTheme.colorScheme.secondary,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HankoBadge(
                            text = "СТУПЕНЬ 0",
                            containerColor = if (home.isKanaGatePassed) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.secondary,
                            contentColor = if (home.isKanaGatePassed) semantics.knownMoss else MaterialTheme.colorScheme.onSecondary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ворота Каны · かな入門",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = when {
                                    KanaCurriculum.EXPRESS_TEST_ID in completedMap -> "Экспресс-тест сдан · Ромадзи скрыт в N5+"
                                    home.kanaCompletedSteps == home.kanaTotalSteps -> "Все ${home.kanaTotalSteps} шагов освоены · Ромадзи скрыт в N5+"
                                    home.kanaGateSkipped -> "Пропущено · нажми для тренировки ловушек シ/ツ"
                                    else -> "${home.kanaTotalSteps} микро-шагов · пропись · аудио-пары · тест 40 вопр."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HankoBadge(
                            text = if (home.isKanaGatePassed) "✓ Готово" else "${home.kanaCompletedSteps}/${home.kanaTotalSteps}",
                            containerColor = if (home.isKanaGatePassed) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = if (home.isKanaGatePassed) semantics.knownMoss else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    if (!home.isKanaGatePassed) {
                        LinearProgressIndicator(
                            progress = { kanaFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    }
                }
            }
        }

        // Quick 1-tap Grammar (392) Reference, DBJG Matrices & Nechaeva RU->JP Government
        item(key = "grammar_quick_access") {
            Surface(
                onClick = onOpenGrammar,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Грамматика (469 конструкций · N5–N1)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Справочник, контекстный ввод, 37 таблиц нюансов и управление RU→JP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // 3. Structured Deep Course (JLPT N5 · 25, JLPT N4 · 22, JLPT N3+ · 30+ blocks, or Textbook Tracks)
        if (n5Lessons.isNotEmpty() || n4Lessons.isNotEmpty()) {
            // selectedCourseLevel: 5 = JLPT N5, 4 = JLPT N4, 3 = JLPT N3→N1, 0 = Textbooks (Genki / Minna / Tobira)
            val isTextbooksSelected = selectedCourseLevel == 0
            val isN3Selected = selectedCourseLevel == 3
            val isN4Selected = selectedCourseLevel == 4 && n4Lessons.isNotEmpty()
            val activeModules = if (isN4Selected) home.n4Modules else home.n5Modules
            val activeLessons = if (isN4Selected) n4Lessons else n5Lessons
            val activeStories = if (isN4Selected) home.n4Stories else home.n5Stories
            val activeCheckpoints = if (isN4Selected) home.n4Checkpoints else home.n5Checkpoints
            val activeNextLesson = if (isN4Selected) nextN4Lesson else nextN5Lesson
            val activeStageTag = if (isN4Selected) "N4" else "N5"
            val activeTitle = if (isN4Selected) {
                "Полный курс JLPT N4 · Второй год в Токио"
            } else {
                "Полный курс JLPT N5 · Аня в Токио"
            }

            item(key = "course_level_switcher") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isN4Selected && !isN3Selected && !isTextbooksSelected,
                        onClick = { selectedCourseLevel = 5 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 4),
                        label = { Text("N5", maxLines = 1, softWrap = false) },
                    )
                    SegmentedButton(
                        selected = isN4Selected,
                        onClick = { selectedCourseLevel = 4 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 4),
                        label = { Text("N4", maxLines = 1, softWrap = false) },
                    )
                    SegmentedButton(
                        selected = isN3Selected,
                        onClick = { selectedCourseLevel = 3 },
                        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 4),
                        label = { Text("N3+", maxLines = 1, softWrap = false) },
                    )
                    SegmentedButton(
                        selected = isTextbooksSelected,
                        onClick = { selectedCourseLevel = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 3, count = 4),
                        label = { Text("Учебники", maxLines = 1, softWrap = false) },
                    )
                }
            }

            if (isTextbooksSelected) {
                item(key = "embedded_textbooks") {
                    EmbeddedTextbookSchedulesHost()
                }
            } else if (isN3Selected) {
                val n3UnitsOnly = bridgeN3N1Lessons.filter { it.id.startsWith("n3_bridge_") }
                val advancedLessons = bridgeN3N1Lessons.filter { !it.id.startsWith("n3_bridge_") }
                val n3DoneCount = n3UnitsOnly.count { it.id in completedMap }
                val nextN3Id = bridgeN3N1Lessons.firstOrNull { it.id !in completedMap }?.id

                item(key = "course_header_N3") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Мост JLPT N3 · 30 блоков",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "140 правил, 750 слов, 378 кандзи и озвученные тексты N3–N2",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        HankoBadge(
                            text = "$n3DoneCount / ${n3UnitsOnly.size}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                items(n3UnitsOnly, key = { it.id }) { lesson ->
                    val completion = completedMap[lesson.id]
                    LessonRoadmapRow(
                        lesson = lesson,
                        completion = completion,
                        draft = home.activeDrafts[lesson.id],
                        isCurrent = lesson.id == nextN3Id && completion == null,
                        onClick = { handleN5OrLegacyClick(lesson.id, lesson.stage) },
                    )
                }

                if (advancedLessons.isNotEmpty()) {
                    item(key = "advanced_n2_n1_header") {
                        Text(
                            text = "Продвинутый уровень N3→N1 (${advancedLessons.size} уроков)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    items(advancedLessons, key = { it.id }) { lesson ->
                        val completion = completedMap[lesson.id]
                        LessonRoadmapRow(
                            lesson = lesson,
                            completion = completion,
                            draft = home.activeDrafts[lesson.id],
                            isCurrent = lesson.id == nextN3Id && completion == null,
                            onClick = { handleN5OrLegacyClick(lesson.id, lesson.stage) },
                        )
                    }
                }
            } else {
                item(key = "course_header_$activeStageTag") {
                    val doneCount = activeLessons.count { it.id in completedMap }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = activeTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        HankoBadge(
                            text = "$doneCount / ${activeLessons.size}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                activeModules.forEach { mod ->
                    val modLessons = activeLessons.filter { it.moduleId == mod.id }
                    if (modLessons.isEmpty()) return@forEach
                    val modDone = modLessons.count { it.id in completedMap }
                    val modVocab = modLessons.flatMap { it.vocabKeys }.distinct()
                    val modKnownPct = home.knownPercentForLesson(modVocab)
                    val modCheckpoint = activeCheckpoints[mod.checkpointId]
                    val key = "${activeStageTag}_${mod.id}"
                    val isCollapsed = key in collapsedSet

                    item(key = "header_$key") {
                        Surface(
                            onClick = {
                                val updated = if (isCollapsed) collapsedSet - key else collapsedSet + key
                                collapsedCsv = updated.joinToString(",")
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                            border = tsumugiCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    HankoBadge(
                                        text = "$activeStageTag · М${mod.number}",
                                        containerColor = if (modDone == modLessons.size) semantics.knownMoss.copy(alpha = 0.22f) else MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = if (modDone == modLessons.size) semantics.knownMoss else MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = mod.titleRu, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = mod.subtitleRu,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = "$modDone/${modLessons.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Icon(
                                        if (isCollapsed) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (modDone < modLessons.size && modKnownPct >= 75 && modCheckpoint != null && modCheckpoint.id !in completedMap) {
                                    Surface(
                                        onClick = { handleN5OrLegacyClick(modCheckpoint.id, activeStageTag) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = semantics.knownMoss.copy(alpha = 0.16f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "$modKnownPct% слов модуля уже знакомо — сдать контрольную сразу →",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = semantics.knownMoss,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!isCollapsed) {
                        items(modLessons, key = { it.id }) { lesson ->
                            val completion = completedMap[lesson.id]
                            val isCurrent = lesson.id == activeNextLesson?.id && completion == null
                            val knownPct = if (completion == null) home.knownPercentForLesson(lesson.vocabKeys) else 0
                            N5LessonRoadmapRow(
                                lesson = lesson,
                                completion = completion,
                                draft = home.activeDrafts[lesson.id],
                                isCurrent = isCurrent,
                                knownPercent = knownPct,
                                onClick = { handleN5OrLegacyClick(lesson.id, activeStageTag) },
                            )
                        }

                        activeStories[mod.storyId]?.let { story ->
                            val cleanStoryTitle = story.titleRu
                                .removePrefix("Рассказ ${mod.number} · ")
                                .removePrefix("Рассказ N4-${mod.number} · ")
                                .removePrefix("Рассказ N5-${mod.number} · ")
                            item(key = "story_${story.id}") {
                                Card(
                                    onClick = { onOpenStory(story.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    border = tsumugiCardBorder(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = "Рассказ модуля ${mod.number} · $cleanStoryTitle", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(text = "${story.titleJp} · чтение строго по словарю модуля", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        modCheckpoint?.let { cp ->
                            val cpDone = completedMap[cp.id]
                            item(key = "cp_${cp.id}") {
                                Card(
                                    onClick = { handleN5OrLegacyClick(cp.id, activeStageTag) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.28f)),
                                    border = BorderStroke(1.dp, if (cpDone != null) semantics.knownMoss else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.Outlined.Quiz, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = cp.titleRu, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(text = "${cp.questions.size} вопросов · порог ${cp.passPercent}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (cpDone != null) {
                                            HankoBadge(text = "✓ ${cpDone.bestScorePercent}%", containerColor = semantics.knownMoss.copy(alpha = 0.2f), contentColor = semantics.knownMoss)
                                        } else {
                                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingSoftGateLessonId?.let { targetLessonId ->
        AlertDialog(
            onDismissRequest = { pendingSoftGateLessonId = null },
            title = { Text("Советуем сначала Ворота Каны", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Этот урок уже использует настоящую хирагану и катакану. Если ты ещё учишь азбуку, пройди быстрые шаги в Воротах Каны — или сдай экспресс-тест за 3 минуты.\n\nМожно также открыть урок прямо сейчас.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingSoftGateLessonId = null
                        onOpenKanaGate()
                    },
                ) { Text("Ворота Каны") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val id = targetLessonId
                        pendingSoftGateLessonId = null
                        onOpenLesson(id)
                    },
                ) { Text("Открыть урок") }
            },
        )
    }
}

@Composable
private fun N5LessonRoadmapRow(
    lesson: N5CourseLesson,
    completion: LessonCompletion?,
    draft: LessonDraftSnapshot? = null,
    isCurrent: Boolean,
    knownPercent: Int = 0,
    onClick: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val isDone = completion != null
    val hasDraft = draft != null && !isDone && draft.stepIndex > 0

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent || hasDraft) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        border = BorderStroke(
            width = if (isCurrent || hasDraft) 1.5.dp else 1.dp,
            color = when {
                hasDraft -> MaterialTheme.colorScheme.tertiary
                isCurrent -> MaterialTheme.colorScheme.primary
                isDone -> semantics.knownMoss.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isDone -> semantics.knownMoss
                            hasDraft -> MaterialTheme.colorScheme.tertiary
                            isCurrent -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isDone -> Icon(Icons.Outlined.Check, contentDescription = "Пройден", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                    isCurrent || hasDraft -> Icon(Icons.Outlined.PlayArrow, contentDescription = "Текущий урок", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                    else -> Text(text = "${lesson.number}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Урок ${lesson.number} · ${lesson.titleRu.removePrefix("Урок ${lesson.number} · ")}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = lesson.subtitleRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("~${lesson.estimatedMinutes} мин", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = if (!isDone && knownPercent >= 75) {
                            "$knownPercent% знакомо · ${lesson.kanjiChars.size} кандзи"
                        } else {
                            "${lesson.vocabKeys.size} сл · ${lesson.kanjiChars.size} кандзи · A→B→C"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!isDone && knownPercent >= 75) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (completion != null) {
                HankoBadge(
                    text = "✓ ${completion.bestScorePercent}%",
                    containerColor = semantics.knownMoss.copy(alpha = 0.2f),
                    contentColor = semantics.knownMoss,
                )
            } else if (hasDraft) {
                HankoBadge(
                    text = "Шаг ${draft!!.stepIndex + 1}/${draft.totalPrimarySteps}",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            } else if (isCurrent) {
                HankoBadge(
                    text = "Сейчас",
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DailyRoutineStepRow(
    stepNumber: Int,
    title: String,
    subtitle: String,
    isDone: Boolean,
    onClick: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (isDone) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (isDone) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$stepNumber. $title",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (isDone) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Outlined.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun ruPlural(count: Int, one: String, few: String, many: String): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> "$count $many"
        mod10 == 1 -> "$count $one"
        mod10 in 2..4 -> "$count $few"
        else -> "$count $many"
    }
}

@Composable
private fun LessonRoadmapRow(
    lesson: StructuredLesson,
    completion: LessonCompletion?,
    draft: LessonDraftSnapshot? = null,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val isDone = completion != null
    val hasDraft = draft != null && !isDone && draft.stepIndex > 0

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent || hasDraft) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isCurrent || hasDraft) 1.5.dp else 1.dp,
            color = when {
                hasDraft -> MaterialTheme.colorScheme.tertiary
                isCurrent -> MaterialTheme.colorScheme.primary
                isDone -> semantics.knownMoss.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isDone -> semantics.knownMoss
                            hasDraft -> MaterialTheme.colorScheme.tertiary
                            isCurrent -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isDone -> Icon(
                        Icons.Outlined.Check,
                        contentDescription = "Пройден",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    isCurrent || hasDraft -> Icon(
                        Icons.Outlined.PlayArrow,
                        contentDescription = "Текущий урок",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    else -> Text(
                        text = "${lesson.number}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (lesson.id.startsWith("n3_bridge_")) {
                        "Блок ${lesson.number} · ${lesson.titleRu}"
                    } else {
                        "Урок ${lesson.number} · ${lesson.titleRu}"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = lesson.subtitleRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "~${lesson.estimatedMinutes} мин",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val metaText = if (lesson.id.startsWith("n3_bridge_")) {
                        val kCount = if (lesson.number <= 18) 13 else 12
                        "Блок N3 · 25 слов, $kCount кандзи и рассказ"
                    } else if (lesson.dialogue.isNotEmpty()) {
                        "${ruPlural(lesson.theorySlides.size, "слайд", "слайда", "слайдов")} · диалог · ${ruPlural(lesson.exercises.size, "задание", "задания", "заданий")}"
                    } else {
                        "${ruPlural(lesson.theorySlides.size, "слайд", "слайда", "слайдов")} · ${ruPlural(lesson.exercises.size, "задание", "задания", "заданий")}"
                    }
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (completion != null) {
                    HankoBadge(
                        text = "✓ ${completion.bestScorePercent}%",
                        containerColor = semantics.knownMoss.copy(alpha = 0.2f),
                        contentColor = semantics.knownMoss,
                    )
                } else if (hasDraft) {
                    HankoBadge(
                        text = "Шаг ${draft!!.stepIndex + 1}/${draft.totalPrimarySteps}",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                } else if (isCurrent) {
                    HankoBadge(
                        text = "Сейчас",
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** Standalone scrollable wrapper for Textbook Mastery Schedules (Genki / Minna / Tobira) used by Practice Hub. */
@Composable
fun TextbookSchedulesStudio(
    arcadeViewModel: ArcadeAndExamViewModel = hiltViewModel(),
) {
    val arcadeState by arcadeViewModel.uiState.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        TextbookSchedulesSection(
            activeSchedules = arcadeState.activeSchedules,
            banner = arcadeState.scheduleBanner,
            onSubscribe = arcadeViewModel::subscribeAndQueueTextbook,
            onUnlockChapter = arcadeViewModel::unlockTextbookChapter,
            onDismissBanner = arcadeViewModel::dismissScheduleBanner,
        )
    }
}

@Composable
private fun EmbeddedTextbookSchedulesHost(
    arcadeViewModel: ArcadeAndExamViewModel = hiltViewModel(),
) {
    val arcadeState by arcadeViewModel.uiState.collectAsStateWithLifecycle()
    TextbookSchedulesSection(
        activeSchedules = arcadeState.activeSchedules,
        banner = arcadeState.scheduleBanner,
        onSubscribe = arcadeViewModel::subscribeAndQueueTextbook,
        onUnlockChapter = arcadeViewModel::unlockTextbookChapter,
        onDismissBanner = arcadeViewModel::dismissScheduleBanner,
    )
}
