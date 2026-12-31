#!/usr/bin/env python3
"""
Upgrade Tsumugi Core SQLite DB from Schema v7 -> Schema v8 (Stage 5C / v4.5.0).

Idempotent in-place patch over `app/src/main/assets/tsumugi_core.db.gz`:
1. Inserts 10 rich bilingual N4+ grammar rules for lessons `n4_21` & `n4_22`:
   colloquial contractions, 〜てくれませんか, 〜たらどう, 〜ように言う, 〜なさい, かな/っけ,
   colloquial って, honorific passive 〜られる, でいらっしゃる/でございます/美化語, 〜ずつ/〜み.
2. Ensures canonical kana/katakana lexemes used in cleaned course packs (`いくら`, `ゼロ`, `けが`, `レシート`, `お土産`)
   have clean `gloss_ru` rows.
3. Rebuilds `course_packs` cleanly from all 47 JSON course lessons (`n5_01..25` + `n4_01..22`).
4. Inserts `story_n4_m5` and all 10 practical everyday JLPT/Topics 25 mini-texts (`prac_01_email`..`prac_10_baito`)
   into `starter_texts`, applies the N3 bridge and refreshes the kanji and reading data.
5. Rebuilds `lexemes_fts`, bumps `metadata.schema_version = '8'`, validates `PRAGMA integrity_check`,
   and compresses back to `app/src/main/assets/tsumugi_core.db.gz`.
"""

from __future__ import annotations

import datetime
import glob
import gzip
import json
import os
import pathlib
import sqlite3
import tempfile

SCRIPT_DIR = pathlib.Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent
DB_GZ_PATH = REPO_ROOT / "app" / "src" / "main" / "assets" / "tsumugi_core.db.gz"
COURSE_DIR = REPO_ROOT / "app" / "src" / "main" / "assets" / "course"

NEW_GRAMMAR_POINTS = [
    (
        "n4_nakucha_cha_ikenai", 4, "〜なくちゃ / 〜ちゃいけない / 〜じゃだめ",
        "V-ない(без い) + くちゃ / V-て + はいけない → V-ちゃいけない・V-じゃだめ", "Obligation & Colloquial",
        "Colloquial contractions for 'must do' (〜なくちゃ/〜なきゃ) and 'must not do' (〜ちゃいけない/〜じゃだめ).",
        "Живые разговорные стяжки: 〜なくちゃ / 〜なきゃ («надо сделать») и 〜ちゃいけない / 〜じゃだめ («нельзя»).",
        "Extremely common in everyday spoken Japanese, anime, and casual workplace chats.",
        "В разговорной речи почти полностью вытесняют книжные 〜なければならない и 〜てはいけない. После звонкой で-формы ちゃ становится じゃ (飲んじゃだめ).",
        "(なくちゃ|なきゃ|ちゃいけない|じゃいけない|ちゃだめ|じゃだめ)",
        [
            {"jp": "もう七時だよ！早く行かなくちゃ。", "reading": "もうしちじだよ！はやくいかなくちゃ。", "en": "It's already 7! I have to hurry.", "ru": "Уже семь часов! Надо скорее бежать."},
            {"jp": "ここで写真を撮っちゃいけないよ。", "reading": "ここでしゃしんをとっちゃいけないよ。", "en": "You mustn't take photos here.", "ru": "Здесь нельзя фотографировать."},
            {"jp": "薬を飲んだから、お酒を飲んじゃだめだよ。", "reading": "くすりをのんだから、おさけをのんじゃだめだよ。", "en": "You took medicine, so you can't drink alcohol.", "ru": "Ты выпил лекарство, поэтому нельзя пить алкоголь."},
        ],
    ),
    (
        "n4_te_kuremasen_ka", 4, "〜てくれませんか / 〜てくれますか",
        "V-て + くれませんか / くれますか", "Requests",
        "Warm, polite request: 'Could you please do X for me?'",
        "Вежливая, дружелюбная просьба к знакомому или коллеге: «не сделаете ли для меня…?».",
        "Softer and warmer than 〜てください, less formal than 〜ていただけませんか.",
        "Звучит мягче и живее, чем учебное 〜てください (которое напоминает инструкцию), но проще офисного 〜ていただけませんか.",
        "てくれませんか|でくれませんか|てくれますか|でくれますか",
        [
            {"jp": "すみません、この漢字の読み方を教えてくれませんか。", "reading": "すみません、このかんじのよみかたをおしえてくれませんか。", "en": "Excuse me, could you tell me how to read this kanji?", "ru": "Извините, не подскажете, как читается этот кандзи?"},
            {"jp": "窓を開けてくれませんか。少し暑いです。", "reading": "まどをあけてくれませんか。すこしあついです。", "en": "Could you open the window? It's a bit hot.", "ru": "Не откроете окно? Немного жарко."},
            {"jp": "明日、駅まで迎えに来てくれますか。", "reading": "あした、えきまでむかえにきてくれますか。", "en": "Will you come pick me up at the station tomorrow?", "ru": "Встретишь меня завтра на станции?"},
        ],
    ),
    (
        "n4_tara_dou", 4, "〜たらどう(ですか)",
        "V-た + らどう(ですか)", "Advice & Suggestions",
        "Friendly suggestion: 'Why don't you try doing X?'",
        "Тактичный совет или предложение решения: «а почему бы тебе не…?».",
        "Used with peers or juniors; avoid toward superiors.",
        "Мягкое предложение выхода из ситуации. Используется среди друзей и равных (к начальнику лучше 〜てはいかがでしょうか).",
        "たらどう(ですか)?|だらどう(ですか)?",
        [
            {"jp": "疲れているなら、少し休んだらどうですか。", "reading": "つかれているなら、すこしやすんだらどうですか。", "en": "If you're tired, why don't you rest a bit?", "ru": "Раз ты устал, почему бы немного не отдохнуть?"},
            {"jp": "分からないところは先生に聞いたらどう？", "reading": "わからないところはせんせいにきいたらどう？", "en": "Why not ask the teacher about the parts you don't understand?", "ru": "А почему бы не спросить у учителя то, что непонятно?"},
            {"jp": "本番の前に声に出して練習したらどうですか。", "reading": "ほんばんのまえにこえにだしてれんしゅうしたらどうですか。", "en": "How about practicing aloud before the real event?", "ru": "Почему бы не прорепетировать вслух перед выступлением?"},
        ],
    ),
    (
        "n4_you_ni_iu_tanomu", 4, "〜ように言う / 〜ように頼む",
        "V-る / V-ない + ように言う・頼む・伝える", "Reported Speech",
        "Indirect commands and requests: 'tell/ask someone to (not) do X'.",
        "Косвенная передача указаний и просьб: «сказать / попросить / передать, чтобы (не) сделал…».",
        "Replaces direct imperative quotes smoothly in reported speech.",
        "Нельзя ставить повелительную форму перед ように — только словарную или ない-форму (遅れないように言われた).",
        "ように(言|い|頼|たの|伝|つた|注意)",
        [
            {"jp": "先生に毎日漢字を復習するように言われました。", "reading": "せんせいにまいにちかんじをふくしゅうするようにいわれました。", "en": "The teacher told me to review kanji every day.", "ru": "Учитель велел мне каждый день повторять кандзи."},
            {"jp": "母に傘を忘れないように言われました。", "reading": "ははにかさをわすれないようにいわれました。", "en": "My mother told me not to forget my umbrella.", "ru": "Мама сказала мне не забыть зонт."},
            {"jp": "佐藤さんに資料を確認するように頼みました。", "reading": "さとうさんにしりょうをかくにんするようにたのみました。", "en": "I asked Sato-san to check the documents.", "ru": "Я попросил Сато-сан проверить материалы."},
        ],
    ),
    (
        "n4_nasai", 4, "〜なさい",
        "V-ます основа + なさい", "Imperatives",
        "Firm polite command used by parents, teachers, and exam instructions.",
        "Твёрдое указание сверху вниз (родители, учителя, формулировки заданий JLPT): «сделай(те)!».",
        "Politer than blunt imperative (食べろ), but strictly downward in hierarchy.",
        "Никогда не используется к старшим и незнакомцам, зато постоянно встречается в заданиях тестов: 答えなさい, 選びなさい.",
        "なさい",
        [
            {"jp": "次の質問を読んで、正しい答えを選びなさい。", "reading": "つぎのしつもんをよんで、ただしいこたえをえらびなさい。", "en": "Read the following question and choose the correct answer.", "ru": "Прочитайте следующий вопрос и выберите правильный ответ."},
            {"jp": "もう遅いから、早く寝なさい。", "reading": "もうおそいから、はやくねなさい。", "en": "It's already late, go to sleep right now.", "ru": "Уже поздно, скорее ложись спать."},
            {"jp": "出かける前に手を洗いなさい。", "reading": "でかけるまえにてをあらいなさい。", "en": "Wash your hands before going out.", "ru": "Помой руки перед выходом."},
        ],
    ),
    (
        "n4_final_particles_kana_kke", 4, "〜かな / 〜っけ / 〜なあ / 〜わ",
        "Простая форма + かな / っけ / なあ / わ", "Sentence-Ending Particles",
        "Expressive final particles: wondering (かな), recalling (っけ), admiration (なあ).",
        "Живые финальные частицы: размышление かな («интересно…»), припоминание っけ («напомни…»), чувство なあ, мягкое わ.",
        "Essential for sounding natural and understanding spoken Japanese nuances.",
        "После существительных и な-прилагательных っけ обычно идёт через прошедшее だったっけ («когда это было, напомни?»).",
        "(かな|っけ|なあ|なぁ)[。？！?]?$",
        [
            {"jp": "明日の会議、何時からだったっけ？", "reading": "あしたのかいぎ、なんじからだったっけ？", "en": "What time was tomorrow's meeting again?", "ru": "Напомни, со скольких завтра собрание?"},
            {"jp": "駅前の新しいカフェ、美味しいかな。", "reading": "えきまえのあたらしいかふぇ、おいしいかな。", "en": "I wonder if the new cafe by the station is good.", "ru": "Интересно, в новом кафе у станции вкусно?"},
            {"jp": "今年の夏も京都へ行ってみたいなあ。", "reading": "ことしのなつもきょうとへいってみたいなあ。", "en": "I'd really love to visit Kyoto this summer too.", "ru": "Эх, так хочется этим летом снова съездить в Киото!"},
        ],
    ),
    (
        "n4_colloquial_tte", 4, "〜って (разговорная тема и цитата)",
        "N / Фраза + って", "Colloquial Speech",
        "Casual equivalent of topic は / という / quotation と.",
        "Разговорный эквивалент темы は, определения という («под названием…») и цитаты と («мол, говорят…»).",
        "Ubiquitous in everyday conversation among friends and family.",
        "Одно короткое って заменяет три письменных связки: 佐藤さんって誰？ («Кто такой этот Сато?»), 明日雨だって («Говорят, завтра дождь»).",
        "って",
        [
            {"jp": "駅前の新しいカフェって、もう行った？", "reading": "えきまえのあたらしいかふぇって、もういった？", "en": "Have you been to that new cafe by the station yet?", "ru": "Ты уже ходила в то новое кафе у станции?"},
            {"jp": "明日は雨が降るって聞いたよ。", "reading": "あしたはあめがふるってきいたよ。", "en": "I heard it's going to rain tomorrow.", "ru": "Я слышал, что завтра пойдёт дождь."},
            {"jp": "この言葉って、どういう意味ですか。", "reading": "このことばって、どういういみですか。", "en": "What does this word mean?", "ru": "А что означает это слово?"},
        ],
    ),
    (
        "n4_honorific_passive", 4, "V-られる / V-れる (уважительный пассив Сонкэйго)",
        "Форма пассива глагола (行く→行かれる, する→される)", "Keigo (Sonkeigo)",
        "Modern honorific passive: the most common light Sonkeigo in offices and news.",
        "Современный уважительный пассив — самый частый и естественный способ вежливо описать действия старших.",
        "Works cleanly with single-mora verbs and compound する verbs (参加される); never stack with お〜になる.",
        "Легче формулы おVになる и идеально подходит к する-глаголам (出席される, 参加される). Главное — не смешивать с お〜になる (ошибка 二重敬語!).",
        "(され|られ|かれ|まれ|たれ|なれ|ばれ)(ます|ました|る|た|て)",
        [
            {"jp": "社長も明日の会議に参加される予定です。", "reading": "しゃちょうもあしたのかいぎにさんかされるよていです。", "en": "The president also plans to attend tomorrow's meeting.", "ru": "Директор тоже планирует участвовать в завтрашнем совещании."},
            {"jp": "山田先生はもう帰られましたか。", "reading": "やまだせんせいはもうかえられましたか。", "en": "Has Professor Yamada already gone home?", "ru": "Ямада-сэнсэй уже ушёл домой?"},
            {"jp": "高橋部長は来週、大阪へ出張されます。", "reading": "たかはしぶちょうはらいしゅう、おおさかへしゅっちょうされます。", "en": "Manager Takahashi is going on a business trip to Osaka next week.", "ru": "Начальник Такахаси на следующей неделе едет в командировку в Осаку."},
        ],
    ),
    (
        "n4_de_irassharu_gozaimasu", 4, "でいらっしゃる / でございます / 美化語",
        "N + でいらっしゃる (уваж.) · N + でございます (тэйнэйго) · お/ご + N", "Keigo (Teineigo & Sonkeigo)",
        "Polite copulas (でございます / でいらっしゃる), beautification prefixes (美化語), and avoiding double keigo.",
        "Высшие формы связки です (でございます / でいらっしゃる), «красивые» слова 美化語 (お茶・ご飯) и запрет двойного кэйго (二重敬語).",
        "Never stack two honorifics on one verb (× お読みになられる, × おっしゃられる).",
        "でございます вежливо заменяет です для вещей/компании; でいらっしゃる — уважительно для людей. Никогда не говорите × おっしゃられる или × 召し上がられる!",
        "(でいらっしゃ|でございます|ございます)",
        [
            {"jp": "こちらが本日の資料でございます。", "reading": "こちらがほんじつのしりょうでございます。", "en": "Here are today's materials.", "ru": "Вот материалы на сегодня."},
            {"jp": "あの方が佐藤先生でいらっしゃいます。", "reading": "あのかたがさとうせんせいでいらっしゃいます。", "en": "That person over there is Professor Sato.", "ru": "Вон тот человек — профессор Сато."},
            {"jp": "お茶をご用意いたしましたので、どうぞ。", "reading": "おちゃをごよういいたしましたので、どうぞ。", "en": "I have prepared tea for you, please enjoy.", "ru": "Я приготовила чай, пожалуйста, угощайтесь."},
        ],
    ),
    (
        "n4_zutsu_mi", 4, "〜ずつ / 〜み (равные порции и оттенки качества)",
        "Количество + ずつ · Основа い-прил. + み (楽しみ・強み・痛み)", "Suffixes & N3 Bridge",
        "〜ずつ ('each / at a time') and 〜み (abstract felt quality vs objective 〜さ).",
        "〜ずつ («по N за раз / поровну») и суффикс 〜み для внутреннего качества/ощущения (楽しみ, 強み, 痛み).",
        "Compare 強さ (physical strength) vs 強み (personal strength / advantage).",
        "毎日少しずつ («понемногу каждый день») — одна из самых частых японских фраз. Суффикс 〜み создаёт существительное с живым эмоциональным оттенком.",
        "(ずつ|楽しみ|強み|弱み|痛み|温かみ|深み)",
        [
            {"jp": "毎日少しずつ日本語を勉強し続けています。", "reading": "まいにちすこしずつにほんごをべんきょうしつづけています。", "en": "I keep studying Japanese little by little every day.", "ru": "Я продолжаю учить японский понемногу каждый день."},
            {"jp": "資料を一人に二枚ずつ配ってください。", "reading": "しりょうをひとりににまいずつくばってください。", "en": "Please hand out two sheets to each person.", "ru": "Раздайте, пожалуйста, по два листа каждому."},
            {"jp": "英語とロシア語が話せるのが私の強みです。", "reading": "えいごとろしあごがはなせるのがわたしのつよみです。", "en": "Being able to speak English and Russian is my strength.", "ru": "Умение говорить по-английски и по-русски — моя сильная сторона."},
        ],
    ),
]

CANONICAL_EXTRA_LEXEMES = [
    ("いくら", "いくら", "adverb (fukushi),noun", "how much; how many", "сколько (стоит); сколько", 230, 5, "1"),
    ("ゼロ", "ゼロ", "noun", "zero; naught", "ноль; зеро", 550, 5, "1"),
    ("けが", "けが", "noun,suru verb", "injury; hurt; wound", "травма; ранение; ушиб", 1450, 4, "2"),
    ("レシート", "レシート", "noun", "receipt", "чек; квитанция", 1600, 4, "2"),
    ("お土産", "おみやげ", "noun", "souvenir; local specialty gift", "сувенир; гостинец из поездки", 1300, 4, "0"),
    ("お祭り", "おまつり", "noun", "festival; feast; carnival (matsuri)", "праздник; традиционный фестиваль мацури", 1200, 4, "0"),
    ("一日", "ついたち", "noun", "first day of the month", "первое число месяца (1-е)", 420, 5, "4"),
    ("十四日", "じゅうよっか", "noun", "14th day of the month; 14 days", "четырнадцатое число месяца (14-е)", 980, 5, "3"),
    ("二十日", "はつか", "noun", "20th day of the month; 20 days", "двадцатое число месяца (20-е)", 720, 5, "0"),
    ("二十四日", "にじゅうよっか", "noun", "24th day of the month", "двадцать четвёртое число месяца (24-е)", 1150, 5, "5"),
    ("匹", "ひき", "counter", "counter for small animals", "счётный суффикс для небольших животных (кошки, собаки, рыбы)", 680, 5, "0"),
    ("杯", "はい", "counter", "counter for cupfuls / bowls", "счётный суффикс для чашек, стаканов и мисок", 690, 5, "0"),
    ("歳", "さい", "counter", "years old (age counter)", "счётный суффикс возраста (лет/года)", 480, 5, "0"),
    ("階", "かい", "counter", "floor / story of a building", "этаж (счётный суффикс этажей)", 540, 5, "0"),
    ("個", "こ", "counter", "counter for small objects", "штука (счётный суффикс для мелких предметов)", 520, 5, "0"),
    ("その", "その", "pre-noun adjectival", "that (near listener)", "этот, тот (около собеседника)", 120, 5, "0"),
    ("ここ", "ここ", "pronoun", "here; this place", "здесь, тут, это место", 140, 5, "0"),
    ("そこ", "そこ", "pronoun", "there (place relatively near listener)", "там (около собеседника)", 150, 5, "0"),
    ("あそこ", "あそこ", "pronoun", "over there; that place", "вон там (далеко от обоих)", 220, 5, "0"),
    ("どこ", "どこ", "pronoun", "where; what place", "где; куда; какое место", 180, 5, "1"),
    ("ちょっと", "ちょっと", "adverb", "a little; a bit; just a moment", "немного, чуть-чуть; минуточку", 160, 5, "1"),
    ("どうして", "どうして", "adverb", "why; for what reason; how", "почему; зачем; как так", 240, 5, "1"),
]

# Unconditional overrides replacing broken Warodai homonyms, "см." stubs, and archaic first senses
CURATED_COURSE_GLOSS_OVERRIDES: list[tuple[str, str, str, int | None]] = [
    # (expression, reading, clean_gloss_ru, optional_jlpt)
    ("歳", "さい", "лет / года (счётный суффикс возраста)", 5),
    ("貼る", "はる", "клеить; наклеивать; приклеивать", 4),
    ("あの", "あの", "тот (вон там); э-э… (пауза в речи)", 5),
    ("掛ける", "かける", "вешать; надевать (очки); звонить (по телефону); тратить (время/деньги)", 4),
    ("その", "その", "этот, тот (около собеседника)", 5),
    ("ここ", "ここ", "здесь, тут, это место", 5),
    ("そこ", "そこ", "там (около собеседника)", 5),
    ("あそこ", "あそこ", "вон там (далеко от обоих)", 5),
    ("どこ", "どこ", "где; куда; какое место", 5),
    ("ちょっと", "ちょっと", "немного, чуть-чуть; минуточку", 5),
    ("どうして", "どうして", "почему; зачем; как так", 5),
    ("お祝い", "おいわい", "поздравление; празднование; подарок к празднику", 5),
    ("レジ", "レジ", "касса; кассовый аппарат", 5),
    ("レジ", "れじ", "касса; кассовый аппарат", 5),
    ("高校", "こうこう", "старшая школа (10–12 классы)", 5),
    ("お土産", "おみやげ", "сувенир; гостинец из поездки", 4),
    ("終電", "しゅうでん", "последняя электричка (ночью)", 4),
    ("ビザ", "ビザ", "виза (въездная)", 4),
    ("ビザ", "びざ", "виза (въездная)", 4),
    ("税金", "ぜいきん", "налог; пошлина", 4),
    ("お世話", "おせわ", "забота; помощь; попечение", 4),
    ("お礼", "おれい", "благодарность; поклон; подарок в знак благодарности", 4),
    ("先ほど", "さきほど", "недавно; только что (вежл.)", 4),
    ("コピー", "コピー", "копия; ксерокопия; копирование", 4),
    ("コピー", "こぴー", "копия; ксерокопия; копирование", 4),
    ("二", "に", "два (2)", 5),
    ("四", "し", "четыре (4)", 5),
    ("千", "せん", "тысяча (1000)", 5),
    ("車", "くるま", "машина; автомобиль; колесо", 5),
    ("毎晩", "まいばん", "каждый вечер; каждую ночь", 5),
    ("片仮名", "カタカナ", "катакана (слоговая азбука для заимствований)", 5),
    ("片仮名", "かたかな", "катакана (слоговая азбука для заимствований)", 5),
    ("布団", "ふとん", "футон (японский матрас и одеяло)", 4),
    ("焼く", "やく", "жарить; печь; запекать; сжигать", 4),
    ("届ける", "とどける", "доставлять; передавать; подавать заявление", 4),
    ("中華", "ちゅうか", "китайская кухня; китайский (стиль)", 4),
    ("市民", "しみん", "горожанин; житель города; гражданин", 4),
    ("寒い", "さむい", "холодный (о погоде/воздухе)", 5),
]


def main() -> None:
    if not DB_GZ_PATH.exists():
        raise FileNotFoundError(f"Missing {DB_GZ_PATH}")

    tmp_fd, tmp_path = tempfile.mkstemp(suffix=".db")
    os.close(tmp_fd)
    try:
        print(f"[v8] Extracting {DB_GZ_PATH}...")
        with gzip.open(DB_GZ_PATH, "rb") as f_in, open(tmp_path, "wb") as f_out:
            while True:
                chunk = f_in.read(1024 * 1024)
                if not chunk:
                    break
                f_out.write(chunk)

        conn = sqlite3.connect(tmp_path)
        cur = conn.cursor()

        # 1. Insert 10 new N4+ grammar rules
        for row in NEW_GRAMMAR_POINTS:
            gid, jlpt, title_jp, formation, cat, sum_en, sum_ru, nua_en, nua_ru, regex, exs = row
            cur.execute(
                """
                INSERT OR REPLACE INTO grammar_points
                (id, jlpt, title_jp, formation, category, summary_en, summary_ru, nuance_en, nuance_ru, pattern_regex, examples_json)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (gid, jlpt, title_jp, formation, cat, sum_en, sum_ru, nua_en, nua_ru, regex, json.dumps(exs, ensure_ascii=False)),
            )
        total_grammar = cur.execute("SELECT COUNT(*) FROM grammar_points").fetchone()[0]
        print(f"[v8] Upserted {len(NEW_GRAMMAR_POINTS)} N4+ grammar rules (total grammar_points = {total_grammar})")

        # 2. Ensure canonical lexemes exist with gloss_ru
        lexemes_added = 0
        for expr, rd, pos, g_en, g_ru, freq, jlpt, pitch in CANONICAL_EXTRA_LEXEMES:
            existing = cur.execute(
                "SELECT id, gloss_ru FROM lexemes WHERE expression=? AND reading=? ORDER BY freq_rank ASC LIMIT 1",
                (expr, rd),
            ).fetchone()
            if existing is None:
                cur.execute(
                    """
                    INSERT INTO lexemes (expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    (expr, rd, pos, g_en, g_ru, freq, jlpt, pitch),
                )
                lexemes_added += 1
            elif not (existing[1] or "").strip():
                cur.execute("UPDATE lexemes SET gloss_ru=? WHERE id=?", (g_ru, existing[0]))

        # 2b. Apply curated Russian gloss overrides fixing broken Warodai homonyms/stubs
        overrides_applied = 0
        for expr, rd, clean_ru, jlpt_opt in CURATED_COURSE_GLOSS_OVERRIDES:
            rows = cur.execute(
                "SELECT id FROM lexemes WHERE expression=? AND reading=?",
                (expr, rd),
            ).fetchall()
            for (lid,) in rows:
                if jlpt_opt is not None:
                    cur.execute("UPDATE lexemes SET gloss_ru=?, jlpt=? WHERE id=?", (clean_ru, jlpt_opt, lid))
                else:
                    cur.execute("UPDATE lexemes SET gloss_ru=? WHERE id=?", (clean_ru, lid))
                overrides_applied += 1
        print(f"[v8] Verified canonical extra lexemes (inserted={lexemes_added}, curated_overrides={overrides_applied})")

        # 3. Rebuild course_packs cleanly from all 47 JSON lessons
        cur.execute("DELETE FROM course_packs")
        pack_rows = 0
        lesson_files = sorted(glob.glob(str(COURSE_DIR / "n5" / "lesson_*.json"))) + \
            sorted(glob.glob(str(COURSE_DIR / "n4" / "lesson_*.json")))
        for lf in lesson_files:
            d = json.load(open(lf, encoding="utf-8"))
            lid = d["id"]
            order = 0
            for gid in dict.fromkeys(d.get("grammarIds", [])):
                cur.execute(
                    "INSERT OR REPLACE INTO course_packs (lesson_id, item_type, item_key, sort_order) VALUES (?, 'GRAMMAR', ?, ?)",
                    (lid, gid, order),
                )
                order += 1
                pack_rows += 1
            for k in dict.fromkeys(d.get("kanjiChars", [])):
                cur.execute(
                    "INSERT OR REPLACE INTO course_packs (lesson_id, item_type, item_key, sort_order) VALUES (?, 'KANJI_READ', ?, ?)",
                    (lid, k, order),
                )
                order += 1
                pack_rows += 1
            for vk in dict.fromkeys(d.get("vocabKeys", [])):
                cur.execute(
                    "INSERT OR REPLACE INTO course_packs (lesson_id, item_type, item_key, sort_order) VALUES (?, 'LEXEME', ?, ?)",
                    (lid, vk, order),
                )
                order += 1
                pack_rows += 1
        print(f"[v8] Rebuilt course_packs across {len(lesson_files)} lessons ({pack_rows} items)")

        # Verify 0 missing grammarIds and 0 empty gloss_ru in course_packs
        missing_g = cur.execute(
            """
            SELECT cp.lesson_id, cp.item_key FROM course_packs cp
            LEFT JOIN grammar_points g ON g.id = cp.item_key
            WHERE cp.item_type = 'GRAMMAR' AND g.id IS NULL
            """
        ).fetchall()
        assert not missing_g, f"Missing grammar_points in course_packs: {missing_g}"

        missing_v = []
        for lid, vk in cur.execute("SELECT lesson_id, item_key FROM course_packs WHERE item_type='LEXEME'").fetchall():
            expr, _, rd = vk.partition(":")
            r = cur.execute(
                "SELECT gloss_ru FROM lexemes WHERE expression=? AND reading=? AND gloss_ru != '' LIMIT 1",
                (expr, rd),
            ).fetchone()
            if not r:
                r = cur.execute(
                    "SELECT gloss_ru FROM lexemes WHERE expression=? AND gloss_ru != '' ORDER BY freq_rank ASC LIMIT 1",
                    (expr,),
                ).fetchone()
            if not r:
                missing_v.append((lid, vk))
        assert not missing_v, f"Missing gloss_ru for course_packs lexemes: {missing_v[:10]}"
        print("[v8] Verified 100% grammar_points & 100% gloss_ru coverage across all 47 lessons!")

        # Always import every course reading, including corrected earlier modules.
        for story_file in sorted(COURSE_DIR.glob("n[45]/story_*.json")):
            story = json.loads(story_file.read_text(encoding="utf-8"))
            level = story_file.parent.name.upper()
            cur.execute(
                """INSERT OR REPLACE INTO starter_texts
                   (id, title_jp, title_en, title_ru, author_jp, author_en, level_hint, license, content)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                (story["id"], story["titleJp"], story["titleEn"], story["titleRu"],
                 f"紡ぎコース ({level})", f"Tsumugi Course ({level})", level, "CC0-1.0",
                 "\n\n".join(p["jp"] for p in story["paragraphs"])),
            )

        practicals = json.load(open(COURSE_DIR / "practical_mini_texts.json", encoding="utf-8"))
        for pm in practicals:
            cur.execute(
                """
                INSERT OR REPLACE INTO starter_texts
                (id, title_jp, title_en, title_ru, author_jp, author_en, level_hint, license, content)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    pm["id"],
                    pm["titleJp"],
                    pm["titleEn"],
                    f"{pm['genreRu']} · {pm['titleRu']}",
                    f"実用読解 ({pm['genreJp']})",
                    f"Practical Reading ({pm['genreJp']})",
                    f"N{pm['jlpt']}",
                    "CC0-1.0",
                    pm["contentJp"],
                ),
            )
        from course_revision import apply_revision
        apply_revision(cur)
        total_starters = cur.execute("SELECT COUNT(*) FROM starter_texts").fetchone()[0]
        print(f"[v8] Upserted all course stories + {len(practicals)} practical mini-texts (total starter_texts = {total_starters})")

        for key, table in (("grammar", "grammar_points"), ("lexeme", "lexemes"), ("starter_text", "starter_texts")):
            count = cur.execute("SELECT COUNT(*) FROM " + table).fetchone()[0]
            cur.execute("INSERT OR REPLACE INTO metadata(key,value) VALUES (?,?)", (key + "_count", str(count)))

        # 5. Drop retired legacy table & redundant index, rebuild & optimize FTS5, and VACUUM
        cur.execute("DROP TABLE IF EXISTS learning_units")
        cur.execute("DELETE FROM metadata WHERE key = 'unit_count'")
        cur.execute("DROP INDEX IF EXISTS idx_word_sentences_expr")
        cur.execute("INSERT INTO lexemes_fts(lexemes_fts) VALUES('rebuild')")
        cur.execute("INSERT INTO lexemes_fts(lexemes_fts) VALUES('optimize')")
        print("[v8] Rebuilt and optimized lexemes_fts index")

        cur.execute("CREATE TABLE IF NOT EXISTS metadata (key TEXT PRIMARY KEY, value TEXT)")
        cur.execute("INSERT OR REPLACE INTO metadata (key, value) VALUES ('schema_version', '8')")
        cur.execute(
            "INSERT OR REPLACE INTO metadata (key, value) VALUES ('updated_at', ?)",
            (datetime.datetime.now(datetime.timezone.utc).isoformat(),),
        )
        conn.commit()
        conn.execute("VACUUM")

        ic = cur.execute("PRAGMA integrity_check").fetchone()[0]
        assert ic == "ok", f"Integrity check failed: {ic}"
        conn.close()

        print(f"[v8] Integrity check OK! Compressing back to {DB_GZ_PATH}...")
        tmp_gz = str(DB_GZ_PATH) + ".tmp"
        with open(tmp_path, "rb") as f_in, gzip.open(tmp_gz, "wb", compresslevel=6) as f_out:
            while True:
                chunk = f_in.read(1024 * 1024)
                if not chunk:
                    break
                f_out.write(chunk)
        os.replace(tmp_gz, DB_GZ_PATH)
        size_mb = DB_GZ_PATH.stat().st_size / (1024 * 1024)
        print(f"[v8] Done! {DB_GZ_PATH.name} = {size_mb:.2f} MiB (Schema v8)")
    finally:
        if os.path.exists(tmp_path):
            os.unlink(tmp_path)


if __name__ == "__main__":
    main()
