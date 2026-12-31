package org.tsumugi.app

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.tsumugi.core.anki.ApkgImporter
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.KanjiBrowseFilter
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import org.tsumugi.core.nlp.PlacementTestEngine
import org.tsumugi.feature.dictionary.DictionaryScreen
import org.tsumugi.feature.kanji.KanjiStudioScreen
import org.tsumugi.feature.library.LibraryScreen
import org.tsumugi.feature.manga.MangaReaderScreen
import org.tsumugi.feature.progress.ProgressScreen
import org.tsumugi.feature.reader.ReaderScreen
import org.tsumugi.feature.srs.SrsScreen
import org.tsumugi.feature.video.VideoPlayerScreen
import javax.inject.Inject

internal enum class TopTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
) {
    STUDY("study", R.string.tab_study, Icons.Outlined.Style),
    LIBRARY("library", R.string.tab_library, Icons.Outlined.AutoStories),
    DICTIONARY("dictionary", R.string.tab_dictionary, Icons.AutoMirrored.Outlined.MenuBook),
    PROGRESS("progress", R.string.tab_progress, Icons.Outlined.Hub),
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TsumugiAppViewModel @Inject constructor(
    private val prefsRepo: UserPreferencesRepository,
    private val knowledgeRepo: KnowledgeGraphRepository,
    private val dictionaryRepo: CoreDictionaryRepository,
    private val apkgImporter: ApkgImporter,
    audioEngine: org.tsumugi.core.audio.TsumugiAudioEngine,
) : ViewModel() {

    init {
        // Keep TsumugiAudioEngine synchronized with saved DataStore TTS settings across app restarts.
        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                audioEngine.setSpeechRate(prefs.ttsSpeed)
            }
        }
    }

    /** Null until DataStore emits its first value, avoiding a dialog flash for returning users. */
    val onboardingCompleted: StateFlow<Boolean?> = prefsRepo.preferences
        .map { it.onboardingCompleted }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    /**
     * Progressive Disclosure smart start: beginners (<300 known words) start on Study (Course + SRS),
     * while immersion learners (300+ known words) start directly on the i+1 Library.
     */
    val preferLibraryStart: StateFlow<Boolean?> = knowledgeRepo.lexemeStatusMap
        .map { statusMap -> statusMap.count { it.value == KnowledgeStatus.KNOWN } >= 300 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    private val _isApplyingPlacement = MutableStateFlow(false)
    val isApplyingPlacement: StateFlow<Boolean> = _isApplyingPlacement.asStateFlow()

    private val _isImportingApkg = MutableStateFlow(false)
    val isImportingApkg: StateFlow<Boolean> = _isImportingApkg.asStateFlow()

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000L)
        }
    }

    val dueReviewCount: StateFlow<Int> = combine(
        combine(
            tickerFlow,
            prefsRepo.preferences.map { it.learnAheadMinutes }.distinctUntilChanged(),
        ) { nowMs, learnAhead -> nowMs to learnAhead }
            .flatMapLatest { (nowMs, learnAhead) -> knowledgeRepo.observeDueReviewBreakdown(nowMs, learnAhead) },
        knowledgeRepo.observeTodayNewCardCount(),
        knowledgeRepo.observeTodayReviews(),
        prefsRepo.preferences.map { Triple(it.vacationModeEnabled, it.dailyNewCardLimit, it.dailyReviewCap) }.distinctUntilChanged(),
    ) { breakdown, todayNew, todayReviews, (vacationMode, dailyNewLimit, dailyReviewCap) ->
        if (vacationMode) {
            0
        } else {
            val allowedNew = (dailyNewLimit - todayNew).coerceAtLeast(0)
            val eligibleNew = breakdown.newCardsCount.coerceAtMost(allowedNew)
            val totalEligible = breakdown.reviewsAndGhostsCount + eligibleNew
            if (dailyReviewCap <= 0) {
                totalEligible
            } else {
                val remainingCap = (dailyReviewCap - todayReviews).coerceAtLeast(0)
                totalEligible.coerceAtMost(remainingCap)
            }
        }
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    fun saveStudyProfile(goal: String, dailyMinutes: Int) {
        viewModelScope.launch {
            prefsRepo.setStudyProfile(goal, dailyMinutes)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            prefsRepo.setOnboardingCompleted(true)
        }
    }

    fun applyPlacementResult(
        recommendation: PlacementTestEngine.RecommendedStart,
        markBaselineKnown: Boolean,
        onApplied: (markedCount: Int) -> Unit,
    ) {
        if (_isApplyingPlacement.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isApplyingPlacement.value = true
            var markedCount = 0
            try {
                prefsRepo.setOnboardingCompleted(true)
                prefsRepo.setKanaGateSkipped(recommendation.skipKanaGate)
                val baselineLevel = recommendation.baselineKnownJlptLevel
                if (markBaselineKnown && baselineLevel != null) {
                    dictionaryRepo.ensureInitialized()
                    val lexemes = buildList {
                        addAll(dictionaryRepo.loadLexemesByJlpt(5, limit = 800))
                        if (baselineLevel <= 4) {
                            addAll(dictionaryRepo.loadLexemesByJlpt(4, limit = 800))
                        }
                    }
                    val kanji = buildList {
                        addAll(dictionaryRepo.browseKanji(KanjiBrowseFilter.JLPT_N5))
                        if (baselineLevel <= 4) {
                            addAll(dictionaryRepo.browseKanji(KanjiBrowseFilter.JLPT_N4))
                        }
                    }
                    markedCount = knowledgeRepo.markPlacementBaselineKnown(lexemes, kanji)
                }
            } finally {
                _isApplyingPlacement.value = false
            }
            withContext(Dispatchers.Main) {
                onApplied(markedCount)
            }
        }
    }

    fun importOnboardingApkg(uri: Uri, onResult: (String) -> Unit) {
        if (_isImportingApkg.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isImportingApkg.value = true
            val message = try {
                apkgImporter.importApkg(uri).fold(
                    onSuccess = { res ->
                        val count = knowledgeRepo.importMinedCardsBatch(res.cards, markDueNow = true)
                        prefsRepo.setOnboardingCompleted(true)
                        "Импортировано $count карточек Anki (.apkg) в повторения!"
                    },
                    onFailure = { err ->
                        "Ошибка импорта .apkg: ${err.localizedMessage ?: "неизвестный формат"}"
                    },
                )
            } finally {
                _isImportingApkg.value = false
            }
            withContext(Dispatchers.Main) {
                onResult(message)
            }
        }
    }
}

@Composable
fun TsumugiApp(
    pendingMediaId: String?,
    onPendingMediaConsumed: () -> Unit,
    openSrsRequest: Int = 0,
    appViewModel: TsumugiAppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    val onboardingCompleted by appViewModel.onboardingCompleted.collectAsStateWithLifecycle()
    val preferLibraryStart by appViewModel.preferLibraryStart.collectAsStateWithLifecycle()
    val dueReviewCount by appViewModel.dueReviewCount.collectAsStateWithLifecycle()
    val isApplyingPlacement by appViewModel.isApplyingPlacement.collectAsStateWithLifecycle()
    val isImportingApkg by appViewModel.isImportingApkg.collectAsStateWithLifecycle()

    var showPlacementDialog by rememberSaveable { mutableStateOf(false) }
    var appliedSmartStart by rememberSaveable { mutableStateOf(false) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isFullScreenMedia = currentDest?.route?.let {
        it.startsWith("reader/") ||
            it.startsWith("manga/") ||
            it.startsWith("video/") ||
            it.startsWith("lesson/") ||
            it.startsWith("kanji_detail/") ||
            it == "kanji" ||
            it == "kana_gate" ||
            it == "web_immersion"
    } == true

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Keep home screen widget synced with current due review count
    LaunchedEffect(dueReviewCount) {
        TsumugiSrsWidgetProvider.requestUpdate(context)
    }

    LaunchedEffect(openSrsRequest) {
        if (openSrsRequest > 0) {
            appliedSmartStart = true
            navigateTopTab(TopTab.STUDY.route)
        }
    }

    // Returning immersion learners (>=300 known words) land directly in Library; beginners stay in Study.
    LaunchedEffect(preferLibraryStart, onboardingCompleted) {
        if (!appliedSmartStart && preferLibraryStart != null && onboardingCompleted != null) {
            appliedSmartStart = true
            if (preferLibraryStart == true && onboardingCompleted == true) {
                navigateTopTab(TopTab.LIBRARY.route)
            }
        }
    }

    LaunchedEffect(pendingMediaId) {
        if (!pendingMediaId.isNullOrBlank()) {
            navController.navigate("reader/${Uri.encode(pendingMediaId)}")
            onPendingMediaConsumed()
        }
    }

    val onboardingApkgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            appViewModel.importOnboardingApkg(uri) { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                navigateTopTab(TopTab.STUDY.route)
            }
        }
    }

    fun openMedia(item: MediaItem) {
        val encodedId = Uri.encode(item.id)
        val route = when (item.kind) {
            MediaKind.MANGA_CBZ, MediaKind.MANGA_PDF -> "manga/$encodedId"
            MediaKind.VIDEO -> "video/$encodedId"
            else -> "reader/$encodedId"
        }
        navController.navigate(route)
    }

    fun openStoryById(storyId: String) {
        navController.navigate("reader/${Uri.encode(storyId)}")
    }

    fun openLessonById(lessonId: String) {
        navController.navigate("lesson/${Uri.encode(lessonId)}")
    }

    fun openKanaGate() {
        navController.navigate("kana_gate")
    }

    fun openKanjiCalligraphy(literal: String) {
        if (literal.isBlank()) {
            navController.navigate("kanji")
        } else {
            val encoded = Uri.encode(literal)
            navController.navigate("kanji_detail/$encoded")
        }
    }

    // 2-step Diagnostic Onboarding dialog for first-run users.
    if (onboardingCompleted == false && !showPlacementDialog) {
        DiagnosticOnboardingDialog(
            isRu = isRu,
            isImportingApkg = isImportingApkg,
            onSaveProfile = appViewModel::saveStudyProfile,
            onStartFromZero = {
                appViewModel.completeOnboarding()
                navigateTopTab(TopTab.STUDY.route)
                openKanaGate()
            },
            onLaunchPlacementTest = {
                showPlacementDialog = true
            },
            onImportAnkiApkg = {
                onboardingApkgPicker.launch(arrayOf("*/*"))
            },
            onSkipToLibrary = {
                appViewModel.completeOnboarding()
                navigateTopTab(TopTab.LIBRARY.route)
            },
        )
    }

    if (showPlacementDialog) {
        PlacementTestDialog(
            isRu = isRu,
            isApplying = isApplyingPlacement,
            onDismiss = {
                showPlacementDialog = false
            },
            onApplyResult = { rec, markBaseline ->
                appViewModel.applyPlacementResult(rec, markBaseline) { markedCount ->
                    showPlacementDialog = false
                    if (markedCount > 0) {
                        val toastMsg = if (isRu) {
                            "Откалибровано $markedCount слов и кандзи в Графе знаний"
                        } else {
                            "Calibrated $markedCount baseline words & kanji in Knowledge Graph"
                        }
                        Toast.makeText(context, toastMsg, Toast.LENGTH_LONG).show()
                    }
                    when {
                        rec.preferLibraryStart -> navigateTopTab(TopTab.LIBRARY.route)
                        rec.recommendedLessonId != null -> {
                            navigateTopTab(TopTab.STUDY.route)
                            openLessonById(rec.recommendedLessonId!!)
                        }
                        else -> {
                            navigateTopTab(TopTab.STUDY.route)
                            openKanaGate()
                        }
                    }
                }
            },
        )
    }

    Scaffold(
        bottomBar = {
            if (!isFullScreenMedia) {
                Column {
                    HorizontalDivider(
                        color = LocalTsumugiColors.current.subtleBorder,
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = Dp(0f),
                    ) {
                        TopTab.entries.forEach { tab ->
                            val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.route) },
                                icon = {
                                    if (tab == TopTab.STUDY && dueReviewCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(if (dueReviewCount > 99) "99+" else dueReviewCount.toString())
                                                }
                                            },
                                        ) {
                                            Icon(tab.icon, contentDescription = stringResource(tab.labelRes))
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = stringResource(tab.labelRes))
                                    }
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopTab.STUDY.route,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            composable(TopTab.LIBRARY.route) {
                LibraryScreen(
                    onOpenMedia = ::openMedia,
                    onOpenWebImmersion = { navController.navigate("web_immersion") },
                )
            }
            composable(TopTab.STUDY.route) {
                SrsScreen(
                    onOpenLesson = ::openLessonById,
                    onOpenStory = ::openStoryById,
                    onOpenKanjiPractice = ::openKanjiCalligraphy,
                    onOpenKanaGate = ::openKanaGate,
                    onOpenLibrary = { navigateTopTab(TopTab.LIBRARY.route) },
                    openReviewTrigger = openSrsRequest,
                )
            }
            composable("kanji") {
                KanjiStudioScreen(
                    closeOnSheetDismiss = false,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = "kanji_detail/{literal}",
                arguments = listOf(navArgument("literal") { type = NavType.StringType }),
            ) { entry ->
                val literal = entry.arguments?.getString("literal")
                var consumedInitial by androidx.compose.runtime.saveable.rememberSaveable(literal) {
                    mutableStateOf(false)
                }
                KanjiStudioScreen(
                    initialLiteral = if (consumedInitial) null else literal,
                    onConsumedInitial = { consumedInitial = true },
                    closeOnSheetDismiss = true,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(TopTab.DICTIONARY.route) {
                DictionaryScreen(onOpenKanjiPractice = ::openKanjiCalligraphy)
            }
            composable(TopTab.PROGRESS.route) {
                ProgressScreen(
                    onLaunchPlacementTest = { showPlacementDialog = true },
                )
            }
            composable(route = "kana_gate") {
                org.tsumugi.feature.drills.KanaGateScreen(
                    onBack = { navController.popBackStack() },
                    onContinueToCourse = { navController.popBackStack() },
                )
            }
            composable(
                route = "lesson/{lessonId}",
                arguments = listOf(navArgument("lessonId") { type = NavType.StringType }),
            ) {
                org.tsumugi.feature.drills.LessonPlayerScreen(
                    onBack = { navController.popBackStack() },
                    onOpenNextLesson = { nextId ->
                        navController.navigate("lesson/${android.net.Uri.encode(nextId)}") {
                            popUpTo("lesson/{lessonId}") { inclusive = true }
                        }
                    },
                    onOpenStory = ::openStoryById,
                    onOpenKanji = ::openKanjiCalligraphy,
                )
            }
            composable(route = "web_immersion") {
                org.tsumugi.feature.reader.WebImmersionScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExtractedMedia = { item ->
                        navController.navigate("reader/${android.net.Uri.encode(item.id)}") {
                            popUpTo("web_immersion") { inclusive = true }
                        }
                    },
                )
            }
            composable(
                route = "reader/{mediaId}",
                arguments = listOf(navArgument("mediaId") { type = NavType.StringType }),
            ) {
                ReaderScreen(
                    onBack = { navController.popBackStack() },
                    onOpenKanjiPractice = ::openKanjiCalligraphy,
                    onOpenLesson = ::openLessonById,
                )
            }
            composable(
                route = "manga/{mediaId}",
                arguments = listOf(navArgument("mediaId") { type = NavType.StringType }),
            ) {
                MangaReaderScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = "video/{mediaId}",
                arguments = listOf(navArgument("mediaId") { type = NavType.StringType }),
            ) {
                VideoPlayerScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
