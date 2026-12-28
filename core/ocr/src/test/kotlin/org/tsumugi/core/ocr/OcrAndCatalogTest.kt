package org.tsumugi.core.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrAndCatalogTest {

    @Test
    fun `pinned Manga-OCR SHA-256 digests are valid 64-hex strings and verify strictly`() {
        val hexRegex = Regex("^[0-9a-f]{64}$")
        assertTrue(hexRegex.matches(ModelCatalogManager.SHA256_MANGA_OCR_VOCAB))
        assertTrue(hexRegex.matches(ModelCatalogManager.SHA256_MANGA_OCR_ENCODER))
        assertTrue(hexRegex.matches(ModelCatalogManager.SHA256_MANGA_OCR_DECODER))

        assertTrue(
            ModelCatalogManager.verifySha256(
                ModelCatalogManager.SHA256_MANGA_OCR_VOCAB.uppercase(),
                ModelCatalogManager.SHA256_MANGA_OCR_VOCAB,
            )
        )
        assertFalse(
            ModelCatalogManager.verifySha256(
                "0".repeat(64),
                ModelCatalogManager.SHA256_MANGA_OCR_VOCAB,
            )
        )
        assertFalse(ModelCatalogManager.verifySha256("short", "short"))
    }

    @Test
    fun `cleanAozoraHtml strips ruby tags, editorial notes, and extracts main_text`() {
        val raw = """
            <html><body>
            <div class="header">Ignore me</div>
            <div class="main_text">
            <ruby><rb>吾輩</rb><rp>（</rp><rt>わがはい</rt><rp>）</rp></ruby>は猫である。［＃「猫」に傍点］<br/>
            名前はまだ無い。&amp; テスト
            </div>
            <div class="bibliographical_information">Footer</div>
            </body></html>
        """.trimIndent()
        val cleaned = ModelCatalogManager.cleanAozoraHtml(raw)
        assertTrue(cleaned.contains("吾輩は猫である。"))
        assertTrue(cleaned.contains("名前はまだ無い。& テスト"))
        assertFalse(cleaned.contains("わがはい"))
        assertFalse(cleaned.contains("傍点"))
        assertFalse(cleaned.contains("Ignore me"))
        assertFalse(cleaned.contains("Footer"))
    }

    @Test
    fun `MangaOcrEngine repetition guard stops runaway loops without interrupting normal text`() {
        assertFalse(MangaOcrEngine.shouldStopOnRepetition(listOf(2L, 10L, 11L, 12L, 13L, 14L, 15L)))
        // 6 identical tokens in a row -> stop
        assertTrue(MangaOcrEngine.shouldStopOnRepetition(listOf(2L, 42L, 42L, 42L, 42L, 42L, 42L)))
        // 4 identical bigrams in a row -> stop
        assertTrue(MangaOcrEngine.shouldStopOnRepetition(listOf(2L, 10L, 20L, 10L, 20L, 10L, 20L, 10L, 20L)))
    }

    @Test
    fun `pinned HuggingFace commit revisions are immutable 40-hex SHAs and readStreamBounded rejects overflow`() {
        val gitShaRegex = Regex("^[0-9a-f]{40}$")
        assertTrue(gitShaRegex.matches(ModelCatalogManager.HF_REV_MAYOCREAM_VOCAB))
        assertTrue(gitShaRegex.matches(ModelCatalogManager.HF_REV_ONNX_MANGA_OCR))

        val ok = ModelCatalogManager.readStreamBounded(
            "hello".byteInputStream(),
            maxBytes = 10,
            limitMessage = "limit",
        )
        assertEquals("hello", String(ok))

        var threw = false
        try {
            ModelCatalogManager.readStreamBounded(
                ByteArray(32).inputStream(),
                maxBytes = 16,
                limitMessage = "too big",
            )
        } catch (e: IllegalStateException) {
            threw = e.message == "too big"
        }
        assertTrue(threw)
    }
}
