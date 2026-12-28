package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class KanaCurriculumTest {

    @Test
    fun `curriculum covers all 92 basic kana, 50 voiced, 66 yoon, and unique step IDs`() {
        val hBasic = KanaCurriculum.basicChars(KanaCurriculum.Script.HIRAGANA)
        val kBasic = KanaCurriculum.basicChars(KanaCurriculum.Script.KATAKANA)
        assertEquals(46, hBasic.size)
        assertEquals(46, kBasic.size)
        assertEquals(46, hBasic.map { it.kana }.toSet().size)
        assertEquals(46, kBasic.map { it.kana }.toSet().size)

        val steps = KanaCurriculum.allSteps
        assertEquals(31, steps.size)
        assertEquals(31, steps.map { it.id }.toSet().size)
        assertEquals(15, KanaCurriculum.hiraganaSteps.size)
        assertEquals(16, KanaCurriculum.katakanaSteps.size)
        assertTrue("No Kana step should exceed 15 chars", steps.all { it.chars.size <= 15 })

        val hDakutenCount = steps.filter { it.script == KanaCurriculum.Script.HIRAGANA && it.kind == KanaCurriculum.StepKind.DAKUTEN }.sumOf { it.chars.size }
        val kDakutenCount = steps.filter { it.script == KanaCurriculum.Script.KATAKANA && it.kind == KanaCurriculum.StepKind.DAKUTEN }.sumOf { it.chars.size }
        assertEquals(25, hDakutenCount)
        assertEquals(25, kDakutenCount)

        val hYoonCount = steps.filter { it.script == KanaCurriculum.Script.HIRAGANA && it.kind == KanaCurriculum.StepKind.YOON }.sumOf { it.chars.size }
        val kYoonCount = steps.filter { it.script == KanaCurriculum.Script.KATAKANA && it.kind == KanaCurriculum.StepKind.YOON }.sumOf { it.chars.size }
        assertEquals(33, hYoonCount)
        assertEquals(33, kYoonCount)
    }

    @Test
    fun `every basic step quiz builds valid options, distinct answers, and includes typing`() {
        val rng = Random(42)
        KanaCurriculum.allSteps.forEach { step ->
            val quiz = KanaCurriculum.buildStepQuiz(step, rng)
            assertTrue("Step ${step.id} should produce questions", quiz.size >= 6)
            assertTrue("Step ${step.id} should include typing questions", quiz.any { it.isTyping })
            quiz.forEach { q ->
                if (!q.isTyping) {
                    assertTrue("Invalid correctIndex for ${q.id}", q.correctIndex in q.options.indices)
                    assertEquals("Duplicate options in ${q.id}", q.options.size, q.options.toSet().size)
                } else {
                    assertTrue("Empty expectedKana in ${q.id}", q.expectedKana.isNotBlank())
                }
            }
        }
    }

    @Test
    fun `sokuon and long vowel steps include minimal pairs and words for both scripts`() {
        val hSokuon = KanaCurriculum.stepById("h_sokuon")!!
        val hQuiz = KanaCurriculum.buildStepQuiz(hSokuon, Random(7))
        assertTrue(hQuiz.any { it.type == KanaCurriculum.QuestionType.MINIMAL_PAIR })
        assertTrue(hQuiz.any { it.type == KanaCurriculum.QuestionType.WORD_READ })
        assertTrue(hQuiz.any { it.isTyping })

        val kLong = KanaCurriculum.stepById("k_long")!!
        val kQuiz = KanaCurriculum.buildStepQuiz(kLong, Random(9))
        assertTrue(kQuiz.any { it.type == KanaCurriculum.QuestionType.MINIMAL_PAIR })
        assertTrue(KanaCurriculum.minimalPairs.any { it.b.kana == "コップ" })
        assertTrue(KanaCurriculum.minimalPairs.any { it.b.kana == "ベッド" })
    }

    @Test
    fun `trap rounds cover confusables for hiragana, katakana, and combined`() {
        val hTraps = KanaCurriculum.buildTrapRound(KanaCurriculum.Script.HIRAGANA, Random(11), size = 12)
        val kTraps = KanaCurriculum.buildTrapRound(KanaCurriculum.Script.KATAKANA, Random(12), size = 12)
        val allTraps = KanaCurriculum.buildTrapRound(null, Random(13), size = 16)
        assertTrue(hTraps.size >= 8)
        assertTrue(kTraps.size >= 8)
        assertEquals(16, allTraps.size)
        allTraps.forEach { q ->
            assertTrue(q.correctIndex in q.options.indices)
            assertEquals(q.options.size, q.options.toSet().size)
        }
    }

    @Test
    fun `express placement test produces 40 valid mixed questions`() {
        val test = KanaCurriculum.buildExpressTest(Random(1234))
        assertEquals(KanaCurriculum.EXPRESS_TEST_SIZE, test.size)
        assertTrue(test.any { it.isTyping })
        assertTrue(test.any { it.type == KanaCurriculum.QuestionType.TRAP || it.type == KanaCurriculum.QuestionType.MINIMAL_PAIR })
        assertTrue(test.any { it.type == KanaCurriculum.QuestionType.LISTEN })
        test.filterNot { it.isTyping }.forEach { q ->
            assertTrue(q.correctIndex in q.options.indices)
        }
    }

    @Test
    fun `normalizeKana and typed answer grading handle romaji, kunrei sya-tya-zya, katakana, and long vowels`() {
        assertEquals("こおひい", KanaCurriculum.normalizeKana("コーヒー"))
        assertEquals("けえき", KanaCurriculum.normalizeKana("ケーキ"))
        assertEquals("こおひい", KanaUtils.normalizeKanaAnswer("コーヒー"))
        assertEquals("しゃしん", KanaUtils.normalizeKanaAnswer("syasin"))
        assertEquals("おちゃ", KanaUtils.normalizeKanaAnswer("otya"))
        assertEquals("じゃむ", KanaUtils.normalizeKanaAnswer("zyamu"))

        val qShi = KanaCurriculum.KanaQuestion(
            id = "t1", type = KanaCurriculum.QuestionType.TYPE, prompt = "シ",
            instructionRu = "", expectedKana = "シ", acceptedTyped = listOf("shi", "si"), explanationRu = "",
        )
        assertTrue(KanaCurriculum.isTypedAnswerCorrect(qShi, "shi"))
        assertTrue(KanaCurriculum.isTypedAnswerCorrect(qShi, "si"))
        assertTrue(KanaCurriculum.isTypedAnswerCorrect(qShi, "し"))
        assertTrue(KanaCurriculum.isTypedAnswerCorrect(qShi, "シ"))
        assertFalse(KanaCurriculum.isTypedAnswerCorrect(qShi, "tsu"))

        val qCoffee = KanaCurriculum.KanaQuestion(
            id = "t2", type = KanaCurriculum.QuestionType.TYPE, prompt = "コーヒー",
            instructionRu = "", expectedKana = "コーヒー", acceptedTyped = listOf("koohii"), explanationRu = "",
        )
        assertTrue(KanaCurriculum.isTypedAnswerCorrect(qCoffee, "koohii"))
        assertTrue(KanaCurriculum.isTypedAnswerCorrect(qCoffee, "コーヒー"))
        assertTrue(KanaCurriculum.isTypedAnswerCorrect(qCoffee, "こおひい"))
        assertFalse(KanaCurriculum.isTypedAnswerCorrect(qCoffee, "kohi"))
    }

    @Test
    fun `gate completion checks express test or all 31 steps`() {
        assertFalse(KanaCurriculum.isGatePassed(emptySet()))
        assertEquals(0, KanaCurriculum.completedStepCount(emptySet()))
        assertNotNull(KanaCurriculum.nextStep(emptySet()))

        assertTrue(KanaCurriculum.isGatePassed(setOf(KanaCurriculum.EXPRESS_TEST_ID)))

        val allStepIds = KanaCurriculum.allSteps.map { it.completionId }.toSet()
        assertTrue(KanaCurriculum.isGatePassed(allStepIds))
        assertEquals(31, KanaCurriculum.completedStepCount(allStepIds))
        assertNull(KanaCurriculum.nextStep(allStepIds))
    }
}
