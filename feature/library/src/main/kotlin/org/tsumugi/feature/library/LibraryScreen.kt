package org.tsumugi.feature.library

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.WabiSectionHeader
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenMedia: (MediaItem) -> Unit,
    onOpenWebImmersion: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    val clipboard = LocalClipboardManager.current

    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteTitle by remember { mutableStateOf("") }
    var pasteBody by remember { mutableStateOf("") }
    var pendingDeleteItem by remember { mutableStateOf<MediaItem?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importFileUri(uri, onOpenMedia)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        WabiSectionHeader(
            title = if (isRu) "Иммерсия · 紡ぎ" else "Immersion · 紡ぎ",
            subtitle = if (isRu) {
                "Курс N5–N1, Aozora, Лёгкие новости, Веб/YouTube, манга и видео"
            } else {
                "N5–N1 course, Aozora, Easy News, Web/YouTube, manga & video"
            },
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item {
                Button(onClick = { filePicker.launch(arrayOf("application/epub+zip", "text/plain", "*/*")) }) {
                    Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("EPUB / TXT")
                }
            }
            item {
                OutlinedButton(onClick = onOpenWebImmersion) {
                    Icon(Icons.Outlined.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isRu) "Веб / YouTube" else "Web / YouTube")
                }
            }
            item {
                OutlinedButton(onClick = { filePicker.launch(arrayOf("application/zip", "application/pdf", "*/*")) }) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isRu) "Манга CBZ/PDF" else "Manga CBZ/PDF")
                }
            }
            item {
                OutlinedButton(onClick = { filePicker.launch(arrayOf("video/*", "*/*")) }) {
                    Icon(Icons.Outlined.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isRu) "Видео" else "Video")
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        pasteBody = clipboard.getText()?.text.orEmpty()
                        pasteTitle = ""
                        showPasteDialog = true
                    },
                ) {
                    Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isRu) "Буфер" else "Paste")
                }
            }
            if (state.aiEnabled) {
                item {
                    OutlinedButton(
                        enabled = !state.isGeneratingStory,
                        onClick = { viewModel.generateAiStory(isRu, onOpenMedia) },
                    ) {
                        if (state.isGeneratingStory) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isRu) "AI i+1 история" else "AI i+1 Story")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val filters = listOf(
                LibraryFilter.ALL to (if (isRu) "Все" else "All"),
                LibraryFilter.COURSE to (if (isRu) "Курс N5–N1" else "Graded"),
                LibraryFilter.MY_BOOKS to (if (isRu) "Мои книги" else "My Books"),
                LibraryFilter.NEWS to (if (isRu) "Лёгкие новости" else "Easy News"),
                LibraryFilter.AOZORA to "Aozora",
                LibraryFilter.MANGA to (if (isRu) "Манга" else "Manga"),
                LibraryFilter.VIDEO to (if (isRu) "Видео" else "Video"),
            )
            filters.forEach { (f, label) ->
                FilterChip(
                    selected = state.selectedFilter == f,
                    onClick = { viewModel.selectFilter(f) },
                    label = { Text(label) },
                )
            }
        }

        state.statusMessage?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                onClick = viewModel::clearMessage,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {

            state.continueCard?.let { hero ->
                item(key = "continue_hero") {
                    Card(
                        onClick = { onOpenMedia(hero.item) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (isRu) "ПРОДОЛЖИТЬ ЧТЕНИЕ" else "CONTINUE IMMERSION",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = hero.item.titleJp,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            val chNote = if (hero.item.chapterCount > 1) {
                                " · Гл. ${hero.item.currentChapterIndex + 1}/${hero.item.chapterCount}"
                            } else ""
                            if (hero.coverage.uniqueLexemes > 0) {
                                val heroReadMins = (hero.item.content.length / 220).coerceAtLeast(1)
                                val hasHeroProgress = hero.coverage.knownUniqueLexemes > 0 || hero.coverage.iPlusOneSentenceCount > 0
                                Text(
                                    text = when {
                                        hasHeroProgress && isRu ->
                                            "Понятно ${hero.coverage.coveragePercent.roundToInt()}% · i+1: ${hero.coverage.iPlusOneSentenceCount}$chNote"
                                        hasHeroProgress ->
                                            "${hero.coverage.coveragePercent.roundToInt()}% known · i+1: ${hero.coverage.iPlusOneSentenceCount}$chNote"
                                        isRu ->
                                            "${hero.coverage.uniqueLexemes} уник. слов · ~$heroReadMins мин$chNote"
                                        else ->
                                            "${hero.coverage.uniqueLexemes} unique words · ~$heroReadMins min$chNote"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                            }
                        }
                    }
                }
            }

            if (state.sweetSpotPicks.isNotEmpty() &&
                (state.selectedFilter == LibraryFilter.ALL || state.selectedFilter == LibraryFilter.COURSE)
            ) {
                item(key = "i_plus_one_sweet_spot") {
                    val semantics = LocalTsumugiColors.current
                    val topTier = state.sweetSpotPicks.first().tier
                    val shelfHeader = when (topTier) {
                        SweetSpotTier.OPTIMAL_93_98 -> if (isRu) "Идеально для твоего уровня (i+1 · 93–98%)" else "Sweet Spot for Your Level (i+1 · 93–98%)"
                        SweetSpotTier.COMFORTABLE_80_93 -> if (isRu) "Подходит для твоего уровня (80–93%)" else "Recommended for Your Level (80–93%)"
                        SweetSpotTier.STARTER_BRIDGE -> if (isRu) "Лучшее для старта чтения" else "Best Texts to Start Reading"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = shelfHeader,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(state.sweetSpotPicks, key = { "ss_${it.card.item.id}" }) { pick ->
                                val item = pick.card.item
                                val cov = pick.card.coverage
                                val badgeColor = when (pick.tier) {
                                    SweetSpotTier.OPTIMAL_93_98 -> semantics.knownMoss.copy(alpha = 0.16f)
                                    SweetSpotTier.COMFORTABLE_80_93 -> semantics.learningIndigo.copy(alpha = 0.16f)
                                    SweetSpotTier.STARTER_BRIDGE -> MaterialTheme.colorScheme.primaryContainer
                                }
                                val badgeFg = when (pick.tier) {
                                    SweetSpotTier.OPTIMAL_93_98 -> semantics.knownMoss
                                    SweetSpotTier.COMFORTABLE_80_93 -> semantics.learningIndigo
                                    SweetSpotTier.STARTER_BRIDGE -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                                Card(
                                    onClick = { onOpenMedia(item) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    border = tsumugiCardBorder(),
                                    modifier = Modifier.width(216.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            HankoBadge(
                                                text = "${cov.coveragePercent.roundToInt()}%",
                                                containerColor = badgeColor,
                                                contentColor = badgeFg,
                                            )
                                            if (item.levelHint.isNotBlank()) {
                                                HankoBadge(text = item.levelHint)
                                            }
                                        }
                                        Text(
                                            text = item.titleJp,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                        )
                                        val sub = if (isRu) item.titleRu.ifBlank { item.titleEn } else item.titleEn
                                        if (sub.isNotBlank() && sub != item.titleJp) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                        Text(
                                            text = if (isRu) "i+1 предложений: ${cov.iPlusOneSentenceCount}" else "i+1 sentences: ${cov.iPlusOneSentenceCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(state.cards, key = { it.item.id }) { card ->
                LibraryItemCard(
                    card = card,
                    isRu = isRu,
                    onClick = { onOpenMedia(card.item) },
                    onPreStudy = if (card.item.content.isNotBlank() && card.item.kind != MediaKind.MANGA_CBZ && card.item.kind != MediaKind.MANGA_PDF) {
                        { viewModel.openPreStudyPreview(card.item) }
                    } else null,
                    onDelete = if (!card.item.isStarter && !card.item.id.startsWith("news_offline_")) {
                        { pendingDeleteItem = card.item }
                    } else null,
                )
            }
        }
    }

    state.preStudyPreview?.let { preview ->
        val semantics = LocalTsumugiColors.current
        @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = viewModel::dismissPreStudyPreview,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (isRu) "Подготовка к чтению · ${preview.item.titleJp}" else "Pre-Study · ${preview.item.titleJp}",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (preview.isLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (preview.candidates.isEmpty()) {
                    val emptyMsg = if (preview.totalContentTokens == 0) {
                        if (isRu) "Недостаточно японского текста для анализа слов." else "Not enough Japanese text to analyze."
                    } else {
                        if (isRu) "Все частые слова этого текста уже знакомы или в FSRS! Можно читать сразу." else "All frequent words in this text are already known or in FSRS!"
                    }
                    Text(
                        text = emptyMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (preview.totalContentTokens == 0) MaterialTheme.colorScheme.onSurfaceVariant else semantics.knownMoss,
                    )
                    Button(
                        onClick = viewModel::dismissPreStudyPreview,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (isRu) "Закрыть" else "Close")
                    }
                } else {
                    val curPct = preview.currentPercent.roundToInt()
                    val projPct = preview.projectedPercent.roundToInt()
                    val gainPct = (projPct - curPct).coerceAtLeast(0)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = semantics.knownMoss.copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (isRu) {
                                    "Понимание текста: $curPct% → $projPct% (+$gainPct%)"
                                } else {
                                    "Comprehension: $curPct% → $projPct% (+$gainPct%)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = semantics.knownMoss,
                            )
                            LinearProgressIndicator(
                                progress = { (preview.projectedPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = semantics.knownMoss,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        }
                    }

                    preview.candidates.forEach { cand ->
                        val key = cand.lexeme.knowledgeKey
                        val isMarkedKnown = key in preview.markedKnownKeys
                        val isChecked = key in preview.selectedKeys
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = tsumugiCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.material3.Checkbox(
                                    checked = isChecked,
                                    enabled = !isMarkedKnown,
                                    onCheckedChange = { viewModel.togglePreStudySelection(key) },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (cand.lexeme.reading != cand.lexeme.expression) {
                                                "${cand.lexeme.expression}（${cand.lexeme.reading}）"
                                            } else {
                                                cand.lexeme.expression
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        HankoBadge(text = "×${cand.occurrencesInText}")
                                        if (cand.textsInLibraryCount > 1) {
                                            HankoBadge(
                                                text = if (isRu) "в ${cand.textsInLibraryCount} текс." else "${cand.textsInLibraryCount} texts",
                                                containerColor = semantics.learningIndigo.copy(alpha = 0.14f),
                                                contentColor = semantics.learningIndigo,
                                            )
                                        }
                                    }
                                    val gloss = if (isRu) cand.lexeme.glossRu.ifBlank { cand.lexeme.glossEn } else cand.lexeme.glossEn.ifBlank { cand.lexeme.glossRu }
                                    Text(
                                        text = gloss.take(64),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.markPreStudyCandidateKnown(cand.lexeme) },
                                    enabled = !isMarkedKnown,
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                ) {
                                    Text(
                                        text = if (isMarkedKnown) {
                                            if (isRu) "Знаю ✓" else "Known ✓"
                                        } else {
                                            if (isRu) "Знаю" else "Know"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = viewModel::dismissPreStudyPreview,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (isRu) "Отмена" else "Cancel")
                        }
                        Button(
                            onClick = { viewModel.confirmPreStudySelection(isRu) },
                            enabled = preview.selectedKeys.isNotEmpty(),
                            modifier = Modifier.weight(1.6f),
                        ) {
                            Text(
                                if (isRu) "В FSRS (${preview.selectedKeys.size})" else "Queue (${preview.selectedKeys.size})"
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeleteItem?.let { itemToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text(if (isRu) "Удалить из библиотеки?" else "Remove from library?") },
            text = {
                Text(
                    if (isRu) {
                        "«${itemToDelete.titleJp}» будет удалена из библиотеки. Выученные слова в FSRS останутся."
                    } else {
                        "\"${itemToDelete.titleJp}\" will be removed from your library. Mined FSRS cards remain intact."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteItem(itemToDelete.id)
                        pendingDeleteItem = null
                    },
                ) {
                    Text(if (isRu) "Удалить" else "Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text(if (isRu) "Отмена" else "Cancel")
                }
            },
        )
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text(if (isRu) "Открыть японский текст" else "Read Japanese Text") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = pasteTitle,
                        onValueChange = { pasteTitle = it },
                        label = { Text(if (isRu) "Название (необязательно)" else "Title (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pasteBody,
                        onValueChange = { pasteBody = it },
                        label = { Text(if (isRu) "Японский текст" else "Japanese text") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPasteDialog = false
                        viewModel.importClipboardText(pasteTitle, pasteBody, onOpenMedia)
                    },
                ) {
                    Text(if (isRu) "Открыть" else "Read")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text(if (isRu) "Отмена" else "Cancel")
                }
            },
        )
    }
}

@Composable
private fun LibraryItemCard(
    card: LibraryCardUi,
    isRu: Boolean,
    onClick: () -> Unit,
    onPreStudy: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val semantics = LocalTsumugiColors.current
    val item = card.item
    val cov = card.coverage
    val isAozora = item.id.startsWith("aozora_")
    val coverBitmap = remember(item.coverPath) {
        item.coverPath?.let { path ->
            runCatching { File(path).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) } }.getOrNull()
        }
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 52.dp, height = 74.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = item.titleJp, style = MaterialTheme.typography.titleMedium)
                            val sub = if (isRu) item.titleRu.ifBlank { item.titleEn } else item.titleEn
                            if (sub.isNotBlank() && sub != item.titleJp) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (item.author.isNotBlank()) {
                                Text(
                                    text = item.author,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (isAozora) {
                                HankoBadge(
                                    text = "青空",
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                            if (item.levelHint.isNotBlank()) {
                                HankoBadge(text = item.levelHint)
                            }
                            if (onDelete != null) {
                                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (item.chapterCount > 1) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Глав: ${item.chapterCount} · Текущая: ${item.currentChapterIndex + 1} (${(item.scrollPercent * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (cov.uniqueLexemes > 0) {
                val hasProgress = cov.knownUniqueLexemes > 0 || cov.iPlusOneSentenceCount > 0
                val estMins = (item.content.length / 220).coerceAtLeast(1)
                if (hasProgress) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { (cov.coveragePercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp),
                        color = semantics.knownMoss,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            hasProgress && isRu ->
                                "Понятно: ${cov.coveragePercent.roundToInt()}% · i+1: ${cov.iPlusOneSentenceCount}"
                            hasProgress ->
                                "Known: ${cov.coveragePercent.roundToInt()}% · i+1: ${cov.iPlusOneSentenceCount}"
                            isRu ->
                                "${cov.uniqueLexemes} уник. слов · ~$estMins мин"
                            else ->
                                "${cov.uniqueLexemes} unique words · ~$estMins min"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (onPreStudy != null) {
                        TextButton(
                            onClick = onPreStudy,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Icon(Icons.Outlined.School, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isRu) "Подготовка" else "Pre-study",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}
