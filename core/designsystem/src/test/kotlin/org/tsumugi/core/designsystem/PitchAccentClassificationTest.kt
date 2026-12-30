package org.tsumugi.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PitchAccentClassificationTest {

    @Test
    fun `classifyPitchAccent identifies Heiban, Atamadaka, Nakadaka, and Odaka accurately`() {
        val heiban = requireNotNull(classifyPitchAccent("さくら", "0"))
        assertEquals(PitchAccentCategory.HEIBAN, heiban.category)
        assertEquals("平板·0", heiban.compactBadge)

        val atamadaka = requireNotNull(classifyPitchAccent("ねこ", "1"))
        assertEquals(PitchAccentCategory.ATAMADAKA, atamadaka.category)
        assertEquals(1, atamadaka.downstep)

        val nakadaka = requireNotNull(classifyPitchAccent("にほんご", "2"))
        assertEquals(PitchAccentCategory.NAKADAKA, nakadaka.category)

        val odaka = requireNotNull(classifyPitchAccent("はし", "2"))
        assertEquals(PitchAccentCategory.ODAKA, odaka.category)
    }

    @Test
    fun `classifyPitchAccent respects compound morae and returns null for invalid inputs`() {
        // きょう has 2 morae (きょ + う), so downstep=2 is ODAKA, downstep=1 is ATAMADAKA
        assertEquals(PitchAccentCategory.ATAMADAKA, classifyPitchAccent("きょう", "1")?.category)
        assertEquals(PitchAccentCategory.ODAKA, classifyPitchAccent("きょう", "2")?.category)
        assertNull(classifyPitchAccent("", "0"))
        assertNull(classifyPitchAccent("ねこ", "no-digits"))
    }
}
