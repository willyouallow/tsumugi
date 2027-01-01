package org.tsumugi.feature.drills

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.tsumugi.core.ai.AiEndpointConfig
import org.tsumugi.core.ai.AiSenseiClient
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.dictionary.N5CourseRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.nlp.ChokaiAndOutputCatalog
import org.tsumugi.core.nlp.KanaUtils
import javax.inject.Inject

data class PodcastLine(
    val speaker: String,
    val jp: String,
    val reading: String,
    val ru: String,
    val audioKey: String,
)

data class PodcastTrack(
    val id: String,
    val category: String, // "N5", "N4", "STORY"
    val badge: String,
    val titleRu: String,
    val subtitleRu: String,
    val lines: List<PodcastLine>,
)

@androidx.compose.runtime.Stable
data class PodcastChokaiUiState(
    val activeTab: Int = 0, // 0 = Подкаст / Слепое слушание, 1 = Экзамен 聴解
    val bundledAudioCount: Int = 0,
    // Podcast playlist state
    val categoryFilter: String = "N5", // "N5", "N4", "STORY"
    val tracks: List<PodcastTrack> = emptyList(),
    val selectedTrackId: String = "",
    val playbackSpeed: Float = 1.0f,
    val blindListeningMode: Boolean = false,
    val shadowingPauseMode: Boolean = false,
    val repeatLineMode: Boolean = false,
    val revealedBlindLines: Set<Int> = emptySet(),
    val isPlaying: Boolean = false,
    val activeLineIndex: Int = -1,
    val statusNotice: String? = null,
    // Exam 聴解 state
    val chokaiLevelFilter: Int = 0, // 0 = Все, 5 = N5, 4 = N4
    val activeChokaiIndex: Int = 0,
    val isChokaiPlaying: Boolean = false,
    val chokaiActiveLineIndex: Int = -1,
    val chokaiCountdownSeconds: Int = 0,
    val chokaiOptionsReady: Boolean = false,
    val chokaiSelectedOption: Int? = null,
    val chokaiTranscriptExpanded: Boolean = false,
    val chokaiCompletedIds: Set<String> = emptySet(),
    val chokaiCorrectIds: Set<String> = emptySet(),
) {
    val filteredTracks: List<PodcastTrack>
        get() = tracks.filter { it.category == categoryFilter }

    val activeTrack: PodcastTrack?
        get() = filteredTracks.firstOrNull { it.id == selectedTrackId } ?: filteredTracks.firstOrNull()

    val filteredChokai: List<ChokaiAndOutputCatalog.ChokaiDialogue>
        get() = when (chokaiLevelFilter) {
            5 -> ChokaiAndOutputCatalog.chokaiDialogues.filter { it.jlpt == 5 }
            4 -> ChokaiAndOutputCatalog.chokaiDialogues.filter { it.jlpt == 4 }
            else -> ChokaiAndOutputCatalog.chokaiDialogues
        }

    val currentChokai: ChokaiAndOutputCatalog.ChokaiDialogue?
        get() = filteredChokai.getOrNull(activeChokaiIndex.coerceIn(0, (filteredChokai.size - 1).coerceAtLeast(0)))
}

@HiltViewModel
class PodcastChokaiViewModel @Inject constructor(
    private val n5CourseRepo: N5CourseRepository,
    private val dictRepo: org.tsumugi.core.dictionary.CoreDictionaryRepository,
    private val knowledgeRepo: KnowledgeGraphRepository,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PodcastChokaiUiState())
    val uiState: StateFlow<PodcastChokaiUiState> = _uiState.asStateFlow()

    private var podcastJob: Job? = null
    private var chokaiJob: Job? = null

    init {
        viewModelScope.launch {
            val n5Lessons = n5CourseRepo.loadAllLessons()
            val n4Lessons = n5CourseRepo.loadAllN4Lessons()
            val stories = n5CourseRepo.loadAllStories() + n5CourseRepo.loadAllN4Stories()
            val modernN3N2Readings = runCatching {
                dictRepo.loadStarterTexts().filter {
                    it.id.startsWith("modern_n3_") || it.id.startsWith("modern_n2_")
                }
            }.getOrDefault(emptyList())

            val builtTracks = buildList {
                n5Lessons.forEach { lesson ->
                    if (lesson.dialogue.isNotEmpty()) {
                        add(
                            PodcastTrack(
                                id = lesson.id,
                                category = "N5",
                                badge = "N5 · Урок ${lesson.number}",
                                titleRu = lesson.titleRu,
                                subtitleRu = "${lesson.dialogue.size} реплик · ${lesson.titleJp}",
                                lines = lesson.dialogue.mapIndexed { idx, d ->
                                    PodcastLine(
                                        speaker = listOf(d.sceneRu, d.speaker).filter { it.isNotBlank() }.joinToString(" · "),
                                        jp = d.jp,
                                        reading = d.reading,
                                        ru = d.naturalRu,
                                        audioKey = "dlg_${lesson.id}_$idx",
                                    )
                                },
                            )
                        )
                    }
                }
                n4Lessons.forEach { lesson ->
                    if (lesson.dialogue.isNotEmpty()) {
                        add(
                            PodcastTrack(
                                id = lesson.id,
                                category = "N4",
                                badge = "N4 · Урок ${lesson.number}",
                                titleRu = lesson.titleRu,
                                subtitleRu = "${lesson.dialogue.size} реплик · ${lesson.titleJp}",
                                lines = lesson.dialogue.mapIndexed { idx, d ->
                                    PodcastLine(
                                        speaker = listOf(d.sceneRu, d.speaker).filter { it.isNotBlank() }.joinToString(" · "),
                                        jp = d.jp,
                                        reading = d.reading,
                                        ru = d.naturalRu,
                                        audioKey = "dlg_${lesson.id}_$idx",
                                    )
                                },
                            )
                        )
                    }
                }
                stories.forEach { story ->
                    if (story.paragraphs.isNotEmpty()) {
                        val lvl = if (story.id.contains("n4")) "N4" else "N5"
                        add(
                            PodcastTrack(
                                id = story.id,
                                category = "STORY",
                                badge = "$lvl · Рассказ ${story.moduleNumber}",
                                titleRu = story.titleRu,
                                subtitleRu = "${story.paragraphs.size} абз. · ${story.titleJp}",
                                lines = story.paragraphs.mapIndexed { idx, p ->
                                    PodcastLine(
                                        speaker = "Рассказчик",
                                        jp = p.jp,
                                        reading = p.reading.ifBlank { p.jp },
                                        ru = p.ru,
                                        audioKey = "story_${story.id}_$idx",
                                    )
                                },
                            )
                        )
                    }
                }
                modernN3N2Readings.forEachIndexed { rIdx, text ->
                    val paras = text.content.split(Regex("\\n+")).map { it.trim() }.filter { it.isNotBlank() }
                    if (paras.isNotEmpty()) {
                        val lvl = text.levelHint.ifBlank { if (text.id.startsWith("modern_n2_")) "N2" else "N3" }
                        add(
                            PodcastTrack(
                                id = text.id,
                                category = "N3_N2",
                                badge = "$lvl · Текст ${rIdx + 1}",
                                titleRu = text.titleRu.ifBlank { text.titleEn },
                                subtitleRu = "${paras.size} абз. · ${text.titleJp}",
                                lines = paras.mapIndexed { idx, para ->
                                    PodcastLine(
                                        speaker = "Диктор · $lvl",
                                        jp = para,
                                        reading = para,
                                        ru = "",
                                        audioKey = "read_${text.id}_$idx",
                                    )
                                },
                            )
                        )
                    }
                }
            }

            val notes = knowledgeRepo.userNotesMap.first()
            val savedCompleted = notes["progress_chokai_completed"]?.customNote
                .orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            val savedCorrect = notes["progress_chokai_correct"]?.customNote
                .orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

            _uiState.update { cur ->
                cur.copy(
                    tracks = builtTracks,
                    selectedTrackId = builtTracks.firstOrNull { it.category == cur.categoryFilter }?.id.orEmpty(),
                    bundledAudioCount = audioEngine.bundledCourseAudioCount,
                    chokaiCompletedIds = cur.chokaiCompletedIds + savedCompleted,
                    chokaiCorrectIds = cur.chokaiCorrectIds + savedCorrect,
                )
            }
        }
    }

    fun selectTab(tab: Int) {
        stopAllPlayback()
        _uiState.update { it.copy(activeTab = tab, statusNotice = null) }
    }

    fun setCategoryFilter(category: String) {
        stopPodcast()
        _uiState.update { cur ->
            val firstId = cur.tracks.firstOrNull { it.category == category }?.id.orEmpty()
            cur.copy(
                categoryFilter = category,
                selectedTrackId = firstId,
                revealedBlindLines = emptySet(),
                statusNotice = null,
            )
        }
    }

    fun selectTrack(trackId: String) {
        stopPodcast()
        _uiState.update {
            it.copy(
                selectedTrackId = trackId,
                revealedBlindLines = emptySet(),
                statusNotice = null,
            )
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        _uiState.update { it.copy(playbackSpeed = speed) }
    }

    fun toggleBlindMode() {
        _uiState.update { it.copy(blindListeningMode = !it.blindListeningMode, revealedBlindLines = emptySet()) }
    }

    fun toggleShadowingPause() {
        _uiState.update { it.copy(shadowingPauseMode = !it.shadowingPauseMode) }
    }

    fun toggleRepeatLine() {
        _uiState.update { it.copy(repeatLineMode = !it.repeatLineMode) }
    }

    fun revealBlindLine(index: Int) {
        _uiState.update { cur ->
            val next = if (index in cur.revealedBlindLines) cur.revealedBlindLines - index else cur.revealedBlindLines + index
            cur.copy(revealedBlindLines = next)
        }
    }

    fun playSingleLine(index: Int) {
        val track = _uiState.value.activeTrack ?: return
        val line = track.lines.getOrNull(index) ?: return
        stopPodcast()
        _uiState.update { it.copy(activeLineIndex = index) }
        audioEngine.speak(
            text = line.jp,
            reading = line.reading,
            rateOverride = _uiState.value.playbackSpeed,
            audioKey = line.audioKey,
        )
    }

    fun toggleBackgroundCommute(context: android.content.Context, notificationsDenied: Boolean = false) {
        if (org.tsumugi.core.audio.CommuteAudioController.state.value.isActive) {
            org.tsumugi.core.audio.CommuteAudioController.stopCommute(context)
            _uiState.update { it.copy(statusNotice = "Фоновое аудирование остановлено.") }
            return
        }
        val state = _uiState.value
        val active = state.activeTrack ?: return
        stopAllPlayback()
        val orderedTracks = state.filteredTracks
        val startTrackIdx = orderedTracks.indexOfFirst { it.id == active.id }.coerceAtLeast(0)
        val queueLines = buildList {
            for (t in orderedTracks.drop(startTrackIdx)) {
                t.lines.forEach { line ->
                    add(
                        org.tsumugi.core.audio.CommuteQueueLine(
                            trackId = t.id,
                            trackTitle = t.titleRu,
                            speaker = line.speaker,
                            jp = line.jp,
                            reading = line.reading,
                            ru = line.ru,
                            audioKey = line.audioKey,
                        )
                    )
                }
            }
        }
        val repo = knowledgeRepo
        val started = org.tsumugi.core.audio.CommuteAudioController.startCommute(
            context = context,
            engine = audioEngine,
            request = org.tsumugi.core.audio.CommuteQueueRequest(
                lines = queueLines,
                speed = state.playbackSpeed,
                shadowingPause = state.shadowingPauseMode,
                repeatLine = state.repeatLineMode,
                onSessionFinished = { charsHeard, elapsedMs ->
                    repo.recordReadingSession("commute_audio", charsHeard, elapsedMs)
                },
            ),
        )
        _uiState.update {
            it.copy(
                statusNotice = when {
                    !started -> "Не удалось запустить фоновый сервис — попробуйте прослушать дорожку на экране."
                    notificationsDenied -> "Фон запущен. Разрешите уведомления в настройках Android, чтобы видеть пульт на экране блокировки."
                    else -> "Фоновое аудирование запущено — можно выключить экран и управлять с экрана блокировки."
                }
            )
        }
    }

    fun togglePlayTrack() {
        if (_uiState.value.isPlaying) {
            stopPodcast()
            return
        }
        val track = _uiState.value.activeTrack ?: return
        stopChokai()
        podcastJob?.cancel()
        podcastJob = viewModelScope.launch {
            val startedMs = System.currentTimeMillis()
            var heardChars = 0
            _uiState.update { it.copy(isPlaying = true, statusNotice = null) }
            for (idx in track.lines.indices) {
                val line = track.lines[idx]
                _uiState.update { it.copy(activeLineIndex = idx) }
                val st = _uiState.value
                audioEngine.speakAndAwait(
                    text = line.jp,
                    reading = line.reading,
                    rateOverride = st.playbackSpeed,
                    audioKey = line.audioKey,
                )
                heardChars += line.jp.length
                if (_uiState.value.repeatLineMode) {
                    delay(450L)
                    audioEngine.speakAndAwait(
                        text = line.jp,
                        reading = line.reading,
                        rateOverride = _uiState.value.playbackSpeed,
                        audioKey = line.audioKey,
                    )
                }
                delay(if (_uiState.value.shadowingPauseMode) 3000L else 360L)
            }
            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1000L)
            if (heardChars > 0) {
                knowledgeRepo.recordReadingSession(
                    mediaId = "podcast_${track.id}",
                    charsRead = heardChars,
                    durationMs = elapsedMs,
                )
            }
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    activeLineIndex = -1,
                    statusNotice = "✓ Прослушано ${track.lines.size} реплик — засчитано в журнал иммерсии",
                )
            }
        }
    }

    fun stopPodcast() {
        podcastJob?.cancel()
        podcastJob = null
        audioEngine.stop()
        _uiState.update { it.copy(isPlaying = false, activeLineIndex = -1) }
    }

    // ==================== EXAM 聴解 ====================

    fun setChokaiLevelFilter(level: Int) {
        stopChokai()
        _uiState.update {
            it.copy(
                chokaiLevelFilter = level,
                activeChokaiIndex = 0,
                chokaiOptionsReady = false,
                chokaiSelectedOption = null,
                chokaiTranscriptExpanded = false,
                chokaiCountdownSeconds = 0,
            )
        }
    }

    fun selectChokaiDialogue(index: Int) {
        stopChokai()
        _uiState.update {
            it.copy(
                activeChokaiIndex = index,
                chokaiOptionsReady = false,
                chokaiSelectedOption = null,
                chokaiTranscriptExpanded = false,
                chokaiCountdownSeconds = 0,
            )
        }
    }

    fun playChokaiDialogue() {
        val dlg = _uiState.value.currentChokai ?: return
        if (_uiState.value.isChokaiPlaying) {
            stopChokai()
            return
        }
        stopPodcast()
        chokaiJob?.cancel()
        chokaiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isChokaiPlaying = true,
                    chokaiActiveLineIndex = 0,
                    chokaiCountdownSeconds = 0,
                )
            }
            for (idx in dlg.lines.indices) {
                val line = dlg.lines[idx]
                _uiState.update { it.copy(chokaiActiveLineIndex = idx) }
                audioEngine.speakAndAwait(
                    text = line.jp,
                    reading = line.reading,
                    rateOverride = _uiState.value.playbackSpeed,
                    audioKey = "chokai_${dlg.id}_$idx",
                )
                delay(320L)
            }
            // Ask the JLPT comprehension question aloud
            _uiState.update { it.copy(chokaiActiveLineIndex = dlg.lines.size) }
            audioEngine.speakAndAwait(
                text = dlg.questionJp,
                reading = dlg.questionJp,
                rateOverride = _uiState.value.playbackSpeed,
                audioKey = "chokai_${dlg.id}_q",
            )
            // 3-second authentic JLPT thinking countdown before revealing answer options
            if (!_uiState.value.chokaiOptionsReady) {
                for (sec in 3 downTo 1) {
                    _uiState.update { it.copy(chokaiCountdownSeconds = sec) }
                    delay(1000L)
                }
            }
            _uiState.update {
                it.copy(
                    isChokaiPlaying = false,
                    chokaiActiveLineIndex = -1,
                    chokaiCountdownSeconds = 0,
                    chokaiOptionsReady = true,
                )
            }
        }
    }

    fun unlockChokaiOptionsNow() {
        _uiState.update { it.copy(chokaiOptionsReady = true, chokaiCountdownSeconds = 0) }
    }

    fun submitChokaiOption(optionIdx: Int) {
        val dlg = _uiState.value.currentChokai ?: return
        if (_uiState.value.chokaiSelectedOption != null) return
        val isCorrect = optionIdx == dlg.correctIndex
        val alreadyRewarded = dlg.id in _uiState.value.chokaiCompletedIds
        val nextCompleted = _uiState.value.chokaiCompletedIds + dlg.id
        val nextCorrect = if (isCorrect) _uiState.value.chokaiCorrectIds + dlg.id else _uiState.value.chokaiCorrectIds
        _uiState.update { cur ->
            cur.copy(
                chokaiSelectedOption = optionIdx,
                chokaiOptionsReady = true,
                chokaiCompletedIds = nextCompleted,
                chokaiCorrectIds = nextCorrect,
            )
        }
        viewModelScope.launch {
            knowledgeRepo.saveUserNote("progress_chokai_completed", nextCompleted.sorted().joinToString(","))
            if (isCorrect) {
                knowledgeRepo.saveUserNote("progress_chokai_correct", nextCorrect.sorted().joinToString(","))
            }
        }
    }

    fun toggleChokaiTranscript() {
        _uiState.update { it.copy(chokaiTranscriptExpanded = !it.chokaiTranscriptExpanded) }
    }

    fun speakChokaiLine(lineIdx: Int) {
        val dlg = _uiState.value.currentChokai ?: return
        val line = dlg.lines.getOrNull(lineIdx) ?: return
        audioEngine.speak(
            text = line.jp,
            reading = line.reading,
            rateOverride = _uiState.value.playbackSpeed,
            audioKey = "chokai_${dlg.id}_$lineIdx",
        )
    }

    private fun stopChokai() {
        chokaiJob?.cancel()
        chokaiJob = null
        audioEngine.stop()
        _uiState.update {
            it.copy(
                isChokaiPlaying = false,
                chokaiActiveLineIndex = -1,
                chokaiCountdownSeconds = 0,
            )
        }
    }

    private fun stopAllPlayback() {
        stopPodcast()
        stopChokai()
    }

    override fun onCleared() {
        stopAllPlayback()
        super.onCleared()
    }
}

// ============================================================================
// ACTIVE OUTPUT STUDIO VIEWMODEL (RU->JP Translation + Mini-Diary + BYOK AI Roleplay)
// ============================================================================

data class RoleplayLessonOption(
    val id: String,
    val labelRu: String,
    val vocab: List<String>,
    val grammar: List<String>,
    val openerJp: String,
    val openerRu: String,
)

@androidx.compose.runtime.Stable
data class ActiveOutputUiState(
    val activeTab: Int = 0, // 0 = Перевод RU->JP, 1 = Мини-дневник 日記, 2 = AI Ролевой диалог
    // Tab 0: RU -> JP Translation Drills
    val drillJlptFilter: Int = 0, // 0 = Все, 5 = N5, 4 = N4
    val activeDrillIndex: Int = 0,
    val drillInput: String = "",
    val convertRomajiLive: Boolean = true,
    val drillEvaluation: ChokaiAndOutputCatalog.OutputEvaluation? = null,
    val drillCompletedIds: Set<String> = emptySet(),
    // Tab 1: Module Mini-Diary 日記
    val activeDiaryIndex: Int = 0,
    val diaryText: String = "",
    val savedDiaries: Map<String, String> = emptyMap(),
    val showModelDiary: Boolean = false,
    val diaryNotice: String? = null,
    val diaryRewardedIds: Set<String> = emptySet(),
    // Tab 2: Opt-in BYOK AI Roleplay
    val aiEnabled: Boolean = false,
    val roleplayLessons: List<RoleplayLessonOption> = emptyList(),
    val selectedRoleplayLessonId: String = "",
    val roleplayMessages: List<AiSenseiClient.RoleplayTurn> = emptyList(),
    val roleplayInput: String = "",
    val isRoleplaySending: Boolean = false,
    val roleplayError: String? = null,
) {
    val filteredDrills: List<ChokaiAndOutputCatalog.OutputTranslationDrill>
        get() = when (drillJlptFilter) {
            5 -> ChokaiAndOutputCatalog.translationDrills.filter { it.jlpt == 5 }
            4 -> ChokaiAndOutputCatalog.translationDrills.filter { it.jlpt == 4 }
            else -> ChokaiAndOutputCatalog.translationDrills
        }

    val currentDrill: ChokaiAndOutputCatalog.OutputTranslationDrill?
        get() = filteredDrills.getOrNull(activeDrillIndex.coerceIn(0, (filteredDrills.size - 1).coerceAtLeast(0)))

    val currentDiaryPrompt: ChokaiAndOutputCatalog.DiaryPrompt
        get() = ChokaiAndOutputCatalog.diaryPrompts[activeDiaryIndex.coerceIn(0, ChokaiAndOutputCatalog.diaryPrompts.lastIndex)]

    val currentRoleplayLesson: RoleplayLessonOption?
        get() = roleplayLessons.firstOrNull { it.id == selectedRoleplayLessonId } ?: roleplayLessons.firstOrNull()
}

@HiltViewModel
class ActiveOutputViewModel @Inject constructor(
    private val n5CourseRepo: N5CourseRepository,
    private val knowledgeRepo: KnowledgeGraphRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val aiClient: AiSenseiClient,
    val audioEngine: TsumugiAudioEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ActiveOutputUiState())
    val uiState: StateFlow<ActiveOutputUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val notes = knowledgeRepo.userNotesMap.first()
            val diaries = buildMap {
                ChokaiAndOutputCatalog.diaryPrompts.forEach { p ->
                    val saved = notes["diary_${p.moduleId}"]?.customNote.orEmpty()
                    if (saved.isNotBlank()) put(p.moduleId, saved)
                }
            }
            val savedDrills = notes["progress_output_drills"]?.customNote
                .orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            val firstPromptId = ChokaiAndOutputCatalog.diaryPrompts.first().moduleId
            _uiState.update { cur ->
                cur.copy(
                    savedDiaries = diaries,
                    diaryText = diaries[firstPromptId].orEmpty(),
                    drillCompletedIds = cur.drillCompletedIds + savedDrills,
                )
            }
        }

        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                _uiState.update { it.copy(aiEnabled = prefs.aiEnabled) }
            }
        }

        viewModelScope.launch {
            val allLessons = n5CourseRepo.loadAllLessons() + n5CourseRepo.loadAllN4Lessons()
            val options = allLessons.map { l ->
                val openerJp = l.dialogue.firstOrNull()?.jp ?: "こんにちは！きょうのテーマについて話しましょう。"
                val openerRu = l.dialogue.firstOrNull()?.naturalRu ?: "Привет! Давай поговорим на тему сегодняшнего урока."
                RoleplayLessonOption(
                    id = l.id,
                    labelRu = "N${l.jlpt} Ур.${l.number} · ${l.titleRu.removePrefix("Урок ${l.number} · ")}",
                    vocab = l.vocabKeys.map { it.substringBefore(":") }.distinct(),
                    grammar = l.grammarIds,
                    openerJp = openerJp,
                    openerRu = openerRu,
                )
            }
            val first = options.firstOrNull()
            _uiState.update { cur ->
                cur.copy(
                    roleplayLessons = options,
                    selectedRoleplayLessonId = first?.id.orEmpty(),
                    roleplayMessages = if (first != null && cur.roleplayMessages.isEmpty()) {
                        listOf(AiSenseiClient.RoleplayTurn(isUser = false, text = "${first.openerJp}\n(${first.openerRu})"))
                    } else {
                        cur.roleplayMessages
                    },
                )
            }
        }
    }

    fun selectTab(tab: Int) {
        _uiState.update { it.copy(activeTab = tab, diaryNotice = null, roleplayError = null) }
    }

    // --- Tab 0: RU -> JP ---

    fun setDrillJlptFilter(jlpt: Int) {
        _uiState.update {
            it.copy(
                drillJlptFilter = jlpt,
                activeDrillIndex = 0,
                drillInput = "",
                drillEvaluation = null,
            )
        }
    }

    fun updateDrillInput(raw: String) {
        val converted = if (_uiState.value.convertRomajiLive) KanaUtils.romajiToHiraganaLive(raw) else raw
        _uiState.update { it.copy(drillInput = converted, drillEvaluation = null) }
    }

    fun toggleRomajiLive() {
        _uiState.update { it.copy(convertRomajiLive = !it.convertRomajiLive) }
    }

    fun checkCurrentDrill() {
        val drill = _uiState.value.currentDrill ?: return
        val input = _uiState.value.drillInput
        if (input.isBlank()) return
        viewModelScope.launch {
            val eval = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                ChokaiAndOutputCatalog.evaluateRuToJpAnswer(input, drill)
            }
            if (_uiState.value.currentDrill?.id != drill.id || _uiState.value.drillInput != input) return@launch
            val passed = eval.scorePercent >= 70
            val alreadyDone = drill.id in _uiState.value.drillCompletedIds
            val nextDone = if (passed) _uiState.value.drillCompletedIds + drill.id else _uiState.value.drillCompletedIds
            _uiState.update { cur ->
                cur.copy(
                    drillEvaluation = eval,
                    drillCompletedIds = nextDone,
                )
            }
            if (passed && !alreadyDone) {
                viewModelScope.launch {
                    knowledgeRepo.saveUserNote("progress_output_drills", nextDone.sorted().joinToString(","))
                }
            }
        }
    }

    fun stepDrill(delta: Int) {
        val list = _uiState.value.filteredDrills
        if (list.isEmpty()) return
        val nextIdx = (_uiState.value.activeDrillIndex + delta).coerceIn(0, list.lastIndex)
        _uiState.update {
            it.copy(
                activeDrillIndex = nextIdx,
                drillInput = "",
                drillEvaluation = null,
            )
        }
    }

    fun speakJapanese(jp: String, reading: String = "") {
        audioEngine.speak(jp, reading)
    }

    // --- Tab 1: Mini-Diary 日記 ---

    fun selectDiaryPrompt(index: Int) {
        val safeIdx = index.coerceIn(0, ChokaiAndOutputCatalog.diaryPrompts.lastIndex)
        val prompt = ChokaiAndOutputCatalog.diaryPrompts[safeIdx]
        _uiState.update { cur ->
            cur.copy(
                activeDiaryIndex = safeIdx,
                diaryText = cur.savedDiaries[prompt.moduleId].orEmpty(),
                showModelDiary = false,
                diaryNotice = null,
            )
        }
    }

    fun updateDiaryText(raw: String) {
        val text = if (_uiState.value.convertRomajiLive) KanaUtils.romajiToHiraganaLive(raw) else raw
        _uiState.update { it.copy(diaryText = text, diaryNotice = null) }
    }

    fun toggleModelDiary() {
        _uiState.update { it.copy(showModelDiary = !it.showModelDiary) }
    }

    fun saveCurrentDiary() {
        val prompt = _uiState.value.currentDiaryPrompt
        val text = _uiState.value.diaryText.trim()
        if (text.isBlank()) return
        val checks = ChokaiAndOutputCatalog.evaluateDiaryChecklist(text, prompt)
        val allPassed = checks.isNotEmpty() && checks.all { it.second }
        val alreadyRewarded = prompt.moduleId in _uiState.value.diaryRewardedIds
        viewModelScope.launch {
            knowledgeRepo.saveUserNote(
                itemKey = "diary_${prompt.moduleId}",
                customMnemonic = "",
                customNote = text,
            )
            _uiState.update { cur ->
                cur.copy(
                    savedDiaries = cur.savedDiaries + (prompt.moduleId to text),
                    diaryRewardedIds = if (allPassed) cur.diaryRewardedIds + prompt.moduleId else cur.diaryRewardedIds,
                    diaryNotice = if (allPassed && !alreadyRewarded) {
                        "✓ Запись сохранена! Все пункты чек-листа выполнены"
                    } else {
                        "✓ Запись в дневник сохранена локально"
                    },
                )
            }
        }
    }

    // --- Tab 2: Opt-in BYOK AI Roleplay ---

    fun selectRoleplayLesson(lessonId: String) {
        val option = _uiState.value.roleplayLessons.firstOrNull { it.id == lessonId } ?: return
        _uiState.update {
            it.copy(
                selectedRoleplayLessonId = lessonId,
                roleplayMessages = listOf(
                    AiSenseiClient.RoleplayTurn(isUser = false, text = "${option.openerJp}\n(${option.openerRu})")
                ),
                roleplayInput = "",
                roleplayError = null,
            )
        }
    }

    fun updateRoleplayInput(raw: String) {
        val text = if (_uiState.value.convertRomajiLive) KanaUtils.romajiToHiraganaLive(raw) else raw
        _uiState.update { it.copy(roleplayInput = text, roleplayError = null) }
    }

    fun sendRoleplayMessage() {
        val msg = _uiState.value.roleplayInput.trim()
        val lesson = _uiState.value.currentRoleplayLesson ?: return
        if (msg.isBlank() || _uiState.value.isRoleplaySending) return
        val priorHistory = _uiState.value.roleplayMessages
        _uiState.update { cur ->
            cur.copy(
                roleplayMessages = cur.roleplayMessages + AiSenseiClient.RoleplayTurn(isUser = true, text = msg),
                roleplayInput = "",
                isRoleplaySending = true,
                roleplayError = null,
            )
        }
        viewModelScope.launch {
            val prefs = prefsRepo.preferences.first()
            val cfg = AiEndpointConfig(
                enabled = prefs.aiEnabled,
                baseUrl = prefs.aiEndpointUrl,
                apiKey = prefs.aiApiKey,
                model = prefs.aiModelName,
            )
            val result = aiClient.roleplayReply(
                config = cfg,
                lessonTitleRu = lesson.labelRu,
                targetVocab = lesson.vocab,
                targetGrammar = lesson.grammar,
                history = priorHistory,
                userMessageJp = msg,
            )
            result.fold(
                onSuccess = { reply ->
                    _uiState.update { cur ->
                        cur.copy(
                            roleplayMessages = cur.roleplayMessages + AiSenseiClient.RoleplayTurn(isUser = false, text = reply),
                            isRoleplaySending = false,
                        )
                    }
                    val firstJpLine = reply.lines().firstOrNull { !it.trim().startsWith("Разбор:") && !it.trim().startsWith("✏️") }.orEmpty()
                    if (firstJpLine.isNotBlank()) {
                        audioEngine.speak(firstJpLine)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isRoleplaySending = false,
                            roleplayError = err.message ?: "Ошибка подключения к AI-эндпоинту",
                        )
                    }
                },
            )
        }
    }

    override fun onCleared() {
        audioEngine.stop()
        super.onCleared()
    }
}
