package org.tsumugi.core.ai

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSenseiClientTest {

    @Test
    fun `disabled config fails closed without making any network requests`() = runTest {
        val client = AiSenseiClient()
        val disabled = AiEndpointConfig(
            enabled = false,
            baseUrl = "https://127.0.0.1:1/v1",
            apiKey = "test",
            model = "gpt-4o-mini",
        )
        val explainRes = client.explainSentence(disabled, "猫がいる。", "猫", russian = true)
        assertTrue(explainRes.isFailure)

        val storyRes = client.generateIPlusOneStory(disabled, listOf("猫"), listOf("雨"), "N5", russian = true)
        assertTrue(storyRes.isFailure)

        val roleplayRes = client.roleplayReply(disabled, "Урок 1", emptyList(), emptyList(), emptyList(), "こんにちは")
        assertTrue(roleplayRes.isFailure)
    }

    @Test
    fun `blank endpoint URL fails closed`() = runTest {
        val client = AiSenseiClient()
        val blank = AiEndpointConfig(enabled = true, baseUrl = "   ", apiKey = "", model = "m")
        assertTrue(client.explainSentence(blank, "水", "水", russian = true).isFailure)
    }
}
