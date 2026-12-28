package org.tsumugi.core.dictionary

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.LruCache
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.tsumugi.core.knowledge.KanjiMetadataProvider
import org.tsumugi.core.knowledge.KnowledgeDao
import org.tsumugi.core.model.ExampleSentence
import org.tsumugi.core.model.GrammarExample
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KanjiEntry
import org.tsumugi.core.model.KanjiStrokeData
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import org.tsumugi.core.nlp.Deinflector
import org.tsumugi.core.nlp.KanaUtils
import javax.inject.Inject
import javax.inject.Singleton

data class DictionaryHit(
    val lexeme: Lexeme,
    val deinflectionReasons: List<String> = emptyList(),
)

data class CoreDbStats(
    val buildMode: String,
    val lexemeCount: Int,
    val kanjiCount: Int,
    val strokeCount: Int,
    val grammarCount: Int,
    val sentenceCount: Int = 0,
    val starterTextCount: Int = 0,
    val unitCount: Int = 0,
)

sealed interface CoreDbInitState {
    data object Idle : CoreDbInitState
    data class Unpacking(val progress: Float) : CoreDbInitState
    data object Ready : CoreDbInitState
    data class Error(val message: String) : CoreDbInitState
}

enum class KanjiBrowseFilter {
    HIRAGANA,
    KATAKANA,
    JLPT_N5,
    JLPT_N4,
    JLPT_N3,
    JLPT_N2,
    JLPT_N1,
    FROM_MY_BOOKS,
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DictionaryBindingsModule {
    @Binds
    @Singleton
    abstract fun bindKanjiMetadataProvider(repo: CoreDictionaryRepository): KanjiMetadataProvider
}

@Singleton
class CoreDictionaryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val knowledgeDao: KnowledgeDao,
) : KanjiMetadataProvider {
    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var db: SQLiteDatabase? = null

    @Volatile
    private var cachedGrammarCatalog: List<GrammarPoint>? = null

    private val exactCache = LruCache<String, Lexeme>(8192)
    private val strokeCache = LruCache<String, KanjiStrokeData>(512)
    private val exampleCache = LruCache<String, List<ExampleSentence>>(1024)

    private val _initState = MutableStateFlow<CoreDbInitState>(CoreDbInitState.Idle)
    val initState: StateFlow<CoreDbInitState> = _initState.asStateFlow()

    /** Ensures `tsumugi_core.db.gz` (Schema v8_4) is unpacked into internal storage once (atomic swap). */
    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        if (db?.isOpen == true) {
            _initState.value = CoreDbInitState.Ready
            return@withContext
        }
        runCatching {
            openDb()
            _initState.value = CoreDbInitState.Ready
        }.onFailure { err ->
            _initState.value = CoreDbInitState.Error(err.localizedMessage ?: "Failed to initialize core DB")
        }
    }

    private fun openDb(): SQLiteDatabase {
        db?.let { if (it.isOpen) return it }
        synchronized(lock) {
            db?.let { if (it.isOpen) return it }
            val opened = CoreDbBootstrapper.openOrUnpack(context) { frac ->
                _initState.value = CoreDbInitState.Unpacking(frac)
            }
            db = opened
            _initState.value = CoreDbInitState.Ready
            return opened
        }
    }

    /** Fast synchronous exact lookup used by the tokenizer / coverage analyzer on background threads. */
    fun lookupExactSync(term: String): Lexeme? {
        if (term.isBlank()) return null
        exactCache.get(term)?.let { return it }
        val database = openDb()
        val cursor = database.rawQuery(
            """
            SELECT id, expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern
            FROM lexemes
            WHERE expression = ? OR reading = ?
            ORDER BY CASE WHEN expression = ? THEN 0 ELSE 1 END,
                     CASE WHEN gloss_ru != '' THEN 0 ELSE 1 END,
                     freq_rank ASC
            LIMIT 1
            """.trimIndent(),
            arrayOf(term, term, term),
        )
        cursor.use { c ->
            if (c.moveToFirst()) {
                val lex = readLexeme(c)
                exactCache.put(term, lex)
                return lex
            }
        }
        return null
    }

    /**
     * Reading-aware exact lookup supporting `"expression:reading"` specs or explicit reading hints.
     * Prevents homograph mismatches (e.g., 本→もと instead of ほん, 下→もと instead of した, 降る→くだる instead of ふる)
     * and preserves pure-kana words (e.g., コーヒー instead of obscure 珈琲) when expression == reading.
     */
    fun lookupExactWithReadingSync(rawSpec: String, readingHint: String = ""): Lexeme? {
        val parts = rawSpec.split(':')
        val expr = parts[0].trim()
        val hint = readingHint.ifBlank { parts.getOrNull(1).orEmpty() }.trim()
        if (expr.isBlank()) return null
        if (hint.isBlank()) return lookupExactSync(expr)

        val cacheKey = "$expr::$hint"
        exactCache.get(cacheKey)?.let { return it }

        val database = openDb()
        val hintHira = KanaUtils.katakanaToHiragana(hint)
        val hintKata = KanaUtils.hiraganaToKatakana(hintHira)
        val wantsKanaSurface = expr == hint || expr == hintHira || expr == hintKata

        database.rawQuery(
            """
            SELECT id, expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern
            FROM lexemes
            WHERE (expression = ? AND reading IN (?, ?, ?))
               OR (reading IN (?, ?, ?))
            ORDER BY
                CASE WHEN expression = ? AND reading IN (?, ?, ?) THEN 0 ELSE 1 END,
                CASE WHEN gloss_ru != '' THEN 0 ELSE 1 END,
                freq_rank ASC
            LIMIT 1
            """.trimIndent(),
            arrayOf(expr, hint, hintHira, hintKata, hint, hintHira, hintKata, expr, hint, hintHira, hintKata),
        ).use { c ->
            if (c.moveToFirst()) {
                val raw = readLexeme(c)
                // If caller requests a pure-kana beginner surface (e.g. あさ / コーヒー / ホテル), keep kana surface
                // while retaining JMdict's canonical reading (e.g., コーヒー rather than Kuromoji's hiragana こーひー).
                val canonicalReading = if (raw.reading == hint || raw.reading == hintHira || raw.reading == hintKata) {
                    raw.reading
                } else {
                    hint
                }
                val lex = if (wantsKanaSurface && raw.expression != expr) {
                    raw.copy(expression = expr, reading = canonicalReading)
                } else {
                    raw
                }
                exactCache.put(cacheKey, lex)
                return lex
            }
        }
        return lookupExactSync(expr)
    }

    suspend fun search(rawQuery: String, limit: Int = 40): List<DictionaryHit> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return@withContext emptyList()

        val database = openDb()
        val results = LinkedHashMap<String, DictionaryHit>()

        val kanaFromRomaji = KanaUtils.romajiToHiraganaOrNull(query)
        val japaneseInputs = buildList {
            if (KanaUtils.containsJapanese(query)) {
                add(query)
                val hira = KanaUtils.katakanaToHiragana(query)
                if (hira != query) add(hira)
            }
            if (kanaFromRomaji != null) add(kanaFromRomaji)
        }

        for (jp in japaneseInputs) {
            val candidates = Deinflector.deinflect(jp)
            for (cand in candidates) {
                queryExactAll(database, cand.term).forEach { lex ->
                    if (cand.reasons.isEmpty() || Deinflector.matchesPos(lex.pos, cand.rulesMask)) {
                        results.putIfAbsent(
                            "${lex.knowledgeKey}::${lex.sourceDict}",
                            DictionaryHit(lexeme = lex, deinflectionReasons = cand.reasons),
                        )
                    }
                }
                knowledgeDao.lookupYomitanExact(cand.term).forEach { y ->
                    val yLex = Lexeme(
                        id = -y.id,
                        expression = y.expression,
                        reading = y.reading.ifBlank { y.expression },
                        pos = y.pos,
                        glossEn = y.definition,
                        glossRu = "",
                        freqRank = 500_000 - y.score,
                        sourceDict = y.dictName,
                    )
                    results.putIfAbsent(
                        "${yLex.knowledgeKey}::${yLex.sourceDict}",
                        DictionaryHit(lexeme = yLex, deinflectionReasons = cand.reasons),
                    )
                }
            }
        }

        for (jp in japaneseInputs) {
            if (results.size >= limit) break
            queryPrefix(database, jp, limit - results.size).forEach { lex ->
                results.putIfAbsent("${lex.knowledgeKey}::${lex.sourceDict}", DictionaryHit(lex))
            }
        }

        if (results.size < limit) {
            val safeFts = sanitizeFtsQuery(query)
            if (safeFts.isNotEmpty()) {
                queryFts(database, safeFts, limit - results.size).forEach { lex ->
                    results.putIfAbsent("${lex.knowledgeKey}::${lex.sourceDict}", DictionaryHit(lex))
                }
            }
        }

        results.values.take(limit)
    }

    /**
     * Context-aware tap lookup from a text offset inside the immersion reader / video subtitles.
     * Prioritizes Kuromoji's morphological token ([preferredBase] / [preferredSurface] + [preferredReading])
     * so tapping 「今日」 in 「今日はいい天気です」 always returns 今日 [きょう] instead of 今日は [こんにちは],
     * while still surfacing compound idioms when relevant.
     */
    suspend fun lookupFromReaderOffset(
        text: String,
        startOffset: Int,
        preferredBase: String = "",
        preferredSurface: String = "",
        preferredReading: String = "",
    ): Pair<String, List<DictionaryHit>> =
        withContext(Dispatchers.IO) {
            if (startOffset !in text.indices) return@withContext "" to emptyList()
            val merged = LinkedHashMap<String, DictionaryHit>()
            var matchedSlice = preferredSurface.ifBlank { preferredBase }

            // 1. Prioritize Kuromoji token exact/reading match FIRST
            if (preferredBase.isNotBlank() && preferredReading.isNotBlank()) {
                lookupExactWithReadingSync(preferredBase, preferredReading)?.let { lex ->
                    merged.putIfAbsent("${lex.knowledgeKey}::${lex.sourceDict}", DictionaryHit(lex))
                }
            }
            if (preferredBase.isNotBlank()) {
                searchJapaneseOnly(preferredBase).forEach { hit ->
                    merged.putIfAbsent("${hit.lexeme.knowledgeKey}::${hit.lexeme.sourceDict}", hit)
                }
            }
            if (preferredSurface.isNotBlank() && preferredSurface != preferredBase) {
                searchJapaneseOnly(preferredSurface).forEach { hit ->
                    merged.putIfAbsent("${hit.lexeme.knowledgeKey}::${hit.lexeme.sourceDict}", hit)
                }
            }

            // 2. Also probe longest prefix (skipped when a particle-collision like 今日+は would hijack a known token)
            val maxLen = minOf(8, text.length - startOffset)
            for (len in maxLen downTo 1) {
                val slice = text.substring(startOffset, startOffset + len)
                if (slice.any { it == '\n' || it == '。' || it == '、' || it == '「' || it == '」' || it == ' ' }) continue
                if (preferredSurface.isNotBlank() && slice == preferredSurface) continue
                val hits = searchJapaneseOnly(slice)
                if (hits.isNotEmpty()) {
                    if (merged.isEmpty()) {
                        matchedSlice = slice
                    }
                    hits.forEach { hit ->
                        merged.putIfAbsent("${hit.lexeme.knowledgeKey}::${hit.lexeme.sourceDict}", hit)
                    }
                    if (merged.size >= 8) break
                }
            }

            if (merged.isNotEmpty()) {
                return@withContext matchedSlice.ifBlank {
                    text.substring(startOffset, minOf(text.length, startOffset + 1))
                } to merged.values.take(12)
            }
            val single = text.substring(startOffset, minOf(text.length, startOffset + 1))
            single to emptyList()
        }

    /** Returns natural bilingual Tatoeba example sentences for a Japanese word (Tanaka index + fallback). */
    suspend fun getExamplesForWord(expression: String, limit: Int = 5): List<ExampleSentence> =
        withContext(Dispatchers.IO) {
            val clean = expression.trim()
            if (clean.isBlank()) return@withContext emptyList()
            exampleCache.get("$clean::$limit")?.let { return@withContext it }

            val database = openDb()
            val list = mutableListOf<ExampleSentence>()
            runCatching {
                database.rawQuery(
                    """
                    SELECT s.id, s.jp, s.reading, s.en, s.ru, s.jlpt_hint
                    FROM word_sentences ws
                    JOIN sentences s ON s.id = ws.sentence_id
                    WHERE ws.expression = ?
                    ORDER BY CASE WHEN s.ru != '' THEN 0 ELSE 1 END, LENGTH(s.jp) ASC
                    LIMIT ?
                    """.trimIndent(),
                    arrayOf(clean, limit.toString()),
                ).use { c ->
                    while (c.moveToNext()) list.add(readSentence(c))
                }

                if (list.size < limit && clean.length >= 2) {
                    val existingIds = list.map { it.id }.toSet()
                    database.rawQuery(
                        """
                        SELECT id, jp, reading, en, ru, jlpt_hint
                        FROM sentences
                        WHERE jp LIKE ?
                        ORDER BY CASE WHEN ru != '' THEN 0 ELSE 1 END, LENGTH(jp) ASC
                        LIMIT ?
                        """.trimIndent(),
                        arrayOf("%$clean%", (limit - list.size + 4).toString()),
                    ).use { c ->
                        while (c.moveToNext() && list.size < limit) {
                            val s = readSentence(c)
                            if (s.id !in existingIds) list.add(s)
                        }
                    }
                }
            }
            exampleCache.put("$clean::$limit", list)
            list
        }

    /**
     * Personal i+1 example sentence selector: fetches up to 36 Tatoeba candidates
     * and ranks them against the learner's live Knowledge Graph via [TatoebaIPlusOneRanker].
     */
    suspend fun getRankedExamplesForWord(
        expression: String,
        reading: String = "",
        knownKeys: Set<String>,
        limit: Int = 4,
        candidateLimit: Int = 24,
    ): List<org.tsumugi.core.nlp.RankedExampleSentence> = withContext(Dispatchers.Default) {
        val candidates = getExamplesForWord(expression, limit = candidateLimit.coerceAtLeast(limit))
        if (candidates.isEmpty()) return@withContext emptyList()
        org.tsumugi.core.nlp.TatoebaIPlusOneRanker.rank(
            candidates = candidates,
            targetExpression = expression,
            targetReading = reading,
            knownKeys = knownKeys,
            limit = limit,
        )
    }

    /** Returns natural bilingual sentences filtered by JLPT level (ideal for Shadowing & Listening). */
    suspend fun getSampleSentences(jlptLevel: Int = 5, limit: Int = 25): List<ExampleSentence> =
        withContext(Dispatchers.IO) {
            val database = openDb()
            val list = mutableListOf<ExampleSentence>()
            runCatching {
                database.rawQuery(
                    """
                    SELECT id, jp, reading, en, ru, jlpt_hint
                    FROM sentences
                    WHERE ru != '' AND (? = 0 OR jlpt_hint = ?)
                    ORDER BY LENGTH(jp) ASC
                    LIMIT ?
                    """.trimIndent(),
                    arrayOf(jlptLevel.toString(), jlptLevel.toString(), limit.toString()),
                ).use { c ->
                    while (c.moveToNext()) list.add(readSentence(c))
                }
            }
            list
        }

    /** Finds compound kanji that build upon [componentLiteral] for the Kanji Dependency Tree. */
    suspend fun getKanjiUsingComponent(componentLiteral: String, limit: Int = 14): List<KanjiEntry> =
        withContext(Dispatchers.IO) {
            if (componentLiteral.isBlank()) return@withContext emptyList()
            val database = openDb()
            val list = mutableListOf<KanjiEntry>()
            runCatching {
                database.rawQuery(
                    """
                    SELECT literal, strokes, grade, jlpt, freq, onyomi, kunyomi, meanings_en, meanings_ru,
                           radicals, prereq_kanji, mnemonic_en, mnemonic_ru
                    FROM kanji
                    WHERE (radicals LIKE ? OR prereq_kanji LIKE ?) AND literal != ?
                    ORDER BY CASE WHEN jlpt > 0 THEN 0 ELSE 1 END, freq ASC
                    LIMIT ?
                    """.trimIndent(),
                    arrayOf("%$componentLiteral%", "%$componentLiteral%", componentLiteral, limit.toString()),
                ).use { c ->
                    while (c.moveToNext()) list.add(readKanji(c))
                }
            }
            list
        }

    private suspend fun searchJapaneseOnly(slice: String): List<DictionaryHit> {
        val database = openDb()
        val hits = LinkedHashMap<String, DictionaryHit>()
        val candidates = Deinflector.deinflect(slice)
        for (cand in candidates) {
            queryExactAll(database, cand.term).forEach { lex ->
                if (cand.reasons.isEmpty() || Deinflector.matchesPos(lex.pos, cand.rulesMask)) {
                    hits.putIfAbsent(
                        "${lex.knowledgeKey}::${lex.sourceDict}",
                        DictionaryHit(lex, cand.reasons),
                    )
                }
            }
            knowledgeDao.lookupYomitanExact(cand.term).forEach { y ->
                val yLex = Lexeme(
                    id = -y.id,
                    expression = y.expression,
                    reading = y.reading.ifBlank { y.expression },
                    pos = y.pos,
                    glossEn = y.definition,
                    glossRu = "",
                    sourceDict = y.dictName,
                )
                hits.putIfAbsent(
                    "${yLex.knowledgeKey}::${yLex.sourceDict}",
                    DictionaryHit(yLex, cand.reasons),
                )
            }
        }
        return hits.values.toList()
    }

    override suspend fun lookupKanji(literals: List<String>): List<KanjiEntry> = withContext(Dispatchers.IO) {
        if (literals.isEmpty()) return@withContext emptyList()
        val database = openDb()
        val distinct = literals.distinct()
        val result = mutableListOf<KanjiEntry>()
        val found = HashSet<String>()
        for (chunk in distinct.chunked(500)) {
            val placeholders = chunk.joinToString(",") { "?" }
            database.rawQuery(
                """
                SELECT literal, strokes, grade, jlpt, freq, onyomi, kunyomi, meanings_en, meanings_ru,
                       radicals, prereq_kanji, mnemonic_en, mnemonic_ru
                FROM kanji
                WHERE literal IN ($placeholders)
                """.trimIndent(),
                chunk.toTypedArray(),
            ).use { c ->
                while (c.moveToNext()) {
                    val entry = readKanji(c)
                    result.add(entry)
                    found.add(entry.literal)
                }
            }
        }
        // Also resolve Kana (Hiragana / Katakana) from kanji_strokes so Lessons 1–4 show real clickable kana cards
        val missing = distinct.filter { it !in found }
        for (chunk in missing.chunked(500)) {
            val mPlaceholders = chunk.joinToString(",") { "?" }
            database.rawQuery(
                "SELECT literal, stroke_count, category FROM kanji_strokes WHERE literal IN ($mPlaceholders)",
                chunk.toTypedArray(),
            ).use { c ->
                while (c.moveToNext()) {
                    val lit = c.getString(0)
                    val strokes = c.getInt(1)
                    val cat = c.getString(2)
                    result.add(
                        KanjiEntry(
                            literal = lit,
                            strokes = strokes,
                            grade = 0,
                            jlpt = 5,
                            freq = 0,
                            onyomi = emptyList(),
                            kunyomi = listOf(KanaUtils.katakanaToHiragana(lit)),
                            meaningsEn = if (cat == "KATAKANA") "Katakana" else "Hiragana",
                            meaningsRu = if (cat == "KATAKANA") "Катакана" else "Хирагана",
                            radicals = emptyList(),
                        )
                    )
                }
            }
        }
        val order = literals.withIndex().associate { it.value to it.index }
        result.sortedBy { order[it.literal] ?: Int.MAX_VALUE }
    }

    suspend fun browseKanji(filter: KanjiBrowseFilter, customLiterals: List<String> = emptyList()): List<KanjiEntry> =
        withContext(Dispatchers.IO) {
            val database = openDb()
            return@withContext when (filter) {
                KanjiBrowseFilter.HIRAGANA -> loadKanaList(database, "HIRAGANA")
                KanjiBrowseFilter.KATAKANA -> loadKanaList(database, "KATAKANA")
                KanjiBrowseFilter.FROM_MY_BOOKS -> lookupKanji(customLiterals.take(160))
                KanjiBrowseFilter.JLPT_N5 -> queryKanjiByJlpt(database, 5)
                KanjiBrowseFilter.JLPT_N4 -> queryKanjiByJlpt(database, 4)
                KanjiBrowseFilter.JLPT_N3 -> queryKanjiByJlpt(database, 3)
                KanjiBrowseFilter.JLPT_N2 -> queryKanjiByJlpt(database, 2)
                KanjiBrowseFilter.JLPT_N1 -> queryKanjiByJlpt(database, 1)
            }
        }

    suspend fun lookupKanjiByStrokes(strokeCount: Int, limit: Int = 80): List<KanjiEntry> = withContext(Dispatchers.IO) {
        val database = openDb()
        val list = mutableListOf<KanjiEntry>()
        database.rawQuery(
            """
            SELECT literal, strokes, grade, jlpt, freq, onyomi, kunyomi, meanings_en, meanings_ru,
                   radicals, prereq_kanji, mnemonic_en, mnemonic_ru
            FROM kanji
            WHERE strokes = ?
            ORDER BY CASE WHEN jlpt > 0 THEN 0 ELSE 1 END, freq ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(strokeCount.toString(), limit.toString()),
        ).use { c ->
            while (c.moveToNext()) list.add(readKanji(c))
        }
        list
    }

    suspend fun getKanjiStrokes(literal: String): KanjiStrokeData? = withContext(Dispatchers.IO) {
        strokeCache.get(literal)?.let { return@withContext it }
        val database = openDb()
        database.rawQuery(
            "SELECT literal, stroke_count, category, paths_json, vectors_json FROM kanji_strokes WHERE literal = ? LIMIT 1",
            arrayOf(literal),
        ).use { c ->
            if (c.moveToFirst()) {
                val data = readStrokeData(c)
                strokeCache.put(literal, data)
                return@withContext data
            }
        }
        null
    }

    suspend fun loadHandwritingCandidates(targetStrokeCount: Int): List<KanjiStrokeData> = withContext(Dispatchers.IO) {
        val database = openDb()
        val minS = (targetStrokeCount - 1).coerceAtLeast(1)
        val maxS = targetStrokeCount + 1
        val list = mutableListOf<KanjiStrokeData>()
        database.rawQuery(
            """
            SELECT s.literal, s.stroke_count, s.category, s.paths_json, s.vectors_json
            FROM kanji_strokes s
            LEFT JOIN kanji k ON k.literal = s.literal
            WHERE s.stroke_count BETWEEN ? AND ?
              AND (s.category IN ('HIRAGANA', 'KATAKANA') OR COALESCE(k.jlpt, 0) > 0 OR COALESCE(k.grade, 0) > 0 OR COALESCE(k.freq, 999999) < 3000)
            ORDER BY COALESCE(k.freq, 5000) ASC
            LIMIT 1200
            """.trimIndent(),
            arrayOf(minS.toString(), maxS.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                list.add(readStrokeData(c))
            }
        }
        list
    }

    suspend fun getWordsContainingKanji(literal: String, limit: Int = 10): List<Lexeme> = withContext(Dispatchers.IO) {
        val database = openDb()
        val list = mutableListOf<Lexeme>()
        database.rawQuery(
            """
            SELECT id, expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern
            FROM lexemes
            WHERE expression LIKE ?
            ORDER BY freq_rank ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf("%$literal%", limit.toString()),
        ).use { c ->
            while (c.moveToNext()) list.add(readLexeme(c))
        }
        list
    }

    suspend fun loadJlptStarterLexemes(jlptLevel: Int, limit: Int = 15): List<Lexeme> = withContext(Dispatchers.IO) {
        val database = openDb()
        val list = mutableListOf<Lexeme>()
        database.rawQuery(
            """
            SELECT id, expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern
            FROM lexemes
            WHERE jlpt = ?
            ORDER BY freq_rank ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(jlptLevel.toString(), limit.toString()),
        ).use { c ->
            while (c.moveToNext()) list.add(readLexeme(c))
        }
        list
    }

    suspend fun loadAllGrammarPoints(): List<GrammarPoint> = withContext(Dispatchers.IO) {
        cachedGrammarCatalog?.let { return@withContext it }
        val database = openDb()
        val list = mutableListOf<GrammarPoint>()
        database.rawQuery(
            """
            SELECT id, jlpt, title_jp, formation, category, summary_en, summary_ru, nuance_en, nuance_ru, pattern_regex, examples_json
            FROM grammar_points
            ORDER BY jlpt DESC, id ASC
            """.trimIndent(),
            emptyArray(),
        ).use { c ->
            while (c.moveToNext()) {
                val examples = runCatching {
                    json.decodeFromString<List<GrammarExample>>(c.getString(10))
                }.getOrDefault(emptyList())
                list.add(
                    GrammarPoint(
                        id = c.getString(0),
                        jlpt = c.getInt(1),
                        titleJp = c.getString(2),
                        formation = c.getString(3),
                        category = c.getString(4),
                        summaryEn = c.getString(5),
                        summaryRu = c.getString(6),
                        nuanceEn = c.getString(7),
                        nuanceRu = c.getString(8),
                        patternRegex = c.getString(9),
                        examples = examples,
                    )
                )
            }
        }
        cachedGrammarCatalog = list
        list
    }

    suspend fun getGrammarPointsByIds(ids: List<String>): List<GrammarPoint> {
        if (ids.isEmpty()) return emptyList()
        val byId = loadAllGrammarPoints().associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    suspend fun getCoursePack(lessonId: String): List<org.tsumugi.core.model.CoursePackItem> = withContext(Dispatchers.IO) {
        val database = openDb()
        val items = mutableListOf<org.tsumugi.core.model.CoursePackItem>()
        runCatching {
            database.rawQuery(
                """
                SELECT lesson_id, item_type, item_key, sort_order
                FROM course_packs
                WHERE lesson_id = ?
                ORDER BY sort_order ASC
                """.trimIndent(),
                arrayOf(lessonId),
            ).use { c ->
                while (c.moveToNext()) {
                    val type = runCatching {
                        org.tsumugi.core.model.EntityType.valueOf(c.getString(1))
                    }.getOrNull() ?: continue
                    items.add(
                        org.tsumugi.core.model.CoursePackItem(
                            lessonId = c.getString(0),
                            itemType = type,
                            itemKey = c.getString(2),
                            sortOrder = c.getInt(3),
                        )
                    )
                }
            }
        }
        items
    }

    suspend fun loadStarterTexts(): List<MediaItem> = withContext(Dispatchers.IO) {
        val database = openDb()
        val items = mutableListOf<MediaItem>()
        database.rawQuery(
            """
            SELECT id, title_jp, title_en, title_ru, author_jp, level_hint, content
            FROM starter_texts
            ORDER BY id ASC
            """.trimIndent(),
            emptyArray(),
        ).use { c ->
            while (c.moveToNext()) {
                items.add(
                    MediaItem(
                        id = c.getString(0),
                        kind = MediaKind.STARTER,
                        titleJp = c.getString(1),
                        titleEn = c.getString(2),
                        titleRu = c.getString(3),
                        author = c.getString(4),
                        levelHint = c.getString(5),
                        content = c.getString(6),
                        isStarter = true,
                    )
                )
            }
        }
        items
    }

    suspend fun getDbStats(): CoreDbStats = withContext(Dispatchers.IO) {
        val database = openDb()
        val meta = mutableMapOf<String, String>()
        database.rawQuery("SELECT key, value FROM metadata", emptyArray()).use { c ->
            while (c.moveToNext()) meta[c.getString(0)] = c.getString(1)
        }
        val liveGrammar = database.rawQuery("SELECT COUNT(*) FROM grammar_points", emptyArray()).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        val liveStarter = database.rawQuery("SELECT COUNT(*) FROM starter_texts", emptyArray()).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        CoreDbStats(
            buildMode = meta["build_mode"] ?: "full",
            lexemeCount = meta["lexeme_count"]?.toIntOrNull() ?: 0,
            kanjiCount = meta["kanji_count"]?.toIntOrNull() ?: 0,
            strokeCount = meta["stroke_count"]?.toIntOrNull() ?: 0,
            grammarCount = liveGrammar.takeIf { it > 0 } ?: (meta["grammar_count"]?.toIntOrNull() ?: 0),
            sentenceCount = meta["sentence_count"]?.toIntOrNull() ?: 0,
            starterTextCount = liveStarter.takeIf { it > 0 } ?: (meta["starter_text_count"]?.toIntOrNull() ?: 0),
            unitCount = meta["unit_count"]?.toIntOrNull() ?: 0,
        )
    }

    /** Multi-radical intersection search (Kanji Study Pro / Renshuu style) across 13,108 kanji, matching both standalone and side-form radical variants (人/亻, 手/扌, 心/忄, 食/飠, 水/氵, etc.). */
    suspend fun searchKanjiByRadicals(selectedRadicals: Set<String>, limit: Int = 180): List<KanjiEntry> =
        withContext(Dispatchers.IO) {
            if (selectedRadicals.isEmpty()) return@withContext emptyList()
            val database = openDb()
            val clauses = mutableListOf<String>()
            val args = mutableListOf<String>()
            for (rad in selectedRadicals) {
                val variants = CoreDbBootstrapper.expandRadicalVariants(rad)
                val subClauses = mutableListOf<String>()
                for (v in variants) {
                    subClauses.add("(radicals LIKE ? OR prereq_kanji LIKE ? OR literal = ?)")
                    val like = "%$v%"
                    args.add(like)
                    args.add(like)
                    args.add(v)
                }
                clauses.add("(${subClauses.joinToString(" OR ")})")
            }
            val sql = """
                SELECT literal, strokes, grade, jlpt, freq, onyomi, kunyomi, meanings_en, meanings_ru,
                       radicals, prereq_kanji, mnemonic_en, mnemonic_ru
                FROM kanji
                WHERE ${clauses.joinToString(" AND ")}
                ORDER BY CASE WHEN jlpt > 0 THEN 0 ELSE 1 END, jlpt DESC, freq ASC, strokes ASC
                LIMIT $limit
            """.trimIndent()
            val list = mutableListOf<KanjiEntry>()
            database.rawQuery(sql, args.toTypedArray()).use { c ->
                while (c.moveToNext()) list.add(readKanji(c))
            }
            list
        }

    /** Offline search across 13,108 kanji by literal, kana/romaji onyomi/kunyomi, or Russian/English meanings. */
    suspend fun searchKanji(query: String, limit: Int = 120): List<KanjiEntry> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()
            val database = openDb()

            val exactKanji = KanaUtils.extractUniqueKanji(trimmed)
            val lower = trimmed.lowercase()
            val hira = KanaUtils.romajiToHiraganaLive(lower).trim()
            val kata = KanaUtils.hiraganaToKatakana(hira)
            val isAsciiOnly = trimmed.all { it.code < 128 }

            val clauses = mutableListOf<String>()
            val args = mutableListOf<String>()

            if (exactKanji.isNotEmpty()) {
                val placeholders = exactKanji.joinToString(",") { "?" }
                clauses.add("literal IN ($placeholders)")
                args.addAll(exactKanji)
            }

            val likeLower = "%$lower%"
            val likeTitle = "%${lower.replaceFirstChar { it.titlecase(java.util.Locale.ROOT) }}%"
            clauses.add("LOWER(meanings_ru) LIKE ?")
            args.add(likeLower)
            if (likeTitle != likeLower) {
                clauses.add("meanings_ru LIKE ?")
                args.add(likeTitle)
            }
            clauses.add("LOWER(meanings_en) LIKE ?")
            args.add(likeLower)

            if (hira.isNotEmpty() && hira.any { KanaUtils.isHiragana(it) }) {
                clauses.add("kunyomi LIKE ?")
                args.add("%$hira%")
                clauses.add("onyomi LIKE ?")
                args.add("%$kata%")
            }
            if (!isAsciiOnly) {
                clauses.add("onyomi LIKE ?")
                args.add("%$trimmed%")
                clauses.add("kunyomi LIKE ?")
                args.add("%$trimmed%")
            }

            val exactRankExpr = if (exactKanji.isNotEmpty()) {
                val ph = exactKanji.joinToString(",") { "?" }
                args.addAll(exactKanji)
                "CASE WHEN literal IN ($ph) THEN 0 ELSE 1 END"
            } else {
                "1"
            }

            val sql = """
                SELECT literal, strokes, grade, jlpt, freq, onyomi, kunyomi, meanings_en, meanings_ru,
                       radicals, prereq_kanji, mnemonic_en, mnemonic_ru
                FROM kanji
                WHERE ${clauses.joinToString(" OR ")}
                ORDER BY $exactRankExpr, CASE WHEN jlpt > 0 THEN 0 ELSE 1 END, jlpt DESC, freq ASC, strokes ASC
                LIMIT $limit
            """.trimIndent()

            val list = mutableListOf<KanjiEntry>()
            database.rawQuery(sql, args.toTypedArray()).use { c ->
                while (c.moveToNext()) list.add(readKanji(c))
            }
            list
        }

    /** Picks a valid offline Japanese word for the Shiritori Cat bot starting with [startChar]. */
    suspend fun findShiritoriBotWord(
        startChar: Char,
        usedReadings: Set<String>,
        minJlpt: Int = 0, // 4 = N5-N4, 3 = N5-N3, 0 = all 255k
    ): Lexeme? = withContext(Dispatchers.IO) {
        val database = openDb()
        val startHira = startChar.toString()
        val startKata = KanaUtils.hiraganaToKatakana(startHira)
        val jlptClause = if (minJlpt > 0) "AND jlpt >= $minJlpt" else ""
        val sql = """
            SELECT id, expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern
            FROM lexemes
            WHERE (reading LIKE ? OR reading LIKE ?)
              AND length(reading) BETWEEN 2 AND 7
              AND reading NOT LIKE '%ん'
              AND reading NOT LIKE '%ン'
              AND (gloss_ru != '' OR gloss_en != '')
              $jlptClause
            ORDER BY freq_rank ASC
            LIMIT 80
        """.trimIndent()
        val pool = mutableListOf<Lexeme>()
        database.rawQuery(sql, arrayOf("$startHira%", "$startKata%")).use { c ->
            while (c.moveToNext()) {
                val lex = readLexeme(c)
                val norm = KanaUtils.katakanaToHiragana(lex.reading)
                    .filter { KanaUtils.isHiragana(it) || it == 'ー' }
                if (norm.length >= 2 && !norm.endsWith('ん') && norm !in usedReadings) {
                    pool.add(lex)
                }
            }
        }
        pool.take(25).randomOrNull()
    }

    /** Looks up a player's Shiritori move (accepting kanji, hiragana, or katakana). */
    suspend fun lookupShiritoriWord(rawInput: String): Lexeme? = withContext(Dispatchers.IO) {
        val term = rawInput.trim()
        if (term.isEmpty()) return@withContext null
        val hira = KanaUtils.katakanaToHiragana(term)
        val kata = KanaUtils.hiraganaToKatakana(hira)
        val database = openDb()
        database.rawQuery(
            """
            SELECT id, expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern
            FROM lexemes
            WHERE expression = ? OR reading = ? OR reading = ?
            ORDER BY freq_rank ASC
            LIMIT 1
            """.trimIndent(),
            arrayOf(term, hira, kata),
        ).use { c ->
            if (c.moveToFirst()) readLexeme(c) else null
        }
    }

    /** Loads frequency-sorted lexemes for a JLPT level (used for Mock Exams, Crosswords, Quiz distractors). */
    suspend fun loadLexemesByJlpt(jlpt: Int, limit: Int = 120): List<Lexeme> = withContext(Dispatchers.IO) {
        val database = openDb()
        val list = mutableListOf<Lexeme>()
        val where = if (jlpt in 1..5) "WHERE jlpt = $jlpt" else "WHERE jlpt > 0"
        database.rawQuery(
            """
            SELECT id, expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern
            FROM lexemes
            $where
              AND (gloss_ru != '' OR gloss_en != '')
              AND length(reading) >= 2
            ORDER BY freq_rank ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) list.add(readLexeme(c))
        }
        list
    }

    /** Loads Tatoeba JP-RU-EN sentences matched by `jlpt_hint` & length to a JLPT level for Listening Mock Exams. */
    suspend fun loadListeningSentencesForJlpt(jlpt: Int, limit: Int = 30): List<ExampleSentence> =
        withContext(Dispatchers.IO) {
            val database = openDb()
            val (minLen, maxLen) = when (jlpt) {
                5 -> 6 to 20
                4 -> 10 to 28
                3 -> 14 to 38
                2 -> 18 to 50
                else -> 22 to 68
            }
            val list = mutableListOf<ExampleSentence>()
            runCatching {
                database.rawQuery(
                    """
                    SELECT id, jp, reading, en, ru, jlpt_hint
                    FROM sentences
                    WHERE length(jp) BETWEEN ? AND ?
                      AND ru != ''
                      AND en != ''
                    ORDER BY CASE WHEN jlpt_hint = ? THEN 0 WHEN jlpt_hint >= ? THEN 1 ELSE 2 END, RANDOM()
                    LIMIT ?
                    """.trimIndent(),
                    arrayOf(minLen.toString(), maxLen.toString(), jlpt.toString(), jlpt.toString(), limit.toString()),
                ).use { c ->
                    while (c.moveToNext()) {
                        list.add(
                            ExampleSentence(
                                id = c.getLong(0),
                                jp = c.getString(1),
                                reading = c.getString(2),
                                en = c.getString(3),
                                ru = c.getString(4),
                                jlptHint = c.getInt(5),
                            )
                        )
                    }
                }
            }
            list
        }

    private fun loadKanaList(database: SQLiteDatabase, category: String): List<KanjiEntry> {
        val list = mutableListOf<KanjiEntry>()
        database.rawQuery(
            "SELECT literal, stroke_count FROM kanji_strokes WHERE category = ?",
            arrayOf(category),
        ).use { c ->
            while (c.moveToNext()) {
                val lit = c.getString(0)
                val strokes = c.getInt(1)
                list.add(
                    KanjiEntry(
                        literal = lit,
                        strokes = strokes,
                        grade = 0,
                        jlpt = 5,
                        freq = 0,
                        onyomi = emptyList(),
                        kunyomi = listOf(KanaUtils.katakanaToHiragana(lit)),
                        meaningsEn = if (category == "HIRAGANA") "Hiragana" else "Katakana",
                        meaningsRu = if (category == "HIRAGANA") "Хирагана" else "Катакана",
                        radicals = emptyList(),
                    )
                )
            }
        }
        val orderStr = if (category == "HIRAGANA") GOJUON_HIRAGANA else GOJUON_KATAKANA
        return list.sortedWith(
            compareBy<KanjiEntry> { entry ->
                val idx = orderStr.indexOf(entry.literal)
                if (idx >= 0) idx else 1000 + (entry.literal.firstOrNull()?.code ?: 0)
            }
        )
    }

    private fun queryKanjiByJlpt(database: SQLiteDatabase, jlpt: Int): List<KanjiEntry> {
        val list = mutableListOf<KanjiEntry>()
        database.rawQuery(
            """
            SELECT k.literal, k.strokes, k.grade, k.jlpt, k.freq, k.onyomi, k.kunyomi, k.meanings_en, k.meanings_ru,
                   k.radicals, k.prereq_kanji, k.mnemonic_en, k.mnemonic_ru
            FROM kanji k
            INNER JOIN kanji_strokes s ON s.literal = k.literal
            WHERE k.jlpt = ?
            ORDER BY k.freq ASC, k.strokes ASC
            LIMIT 1500
            """.trimIndent(),
            arrayOf(jlpt.toString()),
        ).use { c ->
            while (c.moveToNext()) list.add(readKanji(c))
        }
        return list
    }

    private fun queryExactAll(database: SQLiteDatabase, term: String): List<Lexeme> {
        val list = mutableListOf<Lexeme>()
        database.rawQuery(
            """
            SELECT id, expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern
            FROM lexemes
            WHERE expression = ? OR reading = ?
            ORDER BY CASE WHEN expression = ? THEN 0 ELSE 1 END, freq_rank ASC
            LIMIT 12
            """.trimIndent(),
            arrayOf(term, term, term),
        ).use { c ->
            while (c.moveToNext()) list.add(readLexeme(c))
        }
        return list
    }

    private fun queryPrefix(database: SQLiteDatabase, prefix: String, limit: Int): List<Lexeme> {
        val list = mutableListOf<Lexeme>()
        val like = "$prefix%"
        database.rawQuery(
            """
            SELECT id, expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern
            FROM lexemes
            WHERE expression LIKE ? OR reading LIKE ?
            ORDER BY freq_rank ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(like, like, limit.toString()),
        ).use { c ->
            while (c.moveToNext()) list.add(readLexeme(c))
        }
        return list
    }

    private fun queryFts(database: SQLiteDatabase, ftsQuery: String, limit: Int): List<Lexeme> {
        val list = mutableListOf<Lexeme>()
        runCatching {
            database.rawQuery(
                """
                SELECT l.id, l.expression, l.reading, l.pos, l.gloss_en, l.gloss_ru, l.freq_rank, l.jlpt, l.pitch_pattern
                FROM lexemes_fts f
                JOIN lexemes l ON l.id = f.rowid
                WHERE lexemes_fts MATCH ?
                ORDER BY l.freq_rank ASC
                LIMIT ?
                """.trimIndent(),
                arrayOf(ftsQuery, limit.toString()),
            ).use { c ->
                while (c.moveToNext()) list.add(readLexeme(c))
            }
        }
        return list
    }

    private fun readLexeme(c: Cursor): Lexeme = Lexeme(
        id = c.getLong(0),
        expression = c.getString(1),
        reading = c.getString(2),
        pos = c.getString(3),
        glossEn = c.getString(4),
        glossRu = c.getString(5),
        freqRank = c.getInt(6),
        jlpt = c.getInt(7),
        pitchPattern = c.getString(8),
        sourceDict = "JMdict",
    )

    private fun readSentence(c: Cursor): ExampleSentence = ExampleSentence(
        id = c.getLong(0),
        jp = c.getString(1),
        reading = c.getString(2),
        en = c.getString(3),
        ru = c.getString(4),
        jlptHint = c.getInt(5),
    )

    private fun readKanji(c: Cursor): KanjiEntry = KanjiEntry(
        literal = c.getString(0),
        strokes = c.getInt(1),
        grade = c.getInt(2),
        jlpt = c.getInt(3),
        freq = c.getInt(4),
        onyomi = c.getString(5).split(',').filter { it.isNotBlank() },
        kunyomi = c.getString(6).split(',').filter { it.isNotBlank() },
        meaningsEn = c.getString(7),
        meaningsRu = c.getString(8),
        radicals = c.getString(9).split(',').filter { it.isNotBlank() },
        prereqKanji = if (c.columnCount > 10) c.getString(10).split(',').filter { it.isNotBlank() } else emptyList(),
        mnemonicEn = if (c.columnCount > 11) c.getString(11) else "",
        mnemonicRu = if (c.columnCount > 12) c.getString(12) else "",
    )

    private fun readStrokeData(c: Cursor): KanjiStrokeData = KanjiStrokeData(
        literal = c.getString(0),
        strokeCount = c.getInt(1),
        category = c.getString(2),
        svgPaths = runCatching { json.decodeFromString<List<String>>(c.getString(3)) }.getOrDefault(emptyList()),
        vectors = runCatching { json.decodeFromString<List<List<Int>>>(c.getString(4)) }.getOrDefault(emptyList()),
    )

    private fun sanitizeFtsQuery(raw: String): String = CoreDbBootstrapper.sanitizeFtsQuery(raw)

    companion object {
        private const val GOJUON_HIRAGANA =
            "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん" +
                "がぎぐげござじずぜぞだぢづでどばびぶべぼぱぴぷぺぽぁぃぅぇぉゃゅょっ"

        private const val GOJUON_KATAKANA =
            "アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲン" +
                "ガギグゲゴザジズゼゾダヂヅデドバビブベボパピプペポァィゥェォャュョッヴ"
    }
}
