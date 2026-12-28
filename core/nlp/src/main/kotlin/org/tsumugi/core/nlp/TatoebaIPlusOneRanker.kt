package org.tsumugi.core.nlp

import org.tsumugi.core.model.ExampleSentence
import org.tsumugi.core.model.KnowledgeStatus

data class RankedExampleSentence(
    val sentence: ExampleSentence,
    val unknownOtherWords: Int,
    val isIdealIPlusOne: Boolean,
    val score: Int,
)

/**
 * Ranks Tatoeba example sentences personally for each learner using their live Knowledge Graph.
 *
 * Uses canonical `"expression::reading"` keys (matching [org.tsumugi.core.model.Lexeme.knowledgeKey])
 * so homographs (e.g. 本::ほん vs 本::もと) are never confused. Ideal i+1 sentences contain the
 * target word and 0 other unknown content words, have a Russian translation, and sit in 8..30 chars.
 */
object TatoebaIPlusOneRanker {

    fun rank(
        candidates: List<ExampleSentence>,
        targetExpression: String,
        targetReading: String = "",
        knownKeys: Set<String>,
        limit: Int = 5,
    ): List<RankedExampleSentence> {
        if (candidates.isEmpty()) return emptyList()

        val cleanTarget = targetExpression.trim()
        val cleanTargetReading = KanaUtils.katakanaToHiragana(targetReading.trim())
        val targetHasKanji = KanaUtils.extractUniqueKanji(cleanTarget).isNotEmpty()

        // Separate exact canonical keys ("expr::reading") from legacy bare-expression keys
        val exactKnown = HashSet<String>(knownKeys.size * 2)
        val knownBaseToReadings = HashMap<String, MutableSet<String>>(knownKeys.size)
        val bareKnown = HashSet<String>(knownKeys.size)
        knownKeys.forEach { key ->
            exactKnown.add(key)
            if ("::" in key) {
                val expr = key.substringBefore("::")
                val read = KanaUtils.katakanaToHiragana(key.substringAfter("::"))
                exactKnown.add("$expr::$read")
                if (expr.isNotBlank() && read.isNotBlank()) {
                    knownBaseToReadings.getOrPut(expr) { HashSet() }.add(read)
                }
            } else if (key.isNotBlank()) {
                bareKnown.add(key)
            }
        }

        fun readingMatches(base: String, surface: String, tokenHira: String, dictReading: String): Boolean {
            if (dictReading.isBlank() || tokenHira.isBlank()) return true
            if (tokenHira == dictReading) return true
            if (surface == base) return false
            // Kuromoji reports inflected surface readings (e.g. 食べ -> たべ for base 食べる -> たべる)
            if ((base == "来る" || base == "くる") && dictReading == "くる") {
                return tokenHira in setOf("き", "こ", "く", "きょ", "くれ", "きた", "きて")
            }
            if (base == "する" && dictReading == "する") {
                return tokenHira in setOf("し", "さ", "せ", "す", "しろ", "せよ")
            }
            if ((base == "いい" || base == "良い") && (dictReading == "いい" || dictReading == "よい")) {
                return tokenHira in setOf("い", "よ", "よく", "よかっ", "よけれ", "よさ")
            }
            val stem = dictReading.dropLast(1)
            return stem.isNotEmpty() && tokenHira.startsWith(stem)
        }

        val tokenizer = KuromojiMorphologicalEngine.shared
        return candidates
            .distinctBy { it.jp.trim() }
            .map { ex ->
                val tokens = tokenizer.tokenize(
                    text = ex.jp,
                    lookupExact = { null },
                    knowledgeLookup = { KnowledgeStatus.NEW },
                )
                var targetFound = false
                var unknownOther = 0
                var otherContentCount = 0
                val suruStem = if (cleanTarget.length >= 3 && cleanTarget.endsWith("する")) {
                    cleanTarget.removeSuffix("する")
                } else ""
                val suruStemReading = if (suruStem.isNotEmpty() && cleanTargetReading.endsWith("する")) {
                    cleanTargetReading.removeSuffix("する")
                } else ""

                // Identify exact adjacent [suruStem] + [する] token pairs so e.g. 愛する never matches 可愛い + する
                val suruMatchedIndices = HashSet<Int>()
                if (suruStem.isNotEmpty()) {
                    for (i in 0 until tokens.lastIndex) {
                        val t0 = tokens[i]
                        val t1 = tokens[i + 1]
                        val s0 = t0.surface.trim()
                        val b0 = t0.baseForm.ifBlank { s0 }.trim()
                        val r0 = KanaUtils.katakanaToHiragana(t0.reading.orEmpty().trim())
                        val b1 = t1.baseForm.ifBlank { t1.surface.trim() }.trim()
                        val stemMatches = (s0 == suruStem || b0 == suruStem) &&
                            (suruStemReading.isBlank() || r0.isBlank() || r0 == suruStemReading)
                        if (stemMatches && b1 == "する") {
                            suruMatchedIndices.add(i)
                            suruMatchedIndices.add(i + 1)
                            targetFound = true
                        }
                    }
                }

                for ((idx, tok) in tokens.withIndex()) {
                    if (idx in suruMatchedIndices) continue
                    if (!tok.isContentWord) continue
                    val surf = tok.surface.trim()
                    val base = tok.baseForm.ifBlank { surf }.trim()
                    val hira = KanaUtils.katakanaToHiragana(tok.reading.orEmpty().trim())
                    val tokenHasKanjiHere = KanaUtils.extractUniqueKanji(base).isNotEmpty() ||
                        KanaUtils.extractUniqueKanji(surf).isNotEmpty()
                    val readingMatchesOrUnknown = readingMatches(base, surf, hira, cleanTargetReading)
                    val exactFormMatch = (surf == cleanTarget || base == cleanTarget) &&
                        (!targetHasKanji || readingMatchesOrUnknown)
                    val isTarget = exactFormMatch ||
                        (!targetHasKanji && !tokenHasKanjiHere && cleanTargetReading.isNotBlank() &&
                            readingMatches(base, surf, hira, cleanTargetReading))
                    if (isTarget) {
                        targetFound = true
                        continue
                    }

                    otherContentCount++
                    val canonicalKey = if (hira.isNotBlank()) "$base::$hira" else base
                    val surfaceKey = if (hira.isNotBlank()) "$surf::$hira" else surf
                    val tokenHasKanji = KanaUtils.extractUniqueKanji(base).isNotEmpty()
                    val inflectedKnown = surf != base &&
                        knownBaseToReadings[base]?.any { dictRead ->
                            readingMatches(base, surf, hira, dictRead)
                        } == true
                    val isKnown = canonicalKey in exactKnown ||
                        surfaceKey in exactKnown ||
                        inflectedKnown ||
                        base in bareKnown ||
                        surf in bareKnown ||
                        (!tokenHasKanji && hira.isNotBlank() && hira in bareKnown)
                    if (!isKnown) {
                        unknownOther++
                    }
                }

                val len = ex.jp.length
                val isIdeal = targetFound &&
                    unknownOther == 0 &&
                    otherContentCount >= 1 &&
                    ex.ru.isNotBlank() &&
                    len in 6..36
                var score = 0
                if (!targetFound) score -= 40
                score += when {
                    isIdeal -> 120
                    targetFound && unknownOther == 0 -> 90
                    unknownOther == 1 -> 65
                    unknownOther == 2 -> 30
                    else -> -(unknownOther * 15)
                }
                if (ex.ru.isNotBlank()) score += 35
                else if (ex.en.isNotBlank()) score += 10

                score += when {
                    len in 8..30 -> 24
                    len in 31..44 -> 12
                    len in 4..7 -> 6
                    len > 60 -> -25
                    else -> 0
                }
                if (ex.jlptHint in 4..5) score += 8

                RankedExampleSentence(
                    sentence = ex,
                    unknownOtherWords = unknownOther,
                    isIdealIPlusOne = isIdeal,
                    score = score,
                )
            }
            .sortedWith(
                compareByDescending<RankedExampleSentence> { it.score }
                    .thenBy { it.unknownOtherWords }
                    .thenBy { it.sentence.jp.length }
            )
            .take(limit)
    }
}
