package org.tsumugi.feature.library

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubExtractorTest {

    @Test
    fun resolveRelativeHandlesParentTraversalAndEncoding() {
        assertEquals("Text/ch01.xhtml", EpubExtractor.resolveRelative("OEBPS", "../Text/ch01.xhtml"))
        assertEquals("Text/ch01.xhtml", EpubExtractor.resolveRelative("OEBPS/meta", "../../Text/./ch01.xhtml#sec1"))
        assertEquals("OEBPS/Text/ch 01.xhtml", EpubExtractor.resolveRelative("OEBPS", "Text/ch%2001.xhtml?v=1"))
        assertEquals("OEBPS/ch+01.xhtml", EpubExtractor.resolveRelative("OEBPS", "ch+01.xhtml"))
        assertEquals("Text/root.xhtml", EpubExtractor.resolveRelative("OEBPS/nested", "/Text/root.xhtml"))
        assertEquals("ch01.xhtml", EpubExtractor.resolveRelative("", "./ch01.xhtml"))
    }

    @Test
    fun nestedDivsAndRubyDoNotDuplicateText() {
        val chapterXhtml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml">
              <head><title>第一章</title></head>
              <body>
                <div class="wrapper">
                  <div class="inner-header"><h1>第一章 始まり</h1></div>
                  <div class="outer-box">
                    <div class="nested-line">
                      <ruby><rb>吾輩</rb><rp>（</rp><rt>わがはい</rt><rp>）</rp></ruby>は<ruby>猫<rt>ねこ</rt></ruby>である。
                    </div>
                    <div class="mixed">
                      直接の文です。
                      <p>段落の中の文です。</p>
                      改行前<br/>改行後
                    </div>
                  </div>
                </div>
              </body>
            </html>
        """.trimIndent()

        val epubBytes = buildZip(
            "META-INF/container.xml" to containerXml("OEBPS/content.opf"),
            "OEBPS/content.opf" to opfXml(
                title = "テスト小説",
                author = "夏目漱石",
                manifest = """<item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>""",
                spine = """<itemref idref="ch1"/>""",
            ),
            "OEBPS/ch1.xhtml" to chapterXhtml,
        )

        val book = EpubExtractor.extractFromZip(ByteArrayInputStream(epubBytes), "media_1", "Fallback")
        assertEquals("テスト小説", book.title)
        assertEquals("夏目漱石", book.author)
        assertEquals(1, book.chapters.size)

        val content = book.chapters.first().content
        assertEquals(1, countOccurrences(content, "第一章 始まり"))
        assertEquals(1, countOccurrences(content, "吾輩は猫である。"))
        assertEquals(1, countOccurrences(content, "直接の文です。"))
        assertEquals(1, countOccurrences(content, "段落の中の文です。"))
        assertEquals(1, countOccurrences(content, "改行前"))
        assertEquals(1, countOccurrences(content, "改行後"))
        assertFalse("Ruby <rt> readings must be stripped", content.contains("わがはい"))
        assertFalse("Ruby <rt> readings must be stripped", content.contains("ねこ"))
        assertFalse("Ruby <rp> parentheses must be stripped", content.contains("（"))
    }

    @Test
    fun relativeParentTraversalAcrossOpfSpineNcxAndCoverWorks() {
        val coverPayload = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
        val epubBytes = buildZip(
            "META-INF/container.xml" to containerXml("OEBPS/meta/content.opf"),
            "OEBPS/meta/content.opf" to opfXml(
                title = "相対パス本",
                author = "著者",
                manifest = """
                    <item id="ncx" href="../toc/toc.ncx" media-type="application/x-dtbncx+xml"/>
                    <item id="cover-img" href="../Images/book_cover.png" media-type="image/png" properties="cover-image"/>
                    <item id="c1" href="../Text/ch01.xhtml" media-type="application/xhtml+xml"/>
                    <item id="c2" href="../../Extra/./chapter%2002.xhtml#top" media-type="application/xhtml+xml"/>
                """.trimIndent(),
                spine = """
                    <itemref idref="c1"/>
                    <itemref idref="c2"/>
                """.trimIndent(),
            ),
            "OEBPS/toc/toc.ncx" to """
                <?xml version="1.0" encoding="UTF-8"?>
                <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/">
                  <navMap>
                    <navPoint id="p1"><navLabel><text>プロローグ</text></navLabel><content src="../Text/ch01.xhtml#start"/></navPoint>
                    <navPoint id="p2"><navLabel><text>第二章</text></navLabel><content src="../../Extra/chapter%2002.xhtml"/></navPoint>
                  </navMap>
                </ncx>
            """.trimIndent(),
            "OEBPS/Images/book_cover.png" to coverPayload,
            "OEBPS/Text/ch01.xhtml" to "<html><body><p>最初の章の本文です。</p></body></html>",
            "Extra/chapter 02.xhtml" to "<html><body><div>次の章の本文です。</div></body></html>",
        )

        val book = EpubExtractor.extractFromZip(ByteArrayInputStream(epubBytes), "media_2", "Fallback")
        assertEquals(2, book.chapters.size)
        assertEquals("プロローグ", book.chapters[0].title)
        assertEquals("最初の章の本文です。", book.chapters[0].content)
        assertEquals("第二章", book.chapters[1].title)
        assertEquals("次の章の本文です。", book.chapters[1].content)
        assertEquals("png", book.coverExt)
        assertArrayEquals(coverPayload, book.coverBytes)
    }

    @Test
    fun fullMultiChapterExtractionDoesNotTruncateAt8000Chars() {
        val paraUnit = "春の風が静かに吹いて、桜の花びらが川の水面に浮かんでいた。"
        val ch1Body = (1..360).joinToString("") { "<p>[$it]$paraUnit</p>" } // > 11,500 chars
        val ch2Body = (1..340).joinToString("") { "<p>[B$it]$paraUnit</p>" } // > 11,000 chars
        val ch3Short = "<p>終わり。</p>" // short epilogue < 20 chars must not be dropped
        val coverOnly = "<html><head><title>Cover</title></head><body><div><img src=\"cover.jpg\"/></div></body></html>"

        val epubBytes = buildZip(
            "META-INF/container.xml" to containerXml("content.opf"),
            "content.opf" to opfXml(
                title = "長編テスト",
                author = "紡ぎ",
                manifest = """
                    <item id="cov" href="cover.xhtml" media-type="application/xhtml+xml"/>
                    <item id="c1" href="c1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="c2" href="c2.xhtml" media-type="application/xhtml+xml"/>
                    <item id="c3" href="c3.xhtml" media-type="application/xhtml+xml"/>
                """.trimIndent(),
                spine = """
                    <itemref idref="cov"/>
                    <itemref idref="c1"/>
                    <itemref idref="c2"/>
                    <itemref idref="c3"/>
                """.trimIndent(),
            ),
            "cover.xhtml" to coverOnly,
            "c1.xhtml" to "<html><body><h1>第一話</h1>$ch1Body</body></html>",
            "c2.xhtml" to "<html><body><h1>第二話</h1>$ch2Body</body></html>",
            "c3.xhtml" to "<html><body>$ch3Short</body></html>",
        )

        val book = EpubExtractor.extractFromZip(ByteArrayInputStream(epubBytes), "media_3", "Fallback")
        assertEquals("Image-only cover XHTML should be skipped while keeping all 3 text chapters", 3, book.chapters.size)
        assertTrue("Chapter 1 should not be truncated past 8,000 chars", book.chapters[0].content.length > 11_000)
        assertTrue("Chapter 1 tail must be preserved", book.chapters[0].content.contains("[360]"))
        assertTrue("Chapter 2 should not be truncated", book.chapters[1].content.length > 11_000)
        assertTrue("Chapter 2 tail must be preserved", book.chapters[1].content.contains("[B340]"))
        assertEquals("終わり。", book.chapters[2].content)
        assertEquals(book.chapters[0].content.length, book.chapters[0].charCount)

        // ExtractedBook.plainText must contain full multi-chapter content with no 8,000-char cap
        assertTrue("plainText must exceed 22,000 chars", book.plainText.length > 22_000)
        assertTrue(book.plainText.contains("[360]"))
        assertTrue(book.plainText.contains("[B340]"))
        assertTrue(book.plainText.endsWith("終わり。"))
    }

    @Test
    fun ignoresLargeImagesAndLimitsChapterSize() {
        val large = ByteArray(5 * 1024 * 1024)
        val zip = buildZip("photo.png" to large, "one.xhtml" to "<p>はじめての本</p>")
        val book = EpubExtractor.extractFromZip(ByteArrayInputStream(zip), "id", "fallback")
        assertTrue(book.plainText.contains("はじめて"))
        val badZip = buildZip("one.xhtml" to large)
        assertTrue(runCatching {
            EpubExtractor.extractFromZip(ByteArrayInputStream(badZip), "id", "fallback")
        }.exceptionOrNull() is IllegalArgumentException)
    }

    private fun countOccurrences(haystack: String, needle: String): Int {
        var count = 0
        var idx = 0
        while (true) {
            val found = haystack.indexOf(needle, idx)
            if (found < 0) return count
            count += 1
            idx = found + needle.length
        }
    }

    private fun containerXml(opfPath: String): String = """
        <?xml version="1.0" encoding="UTF-8"?>
        <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
          <rootfiles>
            <rootfile full-path="$opfPath" media-type="application/oebps-package+xml"/>
          </rootfiles>
        </container>
    """.trimIndent()

    private fun opfXml(title: String, author: String, manifest: String, spine: String): String = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>$title</dc:title>
            <dc:creator>$author</dc:creator>
          </metadata>
          <manifest>$manifest</manifest>
          <spine>$spine</spine>
        </package>
    """.trimIndent()

    private fun buildZip(vararg entries: Pair<String, Any>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                when (data) {
                    is String -> zos.write(data.toByteArray(Charsets.UTF_8))
                    is ByteArray -> zos.write(data)
                    else -> error("Unsupported zip test data")
                }
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
