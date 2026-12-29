package org.tsumugi.feature.kanji

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.KanjiPracticeCanvas
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PracticeGuideMode
import org.tsumugi.core.designsystem.WabiSectionHeader
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.dictionary.KanjiBrowseFilter
import org.tsumugi.core.model.KnowledgeStatus
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KanjiStudioScreen(
    initialLiteral: String? = null,
    onConsumedInitial: () -> Unit = {},
    closeOnSheetDismiss: Boolean = false,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: KanjiStudioViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    val semantics = LocalTsumugiColors.current
    var showRadicalMatrix by remember { mutableStateOf(false) }
    // 0 = Common 32, -1 = All 214, 1..17 = specific stroke count
    var radicalStrokeTab by remember { mutableIntStateOf(0) }
    var editingMnemonicLiteral by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var mnemonicDraft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }

    LaunchedEffect(initialLiteral) {
        if (!initialLiteral.isNullOrBlank()) {
            viewModel.openPractice(initialLiteral)
            onConsumedInitial()
        }
    }

    val filters = listOf(
        KanjiBrowseFilter.FROM_MY_BOOKS to (if (isRu) "Из книг" else "My Books"),
        KanjiBrowseFilter.HIRAGANA to (if (isRu) "Хирагана" else "Hiragana"),
        KanjiBrowseFilter.KATAKANA to (if (isRu) "Катакана" else "Katakana"),
        KanjiBrowseFilter.JLPT_N5 to "N5",
        KanjiBrowseFilter.JLPT_N4 to "N4",
        KanjiBrowseFilter.JLPT_N3 to "N3",
        KanjiBrowseFilter.JLPT_N2 to "N2",
        KanjiBrowseFilter.JLPT_N1 to "N1",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        val masteredInView = state.items.count {
            state.masteredMap[it.literal] == KnowledgeStatus.KNOWN ||
                state.readMasteredMap[it.literal] == KnowledgeStatus.KNOWN
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = if (isRu) "Назад" else "Back",
                    )
                }
            }
            WabiSectionHeader(
                title = if (isRu) "Каллиграфия и Кандзи · 書道" else "Kanji & Writing · 書道",
                subtitle = when {
                    state.searchQuery.isNotBlank() -> if (isRu) {
                        "Поиск «${state.searchQuery.trim()}»: найдено ${state.items.size}"
                    } else {
                        "Search 「${state.searchQuery.trim()}」: ${state.items.size} found"
                    }
                    state.selectedRadicals.isNotEmpty() -> if (isRu) {
                        "Ключи (${state.selectedRadicals.joinToString(" + ")}): найдено ${state.items.size}"
                    } else {
                        "Radicals (${state.selectedRadicals.joinToString(" + ")}): ${state.items.size} found"
                    }
                    isRu -> "Пропись · 214 ключей · Освоено: $masteredInView / ${state.items.size}"
                    else -> "Strokes · 214 radicals · Mastered: $masteredInView / ${state.items.size}"
                },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = {
                showRadicalMatrix = false
                viewModel.onSearchQueryChange(it)
            },
            placeholder = {
                Text(
                    if (isRu) "Поиск: кандзи, чтение (mizu / みず), значение..."
                    else "Search kanji, reading (mizu / みず), meaning...",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item {
                FilterChip(
                    selected = showRadicalMatrix || state.selectedRadicals.isNotEmpty(),
                    onClick = { showRadicalMatrix = !showRadicalMatrix },
                    leadingIcon = { Icon(Icons.Outlined.GridView, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                        val badge = if (state.selectedRadicals.isNotEmpty()) " (${state.selectedRadicals.size})" else " 214"
                        Text(if (isRu) "Ключи$badge" else "Radicals$badge")
                    },
                )
            }
            items(filters) { (filter, label) ->
                FilterChip(
                    selected = state.searchQuery.isBlank() && state.selectedRadicals.isEmpty() && state.selectedFilter == filter,
                    onClick = {
                        showRadicalMatrix = false
                        viewModel.selectFilter(filter)
                    },
                    label = { Text(label) },
                )
            }
        }

        if (showRadicalMatrix) {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isRu) "214 ключей Канси (выберите 1–3):" else "214 Kangxi Radicals (pick 1–3):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.selectedRadicals.isNotEmpty()) {
                            TextButton(
                                onClick = viewModel::clearRadicals,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text(if (isRu) "Сбросить" else "Clear")
                            }
                        }
                    }

                    // Stroke group selector: Common (32) | All 214 | 1画..17画
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = radicalStrokeTab == 0,
                                onClick = { radicalStrokeTab = 0 },
                                label = { Text(if (isRu) "Частые" else "Common", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        item {
                            FilterChip(
                                selected = radicalStrokeTab == -1,
                                onClick = { radicalStrokeTab = -1 },
                                label = { Text(if (isRu) "Все 214" else "All 214", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        items(KangxiRadicalsCatalog.STROKE_GROUPS) { strokes ->
                            FilterChip(
                                selected = radicalStrokeTab == strokes,
                                onClick = { radicalStrokeTab = strokes },
                                label = { Text("${strokes}画", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    val shownRadicals = remember(radicalStrokeTab) {
                        when (radicalStrokeTab) {
                            0 -> KangxiRadicalsCatalog.COMMON
                            -1 -> KangxiRadicalsCatalog.ALL_214
                            else -> KangxiRadicalsCatalog.byStrokes(radicalStrokeTab)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 190.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            shownRadicals.forEach { rad ->
                                val picked = rad.glyph in state.selectedRadicals
                                val lbl = if (isRu) rad.labelRu else rad.labelEn
                                HankoBadge(
                                    text = "${rad.glyph} $lbl",
                                    containerColor = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (picked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.clickable { viewModel.toggleRadical(rad.glyph) },
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 68.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(state.items, key = { it.literal }) { k ->
                val writeKnown = state.masteredMap[k.literal] == KnowledgeStatus.KNOWN
                val readKnown = state.readMasteredMap[k.literal] == KnowledgeStatus.KNOWN
                val isMastered = writeKnown || readKnown
                val shape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .aspectRatio(0.92f)
                        .clip(shape)
                        .background(
                            if (isMastered) semantics.knownMoss.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surface
                        )
                        .border(tsumugiCardBorder(), shape)
                        .clickable { viewModel.openPractice(k.literal) }
                        .padding(6.dp),
                ) {
                    if (writeKnown || readKnown) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.align(Alignment.TopEnd),
                        ) {
                            if (readKnown) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(semantics.learningIndigo),
                                )
                            }
                            if (writeKnown) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(semantics.knownMoss),
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = k.literal,
                            fontSize = 28.sp,
                            fontFamily = FontFamily.Serif,
                        )
                        Text(
                            text = "${k.strokes}画",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    val practice = state.activePractice
    if (practice != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val dismissPractice: () -> Unit = {
            viewModel.closePractice()
            if (closeOnSheetDismiss) {
                onBack?.invoke()
            }
        }
        ModalBottomSheet(
            onDismissRequest = dismissPractice,
            sheetState = sheetState,
            sheetGesturesEnabled = false,
            dragHandle = null,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = practice.entry.literal,
                            fontSize = 42.sp,
                            fontFamily = FontFamily.Serif,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            val meaning = if (isRu) {
                                practice.entry.meaningsRu.ifBlank { practice.entry.meaningsEn }
                            } else {
                                practice.entry.meaningsEn
                            }
                            Text(
                                text = meaning.take(48),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "${practice.entry.strokes}画" +
                                    (if (practice.entry.jlpt > 0) " · N${practice.entry.jlpt}" else "") +
                                    (if (practice.entry.grade in 1..6) " · Grade ${practice.entry.grade}" else ""),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    val mastered = state.masteredMap[practice.entry.literal] == KnowledgeStatus.KNOWN
                    IconButton(onClick = { viewModel.toggleMastered(practice.entry) }) {
                        Icon(
                            Icons.Outlined.CheckCircle,
                            contentDescription = if (isRu) "Освоено" else "Mastered",
                            tint = if (mastered) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = dismissPractice) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = if (isRu) "Закрыть" else "Close",
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Guide mode selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = practice.guideMode == PracticeGuideMode.GUIDED,
                        onClick = { viewModel.setGuideMode(PracticeGuideMode.GUIDED) },
                        label = { Text(if (isRu) "По контуру" else "Guided") },
                    )
                    FilterChip(
                        selected = practice.guideMode == PracticeGuideMode.HINTS,
                        onClick = { viewModel.setGuideMode(PracticeGuideMode.HINTS) },
                        label = { Text(if (isRu) "Точки" else "Hints") },
                    )
                    FilterChip(
                        selected = practice.guideMode == PracticeGuideMode.RECALL,
                        onClick = { viewModel.setGuideMode(PracticeGuideMode.RECALL) },
                        label = { Text(if (isRu) "По памяти" else "Recall") },
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (practice.strokeData != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        KanjiPracticeCanvas(
                            strokeData = practice.strokeData,
                            guideMode = practice.guideMode,
                            completedStrokes = practice.completedStrokes,
                            animateTrigger = practice.animateCounter,
                            onStrokeEvaluated = { matched, wrongDir ->
                                viewModel.onStrokeEvaluated(matched, wrongDir, isRu)
                            },
                            modifier = Modifier.fillMaxWidth(0.76f),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    practice.feedbackText?.let { fb ->
                        Text(
                            text = fb,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (practice.completedStrokes >= practice.strokeData.strokeCount) {
                                semantics.knownMoss
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = viewModel::replayAnimation,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isRu) "Порядок черт" else "Play Order")
                        }
                        OutlinedButton(
                            onClick = viewModel::resetDrawing,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isRu) "Сбросить" else "Reset")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Dual-Vector Kanji SRS: KANJI_READ (reading/meaning) + KANJI_WRITE (stroke recall)
                val readStatus = state.readMasteredMap[practice.entry.literal] ?: KnowledgeStatus.NEW
                val writeStatus = state.masteredMap[practice.entry.literal] ?: KnowledgeStatus.NEW
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = tsumugiCardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isRu) "Повторение кандзи (Чтение + Пропись)" else "Kanji Review (Read + Write)",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val readLabel = when (readStatus) {
                                KnowledgeStatus.KNOWN -> if (isRu) "Чтение: ✓" else "Read: ✓"
                                KnowledgeStatus.LEARNING -> if (isRu) "Чтение: в FSRS" else "Read: FSRS"
                                else -> if (isRu) "Чтение: новое" else "Read: new"
                            }
                            val writeLabel = when (writeStatus) {
                                KnowledgeStatus.KNOWN -> if (isRu) "Пропись: ✓" else "Write: ✓"
                                KnowledgeStatus.LEARNING -> if (isRu) "Пропись: в FSRS" else "Write: FSRS"
                                else -> if (isRu) "Пропись: новое" else "Write: new"
                            }
                            HankoBadge(
                                text = readLabel,
                                containerColor = if (readStatus == KnowledgeStatus.KNOWN) semantics.learningIndigo.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (readStatus == KnowledgeStatus.KNOWN) semantics.learningIndigo else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable { viewModel.toggleReadMastered(practice.entry) },
                            )
                            HankoBadge(
                                text = writeLabel,
                                containerColor = if (writeStatus == KnowledgeStatus.KNOWN) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (writeStatus == KnowledgeStatus.KNOWN) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable { viewModel.toggleMastered(practice.entry) },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    viewModel.queueKanjiToFsrs(
                                        entry = practice.entry,
                                        includeRead = true,
                                        includeWrite = true,
                                        isRu = isRu,
                                    )
                                },
                                modifier = Modifier.weight(1.4f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    if (isRu) "+ FSRS (оба)" else "+ FSRS (Both)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.queueKanjiToFsrs(
                                        entry = practice.entry,
                                        includeRead = true,
                                        includeWrite = false,
                                        isRu = isRu,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                            ) {
                                Text(if (isRu) "+ Чтение" else "+ Read", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.queueKanjiToFsrs(
                                        entry = practice.entry,
                                        includeRead = false,
                                        includeWrite = true,
                                        isRu = isRu,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                            ) {
                                Text(if (isRu) "+ Пропись" else "+ Write", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        state.srsFeedback?.let { fb ->
                            Text(
                                text = fb,
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.knownMoss,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val userMnemonic = state.userNotes["kanji::${practice.entry.literal}"]?.customMnemonic.orEmpty()
                val builtInMnemonic = if (isRu) {
                    practice.entry.mnemonicRu.ifBlank { practice.entry.mnemonicEn }
                } else {
                    practice.entry.mnemonicEn.ifBlank { practice.entry.mnemonicRu }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (userMnemonic.isNotBlank()) {
                                    if (isRu) "Личная мнемоника ★" else "My Mnemonic ★"
                                } else {
                                    if (isRu) "Мнемоника и образ" else "Mnemonic Hook"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            TextButton(
                                onClick = {
                                    mnemonicDraft = userMnemonic.ifBlank { builtInMnemonic }
                                    editingMnemonicLiteral = practice.entry.literal
                                },
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isRu) "Своя" else "Edit")
                            }
                        }
                        if (userMnemonic.isNotBlank()) {
                            Text(text = userMnemonic, style = MaterialTheme.typography.bodyMedium)
                            if (builtInMnemonic.isNotBlank()) {
                                Text(
                                    text = builtInMnemonic,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (builtInMnemonic.isNotBlank()) {
                            Text(text = builtInMnemonic, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Text(
                                text = if (isRu) "Добавьте личную ассоциацию для мгновенного запоминания." else "Add a personal mnemonic hook.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                if (practice.entry.onyomi.isNotEmpty() || practice.entry.kunyomi.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (practice.entry.onyomi.isNotEmpty()) {
                                Text(
                                    text = "音 On: ${practice.entry.onyomi.joinToString(" · ")}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            if (practice.entry.kunyomi.isNotEmpty()) {
                                Text(
                                    text = "訓 Kun: ${practice.entry.kunyomi.joinToString(" · ")}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            val prereqs = practice.entry.prereqKanji.ifEmpty { practice.entry.radicals }
                            if (prereqs.isNotEmpty()) {
                                Text(
                                    text = if (isRu) "Основа (ключевые элементы):" else "Prerequisite Components:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    prereqs.forEach { rad ->
                                        val isKnown = state.masteredMap[rad] == KnowledgeStatus.KNOWN
                                        HankoBadge(
                                            text = if (isKnown) "$rad ✓" else rad,
                                            containerColor = if (isKnown) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.clickable { viewModel.openPractice(rad) },
                                        )
                                    }
                                }
                            }
                            if (practice.dependentKanji.isNotEmpty()) {
                                Text(
                                    text = if (isRu) "Что строится из «${practice.entry.literal}» (дерево кандзи):" else "Kanji Built from 「${practice.entry.literal}」:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    practice.dependentKanji.forEach { dep ->
                                        val isKnown = state.masteredMap[dep.literal] == KnowledgeStatus.KNOWN
                                        val shortMeaning = (if (isRu) dep.meaningsRu.ifBlank { dep.meaningsEn } else dep.meaningsEn)
                                            .substringBefore(';').take(12)
                                        HankoBadge(
                                            text = "${dep.literal} $shortMeaning",
                                            containerColor = if (isKnown) semantics.knownMoss.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.clickable { viewModel.openPractice(dep.literal) },
                                        )
                                    }
                                }
                            }
                            practice.phoneticFamily?.let { fam ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isRu) {
                                        "≈ Звуковая семья · фонетик «${fam.component}» (${fam.sharedOnyomi}):"
                                    } else {
                                        "≈ Phonetic Series · 「${fam.component}」 (${fam.sharedOnyomi}):"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantics.learningIndigo,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    fam.members.forEach { member ->
                                        val shortMeaning = (if (isRu) member.meaningsRu.ifBlank { member.meaningsEn } else member.meaningsEn)
                                            .substringBefore(';').take(10)
                                        HankoBadge(
                                            text = "${member.literal} $shortMeaning",
                                            containerColor = semantics.learningIndigo.copy(alpha = 0.14f),
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.clickable { viewModel.openPractice(member.literal) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (practice.confusableGroups.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f)),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isRu) "Похожие кандзи (не путать!)" else "Look-Alike Twins",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            practice.confusableGroups.forEach { grp ->
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    grp.chars.forEach { ch ->
                                        val isCurrent = ch == practice.entry.literal
                                        HankoBadge(
                                            text = ch,
                                            containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.clickable(enabled = !isCurrent) { viewModel.openPractice(ch) },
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

                if (practice.relatedWords.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (isRu) "Частотные слова с этим кандзи (нажмите для озвучки)" else "Common Vocabulary (tap to listen)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    practice.relatedWords.forEach { w ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.audioEngine.speak(w.expression, w.reading) }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "${w.expression}（${w.reading}）", style = MaterialTheme.typography.titleMedium)
                                val gloss = if (isRu && w.glossRu.isNotBlank()) w.glossRu else w.glossEn
                                Text(
                                    text = gloss.take(64),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { viewModel.mineWord(w) }) {
                                Text("+ FSRS")
                            }
                        }
                        HorizontalDivider()
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    val editLit = editingMnemonicLiteral
    if (editLit != null) {
        AlertDialog(
            onDismissRequest = { editingMnemonicLiteral = null },
            title = { Text(if (isRu) "Личная мнемоника · $editLit" else "Custom Mnemonic · $editLit") },
            text = {
                OutlinedTextField(
                    value = mnemonicDraft,
                    onValueChange = { mnemonicDraft = it },
                    label = { Text(if (isRu) "Ваш образ / ассоциация" else "Your mnemonic story") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCustomMnemonic(editLit, mnemonicDraft)
                        editingMnemonicLiteral = null
                    },
                ) {
                    Text(if (isRu) "Сохранить" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMnemonicLiteral = null }) {
                    Text(if (isRu) "Отмена" else "Cancel")
                }
            },
        )
    }
}
