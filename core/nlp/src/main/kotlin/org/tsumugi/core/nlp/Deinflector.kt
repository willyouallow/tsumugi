package org.tsumugi.core.nlp

import org.tsumugi.core.model.DeinflectionCandidate
import org.tsumugi.core.model.DeinflectionCandidate.Companion.ALL_RULES
import org.tsumugi.core.model.DeinflectionCandidate.Companion.RULE_ADJ_I
import org.tsumugi.core.model.DeinflectionCandidate.Companion.RULE_IRU
import org.tsumugi.core.model.DeinflectionCandidate.Companion.RULE_V1
import org.tsumugi.core.model.DeinflectionCandidate.Companion.RULE_V5
import org.tsumugi.core.model.DeinflectionCandidate.Companion.RULE_VK
import org.tsumugi.core.model.DeinflectionCandidate.Companion.RULE_VS

/**
 * Yomitan-inspired pure-Kotlin Japanese deinflector.
 *
 * Performs breadth-first suffix rewriting with part-of-speech compatibility masks
 * to recover dictionary forms from chained inflections such as:
 *   食べさせられなかった -> 食べる (past -> negative -> passive -> causative)
 *   引き込まれていった -> 引き込む
 *   飲んじゃった -> 飲む
 *   難しくなかった -> 難しい
 */
object Deinflector {

    private data class Rule(
        val kanaIn: String,
        val kanaOut: String,
        val rulesIn: Int,
        val rulesOut: Int,
        val reason: String,
    )

    private const val VERB_ALL = RULE_V1 or RULE_V5 or RULE_VS or RULE_VK
    private const val ANY = ALL_RULES

    private val RULES: List<Rule> = listOf(
        // Polite -masu family
        Rule("ませんでした", "ます", 0, 0, "polite past negative"),
        Rule("ません", "ます", 0, 0, "polite negative"),
        Rule("ました", "ます", 0, 0, "polite past"),
        Rule("ましょう", "ます", 0, 0, "polite volitional"),
        Rule("まして", "ます", 0, 0, "polite te-form"),
        Rule("ます", "る", 0, RULE_V1, "polite"),
        Rule("います", "う", 0, RULE_V5, "polite"),
        Rule("きます", "く", 0, RULE_V5, "polite"),
        Rule("ぎます", "ぐ", 0, RULE_V5, "polite"),
        Rule("します", "す", 0, RULE_V5, "polite"),
        Rule("ちます", "つ", 0, RULE_V5, "polite"),
        Rule("にます", "ぬ", 0, RULE_V5, "polite"),
        Rule("びます", "ぶ", 0, RULE_V5, "polite"),
        Rule("みます", "む", 0, RULE_V5, "polite"),
        Rule("ります", "る", 0, RULE_V5, "polite"),
        Rule("します", "する", 0, RULE_VS, "polite"),
        Rule("きます", "くる", 0, RULE_VK, "polite"),
        Rule("来ます", "来る", 0, RULE_VK, "polite"),

        // Progressive / auxiliary -te iru / -te oku / -te shimau / -te iku / -te kuru
        Rule("ている", "て", RULE_V1, 0, "-te iru"),
        Rule("でいる", "で", RULE_V1, 0, "-te iru"),
        Rule("てる", "て", RULE_V1, 0, "-te iru (colloq.)"),
        Rule("でる", "で", RULE_V1, 0, "-te iru (colloq.)"),
        Rule("てしまう", "て", RULE_V5, 0, "-te shimau"),
        Rule("でしまう", "で", RULE_V5, 0, "-te shimau"),
        Rule("ちゃう", "て", RULE_V5, 0, "-te shimau (colloq.)"),
        Rule("じゃう", "で", RULE_V5, 0, "-te shimau (colloq.)"),
        Rule("ておく", "て", RULE_V5, 0, "-te oku"),
        Rule("でおく", "で", RULE_V5, 0, "-te oku"),
        Rule("ていく", "て", RULE_V5, 0, "-te iku"),
        Rule("でいく", "で", RULE_V5, 0, "-te iku"),
        Rule("てくる", "て", RULE_VK, 0, "-te kuru"),
        Rule("でくる", "で", RULE_VK, 0, "-te kuru"),
        Rule("てみる", "て", RULE_V1, 0, "-te miru"),
        Rule("でみる", "で", RULE_V1, 0, "-te miru"),
        Rule("てある", "て", RULE_V5, 0, "-te aru"),
        Rule("である", "で", RULE_V5, 0, "-te aru"),
        Rule("てあげる", "て", RULE_V1, 0, "-te ageru"),
        Rule("てくれる", "て", RULE_V1, 0, "-te kureru"),
        Rule("てもらう", "て", RULE_V5, 0, "-te morau"),

        // Obligation / desire / seeming
        Rule("なければならない", "ない", RULE_ADJ_I, 0, "must"),
        Rule("なければなりません", "ない", 0, 0, "must (polite)"),
        Rule("なきゃ", "ない", 0, 0, "must (colloq.)"),
        Rule("たい", "る", RULE_ADJ_I, RULE_V1, "want to"),
        Rule("いたい", "う", RULE_ADJ_I, RULE_V5, "want to"),
        Rule("きたい", "く", RULE_ADJ_I, RULE_V5, "want to"),
        Rule("ぎたい", "ぐ", RULE_ADJ_I, RULE_V5, "want to"),
        Rule("したい", "す", RULE_ADJ_I, RULE_V5, "want to"),
        Rule("ちたい", "つ", RULE_ADJ_I, RULE_V5, "want to"),
        Rule("にたい", "ぬ", RULE_ADJ_I, RULE_V5, "want to"),
        Rule("びたい", "ぶ", RULE_ADJ_I, RULE_V5, "want to"),
        Rule("みたい", "む", RULE_ADJ_I, RULE_V5, "want to"),
        Rule("りたい", "る", RULE_ADJ_I, RULE_V5, "want to"),
        Rule("したい", "する", RULE_ADJ_I, RULE_VS, "want to"),
        Rule("そうだ", "い", 0, RULE_ADJ_I, "looks like"),
        Rule("そうに", "い", 0, RULE_ADJ_I, "seemingly"),

        // Negative (-nai / -nu / -zu)
        Rule("ない", "る", RULE_ADJ_I, RULE_V1, "negative"),
        Rule("わない", "う", RULE_ADJ_I, RULE_V5, "negative"),
        Rule("かない", "く", RULE_ADJ_I, RULE_V5, "negative"),
        Rule("がない", "ぐ", RULE_ADJ_I, RULE_V5, "negative"),
        Rule("さない", "す", RULE_ADJ_I, RULE_V5, "negative"),
        Rule("たない", "つ", RULE_ADJ_I, RULE_V5, "negative"),
        Rule("なない", "ぬ", RULE_ADJ_I, RULE_V5, "negative"),
        Rule("ばない", "ぶ", RULE_ADJ_I, RULE_V5, "negative"),
        Rule("まない", "む", RULE_ADJ_I, RULE_V5, "negative"),
        Rule("らない", "る", RULE_ADJ_I, RULE_V5, "negative"),
        Rule("しない", "する", RULE_ADJ_I, RULE_VS, "negative"),
        Rule("こない", "くる", RULE_ADJ_I, RULE_VK, "negative"),
        Rule("来ない", "来る", RULE_ADJ_I, RULE_VK, "negative"),
        Rule("くない", "い", RULE_ADJ_I, RULE_ADJ_I, "negative"),
        Rule("ずに", "ない", 0, RULE_ADJ_I, "without doing"),
        Rule("ず", "ない", 0, RULE_ADJ_I, "negative (literary)"),

        // Past (-ta / -da / -katta)
        Rule("た", "る", 0, RULE_V1, "past"),
        Rule("った", "う", 0, RULE_V5, "past"),
        Rule("った", "つ", 0, RULE_V5, "past"),
        Rule("った", "る", 0, RULE_V5, "past"),
        Rule("いた", "く", 0, RULE_V5, "past"),
        Rule("いだ", "ぐ", 0, RULE_V5, "past"),
        Rule("した", "す", 0, RULE_V5, "past"),
        Rule("んだ", "ぬ", 0, RULE_V5, "past"),
        Rule("んだ", "ぶ", 0, RULE_V5, "past"),
        Rule("んだ", "む", 0, RULE_V5, "past"),
        Rule("った", "く", 0, RULE_V5, "past (行く)"),
        Rule("した", "する", 0, RULE_VS, "past"),
        Rule("きた", "くる", 0, RULE_VK, "past"),
        Rule("来た", "来る", 0, RULE_VK, "past"),
        Rule("かった", "い", 0, RULE_ADJ_I, "past"),

        // Te-form (-te / -de / -kute)
        Rule("て", "る", 0, RULE_V1, "te-form"),
        Rule("って", "う", 0, RULE_V5, "te-form"),
        Rule("って", "つ", 0, RULE_V5, "te-form"),
        Rule("って", "る", 0, RULE_V5, "te-form"),
        Rule("いて", "く", 0, RULE_V5, "te-form"),
        Rule("いで", "ぐ", 0, RULE_V5, "te-form"),
        Rule("して", "す", 0, RULE_V5, "te-form"),
        Rule("んで", "ぬ", 0, RULE_V5, "te-form"),
        Rule("んで", "ぶ", 0, RULE_V5, "te-form"),
        Rule("んで", "む", 0, RULE_V5, "te-form"),
        Rule("って", "く", 0, RULE_V5, "te-form (行く)"),
        Rule("して", "する", 0, RULE_VS, "te-form"),
        Rule("きて", "くる", 0, RULE_VK, "te-form"),
        Rule("来て", "来る", 0, RULE_VK, "te-form"),
        Rule("くて", "い", 0, RULE_ADJ_I, "te-form"),

        // Adverbial i-adjective (-ku) & na-adjective copulas
        Rule("く", "い", 0, RULE_ADJ_I, "adverbial"),
        Rule("だった", "", 0, ANY, "past copula"),
        Rule("でした", "", 0, ANY, "polite past copula"),
        Rule("です", "", 0, ANY, "polite copula"),
        Rule("だ", "", 0, ANY, "copula"),

        // Conditional (-ba / -tara / -kereba)
        Rule("たら", "た", 0, 0, "conditional -tara"),
        Rule("だら", "だ", 0, 0, "conditional -dara"),
        Rule("ければ", "い", 0, RULE_ADJ_I, "conditional -ba"),
        Rule("れば", "る", 0, RULE_V1 or RULE_V5, "conditional -ba"),
        Rule("えば", "う", 0, RULE_V5, "conditional -ba"),
        Rule("けば", "く", 0, RULE_V5, "conditional -ba"),
        Rule("げば", "ぐ", 0, RULE_V5, "conditional -ba"),
        Rule("せば", "す", 0, RULE_V5, "conditional -ba"),
        Rule("てば", "つ", 0, RULE_V5, "conditional -ba"),
        Rule("ねば", "ぬ", 0, RULE_V5, "conditional -ba"),
        Rule("べば", "ぶ", 0, RULE_V5, "conditional -ba"),
        Rule("めば", "む", 0, RULE_V5, "conditional -ba"),
        Rule("すれば", "する", 0, RULE_VS, "conditional -ba"),

        // Passive & Potential (-rareru / -areru / -eru)
        Rule("られる", "る", RULE_V1, RULE_V1, "passive / potential"),
        Rule("われる", "う", RULE_V1, RULE_V5, "passive"),
        Rule("かれる", "く", RULE_V1, RULE_V5, "passive"),
        Rule("がれる", "ぐ", RULE_V1, RULE_V5, "passive"),
        Rule("される", "す", RULE_V1, RULE_V5, "passive"),
        Rule("たれる", "つ", RULE_V1, RULE_V5, "passive"),
        Rule("なれる", "ぬ", RULE_V1, RULE_V5, "passive"),
        Rule("ばれる", "ぶ", RULE_V1, RULE_V5, "passive"),
        Rule("まれる", "む", RULE_V1, RULE_V5, "passive"),
        Rule("られる", "る", RULE_V1, RULE_V5, "passive"),
        Rule("される", "する", RULE_V1, RULE_VS, "passive"),
        Rule("こられる", "くる", RULE_V1, RULE_VK, "passive / potential"),
        Rule("える", "う", RULE_V1, RULE_V5, "potential"),
        Rule("ける", "く", RULE_V1, RULE_V5, "potential"),
        Rule("げる", "ぐ", RULE_V1, RULE_V5, "potential"),
        Rule("せる", "す", RULE_V1, RULE_V5, "potential"),
        Rule("てる", "つ", RULE_V1, RULE_V5, "potential"),
        Rule("ねる", "ぬ", RULE_V1, RULE_V5, "potential"),
        Rule("べる", "ぶ", RULE_V1, RULE_V5, "potential"),
        Rule("める", "む", RULE_V1, RULE_V5, "potential"),
        Rule("れる", "る", RULE_V1, RULE_V1 or RULE_V5, "potential"),

        // Causative (-saseru / -aseru)
        Rule("させる", "る", RULE_V1, RULE_V1, "causative"),
        Rule("わせる", "う", RULE_V1, RULE_V5, "causative"),
        Rule("かせる", "く", RULE_V1, RULE_V5, "causative"),
        Rule("がせる", "ぐ", RULE_V1, RULE_V5, "causative"),
        Rule("させる", "す", RULE_V1, RULE_V5, "causative"),
        Rule("たせる", "つ", RULE_V1, RULE_V5, "causative"),
        Rule("なせる", "ぬ", RULE_V1, RULE_V5, "causative"),
        Rule("ばせる", "ぶ", RULE_V1, RULE_V5, "causative"),
        Rule("ませる", "む", RULE_V1, RULE_V5, "causative"),
        Rule("らせる", "る", RULE_V1, RULE_V5, "causative"),
        Rule("させる", "する", RULE_V1, RULE_VS, "causative"),
        Rule("こさせる", "くる", RULE_V1, RULE_VK, "causative"),

        // Volitional (-you / -ou)
        Rule("よう", "る", 0, RULE_V1, "volitional"),
        Rule("おう", "う", 0, RULE_V5, "volitional"),
        Rule("こう", "く", 0, RULE_V5, "volitional"),
        Rule("ごう", "ぐ", 0, RULE_V5, "volitional"),
        Rule("そう", "す", 0, RULE_V5, "volitional"),
        Rule("とう", "つ", 0, RULE_V5, "volitional"),
        Rule("のう", "ぬ", 0, RULE_V5, "volitional"),
        Rule("ぼう", "ぶ", 0, RULE_V5, "volitional"),
        Rule("もう", "む", 0, RULE_V5, "volitional"),
        Rule("ろう", "る", 0, RULE_V5, "volitional"),
        Rule("しよう", "する", 0, RULE_VS, "volitional"),

        // Imperative
        Rule("ろ", "る", 0, RULE_V1, "imperative"),
        Rule("え", "う", 0, RULE_V5, "imperative"),
        Rule("け", "く", 0, RULE_V5, "imperative"),
        Rule("げ", "ぐ", 0, RULE_V5, "imperative"),
        Rule("せ", "す", 0, RULE_V5, "imperative"),
        Rule("て", "つ", 0, RULE_V5, "imperative"),
        Rule("べ", "ぶ", 0, RULE_V5, "imperative"),
        Rule("め", "む", 0, RULE_V5, "imperative"),
        Rule("れ", "る", 0, RULE_V5, "imperative"),
        Rule("しろ", "する", 0, RULE_VS, "imperative"),

        // Ren'youkei / conjunctive stem for continuative verbs (e.g. 近づき -> 近づく)
        Rule("い", "う", 0, RULE_V5, "stem"),
        Rule("き", "く", 0, RULE_V5, "stem"),
        Rule("ぎ", "ぐ", 0, RULE_V5, "stem"),
        Rule("し", "す", 0, RULE_V5, "stem"),
        Rule("ち", "つ", 0, RULE_V5, "stem"),
        Rule("び", "ぶ", 0, RULE_V5, "stem"),
        Rule("み", "む", 0, RULE_V5, "stem"),
        Rule("り", "る", 0, RULE_V5, "stem"),
    )

    private const val MAX_DEPTH = 6
    private const val MAX_RESULTS = 64

    /**
     * Generates all valid deinflected candidate forms of [source], ordered from shortest
     * inflection chain to deepest. The original [source] is always first.
     */
    fun deinflect(source: String): List<DeinflectionCandidate> {
        val cleaned = source.trim()
        if (cleaned.isEmpty()) return emptyList()

        val results = mutableListOf(DeinflectionCandidate(term = cleaned, reasons = emptyList(), rulesMask = 0))
        val seen = HashSet<Pair<String, Int>>()
        seen.add(cleaned to 0)

        var index = 0
        while (index < results.size && results.size < MAX_RESULTS) {
            val current = results[index]
            index += 1
            if (current.reasons.size >= MAX_DEPTH) continue

            for (rule in RULES) {
                if (current.rulesMask != 0 && rule.rulesIn != 0 && (current.rulesMask and rule.rulesIn) == 0) {
                    continue
                }
                if (current.term.length <= rule.kanaIn.length) continue
                if (!current.term.endsWith(rule.kanaIn)) continue

                val stem = current.term.dropLast(rule.kanaIn.length) + rule.kanaOut
                if (stem.isEmpty()) continue

                val key = stem to rule.rulesOut
                if (seen.add(key)) {
                    results.add(
                        DeinflectionCandidate(
                            term = stem,
                            reasons = current.reasons + rule.reason,
                            rulesMask = rule.rulesOut,
                        )
                    )
                    if (results.size >= MAX_RESULTS) break
                }
            }
        }
        return results
    }

    /** Checks whether a JMdict POS string is compatible with a deinflection rules bitmask. */
    fun matchesPos(posString: String, rulesMask: Int): Boolean {
        if (rulesMask == 0 || rulesMask == ALL_RULES || posString.isBlank()) return true
        val lower = posString.lowercase()
        if ((rulesMask and RULE_V1) != 0 && (lower.contains("v1") || lower.contains("ichidan"))) return true
        if ((rulesMask and RULE_V5) != 0 && (lower.contains("v5") || lower.contains("godan"))) return true
        if ((rulesMask and RULE_VS) != 0 && lower.contains("vs")) return true
        if ((rulesMask and RULE_VK) != 0 && lower.contains("vk")) return true
        if ((rulesMask and RULE_ADJ_I) != 0 && (lower.contains("adj-i") || lower.contains("adjective"))) return true
        if ((rulesMask and RULE_IRU) != 0 && lower.contains("v1")) return true
        return false
    }
}
