package org.tsumugi.feature.drills

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.nlp.TextbookScheduleCatalog

// ==================== 1. SHIRITORI CAT (Renshuu Style) ====================

@Composable
fun ShiritoriGamePanel(
    state: ShiritoriUiState,
    viewModel: ArcadeAndExamViewModel,
) {
    LaunchedEffect(Unit) {
        if (state.turns.isEmpty()) {
            viewModel.startNewShiritori(state.minJlpt)
        }
    }
    val semantics = LocalTsumugiColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(4 to "N5–N4", 3 to "N5–N3", 0 to "255k").forEach { (lvl, lbl) ->
                    FilterChip(
                        selected = state.minJlpt == lvl,
                        onClick = { viewModel.startNewShiritori(lvl) },
                        label = { Text(lbl) },
                    )
                }
            }
            HankoBadge(text = "Цепочка: ${state.chainCount}")
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Сиритори · しりとり",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!state.isGameOver) {
                        HankoBadge(
                            text = "Слово на 「${state.requiredStart}」",
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }

                // Chat log of recent turns
                state.turns.takeLast(6).forEach { turn ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (turn.isBot) Arrangement.Start else Arrangement.End,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (turn.isBot) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                                .clickable { viewModel.audioEngine.speak(turn.expression, turn.reading) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = (if (turn.isBot) "Бот: " else "Вы: ") + "${turn.expression}（${turn.reading}）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (turn.meaning.isNotBlank()) {
                                    Text(
                                        text = turn.meaning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                state.statusText?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.isGameOver) MaterialTheme.colorScheme.error else semantics.knownMoss,
                    )
                }

                state.hintText?.let { hint ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Подсказка: $hint",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                if (!state.isGameOver) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = state.inputText,
                            onValueChange = viewModel::onShiritoriInput,
                            singleLine = true,
                            label = { Text("На 「${state.requiredStart}」 (Romaji → ひらがな)") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { viewModel.submitShiritoriMove() }),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::submitShiritoriMove) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Отправить")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = viewModel::requestShiritoriHint,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Подсказка")
                        }
                        OutlinedButton(
                            onClick = { viewModel.startNewShiritori() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Заново")
                        }
                    }
                } else {
                    Button(
                        onClick = { viewModel.startNewShiritori() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Сыграть ещё партию")
                    }
                }
            }
        }
    }
}

// ==================== 2. J-CROSSWORDS (Renshuu Style) ====================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrosswordGamePanel(
    state: CrosswordUiState,
    viewModel: ArcadeAndExamViewModel,
) {
    LaunchedEffect(Unit) {
        if (state.puzzle == null && !state.isLoading) {
            viewModel.generateCrossword(state.levelFilter)
        }
    }
    val semantics = LocalTsumugiColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Мои FSRS", 5 to "N5", 4 to "N4", 3 to "N3").forEach { (lvl, lbl) ->
                    FilterChip(
                        selected = state.levelFilter == lvl,
                        onClick = { viewModel.generateCrossword(lvl) },
                        label = { Text(lbl) },
                    )
                }
            }
            IconButton(onClick = { viewModel.generateCrossword() }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Новый кроссворд")
            }
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        val puzzle = state.puzzle
        if (puzzle == null) {
            Text(state.statusText ?: "Нажмите обновление для генерации кроссворда.")
            return
        }

        state.statusText?.let { msg ->
            Surface(
                color = semantics.knownMoss.copy(alpha = 0.18f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.titleSmall,
                    color = semantics.knownMoss,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // Interactive Hiragana Grid
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (r in 0 until puzzle.rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    ) {
                        for (c in 0 until puzzle.cols) {
                            val target = puzzle.solutionGrid[r][c]
                            val coord = r to c
                            val isSelected = state.selectedCell == coord
                            val placedChar = state.userCells[coord]
                            val num = puzzle.startNumbers[coord]
                            val isRight = placedChar != null && placedChar == target

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        when {
                                            target == null -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.25f)
                                            state.isSolved -> semantics.knownMoss.copy(alpha = 0.22f)
                                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                                            isRight -> semantics.knownMoss.copy(alpha = 0.14f)
                                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    )
                                    .then(
                                        if (target != null) {
                                            Modifier
                                                .border(
                                                    width = if (isSelected) 2.dp else 1.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                    shape = RoundedCornerShape(6.dp),
                                                )
                                                .clickable { viewModel.selectCrosswordCell(r, c) }
                                        } else Modifier
                                    ),
                            ) {
                                if (num != null) {
                                    Text(
                                        text = num.toString(),
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.align(Alignment.TopStart).padding(start = 3.dp, top = 1.dp),
                                    )
                                }
                                if (placedChar != null) {
                                    Text(
                                        text = placedChar.toString(),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (placedChar == target) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.align(Alignment.Center),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Hiragana Tile Bank (no Japanese keyboard needed!)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Плитки хираганы (нажмите для вставки):", style = MaterialTheme.typography.labelMedium)
                    Row {
                        IconButton(onClick = viewModel::revealSelectedCrosswordCell, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Outlined.Lightbulb, contentDescription = "Открыть", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = viewModel::clearSelectedCrosswordCell, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Outlined.Backspace, contentDescription = "Стереть", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    puzzle.tileBank.distinct().forEach { ch ->
                        Surface(
                            onClick = { viewModel.placeCrosswordTile(ch) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                text = ch.toString(),
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        // Clues Across & Down
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (puzzle.cluesAcross.isNotEmpty()) {
                    Text("По горизонтали →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    puzzle.cluesAcross.forEach { w ->
                        Text(
                            text = "${w.number}. ${w.clueRu} (${w.reading.length} зн.)" + if (state.isSolved) " — ${w.expression}" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (puzzle.cluesDown.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("По вертикали ↓", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    puzzle.cluesDown.forEach { w ->
                        Text(
                            text = "${w.number}. ${w.clueRu} (${w.reading.length} зн.)" + if (state.isSolved) " — ${w.expression}" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

// ==================== 3. JLPT MOCK EXAM SIMULATOR (Todaii Style) ====================

@Composable
fun JlptMockExamPanel(
    state: JlptExamUiState,
    viewModel: ArcadeAndExamViewModel,
) {
    val semantics = LocalTsumugiColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!state.isActive) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Пробный экзамен JLPT N5 / N4 · 日本語能力試験", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Честный экзаменационный формат с таймером (18 мин), 4 секциями (Лексика/Кандзи · Грамматика · Чтение 読解 · Студийное аудирование 聴解) и шкалой 0–180 баллов.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        listOf(5 to "JLPT N5", 4 to "JLPT N4").forEach { (lvl, label) ->
                            Button(
                                onClick = { viewModel.startJlptMockExam(lvl) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(label, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
            return
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        if (state.isFinished) {
            // JLPT Score Certificate (0..180)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (state.passed) semantics.knownMoss.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                ),
                border = BorderStroke(1.5.dp, if (state.passed) semantics.knownMoss else MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (state.passed) "合格 · СДАНО (JLPT N${state.selectedLevel})" else "不合格 · НУЖНА ПРАКТИКА (N${state.selectedLevel})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (state.passed) semantics.knownMoss else MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = "${state.totalScore180} / 180",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Лексика: ${state.vocabScore}/45 · Грамматика: ${state.grammarScore}/45\nЧтение (読解): ${state.readingScore}/45 · Слух: ${state.listeningScore}/45",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = viewModel::exitJlptExam) {
                        Text("Новый экзамен")
                    }
                }
            }

            state.banner?.let { Text(it, color = semantics.knownMoss, style = MaterialTheme.typography.labelMedium) }

            Text("Разбор всех ответов:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            state.questions.forEach { q ->
                val chosen = state.answers[q.index]
                val ok = chosen == q.correctIndex
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, if (ok) semantics.knownMoss else MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${if (ok) "✓" else "✕"} ${q.index + 1}. ${q.promptJp}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (ok) semantics.knownMoss else MaterialTheme.colorScheme.error,
                        )
                        Text(text = q.explanationRu, style = MaterialTheme.typography.bodySmall)
                        q.mineLexeme?.let { lex ->
                            if (!ok) {
                                TextButton(onClick = { viewModel.mineExamLexeme(lex) }) {
                                    Text("+ В FSRS (${lex.expression})")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            return
        }

        // Active Exam Question Screen
        val q = state.questions.getOrNull(state.currentIndex) ?: return
        val min = state.remainingSeconds / 60
        val sec = state.remainingSeconds % 60
        val secLabel = when (q.section) {
            JlptSection.VOCAB -> "Секция 1 · Лексика и Кандзи"
            JlptSection.GRAMMAR -> "Секция 2 · Грамматика"
            JlptSection.READING -> "Секция 3 · Чтение (読解)"
            JlptSection.LISTENING -> "Секция 4 · Аудирование"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HankoBadge(text = "N${state.selectedLevel} · ${state.currentIndex + 1}/${state.questions.size}")
            Text(
                text = String.format("⏱ %02d:%02d", min, sec),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        LinearProgressIndicator(
            progress = { (state.currentIndex + 1f) / state.questions.size.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
        )

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(secLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                q.passageJp?.let { passage ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = passage,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 22.sp,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
                Text(q.promptJp, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(q.subPromptRu, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                q.audioText?.let {
                    Button(
                        onClick = { viewModel.playExamRecording(q) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Прослушать запись")
                    }
                }
            }
        }

        val chosen = state.answers[q.index]
        q.options.forEachIndexed { idx, opt ->
            val picked = chosen == idx
            OutlinedButton(
                onClick = { viewModel.selectJlptOption(idx) },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (picked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                ),
                border = BorderStroke(
                    width = if (picked) 2.dp else 1.dp,
                    color = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "${idx + 1}. $opt",
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    textAlign = TextAlign.Start,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                enabled = state.currentIndex > 0,
                onClick = { viewModel.moveJlptQuestion(-1) },
                modifier = Modifier.weight(1f),
            ) {
                Text("← Назад")
            }
            if (state.currentIndex < state.questions.lastIndex) {
                Button(
                    onClick = { viewModel.moveJlptQuestion(1) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Далее →")
                }
            } else {
                Button(
                    onClick = viewModel::finishJlptExam,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Завершить и оценить")
                }
            }
        }
    }
}

// ==================== 4. TEXTBOOK SCHEDULES (Genki / Minna / Tobira) ====================

@Composable
fun TextbookSchedulesSection(
    activeSchedules: Map<String, org.tsumugi.core.model.StudySchedule>,
    banner: String?,
    onSubscribe: (TextbookScheduleCatalog.SchedulePreset) -> Unit,
    onUnlockChapter: (TextbookScheduleCatalog.SchedulePreset, TextbookScheduleCatalog.ChapterPack) -> Unit = { _, _ -> },
    onDismissBanner: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Неофициальные треки совместимости по лексике и грамматике (не аффилировано с The Japan Times, 3A Corporation или Kuroshio Publishers).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        banner?.let { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth().clickable { onDismissBanner() },
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        TextbookScheduleCatalog.presets.forEach { preset ->
            val saved = activeSchedules[preset.id]
            var showChapters by remember(preset.id) { mutableStateOf(false) }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = preset.titleRu,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        HankoBadge(text = preset.levelHint)
                    }
                    Text(
                        text = preset.subtitleRu,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (preset.chapters.isNotEmpty()) {
                        val kanjiTotal = remember(preset.id) {
                            preset.chapters.flatMap { it.kanjiChars }.distinct().size
                        }
                        val grammarTotal = remember(preset.id) {
                            preset.chapters.flatMap { it.grammarIds }.distinct().size
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showChapters = !showChapters },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${preset.chapters.size} глав · ${preset.seedWords.size} слов · $kanjiTotal кандзи · $grammarTotal правил",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = if (showChapters) "Скрыть ▲" else "Выбрать главу ▼",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (showChapters) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    preset.chapters.forEach { ch ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onUnlockChapter(preset, ch) }
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = ch.titleRu,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = "${ch.words.size} сл. · ${ch.kanjiChars.size} кандзи · ${ch.grammarIds.size} пр.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(
                                                text = "+ В конвейер",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (saved != null) {
                                "Активен · добавлено ${saved.completedCount}/${preset.seedWords.size} слов"
                            } else {
                                "Лимит защиты от перегруза: ${preset.defaultDailyLimit}/день"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Button(onClick = { onSubscribe(preset) }) {
                            Text(if (saved != null) "+ Порция в FSRS" else "Подключить трек")
                        }
                    }
                }
            }
        }
    }
}
