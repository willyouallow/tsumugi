package org.tsumugi.core.nlp

import com.atilika.kuromoji.ipadic.Tokenizer
import org.tsumugi.core.model.BookCoverage
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.TextToken

/**
 * Production Japanese morphological analyzer backed by Kuromoji IPADIC (MeCab Viterbi lattice).
 *
 * Provides context-aware word segmentation, POS filtering (separating content lexemes from
 * particles/auxiliaries/punctuation), accurate dictionary lemmatization (`baseForm`), and
 * context-disambiguated Hiragana readings for adaptive furigana and exact $i+1$ coverage.
 */
class KuromojiMorphologicalEngine(
    private val fallback: MorphologicalEngine = DictionaryLongestMatchEngine(),
) : MorphologicalEngine {

    private val sentenceSeparators = setOf('。', '！', '？', '!', '?', '\n')
    private val contentPosLevel1 = setOf("名詞", "動詞", "形容詞", "副詞", "連体詞", "接続詞", "感動詞")
    private val ignoredPosLevel2 = setOf("非自立", "特殊")

    fun rawTokens(text: String): List<com.atilika.kuromoji.ipadic.Token> {
        if (text.isBlank()) return emptyList()
        return sharedTokenizer?.tokenize(text).orEmpty()
    }

    override fun tokenize(
        text: String,
        lookupExact: (String) -> Lexeme?,
        knowledgeLookup: (String) -> KnowledgeStatus,
        lookupWithReading: ((String, String) -> Lexeme?)?,
    ): List<TextToken> {
        if (text.isEmpty()) return emptyList()
        val tokenizer = sharedTokenizer ?: return fallback.tokenize(text, lookupExact, knowledgeLookup, lookupWithReading)

        val rawTokens = tokenizer.tokenize(text)
        if (rawTokens.isEmpty()) return emptyList()

        val result = ArrayList<TextToken>(rawTokens.size)
        for (tk in rawTokens) {
            val surface = tk.surface
            if (surface.isEmpty()) continue
            val start = tk.position
            val end = (start + surface.length).coerceAtMost(text.length)

            val pos1 = tk.partOfSpeechLevel1 ?: ""
            val pos2 = tk.partOfSpeechLevel2 ?: ""
            val rawBase = tk.baseForm?.takeIf { it.isNotBlank() && it != "*" } ?: surface
            val rawReading = tk.reading?.takeIf { it.isNotBlank() && it != "*" }
                ?.let { KanaUtils.katakanaToHiragana(it) }

            val isJapaneseContent = pos1 in contentPosLevel1 &&
                pos2 !in ignoredPosLevel2 &&
                surface.any { KanaUtils.isJapaneseChar(it) }

            if (!isJapaneseContent) {
                result.add(
                    TextToken(
                        surface = surface,
                        baseForm = rawBase,
                        reading = rawReading,
                        startIndex = start,
                        endIndex = end,
                        isContentWord = false,
                        status = KnowledgeStatus.IGNORED,
                    )
                )
                continue
            }

            // Prefer reading-disambiguated canonical dictionary lexeme so homographs (本::ほん vs もと, 人::ひと vs じん)
            // stay 100% synchronized between the Course, FSRS, Reader, and Library coverage.
            val lex = if (rawReading != null && lookupWithReading != null) {
                lookupWithReading(rawBase, rawReading)
                    ?: lookupWithReading(surface, rawReading)
                    ?: lookupExact(rawBase)
                    ?: lookupExact(surface)
            } else {
                lookupExact(rawBase) ?: lookupExact(surface)
            }
            val canonicalBase = lex?.expression ?: rawBase
            val displayReading = rawReading ?: lex?.reading
            val knowledgeKey = if (lex != null) {
                lex.knowledgeKey
            } else {
                "$canonicalBase::${displayReading.orEmpty()}"
            }
            val status = knowledgeLookup(knowledgeKey)

            result.add(
                TextToken(
                    surface = surface,
                    baseForm = canonicalBase,
                    reading = displayReading,
                    startIndex = start,
                    endIndex = end,
                    isContentWord = true,
                    status = status,
                    knowledgeKey = knowledgeKey,
                )
            )
        }
        return result
    }

    override fun analyzeCoverage(
        text: String,
        lookupExact: (String) -> Lexeme?,
        knowledgeLookup: (String) -> KnowledgeStatus,
        lookupWithReading: ((String, String) -> Lexeme?)?,
    ): BookCoverage {
        val tokens = tokenize(text, lookupExact, knowledgeLookup, lookupWithReading)
        val contentTokens = tokens.filter { it.isContentWord }
        if (contentTokens.isEmpty()) {
            return BookCoverage(0, 0, 0, 0, 0f, 0)
        }

        val uniqueStatus = LinkedHashMap<String, KnowledgeStatus>()
        var knownInstances = 0
        for (tok in contentTokens) {
            val key = tok.resolvedKnowledgeKey
            uniqueStatus.putIfAbsent(key, tok.status)
            if (tok.status == KnowledgeStatus.KNOWN) {
                knownInstances += 1
            }
        }

        var iPlusOneCount = 0
        val currentSentenceUnknowns = HashSet<String>()
        var currentSentenceContentCount = 0

        for (tok in tokens) {
            if (!tok.isContentWord && tok.surface.length == 1 && tok.surface[0] in sentenceSeparators) {
                if (currentSentenceContentCount >= 2 && currentSentenceUnknowns.size == 1) {
                    iPlusOneCount += 1
                }
                currentSentenceUnknowns.clear()
                currentSentenceContentCount = 0
            } else if (tok.isContentWord) {
                currentSentenceContentCount += 1
                if (tok.status != KnowledgeStatus.KNOWN && tok.status != KnowledgeStatus.IGNORED) {
                    currentSentenceUnknowns.add(tok.resolvedKnowledgeKey)
                }
            }
        }
        if (currentSentenceContentCount >= 2 && currentSentenceUnknowns.size == 1) {
            iPlusOneCount += 1
        }

        val knownUnique = uniqueStatus.values.count { it == KnowledgeStatus.KNOWN }
        val learningUnique = uniqueStatus.values.count { it == KnowledgeStatus.LEARNING }
        val coverage = (knownInstances.toFloat() / contentTokens.size.toFloat()) * 100f

        return BookCoverage(
            totalContentTokens = contentTokens.size,
            uniqueLexemes = uniqueStatus.size,
            knownUniqueLexemes = knownUnique,
            learningUniqueLexemes = learningUnique,
            coveragePercent = coverage,
            iPlusOneSentenceCount = iPlusOneCount,
        )
    }

    companion object {
        private val sharedTokenizer: Tokenizer? by lazy {
            runCatching { Tokenizer() }.getOrNull()
        }

        internal data class SentenceComparison(
            val particles: Boolean = false, val ending: Boolean = false,
            val sequence: Boolean = false, val equivalent: Boolean = false,
        )

        internal fun compareSentence(input: String, variants: List<String>): SentenceComparison {
            if (input.isBlank() || input.length > 300) return SentenceComparison()
            val tokenizer = sharedTokenizer ?: return SentenceComparison()
            data class Shape(
                val kana: String,
                val markers: List<String>,
                val ending: List<String>,
                val words: List<String>,
                val surfaces: List<String>,
            )
            fun analyze(text: String): Shape {
                val tokens = tokenizer.tokenize(text)
                fun reading(t: com.atilika.kuromoji.ipadic.Token): String =
                    KanaUtils.katakanaToHiragana(t.reading?.takeUnless { it == "*" } ?: t.surface)
                val tail = tokens.indexOfLast { it.partOfSpeechLevel1 in setOf("動詞", "形容詞", "名詞") }
                return Shape(
                    tokens.joinToString("") { reading(it) },
                    tokens.filter { it.partOfSpeechLevel1 == "助詞" }.map { it.surface },
                    tokens.drop(tail.coerceAtLeast(0)).map { reading(it) },
                    tokens.filter { it.partOfSpeechLevel1 !in setOf("助詞", "助動詞", "記号") }.map { reading(it) },
                    tokens.map { it.surface },
                )
            }
            val actual = analyze(input)
            val candidates = variants.map { text ->
                val expected = analyze(text)
                val markers = actual.markers == expected.markers
                val ending = actual.ending == expected.ending
                val order = actual.words == expected.words && expected.words.isNotEmpty()
                val kanjiCompatible = if (!KanaUtils.containsKanji(text)) {
                    // Pure-kana variant: accept valid kanji tokens whose Kuromoji reading matches
                    true
                } else if (actual.surfaces.size == expected.surfaces.size) {
                    actual.surfaces.zip(expected.surfaces).all { (actSurf, expSurf) ->
                        if (!KanaUtils.containsKanji(actSurf)) true
                        else if (!KanaUtils.containsKanji(expSurf)) true
                        else actSurf.filter { KanaUtils.containsKanji(it.toString()) }.all { it in expSurf }
                    }
                } else {
                    input.filter { KanaUtils.containsKanji(it.toString()) }.all { it in text }
                }
                SentenceComparison(
                    markers,
                    ending,
                    order,
                    kanjiCompatible && markers && ending && order && actual.kana == expected.kana,
                )
            }
            return candidates.maxByOrNull {
                if (it.equivalent) 4 else listOf(it.particles, it.ending, it.sequence).count { ok -> ok }
            } ?: SentenceComparison()
        }

        val shared: KuromojiMorphologicalEngine by lazy { KuromojiMorphologicalEngine() }

        /**
         * Returns context-accurate hiragana for a character [range] inside [jp].
         * Prefers exact prefix/suffix alignment against [fullReadingHint] (when pure kana),
         * then falls back to Kuromoji IPADIC contextual token readings. Never performs
         * blind character-by-character kanji replacement.
         */
        fun extractKanaForSpan(jp: String, range: IntRange, fullReadingHint: String = ""): String? {
            if (jp.isEmpty() || range.first < 0 || range.last >= jp.length || range.first > range.last) return null
            val matched = jp.substring(range)
            if (!KanaUtils.containsKanji(matched)) return KanaUtils.katakanaToHiragana(matched)

            val tokenizer = sharedTokenizer
            // Helper: tokenize full sentence and read a sub-span [startExcl..endExcl) using Kuromoji readings
            fun kuromojiReadFull(text: String): List<Triple<Int, Int, String>> {
                if (tokenizer == null || text.isEmpty()) return emptyList()
                return tokenizer.tokenize(text).mapNotNull { tk ->
                    val surf = tk.surface
                    if (surf.isEmpty()) return@mapNotNull null
                    val s = tk.position
                    val e = (s + surf.length).coerceAtMost(text.length)
                    val rdg = tk.reading?.takeIf { it.isNotBlank() && it != "*" }
                        ?.let { KanaUtils.katakanaToHiragana(it) }
                        ?: KanaUtils.katakanaToHiragana(surf)
                    Triple(s, e, rdg)
                }
            }

            val tokens = kuromojiReadFull(jp)
            val spanStart = range.first
            val spanEnd = range.last + 1

            // Strategy 1: Exact reading-hint alignment using Kuromoji readings of before/after spans
            val cleanHint = KanaUtils.katakanaToHiragana(fullReadingHint.trim()).replace(" ", "").replace("　", "")
            if (cleanHint.isNotBlank() && !KanaUtils.containsKanji(cleanHint) && tokens.isNotEmpty()) {
                val beforeTokens = tokens.filter { it.second <= spanStart }
                val afterTokens = tokens.filter { it.first >= spanEnd }
                val alignedBefore = beforeTokens.isEmpty() || beforeTokens.last().second == spanStart
                val alignedAfter = afterTokens.isEmpty() || afterTokens.first().first == spanEnd
                if (alignedBefore && alignedAfter) {
                    val beforeKana = beforeTokens.joinToString("") { it.third }.replace(" ", "").replace("　", "")
                    val afterKana = afterTokens.joinToString("") { it.third }.replace(" ", "").replace("　", "")
                    if (cleanHint.startsWith(beforeKana) && cleanHint.endsWith(afterKana) &&
                        cleanHint.length > beforeKana.length + afterKana.length
                    ) {
                        val sliced = cleanHint.substring(beforeKana.length, cleanHint.length - afterKana.length)
                        if (sliced.isNotBlank() && !KanaUtils.containsKanji(sliced)) return sliced
                    }
                }
            }

            // Strategy 2: Contextual Kuromoji token stitching across the matched span
            if (tokens.isNotEmpty()) {
                val sb = StringBuilder()
                var ok = true
                for ((tStart, tEnd, tReading) in tokens) {
                    if (tEnd <= spanStart || tStart >= spanEnd) continue
                    if (tStart >= spanStart && tEnd <= spanEnd) {
                        // Whole token is inside matched span
                        if (KanaUtils.containsKanji(tReading)) {
                            ok = false
                            break
                        }
                        sb.append(tReading)
                    } else {
                        // Partial overlap at span boundary: trim pure-kana prefix/suffix if present
                        val surf = jp.substring(tStart, tEnd)
                        val clipStart = (spanStart - tStart).coerceAtLeast(0)
                        val clipEnd = (spanEnd - tStart).coerceAtMost(surf.length)
                        val clipped = surf.substring(clipStart, clipEnd)
                        if (!KanaUtils.containsKanji(clipped)) {
                            sb.append(KanaUtils.katakanaToHiragana(clipped))
                        } else {
                            // Try stripping matching kana prefix/suffix from token reading
                            val leftSkip = surf.substring(0, clipStart)
                            val rightSkip = surf.substring(clipEnd)
                            var sub = tReading
                            if (leftSkip.isNotEmpty() && !KanaUtils.containsKanji(leftSkip)) {
                                val lh = KanaUtils.katakanaToHiragana(leftSkip)
                                if (sub.startsWith(lh)) sub = sub.removePrefix(lh)
                            }
                            if (rightSkip.isNotEmpty() && !KanaUtils.containsKanji(rightSkip)) {
                                val rh = KanaUtils.katakanaToHiragana(rightSkip)
                                if (sub.endsWith(rh)) sub = sub.removeSuffix(rh)
                            }
                            if (sub.isNotBlank() && !KanaUtils.containsKanji(sub)) {
                                sb.append(sub)
                            } else {
                                ok = false
                                break
                            }
                        }
                    }
                }
                val stitched = sb.toString()
                if (ok && stitched.isNotBlank() && !KanaUtils.containsKanji(stitched)) return stitched
            }

            // Strategy 3: Tokenize matched substring directly as final Kuromoji pass
            if (tokenizer != null) {
                val direct = tokenizer.tokenize(matched).joinToString("") { tk ->
                    val r = tk.reading?.takeIf { it.isNotBlank() && it != "*" } ?: tk.surface
                    KanaUtils.katakanaToHiragana(r)
                }
                if (direct.isNotBlank() && !KanaUtils.containsKanji(direct)) return direct
            }
            return null
        }
    }
}
