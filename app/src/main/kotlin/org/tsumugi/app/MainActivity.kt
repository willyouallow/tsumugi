package org.tsumugi.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.tsumugi.core.designsystem.TsumugiTheme
import org.tsumugi.core.dictionary.CoreDbInitState
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferences
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var prefsRepository: UserPreferencesRepository

    @Inject
    lateinit var knowledgeRepository: KnowledgeGraphRepository

    @Inject
    lateinit var dictionaryRepository: CoreDictionaryRepository

    private val pendingSharedMediaId = MutableStateFlow<String?>(null)
    private val pendingOpenSrsCounter = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleLaunchIntent(intent)
        }

        setContent {
            val prefsOrNull by prefsRepository.preferences.collectAsStateWithLifecycle(initialValue = null)
            val prefs = prefsOrNull ?: UserPreferences()
            val dbState by dictionaryRepository.initState.collectAsStateWithLifecycle()
            val sharedMediaId by pendingSharedMediaId.collectAsStateWithLifecycle()
            val openSrsRequest by pendingOpenSrsCounter.collectAsStateWithLifecycle()
            var retryTrigger by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }

            LaunchedEffect(prefs.themeMode) {
                val isLight = prefs.themeMode != org.tsumugi.core.model.AppThemeMode.SUMI_AMOLED
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = isLight
                controller.isAppearanceLightNavigationBars = isLight
            }

            LaunchedEffect(retryTrigger) {
                dictionaryRepository.ensureInitialized()
            }

            if (prefsOrNull == null) return@setContent

            TsumugiTheme(themeMode = prefs.themeMode) {
                when (val s = dbState) {
                    is CoreDbInitState.Ready -> {
                        TsumugiApp(
                            pendingMediaId = sharedMediaId,
                            onPendingMediaConsumed = { pendingSharedMediaId.value = null },
                            openSrsRequest = openSrsRequest,
                        )
                    }
                    is CoreDbInitState.Error -> {
                        InitSplashScreen(
                            progress = 0f,
                            errorText = s.message,
                            onRetry = { retryTrigger += 1 },
                        )
                    }
                    is CoreDbInitState.Unpacking -> {
                        InitSplashScreen(progress = s.progress, errorText = null)
                    }
                    is CoreDbInitState.Idle -> {
                        InitSplashScreen(progress = 0.05f, errorText = null)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getStringExtra(EXTRA_OPEN_TAB) == TAB_SRS) {
            intent.removeExtra(EXTRA_OPEN_TAB)
            pendingOpenSrsCounter.value += 1
        }
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("text/plain") != true) return
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        intent.action = null
        if (sharedText.isEmpty()) return

        lifecycleScope.launch(Dispatchers.IO) {
            val id = "share_${UUID.randomUUID().toString().take(8)}"
            val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: sharedText.lineSequence().first().take(24)
            knowledgeRepository.upsertMediaItem(
                MediaItem(
                    id = id,
                    kind = MediaKind.SHARE,
                    titleJp = title,
                    titleEn = title,
                    titleRu = title,
                    content = sharedText,
                    createdAtMs = System.currentTimeMillis(),
                )
            )
            pendingSharedMediaId.value = id
        }
    }

    companion object {
        const val EXTRA_OPEN_TAB = "org.tsumugi.extra.OPEN_TAB"
        const val TAB_SRS = "srs"
    }
}

@Composable
private fun InitSplashScreen(
    progress: Float,
    errorText: String?,
    onRetry: (() -> Unit)? = null,
) {
    val isRu = true // Russian-first UI (prevents mixed EN/RU Franken-UI on EN-locale Android devices)
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "紡ぎ",
                fontSize = 60.sp,
                fontFamily = FontFamily.Serif,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "TSUMUGI",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(28.dp))
            if (errorText != null) {
                Text(text = errorText, color = MaterialTheme.colorScheme.error)
                if (onRetry != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    androidx.compose.material3.Button(onClick = onRetry) {
                        Text(if (isRu) "Повторить" else "Retry")
                    }
                }
            } else {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(0.72f),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (isRu) {
                        "Распаковка офлайн-базы (255k слов · 13k кандзи · прописи)..."
                    } else {
                        "Preparing offline database (255k words · 13k kanji · strokes)..."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
