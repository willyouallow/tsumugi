package org.tsumugi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreModelsTest {

    @Test
    fun `Lexeme knowledgeKey combines expression and reading canonically`() {
        val lex = Lexeme(1L, "橋", "はし", "noun", "bridge", "мост")
        assertEquals("橋::はし", lex.knowledgeKey)
    }

    @Test
    fun `TextToken resolvedKnowledgeKey uses explicit knowledgeKey when present and falls back to baseForm`() {
        val explicit = TextToken(
            surface = "食べました",
            baseForm = "食べる",
            reading = "たべる",
            startIndex = 0,
            endIndex = 5,
            isContentWord = true,
            knowledgeKey = "食べる::たべる",
        )
        assertEquals("食べる::たべる", explicit.resolvedKnowledgeKey)

        val fallback = TextToken(
            surface = "猫",
            baseForm = "猫",
            reading = "ねこ",
            startIndex = 0,
            endIndex = 1,
            isContentWord = true,
            knowledgeKey = "",
        )
        assertEquals("猫::ねこ", fallback.resolvedKnowledgeKey)
    }

    @Test
    fun `RomajiMode shouldShow respects AUTO, ALWAYS, and NEVER policies`() {
        assertTrue(RomajiMode.ALWAYS.shouldShow(kanaGatePassed = true))
        assertTrue(RomajiMode.ALWAYS.shouldShow(kanaGatePassed = false))
        assertFalse(RomajiMode.NEVER.shouldShow(kanaGatePassed = true))
        assertFalse(RomajiMode.NEVER.shouldShow(kanaGatePassed = false))
        assertTrue(RomajiMode.AUTO.shouldShow(kanaGatePassed = false))
        assertFalse(RomajiMode.AUTO.shouldShow(kanaGatePassed = true))
    }
}
