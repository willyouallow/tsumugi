package org.tsumugi.feature.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.tsumugi.core.nlp.SubtitleParser

class VideoUiStateTest {

    @Test
    fun `default VideoPlayerUiState starts clean at 1x speed without popup or loop`() {
        val state = VideoPlayerUiState()
        assertEquals(1.0f, state.playbackSpeed)
        assertFalse(state.isLoopingCue)
        assertFalse(state.hideSubtitlesUntilTap)
        assertNull(state.activeCue)
        assertNull(state.popup)
    }

    @Test
    fun `parsed cues integrate cleanly with activeCueAt lookup`() {
        val cues = SubtitleParser.parse(
            """
            1
            00:00:02,000 --> 00:00:04,500
            これはテストです。
            """.trimIndent(),
            "demo.srt",
        )
        val state = VideoPlayerUiState(title = "Demo", cues = cues, activeCue = SubtitleParser.activeCueAt(cues, 3000L))
        assertEquals(1, state.cues.size)
        assertEquals("これはテストです。", state.activeCue?.text)
    }
}
