package org.tsumugi.feature.dictionary

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.tsumugi.core.designsystem.HandwritingSearchPad
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.PitchAccentDiagram
import org.tsumugi.core.designsystem.WabiSectionHeader
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.model.KnowledgeStatus
import java.util.Locale

@Composable
fun DictionaryScreen(
    onOpenKanjiPractice: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: DictionaryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    val semantics = LocalTsumugiColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        WabiSectionHeader(
            title = if (isRu) "Словарь · 辞書" else "Dictionary · 辞書",
            subtitle = if (isRu) "255k+ JMdict (EN+RU) · Питч-акцент · Рукописный поиск" else "255k+ JMdict (EN+RU) · Pitch Accent · Handwriting Search",
        )
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                Row {
                    IconButton(onClick = viewModel::toggleHandwritingPad) {
                        Icon(
                            Icons.Outlined.Draw,
                            contentDescription = "Handwriting Kanji Search",
                            tint = if (state.showHandwritingPad) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "Clear")
                        }
                    }
                }
            },
            placeholder = {
                Text(
                    if (isRu) "漢字, かな, taberu, кошка, 食べさせた..."
                    else "漢字, かな, taberu, cat, 食べさせた..."
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        // Inline Offline Handwriting Recognition Pad (powered by KanjiVG vectors!)
        if (state.showHandwritingPad) {
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = tsumugiCardBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isRu) "Нарисуйте кандзи (${state.drawnStrokes.size}画)" else "Draw Kanji (${state.drawnStrokes.size} strokes)",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Row {
                            IconButton(onClick = { viewModel.undoHandwritingStroke() }) {
                                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo stroke")
                            }
                            TextButton(onClick = viewModel::clearHandwriting) {
                                Text(if (isRu) "Очистить" else "Clear")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HandwritingSearchPad(
                            strokes = state.drawnStrokes,
                            onStrokeAdded = viewModel::onHandwritingStrokeAdded,
                            modifier = Modifier.width(156.dp),
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isRu) "Кандидаты:" else "Candidates:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            if (state.handwritingMatches.isEmpty()) {
                                Text(
                                    text = if (isRu) "Проведите черты слева" else "Draw strokes on the left",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                val rows = state.handwritingMatches.take(9).chunked(3)
                                rows.forEach { chunk ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        chunk.forEach { m ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                shape = MaterialTheme.shapes.small,
                                                modifier = Modifier
                                                    .padding(vertical = 3.dp)
                                                    .clickable { viewModel.appendCharacterToQuery(m.literal) },
                                            ) {
                                                Text(
                                                    text = m.literal,
                                                    fontSize = 24.sp,
                                                    fontFamily = FontFamily.Serif,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                )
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

        Spacer(modifier = Modifier.height(8.dp))

        if (state.query.isBlank() && !state.showHandwritingPad) {
            Text(
                text = if (isRu) "Поиск кандзи по числу черт:" else "Browse Kanji by Stroke Count:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items((1..20).toList()) { count ->
                    FilterChip(
                        selected = state.strokeFilter == count,
                        onClick = { viewModel.selectStrokeFilter(count) },
                        label = { Text("${count}画") },
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (state.strokeFilterKanji.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.strokeFilterKanji, key = { it.literal }) { k ->
                        Card(
                            onClick = { viewModel.onQueryChange(k.literal) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = tsumugiCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(text = k.literal, fontSize = 30.sp, fontFamily = FontFamily.Serif)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        val m = if (isRu && k.meaningsRu.isNotBlank()) k.meaningsRu else k.meaningsEn
                                        Text(
                                            text = m.take(42),
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = (k.onyomi + k.kunyomi).take(4).joinToString(" · "),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                TextButton(onClick = { onOpenKanjiPractice(k.literal) }) {
                                    Text(if (isRu) "Пропись" else "Write")
                                }
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = if (isRu) {
                        "Поддерживает спряжения глаголов (食べさせられなかった, 飲んじゃった), ромадзи (tsumugi), русский и английский поиск, а также рисование кандзи кнопкой кисти справа."
                    } else {
                        "Supports chained Japanese deinflections (食べさせられなかった, 飲んじゃった), Romaji (tsumugi), EN/RU full-text search, and offline handwriting search via the brush icon above."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return
        }

        if (state.kanjiCards.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(state.kanjiCards, key = { it.literal }) { k ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.clickable { onOpenKanjiPractice(k.literal) },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(text = "${k.literal} (${k.strokes}画)", style = MaterialTheme.typography.titleMedium)
                            val meaning = if (isRu && k.meaningsRu.isNotBlank()) k.meaningsRu else k.meaningsEn
                            Text(
                                text = meaning.take(28),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.hits.isEmpty() && state.kanjiCards.isEmpty() && state.query.isNotBlank()) {
                item(key = "dict_empty") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (isRu) "Ничего не найдено по запросу «${state.query}»" else "No results for \"${state.query}\"",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (isRu) {
                                    "Попробуйте ввести слово в словарной форме, каной, ромадзи или нарисовать кандзи кистью выше."
                                } else {
                                    "Try dictionary form, kana, romaji, or handwriting search above."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(
                items = state.hits,
                key = { "${it.lexeme.knowledgeKey}_${it.lexeme.sourceDict}_${it.lexeme.id}" },
            ) { hit ->
                val lex = hit.lexeme
                val status = state.statusMap[lex.knowledgeKey] ?: KnowledgeStatus.NEW
                val conjTable = androidx.compose.runtime.remember(lex.expression, lex.reading, lex.pos) {
                    org.tsumugi.core.nlp.JapaneseConjugator.buildCompactTable(lex.expression, lex.reading, lex.pos)
                }
                val transMatch = androidx.compose.runtime.remember(lex.expression, lex.reading) {
                    org.tsumugi.core.nlp.TransitivityPairsCatalog.findMatch(lex.expression, lex.reading)
                }
                val posTrans = androidx.compose.runtime.remember(lex.pos) {
                    org.tsumugi.core.nlp.TransitivityPairsCatalog.detectPosTransitivity(lex.pos)
                }
                val wordKanji = androidx.compose.runtime.remember(lex.expression) {
                    org.tsumugi.core.nlp.KanaUtils.extractUniqueKanji(lex.expression)
                }
                var showConjugations by androidx.compose.runtime.remember(lex.knowledgeKey) {
                    androidx.compose.runtime.mutableStateOf(false)
                }
                val freqBadge = when (lex.freqRank) {
                    in 1..1000 -> "★★★ Top 1k"
                    in 1001..3000 -> "★★ Top 3k"
                    in 3001..10000 -> "★ Top 10k"
                    else -> null
                }
                val pitchHeadColor = org.tsumugi.core.designsystem.pitchAccentTintColor(
                    reading = lex.reading,
                    pitchPattern = lex.pitchPattern,
                    enabled = state.pitchColorEnabled,
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = tsumugiCardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lex.expression,
                                    style = MaterialTheme.typography.headlineMedium,
                                    maxLines = 2,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    color = if (pitchHeadColor != androidx.compose.ui.graphics.Color.Unspecified) {
                                        pitchHeadColor
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                IconButton(
                                    onClick = { viewModel.audioEngine.speak(lex.expression, lex.reading) },
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.VolumeUp,
                                        contentDescription = "Speak",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            HankoBadge(
                                text = "${lex.sourceDict}${if (lex.jlpt > 0) " · N${lex.jlpt}" else ""}",
                                containerColor = when (status) {
                                    KnowledgeStatus.KNOWN -> semantics.knownMoss.copy(alpha = 0.16f)
                                    KnowledgeStatus.LEARNING -> semantics.learningIndigo.copy(alpha = 0.16f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        // Quiet single-line metadata strip: frequency tier · 自動詞/他動詞 tag
                        val transTag = when {
                            transMatch != null -> if (transMatch.isTransitive) "他動 (を)" else "自動詞"
                            posTrans == org.tsumugi.core.nlp.TransitivityPairsCatalog.PosTransitivity.TRANSITIVE -> "他動 (を)"
                            posTrans == org.tsumugi.core.nlp.TransitivityPairsCatalog.PosTransitivity.INTRANSITIVE -> "自動詞"
                            posTrans == org.tsumugi.core.nlp.TransitivityPairsCatalog.PosTransitivity.BOTH -> "自/他動"
                            else -> null
                        }
                        val quietMeta = listOfNotNull(freqBadge, transTag).joinToString(" · ")
                        if (quietMeta.isNotEmpty()) {
                            Text(
                                text = quietMeta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }

                        if (hit.deinflectionReasons.isNotEmpty()) {
                            Text(
                                text = "← ${hit.deinflectionReasons.joinToString(" · ")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        PitchAccentDiagram(
                            reading = lex.reading,
                            pitchPattern = lex.pitchPattern,
                            showPitchColor = state.pitchColorEnabled,
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (isRu && lex.glossRu.isNotBlank()) {
                            val formatted = remember(lex.expression, lex.reading, lex.glossRu) {
                                org.tsumugi.core.dictionary.WarodaiGlossFormatter.format(lex.expression, lex.reading, lex.glossRu)
                            }
                            if (!formatted.modernHint.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Совр.: ${formatted.modernHint}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            if (formatted.senses.size >= 3) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    formatted.senses.forEachIndexed { idx, sense ->
                                        val tagPrefix = if (sense.tags.isNotEmpty()) {
                                            "[${sense.tags.joinToString(", ")}] "
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "${idx + 1}. $tagPrefix${sense.text}",
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                }
                            } else {
                                Text(text = lex.glossRu, style = MaterialTheme.typography.bodyLarge)
                            }
                            if (lex.glossEn.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = lex.glossEn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            Text(text = lex.glossEn.ifBlank { lex.glossRu }, style = MaterialTheme.typography.bodyLarge)
                        }

                        // Curated 自動詞 ↔ 他動詞 partner card (1-tap jump to partner!)
                        if (transMatch != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val partnerRole = if (transMatch.isTransitive) {
                                if (isRu) "Пара · 自動 (что-то само · が)" else "Pair · Intransitive (が)"
                            } else {
                                if (isRu) "Пара · 他動 (кто-то делает · を)" else "Pair · Transitive (を)"
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.onQueryChange(transMatch.partnerKanji) },
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "$partnerRole → ${transMatch.partnerKanji}（${transMatch.partnerReading}）· ${transMatch.partnerMeaningRu}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "${transMatch.selfPhraseJp}  ↔  ${transMatch.partnerPhraseJp}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        // Clickable kanji breakdown chips right on the word card
                        if (wordKanji.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isRu) "Кандзи:" else "Kanji:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                wordKanji.take(6).forEach { kChar ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.clickable { onOpenKanjiPractice(kChar) },
                                    ) {
                                        Text(
                                            text = kChar,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = FontFamily.Serif,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Collapsible Verb / Adjective Conjugator Accordion (with 1-tap audio!)
                        if (conjTable.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = { showConjugations = !showConjugations },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = if (showConjugations) {
                                        if (isRu) "Формы спряжения ▴" else "Conjugations ▴"
                                    } else {
                                        if (isRu) "Формы спряжения ▾" else "Conjugations ▾"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            if (showConjugations) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        conjTable.forEach { (form, res) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { viewModel.audioEngine.speak(res.kanjiForm, res.readingForm) }
                                                    .padding(vertical = 3.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = if (isRu) form.labelRu else form.labelEn,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    modifier = Modifier.weight(0.44f),
                                                )
                                                Row(
                                                    modifier = Modifier.weight(0.56f),
                                                    horizontalArrangement = Arrangement.End,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = "${res.kanjiForm} (${res.readingForm})",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 2,
                                                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                                        modifier = Modifier.weight(1f, fill = false),
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Icon(
                                                        Icons.AutoMirrored.Outlined.VolumeUp,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(15.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Live Personally-Ranked i+1 Tatoeba Bilingual Examples
                        val examples = state.examplesByExpression[lex.knowledgeKey].orEmpty()
                        if (examples.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            examples.take(3).forEach { ranked ->
                                val ex = ranked.sentence
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp)
                                        .clickable { viewModel.audioEngine.speak(ex.jp) },
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = ex.jp,
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (ranked.isIdealIPlusOne) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                HankoBadge(
                                                    text = "i+1 ★",
                                                    containerColor = semantics.knownMoss.copy(alpha = 0.18f),
                                                    contentColor = semantics.knownMoss,
                                                )
                                            }
                                        }
                                        val tr = if (isRu) ex.ru.ifBlank { ex.en } else ex.en.ifBlank { ex.ru }
                                        if (tr.isNotBlank()) {
                                            Text(
                                                text = tr,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (ex.id > 0L) {
                                            val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                                            Text(
                                                text = "Tatoeba #${ex.id} · CC BY 2.0 FR ↗",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .clickable {
                                                        runCatching {
                                                            uriHandler.openUri("https://tatoeba.org/sentences/show/${ex.id}")
                                                        }
                                                    },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.mineToFsrs(lex, examples.firstOrNull()?.sentence?.jp.orEmpty())
                                },
                            ) {
                                Text(
                                    if (status == KnowledgeStatus.LEARNING) {
                                        if (isRu) "✓ В карточках" else "✓ In Deck"
                                    } else {
                                        if (isRu) "+ В FSRS" else "+ FSRS"
                                    }
                                )
                            }
                            val examplesLoaded = lex.knowledgeKey in state.examplesByExpression
                            if (!examplesLoaded) {
                                TextButton(onClick = { viewModel.loadExamplesFor(lex) }) {
                                    Text(if (isRu) "Примеры i+1" else "Examples")
                                }
                            } else if (examples.isEmpty()) {
                                TextButton(onClick = {}, enabled = false) {
                                    Text(if (isRu) "Нет примеров" else "No examples")
                                }
                            }
                            TextButton(onClick = { viewModel.toggleKnown(lex) }) {
                                Text(
                                    if (status == KnowledgeStatus.KNOWN) {
                                        if (isRu) "✓ Известно" else "✓ Known"
                                    } else {
                                        if (isRu) "Знаю" else "Known"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
