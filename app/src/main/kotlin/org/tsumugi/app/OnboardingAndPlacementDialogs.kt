package org.tsumugi.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.tsumugi.core.designsystem.HankoBadge
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.nlp.PlacementTestEngine
import kotlin.random.Random

/**
 * 2-step Diagnostic Onboarding dialog (Daily Minutes -> Start Mode / Placement Test / Anki .apkg).
 */
@Composable
fun DiagnosticOnboardingDialog(
    isRu: Boolean,
    isImportingApkg: Boolean,
    onSaveProfile: (goal: String, dailyMinutes: Int) -> Unit,
    onStartFromZero: () -> Unit,
    onLaunchPlacementTest: () -> Unit,
    onImportAnkiApkg: () -> Unit,
    onSkipToLibrary: () -> Unit,
) {
    var step by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val selectedGoal = "jlpt"
    var selectedMinutes by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(20) }

    val budgets = remember(isRu) {
        listOf(
            Triple(10, if (isRu) "10 мин / день — спокойно" else "10 min / day — relaxed", if (isRu) "5 слов · 2 кандзи · лимит 60 повт." else "5 words · 2 kanji · 60 review cap"),
            Triple(20, if (isRu) "20 мин / день — оптимально" else "20 min / day — balanced", if (isRu) "10 слов · 3 кандзи · лимит 100 повт." else "10 words · 3 kanji · 100 review cap"),
            Triple(40, if (isRu) "40 мин / день — интенсивно" else "40 min / day — intensive", if (isRu) "15 слов · 5 кандзи · лимит 160 повт." else "15 words · 5 kanji · 160 review cap"),
        )
    }

    AlertDialog(
        onDismissRequest = { /* Explicit choice required via buttons so beginners aren't accidentally dropped into Library */ },
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = when (step) {
                        0 -> if (isRu) "1/2 · Сколько минут в день?" else "1/2 · Daily time budget?"
                        else -> if (isRu) "2/2 · С чего начнём?" else "2/2 · Where should we start?"
                    },
                    fontWeight = FontWeight.SemiBold,
                )
                LinearProgressIndicator(
                    progress = { (step + 1) / 2f },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (step) {
                    0 -> {
                        Text(
                            text = if (isRu) {
                                "Добро пожаловать в Tsumugi · 紡ぎ! Автоматически настроим суточную норму курса и мягкий потолок повторений против выгорания."
                            } else {
                                "Welcome to Tsumugi · 紡ぎ! We'll auto-tune your daily lesson drip and anti-burnout review cap."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        budgets.forEach { (mins, title, sub) ->
                            val active = selectedMinutes == mins
                            Card(
                                onClick = { selectedMinutes = mins },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                                border = tsumugiCardBorder(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (active) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = if (isRu) {
                                "Если уже учил японский, 3-минутный тест пропустит Кану и N5 и сразу откалибрует Граф знаний."
                            } else {
                                "Already know some Japanese? Take the 3-minute placement test to skip Kana/N5 and calibrate your Knowledge Graph."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = {
                                onSaveProfile(selectedGoal, selectedMinutes)
                                onStartFromZero()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                if (isRu) "Начать с нуля — Ворота Каны" else "Start from zero — Kana Gate",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onSaveProfile(selectedGoal, selectedMinutes)
                                onLaunchPlacementTest()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                if (isRu) "Пройти 3-мин Placement Test" else "Take 3-min Placement Test",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            enabled = !isImportingApkg,
                            onClick = {
                                onSaveProfile(selectedGoal, selectedMinutes)
                                onImportAnkiApkg()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (isImportingApkg) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                if (isRu) "Импортировать Anki (.apkg)" else "Import Anki Deck (.apkg)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(
                            onClick = {
                                onSaveProfile(selectedGoal, selectedMinutes)
                                onSkipToLibrary()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (isRu) "Сразу в Библиотеку →" else "Skip to Library →")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (step < 1) {
                Button(onClick = { step += 1 }) {
                    Text(if (isRu) "Далее" else "Next")
                }
            }
        },
        dismissButton = {
            if (step > 0) {
                TextButton(onClick = { step -= 1 }) {
                    Text(if (isRu) "Назад" else "Back")
                }
            }
        },
    )
}

/**
 * Interactive 3-minute diagnostic Placement Test modal powered by [PlacementTestEngine].
 */
@Composable
fun PlacementTestDialog(
    isRu: Boolean,
    isApplying: Boolean,
    onDismiss: () -> Unit,
    onApplyResult: (PlacementTestEngine.RecommendedStart, markBaselineKnown: Boolean) -> Unit,
) {
    val questions = PlacementTestEngine.questions
    var currentIndex by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var encodedAnswers by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val selectedById = remember(encodedAnswers) {
        mutableStateMapOf<String, Int>().apply {
            encodedAnswers.split(";").filter { it.contains("=") }.forEach { pair ->
                val (k, v) = pair.split("=", limit = 2)
                v.toIntOrNull()?.let { put(k, it) }
            }
        }
    }
    var markBaselineKnown by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }

    val finished = currentIndex >= questions.size
    val evaluation = remember(finished, encodedAnswers, selectedById.size) {
        if (finished) PlacementTestEngine.evaluate(selectedById.toMap()) else null
    }

    AlertDialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        title = {
            if (!finished) {
                val q = questions[currentIndex]
                val tierBadge = when (q.tier) {
                    PlacementTestEngine.PlacementTier.KANA -> if (isRu) "Кана" else "Kana"
                    PlacementTestEngine.PlacementTier.N5 -> "JLPT N5"
                    PlacementTestEngine.PlacementTier.N4 -> "JLPT N4"
                    PlacementTestEngine.PlacementTier.N3 -> "JLPT N3"
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isRu) "Placement Test · ${currentIndex + 1}/${questions.size}" else "Placement · ${currentIndex + 1}/${questions.size}",
                            fontWeight = FontWeight.SemiBold,
                        )
                        HankoBadge(text = tierBadge)
                    }
                    LinearProgressIndicator(
                        progress = { (currentIndex + 1).toFloat() / questions.size },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                    )
                }
            } else {
                Text(
                    text = if (isRu) "Результат диагностики" else "Placement Result",
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!finished) {
                    val q = questions[currentIndex]
                    // Deterministically shuffle options per question so the correct answer isn't always first.
                    val shuffledOptions = remember(q.id) {
                        q.options.mapIndexed { origIdx, label -> origIdx to label }
                            .shuffled(Random(q.id.hashCode()))
                    }

                    Text(
                        text = q.promptRu,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = q.promptJp,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                    shuffledOptions.forEach { (origIdx, label) ->
                        OutlinedButton(
                            onClick = {
                                selectedById[q.id] = origIdx
                                encodedAnswers = selectedById.entries.joinToString(";") { "${it.key}=${it.value}" }
                                currentIndex += 1
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = label,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            selectedById[q.id] = -1
                            encodedAnswers = selectedById.entries.joinToString(";") { "${it.key}=${it.value}" }
                            currentIndex += 1
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (isRu) "Не знаю / пропустить" else "I don't know / skip")
                    }
                } else if (evaluation != null) {
                    val rec = evaluation.recommendedStart
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        border = tsumugiCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = rec.titleRu,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = rec.subtitleRu,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                            )
                        }
                    }
                    Text(
                        text = "Кана ${evaluation.kanaCorrect}/3 · N5 ${evaluation.n5Correct}/3 · N4 ${evaluation.n4Correct}/3 · N3 ${evaluation.n3Correct}/3",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val baselineLevel = rec.baselineKnownJlptLevel
                    if (baselineLevel != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Checkbox(
                                checked = markBaselineKnown,
                                onCheckedChange = { markBaselineKnown = it },
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (baselineLevel == 5) {
                                    if (isRu) "Отметить базовые слова и кандзи JLPT N5 как «Знаю» в Графе знаний" else "Mark baseline JLPT N5 vocab & kanji as Known"
                                } else {
                                    if (isRu) "Отметить базовые слова и кандзи JLPT N5–N4 как «Знаю» в Графе знаний" else "Mark baseline JLPT N5–N4 vocab & kanji as Known"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (finished && evaluation != null) {
                Button(
                    enabled = !isApplying,
                    onClick = { onApplyResult(evaluation.recommendedStart, markBaselineKnown) },
                ) {
                    if (isApplying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(if (isRu) "Применить и начать" else "Apply & Start")
                }
            }
        },
        dismissButton = {
            if (!isApplying) {
                TextButton(onClick = onDismiss) {
                    Text(if (isRu) "Закрыть" else "Close")
                }
            }
        },
    )
}
