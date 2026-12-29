package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleParserTest {

    @Test
    fun `parseSrt strips BOM, HTML tags, parses timestamps and sorts cues`() {
        val srt = "\uFEFF" + """
            2
            00:00:05,500 --> 00:00:08,000
            <i>今日は</i>いい天気ですね。

            1
            00:00:01,250 --> 00:00:03,750
            おはようございます！
        """.trimIndent()

        val cues = SubtitleParser.parse(srt, "episode01.srt")
        assertEquals(2, cues.size)
        assertEquals(1250L, cues[0].startMs)
        assertEquals(3750L, cues[0].endMs)
        assertEquals("おはようございます！", cues[0].text)
        assertEquals(5500L, cues[1].startMs)
        assertEquals("今日はいい天気ですね。", cues[1].text)
    }

    @Test
    fun `parseAss strips override tags and handles line breaks`() {
        val ass = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:01:02.50,0:01:05.00,Default,,0,0,0,,{\an8}待って！\N行かないで！
        """.trimIndent()

        val cues = SubtitleParser.parse(ass, "anime.ass")
        assertEquals(1, cues.size)
        assertEquals(62_500L, cues[0].startMs)
        assertEquals(65_000L, cues[0].endMs)
        assertEquals("待って！\n行かないで！", cues[0].text)
        assertEquals(cues[0], SubtitleParser.activeCueAt(cues, 63_000L))
        assertNull(SubtitleParser.activeCueAt(cues, 70_000L))
    }
}
