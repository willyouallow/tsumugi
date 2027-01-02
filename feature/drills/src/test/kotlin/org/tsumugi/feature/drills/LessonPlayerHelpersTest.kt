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

    @Test
    fun `LessonDraftCodec round-trips snapshots cleanly and ignores malformed lines`() {
        val original = mapOf(
            "n5_04" to LessonDraftSnapshot(
                lessonId = "n5_04",
                stepIndex = 7,
                totalPrimarySteps = 16,
                firstPassAnswers = mapOf(
                    0 to SavedExerciseAnswer(isCorrect = true, selectedOptionIndex = 2),
                    1 to SavedExerciseAnswer(isCorrect = false, fillInput = "たべました"),
                    2 to SavedExerciseAnswer(isCorrect = true, builtTiles = listOf(1 to "本", 0 to "を", 2 to "読みます")),
                ),
                updatedAtMs = 1_700_000_000_000L,
            )
        )
        val encoded = LessonDraftCodec.encodeAll(original) + "\nmalformed_line_without_tabs\n"
        val decoded = LessonDraftCodec.decodeAll(encoded)
        assertEquals(1, decoded.size)
        val restored = decoded.getValue("n5_04")
        assertEquals(7, restored.stepIndex)
        assertEquals(16, restored.totalPrimarySteps)
        assertEquals(3, restored.firstPassAnswers.size)
        assertEquals("たべました", restored.firstPassAnswers[1]?.fillInput)
        assertEquals(listOf(1 to "本", 0 to "を", 2 to "読みます"), restored.firstPassAnswers[2]?.builtTiles)
    }

    @Test
    fun `progressFraction never jumps backwards when retry steps are appended and N3 uses Course Drip Queue`() {
        val dummyEx = org.tsumugi.core.nlp.LessonDrillBuilder.BuiltExercise(
            id = "e1",
            phase = "A",
            kind = org.tsumugi.core.nlp.LessonCurriculumCatalog.ExerciseKind.CHOICE,
            promptRu = "Q",
            explanationRu = "E",
        )
        val baseSteps = listOf(
            LessonStep.Dialogue,
            LessonStep.VocabAndKanji,
            LessonStep.Exercise("ex_0", 0, dummyEx, isRetry = false),
            LessonStep.Exercise("ex_1", 1, dummyEx, isRetry = false),
            LessonStep.Summary,
        )
        val beforeRetry = LessonPlayerUiState(steps = baseSteps, currentStepIndex = 2, firstPassExerciseCount = 2)
        val withRetrySteps = baseSteps.toMutableList().apply {
            add(size - 1, LessonStep.Exercise("retry_0_5", 0, dummyEx, isRetry = true))
        }
        val afterRetryQueued = beforeRetry.copy(steps = withRetrySteps)
        assertEquals(beforeRetry.progressFraction, afterRetryQueued.progressFraction, 1e-4f)
        assertEquals(5, afterRetryQueued.primaryStepCount)
        assertEquals(1, afterRetryQueued.retryStepsTotal)

        val onRetryStep = afterRetryQueued.copy(currentStepIndex = 4)
        assertEquals(1, onRetryStep.currentRetryPosition)
        assertTrue(onRetryStep.progressFraction >= beforeRetry.progressFraction)

        val n3Model = ActiveLessonModel("n3_bridge_01", 1, "N3", 15, "N3", "時間", "sub", isCheckpoint = false, isJsonN5 = false)
        assertTrue(n3Model.usesCourseDripQueue)
        val cpModel = ActiveLessonModel("checkpoint_n5_m1", 1, "N5", 12, "CP", "CP", "sub", isCheckpoint = true, isJsonN5 = true)
        assertFalse(cpModel.usesCourseDripQueue)
    }
}
