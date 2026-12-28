package org.tsumugi.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.tsumugi.core.audio.TsumugiAudioEngine
import org.tsumugi.core.designsystem.TsumugiTheme
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.AppThemeMode
import org.tsumugi.core.model.Lexeme
import javax.inject.Inject

/**
 * Native Android ACTION_PROCESS_TEXT quick Japanese dictionary card.
 * Replaces the legacy SYSTEM_ALERT_WINDOW overlay with zero special permissions
 * and full Android 14-16 compatibility.
 */
@AndroidEntryPoint
class ProcessTextLookupActivity : ComponentActivity() {

    @Inject lateinit var dictRepo: CoreDictionaryRepository
    @Inject lateinit var knowledgeRepo: KnowledgeGraphRepository
    @Inject lateinit var prefsRepo: UserPreferencesRepository
    @Inject lateinit var audioEngine: TsumugiAudioEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rawSelected = intent
            ?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            ?.toString()
            ?.trim()
            .orEmpty()

        if (rawSelected.isBlank()) {
            finish()
            return
        }

        window.setBackgroundDrawableResource(android.R.color.transparent)
        setContent {
            var themeMode by remember { mutableStateOf<AppThemeMode?>(null) }
            var isLoading by remember { mutableStateOf(true) }
            var hits by remember { mutableStateOf<List<Lexeme>>(emptyList()) }
            var minedKeysList by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
            val minedKeys = remember(minedKeysList) { minedKeysList.toSet() }
            val scope = rememberCoroutineScope()

            LaunchedEffect(rawSelected) {
                val prefs = runCatching { prefsRepo.preferences.first() }.getOrNull()
                themeMode = prefs?.themeMode ?: AppThemeMode.WASHI_LIGHT
                val (loadedHits, existingLearning) = withContext(Dispatchers.IO) {
                    dictRepo.ensureInitialized()
                    val found = dictRepo.search(rawSelected.take(40), limit = 6).map { it.lexeme }
                    val statusMap = runCatching { knowledgeRepo.lexemeStatusMap.first() }.getOrDefault(emptyMap())
                    val alreadyTracked = found
                        .map { it.knowledgeKey }
                        .filter { statusMap[it] == org.tsumugi.core.model.KnowledgeStatus.LEARNING }
                        .toSet()
                    found to alreadyTracked
                }
                hits = loadedHits
                minedKeysList = (minedKeysList + existingLearning).distinct()
                isLoading = false
            }

            val resolvedTheme = themeMode ?: return@setContent
            TsumugiTheme(themeMode = resolvedTheme) {
                ProcessTextCard(
                    query = rawSelected.take(60),
                    isLoading = isLoading,
                    hits = hits,
                    minedKeys = minedKeys,
                    onSpeak = { lex -> audioEngine.speak(lex.expression, lex.reading) },
                    onMine = { lex ->
                        scope.launch {
                            val ok = runCatching {
                                withContext(Dispatchers.IO) {
                                    val bottomUp = runCatching { prefsRepo.preferences.first().jpdbBottomUpKanji }.getOrDefault(false)
                                    knowledgeRepo.mineCardToFsrs(
                                        lexeme = lex,
                                        sentenceJp = rawSelected.take(160),
                                        mediaId = "process_text",
                                        bottomUpKanji = bottomUp,
                                    )
                                }
                            }.isSuccess
                            if (ok && lex.knowledgeKey !in minedKeysList) {
                                minedKeysList = minedKeysList + lex.knowledgeKey
                            }
                        }
                    },
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onDestroy() {
        audioEngine.stop()
        super.onDestroy()
    }
}

@Composable
private fun ProcessTextCard(
    query: String,
    isLoading: Boolean,
    hits: List<Lexeme>,
    minedKeys: Set<String>,
    onSpeak: (Lexeme) -> Unit,
    onMine: (Lexeme) -> Unit,
    onClose: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tsumugi · Словарь",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = query,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, contentDescription = "Закрыть")
                }
            }

            HorizontalDivider()

            when {
                isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                hits.isEmpty() -> {
                    Text(
                        text = "Слово не найдено в офлайн-словаре. Попробуйте выделить базовую форму.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        hits.forEach { lex ->
                            val mined = lex.knowledgeKey in minedKeys
                            val freqTag = when (lex.freqRank) {
                                in 1..1000 -> "★★★ Top 1k"
                                in 1001..3000 -> "★★ Top 3k"
                                in 3001..10000 -> "★ Top 10k"
                                else -> null
                            }
                            val transTag = when (org.tsumugi.core.nlp.TransitivityPairsCatalog.detectPosTransitivity(lex.pos)) {
                                org.tsumugi.core.nlp.TransitivityPairsCatalog.PosTransitivity.TRANSITIVE -> "他動 (を)"
                                org.tsumugi.core.nlp.TransitivityPairsCatalog.PosTransitivity.INTRANSITIVE -> "自動 (が)"
                                org.tsumugi.core.nlp.TransitivityPairsCatalog.PosTransitivity.BOTH -> "自/他動"
                                else -> null
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (lex.reading.isNotBlank() && lex.reading != lex.expression) {
                                                "${lex.expression} (${lex.reading})"
                                            } else {
                                                lex.expression
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        val meta = listOfNotNull(
                                            if (lex.jlpt > 0) "N${lex.jlpt}" else null,
                                            freqTag,
                                            transTag,
                                        ).joinToString(" · ")
                                        if (meta.isNotEmpty()) {
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Text(
                                            text = lex.glossRu.ifBlank { lex.glossEn },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onSpeak(lex) }) {
                                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Озвучить")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    if (mined) {
                                        TextButton(onClick = {}, enabled = false) {
                                            Icon(Icons.Outlined.Check, contentDescription = null)
                                            Text(" В FSRS")
                                        }
                                    } else {
                                        Button(onClick = { onMine(lex) }) {
                                            Icon(Icons.Outlined.Add, contentDescription = null)
                                            Text(" В FSRS")
                                        }
                                    }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}
