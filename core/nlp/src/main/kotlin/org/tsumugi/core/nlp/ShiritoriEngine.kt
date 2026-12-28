package org.tsumugi.core.nlp

/**
 * Authentic offline Japanese Shiritori (しりとり) rule engine inspired by Renshuu's Shiritori Cat.
 *
 * Handles:
 * - Katakana -> Hiragana normalization and live Romaji IME inputs.
 * - Small kana promotion (ゃ->や, ゅ->ゆ, ょ->よ, ぁ->あ, ぃ->い, ぅ->う, ぇ->え, ぉ->お, っ->つ).
 * - Long-vowel bar (ー) resolution to the vowel of the preceding mora (e.g. コーヒー -> ひ -> い).
 * - Strict 'ん' ending loss rule & duplicate word prevention.
 */
object ShiritoriEngine {

    private val SMALL_TO_BIG = mapOf(
        'ゃ' to 'や', 'ゅ' to 'ゆ', 'ょ' to 'よ',
        'ぁ' to 'あ', 'ぃ' to 'い', 'ぅ' to 'う', 'ぇ' to 'え', 'ぉ' to 'お',
        'っ' to 'つ', 'ゎ' to 'わ',
    )

    private val VOWEL_ROW = mapOf(
        'あ' to 'あ', 'か' to 'あ', 'が' to 'あ', 'さ' to 'あ', 'ざ' to 'あ', 'た' to 'あ', 'だ' to 'あ',
        'な' to 'あ', 'は' to 'あ', 'ば' to 'あ', 'ぱ' to 'あ', 'ま' to 'あ', 'や' to 'あ', 'ら' to 'あ', 'わ' to 'あ',
        'い' to 'い', 'き' to 'い', 'ぎ' to 'い', 'し' to 'い', 'じ' to 'い', 'ち' to 'い', 'ぢ' to 'い',
        'に' to 'い', 'ひ' to 'い', 'び' to 'い', 'ぴ' to 'い', 'み' to 'い', 'り' to 'い',
        'う' to 'う', 'く' to 'う', 'ぐ' to 'う', 'す' to 'う', 'ず' to 'う', 'つ' to 'う', 'づ' to 'う',
        'ぬ' to 'う', 'ふ' to 'う', 'ぶ' to 'う', 'ぷ' to 'う', 'む' to 'う', 'ゆ' to 'う', 'る' to 'う',
        'え' to 'え', 'け' to 'え', 'げ' to 'え', 'せ' to 'え', 'ぜ' to 'え', 'て' to 'え', 'で' to 'え',
        'ね' to 'え', 'へ' to 'え', 'べ' to 'え', 'ぺ' to 'え', 'め' to 'え', 'れ' to 'え',
        'お' to 'お', 'こ' to 'お', 'ご' to 'お', 'そ' to 'お', 'ぞ' to 'お', 'と' to 'お', 'ど' to 'お',
        'の' to 'お', 'ほ' to 'お', 'ぼ' to 'お', 'ぽ' to 'お', 'も' to 'お', 'よ' to 'お', 'ろ' to 'お', 'を' to 'お',
    )

    sealed class MoveVerdict {
        data class Accepted(val normalizedReading: String, val nextRequiredStart: Char) : MoveVerdict()
        data class LostOnN(val reading: String) : MoveVerdict()
        data class WrongStart(val expected: Char, val actual: Char?) : MoveVerdict()
        data class Duplicate(val reading: String) : MoveVerdict()
        data object NotInDictionary : MoveVerdict()
        data object TooShort : MoveVerdict()
    }

    fun normalizeReading(raw: String): String =
        KanaUtils.katakanaToHiragana(raw.trim())
            .filter { KanaUtils.isHiragana(it) || it == 'ー' }

    fun endsWithN(rawReading: String): Boolean {
        val hira = normalizeReading(rawReading)
        return hira.isNotEmpty() && hira.last() == 'ん'
    }

    /** Returns the normalized starting Hiragana character for matching against the previous tail. */
    fun firstKanaChar(rawReading: String): Char? {
        val hira = normalizeReading(rawReading)
        val first = hira.firstOrNull() ?: return null
        return SMALL_TO_BIG[first] ?: first
    }

    /**
     * Extracts the target Hiragana character that the next player must start with.
     * Resolves small kana and prolonged sound mark `ー` accurately.
     */
    fun tailKanaChar(rawReading: String): Char? {
        val hira = normalizeReading(rawReading)
        if (hira.isEmpty()) return null
        var idx = hira.lastIndex
        val last = hira[idx]
        if (last == 'ー') {
            while (idx > 0 && hira[idx] == 'ー') idx -= 1
            val prev = SMALL_TO_BIG[hira[idx]] ?: hira[idx]
            return VOWEL_ROW[prev] ?: prev
        }
        return SMALL_TO_BIG[last] ?: last
    }

    fun validateMove(
        candidateReading: String?,
        requiredStart: Char,
        usedReadings: Set<String>,
    ): MoveVerdict {
        if (candidateReading.isNullOrBlank()) return MoveVerdict.NotInDictionary
        val norm = normalizeReading(candidateReading)
        if (norm.length < 2) return MoveVerdict.TooShort
        val first = firstKanaChar(norm)
        if (first != requiredStart) {
            return MoveVerdict.WrongStart(expected = requiredStart, actual = first)
        }
        if (norm in usedReadings) {
            return MoveVerdict.Duplicate(norm)
        }
        if (endsWithN(norm)) {
            return MoveVerdict.LostOnN(norm)
        }
        val nextChar = tailKanaChar(norm) ?: return MoveVerdict.TooShort
        return MoveVerdict.Accepted(normalizedReading = norm, nextRequiredStart = nextChar)
    }
}
