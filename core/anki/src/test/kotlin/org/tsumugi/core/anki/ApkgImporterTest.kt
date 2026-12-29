package org.tsumugi.core.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ApkgImporterTest {

    @Test
    fun `copyBounded copies streams within entry and total limits`() {
        val payload = ByteArray(4096) { (it % 127).toByte() }
        val out = ByteArrayOutputStream()
        val written = ApkgImporter.copyBounded(
            input = ByteArrayInputStream(payload),
            output = out,
            entryLimit = 8192L,
            totalRemaining = 8192L,
        )
        assertEquals(4096L, written)
        assertEquals(4096, out.size())
    }

    @Test
    fun `copyBounded rejects zip-bomb payloads exceeding entry or total limits`() {
        val bomb = ByteArray(10_000) { 0x41 }
        assertThrows(IllegalStateException::class.java) {
            ApkgImporter.copyBounded(
                input = ByteArrayInputStream(bomb),
                output = ByteArrayOutputStream(),
                entryLimit = 4_096L,
                totalRemaining = 100_000L,
            )
        }
        assertThrows(IllegalStateException::class.java) {
            ApkgImporter.copyBounded(
                input = ByteArrayInputStream(bomb),
                output = ByteArrayOutputStream(),
                entryLimit = 100_000L,
                totalRemaining = 2_048L,
            )
        }
    }

    @Test
    fun `parseNoteFieldsPure extracts expression, reading, sentence, RU gloss, and media paths`() {
        val card = parseNoteFieldsPure(
            rawFields = listOf(
                "<b>食べる[たべる]</b>[sound:taberu.mp3]",
                "タベル",
                "<div>毎日りんごを食べます。</div><img src=\"apple.jpg\">",
                "есть; кушать",
            ),
            mediaPathsByName = mapOf("taberu.mp3" to "/tmp/taberu.mp3", "apple.jpg" to "/tmp/apple.jpg"),
            deckLabel = "Core2k",
            timestamp = 1_700_000_000_000L,
        )
        requireNotNull(card)
        assertEquals("食べる", card.expression)
        assertEquals("たべる", card.reading)
        assertEquals("毎日りんごを食べます。", card.sentenceJp)
        assertEquals("есть; кушать", card.glossRu)
        assertEquals("", card.glossEn)
        assertEquals("/tmp/taberu.mp3", card.audioPath)
        assertEquals("/tmp/apple.jpg", card.imagePath)
    }

    @Test
    fun `parseNoteFieldsPure routes English glosses and rejects non-Japanese notes`() {
        val enCard = parseNoteFieldsPure(
            rawFields = listOf("猫", "ねこ", "cat &amp; kitten"),
            mediaPathsByName = emptyMap(),
            deckLabel = "Kaishi",
            timestamp = 1234L,
        )
        requireNotNull(enCard)
        assertEquals("cat & kitten", enCard.glossEn)
        assertEquals("", enCard.glossRu)

        val nonJp = parseNoteFieldsPure(
            rawFields = listOf("hello", "world"),
            mediaPathsByName = emptyMap(),
            deckLabel = "English",
            timestamp = 1234L,
        )
        assertEquals(null, nonJp)
    }
}
