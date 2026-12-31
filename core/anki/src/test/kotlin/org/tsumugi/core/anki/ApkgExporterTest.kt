package org.tsumugi.core.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.MinedCard

class ApkgExporterTest {

    @Test
    fun `buildTsv emits Anki headers and sanitizes tabs and newlines safely`() {
        val cards = listOf(
            MinedCard(
                entityId = "食べる::たべる",
                expression = "食べる",
                reading = "たべる",
                glossEn = "to eat",
                glossRu = "есть;\nкушать",
                pitchPattern = "2",
                sentenceJp = "朝ごはんを\t食べる。",
            ),
            MinedCard(
                entityId = "猫::ねこ",
                expression = "猫",
                reading = "ねこ",
                glossEn = "cat",
                glossRu = "",
                pitchPattern = "1",
                sentenceJp = "白い猫がいる。",
            ),
        )
        val tsv = ApkgExporter.buildTsv(cards)
        val lines = tsv.trim().lines()
        assertEquals("#separator:tab", lines[0])
        assertEquals("#html:false", lines[1])
        assertEquals(5, lines.size)

        val row1 = lines[3].split("\t")
        assertEquals(6, row1.size)
        assertEquals("食べる", row1[0])
        assertEquals("たべる", row1[1])
        assertEquals("есть; кушать", row1[2])
        assertEquals("朝ごはんを 食べる。", row1[3])
        assertEquals("2", row1[4])
        assertEquals("tsumugi", row1[5])

        // Falls back to glossEn when glossRu is blank
        val row2 = lines[4].split("\t")
        assertEquals("cat", row2[2])
    }

    @Test
    fun `ankiFieldChecksum and stableGuid are deterministic and unsigned`() {
        val csum = ApkgExporter.ankiFieldChecksum("食べる")
        assertTrue(csum > 0L)
        assertEquals(csum, ApkgExporter.ankiFieldChecksum("食べる"))
        assertNotEquals(csum, ApkgExporter.ankiFieldChecksum("飲む"))

        val guid = ApkgExporter.stableGuid("食べる::たべる", 0)
        assertEquals(10, guid.length)
        assertFalse(guid.contains(' '))
        assertEquals(guid, ApkgExporter.stableGuid("食べる::たべる", 0))
    }
}
