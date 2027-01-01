package org.tsumugi.feature.progress

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.tsumugi.core.designsystem.LocalTsumugiColors
import org.tsumugi.core.designsystem.tsumugiCardBorder
import org.tsumugi.core.sync.ReleaseCheckResult

@Composable
internal fun SrsRemindersCard(
    enabled: Boolean,
    hour: Int,
    onToggleReminder: (Boolean) -> Unit,
    onSelectHour: (Int) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Напоминания о повторениях",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Тихое локальное уведомление только если есть карточки к повторению (учитывает паузу отпуска)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleReminder,
                )
            }

            if (enabled) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Время:", style = MaterialTheme.typography.labelMedium)
                    listOf(9, 13, 18, 19, 20, 21).forEach { h ->
                        FilterChip(
                            selected = hour == h,
                            onClick = { onSelectHour(h) },
                            label = { Text("%02d:00".format(h)) },
                        )
                    }
                }
            }

            Text(
                text = "Также доступен виджет Tsumugi для рабочего стола Android со счётчиком повторений и серией дней.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun UpdatesAndDiagnosticsCard(
    isCheckingUpdate: Boolean,
    updateResult: ReleaseCheckResult?,
    onCheckUpdates: () -> Unit,
    onBuildDiagnostics: () -> String,
) {
    val context = LocalContext.current
    val semantics = LocalTsumugiColors.current

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Обновления и диагностика",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Проверка обновлений выполняется только вручную по нажатию (0 фоновых запросов).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when (updateResult) {
                is ReleaseCheckResult.UpToDate -> {
                    Text(
                        text = "Установлена актуальная версия v${updateResult.currentVersion}",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantics.knownMoss,
                    )
                }
                is ReleaseCheckResult.UpdateAvailable -> {
                    Text(
                        text = "Доступна новая версия Tsumugi v${updateResult.latestVersion}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(updateResult.htmlUrl))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Открыть релиз v${updateResult.latestVersion} на GitHub")
                    }
                }
                is ReleaseCheckResult.Error -> {
                    Text(
                        text = updateResult.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                null -> Unit
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !isCheckingUpdate,
                    onClick = onCheckUpdates,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (isCheckingUpdate) "Проверка..." else "Проверить обновления")
                }
                OutlinedButton(
                    onClick = {
                        val report = onBuildDiagnostics()
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Tsumugi Diagnostics", report))
                        Toast.makeText(context, "Диагностика скопирована (без личных данных)", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Диагностика")
                }
            }
        }
    }
}

@Composable
internal fun StudioVocabAudioPackCard(
    bundledCourseAudioCount: Int,
    audioPackCount: Int,
    hasStudioVocabPack: Boolean,
    downloadState: org.tsumugi.core.audio.StudioAudioPackDownloader.DownloadState,
    onDownloadOfficialPack: () -> Unit,
    onUninstallPack: () -> Unit,
    onImportCustomZip: () -> Unit,
) {
    val semantics = LocalTsumugiColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = tsumugiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Студийный аудиопак слов и каны",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = if (hasStudioVocabPack) {
                    "Установлено $audioPackCount студийных записей Kokoro-82M (вся хирагана/катакана + слова N5–N3). Работает офлайн без системного Android TTS."
                } else {
                    "Опциональный пакет Kokoro-82M Opus (~9 МБ, SHA-256 проверен): ~3 000 слов курса (N5–N3) и вся кана для словаря, FSRS и Ворот Каны без Android TTS."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasStudioVocabPack) semantics.knownMoss else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (bundledCourseAudioCount > 0) {
                Text(
                    text = "Вшитые голоса диалогов, рассказов и текстов N3–N2: $bundledCourseAudioCount дорожек",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (downloadState.active) {
                Text(
                    text = downloadState.detail.ifBlank { "Загрузка аудиопака…" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { downloadState.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                downloadState.error?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasStudioVocabPack) {
                        OutlinedButton(
                            onClick = onUninstallPack,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Удалить пак")
                        }
                    } else {
                        Button(
                            onClick = onDownloadOfficialPack,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Скачать (~9 МБ)")
                        }
                    }
                    OutlinedButton(
                        onClick = onImportCustomZip,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Свой .zip")
                    }
                }
            }
        }
    }
}
