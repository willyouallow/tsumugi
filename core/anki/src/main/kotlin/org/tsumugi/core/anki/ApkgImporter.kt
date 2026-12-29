package org.tsumugi.core.anki

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.tsumugi.core.model.MinedCard
import org.tsumugi.core.nlp.KanaUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure-Kotlin direct Anki `.apkg` deck importer (works 100% standalone without AnkiDroid installed).
 *
 * Parses standard `.apkg` ZIP archives (`collection.anki21` / `collection.anki2`), extracts embedded
 * audio/image media (`media` JSON map), intelligently identifies Japanese expression, kana reading,
 * meaning, and example sentence fields, and builds ready [MinedCard] objects for Tsumugi's FSRS-5.
 */
@Singleton
class ApkgImporter @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    data class ImportResult(
        val deckName: String,
        val cards: List<MinedCard>,
        val extractedMediaFiles: Int,
        val truncatedAtLimit: Boolean = false,
    )

    companion object {
        private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 256L * 1024L * 1024L // 256 MB
        private const val MAX_DB_ENTRY_BYTES = 128L * 1024L * 1024L          // 128 MB
        private const val MAX_MEDIA_MAP_BYTES = 16L * 1024L * 1024L          // 16 MB
        private const val MAX_SINGLE_MEDIA_BYTES = 16L * 1024L * 1024L       // 16 MB
        private const val MAX_MEDIA_ENTRIES = 15_000
        private const val MAX_NOTES = 10_000

        internal fun copyBounded(
            input: InputStream,
            output: OutputStream,
            entryLimit: Long,
            totalRemaining: Long,
        ): Long {
            val buf = ByteArray(16 * 1024)
            var written = 0L
            val effectiveLimit = minOf(entryLimit, totalRemaining)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                written += read
                if (written > effectiveLimit) {
                    error("Архив .apkg превышает безопасный лимит распаковки (${MAX_TOTAL_UNCOMPRESSED_BYTES / (1024 * 1024)} МБ)")
                }
                output.write(buf, 0, read)
            }
            return written
        }
    }

    private val htmlTagRe = Regex("<[^>]+>")
    private val soundTagRe = Regex("\\[sound:([^\\]]+)\\]")
    private val imgSrcRe = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val furiganaBracketRe = Regex("\\[[^\\]]+\\]")

    suspend fun importApkg(uri: Uri, deckLabel: String = "Anki .apkg"): Result<ImportResult> =
        withContext(Dispatchers.IO) {
            val workDir = File(context.cacheDir, "apkg_tmp_${System.currentTimeMillis()}").apply { mkdirs() }
            val deckPrefix = (deckLabel.hashCode().toUInt().toString(16)).take(8)
            val mediaDestDir = File(context.filesDir, "apkg_media").apply { mkdirs() }
            try {
                var dbFile: File? = null
                var hasAnki21b = false
                var mediaMapJson: String? = null
                val rawMediaByIndex = mutableMapOf<String, File>()
                var totalBytesRead = 0L

                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ZipInputStream(stream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                val name = File(entry.name).name
                                val remaining = (MAX_TOTAL_UNCOMPRESSED_BYTES - totalBytesRead).coerceAtLeast(0L)
                                when {
                                    name == "collection.anki21b" -> {
                                        hasAnki21b = true
                                    }
                                    name == "collection.anki21" -> {
                                        val f = File(workDir, name)
                                        totalBytesRead += f.outputStream().use {
                                            copyBounded(zis, it, MAX_DB_ENTRY_BYTES, remaining)
                                        }
                                        dbFile = f
                                    }
                                    name == "collection.anki2" && dbFile == null -> {
                                        val f = File(workDir, name)
                                        totalBytesRead += f.outputStream().use {
                                            copyBounded(zis, it, MAX_DB_ENTRY_BYTES, remaining)
                                        }
                                        dbFile = f
                                    }
                                    name == "media" -> {
                                        val baos = ByteArrayOutputStream()
                                        totalBytesRead += copyBounded(zis, baos, MAX_MEDIA_MAP_BYTES, remaining)
                                        mediaMapJson = baos.toString(Charsets.UTF_8.name())
                                    }
                                    name.all { it.isDigit() } && rawMediaByIndex.size < MAX_MEDIA_ENTRIES -> {
                                        val f = File(workDir, "m_$name")
                                        totalBytesRead += f.outputStream().use {
                                            copyBounded(zis, it, MAX_SINGLE_MEDIA_BYTES, remaining)
                                        }
                                        rawMediaByIndex[name] = f
                                    }
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                } ?: error("Не удалось открыть .apkg файл")

                if (hasAnki21b && dbFile?.name != "collection.anki21") {
                    error("Этот .apkg сохранён в новом Zstd-формате Anki 23.10+ (anki21b). При экспорте в Anki включите галочку «Поддержка старых версий Anki (Support older Anki versions)» и импортируйте снова.")
                }

                val sqliteFile = dbFile ?: error("В архиве не найдена база collection.anki2 / anki21")

                // Map numbered Anki media files to collision-safe filenames in persistent app storage
                val mediaPathsByName = mutableMapOf<String, String>()
                if (!mediaMapJson.isNullOrBlank()) {
                    runCatching {
                        val obj = JSONObject(mediaMapJson!!)
                        val keys = obj.keys()
                        while (keys.hasNext()) {
                            val idxKey = keys.next()
                            val realName = File(obj.optString(idxKey)).name
                            val src = rawMediaByIndex[idxKey]
                            if (src != null && realName.isNotBlank()) {
                                val ext = realName.substringAfterLast('.', "").lowercase()
                                if (ext in setOf("mp3", "ogg", "m4a", "wav", "opus", "jpg", "jpeg", "png", "webp")) {
                                    val dest = File(mediaDestDir, "${deckPrefix}_$realName")
                                    if (!dest.exists()) src.copyTo(dest, overwrite = true)
                                    mediaPathsByName[realName] = dest.absolutePath
                                }
                            }
                        }
                    }
                }

                val cards = mutableListOf<MinedCard>()
                var truncated = false
                val db = SQLiteDatabase.openDatabase(sqliteFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                try {
                    db.rawQuery("SELECT flds FROM notes LIMIT ${MAX_NOTES + 1}", emptyArray()).use { cursor ->
                        val now = System.currentTimeMillis()
                        var idx = 0
                        while (cursor.moveToNext()) {
                            if (idx >= MAX_NOTES) {
                                truncated = true
                                break
                            }
                            val rawFlds = cursor.getString(0) ?: continue
                            val fields = rawFlds.split('\u001F')
                            val parsed = parseNoteFields(fields, mediaPathsByName, deckLabel, now + idx)
                            if (parsed != null) {
                                cards.add(parsed)
                                idx += 1
                            }
                        }
                    }
                } finally {
                    db.close()
                }

                Result.success(
                    ImportResult(
                        deckName = deckLabel,
                        cards = cards,
                        extractedMediaFiles = mediaPathsByName.size,
                        truncatedAtLimit = truncated,
                    )
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                Result.failure(err)
            } finally {
                workDir.deleteRecursively()
            }
        }

    internal fun parseNoteFields(
        rawFields: List<String>,
        mediaPathsByName: Map<String, String>,
        deckLabel: String,
        timestamp: Long,
    ): MinedCard? = parseNoteFieldsPure(rawFields, mediaPathsByName, deckLabel, timestamp)
}

internal fun parseNoteFieldsPure(
    rawFields: List<String>,
    mediaPathsByName: Map<String, String>,
    deckLabel: String,
    timestamp: Long,
): MinedCard? {
    if (rawFields.isEmpty()) return null

    val htmlTagRe = Regex("<[^>]+>")
    val soundTagRe = Regex("\\[sound:([^\\]]+)\\]")
    val imgSrcRe = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    val furiganaBracketRe = Regex("\\[[^\\]]+\\]")

    var audioPath: String? = null
    var imagePath: String? = null
    val cleanedFields = rawFields.map { field ->
        if (audioPath == null) {
            soundTagRe.find(field)?.groupValues?.getOrNull(1)?.let { fname ->
                audioPath = mediaPathsByName[fname]
            }
        }
        if (imagePath == null) {
            imgSrcRe.find(field)?.groupValues?.getOrNull(1)?.let { fname ->
                imagePath = mediaPathsByName[fname]
            }
        }
        field
            .replace(soundTagRe, "")
            .replace(htmlTagRe, " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
            .trim()
    }.filter { it.isNotBlank() }

    if (cleanedFields.isEmpty()) return null

    // Heuristic field matching for Core 2k/6k, Kaishi 1.5k, Tango, Yomitan, and custom Japanese decks
    val jpFields = cleanedFields.filter { KanaUtils.containsJapanese(it) }
    if (jpFields.isEmpty()) return null

    val exprRaw = jpFields.firstOrNull { it.length <= 16 } ?: jpFields.first()
    val expression = exprRaw.replace(furiganaBracketRe, "").trim().take(24)
    if (expression.isBlank()) return null

    val readingField = jpFields.firstOrNull { f ->
        f != exprRaw && f.length <= 24 && f.all { KanaUtils.isHiragana(it) || KanaUtils.isKatakana(it) || it == '・' || it == ' ' }
    }
    val reading = readingField?.let { KanaUtils.katakanaToHiragana(it.replace(" ", "")) }
        ?: KanaUtils.katakanaToHiragana(expression)

    val sentenceJp = jpFields.firstOrNull { f ->
        f != exprRaw && f != readingField && f.length >= 6 && (f.contains('。') || f.length > expression.length + 4)
    }?.replace(furiganaBracketRe, "")?.trim().orEmpty()

    val meaningFields = cleanedFields.filter { !KanaUtils.containsJapanese(it) && it.length >= 2 }
    val meaning = meaningFields.take(2).joinToString("; ").ifBlank { "Imported from $deckLabel" }
    val isCyrillic = meaning.any { it in '\u0400'..'\u04FF' }

    return MinedCard(
        entityId = "$expression::$reading",
        expression = expression,
        reading = reading,
        glossEn = if (isCyrillic) "" else meaning,
        glossRu = if (isCyrillic) meaning else "",
        sentenceJp = sentenceJp,
        mediaId = "apkg:$deckLabel",
        imagePath = imagePath,
        audioPath = audioPath,
        createdAtMs = timestamp,
    )
}
