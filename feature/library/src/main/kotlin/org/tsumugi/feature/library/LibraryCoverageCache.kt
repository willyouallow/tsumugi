package org.tsumugi.feature.library

import org.tsumugi.core.model.BookCoverage
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme
import org.tsumugi.core.nlp.MorphologicalEngine
import java.util.concurrent.ConcurrentHashMap

/**
 * Caches Kuromoji + SQLite tokenization per media item so that updates to the learner's
 * `lexemeStatusMap` recompute library coverage and `i+1` counts in pure memory (< 1 ms)
 * instead of re-tokenizing all 60+ texts and running thousands of SQLite queries.
 */
internal class LibraryCoverageCache(
    private val maxEntries: Int = 256,
) {
    internal data class CachedTextIndex(
        val contentKeyFrequencies: Map<String, Int>,
        val totalContentTokens: Int,
        val sentenceKeyGroups: List<List<String>>,
    ) {
        fun evaluate(statusMap: Map<String, KnowledgeStatus>): BookCoverage {
            if (totalContentTokens == 0) {
                return BookCoverage(0, 0, 0, 0, 0f, 0)
            }
            var knownInstances = 0
            var knownUnique = 0
            var learningUnique = 0
            for ((key, count) in contentKeyFrequencies) {
                when (statusMap[key] ?: KnowledgeStatus.NEW) {
                    KnowledgeStatus.KNOWN -> {
                        knownUnique += 1
                        knownInstances += count
                    }
                    KnowledgeStatus.LEARNING -> {
                        learningUnique += 1
                    }
                    else -> Unit
                }
            }
            var iPlusOneCount = 0
            val sentenceUnknowns = HashSet<String>(4)
            for (group in sentenceKeyGroups) {
                sentenceUnknowns.clear()
                for (key in group) {
                    val status = statusMap[key] ?: KnowledgeStatus.NEW
                    if (status != KnowledgeStatus.KNOWN && status != KnowledgeStatus.IGNORED) {
                        sentenceUnknowns.add(key)
                        if (sentenceUnknowns.size > 1) break
                    }
                }
                if (sentenceUnknowns.size == 1) {
                    iPlusOneCount += 1
                }
            }
            val coverage = (knownInstances.toFloat() / totalContentTokens.toFloat()) * 100f
            return BookCoverage(
                totalContentTokens = totalContentTokens,
                uniqueLexemes = contentKeyFrequencies.size,
                knownUniqueLexemes = knownUnique,
                learningUniqueLexemes = learningUnique,
                coveragePercent = coverage,
                iPlusOneSentenceCount = iPlusOneCount,
            )
        }
    }

    private val cache = ConcurrentHashMap<String, CachedTextIndex>()

    fun analyze(
        mediaId: String,
        content: String,
        tokenizer: MorphologicalEngine,
        lookupExact: (String) -> Lexeme?,
        lookupWithReading: (String, String) -> Lexeme?,
        statusMap: Map<String, KnowledgeStatus>,
    ): BookCoverage {
        if (content.isBlank()) return BookCoverage(0, 0, 0, 0, 0f, 0)
        val cacheKey = "$mediaId:${content.length}:${content.hashCode()}"
        val index = cache.getOrPut(cacheKey) {
            if (cache.size >= maxEntries) {
                // Evict oldest-ish arbitrary subset to bound memory cleanly
                val toDrop = cache.keys.take(maxEntries / 4)
                toDrop.forEach { cache.remove(it) }
            }
            buildIndex(
                text = sampleRepresentativeText(content),
                tokenizer = tokenizer,
                lookupExact = lookupExact,
                lookupWithReading = lookupWithReading,
            )
        }
        return index.evaluate(statusMap)
    }

    fun size(): Int = cache.size

    companion object {
        private val SENTENCE_SEPARATORS = setOf('。', '！', '？', '!', '?', '\n')
        private const val MAX_SAMPLE_CHARS = 12_000

        /**
         * For normal texts (<= 12k chars), tokenizes the entire text.
         * For long EPUB/Aozora books (> 12k chars), takes representative slices across
         * beginning, middle, and end instead of only the first page.
         */
        internal fun sampleRepresentativeText(content: String): String {
            if (content.length <= MAX_SAMPLE_CHARS) return content
            val slice = MAX_SAMPLE_CHARS / 3
            val midStart = ((content.length - slice) / 2).coerceAtLeast(slice)
            val tailStart = (content.length - slice).coerceAtLeast(midStart + slice)
            return buildString(MAX_SAMPLE_CHARS + 4) {
                append(content, 0, slice)
                append('\n')
                append(content, midStart, (midStart + slice).coerceAtMost(content.length))
                append('\n')
                append(content, tailStart, content.length)
            }
        }

        internal fun buildIndex(
            text: String,
            tokenizer: MorphologicalEngine,
            lookupExact: (String) -> Lexeme?,
            lookupWithReading: (String, String) -> Lexeme?,
        ): CachedTextIndex {
            val tokens = tokenizer.tokenize(
                text = text,
                lookupExact = lookupExact,
                knowledgeLookup = { KnowledgeStatus.NEW },
                lookupWithReading = lookupWithReading,
            )
            val freq = LinkedHashMap<String, Int>()
            var totalContent = 0
            val sentenceGroups = ArrayList<List<String>>()
            var currentGroup = ArrayList<String>(12)

            for (tok in tokens) {
                if (!tok.isContentWord && tok.surface.length == 1 && tok.surface[0] in SENTENCE_SEPARATORS) {
                    if (currentGroup.size >= 2) {
                        sentenceGroups.add(currentGroup)
                        currentGroup = ArrayList(12)
                    } else {
                        currentGroup.clear()
                    }
                } else if (tok.isContentWord) {
                    val key = tok.resolvedKnowledgeKey
                    freq[key] = (freq[key] ?: 0) + 1
                    totalContent += 1
                    currentGroup.add(key)
                }
            }
            if (currentGroup.size >= 2) {
                sentenceGroups.add(currentGroup)
            }
            return CachedTextIndex(
                contentKeyFrequencies = freq,
                totalContentTokens = totalContent,
                sentenceKeyGroups = sentenceGroups,
            )
        }
    }
}
