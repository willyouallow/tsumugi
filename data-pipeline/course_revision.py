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
    for text in json.loads((HERE / "extra_readings.json").read_text()):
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

    # Fill genuinely empty Russian glosses on high-frequency N5/everyday lexemes (original CC0 glosses)
    empty_n5_cc0_ru = {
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
    }
    for (expr, read), ru_gloss in empty_n5_cc0_ru.items():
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
