package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.KnowledgeStatus

class V2NlpEnginesTest {

    @Test
    fun kuromojiTokenizesAndLemmatizesComplexSentence() {
        val engine = KuromojiMorphologicalEngine()
        val tokens = engine.tokenize(
            text = "昨日買った小説を読みながらコーヒーを飲んでいます。",
            lookupExact = { null },
            knowledgeLookup = { KnowledgeStatus.NEW },
        )
        val contentBases = tokens.filter { it.isContentWord }.map { it.baseForm }
        assertTrue("Expected 小説 in $contentBases", "小説" in contentBases)
        assertTrue("Expected 読む in $contentBases", "読む" in contentBases)
        assertTrue("Expected 飲む in $contentBases", "飲む" in contentBases)
        assertTrue("Expected 買う in $contentBases", "買う" in contentBases)

        val novelTok = tokens.first { it.surface == "小説" }
        assertEquals("しょうせつ", novelTok.reading)
    }

    @Test
    fun japaneseConjugatorHandlesAllVerbAndAdjClasses() {
        val taberu = JapaneseConjugator.DRILL_BANK.first { it.kanji == "食べる" }
        assertEquals("食べます", JapaneseConjugator.conjugate(taberu, JapaneseConjugator.TargetForm.POLITE).kanjiForm)
        assertEquals("食べて", JapaneseConjugator.conjugate(taberu, JapaneseConjugator.TargetForm.TE_FORM).kanjiForm)
        assertEquals("食べられる", JapaneseConjugator.conjugate(taberu, JapaneseConjugator.TargetForm.POTENTIAL).kanjiForm)

        val iku = JapaneseConjugator.DRILL_BANK.first { it.kanji == "行く" }
        assertEquals("行って", JapaneseConjugator.conjugate(iku, JapaneseConjugator.TargetForm.TE_FORM).kanjiForm)
        assertEquals("行かない", JapaneseConjugator.conjugate(iku, JapaneseConjugator.TargetForm.NEGATIVE).kanjiForm)
        assertEquals("行ける", JapaneseConjugator.conjugate(iku, JapaneseConjugator.TargetForm.POTENTIAL).kanjiForm)

        val yomu = JapaneseConjugator.DRILL_BANK.first { it.kanji == "読む" }
        assertEquals("読んで", JapaneseConjugator.conjugate(yomu, JapaneseConjugator.TargetForm.TE_FORM).kanjiForm)
        assertEquals("読んだ", JapaneseConjugator.conjugate(yomu, JapaneseConjugator.TargetForm.PAST).kanjiForm)

        val kuru = JapaneseConjugator.DRILL_BANK.first { it.kanji == "来る" }
        assertEquals("こない", JapaneseConjugator.conjugate(kuru, JapaneseConjugator.TargetForm.NEGATIVE).readingForm)

        val ii = JapaneseConjugator.DRILL_BANK.first { it.kanji == "いい" }
        assertEquals("よかった", JapaneseConjugator.conjugate(ii, JapaneseConjugator.TargetForm.PAST).readingForm)
    }

    @Test
    fun japaneseCountersHandlesRendakuAndSokuon() {
        assertEquals("いっぽん", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.HON, 1).readingHiragana)
        assertEquals("さんぼん", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.HON, 3).readingHiragana)
        assertEquals("ろっぽん", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.HON, 6).readingHiragana)
        assertEquals("ひとり", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NIN, 1).readingHiragana)
        assertEquals("ふたり", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NIN, 2).readingHiragana)
        assertEquals("よにん", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NIN, 4).readingHiragana)
        assertEquals("ついたち", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NICHI, 1).readingHiragana)
        assertEquals("はたち", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.SAI, 20).readingHiragana)
        assertEquals("さんびゃくろくじゅうご", JapaneseCountersEngine.numberToKana(365))
    }
}
