package org.tsumugi.core.dictionary

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * Handles atomic streaming unpacking of bundled `tsumugi_core.db.gz` into app-private storage,
 * cleanup of retired schema versions (`v1..v8_3`), and pure dictionary query helpers.
 */
internal object CoreDbBootstrapper {
    const val DB_FILE_NAME = "tsumugi_core_v8_9.db"
    internal const val ESTIMATED_UNPACKED_BYTES = 107_400_000L

    internal val LEGACY_DB_FILES = listOf(
        "tsumugi_core_v1.db",
        "tsumugi_core_v2.db",
        "tsumugi_core_v3.db",
        "tsumugi_core_v4.db",
        "tsumugi_core_v5.db",
        "tsumugi_core_v5_1.db",
        "tsumugi_core_v6.db",
        "tsumugi_core_v6_1.db",
        "tsumugi_core_v7.db",
        "tsumugi_core_v8.db",
        "tsumugi_core_v8_1.db",
        "tsumugi_core_v8_2.db",
        "tsumugi_core_v8_3.db",
        "tsumugi_core_v8_4.db",
        "tsumugi_core_v8_5.db",
        "tsumugi_core_v8_6.db",
        "tsumugi_core_v8_7.db",
        "tsumugi_core_v8_8.db",
    )

    internal fun copyStreamWithProgress(
        input: java.io.InputStream,
        outputFile: File,
        estimatedBytes: Long = ESTIMATED_UNPACKED_BYTES,
        onProgress: (Float) -> Unit,
    ): Long {
        var written = 0L
        var lastReportedPct = -1
        val denom = estimatedBytes.coerceAtLeast(1L).toFloat()
        BufferedInputStream(input, 65536).use { bufferedIn ->
            BufferedOutputStream(outputFile.outputStream(), 65536).use { out ->
                val buf = ByteArray(65536)
                while (true) {
                    val n = bufferedIn.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    written += n
                    val progress = (written.toFloat() / denom).coerceIn(0.05f, 0.98f)
                    val pct = (progress * 100f).toInt()
                    if (pct != lastReportedPct) {
                        lastReportedPct = pct
                        onProgress(progress)
                    }
                }
            }
        }
        onProgress(0.98f)
        return written
    }

    fun openOrUnpack(
        context: Context,
        onProgress: (Float) -> Unit,
    ): SQLiteDatabase {
        val dbDir = File(context.filesDir, "databases").apply { mkdirs() }
        val target = File(dbDir, DB_FILE_NAME)

        if (!target.exists() || target.length() < 50_000L) {
            onProgress(0.05f)
            val tmp = File(dbDir, "$DB_FILE_NAME.tmp")
            if (tmp.exists()) tmp.delete()

            try {
                val assetsList = context.assets.list("").orEmpty()
                if (assetsList.contains("tsumugi_core.db.gz")) {
                    context.assets.open("tsumugi_core.db.gz").use { rawIn ->
                        GZIPInputStream(BufferedInputStream(rawIn, 65536), 65536).use { gzIn ->
                            copyStreamWithProgress(gzIn, tmp, ESTIMATED_UNPACKED_BYTES, onProgress)
                        }
                    }
                } else {
                    // Release APKs strip `.gz` via AGP asset compression; stream with identical 64 KB buffer + progress
                    context.assets.open("tsumugi_core.db").use { rawIn ->
                        copyStreamWithProgress(rawIn, tmp, ESTIMATED_UNPACKED_BYTES, onProgress)
                    }
                }
                if (target.exists()) target.delete()
                check(tmp.renameTo(target)) { "Cannot install the bundled dictionary" }
            } catch (e: Throwable) {
                runCatching { tmp.delete() }
                throw e
            }
        }

        val opened = SQLiteDatabase.openDatabase(
            target.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY,
        )
        cleanupLegacyDatabases(dbDir)
        return opened
    }

    internal fun cleanupLegacyDatabases(dbDir: File): Int {
        var deleted = 0
        for (old in LEGACY_DB_FILES) {
            val file = File(dbDir, old)
            if (file.exists() && file.delete()) {
                deleted += 1
            }
        }
        return deleted
    }

    internal fun sanitizeFtsQuery(raw: String): String =
        raw.split(Regex("\\s+"))
            .map { it.replace(Regex("[\"'*():^]"), "") }
            .filter { it.isNotBlank() }
            .joinToString(" ") { "\"$it\"*" }

    internal val RADICAL_VARIANTS: Map<String, List<String>> = mapOf(
        "人" to listOf("人", "亻", "𠆢"),
        "亻" to listOf("亻", "人"),
        "手" to listOf("手", "扌", "龵"),
        "扌" to listOf("扌", "手"),
        "心" to listOf("心", "忄", "⺗"),
        "忄" to listOf("忄", "心"),
        "水" to listOf("水", "氵", "氺"),
        "氵" to listOf("氵", "水"),
        "火" to listOf("火", "灬"),
        "灬" to listOf("灬", "火"),
        "食" to listOf("食", "飠", "𩙿"),
        "飠" to listOf("飠", "食"),
        "犬" to listOf("犬", "犭"),
        "犭" to listOf("犭", "犬"),
        "言" to listOf("言", "訁"),
        "訁" to listOf("訁", "言"),
        "衣" to listOf("衣", "衤"),
        "衤" to listOf("衤", "衣"),
        "示" to listOf("示", "礻"),
        "礻" to listOf("礻", "示"),
        "刀" to listOf("刀", "刂"),
        "刂" to listOf("刂", "刀"),
        "草" to listOf("艹", "艸", "草"),
        "艹" to listOf("艹", "艸"),
        "艸" to listOf("艸", "艹"),
        "⻌" to listOf("⻌", "辶", "辵"),
        "辶" to listOf("辶", "⻌", "辵"),
        "辵" to listOf("辵", "辶", "⻌"),
        "金" to listOf("金", "釒"),
        "糸" to listOf("糸", "糹"),
        "竹" to listOf("竹", "⺮"),
        "⺮" to listOf("⺮", "竹"),
        "肉" to listOf("肉", "月"),
        "月" to listOf("月", "肉"),
        "阜" to listOf("阜", "阝"),
        "邑" to listOf("邑", "阝"),
        "阝" to listOf("阝", "阜", "邑"),
        "玉" to listOf("玉", "王"),
        "王" to listOf("王", "玉"),
        "网" to listOf("网", "罒", "⺲"),
        "罒" to listOf("罒", "网"),
        "老" to listOf("老", "耂"),
        "羊" to listOf("羊", "⺷"),
        "爪" to listOf("爪", "爫"),
        "牛" to listOf("牛", "牜"),
        "毋" to listOf("毋", "母"),
        "母" to listOf("母", "毋"),
        "廴" to listOf("廴", "延"),
        "彳" to listOf("彳", "行"),
        "攵" to listOf("攵", "攴"),
        "攴" to listOf("攴", "攵"),
    )

    internal fun expandRadicalVariants(radical: String): List<String> =
        RADICAL_VARIANTS[radical] ?: listOf(radical)
}
