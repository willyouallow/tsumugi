package org.tsumugi.core.nlp

import kotlin.random.Random

/**
 * Pure-Kotlin Numbiro-style blind Japanese audio numbers, prices (¥), times (時/分),
 * dates (月/日), and large 萬 (10,000) chunking blitz generator.
 *
 * Emits exact phonetic kana readings with proper rendaku/sokuon rules (よじ, しちじ,
 * いっぷん, さんぷん, ろっぷん, ついたち..はつか, さんびゃく, ろっぴゃく, はっぴゃく,
 * さんぜん, はっせん) and a visual 万-grouping breakdown (`3|4800 → 3万 4800`).
 */
object NumberAudioBlitzEngine {

    enum class Category(val labelRu: String, val labelEn: String) {
        MIXED("Всё подряд", "Mixed"),
        PRICES("Цены (¥)", "Prices (¥)"),
        TIMES("Время (時/分)", "Time"),
        DATES("Даты (月/日)", "Dates"),
        BIG_NUMBERS("Большие (万)", "Big (万)"),
    }

    data class BlitzQuestion(
        val category: Category,
        val expectedDigits: String,   // Normalized digits typed via keypad (e.g. "3480", "1430", "315")
        val displayAnswer: String,    // Human-readable formatted answer (e.g. "¥3,480", "14:30", "3月15日", "34,800")
        val readingKana: String,      // Exact spoken hiragana for TTS
        val displayKanji: String,     // Japanese orthography (e.g. "3,480円", "午後2時30分")
        val manBreakdown: String?,    // Visual 4-digit 万 chunking hint (e.g. "3|4800 → 3万 4800")
        val promptHintRu: String,     // Format hint for keypad (e.g. "Введите сумму в иенах", "ЧЧММ, напр. 0930")
    )

    private val monthReadings = mapOf(
        1 to "いちがつ", 2 to "にがつ", 3 to "さんがつ", 4 to "しがつ",
        5 to "ごがつ", 6 to "ろくがつ", 7 to "しちがつ", 8 to "はちがつ",
        9 to "くがつ", 10 to "じゅうがつ", 11 to "じゅういちがつ", 12 to "じゅうにがつ",
    )

    private val dayReadings = mapOf(
        1 to "ついたち", 2 to "ふつか", 3 to "みっか", 4 to "よっか", 5 to "いつか",
        6 to "むいか", 7 to "なのか", 8 to "ようか", 9 to "ここのか", 10 to "とおか",
        11 to "じゅういちにち", 12 to "じゅうににち", 13 to "じゅうさんにち", 14 to "じゅうよっか",
        15 to "じゅうごにち", 16 to "じゅうろくにち", 17 to "じゅうしちにち", 18 to "じゅうはちにち",
        19 to "じゅうくにち", 20 to "はつか", 21 to "にじゅういちにち", 22 to "にじゅうににち",
        23 to "にじゅうさんにち", 24 to "にじゅうよっか", 25 to "にじゅうごにち", 26 to "にじゅうろくにち",
        27 to "にじゅうしちにち", 28 to "にじゅうはちにち", 29 to "にじゅうくにち", 30 to "さんじゅうにち",
        31 to "さんじゅういちにち",
    )

    private val hourReadings = mapOf(
        1 to "いちじ", 2 to "にじ", 3 to "さんじ", 4 to "よじ", 5 to "ごじ",
        6 to "ろくじ", 7 to "しちじ", 8 to "はちじ", 9 to "くじ", 10 to "じゅうじ",
        11 to "じゅういちじ", 12 to "じゅうにじ",
    )

    fun minuteToKana(min: Int): String {
        if (min <= 0) return ""
        if (min == 30) return "さんじゅっぷん"
        val tens = min / 10
        val ones = min % 10
        val tensPart = when (tens) {
            0 -> ""
            1 -> "じゅう"
            else -> "${JapaneseCountersEngine.numberToKana(tens)}じゅう"
        }
        val onesPart = when (ones) {
            0 -> when (tens) {
                1 -> "じゅっぷん"
                else -> "${JapaneseCountersEngine.numberToKana(tens)}じゅっぷん"
            }
            1 -> "${tensPart}いっぷん"
            2 -> "${tensPart}にふん"
            3 -> "${tensPart}さんぷん"
            4 -> "${tensPart}よんぷん"
            5 -> "${tensPart}ごふん"
            6 -> "${tensPart}ろっぷん"
            7 -> "${tensPart}ななふん"
            8 -> "${tensPart}はっぷん"
            9 -> "${tensPart}きゅうふん"
            else -> ""
        }
        return onesPart
    }

    /** Formats a Japanese number up to 99,999,999 into natural kana with proper 万 chunking. */
    fun bigNumberToKana(n: Int): String {
        if (n <= 0) return "ぜろ"
        val man = n / 10_000
        val rem = n % 10_000
        val manPart = if (man > 0) {
            val mk = if (man == 1000) "いっせん" else JapaneseCountersEngine.numberToKana(man)
            "${mk}まん"
        } else ""
        val remPart = if (rem > 0) JapaneseCountersEngine.numberToKana(rem) else ""
        return manPart + remPart
    }

    /** Visual 4-digit Japanese 万 grouping hint (e.g. 34800 -> "3|4800 → 3万 4800"). */
    fun formatManBreakdown(n: Int): String? {
        if (n < 10_000) return null
        val man = n / 10_000
        val rem = n % 10_000
        val remPadded = rem.toString().padStart(4, '0')
        return if (rem == 0) {
            "$man|0000 → ${man}万"
        } else {
            "$man|$remPadded → ${man}万 $rem"
        }
    }

    private fun formatCommas(n: Int): String {
        val s = n.toString()
        val out = StringBuilder()
        s.forEachIndexed { idx, ch ->
            if (idx > 0 && (s.length - idx) % 3 == 0) out.append(',')
            out.append(ch)
        }
        return out.toString()
    }

    fun generate(category: Category, rng: Random = Random): BlitzQuestion {
        val effective = if (category == Category.MIXED) {
            listOf(Category.PRICES, Category.TIMES, Category.DATES, Category.BIG_NUMBERS).random(rng)
        } else {
            category
        }
        return when (effective) {
            Category.PRICES -> generatePrice(rng)
            Category.TIMES -> generateTime(rng)
            Category.DATES -> generateDate(rng)
            Category.BIG_NUMBERS, Category.MIXED -> generateBigNumber(rng)
        }
    }

    fun generatePrice(rng: Random = Random): BlitzQuestion {
        val amount = when (rng.nextInt(4)) {
            0 -> rng.nextInt(1, 10) * 100 + listOf(0, 10, 20, 50, 80).random(rng) // 100..980
            1 -> rng.nextInt(1, 10) * 1000 + rng.nextInt(0, 10) * 100 + listOf(0, 50, 80).random(rng) // 1000..9980
            2 -> listOf(120, 150, 280, 300, 350, 480, 600, 650, 800, 980, 1280, 1500, 1980, 2400, 3000, 3600, 4800, 6800, 8000).random(rng)
            else -> rng.nextInt(1, 5) * 10_000 + rng.nextInt(0, 10) * 1000 + listOf(0, 500, 800).random(rng) // 10,000..49,800
        }
        return BlitzQuestion(
            category = Category.PRICES,
            expectedDigits = amount.toString(),
            displayAnswer = "¥${formatCommas(amount)}",
            readingKana = "${bigNumberToKana(amount)}えん",
            displayKanji = "${formatCommas(amount)}円",
            manBreakdown = formatManBreakdown(amount),
            promptHintRu = "Введите цену цифрами (¥)",
        )
    }

    fun generateTime(rng: Random = Random): BlitzQuestion {
        val hour = rng.nextInt(1, 13)
        val minute = listOf(0, 1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 20, 25, 30, 35, 40, 45, 50, 55).random(rng)
        val useHan = minute == 30 && rng.nextBoolean()
        val hourKana = hourReadings.getValue(hour)
        val minKana = when {
            minute == 0 -> ""
            useHan -> "はん"
            else -> minuteToKana(minute)
        }
        val minPadded = minute.toString().padStart(2, '0')
        val displayTime = "$hour:$minPadded"
        val kanji = if (minute == 0) "${hour}時" else if (useHan) "${hour}時半" else "${hour}時${minute}分"
        return BlitzQuestion(
            category = Category.TIMES,
            expectedDigits = "${hour}${minPadded}",
            displayAnswer = displayTime,
            readingKana = hourKana + minKana,
            displayKanji = kanji,
            manBreakdown = null,
            promptHintRu = "Введите время (напр. 430 для 4:30 или 1105 для 11:05)",
        )
    }

    fun generateDate(rng: Random = Random): BlitzQuestion {
        val month = rng.nextInt(1, 13)
        val maxDay = when (month) {
            2 -> 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        // Bias slightly toward the tricky 1..10, 14, 20, 24 irregular dates
        val day = if (rng.nextInt(100) < 65) {
            listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 14, 19, 20, 24).filter { it <= maxDay }.random(rng)
        } else {
            rng.nextInt(1, maxDay + 1)
        }
        val mKana = monthReadings.getValue(month)
        val dKana = dayReadings.getValue(day)
        val dayPadded = day.toString().padStart(2, '0')
        return BlitzQuestion(
            category = Category.DATES,
            expectedDigits = "${month}${dayPadded}",
            displayAnswer = "$month/$dayPadded (${month}月${day}日)",
            readingKana = "$mKana $dKana",
            displayKanji = "${month}月${day}日",
            manBreakdown = null,
            promptHintRu = "Введите МДД (напр. 408 для 4月8日, 1120 для 11月20日)",
        )
    }

    fun generateBigNumber(rng: Random = Random): BlitzQuestion {
        val n = when (rng.nextInt(3)) {
            0 -> rng.nextInt(1, 10) * 10_000 + rng.nextInt(0, 10) * 1000 + listOf(0, 200, 300, 500, 600, 800).random(rng)
            1 -> rng.nextInt(10, 99) * 10_000 + listOf(0, 1000, 3000, 5000, 8000).random(rng)
            else -> rng.nextInt(1, 10) * 100_000 + rng.nextInt(0, 10) * 10_000 + listOf(0, 2000, 4000, 5000).random(rng)
        }
        return BlitzQuestion(
            category = Category.BIG_NUMBERS,
            expectedDigits = n.toString(),
            displayAnswer = formatCommas(n),
            readingKana = bigNumberToKana(n),
            displayKanji = "${n / 10_000}万" + if (n % 10_000 > 0) "${n % 10_000}" else "",
            manBreakdown = formatManBreakdown(n),
            promptHintRu = "Введите число цифрами (помните: 1万 = 10 000)",
        )
    }

    /** Checks user keypad input against [question], tolerating leading zeros on hours/months. */
    fun isAnswerCorrect(question: BlitzQuestion, userInput: String): Boolean {
        val digits = userInput.filter { it.isDigit() }
        if (digits.isEmpty()) return false
        return when (question.category) {
            Category.TIMES, Category.DATES -> {
                val expected = question.expectedDigits
                val expectedPadded4 = expected.padStart(4, '0')
                val userPadded4 = digits.padStart(4, '0')
                // Also accept e.g. "45" for 4:05? No, require MM/DD to be 2 digits so 4:05 is 405 or 0405,
                // while allowing "4" or "400" when minute == 0.
                digits == expected ||
                    (digits.length == 4 && digits == expectedPadded4) ||
                    (question.category == Category.TIMES && expected.endsWith("00") && digits == expected.dropLast(2)) ||
                    (userPadded4 == expectedPadded4 && digits.length >= 3)
            }
            Category.PRICES, Category.BIG_NUMBERS, Category.MIXED -> {
                digits.trimStart('0').ifEmpty { "0" } == question.expectedDigits.trimStart('0').ifEmpty { "0" }
            }
        }
    }
}
