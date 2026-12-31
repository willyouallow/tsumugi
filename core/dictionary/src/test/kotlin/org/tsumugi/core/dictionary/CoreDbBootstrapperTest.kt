package org.tsumugi.core.dictionary

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

class CoreDbBootstrapperTest {

    @Test
    fun `sanitizeFtsQuery strips special FTS operators and quotes prefix terms`() {
        assertEquals("\"食べる\"* \"猫\"*", CoreDbBootstrapper.sanitizeFtsQuery("食べる \"猫\"*:(^)"))
        assertEquals("", CoreDbBootstrapper.sanitizeFtsQuery("  \"*():^  "))
    }

    @Test
    fun `expandRadicalVariants maps Kangxi variants and preserves unknown radicals`() {
        assertTrue(CoreDbBootstrapper.expandRadicalVariants("人").containsAll(listOf("人", "亻")))
        assertTrue(CoreDbBootstrapper.expandRadicalVariants("水").containsAll(listOf("水", "氵")))
        assertEquals(listOf("山"), CoreDbBootstrapper.expandRadicalVariants("山"))
    }

    @Test
    fun `cleanupLegacyDatabases removes v1 through v8_7 while preserving active v8_8 DB`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "tsumugi_db_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val old1 = File(dir, "tsumugi_core_v8_6.db").apply { writeText("old") }
            val old2 = File(dir, "tsumugi_core_v8_7.db").apply { writeText("old") }
            val current = File(dir, CoreDbBootstrapper.DB_FILE_NAME).apply { writeText("active") }

            val removed = CoreDbBootstrapper.cleanupLegacyDatabases(dir)
            assertEquals(2, removed)
            assertFalse(old1.exists())
            assertFalse(old2.exists())
            assertTrue(current.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `copyStreamWithProgress streams both raw db and gzip db with monotonic progress`() {
        val payload = ByteArray(256 * 1024) { idx -> (idx % 251).toByte() }
        val dir = File(System.getProperty("java.io.tmpdir"), "tsumugi_stream_${System.nanoTime()}").apply { mkdirs() }
        try {
            // 1. Raw AGP-repacked assets/tsumugi_core.db path
            val rawOut = File(dir, "raw.db")
            val rawProgress = mutableListOf<Float>()
            val rawBytes = CoreDbBootstrapper.copyStreamWithProgress(
                input = ByteArrayInputStream(payload),
                outputFile = rawOut,
                estimatedBytes = payload.size.toLong(),
                onProgress = { rawProgress.add(it) },
            )
            assertEquals(payload.size.toLong(), rawBytes)
            assertArrayEquals(payload, rawOut.readBytes())
            assertTrue("Expected multiple progress ticks for raw db copy", rawProgress.size >= 3)
            assertTrue(rawProgress.zipWithNext().all { (a, b) -> b >= a })
            assertEquals(0.98f, rawProgress.last(), 0.001f)

            // 2. GZIP assets/tsumugi_core.db.gz path
            val gzBytes = ByteArrayOutputStream().apply {
                GZIPOutputStream(this).use { it.write(payload) }
            }.toByteArray()
            val gzOut = File(dir, "gz.db")
            val gzProgress = mutableListOf<Float>()
            GZIPInputStream(ByteArrayInputStream(gzBytes)).use { gzIn ->
                val written = CoreDbBootstrapper.copyStreamWithProgress(
                    input = gzIn,
                    outputFile = gzOut,
                    estimatedBytes = payload.size.toLong(),
                    onProgress = { gzProgress.add(it) },
                )
                assertEquals(payload.size.toLong(), written)
            }
            assertArrayEquals(payload, gzOut.readBytes())
            assertTrue(gzProgress.size >= 3)
            assertEquals(0.98f, gzProgress.last(), 0.001f)
        } finally {
            dir.deleteRecursively()
        }
    }
}
