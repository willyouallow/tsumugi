package org.tsumugi.feature.progress

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.dictionary.CoreDbStats

class ProgressDiagnosticsTest {

    @Test
    fun `buildDiagnosticsText formats complete zero-PII diagnostic snapshot`() {
        val text = ProgressViewModel.buildDiagnosticsText(
            versionName = "6.5.0",
            versionCode = 30L,
            androidSdk = 35,
            abi = "arm64-v8a",
            dbStats = CoreDbStats(
                buildMode = "full",
                lexemeCount = 255_768,
                kanjiCount = 13_108,
                strokeCount = 6_701,
                grammarCount = 469,
                sentenceCount = 54_994,
                starterTextCount = 75,
            ),
            knownWords = 412,
            learningWords = 58,
            totalReviews = 1_240,
            isJapaneseVoiceMissing = false,
            isMangaOcrInstalled = true,
            bundledCourseAudioCount = 613,
            reminderEnabled = true,
            reminderHour = 19,
        )
        assertTrue(text.contains("App: v6.5.0 (code=30)"))
        assertTrue(text.contains("Android API: 35 · ABI: arm64-v8a"))
        assertTrue(text.contains("grammar=469"))
        assertTrue(text.contains("texts=75"))
        assertTrue(text.contains("jpTtsMissing=false"))
        assertTrue(text.contains("SRS Reminder: enabled=true (19:00)"))
        assertFalse(text.contains("password", ignoreCase = true))
        assertFalse(text.contains("apiKey", ignoreCase = true))
    }
}
