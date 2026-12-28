package org.tsumugi.feature.library

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.tsumugi.core.model.BookChapter
import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.io.ByteArrayOutputStream

data class ExtractedBook(
    val title: String,
    val author: String,
    val plainText: String,
    val chapters: List<BookChapter>,
    val coverBytes: ByteArray? = null,
    val coverExt: String = "jpg",
)

/**
 * Multi-chapter pure-Kotlin EPUB spine & TOC parser (container.xml -> .opf -> NCX/Nav + chapters + cover).
 * Strips ruby `<rt>` / `<rp>` tags so Tsumugi's adaptive Knowledge Graph furigana takes full control.
 */
object EpubExtractor {

    private val BLOCK_TAGS = setOf(
        "p", "h1", "h2", "h3", "h4", "h5", "h6",
        "div", "section", "article", "blockquote",
        "li", "dt", "dd", "pre", "tr", "figcaption",
        "header", "footer", "main", "aside", "nav",
    )

    private const val MAX_EPUB_ARCHIVE_BYTES = 64L * 1024L * 1024L

    fun extractFromZip(
        inputStream: InputStream,
        mediaId: String,
        fallbackTitle: String,
        cacheDir: File? = null,
    ): ExtractedBook {
        val temp = File.createTempFile("tsumugi-", ".epub", cacheDir)
        try {
            inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        copied += read
                        require(copied <= MAX_EPUB_ARCHIVE_BYTES) {
                            "Файл EPUB превышает лимит 64 МБ"
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            return ZipFile(temp).use { extractBook(it, mediaId, fallbackTitle) }
        } finally {
            temp.delete()
        }
    }

    private fun extractBook(zip: ZipFile, mediaId: String, fallbackTitle: String): ExtractedBook {
        val entries = zip.entries().asSequence().filterNot { it.isDirectory }
            .associateBy { normalizeZipPath(it.name) }
        var remaining = 32 * 1024 * 1024
        fun readEntry(path: String, limit: Int = 4 * 1024 * 1024): ByteArray? {
            val entry = entries[path] ?: return null
            val cap = minOf(limit, remaining)
            require(entry.size <= cap) { "Слишком большой раздел EPUB — $path" }
            val buffer = ByteArray(8192)
            val bytes = ByteArrayOutputStream()
            zip.getInputStream(entry).use { stream ->
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    require(bytes.size() + count <= cap) { "Превышен лимит текста EPUB" }
                    bytes.write(buffer, 0, count)
                }
            }
            remaining -= bytes.size()
            return bytes.toByteArray()
        }
        val containerBytes = entries.keys.firstOrNull { it.equals("META-INF/container.xml", ignoreCase = true) }
            ?.let { readEntry(it) }
        val containerXml = containerBytes?.toString(Charsets.UTF_8)
        val rawOpfPath = containerXml?.let { xml ->
            Jsoup.parse(xml, "", Parser.xmlParser())
                .selectFirst("rootfile")
                ?.attr("full-path")
        }
        val opfPath = rawOpfPath?.let { resolveRelative("", it) }?.takeIf { entries.containsKey(it) }
            ?: rawOpfPath?.let { normalizeZipPath(it) }?.takeIf { entries.containsKey(it) }
            ?: entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }

        var title = fallbackTitle
        var author = ""
        val spinePaths = mutableListOf<String>()
        var coverPath: String? = null
        val tocTitleByHref = mutableMapOf<String, String>()

        if (opfPath != null && entries.containsKey(opfPath)) {
            val baseDir = opfPath.substringBeforeLast('/', "")
            val opfDoc = Jsoup.parse(requireNotNull(readEntry(opfPath)).toString(Charsets.UTF_8), "", Parser.xmlParser())
            opfDoc.selectFirst("dc|title, title")?.text()?.takeIf { it.isNotBlank() }?.let { title = it }
            opfDoc.selectFirst("dc|creator, creator")?.text()?.takeIf { it.isNotBlank() }?.let { author = it }

            val manifestItems = opfDoc.select("manifest > item")
            val manifest = manifestItems.associate { it.attr("id") to it.attr("href") }

            // Cover detection via EPUB3 properties="cover-image" or EPUB2 <meta name="cover">
            val coverId = opfDoc.selectFirst("meta[name=cover]")?.attr("content")
            val coverHref = manifestItems.firstOrNull {
                it.attr("properties").split(Regex("\\s+")).contains("cover-image")
            }?.attr("href")
                ?: coverId?.let { manifest[it] }
                ?: manifestItems.firstOrNull {
                    val mt = it.attr("media-type").lowercase()
                    val href = it.attr("href").lowercase()
                    mt.startsWith("image/") && href.contains("cover")
                }?.attr("href")
            if (coverHref != null) {
                coverPath = resolveExistingEntryPath(entries, baseDir, coverHref)
            }

            // Parse EPUB2 NCX TOC titles (resolving content src relative to NCX file directory)
            val ncxHref = manifestItems.firstOrNull {
                it.attr("media-type").contains("dtbncx") || it.attr("href").endsWith(".ncx", true)
            }?.attr("href")
            if (ncxHref != null) {
                val ncxPath = resolveExistingEntryPath(entries, baseDir, ncxHref)
                val ncxBaseDir = ncxPath?.substringBeforeLast('/', "") ?: baseDir
                ncxPath?.let { readEntry(it) }?.let { ncxBytes ->
                    val ncxDoc = Jsoup.parse(ncxBytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
                    for (np in ncxDoc.select("navPoint")) {
                        val label = np.selectFirst("navLabel > text")?.text()?.trim().orEmpty()
                        val src = np.selectFirst("content")?.attr("src").orEmpty()
                        if (label.isNotBlank() && src.isNotBlank()) {
                            val resolved = resolveExistingEntryPath(entries, ncxBaseDir, src)
                                ?: resolveRelative(ncxBaseDir, src)
                            tocTitleByHref.putIfAbsent(resolved, label)
                        }
                    }
                }
            }

            // Parse EPUB3 Navigation Document TOC titles if present
            val navHref = manifestItems.firstOrNull {
                it.attr("properties").split(Regex("\\s+")).contains("nav")
            }?.attr("href")
            if (navHref != null) {
                val navPath = resolveExistingEntryPath(entries, baseDir, navHref)
                val navBaseDir = navPath?.substringBeforeLast('/', "") ?: baseDir
                navPath?.let { readEntry(it) }?.let { navBytes ->
                    val navDoc = Jsoup.parse(navBytes.toString(Charsets.UTF_8))
                    val tocLinks = navDoc.select("nav[epub|type=toc] a[href], nav#toc a[href], nav a[href]")
                    for (link in tocLinks) {
                        val label = link.text().trim()
                        val href = link.attr("href")
                        if (label.isNotBlank() && href.isNotBlank()) {
                            val resolved = resolveExistingEntryPath(entries, navBaseDir, href)
                                ?: resolveRelative(navBaseDir, href)
                            tocTitleByHref.putIfAbsent(resolved, label)
                        }
                    }
                }
            }

            for (itemRef in opfDoc.select("spine > itemref")) {
                val href = manifest[itemRef.attr("idref")] ?: continue
                val resolved = resolveExistingEntryPath(entries, baseDir, href)
                    ?: resolveRelative(baseDir, href)
                spinePaths.add(resolved)
            }
        }

        val contentPaths = if (spinePaths.isNotEmpty()) {
            spinePaths
        } else {
            entries.keys.filter {
                it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true)
            }.sorted()
        }

        val chapters = mutableListOf<BookChapter>()
        var chIndex = 0
        for (path in contentPaths) {
            val bytes = readEntry(path) ?: continue
            val doc = Jsoup.parse(bytes.toString(Charsets.UTF_8))
            doc.select("rt, rp, script, style, noscript, svg").remove()

            val heading = tocTitleByHref[path]
                ?: doc.selectFirst("h1, h2, h3, title")?.text()?.trim()?.takeIf { it.isNotBlank() }?.take(80)
                ?: "Глава ${chIndex + 1}"

            val paragraphs = extractParagraphs(doc)
            val text = paragraphs.joinToString("\n\n").trim()
            if (text.isNotEmpty()) {
                chapters.add(
                    BookChapter(
                        mediaId = mediaId,
                        chapterIndex = chIndex,
                        title = heading,
                        content = text,
                        charCount = text.length,
                    )
                )
                chIndex += 1
            }
        }

        val fullPlainText = chapters.joinToString("\n\n") { it.content }.ifBlank { fallbackTitle }
        val coverCap = minOf(remaining, 6 * 1024 * 1024).toLong()
        val coverBytes = coverPath?.takeIf {
            val sz = entries[it]?.size ?: -1L
            sz == -1L || sz in 0L..coverCap
        }?.let { readEntry(it, 6 * 1024 * 1024) }
        val coverExt = coverPath?.substringAfterLast('.', "jpg")?.lowercase()?.takeIf {
            it in setOf("jpg", "jpeg", "png", "webp")
        } ?: "jpg"

        return ExtractedBook(
            title = title,
            author = author,
            plainText = fullPlainText,
            chapters = chapters.ifEmpty {
                listOf(BookChapter(mediaId, 0, title, fullPlainText, fullPlainText.length))
            },
            coverBytes = coverBytes,
            coverExt = coverExt,
        )
    }

    fun saveCoverToDisk(filesDir: File, mediaId: String, bytes: ByteArray, ext: String): String {
        val dir = File(filesDir, "book_covers").apply { mkdirs() }
        val file = File(dir, "$mediaId.$ext")
        file.writeBytes(bytes)
        return file.absolutePath
    }

    /**
     * Traverses the DOM tree once in document order, flushing inline runs at block boundaries and `<br>` tags
     * so nested `<div>` / `<p>` / `<section>` / `<ruby>` containers never duplicate text.
     */
    internal fun extractParagraphs(doc: Document): List<String> {
        val root = doc.body() ?: doc
        val paragraphs = mutableListOf<String>()
        extractBlocks(root, paragraphs)
        return paragraphs
    }

    private fun extractBlocks(element: Element, out: MutableList<String>) {
        val inlineBuf = StringBuilder()

        fun flushInline() {
            if (inlineBuf.isEmpty()) return
            val cleaned = inlineBuf.toString()
                .replace(Regex("[ \\t\\r\\n]+"), " ")
                .trim()
            inlineBuf.clear()
            if (cleaned.isNotEmpty()) {
                out.add(cleaned)
            }
        }

        fun visitInline(el: Element) {
            for (child in el.childNodes()) {
                when (child) {
                    is TextNode -> inlineBuf.append(child.wholeText)
                    is Element -> {
                        val tag = child.tagName().lowercase()
                        when {
                            tag == "br" -> flushInline()
                            tag in BLOCK_TAGS -> {
                                flushInline()
                                extractBlocks(child, out)
                            }
                            else -> visitInline(child)
                        }
                    }
                }
            }
        }

        for (child in element.childNodes()) {
            when (child) {
                is TextNode -> inlineBuf.append(child.wholeText)
                is Element -> {
                    val tag = child.tagName().lowercase()
                    when {
                        tag == "br" -> flushInline()
                        tag in BLOCK_TAGS -> {
                            flushInline()
                            extractBlocks(child, out)
                        }
                        else -> visitInline(child)
                    }
                }
            }
        }
        flushInline()
    }

    private fun resolveExistingEntryPath(
        entries: Map<String, ZipEntry>,
        baseDir: String,
        href: String,
    ): String? {
        val decoded = resolveRelative(baseDir, href)
        if (entries.containsKey(decoded)) return decoded
        val raw = resolveRelativeRaw(baseDir, href)
        if (entries.containsKey(raw)) return raw
        return null
    }

    internal fun resolveRelative(baseDir: String, href: String): String {
        val stripped = href.substringBefore('#').substringBefore('?').replace('\\', '/').trim()
        if (stripped.isEmpty()) return normalizeZipPath(baseDir)
        val decoded = runCatching {
            URLDecoder.decode(stripped.replace("+", "%2B"), Charsets.UTF_8.name())
        }.getOrDefault(stripped)
        val combined = when {
            decoded.startsWith("/") -> decoded.trimStart('/')
            baseDir.isEmpty() -> decoded
            else -> "$baseDir/$decoded"
        }
        return normalizeZipPath(combined)
    }

    private fun resolveRelativeRaw(baseDir: String, href: String): String {
        val stripped = href.substringBefore('#').substringBefore('?').replace('\\', '/').trim()
        if (stripped.isEmpty()) return normalizeZipPath(baseDir)
        val combined = when {
            stripped.startsWith("/") -> stripped.trimStart('/')
            baseDir.isEmpty() -> stripped
            else -> "$baseDir/$stripped"
        }
        return normalizeZipPath(combined)
    }

    internal fun normalizeZipPath(path: String): String {
        val stack = ArrayDeque<String>()
        for (seg in path.replace('\\', '/').split('/')) {
            when {
                seg.isEmpty() || seg == "." -> Unit
                seg == ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(seg)
            }
        }
        return stack.joinToString("/")
    }
}
