package org.tsumugi.core.dictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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
    fun `cleanupLegacyDatabases removes v1 through v8_4 while preserving active v8_5 DB`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "tsumugi_db_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val old1 = File(dir, "tsumugi_core_v8_3.db").apply { writeText("old") }
            val old2 = File(dir, "tsumugi_core_v8_4.db").apply { writeText("old") }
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
}
