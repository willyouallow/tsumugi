package org.tsumugi.feature.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.AppThemeMode
import org.tsumugi.core.model.FuriganaMode
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.ReaderOrientation
import org.tsumugi.core.model.TextToken

class ReaderHtmlAndYoutubeTest {

    @Test
    fun `ReaderHtmlBuilder escapes XSS, supports vertical-rl, and obeys fluencyMode`() {
        val tokens = listOf(
            TextToken("猫", "猫", "ねこ", 0, 1, isContentWord = true, status = KnowledgeStatus.NEW),
            TextToken("犬", "犬", "いぬ", 1, 2, isContentWord = true, status = KnowledgeStatus.KNOWN),
        )
        val html = ReaderHtmlBuilder.buildHtml(
            titleJp = "<script>alert(1)</script>猫の本",
            rawText = "猫犬",
            tokens = tokens,
            orientation = ReaderOrientation.VERTICAL_RL,
            furiganaMode = FuriganaMode.SMART_ADAPTIVE,
            themeMode = AppThemeMode.E_INK,
            fontSizeSp = 22,
            highlightIPlusOne = true,
            fluencyMode = false,
        )
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("writing-mode: vertical-rl"))
        assertTrue(html.contains("tok-new"))
        assertTrue(html.contains("tok-known"))
        assertTrue(html.contains("<rt>ねこ</rt>"))

        val fluentHtml = ReaderHtmlBuilder.buildHtml(
            titleJp = "本",
            rawText = "猫犬",
            tokens = tokens,
            orientation = ReaderOrientation.HORIZONTAL_TB,
            furiganaMode = FuriganaMode.NONE,
            themeMode = AppThemeMode.WASHI_LIGHT,
            fontSizeSp = 20,
            highlightIPlusOne = false,
            fluencyMode = true,
        )
        assertTrue(fluentHtml.contains("writing-mode: horizontal-tb"))
        assertFalse(fluentHtml.contains("border-left: 1.5px dotted"))
        assertFalse(fluentHtml.contains("underline dotted"))
    }

    @Test
    fun `parseYoutubeCaptionPayload parses XML TimedText formats cleanly`() {
        val xml = """
            <transcript>
              <text start="1.5" dur="2.0">こんにちは&amp;ようこそ</text>
              <text start="4.0" dur="3.0">日本語の勉強</text>
            </transcript>
        """.trimIndent()
        val xmlCues = parseYoutubeCaptionPayload(xml)
        assertEquals(2, xmlCues.size)
        assertEquals(1500L, xmlCues[0].startMs)
        assertEquals("こんにちは&ようこそ", xmlCues[0].text)
        assertEquals(4000L, xmlCues[1].startMs)
        assertEquals("日本語の勉強", xmlCues[1].text)
    }

    @Test
    fun `decodeHtmlEntities decodes named and numeric entities safely`() {
        assertEquals("A & B < C > \"D\" 'E'", decodeHtmlEntities("A &amp; B &lt; C &gt; &quot;D&quot; &#39;E&#39;"))
    }

    @Test
    fun `ReaderHtmlBuilder binds opening quote, verb stem, and auxiliary endings inside nowrap bunsetsu`() {
        val tokens = listOf(
            TextToken("「", "「", null, 0, 1, isContentWord = false),
            TextToken("見", "見る", "み", 1, 2, isContentWord = true, status = KnowledgeStatus.NEW),
            TextToken("まし", "ます", null, 2, 4, isContentWord = false),
            TextToken("た", "た", null, 4, 5, isContentWord = false),
            TextToken("。", "。", null, 5, 6, isContentWord = false),
            TextToken("」", "」", null, 6, 7, isContentWord = false),
        )
        val html = ReaderHtmlBuilder.buildHtml(
            titleJp = "テスト",
            rawText = "「見ました。」",
            tokens = tokens,
            orientation = ReaderOrientation.HORIZONTAL_TB,
            furiganaMode = FuriganaMode.ALWAYS,
            themeMode = AppThemeMode.WASHI_LIGHT,
            fontSizeSp = 20,
            highlightIPlusOne = false,
        )
        assertTrue(html.contains(".bunsetsu, .tok, .fn"))
        assertTrue(html.contains("overflow-wrap: break-word"))
        assertFalse(html.contains("overflow-wrap: anywhere"))
        assertTrue(html.contains("<span class=\"bunsetsu\">"))
        assertTrue(html.contains("&#8288;"))
    }

    @Test
    fun `read aloud paragraph splitter maps scroll percent to accurate starting paragraph`() {
        val text = "第一段落のテスト。\n\n第二段落の少し長い文章です。\n\n第三段落の終わり。"
        val paras = ReaderViewModel.splitReadAloudParagraphs(text)
        assertEquals(3, paras.size)
        assertEquals(0, ReaderViewModel.startParagraphIndexForScroll(paras, 0f))
        assertEquals(1, ReaderViewModel.startParagraphIndexForScroll(paras, 0.45f))
        assertEquals(2, ReaderViewModel.startParagraphIndexForScroll(paras, 0.95f))
    }
}
