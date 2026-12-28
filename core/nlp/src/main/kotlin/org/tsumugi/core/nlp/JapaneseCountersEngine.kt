package org.tsumugi.core.nlp

/**
 * Pure-Kotlin Japanese Numbers, Time, Calendar Dates, and 15 Essential Counters (助数詞) engine
 * handling all standard euphonic mutations (sokuon っ & rendaku voicing).
 */
object JapaneseCountersEngine {

    enum class CounterType(
        val suffix: String,
        val titleRu: String,
        val titleEn: String,
        val usageRu: String,
        val minN: Int = 1,
        val maxN: Int = 10,
    ) {
        TSU("つ", "Универсальный (〜つ)", "General (~tsu)", "Предметы, возраст до 9, абстрактные вещи", 1, 10),
        NIN("人", "Люди (〜人)", "People (~nin)", "Счёт людей (ひとり・ふたり・よにん)", 1, 10),
        HON("本", "Длинные предметы (〜本)", "Long objects (~hon)", "Ручки, бутылки, деревья, зонты, фильмы", 1, 10),
        MAI("枚", "Плоские предметы (〜枚)", "Flat items (~mai)", "Листы бумаги, билеты, рубашки, тарелки", 1, 10),
        HIKI("匹", "Небольшие животные (〜匹)", "Small animals (~hiki)", "Кошки, собаки, рыбы, насекомые", 1, 10),
        DAI("台", "Техника и транспорт (〜台)", "Machines/Vehicles (~dai)", "Машины, велосипеды, компьютеры, телефоны", 1, 10),
        SATSU("冊", "Книги и тетради (〜冊)", "Books (~satsu)", "Книги, журналы, блокноты, словари", 1, 10),
        HAI("杯", "Чашки и стаканы (〜杯)", "Cups/Bowls (~hai)", "Чашки чая/кофе, миски рамэна", 1, 10),
        KAI_FLOOR("階", "Этажи (〜階)", "Floors (~kai)", "Этажи зданий (さんがい)", 1, 10),
        KAI_TIMES("回", "Разы (〜回)", "Times (~kai)", "Количество повторений", 1, 10),
        SAI("歳", "Возраст (〜歳)", "Age (~sai)", "Возраст (いっさい・はっさい・はたち)", 1, 20),
        KO("個", "Мелкие штуки (〜個)", "Small objects (~ko)", "Яблоки, конфеты, мелкие детали", 1, 10),
        KAGETSU("か月", "Длительность в месяцах (〜か月)", "Months duration (~kagetsu)", "Сколько месяцев длится действие (いっかげつ・ろっかげつ・じゅっかげつ)", 1, 12),
        FUN("分", "Минуты (〜分)", "Minutes (~fun)", "Минуты времени (いっぷん・さんぷん・ごふん)", 1, 15),
        NICHI("日", "Числа месяца (1–31日)", "Days of month (1–31)", "Календарные даты с 1 по 31 число (ついたち・ふつか… じゅうよっか・はつか・にじゅうよっか)", 1, 31),
        NUMBERS("", "Большие числа", "Large Numbers", "Числа от 11 до 99 999 (百・千・万)", 11, 9999),
    }

    data class CounterQuestion(
        val type: CounterType,
        val number: Int,
        val displayKanji: String,
        val readingHiragana: String,
        val promptRu: String,
        val promptEn: String,
        val noteRu: String,
    )

    private val basicNumKanji = arrayOf("", "一", "二", "三", "四", "五", "六", "七", "八", "九", "十")
    private val basicNumKana = arrayOf("", "いち", "に", "さん", "よん", "ご", "ろく", "なな", "はち", "きゅう", "じゅう")

    fun numberToKanji(n: Int): String {
        if (n <= 0) return "零"
        if (n <= 10) return basicNumKanji[n]
        val sb = StringBuilder()
        var rem = n
        val man = rem / 10000
        if (man > 0) {
            sb.append(numberToKanji(man)).append("万")
            rem %= 10000
        }
        val sen = rem / 1000
        if (sen > 0) {
            if (sen > 1) sb.append(basicNumKanji[sen])
            sb.append("千")
            rem %= 1000
        }
        val hyaku = rem / 100
        if (hyaku > 0) {
            if (hyaku > 1) sb.append(basicNumKanji[hyaku])
            sb.append("百")
            rem %= 100
        }
        val ju = rem / 10
        if (ju > 0) {
            if (ju > 1) sb.append(basicNumKanji[ju])
            sb.append("十")
            rem %= 10
        }
        if (rem > 0) sb.append(basicNumKanji[rem])
        return sb.toString()
    }

    fun numberToKana(n: Int): String {
        if (n <= 0) return "ぜろ"
        if (n <= 10) return basicNumKana[n]
        val sb = StringBuilder()
        var rem = n
        val man = rem / 10000
        if (man > 0) {
            val manKana = if (man == 1000) "いっせん" else numberToKana(man)
            sb.append(manKana).append("まん")
            rem %= 10000
        }
        val sen = rem / 1000
        if (sen > 0) {
            sb.append(
                when (sen) {
                    1 -> "せん"
                    3 -> "さんぜん"
                    8 -> "はっせん"
                    else -> "${basicNumKana[sen]}せん"
                }
            )
            rem %= 1000
        }
        val hyaku = rem / 100
        if (hyaku > 0) {
            sb.append(
                when (hyaku) {
                    1 -> "ひゃく"
                    3 -> "さんびゃく"
                    6 -> "ろっぴゃく"
                    8 -> "はっぴゃく"
                    else -> "${basicNumKana[hyaku]}ひゃく"
                }
            )
            rem %= 100
        }
        val ju = rem / 10
        if (ju > 0) {
            if (ju > 1) sb.append(basicNumKana[ju])
            sb.append("じゅう")
            rem %= 10
        }
        if (rem > 0) sb.append(basicNumKana[rem])
        return sb.toString()
    }

    fun formatCounter(type: CounterType, n: Int): CounterQuestion {
        if (type == CounterType.NUMBERS) {
            val k = numberToKanji(n)
            val rd = numberToKana(n)
            return CounterQuestion(
                type = type,
                number = n,
                displayKanji = k,
                readingHiragana = rd,
                promptRu = "Прочитай число: $n",
                promptEn = "Read the number: $n",
                noteRu = "Особые чтения: 300 さんびゃく, 600 ろっぴゃく, 800 はっぴゃく, 3000 さんぜん, 8000 はっせん",
            )
        }

        val display = if (type == CounterType.TSU && n == 10) "十" else "${numberToKanji(n)}${type.suffix}"
        val reading = when (type) {
            CounterType.TSU -> when (n) {
                1 -> "ひとつ"; 2 -> "ふたつ"; 3 -> "みっつ"; 4 -> "よっつ"; 5 -> "いつつ"
                6 -> "むっつ"; 7 -> "ななつ"; 8 -> "やっつ"; 9 -> "ここのつ"; else -> "とお"
            }
            CounterType.NIN -> when (n) {
                1 -> "ひとり"; 2 -> "ふたり"; 4 -> "よにん"; else -> "${basicNumKana[n]}にん"
            }
            CounterType.HON -> hRowCounter(n, "ほん", "ぼん", "ぽん")
            CounterType.HIKI -> hRowCounter(n, "ひき", "びき", "ぴき")
            CounterType.HAI -> hRowCounter(n, "はい", "ばい", "ぱい")
            CounterType.FUN -> NumberAudioBlitzEngine.minuteToKana(n)
            CounterType.MAI -> "${basicNumKana[n]}まい"
            CounterType.DAI -> "${basicNumKana[n]}だい"
            CounterType.SATSU -> when (n) {
                1 -> "いっさつ"; 8 -> "はっさつ"; 10 -> "じゅっさつ"; else -> "${basicNumKana[n]}さつ"
            }
            CounterType.KAI_FLOOR -> when (n) {
                1 -> "いっかい"; 3 -> "さんがい"; 6 -> "ろっかい"; 8 -> "はっかい"; 10 -> "じゅっかい"
                else -> "${basicNumKana[n]}かい"
            }
            CounterType.KAI_TIMES -> when (n) {
                1 -> "いっかい"; 6 -> "ろっかい"; 8 -> "はっかい"; 10 -> "じゅっかい"
                else -> "${basicNumKana[n]}かい"
            }
            CounterType.SAI -> when {
                n == 1 -> "いっさい"
                n == 8 -> "はっさい"
                n == 10 -> "じゅっさい"
                n == 20 -> "はたち"
                n > 10 && n % 10 == 0 -> "${numberToKana(n / 10)}じゅっさい"
                else -> {
                    val last = n % 10
                    val prefix = if (n > 10) numberToKana(n - last) else ""
                    val tail = when (last) {
                        1 -> "いっさい"
                        8 -> "はっさい"
                        else -> "${basicNumKana[last]}さい"
                    }
                    prefix + tail
                }
            }
            CounterType.KO -> when (n) {
                1 -> "いっこ"; 6 -> "ろっこ"; 8 -> "はっこ"; 10 -> "じゅっこ"
                else -> "${basicNumKana[n]}こ"
            }
            CounterType.KAGETSU -> when (n) {
                1 -> "いっかげつ"; 6 -> "ろっかげつ"; 8 -> "はっかげつ"; 10 -> "じゅっかげつ"
                11 -> "じゅういっかげつ"; 12 -> "じゅうにかげつ"
                else -> "${numberToKana(n)}かげつ"
            }
            CounterType.NICHI -> when (n) {
                1 -> "ついたち"; 2 -> "ふつか"; 3 -> "みっか"; 4 -> "よっか"; 5 -> "いつか"
                6 -> "むいか"; 7 -> "なのか"; 8 -> "ようか"; 9 -> "ここのか"; 10 -> "とおか"
                14 -> "じゅうよっか"; 17 -> "じゅうしちにち"; 19 -> "じゅうくにち"
                20 -> "はつか"; 24 -> "にじゅうよっか"; 27 -> "にじゅうしちにち"; 29 -> "にじゅうくにち"
                else -> "${numberToKana(n)}にち"
            }
            CounterType.NUMBERS -> numberToKana(n)
        }

        return CounterQuestion(
            type = type,
            number = n,
            displayKanji = display,
            readingHiragana = reading,
            promptRu = "$n — ${type.titleRu}",
            promptEn = "$n — ${type.titleEn}",
            noteRu = type.usageRu,
        )
    }

    private fun hRowCounter(n: Int, base: String, voiced: String, pForm: String): String = when (n) {
        1 -> "いっ$pForm"
        3 -> "さん$voiced"
        6 -> "ろっ$pForm"
        8 -> "はっ$pForm"
        10 -> "じゅっ$pForm"
        else -> "${basicNumKana[n]}$base"
    }
}
