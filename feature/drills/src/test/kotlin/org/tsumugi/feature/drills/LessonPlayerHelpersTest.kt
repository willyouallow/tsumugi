package org.tsumugi.feature.drills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonPlayerHelpersTest {

    @Test
    fun `parseBoldMarkdown strips bold markers and tolerates unclosed delimiters`() {
        val parsed = parseBoldMarkdown("Это **важная** частица **は**.")
        assertEquals("Это важная частица は.", parsed.text)
        assertEquals(2, parsed.spanStyles.size)

        val malformed = parseBoldMarkdown("Незакрытый **маркер")
        assertEquals("Незакрытый **маркер", malformed.text)
    }

    @Test
    fun `LessonPlayerUiState computes score, pass threshold, and progress fraction accurately`() {
        val state = LessonPlayerUiState(
            steps = listOf(
                LessonStep.Dialogue,
                LessonStep.VocabAndKanji,
                LessonStep.Dialogue,
                LessonStep.VocabAndKanji,
                LessonStep.Summary,
            ),
            currentStepIndex = 2,
            firstPassExerciseCount = 3,
            firstPassAnswers = mapOf(
                0 to SavedExerciseAnswer(isCorrect = true, selectedOptionIndex = 0),
                1 to SavedExerciseAnswer(isCorrect = true, selectedOptionIndex = 1),
                2 to SavedExerciseAnswer(isCorrect = false, selectedOptionIndex = 2),
            ),
        )
        assertEquals(2, state.correctExerciseCount)
        assertEquals(66, state.scorePercent)
        assertFalse(state.isPassed) // default pass threshold is 70%
        assertEquals(0.5f, state.progressFraction, 1e-4f)

        val passed = state.copy(
            firstPassAnswers = state.firstPassAnswers + (2 to SavedExerciseAnswer(isCorrect = true, fillInput = "ok"))
        )
        assertEquals(100, passed.scorePercent)
        assertTrue(passed.isPassed)
    }
}
