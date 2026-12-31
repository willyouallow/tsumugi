package org.tsumugi.core.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ReleaseCheckResult {
    data class UpToDate(val currentVersion: String, val latestVersion: String) : ReleaseCheckResult
    data class UpdateAvailable(
        val latestVersion: String,
        val htmlUrl: String,
        val apkDownloadUrl: String?,
        val notesExcerpt: String,
    ) : ReleaseCheckResult
    data class Error(val message: String) : ReleaseCheckResult
}

/**
 * Strictly on-demand GitHub Releases checker. Never invoked in background —
 * executes a single GET to GitHub's public Releases API only when the user taps "Проверить обновления".
 */
@Singleton
class GitHubReleaseChecker @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(currentVersion: String): ReleaseCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Tsumugi/$currentVersion")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ReleaseCheckResult.Error("GitHub API вернул HTTP ${response.code}")
                }
                val body = response.body.string()
                parseReleasePayload(body, currentVersion)
            }
        } catch (e: Exception) {
            ReleaseCheckResult.Error(e.message ?: "Не удалось проверить обновления")
        }
    }

    companion object {
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/willyouallow/tsumugi/releases/latest"

        internal fun parseSemver(raw: String): List<Int> {
            val cleaned = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            if (cleaned.isBlank()) return listOf(0, 0, 0)
            val parts = cleaned.split('.').map { it.toIntOrNull() ?: 0 }
            return List(maxOf(3, parts.size)) { idx -> parts.getOrElse(idx) { 0 } }
        }

        fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
            val latest = parseSemver(latestTag)
            val current = parseSemver(currentVersion)
            val maxLen = maxOf(latest.size, current.size)
            for (i in 0 until maxLen) {
                val l = latest.getOrElse(i) { 0 }
                val c = current.getOrElse(i) { 0 }
                if (l != c) return l > c
            }
            return false
        }

        internal fun parseReleasePayload(rawJson: String, currentVersion: String): ReleaseCheckResult {
            val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(rawJson).jsonObject
            val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (tagName.isBlank()) {
                return ReleaseCheckResult.Error("Некорректный ответ GitHub Releases")
            }
            val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull
                ?: "https://github.com/willyouallow/tsumugi/releases"
            val body = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val apkUrl = root["assets"]?.jsonArray
                ?.mapNotNull { it as? JsonObject }
                ?.firstOrNull { asset ->
                    asset["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk", ignoreCase = true) == true
                }
                ?.get("browser_download_url")?.jsonPrimitive?.contentOrNull

            return if (isNewerVersion(tagName, currentVersion)) {
                ReleaseCheckResult.UpdateAvailable(
                    latestVersion = tagName.removePrefix("v"),
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    notesExcerpt = body.lines().take(8).joinToString("\n").take(420),
                )
            } else {
                ReleaseCheckResult.UpToDate(
                    currentVersion = currentVersion.substringBefore('-'),
                    latestVersion = tagName.removePrefix("v"),
                )
            }
        }
    }
}
