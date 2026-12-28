package org.tsumugi.core.nlp

import org.tsumugi.core.model.GrammarPoint

/**
 * Bunpro-inspired Japanese Grammar Comparison Catalog (20 high-confusion nuance groups)
 * and active Fill-in-the-Blank answer evaluator with smart politeness/conjugation hints.
 */
object GrammarComparisonCatalog {
    // Unify the reference guide without renaming synced or textbook-linked cards.
    private val sharedConstructions = mapOf(
        "n3_ba_hodo" to "n4_ba_hodo",
        "n3_zu_ni" to "n4_zuni_without",
        "n2_uchi_ni" to "n3_uchi_ni_n3",
    )

    fun guideEntries(points: List<GrammarPoint>): List<GrammarPoint> =
        points.groupBy { sharedConstructions[it.id] ?: it.id }.map { (id, entries) ->
            val primary = entries.firstOrNull { it.id == id } ?: entries.first()
            if (entries.size == 1) primary else primary.copy(
                examples = entries.flatMap { it.examples }.distinctBy { it.jp },
                nuanceRu = entries.map { it.nuanceRu }.distinct().joinToString("\n"),
                nuanceEn = entries.map { it.nuanceEn }.distinct().joinToString("\n"),
            )
        }


    data class ComparedItem(
        val pattern: String,
        val nuanceRu: String,
        val nuanceEn: String,
        val exampleJp: String,
        val exampleRu: String,
    )

    data class ConstraintRow(
        val contextRu: String,
        /** One mark per item in [ComparisonGroup.items]: "〇", "△", or "×". */
        val marks: List<String>,
    )

    data class ComparisonGroup(
        val id: String,
        val titleRu: String,
        val titleEn: String,
        val jlpt: Int,
        val keywords: List<String>,
        val items: List<ComparedItem>,
        val constraints: List<ConstraintRow> = emptyList(),
    )

    data class FillBlankQuestion(
        val id: String,
        val jlpt: Int,
        val grammarTitle: String,
        val beforeBlank: String,
        val afterBlank: String,
        val translationRu: String,
        val translationEn: String,
        val hintRu: String,
        val acceptedAnswers: List<String>,
        val commonTraps: Map<String, String> = emptyMap(), // wrongAnswer -> specific feedback RU
        val sourceGrammarId: String? = null,
    )

    data class FillEvaluation(
        val isCorrect: Boolean,
        val feedbackRu: String,
        val feedbackEn: String,
    )

    val comparisons: List<ComparisonGroup> = listOf(
        ComparisonGroup(
            id = "cmp_wa_ga",
            titleRu = "は vs が (тема vs подлежащее)",
            titleEn = "は vs が (Topic vs Subject)",
            jlpt = 5,
            keywords = listOf("は", "が"),
            items = listOf(
                ComparedItem("は", "Задаёт известную тему («что касается…») и противопоставляет.", "Marks known topic or contrast.", "猫はかわいいです。", "Кошки — милые (вообще)."),
                ComparedItem("が", "Выделяет новую информацию, конкретный субъект или ответ на вопрос «кто/что?».", "Highlights new/focused subject.", "あ、猫がいます！", "О, там (именно) кот!"),
            ),
            constraints = listOf(
                ConstraintRow("После вопросительного слова (だれ/なに)", listOf("×", "〇")),
                ConstraintRow("Контраст «А — да, Б — нет»", listOf("〇", "×")),
                ConstraintRow("Внутри придаточного (〜とき / 〜から)", listOf("△", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_ni_de",
            titleRu = "に vs で (место состояния vs место действия)",
            titleEn = "に vs で (Existence vs Action location)",
            jlpt = 5,
            keywords = listOf("に", "で"),
            items = listOf(
                ComparedItem("に", "Место нахождения (いる/ある/住む) или точка прибытия.", "Static location or destination.", "部屋に机があります。", "В комнате есть стол."),
                ComparedItem("で", "Место, где происходит активное действие, либо инструмент/способ.", "Location of an active action or means.", "部屋で勉強します。", "Я учусь в комнате."),
            ),
            constraints = listOf(
                ConstraintRow("С глаголами いる / ある / 住む", listOf("〇", "×")),
                ConstraintRow("С активным действием (食べる / 勉強する)", listOf("×", "〇")),
                ConstraintRow("Событие «проходит в…» (パーティーがある)", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_tameni_youni",
            titleRu = "〜ために vs 〜ように (цель: «чтобы»)",
            titleEn = "〜ために vs 〜ように (Purpose: in order to)",
            jlpt = 4,
            keywords = listOf("ため", "よう"),
            items = listOf(
                ComparedItem("〜ために", "Волевое, контролируемое действие того же субъекта (словарная форма).", "Volitional action with same subject.", "日本へ行くために貯金します。", "Коплю деньги, чтобы поехать в Японию."),
                ComparedItem("〜ように", "Неконтролируемое состояние, потенциальная форма или отрицание («чтобы не…»).", "Non-volitional / potential / negative goal.", "日本語が話せるように毎日練習します。", "Тренируюсь каждый день, чтобы смочь говорить по-японски."),
            ),
            constraints = listOf(
                ConstraintRow("С потенциальной формой (話せる / 分かる)", listOf("×", "〇")),
                ConstraintRow("С отрицанием «чтобы не…» (忘れない〜)", listOf("×", "〇")),
                ConstraintRow("С существительным N の〜 («ради N»)", listOf("〇", "×")),
                ConstraintRow("Разные субъекты в 1-й и 2-й части", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_conditionals",
            titleRu = "〜と vs 〜ば vs 〜たら vs 〜なら (4 вида «если»)",
            titleEn = "〜と vs 〜ば vs 〜たら vs 〜なら (4 Conditionals)",
            jlpt = 4,
            keywords = listOf("たら", "ば", "なら", "と"),
            items = listOf(
                ComparedItem("〜と", "Неизбежный природный/механический результат (без просьб/приказов во 2-й части!).", "Natural/automatic consequence.", "春になると桜が咲きます。", "Когда приходит весна, цветёт сакура."),
                ComparedItem("〜ば", "Гипотетическое условие («если сделать А, то получится Б»).", "Hypothetical general condition.", "安ければ買います。", "Если будет дёшево — куплю."),
                ComparedItem("〜たら", "Самое универсальное «если / когда (после того как)»; подходит для приказов и планов.", "Most versatile if/when; allows requests.", "家に着いたら電話して。", "Как придёшь домой — позвони."),
                ComparedItem("〜なら", "Реакция на контекст/реплику собеседника («раз уж речь о…»).", "Contextual 'if it is the case that'.", "東京へ行くなら新幹線がいいよ。", "Если (ты собираешься) в Токио, лучше синкансэн."),
            ),
            constraints = listOf(
                ConstraintRow("Просьба / приказ / желание во 2-й части", listOf("×", "△", "〇", "〇")),
                ConstraintRow("Неизбежный закон природы / механика", listOf("〇", "〇", "△", "×")),
                ConstraintRow("Случайное открытие в прошлом (〜たら/〜と)", listOf("〇", "×", "〇", "×")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_kara_node",
            titleRu = "〜から vs 〜ので («потому что»)",
            titleEn = "〜から vs 〜ので (Because / Since)",
            jlpt = 5,
            keywords = listOf("から", "ので"),
            items = listOf(
                ComparedItem("〜から", "Субъективная причина, личное мнение, прямое объяснение; допустимо перед приказом.", "Subjective reason; fine before commands.", "危ないから行くな！", "Опасно, поэтому не ходи!"),
                ComparedItem("〜ので", "Объективная, мягкая и вежливая причина (предпочтительно в извинениях и кэйго).", "Objective, softer, politer cause.", "電車が遅れたので遅刻しました。", "Поезд опоздал, поэтому я опоздал."),
            ),
            constraints = listOf(
                ConstraintRow("Перед приказом / приглашением (〜ましょう)", listOf("〇", "×")),
                ConstraintRow("В вежливых извинениях и кэйго", listOf("△", "〇")),
                ConstraintRow("После существительных (雨だ〜 / 雨な〜)", listOf("だ〇", "な〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_hazu_beki_wake",
            titleRu = "〜はず vs 〜べき vs 〜わけ («должно быть / следует / причина»)",
            titleEn = "〜はず vs 〜べき vs 〜わけ",
            jlpt = 3,
            keywords = listOf("はず", "べき", "わけ"),
            items = listOf(
                ComparedItem("〜はずだ", "Логическое ожидание на основе фактов («по идее должен…»).", "Logical expectation.", "彼はもう着いたはずです。", "Он уже должен был приехать."),
                ComparedItem("〜べきだ", "Моральный долг, совет, правильность («следует сделать»).", "Moral obligation / should.", "約束は守るべきだ。", "Обещания следует сдерживать."),
                ComparedItem("〜わけだ", "Логический вывод («вот почему / значит…»).", "Natural conclusion / that's why.", "日本に10年住んでいたんだ。日本語が上手なわけだ。", "Жил 10 лет в Японии — вот почему отлично говорит!"),
            ),
            constraints = listOf(
                ConstraintRow("Догадка о будущем / неизвестном факте", listOf("〇", "×", "×")),
                ConstraintRow("Совет / моральный долг", listOf("×", "〇", "×")),
                ConstraintRow("Объяснение уже понятного факта", listOf("×", "×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_sou_you_rashii",
            titleRu = "〜そう vs 〜よう/みたい vs 〜らしい («кажется / похоже»)",
            titleEn = "〜そう vs 〜よう/みたい vs 〜らしい",
            jlpt = 4,
            keywords = listOf("そう", "よう", "みたい", "らしい"),
            items = listOf(
                ComparedItem("V-ます + そう", "Визуальное впечатление прямо сейчас («выглядит так, будто вот-вот…»).", "Direct visual appearance.", "雨が降りそうです。", "Похоже, сейчас пойдёт дождь (тучи)."),
                ComparedItem("〜ようだ / みたい", "Вывод на основе органов чувств или догадка говорящего.", "Inference based on senses.", "外は寒いみたいだ。", "Похоже, на улице холодно."),
                ComparedItem("〜らしい", "Слухи/информация со стороны или типичное свойство («говорят / как настоящий…»).", "Hearsay or stereotypical trait.", "明日は雪らしいよ。", "Говорят, завтра будет снег."),
            ),
            constraints = listOf(
                ConstraintRow("Только по внешнему виду прямо сейчас", listOf("〇", "△", "×")),
                ConstraintRow("С опорой на слухи / новости", listOf("×", "△", "〇")),
                ConstraintRow("Присоединяется к существительным N", listOf("×", "の〇", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_giving_receiving",
            titleRu = "あげる vs くれる vs もらう (давать и получать)",
            titleEn = "あげる vs くれる vs もらう",
            jlpt = 4,
            keywords = listOf("あげる", "くれる", "もらう"),
            items = listOf(
                ComparedItem("あげる", "Я (или 3-е лицо) даю/делаю кому-то наружу.", "I/someone gives outward.", "友達に本をあげた。", "Я подарил другу книгу."),
                ComparedItem("くれる", "Кто-то даёт/делает МНЕ (или моей семье).", "Someone gives to ME.", "友達が本をくれた。", "Друг подарил мне книгу."),
                ComparedItem("もらう", "Я получаю от кого-то (фокус на получателе).", "I receive from someone.", "友達に本をもらった。", "Я получил книгу от друга."),
            ),
            constraints = listOf(
                ConstraintRow("Подлежащее — Я (私は〜)", listOf("〇", "×", "〇")),
                ConstraintRow("Подлежащее — другой дарит МНЕ", listOf("×", "〇", "×")),
                ConstraintRow("Даритель маркируется частицей に/から", listOf("×", "×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_teoku_tearu_teiru",
            titleRu = "〜ておく vs 〜てある vs 〜ている (результат и подготовка)",
            titleEn = "〜ておく vs 〜てある vs 〜ている",
            jlpt = 4,
            keywords = listOf("ておく", "てある", "ている"),
            items = listOf(
                ComparedItem("〜ておく", "Сделать заранее с прицелом на будущее.", "Do in advance as preparation.", "ホテルを予約しておきます。", "Забронирую отель заранее."),
                ComparedItem("〜てある", "Результат намеренного действия (с переходным глаголом + が).", "State resulting from intentional action.", "窓が開けてあります。", "Окно (специально кем-то) открыто."),
                ComparedItem("〜ている", "Просто наблюдаемое состояние или длящееся действие.", "Ongoing action or plain state.", "窓が開いています。", "Окно открыто (констатация)."),
            ),
            constraints = listOf(
                ConstraintRow("С переходными глаголами (開ける / 書く)", listOf("〇", "〇", "〇")),
                ConstraintRow("С непереходными глаголами. Для ておく важна возможность намеренно выполнить действие, например 休んでおく", listOf("△", "×", "〇")),
                ConstraintRow("Подчёркивает намеренную подготовку", listOf("〇", "〇", "×")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_okagede_seide",
            titleRu = "〜おかげで vs 〜せいで («благодаря» vs «из-за»)",
            titleEn = "〜おかげで vs 〜せいで",
            jlpt = 3,
            keywords = listOf("おかげ", "せい"),
            items = listOf(
                ComparedItem("〜おかげで", "Положительный результат и благодарность.", "Positive result (thanks to).", "先生のおかげで合格しました。", "Благодаря учителю я сдал экзамен."),
                ComparedItem("〜せいで", "Негативный результат, обвинение причины.", "Negative result (fault of).", "雨のせいで試合が中止になった。", "Из-за дождя матч отменили."),
            ),
            constraints = listOf(
                ConstraintRow("Позитивный итог / благодарность", listOf("〇", "×")),
                ConstraintRow("Негативный итог / жалоба", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_uchini_aidani",
            titleRu = "〜うちに vs 〜あいだに («пока не изменилось» vs «в период»)",
            titleEn = "〜うちに vs 〜あいだに",
            jlpt = 3,
            keywords = listOf("うち", "あいだ", "間"),
            items = listOf(
                ComparedItem("〜うちに", "Успеть сделать, пока состояние ещё длится (иначе станет поздно).", "While still in state (before it changes).", "熱いうちに食べてください。", "Ешьте, пока горячее!"),
                ComparedItem("〜あいだに", "Событие случилось в какой-то момент временного отрезка.", "During the time interval.", "寝ている間に雨が降った。", "Пока я спал, прошёл дождь."),
            ),
            constraints = listOf(
                ConstraintRow("Со срочностью («пока не остыло»)", listOf("〇", "×")),
                ConstraintRow("С чётким отрезком времени (夏休みの〜)", listOf("△", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_noni_keredo",
            titleRu = "〜のに vs 〜けれど / が («хотя» с досадой vs нейтральное «но»)",
            titleEn = "〜のに vs 〜けれど",
            jlpt = 4,
            keywords = listOf("のに", "けれど", "けど"),
            items = listOf(
                ComparedItem("〜のに", "Эмоция удивления, досады или упрёка («ведь старался, а всё равно…»).", "Unexpected/frustrated 'even though'.", "約束したのに来なかった。", "Хотя и обещал, так и не пришёл!"),
                ComparedItem("〜けれど / けど", "Нейтральное противопоставление или мягкое введение к просьбе.", "Neutral 'but' or soft opener.", "高いけど美味しいです。", "Дорого, но вкусно."),
            ),
            constraints = listOf(
                ConstraintRow("Просьба / приказ / план во 2-й части", listOf("×", "〇")),
                ConstraintRow("Выражение упрёка / досады о факте", listOf("〇", "△")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_tokoro_bakari",
            titleRu = "〜たところ vs 〜たばかり («прямо секунду назад» vs «недавно по ощущениям»)",
            titleEn = "〜たところ vs 〜たばかり",
            jlpt = 3,
            keywords = listOf("ところ", "ばかり"),
            items = listOf(
                ComparedItem("〜たところ", "Объективно только что (буквально секунды/минуты назад).", "Literally just finished moments ago.", "今、駅に着いたところです。", "Я только что (прямо сейчас) пришёл на станцию."),
                ComparedItem("〜たばかり", "Субъективно недавно (может быть и месяц назад, если ощущается свежо).", "Subjectively recently.", "先月日本に来たばかりです。", "Я только-только (в прошлом месяце) приехал в Японию."),
            ),
            constraints = listOf(
                ConstraintRow("Событие было неделю/месяц назад", listOf("×", "〇")),
                ConstraintRow("Перед существительным (〜のN)", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_koto_ga_aru",
            titleRu = "V-る ことがある vs V-た ことがある («бывает иногда» vs «есть опыт»)",
            titleEn = "V-る ことがある vs V-た ことがある",
            jlpt = 4,
            keywords = listOf("ことがある"),
            items = listOf(
                ComparedItem("V-る ことがある", "Регулярно/иногда случается.", "Sometimes happens.", "たまに朝ご飯を食べないことがあります。", "Иногда бывает, что я не завтракаю."),
                ComparedItem("V-た ことがある", "Личный жизненный опыт («мне доводилось…»).", "Have the experience of having done.", "富士山に登ったことがあります。", "Я (однажды) поднимался на Фудзи."),
            ),
            constraints = listOf(
                ConstraintRow("С наречиями たまに / 時々 («иногда»)", listOf("〇", "×")),
                ConstraintRow("С 一度 / 二回 («один раз в жизни»)", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_wakeganai_wakedewanai",
            titleRu = "〜わけがない vs 〜わけではない («не может быть» vs «не значит что»)",
            titleEn = "〜わけがない vs 〜わけではない",
            jlpt = 3,
            keywords = listOf("わけ"),
            items = listOf(
                ComparedItem("〜わけがない", "Полное отрицание возможности («да ни за что!»).", "There is no way that...", "彼が嘘をつくわけがない。", "Не может быть, чтобы он солгал!"),
                ComparedItem("〜わけではない", "Частичное отрицание («это вовсе не означает, что…»).", "It doesn't necessarily mean...", "甘いものが嫌いなわけではない。", "Не то чтобы я не любил сладкое (просто сейчас не хочу)."),
            ),
            constraints = listOf(
                ConstraintRow("Категоричное «это невозможно!»", listOf("〇", "×")),
                ConstraintRow("Мягкая оговорка «не совсем так»", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_must_vs_mustnot",
            titleRu = "〜なければならない vs 〜てはいけない vs 〜なくてもいい",
            titleEn = "Obligation vs Prohibition vs No need",
            jlpt = 5,
            keywords = listOf("なければ", "てはいけない", "なくてもいい"),
            items = listOf(
                ComparedItem("〜なければならない", "Обязанность («нужно / обязан сделать»).", "Must do.", "薬を飲まなければなりません。", "Нужно выпить лекарство."),
                ComparedItem("〜てはいけない", "Запрет («нельзя / запрещено»).", "Must not do.", "ここで写真を撮ってはいけません。", "Здесь нельзя фотографировать."),
                ComparedItem("〜なくてもいい", "Отсутствие необходимости («можно не делать»).", "Don't have to.", "明日は来なくてもいいです。", "Завтра можно не приходить."),
            ),
            constraints = listOf(
                ConstraintRow("Действие обязательно к выполнению", listOf("〇", "×", "×")),
                ConstraintRow("Действие запрещено", listOf("×", "〇", "×")),
                ConstraintRow("Разрешено НЕ делать", listOf("×", "×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_mama_ppanashi",
            titleRu = "〜まま vs 〜っぱなし (оставить состояние как есть)",
            titleEn = "〜まま vs 〜っぱなし",
            jlpt = 3,
            keywords = listOf("まま", "っぱなし"),
            items = listOf(
                ComparedItem("〜まま", "Нейтральное сохранение состояния («не снимая / как было»).", "Neutral 'as it is'.", "靴を履いたまま入りました。", "Вошёл прямо в обуви."),
                ComparedItem("〜っぱなし", "Негативный оттенок небрежности («бросил включённым!»).", "Careless/neglected state.", "電気をつけっぱなしで寝た。", "Уснул, оставив свет включённым."),
            ),
            constraints = listOf(
                ConstraintRow("С прилагательными (新しい〜 / 静かな〜)", listOf("〇", "×")),
                ConstraintRow("Упрёк в неаккуратности / забывчивости", listOf("△", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_monono_towaie",
            titleRu = "〜ものの vs 〜とはいえ (книжные «хотя / тем не менее»)",
            titleEn = "〜ものの vs 〜とはいえ",
            jlpt = 2,
            keywords = listOf("ものの", "とはいえ"),
            items = listOf(
                ComparedItem("〜ものの", "Признание факта, но результат не соответствует ожиданиям.", "Although X happened, reality falls short.", "本を買ったものの、まだ読んでいない。", "Книгу-то купил, но ещё не читал."),
                ComparedItem("〜とはいえ", "«Хоть и называется X, на деле не совсем…».", "Even though one says X...", "春とはいえ、まだ寒い。", "Хоть и весна, но всё ещё холодно."),
            ),
            constraints = listOf(
                ConstraintRow("Напрямую после существительного (春〜)", listOf("×", "〇")),
                ConstraintRow("После прошедшего глагола (買った〜)", listOf("〇", "△")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_bakari_dokoroka",
            titleRu = "〜ばかりか vs 〜どころか («не только А, но и Б» vs «куда там!»)",
            titleEn = "〜ばかりか vs 〜どころか",
            jlpt = 2,
            keywords = listOf("ばかりか", "どころか"),
            items = listOf(
                ComparedItem("〜ばかりか", "Усиление в ту же сторону: «мало того что А, так ещё и Б».", "Not only A, but even B.", "彼は英語ばかりか日本語も話せる。", "Он знает не только английский, но и японский."),
                ComparedItem("〜どころか", "Резкий контраст в противоположную сторону: «какое там А — наоборот Б!».", "Far from A, actually opposite B.", "休むどころか、残業ばかりだ。", "Какой там отдых — сплошные переработки!"),
            ),
            constraints = listOf(
                ConstraintRow("Оба факта А и Б истинны (накопление)", listOf("〇", "×")),
                ConstraintRow("Факт А опровергается противоположным Б", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_nikakete_niwatatte",
            titleRu = "〜にかけて vs 〜にわたって (протяжённость во времени и пространстве)",
            titleEn = "〜にかけて vs 〜にわたって",
            jlpt = 2,
            keywords = listOf("にかけて", "にわたって"),
            items = listOf(
                ComparedItem("〜にかけて", "Нечёткие границы «примерно от А до Б» (часто в прогнозах погоды).", "Fuzzy span from A through B.", "今夜から明日にかけて雨が降るでしょう。", "С вечера до завтра ожидается дождь."),
                ComparedItem("〜にわたって", "Охват ВСЕГО диапазона/срока целиком («на протяжении целых…»).", "Across the entire span/duration.", "10年にわたって研究を続けた。", "Продолжал исследования на протяжении целых 10 лет."),
            ),
            constraints = listOf(
                ConstraintRow("С конструкцией «от А до Б» (AからB〜)", listOf("〇", "×")),
                ConstraintRow("С длительностью (3日間〜 / 10年〜)", listOf("×", "〇")),
            ),
        ),
        // ---- Stage 5C: +16 DBJG high-frequency N5–N3 comparison groups (Total: 36) ----
        ComparisonGroup(
            id = "cmp_made_madeni",
            titleRu = "まで vs までに («вплоть до» vs «дедлайн к…»)",
            titleEn = "まで vs までに (Until vs By deadline)",
            jlpt = 5,
            keywords = listOf("まで", "までに"),
            items = listOf(
                ComparedItem("まで", "Непрерывное действие/состояние длится вплоть до указанного момента.", "Continuous state/action up until T.", "5時まで会社にいます。", "Буду в офисе (непрерывно) до 5 часов."),
                ComparedItem("までに", "Разовое действие должно завершиться НЕ ПОЗЖЕ дедлайна.", "One-time action completed by deadline T.", "5時までにレポートを出してください。", "Сдайте отчёт не позже 5 часов."),
            ),
            constraints = listOf(
                ConstraintRow("Длительный процесс (待つ / 働く / いる)", listOf("〇", "×")),
                ConstraintRow("Мгновенный дедлайн (返す / 出す / 帰る)", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_dake_shikanai",
            titleRu = "だけ vs しか〜ない («только» нейтрально vs «всего лишь, мало!»)",
            titleEn = "だけ vs しか〜ない (Only vs Nothing but)",
            jlpt = 5,
            keywords = listOf("だけ", "しか"),
            items = listOf(
                ComparedItem("だけ", "Нейтральное ограничение («только столько»); работает с утверждением и отрицанием.", "Neutral 'only'; works with affirmative.", "水だけ飲みます。", "Пью только воду (нейтрально)."),
                ComparedItem("しか〜ない", "Эмоция нехватки («всего лишь… больше ничего нет!»); ВСЕГДА требует отрицания.", "Emotional scarcity; requires negative verb.", "水しか飲みません。", "Не пью ничего, кроме воды (больше ничего)."),
            ),
            constraints = listOf(
                ConstraintRow("Утвердительный глагол в конце (飲みます)", listOf("〇", "×")),
                ConstraintRow("Подчёркивает нехватку («всего 100 иен!»)", listOf("△", "〇")),
                ConstraintRow("Вытесняет частицы は / が / を", listOf("△", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_no_koto",
            titleRu = "V-る の vs V-る こと (субстантивация глагола)",
            titleEn = "V-る の vs V-る こと (Nominalizers)",
            jlpt = 5,
            keywords = listOf("の", "こと"),
            items = listOf(
                ComparedItem("V-る の", "Живое, воспринимаемое чувствами, непосредственное действие (見る/聞く/待つ/忘れる).", "Direct sensory/immediate actions.", "歌を聞くのが好きです。", "Люблю слушать песни."),
                ComparedItem("V-る こと", "Абстрактный факт, речь, правило, опыт, определение в конце (〜ことです).", "Abstract fact, speech, definitions.", "私の趣味は写真を撮ることです。", "Моё хобби — фотографировать."),
            ),
            constraints = listOf(
                ConstraintRow("Перед глаголами восприятия (見る / 聞く / 待つ)", listOf("〇", "×")),
                ConstraintRow("В сказуемом «〜 — это …» (趣味は〜です)", listOf("×", "〇")),
                ConstraintRow("С 好き / 上手 / 難しい", listOf("〇", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_to_ya",
            titleRu = "と vs や (полный список vs неполный «и другие»)",
            titleEn = "と vs や (Exhaustive vs Non-exhaustive 'and')",
            jlpt = 5,
            keywords = listOf("と", "や", "など"),
            items = listOf(
                ComparedItem("A と B", "Исчерпывающий список: ровно A и B, больше никого/ничего.", "Complete exhaustive list.", "机の上に本とペンがあります。", "На столе книга и ручка (и всё)."),
                ComparedItem("A や B (など)", "Выборочный список: «A, B и тому подобное».", "Representative examples 'A, B, etc.'.", "箱の中に本やペンなどがあります。", "В коробке книги, ручки и прочее."),
            ),
            constraints = listOf(
                ConstraintRow("Сочетается с など («и так далее»)", listOf("×", "〇")),
                ConstraintRow("Перечисление точного количества (2 объекта)", listOf("〇", "×")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_noni_temo",
            titleRu = "〜のに vs 〜ても («хотя уже факт» vs «даже если»)",
            titleEn = "〜のに vs 〜ても (Even though vs Even if)",
            jlpt = 4,
            keywords = listOf("のに", "ても", "でも"),
            items = listOf(
                ComparedItem("〜のに", "Реальный свершившийся факт + удивление/досада.", "Actual realized fact + frustration.", "たくさん勉強したのに、不合格だった。", "Хотя я много учился, я не сдал!"),
                ComparedItem("〜ても", "Гипотетическое или повторяющееся условие («даже если…»); допустимы просьбы/воля.", "Hypothetical 'even if'; allows volition.", "雨が降っても、必ず行きます。", "Даже если пойдёт дождь, я обязательно пойду."),
            ),
            constraints = listOf(
                ConstraintRow("Гипотетическое будущее / обещание", listOf("×", "〇")),
                ConstraintRow("С вопросительным словом (いくら〜)", listOf("×", "〇")),
                ConstraintRow("Досада по поводу свершившегося факта", listOf("〇", "△")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_teiku_tekuru",
            titleRu = "〜ていく vs 〜てくる (вектор в пространстве и времени)",
            titleEn = "〜ていく vs 〜てくる (Away/Future vs Toward/Past-to-now)",
            jlpt = 4,
            keywords = listOf("ていく", "てくる"),
            items = listOf(
                ComparedItem("〜ていく", "Удаление от говорящего либо продолжение/нарастание в БУДУЩЕЕ.", "Moving away or continuing into future.", "これからどんどん暑くなっていきます。", "Отныне будет становиться всё жарче."),
                ComparedItem("〜てくる", "Приближение к говорящему, процесс ИЗ ПРОШЛОГО ДО СЕЙЧАС или «сходить и вернуться».", "Approaching, past-to-present, or 'go & return'.", "最近、日本語が分かってきました。", "В последнее время я начал понимать японский."),
            ),
            constraints = listOf(
                ConstraintRow("Изменение из прошлого к настоящему (今まで〜)", listOf("×", "〇")),
                ConstraintRow("Прогноз на будущее (これから〜)", listOf("〇", "×")),
                ConstraintRow("«Схожу куплю и вернусь» (ちょっと買って〜)", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_temiru_youtosuru",
            titleRu = "〜てみる vs 〜ようとする («попробовать из интереса» vs «пытаться с усилием»)",
            titleEn = "〜てみる vs 〜ようとする (Try & see vs Attempt)",
            jlpt = 4,
            keywords = listOf("てみる", "ようとする"),
            items = listOf(
                ComparedItem("〜てみる", "Сделать действие на пробу, чтобы посмотреть, каково это.", "Do X to see what happens.", "納豆を食べてみました。", "Попробовал натто (съел и узнал вкус)."),
                ComparedItem("〜ようとする", "Прилагать усилие (часто безуспешно) или «вот-вот собираться».", "Attempt (often failing) or be about to.", "ドアを開けようとしたが、開かなかった。", "Пытался открыть дверь, но она не открылась."),
            ),
            constraints = listOf(
                ConstraintRow("Само действие фактически выполнено", listOf("〇", "×")),
                ConstraintRow("«Как раз собирался выйти, когда…»", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_kamoshirenai_hazuda",
            titleRu = "〜かもしれない vs 〜はずだ vs 〜にちがいない (шкала уверенности)",
            titleEn = "〜かもしれない vs 〜はずだ vs 〜にちがいない (Certainty scale)",
            jlpt = 4,
            keywords = listOf("かもしれない", "はずだ", "にちがいない"),
            items = listOf(
                ComparedItem("〜かもしれない", "~30–50%: «возможно / может быть» (чистая вероятность).", "~40% possibility ('might').", "明日は雨が降るかもしれません。", "Завтра, возможно, пойдёт дождь."),
                ComparedItem("〜はずだ", "~80–90%: логическое ожидание на основе расписания/знаний.", "~85% logical expectation.", "もうすぐ電車が来るはずです。", "Поезд должен вот-вот прийти (по расписанию)."),
                ComparedItem("〜にちがいない", "~95%: сильная субъективная уверенность («наверняка!»).", "~95% strong conviction ('must be').", "犯人は彼にちがいない。", "Преступник — наверняка он!"),
            ),
            constraints = listOf(
                ConstraintRow("Сомнение «50 на 50»", listOf("〇", "×", "×")),
                ConstraintRow("Опора на объективный план/факт", listOf("△", "〇", "△")),
                ConstraintRow("Эмоциональная уверенность говорящего", listOf("×", "△", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_youninaru_kotoninaru",
            titleRu = "〜ようになる vs 〜ことになる (естественное изменение vs внешнее решение)",
            titleEn = "〜ようになる vs 〜ことになる (Come to be vs Be decided)",
            jlpt = 4,
            keywords = listOf("ようになる", "ことになる"),
            items = listOf(
                ComparedItem("〜ようになる", "Постепенное приобретение навыка/привычки (часто с потенциальной формой).", "Gradual change of ability or habit.", "漢字が読めるようになりました。", "Я научился (стал способен) читать кандзи."),
                ComparedItem("〜ことになる", "Принято решение извне, правило или итог обстоятельств («так решено»).", "External decision or rule.", "来月、大阪へ転勤することになりました。", "Решено, что в следующем месяце меня переведут в Осаку."),
            ),
            constraints = listOf(
                ConstraintRow("С потенциальным глаголом (話せる / 読める)", listOf("〇", "×")),
                ConstraintRow("Официальное решение компании / расписание", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_younisuru_kotonisuru",
            titleRu = "〜ようにする vs 〜ことにする (стараться регулярно vs принять твёрдое решение)",
            titleEn = "〜ようにする vs 〜ことにする (Make sure to vs Decide to)",
            jlpt = 4,
            keywords = listOf("ようにする", "ことにする"),
            items = listOf(
                ComparedItem("〜ようにする", "Прикладывать постоянные усилия, вырабатывать привычку («стараться…»).", "Make a conscious ongoing effort.", "毎日野菜を食べるようにしています。", "Стараюсь есть овощи каждый день."),
                ComparedItem("〜ことにする", "Принять конкретное волевое решение («я решил сделать X»).", "Make a definite personal decision.", "明日からジョギングを始めることにしました。", "Я решил начать бегать с завтрашнего дня."),
            ),
            constraints = listOf(
                ConstraintRow("Разовое решение о действии (コーヒーを飲むことにした). Для самого заказа говорят コーヒーにします", listOf("×", "〇")),
                ConstraintRow("Мягкий совет «постарайтесь не опаздывать»", listOf("〇", "×")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_yasui_nikui_zurai",
            titleRu = "〜やすい vs 〜にくい vs 〜づらい (лёгкость и психологическая трудность)",
            titleEn = "〜やすい vs 〜にくい vs 〜づらい (Easy vs Hard vs Awkward)",
            jlpt = 4,
            keywords = listOf("やすい", "にくい", "づらい"),
            items = listOf(
                ComparedItem("V-ます + やすい", "Легко делать физически или склонно происходить («легко ломается»).", "Easy to do or prone to happen.", "このペンはとても書きやすいです。", "Этой ручкой очень легко писать."),
                ComparedItem("V-ます + にくい", "Трудно физически/технически или редко происходит.", "Physically/technically hard to do.", "この字は小さくて読みにくいです。", "Эти буквы мелкие, их трудно читать."),
                ComparedItem("V-ます + づらい", "Трудно ПСИХОЛОГИЧЕСКИ, неловко или болезненно.", "Emotionally/psychologically awkward.", "先生には本当のことを言いづらい。", "Учителю неловко говорить правду."),
            ),
            constraints = listOf(
                ConstraintRow("Неодушевлённое свойство (壊れ〜 / 汚れ〜)", listOf("〇", "〇", "×")),
                ConstraintRow("Психологическая неловкость (言い〜 / 頼み〜)", listOf("×", "△", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_sou_appearance_vs_hearsay",
            titleRu = "V-ます + そうだ (выглядит) vs Простая форма + そうだ (говорят)",
            titleEn = "そうだ (Appearance) vs そうだ (Hearsay)",
            jlpt = 4,
            keywords = listOf("そうだ", "そうです"),
            items = listOf(
                ComparedItem("Основа + そうだ", "Впечатление глазами/интуицией («выглядит вкусным / вот-вот упадёт»).", "Looks like (direct impression).", "このケーキは美味しそうです。", "Этот торт выглядит вкусным."),
                ComparedItem("Простая форма + そうだ", "Передача услышанной информации («я слышал / в новостях сказали, что…»).", "I heard that... (hearsay).", "あの店は美味しいそうです。", "Говорят, в том ресторане вкусно."),
            ),
            constraints = listOf(
                ConstraintRow("С прилагательным いい → よさそうだ / いいそうだ", listOf("よさ〇", "いい〇")),
                ConstraintRow("Отрицание 美味しそうじゃない vs 美味しくないそうだ", listOf("снаружи", "внутри")),
                ConstraintRow("Указание источника (ニュースによると〜)", listOf("×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_keigo_sonkeigo_forms",
            titleRu = "おVになる vs V-られる vs особые глаголы (3 уровня Сонкэйго)",
            titleEn = "おVになる vs V-られる vs Special Honorifics",
            jlpt = 4,
            keywords = listOf("お〜になる", "られる", "いらっしゃる", "召し上がる"),
            items = listOf(
                ComparedItem("Особые глаголы", "Самый естественный и высокий Сонкэйго: いらっしゃる, おっしゃる, 召し上がる, ご覧になる.", "Highest natural honorifics.", "社長はもういらっしゃいました。", "Директор уже пришёл."),
                ComparedItem("お + V-ます + になる", "Уважительная форма для большинства глаголов без особой пары (у 1-морных не используется!).", "Standard honorific pattern.", "資料をお読みになりましたか。", "Вы ознакомились с материалами?"),
                ComparedItem("V-られる (пассив-кэйго)", "Лёгкое, современное, универсальное уважение в офисе и новостях (никогда не смешивать с お〜になる!).", "Lighter modern honorific passive.", "先生は明日、東京へ行かれます。", "Сэнсэй завтра едет в Токио."),
            ),
            constraints = listOf(
                ConstraintRow("Двойное кэйго (× お読みになられる)", listOf("×", "×", "×")),
                ConstraintRow("Короткие основы (見る / 寝る / 着る). Форму на られる можно спутать с потенциальной", listOf("〇 (ご覧になる)", "×", "△")),
                ConstraintRow("Сложные する-глаголы (参加される)", listOf("×", "×", "〇")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_tsumori_yotei",
            titleRu = "〜つもりだ vs 〜予定だ (личное намерение vs утверждённый план)",
            titleEn = "〜つもりだ vs 〜予定だ (Intention vs Schedule)",
            jlpt = 4,
            keywords = listOf("つもり", "予定"),
            items = listOf(
                ComparedItem("〜つもりだ", "Личное намерение говорящего («я собираюсь…»); в 3-м лице требует ようです/と言っています.", "Personal intention (1st person).", "夏休みに京都へ行くつもりです。", "Я собираюсь поехать в Киото на каникулах."),
                ComparedItem("〜予定だ", "Официальный или заранее расписанный план/график (подходит для 3-го лица и организаций).", "Fixed schedule (any subject).", "会議は3時に始まる予定です。", "Совещание запланировано на 3 часа."),
            ),
            constraints = listOf(
                ConstraintRow("Для расписания поездов / компаний", listOf("×", "〇")),
                ConstraintRow("С отрицанием «не собираюсь» (行かない〜)", listOf("〇", "△")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_bakari_dake",
            titleRu = "〜ばかり vs 〜だけ («сплошь / постоянно» vs «только»)",
            titleEn = "〜ばかり vs 〜だけ (Nothing but / Always vs Only)",
            jlpt = 4,
            keywords = listOf("ばかり", "だけ"),
            items = listOf(
                ComparedItem("〜ばかり", "Перебор или повторение одного и того же (часто с оттенком упрёка): «вечно играет!».", "Excessive repetition / nothing but.", "弟はゲームをしてばかりいます。", "Младший брат только и делает, что играет!"),
                ComparedItem("〜だけ", "Точное, нейтральное ограничение без упрёка.", "Exact neutral limit.", "1時間だけゲームをします。", "Поиграю ровно 1 час."),
            ),
            constraints = listOf(
                ConstraintRow("Точное число «только один» (一つ〜)", listOf("×", "〇")),
                ConstraintRow("«Вечно / сплошь одно и то же»", listOf("〇", "×")),
            ),
        ),
        ComparisonGroup(
            id = "cmp_ni_tsuite_ni_yoruto",
            titleRu = "〜について vs 〜によると vs 〜にとって (предложные связки N4+ → N3)",
            titleEn = "〜について vs 〜によると vs 〜にとって",
            jlpt = 3,
            keywords = listOf("について", "によると", "にとって"),
            items = listOf(
                ComparedItem("N について", "Тема обсуждения, книги или исследования («о / касательно N»).", "About / concerning N.", "日本の文化について調べています。", "Я изучаю информацию о японской культуре."),
                ComparedItem("N によると", "Источник информации («по данным N / согласно N» + そうだ/らしい).", "According to source N.", "天気予報によると、明日は晴れだそうです。", "По прогнозу погоды, завтра будет ясно."),
                ComparedItem("N にとって", "Точка зрения оценивающего («для N / с позиции N»).", "For N / from N's standpoint.", "私にとって、日本語の勉強は楽しいです。", "Для меня изучение японского — удовольствие."),
            ),
            constraints = listOf(
                ConstraintRow("В конце требуется そうだ / らしい", listOf("×", "〇", "×")),
                ConstraintRow("С глаголами 話す / 書く / 調べる", listOf("〇", "×", "×")),
                ConstraintRow("С оценочным прилагательным (大切だ / 難しい)", listOf("×", "×", "〇")),
            ),
        ),
    )

    /** Curated Bunpro-style Fill-in-the-Blank active production drills (N5–N2). */
    val fillBlankDrills: List<FillBlankQuestion> = listOf(
        FillBlankQuestion(
            id = "fb_1", jlpt = 5, grammarTitle = "に vs で (место действия)",
            beforeBlank = "毎日、図書館", afterBlank = "日本語を勉強します。",
            translationRu = "Каждый день я учу японский в библиотеке.",
            translationEn = "Every day I study Japanese at the library.",
            hintRu = "Частица места активного действия",
            acceptedAnswers = listOf("で"),
            commonTraps = mapOf("に" to "に используется для нахождения (いる/ある), а для активного действия 勉強する нужна частица で!"),
        ),
        FillBlankQuestion(
            id = "fb_2", jlpt = 5, grammarTitle = "〜ている (процесс)",
            beforeBlank = "今、猫がソファで寝", afterBlank = "。",
            translationRu = "Сейчас кот спит на диване (вежливо).",
            translationEn = "The cat is sleeping on the sofa right now (polite).",
            hintRu = "Вежливая длительная форма (〜ています)",
            acceptedAnswers = listOf("ています", "てます"),
            commonTraps = mapOf(
                "ている" to "Смысл верный, но здесь просили вежливый стиль → ています!",
                "ます" to "寝ます означает «лягу спать (будущее/привычка)», а «сейчас спит» — ています!",
            ),
        ),
        FillBlankQuestion(
            id = "fb_3", jlpt = 5, grammarTitle = "〜てください (просьба)",
            beforeBlank = "すみません、ここに名前を書い", afterBlank = "。",
            translationRu = "Извините, напишите здесь своё имя, пожалуйста.",
            translationEn = "Excuse me, please write your name here.",
            hintRu = "Вежливая просьба от 書く → 書い___",
            acceptedAnswers = listOf("てください", "て下さい"),
            commonTraps = mapOf("て" to "Слишком фамильярно для すみません! Добавьте ください → てください."),
        ),
        FillBlankQuestion(
            id = "fb_4", jlpt = 5, grammarTitle = "〜たい (желание)",
            beforeBlank = "来年、京都へ行き", afterBlank = "です。",
            translationRu = "В следующем году я хочу поехать в Киото.",
            translationEn = "Next year I want to go to Kyoto.",
            hintRu = "Суффикс желания (основа ます + ___)",
            acceptedAnswers = listOf("たい"),
            commonTraps = mapOf("ほしい" to "ほしい используется с существительными (本がほしい), а с глаголами — たい!"),
        ),
        FillBlankQuestion(
            id = "fb_5", jlpt = 4, grammarTitle = "〜たことがある (опыт)",
            beforeBlank = "私は一度も納豆を食べ", afterBlank = "。",
            translationRu = "Я ни разу не пробовал натто (вежливо).",
            translationEn = "I have never eaten natto.",
            hintRu = "Отрицательный опыт от 食べる: 食べ___",
            acceptedAnswers = listOf("たことがありません", "たことがないです"),
            commonTraps = mapOf("ることがありません" to "Для жизненного опыта всегда используется прошедшая た-форма: たことがありません!"),
        ),
        FillBlankQuestion(
            id = "fb_6", jlpt = 4, grammarTitle = "〜ために vs 〜ように",
            beforeBlank = "漢字が読める", afterBlank = "、毎日少しずつ練習しています。",
            translationRu = "Я тренируюсь понемногу каждый день, чтобы суметь читать кандзи.",
            translationEn = "I practice little by little every day so that I can read kanji.",
            hintRu = "Цель с потенциальным глаголом 読める («чтобы»)",
            acceptedAnswers = listOf("ように"),
            commonTraps = mapOf("ために" to "読める — потенциальная (неконтролируемая) форма! С ней используется ように, а не ために."),
        ),
        FillBlankQuestion(
            id = "fb_7", jlpt = 4, grammarTitle = "〜たら (условие + просьба)",
            beforeBlank = "駅に着い", afterBlank = "、メッセージをくださいね。",
            translationRu = "Когда приедешь на станцию, напиши мне, ладно?",
            translationEn = "When you arrive at the station, send me a message, okay?",
            hintRu = "Условие «когда приедешь», допускающее просьбу во 2-й части",
            acceptedAnswers = listOf("たら", "てから"),
            commonTraps = mapOf(
                "と" to "После と нельзя ставить просьбу (ください)! Используйте たら.",
                "ば" to "С просьбой для единичного будущего события естественнее всего たら.",
            ),
        ),
        FillBlankQuestion(
            id = "fb_8", jlpt = 4, grammarTitle = "〜ておく (заранее)",
            beforeBlank = "旅行の前に切符を買っ", afterBlank = "。",
            translationRu = "Куплю билет заранее перед поездкой (разг. / вежл.).",
            translationEn = "I'll buy the ticket in advance before the trip.",
            hintRu = "Подготовка заранее: 買っ___",
            acceptedAnswers = listOf("ておく", "ておきます", "とく", "ときます"),
            commonTraps = mapOf("てある" to "てある описывает уже готовый результат, а действие заранее — ておく / ておきます!"),
        ),
        FillBlankQuestion(
            id = "fb_9", jlpt = 3, grammarTitle = "〜おかげで vs 〜せいで",
            beforeBlank = "毎日復習した", afterBlank = "、テストに合格できました！",
            translationRu = "Благодаря тому что повторял каждый день, смог сдать тест!",
            translationEn = "Thanks to reviewing every day, I was able to pass the test!",
            hintRu = "Позитивная причина («благодаря»)",
            acceptedAnswers = listOf("おかげで", "お陰で"),
            commonTraps = mapOf("せいで" to "せいで используется только для плохих/нежелательных последствий! Для успеха — おかげで."),
        ),
        FillBlankQuestion(
            id = "fb_10", jlpt = 3, grammarTitle = "〜うちに (пока не изменилось)",
            beforeBlank = "料理が冷めない", afterBlank = "、どうぞ食べてください。",
            translationRu = "Ешьте, пожалуйста, пока еда не остыла!",
            translationEn = "Please eat before the food gets cold!",
            hintRu = "«Пока ещё не…» (V-ない + ___)",
            acceptedAnswers = listOf("うちに", "内に"),
            commonTraps = mapOf("あいだに" to "С отрицательным глаголом «пока не остыло» естественна конструкция うちに!"),
        ),
        FillBlankQuestion(
            id = "fb_11", jlpt = 3, grammarTitle = "〜はずだ (логическое ожидание)",
            beforeBlank = "鍵はテーブルの上に置いたから、そこにある", afterBlank = "だ。",
            translationRu = "Я положил ключ на стол, так что он должен быть там.",
            translationEn = "I put the key on the table, so it should be there.",
            hintRu = "Уверенное логическое ожидание",
            acceptedAnswers = listOf("はず", "筈"),
            commonTraps = mapOf("べき" to "べき означает моральный долг («следует»), а логическое ожидание — はず!"),
        ),
        FillBlankQuestion(
            id = "fb_12", jlpt = 2, grammarTitle = "〜どころか (резкий контраст)",
            beforeBlank = "漢字を書く", afterBlank = "、読むことさえ難しい。",
            translationRu = "Какое там писать кандзи — даже читать их трудно!",
            translationEn = "Far from writing kanji, even reading them is hard!",
            hintRu = "«Куда там / не то что…»",
            acceptedAnswers = listOf("どころか"),
            commonTraps = mapOf("ばかりか" to "ばかりか усиливает в ту же сторону («не только А, но и Б»), а резкий контраст — どころか!"),
        ),
    )

    fun findComparisonsForGrammar(titleJp: String, ruleJlpt: Int = 0): List<ComparisonGroup> {
        val cleaned = titleJp
            .replace("〜", "")
            .replace("~", "")
            .replace(Regex("\\([^)]*\\)|（[^）]*）"), "")
            .trim()
        val variants = cleaned.split("/", "／", "・", " ", "　").map { it.trim() }.filter { it.isNotEmpty() }

        return comparisons.filter { grp ->
            if (ruleJlpt in 1..5 && kotlin.math.abs(grp.jlpt - ruleJlpt) > 1) return@filter false
            grp.keywords.any { kw ->
                when {
                    kw.length == 1 -> variants.any { it == kw }
                    kw.length == 2 -> variants.any { it == kw || it.endsWith(kw) || it.startsWith(kw) }
                    else -> cleaned.contains(kw)
                }
            }
        }
    }

    fun evaluateFillAnswer(userRaw: String, question: FillBlankQuestion): FillEvaluation {
        val norm = KanaUtils.normalizeKanaAnswer(userRaw)
        if (norm.isEmpty()) {
            return FillEvaluation(false, "Введите ответ (можно латиницей — сработает встроенный IME).", "Enter an answer (Romaji IME supported).")
        }
        val accepted = question.acceptedAnswers.map { KanaUtils.normalizeKanaAnswer(it) }
        if (norm in accepted) {
            return FillEvaluation(true, "Отлично! Точное попадание в нюанс и форму.", "Spot-on! Exact nuance and form.")
        }
        // Check explicit Bunpro-style pedagogical traps (exact match for short 1-char traps like て)
        for ((trap, hint) in question.commonTraps) {
            val normTrap = KanaUtils.normalizeKanaAnswer(trap)
            val matched = if (normTrap.length <= 1) {
                norm == normTrap
            } else {
                norm == normTrap || norm.contains(normTrap)
            }
            if (matched) {
                return FillEvaluation(false, "Почти! $hint", "Close! $hint")
            }
        }
        return FillEvaluation(
            false,
            "Не совсем. Ожидалось: 「${question.acceptedAnswers.first()}». Карточка отправлена в 👻 Призраки для закрепления!",
            "Not quite. Expected: 「${question.acceptedAnswers.first()}」. Queued for 👻 Ghost Review!",
        )
    }

    /**
     * Generates a Bunpro-style Fill-in-the-Blank drill from any [GrammarPoint] using its [GrammarPoint.patternRegex]
     * (with clean title-variant fallback when regex doesn't match the example surface).
     * Extracts exact contextual Hiragana via [KuromojiMorphologicalEngine.extractKanaForSpan] so
     * Hiragana IME input is always graded accurately without corrupted character-by-character readings.
     */
    fun buildFillBlankQuestion(point: GrammarPoint): FillBlankQuestion? {
        if (point.examples.isEmpty()) return null
        val regex = if (point.patternRegex.isNotBlank()) runCatching { Regex(point.patternRegex) }.getOrNull() else null
        val titleVariants = point.titleJp
            .replace("〜", "")
            .replace("~", "")
            .replace(Regex("\\([^)]*\\)|（[^）]*）"), "")
            .split("/", "／", "・", " ", "　")
            .map { it.trim() }
            .filter { it.length in 1..16 }
            .sortedByDescending { it.length }

        for (ex in point.examples) {
            val jp = ex.jp.trim()
            if (jp.length < 4) continue

            var range: IntRange? = null
            if (regex != null) {
                val m = regex.find(jp)
                if (m != null && m.value.length in 1..18 && m.value.length < jp.length - 1) {
                    range = m.range
                }
            }
            if (range == null) {
                for (variant in titleVariants) {
                    val idx = jp.indexOf(variant)
                    if (idx >= 0 && variant.length < jp.length - 1) {
                        range = idx until (idx + variant.length)
                        break
                    }
                }
            }
            if (range == null) continue

            val matched = jp.substring(range)
            val before = jp.substring(0, range.first)
            val after = jp.substring(range.last + 1)
            val accepted = linkedSetOf(matched)
            if (KanaUtils.containsKanji(matched)) {
                val kanaForm = KuromojiMorphologicalEngine.extractKanaForSpan(jp, range, ex.reading)
                if (!kanaForm.isNullOrBlank() && kanaForm != matched && !KanaUtils.containsKanji(kanaForm)) {
                    accepted.add(kanaForm)
                }
            } else {
                val hira = KanaUtils.katakanaToHiragana(matched)
                if (hira != matched) accepted.add(hira)
            }

            val hintRu = buildString {
                append(point.summaryRu.ifBlank { point.summaryEn }.take(78))
                if (point.formation.isNotBlank()) {
                    append(" · ")
                    append(point.formation.take(36))
                }
            }

            return FillBlankQuestion(
                id = "auto_${point.id}",
                jlpt = point.jlpt.coerceIn(1, 5),
                grammarTitle = point.titleJp,
                beforeBlank = before,
                afterBlank = after,
                translationRu = ex.ru.ifBlank { ex.en },
                translationEn = ex.en.ifBlank { ex.ru },
                hintRu = hintRu,
                acceptedAnswers = accepted.toList(),
                sourceGrammarId = point.id,
            )
        }
        return null
    }

    /** Combines curated trap-aware drills with auto-generated drills across all loaded grammar points. */
    fun buildFullFillBlankBank(points: List<GrammarPoint>): List<FillBlankQuestion> {
        val seenSentences = HashSet<String>()
        val result = ArrayList<FillBlankQuestion>(fillBlankDrills.size + points.size)
        for (q in fillBlankDrills) {
            val full = "${q.beforeBlank}${q.acceptedAnswers.firstOrNull().orEmpty()}${q.afterBlank}"
            seenSentences.add(full)
            result.add(q)
        }
        for (pt in points) {
            val auto = buildFillBlankQuestion(pt) ?: continue
            val full = "${auto.beforeBlank}${auto.acceptedAnswers.first()}${auto.afterBlank}"
            if (seenSentences.add(full)) {
                result.add(auto)
            }
        }
        return result
    }
}
