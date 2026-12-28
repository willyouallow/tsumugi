"""
Tsumugi v2.0 Original CC0 Curriculum Catalog:
  - 10 graded beginner/intermediate CC0 dialogues & stories (N5-N3)
  - 14 verified public-domain Aozora Bunko classics (live Shift-JIS HTML -> clean UTF-8)
  - 24 structured Guided Path learning units (Kana -> N5 -> N4 -> N3 -> N2/N1)
  - Curated bilingual (RU + EN) kanji mnemonics for core foundation kanji
"""

from __future__ import annotations

from typing import Dict, List, Tuple

# (id, title_jp, title_en, title_ru, author_jp, author_en, level_hint, license, content)
GRADED_STORIES: List[Tuple[str, str, str, str, str, str, str, str, str]] = [
    (
        "graded_n5_intro",
        "はじめまして・カフェでの会話",
        "Nice to Meet You — Cafe Dialogue",
        "Приятно познакомиться — Диалог в кафе",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N5",
        "CC0 1.0",
        (
            "「こんにちは。はじめまして。私はアレックスです。」\n"
            "「はじめまして。田中です。アレックスさんはどこから来ましたか。」\n"
            "「私はモスクワから来ました。今、東京の大学で日本語を勉強しています。」\n\n"
            "「そうですか！日本語がとても上手ですね。」\n"
            "「いいえ、まだまだです。毎日少しずつ新しい言葉を覚えています。」\n"
            "「お茶かコーヒーを飲みますか。ここは抹茶ケーキもおいしいですよ。」\n"
            "「じゃあ、温かいお茶とケーキをお願いします。ありがとうございます！」"
        ),
    ),
    (
        "graded_n5_station",
        "駅への道・切符を買う",
        "Way to the Station — Buying a Ticket",
        "Дорога до станции и покупка билета",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N5",
        "CC0 1.0",
        (
            "「すみません、新宿駅はどこですか。」\n"
            "「この道をまっすぐ行って、二つ目の角を右に曲がってください。すぐ見えますよ。」\n"
            "「歩いて何分ぐらいかかりますか。」\n"
            "「だいたい五分ぐらいです。」\n\n"
            "駅に着きました。切符売り場で切符を買います。\n"
            "「東京駅まで一枚ください。いくらですか。」\n"
            "「二百十円です。三番線から九時十五分の電車が出ます。」\n"
            "「分かりました。どうもありがとうございます！」"
        ),
    ),
    (
        "graded_n5_shopping",
        "本屋とコンビニで買い物",
        "Shopping at a Bookshop & Convenience Store",
        "Покупки в книжном и комбини",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N5",
        "CC0 1.0",
        (
            "土曜日、私は友達と一緒に街へ買い物に行きました。\n\n"
            "まず大きな本屋に入りました。そこには小説や漫画や辞書がたくさんありました。"
            "私はやさしい日本語の本を一冊と、きれいなノートを二冊買いました。\n\n"
            "それからコンビニで冷たいお茶とおにぎりを買いました。"
            "「袋はいりますか。」と店員さんが聞きました。「いいえ、大丈夫です」と答えました。\n\n"
            "帰る前に、公園のベンチでおにぎりを食べました。風が涼しくて、とても楽しい一日でした。"
        ),
    ),
    (
        "graded_n5_seasons",
        "日本の四つの季節",
        "The Four Seasons of Japan",
        "Четыре времени года в Японии",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N5",
        "CC0 1.0",
        (
            "日本には春、夏、秋、冬の四つの季節があります。\n\n"
            "春は暖かくて、きれいな桜が咲きます。家族や友達と公園でお花見をします。\n"
            "夏は暑いですが、海へ泳ぎに行ったり、夜に花火を見たりすることができます。\n\n"
            "秋になると涼しくなります。山の木が赤や黄色に変わって、とても美しいです。"
            "秋は読書や散歩に一番いい季節だと思います。\n"
            "冬は寒いですが、北の町では白い雪がたくさん降ります。温かい温泉に入るのも最高です。"
        ),
    ),
    (
        "graded_n4_kyoto",
        "京都への一人旅",
        "A Solo Trip to Kyoto",
        "Одиночное путешествие в Киото",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N4",
        "CC0 1.0",
        (
            "去年の秋、初めて一人で京都へ旅行することにした。"
            "新幹線に乗ると、窓から遠くの富士山がはっきり見えて感動した。\n\n"
            "京都に着いてから、古いお寺や静かな庭園をたくさん歩いた。"
            "道に迷ってしまったとき、近くの店の人が親切に地図を見ながら教えてくれた。\n\n"
            "夕方は鴨川のそばの小さな店に入り、温かい抹茶と和菓子を注文した。"
            "もしもう一度行けるなら、次は春の桜の季節に訪れてみたいと思う。"
        ),
    ),
    (
        "graded_n4_hobby",
        "毎日十分の習慣",
        "The Ten-Minute Daily Habit",
        "Привычка заниматься по 10 минут в день",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N4",
        "CC0 1.0",
        (
            "語学を始めたばかりの頃、私は毎日二時間勉強しようとした。"
            "しかし忙しい日が続くと、だんだん疲れてしまって三日でやめてしまった。\n\n"
            "そこで考え方を変えて、「どんなに忙しくても毎日十分だけ読む」ことにした。"
            "電車を待っている間や、寝る前の短い時間を使うようにしたのだ。\n\n"
            "不思議なことに、十分だけと決めると気持ちが軽くなり、気づけば三十分も読んでいることが増えた。"
            "半年経つ頃には、以前よりずっと自然に日本語が頭に入るようになっていた。"
        ),
    ),
    (
        "graded_n4_cooking",
        "初めて作ったカレーライス",
        "The First Curry Rice I Ever Cooked",
        "Мой первый домашний карри-рис",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N4",
        "CC0 1.0",
        (
            "日曜日の午後、外は雨だったので家で日本のカレーを作ってみることにした。\n\n"
            "スーパーで玉ねぎ、人参、じゃがいも、そしてカレールーを買ってきた。"
            "レシピのとおりに野菜を切って、鍋でゆっくり炒めるといい香りが部屋中に広がった。\n\n"
            "少し水を入れすぎてしまったかもしれないと思ったが、弱火でじっくり煮込むとちょうどよい濃さになった。"
            "炊きたての白いご飯にかけて食べると、思った以上においしくて自分でも驚いた。"
        ),
    ),
    (
        "graded_n3_library_rain",
        "図書館の窓辺と古い地図",
        "The Library Window and an Old Map",
        "Окно библиотеки и старая карта",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N3",
        "CC0 1.0",
        (
            "大学図書館の三階にある郷土資料室は、ほとんど誰も訪れない静かな空間だ。"
            "梅雨の午後、雨音を聞きながら棚の奥を眺めていると、百年前の街の地図を見つけた。\n\n"
            "現在の駅前に比べると、当時は一面に田んぼと小川が広がっていたらしい。"
            "地図の隅には、小さな橋の名前や古い茶屋の印が丁寧に書き込まれていた。\n\n"
            "街の姿は時代とともに変わっていく一方で、地名だけは今も変わらず残り続けている。"
            "普段何気なく歩いている道にも、数え切れないほどの歴史が重なっていることに改めて気づかされた。"
        ),
    ),
    (
        "graded_n3_craftsman",
        "路地裏の時計修理屋",
        "The Watch Repair Shop in the Back Alley",
        "Часовая мастерская в тихом переулке",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N3",
        "CC0 1.0",
        (
            "商店街の路地裏に、もう五十年も続いている小さな時計屋がある。"
            "祖父から譲り受けた古い機械式時計が動かなくなってしまったため、思い切って扉を開けた。\n\n"
            "店の奥でルーペを目に当てていた店主は、時計を耳元に近づけると穏やかに頷いた。"
            "「油が乾いているだけですね。部品はどれも丈夫ですから、掃除をすればまた動き出しますよ。」\n\n"
            "新しいものに買い替えるのは簡単だが、手入れをしながら長く使い続けることには特別な愛着が生まれる。"
            "一週間後、規則正しい音を刻み始めた時計を手にしたとき、胸の奥がじんわり温かくなった。"
        ),
    ),
    (
        "graded_n3_stargazing",
        "山の駅とペルセウス座流星群",
        "The Mountain Station and the Perseid Meteors",
        "Горная станция и метеорный поток Персеид",
        "紡ぎ編集部",
        "Tsumugi Guided Course",
        "N3",
        "CC0 1.0",
        (
            "八月の半ば、都会の明かりを離れて高原の小さな無人駅へ出かけた。"
            "天気予報によると今夜は雲が少なく、流星群を見るのに絶好の条件らしい。\n\n"
            "日が暮れるにつれて気温はぐっと下がり、虫の声だけが暗闇に響き始めた。"
            "ベンチに仰向けになって空を見上げると、街では決して見えない無数の星がまるで降ってくるかのように輝いていた。\n\n"
            "やがて東の空を一筋の青い光がすっと横切った。願い事をする間もない一瞬の出来事だったが、"
            "その静かな光景は今でも心の奥に鮮やかに焼き付いている。"
        ),
    ),
]

# (id, url, title_jp, title_en, title_ru, author_jp, author_en, level_hint)
AOZORA_CLASSICS: List[Tuple[str, str, str, str, str, str, str, str]] = [
    ("aozora_tebukuro", "https://www.aozora.gr.jp/cards/000121/files/637_13341.html",
     "手袋を買いに", "Buying Mittens", "За рукавичками", "新美南吉", "Niimi Nankichi", "N4"),
    ("aozora_gongitsune", "https://www.aozora.gr.jp/cards/000121/files/628_14895.html",
     "ごん狐", "Gon, the Little Fox", "Лисёнок Гон", "新美南吉", "Niimi Nankichi", "N3"),
    ("aozora_kumo_no_ito", "https://www.aozora.gr.jp/cards/000879/files/92_14545.html",
     "蜘蛛の糸", "The Spider's Thread", "Паутинка", "芥川龍之介", "Akutagawa Ryunosuke", "N3"),
    ("aozora_mikan", "https://www.aozora.gr.jp/cards/000879/files/43016_16836.html",
     "蜜柑", "Tangerines", "Мандарины", "芥川龍之介", "Akutagawa Ryunosuke", "N3"),
    ("aozora_chumon", "https://www.aozora.gr.jp/cards/000081/files/43754_17659.html",
     "注文の多い料理店", "The Restaurant of Many Orders", "Ресторан, где много заказов", "宮沢賢治", "Miyazawa Kenji", "N3"),
    ("aozora_yodaka", "https://www.aozora.gr.jp/cards/000081/files/473_42318.html",
     "よだかの星", "The Nighthawk Star", "Звезда козодоя", "宮沢賢治", "Miyazawa Kenji", "N3"),
    ("aozora_yamanashi", "https://www.aozora.gr.jp/cards/000081/files/46605_31178.html",
     "やまなし", "Wild Pear", "Дикая груша", "宮沢賢治", "Miyazawa Kenji", "N3"),
    ("aozora_toshishun", "https://www.aozora.gr.jp/cards/000879/files/43015_17432.html",
     "杜子春", "Tu Tze-Chun", "Тосисюн", "芥川龍之介", "Akutagawa Ryunosuke", "N2"),
    ("aozora_gauche", "https://www.aozora.gr.jp/cards/000081/files/470_15407.html",
     "セロ弾きのゴーシュ", "Gauche the Cellist", "Виолончелист Гош", "宮沢賢治", "Miyazawa Kenji", "N2"),
    ("aozora_hashire_melos", "https://www.aozora.gr.jp/cards/000035/files/1567_14913.html",
     "走れメロス", "Run, Melos!", "Беги, Мелос!", "太宰治", "Dazai Osamu", "N2"),
    ("aozora_hana", "https://www.aozora.gr.jp/cards/000879/files/42_15228.html",
     "鼻", "The Nose", "Нос", "芥川龍之介", "Akutagawa Ryunosuke", "N2"),
    ("aozora_rashomon", "https://www.aozora.gr.jp/cards/000879/files/127_15260.html",
     "羅生門", "Rashomon", "Ворота Расёмон", "芥川龍之介", "Akutagawa Ryunosuke", "N1"),
    ("aozora_lemon", "https://www.aozora.gr.jp/cards/000074/files/424_19826.html",
     "檸檬", "Lemon", "Лимон", "梶井基次郎", "Kajii Motojiro", "N1"),
    ("aozora_yume_juya", "https://www.aozora.gr.jp/cards/000148/files/799_14972.html",
     "夢十夜", "Ten Nights of Dreams", "Десять ночей снов", "夏目漱石", "Natsume Soseki", "N1"),
]

# 24 Structured Guided Path Units (Day-1 Hiragana -> N1 Literature)
# (id, order_index, stage, jlpt, title_jp, title_en, title_ru, summary_en, summary_ru,
#  target_kana, target_kanji, target_words, target_grammar, story_id)
GUIDED_PATH_UNITS: List[Tuple[str, int, str, int, str, str, str, str, str, str, str, str, str, str]] = [
    ("unit_01_hiragana_1", 1, "KANA", 5, "ひらがな① あ〜と", "Hiragana I (あ–と)", "Хирагана I (あ–と)",
     "Master the first 20 Hiragana vowels and K/S/T rows with KanjiVG stroke animation.",
     "Освой первые 20 знаков хираганы (гласные + ряды К, С, Т) с анимацией порядка черт.",
     "あいうえおかきくけこさしすせそたちつてと", "", "あい,あさ,いけ,うみ,えき,かお,くち,すし,て,とけい", "", "graded_n5_intro"),
    ("unit_02_hiragana_2", 2, "KANA", 5, "ひらがな② な〜ん", "Hiragana II (な–ん)", "Хирагана II (な–ん)",
     "Complete all 46 basic Hiragana characters and read your first real phrases.",
     "Заверши все 46 базовых знаков хираганы и начни читать первые настоящие фразы.",
     "なにぬねのはひふへほまみむめもやゆよらりるれろわをん", "", "ねこ,はな,ほん,みみ,やま,ゆき,よる,さくら,わたし,にほん", "", "graded_n5_intro"),
    ("unit_03_katakana_1", 3, "KANA", 5, "カタカナ① ア〜ト", "Katakana I (ア–ト)", "Катакана I (ア–ト)",
     "Learn angular Katakana for loanwords, menus, and manga sound effects.",
     "Выучи катакану для заимствований, меню, вывесок и звукоподражаний в манге.",
     "アイウエオカキクケコサシスセソタチツテト", "", "アイス,カメラ,コーヒー,カフェ,テスト,タクシー,ケーキ", "", "graded_n5_intro"),
    ("unit_04_katakana_2", 4, "KANA", 5, "カタカナ② ナ〜ン", "Katakana II (ナ–ン)", "Катакана II (ナ–ン)",
     "Finish the full Katakana syllabary and break free from Romaji forever.",
     "Заверши всю азбуку катаканы и полностью освободись от ромадзи.",
     "ナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲン", "", "ノート,パン,ホテル,マンガ,ラーメン,アニメ,スマホ,コンビニ", "", "graded_n5_shopping"),
    ("unit_05_n5_identity", 5, "N5", 5, "N5① 自己紹介と基本助詞", "N5 I: Introductions & Core Particles", "N5 I: Знакомство и базовые частицы",
     "Build your first sentences with です/だ, は, が, の, か, ね, よ.",
     "Построй первые живые фразы со связкой です и частицами は, が, の, か, ね, よ.",
     "", "私日本人口山川木", "私,日本,日本語,学生,先生,名前,友達,今日,元気,人", "n5_desu_da,n5_wa_topic,n5_ga_subject,n5_no_possessive,n5_ka_question,n5_ne_yo", "graded_n5_intro"),
    ("unit_06_n5_time_space", 6, "N5", 5, "N5② 時間・場所・移動", "N5 II: Time, Places & Movement", "N5 II: Время, место и движение",
     "Navigate cities, tell time, and master に, で, へ, から〜まで.",
     "Ориентируйся в городе, называй время и освой に, で, へ, から〜まで.",
     "", "一二三四五六七八九十時分駅", "朝,昼,夜,時間,駅,公園,家,行く,来る,帰る,ある,いる", "n5_ni_location_time,n5_de_location_means,n5_he_direction,n5_kara_made,n5_aru_iru", "graded_n5_station"),
    ("unit_07_n5_daily_verbs", 7, "N5", 5, "N5③ 毎日の動詞と形容詞", "N5 III: Daily Verbs & Adjectives", "N5 III: Глаголы и прилагательные дня",
     "Describe actions, likes/dislikes, shopping, and seasons naturally.",
     "Описывай повседневные дела, вкусы, покупки и времена года.",
     "", "食飲見聞読書話買大小新高安", "食べる,飲む,見る,聞く,読む,書く,話す,買う,大きい,小さい,新しい,古い,好き", "n5_wo_object,n5_ga_suki_kirai,n5_ga_hoshii,n5_masu_mashou,n5_te_connect", "graded_n5_shopping"),
    ("unit_08_n5_te_form", 8, "N5", 5, "N5④ て形の魔法", "N5 IV: Mastering the て-Form", "N5 IV: Магия て-формы",
     "Unlock ongoing actions (〜ている), polite requests, permission, and sequences.",
     "Открой длительное время (〜ている), просьбы, разрешения, запреты и цепочки действий.",
     "", "休立入出歩走待持開閉", "起きる,寝る,待つ,持つ,開ける,閉める,歩く,座る,写真,散歩", "n5_te_iru,n5_te_kudasai,n5_te_mo_ii,n5_te_wa_ikenai,n5_te_kara", "starter_n5_morning"),
    ("unit_09_n5_desire_must", 9, "N5", 5, "N5⑤ 希望・義務・理由", "N5 V: Desires, Obligation & Reasons", "N5 V: Желания, долг и причины",
     "Express what you want (〜たい), must do (〜なければならない), and why (〜から/ので).",
     "Говори о желаниях (〜たい), обязанностях (〜なければならない) и причинах (〜から/ので).",
     "", "思知考勉強化言話電雨雪花", "勉強,天気,雨,雪,花,春,夏,秋,冬,猫,水,思う,知る", "n5_tai,n5_nakereba_naranai,n5_kara_node,n5_to_omou,n5_ndesu_explanation", "graded_n5_seasons"),
    ("unit_10_n5_compare_exp", 10, "N5", 5, "N5⑥ 比較・経験・予定", "N5 VI: Comparisons, Experience & Plans", "N5 VI: Сравнения, опыт и планы",
     "Talk about past experiences (〜たことがある), plans (〜つもり), and advice (〜ほうがいい).",
     "Рассказывай об опыте (〜たことがある), планах (〜つもり) и давай советы (〜ほうがいい).",
     "", "前後上下中右左内外北南東西", "旅行,映画,音楽,料理,辞書,電車,部屋,前,後,一番,予定", "n5_koto_ga_aru,n5_hou_ga_ii,n5_yori_no_hou,n5_tsumori,n5_mae_ni,n5_ato_de", "starter_n5_morning"),
    ("unit_11_n4_potential", 11, "N4", 4, "N4① 可能・変化・習慣", "N4 I: Ability, Change & Habits", "N4 I: Способность, перемены и привычки",
     "Say what you can do, how things change (〜ようになる), and personal habits.",
     "Освой потенциальную форму, плавные перемены (〜ようになる) и формирование привычек.",
     "", "習試経験使作働始終続変", "練習,習慣,可能,作る,使う,働く,始める,終わる,続ける,変わる,覚える", "n4_potential,n4_you_ni_naru,n4_you_ni_suru,n4_koto_ni_suru,n4_yasui_hajimeru_owaru", "graded_n4_hobby"),
    ("unit_12_n4_conditionals", 12, "N4", 4, "N4② 条件文の使い分け", "N4 II: Conditionals (と・ば・たら・なら)", "N4 II: Все 4 условные формы",
     "Master all four Japanese conditionals and contrast with 〜のに.",
     "Разберись раз и навсегда в разнице между と, ば, たら, なら и уступкой 〜のに.",
     "", "届迷決選注答質問題意味", "条件,選ぶ,決める,迷う,質問,答え,意味,地図,景色,親切", "n4_tara_conditional,n4_ba_conditional,n4_nara_conditional,n4_to_conditional,n4_noni", "graded_n4_kyoto"),
    ("unit_13_n4_te_aux", 13, "N4", 4, "N4③ て形補助動詞マスター", "N4 III: Nuanced て-Auxiliaries", "N4 III: Оттенки вспомогательных て-глаголов",
     "Sound truly native with 〜てみる, 〜ておく, 〜てしまう, 〜てある, 〜ていく/くる.",
     "Зазвучи естественно с 〜てみる (попробовать), 〜ておく (заранее), 〜てしまう и 〜ていく/くる.",
     "", "置残忘落拾払洗切焼煮", "準備,料理,野菜,香り,驚く,忘れる,落とす,残る,片付ける", "n4_te_miru,n4_te_oku,n4_te_shimau,n4_te_aru,n4_te_iku_kuru", "graded_n4_cooking"),
    ("unit_14_n4_appearance", 14, "N4", 4, "N4④ 推量・伝聞・比喩", "N4 IV: Conjecture, Hearsay & Simile", "N4 IV: Догадки, слухи и сравнения",
     "Distinguish 〜そうだ (looks/heard), 〜ようだ/みたい, 〜らしい, and 〜はず.",
     "Отличай 〜そうだ (вид/слухи), 〜ようだ, 〜らしい и логический вывод 〜はず.",
     "", "雲空光音風星月太陽森", "小説,喫茶店,新聞,紅茶,夕方,光,窓,静か,引き込む", "n4_sou_da_appearance,n4_sou_da_hearsay,n4_you_da_mitai,n4_rashii,n4_hazu", "starter_n4_cafe"),
    ("unit_15_n4_voice", 15, "N4", 4, "N4⑤ 受身・使役・授受", "N4 V: Passive, Causative & Giving", "N4 V: Пассив, каузатив и дарение",
     "Understand Japanese perspective: passive, causative, and あげる/くれる/もらう.",
     "Пойми японскую перспективу: страдательный, побудительный залоги и あげる/くれる/もらう.",
     "", "送贈届手伝助褒叱頼謝", "手伝う,助ける,送る,頼む,謝る,褒める,招待,親切,感謝", "n4_passive,n4_causative,n4_causative_passive,n4_te_ageru_kureru_morau,n4_te_morau_itadaku", "aozora_tebukuro"),
    ("unit_16_n4_keigo", 16, "N4", 4, "N4⑥ 敬語と丁寧な依頼", "N4 VI: Politeness & Keigo Essentials", "N4 VI: Основы Кэйго и вежливости",
     "Decode shop, workplace, and anime honorifics (お〜になる / お〜する / いらっしゃる).",
     "Понимай вежливую речь в магазинах, офисах и аниме (Сонкэйго и Кэндзёго).",
     "", "拝礼敬客様店員席案内", "お客様,店員,案内,確認,連絡,失礼,拝見,召し上がる", "n4_o_v_ni_naru,n4_o_v_suru,n4_special_keigo,n4_te_itadakemasen_ka,n4_saseru_te_kureru", "aozora_tebukuro"),
    ("unit_17_n3_perspective", 17, "N3", 3, "N3① 視点・対比・理由", "N3 I: Perspective, Contrast & Cause", "N3 I: Точка зрения, контраст и причины",
     "Bridge into authentic native reading with にとって, に対して, おかげ/せい, わけだ.",
     "Перейди к настоящим текстам с にとって, に対して, おかげ/せい и わけだ.",
     "", "対比関係原因結果理由歴史", "歴史,資料,地図,時代,変化,風景,静寂,記憶,不思議", "n3_ni_totte,n3_ni_taishite,n3_okage_sei,n3_wake_da,n3_wake_de_wa_nai", "graded_n3_library_rain"),
    ("unit_18_n3_nuance", 18, "N3", 3, "N3② 進行・程度・傾向", "N3 II: Tendencies, Degree & Aspect", "N3 II: Тенденции, степень и оттенки",
     "Read expressive prose with 〜ば〜ほど, 〜がち, 〜ぎみ, 〜かけ, 〜切る, 〜続ける.",
     "Читай живую прозу с 〜ば〜ほど, 〜がち, 〜かけ, 〜切る и 〜続ける.",
     "", "傾向程度習慣継続工夫愛着", "修理,時計,職人,愛着,規則,響く,刻む,丁寧,丈夫", "n3_ba_hodo,n3_gachi,n3_kake,n3_kire_nai,n3_tsuzukeru", "graded_n3_craftsman"),
    ("unit_19_n3_immersion", 19, "N3", 3, "N3③ 物語の表現と時制", "N3 III: Storytelling & Timing", "N3 III: Выразительность рассказов",
     "Master vivid storytelling patterns: 〜たとたん, 〜たびに, 〜かのように, 〜ずに.",
     "Освой приёмы рассказчика: 〜たとたん, 〜たびに, 〜かのように и книжное 〜ずに.",
     "", "物語栞夜景星流輝鮮焼", "物語,栞,最終電車,流星,高原,夜気,微笑む,焼き付く", "n3_ta_totan,n3_tabi_ni,n3_ka_no_you_ni,n3_zu_ni,n3_koto_naku", "starter_n3_night_train"),
    ("unit_20_n3_aozora", 20, "N3", 3, "N3④ 初めての青空文庫", "N3 IV: First Aozora Bunko Classics", "N3 IV: Первая классика Aozora Bunko",
     "Read Akutagawa's 'The Spider's Thread' and Niimi Nankichi's 'Gon the Little Fox'!",
     "Прочитай в оригинале «Паутинку» Акутагавы и «Лисёнка Гона» Ниими Нанкити!",
     "", "蜘蛛糸極楽地獄狐森谷光", "蜘蛛,糸,極楽,地獄,蓮,池,静か,登る,見上げる,沈む", "n3_hodo,n3_to_shite,n3_toshitemo,n3_beki_da,n3_sae_even", "aozora_kumo_no_ito"),
    ("unit_21_n2_written", 21, "N2", 2, "N2① 新聞・評論の文法", "N2 I: Articles, Essays & Formal Prose", "N2 I: Газеты, эссе и деловой стиль",
     "Command formal structures: において, に伴って, にしたがって, を通して, にもかかわらず.",
     "Свободно читай статьи и эссе: において, に伴って, を通して, にもかかわらず.",
     "", "発展課題価値観点議論主張", "古本屋,講義,背表紙,気配,思考,語学,表現,馴染む", "n2_ni_oite,n2_ni_tomonatte,n2_ni_shitagatte,n2_wo_tooshite,n2_ni_mo_kakawarazu", "starter_n2_bookstore"),
    ("unit_22_n2_emotion", 22, "N2", 2, "N2② 心理・決意・葛藤", "N2 II: Emotion, Resolve & Drama", "N2 II: Психология, решимость и драма",
     "Decode literary drama in Dazai's 'Run, Melos!': 〜ざるを得ない, 〜わけにはいかない, 〜かねない.",
     "Прочитай «Беги, Мелос!» Дадзая Осаму с конструкциями долга, сомнений и накала чувств.",
     "", "誓信疑激怒友情走命審", "激怒,信実,親友,約束,誓う,走る,命,太陽,沈む,許す", "n2_zaru_wo_enai,n2_wake_ni_wa_ikanai,n2_ijou_wa,n2_kane_nai,n2_mono_no", "aozora_hashire_melos"),
    ("unit_23_n1_craft", 23, "N1", 1, "N1① 随筆と高度な表現", "N1 I: High Literature & Subtlety", "N1 I: Высокая проза и тонкие оттенки",
     "Appreciate nuance and elegance: 〜ながらも, 〜に足る, 〜てやまない, 〜にほかならない.",
     "Прочувствуй изящество высокого стиля: 〜ながらも, 〜に足る, 〜てやまない, 〜にほかならない.",
     "", "漉繊凛謐宿紡伝統匠", "和紙,工房,湧き水,繊維,波紋,静謐,伝統,紡ぐ,宿す", "n1_nagara_mo,n1_ni_tariru,n1_te_yamanai,n1_ni_hoka_naranai,n1_tsutsu_aru", "starter_n1_washi"),
    ("unit_24_n1_masters", 24, "N1", 1, "N1② 近代文学の傑作へ", "N1 II: Masters of Modern Japanese Literature", "N1 II: Шедевры японской классики",
     "Step into Akutagawa's 'Rashomon', Kajii's 'Lemon', and Soseki's 'Ten Nights of Dreams'.",
     "Погрузись в «Ворота Расёмон» Акутагавы, «Лимон» Кадзии и «Десять ночей снов» Сосэки.",
     "", "羅門夢夜幽玄檸檬絢爛", "下人,羅生門,夕暮れ,夢,百年,待つ,檸檬,色彩,憂鬱", "n1_ga_gotoku,n1_yue_ni,n1_be_ku,n1_sura,n1_ni_taeru", "aozora_rashomon"),
]

# Curated bilingual mnemonics for top N5/N4 foundation kanji & radicals
# literal -> (mnemonic_en, mnemonic_ru)
KANJI_MNEMONICS: Dict[str, Tuple[str, str]] = {
    "一": ("One single horizontal brushstroke — the number ONE.", "Одна горизонтальная черта кистью — единица."),
    "二": ("Two stacked horizontal strokes — TWO.", "Две горизонтальные черты друг над другом — двойка."),
    "三": ("Three parallel strokes: heaven, humanity, and earth — THREE.", "Три параллельные черты: небо, человек и земля — тройка."),
    "四": ("A square mouth with two legs tucked inside — FOUR corners.", "Четыре угла квадрата с двумя ногами внутри — четвёрка."),
    "五": ("Crossed lines forming five angles — FIVE.", "Пересечение пяти линий и углов — пятёрка."),
    "六": ("A roof lid resting over two sturdy legs — SIX.", "Крышка на двух широко расставленных ногах — шестёрка."),
    "七": ("An upside-down '7' sliced neatly across — SEVEN.", "Перевёрнутая семёрка, перечёркнутая чертой — семь."),
    "八": ("Two strokes splitting apart outward — EIGHT.", "Две расходящиеся черты, как раскрытый веер — восемь."),
    "九": ("A bent arm flexing with full nine-tenths power — NINE.", "Согнутая рука в движении — девятка."),
    "十": ("A neat plus cross where ten fingers meet — TEN.", "Крест, где сходятся десять пальцев — десятка."),
    "日": ("Originally a round sun with a sunspot in the center, squared by brushes — SUN / DAY.", "Круглое солнце с точкой в центре, ставшее прямоугольником под кистью — СОЛНЦЕ / ДЕНЬ."),
    "月": ("A glowing crescent moon cradling two clouds inside — MOON / MONTH.", "Полумесяц с двумя облачками внутри — ЛУНА / МЕСЯЦ."),
    "火": ("A crackling campfire throwing sparks to both sides — FIRE.", "Костёр с языками пламени и искрами по бокам — ОГОНЬ."),
    "水": ("A central flowing stream splashing droplets left and right — WATER.", "Поток реки по центру и брызги по сторонам — ВОДА."),
    "木": ("A tree trunk with branches spread wide and roots anchored deep — TREE / WOOD.", "Ствол дерева с раскинутыми ветвями и корнями — ДЕРЕВО."),
    "金": ("A roof sheltering nuggets of metal sparkling in the earth — GOLD / MONEY.", "Крыша над землёй, в которой блестят крупицы металла — ЗОЛОТО / ДЕНЬГИ."),
    "土": ("A cross sprout pushing straight up out of the flat ground — EARTH / SOIL.", "Росток, пробивающийся из ровной линии земли — ЗЕМЛЯ / ПОЧВА."),
    "山": ("Three unmistakable mountain peaks rising into the sky — MOUNTAIN.", "Три горные вершины, уходящие в небо — ГОРА."),
    "川": ("Three parallel streams carving through a valley — RIVER.", "Три параллельных течения реки — РЕКА."),
    "田": ("An aerial view of a divided rice paddy field — RICE FIELD.", "Вид сверху на рисовое поле, разделённое на четыре участка — ПОЛЕ."),
    "人": ("Two legs striding forward in profile — PERSON.", "Две шагающие ноги в профиль — ЧЕЛОВЕК."),
    "口": ("A wide-open square mouth — MOUTH / ENTRANCE.", "Широко открытый рот — РОТ / ВХОД."),
    "目": ("An eye rotated vertically with pupil lines inside — EYE.", "Глаз, повёрнутый вертикально — ГЛАЗ."),
    "耳": ("The silhouette of a human ear — EAR.", "Контур человеческого уха — УХО."),
    "手": ("Outstretched fingers across a palm — HAND.", "Ладонь с растопыренными пальцами — РУКА."),
    "足": ("A kneecap (口) perched above a stepping foot — FOOT / LEG.", "Колено (口) над шагающей стопой — НОГА."),
    "心": ("A stylized beating heart with three pulses around it — HEART / MIND.", "Стилизованное сердце с тремя каплями-импульсами — СЕРДЦЕ / ДУША."),
    "力": ("A flexed arm muscle ready to work — POWER / STRENGTH.", "Напряжённый мускул руки — СИЛА."),
    "女": ("A graceful kneeling figure — WOMAN.", "Изящный силуэт сидящей женщины — ЖЕНЩИНА."),
    "子": ("A small child wrapped in a blanket with outstretched arms — CHILD.", "Ребёнок в пелёнках с раскинутыми ручками — РЕБЁНОК."),
    "男": ("Strength (力) working in the rice field (田) — MAN.", "Сила (力), трудящаяся в поле (田) — МУЖЧИНА."),
    "好": ("A woman (女) holding her child (子) — FOND / LIKE.", "Женщина (女) с ребёнком (子) — ЛЮБИТЬ / НРАВИТЬСЯ."),
    "休": ("A person (亻) leaning against a tree (木) to catch breath — REST.", "Человек (亻), прислонившийся к дереву (木) — ОТДЫХАТЬ."),
    "本": ("A tree (木) with a mark pointing right at its root — ROOT / BOOK / ORIGIN.", "Дерево (木) с чертой у самого корня — КОРЕНЬ / КНИГА / ОСНОВА."),
    "林": ("Two trees (木 + 木) standing side by side — GROVE / WOODS.", "Два дерева (木 + 木) рядом — РОЩА."),
    "森": ("Three trees (木×3) forming a deep canopy — FOREST.", "Три дерева (木×3) — ГУСТОЙ ЛЕС."),
    "明": ("Sun (日) and Moon (月) shining together — BRIGHT / CLEAR.", "Солнце (日) и Луна (月) сияют вместе — СВЕТЛЫЙ / ЯСНЫЙ."),
    "時": ("The Sun (日) passing above a Temple (寺) bell — TIME / HOUR.", "Солнце (日) над храмом (寺), отбивающим часы — ВРЕМЯ / ЧАС."),
    "見": ("An Eye (目) walking on two legs (儿) to look around — SEE / LOOK.", "Глаз (目) на ножках (儿), идущий посмотреть — ВИДЕТЬ / СМОТРЕТЬ."),
    "聞": ("An Ear (耳) listening at a Gate (門) — HEAR / LISTEN / ASK.", "Ухо (耳), прислушивающееся у ворот (門) — СЛУШАТЬ / СПРАШИВАТЬ."),
    "言": ("Sound waves rising upward from a Mouth (口) — WORD / SAY.", "Звуковые волны, выходящие изо рта (口) — СЛОВО / ГОВОРИТЬ."),
    "語": ("Words (言) spoken by five (五) mouths (口) — LANGUAGE.", "Слова (言), которыми общаются пять (五) ртов (口) — ЯЗЫК / РЕЧЬ."),
    "読": ("Words (言) being sold (売) like books to read — READ.", "Слова (言), продаваемые (売) в книгах — ЧИТАТЬ."),
    "書": ("A brush hand (肀) writing carefully onto a sunlit page (日) — WRITE.", "Кисть в руке пишет на светлом листе (日) — ПИСАТЬ."),
    "話": ("Words (言) flowing effortlessly off the tongue (舌) — SPEAK / STORY.", "Слова (言), слетающие с языка (舌) — ГОВОРИТЬ / РАССКАЗ."),
    "学": ("A child (子) studying diligently under a school roof (冖) — STUDY / LEARN.", "Ребёнок (子) под крышей школы (冖) — УЧИТЬСЯ / НАУКА."),
    "生": ("A fresh green sprout growing from soil — LIFE / BIRTH / RAW.", "Свежий росток, тянущийся из земли — ЖИЗНЬ / РОЖДЕНИЕ."),
    "先": ("Legs striding ahead of the sprout — AHEAD / PREVIOUS / TEACHER.", "Ноги, шагающие впереди всех — ПРЕЖНИЙ / ВПЕРЕДИ."),
    "大": ("A person (人) stretching both arms wide — BIG / LARGE.", "Человек (人), широко раскинувший руки — БОЛЬШОЙ."),
    "小": ("A tiny object sliced neatly into small pieces — SMALL.", "Маленькая капля, разделённая на крохи — МАЛЕНЬКИЙ."),
    "中": ("A vertical pole piercing dead-center through a target — MIDDLE / INSIDE.", "Стрела, пробивающая мишень точно по центру — ЦЕНТР / ВНУТРИ."),
    "上": ("A marker pointing cleanly ABOVE the baseline — UP / ABOVE.", "Указатель, направленный ВВЕРХ над линией — ВЕРХ / НАД."),
    "下": ("A marker hanging cleanly BELOW the baseline — DOWN / BELOW.", "Указатель, направленный ВНИЗ под линией — НИЗ / ПОД."),
    "雨": ("Cloud sky roof with four raindrops falling inside — RAIN.", "Туча с четырьмя каплями дождя внутри — ДОЖДЬ."),
    "雪": ("Rain (雨) that you can sweep away with a broom (ヨ) — SNOW.", "Дождь (雨), который можно смести метлой (ヨ) — СНЕГ."),
    "電": ("Rain clouds (雨) crackling with a lightning tail — ELECTRICITY.", "Дождевые тучи (雨) с хвостом молнии — ЭЛЕКТРИЧЕСТВО."),
    "車": ("A bird's-eye view of a two-wheeled cart and axle — CAR / WHEEL.", "Вид сверху на повозку с осью и колёсами — КОЛЕСО / МАШИНА."),
    "駅": ("A horse (馬) resting at a relay post (尺) — STATION.", "Лошадь (馬) на почтовой станции (尺) — СТАНЦИЯ."),
    "花": ("Grass/plants (艹) transforming (化) into blossoms — FLOWER.", "Растение (艹), преображающееся (化) в бутон — ЦВЕТОК."),
    "茶": ("Plants (艹) under a roof (人) above a tree (木) — TEA.", "Листья (艹) под навесом с дерева (木) — ЧАЙ."),
    "食": ("A roof over a good (良) steaming bowl of food — EAT / FOOD.", "Крышка над хорошей (良) миской еды — ЕСТЬ / ЕДА."),
    "飲": ("Food radical (飠) paired with an open yawning mouth (欠) — DRINK.", "Ключ еды (飠) и человек с открытым ртом (欠) — ПИТЬ."),
    "買": ("An eye/net (罒) eyeing a shell coin (貝) — BUY.", "Глаз-сеть (罒), высматривающий раковину-монету (貝) — ПОКУПАТЬ."),
    "安": ("A woman (女) peaceful and safe under her own roof (宀) — PEACEFUL / CHEAP.", "Женщина (女) под крышей дома (宀) — СПОКОЙНЫЙ / ДЕШЁВЫЙ."),
    "家": ("A cozy roof (宀) sheltering a household pig (豕) — HOUSE / HOME.", "Крыша (宀) над домашним очагом и хозяйством (豕) — ДОМ / СЕМЬЯ."),
    "室": ("A roof (宀) where you arrive (至) indoors — ROOM.", "Крыша (宀), под которую приходишь (至) — КОМНАТА."),
    "空": ("A hole/cave (穴) carved by craft (工) opening to the SKY / EMPTY.", "Пространство (穴), открытое ввысь — НЕБО / ПУСТОЙ."),
    "天": ("What stretches above a big (大) person — HEAVEN / SKY.", "То, что простирается над большим (大) человеком — НЕБО / НЕБЕСА."),
    "気": ("Rising steam drifting from a pot of rice — SPIRIT / AIR / MOOD.", "Пар, поднимающийся от риса — ДУХ / ВОЗДУХ / НАСТРОЕНИЕ."),
    "思": ("A rice field (田) resting directly on the Heart (心) — THINK.", "Поле (田) мыслей, лежащее на сердце (心) — ДУМАТЬ."),
    "知": ("An arrow (矢) hitting the mark straight from the mouth (口) — KNOW.", "Стрела (矢), точно вылетающая изо рта (口) — ЗНАТЬ."),
    "行": ("A crossroads intersection you walk across — GO.", "Перекрёсток дорог, по которому идёшь — ИДТИ / ЕХАТЬ."),
    "来": ("A stalk of ripe grain arriving with the harvest — COME.", "Колос спелого зерна, приносящий урожай — ПРИХОДИТЬ."),
    "帰": ("Sweeping with a broom (ヨ) under a banner to return HOME.", "Возвращение к родному порогу — ВОЗВРАЩАТЬСЯ ДОМОЙ."),
    "出": ("Two mountains stacked as a sprout pushes OUT — EXIT / GO OUT.", "Две горы, сквозь которые пробивается росток — ВЫХОДИТЬ."),
    "入": ("Two lines leaning together like a tent doorway — ENTER.", "Вход в шатёр — ВХОДИТЬ."),
    "道": ("A head/neck (首) moving down a winding road (⻌) — WAY / ROAD.", "Голова (首), идущая по извилистой дороге (⻌) — ПУТЬ / ДОРОГА."),
    "近": ("An axe (斤) just a short road (⻌) away — NEAR.", "Близкая дорога (⻌) в пару шагов — БЛИЗКИЙ."),
    "遠": ("A long winding road (⻌) stretching beyond robes and soil — FAR.", "Длинная дорога (⻌) за дальние земли — ДАЛЁКИЙ."),
    "新": ("Standing (立) by a tree (木) with an axe (斤) to cut fresh wood — NEW.", "Стоять (立) у дерева (木) с топором (斤) за свежей древесиной — НОВЫЙ."),
    "古": ("Ten (十) generations passed by word of mouth (口) — OLD.", "Десять (十) поколений устной (口) памяти — СТАРЫЙ."),
    "高": ("A tall two-story pagoda tower — HIGH / TALL / EXPENSIVE.", "Высокая двухъярусная башня-пагода — ВЫСОКИЙ / ДОРОГОЙ."),
    "長": ("Flowing long hair pinned neatly — LONG / LEADER.", "Длинные развевающиеся волосы — ДЛИННЫЙ / СТАРШИЙ."),
    "白": ("A single beam of sunlight shining over the sun (日) — WHITE.", "Луч света над солнцем (日) — БЕЛЫЙ."),
    "黒": ("Soot rising from four flames (灬) under earth (里) — BLACK.", "Сажа над четырьмя языками пламени (灬) — ЧЁРНЫЙ."),
    "赤": ("Earth (土) glowing red-hot above embers — RED.", "Земля (土), раскалённая докрасна над огнём — КРАСНЫЙ."),
    "青": ("Fresh green life (生) gleaming under the moon (月) — BLUE / GREEN.", "Молодая зелень (生) под ясной луной (月) — СИНИЙ / ГОЛУБОЙ."),
    "春": ("Three sprouts pushing upward beneath the warm Sun (日) — SPRING.", "Три ростка, тянущиеся из-под земли к тёплому солнцу (日) — ВЕСНА."),
    "秋": ("Golden grain (禾) glowing like fire (火) — AUTUMN.", "Колосья (禾), пылающие огнём (火) — ОСЕНЬ."),
    "冬": ("Walking feet pausing over two drops of ice (冫) — WINTER.", "Остановка шагов над двумя каплями льда (冫) — ЗИМА."),
    "朝": ("Ten suns and ten moons changing shift at dawn — MORNING.", "Смена луны (月) и солнца (日) на рассвете — УТРО."),
    "夜": ("A person under a lid gazing at the evening moon (夕) — NIGHT.", "Человек под кровом, глядящий на вечернюю луну (夕) — НОЧЬ."),
    "友": ("Two right hands clasping together — FRIEND.", "Две руки, пожимающие друг друга — ДРУГ."),
    "猫": ("An animal (犭) prowling softly among grass seedlings (苗) — CAT.", "Зверь (犭), крадущийся среди травы и поля (苗) — КОШКА."),
    "犬": ("A big (大) creature with a wagging tail dot — DOG.", "Большой (大) пёс с точкой-хвостиком — СОБАКА."),
    "鳥": ("A feathered bird perched on four little toes (灬) — BIRD.", "Птица с клювом, крылом и лапками (灬) — ПТИЦА."),
    "魚": ("A scaly fish head, paddy-shaped body (田), and tail fin (灬) — FISH.", "Рыба с головой, чешуёй (田) и хвостом (灬) — РЫБА."),
    "紡": ("Fine silk thread (糸) spun cleanly in every direction (方) — SPIN / WEAVE (Tsumugi!).", "Шёлковая нить (糸), сплетаемая во всех направлениях (方) — ПРЯСТЬ / ЦУМУГИ!"),
}
