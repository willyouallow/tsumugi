"""Editorial material shared by clean builds and upgrades. Preserve legacy SRS keys."""
import json
import re
from pathlib import Path

from kanji_mnemonics_n5_n4_ru import KANJI_MNEMONICS_N5_N4_RU

HERE = Path(__file__).parent
GLOSSES = {
    "哀": "печаль, скорбь, сострадание", "絢": "яркий узор", "凱": "триумф", "該": "указанный, соответствующий",
    "殻": "оболочка, скорлупа", "騎": "всадник", "亨": "идти гладко", "欣": "радоваться", "袈": "монашеская накидка (袈裟)",
    "梧": "дерево аогири", "梗": "стебель, препятствие", "裟": "монашеская накидка (袈裟)", "拶": "приближаться, приветствовать (挨拶)",
    "儒": "конфуцианство", "舜": "имя легендарного правителя Шуня", "硝": "селитра", "菖": "ирис, аир", "蕉": "банан",
    "訟": "судебный спор", "秦": "династия Цинь", "芯": "сердцевина, фитиль", "征": "поход, покорять", "摂": "принимать, управлять",
    "属": "принадлежать, род", "堕": "падать, опускаться", "堆": "куча, нагромождать", "鯛": "морской лещ", "檀": "сандаловое дерево",
    "嫡": "законный наследник", "朕": "мы (от лица императора)", "鶴": "журавль", "悌": "уважение к старшим", "汎": "всеобщий",
    "蛮": "варварский", "彪": "тигровый узор", "椋": "дерево муку", "麺": "лапша", "也": "быть (классический язык)",
    "耶": "вопросительная частица", "沃": "плодородный", "玲": "звон драгоценных камней", "侑": "угощать", "崚": "высокие горы",
    "楷": "уставное письмо", "椰": "кокосовая пальма", "洸": "блеск воды", "滉": "широкая водная гладь", "瑶": "прекрасный камень",
    "笙": "сё, духовой инструмент", "脩": "сушёное мясо", "茉": "жасмин (茉莉)", "莉": "жасмин (茉莉)", "詢": "советоваться",
    "赳": "сильный и храбрый", "塡": "заполнять", "位": "место, ранг, примерно", "応": "отвечать, откликаться",
    "果": "плод, результат", "械": "механизм, приспособление", "活": "жизнь, деятельность", "観": "наблюдать, взгляд",
    "希": "надежда, редкость", "機": "механизм, случай", "君": "ты, правитель, суффикс обращения", "景": "вид, пейзаж",
    "経": "проходить, управлять, сутра", "交": "пересекаться, общаться", "神": "бог, божество, дух", "申": "говорить скромно о себе, заявлять",
    "卒": "заканчивать обучение, выпуск", "第": "показатель порядкового номера", "単": "одиночный, простой", "虫": "насекомое, жук",
    "兆": "признак, триллион", "徒": "пешком, ученик", "努": "прилагать усилия", "投": "бросать, вкладывать", "当": "попадать в цель, соответствовать",
    "等": "равный, класс, и так далее", "未": "ещё не", "役": "роль, обязанность", "約": "обещание, примерно", "両": "оба, пара",
    "練": "тренироваться, совершенствовать", "連": "соединять, сопровождать", "和": "гармония, мир, японский стиль, сумма",
}
EXTRA_HINTS = dict(zip("臼乙缶弓巾斤己士氏寸刀又巳羊𠮟舟犯非片", [
    "В глубокой ступке две короткие черты смотрят друг на друга.", "Второй в очереди согнулся, чтобы выглянуть из-за первого.",
    "У жестяной банки видны крышка и широкое дно.", "Тетива снята, остался изогнутый лук.", "Кусок ткани свисает с центрального шеста.",
    "Длинная ручка и скошенное лезвие топора.", "Незамкнутая линия возвращается к себе.", "У воина верхняя перекладина шире нижней. Сравни с 土.",
    "Косой штрих тянется через поколения одного рода.", "Точка у ладони отмечает маленькую мерку.", "Загнутый клинок короткого меча.",
    "Рука тянется за добавкой ещё раз.", "Змея свернулась в кольцо. Сравни замкнутый верх с 己.", "Два рожка торчат над головой овцы.",
    "Изо рта 口 вырвался резкий окрик.", "Две скамейки внутри узкой лодки.", "Зверь слева перескочил ограду и нарушил запрет.",
    "Две гребёнки отвернулись друг от друга в знак несогласия.", "От доски осталась только одна половинка.",
], strict=True))

# Same construction at two stages. Old IDs remain the primary keys of synced cards.
SCOPES = {
    "n2_ni_chigainai": "に違いない · уверенный вывод",
    "n4_ba_hodo": "ば〜ほど · базовая зависимость", "n3_ba_hodo": "ば〜ほど · развитие сравнения",
    "n4_zuni_without": "ずに · действие без другого действия", "n3_zu_ni": "ずに · письменный регистр",
    "n3_uchi_ni_n3": "うちに · пока есть возможность", "n2_uchi_ni": "うちに · подходящий момент или постепенное изменение",
    "n3_koto_wa_dekiru_n3": "ことはない · нет необходимости", "n2_koto_wa_nai": "ことはない · совет и утешение",
}


def apply_revision(cur):
    reading_files = [HERE / "extra_readings.json", HERE / "extra_readings_n3_n2.json"]
    for rf in reading_files:
        if not rf.exists():
            continue
        for text in json.loads(rf.read_text(encoding="utf-8")):
            cur.execute(
                """INSERT OR REPLACE INTO starter_texts
                   (id,title_jp,title_en,title_ru,author_jp,author_en,level_hint,license,content)
                   VALUES (?,?,?,?,?,?,?,?,?)""",
                (text["id"], text["titleJp"], text["titleEn"], text["titleRu"], "紡ぎ", "Tsumugi",
                 text["level"], "CC0-1.0", text["content"]),
            )
    n3 = json.loads((HERE / "n3_mnemonics.json").read_text())
    if set(n3) != {k for k, in cur.execute("SELECT literal FROM kanji WHERE jlpt=3")}:
        raise ValueError("Review N3 kanji assignments before release")
    for literal, meaning in GLOSSES.items():
        cur.execute("UPDATE kanji SET meanings_ru=? WHERE literal=?", (meaning, literal))
    for literal, hint in {**KANJI_MNEMONICS_N5_N4_RU, **EXTRA_HINTS, **n3}.items():
        cur.execute("UPDATE kanji SET mnemonic_ru=? WHERE literal=?", (hint, literal))

    # Fix JLPT level tag on N5 course word お土産 (おみやげ)
    cur.execute("UPDATE lexemes SET jlpt=5 WHERE expression='お土産' AND reading='おみやげ'")

    # Resolve Warodai cross-reference stubs (см./ср.) deterministically against target lexemes,
    # plus curated Russian glosses for the 35 JLPT entries whose Warodai targets use archaic readings.
    curated_jlpt_ru = {
        ("黄河", "こうが"): "река Хуанхэ (Жёлтая река)",
        ("詰め寄る", "つめよる"): "придвигаться вплотную; наседать (с вопросами, требованиями)",
        ("性器", "せいき"): "половые органы",
        ("全日制", "ぜんにちせい"): "дневное (очное) отделение школы",
        ("電磁石", "でんじしゃく"): "электромагнит",
        ("難所", "なんしょ"): "трудный участок пути; опасный перевал",
        ("発泡", "はっぽう"): "пенообразование; вспенивание",
        ("飛び交う", "とびかう"): "летать туда-сюда; сновать в воздухе; перекликаться",
        ("気落ち", "きおち"): "уныние; упадок духа; разочарование",
        ("波状", "はじょう"): "волнообразный; волнами",
        ("内視鏡", "ないしきょう"): "эндоскоп",
        ("随員", "ずいいん"): "сопровождающее лицо; член делегации, свиты",
        ("取り壊し", "とりこわし"): "снос; разборка здания; демонтаж",
        ("寄せ書き", "よせがき"): "общее памятное пожелание (подписи и послания на одном листе)",
        ("千島列島", "ちしまれっとう"): "Курильские острова",
        ("入れ替わり", "いれかわり"): "смена; замена; чередование",
        ("担ぎ", "かつぎ"): "носильщик",
        ("引かす", "ひかす"): "выкупать (из долгов)",
        ("技術者", "ぎじゅつしゃ"): "инженер; техник; специалист",
        ("経験者", "けいけんしゃ"): "опытный человек; человек с опытом",
        ("月例", "げつれい"): "ежемесячный",
        ("初心者", "しょしんしゃ"): "новичок; начинающий",
        ("通帳", "つうちょう"): "сберегательная книжка; банковская книжка",
        ("電動", "でんどう"): "электрический; с электроприводом",
        ("農薬", "のうやく"): "сельскохозяйственные химикаты; пестициды",
        ("療養所", "りょうようじょ"): "санаторий; лечебница",
        ("演出家", "えんしゅつか"): "режиссёр-постановщик",
        ("父さん", "とうさん"): "папа; отец",
        ("ニヤニヤ", "ニヤニヤ"): "ухмыляясь; хитро улыбаясь",
        ("ヌルヌル", "ヌルヌル"): "скользкий; склизкий; липкий",
        ("まごまご", "まごまご"): "растерянно; суетясь в замешательстве",
        ("コミュニケーション", "コミュニケーション"): "общение; коммуникация",
        ("パトカー", "パトカー"): "патрульная (полицейская) машина",
        ("ビニール", "ビニール"): "винил; полиэтилен; плёнка",
        ("主", "おも"): "главный; основной; преимущественно",
        ("ええ", "ええ"): "да, ага (вежливо-разговорное согласие)",
        ("お握り", "おにぎり"): "онигири (рисовый колобок/треугольник)",
        ("お帰りなさい", "おかえりなさい"): "с возвращением!",
        ("お客様", "おきゃくさま"): "гость; клиент; покупатель (уваж.)",
        ("畏まりました", "かしこまりました"): "слушаюсь; будет исполнено (вежл.)",
        ("けど", "けど"): "но; однако (разг. от けれども)",
        ("ちらっと", "ちらっと"): "мельком; украдкой; краем глаза",
        ("ビンタ", "ビンタ"): "пощёчина",
        ("一挙手一投足", "いっきょしゅいっとうそく"): "каждое движение, каждый жест",
        ("ふらふら", "ふらふら"): "шатаясь; бесцельно бродя; кружась (о голове)",
        ("つべこべ", "つべこべ"): "болтая попусту; ворча и препираясь",
    }
    for (expr, read), ru_gloss in curated_jlpt_ru.items():
        cur.execute("UPDATE lexemes SET gloss_ru=? WHERE expression=? AND reading=?", (ru_gloss, expr, read))

    # Fill genuinely empty Russian glosses on N5/N4 lexemes (original CC0 glosses; never alters existing Warodai rows)
    empty_n5_n4_cc0_ru = {
        ("パン", "パン"): "хлеб; выпечка; булка",
        ("珈琲", "コーヒー"): "кофе",
        ("スマホ", "スマホ"): "смартфон",
        ("駅前", "えきまえ"): "перед станцией; привокзальная площадь",
        ("来日", "らいにち"): "приезд в Японию; визит в Японию",
        ("わが国", "わがくに"): "наша страна; родина",
        ("て", "て"): "и; затем; из-за того что (соединительная частица)",
        ("本の", "ほんの"): "всего лишь; лишь; совсем немного",
        ("目安", "めやす"): "ориентир; критерий; примерная оценка",
        ("分かれる", "わかれる"): "разделяться; разветвляться; расходиться",
        ("生き生き", "いきいき"): "живо; бодро; ярко; энергично",
        ("何十", "なんじゅう"): "десятки; несколько десятков",
        ("屹度", "きっと"): "наверняка; непременно; точно",
        ("限り限り", "ぎりぎり"): "впритык; едва-едва; в самый последний момент",
        ("颯と", "さっと"): "стремительно; мигом; резким движением",
        ("仕舞った", "しまった"): "чёрт!; ой, беда!; вот досада!",
        ("ずらす", "ずらす"): "сдвигать; смещать; переносить (срок)",
        ("ずれる", "ずれる"): "смещаться; сбиваться; расходиться",
        ("其方", "そちら"): "там; в ту сторону; вы (вежливо)",
        ("其れで", "それで"): "поэтому; итак; и вот",
        ("咖哩", "カレー"): "карри (блюдо)",
        ("咖喱", "カレー"): "карри (блюдо)",
        # Everyday N5 empty glosses
        ("どうぞ", "どうぞ"): "пожалуйста; прошу вас; будьте добры",
        ("いい", "いい"): "хороший; прекрасный; подходящий; ладно",
        ("よし", "よし"): "ладно!; хорошо!; отлично!",
        ("家", "うち"): "дом; семья; свой дом",
        ("より", "より"): "чем (при сравнении); от; с; более",
        ("じゃ", "じゃ"): "ну тогда; значит; быть (разг. от では)",
        ("バイト", "バイト"): "подработка; временная работа; подрабатывающий",
        ("バナナ", "バナナ"): "банан",
        ("ビル", "ビル"): "многоэтажное здание; офисное здание",
        ("マナー", "マナー"): "манеры; этикет; правила поведения",
        ("ミス", "ミス"): "ошибка; промах; оплошность",
        ("ミニ", "ミニ"): "мини; маленький; мини-юбка",
        ("プロ", "プロ"): "профессионал; профи",
        ("キー", "キー"): "ключ; клавиша; тональность",
        ("ガード", "ガード"): "охрана; защита; железнодорожный путепровод",
        ("コック", "コック"): "повар; кок; кран",
        ("ゴール", "ゴール"): "финиш; цель; гол; ворота",
        ("サイン", "サイン"): "подпись; автограф; знак; сигнал",
        ("タウン", "タウン"): "город; городок; район",
        ("ダイヤ", "ダイヤ"): "расписание (поездов); алмаз; бриллиант",
        ("ダウン", "ダウン"): "падение; снижение; нокдаун; пух",
        ("テント", "テント"): "палатка; тент",
        ("バック", "バック"): "задняя сторона; фон; поддержка; задний ход",
        ("バレー", "バレー"): "волейбол; балет",
        ("パンク", "パンク"): "прокол (шины); сбой; перегрузка",
        ("ビラ", "ビラ"): "листовка; флаер; вилла",
        ("ピン", "ピン"): "булавка; шпилька; кегля; штырёк",
        ("ベル", "ベル"): "звонок; колокольчик",
        ("ホール", "ホール"): "зал; холл; зал ресторана; лунка",
        ("マクロ", "マクロ"): "макро; макрос",
        ("モノ", "モノ"): "вещь; предмет; моно",
        ("リード", "リード"): "лидерство; преимущество; поводок",
        ("ローン", "ローン"): "кредит; заём; ипотека",
        ("ロック", "ロック"): "рок-музыка; замок; со льдом",
        ("コート", "コート"): "корт; площадка; пальто",
        ("ソース", "ソース"): "соус; источник; исходный код",
        ("ハム", "ハム"): "ветчина; радиолюбитель",
        ("ファン", "ファン"): "поклонник; фанат; вентилятор",
        ("グラス", "グラス"): "стакан; бокал; трава",
        ("シート", "シート"): "сиденье; лист; простыня; таблица",
        ("カラー", "カラー"): "цвет; воротник",
        ("ランチ", "ランチ"): "ланч; обед",
        ("コード", "コード"): "шнур; провод; код; аккорд",
        ("リスト", "リスト"): "список; перечень; запястье",
        ("タイム", "タイム"): "время; тайм-аут; тимьян",
        ("ボール", "ボール"): "мяч; миска; картон",
        ("ハット", "ハット"): "шляпа; хижина",
        ("レベル", "レベル"): "уровень; степень",
        ("ピーク", "ピーク"): "пик; вершина; максимум",
        ("拉麺", "ラーメン"): "рамэн (японская лапша в бульоне)",
        ("為る", "する"): "делать; совершать; заниматься",
        ("不味い", "まずい"): "невкусный; неловкий; неудачный",
        ("無くす", "なくす"): "терять; утрачивать; устранять",
        ("無くなる", "なくなる"): "пропадать; заканчиваться; исчезать",
        ("時には", "ときには"): "иногда; порой; временами",
        ("何故か", "なぜか"): "почему-то; по какой-то причине",
        ("何故なら", "なぜなら"): "потому что; ибо; дело в том, что",
        ("悪戯", "いたずら"): "шалость; проказа; озорство",
        ("真逆", "まさか"): "не может быть!; неужели?; никак нет",
        ("人前", "にんまえ"): "порция (на одного человека)",
        ("吐く", "つく"): "выдыхать; вздыхать; лгать",
        ("容易い", "たやすい"): "лёгкий; простой; нетрудный",
        ("一遍に", "いっぺんに"): "сразу; за один раз; одновременно",
        ("注す", "さす"): "наливать; подливать; закапывать",
        ("婆さん", "ばあさん"): "бабушка; старушка",
        ("善くも", "よくも"): "как только посмел!; удивительно, как",
        ("包む", "くるむ"): "заворачивать; укутывать",
        ("いっそ", "いっそ"): "уж лучше; скорее; пожалуй",
        ("バテる", "バテる"): "выдохнуться; выбиться из сил; измотаться",
        ("せがむ", "せがむ"): "выпрашивать; клянчить; надоедать просьбами",
        ("おなら", "おなら"): "газы (разг.)",
        ("カッと", "カッと"): "вспыхнув (от гнева); резко; ярко",
        ("ぽかん", "ぽかん"): "рассеянно; разинув рот; в оцепенении",
        ("がらん", "がらん"): "пустынно; гулко и пусто",
        ("否", "いや"): "нет; не так",
        ("和やか", "にこやか"): "улыбчивый; приветливый; сияющий",
        ("浮き浮き", "ウキウキ"): "радостно; в приподнятом настроении",
        ("揺ら揺ら", "ゆらゆら"): "покачиваясь; колеблясь; колыхаясь",
        ("泥々", "どろどろ"): "вязкий; мутный; густой; кашеобразный",
        ("漸と", "やっと"): "наконец-то; с трудом; еле-еле",
        ("淑やか", "しとやか"): "грациозный; скромный; мягкий; благовоспитанный",
        ("集る", "たかる"): "толпиться; роиться; нахлебничать",
        ("摩る", "さする"): "поглаживать; растирать; массировать",
        ("畝り", "うねり"): "зыбь; волна; изгиб; извилина",
        ("お凸", "おでこ"): "лоб; выпуклый лоб",
        ("刻々", "ギザギザ"): "зазубренный; с зубцами; неровный край",
        ("何れ何れ", "どれどれ"): "ну-ка, посмотрим; дай-ка взглянуть",
        ("然うして", "そうして"): "и затем; и таким образом",
        ("馬穴", "バケツ"): "ведро",
        ("洋杯", "コップ"): "стакан; кружка",
        ("型録", "カタログ"): "каталог",
        ("加特力", "カトリック"): "католицизм; католический",
        ("瓦", "グラム"): "грамм",
        ("米", "メートル"): "метр",
        ("歌留多", "かるた"): "карута (традиционная карточная игра)",
        ("虎列刺", "コレラ"): "холера",
        ("混凝土", "コンクリート"): "бетон",
        ("ハイ", "ハイ"): "высокий; на подъёме; эйфория",
        # Everyday N4 empty glosses
        ("土曜", "どよう"): "суббота",
        ("水曜", "すいよう"): "среда",
        ("朝日", "あさひ"): "утреннее солнце; восходящее солнце",
        ("昼食", "ちゅうしょく"): "обед; дневная трапеза",
        ("真ん中", "まんなか"): "середина; центр",
        ("かも知れない", "かもしれない"): "может быть; возможно; вероятно",
        ("敵わない", "かなわない"): "не ровня; не выдерживать; нет сил терпеть",
        ("キラキラ", "キラキラ"): "сверкая; искрясь; переливаясь",
        ("ぎょっと", "ぎょっと"): "вздрогнув от неожиданности; опешив",
        ("しゃがむ", "しゃがむ"): "приседать на корточки",
        ("せっかち", "せっかち"): "нетерпеливый; торопливый; поспешный",
        ("何故ならば", "なぜならば"): "потому что; ибо; так как",
        ("ヒソヒソ", "ヒソヒソ"): "шёпотом; вполголоса; тайком",
        ("びっしり", "びっしり"): "плотно; тесно; битком; сплошь",
        ("ぶっきら棒", "ぶっきらぼう"): "резкий; грубоватый; отрывистый",
        ("めっきり", "めっきり"): "заметно; ощутимо; резко (похолодало и т.п.)",
        ("ようこそ", "ようこそ"): "добро пожаловать!",
        ("よろよろ", "よろよろ"): "шатаясь; пошатываясь; еле держась на ногах",
        ("アイドル", "アイドル"): "айдол; кумир; поп-исполнитель",
        ("インテリア", "インテリア"): "интерьер; дизайн интерьера",
        ("エアコン", "エアコン"): "кондиционер",
        ("オリンピック", "オリンピック"): "Олимпиада; Олимпийские игры",
        ("カセットテープ", "カセットテープ"): "аудиокассета",
        ("キャッシュカード", "キャッシュカード"): "банковская карта (для банкомата)",
        ("キリスト教", "キリストきょう"): "христианство",
        ("コマーシャル", "コマーシャル"): "рекламный ролик; реклама на ТВ/радио",
        ("シングル", "シングル"): "одиночный; одноместный номер; сингл",
        ("シンポジウム", "シンポジウム"): "симпозиум",
        ("ジョギング", "ジョギング"): "бег трусцой; пробежка",
        ("スタッフ", "スタッフ"): "персонал; сотрудники; команда",
        ("タイミング", "タイミング"): "подходящий момент; тайминг",
        ("チャック", "チャック"): "застёжка-молния",
        ("チョーク", "チョーク"): "мел (школьный); противооткатный упор",
        ("ティッシュ", "ティッシュ"): "бумажные салфетки; платочки",
        ("ディスコ", "ディスコ"): "дискотека; диско",
        ("デザート", "デザート"): "десерт",
        ("トラック", "トラック"): "грузовик; беговая дорожка; трек",
        ("ドキュメント", "ドキュメント"): "документ; документальный фильм",
        ("ドライブ", "ドライブ"): "поездка на автомобиле; прогулка на машине",
        ("ハードウェア", "ハードウェア"): "аппаратное обеспечение; «железо»",
        ("ハンドル", "ハンドル"): "руль; рукоятка; ручка",
        ("バーゲン", "バーゲン"): "распродажа; выгодная покупка",
        ("ピリオド", "ピリオド"): "точка (знак); период; конец",
        ("ピンポン", "ピンポン"): "настольный теннис; пинг-понг; звук звонка",
        ("ファースト", "ファースト"): "первый; быстрый",
        ("プロテスタント", "プロテスタント"): "протестант; протестантизм",
        ("マフラー", "マフラー"): "шарф; глушитель автомобиля",
        ("ミックス", "ミックス"): "смесь; микс; смешивание",
        ("レジャー", "レジャー"): "досуг; отдых; развлечения",
        ("ロケット", "ロケット"): "ракета; медальон",
        ("音読み", "おんよみ"): "онъёми (китайское чтение кандзи)",
        ("お陰様で", "おかげさまで"): "благодаря вам; к счастью; слава богу",
        ("ご主人", "ごしゅじん"): "ваш муж; хозяин (вежл.)",
        ("おせち料理", "おせちりょうり"): "осэти-рёри (новогодние праздничные блюда)",
        ("お中元", "おちゅうげん"): "отюгэн (летний традиционный подарок)",
        ("ごめん下さい", "ごめんください"): "разрешите войти?; есть кто дома? (вежл.)",
        ("左様なら", "さようなら"): "до свидания; прощайте",
        ("差し当たり", "さしあたり"): "пока что; на первое время; в настоящий момент",
        ("思いとどまる", "おもいとどまる"): "передумать; отказаться от замысла; удержаться",
        ("事による", "ことによる"): "зависеть от обстоятельств",
        ("頂きます", "いただきます"): "приятного аппетита / благодарю за еду (перед едой)",
        ("着く", "つく"): "прибывать; добираться; садиться (за стол)",
        ("不動産屋", "ふどうさんや"): "агентство недвижимости; риелтор",
        ("あくる日", "あくるひ"): "на следующий день",
        ("立ち読み", "たちよみ"): "чтение книг стоя в магазине (не покупая)",
        ("料", "りょう"): "плата; сбор; тариф; материал",
        ("しなやか", "しなやか"): "гибкий; эластичный; плавный; изящный",
        ("一度に", "いちどに"): "за один раз; сразу; одновременно",
        ("珍紛漢紛", "ちんぷんかんぷん"): "тарабарщина; полная бессмыслица; китайская грамота",
        ("都市ガス", "としガス"): "магистральный городской газ",
        ("夏バテ", "なつばて"): "летнее истощение; упадок сил от жары",
        ("端たない", "はしたない"): "неприличный; нескромный; невоспитанный",
        ("不意に", "ふいに"): "внезапно; неожиданно; врасплох",
        ("歩行者天国", "ほこうしゃてんごく"): "пешеходная зона (улица, закрытая для машин)",
        ("止めどなく", "とめどなく"): "непрерывно; безудержно; без конца",
        ("お医者さん", "おいしゃさん"): "врач; доктор (вежл.)",
        ("さよなら", "さよなら"): "до свидания; прощай",
        ("度", "ど"): "градус; раз; мера; крайняя степень",
        ("略", "ほぼ"): "почти; приблизительно; в общих чертах",
        ("少なからず", "すくなからず"): "немало; в значительной степени",
        ("写る", "うつる"): "получаться на фото; отражаться; проецироваться",
        ("建つ", "たつ"): "строиться; возводиться; стоять (о здании)",
        ("民話", "みんわ"): "народная сказка; фольклорное предание",
        ("出題", "しゅつだい"): "составление экзаменационного вопроса; задание",
        ("何千", "なんぜん"): "тысячи; многие тысячи",
        ("ライター", "ライター"): "зажигалка; автор; писатель",
        ("ウエスト", "ウエスト"): "талия; запад",
        ("ロッカー", "ロッカー"): "шкафчик для хранения; рокер",
        ("ワンピース", "ワンピース"): "цельное платье; сарафан",
        ("ニコニコ", "ニコニコ"): "радостно улыбаясь; сияя улыбкой",
        ("スイッチ", "スイッチ"): "выключатель; переключатель",
        ("メーター", "メーター"): "счётчик; измеритель; метр",
        ("コロコロ", "コロコロ"): "перекатываясь; легко меняясь; ролик для одежды",
        ("ハラハラ", "ハラハラ"): "с замиранием сердца; волнуясь; опадая",
        ("マラソン", "マラソン"): "марафон",
    }
    for (expr, read), ru_gloss in empty_n5_n4_cc0_ru.items():
        cur.execute(
            "UPDATE lexemes SET gloss_ru=? WHERE expression=? AND reading=? AND (gloss_ru IS NULL OR TRIM(gloss_ru)='')",
            (ru_gloss, expr, read),
        )

    # Strip bare Warodai "(связ.:)" markers that leave dangling punctuation or empty entries
    sv_updates = []
    for lid, gloss in cur.execute("SELECT id, gloss_ru FROM lexemes WHERE gloss_ru LIKE '%(связ.:)%'"):
        cleaned = re.sub(r"\(связ\.:\)\s*;?\s*", "", gloss).strip(" ;,")
        sv_updates.append((cleaned, lid))
    if sv_updates:
        cur.executemany("UPDATE lexemes SET gloss_ru=? WHERE id=?", sv_updates)

    by_expr_read, by_read, by_expr = {}, {}, {}
    for expr, read, gloss in cur.execute(
        "SELECT expression, reading, gloss_ru FROM lexemes WHERE length(gloss_ru) > 1 ORDER BY freq_rank, id"
    ):
        if "см." in gloss or "ср." in gloss:
            continue
        clean = gloss.strip()
        if not re.search("[а-яА-ЯёЁ]{2,}", clean):
            continue
        by_expr_read.setdefault((expr, read), clean)
        by_read.setdefault(read, clean)
        by_expr.setdefault(expr, clean)

    target_re = re.compile(r"(?:см\.|ср\.)\)?\s*([ぁ-ゟァ-ヿー]+)(?:\s*\(([^()]+)\))?", re.IGNORECASE)
    updates = []
    for lid, gloss in cur.execute("SELECT id, gloss_ru FROM lexemes WHERE gloss_ru LIKE '%см.%' OR gloss_ru LIKE '%ср.%'"):
        parts = [p.strip() for p in gloss.split(";") if p.strip()]
        kept = []
        for p in parts:
            if re.search(r"(?:см\.|ср\.)", p, re.IGNORECASE):
                m = target_re.search(p)
                found = None
                if m:
                    t_read = m.group(1)
                    t_expr = (m.group(2) or "").strip()
                    if t_expr:
                        found = by_expr_read.get((t_expr, t_read)) or by_expr.get(t_expr)
                    if not found:
                        found = by_read.get(t_read)
                if found:
                    kept.append(found.split(";")[0].strip())
                else:
                    stripped = re.sub(
                        r",?\s*\([^)]*(?:см\.|ср\.)[^)]*\)\s*[ぁ-ゟァ-ヿー一-龯()0-9Ⅰ-Ⅴ・]*",
                        "",
                        p,
                        flags=re.IGNORECASE,
                    ).strip(" ;,")
                    stripped = re.sub(r",?\s*(?:см\.|ср\.)\s*[^;)]*", "", stripped, flags=re.IGNORECASE).strip(" ;,")
                    if re.search("[а-яА-ЯёЁ]{3,}", stripped) and not re.search(r"(?:см\.|ср\.)", stripped, re.IGNORECASE):
                        kept.append(stripped)
            else:
                kept.append(p)
        new_gloss = "; ".join(dict.fromkeys([k for k in kept if k]))
        if new_gloss and "см." not in new_gloss and "ср." not in new_gloss:
            updates.append((new_gloss, lid))
    if updates:
        cur.executemany("UPDATE lexemes SET gloss_ru=? WHERE id=?", updates)

    # Contextual dictionary hints are explicitly labelled, never presented as etymology.
    # Filter out Warodai cross-reference stubs (см./ср.) and raw dictionary abbreviations.
    warodai_tag_re = re.compile(r"\((?:кн|уст|разг|связ|будд|поэт|диал|вульг|эпист|мат|бот|зоол|мед|анат|геогр|ист|муз|юр|эк|воен|спорт|перен|сокр|детск|вежл|скромн|груб|прост)\.?\)\s*", re.IGNORECASE)
    words = {}
    for word, kana, gloss in cur.execute("""
        SELECT expression,reading,gloss_ru FROM lexemes
        WHERE length(expression) BETWEEN 2 AND 5 AND length(gloss_ru)>1 ORDER BY freq_rank, id
    """):
        raw_meaning = gloss.split(";")[0].strip()
        if re.search(r"(?:^|[\s(])(?:см\.|ср\.|тж\.|т\.е\.|～|~)", raw_meaning, re.IGNORECASE):
            continue
        meaning = warodai_tag_re.sub("", raw_meaning).strip(" ;,.")
        meaning = re.sub(r"^\d+[\.\)]\s*", "", meaning).strip()
        if not re.search("[а-яА-Я]", meaning) or re.search("[a-zA-Z]{3}", meaning) or len(meaning) < 2 or len(meaning) > 55:
            continue
        for char in word:
            words.setdefault(char, (word, kana, meaning))
    rows = cur.execute("SELECT literal,radicals,meanings_ru,mnemonic_ru FROM kanji WHERE jlpt IN (1,2)").fetchall()
    for k, components, meaning, hint in rows:
        if k in EXTRA_HINTS or (hint and not hint.startswith(("Состоит из", "Словарный пример", "Ориентиры", "Пример слова"))):
            continue
        anchors = " · ".join(c.strip() for c in (components or "").split(",") if c.strip()[:1])
        anchors_short = " · ".join(a for a in (components or "").split(",")[:3] if a.strip())
        if k in words:
            word, kana, gloss = words[k]
            hint = f"Пример слова: {word}（{kana}）— {gloss}."
            if anchors_short:
                hint += f" Ключевые элементы {k}: {anchors_short}."
        else:
            clean_m = warodai_tag_re.sub("", (meaning or "").split(";")[0]).strip(" ;,.")
            if clean_m and anchors_short:
                hint = f"Значение «{clean_m}». Ориентиры в знаке {k}: {anchors_short}."
            else:
                hint = f"Ориентиры в знаке {k}: {anchors_short or anchors or k}."
        cur.execute("UPDATE kanji SET mnemonic_ru=? WHERE literal=?", (hint, k))
    for key, title in SCOPES.items():
        prefix = title.split(" · ")[1].capitalize()
        old = cur.execute("SELECT nuance_ru FROM grammar_points WHERE id=?", (key,)).fetchone()[0]
        if key == "n2_uchi_ni":
            old = old.removeprefix("Изменение состояния. ")
        if not old.startswith(prefix + ". "):
            cur.execute("UPDATE grammar_points SET nuance_ru=? WHERE id=?", (prefix + ". " + old, key))
    cur.execute(
        """UPDATE grammar_points
           SET title_jp=?, formation=?, summary_en=?, summary_ru=?, nuance_en=?, nuance_ru=?, pattern_regex=?, examples_json=?
           WHERE id='n2_koto_kara_n2'""",
        (
            "〜ことなしに",
            "V辞書形 ＋ ことなしに",
            "Without doing ~ (formal/written equivalent of 〜ないで / 〜ずに).",
            "Без того чтобы ~ / не сделав ~ (книжное)",
            "Formal written structure emphasizing that an action happens or a result is reached without doing V.",
            "Книжный аналог 〜ないで / 〜ずに; подчёркивает, что действие происходит без предварительного шага или перерыва («не посоветовавшись ни с кем», «не сбавляя темпа»).",
            "ことなしに",
            json.dumps(
                [
                    {
                        "jp": "彼は誰にも相談することなしに、一人で転職を決めてしまった。",
                        "reading": "かれはだれにもそうだんすることなしに、ひとりでてんしょくをきめてしまった。",
                        "ru": "Он принял решение сменить работу в одиночку, ни с кем не посоветовавшись.",
                        "en": "He decided to change jobs on his own without consulting anyone.",
                    },
                    {
                        "jp": "努力することなしに、大きな成果を得ることは難しい。",
                        "reading": "どりょくすることなしに、おおきなせいかをえることはむずかしい。",
                        "ru": "Трудно достичь большого результата без усилий.",
                        "en": "It is difficult to achieve great results without making an effort.",
                    },
                ],
                ensure_ascii=False,
            ),
        ),
    )
    cur.execute("UPDATE grammar_points SET title_jp=? WHERE id='n1_koto_to_te'", ("〜ぬ (книжное отрицание)",))
    cur.execute("UPDATE grammar_points SET pattern_regex=? WHERE id='n3_you_to_shinai'",
                ("(?:よう|[こごそとのぼもろお]う)としな(?:い|かった)",))
    cur.execute("UPDATE grammar_points SET pattern_regex=? WHERE id='n1_zaru'", ("ざる(?!を(?:得|え)ない)",))
    new_points = json.loads((HERE / "grammar_n3_bridge.json").read_text())
    for key, row in new_points.items():
        cur.execute(
            """INSERT OR REPLACE INTO grammar_points
               (id,jlpt,title_jp,formation,category,summary_en,summary_ru,nuance_en,nuance_ru,pattern_regex,examples_json)
               VALUES (?,3,?,?,?,?,?,?,?,?,?)""",
            (key, row["title_jp"], row["formation"], row["category"], row["summary_en"], row["summary_ru"],
             row["nuance_en"], row["nuance_ru"], row["pattern_regex"], json.dumps(row["examples"], ensure_ascii=False)),
        )
    extras = json.loads((HERE / "grammar_examples_advanced.json").read_text())
    for key, examples in extras.items():
        old, pattern = cur.execute("SELECT examples_json,pattern_regex FROM grammar_points WHERE id=?", (key,)).fetchone()
        merged = {e["jp"]: e for e in json.loads(old)}
        for e in examples:
            if not re.search(pattern, e["jp"]):
                raise ValueError(f"{key} does not match {e['jp']}")
            merged[e["jp"]] = e
        cur.execute("UPDATE grammar_points SET examples_json=? WHERE id=?", (json.dumps(list(merged.values()), ensure_ascii=False), key))

    # Upsert extended JLPT N2 grammar rules (46 -> 118 unique N2 rules)
    n2_ext_path = HERE / "grammar_n2_ext.json"
    if n2_ext_path.exists():
        for row in json.loads(n2_ext_path.read_text(encoding="utf-8")):
            cur.execute(
                """INSERT OR REPLACE INTO grammar_points
                   (id,jlpt,title_jp,formation,category,summary_en,summary_ru,nuance_en,nuance_ru,pattern_regex,examples_json)
                   VALUES (?,?,?,?,?,?,?,?,?,?,?)""",
                (
                    row["id"], row["jlpt"], row["titleJp"], row["formation"], row["category"],
                    row["summaryEn"], row["summaryRu"], row["nuanceEn"], row["nuanceRu"],
                    row["regex"], json.dumps(row["examples"], ensure_ascii=False),
                ),
            )

    # Reclassify archaic / non-Joyo kanji entries that were mis-tagged as JLPT N5
    # (preserve 100% of dictionary rows; only fix their jlpt level tag so N5 lists stay clean)
    kanji_jlpt = dict(cur.execute("SELECT literal, jlpt FROM kanji").fetchall())
    joyo_set = {r[0] for r in cur.execute("SELECT literal FROM kanji WHERE grade BETWEEN 1 AND 8").fetchall()}
    protected_n5_exprs = {
        vk.partition(":")[0]
        for (vk,) in cur.execute("SELECT item_key FROM course_packs WHERE item_type='LEXEME' AND lesson_id LIKE 'n5_%'").fetchall()
    }
    reclass_updates = []
    for lid, expr, freq_rank in cur.execute("SELECT id, expression, freq_rank FROM lexemes WHERE jlpt=5").fetchall():
        if expr in protected_n5_exprs:
            continue
        kanjis = [c for c in expr if 0x4E00 <= ord(c) <= 0x9FFF]
        if any(kanji_jlpt.get(c, 0) == 0 or c not in joyo_set for c in kanjis):
            new_jlpt = 1 if freq_rank <= 15000 else 0
            reclass_updates.append((new_jlpt, lid))
    if reclass_updates:
        cur.executemany("UPDATE lexemes SET jlpt=? WHERE id=?", reclass_updates)
        print(f"[v8] Reclassified {len(reclass_updates)} non-Joyo/archaic kanji entries out of JLPT N5")

    # Backfill missing pitch accents using Kanjium accents.txt (fixing empty reading column + katakana->hiragana)
    def _kata_to_hira(text: str) -> str:
        return "".join(chr(ord(c) - 0x60) if 0x30A1 <= ord(c) <= 0x30F6 else c for c in text)

    accents_candidates = [
        HERE / "cache" / "accents.txt",
        HERE.parent / "data-pipeline" / "cache" / "accents.txt",
    ]
    accents_file = next((p for p in accents_candidates if p.exists()), None)
    if accents_file is None:
        import urllib.request
        cache_dir = HERE / "cache"
        cache_dir.mkdir(parents=True, exist_ok=True)
        accents_file = cache_dir / "accents.txt"
        urllib.request.urlretrieve(
            "https://raw.githubusercontent.com/mifunetoshiro/kanjium/master/data/source_files/raw/accents.txt",
            accents_file,
        )
    if accents_file and accents_file.exists():
        accents, accents_hira = {}, {}
        for line in accents_file.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.rstrip("\r\n").split("\t")
            if len(parts) >= 3:
                k, r, pat = parts[0].strip(), parts[1].strip(), parts[2].strip().split(",")[0].strip()
                if not pat:
                    continue
                if not r:
                    r = k
                if not k:
                    k = r
                accents.setdefault((k, r), pat)
                accents.setdefault((r, r), pat)
                kh, rh = _kata_to_hira(k), _kata_to_hira(r)
                accents_hira.setdefault((kh, rh), pat)
                accents_hira.setdefault((rh, rh), pat)
        pitch_updates = []
        for lid, expr, rd in cur.execute(
            "SELECT id, expression, reading FROM lexemes WHERE pitch_pattern IS NULL OR TRIM(pitch_pattern)=''"
        ).fetchall():
            eh, rh = _kata_to_hira(expr), _kata_to_hira(rd)
            pat = (
                accents.get((expr, rd))
                or accents.get((rd, rd))
                or accents_hira.get((eh, rh))
                or accents_hira.get((rh, rh))
            )
            if pat:
                pitch_updates.append((pat, lid))
        if pitch_updates:
            cur.executemany("UPDATE lexemes SET pitch_pattern=? WHERE id=?", pitch_updates)
            print(f"[v8] Backfilled {len(pitch_updates)} pitch accents via Kanjium empty-reading/kana fix")

    # Populate course_packs for all 30 N3 Bridge units so completing N3 units drips contextually matched N3 vocab + kanji + grammar to FSRS
    n3_bridge_units = [
        ("n3_bridge_01", ["n3_koro_ni_wa", "n3_shidai", "n3_ta_totan", "n3_tabi_ni", "n3_uchi_ni_n3"], "modern_n3_konbini_seasons"),
        ("n3_bridge_02", ["n3_kake", "n3_kire_nai", "n3_tsuzukeru", "n3_zu_ni", "n3_ue_de"], "modern_n3_remote_work"),
        ("n3_bridge_03", ["n3_koto_kara", "n3_ni_yoru_to", "n3_okage_sei", "n3_wake_da", "n3_zuru_n3_moshikashitara"], "modern_n3_garbage_sorting"),
        ("n3_bridge_04", ["n3_darake", "n3_furi_wo_suru", "n3_gachi", "n3_gimi", "n3_ppoi"], "modern_n2_digital_detox"),
        ("n3_bridge_05", ["n3_ni_kurabete", "n3_ni_taishite", "n3_ni_totte", "n3_to_shite", "n3_toshite_wa"], "modern_n2_workstyle_career"),
        ("n3_bridge_06", ["n3_muke_muki", "n3_ni_tsuite", "n3_ni_tsuite_kan_shite", "n3_ni_tsuke", "n3_ni_kagira_zu"], "modern_n3_used_bookstore"),
        ("n3_bridge_07", ["n3_ba_hodo", "n3_hodo", "n3_koto_ka", "n3_sae_ba", "n3_sae_even"], "modern_n2_washoku_dashi"),
        ("n3_bridge_08", ["n3_dake_de_naku", "n3_ippou_de", "n3_kawari_ni", "n3_koto_wa_koto_da_ga", "n3_to_ittemo"], "modern_n2_regional_revitalization"),
        ("n3_bridge_09", ["n3_beki_da", "n3_kara_ni_wa", "n3_koto_wa_dekiru_n3", "n3_te_kureru_yokatta", "n3_koto_ni_naru"], "modern_n2_disaster_preparedness"),
        ("n3_bridge_10", ["n3_baai", "n3_to_shite_mo_n3", "n3_toshitemo", "n3_koto_naku", "n3_toori_ni"], "modern_n3_shinkansen_ekiben"),
        ("n3_bridge_11", ["n3_ka_no_you_ni", "n3_ni_chigai_n3_sou_ni_nai", "n3_wake_de_wa_nai", "n3_wake_ga_nai", "n3_you_ni_mieru"], "everyday_n3_bell"),
        ("n3_bridge_12", ["n3_kakeru_n3", "n3_koto_ni_wa", "n3_tsui_ni", "n3_you_to_shinai"], "graded_n3_stargazing"),
        ("n3_bridge_13", ["n3_saichuu", "n3_tokoro_ni", "n3_tokoro_datta", "n3_te_irai"], "starter_n3_night_train"),
        ("n3_bridge_14", ["n3_te_kara_denai", "n3_aida_while", "n3_made_ni_deadline", "n3_to_douji", "n3_ka_to_omottara"], "extensive_n3_night_express"),
        ("n3_bridge_15", ["n3_amari_ni", "n3_sei_ka", "n3_mono_dakara", "n3_bakari_ni"], "modern_n3_baito_cafe"),
        ("n3_bridge_16", ["n3_kara_koso", "n3_ni_yori_cause", "n3_tame_da", "n3_kekka", "n3_ageku"], "graded_n3_library_rain"),
        ("n3_bridge_17", ["n3_kurai_nara", "n3_nanka", "n3_koso", "n3_bakari_ka"], "graded_n3_craftsman"),
        ("n3_bridge_18", ["n3_mo_ba_mo", "n3_hanmen", "n3_wa_mochiron", "n3_to_iu_yori", "n3_ni_kawatte"], "extensive_n3_clockmaker"),
        ("n3_bridge_19", ["n3_te_hajimete", "n3_ta_mama", "n3_tsuideni", "n3_te_kuru_change"], "extensive_n3_coastal_library"),
        ("n3_bridge_20", ["n3_ta_tokoro", "n3_te_bakari", "n3_tochuu", "n3_uchi_ni_change", "n3_kiru_finish"], "modern_n3_remote_work"),
        ("n3_bridge_21", ["n3_te_tamaranai", "n3_te_shikata", "n3_te_naranai", "n3_nai_de_irarenai"], "aozora_gongitsune"),
        ("n3_bridge_22", ["n3_zuni_irarenai", "n3_tagaru", "n3_te_moraitai_polite", "n3_to_ii_na", "n3_ba_ii_noni"], "aozora_mikan"),
        ("n3_bridge_23", ["n3_ni_yotte_varies", "n3_ni_kanren", "n3_ni_tsuite_no", "n3_ni_taisuru"], "modern_n2_language_nuance"),
        ("n3_bridge_24", ["n3_kara_miru", "n3_kara_iu", "n3_to_shite_no", "n3_wo_tsuujite_time", "n3_ni_kakete"], "modern_n2_workstyle_career"),
        ("n3_bridge_25", ["n3_to_iu_koto", "n3_to_iu_koto_da", "n3_to_iu_no_wa", "n3_to_iu_to"], "modern_n2_washoku_dashi"),
        ("n3_bridge_26", ["n3_tte_iu", "n3_to_sareru", "n3_to_ittemo_ii", "n3_to_no_koto", "n3_you_ni_tanomu"], "starter_n2_bookstore"),
        ("n3_bridge_27", ["n3_to_wa_kagiranai", "n3_kamoshirenai_ga", "n3_osore", "n3_kanousei"], "modern_n2_disaster_preparedness"),
        ("n3_bridge_28", ["n3_ni_kimatte", "n3_rashii_style", "n3_mitai", "n3_wake_niwa_inai", "n3_nai_koto_wa_nai"], "modern_n2_digital_detox"),
        ("n3_bridge_29", ["n3_kke", "n3_no_kana", "n3_kotoni_natteiru", "n3_te_goran"], "modern_n3_baito_cafe"),
        ("n3_bridge_30", ["n3_saserareru_short", "n3_te_hoshikunai", "n3_nakute_sumimasu", "n3_temo_kamawanai", "n3_te_itadakemasuka"], "modern_n2_language_nuance"),
    ]
    cur.execute("DELETE FROM course_packs WHERE lesson_id LIKE 'n3_bridge_%'")
    existing_pack_lexemes = {
        k for (k,) in cur.execute("SELECT item_key FROM course_packs WHERE item_type='LEXEME'").fetchall()
    }
    n3_kanji_all = [
        r[0] for r in cur.execute(
            "SELECT literal FROM kanji WHERE jlpt=3 ORDER BY CASE WHEN freq IS NULL OR freq<=0 THEN 999999 ELSE freq END ASC, strokes ASC, literal ASC"
        ).fetchall()
    ]
    n3_kanji_set = set(n3_kanji_all)
    num_month_re = re.compile(r"^[一二三四五六七八九十百千万〇零]+[月日人年時分秒枚本個匹冊台回番歳才]?$")
    n3_vocab_candidates = []
    seen_cand = set(existing_pack_lexemes)
    for expr, rd in cur.execute(
        """SELECT expression, reading FROM lexemes
           WHERE jlpt=3 AND TRIM(gloss_ru)!='' AND gloss_ru NOT LIKE '%см.%' AND length(expression) BETWEEN 1 AND 6
           ORDER BY CASE WHEN TRIM(pitch_pattern)!='' THEN 0 ELSE 1 END,
                    CASE WHEN freq_rank IS NULL OR freq_rank<=0 THEN 999999 ELSE freq_rank END ASC,
                    id ASC"""
    ).fetchall():
        if num_month_re.match(expr):
            continue
        vk = f"{expr}:{rd}"
        if vk not in seen_cand:
            seen_cand.add(vk)
            n3_vocab_candidates.append((expr, rd, vk))

    # Load grammar example text and linked story text per unit for contextual matching
    story_content = {
        sid: txt for sid, txt in cur.execute("SELECT id, content FROM starter_texts").fetchall()
    }
    gram_examples = {}
    for gid, ex_json in cur.execute("SELECT id, examples_json FROM grammar_points WHERE jlpt=3").fetchall():
        try:
            gram_examples[gid] = "\n".join(e.get("jp", "") for e in json.loads(ex_json or "[]"))
        except Exception:
            gram_examples[gid] = ""

    unit_context = {}
    for uid, gids, sid in n3_bridge_units:
        ex_txt = "\n".join(gram_examples.get(g, "") for g in gids)
        st_txt = story_content.get(sid, "")
        unit_context[uid] = (ex_txt, st_txt)

    # Pass 1: Contextually match N3 kanji & vocab appearing directly in each unit's examples/story
    used_kanji = set()
    used_vocab = set()
    unit_kanji = {uid: [] for uid, _, _ in n3_bridge_units}
    unit_vocab = {uid: [] for uid, _, _ in n3_bridge_units}
    unit_k_cap = {uid: (13 if idx < 18 else 12) for idx, (uid, _, _) in enumerate(n3_bridge_units)}

    for pass_idx in (0, 1):  # 0 = grammar examples first, 1 = linked story second
        for uid, _, _ in n3_bridge_units:
            txt = unit_context[uid][pass_idx]
            if not txt:
                continue
            k_cap = unit_k_cap[uid]
            for ch in txt:
                if len(unit_kanji[uid]) >= k_cap:
                    break
                if ch in n3_kanji_set and ch not in used_kanji:
                    used_kanji.add(ch)
                    unit_kanji[uid].append(ch)
            if len(unit_vocab[uid]) < 25:
                for expr, _rd, vk in n3_vocab_candidates:
                    if len(unit_vocab[uid]) >= 25:
                        break
                    if len(expr) >= 2 and vk not in used_vocab and expr in txt:
                        used_vocab.add(vk)
                        unit_vocab[uid].append(vk)

    matched_k = len(used_kanji)
    matched_v = len(used_vocab)

    # Pass 2: Fill remaining slots up to exact unit quotas from frequency-ordered N3 pools
    rem_kanji = [k for k in n3_kanji_all if k not in used_kanji]
    rem_vocab = [vk for _e, _r, vk in n3_vocab_candidates if vk not in used_vocab]
    rk_i = 0
    rv_i = 0
    for uid, _, _ in n3_bridge_units:
        k_need = unit_k_cap[uid] - len(unit_kanji[uid])
        if k_need > 0:
            unit_kanji[uid].extend(rem_kanji[rk_i:rk_i + k_need])
            rk_i += k_need
        v_need = 25 - len(unit_vocab[uid])
        if v_need > 0:
            unit_vocab[uid].extend(rem_vocab[rv_i:rv_i + v_need])
            rv_i += v_need

    n3_pack_total = 0
    total_k = 0
    total_v = 0
    for uid, gids, _sid in n3_bridge_units:
        order = 0
        for gid in gids:
            cur.execute(
                "INSERT OR REPLACE INTO course_packs (lesson_id, item_type, item_key, sort_order) VALUES (?, 'GRAMMAR', ?, ?)",
                (uid, gid, order),
            )
            order += 1
            n3_pack_total += 1
        for k in unit_kanji[uid]:
            cur.execute(
                "INSERT OR REPLACE INTO course_packs (lesson_id, item_type, item_key, sort_order) VALUES (?, 'KANJI_READ', ?, ?)",
                (uid, k, order),
            )
            order += 1
            n3_pack_total += 1
            total_k += 1
        for vk in unit_vocab[uid]:
            cur.execute(
                "INSERT OR REPLACE INTO course_packs (lesson_id, item_type, item_key, sort_order) VALUES (?, 'LEXEME', ?, ?)",
                (uid, vk, order),
            )
            order += 1
            n3_pack_total += 1
            total_v += 1
    print(f"[v8] Populated 30 N3 Bridge course_packs ({n3_pack_total} items: 140 grammar, {total_k} kanji [{matched_k} contextual], {total_v} vocab [{matched_v} contextual])")


