package org.tsumugi.feature.video

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AddCard
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PitchAccentDiagram
import org.tsumugi.core.model.KnowledgeStatus
import java.util.Locale

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VideoPlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VideoPlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantics = LocalTsumugiColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    val snackbarHostState = remember { SnackbarHostState() }
    var isPlaying by remember { mutableStateOf(true) }
    var savedPositionMs by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableLongStateOf(0L) }
    var resumeAfterPopup by remember { mutableStateOf(false) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                savedPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                exoPlayer.pause()
                isPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            savedPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    LaunchedEffect(state.videoUri) {
        val uriStr = state.videoUri ?: return@LaunchedEffect
        exoPlayer.setMediaItem(ExoMediaItem.fromUri(Uri.parse(uriStr)))
        exoPlayer.prepare()
        if (savedPositionMs > 0L) {
            exoPlayer.seekTo(savedPositionMs)
        }
        exoPlayer.playWhenReady = true
        isPlaying = true
    }

    LaunchedEffect(state.playbackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(state.playbackSpeed)
    }

    val subPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.attachSubtitleUri(uri)
    }

    LaunchedEffect(state.snackbar) {
        state.snackbar?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    // 120ms position polling for crisp subtitle sync, A-B loop & honest active watch-time tracking
    LaunchedEffect(exoPlayer, state.isLoopingCue, state.activeCue) {
        while (true) {
            val pos = exoPlayer.currentPosition
            if (pos > 0L) savedPositionMs = pos
            isPlaying = exoPlayer.isPlaying
            viewModel.onPlaybackPosition(pos, exoPlayer.isPlaying)
            val cue = state.activeCue
            if (state.isLoopingCue && cue != null && pos >= cue.endMs) {
                exoPlayer.seekTo(cue.startMs)
            }
            delay(120)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = state.title.ifBlank { if (isRu) "Видео-иммерсия" else "Video Immersion" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                    )
                },
                actions = {
                    TextButton(onClick = viewModel::cyclePlaybackSpeed) {
                        Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" ${state.playbackSpeed}×", style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(onClick = { subPicker.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Outlined.ClosedCaption, contentDescription = "Load SRT/ASS")
                    }
                    IconButton(onClick = viewModel::toggleLoop) {
                        Icon(
                            Icons.Outlined.RepeatOne,
                            contentDescription = "A-B Loop",
                            tint = if (state.isLoopingCue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = viewModel::toggleSpoilerMode) {
                        Icon(
                            Icons.Outlined.VisibilityOff,
                            contentDescription = "Spoiler Mode",
                            tint = if (state.hideSubtitlesUntilTap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Box(
                modifier = if (isLandscape) {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color.Black)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black)
                },
                contentAlignment = Alignment.Center,
            ) {
                if (state.videoUri != null) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                player = exoPlayer
                                useController = true
                            }
                        },
                    )
                } else {
                    Text("No video source", color = Color.White)
                }
            }

            // Live interactive Japanese subtitle bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    val cue = state.activeCue
                    if (cue == null) {
                        Text(
                            text = if (state.cues.isEmpty()) {
                                if (isRu) "Нажмите значок субтитров (CC) вверху, чтобы подключить .srt или .ass (Media3 ExoPlayer поддерживает MKV/MP4/WebM)"
                                else "Tap the CC icon above to attach .srt or .ass Japanese subtitles"
                            } else {
                                "…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (state.hideSubtitlesUntilTap && !state.revealedSpoiler) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.revealSpoiler() },
                        ) {
                            Text(
                                text = if (isRu) "Нажмите, чтобы открыть субтитр (тренировка на слух)" else "Tap to reveal subtitle (listening mode)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            state.activeTokens.forEach { tok ->
                                val liveStatus = if (tok.isContentWord) {
                                    state.statusMap[tok.resolvedKnowledgeKey] ?: tok.status
                                } else {
                                    KnowledgeStatus.IGNORED
                                }
                                val tokenTextColor = when {
                                    !tok.isContentWord -> MaterialTheme.colorScheme.onSurfaceVariant
                                    liveStatus == KnowledgeStatus.KNOWN -> semantics.knownMoss
                                    liveStatus == KnowledgeStatus.LEARNING -> semantics.learningIndigo
                                    liveStatus == KnowledgeStatus.IGNORED || liveStatus == KnowledgeStatus.SUSPENDED ->
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                val tokenBgColor = when {
                                    !tok.isContentWord -> Color.Transparent
                                    liveStatus == KnowledgeStatus.KNOWN -> semantics.knownMoss.copy(alpha = 0.14f)
                                    liveStatus == KnowledgeStatus.LEARNING -> semantics.learningIndigo.copy(alpha = 0.16f)
                                    liveStatus == KnowledgeStatus.NEW -> semantics.unknownVermilion.copy(alpha = 0.10f)
                                    else -> Color.Transparent
                                }
                                Text(
                                    text = tok.surface,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokenTextColor,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(tokenBgColor)
                                        .clickable(enabled = tok.isContentWord) {
                                            resumeAfterPopup = exoPlayer.isPlaying
                                            exoPlayer.pause()
                                            isPlaying = false
                                            viewModel.onSubtitleTokenTapped(tok, cue.text)
                                        }
                                        .padding(
                                            horizontal = if (tok.isContentWord) 4.dp else 1.dp,
                                            vertical = 1.dp,
                                        ),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                val prevIdx = ((state.activeCue?.index ?: 1) - 1).coerceAtLeast(0)
                                state.cues.getOrNull(prevIdx)?.let { exoPlayer.seekTo(it.startMs) }
                            },
                        ) {
                            Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous cue")
                        }
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                    isPlaying = false
                                } else {
                                    exoPlayer.play()
                                    isPlaying = true
                                }
                            },
                        ) {
                            Icon(
                                if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = "Play/Pause",
                            )
                        }
                        IconButton(
                            onClick = {
                                val nextIdx = ((state.activeCue?.index ?: -1) + 1).coerceAtMost((state.cues.size - 1).coerceAtLeast(0))
                                state.cues.getOrNull(nextIdx)?.let { exoPlayer.seekTo(it.startMs) }
                            },
                        ) {
                            Icon(Icons.Outlined.SkipNext, contentDescription = "Next cue")
                        }
                    }
                }
            }

            if (state.cues.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.cues, key = { it.index }) { cue ->
                        val isActive = cue.index == state.activeCue?.index
                        Surface(
                            color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { exoPlayer.seekTo(cue.startMs) },
                        ) {
                            Text(
                                text = cue.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    val popup = state.popup
    if (popup != null) {
        ModalBottomSheet(
            onDismissRequest = {
                viewModel.dismissPopup()
                if (resumeAfterPopup) {
                    exoPlayer.play()
                    isPlaying = true
                }
                resumeAfterPopup = false
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = popup.surface, style = MaterialTheme.typography.headlineMedium)
                    IconButton(onClick = { viewModel.audioEngine.speak(popup.surface) }) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Speak")
                    }
                }
                if (popup.grammarMatches.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        popup.grammarMatches.forEach { gm ->
                            HankoBadge(text = "${gm.grammar.titleJp} · N${gm.grammar.jlpt}")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                popup.hits.take(4).forEachIndexed { idx, hit ->
                    if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    val lex = hit.lexeme
                    val status = state.statusMap[lex.knowledgeKey] ?: KnowledgeStatus.NEW
                    val isMined = lex.knowledgeKey in popup.minedKeys
                    val (statusLabel, statusColor) = when (status) {
                        KnowledgeStatus.KNOWN -> (if (isRu) "Знаю" else "Known") to semantics.knownMoss
                        KnowledgeStatus.LEARNING -> (if (isRu) "Изучаю" else "Learning") to semantics.learningIndigo
                        KnowledgeStatus.IGNORED, KnowledgeStatus.SUSPENDED ->
                            (if (isRu) "Скрыто" else "Ignored") to MaterialTheme.colorScheme.onSurfaceVariant
                        KnowledgeStatus.NEW -> (if (isRu) "Новое" else "New") to semantics.unknownVermilion
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(text = "${lex.expression} [${lex.reading}]", style = MaterialTheme.typography.titleMedium)
                                Surface(
                                    color = statusColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isRu) lex.glossRu.ifBlank { lex.glossEn } else lex.glossEn,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (lex.jlpt > 0) HankoBadge(text = "N${lex.jlpt}")
                            if (lex.pitchPattern.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                PitchAccentDiagram(reading = lex.reading, pitchPattern = lex.pitchPattern)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            enabled = !popup.isMiningMedia,
                            onClick = {
                                viewModel.mineWordWithMedia(lex, popup.sentence, popup.cueStartMs, popup.cueEndMs)
                            },
                            modifier = Modifier.weight(1.35f),
                        ) {
                            if (popup.isMiningMedia) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isRu) "Кадр + аудио..." else "Extracting...")
                            } else {
                                Icon(
                                    if (isMined) Icons.Outlined.CheckCircle else Icons.Outlined.AddCard,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    when {
                                        isMined && isRu -> "В FSRS ✓"
                                        isMined -> "In FSRS ✓"
                                        isRu -> "+ В FSRS"
                                        else -> "+ FSRS"
                                    }
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val next = if (status == KnowledgeStatus.KNOWN) KnowledgeStatus.NEW else KnowledgeStatus.KNOWN
                                viewModel.markStatus(lex, next)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = if (status == KnowledgeStatus.KNOWN) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                when {
                                    status == KnowledgeStatus.KNOWN && isRu -> "Знаю ✓"
                                    status == KnowledgeStatus.KNOWN -> "Known ✓"
                                    isRu -> "Знаю"
                                    else -> "Known"
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
