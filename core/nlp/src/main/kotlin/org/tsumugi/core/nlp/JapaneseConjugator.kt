package org.tsumugi.core.nlp

/**
 * Pure-Kotlin algorithmic Japanese Verb & Adjective Conjugator powering Tsumugi's Conjugation Drill.
 */
object JapaneseConjugator {

    enum class WordClass(val labelRu: String, val labelEn: String) {
        ICHIDAN("2-е спр. (る)", "Ichidan (ru-verb)"),
        GODAN("1-е спр. (う)", "Godan (u-verb)"),
        SURU("Глагол する", "Suru verb"),
        KURU("Глагол 来る", "Kuru verb"),
        ADJ_I("い-прилагательное", "i-adjective"),
        ADJ_NA("な-прилагательное", "na-adjective"),
    }

    enum class TargetForm(val labelRu: String, val labelEn: String, val hintRu: String) {
        POLITE("Вежливая (〜ます)", "Polite (~masu)", "Обычная вежливая форма настоящего/будущего времени"),
        NEGATIVE("Отрицание (〜ない)", "Negative (~nai)", "Простая форма отрицания"),
        PAST("Прошедшее (〜た)", "Past (~ta)", "Простое прошедшее время"),
        TE_FORM("て-форма", "Te-form (~te)", "Соединительная форма для просьб, цепочек и 〜ている"),
        POTENTIAL("Потенциальная", "Potential (can)", "Способность: «могу сделать»"),
        PASSIVE("Пассив (〜られる)", "Passive", "Страдательный залог"),
        CAUSATIVE("Каузатив (〜させる)", "Causative", "Побудительный залог: «заставить / позволить»"),
        VOLITIONAL("Волитивная (〜よう)", "Volitional (let's)", "«Давай сделаем / пожалуй, сделаю»"),
        CONDITIONAL_BA("Условие (〜ば)", "Conditional (~ba)", "Условная форма «если ~»"),
        IMPERATIVE("Повелительная", "Imperative", "Прямой приказ"),
        SOU_APPEARANCE("Кажется / на вид (〜そう)", "Appearance 〜そう", "Впечатление по виду или предчувствие: «кажется, что ~ / вот-вот ~»"),
        KEIGO_SONKEIGO("Уважительный (お〜になる)", "Honorific お〜になる", "Сонкэйго — возвышение действий собеседника или старшего"),
        KEIGO_KENJOUGO("Скромный (お〜する)", "Humble お〜する", "Кэндзёго — скромное обозначение собственных действий"),
        HONORIFIC_PASSIVE("Уважит. пассив (〜られる)", "Honorific Passive 〜られる", "Уважительный пассив (= пассив): 先生が来られる / 部長が読まれる"),
    }

    data class DrillWord(
        val kanji: String,
        val reading: String,
        val meaningRu: String,
        val meaningEn: String,
        val wordClass: WordClass,
        val jlpt: Int = 5,
    )

    data class ConjugationResult(
        val kanjiForm: String,
        val readingForm: String,
        val ruleNoteRu: String,
    )

    data class CausativePassiveResult(
        val fullKanji: String,
        val fullReading: String,
        val shortKanji: String?,
        val shortReading: String?,
        val ruleNoteRu: String,
    )

    private val godanA = mapOf('う' to 'わ', 'く' to 'か', 'ぐ' to 'が', 'す' to 'さ', 'つ' to 'た', 'ぬ' to 'な', 'ぶ' to 'ば', 'む' to 'ま', 'る' to 'ら')
    private val godanI = mapOf('う' to 'い', 'く' to 'き', 'ぐ' to 'ぎ', 'す' to 'し', 'つ' to 'ち', 'ぬ' to 'に', 'ぶ' to 'び', 'む' to 'み', 'る' to 'り')
    private val godanE = mapOf('う' to 'え', 'く' to 'け', 'ぐ' to 'げ', 'す' to 'せ', 'つ' to 'て', 'ぬ' to 'ね', 'ぶ' to 'べ', 'む' to 'め', 'る' to 'れ')
    private val godanO = mapOf('う' to 'お', 'く' to 'こ', 'ぐ' to 'ご', 'す' to 'そ', 'つ' to 'と', 'ぬ' to 'の', 'ぶ' to 'ぼ', 'む' to 'も', 'る' to 'ろ')

    /** Five honorific/polite Godan -る verbs whose ます-stem & imperative change る → い instead of り/れ. */
    private val specialKeigoRu = setOf("いらっしゃる", "おっしゃる", "なさる", "くださる", "ござる")

    private fun isSpecialKeigoRu(r: String): Boolean =
        specialKeigoRu.any { r == it || r.endsWith(it) }

    fun conjugate(word: DrillWord, form: TargetForm): ConjugationResult {
        val k = word.kanji
        val r = word.reading
        return when (word.wordClass) {
            WordClass.ICHIDAN -> conjugateIchidan(k, r, form)
            WordClass.GODAN -> conjugateGodan(k, r, form)
            WordClass.SURU -> conjugateSuru(k, r, form)
            WordClass.KURU -> conjugateKuru(k, r, form)
            WordClass.ADJ_I -> conjugateAdjI(k, r, form)
            WordClass.ADJ_NA -> conjugateAdjNa(k, r, form)
        }
    }

    /**
     * Computes the full causative-passive form (〜させられる / 〜せられる) and, for Godan verbs
     * NOT ending in す, also computes the natural contracted short form (〜される, e.g. 書く → 書かされる).
     * For す-ending Godan (話す → 話させられる) and Ichidan/Suru/Kuru, only the full form is valid.
     */
    fun conjugateCausativePassive(word: DrillWord): CausativePassiveResult {
        val caus = conjugate(word, TargetForm.CAUSATIVE)
        val fullKanji = if (caus.kanjiForm.endsWith("せる")) {
            caus.kanjiForm.dropLast(1) + "られる"
        } else {
            caus.kanjiForm + "られる"
        }
        val fullReading = if (caus.readingForm.endsWith("せる")) {
            caus.readingForm.dropLast(1) + "られる"
        } else {
            caus.readingForm + "られる"
        }

        val last = word.reading.lastOrNull()
        val canContract = word.wordClass == WordClass.GODAN && last != null && last != 'す'
        val shortKanji = if (canContract && caus.kanjiForm.endsWith("せる")) {
            caus.kanjiForm.dropLast(2) + "される"
        } else {
            null
        }
        val shortReading = if (canContract && caus.readingForm.endsWith("せる")) {
            caus.readingForm.dropLast(2) + "される"
        } else {
            null
        }

        val note = when {
            shortKanji != null ->
                "${caus.ruleNoteRu} Затем る → られる (полная: $fullKanji; разг. краткая: $shortKanji)."
            word.wordClass == WordClass.GODAN && last == 'す' ->
                "${caus.ruleNoteRu} Затем る → られる (у глаголов на す краткая форма не образуется)."
            else ->
                "${caus.ruleNoteRu} Затем る → られる (быть вынужденным)."
        }
        return CausativePassiveResult(
            fullKanji = fullKanji,
            fullReading = fullReading,
            shortKanji = shortKanji,
            shortReading = shortReading,
            ruleNoteRu = note,
        )
    }

    fun availableFormsFor(wordClass: WordClass): List<TargetForm> = when (wordClass) {
        WordClass.ADJ_I, WordClass.ADJ_NA -> listOf(
            TargetForm.POLITE,
            TargetForm.NEGATIVE,
            TargetForm.PAST,
            TargetForm.TE_FORM,
            TargetForm.CONDITIONAL_BA,
            TargetForm.SOU_APPEARANCE,
        )
        else -> TargetForm.entries
    }

    /**
     * Filters out unnatural/ungrammatical forms for specific verbs in Conjugation Drills
     * (e.g. mechanical keigo on 1-mora stems without suppletives, 死ぬ, non-directed する verbs
     * like 勉強する/散歩する/練習する, or already-honorific verbs like くださる/ござる).
     */
    fun availableFormsFor(word: DrillWord): List<TargetForm> {
        val base = availableFormsFor(word.wordClass)
        if (word.wordClass == WordClass.ADJ_I || word.wordClass == WordClass.ADJ_NA) return base
        val r = word.reading
        val isSelfStudySuru = word.wordClass == WordClass.SURU &&
            r in setOf("べんきょうする", "れんしゅうする", "さんぽする")
        val isSpecial = isSpecialKeigoRu(r)
        val isDeadVerb = r == "しぬ" || word.kanji == "死ぬ"
        val isOneMoraIchidanWithoutSuppletive = word.wordClass == WordClass.ICHIDAN &&
            r.length <= 2 && lookupSonkeigoSuppletive(word.kanji, r) == null
        return base.filter { form ->
            when (form) {
                TargetForm.KEIGO_KENJOUGO -> !isSelfStudySuru && !isSpecial && !isDeadVerb &&
                    !(word.wordClass == WordClass.ICHIDAN && r.length <= 2 && lookupKenjougoSuppletive(word.kanji, r) == null)
                TargetForm.KEIGO_SONKEIGO -> !isSpecial && !isOneMoraIchidanWithoutSuppletive
                TargetForm.SOU_APPEARANCE -> !isSpecial
                TargetForm.IMPERATIVE -> r != "ござる"
                else -> true
            }
        }
    }

    /**
     * Infers a safe [WordClass] from JMdict POS strings (short tags or full English labels
     * such as `adjective (keiyoushi)` / `adjectival nouns or quasi-adjectives (keiyodoshi)`)
     * plus word-ending validation so nouns/adverbs are never mis-conjugated.
     */
    fun inferWordClass(expression: String, reading: String, pos: String): WordClass? {
        if (pos.isBlank() || expression.isBlank()) return null
        val expr = expression.trim()
        val read = KanaUtils.katakanaToHiragana(reading.ifBlank { expr }.trim())
        if (read.isEmpty()) return null
        val low = pos.lowercase()
        val last = read.last()

        val isAdjNaPos = Regex("\\badj-na\\b|\\bkeiyodoshi\\b").containsMatchIn(low) ||
            "na-adjective" in low ||
            "adjectival noun" in low ||
            "quasi-adjective" in low
        val isAdjIPos = Regex("\\badj-i\\b|\\badj-ix\\b|\\bkeiyoushi\\b").containsMatchIn(low) ||
            Regex("(?<!quasi-)i-adjective").containsMatchIn(low)

        return when {
            (Regex("\\bvk\\b").containsMatchIn(low) || "kuru verb" in low) &&
                (expr.endsWith("来る") || read.endsWith("くる")) -> WordClass.KURU

            (Regex("\\bvs-(i|s)\\b").containsMatchIn(low) || "suru verb - included" in low || "suru verb - special" in low) &&
                read.endsWith("する") -> WordClass.SURU

            (Regex("\\bv1\\b").containsMatchIn(low) || "ichidan verb" in low) &&
                last == 'る' && expr.endsWith("る") -> WordClass.ICHIDAN

            (Regex("\\bv5[a-z]*\\b").containsMatchIn(low) || "godan verb" in low) &&
                last in godanA.keys -> WordClass.GODAN

            isAdjIPos && !isAdjNaPos && last == 'い' && expr.endsWith("い") -> WordClass.ADJ_I

            isAdjNaPos && !Regex("\\bv1\\b|\\bv5|godan verb|ichidan verb").containsMatchIn(low) -> WordClass.ADJ_NA

            isAdjIPos && last == 'い' && expr.endsWith("い") -> WordClass.ADJ_I

            else -> null
        }
    }

    /**
     * Builds a compact 6-form learner conjugation table for Dictionary accordion display.
     * Returns empty list for non-inflecting words (nouns, particles, expressions).
     */
    fun buildCompactTable(
        expression: String,
        reading: String,
        pos: String,
    ): List<Pair<TargetForm, ConjugationResult>> {
        val wordClass = inferWordClass(expression, reading, pos) ?: return emptyList()
        val cleanRead = KanaUtils.katakanaToHiragana(reading.ifBlank { expression }.trim())
        val drillWord = DrillWord(
            kanji = expression.trim(),
            reading = cleanRead,
            meaningRu = "",
            meaningEn = "",
            wordClass = wordClass,
        )
        val forms = when (wordClass) {
            WordClass.ADJ_I, WordClass.ADJ_NA -> listOf(
                TargetForm.POLITE,
                TargetForm.NEGATIVE,
                TargetForm.PAST,
                TargetForm.TE_FORM,
                TargetForm.CONDITIONAL_BA,
                TargetForm.SOU_APPEARANCE,
            )
            else -> listOf(
                TargetForm.POLITE,
                TargetForm.TE_FORM,
                TargetForm.NEGATIVE,
                TargetForm.PAST,
                TargetForm.POTENTIAL,
                TargetForm.PASSIVE,
            )
        }
        return forms.map { form -> form to conjugate(drillWord, form) }
    }

    private fun lookupSonkeigoSuppletive(k: String, r: String): ConjugationResult? = when {
        k == "行く" || (k == "いく" && r == "いく") ->
            ConjugationResult("いらっしゃる", "いらっしゃる", "Особая форма сонкэйго: 行く → いらっしゃる")
        k == "来る" || (k == "くる" && r == "くる") ->
            ConjugationResult("いらっしゃる", "いらっしゃる", "Особая форма сонкэйго: 来る → いらっしゃる")
        k == "いる" || k == "居る" ->
            ConjugationResult("いらっしゃる", "いらっしゃる", "Особая форма сонкэйго: いる → いらっしゃる")
        k == "食べる" || (k == "たべる" && r == "たべる") ->
            ConjugationResult("召し上がる", "めしあがる", "Особая форма сонкэйго: 食べる → 召し上がる")
        k == "飲む" || (k == "のむ" && r == "のむ") ->
            ConjugationResult("召し上がる", "めしあがる", "Особая форма сонкэйго: 飲む → 召し上がる")
        k == "言う" || (k == "いう" && r == "いう") ->
            ConjugationResult("おっしゃる", "おっしゃる", "Особая форма сонкэйго: 言う → おっしゃる")
        k == "見る" || (k == "みる" && r == "みる") ->
            ConjugationResult("ご覧になる", "ごらんになる", "Особая форма сонкэйго: 見る → ご覧になる")
        (k == "する" || k == "為る") && r == "する" ->
            ConjugationResult("なさる", "なさる", "Особая форма сонкэйго: する → なさる")
        k == "知る" || (k == "しる" && r == "しる") ->
            ConjugationResult("ご存じだ", "ごぞんじだ", "Особая форма сонкэйго: 知る → ご存じだ")
        k == "寝る" || (k == "ねる" && r == "ねる") ->
            ConjugationResult("お休みになる", "おやすみになる", "Особая форма сонкэйго: 寝る → お休みになる")
        k == "死ぬ" || (k == "しぬ" && r == "しぬ") ->
            ConjugationResult("亡くなる", "なくなる", "Вежливый эвфемизм сонкэйго: 死ぬ → 亡くなる")
        else -> null
    }

    private fun lookupKenjougoSuppletive(k: String, r: String): ConjugationResult? = when {
        k == "行く" || (k == "いく" && r == "いく") ->
            ConjugationResult("参る", "まいる", "Особая форма кэндзёго: 行く → 参る")
        k == "来る" || (k == "くる" && r == "くる") ->
            ConjugationResult("参る", "まいる", "Особая форма кэндзёго: 来る → 参る")
        k == "いる" || k == "居る" ->
            ConjugationResult("おる", "おる", "Особая форма кэндзёго: いる → おる")
        k == "食べる" || (k == "たべる" && r == "たべる") ->
            ConjugationResult("いただく", "いただく", "Особая форма кэндзёго: 食べる → いただく")
        k == "飲む" || (k == "のむ" && r == "のむ") ->
            ConjugationResult("いただく", "いただく", "Особая форма кэндзёго: 飲む → いただく")
        k == "もらう" || k == "貰う" ->
            ConjugationResult("いただく", "いただく", "Особая форма кэндзёго: もらう → いただく")
        k == "言う" || (k == "いう" && r == "いう") ->
            ConjugationResult("申す", "もうす", "Особая форма кэндзёго: 言う → 申す")
        k == "見る" || (k == "みる" && r == "みる") ->
            ConjugationResult("拝見する", "はいけんする", "Особая форма кэндзёго: 見る → 拝見する")
        (k == "する" || k == "為る") && r == "する" ->
            ConjugationResult("いたす", "いたす", "Особая форма кэндзёго: する → いたす")
        k == "聞く" || k == "聴く" || (k == "きく" && r == "きく") ->
            ConjugationResult("伺う", "うかがう", "Особая форма кэндзёго: 聞く → 伺う")
        k == "訪問する" || (k == "ほうもんする" && r == "ほうもんする") ->
            ConjugationResult("伺う", "うかがう", "Особая форма кэндзёго: 訪問する → 伺う")
        k == "会う" || (k == "あう" && r == "あう") ->
            ConjugationResult("お目にかかる", "おめにかかる", "Особая форма кэндзёго: 会う → お目にかかる")
        else -> null
    }

    private fun conjugateIchidan(k: String, r: String, form: TargetForm): ConjugationResult {
        val ks = k.dropLast(1)
        val rs = r.dropLast(1)
        when (form) {
            TargetForm.KEIGO_SONKEIGO -> {
                lookupSonkeigoSuppletive(k, r)?.let { return it }
                return ConjugationResult("お${ks}になる", "お${rs}になる", "Сонкэйго: お + основа ます ($ks) + になる")
            }
            TargetForm.KEIGO_KENJOUGO -> {
                lookupKenjougoSuppletive(k, r)?.let { return it }
                return ConjugationResult("お${ks}する", "お${rs}する", "Кэндзёго: お + основа ます ($ks) + する")
            }
            else -> Unit
        }
        val (suffix, note) = when (form) {
            TargetForm.POLITE -> "ます" to "Убираем る + ます"
            TargetForm.NEGATIVE -> "ない" to "Убираем る + ない"
            TargetForm.PAST -> "た" to "Убираем る + た"
            TargetForm.TE_FORM -> "て" to "Убираем る + て"
            TargetForm.POTENTIAL -> "られる" to "Убираем る + られる"
            TargetForm.PASSIVE -> "られる" to "Убираем る + られる"
            TargetForm.CAUSATIVE -> "させる" to "Убираем る + させる"
            TargetForm.VOLITIONAL -> "よう" to "Убираем る + よう"
            TargetForm.CONDITIONAL_BA -> "れば" to "Убираем る + れば"
            TargetForm.IMPERATIVE -> "ろ" to "Убираем る + ろ"
            TargetForm.SOU_APPEARANCE -> "そう" to "Убираем る + そう («вот-вот / кажется»)"
            TargetForm.HONORIFIC_PASSIVE -> "られる" to "Уважительный пассив (= пассив): убираем る + られる (напр. 先生が教えられる)"
            TargetForm.KEIGO_SONKEIGO, TargetForm.KEIGO_KENJOUGO -> "" to ""
        }
        return ConjugationResult(ks + suffix, rs + suffix, note)
    }

    private fun conjugateGodan(k: String, r: String, form: TargetForm): ConjugationResult {
        val last = r.last()
        val ks = k.dropLast(1)
        val rs = r.dropLast(1)
        val isIku = r == "いく" || k == "行く" ||
            r.endsWith("ていく") || r.endsWith("でいく") ||
            k.endsWith("て行く") || k.endsWith("で行く")
        val isTouKou = last == 'う' && (k == "問う" || k == "請う" || k == "乞う" || r == "とう" || r == "こう")
        val isAru = (r == "ある" || k == "ある" || k == "有る" || k == "在る")
        val isSpecialKeigo = isSpecialKeigoRu(r)
        val politeStemChar = if (isSpecialKeigo) 'い' else (godanI[last] ?: last)

        return when (form) {
            TargetForm.POLITE -> {
                if (isSpecialKeigo) {
                    ConjugationResult("${ks}います", "${rs}います", "Особый глагол кэйго на る: る → い + ます")
                } else {
                    val c = godanI[last] ?: last
                    ConjugationResult("$ks${c}ます", "$rs${c}ます", "Окончание $last → ряд い ($c) + ます")
                }
            }
            TargetForm.NEGATIVE -> {
                if (isAru) ConjugationResult("ない", "ない", "Исключение: ある → ない")
                else {
                    val c = godanA[last] ?: last
                    ConjugationResult("$ks${c}ない", "$rs${c}ない", "Окончание $last → ряд あ ($c) + ない")
                }
            }
            TargetForm.TE_FORM, TargetForm.PAST -> {
                val endCh = if (form == TargetForm.TE_FORM) 'て' else 'た'
                val voicedCh = if (form == TargetForm.TE_FORM) 'で' else 'だ'
                val (suf, note) = when {
                    isIku -> "っ$endCh" to "Исключение 行く → 行っ$endCh"
                    isTouKou -> "う$endCh" to "Особый глагол на う (問う/請う): う → う$endCh"
                    last in setOf('う', 'つ', 'る') -> "っ$endCh" to "う/つ/る → っ$endCh"
                    last in setOf('む', 'ぶ', 'ぬ') -> "ん$voicedCh" to "む/ぶ/ぬ → ん$voicedCh"
                    last == 'く' -> "い$endCh" to "く → い$endCh"
                    last == 'ぐ' -> "い$voicedCh" to "ぐ → い$voicedCh"
                    last == 'す' -> "し$endCh" to "す → し$endCh"
                    else -> endCh.toString() to "Правило основы"
                }
                ConjugationResult(ks + suf, rs + suf, note)
            }
            TargetForm.POTENTIAL -> {
                if (isAru) {
                    ConjugationResult("あり得る", "ありえる", "Исключение: у ある нет формы あれる — используется あり得る (ありえる)")
                } else {
                    val c = godanE[last] ?: last
                    ConjugationResult("$ks${c}る", "$rs${c}る", "Окончание $last → ряд え ($c) + る")
                }
            }
            TargetForm.PASSIVE -> {
                val c = godanA[last] ?: last
                ConjugationResult("$ks${c}れる", "$rs${c}れる", "Окончание $last → ряд あ ($c) + れる")
            }
            TargetForm.CAUSATIVE -> {
                val c = godanA[last] ?: last
                ConjugationResult("$ks${c}せる", "$rs${c}せる", "Окончание $last → ряд あ ($c) + せる")
            }
            TargetForm.VOLITIONAL -> {
                val c = godanO[last] ?: last
                ConjugationResult("$ks${c}う", "$rs${c}う", "Окончание $last → ряд お ($c) + う")
            }
            TargetForm.CONDITIONAL_BA -> {
                val c = godanE[last] ?: last
                ConjugationResult("$ks${c}ば", "$rs${c}ば", "Окончание $last → ряд え ($c) + ば")
            }
            TargetForm.IMPERATIVE -> {
                if (r == "ござる") {
                    ConjugationResult(k, r, "У вежливой связки ござる повелительная форма не употребляется")
                } else if (isSpecialKeigo) {
                    ConjugationResult("${ks}い", "${rs}い", "Особый глагол кэйго на る: повелительная форма на い")
                } else {
                    val c = godanE[last] ?: last
                    ConjugationResult("$ks$c", "$rs$c", "Окончание $last → ряд え ($c)")
                }
            }
            TargetForm.SOU_APPEARANCE -> {
                if (isSpecialKeigo) {
                    ConjugationResult("${ks}いそうです", "${rs}いそうです", "С глаголами кэйго форма 〜そう обычно передаётся через контекст")
                } else {
                    ConjugationResult(
                        "$ks${politeStemChar}そう",
                        "$rs${politeStemChar}そう",
                        "Основа ます ($ks$politeStemChar) + そう («вот-вот / кажется»)",
                    )
                }
            }
            TargetForm.KEIGO_SONKEIGO -> {
                lookupSonkeigoSuppletive(k, r)?.let { return it }
                if (isSpecialKeigo) {
                    ConjugationResult(k, r, "Глагол уже относится к кэйго")
                } else {
                    ConjugationResult(
                        "お$ks${politeStemChar}になる",
                        "お$rs${politeStemChar}になる",
                        "Сонкэйго: お + основа ます ($ks$politeStemChar) + になる",
                    )
                }
            }
            TargetForm.KEIGO_KENJOUGO -> {
                lookupKenjougoSuppletive(k, r)?.let { return it }
                if (isSpecialKeigo) {
                    ConjugationResult(k, r, "Глагол уже относится к кэйго")
                } else {
                    ConjugationResult(
                        "お$ks${politeStemChar}する",
                        "お$rs${politeStemChar}する",
                        "Кэндзёго: お + основа ます ($ks$politeStemChar) + する",
                    )
                }
            }
            TargetForm.HONORIFIC_PASSIVE -> {
                val c = godanA[last] ?: last
                ConjugationResult(
                    "$ks${c}れる",
                    "$rs${c}れる",
                    "Уважительный пассив (= пассив): окончание $last → ряд あ ($c) + れる (напр. 部長が読まれる)",
                )
            }
        }
    }

    private fun conjugateSuru(k: String, r: String, form: TargetForm): ConjugationResult {
        val ks = k.removeSuffix("する")
        val rs = r.removeSuffix("する")
        val isSingleKanjiSpecialSuru = ks.length == 1 && KanaUtils.isKanji(ks[0])
        when (form) {
            TargetForm.KEIGO_SONKEIGO -> {
                lookupSonkeigoSuppletive(k, r)?.let { return it }
                return ConjugationResult("ご${ks}になる", "ご${rs}になる", "Сонкэйго для する-глагола: ご + основа ($ks) + になる")
            }
            TargetForm.KEIGO_KENJOUGO -> {
                lookupKenjougoSuppletive(k, r)?.let { return it }
                return ConjugationResult("ご${ks}する", "ご${rs}する", "Кэндзёго для する-глагола: ご + основа ($ks) + する")
            }
            else -> Unit
        }
        val (suf, note) = when (form) {
            TargetForm.POLITE -> "します" to "する → します"
            TargetForm.NEGATIVE -> "しない" to "する → しない"
            TargetForm.PAST -> "した" to "する → した"
            TargetForm.TE_FORM -> "して" to "する → して"
            TargetForm.POTENTIAL -> if (isSingleKanjiSpecialSuru) {
                "せる" to "Особый глагол する (1 кандзи, напр. 愛する/訳する): する → せる"
            } else {
                "できる" to "Исключение: する → できる"
            }
            TargetForm.PASSIVE -> "される" to "する → される"
            TargetForm.CAUSATIVE -> "させる" to "する → させる"
            TargetForm.VOLITIONAL -> "しよう" to "する → しよう"
            TargetForm.CONDITIONAL_BA -> "すれば" to "する → すれば"
            TargetForm.IMPERATIVE -> "しろ" to "する → しろ"
            TargetForm.SOU_APPEARANCE -> "しそう" to "する → しそう («кажется / вот-вот»)"
            TargetForm.HONORIFIC_PASSIVE -> "される" to "Уважительный пассив (= пассив): する → される"
            TargetForm.KEIGO_SONKEIGO, TargetForm.KEIGO_KENJOUGO -> "" to ""
        }
        return ConjugationResult(ks + suf, rs + suf, note)
    }

    private fun conjugateKuru(k: String, r: String, form: TargetForm): ConjugationResult {
        val ks = k.removeSuffix("来る").removeSuffix("くる")
        val rs = r.removeSuffix("くる")
        val hasKanji = k.endsWith("来る")
        when (form) {
            TargetForm.KEIGO_SONKEIGO -> {
                lookupSonkeigoSuppletive(k, r)?.let { return it }
                return ConjugationResult("${ks}いらっしゃる", "${rs}いらっしゃる", "Особая форма сонкэйго: 来る → いらっしゃる")
            }
            TargetForm.KEIGO_KENJOUGO -> {
                lookupKenjougoSuppletive(k, r)?.let { return it }
                return ConjugationResult("${ks}参る", "${rs}まいる", "Особая форма кэндзёго: 来る → 参る")
            }
            else -> Unit
        }
        val (kSuf, rSuf, note) = when (form) {
            TargetForm.POLITE -> Triple("来ます", "きます", "来る → 来ます (きます)")
            TargetForm.NEGATIVE -> Triple("来ない", "こない", "来る → 来ない (こない)")
            TargetForm.PAST -> Triple("来た", "きた", "来る → 来た (きた)")
            TargetForm.TE_FORM -> Triple("来て", "きて", "来る → 来て (きて)")
            TargetForm.POTENTIAL -> Triple("来られる", "こられる", "来る → 来られる (こられる)")
            TargetForm.PASSIVE -> Triple("来られる", "こられる", "来る → 来られる (こられる)")
            TargetForm.CAUSATIVE -> Triple("来させる", "こさせる", "来る → 来させる (こさせる)")
            TargetForm.VOLITIONAL -> Triple("来よう", "こよう", "来る → 来よう (こよう)")
            TargetForm.CONDITIONAL_BA -> Triple("来れば", "くれば", "来る → 来れば (くれば)")
            TargetForm.IMPERATIVE -> Triple("来い", "こい", "来る → 来い (こい)")
            TargetForm.SOU_APPEARANCE -> Triple("来そう", "きそう", "来る → 来そう (きそう)")
            TargetForm.HONORIFIC_PASSIVE -> Triple("来られる", "こられる", "Уважительный пассив (= пассив): 来る → 来られる (напр. 先生が来られる)")
            TargetForm.KEIGO_SONKEIGO, TargetForm.KEIGO_KENJOUGO -> Triple("", "", "")
        }
        return ConjugationResult(ks + if (hasKanji) kSuf else rSuf, rs + rSuf, note)
    }

    private fun conjugateAdjI(k: String, r: String, form: TargetForm): ConjugationResult {
        val isKawaii = (r == "かわいい" || r.endsWith("かわいい") || k.endsWith("可愛い"))
        val isIiCompound = !isKawaii && (
            r == "いい" ||
                r == "よい" ||
                k == "よい" ||
                k == "良い" ||
                r.endsWith("いい") ||
                k.endsWith("良い")
            )
        val ks = if (isIiCompound && form != TargetForm.POLITE) {
            when {
                k.endsWith("いい") || k.endsWith("良い") || k.endsWith("よい") -> k.dropLast(2) + "よ"
                else -> k.dropLast(1)
            }
        } else {
            k.dropLast(1)
        }
        val rs = if (isIiCompound && form != TargetForm.POLITE) {
            when {
                r.endsWith("いい") || r.endsWith("よい") -> r.dropLast(2) + "よ"
                else -> r.dropLast(1)
            }
        } else {
            r.dropLast(1)
        }
        val iiHint = if (isIiCompound) " (основа 〜いい → 〜よ)" else " (いい → よくない)"
        return when (form) {
            TargetForm.POLITE -> ConjugationResult("${k}です", "${r}です", "い-прилагательное + です")
            TargetForm.NEGATIVE -> ConjugationResult("${ks}くない", "${rs}くない", "い → くない$iiHint")
            TargetForm.PAST -> ConjugationResult("${ks}かった", "${rs}かった", "い → かった (いい → よかった)")
            TargetForm.TE_FORM -> ConjugationResult("${ks}くて", "${rs}くて", "い → くて (いい → よくて)")
            TargetForm.CONDITIONAL_BA -> ConjugationResult("${ks}ければ", "${rs}ければ", "い → ければ (いい → よければ)")
            TargetForm.SOU_APPEARANCE -> when {
                isIiCompound -> ConjugationResult("${ks}さそう", "${rs}さそう", "Исключение: いい → よさそう")
                r == "ない" || k == "無い" -> ConjugationResult("なさそう", "なさそう", "Исключение: ない → なさそう")
                else -> ConjugationResult("${ks}そう", "${rs}そう", "Убираем い + そう (いい → よさそう, ない → なさそう)")
            }
            else -> ConjugationResult(k, r, "Базовая форма")
        }
    }

    private fun conjugateAdjNa(k: String, r: String, form: TargetForm): ConjugationResult {
        return when (form) {
            TargetForm.POLITE -> ConjugationResult("${k}です", "${r}です", "Основа な-прил. + です")
            TargetForm.NEGATIVE -> ConjugationResult("${k}じゃない", "${r}じゃない", "Основа + じゃない (или ではない)")
            TargetForm.PAST -> ConjugationResult("${k}だった", "${r}だった", "Основа + だった")
            TargetForm.TE_FORM -> ConjugationResult("${k}で", "${r}で", "Основа + で")
            TargetForm.CONDITIONAL_BA -> ConjugationResult("${k}なら", "${r}なら", "Основа + なら (или であれば)")
            TargetForm.SOU_APPEARANCE -> ConjugationResult("${k}そう", "${r}そう", "Основа な-прил. + そう")
            else -> ConjugationResult(k, r, "Базовая форма")
        }
    }

    val DRILL_BANK: List<DrillWord> = listOf(
        DrillWord("食べる", "たべる", "есть", "to eat", WordClass.ICHIDAN, 5),
        DrillWord("見る", "みる", "смотреть", "to see", WordClass.ICHIDAN, 5),
        DrillWord("起きる", "おきる", "просыпаться", "to wake up", WordClass.ICHIDAN, 5),
        DrillWord("寝る", "ねる", "спать", "to sleep", WordClass.ICHIDAN, 5),
        DrillWord("開ける", "あける", "открывать", "to open", WordClass.ICHIDAN, 5),
        DrillWord("覚える", "おぼえる", "запоминать", "to memorize", WordClass.ICHIDAN, 5),
        DrillWord("忘れる", "わすれる", "забывать", "to forget", WordClass.ICHIDAN, 5),
        DrillWord("教える", "おしえる", "учить; подсказывать", "to teach", WordClass.ICHIDAN, 5),
        DrillWord("調べる", "しらべる", "исследовать; проверять", "to look up", WordClass.ICHIDAN, 4),
        DrillWord("続ける", "つづける", "продолжать", "to continue", WordClass.ICHIDAN, 4),
        DrillWord("読む", "よむ", "читать", "to read", WordClass.GODAN, 5),
        DrillWord("飲む", "のむ", "пить", "to drink", WordClass.GODAN, 5),
        DrillWord("書く", "かく", "писать", "to write", WordClass.GODAN, 5),
        DrillWord("聞く", "きく", "слушать; спрашивать", "to listen/ask", WordClass.GODAN, 5),
        DrillWord("行く", "いく", "идти; ехать", "to go", WordClass.GODAN, 5),
        DrillWord("泳ぐ", "およぐ", "плавать", "to swim", WordClass.GODAN, 5),
        DrillWord("急ぐ", "いそぐ", "спешить", "to hurry", WordClass.GODAN, 4),
        DrillWord("話す", "はなす", "говорить", "to speak", WordClass.GODAN, 5),
        DrillWord("待つ", "まつ", "ждать", "to wait", WordClass.GODAN, 5),
        DrillWord("持つ", "もつ", "держать; иметь", "to hold", WordClass.GODAN, 5),
        DrillWord("買う", "かう", "покупать", "to buy", WordClass.GODAN, 5),
        DrillWord("会う", "あう", "встречаться", "to meet", WordClass.GODAN, 5),
        DrillWord("帰る", "かえる", "возвращаться домой", "to return home", WordClass.GODAN, 5),
        DrillWord("走る", "はしる", "бежать", "to run", WordClass.GODAN, 5),
        DrillWord("遊ぶ", "あそぶ", "играть; развлекаться", "to play", WordClass.GODAN, 5),
        DrillWord("呼ぶ", "よぶ", "звать", "to call", WordClass.GODAN, 5),
        DrillWord("死ぬ", "しぬ", "умирать", "to die", WordClass.GODAN, 5),
        DrillWord("紡ぐ", "つむぐ", "прясть; сплетать слова", "to weave", WordClass.GODAN, 1),
        DrillWord("勉強する", "べんきょうする", "учиться", "to study", WordClass.SURU, 5),
        DrillWord("練習する", "れんしゅうする", "тренироваться", "to practice", WordClass.SURU, 5),
        DrillWord("散歩する", "さんぽする", "гулять", "to stroll", WordClass.SURU, 5),
        DrillWord("来る", "くる", "приходить", "to come", WordClass.KURU, 5),
        DrillWord("新しい", "あたらしい", "новый", "new", WordClass.ADJ_I, 5),
        DrillWord("古い", "ふるい", "старый", "old", WordClass.ADJ_I, 5),
        DrillWord("高い", "たかい", "высокий; дорогой", "tall/expensive", WordClass.ADJ_I, 5),
        DrillWord("早い", "はやい", "ранний; быстрый", "early/fast", WordClass.ADJ_I, 5),
        DrillWord("難しい", "むずかしい", "трудный", "difficult", WordClass.ADJ_I, 5),
        DrillWord("いい", "いい", "хороший", "good", WordClass.ADJ_I, 5),
        DrillWord("静か", "しずか", "тихий", "quiet", WordClass.ADJ_NA, 5),
        DrillWord("便利", "べんり", "удобный", "convenient", WordClass.ADJ_NA, 5),
        DrillWord("大切", "たいせつ", "важный; ценный", "important", WordClass.ADJ_NA, 4),
        // N4 & N3 expansion for level-filtered Conjugation Drills
        DrillWord("集める", "あつめる", "собирать", "to collect", WordClass.ICHIDAN, 4),
        DrillWord("決める", "きめる", "решать", "to decide", WordClass.ICHIDAN, 4),
        DrillWord("変える", "かえる", "менять", "to change", WordClass.ICHIDAN, 4),
        DrillWord("選ぶ", "えらぶ", "выбирать", "to choose", WordClass.GODAN, 4),
        DrillWord("運ぶ", "はこぶ", "переносить; везти", "to carry", WordClass.GODAN, 4),
        DrillWord("直す", "なおす", "чинить; исправлять", "to fix", WordClass.GODAN, 4),
        DrillWord("払う", "はらう", "платить", "to pay", WordClass.GODAN, 4),
        DrillWord("届く", "とどく", "доходить; доставляться", "to reach", WordClass.GODAN, 4),
        DrillWord("慣れる", "なれる", "привыкать", "to get used to", WordClass.ICHIDAN, 3),
        DrillWord("信じる", "しんじる", "верить", "to believe", WordClass.ICHIDAN, 3),
        DrillWord("説明する", "せつめいする", "объяснять", "to explain", WordClass.SURU, 4),
        DrillWord("優しい", "やさしい", "добрый; нежный", "kind", WordClass.ADJ_I, 4),
        DrillWord("珍しい", "めずらしい", "редкий; необычный", "rare", WordClass.ADJ_I, 3),
        DrillWord("丁寧", "ていねい", "вежливый; аккуратный", "polite", WordClass.ADJ_NA, 4),
        DrillWord("複雑", "ふくざつ", "сложный; запутанный", "complex", WordClass.ADJ_NA, 3),
    )
}
