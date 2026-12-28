package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme

class NlpEngineTest {

    @Test
    fun `deinflector recovers chained ichidan verb inflections`() {
        val candidates = Deinflector.deinflect("食べさせられなかった")
        assertTrue(
            "Expected 食べる in ${candidates.map { it.term }}",
            candidates.any { it.term == "食べる" }
        )
    }

    @Test
    fun `deinflector recovers godan te-shimau colloquial past`() {
        val candidates = Deinflector.deinflect("飲んじゃった")
        assertTrue(
            "Expected 飲む in ${candidates.map { it.term }}",
            candidates.any { it.term == "飲む" }
        )
    }

    @Test
    fun `deinflector recovers i-adjective past negative`() {
        val candidates = Deinflector.deinflect("難しくなかった")
        assertTrue(
            "Expected 難しい in ${candidates.map { it.term }}",
            candidates.any { it.term == "難しい" }
        )
    }

    @Test
    fun `deinflector recovers polite obligation`() {
        val candidates = Deinflector.deinflect("行かなければなりません")
        assertTrue(
            "Expected 行く in ${candidates.map { it.term }}",
            candidates.any { it.term == "行く" }
        )
    }

    @Test
    fun `kana utils splits morae accurately for pitch accent`() {
        assertEquals(listOf("きょ", "う"), KanaUtils.splitMorae("きょう"))
        assertEquals(listOf("き", "っ", "さ", "て", "ん"), KanaUtils.splitMorae("きっさてん"))
        assertEquals("たべる", KanaUtils.romajiToHiraganaOrNull("taberu"))
        assertEquals("きっさてん", KanaUtils.romajiToHiraganaOrNull("kissaten"))
        assertNull(KanaUtils.romajiToHiraganaOrNull("coffee"))
    }

    @Test
    fun `coverage analyzer detects i plus 1 sentences`() {
        val dict = mapOf(
            "猫" to Lexeme(1, "猫", "ねこ", "n", "cat", "кот"),
            "水" to Lexeme(2, "水", "みず", "n", "water", "вода"),
            "飲む" to Lexeme(3, "飲む", "のむ", "v5m", "to drink", "пить"),
        )
        val known = mapOf(
            "猫::ねこ" to KnowledgeStatus.KNOWN,
            "水::みず" to KnowledgeStatus.KNOWN,
            "飲む::のむ" to KnowledgeStatus.NEW,
        )
        val engine = DictionaryLongestMatchEngine()
        val cov = engine.analyzeCoverage(
            text = "猫は水を飲みました。",
            lookupExact = { dict[it] },
            knowledgeLookup = { known[it] ?: KnowledgeStatus.NEW },
        )
        assertEquals(3, cov.totalContentTokens)
        assertEquals(2, cov.knownUniqueLexemes)
        assertEquals(1, cov.iPlusOneSentenceCount)
    }
}
