package org.tsumugi.core.ai

import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSenseiClientTest {

    private fun clientWith(handler: (okhttp3.Request) -> Response): AiSenseiClient {
        val ok = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()
        return AiSenseiClient(ok)
    }

    private fun jsonResponse(req: okhttp3.Request, code: Int, body: String): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    @Test
    fun `disabled config fails closed without making any network requests`() = runTest {
        val client = AiSenseiClient()
        val disabled = AiEndpointConfig(
            enabled = false,
            baseUrl = "https://127.0.0.1:1/v1",
            apiKey = "test",
            model = "gpt-4o-mini",
        )
        assertTrue(client.explainSentence(disabled, "猫がいる。", "猫", russian = true).isFailure)
        assertTrue(client.generateIPlusOneStory(disabled, listOf("猫"), listOf("雨"), "N5", russian = true).isFailure)
        assertTrue(client.roleplayReply(disabled, "Урок 1", emptyList(), emptyList(), emptyList(), "こんにちは").isFailure)
    }

    @Test
    fun `blank endpoint URL fails closed`() = runTest {
        val client = AiSenseiClient()
        val blank = AiEndpointConfig(enabled = true, baseUrl = "   ", apiKey = "", model = "m")
        assertTrue(client.explainSentence(blank, "水", "水", russian = true).isFailure)
    }

    @Test
    fun `explainSentence parses OpenAI response and sends Bearer header`() = runTest {
        var authHeader: String? = null
        var path: String? = null
        val client = clientWith { req ->
            authHeader = req.header("Authorization")
            path = req.url.encodedPath
            jsonResponse(
                req,
                200,
                """{"choices":[{"message":{"content":"• 猫 — кот\n• が — частица субъекта"}}]}""",
            )
        }
        val cfg = AiEndpointConfig(
            enabled = true,
            baseUrl = "https://ai.example.com/v1",
            apiKey = "sk-demo-key",
            model = "gemini-2.5-flash",
        )
        val res = client.explainSentence(cfg, "猫がいる。", "猫", russian = true)
        assertTrue(res.isSuccess)
        assertEquals("Bearer sk-demo-key", authHeader)
        assertEquals("/v1/chat/completions", path)
        assertTrue(res.getOrThrow().contains("猫"))
    }

    @Test
    fun `generateIPlusOneStory splits title and body cleanly and propagates HTTP 500`() = runTest {
        val okClient = clientWith { req ->
            jsonResponse(
                req,
                200,
                """{"choices":[{"message":{"content":"# 雨の午後\n\n今日は静かな雨の日です。"}}]}""",
            )
        }
        val cfg = AiEndpointConfig(enabled = true, baseUrl = "https://ai.example.com/v1", apiKey = "", model = "m")
        val (title, body) = okClient.generateIPlusOneStory(cfg, listOf("雨"), listOf("静か"), "N5", true).getOrThrow()
        assertEquals("雨の午後", title)
        assertEquals("今日は静かな雨の日です。", body)

        val errClient = clientWith { req -> jsonResponse(req, 500, """{"error":"boom"}""") }
        val errRes = errClient.explainSentence(cfg, "水", "水", true)
        assertTrue(errRes.isFailure)
        assertTrue(errRes.exceptionOrNull()?.message.orEmpty().contains("HTTP 500"))
    }

    @Test
    fun `oversized AI response exceeding 2 MB safety cap is rejected`() = runTest {
        val oversized = "x".repeat((AiSenseiClient.MAX_AI_RESPONSE_BYTES + 1024).toInt())
        val client = clientWith { req -> jsonResponse(req, 200, oversized) }
        val cfg = AiEndpointConfig(enabled = true, baseUrl = "https://ai.example.com/v1", apiKey = "", model = "m")
        val res = client.testConnection(cfg)
        assertTrue(res.isFailure)
    }

    @Test
    fun `AiEndpointConfig toString masks apiKey secret`() {
        val cfg = AiEndpointConfig(enabled = true, baseUrl = "https://ai.example.com/v1", apiKey = "sk-secret-xyz", model = "m")
        val rendered = cfg.toString()
        assertTrue(rendered.contains("apiKey=***"))
        assertTrue(!rendered.contains("sk-secret-xyz"))
    }
}
