package org.tsumugi.core.nlp

import org.tsumugi.core.model.KanjiEntry

/**
 * Pure-Kotlin Keisei (形声 · Phono-Semantic) Kanji Family Engine.
 *
 * Groups kanji that share a non-trivial phonetic component and an identical on'yomi reading
 * (e.g. 青 → 清・晴・精・静・請 all sharing セイ), helping learners unlock whole reading
 * families at once instead of memorizing each kanji in isolation.
 */
object KeiseiPhoneticEngine {

    data class PhoneticFamily(
        val component: String,
        val sharedOnyomi: String,
        val members: List<KanjiEntry>,
    )

    /**
     * Purely semantic / structural radicals and non-kanji grapheme fragments that appear
     * across hundreds of unrelated kanji and should NOT be treated as phonetic components.
     * Real productive phonetic radicals (方, 白, 皮, 非, 工, 里, 辰, 羊, 生, 干, 己, 氏, 音, 門, 寺, 義, 青, ...)
     * are intentionally excluded from this blocklist and validated via their own on'yomi.
     */
    private val semanticOnlyComponents: Set<String> = setOf(
        "一", "丨", "丶", "丿", "乙", "亅", "二", "亠", "人", "亻", "儿", "入", "八", "冂", "冖", "冫",
        "几", "凵", "刀", "刂", "力", "勹", "匕", "匚", "十", "卜", "卩", "厂", "厶", "又",
        "口", "囗", "土", "夂", "夕", "大", "女", "子", "宀", "寸", "小", "尢", "尸", "山",
        "川", "巛", "巾", "幺", "广", "廴", "廾", "弋", "弓", "彐", "彡", "彳",
        "心", "忄", "手", "扌", "攴", "攵", "日", "曰", "月", "木", "欠", "止", "歹",
        "水", "氵", "火", "灬", "爪", "父", "牛", "牜", "犬", "犭", "玉", "王", "田", "疒", "癶",
        "皿", "目", "石", "示", "礻", "禾", "穴", "立", "竹", "米", "糸", "网", "罒", "羽", "老", "耳", "肉",
        "艸", "艹", "虍", "虫", "血", "行", "衣", "衤", "見", "言", "貝", "赤", "走", "足", "身", "車",
        "辵", "辶", "邑", "阝", "金", "阜", "雨", "頁", "食", "馬", "魚", "鳥", "黒", "歯",
        "并", "ノ", "ハ", "マ", "ヨ", "ユ", "化", "個", "忙",
        "乂", "䒑", "氺", "龰", "开", "㐬", "戋", "耂", "兀", "弔", "个", "𠂉", "龷", "爫", "⺮", "⺍",
    )

    /** Normalizes an on'yomi string to clean katakana without okurigana dots or hyphens. */
    fun normalizeOnyomi(raw: String): String {
        val stripped = raw.trim().replace("-", "").replace(".", "").replace("・", "")
        return buildString(stripped.length) {
            for (ch in stripped) {
                if (ch in '\u3041'..'\u3096') {
                    append((ch.code + 0x60).toChar())
                } else {
                    append(ch)
                }
            }
        }
    }

    /**
     * Picks candidate phonetic components for [entry] (either non-semantic sub-radicals or
     * [entry.literal] itself if it acts as a phonetic base like 青, 寺, 反, 交, 包, 方, 工, etc.).
     */
    fun candidatePhoneticComponents(entry: KanjiEntry): List<String> {
        val raw = (entry.radicals + entry.prereqKanji + listOf(entry.literal))
            .map { it.trim() }
            .filter { it.length == 1 && KanaUtils.isKanji(it[0]) }
            .distinct()
        val nonSemantic = raw.filter { it !in semanticOnlyComponents }
        return nonSemantic.ifEmpty {
            listOf(entry.literal).filter { it.length == 1 && KanaUtils.isKanji(it[0]) && it !in semanticOnlyComponents }
        }
    }

    /**
     * Builds the cleanest Keisei phonetic family for [target] from [candidatesByComponent]
     * (map of `component -> kanji entries containing that component`, including the component's own entry).
     *
     * Enforces linguistic validity: the phonetic [component] itself MUST carry the shared on'yomi,
     * and at least 2 other Joyo/JLPT kanji must share that exact normalized on'yomi.
     */
    fun buildBestFamily(
        target: KanjiEntry,
        candidatesByComponent: Map<String, List<KanjiEntry>>,
        maxMembers: Int = 6,
    ): PhoneticFamily? {
        val targetOns = target.onyomi
            .map(::normalizeOnyomi)
            .filter { it.isNotEmpty() }
            .distinct()
        if (targetOns.isEmpty()) return null

        var best: PhoneticFamily? = null
        var bestScore = -1

        for ((component, rawCandidates) in candidatesByComponent) {
            if (component in semanticOnlyComponents) continue
            val componentEntry = if (component == target.literal) {
                target
            } else {
                rawCandidates.firstOrNull { it.literal == component }
            }
            val componentOns = componentEntry?.onyomi
                ?.map(::normalizeOnyomi)
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                .orEmpty()
            // Require the phonetic base itself to exist and carry the shared on'yomi (prevents 乗→千, 朝→早, 緑→氺)
            if (componentOns.isEmpty()) continue

            for (on in targetOns) {
                if (on !in componentOns) continue
                val matching = rawCandidates
                    .asSequence()
                    .filter { it.literal != target.literal }
                    .filter { cand ->
                        // Prefer Joyo or JLPT kanji so obscure Jinmeiyo/archaic kanji don't pollute the family
                        (cand.jlpt in 1..5 || cand.grade in 1..8 || (cand.freq in 1..2500)) &&
                            cand.onyomi.any { normalizeOnyomi(it) == on }
                    }
                    .distinctBy { it.literal }
                    .sortedWith(
                        compareByDescending<KanjiEntry> { it.literal == component }
                            .thenByDescending { it.jlpt }
                            .thenBy { if (it.freq > 0) it.freq else 99_999 }
                    )
                    .take(maxMembers)
                    .toList()

                if (matching.size < 2) continue
                // Score favors families with more JLPT N5-N3 members and multi-mora phonetic anchors
                val jlptBonus = matching.count { it.jlpt in 3..5 } * 4
                val moraBonus = if (on.length >= 2) 5 else 0
                val baseBonus = if (component == target.literal) 2 else 3
                val score = matching.size * 10 + jlptBonus + moraBonus + baseBonus
                if (score > bestScore) {
                    bestScore = score
                    best = PhoneticFamily(
                        component = component,
                        sharedOnyomi = on,
                        members = matching,
                    )
                }
            }
        }
        return best
    }
}
