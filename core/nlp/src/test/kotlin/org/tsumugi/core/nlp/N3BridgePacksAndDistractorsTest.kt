package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.GrammarExample
import org.tsumugi.core.model.GrammarPoint

class N3BridgePacksAndDistractorsTest {

    private fun fakeRule(id: String, category: String, summaryRu: String): GrammarPoint = GrammarPoint(
        id = id,
        jlpt = 3,
        titleJp = "〜$id",
        formation = "V + $id",
        category = category,
        summaryEn = summaryRu,
        summaryRu = summaryRu,
        nuanceEn = "nuance",
        nuanceRu = "нюанс",
        patternRegex = id,
        examples = listOf(GrammarExample("例文$id です。", "れいぶん", "ex", "пример")),
    )

    @Test
    fun `N3BridgeCourse lesson wires vocab and kanji packs and draws cross-catalog distractors`() {
        val unit = N3BridgeCourse.units.first()
        val unitRules = unit.ruleIds.mapIndexed { i, id -> fakeRule(id, "Время", "Значение юнита $i") }
        val extraPool = (1..12).map { i -> fakeRule("extra_$i", if (i % 2 == 0) "Время" else "Причина", "Внешний дистрактор $i") }
        val vocab = listOf("経験:けいけん", "準備:じゅんび", "習慣:しゅうかん")
        val kanji = listOf("経", "験", "習")

        val built = N3BridgeCourse.lesson(
            unit = unit,
            rules = unitRules,
            vocabWords = vocab,
            kanjiChars = kanji,
            distractorPool = unitRules + extraPool,
        )

        assertEquals(vocab, built.vocabWords)
        assertEquals(kanji, built.kanjiChars)
        assertTrue(built.subtitleRu.contains("3 слов"))
        assertTrue(built.subtitleRu.contains("3 кандзи"))

        val choiceQs = built.exercises.filter { it.kind == LessonCurriculumCatalog.ExerciseKind.CHOICE }
        assertEquals(unit.ruleIds.size, choiceQs.size)
        for (q in choiceQs) {
            assertEquals(4, q.options.size)
            assertEquals(4, q.options.distinct().size)
            assertTrue(q.correctIndex in q.options.indices)
        }
        // At least one option across the quiz must come from the wider distractorPool
        assertTrue(choiceQs.any { q -> q.options.any { it.startsWith("Внешний дистрактор") } })
        assertTrue("All N3 exercises must carry audioText", built.exercises.all { !it.audioText.isNullOrBlank() })
        assertTrue("N3 unit must link to a real built-in story", built.linkedStoryId.isNotBlank())
        assertTrue("N3 unit must declare canDoRu", built.canDoRu.isNotBlank())
    }

    @Test
    fun `N3BridgeCourse clusters semantic categories and splits natural bunsetsu sentence tiles`() {
        assertEquals("TIME", N3BridgeCourse.semanticCluster("Time & Sequence"))
        assertEquals("CAUSE", N3BridgeCourse.semanticCluster("Reason & Result"))
        assertEquals("CONTRAST", N3BridgeCourse.semanticCluster("Contrast & Concession"))

        val tiles = N3BridgeCourse.buildSentenceTiles("雨が降ってきたので、早く家に帰りました。")
        assertTrue("Expected 4..6 natural bunsetsu tiles, got $tiles", tiles != null && tiles.size in 4..6)
        assertEquals("雨が降ってきたので、早く家に帰りました", tiles!!.joinToString(""))
    }
}
