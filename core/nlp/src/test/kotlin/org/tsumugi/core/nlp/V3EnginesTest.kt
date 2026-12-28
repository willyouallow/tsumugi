package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class V3EnginesTest {

    @Test
    fun liveRomajiImeConvertsCompletedSyllablesAndPreservesTrailingConsonants() {
        assertEquals("たべr", KanaUtils.romajiToHiraganaLive("taber"))
        assertEquals("たべる", KanaUtils.romajiToHiraganaLive("taberu"))
        assertEquals("かんじ", KanaUtils.romajiToHiraganaLive("kanji"))
        assertEquals("きって", KanaUtils.romajiToHiraganaLive("kitte"))
        assertEquals("にほん", KanaUtils.normalizeKanaAnswer("nihon"))
    }

    @Test
    fun shiritoriEngineEnforcesMoraChainsSmallKanaLongVowelsAndEndingN() {
        assertEquals('ご', ShiritoriEngine.tailKanaChar("りんご"))
        assertEquals('や', ShiritoriEngine.tailKanaChar("かいしゃ")) // small ゃ -> や
        assertEquals('い', ShiritoriEngine.tailKanaChar("コーヒー")) // ー after ヒ -> い
        assertTrue(ShiritoriEngine.endsWithN("みかん"))

        val ok = ShiritoriEngine.validateMove("ごりら", 'ご', setOf("りんご"))
        assertTrue(ok is ShiritoriEngine.MoveVerdict.Accepted)
        assertEquals('ら', (ok as ShiritoriEngine.MoveVerdict.Accepted).nextRequiredStart)

        val lost = ShiritoriEngine.validateMove("らーめん", 'ら', setOf("りんご", "ごりら"))
        assertTrue(lost is ShiritoriEngine.MoveVerdict.LostOnN)

        val dup = ShiritoriEngine.validateMove("りんご", 'り', setOf("りんご"))
        assertTrue(dup is ShiritoriEngine.MoveVerdict.Duplicate)
    }

    @Test
    fun crosswordGeneratorBuildsValidIntersectingHiraganaGrid() {
        val seeds = listOf(
            CrosswordGenerator.WordSeed("食べる", "たべる", "есть", "to eat"),
            CrosswordGenerator.WordSeed("るす", "るす", "отсутствие", "absence"),
            CrosswordGenerator.WordSeed("べんきょう", "べんきょう", "учёба", "study"),
            CrosswordGenerator.WordSeed("きょう", "きょう", "сегодня", "today"),
            CrosswordGenerator.WordSeed("うみ", "うみ", "море", "sea"),
            CrosswordGenerator.WordSeed("みず", "みず", "вода", "water"),
            CrosswordGenerator.WordSeed("たまご", "たまご", "яйцо", "egg"),
            CrosswordGenerator.WordSeed("ごみ", "ごみ", "мусор", "trash"),
        )
        val puzzle = CrosswordGenerator.generate(seeds, maxWords = 5, rng = Random(42))
        assertNotNull(puzzle)
        puzzle!!
        assertTrue(puzzle.cluesAcross.size + puzzle.cluesDown.size >= 3)
        assertTrue(puzzle.tileBank.isNotEmpty())
        // Verify every placed word matches the solution grid cell-by-cell
        for (word in puzzle.cluesAcross + puzzle.cluesDown) {
            for (i in word.reading.indices) {
                val r = if (word.direction == CrosswordGenerator.Direction.DOWN) word.row + i else word.row
                val c = if (word.direction == CrosswordGenerator.Direction.ACROSS) word.col + i else word.col
                assertEquals(word.reading[i], puzzle.solutionGrid[r][c])
            }
        }
    }

    @Test
    fun grammarFillBlankDetectsExactAnswersAndPedagogicalTraps() {
        val q = GrammarComparisonCatalog.fillBlankDrills.first { it.id == "fb_6" } // ように vs ために
        val exact = GrammarComparisonCatalog.evaluateFillAnswer("youni", q)
        assertTrue(exact.isCorrect)

        val trap = GrammarComparisonCatalog.evaluateFillAnswer("tameni", q)
        assertFalse(trap.isCorrect)
        assertTrue(trap.feedbackRu.contains("ように"))

        assertTrue(GrammarComparisonCatalog.comparisons.size >= 20)
        assertTrue(GrammarComparisonCatalog.findComparisonsForGrammar("〜ために").isNotEmpty())
        assertTrue(TextbookScheduleCatalog.presets.size >= 6)
    }

    @Test
    fun lessonCurriculumCatalogHas24ValidStructuredLessons() {
        val chapters = LessonCurriculumCatalog.chapters
        val lessons = LessonCurriculumCatalog.allLessons

        assertEquals(6, chapters.size)
        assertEquals(24, lessons.size)
        assertEquals((1..24).toList(), lessons.map { it.number })
        assertEquals(24, lessons.map { it.id }.distinct().size)

        val chapterIds = chapters.map { it.id }.toSet()
        for (lesson in lessons) {
            assertTrue("Unknown chapter ${lesson.chapterId} in ${lesson.id}", lesson.chapterId in chapterIds)
            assertTrue("Empty title in ${lesson.id}", lesson.titleRu.isNotBlank() && lesson.titleJp.isNotBlank())
            assertTrue("Lesson ${lesson.id} needs >= 2 theory slides", lesson.theorySlides.size >= 2)
            assertTrue("Lesson ${lesson.id} needs >= 3 dialogue lines", lesson.dialogue.size >= 3)
            assertTrue("Lesson ${lesson.id} needs >= 4 exercises", lesson.exercises.size >= 4)

            for (ex in lesson.exercises) {
                assertTrue("Empty prompt in ${lesson.id}", ex.promptRu.isNotBlank())
                assertTrue("Empty explanation in ${lesson.id}", ex.explanationRu.isNotBlank())
                when (ex.kind) {
                    LessonCurriculumCatalog.ExerciseKind.CHOICE,
                    LessonCurriculumCatalog.ExerciseKind.LISTENING,
                    -> {
                        assertTrue("Choice options < 3 in ${lesson.id}", ex.options.size >= 3)
                        assertTrue("Invalid correctIndex in ${lesson.id}", ex.correctIndex in ex.options.indices)
                    }
                    LessonCurriculumCatalog.ExerciseKind.FILL_BLANK -> {
                        assertTrue("Empty acceptedFillAnswers in ${lesson.id}", ex.acceptedFillAnswers.isNotEmpty())
                    }
                    LessonCurriculumCatalog.ExerciseKind.TILE_ORDER -> {
                        assertTrue("Too few tiles in ${lesson.id}", ex.orderedTiles.size >= 3)
                    }
                }
            }
        }

        // Verify grammar-to-lesson deep-link lookup works
        assertNotNull(LessonCurriculumCatalog.getLessonById("lesson_01"))
        assertNotNull(LessonCurriculumCatalog.getLessonById("lesson_24"))
        assertEquals("lesson_10", LessonCurriculumCatalog.findLessonForGrammarTitle("〜ている")?.id)
        assertEquals("lesson_14", LessonCurriculumCatalog.findLessonForGrammarTitle("〜ために")?.id)
        // v3.6: N1 「〜べからず」 must map to the literary lesson, not to N4 「から」
        assertEquals("lesson_24", LessonCurriculumCatalog.findLessonForGrammarTitle("〜べからず", 1)?.id)
        // v3.6.1: Lesson 1 pond entry uses 池:いけ instead of ambiguous いけ:いけ
        assertTrue(LessonCurriculumCatalog.getLessonById("lesson_01")!!.vocabWords.contains("池:いけ"))
    }

    @Test
    fun `expanded Romaji IME handles tch sokuon, small kana, and loanword digraphs`() {
        assertEquals("まっちゃ", KanaUtils.romajiToHiraganaLive("matcha"))
        assertEquals("まっちゃ", KanaUtils.romajiToHiraganaOrNull("matcha"))
        assertEquals("っ", KanaUtils.romajiToHiraganaLive("ltsu"))
        assertEquals("っ", KanaUtils.romajiToHiraganaLive("xtu"))
        assertEquals("ぁぃぅぇぉ", KanaUtils.romajiToHiraganaLive("xaxixuxexo"))
        assertEquals("ふぁふぃふぇふぉ", KanaUtils.romajiToHiraganaLive("fafifefo"))
        assertEquals("ちぇしぇじぇ", KanaUtils.romajiToHiraganaLive("chesheje"))
    }

    @Test
    fun `Kuromoji reading-aware lookup resolves homographs consistently with Knowledge Graph`() {
        val engine = KuromojiMorphologicalEngine()
        val wrongHon = org.tsumugi.core.model.Lexeme(1L, "本", "もと", "n", "origin", "основа")
        val rightHon = org.tsumugi.core.model.Lexeme(2L, "本", "ほん", "n", "book", "книга")
        val yomu = org.tsumugi.core.model.Lexeme(3L, "読む", "よむ", "v5m", "read", "читать")
        val known = mapOf(
            rightHon.knowledgeKey to org.tsumugi.core.model.KnowledgeStatus.KNOWN,
            yomu.knowledgeKey to org.tsumugi.core.model.KnowledgeStatus.KNOWN,
        )

        val tokens = engine.tokenize(
            text = "本を読む",
            lookupExact = { term -> if (term == "本") wrongHon else if (term == "読む") yomu else null },
            knowledgeLookup = { key -> known[key] ?: org.tsumugi.core.model.KnowledgeStatus.NEW },
            lookupWithReading = { expr, reading ->
                when {
                    expr == "本" && reading == "ほん" -> rightHon
                    expr == "読む" && reading == "よむ" -> yomu
                    else -> null
                }
            },
        )
        val honToken = tokens.first { it.surface == "本" }
        assertEquals("本::ほん", honToken.resolvedKnowledgeKey)
        assertEquals(org.tsumugi.core.model.KnowledgeStatus.KNOWN, honToken.status)

        val coverage = engine.analyzeCoverage(
            text = "本を読む",
            lookupExact = { term -> if (term == "本") wrongHon else if (term == "読む") yomu else null },
            knowledgeLookup = { key -> known[key] ?: org.tsumugi.core.model.KnowledgeStatus.NEW },
            lookupWithReading = { expr, reading ->
                when {
                    expr == "本" && reading == "ほん" -> rightHon
                    expr == "読む" && reading == "よむ" -> yomu
                    else -> null
                }
            },
        )
        assertEquals(100f, coverage.coveragePercent, 0.01f)
    }

    @Test
    fun `auto-generated Bunpro Fill-Blank builds cloze drills with kanji-to-kana acceptance`() {
        val point = org.tsumugi.core.model.GrammarPoint(
            id = "n4_tameni",
            jlpt = 4,
            titleJp = "〜ために",
            formation = "V-dict + ために",
            category = "Purpose",
            summaryEn = "expresses purpose",
            summaryRu = "выражает цель действия",
            nuanceEn = "volitional purpose",
            nuanceRu = "волевая цель одного субъекта",
            patternRegex = "(ため|為)に",
            examples = listOf(
                org.tsumugi.core.model.GrammarExample(
                    jp = "健康の為に毎日走ります。",
                    reading = "けんこうのためにまいにちはしります。",
                    en = "I run every day for my health.",
                    ru = "Я бегаю каждый день ради здоровья.",
                ),
            ),
        )
        val q = GrammarComparisonCatalog.buildFillBlankQuestion(point)
        assertNotNull(q)
        assertEquals("健康の", q!!.beforeBlank)
        assertEquals("毎日走ります。", q.afterBlank)
        assertEquals("n4_tameni", q.sourceGrammarId)
        assertTrue("Expected kanji match accepted", "為に" in q.acceptedAnswers)
        assertTrue("Expected kana reading accepted for Romaji IME", "ために" in q.acceptedAnswers)
        assertTrue(GrammarComparisonCatalog.evaluateFillAnswer("tameni", q).isCorrect)

        val bank = GrammarComparisonCatalog.buildFullFillBlankBank(listOf(point))
        assertEquals(GrammarComparisonCatalog.fillBlankDrills.size + 1, bank.size)
    }

    @Test
    fun `conjugation drill bank covers N5, N4, and N3 with valid forms`() {
        assertTrue(JapaneseConjugator.DRILL_BANK.count { it.jlpt == 5 } >= 20)
        assertTrue(JapaneseConjugator.DRILL_BANK.count { it.jlpt == 4 } >= 10)
        assertTrue(JapaneseConjugator.DRILL_BANK.count { it.jlpt == 3 } >= 4)
        for (w in JapaneseConjugator.DRILL_BANK) {
            for (f in JapaneseConjugator.availableFormsFor(w.wordClass)) {
                val res = JapaneseConjugator.conjugate(w, f)
                assertTrue("Empty conjugation for ${w.kanji} $f", res.readingForm.isNotBlank() && res.kanjiForm.isNotBlank())
            }
        }
    }
}
