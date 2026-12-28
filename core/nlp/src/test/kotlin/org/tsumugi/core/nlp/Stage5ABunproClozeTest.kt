package org.tsumugi.core.nlp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.GrammarExample
import org.tsumugi.core.model.GrammarPoint

/**
 * Stage 5A regression tests verifying Kuromoji + reading-hint contextual kana extraction
 * in [GrammarComparisonCatalog.buildFillBlankQuestion] eliminates corrupted readings
 * like "がうえ手", "召しうえが", or "五とき".
 */
class Stage5ABunproClozeTest {

    @Test
    fun `extractKanaForSpan reads 上手 as じょうず not うえ手`() {
        val gp = GrammarPoint(
            id = "n5_ga_jouzu",
            jlpt = 5,
            titleJp = "〜が上手だ",
            formation = "N + が上手だ",
            category = "Выражение способностей",
            summaryEn = "good at",
            summaryRu = "хорошо уметь",
            nuanceEn = "",
            nuanceRu = "",
            patternRegex = "が上手",
            examples = listOf(
                GrammarExample(
                    jp = "姉はピアノが上手です。",
                    reading = "あねはぴあのがじょうずです。",
                    en = "My older sister is good at piano.",
                    ru = "Моя старшая сестра хорошо играет на пианино.",
                ),
            ),
        )
        val q = GrammarComparisonCatalog.buildFillBlankQuestion(gp)
        assertNotNull(q)
        assertTrue("Expected がじょうず in ${q!!.acceptedAnswers}", "がじょうず" in q.acceptedAnswers)
        assertFalse("Must NOT contain corrupted がうえ手: ${q.acceptedAnswers}", q.acceptedAnswers.any { it.contains("うえ") })
    }

    @Test
    fun `extractKanaForSpan reads から五時まで as からごじまで not から五ときまで`() {
        val gp = GrammarPoint(
            id = "n5_kara_made",
            jlpt = 5,
            titleJp = "〜から〜まで",
            formation = "N1 + から + N2 + まで",
            category = "Время и границы",
            summaryEn = "from ... to ...",
            summaryRu = "с ... до ...",
            nuanceEn = "",
            nuanceRu = "",
            patternRegex = "から[^。]+まで",
            examples = listOf(
                GrammarExample(
                    jp = "九時から五時まで働きます。",
                    reading = "くじからごじまではたらきます。",
                    en = "I work from nine to five.",
                    ru = "Я работаю с девяти до пяти.",
                ),
            ),
        )
        val q = GrammarComparisonCatalog.buildFillBlankQuestion(gp)
        assertNotNull(q)
        assertTrue("Expected からごじまで in ${q!!.acceptedAnswers}", "からごじまで" in q.acceptedAnswers)
        assertFalse("Must NOT contain corrupted とき: ${q.acceptedAnswers}", q.acceptedAnswers.any { it.contains("とき") })
    }

    @Test
    fun `extractKanaForSpan reads 召し上が as めしあが not 召しうえが`() {
        val gp = GrammarPoint(
            id = "n4_meshiagaru",
            jlpt = 4,
            titleJp = "召し上がる",
            formation = "Уважительный глагол",
            category = "Кэйго",
            summaryEn = "to eat/drink (honorific)",
            summaryRu = "кушать, пить (уваж.)",
            nuanceEn = "",
            nuanceRu = "",
            patternRegex = "召し上が(?:る|ります|って)",
            examples = listOf(
                GrammarExample(
                    jp = "どうぞ召し上がってください。",
                    reading = "どうぞめしあがってください。",
                    en = "Please go ahead and eat.",
                    ru = "Пожалуйста, угощайтесь.",
                ),
            ),
        )
        val q = GrammarComparisonCatalog.buildFillBlankQuestion(gp)
        assertNotNull(q)
        assertTrue("Expected めしあがって in ${q!!.acceptedAnswers}", "めしあがって" in q.acceptedAnswers)
        assertFalse("Must NOT contain corrupted うえ: ${q.acceptedAnswers}", q.acceptedAnswers.any { it.contains("うえ") })
    }

    @Test
    fun `extractKanaForSpan handles Kuromoji fallback even when reading hint is empty`() {
        val gp = GrammarPoint(
            id = "n4_o_v_ni_naru",
            jlpt = 4,
            titleJp = "お〜になる",
            formation = "お + V-ます + になる",
            category = "Кэйго",
            summaryEn = "honorific action",
            summaryRu = "уважительное действие",
            nuanceEn = "",
            nuanceRu = "",
            patternRegex = "お帰りになり(?:ます|ました)",
            examples = listOf(
                GrammarExample(
                    jp = "社長はもうお帰りになりました。",
                    reading = "",
                    en = "The president has already gone home.",
                    ru = "Директор уже ушёл домой.",
                ),
            ),
        )
        val q = GrammarComparisonCatalog.buildFillBlankQuestion(gp)
        assertNotNull(q)
        assertTrue("Expected おかえりになりました in ${q!!.acceptedAnswers}", "おかえりになりました" in q.acceptedAnswers)
        assertTrue(
            "User typing romaji-converted hiragana should pass",
            GrammarComparisonCatalog.evaluateFillAnswer("おかえりになりました", q).isCorrect,
        )
    }
}
