package org.tsumugi.feature.kanji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KangxiRadicalsCatalogTest {

    @Test
    fun `ALL_214 contains every classical Kangxi radical 1 through 214 with valid metadata`() {
        val all = KangxiRadicalsCatalog.ALL_214
        assertEquals(214, all.size)
        assertEquals((1..214).toList(), all.map { it.number })
        assertTrue(all.all { it.strokes in 1..17 })
        assertTrue(all.all { it.glyph.isNotBlank() && it.labelRu.isNotBlank() && it.labelEn.isNotBlank() })
        assertTrue(all.zipWithNext().all { (a, b) -> a.strokes <= b.strokes })
    }

    @Test
    fun `COMMON radicals have valid numbers and non-empty bilingual labels`() {
        val common = KangxiRadicalsCatalog.COMMON
        assertTrue(common.size >= 30)
        assertEquals(common.size, common.map { it.number }.toSet().size)
        assertTrue(common.all { it.number in 1..214 && it.labelRu.isNotBlank() && it.labelEn.isNotBlank() })
    }
}
