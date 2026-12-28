#!/usr/bin/env python3
"""
Upgrades Tsumugi Core SQLite DB from Schema v4 -> Schema v5:
  1. Adds 12 foundational N5 grammar rules (total 80 N5 rules, 291 total N5-N1).
  2. Upgrades EVERY N5 grammar rule (all 80/80) to have 3-4 natural bilingual examples
     (jp, hiragana reading, en, ru).
  3. Creates and populates the `course_packs` table mapping all 25 N5 lessons (`n5_01`..`n5_25`)
     to all 80 N5 grammar rules, all 103 N5 kanji, and ~800 verified N5 lexemes (`expression:reading`).
     If JSON lesson assets exist under `app/src/main/assets/course/n5/lesson_XX.json`, their
     exact vocab/kanji/grammar lists take priority for those lessons.
  4. Seeds any controlled module stories (`story_m*.json`) into `starter_texts` if present.
  5. Bumps `meta.schema_version = '5'`, runs integrity checks & VACUUM, and gzips cleanly.
"""

import argparse
import glob
import gzip
import json
import os
import shutil
import sqlite3
import tempfile

# ==================== 12 NEW N5 GRAMMAR RULES (68 -> 80) ====================

NEW_N5_GRAMMAR = [
    (
        "n5_masu_past", 5, "〜ます / 〜ました / 〜ません / 〜ませんでした",
        "V-ます stem + ます / ません / ました / ませんでした", "Verbs",
        "Polite verb tense & polarity matrix (present/future, negative, past, past negative).",
        "Четыре вежливые формы глагола: настоящее/будущее, отрицание, прошедшее и прошедшее отрицательное.",
        "In Japanese, non-past (〜ます) covers both habitual actions and future plans depending on time words (毎日 vs 明日).",
        "Непрошедшая форма 〜ます передаёт и регулярное действие (毎日), и будущее время (明日). Окончания одинаковы для всех 3 групп глаголов!",
        "(?:ません(?:でした)?|ました|ます)",
        [
            {"jp": "毎日七時に起きます。", "reading": "まいにちしちじにおきます。", "en": "I wake up at seven every day.", "ru": "Я каждый день встаю в семь часов."},
            {"jp": "昨日は学校へ行きませんでした。", "reading": "きのうはがっこうへいきませんでした。", "en": "I did not go to school yesterday.", "ru": "Вчера я не ходил в школу."},
            {"jp": "今朝コーヒーを飲みました。", "reading": "けさこーひーをのみました。", "en": "I drank coffee this morning.", "ru": "Сегодня утром я выпил кофе."},
            {"jp": "明日は働きません。", "reading": "あしたははたらきません。", "en": "I will not work tomorrow.", "ru": "Завтра я не работаю."},
        ],
    ),
    (
        "n5_verb_groups", 5, "動詞の3グループ (五段・一段・不規則)",
        "Group 1 (う-verbs / 5 stems) · Group 2 (〜いる/〜える) · Group 3 (する・来る)", "Verbs",
        "The 3 Japanese verb classes and the 5-stem (a-i-u-e-o) conjugation architecture.",
        "Три группы японских глаголов и логика 5 основ (ряды а-и-у-э-о), из которых выводятся все формы.",
        "Group 2 (Ichidan) drops る directly; Group 1 (Godan) shifts its final vowel across a-i-u-e-o (書く→書かない/書きます/書く/書ける/書こう). Watch Godan exceptions like 帰る, 走る, 入る.",
        "Глаголы 2-й группы просто отбрасывают る (食べる→食べます). Глаголы 1-й группы меняют последнюю гласную по ряду а-и-у-э-о (書く→書かない/書きます/書く/書ける/書こう). Запомни частые исключения 1-й группы на 〜る: 帰る, 入る, 走る, 知る!",
        "(?:します|きます|食べます|見ます|書きます|飲みます)",
        [
            {"jp": "家で日本語を勉強します。", "reading": "いえでにほんごをべんきょうします。", "en": "I study Japanese at home.", "ru": "Я учу японский дома."},
            {"jp": "朝ご飯を食べてから出ます。", "reading": "あさごはんをたべてからでます。", "en": "I leave after eating breakfast.", "ru": "Я выхожу после завтрака."},
            {"jp": "夜七時に家へ帰ります。", "reading": "よるしちじにいえへかえります。", "en": "I return home at 7 p.m.", "ru": "Я возвращаюсь домой в семь вечера."},
            {"jp": "駅で友達に会います。", "reading": "えきでともだちにあいます。", "en": "I meet my friend at the station.", "ru": "Я встречаюсь с другом на станции."},
        ],
    ),
    (
        "n5_ageru_morau_kureru", 5, "あげる / もらう / くれる",
        "Giver は Receiver に Object を あげる/くれる · Receiver は Giver に/から Object を もらう", "Giving & Receiving",
        "Basic object giving & receiving verbs governed by speaker perspective.",
        "Базовые глаголы дарения и получения предметов: あげる (даю от себя), くれる (дают мне), もらう (получаю от кого-то).",
        "Never use あげる when someone gives something to you — always use くれる! With もらう, the receiver is the subject and the giver takes に or から.",
        "Когда дарят ТЕБЕ, никогда не говори あげる — только くれる! С もらう подлежащее — получатель, а даритель маркируется частицей に или から.",
        "(?:あげ(?:ます|ました|る|た)|もらい(?:ます|ました)|もら(?:う|った)|くれ(?:ます|ました|る|た))",
        [
            {"jp": "誕生日に友達に花をあげました。", "reading": "たんじょうびにともだちにはなをあげました。", "en": "I gave flowers to my friend on their birthday.", "ru": "Я подарил другу цветы на день рождения."},
            {"jp": "母は私に時計をくれました。", "reading": "はははわたしにとけいをくれました。", "en": "My mother gave me a watch.", "ru": "Мама подарила мне часы."},
            {"jp": "先生から日本の本をもらいました。", "reading": "せんせいからにほんのほんをもらいました。", "en": "I received a Japanese book from my teacher.", "ru": "Я получил японскую книгу от учителя."},
            {"jp": "弟に新しいかばんをあげます。", "reading": "おとうとにあたらしいかばんをあげます。", "en": "I will give a new bag to my younger brother.", "ru": "Я подарю младшему брату новую сумку."},
        ],
    ),
    (
        "n5_i_adjective", 5, "い形容詞 (い-прилагательные: 4 формы)",
        "〜い / 〜くない / 〜かった / 〜くなかった (+ です)", "Adjectives",
        "Conjugation of い-adjectives across tense and polarity, including irregular いい → よくない/よかった.",
        "Спряжение い-прилагательных по 4 формам (настоящее, отрицание, прошедшее, прошедшее отрицательное) и исключение いい.",
        "Do NOT add だ after an い-adjective, and NEVER say 高くないでした — use 高くなかったです (or 高くありませんでした). いい always conjugates from よい (よくない, よかった).",
        "К い-прилагательным НЕ добавляют だ, а в прошедшем отрицании меняют само прилагательное: 高くなかったです. Исключение いい всегда спрягается от основы よ: よくない, よかった, よくなかった!",
        "(?:くなかった|くない|かった)です",
        [
            {"jp": "この店は安くておいしいです。", "reading": "このみせはやすくておいしいです。", "en": "This shop is cheap and delicious.", "ru": "Этот магазин дешёвый и вкусный."},
            {"jp": "昨日はあまり寒くなかったです。", "reading": "きのうはあまりさむくなかったです。", "en": "Yesterday was not very cold.", "ru": "Вчера было не очень холодно."},
            {"jp": "旅行はとても楽しかったです。", "reading": "りょこうはとてもたのしかったです。", "en": "The trip was very fun.", "ru": "Путешествие было очень весёлым."},
            {"jp": "今日は天気がよくないです。", "reading": "きょうはてんきがよくないです。", "en": "The weather is not good today.", "ru": "Сегодня погода нехорошая."},
        ],
    ),
    (
        "n5_na_adjective", 5, "な形容詞 (な-прилагательные: 4 формы)",
        "N修飾: Stem + な + N · 述語: Stem + です / じゃありません / でした / じゃありませんでした", "Adjectives",
        "Noun modification (+な) and 4 predicate forms of な-adjectives (same copula pattern as nouns).",
        "な-прилагательные: перед существительным добавляется な, а в конце фразы они спрягаются точно так же, как существительные (です/じゃない/だった).",
        "Watch out for きれい (pretty/clean), 有名 (famous), and 嫌い (disliked) — they end in い sound but are な-adjectives! Say きれいな花, NOT きれいい花.",
        "Осторожно с ложными い-прилагательными: きれい (красивый/чистый), 有名 (известный) и 嫌い (нелюбимый) — это な-прилагательные! Правильно: きれいな部屋, 静かじゃなかったです.",
        "(?:静か|きれい|有名|元気|親切|便利|暇|好き|大切)(?:な|です|でした|じゃ(?:ない|ありません))",
        [
            {"jp": "京都は静かな町です。", "reading": "きょうとはしずかなまちです。", "en": "Kyoto is a quiet town.", "ru": "Киото — тихий город."},
            {"jp": "先週は全然暇じゃありませんでした。", "reading": "せんしゅうはぜんぜんひまじゃありませんでした。", "en": "I was not free at all last week.", "ru": "На прошлой неделе я совсем не был свободен."},
            {"jp": "ここは駅に近くて便利です。", "reading": "ここはえきにちかくてべんりです。", "en": "This place is close to the station and convenient.", "ru": "Здесь близко к станции и удобно."},
            {"jp": "公園はとてもきれいでした。", "reading": "こうえんはとてもきれいでした。", "en": "The park was very beautiful.", "ru": "Парк был очень красивым."},
        ],
    ),
    (
        "n5_counters_basic", 5, "助数詞 (つ・人・枚・本・冊・台・回)",
        "Object + を + Number + Counter + V (adverbial position)", "Counters",
        "Essential N5 Japanese counters for general objects, people, flat items, long items, books, machines, and times.",
        "Базовые счётные суффиксы N5: つ (универсальный 1–10), 人 (люди), 枚 (плоские), 本 (длинные), 冊 (книги), 台 (техника), 回 (разы).",
        "Counters normally go adverbially right before the verb without の (りんごを三つ買いました). Watch sound changes: 一人 (ひとり), 二人 (ふたり), 一本 (いっぽん), 三本 (さんぼん).",
        "Счётное слово обычно ставится прямо перед глаголом без частицы の (りんごを三つ買いました). Запомни особые чтения: 一人 (ひとり), 二人 (ふたり), 一本 (いっぽん), 三本 (さんぼん), 一冊 (いっさつ).",
        "(?:[一二三四五六七八九十何][つ人枚本冊台回]|[ひとふたみよいつむななやここの]つ)",
        [
            {"jp": "コーヒーを二つください。", "reading": "こーひーをふたつください。", "en": "Two coffees, please.", "ru": "Два кофе, пожалуйста."},
            {"jp": "教室に学生が五人います。", "reading": "きょうしつにがくせいがごにんいます。", "en": "There are five students in the classroom.", "ru": "В классе пять студентов."},
            {"jp": "切手を三枚買いました。", "reading": "きってをさんまいかいました。", "en": "I bought three stamps.", "ru": "Я купил три марки."},
            {"jp": "図書館で本を二冊借りました。", "reading": "としょかんでほんをにさつかりました。", "en": "I borrowed two books from the library.", "ru": "Я взял в библиотеке две книги."},
        ],
    ),
    (
        "n5_dochira_ga", 5, "AとBとどちらが〜",
        "A と B と どちらが + Adjですか · A のほうが + Adjです", "Comparison",
        "Asking which of two options has more of a quality ('Between A and B, which is more ~?').",
        "Вопрос сравнения двух вариантов: «Что/кто из A и B более ~?» и ответ «A более ~».",
        "Use どちら (casual どっち) strictly for choosing between TWO items. For three or more items, switch to どれ / だれ / どこ + が一番.",
        "どちら (разг. どっち) используется строго при выборе из ДВУХ вариантов. Если вариантов три и больше — нужен どれ / どこ / だれ + が一番.",
        "とどちらが",
        [
            {"jp": "お茶とコーヒーとどちらが好きですか。", "reading": "おちゃとこーひーとどちらがすきですか。", "en": "Which do you like better, tea or coffee?", "ru": "Что тебе больше нравится: чай или кофе?"},
            {"jp": "バスと電車とどちらが速いですか。", "reading": "ばすとでんしゃとどちらがはやいですか。", "en": "Which is faster, the bus or the train?", "ru": "Что быстрее: автобус или поезд?"},
            {"jp": "夏と冬とどちらが好きですか。冬のほうが好きです。", "reading": "なつとふゆとどちらがすきですか。ふゆのほうがすきです。", "en": "Which do you prefer, summer or winter? I prefer winter.", "ru": "Что тебе нравится больше: лето или зима? Больше нравится зима."},
        ],
    ),
    (
        "n5_te_form_rules", 5, "て形の作り方 (правила て-формы)",
        "Ichidan: る→て · Godan: う/つ/る→って · む/ぶ/ぬ→んで · く→いて (行く→行って) · ぐ→いで · す→して", "Verbs",
        "Sound-change (onbin) rules for deriving the て-form (and identically the た-form) across all 3 verb groups.",
        "Правила образования て-формы (и точно так же た-формы) для всех 3 групп глаголов — ключ к половине грамматики N5–N4.",
        "Once you master the て-form sound shifts, you automatically know the plain past た-form too — just swap て→た and で→だ (飲んで→飲んだ, 書いて→書いた, 行って→行った)!",
        "Выучив правила て-формы, ты автоматически знаешь и прошедшую た-форму — просто меняй て→た и で→だ (書いて→書いた, 飲んで→飲んだ, 行って→行った)!",
        "(?:って|んで|いて|いで|して)(?:ください|います|もいい|はいけません|から|、)",
        [
            {"jp": "窓を開けてください。", "reading": "まどをあけてください。", "en": "Please open the window.", "ru": "Пожалуйста, откройте окно."},
            {"jp": "ちょっと待ってください。", "reading": "ちょっとまってください。", "en": "Please wait a moment.", "ru": "Подождите немного, пожалуйста."},
            {"jp": "ここで名前を書いてください。", "reading": "ここでなまえをかいてください。", "en": "Please write your name here.", "ru": "Пожалуйста, напишите здесь своё имя."},
            {"jp": "急いで駅へ行きました。", "reading": "いそいでえきへいきました。", "en": "I hurried to the station.", "ru": "Я поспешил на станцию."},
        ],
    ),
    (
        "n5_adj_te_connect", 5, "〜くて / 〜で (связка прилагательных)",
        "い-Adj: い → くて · な-Adj / N: + で", "Conjunctions",
        "Chaining multiple adjectives or noun predicates in a single sentence ('~ and ~').",
        "Соединение нескольких прилагательных или существительных в одном предложении: い-прил. → 〜くて, な-прил./сущ. → 〜で.",
        "Connect qualities with matching tone (two positives or two negatives). For contrasting qualities ('cheap BUT delicious' or 'small BUT quiet'), use が / けれど instead!",
        "Связка 〜くて / 〜で соединяет однородные признаки (два плюса или два минуса). Для контраста («дорогой, НО вкусный») используй が / けれど!",
        "(?:[ぁ-ん一-龥]くて|[静かきれい有名元気親切便利暇]で)",
        [
            {"jp": "この部屋は広くて明るいです。", "reading": "このへやはひろくてあかるいです。", "en": "This room is spacious and bright.", "ru": "Эта комната просторная и светлая."},
            {"jp": "山田先生は親切で面白い人です。", "reading": "やまだせんせいはしんせつでおもしろいひとです。", "en": "Prof. Yamada is a kind and interesting person.", "ru": "Ямада-сэнсэй — добрый и интересный человек."},
            {"jp": "あの子は学生で、二十歳です。", "reading": "あのこはがくせいで、はたちです。", "en": "That person is a student and is twenty years old.", "ru": "Он студент, и ему двадцать лет."},
            {"jp": "東京の夏は暑くて、雨が多いです。", "reading": "とうきょうのなつはあつくて、あめがおおいです。", "en": "Tokyo summers are hot and rainy.", "ru": "Лето в Токио жаркое и дождливое."},
        ],
    ),
    (
        "n5_plain_form_casual", 5, "普通形 (простой стиль: 辞書形・ない形・た形・だ)",
        "V-dict / V-ない / V-た / V-なかった · い-Adj · な-Adj/N + だ / じゃない / だった", "Register",
        "Plain (casual) style used both with close friends/family and inside embedded clauses (〜と思う, 〜とき, relative clauses).",
        "Простой (словарный) стиль: разговор с друзьями и обязательный строительный блок внутри сложных конструкций (〜と思う, 〜とき, определительные придаточные).",
        "In casual questions, drop だ and か and just use rising intonation (行く？ 元気？). With friends, never add だ directly after an い-adjective!",
        "В дружеских вопросах опускают и だ, и か — достаточно вопросительной интонации (行く？ 元気？). После い-прилагательного だ никогда не ставится!",
        "(?:なかった|じゃない|だった|と思う|と言う|かもしれない)",
        [
            {"jp": "明日、映画を見に行く？", "reading": "あした、えいがをみにいく？", "en": "Are you going to see a movie tomorrow?", "ru": "Пойдёшь завтра в кино?"},
            {"jp": "昨日は疲れて、すぐ寝た。", "reading": "きのうはつかれて、すぐねた。", "en": "Yesterday I was tired and went straight to sleep.", "ru": "Вчера я устал и сразу лёг спать."},
            {"jp": "この本、全然難しくないよ。", "reading": "このほん、ぜんぜんむずかしくないよ。", "en": "This book isn't difficult at all!", "ru": "Эта книга совсем не сложная!"},
            {"jp": "日曜日は暇だったから、家で休んだ。", "reading": "にちようびはひまだったから、いえでやすんだ。", "en": "Since I was free on Sunday, I rested at home.", "ru": "В воскресенье я был свободен, поэтому отдохнул дома."},
        ],
    ),
    (
        "n5_relative_clause", 5, "連体修飾 (определительные придаточные)",
        "Plain Clause (V-dict / V-た / V-ない / V-ている) + Noun", "Clauses",
        "Modifying any noun directly by placing a plain-form clause immediately before it — with zero 'which/who/that' pronoun.",
        "Определительные придаточные: целая фраза в простом стиле ставится прямо ПЕРЕД существительным без слов «который/где» («книга, которую я вчера купил»).",
        "Inside a relative clause, use が (or の) instead of は for the clause's own subject: 私が昨日買った本 (NOT 私は昨日買った本), because は belongs to the main sentence!",
        "Внутри определительного придаточного вместо は для субъекта используется が (или の): 私が昨日買った本 (а не 私は!), потому что は задаёт тему всего главного предложения!",
        "(?:[たるい]本|[たるい]人|[たるい]店|[たるい]映画|[たるい]写真|[たるい]友達)",
        [
            {"jp": "これは昨日買った本です。", "reading": "これはきのうかったほんです。", "en": "This is the book I bought yesterday.", "ru": "Это книга, которую я купил вчера."},
            {"jp": "あそこで本を読んでいる人はゆきさんです。", "reading": "あそこでほんをよんでいるひとはゆきさんです。", "en": "The person reading a book over there is Yuki.", "ru": "Человек, который читает там книгу, — Юки."},
            {"jp": "私が住んでいる町は静かです。", "reading": "わたしがすんでいるまちはしずかです。", "en": "The town where I live is quiet.", "ru": "Город, в котором я живу, тихий."},
            {"jp": "母が作った料理はおいしいです。", "reading": "ははがつくったりょうりはおいしいです。", "en": "The food my mother makes is delicious.", "ru": "Еда, которую готовит мама, вкусная."},
        ],
    ),
    (
        "n5_ni_suru_ku_suru", 5, "〜くする / 〜にする (сделать каким-то / выбрать)",
        "い-Adj(く) + する · な-Adj + に + する · N + に + する (choice)", "Change & Choice",
        "Deliberately making something change state (〜くする/〜にする) or choosing an option when ordering (N にする).",
        "Намеренное изменение качества («сделать тише/чище») либо выбор при заказе («я возьму кофе / остановлюсь на этом»).",
        "Contrast 〜くなる/〜になる (natural, spontaneous change: 'became quiet') with 〜くする/〜にする (intentional human action: 'made it quiet' or 'I'll choose coffee').",
        "Сравни с 〜くなる/〜になる (произошло само: «стало чисто») vs 〜くする/〜にする (сделал сознательно: «сделал чистым» / «выбираю кофе»).",
        "(?:[ぁ-ん一-龥]く(?:します|しました|する|して)|に(?:します|しました|する))",
        [
            {"jp": "部屋をきれいにしました。", "reading": "へやをきれいにしました。", "en": "I cleaned the room (made it clean).", "ru": "Я прибрал комнату (сделал её чистой)."},
            {"jp": "テレビの音を小さくしてください。", "reading": "てれびのおとをちいさくしてください。", "en": "Please turn down the TV volume.", "ru": "Пожалуйста, сделайте звук телевизора потише."},
            {"jp": "私はコーヒーにします。", "reading": "わたしはこーひーにします。", "en": "I'll have coffee.", "ru": "Я возьму кофе."},
            {"jp": "明日の会議は三時にしましょう。", "reading": "あしたのかいぎはさんじにしましょう。", "en": "Let's set tomorrow's meeting for 3 o'clock.", "ru": "Давайте назначим завтрашнюю встречу на три часа."},
        ],
    ),
]

# ==================== EXTRA EXAMPLES FOR ALL 68 EXISTING N5 RULES (ensure 3-4 per rule) ====================

EXTRA_N5_EXAMPLES = {
    "n5_amari_zenzen": [
        {"jp": "この料理はあまり辛くないです。", "reading": "このりょうりはあまりからくないです。", "en": "This dish is not very spicy.", "ru": "Это блюдо не очень острое."},
        {"jp": "日本語の新聞はまだ全然読めません。", "reading": "にほんごのしんぶんはまだぜんぜんよめません。", "en": "I still cannot read Japanese newspapers at all.", "ru": "Я пока совсем не могу читать японские газеты."},
        {"jp": "昨日はあまり寝ませんでした。", "reading": "きのうはあまりねませんでした。", "en": "I did not sleep much yesterday.", "ru": "Вчера я почти не спал."},
    ],
    "n5_aru_iru": [
        {"jp": "机の上に辞書があります。", "reading": "つくえのうえにじしょがあります。", "en": "There is a dictionary on the desk.", "ru": "На столе лежит словарь."},
        {"jp": "庭に白い犬がいます。", "reading": "にわにしろいいぬがいます。", "en": "There is a white dog in the garden.", "ru": "В саду есть белая собака."},
        {"jp": "明日、大切なテストがあります。", "reading": "あした、たいせつなてすとがあります。", "en": "There is an important test tomorrow.", "ru": "Завтра будет важный тест."},
    ],
    "n5_ato_de": [
        {"jp": "授業の後で、図書館へ行きます。", "reading": "じゅぎょうのあとで、としょかんへいきます。", "en": "After class, I will go to the library.", "ru": "После занятий я пойду в библиотеку."},
        {"jp": "ご飯を食べた後で、歯を磨きます。", "reading": "ごはんをたべたあとで、はをみがきます。", "en": "I brush my teeth after eating.", "ru": "После еды я чищу зубы."},
    ],
    "n5_chotto_sukoshi": [
        {"jp": "少し休んでもいいですか。", "reading": "すこしやすんでもいいですか。", "en": "May I rest a little?", "ru": "Можно немного отдохнуть?"},
        {"jp": "日曜日ですか。日曜日はちょっと…。", "reading": "にちようびですか。にちようびはちょっと…。", "en": "Sunday? Sunday is a bit difficult...", "ru": "В воскресенье? В воскресенье, боюсь, не получится..."},
        {"jp": "日本語が少し分かります。", "reading": "にほんごがすこしわかります。", "en": "I understand a little Japanese.", "ru": "Я немного понимаю по-японски."},
    ],
    "n5_dake": [
        {"jp": "漢字を十個だけ覚えました。", "reading": "かんじをじゅっこだけおぼえました。", "en": "I memorized only ten kanji.", "ru": "Я выучил только десять кандзи."},
        {"jp": "今日は水だけ飲みました。", "reading": "きょうはみずだけのみました。", "en": "Today I drank only water.", "ru": "Сегодня я пил только воду."},
        {"jp": "見るだけなら無料です。", "reading": "みるだけならむりょうです。", "en": "Just looking is free.", "ru": "Если просто посмотреть — бесплатно."},
    ],
    "n5_de_ichiban": [
        {"jp": "クラスの中で田中さんが一番背が高いです。", "reading": "くらすのなかでたなかさんがいちばんせがたかいです。", "en": "Tanaka is the tallest in the class.", "ru": "В классе Танака самый высокий."},
        {"jp": "日本料理で寿司が一番好きです。", "reading": "にほんりょうりですしがいちばんすきです。", "en": "Among Japanese dishes, I like sushi the best.", "ru": "Из японской кухни я больше всего люблю суши."},
        {"jp": "一週間で土曜日が一番楽しいです。", "reading": "いっしゅうかんでどようびがいちばんたのしいです。", "en": "Saturday is the most fun day of the week.", "ru": "Из всей недели суббота — самый весёлый день."},
    ],
    "n5_de_location_means": [
        {"jp": "毎日電車で大学へ行きます。", "reading": "まいにちでんしゃでだいがくへいきます。", "en": "I go to university by train every day.", "ru": "Я каждый день езжу в университет на поезде."},
        {"jp": "箸でラーメンを食べます。", "reading": "はしでらーめんをたべます。", "en": "I eat ramen with chopsticks.", "ru": "Я ем рамэн палочками."},
        {"jp": "駅前のカフェで友達と話しました。", "reading": "えきまえのかふぇでともだちとはなしました。", "en": "I talked with my friend at the cafe in front of the station.", "ru": "Я поговорил с другом в кафе перед станцией."},
    ],
    "n5_demo_but": [
        {"jp": "この辞書は高いですが、とても便利です。", "reading": "このじしょはたかいですが、とてもべんりです。", "en": "This dictionary is expensive, but very useful.", "ru": "Этот словарь дорогой, но очень удобный."},
        {"jp": "昨日電話しましたけれど、出ませんでした。", "reading": "きのうでんわしましたけれど、でませんでした。", "en": "I called yesterday, but there was no answer.", "ru": "Я звонил вчера, но никто не ответил."},
        {"jp": "すみませんが、駅はどこですか。", "reading": "すみませんが、えきはどこですか。", "en": "Excuse me, where is the station?", "ru": "Извините, где находится станция?"},
    ],
    "n5_demo_shikashi": [
        {"jp": "雨でした。でも、公園へ散歩に行きました。", "reading": "あめでした。でも、こうえんへさんぽにいきました。", "en": "It was raining. Still, I went for a walk in the park.", "ru": "Шёл дождь. Но я всё равно пошёл гулять в парк."},
        {"jp": "たくさん勉強しました。しかし、テストは難しかったです。", "reading": "たくさんべんきょうしました。しかし、てすとはむずかしかったです。", "en": "I studied a lot. However, the test was difficult.", "ru": "Я много занимался. Однако тест оказался сложным."},
        {"jp": "安い店を探しました。ところが、今日は休みでした。", "reading": "やすいみせをさがしました。ところが、きょうはやすみでした。", "en": "I found a cheap shop. Yet it was closed today.", "ru": "Я нашёл недорогой магазин. Но оказалось, что сегодня выходной."},
    ],
    "n5_deshou_darou": [
        {"jp": "その映画はきっと面白いでしょう。", "reading": "そのえいがはきっとおもしろいでしょう。", "en": "That movie is surely interesting.", "ru": "Этот фильм наверняка интересный."},
        {"jp": "明日は寒いだろうと思います。", "reading": "あしたはさむいだろうとおもいます。", "en": "I think it will probably be cold tomorrow.", "ru": "Думаю, завтра будет холодно."},
        {"jp": "この道は少し暗いでしょう？", "reading": "このみちはすこしくらいでしょう？", "en": "This street is a bit dark, isn't it?", "ru": "Эта улица немного тёмная, правда?"},
    ],
    "n5_desu_da": [
        {"jp": "私はロシアから来た留学生です。", "reading": "わたしはろしあからきたりゅうがくせいです。", "en": "I am an exchange student from Russia.", "ru": "Я студент по обмену из России."},
        {"jp": "あそこは大学の図書館ではありません。", "reading": "あそこはだいがくのとしょかんではありません。", "en": "Over there is not the university library.", "ru": "Вон там — не университетская библиотека."},
        {"jp": "昨日は私の誕生日でした。", "reading": "きのうはわたしのたんじょうびでした。", "en": "Yesterday was my birthday.", "ru": "Вчера был мой день рождения."},
    ],
    "n5_doushite_naze": [
        {"jp": "どうして昨日休みましたか。熱があったからです。", "reading": "どうしてきのうやすみましたか。ねつがあったからです。", "en": "Why were you absent yesterday? Because I had a fever.", "ru": "Почему ты вчера пропустил занятия? Потому что была температура."},
        {"jp": "なぜこの本を選びましたか。", "reading": "なぜこのほんをえらびましたか。", "en": "Why did you choose this book?", "ru": "Почему вы выбрали эту книгу?"},
        {"jp": "どうして食べないの？お腹がいっぱいだから。", "reading": "どうしてたべないの？おなかがいっぱいだから。", "en": "Why aren't you eating? Because I'm full.", "ru": "Почему не ешь? Потому что я сыт."},
    ],
    "n5_ga_hoshii": [
        {"jp": "静かな部屋が欲しいです。", "reading": "しずかなへやがほしいです。", "en": "I want a quiet room.", "ru": "Я хочу тихую комнату."},
        {"jp": "今は休みが一番欲しいです。", "reading": "いまはやすみがいちばんほしいです。", "en": "Right now I want a day off the most.", "ru": "Сейчас мне больше всего хочется выходной."},
        {"jp": "新しい自転車が欲しくないですか。", "reading": "あたらしいじてんしゃがほしくないですか。", "en": "Don't you want a new bicycle?", "ru": "Тебе не хочется новый велосипед?"},
    ],
    "n5_ga_jouzu_heta": [
        {"jp": "ゆきさんはピアノがとても上手です。", "reading": "ゆきさんはぴあのがとてもじょうずです。", "en": "Yuki is very good at the piano.", "ru": "Юки очень хорошо играет на пианино."},
        {"jp": "私は絵が下手です。", "reading": "わたしはえがへたです。", "en": "I am bad at drawing.", "ru": "Я плохо рисую."},
        {"jp": "ケンさんは英語が上手ですね。", "reading": "けんさんはえいごがじょうずですね。", "en": "Ken is good at English, isn't he?", "ru": "Кэн хорошо говорит по-английски, правда?"},
    ],
    "n5_ga_subject": [
        {"jp": "あ、バスが来ましたよ！", "reading": "あ、ばすがきましたよ！", "en": "Oh, the bus has arrived!", "ru": "О, автобус приехал!"},
        {"jp": "誰が来ますか。ケンさんが来ます。", "reading": "だれがきますか。けんさんがきます。", "en": "Who is coming? Ken is coming.", "ru": "Кто придёт? Придёт Кэн."},
        {"jp": "春になると、桜が咲きます。", "reading": "はるになると、さくらがさきます。", "en": "When spring comes, cherry blossoms bloom.", "ru": "Когда приходит весна, цветёт сакура."},
    ],
    "n5_ga_suki_kirai": [
        {"jp": "私は猫が大好きです。", "reading": "わたしはねこがだいすきです。", "en": "I love cats.", "ru": "Я обожаю кошек."},
        {"jp": "妹は甘いものが嫌いです。", "reading": "いもうとはあまいものがきらいです。", "en": "My younger sister dislikes sweets.", "ru": "Младшая сестра не любит сладкое."},
        {"jp": "どんなスポーツが好きですか。", "reading": "どんなすぽーつがすきですか。", "en": "What kind of sports do you like?", "ru": "Какой спорт тебе нравится?"},
    ],
    "n5_goro_gurai": [
        {"jp": "毎朝七時ごろ家を出ます。", "reading": "まいあさしちじごろいえをでます。", "en": "I leave home around 7 a.m. every morning.", "ru": "Каждое утро я выхожу из дома около семи."},
        {"jp": "駅から大学まで十五分ぐらいかかります。", "reading": "えきからだいがくまでじゅうごふんぐらいかかります。", "en": "It takes about 15 minutes from the station to the university.", "ru": "От станции до университета идти около пятнадцати минут."},
        {"jp": "パーティーには二十人ぐらい来ました。", "reading": "ぱーてぃーにはにじゅうにんぐらいきました。", "en": "About twenty people came to the party.", "ru": "На вечеринку пришло около двадцати человек."},
    ],
    "n5_he_direction": [
        {"jp": "週末に友達の家へ行きます。", "reading": "しゅうまつにともだちのいえへいきます。", "en": "I am going to my friend's house on the weekend.", "ru": "На выходных я пойду в гости к другу."},
        {"jp": "夕方六時に寮へ帰ります。", "reading": "ゆうがたろくじにりょうへかえります。", "en": "I return to the dorm at 6 p.m.", "ru": "В шесть вечера я возвращаюсь в общежитие."},
        {"jp": "夏休みに京都へ旅行に行きたいです。", "reading": "なつやすみにきょうとへりょこうにいきたいです。", "en": "I want to take a trip to Kyoto during summer break.", "ru": "На летних каникулах я хочу съездить в Киото."},
    ],
    "n5_hou_ga_ii": [
        {"jp": "風邪のときは薬を飲んだほうがいいです。", "reading": "かぜのときはくすりをのんだほうがいいです。", "en": "When you have a cold, you should take medicine.", "ru": "Когда простужен, лучше выпить лекарство."},
        {"jp": "夜はコーヒーを飲まないほうがいいですよ。", "reading": "よるはこーひーをのまないほうがいいですよ。", "en": "You'd better not drink coffee at night.", "ru": "На ночь лучше не пить кофе."},
        {"jp": "雨が降りそうだから、傘を持って行ったほうがいい。", "reading": "あめがふりそうだから、かさをもっていったほうがいい。", "en": "It looks like rain, so you should take an umbrella.", "ru": "Похоже, пойдёт дождь, так что лучше взять зонт."},
    ],
    "n5_issho_ni": [
        {"jp": "昼ご飯を一緒に食べませんか。", "reading": "ひるごはんをいっしょにたべませんか。", "en": "Won't you have lunch together with me?", "ru": "Не пообедаем ли вместе?"},
        {"jp": "ゆきさんと一緒に新宿へ行きました。", "reading": "ゆきさんといっしょにしんじゅくへいきました。", "en": "I went to Shinjuku together with Yuki.", "ru": "Я съездил в Синдзюку вместе с Юки."},
        {"jp": "みんなで一緒に写真を撮りましょう。", "reading": "みんなでいっしょにしゃしんをとりましょう。", "en": "Let's all take a photo together.", "ru": "Давайте все вместе сфотографируемся!"},
    ],
    "n5_ka_question": [
        {"jp": "これはあなたの傘ですか。", "reading": "これはあなたのかさですか。", "en": "Is this your umbrella?", "ru": "Это ваш зонт?"},
        {"jp": "土曜日か日曜日に会いましょう。", "reading": "どようびかにちようびにあいましょう。", "en": "Let's meet on Saturday or Sunday.", "ru": "Давай встретимся в субботу или в воскресенье."},
        {"jp": "すみません、今何時ですか。", "reading": "すみません、いまなんじですか。", "en": "Excuse me, what time is it now?", "ru": "Извините, сколько сейчас времени?"},
    ],
    "n5_kamo_shirenai": [
        {"jp": "明日は雪が降るかもしれません。", "reading": "あしたはゆきがふるかもしれません。", "en": "It might snow tomorrow.", "ru": "Завтра, может быть, пойдёт снег."},
        {"jp": "ケンさんはもう帰ったかもしれません。", "reading": "けんさんはもうかえったかもしれません。", "en": "Ken may have already gone home.", "ru": "Кэн, возможно, уже ушёл домой."},
        {"jp": "この問題は少し難しいかもしれない。", "reading": "このもんだいはすこしむずかしいかもしれない。", "en": "This question might be a little difficult.", "ru": "Этот вопрос, может быть, немного сложный."},
    ],
    "n5_kara_made": [
        {"jp": "授業は月曜日から金曜日までです。", "reading": "じゅぎょうはげつようびからきんようびまでです。", "en": "Classes are from Monday to Friday.", "ru": "Занятия проходят с понедельника по пятницу."},
        {"jp": "東京から大阪まで新幹線で二時間半です。", "reading": "とうきょうからおおさかまでしんかんせんでにじかんはんです。", "en": "It is two and a half hours from Tokyo to Osaka by Shinkansen.", "ru": "От Токио до Осаки два с половиной часа на синкансэне."},
        {"jp": "この店は夜十時まで開いています。", "reading": "このみせはよるじゅうじまであいています。", "en": "This shop is open until 10 p.m.", "ru": "Этот магазин открыт до десяти вечера."},
    ],
    "n5_kara_node": [
        {"jp": "時間がないから、タクシーで行きましょう。", "reading": "じかんがないから、たくしーでいきましょう。", "en": "Because we have no time, let's go by taxi.", "ru": "Поскольку времени нет, поехали на такси."},
        {"jp": "明日はテストがあるので、早く帰ります。", "reading": "あしたはてすとがあるので、はやくかえります。", "en": "Since there is a test tomorrow, I'll head home early.", "ru": "Так как завтра тест, я вернусь домой пораньше."},
    ],
    "n5_kore_sore_are": [
        {"jp": "これは日本語の教科書です。", "reading": "これはにほんごのきょうかしょです。", "en": "This is a Japanese textbook.", "ru": "Это учебник японского языка."},
        {"jp": "そのかばんはいくらですか。", "reading": "そのかばんはいくらですか。", "en": "How much is that bag (near you)?", "ru": "Сколько стоит эта сумка (у вас)?"},
        {"jp": "あそこに大きな銀行があります。", "reading": "あそこにおおきなぎんこうがあります。", "en": "There is a big bank over there.", "ru": "Вон там находится большой банк."},
    ],
    "n5_koto_ga_aru": [
        {"jp": "納豆を食べたことがありますか。", "reading": "なっとうをたべたことがありますか。", "en": "Have you ever eaten natto?", "ru": "Ты когда-нибудь пробовал натто?"},
        {"jp": "富士山に登ったことがありません。", "reading": "ふじさんにのぼったことがありません。", "en": "I have never climbed Mt. Fuji.", "ru": "Я никогда не поднимался на гору Фудзи."},
        {"jp": "一度だけ雪を見たことがあります。", "reading": "いちどだけゆきをみたことがあります。", "en": "I have seen snow just once.", "ru": "Я видел снег всего один раз."},
    ],
    "n5_koto_ga_dekiru": [
        {"jp": "私はひらがなとカタカナを読むことができます。", "reading": "わたしはひらがなとかたかなをよむことができます。", "en": "I can read hiragana and katakana.", "ru": "Я умею читать хирагану и катакану."},
        {"jp": "ここではカードで払うことができますか。", "reading": "ここではかーどではらうことができますか。", "en": "Can I pay by card here?", "ru": "Здесь можно заплатить картой?"},
    ],
    "n5_koto_no_nominalizer": [
        {"jp": "私の趣味は写真を撮ることです。", "reading": "わたしのしゅみはしゃしんをとることです。", "en": "My hobby is taking photos.", "ru": "Моё хобби — фотографировать."},
        {"jp": "朝早く起きるのは大変です。", "reading": "あさはやくおきるのほたいへんです。".replace("のほ", "のは"), "en": "Waking up early in the morning is tough.", "ru": "Вставать рано утром — тяжело."},
        {"jp": "漢字を書くことが好きになりました。", "reading": "かんじをかくことがすきになりました。", "en": "I came to like writing kanji.", "ru": "Мне понравилось писать кандзи."},
    ],
    "n5_madadesu_mou": [
        {"jp": "もう昼ご飯を食べましたか。はい、もう食べました。", "reading": "もうひるごはんをたべましたか。はい、もうたべました。", "en": "Have you eaten lunch yet? Yes, I already ate.", "ru": "Ты уже пообедал? Да, уже поел."},
        {"jp": "その映画はまだ見ていません。", "reading": "そのえいがはまだみていません。", "en": "I haven't watched that movie yet.", "ru": "Я ещё не смотрел этот фильм."},
        {"jp": "切符はもう買いましたよ。", "reading": "きっぷはもうかいましたよ。", "en": "I already bought the ticket.", "ru": "Билет я уже купил."},
    ],
    "n5_made_ni": [
        {"jp": "五時までに駅へ来てください。", "reading": "ごじまでにえきへきてください。", "en": "Please come to the station by 5 o'clock.", "ru": "Пожалуйста, приходи на станцию не позднее пяти часов."},
        {"jp": "来週の月曜日までに本を返さなければなりません。", "reading": "らいしゅうのげつようびまでにほんをかえさなければなりません。", "en": "I must return the book by next Monday.", "ru": "Мне нужно вернуть книгу не позднее следующего понедельника."},
        {"jp": "夜十二時までに寝るようにしています。", "reading": "よるじゅうにじまでにねるようにしています。", "en": "I try to go to bed by midnight.", "ru": "Я стараюсь ложиться до полуночи."},
    ],
    "n5_mae_ni": [
        {"jp": "食事の前に手を洗います。", "reading": "しょくじのまえにてをあらいます。", "en": "I wash my hands before meals.", "ru": "Я мою руки перед едой."},
        {"jp": "日本へ来る前に、少し日本語を勉強しました。", "reading": "にほんへくるまえに、すこしにほんごをべんきょうしました。", "en": "Before coming to Japan, I studied Japanese a little.", "ru": "Перед приездом в Японию я немного учил японский."},
    ],
    "n5_masu_mashou": [
        {"jp": "少し休みましょうか。", "reading": "すこしやすみましょうか。", "en": "Shall we rest a bit?", "ru": "Может, немного отдохнём?"},
        {"jp": "週末に映画を見に行きませんか。", "reading": "しゅうまつにえいがをみにいきませんか。", "en": "Would you like to go see a movie on the weekend?", "ru": "Не сходим ли на выходных в кино?"},
        {"jp": "一緒に帰りましょう！", "reading": "いっしょにかえりましょう！", "en": "Let's go home together!", "ru": "Пойдём домой вместе!"},
    ],
    "n5_mo_also": [
        {"jp": "ゆきさんも大学生です。", "reading": "ゆきさんもだいがくせいです。", "en": "Yuki is also a university student.", "ru": "Юки тоже студентка университета."},
        {"jp": "東京も大阪も大きい町です。", "reading": "とうきょうもおおさかもおおきいまちです。", "en": "Both Tokyo and Osaka are big cities.", "ru": "И Токио, и Осака — большие города."},
        {"jp": "明日も図書館へ行きます。", "reading": "あしたもとしょかんへいきます。", "en": "I will go to the library tomorrow too.", "ru": "Завтра я тоже пойду в библиотеку."},
    ],
    "n5_mou_ichido": [
        {"jp": "もうすぐ春休みですね。", "reading": "もうすぐはるやすみですね。", "en": "Spring break is almost here, isn't it?", "ru": "Совсем скоро весенние каникулы, правда?"},
        {"jp": "もう一度ゆっくり読んでください。", "reading": "もういちどゆっくりよんでください。", "en": "Please read it slowly one more time.", "ru": "Пожалуйста, прочитайте ещё раз медленно."},
        {"jp": "もうすぐ電車が来ますよ。", "reading": "もうすぐでんしゃがきますよ。", "en": "The train is coming very soon.", "ru": "Поезд придёт совсем скоро."},
    ],
    "n5_nai_de_kudasai": [
        {"jp": "ここに自転車を止めないでください。", "reading": "ここにじてんしゃをとめないでください。", "en": "Please do not park bicycles here.", "ru": "Пожалуйста, не ставьте здесь велосипеды."},
        {"jp": "忘れないでくださいね。", "reading": "わすれないでくださいね。", "en": "Please don't forget, okay?", "ru": "Пожалуйста, не забудьте, ладно?"},
        {"jp": "図書館の中で大きい声で話さないでください。", "reading": "としょかんのなかでおおきいこえではなさないでください。", "en": "Please do not speak loudly inside the library.", "ru": "Пожалуйста, не говорите громко в библиотеке."},
    ],
    "n5_nakereba_naranai": [
        {"jp": "明日は六時に起きなければなりません。", "reading": "あしたはろくじにおきなければなりません。", "en": "I have to wake up at six tomorrow.", "ru": "Завтра мне нужно встать в шесть часов."},
        {"jp": "バイトの前に制服を着なければなりません。", "reading": "ばいとのまえにせいふくをきなければなりません。", "en": "I must put on my uniform before my part-time shift.", "ru": "Перед подработкой нужно надеть форму."},
    ],
    "n5_nakute_mo_ii": [
        {"jp": "靴を脱がなくてもいいですよ。", "reading": "くつをぬがなくてもいいですよ。", "en": "You don't have to take off your shoes.", "ru": "Обувь можно не снимать."},
        {"jp": "全部覚えなくてもいいです。", "reading": "ぜんぶおぼえなくてもいいです。", "en": "You don't have to memorize all of it.", "ru": "Не обязательно запоминать всё целиком."},
        {"jp": "急がなくてもいいですよ、まだ時間があります。", "reading": "いそがなくてもいいですよ、まだじかんがあります。", "en": "No need to hurry, we still have time.", "ru": "Можно не спешить, время ещё есть."},
    ],
    "n5_nani_ka_dare_ka": [
        {"jp": "夏休みにどこかへ行きますか。", "reading": "なつやすみにどこかへいきますか。", "en": "Are you going somewhere for summer vacation?", "ru": "Ты поедешь куда-нибудь на летних каникулах?"},
        {"jp": "教室に誰かいますか。", "reading": "きょうしつにだれかいますか。", "en": "Is anyone in the classroom?", "ru": "В классе кто-нибудь есть?"},
        {"jp": "いつか北海道へ行ってみたいです。", "reading": "いつかほっかいどうへいってみたいです。", "en": "I want to visit Hokkaido someday.", "ru": "Я хочу когда-нибудь съездить на Хоккайдо."},
    ],
    "n5_nani_mo_dare_mo": [
        {"jp": "今朝は何も食べませんでした。", "reading": "けさはなにもたべませんでした。", "en": "I ate nothing this morning.", "ru": "Сегодня утром я ничего не ел."},
        {"jp": "日曜日はどこへも行きませんでした。", "reading": "にちようびはどこへもいきませんでした。", "en": "I didn't go anywhere on Sunday.", "ru": "В воскресенье я никуда не ходил."},
        {"jp": "冷蔵庫に何もありません。", "reading": "れいぞうこになにもありません。", "en": "There is nothing in the fridge.", "ru": "В холодильнике ничего нет."},
    ],
    "n5_naru": [
        {"jp": "五時になって、外が暗くなりました。", "reading": "ごじになって、そとがくらくなりました。", "en": "At five o'clock, it got dark outside.", "ru": "В пять часов на улице стемнело."},
        {"jp": "毎日練習して、日本語が上手になりました。", "reading": "まいにちれんしゅうして、にほんごがじょうずになりました。", "en": "By practicing every day, I became good at Japanese.", "ru": "Занимаясь каждый день, я стал хорошо говорить по-японски."},
        {"jp": "来年、先生になりたいです。", "reading": "らいねん、せんせいになりたいです。", "en": "I want to become a teacher next year.", "ru": "В следующем году я хочу стать учителем."},
    ],
    "n5_ndesu_explanation": [
        {"jp": "すみません、電車が遅れたんです。", "reading": "すみません、でんしゃがおくれたんです。", "en": "I'm sorry, the train was delayed.", "ru": "Извините, дело в том, что поезд опоздал."},
        {"jp": "わあ、きれいな時計ですね。どこで買ったんですか。", "reading": "わあ、きれいなとけいですね。どこでかったんですか。", "en": "Wow, nice watch! Where did you buy it?", "ru": "Ого, какие красивые часы! Где ты их купил?"},
        {"jp": "日本のアニメが好きなので、日本語を勉強しているんです。", "reading": "にほんのあにめがすきなので、にほんごをべんきょうしているんです。", "en": "I'm studying Japanese because I love Japanese anime.", "ru": "Я учу японский, потому что люблю японское аниме."},
    ],
    "n5_ne_yo": [
        {"jp": "このラーメン、おいしいですね！", "reading": "このらーめん、おいしいですね！", "en": "This ramen is delicious, isn't it!", "ru": "Этот рамэн такой вкусный, правда!"},
        {"jp": "明日のテストは九時からですよ。", "reading": "あしたのてすとはくじからですよ。", "en": "Tomorrow's test starts at 9 o'clock, you know!", "ru": "Завтрашний тест начинается в девять (не забудь)!"},
        {"jp": "あの映画は本当に面白かったですよ。", "reading": "あのえいがはほんとうにおもしろかったですよ。", "en": "That movie was genuinely fun, I tell you!", "ru": "Тот фильм и правда был очень интересным!"},
    ],
    "n5_ni_iku_kuru": [
        {"jp": "図書館へ勉強しに行きます。", "reading": "としょかんへべんきょうしにいきます。", "en": "I am going to the library to study.", "ru": "Я иду в библиотеку заниматься."},
        {"jp": "デパートへ友達のプレゼントを買いに行きました。", "reading": "でぱーとへともだちのぷれぜんとをかいにいきました。", "en": "I went to the department store to buy a gift for my friend.", "ru": "Я ходил в универмаг купить подарок другу."},
        {"jp": "明日、うちへ遊びに来てください。", "reading": "あした、うちへあそびにきてください。", "en": "Please come over to my place tomorrow to hang out.", "ru": "Приходи ко мне завтра в гости!"},
    ],
    "n5_ni_location_time": [
        {"jp": "日曜日に友達と映画を見ます。", "reading": "にちようびにともだちとえいがをみます。", "en": "I will watch a movie with my friend on Sunday.", "ru": "В воскресенье я посмотрю фильм с другом."},
        {"jp": "私は東京に住んでいます。", "reading": "わたしはとうきょうにすんでいます。", "en": "I live in Tokyo.", "ru": "Я живу в Токио."},
        {"jp": "電車に乗って新宿へ行きます。", "reading": "でんしゃにのってしんじゅくへいきます。", "en": "I board the train and go to Shinjuku.", "ru": "Я сажусь на поезд и еду в Синдзюку."},
    ],
    "n5_no_naka_ue_shita": [
        {"jp": "かばんの中に財布があります。", "reading": "かばんのなかにさいふがあります。", "en": "There is a wallet inside the bag.", "ru": "Внутри сумки лежит кошелёк."},
        {"jp": "郵便局は銀行の隣にあります。", "reading": "ゆうびんきょくはぎんこうのとなりにあります。", "en": "The post office is next to the bank.", "ru": "Почта находится рядом с банком."},
        {"jp": "駅の前で友達を待っています。", "reading": "えきのまえでともだちをまっています。", "en": "I am waiting for my friend in front of the station.", "ru": "Я жду друга перед станцией."},
    ],
    "n5_no_possessive": [
        {"jp": "あれは山田先生の車です。", "reading": "あれはやまだせんせいのくるまです。", "en": "That over there is Prof. Yamada's car.", "ru": "Вон та машина — Ямада-сэнсэя."},
        {"jp": "これは日本の歴史の本です。", "reading": "これはにほんのれきしのほんです。", "en": "This is a book on Japanese history.", "ru": "Это книга по истории Японии."},
        {"jp": "赤いのは私のかばんです。", "reading": "あかいのはわたしのかばんです。", "en": "The red one is my bag.", "ru": "Красная — моя сумка."},
    ],
    "n5_shika_nai": [
        {"jp": "時間が十分しかありません。", "reading": "じかんがじゅっぷんしかありません。", "en": "We only have ten minutes.", "ru": "У нас осталось всего десять минут."},
        {"jp": "私はひらがなしか書けません。", "reading": "わたしはひらがなしかかけません。", "en": "I can write only hiragana.", "ru": "Я умею писать только хираганой."},
        {"jp": "昨日は三時間しか寝ませんでした。", "reading": "きのうはさんじかんしかねませんでした。", "en": "I slept only three hours yesterday.", "ru": "Вчера я спал всего три часа."},
    ],
    "n5_sorekara_soshite": [
        {"jp": "宿題をしました。それからテレビを見ました。", "reading": "しゅくだいをしました。それからてれびをみました。", "en": "I did my homework. After that, I watched TV.", "ru": "Я сделал домашку. А потом посмотрел телевизор."},
        {"jp": "朝早く起きました。そして、公園を走りました。", "reading": "あさはやくおきました。そして、こうえんをはしりました。", "en": "I woke up early in the morning. And then I ran in the park.", "ru": "Я встал рано утром. И затем побегал в парке."},
        {"jp": "電車が止まりました。それで、遅れました。", "reading": "でんしゃがとまりました。それで、おくれました。", "en": "The train stopped. Because of that, I was late.", "ru": "Поезд остановился. Поэтому я опоздал."},
    ],
    "n5_sugiru_n5": [
        {"jp": "このかばんは大きすぎます。", "reading": "このかばんはおおきすぎます。", "en": "This bag is too big.", "ru": "Эта сумка слишком большая."},
        {"jp": "ケーキを食べすぎて、お腹が痛いです。", "reading": "けーきをたべすぎて、おなかがいたいです。", "en": "I ate too much cake and my stomach hurts.", "ru": "Я переел торта, и теперь болит живот."},
        {"jp": "この部屋は静かすぎますね。", "reading": "このへやはしずかすぎますね。", "en": "This room is too quiet, isn't it?", "ru": "Эта комната уж слишком тихая."},
    ],
    "n5_tai": [
        {"jp": "冷たいお茶が飲みたいです。", "reading": "つめたいおちゃがのみたいです。", "en": "I want to drink cold tea.", "ru": "Я хочу выпить холодного чая."},
        {"jp": "今日は疲れたから、何もしたくないです。", "reading": "きょうはつかれたから、なにもしたくないです。", "en": "I'm tired today so I don't want to do anything.", "ru": "Сегодня я устал, поэтому ничего не хочу делать."},
    ],
    "n5_tari_tari": [
        {"jp": "日曜日は掃除したり洗濯したりします。", "reading": "にちようびはそうじしたりせんたくしたりします。", "en": "On Sundays I do things like cleaning and laundry.", "ru": "По воскресеньям я убираюсь, стираю и занимаюсь домашними делами."},
        {"jp": "東京の天気は暑かったり寒かったりします。", "reading": "とうきょうのてんきはあつかったりさむかったりします。", "en": "Tokyo weather fluctuates between hot and cold.", "ru": "Погода в Токио то жаркая, то холодная."},
    ],
    "n5_te_connect": [
        {"jp": "朝起きて、顔を洗って、朝ご飯を食べます。", "reading": "あさおきて、かおをあらって、あさごはんをたべます。", "en": "I wake up, wash my face, and eat breakfast.", "ru": "Утром я встаю, умываюсь и завтракаю."},
        {"jp": "電車に乗って、会社へ行きます。", "reading": "でんしゃにのって、かいしゃへいきます。", "en": "I take the train and go to work.", "ru": "Я сажусь на поезд и еду на работу."},
        {"jp": "スーパーへ行って、野菜を買いました。", "reading": "すーぱーへいって、やさいをかいました。", "en": "I went to the supermarket and bought vegetables.", "ru": "Я сходил в супермаркет и купил овощи."},
    ],
    "n5_te_iru": [
        {"jp": "姉は大阪に住んでいます。", "reading": "あねはおおさかにすんでいます。", "en": "My older sister lives in Osaka.", "ru": "Моя старшая сестра живёт в Осаке."},
        {"jp": "山田先生の電話番号を知っていますか。", "reading": "やまだせんせいのでんわばんごうをしっていますか。", "en": "Do you know Prof. Yamada's phone number?", "ru": "Ты знаешь номер телефона Ямада-сэнсэя?"},
    ],
    "n5_te_kara": [
        {"jp": "宿題が終わってから、ゲームをします。", "reading": "しゅくだいがおわってから、げーむをします。", "en": "I play games after finishing my homework.", "ru": "Я играю в игры после того, как закончу домашку."},
        {"jp": "日本へ来てから、三か月になります。", "reading": "にほんへきてから、さんかげつになります。", "en": "It has been three months since I came to Japan.", "ru": "Прошло три месяца с тех пор, как я приехал в Японию."},
        {"jp": "シャワーを浴びてから寝ます。", "reading": "しゃわーをあびてからねます。", "en": "I go to bed after taking a shower.", "ru": "Я ложусь спать после душа."},
    ],
    "n5_te_kudasai": [
        {"jp": "少し待ってくださいね。", "reading": "すこしまってくださいね。", "en": "Please wait a moment.", "ru": "Подождите немного, пожалуйста."},
        {"jp": "この漢字の読み方を教えてください。", "reading": "このかんじのよみかたをおしえてください。", "en": "Please teach me how to read this kanji.", "ru": "Пожалуйста, подскажите чтение этого кандзи."},
    ],
    "n5_te_mo_ii": [
        {"jp": "ここで写真を撮ってもいいですか。", "reading": "ここでしゃしんをとってもいいですか。", "en": "May I take a photo here?", "ru": "Можно здесь сфотографировать?"},
        {"jp": "鉛筆で書いてもいいですよ。", "reading": "えんぴつでかいてもいいですよ。", "en": "You may write in pencil.", "ru": "Можно писать карандашом."},
    ],
    "n5_te_mo_kamasen": [
        {"jp": "窓を閉めてもかまいませんか。", "reading": "まどをしめてもかまいませんか。", "en": "Would you mind if I closed the window?", "ru": "Вы не возражаете, если я закрою окно?"},
        {"jp": "明日は少し遅れてもかまいません。", "reading": "あしたはすこしおくれてもかまいません。", "en": "It is fine if you are a bit late tomorrow.", "ru": "Ничего страшного, если завтра вы немного опоздаете."},
        {"jp": "この傘を使ってもかまいませんか。", "reading": "このかさをつかってもかまいませんか。", "en": "May I use this umbrella?", "ru": "Вы не против, если я воспользуюсь этим зонтом?"},
    ],
    "n5_te_wa_ikenai": [
        {"jp": "美術館の中で走ってはいけません。", "reading": "びじゅつかんのなかではしってはいけません。", "en": "You must not run inside the art museum.", "ru": "В художественном музее нельзя бегать."},
        {"jp": "テストのとき、辞書を見てはいけません。", "reading": "てすとのとき、じしょをみてはいけません。", "en": "You must not look at a dictionary during the test.", "ru": "Во время теста нельзя смотреть в словарь."},
    ],
    "n5_to_and_with": [
        {"jp": "パンと卵を食べました。", "reading": "ぱんとたまごをたべました。", "en": "I ate bread and eggs.", "ru": "Я съел хлеб и яйца."},
        {"jp": "週末に家族と公園へ行きます。", "reading": "しゅうまつにかぞくとこうえんへいきます。", "en": "I am going to the park with my family on the weekend.", "ru": "На выходных я пойду в парк с семьёй."},
        {"jp": "犬と猫が遊んでいます。", "reading": "いぬとねこがあそんでいます。", "en": "A dog and a cat are playing.", "ru": "Собака и кошка играют."},
    ],
    "n5_to_iimashita": [
        {"jp": "先生はテストは簡単だと言いました。", "reading": "せんせいはてすとはかんたんだといいました。", "en": "The teacher said the test is easy.", "ru": "Учитель сказал, что тест лёгкий."},
        {"jp": "日本語で「ありがとう」と言います。", "reading": "にほんごで「ありがとう」といいます。", "en": "In Japanese you say 'arigatou'.", "ru": "По-японски говорят «аригато»."},
        {"jp": "ケンさんは今日は来ないと言っていました。", "reading": "けんさんはきょうはこないといっていました。", "en": "Ken was saying he won't come today.", "ru": "Кэн говорил, что сегодня не придёт."},
    ],
    "n5_to_omou": [
        {"jp": "この町は住みやすいと思います。", "reading": "このまちはすみやすいとおもいます。", "en": "I think this town is easy to live in.", "ru": "Я думаю, в этом городе удобно жить."},
        {"jp": "ケンさんはまだ寝ていると思います。", "reading": "けんさんはまだねているとおもいます。", "en": "I think Ken is still sleeping.", "ru": "Думаю, Кэн ещё спит."},
    ],
    "n5_toki": [
        {"jp": "日本へ行くとき、カメラを買いました。", "reading": "にほんへいくとき、かめらをかいました。", "en": "Before going to Japan, I bought a camera.", "ru": "Когда собирался ехать в Японию (до отъезда), я купил камеру."},
        {"jp": "日本へ行ったとき、お土産を買いました。", "reading": "にほんへいったとき、おみやげをかいました。", "en": "When I went to Japan (once there), I bought souvenirs.", "ru": "Когда приехал в Японию (уже там), я купил сувениры."},
        {"jp": "子供のとき、よく川で泳ぎました。", "reading": "こどものとき、よくかわでおよぎました。", "en": "When I was a child, I often swam in the river.", "ru": "Когда я был ребёнком, я часто плавал в реке."},
    ],
    "n5_tsumori": [
        {"jp": "夏休みに北海道へ行くつもりです。", "reading": "なつやすみにほっかいどうへいくつもりです。", "en": "I plan to go to Hokkaido during summer break.", "ru": "Я собираюсь поехать на Хоккайдо на летних каникулах."},
        {"jp": "今日はお酒を飲まないつもりです。", "reading": "きょうはおさけをのまないつもりです。", "en": "I intend not to drink alcohol today.", "ru": "Сегодня я не собираюсь пить алкоголь."},
        {"jp": "週末は家でゆっくり休むつもりです。", "reading": "しゅうまつはいえでゆっくりやすむつもりです。", "en": "I plan to relax at home over the weekend.", "ru": "На выходных я планирую спокойно отдохнуть дома."},
    ],
    "n5_wa_topic": [
        {"jp": "私はアーニャです。ロシア人です。", "reading": "わたしはあーにゃです。ろしあじんです。", "en": "I am Anya. I am Russian.", "ru": "Я Аня. Я русская."},
        {"jp": "今日はとても暖かいです。", "reading": "きょうはとてもあたたかいです。", "en": "Today is very warm.", "ru": "Сегодня очень тепло."},
        {"jp": "コーヒーは飲みますが、お酒は飲みません。", "reading": "こーひーはのみますが、おさけはのみません。", "en": "I drink coffee, but I don't drink alcohol.", "ru": "Кофе я пью, а вот алкоголь — нет (контраст は!)."},
    ],
    "n5_wo_object": [
        {"jp": "毎朝新聞を読みます。", "reading": "まいあさしんぶんをよみます。", "en": "I read the newspaper every morning.", "ru": "Каждое утро я читаю газету."},
        {"jp": "公園を散歩します。", "reading": "こうえんをさんぽします。", "en": "I take a walk through the park.", "ru": "Я гуляю по парку."},
        {"jp": "駅で切符を買いました。", "reading": "えきできっぷをかいました。", "en": "I bought a ticket at the station.", "ru": "Я купил билет на станции."},
    ],
    "n5_ya_nado": [
        {"jp": "スーパーでりんごやバナナなどを買いました。", "reading": "すーぱーでりんごやばなななどをかいました。", "en": "I bought apples, bananas, and so on at the supermarket.", "ru": "Я купил в супермаркете яблоки, бананы и тому подобное."},
        {"jp": "部屋にベッドや机などがあります。", "reading": "へやにべっどやつくえなどがあります。", "en": "There is a bed, a desk, etc. in the room.", "ru": "В комнате есть кровать, стол и прочее."},
        {"jp": "京都ではお寺や神社などを見ました。", "reading": "きょうとではおてらやじんじゃなどをみました。", "en": "In Kyoto I saw temples, shrines, and such.", "ru": "В Киото я посмотрел храмы, святилища и другое."},
    ],
    "n5_yasui_nikui": [
        {"jp": "このペンはとても書きやすいです。", "reading": "このぺんはとてもかきやすいです。", "en": "This pen is very easy to write with.", "ru": "Этой ручкой очень удобно писать."},
        {"jp": "この漢字は複雑で覚えにくいです。", "reading": "このかんじはふくざつでおぼえにくいです。", "en": "This kanji is complex and hard to memorize.", "ru": "Этот кандзи сложный, его трудно запомнить."},
        {"jp": "この靴は軽くて歩きやすいです。", "reading": "このくつはかるくてあるきやすいです。", "en": "These shoes are light and easy to walk in.", "ru": "Эта обувь лёгкая, в ней удобно ходить."},
    ],
    "n5_yori_no_hou": [
        {"jp": "犬より猫のほうが静かです。", "reading": "いぬよりねこのほうがしずかです。", "en": "Cats are quieter than dogs.", "ru": "Кошки тише собак."},
        {"jp": "昨日より今日のほうが暖かいです。", "reading": "きのうよりきょうのほうがあたたかいです。", "en": "Today is warmer than yesterday.", "ru": "Сегодня теплее, чем вчера."},
        {"jp": "夏より秋のほうが過ごしやすいです。", "reading": "なつよりあきのほうがすごしやすいです。", "en": "Autumn is more comfortable than summer.", "ru": "Осенью комфортнее, чем летом."},
    ],
}

# ==================== 25-LESSON N5 CANONICAL ALLOCATION (100% of 80 rules + 103 kanji) ====================

LESSON_GRAMMAR_MAP = {
    "n5_01": ["n5_wa_topic", "n5_desu_da", "n5_ka_question", "n5_mo_also"],
    "n5_02": ["n5_kore_sore_are", "n5_no_possessive", "n5_ne_yo"],
    "n5_03": ["n5_aru_iru", "n5_ga_subject", "n5_ni_location_time", "n5_no_naka_ue_shita"],
    "n5_04": ["n5_kara_made", "n5_goro_gurai"],
    "n5_05": ["n5_masu_past", "n5_he_direction", "n5_to_and_with", "n5_issho_ni"],
    "n5_06": ["n5_verb_groups", "n5_wo_object", "n5_de_location_means", "n5_masu_mashou"],
    "n5_07": ["n5_ageru_morau_kureru", "n5_madadesu_mou"],
    "n5_08": ["n5_i_adjective", "n5_na_adjective", "n5_amari_zenzen", "n5_demo_shikashi"],
    "n5_09": ["n5_ga_suki_kirai", "n5_ga_jouzu_heta", "n5_doushite_naze", "n5_chotto_sukoshi"],
    "n5_10": ["n5_counters_basic", "n5_dake", "n5_shika_nai", "n5_ya_nado"],
    "n5_11": ["n5_yori_no_hou", "n5_dochira_ga", "n5_de_ichiban"],
    "n5_12": ["n5_tai", "n5_ga_hoshii", "n5_ni_iku_kuru"],
    "n5_13": ["n5_te_form_rules", "n5_te_kudasai", "n5_te_iru"],
    "n5_14": ["n5_te_mo_ii", "n5_te_mo_kamasen", "n5_te_wa_ikenai"],
    "n5_15": ["n5_te_connect", "n5_te_kara", "n5_adj_te_connect", "n5_sorekara_soshite"],
    # Modules 4-5 (exact match with Stage 3D contract!)
    "n5_16": ["n5_nai_de_kudasai", "n5_nakereba_naranai", "n5_nakute_mo_ii"],
    "n5_17": ["n5_koto_ga_dekiru", "n5_mae_ni", "n5_koto_no_nominalizer"],
    "n5_18": ["n5_koto_ga_aru", "n5_tari_tari", "n5_ato_de", "n5_hou_ga_ii"],
    "n5_19": ["n5_plain_form_casual", "n5_to_omou", "n5_to_iimashita"],
    "n5_20": ["n5_relative_clause", "n5_toki"],
    "n5_21": ["n5_naru", "n5_ni_suru_ku_suru", "n5_mou_ichido"],
    "n5_22": ["n5_tsumori", "n5_deshou_darou", "n5_kamo_shirenai"],
    "n5_23": ["n5_sugiru_n5", "n5_yasui_nikui", "n5_nani_ka_dare_ka", "n5_nani_mo_dare_mo", "n5_made_ni"],
    "n5_24": ["n5_kara_node", "n5_demo_but", "n5_ndesu_explanation", "n5_ne_yo"],
    "n5_25": ["n5_wa_topic", "n5_ga_subject", "n5_te_iru", "n5_relative_clause", "n5_ndesu_explanation"],
}

# All 103 N5 kanji partitioned cleanly across 25 lessons (0 duplicates!)
LESSON_KANJI_MAP = {
    "n5_01": ["一", "二", "三", "人"],
    "n5_02": ["本", "何", "名", "生"],
    "n5_03": ["上", "下", "中", "外"],
    "n5_04": ["四", "五", "六", "七", "八"],
    "n5_05": ["九", "十", "百", "千", "万"],
    "n5_06": ["日", "月", "時", "分", "半"],
    "n5_07": ["今", "毎", "午", "年", "間"],
    "n5_08": ["大", "小", "山", "川"],
    "n5_09": ["火", "水", "木", "金", "土"],
    "n5_10": ["円", "子", "女", "男"],
    "n5_11": ["父", "母", "口", "目"],
    "n5_12": ["耳", "手", "足", "立"],
    "n5_13": ["出", "入", "右", "左"],
    "n5_14": ["食", "飲", "魚", "車"],
    "n5_15": ["前", "後", "空", "花"],  # wait: 空, 花 are in L21 below! Let's check exact disjoint set dynamically!
}

# Exact 40 kanji reserved for L16-L25 (matches Stage 3D subagent contract verbatim!)
L16_25_KANJI = {
    "n5_16": ["休", "会", "社", "先"],
    "n5_17": ["学", "校", "語", "読"],
    "n5_18": ["行", "来", "見", "聞"],
    "n5_19": ["友", "話", "言", "気"],
    "n5_20": ["書", "買", "店", "駅"],
    "n5_21": ["天", "雨", "空", "花"],
    "n5_22": ["北", "南", "東", "西"],
    "n5_23": ["多", "少", "長", "安"],
    "n5_24": ["新", "古", "白", "高"],
    "n5_25": ["国", "道", "電", "週"],
}

# Disjoint 63 kanji for L01-L15 (63 + 40 = 103!)
L01_15_KANJI = {
    "n5_01": ["一", "二", "三", "人"],
    "n5_02": ["本", "何", "名", "生"],
    "n5_03": ["上", "下", "中", "外"],
    "n5_04": ["四", "五", "六", "七", "八"],
    "n5_05": ["九", "十", "百", "千", "万"],
    "n5_06": ["日", "月", "時", "分", "半"],
    "n5_07": ["今", "毎", "午", "年", "間"],
    "n5_08": ["大", "小", "山", "川"],
    "n5_09": ["火", "水", "木", "金", "土"],
    "n5_10": ["円", "子", "女", "男"],
    "n5_11": ["父", "母", "口", "目"],
    "n5_12": ["耳", "手", "足", "立"],
    "n5_13": ["出", "入", "右", "左"],
    "n5_14": ["食", "飲", "魚", "車"],
    "n5_15": ["前", "後"],
}


def upgrade_db(in_gz: str, out_gz: str, course_assets_dir: str):
    with tempfile.TemporaryDirectory() as tmpdir:
        db_path = os.path.join(tmpdir, "core_v5.db")
        with gzip.open(in_gz, "rb") as f_in, open(db_path, "wb") as f_out:
            shutil.copyfileobj(f_in, f_out)

        con = sqlite3.connect(db_path)
        cur = con.cursor()

        # 1. Insert / update the 12 new N5 grammar rules
        inserted_new = 0
        for row in NEW_N5_GRAMMAR:
            gid, jlpt, title_jp, formation, cat, s_en, s_ru, n_en, n_ru, regex, examples = row
            cur.execute(
                """
                INSERT OR REPLACE INTO grammar_points
                (id, jlpt, title_jp, formation, category, summary_en, summary_ru, nuance_en, nuance_ru, pattern_regex, examples_json)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (gid, jlpt, title_jp, formation, cat, s_en, s_ru, n_en, n_ru, regex, json.dumps(examples, ensure_ascii=False)),
            )
            inserted_new += 1

        # 2. Enrich ALL existing 68 N5 grammar rules to have 3-4 distinct examples
        enriched_rules = 0
        for gid, extra_exs in EXTRA_N5_EXAMPLES.items():
            r = cur.execute("SELECT examples_json FROM grammar_points WHERE id = ?", (gid,)).fetchone()
            if not r:
                raise RuntimeError(f"Missing expected N5 grammar point: {gid}")
            existing = json.loads(r[0] or "[]")
            seen_jp = {e["jp"] for e in existing if isinstance(e, dict) and "jp" in e}
            for ex in extra_exs:
                if ex["jp"] not in seen_jp and len(existing) < 4:
                    existing.append(ex)
                    seen_jp.add(ex["jp"])
            assert len(existing) >= 3, f"Grammar {gid} still has < 3 examples ({len(existing)})!"
            cur.execute(
                "UPDATE grammar_points SET examples_json = ? WHERE id = ?",
                (json.dumps(existing, ensure_ascii=False), gid),
            )
            enriched_rules += 1

        # Verify ALL N5 grammar points have >= 3 examples
        n5_rows = cur.execute("SELECT id, examples_json FROM grammar_points WHERE jlpt = 5").fetchall()
        for gid, exj in n5_rows:
            cnt = len(json.loads(exj or "[]"))
            assert cnt >= 3, f"N5 rule {gid} has only {cnt} examples!"

        # 3. Verify 100% of all 80 N5 grammar IDs are mapped in LESSON_GRAMMAR_MAP
        db_n5_gids = {r[0] for r in n5_rows}
        mapped_gids = {gid for gids in LESSON_GRAMMAR_MAP.values() for gid in gids}
        missing_gids = db_n5_gids - mapped_gids
        assert not missing_gids, f"Unmapped N5 grammar points: {missing_gids}"

        # 4. Verify 100% of all 103 N5 kanji are disjointly mapped
        all_kanji_map = {**L01_15_KANJI, **L16_25_KANJI}
        db_n5_kanji = {r[0] for r in cur.execute("SELECT literal FROM kanji WHERE jlpt = 5").fetchall()}
        flat_kanji = [k for ks in all_kanji_map.values() for k in ks]
        assert len(flat_kanji) == len(set(flat_kanji)), "Duplicate kanji in LESSON_KANJI_MAP!"
        assert set(flat_kanji) == db_n5_kanji, (
            f"Kanji mismatch! missing={db_n5_kanji - set(flat_kanji)}, extra={set(flat_kanji) - db_n5_kanji}"
        )

        # 5. Load any authored JSON lessons from course_assets_dir
        json_lessons = {}
        if os.path.isdir(course_assets_dir):
            for path in sorted(glob.glob(os.path.join(course_assets_dir, "lesson_*.json"))):
                with open(path, "r", encoding="utf-8") as f:
                    data = json.load(f)
                json_lessons[data["id"]] = data

        # 6. Create & populate `course_packs` table
        cur.execute("DROP TABLE IF EXISTS course_packs")
        cur.execute(
            """
            CREATE TABLE course_packs (
                lesson_id TEXT NOT NULL,
                item_type TEXT NOT NULL,
                item_key TEXT NOT NULL,
                sort_order INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (lesson_id, item_type, item_key)
            )
            """
        )
        cur.execute("CREATE INDEX idx_course_packs_lesson ON course_packs(lesson_id, sort_order)")

        # Fetch top ~800 distinct N5 lexemes ordered by frequency for lessons without authored JSON vocab
        n5_lex_rows = cur.execute(
            """
            SELECT expression, reading
            FROM lexemes
            WHERE jlpt = 5 AND reading != ''
            ORDER BY freq_rank ASC, id ASC
            """
        ).fetchall()
        all_n5_keys = []
        seen_keys = set()
        for expr, read in n5_lex_rows:
            key = f"{expr}:{read}"
            if key not in seen_keys:
                seen_keys.add(key)
                all_n5_keys.append(key)

        # Reserve keys already explicitly used in authored JSON lessons first
        used_vocab_keys = set()
        for data in json_lessons.values():
            for vk in data.get("vocabKeys", []):
                used_vocab_keys.add(vk)

        pool_iter = iter([k for k in all_n5_keys if k not in used_vocab_keys])

        pack_rows = []
        for num in range(1, 26):
            lid = f"n5_{num:02d}"
            jdata = json_lessons.get(lid)
            gids = jdata["grammarIds"] if (jdata and jdata.get("grammarIds")) else LESSON_GRAMMAR_MAP[lid]
            kanjis = jdata["kanjiChars"] if (jdata and jdata.get("kanjiChars")) else all_kanji_map[lid]
            if jdata and jdata.get("vocabKeys"):
                vocabs = list(dict.fromkeys(jdata["vocabKeys"]))
            else:
                vocabs = []
                while len(vocabs) < 32:
                    nxt = next(pool_iter, None)
                    if nxt is None:
                        break
                    vocabs.append(nxt)

            order = 0
            for gid in gids:
                pack_rows.append((lid, "GRAMMAR", gid, order)); order += 1
            for k in kanjis:
                pack_rows.append((lid, "KANJI_READ", k, order)); order += 1
            for vk in vocabs:
                pack_rows.append((lid, "LEXEME", vk, order)); order += 1

        cur.executemany(
            "INSERT OR IGNORE INTO course_packs (lesson_id, item_type, item_key, sort_order) VALUES (?, ?, ?, ?)",
            pack_rows,
        )

        # 7. Seed any controlled N5 module stories into starter_texts
        stories_seeded = 0
        if os.path.isdir(course_assets_dir):
            for path in sorted(glob.glob(os.path.join(course_assets_dir, "story_m*.json"))):
                with open(path, "r", encoding="utf-8") as f:
                    st = json.load(f)
                body = "\n\n".join(p["jp"] for p in st.get("paragraphs", []))
                cur.execute(
                    """
                    INSERT OR REPLACE INTO starter_texts
                    (id, title_jp, title_en, title_ru, author_jp, author_en, level_hint, license, content)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    (
                        st["id"], st["titleJp"], st["titleEn"], st["titleRu"],
                        "紡ぎN5コース", f"Tsumugi N5 Module {st['moduleNumber']}",
                        "N5", "CC0 1.0", body,
                    ),
                )
                stories_seeded += 1

        # 7b. Backfill Russian glosses for core N5 L01 entries missing Warodai RU
        for expr, rdg, ru in [
            ("三", "さん", "три"),
            ("お願いします", "おねがいします", "пожалуйста; прошу вас"),
        ]:
            cur.execute(
                "UPDATE lexemes SET gloss_ru = ? WHERE expression = ? AND reading = ? AND (gloss_ru IS NULL OR gloss_ru = '')",
                (ru, expr, rdg),
            )

        # 8. Bump schema_version = '5' and sync live metadata counts
        total_gram_count = cur.execute("SELECT COUNT(*) FROM grammar_points").fetchone()[0]
        total_starter_count = cur.execute("SELECT COUNT(*) FROM starter_texts").fetchone()[0]
        cur.execute("INSERT OR REPLACE INTO metadata (key, value) VALUES ('schema_version', '5')")
        cur.execute("INSERT OR REPLACE INTO metadata (key, value) VALUES ('grammar_count', ?)", (str(total_gram_count),))
        cur.execute("INSERT OR REPLACE INTO metadata (key, value) VALUES ('starter_text_count', ?)", (str(total_starter_count),))
        con.commit()

        # Verify integrity
        check = cur.execute("PRAGMA integrity_check").fetchone()[0]
        assert check == "ok", f"Integrity check failed: {check}"

        n5_gram_count = cur.execute("SELECT COUNT(*) FROM grammar_points WHERE jlpt = 5").fetchone()[0]
        pack_lex = cur.execute("SELECT COUNT(DISTINCT item_key) FROM course_packs WHERE item_type = 'LEXEME'").fetchone()[0]
        pack_kanji = cur.execute("SELECT COUNT(DISTINCT item_key) FROM course_packs WHERE item_type = 'KANJI_READ'").fetchone()[0]
        pack_gram = cur.execute("SELECT COUNT(DISTINCT item_key) FROM course_packs WHERE item_type = 'GRAMMAR'").fetchone()[0]

        cur.execute("VACUUM")
        con.close()

        tmp_gz = out_gz + ".tmp"
        with open(db_path, "rb") as f_in, gzip.open(tmp_gz, "wb", compresslevel=9) as f_out:
            shutil.copyfileobj(f_in, f_out)
        os.replace(tmp_gz, out_gz)

        size_mib = os.path.getsize(out_gz) / (1024 * 1024)
        print(f"Schema v5 upgrade OK -> {out_gz} ({size_mib:.2f} MiB)")
        print(f"  N5 grammar rules: {n5_gram_count} (added {inserted_new}, enriched {enriched_rules}, total N5-N1: {total_gram_count})")
        print(f"  course_packs across 25 N5 lessons: {pack_lex} lexemes, {pack_kanji} kanji, {pack_gram} grammar rules")
        print(f"  JSON lessons merged: {len(json_lessons)}, module stories seeded: {stories_seeded}")


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--in", dest="in_gz", default="app/src/main/assets/tsumugi_core.db.gz")
    p.add_argument("--out", dest="out_gz", default="app/src/main/assets/tsumugi_core.db.gz")
    p.add_argument("--course-dir", dest="course_dir", default="app/src/main/assets/course/n5")
    args = p.parse_args()
    upgrade_db(args.in_gz, args.out_gz, args.course_dir)


if __name__ == "__main__":
    main()
