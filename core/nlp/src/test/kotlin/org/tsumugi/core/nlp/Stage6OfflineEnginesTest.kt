package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.ExampleSentence
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme

class Stage6OfflineEnginesTest {

    @Test
    fun `tatoeba ranker prioritizes ideal i+1 sentence using canonical double-colon keys`() {
        val candidates = listOf(
            ExampleSentence(1, "環境保護のために特別な政策を検討しています。", "", "Considering special policy.", "Рассматривают политику.", 2),
            ExampleSentence(2, "毎日リンゴを食べます。", "", "I eat an apple every day.", "Я ем яблоко каждый день.", 5),
            ExampleSentence(3, "私は猫を食べます。", "", "English only sentence.", "", 5),
        )
        val known = setOf("毎日::まいにち", "リンゴ::りんご", "私::わたし", "猫::ねこ")
        val ranked = TatoebaIPlusOneRanker.rank(
            candidates = candidates,
            targetExpression = "食べる",
            targetReading = "たべる",
            knownKeys = known,
            limit = 3,
        )
        assertEquals(3, ranked.size)
        assertEquals(2L, ranked.first().sentence.id)
        assertTrue(ranked.first().isIdealIPlusOne)
        assertEquals(0, ranked.first().unknownOtherWords)
        assertFalse(ranked.last().isIdealIPlusOne)
    }

    @Test
    fun `tatoeba ranker does not confuse homographs with double-colon keys`() {
        val candidates = listOf(
            ExampleSentence(10, "日本へ行く。", "", "Go to Japan.", "Еду в Японию.", 5),
            ExampleSentence(11, "本を読む。", "", "Read a book.", "Читаю книгу.", 5),
        )
        // Known only as 本::もと (origin), NOT 本::ほん (book)
        val known = setOf("本::もと")
        val ranked = TatoebaIPlusOneRanker.rank(
            candidates = candidates,
            targetExpression = "読む",
            targetReading = "よむ",
            knownKeys = known,
            limit = 2,
        )
        val bookSentence = ranked.first { it.sentence.id == 11L }
        assertEquals("本::もと must not mark 本::ほん known", 1, bookSentence.unknownOtherWords)
        assertFalse(bookSentence.isIdealIPlusOne)

        // Searching for 本::もと must not treat 本::ほん in "本を読む。" as an ideal target match
        val wrongTarget = TatoebaIPlusOneRanker.rank(
            candidates = listOf(ExampleSentence(12, "本を読む。", "", "Read a book.", "Читаю книгу.", 5)),
            targetExpression = "本",
            targetReading = "もと",
            knownKeys = setOf("読む::よむ"),
            limit = 1,
        ).first()
        assertFalse("本::もと must not treat 本::ほん as target", wrongTarget.isIdealIPlusOne)

        // Multi-token suru-verb compound target (勉強する -> 勉強 + する)
        val suruRanked = TatoebaIPlusOneRanker.rank(
            candidates = listOf(ExampleSentence(13, "毎日日本語を勉強します。", "", "Study Japanese daily.", "Учу японский каждый день.", 5)),
            targetExpression = "勉強する",
            targetReading = "べんきょうする",
            knownKeys = setOf("毎日::まいにち", "日本語::にほんご"),
            limit = 1,
        ).first()
        assertTrue("勉強する should match 勉強します as ideal i+1", suruRanked.isIdealIPlusOne)
        assertEquals(0, suruRanked.unknownOtherWords)

        // Substring 日本 must NOT match 日本人 or bypass target detection
        val substrCheck = TatoebaIPlusOneRanker.rank(
            candidates = listOf(ExampleSentence(14, "私は日本人です。", "", "I am Japanese.", "Я японец.", 5)),
            targetExpression = "日本",
            targetReading = "にほん",
            knownKeys = setOf("私::わたし"),
            limit = 1,
        ).first()
        assertFalse("日本 must not match 日本人 as ideal i+1", substrCheck.isIdealIPlusOne)

        // Non-adjacent 愛 + する (可愛い ... する) must NOT match 愛する
        val nonAdjacentSuru = TatoebaIPlusOneRanker.rank(
            candidates = listOf(ExampleSentence(15, "可愛い猫と散歩する。", "", "Walk with a cute cat.", "Гуляю с милым котом.", 5)),
            targetExpression = "愛する",
            targetReading = "あいする",
            knownKeys = setOf("可愛い::かわいい", "猫::ねこ", "散歩::さんぽ"),
            limit = 1,
        ).first()
        assertFalse("愛する must not match 可愛い + 散歩する", nonAdjacentSuru.isIdealIPlusOne)
    }

    @Test
    fun `offline sentence xray decomposes particles, verb base form, da copula, and auxiliary iru`() {
        val grammarCatalog = listOf(
            GrammarPoint(
                id = "g_de",
                jlpt = 5,
                titleJp = "〜で",
                formation = "Место + で",
                category = "particles",
                summaryEn = "Location of action",
                summaryRu = "Место действия",
                nuanceEn = "",
                nuanceRu = "",
                patternRegex = "で",
                examples = emptyList(),
            )
        )
        val lexMap = mapOf(
            "図書館" to Lexeme(1, "図書館", "としょかん", "n", "library", "библиотека", 1000, 5, "2"),
            "本" to Lexeme(2, "本", "ほん", "n", "book", "книга", 200, 5, "1"),
            "読む" to Lexeme(3, "読む", "よむ", "v5m", "to read", "читать", 300, 5, "1"),
            "学生" to Lexeme(4, "学生", "がくせい", "n", "student", "студент", 250, 5, "0"),
            "食べる" to Lexeme(5, "食べる", "たべる", "v1", "to eat", "есть", 150, 5, "2"),
        )
        val res = OfflineSentenceXRay.analyze(
            sentenceJp = "図書館で本を読みました。",
            grammarCatalog = grammarCatalog,
            lookupLexeme = { surf, base, _ -> lexMap[base] ?: lexMap[surf] },
            statusLookup = { key -> if (key == "本::ほん") KnowledgeStatus.KNOWN else KnowledgeStatus.NEW },
        )
        assertTrue(res.tokens.any { it.surface == "で" && it.isParticle && it.particleRoleRu.contains("место") })
        assertTrue(res.tokens.any { it.surface == "を" && it.isParticle && it.particleRoleRu.contains("объект") })
        assertTrue(res.tokens.any { it.baseForm == "た" && it.particleRoleRu.contains("прошедшее") })
        val verb = res.tokens.firstOrNull { it.baseForm == "読む" }
        assertTrue("Expected verb 読む with baseForm", verb != null)
        assertTrue(verb!!.inflectionNoteRu.contains("読む"))
        assertEquals("читать", verb.glossRu)
        assertTrue(res.grammarMatches.any { it.grammar.id == "g_de" })

        // Regression test: plain copula だ must NEVER be labeled "прошедшее время"
        val daRes = OfflineSentenceXRay.analyze(
            sentenceJp = "学生だ。",
            grammarCatalog = emptyList(),
            lookupLexeme = { surf, base, _ -> lexMap[base] ?: lexMap[surf] },
            statusLookup = { KnowledgeStatus.NEW },
        )
        val daTok = daRes.tokens.firstOrNull { it.surface == "だ" }
        assertTrue("Expected だ token", daTok != null)
        assertTrue("だ must be explained as copula, was: ${daTok!!.particleRoleRu}", daTok.particleRoleRu.contains("связка"))
        assertFalse("だ must NOT be labeled past tense", daTok.particleRoleRu.contains("прошедшее"))

        // Regression test: 非自立 いる in 食べている must be explained
        val iruRes = OfflineSentenceXRay.analyze(
            sentenceJp = "食べている。",
            grammarCatalog = emptyList(),
            lookupLexeme = { surf, base, _ -> lexMap[base] ?: lexMap[surf] },
            statusLookup = { KnowledgeStatus.NEW },
        )
        val iruTok = iruRes.tokens.firstOrNull { it.baseForm == "いる" }
        assertTrue("Expected いる token with role", iruTok != null && iruTok.particleRoleRu.isNotBlank())
    }
}
