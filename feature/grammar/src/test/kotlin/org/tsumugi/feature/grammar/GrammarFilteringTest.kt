package org.tsumugi.feature.grammar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.GrammarExample
import org.tsumugi.core.model.GrammarPoint

class GrammarFilteringTest {

    private val samplePoints = listOf(
        GrammarPoint(
            id = "n5_wa",
            jlpt = 5,
            titleJp = "〜は",
            formation = "N + は",
            category = "Частицы",
            summaryEn = "Topic marker",
            summaryRu = "Маркер темы предложения",
            nuanceEn = "Marks topic",
            nuanceRu = "Обозначает тему разговора",
            patternRegex = "は",
            examples = listOf(GrammarExample("私は学生です。", "わたしはがくせいです。", "I am a student.", "Я студент.")),
        ),
        GrammarPoint(
            id = "n2_koto_nashi_ni",
            jlpt = 2,
            titleJp = "〜ことなしに",
            formation = "V辞書形 + ことなしに",
            category = "Отрицание",
            summaryEn = "Without doing",
            summaryRu = "Без того чтобы",
            nuanceEn = "Formal written",
            nuanceRu = "Книжный аналог 〜ずに",
            patternRegex = "ことなしに",
            examples = listOf(GrammarExample("努力することなしに成功しない。", "どりょくすることなしにせいこうしない。", "No success without effort.", "Без усилий нет успеха.")),
        ),
    )

    @Test
    fun `filterGrammarPointsPure filters by JLPT level and matches JP, RU, and example queries`() {
        assertEquals(2, filterGrammarPointsPure(samplePoints, jlptFilter = 0, query = "").size)
        assertEquals(listOf("n5_wa"), filterGrammarPointsPure(samplePoints, jlptFilter = 5, query = "").map { it.id })
        assertEquals(listOf("n2_koto_nashi_ni"), filterGrammarPointsPure(samplePoints, jlptFilter = 0, query = "книжный").map { it.id })
        assertEquals(listOf("n5_wa"), filterGrammarPointsPure(samplePoints, jlptFilter = 0, query = "студент").map { it.id })
        assertTrue(filterGrammarPointsPure(samplePoints, jlptFilter = 1, query = "").isEmpty())
    }
}
