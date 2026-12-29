package org.tsumugi.feature.progress

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.knowledge.FsrsAnalyticsEngine
import org.tsumugi.core.knowledge.FsrsScheduler
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.KnowledgeStatus
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KnowledgeBrowserPanel(
    state: KnowledgeBrowserUiState,
    isRu: Boolean,
    onQueryChange: (String) -> Unit,
    onStatusFilterChange: (KnowledgeBrowserStatusFilter) -> Unit,
    onTypeFilterChange: (KnowledgeBrowserTypeFilter) -> Unit,
    onSpeak: (BrowserKnowledgeItem) -> Unit,
    onUpdateStatus: (BrowserKnowledgeItem, KnowledgeStatus) -> Unit,
    onResetProgress: (BrowserKnowledgeItem) -> Unit,
    onSaveEdits: (BrowserKnowledgeItem, String, String, String, String) -> Unit,
    onUnsuspendAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = LocalTsumugiColors.current
    var editingKey by remember { mutableStateOf<String?>(null) }
    val selectedItem = remember(editingKey, state.items) {
        editingKey?.let { key ->
            state.items.firstOrNull { "${it.knowledge.entityType.name}::${it.knowledge.entityId}" == key }
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            placeholder = {
                Text(
                    if (isRu) "Поиск по слову, чтению, переводу, заметке..."
                    else "Search word, reading, gloss, note...",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        // Status / Diagnostic Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val statusChips = listOf(
                KnowledgeBrowserStatusFilter.ALL to (if (isRu) "Все" else "All"),
                KnowledgeBrowserStatusFilter.LEARNING to (if (isRu) "Учатся" else "Learning"),
                KnowledgeBrowserStatusFilter.KNOWN to (if (isRu) "Известные" else "Known"),
                KnowledgeBrowserStatusFilter.MATURE to (if (isRu) "Зрелые" else "Mature"),
                KnowledgeBrowserStatusFilter.GHOSTS to (if (isRu) "Призраки" else "Ghosts"),
                KnowledgeBrowserStatusFilter.LEECHES to (if (isRu) "Трудные" else "Leeches"),
                KnowledgeBrowserStatusFilter.SUSPENDED to (if (isRu) "Чёрный список" else "Blacklist"),
            )
            statusChips.forEach { (filter, label) ->
                val count = state.statusCounts[filter] ?: 0
                val text = if (count > 0 || filter == KnowledgeBrowserStatusFilter.ALL) "$label ($count)" else label
                FilterChip(
                    selected = state.statusFilter == filter,
                    onClick = { onStatusFilterChange(filter) },
                    label = { Text(text, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                )
            }
        }

        // Entity Type Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val typeChips = listOf(
                KnowledgeBrowserTypeFilter.ALL to (if (isRu) "Все типы" else "All Types"),
                KnowledgeBrowserTypeFilter.LEXEME to (if (isRu) "Слова" else "Words"),
                KnowledgeBrowserTypeFilter.GRAMMAR to (if (isRu) "Грамматика" else "Grammar"),
                KnowledgeBrowserTypeFilter.KANJI to (if (isRu) "Кандзи" else "Kanji"),
            )
            typeChips.forEach { (filter, label) ->
                FilterChip(
                    selected = state.typeFilter == filter,
                    onClick = { onTypeFilterChange(filter) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                )
            }
        }

        // Results Summary + Bulk Blacklist Unblock
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isRu) "Найдено: ${state.items.size} из ${state.totalGraphCount}"
                else "Showing ${state.items.size} of ${state.totalGraphCount}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.statusFilter == KnowledgeBrowserStatusFilter.SUSPENDED && state.items.isNotEmpty()) {
                TextButton(
                    onClick = onUnsuspendAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(if (isRu) "Разблокировать все" else "Unblock All", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (state.items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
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
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (state.totalGraphCount == 0) {
                                if (isRu) "Граф знаний пока пуст" else "Knowledge Graph Empty"
                            } else {
                                if (isRu) "По фильтру ничего не найдено" else "No Matching Cards"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (state.totalGraphCount == 0) {
                                if (isRu) "Пройдите первый урок, добавьте слова из читалки или загрузите набор JLPT в «Учёба → Повтор»."
                                else "Complete a lesson, mine words while reading, or load a JLPT deck in Study → Review."
                            } else {
                                if (isRu) "Сбросьте поиск или переключите фильтр статуса/типа."
                                else "Clear your search query or switch the status/type filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (state.query.isNotEmpty() || state.statusFilter != KnowledgeBrowserStatusFilter.ALL || state.typeFilter != KnowledgeBrowserTypeFilter.ALL) {
                            OutlinedButton(
                                onClick = {
                                    onQueryChange("")
                                    onStatusFilterChange(KnowledgeBrowserStatusFilter.ALL)
                                    onTypeFilterChange(KnowledgeBrowserTypeFilter.ALL)
                                },
                            ) {
                                Text(if (isRu) "Сбросить фильтры" else "Reset Filters")
                            }
                        }
                    }
                }
            }
        } else {
            val nowMs = System.currentTimeMillis()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(
                    items = state.items,
                    key = { "${it.knowledge.entityType.name}::${it.knowledge.entityId}" },
                ) { item ->
                    BrowserKnowledgeRow(
                        item = item,
                        nowMs = nowMs,
                        isRu = isRu,
                        onSpeak = { onSpeak(item) },
                        onClick = { editingKey = "${item.knowledge.entityType.name}::${item.knowledge.entityId}" },
                    )
                }
            }
        }
    }

    if (selectedItem != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var glossRu by remember(selectedItem.knowledge.entityId, selectedItem.card?.glossRu) {
            mutableStateOf(selectedItem.card?.glossRu.orEmpty())
        }
        var glossEn by remember(selectedItem.knowledge.entityId, selectedItem.card?.glossEn) {
            mutableStateOf(selectedItem.card?.glossEn.orEmpty())
        }
        var sentenceJp by remember(selectedItem.knowledge.entityId, selectedItem.card?.sentenceJp) {
            mutableStateOf(selectedItem.card?.sentenceJp.orEmpty())
        }
        var mnemonic by remember(selectedItem.knowledge.entityId, selectedItem.note?.customMnemonic) {
            mutableStateOf(selectedItem.note?.customMnemonic.orEmpty())
        }

        ModalBottomSheet(
            onDismissRequest = { editingKey = null },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedItem.knowledge.expression,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        if (selectedItem.knowledge.reading.isNotBlank() && selectedItem.knowledge.reading != selectedItem.knowledge.expression) {
                            Text(
                                text = selectedItem.knowledge.reading,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onSpeak(selectedItem) }) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Speak")
                        }
                        IconButton(onClick = { editingKey = null }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close")
                        }
                    }
                }

                // FSRS Telemetry Summary
                val k = selectedItem.knowledge
                val nowMs = System.currentTimeMillis()
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val stabilityText = if (k.fsrs.stability > 0.0) {
                            String.format(Locale.US, "%.1f", k.fsrs.stability) + (if (isRu) " дн" else " d")
                        } else "—"
                        val diffText = if (k.fsrs.difficulty > 0.0) {
                            String.format(Locale.US, "%.1f/10", k.fsrs.difficulty)
                        } else "—"
                        val dueText = formatDueRelative(k.status, k.fsrs.dueEpochMs, nowMs, isRu)
                        Text(
                            text = if (isRu) {
                                "Статус: ${statusLabelRu(k)} · След. повтор: $dueText"
                            } else {
                                "Status: ${k.status.name} · Next due: $dueText"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (isRu) {
                                "Стабильность: $stabilityText · Сложность: $diffText · Повторов: ${k.fsrs.reps} · Срывов: ${k.fsrs.lapses}" +
                                    if (k.ghostLevel > 0) " · Призрак ×${k.ghostLevel}" else ""
                            } else {
                                "Stability: $stabilityText · Difficulty: $diffText · Reps: ${k.fsrs.reps} · Lapses: ${k.fsrs.lapses}" +
                                    if (k.ghostLevel > 0) " · Призрак ×${k.ghostLevel}" else ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Quick Status & Lifecycle Controls
                Text(
                    text = if (isRu) "Управление статусом FSRS" else "FSRS Status Controls",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onUpdateStatus(selectedItem, KnowledgeStatus.LEARNING) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (isRu) "В повторы" else "Queue FSRS", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onUpdateStatus(selectedItem, KnowledgeStatus.KNOWN) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (isRu) "Известно ✓" else "Mark Known", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onResetProgress(selectedItem) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (isRu) "Сбросить FSRS" else "Reset FSRS", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (k.status == KnowledgeStatus.SUSPENDED) {
                        Button(
                            onClick = { onUpdateStatus(selectedItem, KnowledgeStatus.LEARNING) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (isRu) "Разблокировать" else "Unblock", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onUpdateStatus(selectedItem, KnowledgeStatus.SUSPENDED) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (isRu) "Исключить" else "Blacklist", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                HorizontalDivider()

                // Editable Card Content & Personal Mnemonic
                Text(
                    text = if (isRu) "Редактор карточки и заметки" else "Card & Mnemonic Editor",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedTextField(
                    value = glossRu,
                    onValueChange = { glossRu = it },
                    label = { Text(if (isRu) "Перевод (RU)" else "Russian Gloss") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = glossEn,
                    onValueChange = { glossEn = it },
                    label = { Text(if (isRu) "Перевод (EN)" else "English Gloss") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = sentenceJp,
                    onValueChange = { sentenceJp = it },
                    label = { Text(if (isRu) "Пример предложения (JP)" else "Example Sentence (JP)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = mnemonic,
                    onValueChange = { mnemonic = it },
                    label = { Text(if (isRu) "Личная мнемоника / заметка" else "Personal Mnemonic / Note") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        onSaveEdits(selectedItem, glossRu, glossEn, sentenceJp, mnemonic)
                        editingKey = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isRu) "Сохранить изменения" else "Save Changes")
                }
            }
        }
    }
}

@Composable
private fun BrowserKnowledgeRow(
    item: BrowserKnowledgeItem,
    nowMs: Long,
    isRu: Boolean,
    onSpeak: () -> Unit,
    onClick: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    val k = item.knowledge
    val isMature = k.status == KnowledgeStatus.KNOWN && k.fsrs.stability >= FsrsAnalyticsEngine.MATURE_STABILITY_DAYS
    val isLeech = k.status != KnowledgeStatus.SUSPENDED && k.fsrs.lapses >= FsrsAnalyticsEngine.LEECH_LAPSES_THRESHOLD

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = k.expression,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (k.reading.isNotBlank() && k.reading != k.expression) {
                        Text(
                            text = k.reading,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onSpeak,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = "Speak",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Status & Diagnostic Badges Row
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val typeText = when (k.entityType) {
                    EntityType.GRAMMAR -> if (isRu) "Грамматика" else "Grammar"
                    EntityType.KANJI_WRITE, EntityType.KANJI_READ -> if (isRu) "Кандзи" else "Kanji"
                    EntityType.LEXEME -> if (isRu) "Слово" else "Word"
                    EntityType.KANA -> if (isRu) "Кана" else "Kana"
                }
                HankoBadge(text = typeText)

                val (statusText, statusBg, statusFg) = when {
                    k.status == KnowledgeStatus.SUSPENDED -> Triple(
                        if (isRu) "Исключено" else "Blocked",
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer,
                    )
                    isMature -> Triple(
                        if (isRu) "Зрелое ✓" else "Mature ✓",
                        semantics.knownMoss.copy(alpha = 0.18f),
                        semantics.knownMoss,
                    )
                    k.status == KnowledgeStatus.KNOWN -> Triple(
                        if (isRu) "Известно" else "Known",
                        semantics.knownMoss.copy(alpha = 0.14f),
                        semantics.knownMoss,
                    )
                    else -> Triple(
                        if (isRu) "Учу" else "Learning",
                        semantics.learningIndigo.copy(alpha = 0.18f),
                        semantics.learningIndigo,
                    )
                }
                HankoBadge(text = statusText, containerColor = statusBg, contentColor = statusFg)

                if (k.ghostLevel > 0 && k.status != KnowledgeStatus.SUSPENDED) {
                    HankoBadge(
                        text = "Призрак ×${k.ghostLevel}",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                if (isLeech) {
                    HankoBadge(
                        text = if (isRu) "Трудное (${k.fsrs.lapses})" else "Leech (${k.fsrs.lapses})",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }

            val gloss = if (isRu) {
                item.card?.glossRu?.ifBlank { item.card.glossEn }.orEmpty()
            } else {
                item.card?.glossEn?.ifBlank { item.card.glossRu }.orEmpty()
            }
            if (gloss.isNotBlank()) {
                Text(
                    text = gloss,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val mnemonicText = item.note?.customMnemonic.orEmpty()
            if (mnemonicText.isNotBlank()) {
                Text(
                    text = "Мнемоника: $mnemonicText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val stabilityStr = if (k.fsrs.stability > 0.0) {
                "S: ${String.format(Locale.US, "%.1f", k.fsrs.stability)}${if (isRu) "д" else "d"}"
            } else {
                if (isRu) "Новая" else "New"
            }
            val dueStr = formatDueRelative(k.status, k.fsrs.dueEpochMs, nowMs, isRu)
            Text(
                text = if (isRu) {
                    "$stabilityStr · Повт: ${k.fsrs.reps} · Срыв: ${k.fsrs.lapses} · $dueStr"
                } else {
                    "$stabilityStr · Reps: ${k.fsrs.reps} · Lapses: ${k.fsrs.lapses} · $dueStr"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun statusLabelRu(k: org.tsumugi.core.model.UserKnowledge): String = when (k.status) {
    KnowledgeStatus.KNOWN -> if (k.fsrs.stability >= FsrsAnalyticsEngine.MATURE_STABILITY_DAYS) "Зрелое" else "Известно"
    KnowledgeStatus.LEARNING -> "Изучается"
    KnowledgeStatus.SUSPENDED -> "В чёрном списке"
    KnowledgeStatus.IGNORED -> "Игнорируется"
    KnowledgeStatus.NEW -> "Новое"
}

private fun formatDueRelative(status: KnowledgeStatus, dueEpochMs: Long, nowMs: Long, isRu: Boolean): String {
    if (status == KnowledgeStatus.SUSPENDED) return if (isRu) "приостановлено" else "suspended"
    if (dueEpochMs <= 0L) return if (isRu) "вне очереди" else "unscheduled"
    val diff = dueEpochMs - nowMs
    if (diff <= 0L) return if (isRu) "готово сейчас" else "due now"
    val compact = FsrsScheduler.formatIntervalCompact(diff, russian = isRu)
    return if (isRu) "через $compact" else "in $compact"
}
