package org.tsumugi.core.nlp

/**
 * Utilities for Japanese scripts: Hiragana/Katakana conversion, Romaji-to-Hiragana
 * search input conversion, kanji extraction, and mora splitting for pitch accent rendering.
 */
object KanaUtils {

    private val SMALL_YOOON_CHARS = setOf('ゃ', 'ゅ', 'ょ', 'ぁ', 'ぃ', 'ぅ', 'ぇ', 'ぉ', 'ャ', 'ュ', 'ョ', 'ァ', 'ィ', 'ゥ', 'ェ', 'ォ')

    fun isHiragana(ch: Char): Boolean = ch in '\u3040'..'\u309F'

    fun isKatakana(ch: Char): Boolean = ch in '\u30A0'..'\u30FF'

    fun isKanji(ch: Char): Boolean =
        ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF' || ch == '々'

    fun isJapaneseChar(ch: Char): Boolean =
        isHiragana(ch) || isKatakana(ch) || isKanji(ch) || ch == 'ー'

    fun containsKanji(text: String): Boolean = text.any { isKanji(it) }

    fun containsJapanese(text: String): Boolean = text.any { isJapaneseChar(it) }

    fun extractUniqueKanji(text: String): List<String> =
        text.filter { isKanji(it) && it != '々' }
            .map { it.toString() }
            .distinct()

    fun katakanaToHiragana(text: String): String = buildString(text.length) {
        for (ch in text) {
            if (ch in '\u30A1'..'\u30F6') {
                append((ch.code - 0x60).toChar())
            } else {
                append(ch)
            }
        }
    }

    fun hiraganaToKatakana(text: String): String = buildString(text.length) {
        for (ch in text) {
            if (ch in '\u3041'..'\u3096') {
                append((ch.code + 0x60).toChar())
            } else {
                append(ch)
            }
        }
    }

    /**
     * Splits a kana reading into phonological morae (e.g. "きょう" -> ["きょ", "う"],
     * "きっさてん" -> ["き", "っ", "さ", "て", "ん"]).
     */
    fun splitMorae(reading: String): List<String> {
        if (reading.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        var i = 0
        while (i < reading.length) {
            val current = reading[i]
            if (i + 1 < reading.length && reading[i + 1] in SMALL_YOOON_CHARS) {
                result.add(reading.substring(i, i + 2))
                i += 2
            } else {
                result.add(current.toString())
                i += 1
            }
        }
        return result
    }

    fun isPureAsciiLetters(text: String): Boolean =
        text.isNotEmpty() && text.all { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' || it == '-' }

    private val ROMAJI_TABLE: Map<String, String> = mapOf(
        // 4-char small kana
        "ltsu" to "っ",
        // 3-char & digraphs
        "xtu" to "っ", "ltu" to "っ",
        "xya" to "ゃ", "xyu" to "ゅ", "xyo" to "ょ",
        "lya" to "ゃ", "lyu" to "ゅ", "lyo" to "ょ",
        "sha" to "しゃ", "shi" to "し", "shu" to "しゅ", "she" to "しぇ", "sho" to "しょ",
        "sya" to "しゃ", "syu" to "しゅ", "sye" to "しぇ", "syo" to "しょ",
        "chi" to "ち", "cha" to "ちゃ", "chu" to "ちゅ", "che" to "ちぇ", "cho" to "ちょ",
        "tya" to "ちゃ", "tyu" to "ちゅ", "tye" to "ちぇ", "tyo" to "ちょ",
        "cya" to "ちゃ", "cyu" to "ちゅ", "cye" to "ちぇ", "cyo" to "ちょ",
        "tsu" to "つ", "tsa" to "つぁ", "tsi" to "つぃ", "tse" to "つぇ", "tso" to "つぉ",
        "thi" to "てぃ", "dhi" to "でぃ", "who" to "うぉ",
        "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ",
        "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
        "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ",
        "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ",
        "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ",
        "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
        "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ",
        "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ",
        "jya" to "じゃ", "jyu" to "じゅ", "jye" to "じぇ", "jyo" to "じょ",
        "zya" to "じゃ", "zyu" to "じゅ", "zye" to "じぇ", "zyo" to "じょ",
        "ja" to "じゃ", "ju" to "じゅ", "je" to "じぇ", "jo" to "じょ",
        // 2-char small vowels & loanword syllables
        "xa" to "ぁ", "xi" to "ぃ", "xu" to "ぅ", "xe" to "ぇ", "xo" to "ぉ",
        "la" to "ぁ", "li" to "ぃ", "lu" to "ぅ", "le" to "ぇ", "lo" to "ぉ",
        "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ",
        "va" to "ゔぁ", "vi" to "ゔぃ", "vu" to "ゔ", "ve" to "ゔぇ", "vo" to "ゔぉ",
        "wi" to "うぃ", "we" to "うぇ",
        // 2-char standard
        "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
        "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
        "sa" to "さ", "si" to "し", "su" to "す", "se" to "せ", "so" to "そ",
        "za" to "ざ", "zi" to "じ", "ji" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
        "ta" to "た", "ti" to "ち", "tu" to "つ", "te" to "て", "to" to "と",
        "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
        "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
        "ha" to "は", "hi" to "ひ", "fu" to "ふ", "hu" to "ふ", "he" to "へ", "ho" to "ほ",
        "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
        "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
        "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
        "ya" to "や", "yu" to "ゆ", "yo" to "よ",
        "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
        "wa" to "わ", "wo" to "を",
        "nn" to "ん", "n'" to "ん",
        // 1-char vowels
        "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お",
        "-" to "ー",
    )

    private val VOWELS = setOf('a', 'i', 'u', 'e', 'o', 'y')

    private val KANA_FINAL_VOWEL: Map<Char, Char> = mapOf(
        'あ' to 'あ', 'か' to 'あ', 'が' to 'あ', 'さ' to 'あ', 'ざ' to 'あ', 'た' to 'あ', 'だ' to 'あ',
        'な' to 'あ', 'は' to 'あ', 'ば' to 'あ', 'ぱ' to 'あ', 'ま' to 'あ', 'や' to 'あ', 'ら' to 'あ',
        'わ' to 'あ', 'ゃ' to 'あ', 'ぁ' to 'あ',
        'い' to 'い', 'き' to 'い', 'ぎ' to 'い', 'し' to 'い', 'じ' to 'い', 'ち' to 'い', 'ぢ' to 'い',
        'に' to 'い', 'ひ' to 'い', 'び' to 'い', 'ぴ' to 'い', 'み' to 'い', 'り' to 'い', 'ぃ' to 'い',
        'う' to 'う', 'く' to 'う', 'ぐ' to 'う', 'す' to 'う', 'ず' to 'う', 'つ' to 'う', 'づ' to 'う',
        'ぬ' to 'う', 'ふ' to 'う', 'ぶ' to 'う', 'ぷ' to 'う', 'む' to 'う', 'ゆ' to 'う', 'る' to 'う',
        'ゔ' to 'う', 'ゅ' to 'う', 'ぅ' to 'う',
        'え' to 'え', 'け' to 'え', 'げ' to 'え', 'せ' to 'え', 'ぜ' to 'え', 'て' to 'え', 'で' to 'え',
        'ね' to 'え', 'へ' to 'え', 'べ' to 'え', 'ぺ' to 'え', 'め' to 'え', 'れ' to 'え', 'ぇ' to 'え',
        'お' to 'お', 'こ' to 'お', 'ご' to 'お', 'そ' to 'お', 'ぞ' to 'お', 'と' to 'お', 'ど' to 'お',
        'の' to 'お', 'ほ' to 'お', 'ぼ' to 'お', 'ぽ' to 'お', 'も' to 'お', 'よ' to 'お', 'ろ' to 'お',
        'を' to 'お', 'ょ' to 'お', 'ぉ' to 'お',
    )

    /** Expands chōonpu long-vowel mark `ー` into its preceding hiragana vowel (e.g. `コーヒー` -> `こおひい`). */
    fun expandChoonpuToHiragana(text: String): String {
        val hira = katakanaToHiragana(text)
        if ('ー' !in hira) return hira
        val sb = StringBuilder(hira.length)
        for (ch in hira) {
            if (ch == 'ー' && sb.isNotEmpty()) {
                sb.append(KANA_FINAL_VOWEL[sb.last()] ?: 'ー')
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Converts Hepburn/Kunrei Romaji into Hiragana for dictionary search without switching keyboards.
     * Returns null if unconvertible characters remain so English searches aren't polluted.
     */
    fun romajiToHiraganaOrNull(input: String): String? {
        val s = input.trim().lowercase()
        if (s.isEmpty() || !isPureAsciiLetters(s)) return null

        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            // Double consonant or Hepburn 'tch' -> sokuon っ (except nn)
            if (i + 2 < s.length && s[i] == 't' && s[i + 1] == 'c' && s[i + 2] == 'h') {
                out.append('っ')
                i += 1
                continue
            }
            if (i + 1 < s.length && s[i] == s[i + 1] && s[i] !in VOWELS && s[i] != 'n' && s[i] in 'a'..'z') {
                out.append('っ')
                i += 1
                continue
            }

            // Try 4, 3, 2, 1 char matches
            var matched = false
            for (len in 4 downTo 1) {
                if (i + len <= s.length) {
                    val sub = s.substring(i, i + len)
                    val kana = ROMAJI_TABLE[sub]
                    if (kana != null) {
                        out.append(kana)
                        i += len
                        matched = true
                        break
                    }
                }
            }
            if (matched) continue

            // Lone 'n' before consonant (not y/vowel) or at end of string -> ん
            if (s[i] == 'n' && (i + 1 == s.length || s[i + 1] !in VOWELS)) {
                out.append('ん')
                i += 1
                continue
            }

            // Unrecognized consonant sequence (likely English word like "cat" or "walk")
            return null
        }
        return out.toString()
    }

    /**
     * Live interactive Romaji -> Hiragana IME converter for typing drills (Renshuu/Bunpro/Shiritori).
     * Converts complete romaji syllables in-place while preserving already-typed kana/kanji and
     * incomplete trailing Latin prefixes (e.g. "taber" -> "たべr", "tabe" -> "たべ", "konn" -> "こん").
     */
    fun romajiToHiraganaLive(input: String): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            val lower = ch.lowercaseChar()
            if (lower !in 'a'..'z' && ch != '\'' && ch != '-') {
                out.append(ch)
                i += 1
                continue
            }

            // Hepburn 'tch' -> っ (e.g. "matcha" -> "まっちゃ")
            if (i + 2 < input.length &&
                lower == 't' &&
                input[i + 1].lowercaseChar() == 'c' &&
                input[i + 2].lowercaseChar() == 'h'
            ) {
                out.append('っ')
                i += 1
                continue
            }

            // Double consonant -> っ (except nn)
            if (i + 1 < input.length) {
                val nextLower = input[i + 1].lowercaseChar()
                if (lower == nextLower && lower !in VOWELS && lower != 'n' && lower in 'a'..'z') {
                    out.append('っ')
                    i += 1
                    continue
                }
            }

            // Try 4, 3, 2, 1 char matches
            var matched = false
            for (len in 4 downTo 1) {
                if (i + len <= input.length) {
                    val sub = input.substring(i, i + len).lowercase()
                    val kana = ROMAJI_TABLE[sub]
                    if (kana != null) {
                        out.append(kana)
                        i += len
                        matched = true
                        break
                    }
                }
            }
            if (matched) continue

            // 'n' followed by a non-vowel Latin consonant (excluding 'y' and 'n') -> ん
            if (lower == 'n' && i + 1 < input.length) {
                val nextLower = input[i + 1].lowercaseChar()
                if (nextLower in 'a'..'z' && nextLower !in VOWELS && nextLower != 'n') {
                    out.append('ん')
                    i += 1
                    continue
                }
            }

            // Keep partial consonant while user is still typing
            out.append(ch)
            i += 1
        }
        return out.toString()
    }

    /** Finalizes trailing lone 'n' -> 'ん', expands chōonpu ー, and converts katakana -> hiragana for grading. */
    fun normalizeKanaAnswer(input: String): String {
        val live = romajiToHiraganaLive(input.trim())
        val finalized = if (live.endsWith("n") || live.endsWith("N")) {
            live.dropLast(1) + "ん"
        } else {
            live
        }
        return expandChoonpuToHiragana(finalized)
            .replace(" ", "")
            .replace("　", "")
            .replace("。", "")
            .replace("、", "")
            .trim()
    }
}

