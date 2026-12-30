package org.tsumugi.core.dictionary

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.tsumugi.core.knowledge.KnowledgeDao
import org.tsumugi.core.knowledge.TsumugiUserDatabase
import org.tsumugi.core.knowledge.YomitanTermEntity
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

data class YomitanImportResult(
    val dictName: String,
    val importedEntries: Int,
)

/**
 * Streaming, transaction-safe importer for standard Yomitan (.zip) dictionaries
 * (`index.json` + `term_bank_*.json`).
 *
 * Processes one bounded `term_bank_*.json` file at a time from a temp ZipFile inside a Room
 * transaction so any error rolls back cleanly and preserves any previously imported version.
 */
@Singleton
class YomitanImporter @Inject constructor(
    private val database: TsumugiUserDatabase,
    private val knowledgeDao: KnowledgeDao,
) {
    companion object {
        internal const val MAX_ZIP_BYTES = 128L * 1024L * 1024L              // 128 MB compressed
        internal const val MAX_BANK_BYTES = 24L * 1024L * 1024L              // 24 MB per term_bank
        internal const val MAX_TOTAL_UNCOMPRESSED_BYTES = 256L * 1024L * 1024L // 256 MB total uncompressed
        internal const val MAX_INDEX_BYTES = 2L * 1024L * 1024L              // 2 MB
        internal const val MAX_JSON_DEPTH = 32

        internal fun readBoundedUtf8(input: InputStream, maxBytes: Long): Pair<String, Long> {
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    error("Файл словаря превышает безопасный лимит чтения (${maxBytes / (1024 * 1024)} МБ)")
                }
                baos.write(buf, 0, read)
            }
            return baos.toString(Charsets.UTF_8.name()) to total
        }

        internal fun extractGlossaryText(element: JsonElement, depth: Int = 0): String {
            if (depth > MAX_JSON_DEPTH) return ""
            return when (element) {
                is JsonPrimitive -> element.content
                is JsonArray -> element.mapNotNull {
                    val t = extractGlossaryText(it, depth + 1).trim()
                    t.ifBlank { null }
                }.joinToString("; ")
                is JsonObject -> {
                    val content = element["content"]
                    val text = element["text"]
                    when {
                        text != null -> extractGlossaryText(text, depth + 1)
                        content != null -> extractGlossaryText(content, depth + 1)
                        else -> ""
                    }
                }
            }
        }
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun importZip(inputStream: InputStream): YomitanImportResult = withContext(Dispatchers.IO) {
        val tempFile = File.createTempFile("tsumugi_yomitan_", ".zip")
        try {
            tempFile.outputStream().use { out ->
                val buf = ByteArray(32 * 1024)
                var copied = 0L
                while (true) {
                    val read = inputStream.read(buf)
                    if (read <= 0) break
                    copied += read
                    if (copied > MAX_ZIP_BYTES) {
                        error("Архив Yomitan превышает лимит ${MAX_ZIP_BYTES / (1024 * 1024)} МБ")
                    }
                    out.write(buf, 0, read)
                }
            }

            var dictName = "Yomitan Dictionary"
            var totalImported = 0
            var totalUncompressed = 0L

            ZipFile(tempFile).use { zip ->
                val entries = zip.entries().toList().filter { !it.isDirectory }
                val indexEntry = entries.firstOrNull { it.name.endsWith("index.json") }
                if (indexEntry != null) {
                    val (text, readBytes) = zip.getInputStream(indexEntry).use { readBoundedUtf8(it, MAX_INDEX_BYTES) }
                    totalUncompressed += readBytes
                    val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                    obj?.get("title")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let {
                        dictName = it
                    }
                }

                val bankEntries = entries
                    .filter { it.name.contains("term_bank_") && it.name.endsWith(".json") }
                    .sortedBy { it.name }
                if (bankEntries.isEmpty()) {
                    error("В архиве не найдены файлы term_bank_*.json")
                }

                // Atomic swap inside a transaction: if anything fails or 0 entries parse, old dictionary stays intact!
                database.withTransaction {
                    var clearedOld = false
                    val batch = ArrayList<YomitanTermEntity>(1500)

                    for (bankEntry in bankEntries) {
                        val remaining = MAX_TOTAL_UNCOMPRESSED_BYTES - totalUncompressed
                        if (remaining <= 0L) {
                            error("Распакованный словарь Yomitan превышает лимит ${MAX_TOTAL_UNCOMPRESSED_BYTES / (1024 * 1024)} МБ")
                        }
                        val (bankText, readBytes) = zip.getInputStream(bankEntry).use {
                            readBoundedUtf8(it, minOf(MAX_BANK_BYTES, remaining))
                        }
                        totalUncompressed += readBytes
                        val arr = runCatching { json.parseToJsonElement(bankText).jsonArray }.getOrNull() ?: continue
                        for (rowEl in arr) {
                            val row = runCatching { rowEl.jsonArray }.getOrNull() ?: continue
                            if (row.size < 6) continue
                            val expression = runCatching { row[0].jsonPrimitive.content }.getOrNull().orEmpty()
                            val reading = runCatching { row[1].jsonPrimitive.content }.getOrNull().orEmpty()
                            val pos = runCatching { row[2].jsonPrimitive.content }.getOrNull().orEmpty()
                            val score = runCatching { row[4].jsonPrimitive.intOrNull }.getOrNull() ?: 0
                            val defText = runCatching { extractGlossaryText(row[5]).trim() }.getOrNull().orEmpty()
                            if (expression.isBlank() || defText.isBlank()) continue

                            batch.add(
                                YomitanTermEntity(
                                    dictName = dictName,
                                    expression = expression,
                                    reading = reading,
                                    pos = pos,
                                    definition = defText.take(1200),
                                    score = score,
                                )
                            )
                            if (batch.size >= 1500) {
                                if (!clearedOld) {
                                    knowledgeDao.deleteYomitanDict(dictName)
                                    clearedOld = true
                                }
                                knowledgeDao.insertYomitanTerms(batch)
                                totalImported += batch.size
                                batch.clear()
                            }
                        }
                    }

                    if (batch.isNotEmpty()) {
                        if (!clearedOld) {
                            knowledgeDao.deleteYomitanDict(dictName)
                            clearedOld = true
                        }
                        knowledgeDao.insertYomitanTerms(batch)
                        totalImported += batch.size
                    }
                    if (totalImported == 0) {
                        error("В архиве Yomitan не удалось прочитать ни одной словарной статьи")
                    }
                }
            }

            YomitanImportResult(dictName = dictName, importedEntries = totalImported)
        } finally {
            tempFile.delete()
        }
    }
}
