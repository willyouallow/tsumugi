package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage5CCatalogsTest {

    @Test
    fun `counters cover full 1 to 31 calendar dates and kagetsu months`() {
        assertEquals(31, JapaneseCountersEngine.CounterType.NICHI.maxN)
        assertEquals("ついたち", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NICHI, 1).readingHiragana)
        assertEquals("じゅうよっか", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NICHI, 14).readingHiragana)
        assertEquals("じゅうくにち", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NICHI, 19).readingHiragana)
        assertEquals("はつか", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NICHI, 20).readingHiragana)
        assertEquals("にじゅうよっか", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NICHI, 24).readingHiragana)
        assertEquals("さんじゅういちにち", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NICHI, 31).readingHiragana)

        assertEquals("いっかげつ", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.KAGETSU, 1).readingHiragana)
        assertEquals("ろっかげつ", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.KAGETSU, 6).readingHiragana)
        assertEquals("じゅっかげつ", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.KAGETSU, 10).readingHiragana)
    }

    @Test
    fun `grammar comparison catalog has 36 DBJG groups with valid constraint matrices`() {
        assertEquals(36, GrammarComparisonCatalog.comparisons.size)
        assertEquals(36, GrammarComparisonCatalog.comparisons.map { it.id }.toSet().size)
        GrammarComparisonCatalog.comparisons.forEach { group ->
            assertTrue("Group ${group.id} should have >=2 compared items", group.items.size >= 2)
            assertTrue("Group ${group.id} should have DBJG constraints", group.constraints.isNotEmpty())
            group.constraints.forEach { row ->
                assertEquals(
                    "Constraint row '${row.contextRu}' in ${group.id} must match items.size",
                    group.items.size,
                    row.marks.size,
                )
            }
        }
    }

    @Test
    fun `russian government catalog covers key Nechaeva particle traps and teiru contrasts`() {
        assertTrue(RussianGovernmentCatalog.entries.size >= 16)
        assertTrue(RussianGovernmentCatalog.aspectContrasts.size >= 5)
        val byVerb = RussianGovernmentCatalog.entries.associateBy { it.verbJp }
        assertEquals("に", byVerb["会う"]?.requiredParticle)
        assertEquals("に", byVerb["乗る"]?.requiredParticle)
        assertEquals("が", byVerb["分かる"]?.requiredParticle)
        assertEquals("を", byVerb["卒業する"]?.requiredParticle)
        assertEquals("を", byVerb["渡る"]?.requiredParticle)
    }

    @Test
    fun `kanji confusable catalog links major N5 and N4 look-alike twin sets`() {
        assertTrue(KanjiConfusableCatalog.twinsFor("待").containsAll(listOf("持", "特", "時")))
        assertTrue(KanjiConfusableCatalog.twinsFor("貸").contains("借"))
        assertTrue(KanjiConfusableCatalog.twinsFor("開").containsAll(listOf("閉", "間")))
        assertTrue(KanjiConfusableCatalog.twinsFor("売").containsAll(listOf("買", "読")))
        assertTrue(KanjiConfusableCatalog.twinsFor("午").contains("牛"))
        assertTrue(KanjiConfusableCatalog.twinsFor("体").contains("休"))
    }
}
