package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KanjiStrokeData

class ExtraNlpEnginesTest {

    @Test
    fun `kanji stroke engine parses SVG path and verifies correct vs reversed strokes`() {
        val pts = KanjiStrokeEngine.parseSvgPath("M15,55c20,0,60,0,80,0")
        assertTrue(pts.size >= 10)

        // Horizontal left-to-right reference vector for 一
        val ref = listOf(14, 50, 38, 50, 62, 50, 86, 50)
        val goodDraw = listOf(Point2D(20f, 100f), Point2D(100f, 100f), Point2D(175f, 100f))
        val reversedDraw = listOf(Point2D(175f, 100f), Point2D(100f, 100f), Point2D(20f, 100f))

        val ok = KanjiStrokeEngine.verifyUserStroke(goodDraw, canvasSize = 200f, referenceVector = ref)
        val bad = KanjiStrokeEngine.verifyUserStroke(reversedDraw, canvasSize = 200f, referenceVector = ref)

        assertTrue("Expected left-to-right stroke to match", ok.matched)
        assertFalse("Expected reversed stroke to fail", bad.matched)
        assertTrue("Expected wrongDirection flag on reversed stroke", bad.wrongDirection)
    }

    @Test
    fun `kanji handwriting recognizer distinguishes 一 from 十`() {
        val ichi = KanjiStrokeData("一", 1, "KANJI", listOf("M15,55L95,55"), listOf(listOf(14, 50, 38, 50, 62, 50, 86, 50)))
        val juu = KanjiStrokeData(
            "十", 2, "KANJI",
            listOf("M15,50L95,50", "M55,15L55,95"),
            listOf(listOf(14, 46, 38, 46, 62, 46, 86, 46), listOf(50, 14, 50, 38, 50, 62, 50, 86)),
        )
        val userCross = listOf(
            listOf(Point2D(30f, 95f), Point2D(170f, 95f)),
            listOf(Point2D(100f, 25f), Point2D(100f, 175f)),
        )
        val matches = KanjiStrokeEngine.recognizeCharacter(userCross, canvasSize = 200f, candidates = listOf(ichi, juu))
        assertEquals("十", matches.first().literal)
    }

    @Test
    fun `grammar detector finds contextual grammar points in real Japanese sentence`() {
        val catalog = listOf(
            GrammarPoint("te_shimau", 4, "〜てしまう", "V-て+しまう", "Aspect", "", "", "", "", "[てで]しま(?:う|った)", emptyList()),
            GrammarPoint("noni", 4, "〜のに", "Clause+のに", "Contrast", "", "", "", "", "のに", emptyList()),
        )
        val hits = GrammarDetector.detect("雨が降っているのに、二時間も経ってしまった。", catalog)
        assertEquals(2, hits.size)
        assertTrue(hits.any { it.grammar.id == "te_shimau" })
        assertTrue(hits.any { it.grammar.id == "noni" })
    }

    @Test
    fun `subtitle parser parses both SRT and ASS formats cleanly`() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,200
            今日はいい天気です。

            2
            00:00:05,000 --> 00:00:08,000
            <i>公園へ行きましょう。</i>
        """.trimIndent()
        val srtCues = SubtitleParser.parse(srt, "ep01.srt")
        assertEquals(2, srtCues.size)
        assertEquals(1500L, srtCues[0].startMs)
        assertEquals("公園へ行きましょう。", srtCues[1].text)

        val ass = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.50,0:00:06.00,Default,,0,0,0,,{\an8}最終電車に乗るたび\N街の灯りを眺める。
        """.trimIndent()
        val assCues = SubtitleParser.parse(ass, "ep01.ass")
        assertEquals(1, assCues.size)
        assertEquals(2500L, assCues[0].startMs)
        assertEquals("最終電車に乗るたび\n街の灯りを眺める。", assCues[0].text)
    }
}
