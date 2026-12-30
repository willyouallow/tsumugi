package org.tsumugi.feature.dictionary

import org.junit.Assert.assertEquals
import org.junit.Test
import org.tsumugi.core.dictionary.DictionaryHit
import org.tsumugi.core.model.Lexeme

class DictionaryLookupHelpersTest {

    private fun hit(expr: String, reading: String = "") = DictionaryHit(
        lexeme = Lexeme(
            id = 1L,
            expression = expr,
            reading = reading,
            pos = "n",
            glossEn = "test",
            glossRu = "тест",
        )
    )

    @Test
    fun `extractLookupKanji combines query and top 3 hits, deduplicates, and enforces cap`() {
        val hits = listOf(
            hit("日本語学校"),
            hit("図書館"),
            hit("新幹線"),
            hit("無視漢字"), // 4th hit must be ignored (only top 3 hits included)
        )
        val result = extractLookupKanji("日本", hits, maxKanji = 10)
        assertEquals(listOf("日", "本", "語", "学", "校", "図", "書", "館", "新", "幹"), result)
        assertEquals(10, result.size)
    }

    @Test
    fun `extractLookupKanji ignores pure kana queries and returns kanji from hits`() {
        val hits = listOf(hit("食べる", "たべる"))
        assertEquals(listOf("食"), extractLookupKanji("たべる", hits))
    }
}
