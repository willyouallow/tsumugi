package org.tsumugi.feature.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MangaArchiveHelpersTest {

    @Test
    fun `parseMokuroJsonPure parses pages, coordinates, and joined lines while skipping empty blocks`() {
        val raw = """
            {
              "pages": [
                {
                  "img_width": 1200,
                  "img_height": 1800,
                  "blocks": [
                    {"box": [10, 20, 110, 220], "lines": ["おはよう", "ございます"]},
                    {"box": [0, 0, 5, 5], "lines": ["   "]},
                    {"box": [1, 2], "lines": ["invalid box"]}
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = parseMokuroJsonPure(raw)
        assertEquals(1, parsed.size)
        val page = requireNotNull(parsed[0])
        assertEquals(1200, page.imgWidth)
        assertEquals(1800, page.imgHeight)
        assertEquals(1, page.blocks.size)
        assertEquals("おはようございます", page.blocks[0].text)
        assertEquals(10, page.blocks[0].xmin)
        assertEquals(220, page.blocks[0].ymax)
    }

    @Test
    fun `isMangaImageName filters extensions and rejects __MACOSX metadata`() {
        assertTrue(isMangaImageName("vol1/page01.jpg"))
        assertTrue(isMangaImageName("002.WEBP"))
        assertFalse(isMangaImageName("__MACOSX/._001.jpg"))
        assertFalse(isMangaImageName("book.mokuro"))
    }

    @Test
    fun `naturalMangaSortKey orders numbered pages numerically`() {
        val sorted = listOf("page10.jpg", "page2.jpg", "page1.jpg", "page100.jpg")
            .sortedBy { naturalMangaSortKey(it) }
        assertEquals(listOf("page1.jpg", "page2.jpg", "page10.jpg", "page100.jpg"), sorted)
    }

    @Test
    fun `pruneMangaCacheDir evicts oldest archives while preserving active file`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "tsumugi_manga_lru_${System.nanoTime()}").apply { mkdirs() }
        try {
            val f1 = File(dir, "old1.cbz").apply { writeBytes(ByteArray(100)); setLastModified(1000L) }
            val f2 = File(dir, "old2.cbz").apply { writeBytes(ByteArray(100)); setLastModified(2000L) }
            val active = File(dir, "active.cbz").apply { writeBytes(ByteArray(100)); setLastModified(3000L) }

            val removed = pruneMangaCacheDir(dir, activeFileName = "active.cbz", maxBytes = 250L, maxFiles = 2)
            assertEquals(1, removed)
            assertFalse(f1.exists())
            assertTrue(f2.exists())
            assertTrue(active.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
