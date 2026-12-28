package org.tsumugi.core.nlp

import kotlin.random.Random

/**
 * Kana Mastery Gate («Ворота Каны»): the complete Hiragana + Katakana curriculum that every
 * beginner passes before the N5 course.
 *
 * Content: 92 basic kana with Russian (Polivanov) sounds and Russian mnemonics, 25+25 voiced kana,
 * 33+33 yōon digraphs, sokuon/long-vowel steps with minimal pairs, extended katakana for loanwords,
 * and curated confusable sets (シ/ツ, ソ/ン, ぬ/め, わ/れ/ね, る/ろ, ク/ケ/タ …).
 *
 * The quiz engine is pure Kotlin (no Android deps) so it is fully unit-tested:
 *  - [buildStepQuiz] — per-step session: recognition → reverse/listening → typing (Romaji or kana);
 *  - [buildTrapRound] — boss round built only from confusable sets and minimal pairs;
 *  - [buildExpressTest] — 40-question placement test for learners who already know kana.
 */
object KanaCurriculum {

    enum class Script { HIRAGANA, KATAKANA }

    enum class StepKind { BASIC, DAKUTEN, YOON, SOKUON_LONG, EXTENDED }

    enum class QuestionType {
        /** Kana shown → choose Romaji. */
        RECOGNIZE,
        /** Romaji shown → choose kana. */
        REVERSE_ROMAJI,
        /** Audio played → choose kana. */
        LISTEN,
        /** Kana shown → type Romaji (live IME) or kana. */
        TYPE,
        /** Whole word shown → choose its Romaji reading. */
        WORD_READ,
        /** Audio of one word from a minimal pair → choose which word was spoken. */
        MINIMAL_PAIR,
        /** Confusable-set discrimination (シ/ツ, ぬ/め …). */
        TRAP,
    }

    data class KanaChar(
        val kana: String,
        val romaji: String,
        val ruSound: String,
        val mnemonicRu: String = "",
        val altRomaji: List<String> = emptyList(),
    )

    data class PracticeWord(
        val kana: String,
        val romaji: String,
        val meaningRu: String,
    )

    data class MinimalPair(
        val a: PracticeWord,
        val b: PracticeWord,
        val hintRu: String,
    )

    data class ConfusableSet(
        val chars: List<String>,
        val hintRu: String,
    )

    data class KanaStep(
        val id: String,
        val order: Int,
        val script: Script,
        val kind: StepKind,
        val titleRu: String,
        val subtitleRu: String,
        val chars: List<KanaChar>,
        val words: List<PracticeWord> = emptyList(),
    ) {
        val completionId: String get() = "kana_$id"
    }

    data class KanaQuestion(
        val id: String,
        val type: QuestionType,
        /** Main display text (kana, Romaji or word). Empty for pure listening questions. */
        val prompt: String,
        val instructionRu: String,
        val audioText: String? = null,
        val options: List<String> = emptyList(),
        val correctIndex: Int = -1,
        /** For TYPE: the kana the learner must reproduce. */
        val expectedKana: String = "",
        val acceptedTyped: List<String> = emptyList(),
        val explanationRu: String,
    ) {
        val isTyping: Boolean get() = type == QuestionType.TYPE
    }

    const val EXPRESS_TEST_ID = "kana_gate_express"
    const val STEP_PASS_PERCENT = 80
    const val EXPRESS_PASS_PERCENT = 85
    const val EXPRESS_TEST_SIZE = 40

    // =====================================================================================
    // HIRAGANA
    // =====================================================================================

    private val H_A = listOf(
        KanaChar("あ", "a", "а", "Крестик с большой петлёй — человек с антенной кричит «А-а!»"),
        KanaChar("い", "i", "и", "Две палочки рядом, как две «и»-тростинки на ветру."),
        KanaChar("う", "u", "у", "Чёрточка над изогнутой спиной — ухо, которое слушает «у-у»."),
        KanaChar("え", "e", "э", "Человек делает шаг в сторону и удивлённо говорит «Э?»"),
        KanaChar("お", "o", "о", "Как あ, но с отдельной точкой-мячиком справа: «О! Гол!»"),
    )
    private val H_KA = listOf(
        KanaChar("か", "ka", "ка", "Кинжал с капелькой справа — «Ка-ратэ!»"),
        KanaChar("き", "ki", "ки", "Ключ (key) с двумя бородками."),
        KanaChar("く", "ku", "ку", "Открытый клюв кукушки: «ку-ку»."),
        KanaChar("け", "ke", "кэ", "Палка и кег-бочонок рядом с краном."),
        KanaChar("こ", "ko", "ко", "Две короткие колбаски одна над другой: «ко-ко»."),
    )
    private val H_SA = listOf(
        KanaChar("さ", "sa", "са", "Самурай заносит меч над головой. Нижняя часть разорвана (у ち — сплошная)."),
        KanaChar("し", "shi", "си", "Рыболовный крючок: «си-и» — тише, рыба клюёт!", listOf("si")),
        KanaChar("す", "su", "су", "С ложки капает петля супа."),
        KanaChar("せ", "se", "сэ", "Сэр с пышными усами и тростью."),
        KanaChar("そ", "so", "со", "Зигзаг нитки — «со-шью»."),
    )
    private val H_TA = listOf(
        KanaChar("た", "ta", "та", "Латинские t и a рядом: «та»."),
        KanaChar("ち", "chi", "ти", "Цифра 5 задом наперёд. Сплошная нижняя дуга (у さ — разрыв).", listOf("ti")),
        KanaChar("つ", "tsu", "цу", "Одна большая волна цунами.", listOf("tu")),
        KanaChar("て", "te", "тэ", "Изогнутая теннисная ракетка: «тэ-ннис»."),
        KanaChar("と", "to", "то", "Заноза в пальце ноги (toe)."),
    )
    private val H_NA = listOf(
        KanaChar("な", "na", "на", "Монахиня с крестиком молится на коленях."),
        KanaChar("に", "ni", "ни", "Палка и две черты — колено (knee) и «ни»."),
        KanaChar("ぬ", "nu", "ну", "Лапша (noodle) с петлёй на конце. У め петли нет!"),
        KanaChar("ね", "ne", "нэ", "Кошка (нэко) с хвостом-завитком внизу."),
        KanaChar("の", "no", "но", "Знак запрета: «Но! Нельзя!»"),
    )
    private val H_HA = listOf(
        KanaChar("は", "ha", "ха", "Человек хохочет, держась за живот: «ха-ха». Частица は читается «ва»!"),
        KanaChar("ひ", "hi", "хи", "Широкая улыбка: «хи-хи»."),
        KanaChar("ふ", "fu", "фу", "Гора Фудзи, вокруг которой летят облачка.", listOf("hu")),
        KanaChar("へ", "he", "хэ", "Горка: «хэй, наверх!» Частица へ читается «э». В катакане ヘ выглядит так же."),
        KanaChar("ほ", "ho", "хо", "Как は, но с лишней перекладиной: «хо-хо», Санта смеётся громче."),
    )
    private val H_MA = listOf(
        KanaChar("ま", "ma", "ма", "Мама с двумя нитками бус."),
        KanaChar("み", "mi", "ми", "Похоже на цифру 21: «мне 21»."),
        KanaChar("む", "mu", "му", "Корова с хвостиком мычит: «му-у»."),
        KanaChar("め", "me", "мэ", "Глаз (мэ). Как ぬ, но БЕЗ петли на конце."),
        KanaChar("も", "mo", "мо", "Рыболовный крючок с двумя перекладинами — «ещё рыбы» (мо = «тоже»)."),
    )
    private val H_YARA = listOf(
        KanaChar("や", "ya", "я", "Як с рогами."),
        KanaChar("ゆ", "yu", "ю", "Рыбка, свернувшаяся в воде: «ю-ркая»."),
        KanaChar("よ", "yo", "ё", "Йо-йо на верёвочке."),
        KanaChar("ら", "ra", "ра", "Рэпер в кепке, у которого живот колесом."),
        KanaChar("り", "ri", "ри", "Две тростинки у реки (river)."),
        KanaChar("る", "ru", "ру", "Рулетка с петлёй внизу. У ろ петли нет!"),
        KanaChar("れ", "re", "рэ", "Человек на коленях, нога отставлена: как ね, но без завитка."),
        KanaChar("ろ", "ro", "ро", "Дорога (road) — как る, но БЕЗ петли."),
    )
    private val H_WAN = listOf(
        KanaChar("わ", "wa", "ва", "Ваза: как ね/れ, но с закруглённой стенкой."),
        KanaChar("を", "wo", "о", "Только частица объекта: читается «о».", listOf("o")),
        KanaChar("ん", "n", "н", "Латинская n с хвостиком. Перед б/п/м звучит как «м».", listOf("nn", "n'")),
    )

    private val H_DAKUTEN = listOf(
        KanaChar("が", "ga", "га"), KanaChar("ぎ", "gi", "ги"), KanaChar("ぐ", "gu", "гу"),
        KanaChar("げ", "ge", "гэ"), KanaChar("ご", "go", "го"),
        KanaChar("ざ", "za", "дза"), KanaChar("じ", "ji", "дзи", altRomaji = listOf("zi")), KanaChar("ず", "zu", "дзу"),
        KanaChar("ぜ", "ze", "дзэ"), KanaChar("ぞ", "zo", "дзо"),
        KanaChar("だ", "da", "да"), KanaChar("ぢ", "di", "дзи", "Редкая: звучит как じ.", listOf("ji")),
        KanaChar("づ", "du", "дзу", "Редкая: звучит как ず.", listOf("zu")),
        KanaChar("で", "de", "дэ"), KanaChar("ど", "do", "до"),
        KanaChar("ば", "ba", "ба"), KanaChar("び", "bi", "би"), KanaChar("ぶ", "bu", "бу"),
        KanaChar("べ", "be", "бэ"), KanaChar("ぼ", "bo", "бо"),
        KanaChar("ぱ", "pa", "па"), KanaChar("ぴ", "pi", "пи"), KanaChar("ぷ", "pu", "пу"),
        KanaChar("ぺ", "pe", "пэ"), KanaChar("ぽ", "po", "по"),
    )

    private val H_YOON = listOf(
        KanaChar("きゃ", "kya", "кя"), KanaChar("きゅ", "kyu", "кю"), KanaChar("きょ", "kyo", "кё"),
        KanaChar("しゃ", "sha", "ся", altRomaji = listOf("sya")), KanaChar("しゅ", "shu", "сю", altRomaji = listOf("syu")),
        KanaChar("しょ", "sho", "сё", altRomaji = listOf("syo")),
        KanaChar("ちゃ", "cha", "тя", altRomaji = listOf("tya")), KanaChar("ちゅ", "chu", "тю", altRomaji = listOf("tyu")),
        KanaChar("ちょ", "cho", "тё", altRomaji = listOf("tyo")),
        KanaChar("にゃ", "nya", "ня"), KanaChar("にゅ", "nyu", "ню"), KanaChar("にょ", "nyo", "нё"),
        KanaChar("ひゃ", "hya", "хя"), KanaChar("ひゅ", "hyu", "хю"), KanaChar("ひょ", "hyo", "хё"),
        KanaChar("みゃ", "mya", "мя"), KanaChar("みゅ", "myu", "мю"), KanaChar("みょ", "myo", "мё"),
        KanaChar("りゃ", "rya", "ря"), KanaChar("りゅ", "ryu", "рю"), KanaChar("りょ", "ryo", "рё"),
        KanaChar("ぎゃ", "gya", "гя"), KanaChar("ぎゅ", "gyu", "гю"), KanaChar("ぎょ", "gyo", "гё"),
        KanaChar("じゃ", "ja", "дзя", altRomaji = listOf("zya", "jya")), KanaChar("じゅ", "ju", "дзю", altRomaji = listOf("zyu", "jyu")),
        KanaChar("じょ", "jo", "дзё", altRomaji = listOf("zyo", "jyo")),
        KanaChar("びゃ", "bya", "бя"), KanaChar("びゅ", "byu", "бю"), KanaChar("びょ", "byo", "бё"),
        KanaChar("ぴゃ", "pya", "пя"), KanaChar("ぴゅ", "pyu", "пю"), KanaChar("ぴょ", "pyo", "пё"),
    )

    // =====================================================================================
    // KATAKANA
    // =====================================================================================

    private val K_A = listOf(
        KanaChar("ア", "a", "а", "Топор (Axe) с наклонной ручкой: «А!»"),
        KanaChar("イ", "i", "и", "Человечек-палочка наклонился к столбу."),
        KanaChar("ウ", "u", "у", "Угловатая う с крышечкой."),
        KanaChar("エ", "e", "э", "Двутавровая балка — «Э-лемент конструкции»."),
        KanaChar("オ", "o", "о", "Оперный певец раскинул руки: «О-о-о!»"),
    )
    private val K_KA = listOf(
        KanaChar("カ", "ka", "ка", "Как か, только без капли."),
        KanaChar("キ", "ki", "ки", "Ключ с двумя бородками, как き."),
        KanaChar("ク", "ku", "ку", "Клюв кукушки сверху. У ケ хвост торчит, у タ внутри черта."),
        KanaChar("ケ", "ke", "кэ", "Как け, разложенная на палочки: «К» с хвостом."),
        KanaChar("コ", "ko", "ко", "Угол коробки, открытый влево. У ユ нижняя черта выпирает вправо."),
    )
    private val K_SA = listOf(
        KanaChar("サ", "sa", "са", "Две ручки и сабля поперёк."),
        KanaChar("シ", "shi", "си", "Улыбающийся смайлик: 2 точки СЛЕВА, черта идёт СНИЗУ ВВЕРХ.", listOf("si")),
        KanaChar("ス", "su", "су", "Бегущий человечек с поднятой ногой."),
        KanaChar("セ", "se", "сэ", "Как せ, только угловатая."),
        KanaChar("ソ", "so", "со", "2 черты СВЕРХУ, длинная черта идёт СВЕРХУ ВНИЗ. Не путать с ン!"),
    )
    private val K_TA = listOf(
        KanaChar("タ", "ta", "та", "Как ク, но с чертой внутри — «та»."),
        KanaChar("チ", "chi", "ти", "Чирлидер с поднятыми помпонами.", listOf("ti")),
        KanaChar("ツ", "tsu", "цу", "3 черты СВЕРХУ, хвост падает СВЕРХУ ВНИЗ. У シ — точки слева.", listOf("tu")),
        KanaChar("テ", "te", "тэ", "Телеграфный столб с двумя перекладинами."),
        KanaChar("ト", "to", "то", "Тотемный столб с одной веткой."),
    )
    private val K_NA = listOf(
        KanaChar("ナ", "na", "на", "Нож-крестик с изогнутой рукоятью."),
        KanaChar("ニ", "ni", "ни", "Две черты — как иероглиф 二 «два» (ни)."),
        KanaChar("ヌ", "nu", "ну", "Палочки для лапши с перекладиной. У ス нет косой черты внутри."),
        KanaChar("ネ", "ne", "нэ", "Нэко-кошка стоит с поднятой лапой."),
        KanaChar("ノ", "no", "но", "Одна косая черта: «Но!»"),
    )
    private val K_HA = listOf(
        KanaChar("ハ", "ha", "ха", "Две черты врозь — рот открыт в смехе «ха»."),
        KanaChar("ヒ", "hi", "хи", "Ложка с изогнутой ручкой: «хи-хи»."),
        KanaChar("フ", "fu", "фу", "Как ウ без верха: «фу, крышка слетела».", listOf("hu")),
        KanaChar("ヘ", "he", "хэ", "Та же горка, что и へ."),
        KanaChar("ホ", "ho", "хо", "Крест с двумя ножками: «хо-хо»."),
    )
    private val K_MA = listOf(
        KanaChar("マ", "ma", "ма", "Мама на коленях — маленький треугольник."),
        KanaChar("ミ", "mi", "ми", "Три чёрточки — как в 三 «три» (ми)."),
        KanaChar("ム", "mu", "му", "Морда коровы с ухом: «му»."),
        KanaChar("メ", "me", "мэ", "Крестик-глаз, перечёркнутый."),
        KanaChar("モ", "mo", "мо", "Как も, только без крючка."),
    )
    private val K_YARA = listOf(
        KanaChar("ヤ", "ya", "я", "Як с одним рогом."),
        KanaChar("ユ", "yu", "ю", "Юла на подставке: открыта влево как コ, но нижняя черта выступает вправо."),
        KanaChar("ヨ", "yo", "ё", "Как «Е» наоборот."),
        KanaChar("ラ", "ra", "ра", "Ракета с крышкой."),
        KanaChar("リ", "ri", "ри", "Как り, только прямые палочки."),
        KanaChar("ル", "ru", "ру", "Два корня, правый загнут вверх."),
        KanaChar("レ", "re", "рэ", "Рычаг в форме «L»."),
        KanaChar("ロ", "ro", "ро", "Квадратный рот (иероглиф 口)."),
    )
    private val K_WAN = listOf(
        KanaChar("ワ", "wa", "ва", "Ваза с крышкой. У ウ сверху ещё точка."),
        KanaChar("ヲ", "wo", "о", "Почти не встречается: «о».", listOf("o")),
        KanaChar("ン", "n", "н", "1 точка СЛЕВА, черта идёт СНИЗУ ВВЕРХ (как シ с одной точкой).", listOf("nn", "n'")),
    )

    private val K_DAKUTEN = listOf(
        KanaChar("ガ", "ga", "га"), KanaChar("ギ", "gi", "ги"), KanaChar("グ", "gu", "гу"),
        KanaChar("ゲ", "ge", "гэ"), KanaChar("ゴ", "go", "го"),
        KanaChar("ザ", "za", "дза"), KanaChar("ジ", "ji", "дзи", altRomaji = listOf("zi")), KanaChar("ズ", "zu", "дзу"),
        KanaChar("ゼ", "ze", "дзэ"), KanaChar("ゾ", "zo", "дзо"),
        KanaChar("ダ", "da", "да"), KanaChar("ヂ", "di", "дзи", "Редкая: звучит как ジ.", listOf("ji")),
        KanaChar("ヅ", "du", "дзу", "Редкая: звучит как ズ.", listOf("zu")),
        KanaChar("デ", "de", "дэ"), KanaChar("ド", "do", "до"),
        KanaChar("バ", "ba", "ба"), KanaChar("ビ", "bi", "би"), KanaChar("ブ", "bu", "бу"),
        KanaChar("ベ", "be", "бэ"), KanaChar("ボ", "bo", "бо"),
        KanaChar("パ", "pa", "па"), KanaChar("ピ", "pi", "пи"), KanaChar("プ", "pu", "пу"),
        KanaChar("ペ", "pe", "пэ"), KanaChar("ポ", "po", "по"),
    )

    private val K_YOON: List<KanaChar> = H_YOON.map { h ->
        h.copy(kana = KanaUtils.hiraganaToKatakana(h.kana))
    }

    private val K_EXTENDED = listOf(
        KanaChar("ファ", "fa", "фа"), KanaChar("フィ", "fi", "фи"),
        KanaChar("フェ", "fe", "фэ"), KanaChar("フォ", "fo", "фо"),
        KanaChar("ティ", "ti", "ти (как в «party»)", altRomaji = listOf("thi")),
        KanaChar("ディ", "di", "ди (как в «Disney»)", altRomaji = listOf("dhi")),
        KanaChar("ウィ", "wi", "уи"), KanaChar("ウェ", "we", "уэ"), KanaChar("ウォ", "wo", "уо", altRomaji = listOf("who")),
        KanaChar("シェ", "she", "се / мягкое «ше»", altRomaji = listOf("sye")),
        KanaChar("ジェ", "je", "дзе / «дже»", altRomaji = listOf("jye", "zye")),
        KanaChar("チェ", "che", "те / мягкое «че»", altRomaji = listOf("tye", "cye")),
        KanaChar("ヴ", "vu", "ву (звук «в»)"),
    )

    // =====================================================================================
    // STEPS (31 micro-steps, max 15 chars per step)
    // =====================================================================================

    val hiraganaSteps: List<KanaStep> = listOf(
        KanaStep(
            "h_a", 1, Script.HIRAGANA, StepKind.BASIC,
            "Хирагана · あ い う え お", "5 чистых гласных, они читаются всегда одинаково", H_A,
            listOf(PracticeWord("あい", "ai", "любовь"), PracticeWord("いえ", "ie", "дом"), PracticeWord("うえ", "ue", "верх"), PracticeWord("あお", "ao", "синий")),
        ),
        KanaStep(
            "h_ka", 2, Script.HIRAGANA, StepKind.BASIC,
            "Хирагана · か き く け こ", "Ряд K: согласный + гласная", H_KA,
            listOf(PracticeWord("かお", "kao", "лицо"), PracticeWord("いけ", "ike", "пруд"), PracticeWord("こえ", "koe", "голос"), PracticeWord("あき", "aki", "осень")),
        ),
        KanaStep(
            "h_sa", 3, Script.HIRAGANA, StepKind.BASIC,
            "Хирагана · さ し す せ そ", "Ряд S: し читается «си», без грубого «ш»", H_SA,
            listOf(PracticeWord("すし", "sushi", "суши"), PracticeWord("あさ", "asa", "утро"), PracticeWord("いす", "isu", "стул"), PracticeWord("せかい", "sekai", "мир")),
        ),
        KanaStep(
            "h_ta", 4, Script.HIRAGANA, StepKind.BASIC,
            "Хирагана · た ち つ て と", "Ряд T: ち = «ти», つ = «цу»", H_TA,
            listOf(PracticeWord("たかい", "takai", "высокий"), PracticeWord("くつ", "kutsu", "обувь"), PracticeWord("ちかてつ", "chikatetsu", "метро"), PracticeWord("そと", "soto", "снаружи")),
        ),
        KanaStep(
            "h_na", 5, Script.HIRAGANA, StepKind.BASIC,
            "Хирагана · な に ぬ ね の", "Ряд N и первая ловушка ぬ/め", H_NA,
            listOf(PracticeWord("ねこ", "neko", "кошка"), PracticeWord("いぬ", "inu", "собака"), PracticeWord("なつ", "natsu", "лето"), PracticeWord("にく", "niku", "мясо")),
        ),
        KanaStep(
            "h_ha", 6, Script.HIRAGANA, StepKind.BASIC,
            "Хирагана · は ひ ふ へ ほ", "Ряд H: ふ = мягкое «фу», частицы は/へ = «ва»/«э»", H_HA,
            listOf(PracticeWord("はな", "hana", "цветок; нос"), PracticeWord("ひと", "hito", "человек"), PracticeWord("ふね", "fune", "корабль"), PracticeWord("ほし", "hoshi", "звезда")),
        ),
        KanaStep(
            "h_ma", 7, Script.HIRAGANA, StepKind.BASIC,
            "Хирагана · ま み む め も", "Ряд M", H_MA,
            listOf(PracticeWord("みみ", "mimi", "уши"), PracticeWord("むし", "mushi", "насекомое"), PracticeWord("もも", "momo", "персик"), PracticeWord("あめ", "ame", "дождь")),
        ),
        KanaStep(
            "h_yara", 8, Script.HIRAGANA, StepKind.BASIC,
            "Хирагана · や ゆ よ · ら り る れ ろ", "Ряды Y и R: японское «р» — один лёгкий удар языком", H_YARA,
            listOf(PracticeWord("やま", "yama", "гора"), PracticeWord("ゆき", "yuki", "снег"), PracticeWord("さくら", "sakura", "сакура"), PracticeWord("くるま", "kuruma", "машина"), PracticeWord("よる", "yoru", "ночь")),
        ),
        KanaStep(
            "h_wan", 9, Script.HIRAGANA, StepKind.BASIC,
            "Хирагана · わ を ん", "Последние знаки: частица を и слог ん", H_WAN,
            listOf(PracticeWord("わたし", "watashi", "я"), PracticeWord("にほん", "nihon", "Япония"), PracticeWord("ほん", "hon", "книга"), PracticeWord("みかん", "mikan", "мандарин")),
        ),
        KanaStep(
            "h_dakuten_1", 10, Script.HIRAGANA, StepKind.DAKUTEN,
            "Хирагана · дакутэн 1 (が・ざ・だ)", "K→G, S→Z, T→D: 15 звонких слогов с двумя штрихами ゛", H_DAKUTEN.subList(0, 15),
            listOf(PracticeWord("ごはん", "gohan", "рис; еда"), PracticeWord("かぞく", "kazoku", "семья"), PracticeWord("でんわ", "denwa", "телефон"), PracticeWord("みず", "mizu", "вода")),
        ),
        KanaStep(
            "h_dakuten_2", 11, Script.HIRAGANA, StepKind.DAKUTEN,
            "Хирагана · дакутэн 2 (ば・ぱ)", "H→B (゛) и H→P (゜): 10 звонких и глухих слогов", H_DAKUTEN.subList(15, 25),
            listOf(PracticeWord("ぶどう", "budou", "виноград"), PracticeWord("えんぴつ", "enpitsu", "карандаш"), PracticeWord("かばん", "kaban", "сумка"), PracticeWord("さんぽ", "sanpo", "прогулка")),
        ),
        KanaStep(
            "h_yoon_1", 12, Script.HIRAGANA, StepKind.YOON,
            "Хирагана · ёон 1 (きゃ・しゃ・ちゃ・にゃ)", "Первые 12 мягких слогов с маленькими ゃ ゅ ょ", H_YOON.subList(0, 12),
            listOf(PracticeWord("きょう", "kyou", "сегодня"), PracticeWord("しゃしん", "shashin", "фотография"), PracticeWord("おちゃ", "ocha", "чай"), PracticeWord("ぎゅうにゅう", "gyuunyuu", "молоко")),
        ),
        KanaStep(
            "h_yoon_2", 13, Script.HIRAGANA, StepKind.YOON,
            "Хирагана · ёон 2 (ひゃ・みゃ・りゃ)", "Средние 9 мягких слогов с ゃ ゅ ょ", H_YOON.subList(12, 21),
            listOf(PracticeWord("りょこう", "ryokou", "путешествие"), PracticeWord("ひゃく", "hyaku", "сто"), PracticeWord("りょうり", "ryouri", "готовка; блюдо")),
        ),
        KanaStep(
            "h_yoon_3", 14, Script.HIRAGANA, StepKind.YOON,
            "Хирагана · ёон 3 (ぎゃ・じゃ・びゃ・ぴゃ)", "Звонкие и полузвонкие ёон (12 слогов)", H_YOON.subList(21, 33),
            listOf(PracticeWord("びょういん", "byouin", "больница"), PracticeWord("じゅぎょう", "jugyou", "занятие"), PracticeWord("じしょ", "jisho", "словарь"), PracticeWord("はっぴゃく", "happyaku", "восемьсот")),
        ),
        KanaStep(
            "h_sokuon", 15, Script.HIRAGANA, StepKind.SOKUON_LONG,
            "Хирагана · удвоение っ и долгие гласные", "Длина звука меняет смысл: おばさん «тётя» ≠ おばあさん «бабушка»",
            listOf(KanaChar("っ", "(пауза)", "пауза перед согласной", "Маленькая つ — пауза на одну мору: きって = «кит-тэ».")),
            listOf(
                PracticeWord("きって", "kitte", "почтовая марка"), PracticeWord("ざっし", "zasshi", "журнал"),
                PracticeWord("がっこう", "gakkou", "школа"), PracticeWord("おかあさん", "okaasan", "мама"),
                PracticeWord("おとうさん", "otousan", "папа"), PracticeWord("せんせい", "sensei", "учитель"),
                PracticeWord("おにいさん", "oniisan", "старший брат"), PracticeWord("すうがく", "suugaku", "математика"),
            ),
        ),
    )

    val katakanaSteps: List<KanaStep> = listOf(
        KanaStep("k_a", 16, Script.KATAKANA, StepKind.BASIC, "Катакана · ア イ ウ エ オ", "Угловатая азбука для заимствованных слов и имён", K_A),
        KanaStep(
            "k_ka", 17, Script.KATAKANA, StepKind.BASIC, "Катакана · カ キ ク ケ コ", "Ловушка ク/ケ/タ начинается здесь", K_KA,
            listOf(PracticeWord("ココア", "kokoa", "какао")),
        ),
        KanaStep(
            "k_sa", 18, Script.KATAKANA, StepKind.BASIC, "Катакана · サ シ ス セ ソ", "Главная ловушка: シ (снизу вверх) и ソ (сверху вниз)", K_SA,
            listOf(PracticeWord("アイス", "aisu", "мороженое"), PracticeWord("スイカ", "suika", "арбуз")),
        ),
        KanaStep(
            "k_ta", 19, Script.KATAKANA, StepKind.BASIC, "Катакана · タ チ ツ テ ト", "ツ — 3 черты сверху, хвост сверху вниз", K_TA,
            listOf(PracticeWord("テスト", "tesuto", "тест"), PracticeWord("テキスト", "tekisuto", "учебник")),
        ),
        KanaStep(
            "k_na", 20, Script.KATAKANA, StepKind.BASIC, "Катакана · ナ ニ ヌ ネ ノ", "ヌ отличается от ス косой чертой внутри", K_NA,
            listOf(PracticeWord("テニス", "tenisu", "теннис"), PracticeWord("ネクタイ", "nekutai", "галстук")),
        ),
        KanaStep(
            "k_ha", 21, Script.KATAKANA, StepKind.BASIC, "Катакана · ハ ヒ フ ヘ ホ", "ヘ полностью совпадает с хираганой へ", K_HA,
            listOf(PracticeWord("ハンバーガー", "hanbaagaa", "гамбургер"), PracticeWord("ホスト", "hosuto", "хост")),
        ),
        KanaStep(
            "k_ma", 22, Script.KATAKANA, StepKind.BASIC, "Катакана · マ ミ ム メ モ", "ミ — три черты, как 三", K_MA,
            listOf(PracticeWord("マスク", "masuku", "маска"), PracticeWord("トマト", "tomato", "помидор")),
        ),
        KanaStep(
            "k_yara", 23, Script.KATAKANA, StepKind.BASIC, "Катакана · ヤ ユ ヨ · ラ リ ル レ ロ", "Обе コ и ユ открыты влево, но у ユ нижняя черта выпирает вправо", K_YARA,
            listOf(PracticeWord("カメラ", "kamera", "фотоаппарат"), PracticeWord("ホテル", "hoteru", "отель"), PracticeWord("トイレ", "toire", "туалет")),
        ),
        KanaStep(
            "k_wan", 24, Script.KATAKANA, StepKind.BASIC, "Катакана · ワ ヲ ン", "ン — одна точка слева, черта снизу вверх", K_WAN,
            listOf(PracticeWord("ワイン", "wain", "вино"), PracticeWord("レモン", "remon", "лимон"), PracticeWord("メロン", "meron", "дыня")),
        ),
        KanaStep(
            "k_dakuten_1", 25, Script.KATAKANA, StepKind.DAKUTEN, "Катакана · дакутэн 1 (ガ・ザ・ダ)", "15 звонких слогов катаканы (G/Z/D)", K_DAKUTEN.subList(0, 15),
            listOf(PracticeWord("ドア", "doa", "дверь"), PracticeWord("ガス", "gasu", "газ"), PracticeWord("ラジオ", "rajio", "радио"), PracticeWord("チーズ", "chiizu", "сыр")),
        ),
        KanaStep(
            "k_dakuten_2", 26, Script.KATAKANA, StepKind.DAKUTEN, "Катакана · дакутэн 2 (バ・パ)", "10 слогов рядов B и P", K_DAKUTEN.subList(15, 25),
            listOf(PracticeWord("テレビ", "terebi", "телевизор"), PracticeWord("パン", "pan", "хлеб"), PracticeWord("ピアノ", "piano", "пианино"), PracticeWord("バス", "basu", "автобус")),
        ),
        KanaStep(
            "k_yoon_1", 27, Script.KATAKANA, StepKind.YOON, "Катакана · ёон 1 (キャ・シャ・チャ・ニャ)", "Первые 12 сочетаний с ャ ュ ョ", K_YOON.subList(0, 12),
            listOf(PracticeWord("シャツ", "shatsu", "рубашка"), PracticeWord("チャンス", "chansu", "шанс"), PracticeWord("ニュース", "nyuusu", "новости")),
        ),
        KanaStep(
            "k_yoon_2", 28, Script.KATAKANA, StepKind.YOON, "Катакана · ёон 2 (ヒャ・ミャ・リャ)", "Средние 9 сочетаний с ャ ュ ョ", K_YOON.subList(12, 21),
            listOf(PracticeWord("ミュージカル", "myuujikaru", "мюзикл"), PracticeWord("リュック", "ryukku", "рюкзак")),
        ),
        KanaStep(
            "k_yoon_3", 29, Script.KATAKANA, StepKind.YOON, "Катакана · ёон 3 (ギャ・ジャ・ビャ・ピャ)", "Звонкие сочетания катаканы (12 слогов)", K_YOON.subList(21, 33),
            listOf(PracticeWord("ジャム", "jamu", "джем"), PracticeWord("ジュース", "juusu", "сок"), PracticeWord("ジャケット", "jaketto", "пиджак")),
        ),
        KanaStep(
            "k_long", 30, Script.KATAKANA, StepKind.SOKUON_LONG, "Катакана · долгота ー и удвоение ッ", "В катакане долгий звук обозначается чертой ー, а пауза — маленькой ッ",
            listOf(
                KanaChar("ー", "(долгота)", "удлиняет гласную", "Черта ー удваивает длину гласной: コーヒー = «ко:хи:»."),
                KanaChar("ッ", "(пауза)", "пауза перед согласной", "Маленькая ッ — пауза: ベッド = «бэд-до», コップ = «коп-пу»."),
            ),
            listOf(
                PracticeWord("コーヒー", "koohii", "кофе"), PracticeWord("ケーキ", "keeki", "торт"),
                PracticeWord("スーパー", "suupaa", "супермаркет"), PracticeWord("ノート", "nooto", "тетрадь"),
                PracticeWord("ベッド", "beddo", "кровать"), PracticeWord("コップ", "koppu", "стакан"),
                PracticeWord("カップ", "kappu", "чашка"), PracticeWord("サッカー", "sakkaa", "футбол"),
                PracticeWord("ゲーム", "geemu", "игра"),
            ),
        ),
        KanaStep(
            "k_ext", 31, Script.KATAKANA, StepKind.EXTENDED, "Катакана · расширенные сочетания", "ファ ティ ウィ シェ ジェ チェ ヴ — звуки, которых нет в исконно японских словах", K_EXTENDED,
            listOf(PracticeWord("フォーク", "fooku", "вилка"), PracticeWord("パーティー", "paatii", "вечеринка"), PracticeWord("チェック", "chekku", "проверка"), PracticeWord("ソファ", "sofa", "диван"), PracticeWord("シェイク", "sheiku", "шейк")),
        ),
    )

    val allSteps: List<KanaStep> = hiraganaSteps + katakanaSteps

    fun stepById(id: String): KanaStep? = allSteps.firstOrNull { it.id == id }

    fun basicChars(script: Script): List<KanaChar> =
        allSteps.filter { it.script == script && it.kind == StepKind.BASIC }.flatMap { it.chars }

    /** All quiz-able single characters / digraphs (excludes the pseudo-chars っ ッ ー). */
    val allQuizChars: List<KanaChar> by lazy {
        allSteps.filter { it.kind != StepKind.SOKUON_LONG }.flatMap { it.chars }
    }

    private val charIndex: Map<String, KanaChar> by lazy { allQuizChars.associateBy { it.kana } }

    fun charFor(kana: String): KanaChar? = charIndex[kana]

    // =====================================================================================
    // CONFUSABLES & MINIMAL PAIRS
    // =====================================================================================

    val confusableSets: List<ConfusableSet> = listOf(
        ConfusableSet(listOf("ぬ", "め"), "У ぬ на конце петля, у め — нет."),
        ConfusableSet(listOf("わ", "れ", "ね"), "わ — закруглённая стенка, れ — нога наружу, ね — завиток-хвост."),
        ConfusableSet(listOf("る", "ろ"), "У る внизу петля, у ろ — нет."),
        ConfusableSet(listOf("さ", "ち"), "У さ нижняя часть разорвана, у ち — сплошная дуга."),
        ConfusableSet(listOf("き", "さ"), "У き две горизонтальные черты, у さ — одна."),
        ConfusableSet(listOf("は", "ほ"), "У ほ сверху лишняя горизонтальная черта."),
        ConfusableSet(listOf("い", "り"), "У り правая черта длиннее и уходит вниз."),
        ConfusableSet(listOf("あ", "お"), "У お точка-мячик отдельно справа."),
        ConfusableSet(listOf("シ", "ツ"), "シ: точки СЛЕВА, черта снизу вверх. ツ: точки СВЕРХУ, черта сверху вниз."),
        ConfusableSet(listOf("ソ", "ン"), "ソ: черта сверху вниз. ン: черта снизу вверх."),
        ConfusableSet(listOf("ク", "ケ", "タ"), "ク — просто клюв, ケ — хвост торчит вбок, タ — черта внутри."),
        ConfusableSet(listOf("ウ", "ワ", "フ"), "ウ — точка сверху, ワ — без точки, フ — без левой стенки."),
        ConfusableSet(listOf("コ", "ユ"), "Обе открыты влево, но у ユ длинная нижняя черта выпирает вправо."),
        ConfusableSet(listOf("ス", "ヌ"), "У ヌ есть короткая косая черта внутри."),
        ConfusableSet(listOf("チ", "テ"), "У チ верхняя черта наклонена, а вертикаль проходит насквозь."),
        ConfusableSet(listOf("ア", "マ"), "У ア вертикальная ножка, у マ — маленький треугольник."),
        ConfusableSet(listOf("ル", "レ"), "ル — две черты, レ — одна черта-рычаг."),
        ConfusableSet(listOf("ノ", "ソ"), "У ソ есть короткая черта слева."),
    )

    val minimalPairs: List<MinimalPair> = listOf(
        MinimalPair(PracticeWord("おばさん", "obasan", "тётя"), PracticeWord("おばあさん", "obaasan", "бабушка"), "Долгое «а:» в おばあさん."),
        MinimalPair(PracticeWord("おじさん", "ojisan", "дядя"), PracticeWord("おじいさん", "ojiisan", "дедушка"), "Долгое «и:» в おじいさん."),
        MinimalPair(PracticeWord("きて", "kite", "приходи"), PracticeWord("きって", "kitte", "марка"), "Пауза っ перед «тэ»."),
        MinimalPair(PracticeWord("さか", "saka", "склон"), PracticeWord("さっか", "sakka", "писатель"), "Пауза っ перед «ка»."),
        MinimalPair(PracticeWord("ゆき", "yuki", "снег"), PracticeWord("ゆうき", "yuuki", "смелость"), "Долгое «ю:» в ゆうき."),
        MinimalPair(PracticeWord("いえ", "ie", "дом"), PracticeWord("いいえ", "iie", "нет"), "Долгое «и:» в いいえ."),
        MinimalPair(PracticeWord("びょういん", "byouin", "больница"), PracticeWord("びよういん", "biyouin", "салон красоты"), "びょう — 2 моры («бё:», слитно), びよう — 3 моры («би-ё:», раздельно)."),
        MinimalPair(PracticeWord("ビル", "biru", "здание"), PracticeWord("ビール", "biiru", "пиво"), "Долгое «и:» обозначено чертой ー."),
        MinimalPair(PracticeWord("コプ", "kopu", "копу (без удвоения)"), PracticeWord("コップ", "koppu", "стакан"), "Маленькая ッ создаёт чёткую паузу перед «пу»: «коп-пу»."),
        MinimalPair(PracticeWord("ベド", "bedo", "бэдо (без удвоения)"), PracticeWord("ベッド", "beddo", "кровать"), "Маленькая ッ удваивает «д»: «бэд-до»."),
        MinimalPair(PracticeWord("カット", "katto", "стрижка / вырез"), PracticeWord("カート", "kaato", "тележка / карт"), "Пауза ッ (кат-то) vs долгая гласная ー (ка:то)."),
        MinimalPair(PracticeWord("カップ", "kappu", "чашка"), PracticeWord("カープ", "kaapu", "карп"), "Пауза ッ (кап-пу) vs долгая гласная ー (ка:пу)."),
    )

    // =====================================================================================
    // QUIZ ENGINE
    // =====================================================================================

    private fun labelFor(ch: KanaChar): String = ch.romaji

    /**
     * Picks distractors for [target], preferring curated confusables, then same-step chars, then the
     * same script. Never returns a char whose label (Romaji) equals the target's (e.g. じ vs ぢ).
     */
    private fun pickDistractors(
        target: KanaChar,
        pool: List<KanaChar>,
        count: Int,
        rng: Random,
    ): List<KanaChar> {
        val targetLabel = labelFor(target)
        val confusables = confusableSets
            .filter { target.kana in it.chars }
            .flatMap { it.chars }
            .filter { it != target.kana }
            .mapNotNull { charFor(it) }
        val script = scriptOf(target.kana)
        val sameScriptAll = allQuizChars.filter { scriptOf(it.kana) == script && it.kana.length == target.kana.length }
        val chosen = LinkedHashMap<String, KanaChar>()
        val usedLabels = mutableSetOf(targetLabel)
        fun tryAdd(c: KanaChar) {
            if (chosen.size >= count) return
            if (c.kana == target.kana) return
            if (labelFor(c) in usedLabels) return
            chosen[c.kana] = c
            usedLabels += labelFor(c)
        }
        confusables.shuffled(rng).forEach(::tryAdd)
        pool.shuffled(rng).forEach(::tryAdd)
        sameScriptAll.shuffled(rng).forEach(::tryAdd)
        allQuizChars.shuffled(rng).forEach(::tryAdd)
        return chosen.values.toList()
    }

    private fun scriptOf(kana: String): Script =
        if (kana.any { KanaUtils.isKatakana(it) && it != 'ー' }) Script.KATAKANA else Script.HIRAGANA

    private fun <T> withShuffledCorrect(correct: T, distractors: List<T>, rng: Random): Pair<List<T>, Int> {
        val all = (distractors + correct).shuffled(rng)
        return all to all.indexOf(correct)
    }

    private fun recognizeQuestion(ch: KanaChar, pool: List<KanaChar>, rng: Random, idPrefix: String): KanaQuestion {
        val distractors = pickDistractors(ch, pool, 3, rng)
        val (opts, idx) = withShuffledCorrect(labelFor(ch), distractors.map(::labelFor), rng)
        return KanaQuestion(
            id = "$idPrefix:rec:${ch.kana}",
            type = QuestionType.RECOGNIZE,
            prompt = ch.kana,
            instructionRu = "Как читается этот знак?",
            audioText = ch.kana,
            options = opts,
            correctIndex = idx,
            explanationRu = buildExplanation(ch),
        )
    }

    private fun reverseQuestion(ch: KanaChar, pool: List<KanaChar>, rng: Random, idPrefix: String): KanaQuestion {
        val distractors = pickDistractors(ch, pool, 3, rng)
        val (opts, idx) = withShuffledCorrect(ch.kana, distractors.map { it.kana }, rng)
        return KanaQuestion(
            id = "$idPrefix:rev:${ch.kana}",
            type = QuestionType.REVERSE_ROMAJI,
            prompt = ch.romaji,
            instructionRu = "Найди знак для слога «${ch.ruSound}»",
            audioText = ch.kana,
            options = opts,
            correctIndex = idx,
            explanationRu = buildExplanation(ch),
        )
    }

    private fun listenQuestion(ch: KanaChar, pool: List<KanaChar>, rng: Random, idPrefix: String): KanaQuestion {
        val distractors = pickDistractors(ch, pool, 3, rng)
        val (opts, idx) = withShuffledCorrect(ch.kana, distractors.map { it.kana }, rng)
        return KanaQuestion(
            id = "$idPrefix:lis:${ch.kana}",
            type = QuestionType.LISTEN,
            prompt = "",
            instructionRu = "Прослушай и выбери знак",
            audioText = ch.kana,
            options = opts,
            correctIndex = idx,
            explanationRu = buildExplanation(ch),
        )
    }

    private fun typeQuestion(ch: KanaChar, idPrefix: String): KanaQuestion = KanaQuestion(
        id = "$idPrefix:typ:${ch.kana}",
        type = QuestionType.TYPE,
        prompt = ch.kana,
        instructionRu = "Напечатай чтение латиницей (или каной)",
        audioText = ch.kana,
        expectedKana = ch.kana,
        acceptedTyped = (listOf(ch.romaji) + ch.altRomaji).map { it.lowercase() },
        explanationRu = buildExplanation(ch),
    )

    private fun wordReadQuestion(word: PracticeWord, pool: List<PracticeWord>, rng: Random, idPrefix: String): KanaQuestion {
        val distractors = pool.filter { it.romaji != word.romaji }.shuffled(rng).take(3).map { it.romaji }
        val (opts, idx) = withShuffledCorrect(word.romaji, distractors, rng)
        return KanaQuestion(
            id = "$idPrefix:word:${word.kana}",
            type = QuestionType.WORD_READ,
            prompt = word.kana,
            instructionRu = "Прочитай слово",
            audioText = word.kana,
            options = opts,
            correctIndex = idx,
            explanationRu = "${word.kana} = ${word.romaji} — «${word.meaningRu}».",
        )
    }

    private fun wordTypeQuestion(word: PracticeWord, idPrefix: String): KanaQuestion = KanaQuestion(
        id = "$idPrefix:wtyp:${word.kana}",
        type = QuestionType.TYPE,
        prompt = word.kana,
        instructionRu = "Напечатай слово латиницей (или каной)",
        audioText = word.kana,
        expectedKana = word.kana,
        acceptedTyped = listOf(word.romaji.lowercase()),
        explanationRu = "${word.kana} = ${word.romaji} — «${word.meaningRu}».",
    )

    private fun minimalPairQuestion(pair: MinimalPair, rng: Random, idPrefix: String): KanaQuestion {
        val spoken = if (rng.nextBoolean()) pair.a else pair.b
        val opts = listOf("${pair.a.kana} · ${pair.a.meaningRu}", "${pair.b.kana} · ${pair.b.meaningRu}")
        return KanaQuestion(
            id = "$idPrefix:pair:${pair.a.kana}:${spoken.kana}",
            type = QuestionType.MINIMAL_PAIR,
            prompt = "",
            instructionRu = "Какое слово прозвучало?",
            audioText = spoken.kana,
            options = opts,
            correctIndex = if (spoken == pair.a) 0 else 1,
            explanationRu = "Прозвучало ${spoken.kana} (${spoken.romaji}) — «${spoken.meaningRu}». ${pair.hintRu}",
        )
    }

    private fun trapQuestion(set: ConfusableSet, rng: Random, idPrefix: String): KanaQuestion? {
        val members = set.chars.mapNotNull { charFor(it) }.distinctBy { labelFor(it) }
        if (members.size < 2) return null
        val target = members.random(rng)
        return if (rng.nextBoolean()) {
            val (opts, idx) = withShuffledCorrect(target.kana, members.filter { it != target }.map { it.kana }, rng)
            KanaQuestion(
                id = "$idPrefix:trap:${set.chars.joinToString("")}:${target.kana}:rev",
                type = QuestionType.TRAP,
                prompt = target.romaji,
                instructionRu = "Ловушка! Какой из похожих знаков читается «${target.ruSound}»?",
                audioText = target.kana,
                options = opts,
                correctIndex = idx,
                explanationRu = "${target.kana} = ${target.romaji}. ${set.hintRu}",
            )
        } else {
            val (opts, idx) = withShuffledCorrect(labelFor(target), members.filter { it != target }.map(::labelFor), rng)
            KanaQuestion(
                id = "$idPrefix:trap:${set.chars.joinToString("")}:${target.kana}:rec",
                type = QuestionType.TRAP,
                prompt = target.kana,
                instructionRu = "Ловушка! Как читается этот знак?",
                audioText = target.kana,
                options = opts,
                correctIndex = idx,
                explanationRu = "${target.kana} = ${target.romaji}. ${set.hintRu}",
            )
        }
    }

    private fun buildExplanation(ch: KanaChar): String = buildString {
        append("${ch.kana} = ${ch.romaji} («${ch.ruSound}»)")
        if (ch.mnemonicRu.isNotBlank()) append(". ${ch.mnemonicRu}")
    }

    /**
     * Builds a per-step session (≤ [maxQuestions]): recognition first, then reverse/listening
     * mixed, then typing. Sokuon/long-vowel steps are built from words and minimal pairs.
     */
    fun buildStepQuiz(step: KanaStep, rng: Random, maxQuestions: Int = 18): List<KanaQuestion> {
        val prefix = step.id
        if (step.kind == StepKind.SOKUON_LONG) {
            val pairs = minimalPairs.filter { scriptOf(it.a.kana) == step.script }
            val reads = step.words.shuffled(rng).map { wordReadQuestion(it, step.words, rng, prefix) }
            val pairQs = pairs.shuffled(rng).map { minimalPairQuestion(it, rng, prefix) }
            val typing = step.words.shuffled(rng).take(3).map { wordTypeQuestion(it, prefix) }
            return (reads.take(6) + pairQs.take(6) + typing).take(maxQuestions)
        }

        val chars = step.chars
        val perType = when {
            chars.size <= 5 -> chars.size
            chars.size <= 8 -> 6
            else -> 6
        }
        val recognize = chars.shuffled(rng).take(perType).map { recognizeQuestion(it, chars, rng, prefix) }
        val middle = chars.shuffled(rng).take(perType).mapIndexed { i, ch ->
            if (i % 2 == 0) listenQuestion(ch, chars, rng, prefix) else reverseQuestion(ch, chars, rng, prefix)
        }
        val typing = chars.shuffled(rng).take(minOf(perType, 5)).map { typeQuestion(it, prefix) }
        val wordQs = if (step.words.size >= 2) {
            step.words.shuffled(rng).take(2).map { wordReadQuestion(it, step.words, rng, prefix) }
        } else {
            emptyList()
        }
        return (recognize + middle + typing + wordQs).take(maxQuestions)
    }

    /** Boss round for a script (or both if null): confusable sets + minimal pairs. */
    fun buildTrapRound(script: Script?, rng: Random, size: Int = 16): List<KanaQuestion> {
        val sets = confusableSets.filter { set ->
            script == null || set.chars.all { scriptOf(it) == script }
        }
        val pairs = minimalPairs.filter { script == null || scriptOf(it.a.kana) == script }
        val questions = mutableListOf<KanaQuestion>()
        var round = 0
        while (questions.size < size && round < 6) {
            sets.shuffled(rng).forEach { set ->
                if (questions.size < size) trapQuestion(set, rng, "trap$round")?.let { q ->
                    if (questions.none { it.id == q.id }) questions += q
                }
            }
            pairs.shuffled(rng).take(2).forEach { p ->
                if (questions.size < size) {
                    val q = minimalPairQuestion(p, rng, "trap$round")
                    if (questions.none { it.id == q.id }) questions += q
                }
            }
            round++
        }
        return questions.shuffled(rng).take(size)
    }

    /**
     * 40-question placement test: hiragana & katakana basics, voiced kana, yōon, typing,
     * confusables and minimal pairs. ≥ [EXPRESS_PASS_PERCENT]% opens the gate immediately.
     */
    fun buildExpressTest(rng: Random, size: Int = EXPRESS_TEST_SIZE): List<KanaQuestion> {
        val hBasic = basicChars(Script.HIRAGANA)
        val kBasic = basicChars(Script.KATAKANA)
        val voiced = H_DAKUTEN + K_DAKUTEN
        val yoon = H_YOON + K_YOON
        val qs = mutableListOf<KanaQuestion>()
        hBasic.shuffled(rng).take(6).forEach { qs += recognizeQuestion(it, hBasic, rng, "exp") }
        hBasic.shuffled(rng).take(4).forEach { qs += listenQuestion(it, hBasic, rng, "exp") }
        kBasic.shuffled(rng).take(6).forEach { qs += recognizeQuestion(it, kBasic, rng, "exp") }
        kBasic.shuffled(rng).take(4).forEach { qs += reverseQuestion(it, kBasic, rng, "exp") }
        voiced.shuffled(rng).take(4).forEach { qs += recognizeQuestion(it, voiced, rng, "exp") }
        yoon.shuffled(rng).take(4).forEach { qs += recognizeQuestion(it, yoon, rng, "exp") }
        (hBasic + kBasic).shuffled(rng).take(4).forEach { qs += typeQuestion(it, "exp") }
        buildTrapRound(null, rng, size = 8).forEach { qs += it }
        return qs.distinctBy { it.id }.take(size)
    }

    // =====================================================================================
    // GRADING & PROGRESS
    // =====================================================================================

    private val vowelByKana: Map<Char, Char> by lazy {
        val m = HashMap<Char, Char>()
        val vowels = mapOf('a' to 'あ', 'i' to 'い', 'u' to 'う', 'e' to 'え', 'o' to 'お')
        allQuizChars.forEach { ch ->
            val hira = KanaUtils.katakanaToHiragana(ch.kana)
            val v = ch.romaji.lastOrNull()?.let { vowels[it] } ?: return@forEach
            hira.lastOrNull()?.let { last -> m.putIfAbsent(last, v) }
        }
        m['ゃ'] = 'あ'; m['ゅ'] = 'う'; m['ょ'] = 'お'
        m['ぁ'] = 'あ'; m['ぃ'] = 'い'; m['ぅ'] = 'う'; m['ぇ'] = 'え'; m['ぉ'] = 'お'
        m
    }

    /** Katakana → hiragana, with the long-vowel mark ー expanded to the preceding vowel (コーヒー → こおひい). */
    fun normalizeKana(text: String): String {
        val hira = KanaUtils.katakanaToHiragana(text.trim())
        val sb = StringBuilder(hira.length)
        for (c in hira) {
            if (c == 'ー' && sb.isNotEmpty()) {
                sb.append(vowelByKana[sb.last()] ?: 'ー')
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    fun isTypedAnswerCorrect(question: KanaQuestion, typed: String): Boolean {
        val t = typed.trim().lowercase()
        if (t.isEmpty()) return false
        if (t in question.acceptedTyped) return true
        val expected = normalizeKana(question.expectedKana)
        if (normalizeKana(t) == expected) return true
        val converted = KanaUtils.romajiToHiraganaOrNull(t) ?: return false
        return normalizeKana(converted) == expected
    }

    fun expandLegacyCompletedIds(completedIds: Set<String>): Set<String> {
        if ("kana_h_dakuten" !in completedIds && "kana_h_yoon" !in completedIds &&
            "kana_k_dakuten" !in completedIds && "kana_k_yoon" !in completedIds
        ) return completedIds
        val out = completedIds.toMutableSet()
        if ("kana_h_dakuten" in out) out += listOf("kana_h_dakuten_1", "kana_h_dakuten_2")
        if ("kana_h_yoon" in out) out += listOf("kana_h_yoon_1", "kana_h_yoon_2", "kana_h_yoon_3")
        if ("kana_k_dakuten" in out) out += listOf("kana_k_dakuten_1", "kana_k_dakuten_2")
        if ("kana_k_yoon" in out) out += listOf("kana_k_yoon_1", "kana_k_yoon_2", "kana_k_yoon_3")
        return out
    }

    fun isGatePassed(completedIds: Set<String>): Boolean {
        val normalized = expandLegacyCompletedIds(completedIds)
        return EXPRESS_TEST_ID in normalized || allSteps.all { it.completionId in normalized }
    }

    fun completedStepCount(completedIds: Set<String>): Int {
        val normalized = expandLegacyCompletedIds(completedIds)
        return allSteps.count { it.completionId in normalized }
    }

    fun nextStep(completedIds: Set<String>): KanaStep? {
        val normalized = expandLegacyCompletedIds(completedIds)
        return allSteps.firstOrNull { it.completionId !in normalized }
    }
}
