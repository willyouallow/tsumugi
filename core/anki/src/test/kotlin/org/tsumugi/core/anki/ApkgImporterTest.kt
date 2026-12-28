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
}
