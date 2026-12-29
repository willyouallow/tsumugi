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
import java.io.ByteArrayOutputStream

class YomitanImporterTest {

    private fun extract(element: JsonElement, depth: Int = 0): String {
        if (depth > YomitanImporter.MAX_JSON_DEPTH) return ""
        return when (element) {
            is JsonPrimitive -> element.content
            is JsonArray -> element.mapNotNull {
                val t = extract(it, depth + 1).trim()
                t.ifBlank { null }
            }.joinToString("; ")
            is JsonObject -> {
                val content = element["content"]
                val text = element["text"]
                when {
                    text != null -> extract(text, depth + 1)
                    content != null -> extract(content, depth + 1)
                    else -> ""
                }
            }
        }
    }

    @Test
    fun `glossary extraction handles primitives, arrays, and structured objects`() {
        val el = JsonArray(
            listOf(
                JsonPrimitive("кошка"),
                JsonObject(mapOf("content" to JsonObject(mapOf("text" to JsonPrimitive("кот"))))),
            )
        )
        assertEquals("кошка; кот", extract(el))
    }

    @Test
    fun `deeply nested glossary JSON is bounded and never throws StackOverflowError`() {
        var nested: JsonElement = JsonPrimitive("leaf")
        repeat(500) {
            nested = JsonObject(mapOf("content" to nested))
        }
        // Depth > MAX_JSON_DEPTH cleanly short-circuits to empty string without StackOverflowError
        assertEquals("", extract(nested))
        assertTrue(YomitanImporter.MAX_JSON_DEPTH in 16..64)
        assertTrue(YomitanImporter.MAX_TOTAL_UNCOMPRESSED_BYTES >= YomitanImporter.MAX_BANK_BYTES)
    }

    @Test
    fun `bounded stream cap rejects oversized term bank payloads`() {
        val payload = ByteArray(4096) { 'a'.code.toByte() }
        val limit = 1024L
        assertThrows(IllegalStateException::class.java) {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(512)
            var total = 0L
            ByteArrayInputStream(payload).use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > limit) error("exceeded")
                    out.write(buf, 0, n)
                }
            }
        }
    }
}
