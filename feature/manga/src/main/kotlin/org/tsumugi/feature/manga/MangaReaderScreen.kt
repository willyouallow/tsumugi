package org.tsumugi.feature.manga

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AddCard
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PitchAccentDiagram
import org.tsumugi.core.model.KnowledgeStatus
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MangaReaderScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MangaViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantics = LocalTsumugiColors.current
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    val snackbarHostState = remember { SnackbarHostState() }

    var scale by remember(state.currentPage) { mutableFloatStateOf(1f) }
    var offset by remember(state.currentPage) { mutableStateOf(Offset.Zero) }
    var swipeOffsetX by remember(state.currentPage) { mutableFloatStateOf(0f) }
    var quickQuery by remember { mutableStateOf("") }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }
    var lastSheetBanner by remember(state.showLookupSheet) { mutableStateOf<String?>(null) }

    LaunchedEffect(state.snackbar) {
        state.snackbar?.let { msg ->
            lastSheetBanner = msg
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val mokuroPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.attachMokuroSidecar(uri)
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
                    Column {
                        Text(
                            text = state.title.ifBlank { if (isRu) "Манга" else "Manga" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                        )
                        Text(
                            text = "${state.currentPage + 1} / ${state.totalPages.coerceAtLeast(1)}" +
                                if (state.isOcrCropMode) " · Обведите бабл (OCR)" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isOcrCropMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::toggleOcrCropMode) {
                        Icon(
                            Icons.Outlined.CropFree,
                            contentDescription = "Offline Manga-OCR Crop",
                            tint = if (state.isOcrCropMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { mokuroPicker.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Outlined.Description, contentDescription = "Attach .mokuro JSON")
                    }
                    IconButton(onClick = viewModel::toggleBubblesOverlay) {
                        Icon(
                            if (state.showBubblesOverlay) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = "Toggle Mokuro Overlay",
                        )
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(onClick = { viewModel.goToPage(state.currentPage + 1) }) {
                            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Next (RTL)")
                        }
                        if (state.totalPages > 1) {
                            androidx.compose.runtime.CompositionLocalProvider(
                                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl
                            ) {
                                Slider(
                                    value = state.currentPage.toFloat(),
                                    onValueChange = { viewModel.goToPage(it.roundToInt()) },
                                    valueRange = 0f..(state.totalPages - 1).toFloat(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        IconButton(onClick = { viewModel.goToPage(state.currentPage - 1) }) {
                            Icon(Icons.Outlined.ChevronRight, contentDescription = "Prev (RTL)")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = quickQuery,
                            onValueChange = { quickQuery = it },
                            placeholder = {
                                Text(
                                    if (isRu) "Быстрый поиск или значок OCR вверху…" else "Quick lookup or tap OCR crop icon…",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { viewModel.lookupBubbleOrQuery(quickQuery) }) {
                            Icon(Icons.Outlined.Search, contentDescription = "Search")
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val bmp = state.pageBitmap

            if (state.error != null) {
                Text(text = state.error!!, color = Color.White, modifier = Modifier.padding(24.dp))
            } else if (bmp == null) {
                CircularProgressIndicator(color = Color.White)
            } else {
                val imgAspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                val boxAspect = boxW / boxH
                val fittedW = if (imgAspect > boxAspect) boxW else boxH * imgAspect
                val fittedH = if (imgAspect > boxAspect) boxW / imgAspect else boxH
                val leftPad = (boxW - fittedW) / 2f
                val topPad = (boxH - fittedH) / 2f

                val gestureMod = if (state.isOcrCropMode) {
                    Modifier.pointerInput(bmp) {
                        detectDragGestures(
                            onDragStart = { start ->
                                dragStart = start
                                dragEnd = start
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                dragEnd = change.position
                            },
                            onDragEnd = {
                                val s = dragStart
                                val e = dragEnd
                                dragStart = null
                                dragEnd = null
                                if (s != null && e != null) {
                                    val nl = ((min(s.x, e.x) - leftPad) / fittedW).coerceIn(0f, 1f)
                                    val nt = ((min(s.y, e.y) - topPad) / fittedH).coerceIn(0f, 1f)
                                    val nr = ((max(s.x, e.x) - leftPad) / fittedW).coerceIn(0f, 1f)
                                    val nb = ((max(s.y, e.y) - topPad) / fittedH).coerceIn(0f, 1f)
                                    if (nr - nl > 0.03f && nb - nt > 0.03f) {
                                        viewModel.recognizeCropRegion(nl, nt, nr, nb)
                                    }
                                }
                            },
                        )
                    }
                } else {
                    Modifier.pointerInput(state.currentPage, state.totalPages, boxW, boxH) {
                        val touchSlop = viewConfiguration.touchSlop
                        val swipeThreshold = (boxW * 0.16f).coerceAtLeast(80f)
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var multiTouchSeen = false
                            var totalPanX = 0f
                            var totalPanY = 0f
                            var isHorizontalSwipe = false
                            val startedAtBaseZoom = scale <= 1.05f

                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    multiTouchSeen = true
                                    isHorizontalSwipe = false
                                    swipeOffsetX = 0f
                                }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()

                                if (multiTouchSeen || scale > 1.05f || zoomChange != 1f) {
                                    val newScale = (scale * zoomChange).coerceIn(1f, 3.5f)
                                    scale = newScale
                                    if (newScale <= 1.01f) {
                                        offset = Offset.Zero
                                    } else {
                                        val maxX = (boxW * (newScale - 1f)) / 2f
                                        val maxY = (boxH * (newScale - 1f)) / 2f
                                        offset = Offset(
                                            x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                            y = (offset.y + panChange.y).coerceIn(-maxY, maxY),
                                        )
                                    }
                                    if (zoomChange != 1f || panChange != Offset.Zero) {
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                } else if (startedAtBaseZoom && pressedCount == 1) {
                                    totalPanX += panChange.x
                                    totalPanY += panChange.y
                                    if (!isHorizontalSwipe &&
                                        abs(totalPanX) > touchSlop &&
                                        abs(totalPanX) > abs(totalPanY) * 1.15f
                                    ) {
                                        isHorizontalSwipe = true
                                    }
                                    if (isHorizontalSwipe) {
                                        swipeOffsetX = (totalPanX * 0.35f).coerceIn(-boxW * 0.25f, boxW * 0.25f)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            if (isHorizontalSwipe && startedAtBaseZoom && !multiTouchSeen && scale <= 1.05f) {
                                when {
                                    // RTL manga-natural: swipe right -> next page, swipe left -> previous page
                                    totalPanX > swipeThreshold && state.currentPage < state.totalPages - 1 -> {
                                        viewModel.goToPage(state.currentPage + 1)
                                    }
                                    totalPanX < -swipeThreshold && state.currentPage > 0 -> {
                                        viewModel.goToPage(state.currentPage - 1)
                                    }
                                }
                            }
                            swipeOffsetX = 0f
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize().then(gestureMod)) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Manga Page ${state.currentPage + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = if (state.isOcrCropMode) 1f else scale,
                                scaleY = if (state.isOcrCropMode) 1f else scale,
                                translationX = when {
                                    state.isOcrCropMode -> 0f
                                    scale <= 1.05f -> swipeOffsetX
                                    else -> offset.x
                                },
                                translationY = if (state.isOcrCropMode) 0f else offset.y,
                            ),
                    )

                    val mk = state.mokuroPage
                    if (mk != null && state.showBubblesOverlay && !state.isOcrCropMode && scale <= 1.05f) {
                        val density = LocalDensity.current
                        val sx = fittedW / mk.imgWidth.coerceAtLeast(1)
                        val sy = fittedH / mk.imgHeight.coerceAtLeast(1)
                        mk.blocks.forEach { b ->
                            val bx = (leftPad + b.xmin * sx + swipeOffsetX).roundToInt()
                            val by = (topPad + b.ymin * sy).roundToInt()
                            val bwPx = ((b.xmax - b.xmin) * sx).coerceAtLeast(24f)
                            val bhPx = ((b.ymax - b.ymin) * sy).coerceAtLeast(24f)
                            val bwDp = with(density) { bwPx.toDp() }
                            val bhDp = with(density) { bhPx.toDp() }
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(bx, by) }
                                    .width(bwDp)
                                    .height(bhDp)
                                    .border(1.dp, Color(0x99B8432E), RoundedCornerShape(4.dp))
                                    .background(Color(0x22B8432E), RoundedCornerShape(4.dp))
                                    .clickable { viewModel.lookupMokuroBubble(b, mk) },
                            )
                        }
                    }

                    // Live OCR selection rectangle overlay
                    val s = dragStart
                    val e = dragEnd
                    if (state.isOcrCropMode && s != null && e != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val topLeft = Offset(min(s.x, e.x), min(s.y, e.y))
                            val sz = Size(max(s.x, e.x) - topLeft.x, max(s.y, e.y) - topLeft.y)
                            drawRect(color = Color(0x33B8432E), topLeft = topLeft, size = sz)
                            drawRect(color = Color(0xFFE2735E), topLeft = topLeft, size = sz, style = Stroke(width = 3.dp.toPx()))
                        }
                    }
                }
            }

            if (state.isRunningOcr) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xDD1C1B18),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Распознаю текст (Manga-OCR ONNX)...", color = Color.White)
                    }
                }
            }

            state.ocrHint?.let { hint ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xDD1C1B18),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(12.dp),
                ) {
                    Text(
                        text = hint,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }

    if (state.showLookupSheet) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissLookup,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                lastSheetBanner?.let { banner ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = semantics.knownMoss,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = banner,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (state.lookupTokens.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                state.lookupTokens.forEach { tok ->
                                    val liveStatus = if (tok.isContentWord) {
                                        state.statusMap[tok.resolvedKnowledgeKey] ?: tok.status
                                    } else {
                                        KnowledgeStatus.IGNORED
                                    }
                                    val isSelected = state.selectedTokenSurface == tok.surface && tok.isContentWord
                                    val tokenColor = when {
                                        !tok.isContentWord -> MaterialTheme.colorScheme.onSurfaceVariant
                                        liveStatus == KnowledgeStatus.KNOWN -> semantics.knownMoss
                                        liveStatus == KnowledgeStatus.LEARNING -> semantics.learningIndigo
                                        liveStatus == KnowledgeStatus.IGNORED || liveStatus == KnowledgeStatus.SUSPENDED ->
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    val tokenBg = when {
                                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                                        !tok.isContentWord -> Color.Transparent
                                        liveStatus == KnowledgeStatus.KNOWN -> semantics.knownMoss.copy(alpha = 0.14f)
                                        liveStatus == KnowledgeStatus.LEARNING -> semantics.learningIndigo.copy(alpha = 0.16f)
                                        liveStatus == KnowledgeStatus.NEW -> semantics.unknownVermilion.copy(alpha = 0.10f)
                                        else -> Color.Transparent
                                    }
                                    Text(
                                        text = tok.surface,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = tokenColor,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(tokenBg)
                                            .clickable(enabled = tok.isContentWord) {
                                                viewModel.selectBubbleToken(tok)
                                            }
                                            .padding(
                                                horizontal = if (tok.isContentWord) 4.dp else 1.dp,
                                                vertical = 1.dp,
                                            ),
                                    )
                                }
                            }
                        } else {
                            Text(text = state.lookupText, style = MaterialTheme.typography.titleLarge)
                        }
                        if (state.hasBubbleCrop) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = semantics.learningIndigo,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (isRu) "Скриншот бабла прикрепится к карточке FSRS" else "Speech-bubble crop will attach to FSRS card",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantics.learningIndigo,
                                )
                            }
                        }
                    }
                    IconButton(onClick = { viewModel.audioEngine.speak(state.lookupText) }) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Speak")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                state.lookupHits.take(6).forEachIndexed { idx, hit ->
                    if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    val lex = hit.lexeme
                    val status = state.statusMap[lex.knowledgeKey] ?: KnowledgeStatus.NEW
                    val isMined = lex.knowledgeKey in state.minedKeys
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
                            onClick = { viewModel.mineWord(lex, state.lookupText) },
                            modifier = Modifier.weight(1.3f),
                        ) {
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
