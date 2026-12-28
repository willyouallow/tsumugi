package org.tsumugi.feature.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.BookCoverage
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.TextToken
import org.tsumugi.core.nlp.MorphologicalEngine

class LibraryCoverageCacheTest {

    @Test
    fun `cache tokenizes each media item once and updates coverage and i+1 dynamically`() {
        var tokenizeCalls = 0
        val fakeTokenizer = object : MorphologicalEngine {
            override fun tokenize(
                text: String,
                lookupExact: (String) -> Lexeme?,
                knowledgeLookup: (String) -> KnowledgeStatus,
                lookupWithReading: ((String, String) -> Lexeme?)?,
            ): List<TextToken> {
                tokenizeCalls += 1
                // Simulate two sentences: "猫 魚。" and "犬 鳥。"
                return listOf(
                    TextToken("猫", "猫", "ねこ", 0, 1, isContentWord = true, knowledgeKey = "猫::ねこ"),
                    TextToken("魚", "魚", "さかな", 1, 2, isContentWord = true, knowledgeKey = "魚::さかな"),
                    TextToken("。", "。", "", 2, 3, isContentWord = false),
                    TextToken("犬", "犬", "いぬ", 3, 4, isContentWord = true, knowledgeKey = "犬::いぬ"),
                    TextToken("鳥", "鳥", "とり", 4, 5, isContentWord = true, knowledgeKey = "鳥::とり"),
                    TextToken("。", "。", "", 5, 6, isContentWord = false),
                )
            }

            override fun analyzeCoverage(
                text: String,
                lookupExact: (String) -> Lexeme?,
                knowledgeLookup: (String) -> KnowledgeStatus,
                lookupWithReading: ((String, String) -> Lexeme?)?,
            ): BookCoverage = error("Should use cached index instead")
        }

        val cache = LibraryCoverageCache()
        val cov0 = cache.analyze("m1", "猫魚。犬鳥。", fakeTokenizer, { null }, { _, _ -> null }, emptyMap())
        assertEquals(1, tokenizeCalls)
        assertEquals(0f, cov0.coveragePercent, 0.01f)
        assertEquals(0, cov0.iPlusOneSentenceCount)

        // Marking 猫 as KNOWN makes sentence 1 an i+1 sentence without re-tokenizing!
        val cov1 = cache.analyze(
            "m1",
            "猫魚。犬鳥。",
            fakeTokenizer,
            { null },
            { _, _ -> null },
            mapOf("猫::ねこ" to KnowledgeStatus.KNOWN),
        )
        assertEquals(1, tokenizeCalls) // Still 1 — cache hit!
        assertEquals(25f, cov1.coveragePercent, 0.01f)
        assertEquals(1, cov1.iPlusOneSentenceCount)
    }

    @Test
    fun `sampleRepresentativeText preserves normal texts and slices long books across start middle end`() {
        val shortText = "あ".repeat(5_000)
        assertEquals(shortText, LibraryCoverageCache.sampleRepresentativeText(shortText))

        val longBook = "A".repeat(10_000) + "B".repeat(10_000) + "C".repeat(10_000)
        val sample = LibraryCoverageCache.sampleRepresentativeText(longBook)
        assertTrue(sample.length <= 12_010)
        assertTrue(sample.contains('A'))
        assertTrue(sample.contains('B'))
        assertTrue(sample.contains('C'))
    }
}
