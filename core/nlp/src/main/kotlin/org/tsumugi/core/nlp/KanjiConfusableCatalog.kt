package org.tsumugi.core.nlp

/**
 * KKLC-inspired curated catalog of visually confusable Kanji twins/families across JLPT N5–N4
 * with concise Russian visual differentiation cues so learners distinguish traps immediately
 * inside lessons and kanji detail sheets.
 */
object KanjiConfusableCatalog {

    data class ConfusableGroup(
        val chars: List<String>,
        val tipRu: String,
    )

    val groups: List<ConfusableGroup> = listOf(
        ConfusableGroup(listOf("待", "持", "特", "時"), "Общая правая часть 寺 (храм): 待 — «шаги» 彳 (ждать), 持 — «рука» 扌 (держать), 特 — «корова» 牜 (особый), 時 — «солнце» 日 (время)."),
        ConfusableGroup(listOf("貸", "借"), "貸 (давать в долг) — внизу «раковина-деньги» 貝; 借 (брать в долг) — слева «человек» 亻."),
        ConfusableGroup(listOf("開", "閉", "間", "聞", "問"), "Рамка «ворота» 門: 開 — открыть (руки снимают засов), 閉 — закрыть (талант 才), 間 — промежуток (солнце 日), 聞 — слушать (ухо 耳), 問 — спрашивать (рот 口)."),
        ConfusableGroup(listOf("売", "買", "読"), "売 (продавать) — сверху «самурай» 士; 買 (покупать) — сверху «сеть» 罒 + деньги 貝; 読 (читать) — слева «слова» 言."),
        ConfusableGroup(listOf("午", "牛"), "У 午 (полдень) верхняя палочка НЕ торчит над крышкой; у 牛 (корова) — «рог» торчит вверх!"),
        ConfusableGroup(listOf("体", "休"), "Человек 亻 + дерево 木 = 休 (отдыхать под деревом); 亻 + корень 本 = 体 (тело — основа человека)."),
        ConfusableGroup(listOf("犬", "太", "大"), "大 (большой) — без точек; 犬 (собака) — точка сверху справа (ухо); 太 (толстый) — точка внизу."),
        ConfusableGroup(listOf("日", "目", "白", "自"), "日 (солнце) — 1 перекладина; 目 (глаз) — 2 перекладины; 白 (белый) — капля сверху над 日; 自 (сам) — капля над 目."),
        ConfusableGroup(listOf("右", "左", "石"), "右 (право) — внизу «рот» 口 (правой рукой едят); 左 (лево) — «работа» 工; 石 (камень) — левая черта не перечёркивает верх."),
        ConfusableGroup(listOf("入", "人"), "人 (человек) — левая черта длиннее сверху; 入 (входить) — правая черта выступает сверху влево."),
        ConfusableGroup(listOf("千", "干", "十"), "十 (десять) — прямой крест; 千 (тысяча) — верхний штрих скошен; 干 (сушить) — две горизонтали."),
        ConfusableGroup(listOf("末", "未"), "末 (конец) — ВЕРХНЯЯ черта длиннее; 未 (ещё не) — верхняя черта короче (росток ещё не вырос)."),
        ConfusableGroup(listOf("土", "士"), "土 (земля) — НИЖНЯЯ черта длиннее (устойчивая почва); 士 (воин/специалист) — ВЕРХНЯЯ черта шире (широкие плечи)."),
        ConfusableGroup(listOf("今", "令"), "今 (сейчас) — внутри горизонтальная черта и угол ラ; 令 (приказ) — капля под крышей и косая печать マ."),
        ConfusableGroup(listOf("鳥", "島"), "鳥 (птица) — внизу 4 точки (лапки/перья); 島 (остров) — внизу «гора» 山 (птица отдыхает на горном острове)."),
        ConfusableGroup(listOf("晴", "清", "静", "青"), "Фонетик 青 (синий, чтение セイ): 晴 — солнце 日 (ясно), 清 — вода 氵 (чистый), 静 — справа элемент 争 (тихий)."),
        ConfusableGroup(listOf("作", "昨", "借"), "作 (делать) — человек 亻; 昨 (вчера) — солнце/день 日; 借 (занимать) — человек 亻 + давно 昔."),
        ConfusableGroup(listOf("住", "注", "主"), "主 (хозяин/главный); 住 (жить) — человек 亻; 注 (наливать/внимание) — вода 氵."),
        ConfusableGroup(listOf("泳", "永"), "永 (вечность); 泳 (плавать) — добавляется радикал воды 氵 слева."),
        ConfusableGroup(listOf("記", "起", "紀"), "記 (запись) — слова 言; 起 (вставать) — бежать 走; 紀 (эпоха) — нить 糸."),
        ConfusableGroup(listOf("運", "連", "遠"), "Дорога 辶: 運 (нести/удача) — армия 軍; 連 (вести с собой) — повозка 車; 遠 (далёкий) — 袁."),
        ConfusableGroup(listOf("使", "便"), "使 (использовать) — 亻 + 吏; 便 (удобный/почта) — 亻 + 更."),
        ConfusableGroup(listOf("者", "都", "暑", "煮"), "База 者 (человек): 都 (столица) — город 阝 справа; 暑 (жаркий) — солнце 日 сверху; 煮 (варить) — огонь 灬 снизу."),
        ConfusableGroup(listOf("集", "進", "準"), "Птичка 隹: 集 (собираться) — птицы на дереве 木; 進 (двигаться вперёд) — дорога 辶; 準 (подготовка/стандарт) — вода 氵 + 十."),
        ConfusableGroup(listOf("試", "式", "験"), "式 (стиль/церемония); 試 (пробовать) — слова 言 + 式; 験 (испытание) — лошадь 馬 + 㑒."),
        ConfusableGroup(listOf("軽", "経"), "軽 (лёгкий) — повозка 車; 経 (проходить/экономика) — нить 糸."),
        ConfusableGroup(listOf("配", "酒"), "酒 (сакэ/алкоголь) — вода 氵 + кувшин 酉; 配 (раздавать) — кувшин 酉 + 己."),
        ConfusableGroup(listOf("飲", "飯", "館"), "Радикал «еда» 食 слева: 飲 (пить) — зевающий человек 欠; 飯 (рис/еда) — 反; 館 (здание) — 官."),
        ConfusableGroup(listOf("習", "羽", "翌"), "羽 (крылья); 習 (учиться) — крылья над белым 白 (птенец учится летать); 翌 (следующий день) — крылья над 立."),
        ConfusableGroup(listOf("銀", "根", "限"), "База 艮: 銀 (серебро/банк) — металл 金; 根 (корень) — дерево 木; 限 (предел) — склон 阝."),
        ConfusableGroup(listOf("転", "伝"), "転 (крутиться/падать) — колесо 車; 伝 (передавать весть) — человек 亻."),
        ConfusableGroup(listOf("建", "健"), "建 (строить) — длинный шаг 廴 + кисть 聿; 健 (здоровый) — человек 亻 + 建."),
        ConfusableGroup(listOf("答", "合", "会"), "合 (подходить/соединять); 答 (ответ) — бамбук 竹 сверху; 会 (встреча) — под крышей «облако» 云."),
        ConfusableGroup(listOf("黒", "墨", "里"), "里 (деревня); 黒 (чёрный) — огонь 灬 внизу (сажа); 墨 (тушь) — чёрный + земля 土."),
    )

    private val indexByChar: Map<String, List<ConfusableGroup>> by lazy {
        val map = HashMap<String, MutableList<ConfusableGroup>>()
        for (g in groups) {
            for (ch in g.chars) {
                map.getOrPut(ch) { mutableListOf() }.add(g)
            }
        }
        map
    }

    /** Returns confusable look-alike groups containing [literal], if any. */
    fun groupsFor(literal: String): List<ConfusableGroup> = indexByChar[literal].orEmpty()

    /** Returns distinct twin kanji literals (excluding [literal] itself). */
    fun twinsFor(literal: String): List<String> =
        groupsFor(literal).flatMap { it.chars }.filter { it != literal }.distinct()
}
