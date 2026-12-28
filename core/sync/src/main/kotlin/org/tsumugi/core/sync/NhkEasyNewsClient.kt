package org.tsumugi.core.sync

import org.tsumugi.core.model.MediaItem
import org.tsumugi.core.model.MediaKind
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bundled offline Easy-Japanese news articles (N4–N3, NHK Easy style).
 * Zero network activity: NHK retired the public unauthenticated `news-list.json` endpoint
 * behind NHK ONE, so live Japanese web pages are read via the built-in WebImmersion browser
 * while these 6 articles stay permanently available offline.
 */
@Singleton
class NhkEasyNewsClient @Inject constructor() {

    /** 6 rich offline Easy-Japanese news articles (N4–N3) always available without network. */
    fun builtInOfflineNews(): List<MediaItem> = listOf(
        MediaItem(
            id = "news_offline_sakura",
            kind = MediaKind.NEWS,
            titleJp = "東京で桜が満開になりました",
            titleRu = "В Токио сакура достигла полного цветения",
            titleEn = "Cherry blossoms reach full bloom in Tokyo",
            author = "やさしいニュース · Tsumugi",
            levelHint = "N4",
            content = "今年の春は暖かい日が続いたため、東京の桜は例年より四日早く満開になりました。\n\n上野公園や目黒川の近くには、朝から大勢の家族や観光客が集まり、写真を撮ったりお弁当を食べたりして春を楽しんでいます。\n\n気象庁によると、今週末は晴れて風が弱いので、お花見をするのにちょうどいい天気になりそうです。ただし、夜は少し冷えるため、暖かい上着を持って出かけるように呼びかけています。",
            createdAtMs = System.currentTimeMillis() - 60_000L,
        ),
        MediaItem(
            id = "news_offline_shinkansen",
            kind = MediaKind.NEWS,
            titleJp = "新しい新幹線が環境にやさしい技術を導入",
            titleRu = "Новый синкансэн внедряет экологичные технологии",
            titleEn = "New Shinkansen introduces eco-friendly technology",
            author = "やさしいニュース · Tsumugi",
            levelHint = "N3",
            content = "日本の鉄道会社は、電気の使用量をこれまでより約二割減らすことができる新しい新幹線の車両を発表しました。\n\n車両の重さを軽くするために特別なアルミニウムを使い、ブレーキをかけたときに生まれる電気を再利用する仕組みも改善されました。\n\nまた、地震が起きたときにこれまでより短い距離で安全に止まる装置も備えています。この車両は来年の秋から営業運転を始める予定です。",
            createdAtMs = System.currentTimeMillis() - 120_000L,
        ),
        MediaItem(
            id = "news_offline_library",
            kind = MediaKind.NEWS,
            titleJp = "子どもたちが本を読む時間が増えています",
            titleRu = "Дети стали проводить больше времени за чтением книг",
            titleEn = "Children are spending more time reading books",
            author = "やさしいニュース · Tsumugi",
            levelHint = "N4",
            content = "全国の小学校で行われた調査によると、一か月に読む本の数が去年より増えたことがわかりました。\n\n学校では朝の十分間を使って、生徒と先生が一緒に静かに読書をする活動が広がっています。紙の本だけでなく、タブレットで電子書籍を読む子どもも多くなりました。\n\n図書館の職員は「自分の好きなテーマの本を見つけることで、読むことが楽しくなる」と話しています。",
            createdAtMs = System.currentTimeMillis() - 180_000L,
        ),
        MediaItem(
            id = "news_offline_konbini",
            kind = MediaKind.NEWS,
            titleJp = "コンビニで食品ロスを減らす新しい取り組み",
            titleRu = "Новая инициатива комбини по сокращению пищевых отходов",
            titleEn = "New convenience store initiative reduces food waste",
            author = "やさしいニュース · Tsumugi",
            levelHint = "N3",
            content = "大手のコンビニエンスストアは、賞味期限が近いおにぎりやパンを安く販売する新しいシステムを全国の店に広げています。\n\nスマートフォンのアプリを使うと、近くの店で割引になっている商品をすぐに見つけることができます。客にとっては食費を節約でき、店にとっても捨てる食べ物を減らせるという利点があります。\n\n導入した店では、食品ロスが以前の半分近くまで減ったということです。",
            createdAtMs = System.currentTimeMillis() - 240_000L,
        ),
        MediaItem(
            id = "news_offline_robot",
            kind = MediaKind.NEWS,
            titleJp = "病院で薬を運ぶロボットが活躍しています",
            titleRu = "В больницах активно работают роботы-курьеры лекарств",
            titleEn = "Medicine-delivery robots active in hospitals",
            author = "やさしいニュース · Tsumugi",
            levelHint = "N4",
            content = "大阪の大きな病院では、看護師の仕事を助けるために、自動で動く小型ロボットが毎日廊下を走っています。\n\nこのロボットは自分でエレベーターに乗り、決まった病室まで薬や検査の道具を安全に届けることができます。人や壁が前にあると、センサーが反応してゆっくり止まります。\n\n看護師たちは「重い荷物を運ぶ時間が減ったので、患者さんと話す時間が増えて助かっている」と喜んでいます。",
            createdAtMs = System.currentTimeMillis() - 300_000L,
        ),
        MediaItem(
            id = "news_offline_onsen",
            kind = MediaKind.NEWS,
            titleJp = "温泉の熱を使って野菜を育てる農園",
            titleRu = "Ферма выращивает овощи на тепле горячих источников",
            titleEn = "Farm grows vegetables using hot spring geothermal heat",
            author = "やさしいニュース · Tsumugi",
            levelHint = "N3",
            content = "冬の寒さが厳しい東北地方の町で、温泉の豊かな熱を利用したビニールハウスが注目を集めています。\n\n地下から湧き出る温かいお湯をパイプに通すことで、雪が降る真冬でもハウスの中を二十度以上に保つことができます。石油などの燃料をほとんど使わないため、地球にもやさしい方法です。\n\nここで育てられた甘いトマトやイチゴは地元の市場でとても人気があり、町の新しい名物になっています。",
            createdAtMs = System.currentTimeMillis() - 360_000L,
        ),
    )
}
