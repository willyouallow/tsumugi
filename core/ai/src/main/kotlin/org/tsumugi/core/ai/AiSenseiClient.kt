package org.tsumugi.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class AiEndpointConfig(
    val enabled: Boolean,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
) {
    override fun toString(): String =
        "AiEndpointConfig(enabled=$enabled, baseUrl=$baseUrl, apiKey=${if (apiKey.isBlank()) "" else "***"}, model=$model)"
}

@Serializable
private data class ChatMessage(val role: String, val content: String)

@Serializable
private data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double = 0.4,
)

/**
 * Opt-in BYOK OpenAI-compatible client (works with Gemini OpenAI-compat, OpenAI,
 * OpenRouter, Groq, or self-hosted Ollama). Zero requests are ever executed unless
 * [AiEndpointConfig.enabled] is true and a valid URL is configured by the user.
 */
@Singleton
class AiSenseiClient internal constructor(
    private val httpClient: OkHttpClient,
) {
    @Inject
    constructor() : this(
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    )

    companion object {
        internal const val MAX_AI_RESPONSE_BYTES = 2L * 1024L * 1024L
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun readBoundedUtf8(input: java.io.InputStream, maxBytes: Long): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                error("Ответ AI API превышает безопасный лимит (${maxBytes / (1024 * 1024)} МБ)")
            }
            out.write(buf, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    suspend fun explainSentence(
        config: AiEndpointConfig,
        sentenceJp: String,
        focusWord: String,
        russian: Boolean,
    ): Result<String> {
        val lang = if (russian) "Russian" else "English"
        val systemPrompt =
            "You are Tsumugi Sensei, a concise, accurate Japanese linguistics tutor. " +
                "Respond in $lang using clean bullet points. Explain grammar structure, " +
                "particles, colloquial contractions, and exact nuance of the target sentence. Keep it under 180 words."
        val userPrompt = buildString {
            appendLine("Sentence: $sentenceJp")
            if (focusWord.isNotBlank()) appendLine("Tapped word/fragment: $focusWord")
            append("Give a natural translation and break down the tricky grammar & nuances.")
        }
        return complete(config, systemPrompt, userPrompt, temperature = 0.3)
    }

    suspend fun generateIPlusOneStory(
        config: AiEndpointConfig,
        knownWords: List<String>,
        targetWords: List<String>,
        levelHint: String,
        russian: Boolean,
    ): Result<Pair<String, String>> {
        val systemPrompt =
            "You are a Japanese graded-reader author. Write an evocative, natural 3-paragraph short story in Japanese " +
                "at JLPT $levelHint level. First line MUST be a short Japanese title only (no markdown, no quotes), " +
                "followed by a blank line, then the 3 Japanese paragraphs ONLY (no translation, no romaji, no commentary)."
        val userPrompt = buildString {
            if (targetWords.isNotEmpty()) {
                appendLine("Naturally weave in these target study words: ${targetWords.take(8).joinToString("、")}")
            }
            if (knownWords.isNotEmpty()) {
                appendLine("Prefer vocabulary familiar to the learner such as: ${knownWords.take(25).joinToString("、")}")
            }
            append("Keep sentences natural and atmospheric (slice of life / quiet Japanese mood).")
        }
        return complete(config, systemPrompt, userPrompt, temperature = 0.7).map { raw ->
            val lines = raw.trim().lines()
            val title = lines.firstOrNull()?.trim()?.removePrefix("#")?.trim().orEmpty().ifBlank { "紡ぎの物語" }
            val body = lines.drop(1).joinToString("\n").trim().ifBlank { raw.trim() }
            title to body
        }
    }

    data class RoleplayTurn(val isUser: Boolean, val text: String)

    suspend fun roleplayReply(
        config: AiEndpointConfig,
        lessonTitleRu: String,
        targetVocab: List<String>,
        targetGrammar: List<String>,
        history: List<RoleplayTurn>,
        userMessageJp: String,
    ): Result<String> {
        val systemPrompt = buildString {
            appendLine("You are a friendly Japanese conversation partner (Yuki) practicing with a Russian learner.")
            appendLine("Lesson context: $lessonTitleRu.")
            if (targetVocab.isNotEmpty()) {
                appendLine("Prefer vocabulary from this lesson: ${targetVocab.take(14).joinToString("、")}.")
            }
            if (targetGrammar.isNotEmpty()) {
                appendLine("Encourage grammar patterns: ${targetGrammar.take(5).joinToString(" / ")}.")
            }
            appendLine("Format your response strictly in 2 short parts:")
            appendLine("1) Natural Japanese reply (1–2 simple sentences at learner's level, ending with an engaging question).")
            appendLine("2) Line starting with 'Разбор:' — brief friendly Russian note praising what worked and gently correcting any particle/conjugation mistake in the learner's last message (or confirming it was natural).")
        }
        val convoText = buildString {
            history.takeLast(6).forEach { turn ->
                appendLine(if (turn.isUser) "Learner: ${turn.text}" else "Yuki: ${turn.text}")
            }
            append("Learner: $userMessageJp")
        }
        return complete(config, systemPrompt, convoText, temperature = 0.55)
    }

    suspend fun testConnection(config: AiEndpointConfig): Result<String> =
        complete(
            config = config.copy(enabled = true),
            systemPrompt = "Reply with exactly: OK",
            userPrompt = "Ping",
            temperature = 0.0,
        )

    private suspend fun complete(
        config: AiEndpointConfig,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!config.enabled) {
            return@withContext Result.failure(IllegalStateException("AI-сенсей выключен в настройках"))
        }
        val cleanBase = config.baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Не указан URL эндпоинта AI"))
        }
        val url = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"

        runCatching {
            val payload = ChatCompletionRequest(
                model = config.model.ifBlank { "gpt-4o-mini" },
                messages = listOf(
                    ChatMessage("system", systemPrompt),
                    ChatMessage("user", userPrompt),
                ),
                temperature = temperature,
            )
            val body = json.encodeToString(payload)
                .toRequestBody("application/json; charset=utf-8".toMediaType())

            val reqBuilder = Request.Builder()
                .url(url)
                .post(body)
                .header("Content-Type", "application/json")
            if (config.apiKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val contentLen = resp.body.contentLength()
                if (contentLen > MAX_AI_RESPONSE_BYTES) {
                    error("Ответ AI API превышает безопасный лимит (${MAX_AI_RESPONSE_BYTES / (1024 * 1024)} МБ)")
                }
                val rawBody = resp.body.byteStream().use { readBoundedUtf8(it, MAX_AI_RESPONSE_BYTES) }
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}: ${rawBody.take(180)}")
                }
                val root = json.parseToJsonElement(rawBody).jsonObject
                val content = root["choices"]?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.content
                    ?: error("Неожиданный формат ответа AI API")
                content.trim()
            }
        }
    }
}
