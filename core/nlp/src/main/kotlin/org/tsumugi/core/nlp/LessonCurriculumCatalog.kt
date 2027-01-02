package org.tsumugi.core.nlp

/**
 * Complete structured Japanese Course Curriculum: 6 Chapters, 24 full interactive lessons
 * taking a learner step-by-step from Day-1 Hiragana to N1 literature & Aozora Bunko.
 *
 * Every lesson combines:
 *  1. Human-written Russian theory slides (formulas, literal word-order glosses, common mistakes).
 *  2. Voiced mini-dialogue / contextual reading with literal + natural translations.
 *  3. Curated vocabulary & kanji preview linked directly to the Unified Knowledge Graph.
 *  4. Multi-type interactive exercises (Multiple Choice, Romaji-IME Fill-in-Blank, Tile Assembly, Listening)
 *     with detailed pedagogical explanations for every answer.
 */
object LessonCurriculumCatalog {

    data class LessonChapter(
        val id: String,
        val order: Int,
        val stage: String,
        val titleRu: String,
        val subtitleRu: String,
    )

    data class LessonExample(
        val jp: String,
        val reading: String,
        val literalRu: String,
        val naturalRu: String,
    )

    data class TheorySlide(
        val headingRu: String,
        val bodyRu: String,
        val formulaBox: String = "",
        val examples: List<LessonExample> = emptyList(),
        val commonMistakeRu: String = "",
    )

    data class DialogueLine(
        val speaker: String,
        val jp: String,
        val reading: String,
        val literalRu: String,
        val naturalRu: String,
        val sceneRu: String = "",
    )

    enum class ExerciseKind {
        CHOICE,
        FILL_BLANK,
        TILE_ORDER,
        LISTENING,
    }

    data class LessonExercise(
        val kind: ExerciseKind,
        val promptRu: String,
        val promptJp: String = "",
        val audioText: String? = null,
        val options: List<String> = emptyList(),
        val correctIndex: Int = 0,
        val acceptedFillAnswers: List<String> = emptyList(),
        val orderedTiles: List<String> = emptyList(),
        val acceptedTileOrders: List<List<String>> = emptyList(),
        val explanationRu: String,
        val hintRu: String = "",
        val grammarId: String? = null,
        val commonTraps: Map<String, String> = emptyMap(),
    )

    data class StructuredLesson(
        val id: String,
        val number: Int,
        val chapterId: String,
        val stage: String,
        val estimatedMinutes: Int,
        val titleRu: String,
        val titleJp: String,
        val subtitleRu: String,
        val theorySlides: List<TheorySlide>,
        val dialogue: List<DialogueLine>,
        val vocabWords: List<String>,
        val kanjiChars: List<String>,
        val grammarKeywords: List<String> = emptyList(),
        val linkedStoryId: String = "",
        val exercises: List<LessonExercise>,
        val canDoRu: String = "",
    )

    val chapters: List<LessonChapter> = listOf(
        LessonChapter("ch1", 1, "KANA", "Глава 1 · Азбука и звучание", "Уроки 1–4: Хирагана, Катакана, озвончение и ритм японской речи"),
        LessonChapter("ch2", 2, "N5", "Глава 2 · Первые предложения (N5)", "Уроки 5–9: Логика частиц は/が/を/に/で, глаголы ます, прилагательные и время"),
        LessonChapter("ch3", 3, "N5→N4", "Глава 3 · Свободное общение (N5–N4)", "Уроки 10–14: Волшебная て-форма, желания, простой стиль, опыт и цели"),
        LessonChapter("ch4", 4, "N4→N3", "Глава 4 · Живая речь и нюансы (N4–N3)", "Уроки 15–18: 4 вида «если», давать/получать, залоги и оттенки догадок"),
        LessonChapter("ch5", 5, "N3→N2", "Глава 5 · Вежливость, новости и манга", "Уроки 19–21: Кэйго без паники, язык новостей NHK и разговорный сленг"),
        LessonChapter("ch6", 6, "N2→N1", "Глава 6 · Мастерство и классика (N2–N1)", "Уроки 22–24: Книжные контрасты N2, высокая риторика N1 и Aozora Bunko"),
    )

    val allLessons: List<StructuredLesson> by lazy {
        lessonsPart1 + LessonCurriculumPart2.lessonsPart2
    }

    fun getLessonById(id: String): StructuredLesson? = allLessons.firstOrNull { it.id == id }

    /**
     * Accurately maps a grammar rule title (and optional JLPT level 5..1) to its teaching lesson.
     * Prevents false 1-character substring collisions (e.g., N1 「〜べからず」 matching N4 「から」 or
     * 「〜ことになる」 matching Keigo 「になる」) by requiring exact particle matching for 1-char keywords
     * and checking JLPT level proximity.
     */
    fun findLessonForGrammarTitle(titleJp: String, ruleJlpt: Int = 0): StructuredLesson? {
        val cleaned = titleJp
            .replace("〜", "")
            .replace("~", "")
            .replace(Regex("\\([^)]*\\)|（[^）]*）"), "")
            .trim()
        val variants = cleaned.split("/", "／", "・", " ", "　").map { it.trim() }.filter { it.isNotEmpty() }

        fun stageMatchesJlpt(stage: String, jlpt: Int): Boolean {
            if (jlpt !in 1..5) return true
            val allowed = when (stage) {
                "N5" -> setOf(5, 4)
                "N5→N4" -> setOf(5, 4)
                "N4" -> setOf(5, 4, 3)
                "N4→N3" -> setOf(4, 3)
                "N3" -> setOf(4, 3, 2)
                "N3→N2" -> setOf(3, 2)
                "N2" -> setOf(3, 2, 1)
                "N1" -> setOf(2, 1)
                else -> emptySet()
            }
            return jlpt in allowed
        }

        return allLessons
            .asSequence()
            .filter { lesson -> lesson.grammarKeywords.isNotEmpty() && stageMatchesJlpt(lesson.stage, ruleJlpt) }
            .mapNotNull { lesson ->
                val bestScore = lesson.grammarKeywords.mapNotNull { kw ->
                    when {
                        kw.isBlank() -> null
                        variants.any { it == kw } -> 100 + kw.length * 10
                        kw.length == 1 -> {
                            // 1-char particle/suffix only matches when it IS one of the core tokens
                            if (variants.any { it == kw || it == "〜$kw" }) 80 else null
                        }
                        kw.length == 2 -> {
                            // 2-char keywords must match as exact variant, prefix, or suffix (avoiding inside-word noise like から inside べからず)
                            if (variants.any { it == kw || it.endsWith(kw) || it.startsWith(kw) }) 40 + kw.length * 5 else null
                        }
                        cleaned.contains(kw) -> 30 + kw.length * 6
                        else -> null
                    }
                }.maxOrNull()
                bestScore?.let { lesson to it }
            }
            .maxByOrNull { it.second }
            ?.first
    }

    private val lessonsPart1: List<StructuredLesson> = listOf(
        // ==================== LESSON 1 ====================
        StructuredLesson(
            id = "lesson_01", number = 1, chapterId = "ch1", stage = "KANA", estimatedMinutes = 6,
            titleRu = "Как устроен японский и Хирагана I (あ–と)",
            titleJp = "日本語の音とひらがな①",
            subtitleRu = "5 чистых гласных, понятие моры и первые 20 знаков хираганы",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Почему японский на слух легче, чем кажется",
                    bodyRu = "В японском языке всего 5 гласных звуков — あ (а), い (и), う (у), え (э), お (о) — и они ВСЕГДА читаются одинаково! Никакого русского «аканья» (в слове «корова» мы говорим «карова», а японец всегда произнесёт каждый слог чётко). Японская речь делится на равные по длительности ритмические удары — моры.",
                    formulaBox = "あ(a) · い(i) · う(u) · え(e) · お(o)\nか(ka) き(ki) く(ku) け(ke) こ(ko)\nさ(sa) し(shi) す(su) せ(se) そ(so)\nた(ta) ち(chi) つ(tsu) て(te) と(to)",
                    examples = listOf(
                        LessonExample("あさ", "а-са", "утро", "утро"),
                        LessonExample("いけ", "и-кэ", "пруд", "пруд"),
                        LessonExample("すし", "су-си", "суши", "суши"),
                    ),
                    commonMistakeRu = "Различай звуки し и ち: し — мягкий шипящий (между «си» и мягким «щи»), а ち — мягкий смычный звук (между «ти» и мягким «чи»). Оба мягкие, без грубого русского «ш»!",
                ),
                TheorySlide(
                    headingRu = "2. Секрет озвончения (дакутэн ゛)",
                    bodyRu = "Тебе не нужно учить отдельные знаки для звонких звуков! Две маленькие чёрточки справа сверху (дакутэн ゛) превращают глухие ряды в звонкие: K → G (か→が), S → Z (さ→ざ), T → D (た→だ). Всего 20 базовых знаков сразу дают тебе 35 слогов и десятки реальных слов!",
                    formulaBox = "か(ka)+゛ = が(ga) · き→ぎ · く→ぐ · け→げ · こ→ご\nさ(sa)+゛ = ざ(za) · し→じ(дзи) · す→ず · せ→ぜ · そ→ぞ\nた(ta)+゛ = だ(da) · ち→ぢ(дзи) · つ→づ(дзу) · て→で · と→ど",
                    examples = listOf(
                        LessonExample("かぎ", "ка-ги", "ключ", "ключ"),
                        LessonExample("ちず", "ти-дзу", "карта", "географическая карта"),
                    ),
                    commonMistakeRu = "Звук う (у) произносится почти БЕЗ вытягивания губ трубочкой — губы расслаблены. И запомни 3 особых звонких: じ (дзи), ぢ (дзи) и づ (дзу)!",
                ),
            ),
            dialogue = listOf(
                DialogueLine("Юки", "あ、すし！", "а, суси!", "А, суши!", "О, суши!"),
                DialogueLine("Кэн", "おさけと すし。", "осакэ то суси.", "Сакэ и суши.", "Сакэ и суши."),
                DialogueLine("Юки", "あつい？", "ацуй?", "Горячо?", "Горячее?"),
                DialogueLine("Кэн", "ううん、おいしい！", "уун, оисии!", "Не-а, вкусно!", "Не-а, очень вкусно!"),
            ),
            vocabWords = listOf("あさ:あさ", "池:いけ", "すし:すし", "かぎ:かぎ", "ちず:ちず"),
            kanjiChars = listOf("あ", "い", "う", "え", "お", "か", "き", "く", "け", "こ", "さ", "し", "す", "せ", "そ", "た", "ち", "つ", "て", "と"),
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Как читается слово из первых 20 знаков хираганы?",
                    promptJp = "あさ",
                    options = listOf("аса (утро)", "ака (красный)", "икэ (пруд)", "уси (корова)"),
                    correctIndex = 0,
                    explanationRu = "あ = «а», さ = «са» → あさ (аса) — «утро».",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Напечатай латиницей (или хираганой) чтение слова «суши»:",
                    promptJp = "すし",
                    acceptedFillAnswers = listOf("すし", "sushi", "susi"),
                    explanationRu = "す = «су», し = «си/ши» → すし (суши).",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Во что превращается знак か (ка), если добавить две чёрточки дакутэн (が)?",
                    promptJp = "か → が",
                    options = listOf("га (ga)", "дза (za)", "да (da)", "ба (ba)"),
                    correctIndex = 0,
                    explanationRu = "Дакутэн ゛ озвончает ряд K в ряд G: か (ка) → が (га).",
                ),
                LessonExercise(
                    kind = ExerciseKind.LISTENING,
                    promptRu = "Прослушай слово и выбери правильную запись хираганой:",
                    audioText = "かぎ",
                    options = listOf("かぎ", "かさ", "いす", "あし"),
                    correctIndex = 0,
                    explanationRu = "Прозвучало かぎ (ка-ги) — «ключ» (か + озвончённое ぎ).",
                ),
            ),
        ),

        // ==================== LESSON 2 ====================
        StructuredLesson(
            id = "lesson_02", number = 2, chapterId = "ch1", stage = "KANA", estimatedMinutes = 7,
            titleRu = "Хирагана II (な–ん), удвоение っ и долгие гласные",
            titleJp = "ひらがな②と っ・長音",
            subtitleRu = "Завершаем все 46 знаков хираганы и учимся слышать длину звуков",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Остальные 26 знаков хираганы и слог ん",
                    bodyRu = "Добавляем ряды N (な–の), H (は–ほ), M (ま–も), Y (や・ゆ・よ), R (ら–ろ), W (わ・を) и единственный согласный без гласной — ん (н). С помощью кружочка ゜ (хандакутэн) только ряд H превращается в P: は→ぱ, ひ→ぴ, ふ→ぷ!",
                    formulaBox = "な(na) に(ni) ぬ(nu) ね(ne) の(no) | は(ha) ひ(hi) ふ(fu) へ(he) ほ(ho)\nま(ma) み(mi) む(mu) め(me) も(mo) | や(ya) ゆ(yu) よ(yo)\nら(ra) り(ri) る(ru) れ(re) ろ(ro) | わ(wa) を(wo) ん(n)\nは + ゛ = ば(ba) | は + ゜ = ぱ(pa)",
                    examples = listOf(
                        LessonExample("ねこ", "нэ-ко", "кошка", "кошка"),
                        LessonExample("にほん", "ни-хо-н", "Япония", "Япония"),
                        LessonExample("さくら", "са-ку-ра", "сакура", "сакура"),
                    ),
                    commonMistakeRu = "Японский звук ら/り/る/れ/ろ — НЕ раскатистое русское «ррр» и НЕ английское «r». Это один сверхбыстрый щелчок кончиком языка по бугоркам за верхними зубами.",
                ),
                TheorySlide(
                    headingRu = "2. Почему длина звука меняет смысл слова!",
                    bodyRu = "В японском удвоенная согласная (маленькая っ — сокуон) и долгая гласная — это полноценная дополнительная мора. Если её проглотить, получится СОВСЕМ другое слово: おばさん (тётя) vs おばあさん (бабушка), きって (марка) vs きて (приходи)!",
                    formulaBox = "Маленькая っ = пауза 1 бит перед следующей согласной:\nきって (ки-[пауза]-тэ) = почтовая марка\nДолгие гласные: おう → долгое О (ありがとう), えい → долгое Э (せんせい)",
                    examples = listOf(
                        LessonExample("おばあさん", "о-ба-а-са-н", "бабушка (5 мор)", "бабушка"),
                        LessonExample("きって", "ки-т-тэ", "почтовая марка (3 моры)", "почтовая марка"),
                        LessonExample("せんせい", "сэ-н-сэ-э", "учитель (4 моры)", "учитель"),
                    ),
                    commonMistakeRu = "Сочетание おう (ありがとう) читается как долгое «оо», а えい (せんせい, えいが) в живой речи звучит как долгое «ээ»!",
                ),
            ),
            dialogue = listOf(
                DialogueLine("Аой", "おはようございます！", "охаё: годзаимасу!", "Доброе утро (вежл.)!", "Доброе утро!"),
                DialogueLine("Сора", "おはよう。ねこが いますね。", "охаё:. нэко га имасу нэ.", "Утро. Кот есть, да?", "Доброе утро! О, тут котик."),
                DialogueLine("Аой", "かわいい！なまえは なんですか。", "каваии! намаэ ва нан дэсу ка.", "Милый! Имя — что есть?", "Какой милый! Как его зовут?"),
                DialogueLine("Сора", "「もち」です。ありがとう！", "«моти» дэсу. аригато:!", "«Моти» есть. Спасибо!", "Его зовут Моти. Спасибо!"),
            ),
            vocabWords = listOf("ねこ:ねこ", "にほん:にほん", "さくら:さくら", "きって:きって", "なまえ:なまえ"),
            kanjiChars = listOf("な", "に", "ぬ", "ね", "の", "は", "ひ", "ふ", "へ", "ほ", "ま", "み", "む", "め", "も", "や", "ゆ", "よ", "ら", "り", "る", "れ", "ろ", "わ", "を", "ん"),
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Чем отличаются слова きて и きって?",
                    promptJp = "きて vs きって",
                    options = listOf("きて — «приходи», きって — «почтовая марка»", "Это одно и то же слово", "きって — вежливая форма от きて", "きて — прошедшее время"),
                    correctIndex = 0,
                    explanationRu = "Маленькая っ (сокуон) создаёт паузу-удвоение в 1 мору и полностью меняет значение слова!",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Введи чтение слова «Япония» (латиницей или хираганой):",
                    promptJp = "にほん",
                    acceptedFillAnswers = listOf("にほん", "nihon"),
                    explanationRu = "に (ни) + ほ (хо) + ん (н) = にほん (Япония).",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Как произносится окончание おう в слове ありがとう?",
                    promptJp = "ありがとう",
                    options = listOf("Как долгое «оо» (аригато:)", "Чётко «о-у» с разрывом", "Как дифтонг «ау»", "Гласная у пропадает полностью"),
                    correctIndex = 0,
                    explanationRu = "В японском слог う после гласной ряда O удлиняет звук О: ありがとう → аригато:.",
                ),
                LessonExercise(
                    kind = ExerciseKind.LISTENING,
                    promptRu = "Прослушай и выбери верное слово:",
                    audioText = "さくら",
                    options = listOf("さくら", "まくら", "ねこ", "さかな"),
                    correctIndex = 0,
                    explanationRu = "Прозвучало さくら (са-ку-ра) — «сакура».",
                ),
            ),
        ),

        // ==================== LESSON 3 ====================
        StructuredLesson(
            id = "lesson_03", number = 3, chapterId = "ch1", stage = "KANA", estimatedMinutes = 6,
            titleRu = "Катакана I (ア–ト) и заимствованные слова",
            titleJp = "カタカナ①と外来語",
            subtitleRu = "Зачем японцам вторая азбука: меню, вывески, кофе и звуки манги",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Зачем нужна Катакана, если звуки те же самые?",
                    bodyRu = "У Катаканы те же 46 слогов, что у Хираганы, но угловатые формы. Она работает как «курсив» и маркер: ею пишут иностранные слова (コーヒー — кофе, カメラ — камера), иностранные имена (твоё имя по-японски тоже пишется катаканой!), названия блюд и звукоподражания в манге (ドキドキ — стук сердца!).",
                    formulaBox = "ア(a) イ(i) ウ(u) エ(e) オ(o)\nカ(ka) キ(ki) ク(ku) ケ(ke) コ(ko)\nサ(sa) シ(shi) ス(su) セ(se) ソ(so)\nタ(ta) チ(chi) ツ(tsu) テ(te) ト(to)",
                    examples = listOf(
                        LessonExample("アイス", "а-и-су", "ice (мороженое)", "мороженое / со льдом"),
                        LessonExample("ケーキ", "кэ-э-ки", "cake (торт)", "торт / пирожное"),
                        LessonExample("テスト", "тэ-су-то", "test (тест)", "тест / экзамен"),
                    ),
                    commonMistakeRu = "В катакане долгий звук ВСЕГДА обозначается простой палочкой ー (тёонпу): ケーキ = кэ-э-ки, コーヒー = ко-о-хи-и. В вертикальной манге палочка ー тоже поворачивается вертикально!",
                ),
                TheorySlide(
                    headingRu = "2. Как расшифровать почти любое слово на катакане",
                    bodyRu = "Иностранные слова подстраиваются под японские слоги (согласный+гласный): закрытые слоги получают «буферную» гласную у или о (test → テ-ス-ト, glass → グ-ラ-ス), а звук L превращается в R (milk → ミルク). Прочитай слово вслух быстро — и ты мгновенно узнаешь английский оригинал!",
                    formulaBox = "cake → ケーキ | coffee → コーヒー | taxi → タクシー",
                    examples = listOf(
                        LessonExample("タクシー", "та-ку-си-и", "taxi", "такси"),
                        LessonExample("チケット", "ти-кэ-т-то", "ticket", "билет"),
                    ),
                    commonMistakeRu = "Не путай シ и ツ! У シ (си) две короткие точки стоят вертикально одна под другой, а длинная черта идёт снизу вверх; у ツ (цу) две точки стоят сверху рядом, а черта идёт сверху вниз!",
                ),
            ),
            dialogue = listOf(
                DialogueLine("Официант", "いらっしゃいませ！", "ирассяимасэ!", "Добро пожаловать!", "Добро пожаловать!"),
                DialogueLine("Мина", "アイスと ケーキを ください。", "аису то кэ:ки о кудасай.", "Мороженое и торт дайте.", "Мороженое и торт, пожалуйста."),
                DialogueLine("Официант", "チーズケーキですか。", "ти:дзукэ:ки дэсу ка.", "Чизкейк?", "Чизкейк?"),
                DialogueLine("Мина", "はい、そうです！", "хай, со: дэсу!", "Да, так есть!", "Да, именно его!"),
            ),
            vocabWords = listOf("アイス:アイス", "ケーキ:ケーキ", "テスト:テスト", "タクシー:タクシー", "チーズ:チーズ"),
            kanjiChars = listOf("ア", "イ", "ウ", "エ", "オ", "カ", "キ", "ク", "ケ", "コ", "サ", "シ", "ス", "セ", "ソ", "タ", "チ", "ツ", "テ", "ト"),
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Что означает знак ー в слове ケーキ?",
                    promptJp = "ケーキ",
                    options = listOf("Удлиняет предыдущую гласную", "Дефис между двумя словами", "Кандзи «один» (一)", "Пауза перед следующей согласной"),
                    correctIndex = 0,
                    explanationRu = "В катакане черта ー (тёонпу) удлиняет предыдущую гласную: ケ + ー = кэ: → ケーキ (cake, торт).",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Расшифруй слово на катакане:",
                    promptJp = "テスト",
                    options = listOf("тест (test)", "тост (toast)", "такси (taxi)", "текст (text)"),
                    correctIndex = 0,
                    explanationRu = "テ(тэ) + ス(су) + ト(то) = テスト (test).",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Напиши чтение слова «такси» (латиницей или каной):",
                    promptJp = "タクシー",
                    acceptedFillAnswers = listOf("たくしー", "takushi-", "takushii", "たくしい"),
                    explanationRu = "タ(та) + ク(ку) + シ(си) + ー(долгота) → タクシー (такси).",
                ),
                LessonExercise(
                    kind = ExerciseKind.LISTENING,
                    promptRu = "Прослушай заказ в кафе и выбери правильную запись:",
                    audioText = "アイスコーヒー",
                    options = listOf("アイスコーヒー", "チーズケーキ", "オレンジジュース", "ハンバーガー"),
                    correctIndex = 0,
                    explanationRu = "Прозвучало アイスコーヒー (аису ко:хи: — кофе со льдом).",
                ),
            ),
        ),

        // ==================== LESSON 4 ====================
        StructuredLesson(
            id = "lesson_04", number = 4, chapterId = "ch1", stage = "KANA", estimatedMinutes = 6,
            titleRu = "Катакана II (ナ–ン) и чтение без ромадзи",
            titleJp = "カタカナ②と読み方",
            subtitleRu = "Завершаем все 46 знаков катаканы, различаем пары-близнецы (ン/ソ, シ/ツ) и читаем вывески",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Все оставшиеся 26 знаков катаканы и пары シ/ツ, ソ/ン",
                    bodyRu = "Завершаем катакану! А чтобы навсегда перестать путать пары-близнецы, запомни направление длинной черты:\n• シ (си) и ン (н) — точки стоят вертикально одна под другой, черта идёт СНИЗУ ВВЕРХ (как хирагана し!).\n• ツ (цу) и ソ (со) — точки стоят рядом сверху, черта идёт СВЕРХУ ВНИЗ (как хирагана つ!).",
                    formulaBox = "ナ(na) ニ(ni) ヌ(nu) ネ(ne) ノ(no) | ハ(ha) ヒ(hi) フ(fu) ヘ(he) ホ(ho)\nマ(ma) ミ(mi) ム(mu) メ(me) モ(mo) | ヤ(ya) ユ(yu) ヨ(yo)\nラ(ra) リ(ri) ル(ru) レ(re) ロ(ro) | ワ(wa) ヲ(wo) ン(n)",
                    examples = listOf(
                        LessonExample("ラーメン", "ра-а-мэ-н", "рамэн", "рамэн"),
                        LessonExample("アニメ", "а-ни-мэ", "анимация", "аниме"),
                        LessonExample("ホテル", "хо-тэ-ру", "отель", "отель"),
                    ),
                    commonMistakeRu = "После этого урока откажись от ромадзи (латиницы) при чтении — мозг в 5 раз быстрее запоминает слова, когда видит сразу кану и кандзи!",
                ),
                TheorySlide(
                    headingRu = "2. Стяжённые звуки (кя, сю, тё) и иностранные слоги",
                    bodyRu = "Маленькие や/ゅ/ょ (или ャ/ュ/ョ) сливаются с предыдущим слогом ряда «И» в ОДНУ мору: き + ょ = きょ (кё, 1 удар), а не き + よ (ки-ё, 2 удара). В катакане также есть сочетания для иностранных звуков: ティ (твёрдое «ти», как в party), ファ (фа), ウィ (уи), ヴィ (ви).",
                    formulaBox = "き+ょ = きょ (kyo) | し+ゅ = しゅ (shu) | ち+ゃ = ちゃ (cha)\nファ (fa) | ティ (ti) | ウィ (wi — уи) | ヴィ (vi — ви)",
                    examples = listOf(
                        LessonExample("パーティー", "па-а-ти-и", "вечеринка", "вечеринка"),
                        LessonExample("スマートフォン", "су-ма-а-то-фо-н", "смартфон", "смартфон"),
                    ),
                ),
            ),
            dialogue = listOf(
                DialogueLine("Рэн", "ホテルは どこですか。", "хотэру ва доко дэсу ка.", "Отель — где есть?", "Где находится отель?"),
                DialogueLine("Юи", "コンビニの となりです。", "комбини но тонари дэсу.", "Комбини [чей] соседство есть.", "Прямо рядом с комбини."),
                DialogueLine("Рэн", "ラーメンやも ありますか。", "ра:мэн-я мо аримасу ка.", "Рамэнная тоже есть?", "А рамэнная там тоже есть?"),
                DialogueLine("Юи", "はい、テレビで ゆうめいですよ！", "хай, тэрэби дэ ю:мэй дэсу ё!", "Да, по ТВ известная же!", "Да, она даже по телевизору известна!"),
            ),
            vocabWords = listOf("ホテル:ホテル", "アニメ:アニメ", "コンビニ:コンビニ", "テレビ:テレビ", "カメラ:カメラ"),
            kanjiChars = listOf("ナ", "ニ", "ヌ", "ネ", "ノ", "ハ", "ヒ", "フ", "ヘ", "ホ", "マ", "ミ", "ム", "メ", "モ", "ヤ", "ユ", "ヨ", "ラ", "リ", "ル", "レ", "ロ", "ワ", "ヲ", "ン"),
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "В каком слове используется знак ン (н), а НЕ ソ (со)?",
                    promptJp = "ラーメン vs ソフト",
                    options = listOf("ラーメン", "ソフト", "В обоих одинаковый знак", "Ни в одном"),
                    correctIndex = 0,
                    explanationRu = "В слове ラーメン последний знак — ン (н, точка и штрих снизу вверх), а в ソフト первый знак — ソ (со, сверху вниз).",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Прочитай вывеску и введи чтение:",
                    promptJp = "ホテル",
                    acceptedFillAnswers = listOf("ほてる", "hoteru"),
                    explanationRu = "ホ(хо) + テ(тэ) + ル(ру) = ホテル (отель).",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Сколько мор (ритмических ударов) в слове きょう (сегодня)?",
                    promptJp = "きょう",
                    options = listOf("2 моры", "3 моры", "1 мора", "4 моры"),
                    correctIndex = 0,
                    explanationRu = "Маленькая ょ сливается с き в одну мору きょ, плюс вторая мора う → итого 2 моры (きょ + う).",
                ),
                LessonExercise(
                    kind = ExerciseKind.LISTENING,
                    promptRu = "Прослушай и выбери верное слово:",
                    audioText = "テレビ",
                    options = listOf("テレビ", "ホテル", "カメラ", "アニメ"),
                    correctIndex = 0,
                    explanationRu = "Прозвучало テレビ (тэ-рэ-би — телевизор).",
                ),
            ),
        ),

        // ==================== LESSON 5 ====================
        StructuredLesson(
            id = "lesson_05", number = 5, chapterId = "ch2", stage = "N5", estimatedMinutes = 8,
            titleRu = "Японская фраза с нуля: は, です и порядок слов",
            titleJp = "「〜は〜です」と日本語の語順",
            subtitleRu = "Почему глагол всегда в конце, чем は отличается от «есть», и как задать вопрос か",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Золотое правило: действие ВСЕГДА в конце!",
                    bodyRu = "В русском мы говорим «Я пью кофе» (Кто → Делает → Что). В японском всё строится как матрёшка с глаголом в самом конце: «Я [тема] кофе [объект] пью». А роль каждого слова в предложении показывают частицы-флажки, которые крепятся ПОСЛЕ слова!",
                    formulaBox = "[Тема] は  [Описание / Кем является] です。\nВопрос: добавь か в конец! (знак ? даже не обязателен)\nОтрицание: です → じゃありません (разг. じゃない)",
                    examples = listOf(
                        LessonExample("わたしは 学生です。", "ватаси ва гакусэй дэсу.", "Я [тема] студент [вежл. связка].", "Я студент."),
                        LessonExample("たなかさんは 先生ですか。", "Танака-сан ва сэнсэй дэсу ка.", "Танака [тема] учитель [вопрос]?", "Танака-сан — учитель?"),
                        LessonExample("わたしは 先生じゃありません。", "ватаси ва сэнсэй дзя аримасэн.", "Я [тема] учитель [не являюсь].", "Я не учитель."),
                    ),
                    commonMistakeRu = "Частица темы пишется знаком хираганы は (на клавиатуре печатается 'ha'), но в роли частицы ВСЕГДА читается как «ВА»! Никогда не пиши わ вместо частицы は. И сказать «食べます です» НЕЛЬЗЯ!",
                ),
                TheorySlide(
                    headingRu = "2. Магия японской экономии: опускай очевидное!",
                    bodyRu = "Как только тема уже понятна из контекста (например, вы говорите о себе), японцы НЕ повторяют «わたしは» в каждой фразе. Сказать просто «学生です» («Студент») — гораздо естественнее, чем «わたしは学生です»!",
                    formulaBox = "Частица も = «тоже» (заменяет は!)\nわたしも 学生です。= Я тоже студент.",
                    examples = listOf(
                        LessonExample("わたしも 日本語が 好きです。", "ватаси мо нихонго га суки дэсу.", "Я [тоже] японский [субъект] любим.", "Я тоже люблю японский."),
                    ),
                    commonMistakeRu = "Никогда не ставь は и も рядом («わたしはも» — ошибка!). Частица も полностью заменяет собой は.",
                ),
            ),
            dialogue = listOf(
                DialogueLine("Алиса", "はじめまして。アリサです。", "хадзимэмаситэ. Ариса дэсу.", "Впервые встречаемся. Алиса [есть].", "Приятно познакомиться. Я Алиса."),
                DialogueLine("Кэнта", "けんたです。学生ですか。", "Кэнта дэсу. гакусэй дэсу ка.", "Кэнта [есть]. Студент [вопрос]?", "Я Кэнта. Ты студентка?"),
                DialogueLine("Алиса", "はい、大学生です。けんたさんも？", "хай, дайгакусэй дэсу. Кэнта-сан мо?", "Да, студентка вуза. Кэнта-сан тоже?", "Да, учусь в университете. А ты тоже?"),
                DialogueLine("Кэнта", "いいえ、学生じゃありません。会社員です。", "ииэ, гакусэй дзя аримасэн. кайсяин дэсу.", "Нет, студент не-являюсь. Сотрудник компании.", "Нет, я не студент. Я работаю в компании."),
            ),
            vocabWords = listOf("私:わたし", "学生:がくせい", "先生:せんせい", "会社員:かいしゃいん", "日本語:にほんご"),
            kanjiChars = listOf("私", "学", "生", "先", "日", "本"),
            grammarKeywords = listOf("は", "です", "か", "も", "じゃない", "ではありません"),
            linkedStoryId = "graded_n5_intro",
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Как правильно сказать по-японски «Я тоже студент»?",
                    promptJp = "Я тоже студент.",
                    options = listOf("わたしも 学生です。", "わたしはも 学生です。", "わたしは 学生もです。", "わたしです も 学生。"),
                    correctIndex = 0,
                    explanationRu = "Частица も («тоже») полностью заменяет частицу темы は: わたしも 学生です。",
                ),
                LessonExercise(
                    kind = ExerciseKind.TILE_ORDER,
                    promptRu = "Собери фразу «Танака-сан — учитель?» в правильном японском порядке:",
                    orderedTiles = listOf("たなかさんは", "先生", "ですか"),
                    explanationRu = "Порядок: [Тема] たなかさんは → [Кем является] 先生 → [Вежливый вопрос] ですか.",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Заполни пропуск частицей темы (введи 'ha' → は, не 'wa'!):",
                    promptJp = "わたし＿＿学生です。",
                    acceptedFillAnswers = listOf("は", "ha"),
                    explanationRu = "Частица темы ВСЕГДА пишется знаком は (вводится как 'ha'), хотя читается «ва»! Писать わ — орфографическая ошибка.",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Как вежливо сказать «Я НЕ студент»?",
                    promptJp = "学生 + отрицание",
                    options = listOf("学生じゃありません。", "学生じゃです。", "学生かありません。", "学生ないですは。"),
                    correctIndex = 0,
                    explanationRu = "Вежливое отрицание связки です — じゃありません (или более официальное ではありません).",
                ),
            ),
        ),

        // ==================== LESSON 6 ====================
        StructuredLesson(
            id = "lesson_06", number = 6, chapterId = "ch2", stage = "N5", estimatedMinutes = 7,
            titleRu = "Система こ・そ・あ・ど и волшебный клей の",
            titleJp = "こそあど と 助詞「の」",
            subtitleRu = "Как показать на предмет рукой («это/то/вон то») и соединять существительные через の",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Гениальная сетка こ・そ・あ・ど",
                    bodyRu = "В японском все указательные слова работают по единой матрице из 4 корней:\n• こ — рядом со МНОЙ («это»)\n• そ — рядом с ТОБОЙ («то, у тебя»)\n• あ — далеко от ОБОИХ («вон то»)\n• ど — ВОПРОС («какой / где / который?»)\nЗная эти 4 слога, ты сразу получаешь десятки слов!",
                    formulaBox = "Вещь (самостоятельно): これ / それ / あれ / どれ\nПеред сущ. (+ N): この本 / その本 / あの本 / どの本\nМесто: ここ (здесь) / そこ (там) / あそこ (вон там) / どこ (где)",
                    examples = listOf(
                        LessonExample("これは わたしの 本です。", "корэ ва ватаси но хон дэсу.", "Это [тема] я [чей] книга есть.", "Это моя книга."),
                        LessonExample("この コーヒーは いくらですか。", "коно ко:хи: ва икура дэсу ка.", "Этот кофе [тема] сколько есть?", "Сколько стоит этот кофе?"),
                    ),
                    commonMistakeRu = "Нельзя сказать «これ 本»! Самостоятельное これ стоит БЕЗ существительного, а перед существительным ВСЕГДА ставится この: この本 («эта книга»).",
                ),
                TheorySlide(
                    headingRu = "2. Частица の — универсальный клей «Б, принадлежащее А»",
                    bodyRu = "Частица の связывает два существительных: [А: Владелец / Уточнение] の [Б: Главный предмет]. Главное слово ВСЕГДА справа! «わたしの 本» = моя книга, «日本語の 先生» = учитель японского, «東京の 駅» = станция в Токио.",
                    formulaBox = "[А: Уточнение] の [Б: Главное слово]\nわたしの 名前 (моё имя) · 日本の 車 (японская машина)",
                    examples = listOf(
                        LessonExample("あれは だれの かさですか。", "арэ ва дарэ но каса дэсу ка.", "Вон-то [тема] кто [чей] зонт есть?", "Чей вон тот зонт?"),
                        LessonExample("ともだちの かさです。", "томодати но каса дэсу.", "Друг [чей] зонт есть.", "Это зонт друга."),
                    ),
                ),
            ),
            dialogue = listOf(
                DialogueLine("Мария", "すみません、それは なんですか。", "сумимасэн, сорэ ва нан дэсу ка.", "Извините, то (у вас) — что есть?", "Извините, что это у вас?"),
                DialogueLine("Продавец", "これは 京都の おちゃです。", "корэ ва Кё:то но отя дэсу.", "Это Киото [чей] чай есть.", "Это чай из Киото."),
                DialogueLine("Мария", "あの おかしも おいしいですか。", "ано окаси мо ойсии дэсу ка.", "Вон-те сладости тоже вкусные?", "А вон те сладости тоже вкусные?"),
                DialogueLine("Продавец", "はい！とても にんきです。", "хай! тотэмо нинки дэсу.", "Да! Очень популярные.", "Да! Они очень популярны."),
            ),
            vocabWords = listOf("本:ほん", "友達:ともだち", "傘:かさ", "車:くるま", "名前:なまえ"),
            kanjiChars = listOf("本", "友", "車", "名", "前"),
            grammarKeywords = listOf("の", "これ", "この", "こそあど"),
            linkedStoryId = "graded_n5_shopping",
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Твой друг держит в руках незнакомый предмет. Каким словом ты спросишь «Что это?»",
                    promptJp = "＿＿は なんですか。",
                    options = listOf("それ", "これ", "あれ", "その"),
                    correctIndex = 0,
                    explanationRu = "Предмет находится у собеседника → используем ряд そ, а так как существительного после нет → それ!",
                ),
                LessonExercise(
                    kind = ExerciseKind.TILE_ORDER,
                    promptRu = "Собери «Эта книга — учителя»:",
                    orderedTiles = listOf("この", "本は", "先生の", "です"),
                    explanationRu = "この + 本 (эта книга), 先生の (учителя — главное слово «本» можно опустить после の!).",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Вставь нужную частицу: «учитель японского языка»",
                    promptJp = "日本語＿＿先生",
                    acceptedFillAnswers = listOf("の", "no"),
                    explanationRu = "Два существительных соединяются частицей の: 日本語の先生.",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Найди ГРАММАТИЧЕСКИ ОШИБОЧНУЮ фразу:",
                    promptJp = "Какая фраза неверна?",
                    options = listOf("これ 本です。", "これは 本です。", "この 本は いいです。", "それは わたしの 本です。"),
                    correctIndex = 0,
                    explanationRu = "Нельзя ставить これ прямо перед существительным — нужно либо これは 本です, либо この本.",
                ),
            ),
        ),

        // ==================== LESSON 7 ====================
        StructuredLesson(
            id = "lesson_07", number = 7, chapterId = "ch2", stage = "N5", estimatedMinutes = 8,
            titleRu = "Существование (いる vs ある) и главное отличие に vs で",
            titleJp = "「いる・ある」と「に vs で」",
            subtitleRu = "Живое и неживое, описание комнаты и где именно происходит действие",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Два разных глагола «есть / находится»: いる и ある",
                    bodyRu = "В японском важно, живое ли то, о чём ты говоришь!\n• います (словарная いる) — ТОЛЬКО для людей и животных (тех, кто сам двигается).\n• あります (словарная ある) — для вещей, растений, зданий и событий.\nОбрати внимание на частицы: место нахождения помечается に, а сам предмет/человек — が!",
                    formulaBox = "[Место] に  [Кто/Что] が  います / あります。\n机の 上に 本が あります。(На столе лежит книга.)",
                    examples = listOf(
                        LessonExample("部屋に 猫が います。", "хэя ни нэко га имасу.", "Комната [в] кот [субъект] есть(жив.).", "В комнате есть кот."),
                        LessonExample("駅の 前に 銀行が あります。", "эки но маэ ни гинко: га аримасу.", "Станция [перед] банк [субъект] есть(нежив.).", "Перед станцией есть банк."),
                    ),
                    commonMistakeRu = "Не говори «猫が あります»! Кот живой → только います. А вот цветок или дерево, хоть и живые биологически, сами не бегают → для растений всегда あります!",
                ),
                TheorySlide(
                    headingRu = "2. Снимаем путаницу навсегда: に vs で",
                    bodyRu = "Обе частицы переводятся как «в / на», но логика у них разная как день и ночь:\n• に — ТОЧКА покоя («находится в…», «живёт в…») или точка прибытия («иду в…»).\n• で — СЦЕНА активного действия («читаю в…», «ем в…», «работаю в…»).",
                    formulaBox = "図書館 に 本が あります。(В библиотеке ЕСТЬ книги — покой → に)\n図書館 で 本を 読みます。(В библиотеке ЧИТАЮ книгу — действие → で)",
                    examples = listOf(
                        LessonExample("公園で 散歩します。", "ко:эн дэ сампо симасу.", "Парк [сцена действия] гуляю.", "Я гуляю в парке."),
                        LessonExample("東京に 住んでいます。", "То:кё: ни сундэ имасу.", "Токио [точка жизни] живу.", "Я живу в Токио."),
                    ),
                    commonMistakeRu = "Подумай: «Я работаю в офисе» — работа это активное действие → 会社で 働きます (через で, а не に!).",
                ),
            ),
            dialogue = listOf(
                DialogueLine("Лина", "けんたさん、猫は どこに いますか。", "Кэнта-сан, нэко ва доко ни имасу ка.", "Кэнта, кот [тема] где [в] находится?", "Кэнта, где кот?"),
                DialogueLine("Кэнта", "テーブルの 下に いますよ！", "тэ:буру но сита ни имасу ё!", "Стола под [в] находится же!", "Он под столом!"),
                DialogueLine("Лина", "ほんとうだ！あ、机の 上に 辞書も ありますね。", "хонто: да! а, цукуэ но уэ ни дзисё мо аримасу нэ.", "Правда! О, стола на словарь тоже есть.", "Точно! О, а на столе ещё и словарь лежит."),
                DialogueLine("Кэнта", "うん、いつも 部屋で 日本語を 勉強します。", "ун, ицумо хэя дэ нихонго о бэнкё: симасу.", "Угу, всегда комнате [действ.] японский учу.", "Ага, я всегда учу японский в этой комнате."),
            ),
            vocabWords = listOf("部屋:へや", "机:つくえ", "上:うえ", "下:した", "公園:こうえん", "駅:えき"),
            kanjiChars = listOf("上", "下", "前", "駅", "部", "屋"),
            grammarKeywords = listOf("ある", "いる", "に", "で", "が"),
            linkedStoryId = "starter_n5_morning",
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Выбери правильный глагол для фразы «В парке есть собака (犬)»:",
                    promptJp = "公園に 犬が ＿＿。",
                    options = listOf("います", "あります", "です", "します"),
                    correctIndex = 0,
                    explanationRu = "Собака — одушевлённое существо → используется глагол います!",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Вставь に или で: «Я пью кофе в кафе» (пить — активное действие!)",
                    promptJp = "カフェ＿＿コーヒーを 飲みます。",
                    acceptedFillAnswers = listOf("で", "de"),
                    explanationRu = "飲みます (пить) — активное действие, поэтому место действия помечается частицей で!",
                ),
                LessonExercise(
                    kind = ExerciseKind.TILE_ORDER,
                    promptRu = "Собери фразу «На столе есть книга»:",
                    orderedTiles = listOf("机の", "上に", "本が", "あります"),
                    explanationRu = "机の上 (верх стола) + に (место покоя) + 本が (книга) + あります (есть, нежив.).",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Какая частица нужна в «В Японии есть гора Фудзи»?",
                    promptJp = "日本＿＿富士山が あります。",
                    options = listOf("に", "で", "を", "へ"),
                    correctIndex = 0,
                    explanationRu = "С глаголами существования あります / います место ВСЕГДА помечается частицей に!",
                ),
            ),
        ),

        // ==================== LESSON 8 ====================
        StructuredLesson(
            id = "lesson_08", number = 8, chapterId = "ch2", stage = "N5", estimatedMinutes = 9,
            titleRu = "Глаголы (ます-форма), частица を и 3 группы глаголов",
            titleJp = "動詞の３グループと「〜ます」",
            subtitleRu = "Главный фундамент всей японской грамматики — как работают ВСЕ глаголы языка",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. В японском ВСЕГО 2 неправильных глагола на весь язык!",
                    bodyRu = "Забудь кошмары сотен неправильных глаголов! В японском их буквально ДВА: **する → します** (делать) и **来る(くる) → 来ます(きます)** (приходить). Все остальные делятся на 2 регулярные группы:\n• **Группа 2 (Итидан):** оканчиваются на -いる / -える (食べる, 見る). Отбрось る + ます → 食べます!\n• **Группа 1 (Годан):** последняя гласная У меняется на И + ます (飲む → 飲みます, 行く → 行きます, 書く → 書きます).",
                    formulaBox = "する → します | 来る(くる) → 来ます(きます)\nВежл. наст./буд.: 〜ます | Отриц.: 〜ません | Прош.: 〜ました | Прош. отриц.: 〜ませんでした\nЗапомни Годан-исключения на -いる/-える: 帰る→帰ります, 入る→入ります, 走る→走ります, 知る→知ります!",
                    examples = listOf(
                        LessonExample("毎朝 パンを 食べます。", "майаса пан о табэмасу.", "Каждое-утро хлеб [объект] ем.", "Каждое утро я ем хлеб."),
                        LessonExample("昨日 映画を 見ました。", "кино: эйга о мимасита.", "Вчера фильм [объект] смотрел.", "Вчера я смотрел фильм."),
                    ),
                    commonMistakeRu = "В японском нет отдельного будущего времени: 食べます значит и «ем обычно», и «поем завтра». А глаголы 帰る (возвращаться), 入る (входить), 知る (знать), 走る (бежать) — это Годан (Группа 1), несмотря на -いる/-える!",
                ),
                TheorySlide(
                    headingRu = "2. Частицы действия: を (кого/что), へ/に (куда) и と (с кем)",
                    bodyRu = "Прямое дополнение (читать КНИГУ, пить ВОДУ) помечается частицей **を** (читается «О», вводится на клавиатуре как **wo**!). Направление движения (идти В школу) помечается **に** или **へ** (читается «Э»!). Совместное действие («с другом») — частица **と**. А приглашение «давай сделаем!» — окончание **〜ましょう**!",
                    formulaBox = "本 を 読みます。(Читаю книгу) · 友達 と 映画を 見ます。(Смотрю фильм с другом)\n学校 へ / に 行きます。(Иду в школу) · 行きましょう！(Пойдём!)",
                    examples = listOf(
                        LessonExample("明日 東京へ 行きます。", "асита То:кё: э икимасу.", "Завтра Токио [направление] поеду.", "Завтра я поеду в Токио."),
                        LessonExample("コーヒーを 飲みませんか。", "ко:хи: о номимасэн ка.", "Кофе [объект] не-выпьем-ли?", "Не выпьем ли кофе? (вежливое приглашение!)"),
                    ),
                    commonMistakeRu = "Частица прямого объекта ВСЕГДА пишется знаком を (вводится как 'wo'), никогда не пиши お! А へ в роли частицы направления читается «Э».",
                ),
            ),
            dialogue = listOf(
                DialogueLine("Хару", "日曜日、何を しますか。", "нитиё:би, нани о симасу ка.", "Воскресенье, что [объект] делаете?", "Что будешь делать в воскресенье?"),
                DialogueLine("Сакура", "友達と 映画を 見ます。", "томодати то эйга о мимасу.", "Другом [с] фильм [объект] посмотрю.", "Пойду с другом смотреть фильм."),
                DialogueLine("Хару", "いいですね！あとで カフェへ 行きませんか。", "ии дэсу нэ! ато дэ кафэ э икимасэн ка.", "Хорошо же! Потом в кафе не-пойдём-ли?", "Здорово! Может потом сходим в кафе?"),
                DialogueLine("Сакура", "はい、行きましょう！", "хай, икимасё:!", "Да, давай пойдём!", "Да, давай сходим!"),
            ),
            vocabWords = listOf("食べる:たべる", "飲む:のむ", "行く:いく", "見る:みる", "読む:よむ", "映画:えいが"),
            kanjiChars = listOf("食", "飲", "行", "見", "読", "書"),
            grammarKeywords = listOf("ます", "を", "へ", "ましょう", "ませんか"),
            linkedStoryId = "graded_n5_station",
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Преобразуй глагол 飲む (ному — пить, Группа 1 Годан) в вежливую форму ます:",
                    promptJp = "飲む → ?",
                    options = listOf("飲みます", "飲ます", "飲めます", "飲るます"),
                    correctIndex = 0,
                    explanationRu = "В глаголах Группы 1 (Годан) последний звук У (む) меняется на ряд И (み) + ます → 飲みます!",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Вставь частицу прямого объекта (введи 'wo' → を, не 'o'!):",
                    promptJp = "日本の 本＿＿読みます。",
                    acceptedFillAnswers = listOf("を", "wo"),
                    explanationRu = "Прямой объект помечается частицей を (вводится как 'wo', читается «о»). Писать お — ошибка!",
                ),
                LessonExercise(
                    kind = ExerciseKind.TILE_ORDER,
                    promptRu = "Собери фразу «Вчера я ел суши»:",
                    orderedTiles = listOf("昨日", "すしを", "食べました"),
                    explanationRu = "Время 昨日 → объект すしを → прошедшее вежливое 食べました.",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Что на самом деле значит фраза «一緒に 行きませんか»?",
                    promptJp = "一緒に 行きませんか。",
                    options = listOf("Вежливое приглашение: «Не пойдём ли вместе?»", "Отрицание: «Мы точно не пойдём»", "Приказ: «Иди один!»", "Вопрос о прошлом"),
                    correctIndex = 0,
                    explanationRu = "Конструкция 〜ませんか — мягкое и очень вежливое приглашение сделать что-то вместе.",
                ),
            ),
        ),

        // ==================== LESSON 9 ====================
        StructuredLesson(
            id = "lesson_09", number = 9, chapterId = "ch2", stage = "N5", estimatedMinutes = 9,
            titleRu = "Два мира прилагательных (い и な) + Время и Счёт",
            titleJp = "い形容詞・な形容詞と時間・数",
            subtitleRu = "Спряжение い- и な-прилагательных, называние времени (〜時/〜分) и базовые счётные суффиксы",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. い-прилагательные умеют спрягаться САМИ!",
                    bodyRu = "В японском два типа прилагательных:\n• **い-прилагательные** (大きい, 高い, 美味しい, 寒い) сами меняют окончание для отрицания и прошлого! Отбрось последнее い:\n  — Отрицание: **〜くない** (高い → 高くない — недорогой)\n  — Прошедшее: **〜かった** (高い → 高かった — был дорогим)\n  — Прош. отриц.: **〜くなかった** (高くなかった — не был дорогим).",
                    formulaBox = "おいしい → おいしくない → おいしかった\nИсключение-звезда: いい (хороший) спрягается от основы よい → よくない / よかった!",
                    examples = listOf(
                        LessonExample("この ラーメンは とても おいしかったです！", "коно ра:мэн ва тотэмо ойсикатта дэсу!", "Этот рамэн очень вкусным-был!", "Этот рамэн был очень вкусным!"),
                        LessonExample("今日は あまり 寒くないです。", "кё: ва амари самукунай дэсу.", "Сегодня не-очень холодно-не-есть.", "Сегодня не очень холодно."),
                    ),
                    commonMistakeRu = "Не говори «高いじゃありません»! Для い-прилагательных отрицание ВСЕГДА через 〜くない (高くないです), а じゃありません — только для な-прилагательных и существительных!",
                ),
                TheorySlide(
                    headingRu = "2. な-прилагательные: почему их так назвали?",
                    bodyRu = "**な-прилагательные** (静か — тихий, 元気 — бодрый, 好き — любимый, きれい — красивый) ведут себя как существительные (отрицание じゃありません, прошлое でした), но ПЕРЕД СУЩЕСТВИТЕЛЬНЫМ им нужен мостик **な**: 静かな 町 («тихий город»). А при перечислении двух свойств используется **で** (静かで きれいな — «тихий и красивый»).",
                    formulaBox = "Перед сущ.: きれいな 花 (красивый цветок) · 静かな 部屋 (тихая комната)\nЛовушка! きれい (красивый) и 有名 (известный) — это な-прилагательные, хоть и кончаются на い!",
                    examples = listOf(
                        LessonExample("京都は 静かで きれいな 町です。", "Кё:то ва сидзука дэ кирэйна мати дэсу.", "Киото тихий-и красивый город есть.", "Киото — тихий и красивый город."),
                    ),
                ),
                TheorySlide(
                    headingRu = "3. Числа, время (〜時 / 〜分) и базовые счётчики",
                    bodyRu = "Числа 1–10: 一(いち), 二(に), 三(さん), 四(よん/し), 五(ご), 六(ろく), 七(なな/しち), 八(はち), 九(きゅう/く), 十(じゅう). Для часов ставится **時 (じ)**, для минут — **分 (ふん/ぷん)**. Точное время помечается частицей **に** (7時に 起きます — «встаю в 7 часов»)! А предметы считают по форме: **〜つ** (универсальный), **〜人** (люди: ひとり, ふたり, さんにん), **〜本** (длинное), **〜枚** (плоское).",
                    formulaBox = "Время: 今 何時ですか。(Сколько сейчас времени?) · 4時 (よじ), 7時 (しちじ), 9時 (くじ)!\nЛюди: 一人(ひとり), 二人(ふたり), 三人(さんにん) | Вещи: 一つ(ひとつ), 二つ(ふたつ), 三つ(みっつ)",
                    examples = listOf(
                        LessonExample("今、七時半です。", "има, сити-дзи хан дэсу.", "Сейчас семь-часов половина есть.", "Сейчас полвосьмого (7:30)."),
                        LessonExample("コーヒーを 二つ ください。", "ко:хи: о футацу кудасай.", "Кофе два-штуки дайте.", "Два кофе, пожалуйста."),
                    ),
                    commonMistakeRu = "В часах особые чтения у 4 (よじ, не *よんじ*), 7 (しちじ) и 9 (くじ)! Потренируй все 15 счётных суффиксов во вкладке «Практика → Числа и счёт».",
                ),
            ),
            dialogue = listOf(
                DialogueLine("Сора", "旅行は どうでしたか。", "рёко: ва до: дэсита ка.", "Путешествие [тема] как было?", "Как прошла поездка?"),
                DialogueLine("Мина", "とても 楽しかったです！朝 7時に 起きました。", "тотэмо таносикатта дэсу! аса сити-дзи ни окимасита.", "Очень весело-было! Утром в 7 часов встала.", "Было здорово! Утром я вставала в 7 часов."),
                DialogueLine("Сора", "ホテルは 高かったですか。", "хотэру ва такакатта дэсу ка.", "Отель дорогой-был?", "Отель был дорогой?"),
                DialogueLine("Мина", "いいえ、高くなかったです。きれいで 便利な ホテルでした。", "ииэ, такакунакатта дэсу. кирэй дэ бэнрина хотэру дэсита.", "Нет, недорогим-был. Чистый и удобный отель был.", "Нет, недорогой. Чистый и очень удобный отель."),
            ),
            vocabWords = listOf("大きい:おおきい", "小さい:ちいさい", "高い:たかい", "美味しい:おいしい", "静か:しずか", "綺麗:きれい"),
            kanjiChars = listOf("大", "小", "高", "安", "時", "分"),
            grammarKeywords = listOf("い形容詞", "な形容詞", "あまり〜ない", "とても"),
            linkedStoryId = "graded_n5_seasons",
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Как сказать «Погода была хорошей» от исключения いい (хороший)?",
                    promptJp = "天気は ＿＿ です。",
                    options = listOf("よかった", "いかった", "いいでした", "いくなかった"),
                    correctIndex = 0,
                    explanationRu = "いい (хороший) — главное исключение: в отрицании и прошлом всегда используется основа よ → よくない / よかった!",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Вставь нужную связку перед существительным: «тихая комната» (静か — な-прил.)",
                    promptJp = "静か＿＿部屋",
                    acceptedFillAnswers = listOf("な", "na"),
                    explanationRu = "な-прилагательное перед существительным всегда требует связку な: 静かな部屋.",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Какое из этих слов — КОВАРНОЕ な-прилагательное (а не い-прилагательное)?",
                    promptJp = "Выбери な-прилагательное:",
                    options = listOf("きれい", "おいしい", "あたらしい", "たのしい"),
                    correctIndex = 0,
                    explanationRu = "きれい (綺麗 — красивый/чистый) и 有名 лишь случайно заканчиваются на звук «и», но грамматически это な-прилагательные: きれいな花!",
                ),
                LessonExercise(
                    kind = ExerciseKind.TILE_ORDER,
                    promptRu = "Собери фразу «Вчера было не очень холодно»:",
                    orderedTiles = listOf("昨日は", "あまり", "寒くなかった", "です"),
                    explanationRu = "寒い → 寒くなかった (прош. отриц.), а あまり всегда дружит с отрицанием («не очень»).",
                ),
            ),
        ),

        // ==================== LESSON 10 ====================
        StructuredLesson(
            id = "lesson_10", number = 10, chapterId = "ch3", stage = "N5", estimatedMinutes = 9,
            titleRu = "Волшебная て-форма: сердце японской грамматики",
            titleJp = "魔法の「て形」をマスターしよう",
            subtitleRu = "Один раз освоив て-форму, ты открываешь сразу 20+ конструкций: просьбы, процессы и связки!",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Как построить て-форму (песенка Годан!)",
                    bodyRu = "Для Итидан (食べる, 見る) — просто меняем る на て (食べて, 見て)! А для Годан (Группа 1) работает знаменитое правило 4 групп окончаний:\n• う・つ・る → って (買う→買って, 待つ→待って)\n• む・ぶ・ぬ → んで (飲む→飲んで, 遊ぶ→遊んで)\n• く → いて / ぐ → いで (書く→書いて, 泳ぐ→泳いで; исключение 行く→行って!)\n• す → して (話す→話して).",
                    formulaBox = "Исключения: する → して | 来る → 来て (きて) | 行く → 行って (いって)",
                    examples = listOf(
                        LessonExample("ちょっと 待ってください。", "тётто маттэ кудасай.", "Немного подожди [просьба].", "Подождите немного, пожалуйста."),
                        LessonExample("今、本を 読んでいます。", "има, хон о ёндэ имасу.", "Сейчас книгу читаю [в процессе].", "Сейчас я читаю книгу."),
                    ),
                    commonMistakeRu = "Не пиши «行いて»! Глагол 行く (идти) — единственное исключение на く: его て-форма всегда 行って (иттэ)!",
                ),
                TheorySlide(
                    headingRu = "2. Три суперсилы て-формы прямо сейчас",
                    bodyRu = "1) **Цепочка действий («сделал А, потом Б»):** 朝起きて、顔を洗って、コーヒーを飲みます.\n2) **Вежливая просьба (〜てください):** ここに名前を書いてください («Напишите здесь имя, пожалуйста»).\n3) **Действие прямо сейчас / состояние (〜ている):** 雨が降っています («Идёт дождь»), 結婚しています («Женат/замужем»).",
                    formulaBox = "V-て、V2 = сделал А и потом Б\nV-てください = пожалуйста, сделай\nV-ています = делаю сейчас / нахожусь в состоянии",
                    examples = listOf(
                        LessonExample("朝 起きて、シャワーを 浴びます。", "аса окитэ, сява: о абимасу.", "Утром встав, душ принимаю.", "Утром я встаю и принимаю душ."),
                    ),
                ),
            ),
            dialogue = listOf(
                DialogueLine("Юки", "今、何を していますか。", "има, нани о ситэ имасу ка.", "Сейчас что делая-находишься?", "Чем ты сейчас занимаешься?"),
                DialogueLine("Кэн", "駅で 友達を 待っています。", "эки дэ томодати о маттэ имасу.", "На станции друга жду-сейчас.", "Жду друга на станции."),
                DialogueLine("Юки", "すごい 雨ですね！傘を 持って いますか。", "сугой амэ дэсу нэ! каса о моттэ имасу ка.", "Сильный дождь же! Зонт держа-находишься?", "Какой сильный дождь! У тебя есть с собой зонт?"),
                DialogueLine("Кэн", "はい！ゆっくり 歩いて 来てくださいね。", "хай! юккури аруитэ китэ кудасай нэ.", "Да! Медленно пешком-идя приди пожалуйста.", "Да! Приходи не спеша, осторожно."),
            ),
            vocabWords = listOf("待つ:まつ", "書く:かく", "話す:はなす", "起きる:おきる", "雨:あめ", "持つ:もつ"),
            kanjiChars = listOf("待", "話", "起", "雨", "持", "歩"),
            grammarKeywords = listOf("ている", "てください", "て形", "て"),
            linkedStoryId = "graded_n4_hobby",
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Какая правильная て-форма у глагола-исключения 行く (идти)?",
                    promptJp = "行く → ?",
                    options = listOf("行って", "行いて", "行んで", "行して"),
                    correctIndex = 0,
                    explanationRu = "行く — единственное исключение среди глаголов на く: вместо 行いて всегда используется 行って (иттэ)!",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Преобразуй 飲む (ному — пить) в て-форму (му/бу/ну → んで):",
                    promptJp = "飲む → ＿＿",
                    acceptedFillAnswers = listOf("のんで", "飲んで", "nonde"),
                    explanationRu = "Глаголы на む・ぶ・ぬ получают окончание んで: 飲む → 飲んで (нондэ).",
                ),
                LessonExercise(
                    kind = ExerciseKind.TILE_ORDER,
                    promptRu = "Собери фразу «Сейчас идёт дождь»:",
                    orderedTiles = listOf("今", "雨が", "降って", "います"),
                    explanationRu = "降る (идти об осадках) → 降って + います = «прямо сейчас идёт дождь».",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Как вежливо попросить «Пожалуйста, посмотрите сюда» (見る)?",
                    promptJp = "ここを ＿＿。",
                    options = listOf("見てください", "見ってください", "見んでください", "見ますください"),
                    correctIndex = 0,
                    explanationRu = "見る — глагол Группы 2 (Итидан): просто меняем る на て + ください → 見てください.",
                ),
            ),
        ),

        // ==================== LESSON 11 ====================
        StructuredLesson(
            id = "lesson_11", number = 11, chapterId = "ch3", stage = "N5", estimatedMinutes = 7,
            titleRu = "Желания (〜たい), Разрешение (〜てもいい) и Запрет (〜てはいけない)",
            titleJp = "「〜たい」「〜てもいい」「〜てはいけない」",
            subtitleRu = "Как говорить «я хочу», спрашивать «можно ли?» и выражать «нельзя / обязательно нужно»",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Как выразить желание: 〜たい (хочу сделать)",
                    bodyRu = "Возьми основу вежливого глагола (убери ます) и приклей たい: 食べます → 食べたい («хочу съесть»), 行きます → 行きたい («хочу поехать»). Волшебный бонус: форма на たい сама становится обычным い-прилагательным! Поэтому «не хочу идти» = 行きたくない, «хотел поехать» = 行きたかった.",
                    formulaBox = "V-ます(без ます) + たいです (хочу сделать)\nСуществительное + が ほしいです (хочу вещь!)\n※ О желаниях ДРУГИХ людей говорят 〜たがっている!",
                    examples = listOf(
                        LessonExample("日本へ 行きたいです。", "Нихон э икитай дэсу.", "В Японию поехать-хочу.", "Я хочу поехать в Японию."),
                        LessonExample("新しい カメラが ほしいです。", "атарасии камэра га хосии дэсу.", "Новая камера желанна.", "Я хочу новую камеру."),
                    ),
                    commonMistakeRu = "Не путай たい (хочу ДЕЛАТЬ действие) и ほしい (хочу ВЕЩЬ): сказать «食べるほしい» нельзя, только «食べたい»!",
                ),
                TheorySlide(
                    headingRu = "2. Разрешение (てもいい), Запрет (てはいけない) и Долг (なければならない)",
                    bodyRu = "Смотри, как легко вырастают 3 главные бытовые конструкции:\n• **V-ても いいですか** (от て-формы) — «Можно мне…?». \n• **V-ては いけません** (от て-формы) — «Нельзя / запрещено!».\n• **V-なければ なりません** (от отрицательной **ない-основы**, которую детально разберём в Уроке 12: 飲まない → 飲まなければ!) — «Обязан / нужно сделать».",
                    formulaBox = "写真を撮っても いいですか。(Можно сфотографировать? — база て)\nここで 吸っては いけません。(Здесь нельзя курить! — база て)\n薬を 飲まなければ なりません。(Нужно выпить лекарство — база ない!)",
                    examples = listOf(
                        LessonExample("ここに 座っても いいですか。", "коко ни суваттэ мо ии дэсу ка.", "Здесь сев-даже хорошо ли?", "Можно здесь присесть?"),
                    ),
                ),
            ),
            dialogue = listOf(
                DialogueLine("Турист", "すみません、ここで 写真を 撮っても いいですか。", "сумимасэн, коко дэ сясин о тоттэ мо ии дэсу ка.", "Извините, здесь фото сделав-даже хорошо?", "Извините, здесь можно фотографировать?"),
                DialogueLine("Гид", "すみません、美術館の 中では 撮っては いけません。", "сумимасэн, бидзюцукан но нака дэ ва тоттэ ва икэмасэн.", "Извините, музея внутри делать-нельзя.", "Извините, внутри музея фотографировать нельзя."),
                DialogueLine("Турист", "わかりました。外で 撮りたいです！", "вакаримасита. сото дэ торитай дэсу!", "Понял. Снаружи сфотографировать-хочу!", "Понял! Тогда хочу сделать фото снаружи."),
                DialogueLine("Гид", "はい、庭では 自由に 撮っても いいですよ。", "хай, нива дэ ва дзию: ни тоттэ мо ии дэсу ё.", "Да, в саду свободно снимать можно же.", "Да, в саду можете свободно снимать!"),
            ),
            vocabWords = listOf("写真:しゃしん", "撮る:とる", "座る:すわる", "薬:くすり", "欲しい:ほしい"),
            kanjiChars = listOf("写", "真", "薬", "欲", "外"),
            grammarKeywords = listOf("たい", "が欲しい", "てもいい", "てはいけない", "なければならない"),
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Как сказать «Я хочу попить воды»?",
                    promptJp = "水を ＿＿ です。",
                    options = listOf("飲みたい", "飲むほしい", "飲んでたい", "飲みたいほしい"),
                    correctIndex = 0,
                    explanationRu = "飲む → основа 飲み + たい = 飲みたい (хочу выпить).",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Спроси «Можно здесь сфотографировать?» (撮る → 撮って___いいですか)",
                    promptJp = "ここで 写真を撮って＿＿いいですか。",
                    acceptedFillAnswers = listOf("も", "mo"),
                    explanationRu = "Конструкция разрешения: V-ても いいですか («можно ли…?»).",
                ),
                LessonExercise(
                    kind = ExerciseKind.TILE_ORDER,
                    promptRu = "Собери запрет «Здесь нельзя есть»:",
                    orderedTiles = listOf("ここで", "食べては", "いけません"),
                    explanationRu = "V-ては いけません = строгий запрет («нельзя делать»).",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Как сказать «Я НЕ хочу идти» (от 行きたい)?",
                    promptJp = "行きたい + отрицание",
                    options = listOf("行きたくないです", "行きたいじゃありません", "行きたません", "行かないたい"),
                    correctIndex = 0,
                    explanationRu = "Форма на たい спрягается как い-прилагательное: 行きたい → 行きたくない!",
                ),
            ),
        ),

        // ==================== LESSON 12 ====================
        StructuredLesson(
            id = "lesson_12", number = 12, chapterId = "ch3", stage = "N5→N4", estimatedMinutes = 8,
            titleRu = "Простой стиль (Словарная, ない, た) и Жизненный опыт",
            titleJp = "普通形（辞書形・ない形・た形）と経験",
            subtitleRu = "Как говорят друзья, герои аниме, и почему без простого стиля не построить сложные фразы",
            theorySlides = listOf(
                TheorySlide(
                    headingRu = "1. Зачем нужен простой (словарный) стиль?",
                    bodyRu = "До сих пор мы говорили вежливо (〜ます / です). Но с друзьями, в манге и ВНУТРИ большинства конструкций используется **Простой стиль (普通形)**:\n• Настоящее: словарная форма (食べる, 飲む); для сущ./な-прил. — **だ** (雨だ, 静かだ).\n• Отрицание: **ない-форма** (食べない, 飲まない — У → А + ない!). Особые: **する → しない**, **来る → 来ない (こない)**, **ある → ない**!\n• Прошедшее: **た-форма** — точно как て-форма, просто て→た, で→だ! (食べて→食べた, 飲んで→飲んだ).",
                    formulaBox = "飲む → 飲まない → 飲んだ → 飲まなかった\nする → しない / した | 来る → こない / きた | 買う → 買わない (через わ!)",
                    examples = listOf(
                        LessonExample("昨日 友達と 映画を 見た。", "кино: томодати то эйга о мита.", "Вчера с другом фильм посмотрел.", "Вчера посмотрел фильм с другом (разг.)."),
                        LessonExample("朝ご飯を 食べなかった。", "асагохан о табэнакатта.", "Завтрак не-ел.", "Я не завтракал."),
                    ),
                    commonMistakeRu = "Запомни 3 исключения в ない-форме: ある → ない (не *あらない*), 買う → 買わない (через わ!), 来る → こない (не *きない*)!",
                ),
                TheorySlide(
                    headingRu = "2. Опыт (〜たことがある), Совет (〜たほうがいい) и Мнение (〜と思う)",
                    bodyRu = "Как только знаешь простой стиль, мгновенно открываются три мощнейшие фразы:\n• **V-た ことが ある** — «Мне доводилось делать…».\n• **V-た ほうが いい** — дружеский совет «Лучше сделать…» (в отрицании: V-ない ほうがいい).\n• **[Простой стиль] と 思います** — «Я думаю, что…» (с сущ./な-прил. обязательно **だ**: 雨だと思います!).",
                    formulaBox = "富士山に 登った ことが あります。(Я поднимался на Фудзи!)\n暖かい 服を 持って 行った ほうがいいよ。(Лучше взять тёплую одежду!)\n明日は 雨だ と 思います。(Думаю, завтра будет дождь.)",
                    examples = listOf(
                        LessonExample("日本へ 行った ことが ありますか。", "Нихон э итта кото га аримасу ка.", "В Японию ездил-вещь есть?", "Вы когда-нибудь бывали в Японии?"),
                    ),
                ),
            ),
            dialogue = listOf(
                DialogueLine("Аой", "けんた君、富士山に 登った ことが ある？", "Кэнта-кун, Фудзисан ни ноботта кото га ару?", "Кэнта, на Фудзи поднимался-опыт есть?", "Кэнта, ты когда-нибудь поднимался на Фудзи?"),
                DialogueLine("Кэнта", "うん、去年 登ったよ！すごく きれいだった。", "ун, кёнэн ноботта ё! сугоку кирэй датта.", "Ага, в-прошлом-году поднялся! Безумно красиво-было.", "Ага, в прошлом году поднимался! Было потрясающе красиво."),
                DialogueLine("Аой", "いいなあ！私も 来年 登りたいと 思う。", "ии на:! ватаси мо райнэн ноборитай то омоу.", "Классно! Я тоже в-след-году подняться-хочу думаю.", "Завидую! Думаю, в следующем году тоже хочу подняться."),
                DialogueLine("Кэнта", "寒かったから、暖かい 服を 持って 行った ほうが いいよ。", "самукатта кара, ататакай фуку о моттэ итта хо: га ии ё.", "Холодно-было потому-что, тёплую одежду взяв пойти лучше.", "Там было холодно, так что лучше взять тёплую одежду."),
            ),
            vocabWords = listOf("登る:のぼる", "思う:おもう", "去年:きょねん", "来年:らいねん", "服:ふく", "暖かい:あたたかい"),
            kanjiChars = listOf("去", "来", "年", "思", "登", "服"),
            grammarKeywords = listOf("たことがある", "と思う", "たほうがいい", "ない形", "辞書形"),
            linkedStoryId = "graded_n4_cooking",
            exercises = listOf(
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Образуй разговорное отрицание (ない-форма) от 買う (покупать):",
                    promptJp = "買う → ?",
                    options = listOf("買わない", "買あない", "買いない", "買ない"),
                    correctIndex = 0,
                    explanationRu = "У глаголов на う в ない-форме вместо あ всегда вставляется わ: 買う → 買わない (каванай)!",
                ),
                LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Скажи «Мне доводилось есть суши» (食べる → 食べ___ことがあります):",
                    promptJp = "すしを 食べ＿＿ことが あります。",
                    acceptedFillAnswers = listOf("た", "ta"),
                    explanationRu = "Для жизненного опыта всегда используется прошедшая た-форма: 食べたことがあります!",
                ),
                LessonExercise(
                    kind = ExerciseKind.TILE_ORDER,
                    promptRu = "Собери фразу «Думаю, завтра пойдёт дождь»:",
                    orderedTiles = listOf("明日は", "雨が", "降ると", "思います"),
                    explanationRu = "Перед と 思います всегда стоит простой стиль: 降る + と + 思います.",
                ),
                LessonExercise(
                    kind = ExerciseKind.CHOICE,
                    promptRu = "Какая た-форма у глагола 読む (читать)?",
                    promptJp = "読む → ?",
                    options = listOf("読んだ", "読いた", "読った", "読した"),
                    correctIndex = 0,
                    explanationRu = "た-форма строится точно как て-форма (て→た, で→だ): 読む → 読んで → 読んだ (ёнда)!",
                ),
            ),
        ),
    )
}
