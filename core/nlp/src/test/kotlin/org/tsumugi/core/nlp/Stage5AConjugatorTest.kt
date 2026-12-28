package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.N5ConjugationDrillSpec
import org.tsumugi.core.model.N5CourseLesson
import org.tsumugi.core.nlp.JapaneseConjugator.DrillWord
import org.tsumugi.core.nlp.JapaneseConjugator.TargetForm
import org.tsumugi.core.nlp.JapaneseConjugator.WordClass

class Stage5AConjugatorTest {

    @Test
    fun `special keigo Godan verbs use i-stem for polite and imperative forms`() {
        val irassharu = DrillWord("いらっしゃる", "いらっしゃる", "приходить (уваж.)", "to come (hon.)", WordClass.GODAN, 4)
        val ossharu = DrillWord("おっしゃる", "おっしゃる", "говорить (уваж.)", "to say (hon.)", WordClass.GODAN, 4)
        val nasaru = DrillWord("なさる", "なさる", "делать (уваж.)", "to do (hon.)", WordClass.GODAN, 4)
        val kudasaru = DrillWord("くださる", "くださる", "давать (уваж.)", "to give (hon.)", WordClass.GODAN, 4)
        val gozaru = DrillWord("ござる", "ござる", "быть (вежл.)", "to be (pol.)", WordClass.GODAN, 4)

        assertEquals("いらっしゃいます", JapaneseConjugator.conjugate(irassharu, TargetForm.POLITE).kanjiForm)
        assertEquals("いらっしゃい", JapaneseConjugator.conjugate(irassharu, TargetForm.IMPERATIVE).kanjiForm)

        assertEquals("おっしゃいます", JapaneseConjugator.conjugate(ossharu, TargetForm.POLITE).kanjiForm)
        assertEquals("おっしゃい", JapaneseConjugator.conjugate(ossharu, TargetForm.IMPERATIVE).kanjiForm)

        assertEquals("なさいます", JapaneseConjugator.conjugate(nasaru, TargetForm.POLITE).kanjiForm)
        assertEquals("なさい", JapaneseConjugator.conjugate(nasaru, TargetForm.IMPERATIVE).kanjiForm)

        assertEquals("くださいます", JapaneseConjugator.conjugate(kudasaru, TargetForm.POLITE).kanjiForm)
        assertEquals("ください", JapaneseConjugator.conjugate(kudasaru, TargetForm.IMPERATIVE).kanjiForm)

        assertEquals("ございます", JapaneseConjugator.conjugate(gozaru, TargetForm.POLITE).kanjiForm)
        assertFalse(TargetForm.IMPERATIVE in JapaneseConjugator.availableFormsFor(gozaru))
        assertEquals("ござる", JapaneseConjugator.conjugate(gozaru, TargetForm.IMPERATIVE).kanjiForm)
    }

    @Test
    fun `compound ii adjectives conjugate via yo-stem without breaking kawaii`() {
        val kakkoii = DrillWord("かっこいい", "かっこいい", "крутой; стильный", "cool", WordClass.ADJ_I, 5)
        assertEquals("かっこいいです", JapaneseConjugator.conjugate(kakkoii, TargetForm.POLITE).kanjiForm)
        assertEquals("かっこよくない", JapaneseConjugator.conjugate(kakkoii, TargetForm.NEGATIVE).kanjiForm)
        assertEquals("かっこよかった", JapaneseConjugator.conjugate(kakkoii, TargetForm.PAST).kanjiForm)
        assertEquals("かっこよくて", JapaneseConjugator.conjugate(kakkoii, TargetForm.TE_FORM).kanjiForm)
        assertEquals("かっこよければ", JapaneseConjugator.conjugate(kakkoii, TargetForm.CONDITIONAL_BA).kanjiForm)
        assertEquals("かっこよさそう", JapaneseConjugator.conjugate(kakkoii, TargetForm.SOU_APPEARANCE).kanjiForm)

        val atamaGaIi = DrillWord("頭がいい", "あたまがいい", "умный", "smart", WordClass.ADJ_I, 4)
        assertEquals("頭がよくない", JapaneseConjugator.conjugate(atamaGaIi, TargetForm.NEGATIVE).kanjiForm)
        assertEquals("頭がよかった", JapaneseConjugator.conjugate(atamaGaIi, TargetForm.PAST).kanjiForm)
        assertEquals("あたまがよかった", JapaneseConjugator.conjugate(atamaGaIi, TargetForm.PAST).readingForm)

        val nakaGaIi = DrillWord("仲がいい", "なかがいい", "дружный", "on good terms", WordClass.ADJ_I, 4)
        assertEquals("仲がよくない", JapaneseConjugator.conjugate(nakaGaIi, TargetForm.NEGATIVE).kanjiForm)
        assertEquals("仲がよかった", JapaneseConjugator.conjugate(nakaGaIi, TargetForm.PAST).kanjiForm)

        // Guard against false-positive on かわいい (which is NOT derived from いい)
        val kawaii = DrillWord("かわいい", "かわいい", "милый", "cute", WordClass.ADJ_I, 5)
        assertEquals("かわいくない", JapaneseConjugator.conjugate(kawaii, TargetForm.NEGATIVE).kanjiForm)
        assertEquals("かわいかった", JapaneseConjugator.conjugate(kawaii, TargetForm.PAST).kanjiForm)
    }

    @Test
    fun `aru potential returns ari-eru instead of bogus areru`() {
        val aru = DrillWord("ある", "ある", "быть; иметься", "to exist", WordClass.GODAN, 5)
        val potential = JapaneseConjugator.conjugate(aru, TargetForm.POTENTIAL)
        assertNotEquals("あれる", potential.kanjiForm)
        assertNotEquals("あれる", potential.readingForm)
        assertEquals("あり得る", potential.kanjiForm)
        assertEquals("ありえる", potential.readingForm)
        assertTrue("Rule note should explain exception", potential.ruleNoteRu.contains("あり得る"))
    }

    @Test
    fun `causative-passive produces both full and contracted short forms only for non-su Godan`() {
        val kaku = DrillWord("書く", "かく", "писать", "to write", WordClass.GODAN, 5)
        val kakuCp = JapaneseConjugator.conjugateCausativePassive(kaku)
        assertEquals("書かせられる", kakuCp.fullKanji)
        assertEquals("かかせられる", kakuCp.fullReading)
        assertEquals("書かされる", kakuCp.shortKanji)
        assertEquals("かかされる", kakuCp.shortReading)

        val matsu = DrillWord("待つ", "まつ", "ждать", "to wait", WordClass.GODAN, 5)
        val matsuCp = JapaneseConjugator.conjugateCausativePassive(matsu)
        assertEquals("待たせられる", matsuCp.fullKanji)
        assertEquals("待たされる", matsuCp.shortKanji)

        val nomu = DrillWord("飲む", "のむ", "пить", "to drink", WordClass.GODAN, 5)
        assertEquals("飲まされる", JapaneseConjugator.conjugateCausativePassive(nomu).shortKanji)

        val yomu = DrillWord("読む", "よむ", "читать", "to read", WordClass.GODAN, 5)
        assertEquals("読まされる", JapaneseConjugator.conjugateCausativePassive(yomu).shortKanji)

        // す-ending Godan must NOT contract to 話さされる
        val hanasu = DrillWord("話す", "はなす", "говорить", "to speak", WordClass.GODAN, 5)
        val hanasuCp = JapaneseConjugator.conjugateCausativePassive(hanasu)
        assertEquals("話させられる", hanasuCp.fullKanji)
        assertNull(hanasuCp.shortKanji)
        assertNull(hanasuCp.shortReading)

        // Ichidan, Suru, Kuru only have the full form
        val taberu = DrillWord("食べる", "たべる", "есть", "to eat", WordClass.ICHIDAN, 5)
        val taberuCp = JapaneseConjugator.conjugateCausativePassive(taberu)
        assertEquals("食べさせられる", taberuCp.fullKanji)
        assertNull(taberuCp.shortKanji)

        val suru = DrillWord("する", "する", "делать", "to do", WordClass.SURU, 5)
        val suruCp = JapaneseConjugator.conjugateCausativePassive(suru)
        assertEquals("させられる", suruCp.fullKanji)
        assertNull(suruCp.shortKanji)

        val kuru = DrillWord("来る", "くる", "приходить", "to come", WordClass.KURU, 5)
        val kuruCp = JapaneseConjugator.conjugateCausativePassive(kuru)
        assertEquals("来させられる", kuruCp.fullKanji)
        assertEquals("こさせられる", kuruCp.fullReading)
        assertNull(kuruCp.shortKanji)
    }

    @Test
    fun `new N4 L16-L20 targets produce accurate SOU_APPEARANCE, KEIGO, and HONORIFIC_PASSIVE forms`() {
        // SOU_APPEARANCE
        val furu = DrillWord("降る", "ふる", "идти (о дожде)", "to fall", WordClass.GODAN, 5)
        assertEquals("降りそう", JapaneseConjugator.conjugate(furu, TargetForm.SOU_APPEARANCE).kanjiForm)

        val ii = DrillWord("いい", "いい", "хороший", "good", WordClass.ADJ_I, 5)
        assertEquals("よさそう", JapaneseConjugator.conjugate(ii, TargetForm.SOU_APPEARANCE).kanjiForm)

        val nai = DrillWord("ない", "ない", "нет", "not exist", WordClass.ADJ_I, 5)
        assertEquals("なさそう", JapaneseConjugator.conjugate(nai, TargetForm.SOU_APPEARANCE).kanjiForm)

        val oishii = DrillWord("おいしい", "おいしい", "вкусный", "delicious", WordClass.ADJ_I, 5)
        assertEquals("おいしそう", JapaneseConjugator.conjugate(oishii, TargetForm.SOU_APPEARANCE).kanjiForm)

        val genki = DrillWord("元気", "げんき", "бодрый", "healthy", WordClass.ADJ_NA, 5)
        assertEquals("元気そう", JapaneseConjugator.conjugate(genki, TargetForm.SOU_APPEARANCE).kanjiForm)

        // KEIGO_SONKEIGO (suppletives + regular)
        val taberu = DrillWord("食べる", "たべる", "есть", "to eat", WordClass.ICHIDAN, 5)
        val nomu = DrillWord("飲む", "のむ", "пить", "to drink", WordClass.GODAN, 5)
        val iku = DrillWord("行く", "いく", "идти", "to go", WordClass.GODAN, 5)
        val kuru = DrillWord("来る", "くる", "приходить", "to come", WordClass.KURU, 5)
        val iru = DrillWord("いる", "いる", "находиться", "to exist", WordClass.ICHIDAN, 5)
        val iu = DrillWord("言う", "いう", "говорить", "to say", WordClass.GODAN, 5)
        val miru = DrillWord("見る", "みる", "смотреть", "to see", WordClass.ICHIDAN, 5)
        val suru = DrillWord("する", "する", "делать", "to do", WordClass.SURU, 5)
        val shiru = DrillWord("知る", "しる", "знать", "to know", WordClass.GODAN, 5)
        val yomu = DrillWord("読む", "よむ", "читать", "to read", WordClass.GODAN, 5)

        assertEquals("召し上がる", JapaneseConjugator.conjugate(taberu, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("召し上がる", JapaneseConjugator.conjugate(nomu, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("いらっしゃる", JapaneseConjugator.conjugate(iku, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("いらっしゃる", JapaneseConjugator.conjugate(kuru, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("いらっしゃる", JapaneseConjugator.conjugate(iru, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("おっしゃる", JapaneseConjugator.conjugate(iu, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("ご覧になる", JapaneseConjugator.conjugate(miru, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("なさる", JapaneseConjugator.conjugate(suru, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("ご存じだ", JapaneseConjugator.conjugate(shiru, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("お読みになる", JapaneseConjugator.conjugate(yomu, TargetForm.KEIGO_SONKEIGO).kanjiForm)
        assertEquals("およみになる", JapaneseConjugator.conjugate(yomu, TargetForm.KEIGO_SONKEIGO).readingForm)

        // KEIGO_KENJOUGO (suppletives + regular)
        val okuru = DrillWord("送る", "おくる", "отправлять", "to send", WordClass.GODAN, 4)
        val morau = DrillWord("もらう", "もらう", "получать", "to receive", WordClass.GODAN, 5)
        val kiku = DrillWord("聞く", "きく", "спрашивать", "to ask", WordClass.GODAN, 5)
        val houmon = DrillWord("訪問する", "ほうもんする", "посещать", "to visit", WordClass.SURU, 4)
        val au = DrillWord("会う", "あう", "встречаться", "to meet", WordClass.GODAN, 5)

        assertEquals("参る", JapaneseConjugator.conjugate(iku, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("参る", JapaneseConjugator.conjugate(kuru, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("おる", JapaneseConjugator.conjugate(iru, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("いただく", JapaneseConjugator.conjugate(taberu, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("いただく", JapaneseConjugator.conjugate(nomu, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("いただく", JapaneseConjugator.conjugate(morau, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("申す", JapaneseConjugator.conjugate(iu, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("拝見する", JapaneseConjugator.conjugate(miru, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("いたす", JapaneseConjugator.conjugate(suru, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("伺う", JapaneseConjugator.conjugate(kiku, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("伺う", JapaneseConjugator.conjugate(houmon, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("お目にかかる", JapaneseConjugator.conjugate(au, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("お送りする", JapaneseConjugator.conjugate(okuru, TargetForm.KEIGO_KENJOUGO).kanjiForm)
        assertEquals("おおくりする", JapaneseConjugator.conjugate(okuru, TargetForm.KEIGO_KENJOUGO).readingForm)

        // HONORIFIC_PASSIVE
        val honKuru = JapaneseConjugator.conjugate(kuru, TargetForm.HONORIFIC_PASSIVE)
        assertEquals("来られる", honKuru.kanjiForm)
        assertEquals("こられる", honKuru.readingForm)
        assertTrue(honKuru.ruleNoteRu.contains("来られる"))

        val honYomu = JapaneseConjugator.conjugate(yomu, TargetForm.HONORIFIC_PASSIVE)
        assertEquals("読まれる", honYomu.kanjiForm)
        assertEquals("よまれる", honYomu.readingForm)
    }

    @Test
    fun `LessonDrillBuilder preserves 6 specs, shuffles deterministically, and wires new N4 forms cleanly`() {
        val specs = listOf(
            N5ConjugationDrillSpec("書く", "かく", "писать", "GODAN", "CAUSATIVE_PASSIVE"),
            N5ConjugationDrillSpec("いい", "いい", "хороший", "ADJ_I", "SOU_APPEARANCE"),
            N5ConjugationDrillSpec("食べる", "たべる", "есть", "ICHIDAN", "KEIGO_SONKEIGO"),
            N5ConjugationDrillSpec("行く", "いく", "идти", "GODAN", "KEIGO_KENJOUGO"),
            N5ConjugationDrillSpec("送る", "おくる", "отправлять", "GODAN", "KEIGO_KENJOUGO"),
            N5ConjugationDrillSpec("来る", "くる", "приходить", "KURU", "HONORIFIC_PASSIVE"),
        )
        val lesson = N5CourseLesson(
            id = "n4_stage5a_test",
            number = 19,
            moduleId = "n4_m4",
            moduleNumber = 4,
            jlpt = 4,
            titleRu = "Кэйго и суффикс 〜そう",
            titleJp = "敬語・〜そう",
            subtitleRu = "Проверка 6 спеков и перемешивания",
            conjugationDrillSpecs = specs,
        )

        val run1 = LessonDrillBuilder.buildForN5Lesson(lesson, emptyList())
        val run2 = LessonDrillBuilder.buildForN5Lesson(lesson, emptyList())

        // All 6 specs preserved (previously capped at 4)
        assertEquals("Expected all 6 conjugation drill specs preserved", 6, run1.size)
        // Deterministic shuffling across invocations
        assertEquals(run1, run2)

        val expectedAnswers = listOf("書かせられる", "よさそう", "召し上がる", "参る", "お送りする", "来られる")
        run1.forEachIndexed { idx, ex ->
            assertTrue("Expected >= 3 options for ${ex.id}", ex.options.size >= 3)
            assertEquals("Duplicate options detected in ${ex.id}: ${ex.options}", ex.options.size, ex.options.toSet().size)
            assertTrue("correctIndex out of bounds in ${ex.id}", ex.correctIndex in ex.options.indices)
            assertEquals("options[correctIndex] mismatch for ${ex.id}", expectedAnswers[idx], ex.options[ex.correctIndex])
        }

        // Verify correctIndex is shuffled (not always stuck at 0 across 6 different IDs)
        assertFalse(
            "Expected shuffled correctIndex values across 6 exercises, got all 0s",
            run1.all { it.correctIndex == 0 },
        )

        // Verify non-す Godan CAUSATIVE_PASSIVE accepts both full & short forms and notes contracted form
        val kakuDrill = run1[0]
        assertTrue("Expected 書かせられる accepted", "書かせられる" in kakuDrill.acceptedFillAnswers)
        assertTrue("Expected 書かされる accepted", "書かされる" in kakuDrill.acceptedFillAnswers)
        assertTrue("Expected かかされる accepted", "かかされる" in kakuDrill.acceptedFillAnswers)
        assertTrue(
            "Expected contracted short-form note in explanationRu: ${kakuDrill.explanationRu}",
            kakuDrill.explanationRu.contains("(разг. краткая: 書かされる)"),
        )
    }
}
