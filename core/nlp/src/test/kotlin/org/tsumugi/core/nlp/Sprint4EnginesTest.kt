package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.KanjiEntry
import kotlin.random.Random

class Sprint4EnginesTest {

    @Test
    fun `transitivity catalog resolves both sides, homographs, and POS tags`() {
        assertTrue("Catalog should have at least 100 curated pairs", TransitivityPairsCatalog.pairs.size >= 100)
        assertEquals(
            "Transitivity catalog must not contain duplicate kanji pairs",
            TransitivityPairsCatalog.pairs.size,
            TransitivityPairsCatalog.pairs.distinctBy { it.intransitiveKanji to it.transitiveKanji }.size,
        )
        assertEquals("透かす", TransitivityPairsCatalog.findMatch("透ける", "すける")?.partnerKanji)
        assertEquals("通す", TransitivityPairsCatalog.findMatch("通る", "とおる")?.partnerKanji)

        val aku = TransitivityPairsCatalog.findMatch("開く", "あく")
        assertNotNull(aku)
        assertFalse(aku!!.isTransitive)
        assertEquals("開ける", aku.partnerKanji)

        val akeru = TransitivityPairsCatalog.findMatch("開ける", "あける")
        assertNotNull(akeru)
        assertTrue(akeru!!.isTransitive)
        assertEquals("開く", akeru.partnerKanji)

        // Homographs 治る vs 直る stay distinct
        val naoruHeal = TransitivityPairsCatalog.findMatch("治る", "なおる")
        val naoruFix = TransitivityPairsCatalog.findMatch("直る", "なおる")
        assertEquals("治す", naoruHeal?.partnerKanji)
        assertEquals("直す", naoruFix?.partnerKanji)

        // JMdict POS fallback detection
        assertEquals(
            TransitivityPairsCatalog.PosTransitivity.INTRANSITIVE,
            TransitivityPairsCatalog.detectPosTransitivity("Godan verb with 'ru' ending, intransitive verb"),
        )
        assertEquals(
            TransitivityPairsCatalog.PosTransitivity.TRANSITIVE,
            TransitivityPairsCatalog.detectPosTransitivity("Ichidan verb, transitive verb"),
        )
        assertEquals(
            TransitivityPairsCatalog.PosTransitivity.BOTH,
            TransitivityPairsCatalog.detectPosTransitivity("v5r, vi, vt"),
        )
        assertEquals(
            TransitivityPairsCatalog.PosTransitivity.NONE,
            TransitivityPairsCatalog.detectPosTransitivity("noun (common)"),
        )
    }

    @Test
    fun `keisei engine groups shared phonetic kanji and ignores purely semantic radicals`() {
        val sei = KanjiEntry("青", 8, 1, 5, 500, listOf("セイ", "ショウ"), listOf("あお"), "blue", "синий", listOf("青"))
        val hare = KanjiEntry("晴", 12, 2, 4, 800, listOf("セイ"), listOf("は.れる"), "clear", "ясный", listOf("日", "青"))
        val kiyoi = KanjiEntry("清", 11, 4, 3, 900, listOf("セイ"), listOf("きよ.い"), "pure", "чистый", listOf("氵", "青"))
        val shizuka = KanjiEntry("静", 14, 4, 4, 700, listOf("セイ", "ジョウ"), listOf("しず.か"), "quiet", "тихий", listOf("青", "争"))
        val unrelatedWater = KanjiEntry("海", 9, 2, 4, 300, listOf("カイ"), listOf("うみ"), "sea", "море", listOf("氵", "毎"))

        val components = KeiseiPhoneticEngine.candidatePhoneticComponents(hare)
        assertTrue("青 should be selected as phonetic component", "青" in components)
        assertFalse("Semantic radical 日 must be excluded", "日" in components)

        val family = KeiseiPhoneticEngine.buildBestFamily(
            target = hare,
            candidatesByComponent = mapOf(
                "青" to listOf(sei, hare, kiyoi, shizuka),
                "氵" to listOf(kiyoi, unrelatedWater),
            ),
        )
        assertNotNull(family)
        assertEquals("青", family!!.component)
        assertEquals("セイ", family.sharedOnyomi)
        assertTrue(family.members.map { it.literal }.containsAll(listOf("青", "清", "静")))
        assertFalse("Target itself must not repeat in members", "晴" in family.members.map { it.literal })
    }

    @Test
    fun `number audio blitz formats rendaku times, irregular dates, and man chunking`() {
        assertEquals("いっぷん", NumberAudioBlitzEngine.minuteToKana(1))
        assertEquals("さんぷん", NumberAudioBlitzEngine.minuteToKana(3))
        assertEquals("ろっぷん", NumberAudioBlitzEngine.minuteToKana(6))
        assertEquals("はっぷん", NumberAudioBlitzEngine.minuteToKana(8))
        assertEquals("じゅっぷん", NumberAudioBlitzEngine.minuteToKana(10))
        assertEquals("さんまんよんせんはっぴゃく", NumberAudioBlitzEngine.bigNumberToKana(34_800))
        assertEquals("3|4800 → 3万 4800", NumberAudioBlitzEngine.formatManBreakdown(34_800))
        assertNull(NumberAudioBlitzEngine.formatManBreakdown(9_999))

        val rng = Random(42)
        val price = NumberAudioBlitzEngine.generatePrice(rng)
        assertTrue(price.readingKana.endsWith("えん"))
        assertTrue(NumberAudioBlitzEngine.isAnswerCorrect(price, price.expectedDigits))
        assertFalse(NumberAudioBlitzEngine.isAnswerCorrect(price, "99999999"))

        val timeQ = NumberAudioBlitzEngine.BlitzQuestion(
            category = NumberAudioBlitzEngine.Category.TIMES,
            expectedDigits = "405",
            displayAnswer = "4:05",
            readingKana = "よじごふん",
            displayKanji = "4時5分",
            manBreakdown = null,
            promptHintRu = "",
        )
        assertTrue(NumberAudioBlitzEngine.isAnswerCorrect(timeQ, "405"))
        assertTrue(NumberAudioBlitzEngine.isAnswerCorrect(timeQ, "0405"))
        assertFalse(NumberAudioBlitzEngine.isAnswerCorrect(timeQ, "450"))
    }

    @Test
    fun `conjugator infers clean word class from JMdict POS and skips nouns`() {
        assertEquals(
            JapaneseConjugator.WordClass.ICHIDAN,
            JapaneseConjugator.inferWordClass("食べる", "たべる", "Ichidan verb, transitive verb"),
        )
        assertEquals(
            JapaneseConjugator.WordClass.GODAN,
            JapaneseConjugator.inferWordClass("書く", "かく", "v5k, vt"),
        )
        assertEquals(
            JapaneseConjugator.WordClass.ADJ_I,
            JapaneseConjugator.inferWordClass("寒い", "さむい", "adjective (keiyoushi), adj-i"),
        )
        assertNull(
            JapaneseConjugator.inferWordClass("学校", "がっこう", "noun (common) (futsuumeishi)"),
        )
        val table = JapaneseConjugator.buildCompactTable("食べる", "たべる", "v1, vt")
        assertEquals(6, table.size)
        assertEquals("食べます", table.first { it.first == JapaneseConjugator.TargetForm.POLITE }.second.kanjiForm)
        assertEquals("食べて", table.first { it.first == JapaneseConjugator.TargetForm.TE_FORM }.second.kanjiForm)
    }

    @Test
    fun `v6_2_1 conjugator fixes keiyoushi, keiyodoshi, kirei, vs-s, compound iku, tou, and yoi`() {
        // Real JMdict POS labels from tsumugi_core.db.gz
        assertEquals(
            JapaneseConjugator.WordClass.ADJ_I,
            JapaneseConjugator.inferWordClass("大きい", "おおきい", "adjective (keiyoushi)"),
        )
        assertEquals(
            JapaneseConjugator.WordClass.ADJ_NA,
            JapaneseConjugator.inferWordClass("好き", "すき", "adjectival nouns or quasi-adjectives (keiyodoshi),noun (common) (futsuumeishi)"),
        )
        // Must NOT match "i-adjective" inside "quasi-adjectives"!
        assertEquals(
            JapaneseConjugator.WordClass.ADJ_NA,
            JapaneseConjugator.inferWordClass("きれい", "きれい", "adjectival nouns or quasi-adjectives (keiyodoshi)"),
        )
        assertEquals(
            JapaneseConjugator.WordClass.ADJ_NA,
            JapaneseConjugator.inferWordClass("嫌い", "きらい", "adjectival nouns or quasi-adjectives (keiyodoshi),noun (common) (futsuumeishi)"),
        )
        val kireiTable = JapaneseConjugator.buildCompactTable("きれい", "きれい", "adjectival nouns or quasi-adjectives (keiyodoshi)")
        assertEquals("きれいじゃない", kireiTable.first { it.first == JapaneseConjugator.TargetForm.NEGATIVE }.second.kanjiForm)

        // Single-kanji vs-s potential (愛する -> 愛せる, NOT 愛できる)
        val aisuru = JapaneseConjugator.DrillWord("愛する", "あいする", "любить", "love", JapaneseConjugator.WordClass.SURU, 3)
        assertEquals("愛せる", JapaneseConjugator.conjugate(aisuru, JapaneseConjugator.TargetForm.POTENTIAL).kanjiForm)

        // Compound 行く (持っていく -> 持っていった)
        val motteiku = JapaneseConjugator.DrillWord("持っていく", "もっていく", "уносить", "take", JapaneseConjugator.WordClass.GODAN, 5)
        assertEquals("持っていった", JapaneseConjugator.conjugate(motteiku, JapaneseConjugator.TargetForm.PAST).kanjiForm)

        // v5u-s 問う -> 問うた
        val tou = JapaneseConjugator.DrillWord("問う", "とう", "спрашивать", "ask", JapaneseConjugator.WordClass.GODAN, 4)
        assertEquals("問うた", JapaneseConjugator.conjugate(tou, JapaneseConjugator.TargetForm.PAST).kanjiForm)

        // Hiragana よい -> よさそう (while 強い stays 強そう)
        val yoi = JapaneseConjugator.DrillWord("よい", "よい", "хороший", "good", JapaneseConjugator.WordClass.ADJ_I, 5)
        assertEquals("よさそう", JapaneseConjugator.conjugate(yoi, JapaneseConjugator.TargetForm.SOU_APPEARANCE).kanjiForm)
        val tsuyoi = JapaneseConjugator.DrillWord("強い", "つよい", "сильный", "strong", JapaneseConjugator.WordClass.ADJ_I, 4)
        assertEquals("強そう", JapaneseConjugator.conjugate(tsuyoi, JapaneseConjugator.TargetForm.SOU_APPEARANCE).kanjiForm)

        // Keigo suppletive & drill filtering
        val neru = JapaneseConjugator.DrillWord("寝る", "ねる", "спать", "sleep", JapaneseConjugator.WordClass.ICHIDAN, 5)
        assertEquals("お休みになる", JapaneseConjugator.conjugate(neru, JapaneseConjugator.TargetForm.KEIGO_SONKEIGO).kanjiForm)
        val benkyou = JapaneseConjugator.DrillWord("勉強する", "べんきょうする", "учиться", "study", JapaneseConjugator.WordClass.SURU, 5)
        assertFalse(JapaneseConjugator.TargetForm.KEIGO_KENJOUGO in JapaneseConjugator.availableFormsFor(benkyou))
    }

    @Test
    fun `v6_2_1 keisei unlocks real phonetics like 寺 and 方 and blocks false families like 乗 to 千`() {
        val tera = KanjiEntry("寺", 6, 2, 4, 800, listOf("ジ"), listOf("てら"), "temple", "храм", listOf("土", "寸"))
        val toki = KanjiEntry("時", 10, 2, 5, 16, listOf("ジ"), listOf("とき"), "time", "время", listOf("日", "寺"))
        val motsu = KanjiEntry("持", 9, 3, 4, 120, listOf("ジ"), listOf("も.つ"), "hold", "держать", listOf("扌", "寺"))
        val samurai = KanjiEntry("侍", 8, 8, 1, 1400, listOf("ジ"), listOf("さむらい"), "samurai", "самурай", listOf("亻", "寺"))

        val teraFamily = KeiseiPhoneticEngine.buildBestFamily(
            target = toki,
            candidatesByComponent = mapOf("寺" to listOf(tera, toki, motsu, samurai)),
        )
        assertNotNull("1-mora real phonetic 寺 (ジ) should form a valid family", teraFamily)
        assertEquals("寺", teraFamily!!.component)
        assertEquals("ジ", teraFamily.sharedOnyomi)

        // False family check: 千 (セン) does NOT share ジョウ with 乗/剰/剰
        val sen = KanjiEntry("千", 3, 1, 5, 195, listOf("セン"), listOf("ち"), "thousand", "тысяча", listOf("千"))
        val noru = KanjiEntry("乗", 9, 3, 4, 300, listOf("ジョウ"), listOf("の.る"), "ride", "садиться", listOf("千", "木"))
        val fakeA = KanjiEntry("剰", 11, 8, 1, 1800, listOf("ジョウ"), emptyList(), "surplus", "излишек", listOf("千", "刂"))
        val fakeB = KanjiEntry("城", 9, 6, 2, 600, listOf("ジョウ"), listOf("しろ"), "castle", "замок", listOf("土", "千"))
        val falseFamily = KeiseiPhoneticEngine.buildBestFamily(
            target = noru,
            candidatesByComponent = mapOf("千" to listOf(sen, noru, fakeA, fakeB)),
        )
        assertNull("Component 千 (セン) must NOT form a ジョウ family", falseFamily)
    }

    @Test
    fun `v6_2_1 transitivity homographs and counter edge cases`() {
        // Explicit mismatched reading must NOT fall back to unrelated homograph
        assertNull(TransitivityPairsCatalog.findMatch("止める", "やめる"))
        assertNull(TransitivityPairsCatalog.findMatch("開く", "ひらく"))
        assertNotNull(TransitivityPairsCatalog.findMatch("止める", "とめる"))
        assertEquals("散らす", TransitivityPairsCatalog.findMatch("散る", "ちる")?.partnerKanji)

        // Counters & big numbers
        assertEquals("いっせんまん", JapaneseCountersEngine.numberToKana(10_000_000))
        assertEquals("いっせんまん", NumberAudioBlitzEngine.bigNumberToKana(10_000_000))
        assertEquals("さんじゅっさい", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.SAI, 30).readingHiragana)
        assertEquals("ろくじゅっぷん", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.FUN, 60).readingHiragana)
        assertEquals("じゅうしちにち", JapaneseCountersEngine.formatCounter(JapaneseCountersEngine.CounterType.NICHI, 17).readingHiragana)
    }
}
