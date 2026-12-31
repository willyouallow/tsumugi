package org.tsumugi.core.dictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WarodaiGlossFormatterTest {

    @Test
    fun `surfaces modern head hint for katakana words while preserving full Warodai text`() {
        val formatted = WarodaiGlossFormatter.format(
            expression = "アイス",
            reading = "アイス",
            rawGlossRu = "лёд; (разг.) ростовщик; (уст.) ледяная крошка",
        )
        assertNotNull(formatted.modernHint)
        assertTrue(formatted.modernHint!!.contains("мороженое"))
        assertEquals(3, formatted.senses.size)
        assertEquals("лёд", formatted.senses[0].text)
        assertEquals(listOf("разг"), formatted.senses[1].tags)
        assertEquals("ростовщик", formatted.senses[1].text)
        assertEquals(listOf("уст"), formatted.senses[2].tags)
    }

    @Test
    fun `omits redundant modern hint when first Warodai sense already matches modern meaning`() {
        val formatted = WarodaiGlossFormatter.format(
            expression = "コーヒー",
            reading = "コーヒー",
            rawGlossRu = "кофе; кофейные зёрна",
        )
        assertNull(formatted.modernHint)
        assertEquals(2, formatted.senses.size)
    }

    @Test
    fun `handles empty raw gloss gracefully`() {
        val formatted = WarodaiGlossFormatter.format("スマホ", "スマホ", "")
        assertEquals("смартфон", formatted.modernHint)
        assertTrue(formatted.senses.isEmpty())
    }
}
