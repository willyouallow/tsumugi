package org.tsumugi.core.nlp

import org.tsumugi.core.model.GrammarMatch
import org.tsumugi.core.model.GrammarPoint

/**
 * Live in-context Japanese grammar pattern detector.
 * Scans any sentence from the Reader, Video subtitles, or Manga bubbles against compiled
 * grammar regexes to surface matching grammar rules directly inside tap lookups.
 */
object GrammarDetector {

    private val regexCache = HashMap<String, Regex>()

    fun detect(sentence: String, catalog: List<GrammarPoint>): List<GrammarMatch> {
        if (sentence.isBlank() || catalog.isEmpty()) return emptyList()
        val matches = mutableListOf<GrammarMatch>()

        for (point in catalog) {
            if (point.patternRegex.isBlank()) continue
            val regex = synchronized(regexCache) {
                regexCache.getOrPut(point.patternRegex) { Regex(point.patternRegex) }
            }
            val hit = regex.find(sentence)
            if (hit != null) {
                matches.add(
                    GrammarMatch(
                        grammar = point,
                        matchedText = hit.value,
                        startIndex = hit.range.first,
                        endIndex = hit.range.last + 1,
                    )
                )
            }
        }

        // Prefer longer, more specific matches first (e.g. 〜なければならない before 〜ない)
        return matches
            .sortedWith(compareByDescending<GrammarMatch> { it.matchedText.length }.thenBy { it.startIndex })
            .distinctBy { it.grammar.id }
            .take(5)
    }
}
