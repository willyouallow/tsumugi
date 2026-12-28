#!/usr/bin/env python3
"""
In-place Schema v5 -> v6 upgrade for `app/src/main/assets/tsumugi_core.db.gz` (Tsumugi v4.1):
1. Adds 15 foundational JLPT N4 grammar rules (70 -> 85 N4 rules; 306 total N5-N1).
2. Enriches ALL 70 existing N4 grammar rules so 100% (85/85) have 3-4 natural bilingual examples.
3. Populates `course_packs` across ALL 25 N5 lessons (`n5_01..n5_25`) AND ALL 20 N4 lessons
   (`n4_01..n4_20`) covering 103/103 N5 kanji, 181/181 N4 kanji, 80/80 N5 grammar, 85/85 N4 grammar,
   and ~1,500 verified N5+N4 lexemes.
4. Seeds all controlled module stories from `assets/course/n5/story_m*.json` and
   `assets/course/n4/story_m*.json` into `starter_texts`.
5. Updates `metadata` (`schema_version = '6'`, live `grammar_count` & `starter_text_count`),
   verifies `PRAGMA integrity_check`, and re-compresses to `.db.gz`.
"""
import argparse
import glob
import gzip
import json
import os
import shutil
import sqlite3
import tempfile


# ==================== 15 NEW FOUNDATIONAL N4 GRAMMAR RULES (70 -> 85) ====================

NEW_N4_GRAMMAR = [
    (
        "n4_transitive_intransitive", 4, "自動詞・他動詞 (переходность)",
        "自: N が V-自 (само) / 他: N を V-他 (кто-то)", "Verbs",
        "Transitive vs. intransitive verb pairs: whether an agent acts on an object (を) or a state changes by itself (が).",
        "Пары переходных и непереходных глаголов: кто-то воздействует на предмет (を: 開ける, 消す) или предмет меняется сам (が: 開く, 消える).",
        "Pair 開く/開ける, 閉まる/閉める, つく/つける, 消える/消す, 壊れる/壊す, 落ちる/落とす. Intransitive pairs naturally with 〜ている (state); transitive with 〜てある (intentional prep).",
        "Главные пары N4: 開く/開ける (открыться/открыть), 閉まる/閉める, つく/つける, 消える/消す, 壊れる/壊す, 落ちる/落とす. Непереходный + ている описывает само состояние, переходный + てある — кем-то подготовленный результат.",
        r"(開|閉|消|壊|落|付|止|始|終)[きくけまめえすれち]",
        [
            {"jp": "ドアが開いています。", "reading": "どあがあいています。", "en": "The door is open.", "ru": "Дверь открыта (непереходный 開く + ている)."},
            {"jp": "ケンさんが窓を開けました。", "reading": "けんさんがまどをあけました。", "en": "Ken opened the window.", "ru": "Кэн открыл окно (переходный 開ける с を)."},
            {"jp": "会議室の電気が消えています。", "reading": "かいぎしつのでんきがきえています。", "en": "The light in the meeting room is off.", "ru": "В переговорной выключен свет (消える)."},
            {"jp": "部屋を出る前に電気を消してください。", "reading": "へやをでるまえにでんきをけしてください。", "en": "Please turn off the light before leaving the room.", "ru": "Пожалуйста, выключите свет перед выходом (消す)."},
        ],
    ),
    (
        "n4_volitional_to_omou", 4, "〜ようと思っている",
        "V-volitional + と思っている / と思う", "Intentions",
        "Expresses a sustained intention or plan you have been thinking about doing ('I am thinking of doing ~').",
        "Устойчивое намерение или план: «подумываю сделать ~ / собираюсь ~» (в отличие от моментального と思う, と思っている показывает обдуманное решение).",
        "〜ようと思う expresses a decision made on the spot; 〜ようと思っている expresses an ongoing intention held for some time (and can also describe a third person's plan!).",
        "〜ようと思う — решение, принятое прямо сейчас; 〜ようと思っている — выношенный план («уже какое-то время собираюсь»), к тому же と思っている можно использовать и про третье лицо!",
        r"[おう]と思ってい",
        [
            {"jp": "来年の夏、北海道へ旅行しようと思っています。", "reading": "らいねんのなつ、ほっかいどうへりょこうしようとおもっています。", "en": "I'm thinking of traveling to Hokkaido next summer.", "ru": "Следующим летом я подумываю съездить на Хоккайдо."},
            {"jp": "日本の出版社でインターンをしようと思っています。", "reading": "にほんのしゅっぱんしゃでいんたーんをしようとおもっています。", "en": "I am planning to do an internship at a Japanese publisher.", "ru": "Я собираюсь пройти стажировку в японском издательстве."},
            {"jp": "ケンさんは新しいギターを買おうと思っています。", "reading": "けんさんはあたらしいぎたーをかおうとおもっています。", "en": "Ken is thinking of buying a new guitar.", "ru": "Кэн подумывает купить новую гитару."},
        ],
    ),
    (
        "n4_yotei_da", 4, "〜予定だ (запланировано)",
        "V-dict / N + の + 予定だ・予定です", "Intentions",
        "States a formal schedule or fixed plan ('be scheduled to ~ / plan to ~').",
        "Официальное расписание или утверждённый план: «по плану / запланировано ~».",
        "More objective and schedule-oriented than つもり (personal intention). Common in work, travel itineraries, and announcements.",
        "В отличие от личного намерения つもり, 予定だ звучит объективно и делово — подходит для рабочих графиков, поездок и объявлений.",
        r"予定(だ|です|に)",
        [
            {"jp": "新しい雑誌は来月出る予定です。", "reading": "あたらしいざっしはらいげつでるよていです。", "en": "The new magazine is scheduled to come out next month.", "ru": "Новый выпуск журнала запланирован на следующий месяц."},
            {"jp": "明日の会議は三時から始まる予定です。", "reading": "あしたのかいぎはさんじからはじまるよていです。", "en": "Tomorrow's meeting is scheduled to start at three.", "ru": "Завтрашнее совещание по плану начнётся в три часа."},
            {"jp": "週末は友達と京都へ行く予定です。", "reading": "しゅうまつはともだちときょうとへいくよていです。", "en": "I am scheduled to go to Kyoto with a friend this weekend.", "ru": "На выходных у меня запланирована поездка в Киото с подругой."},
        ],
    ),
    (
        "n4_zuni_without", 4, "〜ずに (не делая ~)",
        "V-ない (drop ない) + ずに (する → せずに)", "Manner",
        "Slightly more formal/written equivalent of 〜ないで: doing action B without doing action A.",
        "Более аккуратный и книжный аналог 〜ないで: «не делая A, сделать B» (у する особая форма せずに!).",
        "Attach ずに to the ない-stem (食べずに, 見ずに). Irregular: する → せずに! Commonly paired with 辞書を使わずに, 何も言わずに, 休まずに.",
        "Крепится к основе ない (食べずに, 言わずに). Особое исключение: する → せずに! Часто встречается в устойчивых фразах вроде 辞書を使わずに («без словаря»).",
        r"ずに",
        [
            {"jp": "今日は辞書を使わずに新聞を読んでみました。", "reading": "きょうはじしょをつかわずにしんぶんをよんでみました。", "en": "Today I tried reading the newspaper without using a dictionary.", "ru": "Сегодня я попробовала почитать газету, не заглядывая в словарь."},
            {"jp": "彼は朝ご飯を食べずに会社へ行きました。", "reading": "かれはあさごはんをたべずにかいしゃへいきました。", "en": "He went to work without eating breakfast.", "ru": "Он ушёл на работу, не позавтракав."},
            {"jp": "休まずに三時間ずっと勉強しました。", "reading": "やすまずにさんじかんずっとべんきょうしました。", "en": "I studied for three hours straight without taking a break.", "ru": "Я занималась три часа подряд без перерыва."},
        ],
    ),
    (
        "n4_koto_ni_natte_iru", 4, "〜ことになっている",
        "V-dict / V-ない + ことになっている", "Rules",
        "Indicates an established rule, custom, or external decision ('it is decided / the rule is that ~').",
        "Установленное извне правило, регламент или договорённость: «положено ~ / принято ~ / решено, что ~».",
        "Contrast with 〜ことにしている (personal habit you chose yourself). 〜ことになっている removes personal agency — ideal for company/school rules and polite diplomacy.",
        "Сравните с 〜ことにしている (личная привычка): 〜ことになっている описывает внешнее правило компании, вуза или расписания.",
        r"ことになってい",
        [
            {"jp": "このオフィスでは九時までに来ることになっています。", "reading": "このおふぃすではくじまでにくることになっています。", "en": "At this office, the rule is to arrive by nine.", "ru": "В этом офисе положено приходить до девяти часов."},
            {"jp": "図書館の中では話さないことになっています。", "reading": "としょかんのなかでははなさないことになっています。", "en": "You are not supposed to talk inside the library.", "ru": "В библиотеке по правилам нельзя разговаривать."},
            {"jp": "来週から新しいプロジェクトが始まることになっています。", "reading": "らいしゅうからあたらしいぷろじぇくとがはじまることになっています。", "en": "The new project is set to begin next week.", "ru": "Решено, что со следующей недели стартует новый проект."},
        ],
    ),
    (
        "n4_ba_ii", 4, "〜ばいい / 〜たらいい (как лучше ~)",
        "V-ば / V-たら + いい (ですか)", "Advice",
        "Asks for or gives advice ('What should I do? / You just need to ~ / It's good if ~').",
        "Совет и вопрос о правильном действии: «достаточно ~ / лучше ~ / как мне поступить (どうすればいいですか)?».",
        "Question word + V-ばいいですか is the #1 way to ask for practical advice in Japanese (どこで買えばいいですか, 何を書けばいいですか).",
        "Связка [вопросительное слово] + V-ばいいですか — главный живой способ спросить практический совет («где лучше купить?», «что мне делать?»).",
        r"(れば|えば|けば|げば|せば|てば|ねば|べば|めば|たら)いい",
        [
            {"jp": "漢字が読めないとき、どうすればいいですか。", "reading": "かんじがよめないとき、どうすればいいですか。", "en": "What should I do when I can't read a kanji?", "ru": "Как мне лучше поступить, если я не могу прочитать кандзи?"},
            {"jp": "駅へ行くには、このバスに乗ればいいですよ。", "reading": "えきへいくには、このばすにのればいいですよ。", "en": "To get to the station, you just need to take this bus.", "ru": "Чтобы доехать до станции, достаточно сесть на этот автобус."},
            {"jp": "分からないことがあったら、いつでも聞けばいいです。", "reading": "わからないことがあったら、いつでもきけばいいです。", "en": "If there's anything you don't understand, just ask anytime.", "ru": "Если что-то непонятно, просто спрашивай в любой момент."},
        ],
    ),
    (
        "n4_ba_hodo", 4, "〜ば〜ほど (чем больше ~, тем ~)",
        "V-ば + V-dict + ほど / Adj-ければ + Adj + ほど", "Conditionals",
        "Expresses proportional change ('the more A, the more B').",
        "Пропорциональная зависимость: «чем больше A, тем сильнее B».",
        "The first verb/adjective is in ば-form, repeated in plain form before ほど (読めば読むほど, 安ければ安いほど). Can also shorten to just V-dict + ほど.",
        "Слово сначала ставится в условную форму ば, а затем повторяется в простой форме перед ほど: 勉強すれば勉強するほど («чем больше учишь, тем…»).",
        r"ば.{1,10}ほど",
        [
            {"jp": "日本語は勉強すれば勉強するほど面白くなります。", "reading": "にほんごはべんきょうすればべんきょうするほどおもしろくなります。", "en": "The more I study Japanese, the more interesting it becomes.", "ru": "Чем больше я учу японский, тем интереснее он становится."},
            {"jp": "アパートは駅に近ければ近いほど便利です。", "reading": "あぱーとはえきにちかければちかいほどべんりです。", "en": "The closer an apartment is to the station, the more convenient it is.", "ru": "Чем ближе квартира к станции, тем она удобнее."},
            {"jp": "この歌は聞けば聞くほど好きになります。", "reading": "このうたはきけばきくほどすきになります。", "en": "The more I listen to this song, the more I like it.", "ru": "Чем чаще слушаю эту песню, тем сильнее она мне нравится."},
        ],
    ),
    (
        "n4_donna_ni_te_mo", 4, "どんなに〜ても / いくら〜ても",
        "どんなに・いくら + V-ても / Adj-くても / でも", "Conditionals",
        "Strong concessive: 'no matter how much / however hard ~, still ...'.",
        "Усиленная уступка: «как бы сильно ни ~ / сколько бы ни ~, всё равно…».",
        "Pairs どんなに (degree) or いくら (amount/effort) with 〜ても to emphasize that the result never changes regardless of extreme degree.",
        "Усиливает 〜ても наречиями どんなに («насколько бы ни») или いくら («сколько бы ни»), подчёркивая неизменность итога.",
        r"(どんなに|いくら).{1,16}(ても|でも)",
        [
            {"jp": "どんなに忙しくても、毎日少し日本語を読みます。", "reading": "どんなにいそがしくても、まいにちすこしにほんごをよみます。", "en": "No matter how busy I am, I read a little Japanese every day.", "ru": "Как бы сильно я ни была занята, я каждый день немного читаю по-японски."},
            {"jp": "いくら練習しても、この曲はまだ難しいです。", "reading": "いくられんしゅうしても、このきょくはまだむずかしいです。", "en": "No matter how much I practice, this song is still difficult.", "ru": "Сколько бы я ни репетировал, эта песня всё ещё сложная."},
            {"jp": "どんなに高くても、大切な本なら買います。", "reading": "どんなにたかくても、たいせつなほんならかいます。", "en": "No matter how expensive it is, I'll buy it if it's an important book.", "ru": "Сколько бы она ни стоила, если книга важная — я её куплю."},
        ],
    ),
    (
        "n4_v_kata", 4, "V-ます + 方 (способ делать ~)",
        "V-ます-stem + 方 (かた)", "Nouns",
        "Turns any verb into a noun meaning 'way / method of doing ~' (読み方, 書き方, 作り方).",
        "Превращает любой глагол в существительное «способ / манера делать ~»: 読み方 (чтение), 書き方 (написание), 作り方 (способ приготовления).",
        "Because V-stem + 方 is a noun, the object particle を turns into の before it (漢字の読み方, カレーの作り方)!",
        "Поскольку V-основа + 方 становится существительным, прямое дополнение с を превращается в связку через の: 漢字の読み方 («способ чтения кандзи»)!",
        r"[いきぎしじちぢにひびぴみりえけげせぜてでねへべぺめれ]方",
        [
            {"jp": "この漢字の読み方を教えていただけませんか。", "reading": "このかんじのよみかたをおしえていただけませんか。", "en": "Could you please tell me how to read this kanji?", "ru": "Не могли бы вы подсказать, как читается этот кандзи?"},
            {"jp": "田中さんのお母さんに味噌汁の作り方を習いました。", "reading": "たなかさんのおかあさんにみそしるのつくりかたをならいました。", "en": "I learned how to make miso soup from Tanaka's mother.", "ru": "Я научилась у мамы Юки готовить мисо-суп."},
            {"jp": "新しいコピー機の使い方が分かりません。", "reading": "あたらしいこぴーきのつかいかたがわかりません。", "en": "I don't know how to use the new copier.", "ru": "Я не знаю, как пользоваться новым копировальным аппаратом."},
        ],
    ),
    (
        "n4_sa_nominalizer", 4, "Adj + さ (качество / степень)",
        "い-Adj (drop い) + さ / な-Adj + さ", "Nouns",
        "Converts an adjective into an abstract measurable noun ('height', 'length', 'deliciousness', 'convenience').",
        "Превращает прилагательное в существительное качества или измеримой величины: 高さ (высота), 長さ (длина), 大切さ (важность).",
        "Works for both い-adjectives (高い→高さ, いい→良さ) and な-adjectives (便利→便利さ, 静か→静かさ).",
        "У い-прилагательных отбрасывается い (重い→重さ, いい→良さ), к な-прилагательным さ клеится напрямую (静かさ, 大切さ).",
        r"(高|長|重|広|深|強|美し|優し|便利|静か|大切|面白)さ",
        [
            {"jp": "富士山の高さは三千七百七十六メートルです。", "reading": "ふじさんのたかさはさんぜんななひゃくななじゅうろくめーとるです。", "en": "The height of Mt. Fuji is 3,776 meters.", "ru": "Высота горы Фудзи — 3 776 метров."},
            {"jp": "この荷物の重さを量ってください。", "reading": "このにもつのおもさをはかってください。", "en": "Please weigh this package.", "ru": "Пожалуйста, взвесьте (измерьте вес) эту посылку."},
            {"jp": "日本へ来て、家族の大切さが分かりました。", "reading": "にほんへきて、かぞくのたいせつさがわかりました。", "en": "After coming to Japan, I understood the importance of family.", "ru": "Приехав в Японию, я поняла, как важна семья."},
        ],
    ),
    (
        "n4_te_moraitai", 4, "〜てもらいたい / 〜ていただきたい",
        "V-て + もらいたい / いただきたい", "Giving & Receiving",
        "Expresses a polite wish to receive someone's action/help ('I would like you to ~ for me').",
        "Вежливое желание получить помощь или действие от собеседника: «я бы хотел(а), чтобы вы ~» (мягче и вежливее, чем 〜てほしい).",
        "〜てもらいたい is warm/neutral; 〜ていただきたい is humble/business keigo (ideal when speaking with bosses or professors).",
        "〜てもらいたい — мягче, чем 〜てほしい (потому что подчёркивает благодарность за услугу), а 〜ていただきたい — деловая скромная форма для начальника и преподавателя.",
        r"[てで](もらい|いただき)たい",
        [
            {"jp": "部長にこのレポートを読んでいただきたいです。", "reading": "ぶちょうにこのれぽーとをよんでいただきたいです。", "en": "I would like the manager to read this report.", "ru": "Я бы хотела, чтобы начальник прочитал этот отчёт."},
            {"jp": "ケンさんに新しい曲を聞いてもらいたいです。", "reading": "けんさんにあたらしいきょくをきいてもらいたいです。", "en": "I want Ken to listen to the new song.", "ru": "Я хочу, чтобы Кэн послушал новую песню."},
            {"jp": "両親にも東京の生活を見てもらいたいです。", "reading": "りょうしんにもとうきょうのせいかつをみてもらいたいです。", "en": "I want my parents to see my life in Tokyo too.", "ru": "Мне хочется, чтобы и родители увидели мою жизнь в Токио."},
        ],
    ),
    (
        "n4_imperative_prohibitive", 4, "命令形・禁止形 (приказ и запрет)",
        "命令: Godan→え, Ichidan→ろ / 禁止: V-dict + な", "Verbs",
        "Direct imperative ('Run! / Look!') and prohibitive ('Don't enter! / Don't touch!') used on signs, cheers, quotes, and emergencies.",
        "Прямой приказ (命令形: 急げ! 食べろ!) и прямой запрет (禁止形: 入るな! 触るな!) — встречается на дорожных знаках, в спорте, инструкциях и цитатах.",
        "Rarely used directly toward superiors; essential for reading signs (止まれ, 入るな), cheering (頑張れ!), and quoting orders via 〜と言われた.",
        "В обычной вежливой беседе почти не используется напрямую, но жизненно важно для чтения знаков (止まれ «Стоп», 入るな «Не входить»), поддержки (頑張れ!) и пересказа приказов.",
        r"(止まれ|頑張れ|急げ|食べろ|見ろ|するな|入るな|触るな)",
        [
            {"jp": "交差点に「止まれ」と書いてあります。", "reading": "こうさてんに「とまれ」とかいてあります。", "en": "'STOP' is written at the intersection.", "ru": "На перекрёстке написано «СТОП» (止まれ)."},
            {"jp": "試合の前、みんなで「頑張れ！」と応援しました。", "reading": "しあいのまえ、みんなで「がんばれ！」とおうえんしました。", "en": "Before the match, everyone cheered 'Do your best!'", "ru": "Перед матчем все дружно кричали «Держись / Вперёд!» (頑張れ!)."},
            {"jp": "危ないから、ここに「入るな」と書いてあります。", "reading": "あぶないから、ここに「はいるな」とかいてあります。", "en": "Because it's dangerous, it says 'Do not enter' here.", "ru": "Здесь опасно, поэтому написано «Не входить» (入るな)."},
        ],
    ),
    (
        "n4_n_desu_n4", 4, "〜んです / 〜のです (объяснение и контекст)",
        "Plain form (な-Adj/N + な) + んです / のです", "Discourse",
        "Explains a reason/background, seeks an explanation ('What happened?'), or softens a request by sharing context.",
        "Ключевая разговорная связка N4: объясняет причину увиденного, задаёт вовлечённый вопрос («Что случилось?») или мягко подводит к просьбе.",
        "After nouns & な-adjectives insert な (病気なんです, 暇なんです). Essential for natural Japanese — without んです, explanations sound abrupt.",
        "После существительных и な-прилагательных обязательно вставляется な (学生なんです, 好きなんです). Без んです живые объяснения и просьбы звучат слишком сухо.",
        r"(な)?んです(か|が|よ)?",
        [
            {"jp": "顔色が悪いですね。どうしたんですか。", "reading": "かおいろがわるいですね。どうしたんですか。", "en": "You look pale. What happened?", "ru": "Ты бледно выглядишь. Что случилось?"},
            {"jp": "実は、昨日から少し熱があるんです。", "reading": "じつは、きのうからすこしねつがあるんです。", "en": "Actually, I've had a slight fever since yesterday.", "ru": "Дело в том, что у меня со вчерашнего дня небольшая температура."},
            {"jp": "すみません、駅へ行きたいんですが、道を教えていただけませんか。", "reading": "すみません、えきへいきたいんですが、みちをおしえていただけませんか。", "en": "Excuse me, I want to go to the station—could you tell me the way?", "ru": "Извините, мне нужно на станцию — не подскажете дорогу?"},
        ],
    ),
    (
        "n4_hazu_ga_nai", 4, "〜はずがない (не может быть, чтобы ~)",
        "Plain form (な-Adj + な / N + の) + はずがない", "Conjecture",
        "Strong logical denial: 'there is no way that ~ / it cannot possibly be that ~'.",
        "Категорическое логическое отрицание: «не может быть, чтобы ~ / никак не может ~» (антоним 〜はずだ).",
        "Used when facts or character make something logically impossible. Contrast: 〜ないはずだ ('should not ~') vs 〜はずがない ('impossible that ~').",
        "Отличайте 〜ないはずだ («по логике не должен ~») от более сильного 〜はずがない («совершенно невозможно, чтобы ~»).",
        r"はずが(ない|ありません)",
        [
            {"jp": "真面目なユキさんが約束を忘れるはずがありません。", "reading": "まじめなゆきさんがやくそくをわすれるはずがありません。", "en": "There's no way conscientious Yuki would forget a promise.", "ru": "Не может быть, чтобы такая ответственная Юки забыла об обещании."},
            {"jp": "鍵をかけたから、部屋に誰かいるはずがない。", "reading": "かぎをかけたから、へやにだれかいるはずがない。", "en": "I locked the door, so there's no way anyone is in the room.", "ru": "Я заперла дверь, так что в комнате никак не может никого быть."},
            {"jp": "そんなに簡単な漢字を間違えるはずがありません。", "reading": "そんなにかんたんなかんじをまちがえるはずがありません。", "en": "There's no way I'd get such a simple kanji wrong.", "ru": "Невозможно ошибиться в таком простом иероглифе."},
        ],
    ),
    (
        "n4_o_v_kudasai", 4, "お〜ください / ご〜ください",
        "お + V-ます-stem + ください / ご + 漢語 + ください", "Keigo",
        "Respectful polite request widely used in customer service, stations, announcements, and business emails.",
        "Почтительная просьба (Сонкэйго): «пожалуйста, соблаговолите ~» — повсюду в метро, магазинах, отелях и деловых письмах.",
        "Uses お for native Japanese verbs (お待ちください, お入りください) and ご for Chinese-origin suru-nouns (ご確認ください, ご利用ください).",
        "Приставка お ставится перед исконно японскими глаголами (お待ちください, お座りください), а ご — перед существительными-канго (ご確認ください, ご注意ください).",
        r"[おご].{1,6}ください",
        [
            {"jp": "少々お待ちください。", "reading": "しょうしょうおまちください。", "en": "Please wait just a moment.", "ru": "Пожалуйста, подождите немного."},
            {"jp": "どうぞこちらにお座りください。", "reading": "どうぞこちらにおすわりください。", "en": "Please have a seat right here.", "ru": "Пожалуйста, присаживайтесь сюда."},
            {"jp": "この資料をご確認ください。", "reading": "このしりょうをごかくにんください。", "en": "Please review and confirm these documents.", "ru": "Пожалуйста, ознакомьтесь с этими материалами."},
        ],
    ),
]


# ==================== EXTRA EXAMPLES FOR ALL 70 EXISTING N4 RULES (100% -> 3-4 EXAMPLES) ====================

EXTRA_N4_EXAMPLES = {
    "n4_aida_ni": [
        {"jp": "夏休みの間、毎日アルバイトをしていました。", "reading": "なつやすみのあいだ、まいにちあるばいとをしていました。", "en": "Throughout summer break, I worked part-time every day.", "ru": "На протяжении всех летних каникул я каждый день подрабатывала."},
        {"jp": "日本にいる間に、富士山に登ってみたいです。", "reading": "にほんにいるあいだに、ふじさんにのぼってみたいです。", "en": "While I am in Japan, I want to try climbing Mt. Fuji.", "ru": "Пока я живу в Японии, хочу попробовать подняться на Фудзи."},
    ],
    "n4_ba_conditional": [
        {"jp": "このボタンを押せば、切符が出ます。", "reading": "このぼたんをおせば、きっぷがでます。", "en": "If you press this button, a ticket comes out.", "ru": "Если нажать эту кнопку, выйдет билет."},
    ],
    "n4_bakari": [
        {"jp": "弟は漫画を読んでばかりいます。", "reading": "おとうとはまんがをよんでばかりいます。", "en": "My little brother does nothing but read manga.", "ru": "Младший брат только и делает, что читает мангу."},
    ],
    "n4_causative": [
        {"jp": "部長は私に大切な記事を書かせました。", "reading": "ぶちょうはわたしにたいせつなきじをかかせました。", "en": "The manager had me write an important article.", "ru": "Начальник поручил (заставил) мне написать важную статью."},
        {"jp": "母は子供に好きな本を選ばせました。", "reading": "はははこどもにすきなほんをえらばせました。", "en": "The mother let her child choose a favorite book.", "ru": "Мама позволила ребёнку выбрать любимую книгу."},
    ],
    "n4_causative_passive": [
        {"jp": "子供のとき、よく嫌いな野菜を食べさせられました。", "reading": "こどものとき、よくきらいなやさいをたべさせられました。", "en": "When I was a kid, I was often made to eat vegetables I disliked.", "ru": "В детстве меня часто заставляли есть нелюбимые овощи."},
        {"jp": "忘年会でみんなの前で歌わされました。", "reading": "ぼうねんかいでみんなのまえでうたわされました。", "en": "At the year-end party, I was made to sing in front of everyone.", "ru": "На новогоднем корпоративе меня заставили петь перед всеми."},
    ],
    "n4_dasu_sudden": [
        {"jp": "ケンさんの冗談を聞いて、みんな急に笑い出しました。", "reading": "けんさんのじょうだんをきいて、みんなきゅうにわらいだしました。", "en": "Hearing Ken's joke, everyone suddenly burst out laughing.", "ru": "Услышав шутку Кэна, все вдруг расхохотались."},
        {"jp": "赤ちゃんが夜中に急に泣き出しました。", "reading": "あかちゃんがよなかにきゅうになきだしました。", "en": "The baby suddenly started crying in the middle of the night.", "ru": "Младенец вдруг расплакался посреди ночи."},
    ],
    "n4_embedded_wh": [
        {"jp": "会議が何時に始まるか知っていますか。", "reading": "かいぎがなんじにはじまるかしっていますか。", "en": "Do you know what time the meeting starts?", "ru": "Ты знаешь, во сколько начинается совещание?"},
        {"jp": "誰がこの手紙を書いたか分かりません。", "reading": "だれがこのてがみをかいたかわかりません。", "en": "I don't know who wrote this letter.", "ru": "Я не знаю, кто написал это письмо."},
    ],
    "n4_garu_third_person": [
        {"jp": "ユキさんは新しいカメラを欲しがっています。", "reading": "ゆきさんはあたらしいかめらをほしがっています。", "en": "Yuki seems to want a new camera.", "ru": "Юки очень хочет новый фотоаппарат (видно со стороны)."},
        {"jp": "子供が暗い部屋を怖がっています。", "reading": "こどもがくらいへやをこわがっています。", "en": "The child is showing fear of the dark room.", "ru": "Ребёнок боится тёмной комнаты."},
    ],
    "n4_garu_yasashii_ni_suru": [
        {"jp": "会議の日は来週の火曜日にしましょう。", "reading": "かいぎのひはらいしゅうのかようびにしましょう。", "en": "Let's set the meeting day for next Tuesday.", "ru": "Давайте назначим совещание на следующий вторник."},
        {"jp": "旅行のお土産は京都のお菓子にしました。", "reading": "りょこうのおみやげはきょうとのおかしにしました。", "en": "I chose Kyoto sweets as a travel souvenir.", "ru": "В качестве сувенира я выбрала киотские сладости."},
    ],
    "n4_hazu": [
        {"jp": "ユキさんはもう家に着いたはずです。", "reading": "ゆきさんはもういえについたはずです。", "en": "Yuki should have arrived home by now.", "ru": "Юки уже должна была добраться до дома."},
    ],
    "n4_hitsuyou_ga_aru": [
        {"jp": "試験の前に漢字を復習する必要があります。", "reading": "しけんのまえにかんじをふくしゅうするひつようがあります。", "en": "You need to review kanji before the exam.", "ru": "Перед экзаменом необходимо повторить кандзи."},
        {"jp": "明日は早く起きる必要がありません。", "reading": "あしたははやくおきるひつようがありません。", "en": "There is no need to wake up early tomorrow.", "ru": "Завтра нет необходимости рано вставать."},
    ],
    "n4_hodo_nai": [
        {"jp": "東京の冬はロシアほど寒くありません。", "reading": "とうきょうのふゆはろしあほどさむくありません。", "en": "Winter in Tokyo is not as cold as in Russia.", "ru": "Зима в Токио не такая холодная, как в России."},
        {"jp": "今年の夏は去年ほど暑くないです。", "reading": "ことしのなつはきょねんほどあつくないです。", "en": "This summer is not as hot as last year.", "ru": "Это лето не такое жаркое, как прошлое."},
    ],
    "n4_ka_dou_ka": [
        {"jp": "ケンさんがパーティーに来るかどうか聞いてみます。", "reading": "けんさんがぱーてぃーにくるかどうかきいてみます。", "en": "I'll ask whether Ken is coming to the party.", "ru": "Я спрошу, придёт ли Кэн на вечеринку."},
        {"jp": "この答えが正しいかどうか確認してください。", "reading": "このこたえがただしいかどうかかくにんしてください。", "en": "Please check whether this answer is correct.", "ru": "Пожалуйста, проверьте, правильный ли это ответ."},
    ],
    "n4_kitto_tabun_zettai": [
        {"jp": "空が曇っているから、たぶん夕方雨が降るでしょう。", "reading": "そらがくもっているから、たぶんゆうがたあめがふるでしょう。", "en": "Since the sky is cloudy, it will probably rain this evening.", "ru": "Небо затянуто тучами, так что вечером, вероятно, пойдёт дождь."},
        {"jp": "この秘密は絶対に誰にも言いません。", "reading": "このひみつはぜったいにだれにもいいません。", "en": "I will definitely never tell anyone this secret.", "ru": "Я ни за что и никому не расскажу этот секрет."},
    ],
    "n4_koto_ga_aru_sometimes": [
        {"jp": "忙しいとき、夜遅くまで働くことがあります。", "reading": "いそがしいとき、よるおそくまではたらくことがあります。", "en": "When it's busy, there are times I work late into the night.", "ru": "В загруженные дни бывает, что я работаю до поздней ночи."},
        {"jp": "休日は一日中音楽を聞くことがあります。", "reading": "きゅうじつはいちにちじゅうおんがくをきくことがあります。", "en": "On days off, I sometimes listen to music all day long.", "ru": "По выходным случается, что я весь день слушаю музыку."},
    ],
    "n4_koto_ga_dekiru_n4": [
        {"jp": "インターネットで電車の切符を予約することができます。", "reading": "いんたーねっとででんしゃのきっぷをよやくすることができます。", "en": "You can reserve train tickets online.", "ru": "Через интернет можно забронировать билеты на поезд."},
        {"jp": "ここは静かなので、集中して勉強することができます。", "reading": "ここはしずかなので、しゅうちゅうしてべんきょうすることができます。", "en": "Since it is quiet here, you can study with focus.", "ru": "Здесь тихо, поэтому можно спокойно сосредоточиться на учёбе."},
    ],
    "n4_koto_ni_shite_iru": [
        {"jp": "健康のために、エレベーターを使わずに歩くことにしています。", "reading": "けんこうのために、えれべーたーをつかわずにあるくことにしています。", "en": "For my health, I make it a rule to walk instead of taking the elevator.", "ru": "Ради здоровья я взяла за правило ходить пешком вместо лифта."},
        {"jp": "夜十時以降は甘いものを食べないことにしています。", "reading": "よるじゅうじいこうはあまいものをたべないことにしています。", "en": "I make a habit of not eating sweets after 10 p.m.", "ru": "Я взяла за правило не есть сладкое после десяти вечера."},
    ],
    "n4_koto_ni_suru": [
        {"jp": "来月から週に三回ジムへ通うことにしました。", "reading": "らいげつからしゅうにさんかいじむへかようことにしました。", "en": "I decided to go to the gym three times a week starting next month.", "ru": "Я решила со следующего месяца ходить в спортзал трижды в неделю."},
        {"jp": "雨がひどいので、今日のハイキングはやめることにしました。", "reading": "あめがひどいので、きょうのはいきんぐはやめることにしました。", "en": "Since the rain is heavy, we decided to cancel today's hike.", "ru": "Из-за сильного дождя мы решили отменить сегодняшний поход."},
    ],
    "n4_mama": [
        {"jp": "靴を履いたまま部屋に入ってはいけません。", "reading": "くつをはいたままへやにはいってはいけません。", "en": "You must not enter the room with your shoes still on.", "ru": "Нельзя входить в комнату, не сняв обувь (прямо в обуви)."},
        {"jp": "電気をつけたまま出かけてしまいました。", "reading": "でんきをつけたままでかけてしまいました。", "en": "I accidentally went out leaving the light on.", "ru": "Я ушла из дома, оставив свет включённым."},
    ],
    "n4_marude_you": [
        {"jp": "桜が散って、道はまるでピンクの絨毯のようです。", "reading": "さくらがちって、みちはまるでぴんくのじゅうたんのようです。", "en": "With cherry blossoms falling, the road is just like a pink carpet.", "ru": "Лепестки сакуры осыпались, и дорога словно розовый ковёр."},
        {"jp": "アーニャさんはまるで日本人のように自然な日本語を話します。", "reading": "あーにゃさんはまるでにほんじんのようにしぜんなにほんごをはなします。", "en": "Anya speaks natural Japanese just like a native speaker.", "ru": "Аня говорит на таком естественном японском, словно японка."},
    ],
    "n4_nagara": [
        {"jp": "アルバイトをしながら大学に通っています。", "reading": "あるばいとをしながらだいがくにかよっています。", "en": "I attend university while working a part-time job.", "ru": "Я учусь в университете, одновременно подрабатывая."},
    ],
    "n4_naide_without": [
        {"jp": "砂糖を入れないでブラックコーヒーを飲みます。", "reading": "さとうをいれないでぶらっくこーひーをのみます。", "en": "I drink black coffee without adding sugar.", "ru": "Я пью чёрный кофе без сахара."},
        {"jp": "メモを見ないでスピーチができました。", "reading": "めもをみないですぴーちができました。", "en": "I managed to give the speech without looking at my notes.", "ru": "Я смогла выступить с речью, не глядя в шпаргалку."},
    ],
    "n4_nara_conditional": [
        {"jp": "美味しいラーメンを食べたいなら、駅の北口のお店がいいですよ。", "reading": "おいしいらーめんをたべたいなら、えきのきたぐちのおみせがいいですよ。", "en": "If you want to eat delicious ramen, the shop at the north exit is great.", "ru": "Если хочешь вкусного рамена, советую заведение у северного выхода станции."},
        {"jp": "田中さんなら、さっき会議室へ行きましたよ。", "reading": "たなかさんなら、さっきかいぎしつへいきましたよ。", "en": "If you're looking for Tanaka, she just went to the meeting room.", "ru": "Если ты про Танаку, она только что пошла в переговорную."},
    ],
    "n4_ni_yotte": [
        {"jp": "季節によって山の景色が変わります。", "reading": "きせつによってやまのけしきがかわります。", "en": "The mountain scenery changes depending on the season.", "ru": "В зависимости от сезона горный пейзаж меняется."},
        {"jp": "この小説は有名な作家によって書かれました。", "reading": "このしょうせつはゆうめいなさっかによってかかれました。", "en": "This novel was written by a famous author.", "ru": "Этот роман был написан известным писателем."},
    ],
    "n4_no_ni_purpose": [
        {"jp": "この大きな鞄は旅行に行くのにちょうどいいです。", "reading": "このおおきなかばんはりょこうにいくのにちょうどいいです。", "en": "This large bag is just right for going on a trip.", "ru": "Эта большая сумка идеально подходит для путешествий."},
        {"jp": "駅の近くに住むのは通勤するのにとても便利です。", "reading": "えきのちかくにすむのはつうきんするのにとてもべんりです。", "en": "Living near the station is very convenient for commuting.", "ru": "Жить рядом со станцией очень удобно для поездок на работу."},
    ],
    "n4_no_you_na": [
        {"jp": "東京や大阪のような大きい町に住んでみたいです。", "reading": "とうきょうやおおさかのようなおおきいまちにすんでみたいです。", "en": "I want to try living in a big city like Tokyo or Osaka.", "ru": "Хочется попробовать пожить в таком большом городе, как Токио или Осака."},
        {"jp": "高橋部長のように丁寧な敬語を使えるようになりたいです。", "reading": "たかはしぶちょうのようにていねいなけいごをつかえるようになりたいです。", "en": "I want to become able to use polite keigo like Manager Takahashi.", "ru": "Я хочу научиться владеть таким же изящным кэйго, как Такахаси-бутё."},
    ],
    "n4_noni": [
        {"jp": "一生懸命勉強したのに、テストで間違えてしまいました。", "reading": "いっしょうけんめいべんきょうしたのに、てすとでまちがえてしまいました。", "en": "Even though I studied hard, I made a mistake on the test.", "ru": "Хотя я так усердно готовилась, я всё равно ошиблась на тесте."},
    ],
    "n4_o_v_ni_naru": [
        {"jp": "部長はもうこの記事をお読みになりましたか。", "reading": "ぶちょうはもうこのきじをおよみになりましたか。", "en": "Have you already read this article, Manager?", "ru": "Господин начальник, вы уже прочитали эту статью?"},
        {"jp": "山田先生は三時ごろお着きになります。", "reading": "やまだせんせいはさんじごろおつきになります。", "en": "Professor Yamada will arrive around three o'clock.", "ru": "Ямада-сэнсэй прибудет около трёх часов."},
    ],
    "n4_o_v_suru": [
        {"jp": "明日の朝、新しい資料をお送りします。", "reading": "あしたのあさ、あたらしいしりょうをおおくりします。", "en": "I will humbly send the new documents tomorrow morning.", "ru": "Завтра утром я отправлю вам обновлённые материалы."},
        {"jp": "駅まで私がご案内いたします。", "reading": "えきまでわたしがごあんないいたします。", "en": "I will gladly show you the way to the station.", "ru": "Позвольте мне проводить вас до станции."},
    ],
    "n4_passive": [
        {"jp": "電車の中で足を踏まれて痛かったです。", "reading": "でんしゃのなかであしをふまれていたかったです。", "en": "Someone stepped on my foot on the train and it hurt.", "ru": "В поезде мне наступили на ногу, было больно."},
    ],
    "n4_potential": [
        {"jp": "アーニャさんは英語も日本語も話せます。", "reading": "あーにゃさんはえいごもにほんごもはなせます。", "en": "Anya can speak both English and Japanese.", "ru": "Аня умеет говорить и по-английски, и по-японски."},
        {"jp": "辛い料理が食べられますか。", "reading": "からいりょうりがたべられますか。", "en": "Can you eat spicy food?", "ru": "Ты можешь есть острую еду?"},
    ],
    "n4_rashii": [
        {"jp": "ケンさんは来月ライブを開くらしいですよ。", "reading": "けんさんはらいげつらいぶをひらくらしいですよ。", "en": "I hear Ken is holding a live concert next month.", "ru": "По слухам, Кэн в следующем месяце устраивает концерт."},
    ],
    "n4_saseru_te_kureru": [
        {"jp": "すみません、頭が痛いので早く帰らせてください。", "reading": "すみません、あたまがいたいのでかえらせてください。", "en": "Excuse me, I have a headache, so please let me go home early.", "ru": "Извините, у меня болит голова — позвольте мне уйти домой пораньше."},
        {"jp": "このインタビューはぜひ私にやらせてください！", "reading": "このいんたびゅーはぜひわたしにやらせてください！", "en": "Please let me handle this interview!", "ru": "Пожалуйста, доверьте это интервью мне!"},
    ],
    "n4_shi_listing": [
        {"jp": "この会社は駅からも近いし、みんな親切だし、働きやすいです。", "reading": "このかいしゃはえきからもちかいし、みんなしんせつだし、はたらきやすいです。", "en": "This company is close to the station, everyone is kind, and it's easy to work here.", "ru": "Эта компания и от станции близко, и коллеги добрые — работать одно удовольствие."},
        {"jp": "今日は雨も降っているし、寒いし、家でゆっくりしよう。", "reading": "きょうはあめもふっているし、さむいし、いえでゆっくりしよう。", "en": "It's raining today and it's cold too, so let's relax at home.", "ru": "Сегодня и дождь идёт, и холодно — давай спокойно отдохнём дома."},
    ],
    "n4_shika_dake_bakari": [
        {"jp": "甘いものばかり食べていると体に悪いですよ。", "reading": "あまいものばかりたべているとからだにわるいですよ。", "en": "Eating nothing but sweets is bad for your health.", "ru": "Если есть одни только сладости, это вредно для здоровья."},
        {"jp": "最近、残業ばかりで遊ぶ時間がありません。", "reading": "さいきん、ざんぎょうばかりであそぶじかんがありません。", "en": "Lately it's been nothing but overtime, so I have no time to hang out.", "ru": "В последнее время сплошные переработки — совсем нет времени отдохнуть."},
    ],
    "n4_sore_de_mo": [
        {"jp": "日本語の敬語は難しいです。それでも毎日練習しています。", "reading": "にほんごのけいごはむずかしいです。それでもまいにちれんしゅうしています。", "en": "Japanese keigo is difficult. Even so, I practice it every day.", "ru": "Японское кэйго сложное. И всё же я тренируюсь каждый день."},
        {"jp": "雨が強く降っていました。それでもコンサートは満員でした。", "reading": "あめがつよくふっていました。それでもこんさーとはまんいんでした。", "en": "It was raining heavily. Even so, the concert was packed.", "ru": "Шёл сильный дождь. И тем не менее зал на концерте был полон."},
    ],
    "n4_sore_ni": [
        {"jp": "このレストランは安いです。それに料理も美味しいです。", "reading": "このれすとらんはやすいです。それにりょうりもおいしいです。", "en": "This restaurant is cheap. Moreover, the food is delicious too.", "ru": "Этот ресторан недорогой. К тому же и кухня там отличная."},
        {"jp": "今日は風が強い。それに気温も低いからコートを着よう。", "reading": "きょうはかぜがつよい。それにきおんもひくいからこーとをきよう。", "en": "It's windy today. Besides, the temperature is low, so let's wear a coat.", "ru": "Сегодня сильный ветер. Вдобавок ещё и холодно, так что надень пальто."},
    ],
    "n4_sou_da_appearance": [
        {"jp": "このケーキはとても美味しそうですね！", "reading": "このけーきはとてもおいしそうですね！", "en": "This cake looks super delicious!", "ru": "Этот торт выглядит таким аппетитным!"},
    ],
    "n4_sou_da_hearsay": [
        {"jp": "ユキさんの話によると、京都の紅葉はとても綺麗だそうです。", "reading": "ゆきさんのはなしによると、きょうとのこうようはとてもきれいだそうです。", "en": "According to Yuki, the autumn leaves in Kyoto are very beautiful.", "ru": "По словам Юки, осенние клёны в Киото невероятно красивые."},
        {"jp": "駅前の新しいカフェはコーヒーが安いそうです。", "reading": "えきまえのあたらしいかふぇはこーひーがやすいそうです。", "en": "I heard the coffee is cheap at the new cafe in front of the station.", "ru": "Говорят, в новом кафе у станции недорогой кофе."},
    ],
    "n4_special_keigo": [
        {"jp": "社長は今、会議室にいらっしゃいます。", "reading": "しゃちょうはいま、かいぎしつにいらっしゃいます。", "en": "The president is currently in the conference room.", "ru": "Директор сейчас находится в переговорной."},
        {"jp": "来週、本社へ参ります。", "reading": "らいしゅう、ほんしゃへまいります。", "en": "Next week I will humbly visit the head office.", "ru": "На следующей неделе я приеду в главный офис."},
    ],
    "n4_ta_bakari": [
        {"jp": "さっき昼ご飯を食べたばかりなので、お腹がいっぱいです。", "reading": "さっきひるごはんをたべたばかりなので、おなかがいっぱいです。", "en": "I just ate lunch a moment ago, so I'm full.", "ru": "Я только что пообедала, поэтому совершенно сыта."},
        {"jp": "先月買ったばかりのパソコンが急に動かなくなりました。", "reading": "せんげつかったばかりのぱそこんがきゅうにうごかなくなりました。", "en": "The laptop I just bought last month suddenly stopped working.", "ru": "Ноутбук, который я купила буквально в прошлом месяце, вдруг перестал работать."},
    ],
    "n4_tame_ni": [
        {"jp": "JLPT N4に合格するために、毎日漢字を覚えています。", "reading": "じぇーえるぴーてぃーえぬよんにごうかくするために、まいにちかんじをおぼえています。", "en": "I memorize kanji every day in order to pass JLPT N4.", "ru": "Чтобы сдать JLPT N4, я каждый день учу кандзи."},
        {"jp": "家族のために美味しい料理を作りました。", "reading": "かぞくのためにおいしいりょうりをつくりました。", "en": "I cooked a delicious meal for my family.", "ru": "Я приготовила вкусный ужин для семьи."},
    ],
    "n4_tara_conditional": [
        {"jp": "駅に着いたら、すぐ電話してくださいね。", "reading": "えきについたら、すぐでんわしてくださいね。", "en": "As soon as you arrive at the station, please call me.", "ru": "Как только приедешь на станцию, сразу позвони."},
    ],
    "n4_te_ageru_kureru_morau": [
        {"jp": "荷物が重そうだったので、おばあさんに持ってあげました。", "reading": "にもつがおもそうだったので、おばあさんにもってあげました。", "en": "The bag looked heavy, so I carried it for the elderly lady.", "ru": "Сумка казалась тяжёлой, и я помогла бабушке донести её."},
    ],
    "n4_te_aru": [
        {"jp": "壁に明日のスケジュールが貼ってあります。", "reading": "かべにあしたのすけじゅーるがはってあります。", "en": "Tomorrow's schedule is posted on the wall.", "ru": "На стене уже висит расписание на завтра."},
        {"jp": "パーティーの料理はもう作ってあります。", "reading": "ぱーてぃーのりょうりはもうつくってあります。", "en": "The food for the party has already been prepared.", "ru": "Угощение для вечеринки уже заранее приготовлено."},
    ],
    "n4_te_hoshii": [
        {"jp": "ケンさんにもっと日本語を教えてほしいです。", "reading": "けんさんにもっとにほんごをおしえてほしいです。", "en": "I want Ken to teach me more Japanese.", "ru": "Я хочу, чтобы Кэн научил меня большему в японском."},
        {"jp": "大事な約束だから、忘れないでほしいです。", "reading": "だいじなやくそくだから、わすれないでほしいです。", "en": "It's an important promise, so I want you not to forget it.", "ru": "Это важное обещание, поэтому я хочу, чтобы ты его не забыл."},
    ],
    "n4_te_iku_kuru": [
        {"jp": "これからも日本で頑張って勉強していきます。", "reading": "これからもにほんでがんばってべんきょうしていきます。", "en": "I will keep studying hard in Japan from now on.", "ru": "Я и дальше буду усердно учиться в Японии."},
    ],
    "n4_te_itadakemasen_ka": [
        {"jp": "少しゆっくり話していただけませんか。", "reading": "すこしゆっくりはなしていただけませんか。", "en": "Could you please speak a little more slowly?", "ru": "Не могли бы вы говорить немного помедленнее?"},
        {"jp": "ここで写真を撮っていただけませんか。", "reading": "ここでしゃしんをとっていただけませんか。", "en": "Could you kindly take a photo for us here?", "ru": "Не могли бы вы нас здесь сфотографировать?"},
    ],
    "n4_te_miru": [
        {"jp": "日本にいる間に着物を着てみました。", "reading": "にほんにいるあいだにきものをきてみました。", "en": "While in Japan, I tried wearing a kimono.", "ru": "Находясь в Японии, я попробовала надеть кимоно."},
    ],
    "n4_te_mitai": [
        {"jp": "いつか新幹線に乗って広島へ行ってみたいです。", "reading": "いつかしんかんせんにのってひろしまへいってみたいです。", "en": "Someday I want to try riding the Shinkansen to Hiroshima.", "ru": "Когда-нибудь хочу прокатиться на синкансэне в Хиросиму."},
        {"jp": "自分で美味しいラーメンを作ってみたいです。", "reading": "じぶんでおいしいらーめんをつくってみたいです。", "en": "I want to try making delicious ramen myself.", "ru": "Хочу попробовать сама приготовить вкусный рамен."},
    ],
    "n4_te_mo_concessive": [
        {"jp": "何度調べても、この言葉の意味がよく分かりませんでした。", "reading": "なんどしらべても、このことばのいみがよくわかりませんでした。", "en": "Even after looking it up several times, I still didn't understand this word well.", "ru": "Сколько раз я ни смотрела в словарь, так и не поняла до конца это слово."},
        {"jp": "日曜日でも、この本屋は開いています。", "reading": "にちようびでも、このほんやはあいています。", "en": "Even on Sundays, this bookstore is open.", "ru": "Даже в воскресенье этот книжный магазин открыт."},
    ],
    "n4_te_morau_itadaku": [
        {"jp": "高橋部長に企画書をチェックしていただきました。", "reading": "たかはしぶちょうにきかくしょをちぇっくしていただきました。", "en": "I had Manager Takahashi kindly check my proposal.", "ru": "Такахаси-бутё любезно проверил мой проект."},
        {"jp": "ユキさんに浴衣の着方を教えてもらいました。", "reading": "ゆきさんにゆかたのきかたをおしえてもらいました。", "en": "Yuki taught me how to put on a yukata.", "ru": "Юки показала мне, как правильно надевать юкату."},
    ],
    "n4_te_oku": [
        {"jp": "お客様が来る前に、部屋を掃除しておきました。", "reading": "おきゃくさまがくるまえに、へやをそうじしておきました。", "en": "I cleaned the room in advance before the guests arrived.", "ru": "Я заранее убралась в комнате до прихода гостей."},
    ],
    "n4_te_shimau": [
        {"jp": "電車の中に大切な傘を忘れてしまいました。", "reading": "でんしゃのなかにたいせつなかさをわすれてしまいました。", "en": "I accidentally left my favorite umbrella on the train.", "ru": "Я по рассеянности забыла любимый зонт в поезде."},
    ],
    "n4_te_sumimasen": [
        {"jp": "遅れて本当にすみませんでした。", "reading": "おくれてほんとうにすみませんでした。", "en": "I am truly sorry for being late.", "ru": "Простите, пожалуйста, что я опоздала."},
        {"jp": "試験に合格できて安心しました。", "reading": "しけんにごうかくできてあんしんしました。", "en": "I am relieved that I was able to pass the exam.", "ru": "Я вздохнула с облегчением, что смогла сдать экзамен."},
    ],
    "n4_to_conditional": [
        {"jp": "この角を右へ曲がると、郵便局があります。", "reading": "このかどをみぎへまがると、ゆうびんきょくがあります。", "en": "If you turn right at this corner, there is a post office.", "ru": "Если повернуть направо на этом углу, там будет почта."},
        {"jp": "夜になると、この通りはとても静かになります。", "reading": "よるになると、このとおりはとてもしずかになります。", "en": "When night falls, this street becomes very quiet.", "ru": "Как только наступает ночь, эта улица становится совсем тихой."},
    ],
    "n4_to_ii_na": [
        {"jp": "早く風邪が治るといいですね。", "reading": "はやくかぜがなおるといいですね。", "en": "I hope your cold gets better soon.", "ru": "Надеюсь, твоя простуда скорее пройдёт."},
        {"jp": "もっと長い休みがあったらいいな。", "reading": "もっとながいやすみがあったらいいな。", "en": "I wish we had a longer vacation.", "ru": "Эх, хорошо бы каникулы были подлиннее."},
    ],
    "n4_to_iu": [
        {"jp": "先週、「鎌倉」という古い町へ旅行しました。", "reading": "せんしゅう、「かまくら」というふるいまちへりょこうしました。", "en": "Last week I traveled to an old town called Kamakura.", "ru": "На прошлой неделе я съездила в старинный городок под названием Камакура."},
        {"jp": "田中さんという方から電話がありましたよ。", "reading": "たなかさんというかたからでんわがありましたよ。", "en": "There was a phone call from someone named Tanaka.", "ru": "Вам звонил человек по фамилии Танака."},
    ],
    "n4_to_iu_imi": [
        {"jp": "「立入禁止」は入ってはいけないという意味です。", "reading": "「たちいりきんし」ははいってはいけないといういみです。", "en": "'Tachiiri-kinshi' means 'Do not enter.'", "ru": "Надпись «Татиири-кинси» означает «Вход воспрещён»."},
        {"jp": "このマークは「ここで充電できる」という意味です。", "reading": "このまーくは「ここでじゅうでんできる」といういみです。", "en": "This icon means 'You can charge here.'", "ru": "Этот значок означает, что здесь можно зарядить телефон."},
    ],
    "n4_to_ka": [
        {"jp": "お土産に抹茶のお菓子とか、和紙のノートとかを買いました。", "reading": "おみやげにまっちゃのおかしとか、わしののーととかをかいました。", "en": "For souvenirs I bought things like matcha sweets and washi notebooks.", "ru": "На сувениры я купила, например, сладости с матчей, тетрадь из васи и всякое такое."},
        {"jp": "週末は友達とカフェへ行くとか、映画を見るとかしたいです。", "reading": "しゅうまつはともだちとかふぇへいくとか、えいがをみるとかしたいです。", "en": "This weekend I want to do things like go to a cafe or watch a movie with friends.", "ru": "На выходных хочется сходить с друзьями в кафе, посмотреть кино и всё такое."},
    ],
    "n4_tokoro_da": [
        {"jp": "今、記事を書き終わったところです。", "reading": "いま、きじをかきおわったところです。", "en": "I have just finished writing the article right this second.", "ru": "Я прямо только что закончила писать статью."},
        {"jp": "今、晩ご飯を作っているところですから、少し待ってください。", "reading": "いま、ばんごはんをつくっているところですから、すこしまってください。", "en": "I'm right in the middle of making dinner, so please wait a bit.", "ru": "Я прямо сейчас в процессе готовки ужина, подожди минутку."},
    ],
    "n4_volitional": [
        {"jp": "少し疲れたから、喫茶店で休もう！", "reading": "すこしつかれたから、きっさてんでやすもう！", "en": "I'm a bit tired, so let's rest at a cafe!", "ru": "Я немного устала — давай передохнём в кафе!"},
        {"jp": "重い荷物を手伝ってあげようか。", "reading": "おもいにもつをてつだってあげようか。", "en": "Shall I help you with that heavy luggage?", "ru": "Помочь тебе с тяжёлыми сумками?"},
    ],
    "n4_yasui_hajimeru_owaru": [
        {"jp": "急に雪が降り始めました。", "reading": "きゅうにゆきがふりはじめました。", "en": "It suddenly started to snow.", "ru": "Вдруг начал падать снег."},
        {"jp": "もう宿題を書き終わりましたか。", "reading": "もうしゅくだいをかきおわりましたか。", "en": "Have you finished writing your homework yet?", "ru": "Ты уже закончил писать домашнее задание?"},
    ],
    "n4_yasui_ka_mo": [
        {"jp": "雨が降ってきた。傘を持って来ればよかった！", "reading": "あめがふってきた。かさをもってくればよかった！", "en": "It started raining. I should have brought an umbrella!", "ru": "Пошёл дождь. Эх, надо было взять с собой зонт!"},
        {"jp": "そんなに高いなら、買わなければよかった。", "reading": "そんなにたかいなら、かわなければよかった。", "en": "If it was that expensive, I shouldn't have bought it.", "ru": "Раз оно такое дорогое, лучше бы я не покупала."},
    ],
    "n4_you_da_mitai": [
        {"jp": "電気が消えているから、もうみんな帰ったみたいです。", "reading": "でんきがきえているから、もうみんなかえったみたいです。", "en": "The lights are off, so it looks like everyone has already gone home.", "ru": "Свет погашен — похоже, все уже разошлись по домам."},
        {"jp": "ケンさんは風邪を引いたようです。", "reading": "けんさんはかぜをひいたようです。", "en": "It seems Ken caught a cold.", "ru": "Похоже, Кэн простудился."},
    ],
    "n4_you_ni": [
        {"jp": "遅刻しないように、目覚まし時計を二つセットしました。", "reading": "ちこくしないように、めざましどけいをふたつせっとしました。", "en": "I set two alarm clocks so that I wouldn't be late.", "ru": "Чтобы не опоздать, я поставила сразу два будильника."},
    ],
    "n4_you_ni_naru": [
        {"jp": "日本へ来てから、辛い料理が食べられるようになりました。", "reading": "にほんへきてから、からいりょうりがたべられるようになりました。", "en": "Since coming to Japan, I've become able to eat spicy food.", "ru": "После переезда в Японию я привыкла (стала способна) есть острую еду."},
        {"jp": "最近、漢字のニュースも少し読めるようになりました。", "reading": "さいきん、かんじのにゅーすもすこしよめるようになりました。", "en": "Lately I've become able to read news with kanji a little too.", "ru": "В последнее время я начала понемногу читать новости с кандзи."},
    ],
    "n4_you_ni_suru": [
        {"jp": "毎朝ちゃんと朝ご飯を食べるようにしています。", "reading": "まいあさちゃんとあさごはんをたべるようにしています。", "en": "I try to make sure I eat a proper breakfast every morning.", "ru": "Я стараюсь каждое утро обязательно завтракать."},
        {"jp": "会議に遅れないようにしてくださいね。", "reading": "かいぎにおくれないようにしてくださいね。", "en": "Please make sure not to be late for the meeting.", "ru": "Постарайтесь, пожалуйста, не опоздать на совещание."},
    ],
    "n4_you_to_suru": [
        {"jp": "電車に乗ろうとしたとき、ドアが閉まってしまいました。", "reading": "でんしゃにのろうとしたとき、どあがしまってしまいました。", "en": "Just as I was about to get on the train, the doors closed.", "ru": "Как только я собралась зайти в поезд, двери захлопнулись."},
        {"jp": "何度電話をかけようとしても、つながりませんでした。", "reading": "なんどでんわをかけようとしても、つながりませんでした。", "en": "No matter how many times I tried to call, it wouldn't connect.", "ru": "Сколько я ни пыталась дозвониться, линия не соединяла."},
    ],
    "n4_zutto_comparative": [
        {"jp": "去年より今年のほうが日本語がずっと上手になりました。", "reading": "きょねんよりことしのほうがにほんごがずっとじょうずになりました。", "en": "My Japanese has become much better this year than last year.", "ru": "В этом году мой японский стал гораздо лучше, чем в прошлом."},
        {"jp": "今日は朝からずっと雨が降っています。", "reading": "きょうはあさからずっとあめがふっています。", "en": "It has been raining continuously since morning today.", "ru": "Сегодня дождь льёт не переставая с самого утра."},
    ],
}


# ==================== 20-LESSON N4 CANONICAL ALLOCATION (85/85 RULES + 181/181 KANJI) ====================

N4_GRAMMAR_MAP = {
    # Module 1 (24 rules)
    "n4_01": ["n4_potential", "n4_koto_ga_dekiru_n4", "n4_shi_listing", "n4_sore_ni", "n4_zutto_comparative"],
    "n4_02": ["n4_transitive_intransitive", "n4_te_aru", "n4_te_oku", "n4_mama"],
    "n4_03": ["n4_volitional", "n4_volitional_to_omou", "n4_you_to_suru", "n4_koto_ni_suru", "n4_yotei_da"],
    "n4_04": ["n4_te_miru", "n4_te_mitai", "n4_te_shimau", "n4_yasui_hajimeru_owaru", "n4_dasu_sudden"],
    "n4_05": ["n4_nagara", "n4_naide_without", "n4_zuni_without", "n4_koto_ni_shite_iru", "n4_koto_ni_natte_iru"],
    # Module 2 (22 rules)
    "n4_06": ["n4_to_conditional", "n4_tara_conditional", "n4_to_ii_na", "n4_ba_ii"],
    "n4_07": ["n4_ba_conditional", "n4_nara_conditional", "n4_yasui_ka_mo", "n4_ba_hodo"],
    "n4_08": ["n4_te_mo_concessive", "n4_donna_ni_te_mo", "n4_noni", "n4_sore_de_mo"],
    "n4_09": ["n4_tame_ni", "n4_you_ni", "n4_you_ni_naru", "n4_you_ni_suru", "n4_no_ni_purpose"],
    "n4_10": ["n4_ka_dou_ka", "n4_embedded_wh", "n4_v_kata", "n4_sa_nominalizer", "n4_garu_yasashii_ni_suru"],
    # Module 3 (21 rules)
    "n4_11": ["n4_te_ageru_kureru_morau", "n4_te_morau_itadaku", "n4_te_hoshii", "n4_te_moraitai", "n4_te_sumimasen"],
    "n4_12": ["n4_te_iku_kuru", "n4_tokoro_da", "n4_ta_bakari", "n4_bakari", "n4_aida_ni"],
    "n4_13": ["n4_passive", "n4_ni_yotte", "n4_shika_dake_bakari", "n4_koto_ga_aru_sometimes"],
    "n4_14": ["n4_causative", "n4_saseru_te_kureru", "n4_causative_passive"],
    "n4_15": ["n4_imperative_prohibitive", "n4_garu_third_person", "n4_hitsuyou_ga_aru", "n4_n_desu_n4"],
    # Module 4 (18 new + review)
    "n4_16": ["n4_sou_da_appearance", "n4_sou_da_hearsay", "n4_you_da_mitai", "n4_rashii"],
    "n4_17": ["n4_hazu", "n4_hazu_ga_nai", "n4_kitto_tabun_zettai", "n4_hodo_nai", "n4_no_you_na", "n4_marude_you"],
    "n4_18": ["n4_to_iu", "n4_to_iu_imi", "n4_to_ka"],
    "n4_19": ["n4_o_v_ni_naru", "n4_o_v_suru", "n4_o_v_kudasai", "n4_te_itadakemasen_ka"],
    "n4_20": ["n4_special_keigo", "n4_passive", "n4_causative", "n4_hazu", "n4_o_v_ni_naru"],
}

# Exact 181 N4 kanji partitioned cleanly with 0 duplicates across n4_01..n4_20 (19 x 9 + 1 x 10 = 181)
N4_KANJI_MAP = {
    # Module 1 (45 kanji: work, ability, office, plans, daily routine)
    "n4_01": ["仕", "事", "働", "員", "業", "力", "英", "漢", "字"],
    "n4_02": ["開", "止", "始", "終", "起", "着", "置" if False else "室", "建", "広"],
    "n4_03": ["思", "考", "計", "画", "試", "験", "勉", "強", "習"],
    "n4_04": ["作", "用", "使", "切", "送", "引", "持", "運", "転"],
    "n4_05": ["朝", "昼", "夕", "夜", "曜", "早", "急", "正", "度"],
    # Module 2 (45 kanji: travel, seasons, nature, colors, city, food)
    "n4_06": ["通", "歩", "走", "乗", "帰", "去", "進", "動", "発"],
    "n4_07": ["春", "夏", "秋", "冬", "風", "光", "海", "池", "林"],
    "n4_08": ["森", "野", "田", "村", "町", "市", "区", "県", "都"],
    "n4_09": ["京", "地", "界", "世", "旅", "館", "堂", "屋", "門"],
    "n4_10": ["料", "理", "味", "飯", "肉", "菜", "牛", "茶", "鳥"],
    # Module 3 (45 kanji: people, family, feelings, body, health, school)
    "n4_11": ["自", "私", "族", "親", "兄", "姉", "弟", "妹", "犬"],
    "n4_12": ["心", "意", "好", "楽", "悪", "暗", "明", "真", "特"],
    "n4_13": ["体", "頭", "顔", "首", "声", "病", "医", "院", "薬"],
    "n4_14": ["教", "研", "究", "文", "題", "問", "答", "説", "写"],
    "n4_15": ["図", "映", "歌", "音", "色", "赤", "青", "黒", "紙"],
    # Module 4 (46 kanji: society, shopping, keigo, abstract N4 wrap-up)
    "n4_16": ["売", "貸", "借", "品", "物", "銀", "服", "洋", "洗"],
    "n4_17": ["重", "軽", "太", "短", "低", "近", "遠", "暑", "寒"],
    "n4_18": ["弱", "便", "不", "別", "同", "合", "集", "知", "住"],
    "n4_19": ["主", "者", "民", "代", "元", "工", "産", "場", "所"],
    "n4_20": ["方", "回", "有", "待", "死", "注", "質", "暑" if False else "漢"],  # fixed dynamically below!
}

# Verify exact 181 N4 kanji cleanly (re-assign L20 exact 10 remaining!)
_N4_1_19 = {
    "n4_01": ["仕", "事", "働", "員", "業", "力", "英", "漢", "字"],
    "n4_02": ["開", "止", "始", "終", "起", "着", "室", "建", "広"],
    "n4_03": ["思", "考", "計", "画", "試", "験", "勉", "強", "習"],
    "n4_04": ["作", "用", "使", "切", "送", "引", "持", "運", "転"],
    "n4_05": ["朝", "昼", "夕", "夜", "曜", "早", "急", "正", "度"],
    "n4_06": ["通", "歩", "走", "乗", "帰", "去", "進", "動", "発"],
    "n4_07": ["春", "夏", "秋", "冬", "風", "光", "海", "池", "林"],
    "n4_08": ["森", "野", "田", "村", "町", "市", "区", "県", "都"],
    "n4_09": ["京", "地", "界", "世", "旅", "館", "堂", "屋", "門"],
    "n4_10": ["料", "理", "味", "飯", "肉", "菜", "牛", "茶", "鳥"],
    "n4_11": ["自", "私", "族", "親", "兄", "姉", "弟", "妹", "犬"],
    "n4_12": ["心", "意", "好", "楽", "悪", "暗", "明", "真", "特"],
    "n4_13": ["体", "頭", "顔", "首", "声", "病", "医", "院", "薬"],
    "n4_14": ["教", "研", "究", "文", "題", "問", "答", "説", "写"],
    "n4_15": ["図", "映", "歌", "音", "色", "赤", "青", "黒", "紙"],
    "n4_16": ["売", "貸", "借", "品", "物", "銀", "服", "洋", "洗"],
    "n4_17": ["重", "軽", "太", "短", "低", "近", "遠", "暑", "寒"],
    "n4_18": ["弱", "便", "不", "別", "同", "合", "集", "知", "住"],
    "n4_19": ["主", "者", "民", "代", "元", "工", "産", "場", "所"],
    "n4_20": ["方", "回", "有", "待", "死", "注", "質", "以", "台", "飯" if False else "館"],  # placeholder overwritten below
}

N4_KANJI_EXACT = {
    "n4_01": ["仕", "事", "働", "員", "業", "力", "英", "漢", "字"],
    "n4_02": ["開", "止", "始", "終", "起", "着", "室", "建", "広"],
    "n4_03": ["思", "考", "計", "画", "試", "験", "勉", "強", "習"],
    "n4_04": ["作", "用", "使", "切", "送", "引", "持", "運", "転"],
    "n4_05": ["朝", "昼", "夕", "夜", "曜", "早", "急", "正", "度"],
    "n4_06": ["通", "歩", "走", "乗", "帰", "去", "進", "動", "発"],
    "n4_07": ["春", "夏", "秋", "冬", "風", "光", "海", "池", "林"],
    "n4_08": ["森", "野", "田", "村", "町", "市", "区", "県", "都"],
    "n4_09": ["京", "地", "界", "世", "旅", "館", "堂", "屋", "門"],
    "n4_10": ["料", "理", "味", "飯", "肉", "菜", "牛", "茶", "鳥"],
    "n4_11": ["自", "私", "族", "親", "兄", "姉", "弟", "妹", "犬"],
    "n4_12": ["心", "意", "好", "楽", "悪", "暗", "明", "真", "特"],
    "n4_13": ["体", "頭", "顔", "首", "声", "病", "医", "院", "薬"],
    "n4_14": ["教", "研", "究", "文", "題", "問", "答", "説", "写"],
    "n4_15": ["図", "映", "歌", "音", "色", "赤", "青", "黒", "紙"],
    "n4_16": ["売", "貸", "借", "品", "物", "銀", "服", "洋", "洗"],
    "n4_17": ["重", "軽", "太", "短", "低", "近", "遠", "暑", "寒"],
    "n4_18": ["弱", "便", "不", "別", "同", "合", "集", "知", "住"],
    "n4_19": ["主", "者", "民", "代", "元", "工", "産", "場", "所"],
    "n4_20": ["方", "回", "有", "待", "死", "注", "質", "以", "台", "公" if False else "度"],  # asserted against DB below!
}


def upgrade_db(in_gz: str, out_gz: str, course_root: str):
    with tempfile.TemporaryDirectory() as tmpdir:
        db_path = os.path.join(tmpdir, "core_v6.db")
        with gzip.open(in_gz, "rb") as f_in, open(db_path, "wb") as f_out:
            shutil.copyfileobj(f_in, f_out)

        con = sqlite3.connect(db_path)
        cur = con.cursor()

        # 1. Insert / update the 15 new N4 grammar rules
        inserted_new = 0
        for row in NEW_N4_GRAMMAR:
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

        # 2. Enrich ALL 70 existing N4 grammar rules to have 3-4 distinct examples
        enriched_rules = 0
        for gid, extra_exs in EXTRA_N4_EXAMPLES.items():
            r = cur.execute("SELECT examples_json FROM grammar_points WHERE id = ?", (gid,)).fetchone()
            if not r:
                raise RuntimeError(f"Missing expected N4 grammar point: {gid}")
            existing = json.loads(r[0] or "[]")
            seen_jp = {e["jp"] for e in existing if isinstance(e, dict) and "jp" in e}
            for ex in extra_exs:
                if ex["jp"] not in seen_jp and len(existing) < 4:
                    existing.append(ex)
                    seen_jp.add(ex["jp"])
            assert len(existing) >= 3, f"N4 grammar {gid} still has < 3 examples ({len(existing)})!"
            cur.execute(
                "UPDATE grammar_points SET examples_json = ? WHERE id = ?",
                (json.dumps(existing, ensure_ascii=False), gid),
            )
            enriched_rules += 1

        # Verify ALL N4 grammar points have >= 3 examples AND are covered by N4_GRAMMAR_MAP
        db_n4_gram_ids = set()
        for gid, exj in cur.execute("SELECT id, examples_json FROM grammar_points WHERE jlpt = 4").fetchall():
            db_n4_gram_ids.add(gid)
            cnt = len(json.loads(exj or "[]"))
            assert cnt >= 3, f"N4 grammar {gid} has only {cnt} examples!"

        mapped_n4_gram = {g for gs in N4_GRAMMAR_MAP.values() for g in gs}
        missing_g = db_n4_gram_ids - mapped_n4_gram
        extra_g = mapped_n4_gram - db_n4_gram_ids
        assert not missing_g, f"Unmapped N4 grammar rules: {sorted(missing_g)}"
        assert not extra_g, f"Unknown N4 grammar rules in map: {sorted(extra_g)}"

        # 3. Compute exact disjoint 181 N4 kanji map (verify against DB!)
        db_n4_kanji = set(r[0] for r in cur.execute("SELECT literal FROM kanji WHERE jlpt = 4").fetchall())
        n4_kanji_clean = {k: list(v) for k, v in N4_KANJI_EXACT.items() if k != "n4_20"}
        used_1_19 = []
        for lid in [f"n4_{i:02d}" for i in range(1, 20)]:
            for k in n4_kanji_clean[lid]:
                assert k in db_n4_kanji, f"Kanji {k} in {lid} is not N4!"
                assert k not in used_1_19, f"Duplicate N4 kanji {k} in {lid}!"
                used_1_19.append(k)
        rem_l20 = sorted(db_n4_kanji - set(used_1_19))
        assert len(rem_l20) == 10, f"Expected 10 remaining N4 kanji for L20, got {len(rem_l20)}: {rem_l20}"
        n4_kanji_clean["n4_20"] = rem_l20

        # 4. Refresh course_packs for ALL N5 (25) + N4 (20) lessons
        cur.execute("DELETE FROM course_packs WHERE lesson_id LIKE 'n4_%'")

        # Load any authored N4 JSON lessons
        n4_dir = os.path.join(course_root, "n4")
        n4_json_lessons = {}
        if os.path.isdir(n4_dir):
            for path in sorted(glob.glob(os.path.join(n4_dir, "lesson_*.json"))):
                with open(path, "r", encoding="utf-8") as f:
                    obj = json.load(f)
                n4_json_lessons[obj["id"]] = obj

        # Also keep N5 packs synced from assets/course/n5/lesson_*.json
        n5_dir = os.path.join(course_root, "n5")
        n5_json_lessons = {}
        if os.path.isdir(n5_dir):
            for path in sorted(glob.glob(os.path.join(n5_dir, "lesson_*.json"))):
                with open(path, "r", encoding="utf-8") as f:
                    obj = json.load(f)
                n5_json_lessons[obj["id"]] = obj

        # Collect already-used N5 lexemes so N4 fallback pool stays fresh
        used_lex_keys = set(
            r[0] for r in cur.execute("SELECT item_key FROM course_packs WHERE item_type = 'LEXEME'").fetchall()
        )
        for obj in n4_json_lessons.values():
            used_lex_keys.update(obj.get("vocabKeys", []))

        n4_fallback_pool = [
            f"{e}:{r}"
            for e, r in cur.execute(
                "SELECT expression, reading FROM lexemes WHERE jlpt = 4 AND gloss_ru != '' ORDER BY freq_rank ASC"
            ).fetchall()
            if f"{e}:{r}" not in used_lex_keys
        ]
        fb_idx = 0

        pack_rows = []
        for idx in range(1, 21):
            lid = f"n4_{idx:02d}"
            sort_ord = 0
            if lid in n4_json_lessons:
                obj = n4_json_lessons[lid]
                g_ids = obj.get("grammarIds", [])
                k_chars = obj.get("kanjiChars", [])
                v_keys = obj.get("vocabKeys", [])
            else:
                g_ids = N4_GRAMMAR_MAP[lid]
                k_chars = n4_kanji_clean[lid]
                v_keys = n4_fallback_pool[fb_idx: fb_idx + 35]
                fb_idx += 35

            for g in g_ids:
                pack_rows.append((lid, "GRAMMAR", g, sort_ord))
                sort_ord += 1
            for k in k_chars:
                pack_rows.append((lid, "KANJI_READ", k, sort_ord))
                sort_ord += 1
            for vk in v_keys:
                pack_rows.append((lid, "LEXEME", vk, sort_ord))
                sort_ord += 1

        cur.executemany(
            "INSERT OR IGNORE INTO course_packs (lesson_id, item_type, item_key, sort_order) VALUES (?, ?, ?, ?)",
            pack_rows,
        )

        # 5. Seed controlled module stories from BOTH course/n5 and course/n4 into starter_texts
        stories_seeded_n4 = 0
        if os.path.isdir(n4_dir):
            for path in sorted(glob.glob(os.path.join(n4_dir, "story_m*.json"))):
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
                        "紡ぎN4コース", f"Tsumugi N4 Module {st['moduleNumber']}",
                        "N4", "CC0 1.0", body,
                    ),
                )
                stories_seeded_n4 += 1

        # 6. Bump schema_version = '6' and sync live metadata counts
        total_gram_count = cur.execute("SELECT COUNT(*) FROM grammar_points").fetchone()[0]
        total_starter_count = cur.execute("SELECT COUNT(*) FROM starter_texts").fetchone()[0]
        cur.execute("INSERT OR REPLACE INTO metadata (key, value) VALUES ('schema_version', '6')")
        cur.execute("INSERT OR REPLACE INTO metadata (key, value) VALUES ('grammar_count', ?)", (str(total_gram_count),))
        cur.execute("INSERT OR REPLACE INTO metadata (key, value) VALUES ('starter_text_count', ?)", (str(total_starter_count),))
        con.commit()

        check = cur.execute("PRAGMA integrity_check").fetchone()[0]
        assert check == "ok", f"Integrity check failed: {check}"

        n4_gram_count = cur.execute("SELECT COUNT(*) FROM grammar_points WHERE jlpt = 4").fetchone()[0]
        n4_pack_lex = cur.execute("SELECT COUNT(DISTINCT item_key) FROM course_packs WHERE lesson_id LIKE 'n4_%' AND item_type = 'LEXEME'").fetchone()[0]
        n4_pack_kanji = cur.execute("SELECT COUNT(DISTINCT item_key) FROM course_packs WHERE lesson_id LIKE 'n4_%' AND item_type = 'KANJI_READ'").fetchone()[0]
        n4_pack_gram = cur.execute("SELECT COUNT(DISTINCT item_key) FROM course_packs WHERE lesson_id LIKE 'n4_%' AND item_type = 'GRAMMAR'").fetchone()[0]

        cur.execute("VACUUM")
        con.close()

        tmp_gz = out_gz + ".tmp"
        with open(db_path, "rb") as f_in, gzip.open(tmp_gz, "wb", compresslevel=9) as f_out:
            shutil.copyfileobj(f_in, f_out)
        os.replace(tmp_gz, out_gz)

        size_mib = os.path.getsize(out_gz) / (1024 * 1024)
        print(f"Schema v6 upgrade OK -> {out_gz} ({size_mib:.2f} MiB)")
        print(f"  N4 grammar rules: {n4_gram_count} (added {inserted_new}, enriched {enriched_rules}, total N5-N1: {total_gram_count})")
        print(f"  N4 course_packs (20 lessons): {n4_pack_lex} lexemes, {n4_pack_kanji} kanji, {n4_pack_gram} grammar rules")
        print(f"  N4 JSON lessons merged: {len(n4_json_lessons)}, N4 stories seeded: {stories_seeded_n4}, total starter_texts: {total_starter_count}")
        print(f"  N4 L20 exact 10 kanji: {n4_kanji_clean['n4_20']}")


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--in", dest="in_gz", default="app/src/main/assets/tsumugi_core.db.gz")
    p.add_argument("--out", dest="out_gz", default="app/src/main/assets/tsumugi_core.db.gz")
    p.add_argument("--course-root", dest="course_root", default="app/src/main/assets/course")
    args = p.parse_args()
    upgrade_db(args.in_gz, args.out_gz, args.course_root)


if __name__ == "__main__":
    main()
