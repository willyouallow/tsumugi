package org.tsumugi.core.nlp

/**
 * Curated JLPT N5–N3 Japanese Intransitive (自動詞 · が) ↔ Transitive (他動詞 · を) verb pairs
 * with authentic everyday mini-phrases so learners internalize particle pairing immediately
 * across Dictionary, Reader Popup, FSRS card back, and the 2-button Transitivity Blitz drill.
 */
object TransitivityPairsCatalog {

    data class TransitivityPair(
        val id: String,
        val jlpt: Int,
        val intransitiveKanji: String,
        val intransitiveReading: String,
        val intransitiveMeaningRu: String,
        val intransitivePhraseJp: String,
        val intransitivePhraseRu: String,
        val transitiveKanji: String,
        val transitiveReading: String,
        val transitiveMeaningRu: String,
        val transitivePhraseJp: String,
        val transitivePhraseRu: String,
    )

    data class PairMatch(
        val pair: TransitivityPair,
        val isTransitive: Boolean,
    ) {
        val partnerKanji: String get() = if (isTransitive) pair.intransitiveKanji else pair.transitiveKanji
        val partnerReading: String get() = if (isTransitive) pair.intransitiveReading else pair.transitiveReading
        val partnerMeaningRu: String get() = if (isTransitive) pair.intransitiveMeaningRu else pair.transitiveMeaningRu
        val partnerPhraseJp: String get() = if (isTransitive) pair.intransitivePhraseJp else pair.transitivePhraseJp
        val selfPhraseJp: String get() = if (isTransitive) pair.transitivePhraseJp else pair.intransitivePhraseJp
    }

    enum class PosTransitivity {
        INTRANSITIVE,
        TRANSITIVE,
        BOTH,
        NONE,
    }

    val pairs: List<TransitivityPair> = listOf(
        // === JLPT N5 Core Pairs ===
        TransitivityPair("tr_aku_akeru", 5, "開く", "あく", "открываться", "ドアが開く", "Дверь открывается", "開ける", "あける", "открывать", "ドアを開ける", "Открывать дверь"),
        TransitivityPair("tr_shimaru_shimeru", 5, "閉まる", "しまる", "закрываться", "窓が閉まる", "Окно закрывается", "閉める", "しめる", "закрывать", "窓を閉める", "Закрывать окно"),
        TransitivityPair("tr_tsuku_tsukeru", 5, "点く", "つく", "загораться / включаться", "電気がつく", "Свет включается", "点ける", "つける", "включать (свет)", "電気をつける", "Включать свет"),
        TransitivityPair("tr_kieru_kesu", 5, "消える", "きえる", "гаснуть / исчезать", "電気が消える", "Свет гаснет", "消す", "けす", "выключать / стирать", "電気を消す", "Выключать свет"),
        TransitivityPair("tr_hairu_ireru", 5, "入る", "はいる", "входить / помещаться", "かばんに本が入る", "Книга помещается в сумку", "入れる", "いれる", "класть внутрь / наливать", "かばんに本を入れる", "Класть книгу в сумку"),
        TransitivityPair("tr_deru_dasu", 5, "出る", "でる", "выходить", "猫が出る", "Кот выходит", "出す", "だす", "вынимать / отправлять", "手紙を出す", "Отправлять письмо"),
        TransitivityPair("tr_hajimaru_hajimeru", 5, "始まる", "はじまる", "начинаться", "授業が始まる", "Урок начинается", "始める", "はじめる", "начинать", "授業を始める", "Начинать урок"),
        TransitivityPair("tr_owaru_oeru", 5, "終わる", "おわる", "заканчиваться", "仕事が終わる", "Работа заканчивается", "終える", "おえる", "завершать", "仕事を終える", "Завершать работу"),
        TransitivityPair("tr_tomaru_tomeru", 5, "止まる", "とまる", "останавливаться", "バスが止まる", "Автобус останавливается", "止める", "とめる", "останавливать / парковать", "車を止める", "Останавливать машину"),
        TransitivityPair("tr_noru_noseru", 5, "乗る", "のる", "садиться (в транспорт)", "電車に乗る", "Садиться в поезд", "乗せる", "のせる", "подвозить / класть наверх", "友達を車に乗せる", "Подвезти друга на машине"),
        TransitivityPair("tr_oriru_orosu", 5, "降りる", "おりる", "сходить / выходить", "駅で降りる", "Выходить на станции", "降ろす", "おろす", "спускать / высаживать / снимать (деньги)", "荷物を降ろす", "Спускать багаж"),
        TransitivityPair("tr_kakaru_kakeru", 5, "掛かる", "かかる", "висеть / требоваться", "壁に絵が掛かる", "Картина висит на стене", "掛ける", "かける", "вешать / звонить", "壁に絵を掛ける", "Вешать картину на стену"),
        TransitivityPair("tr_narabu_naraberu", 5, "並ぶ", "ならぶ", "выстраиваться в ряд", "店に人が並ぶ", "Люди стоят в очереди", "並べる", "ならべる", "расставлять в ряд", "お皿を並べる", "Расставлять тарелки"),
        TransitivityPair("tr_tatsu_tateru", 5, "立つ", "たつ", "стоять / вставать", "人が立つ", "Человек встаёт", "立てる", "たてる", "ставить вертикально / строить план", "計画を立てる", "Составлять план"),
        TransitivityPair("tr_neru_nekaseru", 5, "寝る", "ねる", "ложиться спать", "子供が寝る", "Ребёнок засыпает", "寝かせる", "ねかせる", "укладывать спать", "子供を寝かせる", "Укладывать ребёнка"),
        TransitivityPair("tr_okiru_okosu", 5, "起きる", "おきる", "просыпаться / случаться", "朝七時に起きる", "Просыпаться в 7 утра", "起こす", "おこす", "будить / вызывать", "弟を起こす", "Будить младшего брата"),
        TransitivityPair("tr_kaeru_kaesu", 5, "帰る", "かえる", "возвращаться домой", "家に帰る", "Возвращаться домой", "帰す", "かえす", "отпускать домой", "社員を早く帰す", "Отпускать сотрудников пораньше"),
        TransitivityPair("tr_wataru_watasu", 5, "渡る", "わたる", "переходить / переправляться", "橋を渡る", "Переходить мост", "渡す", "わたす", "передавать в руки", "鍵を渡す", "Передавать ключ"),
        TransitivityPair("tr_kireru_kiru", 5, "切れる", "きれる", "рваться / заканчиваться", "電池が切れる", "Батарейка садится", "切る", "きる", "резать / выключать", "パンを切る", "Резать хлеб"),
        TransitivityPair("tr_nakunaru_nakusu", 5, "なくなる", "なくなる", "пропадать / заканчиваться", "時間がなくなる", "Время заканчивается", "なくす", "なくす", "терять", "財布をなくす", "Терять кошелёк"),

        // === JLPT N4 Core Pairs ===
        TransitivityPair("tr_kawaru_kaeru", 4, "変わる", "かわる", "меняться", "予定が変わる", "Расписание меняется", "変える", "かえる", "менять", "予定を変える", "Менять расписание"),
        TransitivityPair("tr_kimaru_kimeru", 4, "決まる", "きまる", "решаться / определяться", "日程が決まる", "Дата определена", "決める", "きめる", "решать / выбирать", "日程を決める", "Выбирать дату"),
        TransitivityPair("tr_atsumaru_atsumeru", 4, "集まる", "あつまる", "собираться", "駅前に人が集まる", "Люди собираются у станции", "集める", "あつめる", "собирать", "切手を集める", "Собирать марки"),
        TransitivityPair("tr_mitsukaru_mitsukeru", 4, "見つかる", "みつかる", "находиться (само)", "鍵が見つかる", "Ключ находится", "見つける", "みつける", "находить", "鍵を見つける", "Находить ключ"),
        TransitivityPair("tr_kowareru_kowasu", 4, "壊れる", "こわれる", "ломаться", "パソコンが壊れる", "Компьютер ломается", "壊す", "こわす", "ломать", "おもちゃを壊す", "Ломать игрушку"),
        TransitivityPair("tr_wareru_waru", 4, "割れる", "われる", "разбиваться (стекло)", "コップが割れる", "Стакан разбивается", "割る", "わる", "разбивать / делить", "卵を割る", "Разбивать яйцо"),
        TransitivityPair("tr_oreru_oru", 4, "折れる", "おれる", "ломаться (ветка/кость)", "枝が折れる", "Ветка ломается", "折る", "おる", "ломать / складывать (оригами)", "紙を折る", "Складывать бумагу"),
        TransitivityPair("tr_yabureru_yaburu", 4, "破れる", "やぶれる", "рваться (бумага/ткань)", "袋が破れる", "Пакет рвётся", "破る", "やぶる", "рвать / нарушать", "約束を破る", "Нарушать обещание"),
        TransitivityPair("tr_yogoreru_yogosu", 4, "汚れる", "よごれる", "пачкаться", "シャツが汚れる", "Рубашка пачкается", "汚す", "よごす", "пачкать", "服を汚す", "Пачкать одежду"),
        TransitivityPair("tr_ochiru_otosu", 4, "落ちる", "おちる", "падать", "葉が落ちる", "Листья падают", "落とす", "おとす", "ронять", "スマホを落とす", "Ронять смартфон"),
        TransitivityPair("tr_agaru_ageru", 4, "上がる", "あがる", "подниматься / расти", "値段が上がる", "Цена растёт", "上げる", "あげる", "поднимать", "手を上げる", "Поднимать руку"),
        TransitivityPair("tr_sagaru_sageru", 4, "下がる", "さがる", "опускаться / снижаться", "熱が下がる", "Температура спадает", "下げる", "さげる", "опускать / снижать", "音量を下げる", "Убавлять громкость"),
        TransitivityPair("tr_tsuzuku_tsuzukeru", 4, "続く", "つづく", "продолжаться", "雨が続く", "Дождь продолжается", "続ける", "つづける", "продолжать", "勉強を続ける", "Продолжать учёбу"),
        TransitivityPair("tr_naoru_naosu", 4, "治る", "なおる", "выздоравливать / заживать", "風邪が治る", "Простуда проходит", "治す", "なおす", "лечить", "病気を治す", "Лечить болезнь"),
        TransitivityPair("tr_naoru2_naosu2", 4, "直る", "なおる", "чини́ться / исправляться", "時計が直る", "Часы починились", "直す", "なおす", "чинить / исправлять", "間違いを直す", "Исправлять ошибку"),
        TransitivityPair("tr_katazuku_katazukeru", 4, "片付く", "かたづく", "прибираться / улаживаться", "部屋が片付く", "В комнате убрано", "片付ける", "かたづける", "убирать / наводить порядок", "机を片付ける", "Убирать на столе"),
        TransitivityPair("tr_tatsu2_tateru2", 4, "建つ", "たつ", "строиться / возводиться", "新しいビルが建つ", "Строится новое здание", "建てる", "たてる", "строить", "家を建てる", "Строить дом"),
        TransitivityPair("tr_fueru_fuyasu", 4, "増える", "ふえる", "увеличиваться", "観光客が増える", "Туристов становится больше", "増やす", "ふやす", "увеличивать", "貯金を増やす", "Увеличивать сбережения"),
        TransitivityPair("tr_heru_herasu", 4, "減る", "へる", "уменьшаться", "体重が減る", "Вес снижается", "減らす", "へらす", "уменьшать", "ごみを減らす", "Сокращать мусор"),
        TransitivityPair("tr_waku_wakasu", 4, "沸く", "わく", "кипеть / закипать", "お湯が沸く", "Вода закипает", "沸かす", "わかす", "кипятить", "お湯を沸かす", "Кипятить воду"),
        TransitivityPair("tr_yakeru_yaku", 4, "焼ける", "やける", "печься / загорать", "パンが焼ける", "Хлеб печётся", "焼く", "やく", "печь / жарить", "魚を焼く", "Жарить рыбу"),
        TransitivityPair("tr_nieru_niru", 4, "煮える", "にえる", "вариться / тушиться", "野菜が煮える", "Овощи сварились", "煮る", "にる", "варить / тушить", "豆を煮る", "Варить бобы"),
        TransitivityPair("tr_kawaku_kawakasu", 4, "乾く", "かわく", "сохнуть", "洗濯物が乾く", "Бельё сохнет", "乾かす", "かわかす", "сушить", "髪を乾かす", "Сушить волосы"),
        TransitivityPair("tr_nureru_nurasu", 4, "濡れる", "ぬれる", "промокать", "雨で靴が濡れる", "Обувь промокает от дождя", "濡らす", "ぬらす", "мочить", "タオルを濡らす", "Мочить полотенце"),
        TransitivityPair("tr_hieru_hiyasu", 4, "冷える", "ひえる", "остывать / охлаждаться", "飲み物が冷える", "Напиток остывает", "冷やす", "ひやす", "охлаждать", "ビールを冷やす", "Охлаждать пиво"),
        TransitivityPair("tr_atamaru_atatameru", 4, "温まる", "あたたまる", "согреваться", "体が温まる", "Тело согревается", "温める", "あたためる", "разогревать", "スープを温める", "Разогревать суп"),
        TransitivityPair("tr_todoku_todokeru", 4, "届く", "とどく", "доставляться / доходить", "荷物が届く", "Посылка приходит", "届ける", "とどける", "доставлять / подавать", "荷物を届ける", "Доставлять посылку"),
        TransitivityPair("tr_ugoku_ugokasu", 4, "動く", "うごく", "двигаться / работать", "電車が動く", "Поезд движется", "動かす", "うごかす", "двигать / запускать", "机を動かす", "Двигать стол"),
        TransitivityPair("tr_mawaru_mawasu", 4, "回る", "まわる", "вращаться / обходить", "風車が回る", "Мельница крутится", "回す", "まわす", "вращать / передавать по кругу", "鍵を回す", "Поворачивать ключ"),
        TransitivityPair("tr_modoru_modosu", 4, "戻る", "もどる", "возвращаться", "席に戻る", "Возвращаться на место", "戻す", "もどす", "возвращать на место", "本を棚に戻す", "Ставить книгу на полку"),
        TransitivityPair("tr_nokoru_nokosu", 4, "残る", "のこる", "оставаться", "ご飯が残る", "Еда остаётся", "残す", "のこす", "оставлять", "メモを残す", "Оставлять записку"),
        TransitivityPair("tr_tsutawaru_tsutaeru", 4, "伝わる", "つたわる", "передаваться (весть)", "気持ちが伝わる", "Чувства передаются", "伝える", "つたえる", "передавать (слова)", "伝言を伝える", "Передавать сообщение"),
        TransitivityPair("tr_utsuru_utsusu", 4, "移る", "うつる", "перемещаться / заражаться", "新しい部屋に移る", "Переезжать в новую комнату", "移す", "うつす", "перемещать / переносить", "データを移す", "Переносить данные"),
        TransitivityPair("tr_tomaru2_tomeru2", 4, "泊まる", "とまる", "останавливаться на ночлег", "ホテルに泊まる", "Останавливаться в отеле", "泊める", "とめる", "оставлять переночевать", "友達を家に泊める", "Оставлять друга на ночь"),
        TransitivityPair("tr_kikoeru_kiku", 4, "聞こえる", "きこえる", "слышаться / быть слышным", "音楽が聞こえる", "Слышна музыка", "聞く", "きく", "слушать / спрашивать", "音楽を聞く", "Слушать музыку"),
        TransitivityPair("tr_mieru_miru", 4, "見える", "みえる", "виднеться / быть видным", "富士山が見える", "Видна гора Фудзи", "見る", "みる", "смотреть / видеть", "映画を見る", "Смотреть фильм"),
        TransitivityPair("tr_ureru_uru", 4, "売れる", "うれる", "продаваться / раскупаться", "この本がよく売れる", "Эта книга хорошо продаётся", "売る", "うる", "продавать", "パンを売る", "Продавать хлеб"),
        TransitivityPair("tr_taoreru_taosu", 4, "倒れる", "たおれる", "падать / рушиться", "木が倒れる", "Дерево падает", "倒す", "たおす", "валить / побеждать", "敵を倒す", "Побеждать противника"),
        TransitivityPair("tr_moeru_moyasu", 4, "燃える", "もえる", "гореть", "火が燃える", "Огонь горит", "燃やす", "もやす", "сжигать", "落ち葉を燃やす", "Сжигать опавшие листья"),
        TransitivityPair("tr_nigeru_nigasu", 4, "逃げる", "にげる", "убегать", "鳥が逃げる", "Птица улетает", "逃がす", "にがす", "упускать / отпускать", "チャンスを逃がす", "Упускать шанс"),
        TransitivityPair("tr_sodatsu_sodateru", 4, "育つ", "そだつ", "расти / воспитываться", "花が元気に育つ", "Цветок хорошо растёт", "育てる", "そだてる", "выращивать / воспитывать", "子供を育てる", "Воспитывать ребёнка"),
        TransitivityPair("tr_tsuku2_tsukeru2", 4, "付く", "つく", "прилипать / оставаться (след)", "服にシミが付く", "На одежде появляется пятно", "付ける", "つける", "прикреплять / добавлять", "名前を付ける", "Давать имя"),
        TransitivityPair("tr_toreru_toru", 4, "取れる", "とれる", "отрываться / сниматься", "ボタンが取れる", "Пуговица отрывается", "取る", "とる", "брать / снимать", "メモを取る", "Делать заметки"),
        TransitivityPair("tr_sameru_samasu", 4, "覚める", "さめる", "просыпаться (ото сна)", "目が覚める", "Просыпаться", "覚ます", "さます", "будить / отрезвлять", "目を覚ます", "Разбудить (себя)"),

        // === JLPT N3 High-Frequency Pairs ===
        TransitivityPair("tr_nobiru_nobasu", 3, "伸びる", "のびる", "расти / вытягиваться", "背が伸びる", "Расти (в росте)", "伸ばす", "のばす", "вытягивать / откладывать", "腕を伸ばす", "Вытягивать руку"),
        TransitivityPair("tr_chijimu_chijimeru", 3, "縮む", "ちぢむ", "сжиматься / садиться (ткань)", "セーターが縮む", "Свитер садится", "縮める", "ちぢめる", "сокращать / сжимать", "距離を縮める", "Сокращать дистанцию"),
        TransitivityPair("tr_hiromaru_hiromeru", 3, "広まる", "ひろまる", "распространяться", "噂が広まる", "Слух распространяется", "広める", "ひろめる", "распространять", "文化を広める", "Распространять культуру"),
        TransitivityPair("tr_hirogaru_hirogeru", 3, "広がる", "ひろがる", "расширяться / простираться", "景色が広がる", "Открывается вид", "広げる", "ひろげる", "разворачивать / расширять", "地図を広げる", "Разворачивать карту"),
        TransitivityPair("tr_fukamaru_fukameru", 3, "深まる", "ふかまる", "углубляться", "理解が深まる", "Понимание углубляется", "深める", "ふかめる", "углублять", "交流を深める", "Углублять общение"),
        TransitivityPair("tr_takamaru_takameru", 3, "高まる", "たかまる", "повышаться / расти", "関心が高まる", "Интерес растёт", "高める", "たかめる", "повышать", "質を高める", "Повышать качество"),
        TransitivityPair("tr_tsuyomaru_tsuyomeru", 3, "強まる", "つよまる", "усиливаться", "風が強まる", "Ветер усиливается", "強める", "つよめる", "усиливать", "火を強める", "Усиливать огонь"),
        TransitivityPair("tr_yowamaru_yowameru", 3, "弱まる", "よわまる", "ослабевать", "雨が弱まる", "Дождь ослабевает", "弱める", "よわめる", "ослаблять", "火を弱める", "Убавлять огонь"),
        TransitivityPair("tr_matomaru_matomeru", 3, "まとまる", "まとまる", "складываться / оформляться", "意見がまとまる", "Мнения сходятся", "まとめる", "まとめる", "обобщать / собирать воедино", "資料をまとめる", "Систематизировать материалы"),
        TransitivityPair("tr_mazaru_mazeru", 3, "混ざる", "まざる", "смешиваться", "色が混ざる", "Цвета смешиваются", "混ぜる", "まぜる", "смешивать / размешивать", "材料を混ぜる", "Смешивать ингредиенты"),
        TransitivityPair("tr_wakareru_wakeru", 3, "分かれる", "わかれる", "разделяться / ветвиться", "道が二つに分かれる", "Дорога раздваивается", "分ける", "わける", "делить / разделять", "ケーキを分ける", "Делить торт"),
        TransitivityPair("tr_hanareru_hanasu", 3, "離れる", "はなれる", "отдаляться / отходить", "街から離れる", "Отдаляться от города", "離す", "はなす", "отделять / отпускать", "手を離す", "Отпускать руку"),
        TransitivityPair("tr_tsunagaru_tsunagu", 3, "つながる", "つながる", "соединяться / быть связанным", "ネットにつながる", "Подключаться к сети", "つなぐ", "つなぐ", "соединять / держать за руку", "手をつなぐ", "Держаться за руки"),
        TransitivityPair("tr_hazureru_hazusu", 3, "外れる", "はずれる", "соскакивать / не попадать", "ボタンが外れる", "Пуговица расстёгивается", "外す", "はずす", "снимать / отлучаться", "眼鏡を外す", "Снимать очки"),
        TransitivityPair("tr_sorou_soroeru", 3, "揃う", "そろう", "собираться в комплекте", "全員が揃う", "Все в сборе", "揃える", "そろえる", "собирать комплект / ровнять", "靴を揃える", "Ставить обувь ровно"),
        TransitivityPair("tr_kasanaru_kasaneru", 3, "重なる", "かさなる", "накладываться / совпадать", "予定が重なる", "Планы накладываются", "重ねる", "かさねる", "складывать стопкой / повторять", "努力を重ねる", "Прилагать усилия снова и снова"),
        TransitivityPair("tr_susumu_susumeru", 3, "進む", "すすむ", "продвигаться вперёд", "計画が進む", "План продвигается", "進める", "すすめる", "продвигать", "話を進める", "Продвигать разговор"),
        TransitivityPair("tr_tamaru_tameru", 3, "貯まる", "たまる", "копиться / накапливаться", "ポイントが貯まる", "Баллы копятся", "貯める", "ためる", "копить", "お金を貯める", "Копить деньги"),
        TransitivityPair("tr_muku_mukeru", 3, "向く", "むく", "быть обращённым / подходить", "南に向く", "Выходить на юг", "向ける", "むける", "направлять", "カメラを向ける", "Направлять камеру"),
        TransitivityPair("tr_sukeru_sukasu", 3, "透ける", "すける", "просвечивать", "シャツが透ける", "Рубашка просвечивает", "透かす", "すかす", "смотреть на просвет / оставлять просвет", "光に透かす", "Смотреть на просвет"),
        TransitivityPair("tr_tooru_toosu", 3, "通る", "とおる", "проходить / проезжать", "バスが通る", "Автобус проезжает", "通す", "とおす", "пропускать / доводить до конца", "客を部屋に通す", "Проводить гостя в комнату"),
        TransitivityPair("tr_shizumu_shizumeru", 3, "沈む", "しずむ", "тонуть / садиться (солнце)", "太陽が沈む", "Солнце садится", "沈める", "しずめる", "топить / погружать", "船を沈める", "Потопить корабль"),
        TransitivityPair("tr_ukabu_ukaberu", 3, "浮かぶ", "うかぶ", "всплывать / приходить на ум", "アイデアが浮かぶ", "Приходит идея", "浮かべる", "うかべる", "пускать по воде / выражать", "笑みを浮かべる", "Улыбнуться"),
        TransitivityPair("tr_tokeru_tokasu", 3, "溶ける", "とける", "таять / растворяться", "氷が溶ける", "Лёд тает", "溶かす", "とかす", "растворять / плавить", "砂糖を溶かす", "Растворять сахар"),
        TransitivityPair("tr_kooru_kooraseru", 3, "凍る", "こおる", "замерзать", "湖が凍る", "Озеро замерзает", "凍らせる", "こおらせる", "замораживать", "水を凍らせる", "Замораживать воду"),
        TransitivityPair("tr_koboreru_kobosu", 3, "こぼれる", "こぼれる", "проливаться / рассыпаться", "コーヒーがこぼれる", "Кофе проливается", "こぼす", "こぼす", "проливать", "水をこぼす", "Проливать воду"),
        TransitivityPair("tr_michiru_mitasu", 3, "満ちる", "みちる", "наполняться", "部屋が光で満ちる", "Комната наполняется светом", "満たす", "みたす", "наполнять / удовлетворять", "条件を満たす", "Удовлетворять условиям"),
        TransitivityPair("tr_tsubureru_tsubusu", 3, "つぶれる", "つぶれる", "сминаться / разоряться", "箱がつぶれる", "Коробка сминается", "つぶす", "つぶす", "раздавливать / убивать (время)", "時間をつぶす", "Убивать время"),
        TransitivityPair("tr_kuzureru_kuzusu", 3, "崩れる", "くずれる", "рушиться / портиться (погода)", "天気が崩れる", "Погода портится", "崩す", "くずす", "разрушать / разменивать (деньги)", "体調を崩す", "Подорвать здоровье"),
        TransitivityPair("tr_magaru_mageru", 3, "曲がる", "まがる", "поворачивать / гнуться", "道が右に曲がる", "Дорога поворачивает направо", "曲げる", "まげる", "сгибать", "膝を曲げる", "Сгибать колени"),
        TransitivityPair("tr_yoru_yoseru", 3, "寄る", "よる", "приближаться / заходить по пути", "コンビニに寄る", "Заходить в комбини", "寄せる", "よせる", "придвигать", "机を壁に寄せる", "Придвигать стол к стене"),
        TransitivityPair("tr_sugiru_sugosu", 3, "過ぎる", "すぎる", "проходить (о времени)", "夏休みが過ぎる", "Летние каникулы проходят", "過ごす", "すごす", "проводить (время)", "休日を過ごす", "Проводить выходной"),
        TransitivityPair("tr_tariru_tasu", 3, "足りる", "たりる", "хватать / быть достаточным", "お金が足りる", "Денег хватает", "足す", "たす", "добавлять / прибавлять", "塩を少し足す", "Добавить немного соли"),
        TransitivityPair("tr_chiru_chirasu", 3, "散る", "ちる", "опадать / разлетаться", "桜が散る", "Сакура осыпается", "散らす", "ちらす", "разбрасывать / рассеивать", "紙を散らす", "Разбрасывать бумаги"),
        TransitivityPair("tr_kakureru_kakusu", 3, "隠れる", "かくれる", "прятаться", "猫が隠れる", "Кот прячется", "隠す", "かくす", "прятать / скрывать", "秘密を隠す", "Скрывать секрет"),
        TransitivityPair("tr_tasukaru_tasukeru", 3, "助かる", "たすかる", "спасаться / очень выручать", "手伝ってくれて助かる", "Спасибо, ты очень выручил", "助ける", "たすける", "спасать / помогать", "困っている人を助ける", "Помогать попавшему в беду"),
        TransitivityPair("tr_nareru_narasu", 3, "慣れる", "なれる", "привыкать", "日本の生活に慣れる", "Привыкать к жизни в Японии", "慣らす", "ならす", "приучать", "目を暗さに慣らす", "Приучать глаза к темноте"),
        TransitivityPair("tr_karamu_karameru", 3, "絡む", "からむ", "запутываться", "糸が絡む", "Нить запутывается", "絡める", "からめる", "обмакивать / связывать", "ソースを絡める", "Обволакивать соусом"),
        TransitivityPair("tr_tsukamaru_tsukamaeru", 3, "捕まる", "つかまる", "попадаться / держаться за", "犯人が捕まる", "Преступник пойман", "捕まえる", "つかまえる", "ловить / хватать", "タクシーを捕まえる", "Поймать такси"),
        TransitivityPair("tr_okureru_okurasu", 3, "遅れる", "おくれる", "опаздывать", "電車が遅れる", "Поезд опаздывает", "遅らせる", "おくらせる", "задерживать / переносить", "出発を遅らせる", "Отложить отправление"),
        TransitivityPair("tr_hagemu_hagemasu", 3, "励む", "はげむ", "усердно заниматься", "勉強に励む", "Усердно учиться", "励ます", "はげます", "подбадривать", "友達を励ます", "Подбадривать друга"),
        TransitivityPair("tr_nayamu_nayamasu", 3, "悩む", "なやむ", "переживать / мучиться", "進路で悩む", "Мучиться выбором пути", "悩ます", "なやます", "мучить / беспокоить", "頭を悩ます", "Ломать голову"),
        TransitivityPair("tr_odoroku_odorokasu", 3, "驚く", "おどろく", "удивляться", "ニュースに驚く", "Удивляться новости", "驚かす", "おどろかす", "удивлять / пугать", "みんなを驚かす", "Удивлять всех"),
    ).distinctBy { it.id }

    private val byKanji: Map<String, List<PairMatch>> by lazy {
        val map = HashMap<String, MutableList<PairMatch>>()
        for (p in pairs) {
            map.getOrPut(p.intransitiveKanji) { mutableListOf() }.add(PairMatch(p, isTransitive = false))
            map.getOrPut(p.transitiveKanji) { mutableListOf() }.add(PairMatch(p, isTransitive = true))
        }
        map
    }

    private val byReading: Map<String, List<PairMatch>> by lazy {
        val map = HashMap<String, MutableList<PairMatch>>()
        for (p in pairs) {
            map.getOrPut(p.intransitiveReading) { mutableListOf() }.add(PairMatch(p, isTransitive = false))
            map.getOrPut(p.transitiveReading) { mutableListOf() }.add(PairMatch(p, isTransitive = true))
        }
        map
    }

    /** Finds the curated 自動詞/他動詞 pair for a given verb (respecting reading for homographs like 治る/直る, 止める とめる/やめる). */
    fun findMatch(expression: String, reading: String = ""): PairMatch? {
        val expr = expression.trim()
        val read = KanaUtils.katakanaToHiragana(reading.trim())
        if (expr.isEmpty()) return null

        val kanjiHits = byKanji[expr].orEmpty()
        if (kanjiHits.isNotEmpty()) {
            if (read.isNotBlank()) {
                return kanjiHits.firstOrNull { match ->
                    val r = if (match.isTransitive) match.pair.transitiveReading else match.pair.intransitiveReading
                    r == read
                }
            }
            return kanjiHits.first()
        }
        // Kana-only verbs (e.g. つながる / まとめる / つく)
        val kanaKey = if (read.isNotBlank()) read else KanaUtils.katakanaToHiragana(expr)
        val readHits = byReading[kanaKey].orEmpty()
        return readHits.firstOrNull { match ->
            val k = if (match.isTransitive) match.pair.transitiveKanji else match.pair.intransitiveKanji
            k == expr || !KanaUtils.containsKanji(expr)
        }
    }

    /** Parses JMdict POS tags (`vi` / `vt` / `intransitive` / `transitive`) when not in the curated catalog. */
    fun detectPosTransitivity(pos: String): PosTransitivity {
        if (pos.isBlank()) return PosTransitivity.NONE
        val low = pos.lowercase()
        val hasIntrans = Regex("\\bintransitive\\b|\\bvi\\b").containsMatchIn(low)
        val hasTrans = Regex("(?<!in)transitive\\b|\\bvt\\b").containsMatchIn(low)
        return when {
            hasIntrans && hasTrans -> PosTransitivity.BOTH
            hasTrans -> PosTransitivity.TRANSITIVE
            hasIntrans -> PosTransitivity.INTRANSITIVE
            else -> PosTransitivity.NONE
        }
    }
}
