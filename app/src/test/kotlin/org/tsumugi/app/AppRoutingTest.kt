package org.tsumugi.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLEncoder

class AppRoutingTest {

    @Test
    fun `TopTab exposes 4 distinct bottom navigation routes`() {
        val routes = TopTab.entries.map { it.route }
        assertEquals(4, routes.size)
        assertEquals(4, routes.toSet().size)
        assertTrue(routes.containsAll(listOf("study", "library", "dictionary", "progress")))
    }

    @Test
    fun `URI encoding preserves Japanese kanji and special characters safely in nav routes`() {
        val encodedKanji = URLEncoder.encode("漢", "UTF-8")
        assertTrue(encodedKanji.startsWith("%"))
        val decoded = java.net.URLDecoder.decode(encodedKanji, "UTF-8")
        assertEquals("漢", decoded)
    }
}
