package org.tsumugi.core.anki

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.tsumugi.core.model.MinedCard
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ApkgExportResult(
    val exportedCards: Int,
    val bundledMediaFiles: Int,
)

/**
 * Exports Tsumugi mined cards to Anki-compatible UTF-8 TSV or native `.apkg` packages
 * (Anki 2.1 `collection.anki2` SQLite + `media` manifest + bundled card audio/image files).
 */
@Singleton
class ApkgExporter @Inject constructor() {

    suspend fun exportTsv(
        cards: List<MinedCard>,
        outputStream: OutputStream,
    ): Int = withContext(Dispatchers.IO) {
        val tsv = buildTsv(cards)
        outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(tsv) }
        cards.size
    }

    suspend fun exportApkg(
        context: Context,
        cards: List<MinedCard>,
        outputStream: OutputStream,
        deckName: String = "Tsumugi",
    ): ApkgExportResult = withContext(Dispatchers.IO) {
        val tmpDir = File(context.cacheDir, "apkg_export_${System.nanoTime()}").apply { mkdirs() }
        val dbFile = File(tmpDir, "collection.anki2")
        try {
            val nowSec = System.currentTimeMillis() / 1000L
            val deckId = 1700000001001L
            val modelId = 1700000002002L
            val mediaEntries = LinkedHashMap<String, File>() // archiveName -> localFile
            val mediaIndexMap = LinkedHashMap<String, String>() // "0" -> archiveName

            fun registerMedia(rawPath: String?, prefix: String): String? {
                if (rawPath.isNullOrBlank() || rawPath.startsWith("asset:")) return null
                val file = File(rawPath)
                if (!file.isFile || !file.canRead() || file.length() <= 0L || file.length() > 15 * 1024 * 1024L) {
                    return null
                }
                val ext = file.extension.lowercase().ifBlank { "bin" }
                val archiveName = "${prefix}_${file.nameWithoutTechnologySafe()}.$ext"
                if (archiveName !in mediaEntries) {
                    val idx = mediaEntries.size.toString()
                    mediaEntries[archiveName] = file
                    mediaIndexMap[idx] = archiveName
                }
                return archiveName
            }

            val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            try {
                createAnki2Schema(db, nowSec, deckId, modelId, deckName)
                db.beginTransaction()
                try {
                    val baseId = System.currentTimeMillis()
                    cards.forEachIndexed { idx, card ->
                        val noteId = baseId + idx * 2L
                        val cardId = noteId + 1L
                        val imgName = registerMedia(card.imagePath, "img_$idx")
                        val audioName = registerMedia(card.audioPath, "aud_$idx")
                        val imgTag = imgName?.let { "<img src=\"$it\">" }.orEmpty()
                        val audioTag = audioName?.let { "[sound:$it]" }.orEmpty()
                        val meaning = card.glossRu.ifBlank { card.glossEn }
                        val fields = listOf(
                            card.expression,
                            card.reading,
                            meaning,
                            card.sentenceJp,
                            card.pitchPattern,
                            imgTag,
                            audioTag,
                        ).joinToString(FIELD_SEP) { escapeHtmlBreaks(it) }

                        val noteValues = ContentValues().apply {
                            put("id", noteId)
                            put("guid", stableGuid(card.entityId, idx))
                            put("mid", modelId)
                            put("mod", nowSec)
                            put("usn", -1)
                            put("tags", " tsumugi ")
                            put("flds", fields)
                            put("sfld", card.expression)
                            put("csum", ankiFieldChecksum(card.expression))
                            put("flags", 0)
                            put("data", "")
                        }
                        db.insertOrThrow("notes", null, noteValues)

                        val cardValues = ContentValues().apply {
                            put("id", cardId)
                            put("nid", noteId)
                            put("did", deckId)
                            put("ord", 0)
                            put("mod", nowSec)
                            put("usn", -1)
                            put("type", 0)
                            put("queue", 0)
                            put("due", idx + 1)
                            put("ivl", 0)
                            put("factor", 2500)
                            put("reps", 0)
                            put("lapses", 0)
                            put("left", 0)
                            put("odue", 0)
                            put("odid", 0)
                            put("flags", 0)
                            put("data", "")
                        }
                        db.insertOrThrow("cards", null, cardValues)
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            } finally {
                db.close()
            }

            val mediaJson = buildJsonObject {
                for ((idxStr, name) in mediaIndexMap) {
                    put(idxStr, name)
                }
            }.toString()

            ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
                zip.putNextEntry(ZipEntry("collection.anki2"))
                dbFile.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("media"))
                zip.write(mediaJson.toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                for ((idxStr, name) in mediaIndexMap) {
                    val f = mediaEntries[name] ?: continue
                    zip.putNextEntry(ZipEntry(idxStr))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }

            ApkgExportResult(exportedCards = cards.size, bundledMediaFiles = mediaEntries.size)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    private fun File.nameWithoutTechnologySafe(): String =
        nameWithoutExtension.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32).ifBlank { "media" }

    private fun createAnki2Schema(
        db: SQLiteDatabase,
        nowSec: Long,
        deckId: Long,
        modelId: Long,
        deckName: String,
    ) {
        db.execSQL(
            """
            CREATE TABLE col (
                id integer primary key, crt integer not null, mod integer not null,
                scm integer not null, ver integer not null, dty integer not null,
                usn integer not null, ls integer not null, conf text not null,
                models text not null, decks text not null, dconf text not null, tags text not null
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE notes (
                id integer primary key, guid text not null, mid integer not null,
                mod integer not null, usn integer not null, tags text not null,
                flds text not null, sfld text not null, csum integer not null,
                flags integer not null, data text not null
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE cards (
                id integer primary key, nid integer not null, did integer not null,
                ord integer not null, mod integer not null, usn integer not null,
                type integer not null, queue integer not null, due integer not null,
                ivl integer not null, factor integer not null, reps integer not null,
                lapses integer not null, left integer not null, odue integer not null,
                odid integer not null, flags integer not null, data text not null
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE revlog (
                id integer primary key, cid integer not null, usn integer not null,
                ease integer not null, ivl integer not null, lastIvl integer not null,
                factor integer not null, time integer not null, type integer not null
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE TABLE graves (usn integer not null, oid integer not null, type integer not null)")

        val safeDeck = deckName.replace("\"", "'")
        val modelsJson = """{"$modelId":{"id":$modelId,"name":"Tsumugi Note","type":0,"mod":$nowSec,"usn":-1,"sortf":0,"did":$deckId,"tmpls":[{"name":"Recognition","ord":0,"qfmt":"<div style='font-size:32px;text-align:center'>{{Expression}}</div><div style='margin-top:12px;text-align:center'>{{Sentence}}</div>","afmt":"{{FrontSide}}<hr id=answer><div style='font-size:20px;text-align:center'>{{Reading}} {{Pitch}}</div><div style='margin-top:10px;text-align:center'>{{Meaning}}</div><div style='margin-top:10px;text-align:center'>{{Image}}</div>{{Audio}}","bqfmt":"","bafmt":"","did":null}],"flds":[{"name":"Expression","ord":0,"sticky":false,"rtl":false,"font":"Arial","size":20,"media":[]},{"name":"Reading","ord":1,"sticky":false,"rtl":false,"font":"Arial","size":20,"media":[]},{"name":"Meaning","ord":2,"sticky":false,"rtl":false,"font":"Arial","size":20,"media":[]},{"name":"Sentence","ord":3,"sticky":false,"rtl":false,"font":"Arial","size":18,"media":[]},{"name":"Pitch","ord":4,"sticky":false,"rtl":false,"font":"Arial","size":16,"media":[]},{"name":"Image","ord":5,"sticky":false,"rtl":false,"font":"Arial","size":16,"media":[]},{"name":"Audio","ord":6,"sticky":false,"rtl":false,"font":"Arial","size":16,"media":[]}],"css":".card{font-family:sans-serif;font-size:18px;text-align:center;color:#1F1D1A;background:#FAF6EE;}","latexPre":"","latexPost":"","tags":[],"vers":[]}}"""
        val decksJson = """{"1":{"id":1,"name":"Default","mod":$nowSec,"usn":-1,"lrnToday":[0,0],"revToday":[0,0],"newToday":[0,0],"timeToday":[0,0],"collapsed":false,"browserCollapsed":false,"desc":"","dyn":0,"conf":1,"extendNew":10,"extendRev":50},"$deckId":{"id":$deckId,"name":"$safeDeck","mod":$nowSec,"usn":-1,"lrnToday":[0,0],"revToday":[0,0],"newToday":[0,0],"timeToday":[0,0],"collapsed":false,"browserCollapsed":false,"desc":"Exported from Tsumugi","dyn":0,"conf":1,"extendNew":10,"extendRev":50}}"""
        val dconfJson = """{"1":{"id":1,"name":"Default","mod":0,"usn":0,"maxTaken":60,"autoplay":true,"timer":0,"replayq":true,"new":{"bury":true,"delays":[1,10],"initialFactor":2500,"ints":[1,4,7],"order":1,"perDay":20},"rev":{"bury":true,"ease4":1.3,"fuzz":0.05,"ivlFct":1,"maxIvl":36500,"perDay":200},"lapse":{"delays":[10],"leechAction":0,"leechFails":8,"minInt":1,"mult":0}}}"""
        val confJson = """{"activeDecks":[$deckId],"curDeck":$deckId,"newSpread":0,"collapseTime":1200,"timeLim":0,"estTimes":true,"dueCounts":true,"curModel":"$modelId","nextPos":1,"sortType":"noteFld","sortBackwards":false,"addToCur":true}"""

        val colValues = ContentValues().apply {
            put("id", 1)
            put("crt", nowSec)
            put("mod", nowSec * 1000L)
            put("scm", nowSec * 1000L)
            put("ver", 11)
            put("dty", 0)
            put("usn", 0)
            put("ls", 0)
            put("conf", confJson)
            put("models", modelsJson)
            put("decks", decksJson)
            put("dconf", dconfJson)
            put("tags", "{}")
        }
        db.insertOrThrow("col", null, colValues)
    }

    companion object {
        private const val FIELD_SEP = "\u001F"

        fun buildTsv(cards: List<MinedCard>): String = buildString {
            appendLine("#separator:tab")
            appendLine("#html:false")
            appendLine("#columns:Expression\tReading\tMeaning\tSentence\tPitch\tTags")
            for (card in cards) {
                val meaning = card.glossRu.ifBlank { card.glossEn }
                val cols = listOf(
                    card.expression,
                    card.reading,
                    meaning,
                    card.sentenceJp,
                    card.pitchPattern,
                    "tsumugi",
                ).map(::sanitizeTsvCell)
                appendLine(cols.joinToString("\t"))
            }
        }

        internal fun sanitizeTsvCell(raw: String): String =
            raw.replace('\t', ' ')
                .replace('\r', ' ')
                .replace('\n', ' ')
                .replace(Regex("\\s{2,}"), " ")
                .trim()

        internal fun escapeHtmlBreaks(raw: String): String =
            raw.replace("\r\n", "<br>").replace("\n", "<br>")

        internal fun ankiFieldChecksum(firstField: String): Long {
            val digest = MessageDigest.getInstance("SHA-1").digest(firstField.toByteArray(Charsets.UTF_8))
            var value = 0L
            for (i in 0 until 4) {
                value = (value shl 8) or (digest[i].toLong() and 0xFFL)
            }
            return value
        }

        internal fun stableGuid(entityId: String, index: Int): String {
            val digest = MessageDigest.getInstance("SHA-1").digest("$entityId::$index".toByteArray(Charsets.UTF_8))
            val alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
            return buildString(10) {
                for (i in 0 until 10) {
                    append(alphabet[(digest[i].toInt() and 0xFF) % alphabet.length])
                }
            }
        }
    }
}
