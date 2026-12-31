package org.tsumugi.core.dictionary

/**
 * Structured display representation for Russian dictionary definitions (including Warodai entries).
 *
 * Preserves 100% of the underlying dictionary text while:
 * 1. Surfacing a concise modern Russian usage hint for high-frequency modern words where
 *    mid-20th-century dictionary senses list an older/secondary meaning first.
 * 2. Splitting dense semicolon-separated articles into readable senses with extracted register tags.
 */
data class ParsedSense(
    val text: String,
    val tags: List<String> = emptyList(),
)

data class StructuredRussianGloss(
    val modernHint: String?,
    val senses: List<ParsedSense>,
)

object WarodaiGlossFormatter {
    private val REGISTER_TAG_REGEX = Regex(
        """\(((?:прост|разг|кн|книжн|уст|перен|вежл|скромн|груб|вульг|поэт|диал|детск|сокр|спорт|муз|мед|анат|бот|зоол|мат|юр|эк|воен|ист|геогр|будд|эпист|тех|комп)\.?)\)""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Curated modern head-gloss overlay for frequent modern loanwords and everyday Japanese words
     * where classic Warodai entries lead with dated or secondary senses.
     * Shown alongside — NEVER replacing — the full Warodai article.
     */
    internal val MODERN_HEAD_HINTS: Map<String, String> = mapOf(
        "アイス" to "мороженое; холодный напиток со льдом (айс-кофе и др.)",
        "アイスクリーム" to "мороженое",
        "アニメ" to "аниме, японская анимация",
        "アプリ" to "мобильное приложение, программа",
        "スマホ" to "смартфон",
        "スマートフォン" to "смартфон",
        "パソコン" to "персональный компьютер, ноутбук",
        "ネット" to "интернет, сеть",
        "インターネット" to "интернет",
        "サイト" to "веб-сайт",
        "ブログ" to "блог",
        "アカウント" to "аккаунт, учётная запись",
        "パスワード" to "пароль",
        "メール" to "электронная почта, письмо",
        "メッセージ" to "сообщение",
        "データ" to "данные, файлы",
        "システム" to "система",
        "ソフト" to "программное обеспечение; мягкий (о мороженом)",
        "ハード" to "аппаратное обеспечение; тяжёлый, напряжённый",
        "オンライン" to "онлайн, в сети",
        "オフライン" to "офлайн, без интернета",
        "ゲーム" to "видеоигра, игра",
        "カフェ" to "кафе, кофейня",
        "コンビニ" to "комбини (круглосуточный мини-маркет)",
        "バイト" to "подработка, временная работа (сокр. от アルバイト)",
        "マンション" to "многоквартирный жилой дом (современный, не особняк)",
        "アパート" to "небольшой двухэтажный многоквартирный дом",
        "スマート" to "стройный, подтянутый; стильный; «умный» (о технике)",
        "エアコン" to "кондиционер (сплит-система)",
        "リモコン" to "пульт дистанционного управления",
        "テレビ" to "телевизор, телевидение",
        "ドラマ" to "телесериал (дорама); драма",
        "ニュース" to "новости",
        "カメラ" to "фотоаппарат, камера",
        "ビデオ" to "видео, видеозапись",
        "ケーキ" to "торт, пирожное",
        "ラーメン" to "рамэн (японская лапша в бульоне)",
        "カレー" to "японское карри",
        "サラダ" to "салат",
        "ジュース" to "сок, сладкий напиток",
        "ビール" to "пиво",
        "ワイン" to "вино",
        "ホテル" to "отель, гостиница",
        "トイレ" to "туалет, уборная",
        "エレベーター" to "лифт",
        "エスカレーター" to "эскалатор",
        "ビル" to "многоэтажное офисное или торговое здание",
        "デパート" to "универмаг",
        "スーパー" to "супермаркет",
        "レジ" to "касса (в магазине)",
        "レシート" to "кассовый чек",
        "ポイント" to "бонусные баллы; ключевой момент",
        "カード" to "банковская / дисконтная карта; карточка",
        "キャッシュレス" to "безналичная оплата",
        "サービス" to "сервис; бесплатное дополнение от заведения",
        "デザイン" to "дизайн, оформление",
        "レベル" to "уровень (навыка, сложности)",
        "バランス" to "баланс, равновесие",
        "ストレス" to "стресс",
        "イメージ" to "образ, впечатление, представление",
        "チャンス" to "шанс, удачная возможность",
        "チャレンジ" to "вызов, попытка попробовать себя",
        "スケジュール" to "расписание, график",
        "カレンダー" to "календарь",
        "アルバム" to "фотоальбом; музыкальный альбом",
        "コンサート" to "концерт",
        "スポーツ" to "спорт",
        "サッカー" to "футбол",
        "テニス" to "теннис",
        "バスケットボール" to "баскетбол",
        "バレー" to "волейбол; балет",
        "ジム" to "тренажёрный зал, фитнес-клуб",
        "ダイエット" to "диета, похудение",
        "ファッション" to "мода, стиль одежды",
        "ブランド" to "бренд, марка",
        "スタイル" to "фигура, телосложение; стиль",
        "テンション" to "настроение, эмоциональный подъём (в японском — не «напряжение»)",
        "マイペース" to "в своём собственном темпе",
        "プラス" to "плюс, преимущество",
        "マイナス" to "минус, недостаток",
        "メリット" to "преимущество, выгода",
        "デメリット" to "недостаток, минус",
        "リスク" to "риск",
        "コスト" to "затраты, себестоимость",
        "キャリア" to "карьера; мобильный оператор",
        "リモート" to "удалённая работа, дистанционный формат",
        "フリーランス" to "фрилансер, самозанятый",
        "プロジェクト" to "проект",
        "プレゼン" to "презентация",
        "ミーティング" to "рабочая встреча, планёрка",
        "メンバー" to "участник команды, член группы",
        "リーダー" to "лидер, руководитель",
        "スタッフ" to "персонал, сотрудники",
        "コメント" to "комментарий, отзыв",
        "シェア" to "делиться (в соцсетях, едой, жильём); доля рынка",
        "フォロー" to "подписка (в соцсетях); поддержка, подстраховка коллеги",
        "チェック" to "проверка; клетчатый узор",
        "クリア" to "прохождение (уровня/задачи); прозрачный",
        "キャンセル" to "отмена (брони, заказа)",
        "トラブル" to "проблема, сбой, неприятность",
        "ミス" to "ошибка, промах",
        "アウト" to "нарушение, недопустимо; аут",
        "セーフ" to "успел в последний момент, допустимо; сейф",
        "パターン" to "схема, шаблон, типовой вариант",
        "テーマ" to "тема",
        "ジャンル" to "жанр, категория",
        "エピソード" to "история из жизни, эпизод",
        "キャラクター" to "персонаж, герой",
        "シリーズ" to "серия (книг, игр, фильмов)",
        "グッズ" to "мерч, фанатские товары, аксессуары",
        "カフェラテ" to "кофе латте",
        "パン" to "хлеб, выпечка",
        "コーヒー" to "кофе",
        "珈琲" to "кофе",
        "ヤバい" to "крутой / жуткий / опасный (многозначный разговорный усилитель)",
        "やばい" to "крутой / жуткий / опасный (многозначный разговорный усилитель)",
        "エモい" to "трогательный, атмосферный, вызывающий ностальгию",
        "推す" to "горячо поддерживать (любимого артиста/персонажа); рекомендовать",
        "推し" to "любимчик, фаворит (артист, персонаж, увлечение)",
    )

    fun format(expression: String, reading: String, rawGlossRu: String): StructuredRussianGloss {
        val hint = MODERN_HEAD_HINTS[expression] ?: MODERN_HEAD_HINTS[reading]
        val trimmed = rawGlossRu.trim()
        if (trimmed.isEmpty()) {
            return StructuredRussianGloss(modernHint = hint, senses = emptyList())
        }
        val rawParts = trimmed.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        val senses = rawParts.map { part ->
            val tags = REGISTER_TAG_REGEX.findAll(part).map { it.groupValues[1].lowercase().trimEnd('.') }.distinct().toList()
            val cleaned = REGISTER_TAG_REGEX.replace(part, "").replace(Regex("\\s{2,}"), " ").trim(' ', ',', ';')
            ParsedSense(
                text = cleaned.ifEmpty { part },
                tags = tags,
            )
        }
        // Avoid duplicating the hint if the first Warodai sense already begins with the exact same core word
        val dedupedHint = hint?.takeUnless { h ->
            val firstWord = h.substringBefore(';').substringBefore(',').trim().lowercase()
            senses.firstOrNull()?.text?.lowercase()?.startsWith(firstWord) == true
        }
        return StructuredRussianGloss(modernHint = dedupedHint, senses = senses)
    }
}
