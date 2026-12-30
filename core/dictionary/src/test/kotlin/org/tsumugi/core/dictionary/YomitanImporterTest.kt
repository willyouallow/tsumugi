package org.tsumugi.core.dictionary

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class YomitanImporterTest {

    @Test
    fun `production extractGlossaryText handles primitives, arrays, and nested structured objects`() {
        val el = JsonArray(
            listOf(
                JsonPrimitive("кошка"),
                JsonObject(mapOf("content" to JsonObject(mapOf("text" to JsonPrimitive("кот"))))),
                JsonObject(mapOf("ignored" to JsonPrimitive("skip"))),
            )
        )
        assertEquals("кошка; кот", YomitanImporter.extractGlossaryText(el))
    }

    @Test
    fun `production extractGlossaryText caps recursion depth and never throws StackOverflowError`() {
        var nested: JsonElement = JsonPrimitive("leaf")
        repeat(500) {
            nested = JsonObject(mapOf("content" to nested))
        }
        assertEquals("", YomitanImporter.extractGlossaryText(nested))
        assertTrue(YomitanImporter.MAX_JSON_DEPTH in 16..64)
        assertTrue(YomitanImporter.MAX_TOTAL_UNCOMPRESSED_BYTES >= YomitanImporter.MAX_BANK_BYTES)
    }

    @Test
    fun `production readBoundedUtf8 reads within limit and rejects oversized streams`() {
        val sample = "食べる・日本語".toByteArray(Charsets.UTF_8)
        val (decoded, count) = YomitanImporter.readBoundedUtf8(ByteArrayInputStream(sample), 1024L)
        assertEquals("食べる・日本語", decoded)
        assertEquals(sample.size.toLong(), count)

        val oversized = ByteArray(4096) { 'a'.code.toByte() }
        assertThrows(IllegalStateException::class.java) {
            YomitanImporter.readBoundedUtf8(ByteArrayInputStream(oversized), 1024L)
        }
    }
}
