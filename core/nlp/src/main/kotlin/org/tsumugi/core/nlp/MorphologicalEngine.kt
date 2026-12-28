package org.tsumugi.core.nlp

import org.tsumugi.core.model.BookCoverage
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.model.TextToken

/**
 * Pluggable Japanese morphological analyzer interface.
 *
 * Phase 0 ships with [DictionaryLongestMatchEngine] (zero RAM overhead, pure Kotlin).
 * Phase 1+ can drop in an off-heap mmap Sudachi or Rust Lindera implementation behind
 * this exact interface without touching Reader or Knowledge Graph code.
 */
interface MorphologicalEngine {
    fun tokenize(
        text: String,
        lookupExact: (String) -> Lexeme?,
        knowledgeLookup: (String) -> KnowledgeStatus,
        lookupWithReading: ((String, String) -> Lexeme?)? = null,
    ): List<TextToken>

    fun analyzeCoverage(
        text: String,
        lookupExact: (String) -> Lexeme?,
        knowledgeLookup: (String) -> KnowledgeStatus,
        lookupWithReading: ((String, String) -> Lexeme?)? = null,
    ): BookCoverage
}

/**
 * Lightweight, zero-overhead longest-match + deinflection tokenizer.
 * Scans forward greedily up to [maxWindow] characters, checking exact dictionary entries
 * and deinflected stems so even inflected verbs/adjectives resolve cleanly to base lexemes.
 */
class DictionaryLongestMatchEngine(
    private val maxWindow: Int = 10,
) : MorphologicalEngine {

    private val sentenceSeparators = setOf('。', '！', '？', '!', '?', '\n')
    private val nonWordChars = setOf(
        '、', '。', '「', '」', '『', '』', '（', '）', '(', ')', '・', '…', '―',
        '！', '？', '!', '?', ' ', '\t', '\r', '\n', '　', ',', '.', '：', ':', '；', ';',
    )

    override fun tokenize(
        text: String,
        lookupExact: (String) -> Lexeme?,
        knowledgeLookup: (String) -> KnowledgeStatus,
        lookupWithReading: ((String, String) -> Lexeme?)?,
    ): List<TextToken> {
        if (text.isEmpty()) return emptyList()
        val tokens = mutableListOf<TextToken>()
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            if (ch in nonWordChars || !KanaUtils.isJapaneseChar(ch)) {
                tokens.add(
                    TextToken(
                        surface = ch.toString(),
                        baseForm = ch.toString(),
                        reading = null,
                        startIndex = i,
                        endIndex = i + 1,
                        isContentWord = false,
                        status = KnowledgeStatus.IGNORED,
                    )
                )
                i += 1
                continue
            }

            val endLimit = minOf(text.length, i + maxWindow)
            var matchedLexeme: Lexeme? = null
            var matchedLen = 0

            // Prefer longest match that maps to a dictionary entry (exact or deinflected)
            for (len in (endLimit - i) downTo 1) {
                val slice = text.substring(i, i + len)
                if (slice.any { it in nonWordChars }) continue

                val exact = lookupExact(slice)
                if (exact != null) {
                    matchedLexeme = exact
                    matchedLen = len
                    break
                }

                if (len >= 2) {
                    val deinflected = Deinflector.deinflect(slice)
                    val found = deinflected
                        .drop(1)
                        .firstNotNullOfOrNull { cand ->
                            val lex = lookupExact(cand.term)
                            if (lex != null && Deinflector.matchesPos(lex.pos, cand.rulesMask)) lex else null
                        }
                    if (found != null) {
                        matchedLexeme = found
                        matchedLen = len
                        break
                    }
                }
            }

            if (matchedLexeme != null && matchedLen > 0) {
                val surface = text.substring(i, i + matchedLen)
                val status = knowledgeLookup(matchedLexeme.knowledgeKey)
                tokens.add(
                    TextToken(
                        surface = surface,
                        baseForm = matchedLexeme.expression,
                        reading = matchedLexeme.reading,
                        startIndex = i,
                        endIndex = i + matchedLen,
                        isContentWord = true,
                        status = status,
                        knowledgeKey = matchedLexeme.knowledgeKey,
                    )
                )
                i += matchedLen
            } else {
                // Single unmatched kana/particle character
                tokens.add(
                    TextToken(
                        surface = ch.toString(),
                        baseForm = ch.toString(),
                        reading = null,
                        startIndex = i,
                        endIndex = i + 1,
                        isContentWord = false,
                        status = KnowledgeStatus.IGNORED,
                    )
                )
                i += 1
            }
        }
        return tokens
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

        // Count i+1 sentences (sentences containing at least 2 content words and exactly 1 unknown unique word)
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
}
