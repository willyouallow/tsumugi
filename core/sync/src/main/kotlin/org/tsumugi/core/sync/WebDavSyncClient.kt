package org.tsumugi.core.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Opt-in WebDAV Sync client for Nextcloud, OwnCloud, Yandex Disk, and self-hosted NAS.
 * Zero network activity unless explicitly configured and invoked by the user.
 */
@Singleton
class WebDavSyncClient internal constructor(
    private val client: OkHttpClient,
) {
    @Inject
    constructor() : this(
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    )

    data class WebDavConfig(
        val endpointUrl: String = "", // e.g. https://cloud.example.com/remote.php/dav/files/user/Tsumugi/
        val username: String = "",
        val password: String = "",
    ) {
        val isConfigured: Boolean
            get() = endpointUrl.startsWith("http") && username.isNotBlank() && password.isNotBlank()

        override fun toString(): String =
            "WebDavConfig(endpointUrl=$endpointUrl, username=$username, password=${if (password.isBlank()) "" else "***"})"
    }

    data class RemoteSnapshot(
        val json: String?,
        val etag: String?,
    )

    sealed interface UploadOutcome {
        data class Success(val newEtag: String?) : UploadOutcome
        data object PreconditionFailed : UploadOutcome
        data class Error(val message: String) : UploadOutcome
    }

    internal fun buildFileUrl(baseUrl: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        return if (clean.endsWith(".json", ignoreCase = true)) clean else "$clean/tsumugi_sync_v2.json"
    }

    companion object {
        internal const val MAX_SNAPSHOT_BYTES = 50L * 1024L * 1024L
    }

    private fun readBodyBounded(input: java.io.InputStream, maxBytes: Long): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                error("Снимок WebDAV превышает безопасный лимит ${maxBytes / (1024 * 1024)} МБ")
            }
            out.write(buf, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /** Downloads remote snapshot JSON + ETag if it exists (returns json=null on 404). */
    suspend fun downloadRemoteSnapshotWithEtag(config: WebDavConfig): Result<RemoteSnapshot> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) return@withContext Result.failure(IllegalStateException("WebDAV не настроен"))
        runCatching {
            val req = Request.Builder()
                .url(buildFileUrl(config.endpointUrl))
                .header("Authorization", Credentials.basic(config.username, config.password))
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200 -> {
                        val contentLen = resp.body.contentLength()
                        if (contentLen > MAX_SNAPSHOT_BYTES) {
                            error("Снимок WebDAV превышает безопасный лимит ${MAX_SNAPSHOT_BYTES / (1024 * 1024)} МБ")
                        }
                        val bodyText = resp.body.byteStream().use { readBodyBounded(it, MAX_SNAPSHOT_BYTES) }
                        RemoteSnapshot(
                            json = bodyText,
                            etag = resp.header("ETag")?.trim()?.takeIf { it.isNotEmpty() },
                        )
                    }
                    404 -> RemoteSnapshot(json = null, etag = null)
                    401, 403 -> error("Ошибка авторизации WebDAV (HTTP ${resp.code})")
                    else -> error("WebDAV GET ошибка: HTTP ${resp.code}")
                }
            }
        }
    }

    /** Downloads remote snapshot JSON if it exists (returns null on 404). */
    suspend fun downloadRemoteSnapshot(config: WebDavConfig): Result<String?> =
        downloadRemoteSnapshotWithEtag(config).map { it.json }

    /**
     * Uploads unified merged JSON snapshot via WebDAV PUT with optimistic concurrency (`If-Match`).
     * Returns [UploadOutcome.PreconditionFailed] on HTTP 412 so callers can re-fetch, re-merge, and retry
     * without overwriting concurrent edits from another device.
     */
    suspend fun uploadSnapshotChecked(
        config: WebDavConfig,
        snapshotJson: String,
        expectedEtag: String? = null,
    ): UploadOutcome = withContext(Dispatchers.IO) {
        if (!config.isConfigured) return@withContext UploadOutcome.Error("WebDAV не настроен")
        runCatching {
            val builder = Request.Builder()
                .url(buildFileUrl(config.endpointUrl))
                .header("Authorization", Credentials.basic(config.username, config.password))
            if (!expectedEtag.isNullOrBlank()) {
                builder.header("If-Match", expectedEtag)
            } else {
                builder.header("If-None-Match", "*")
            }
            val req = builder
                .put(snapshotJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    in 200..299 -> UploadOutcome.Success(resp.header("ETag")?.trim()?.takeIf { it.isNotEmpty() })
                    412 -> UploadOutcome.PreconditionFailed
                    401, 403 -> UploadOutcome.Error("Ошибка авторизации WebDAV (HTTP ${resp.code})")
                    else -> UploadOutcome.Error("WebDAV PUT ошибка: HTTP ${resp.code}")
                }
            }
        }.getOrElse { err ->
            UploadOutcome.Error(err.message ?: "Ошибка сети WebDAV")
        }
    }

    /** Uploads unified merged JSON snapshot via WebDAV PUT. */
    suspend fun uploadSnapshot(config: WebDavConfig, snapshotJson: String): Result<Unit> =
        when (val res = uploadSnapshotChecked(config, snapshotJson, expectedEtag = null)) {
            is UploadOutcome.Success -> Result.success(Unit)
            is UploadOutcome.PreconditionFailed -> Result.failure(IllegalStateException("Конфликт версий WebDAV (HTTP 412)"))
            is UploadOutcome.Error -> Result.failure(IllegalStateException(res.message))
        }

    /** Tests WebDAV reachability & credentials with a lightweight OPTIONS probe. */
    suspend fun testConnection(config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) return@withContext Result.failure(IllegalStateException("Заполните URL, логин и пароль"))
        runCatching {
            val req = Request.Builder()
                .url(config.endpointUrl.trim())
                .header("Authorization", Credentials.basic(config.username, config.password))
                .method("OPTIONS", null)
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code in 200..299 || resp.code == 405) {
                    "Подключение к WebDAV успешно (HTTP ${resp.code})"
                } else {
                    error("Сервер вернул HTTP ${resp.code}")
                }
            }
        }
    }
}
