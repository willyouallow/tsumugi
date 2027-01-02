package org.tsumugi.core.nlp

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.GrammarExample
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.N5CheckpointAsset
import org.tsumugi.core.model.N5ConjugationDrillSpec
import org.tsumugi.core.model.N5CourseLesson
import org.tsumugi.core.model.N5Exercise
import org.tsumugi.core.model.N5StoryAsset
import org.tsumugi.core.model.PracticalMiniText
import java.io.File
import org.tsumugi.core.model.nextCourseLesson

class N5CourseEngineTest {
    @Test
    fun shuffledOptionsKeepCorrectAnswer() {
        val q = org.tsumugi.core.model.ComprehensionQuestion("q", "?", options = listOf("猫", "犬", "鳥"), correctIndex = 0, explanationRu = "Кот")
        val attempts = (1..30).map { q.shuffledForAttempt(kotlin.random.Random(it)) }
        assertEquals(3, attempts.map { it.correctIndex }.distinct().size)
        assertTrue(attempts.all { it.options[it.correctIndex] == "猫" && it.options.toSet() == q.options.toSet() })
    }


    private val json = Json { ignoreUnknownKeys = false }

    @Test
    fun `LessonDrillBuilder combines Phase A conjugations, Phase B Bunpro grammar, and Phase C exercises`() {
        val sampleLesson = N5CourseLesson(
            id = "n5_test",
            number = 16,
            moduleId = "m4",
            moduleNumber = 4,
            titleRu = "Тест",
            titleJp = "テスト",
            subtitleRu = "Проверка движка",
            grammarIds = listOf("n5_te_kudasai"),
            conjugationDrillSpecs = listOf(
                N5ConjugationDrillSpec("食べる", "たべる", "есть", "ICHIDAN", "NEGATIVE_NAI"),
                N5ConjugationDrillSpec("書く", "かく", "писать", "GODAN", "TE_FORM"),
                N5ConjugationDrillSpec("飲む", "のむ", "пить", "GODAN", "PAST_NEGATIVE_NAKATTA"),
            ),
            exercises = listOf(
                N5Exercise(
                    phase = "C",
                    kind = "TILE_ORDER",
                    promptRu = "Собери",
                    orderedTiles = listOf("本", "を", "読みます"),
                    explanationRu = "Объяснение",
                ),
            ),
        )
        val gp = GrammarPoint(
            id = "n5_te_kudasai",
            jlpt = 5,
            titleJp = "〜てください",
            formation = "V-て + ください",
            category = "Requests",
            summaryEn = "Please do ~",
            summaryRu = "Вежливая просьба",
            nuanceEn = "",
            nuanceRu = "",
            patternRegex = "[てで]ください",
            examples = listOf(
                GrammarExample("ここに名前を書いてください。", "ここになまえをかいてください。", "Write your name.", "Напишите имя."),
            ),
        )

        val built = LessonDrillBuilder.buildForN5Lesson(sampleLesson, listOf(gp))
        assertTrue("Expected Phase A conjugation drills", built.count { it.phase == "A" } == 3)
        assertTrue("Expected dynamic Phase B Bunpro Fill-Blank", built.any { it.phase == "B" && it.kind == LessonCurriculumCatalog.ExerciseKind.FILL_BLANK })
        assertTrue("Expected Phase C exercise", built.any { it.phase == "C" && it.kind == LessonCurriculumCatalog.ExerciseKind.TILE_ORDER })

        val pastNeg = built.first { it.promptJp.startsWith("飲む") }
        assertTrue("Expected 飲まなかった option, got ${pastNeg.options}", "飲まなかった" in pastNeg.options)
    }

    @Test
    fun `all authored JSON N5 course assets deserialize cleanly and pass full v4_0 curriculum validation`() {
        val courseDir = findCourseAssetsDir()
        assertTrue("Course assets directory must exist: ${courseDir.absolutePath}", courseDir.isDirectory)

        val lessonFiles = courseDir.listFiles { _, name -> name.startsWith("lesson_") && name.endsWith(".json") }
            ?.sortedBy { it.name }.orEmpty()
        assertEquals("Full v4.0.0 N5 course must have all 25 lessons", 25, lessonFiles.size)

        val storyFiles = courseDir.listFiles { _, name -> name.startsWith("story_") && name.endsWith(".json") }
            ?.sortedBy { it.name }.orEmpty()
        assertEquals("Full v4.0.0 N5 course must have all 5 module stories", 5, storyFiles.size)

        val cpFiles = courseDir.listFiles { _, name -> name.startsWith("checkpoint_") && name.endsWith(".json") }
            ?.sortedBy { it.name }.orEmpty()
        assertEquals("Full v4.0.0 N5 course must have all 5 module checkpoints", 5, cpFiles.size)

        val storiesById = mutableMapOf<String, N5StoryAsset>()
        val kuromoji = KuromojiMorphologicalEngine()
        storyFiles.forEach { file ->
            val story = json.decodeFromString<N5StoryAsset>(file.readText(Charsets.UTF_8))
            assertTrue("${file.name}: story needs >= 5 paragraphs", story.paragraphs.size >= 5)
            val fullJp = story.fullJapaneseText()
            assertTrue("${file.name}: fullJapaneseText must not be blank", fullJp.isNotBlank())
            val tokens = kuromoji.tokenize(fullJp, lookupExact = { null }, knowledgeLookup = { org.tsumugi.core.model.KnowledgeStatus.NEW })
            val contentTokens = tokens.count { it.isContentWord }
            assertTrue("${file.name}: Kuromoji should extract >= 40 Japanese content words, got $contentTokens", contentTokens >= 40)
            assertTrue("${file.name}: story needs >= 3 読解 comprehensionQuestions", story.comprehensionQuestions.size >= 3)
            assertTrue("${file.name}: linkedCheckpointId must be populated", story.linkedCheckpointId.isNotBlank())
            story.comprehensionQuestions.forEach { cq ->
                assertTrue("${file.name}/${cq.id}: options >= 3", cq.options.size >= 3)
                assertTrue("${file.name}/${cq.id}: correctIndex in range", cq.correctIndex in cq.options.indices)
                assertFalse("${file.name}/${cq.id}: explanationRu blank", cq.explanationRu.isBlank())
            }
            storiesById[story.id] = story
        }

        val seenLessonIds = mutableSetOf<String>()
        val seenNumbers = mutableSetOf<Int>()
        val seenKanji = mutableSetOf<String>()
        val seenGrammar = mutableSetOf<String>()
        val seenVocab = mutableSetOf<String>()
        val lessonsPerModule = mutableMapOf<Int, Int>()

        lessonFiles.forEach { file ->
            val lesson = json.decodeFromString<N5CourseLesson>(file.readText(Charsets.UTF_8))
            assertTrue("Duplicate lesson id ${lesson.id}", seenLessonIds.add(lesson.id))
            assertTrue("Duplicate lesson number ${lesson.number}", seenNumbers.add(lesson.number))
            assertFalse("${file.name}: titleRu must not repeat 'Урок N ·' prefix", lesson.titleRu.startsWith("Урок "))
            assertTrue("${file.name}: linkedStoryId '${lesson.linkedStoryId}' must resolve", lesson.linkedStoryId in storiesById)
            assertTrue("${file.name}: need >= 3 theory slides", lesson.theorySlides.size >= 3)
            assertTrue("${file.name}: need >= 5 dialogue lines", lesson.dialogue.size >= 5)
            assertTrue("${file.name}: need >= 25 vocabKeys", lesson.vocabKeys.size >= 25)
            assertTrue("${file.name}: need >= 2 kanjiChars", lesson.kanjiChars.size >= 2)
            assertTrue("${file.name}: need >= 8 exercises", lesson.exercises.size >= 8)

            lessonsPerModule[lesson.moduleNumber] = (lessonsPerModule[lesson.moduleNumber] ?: 0) + 1
            seenGrammar.addAll(lesson.grammarIds)
            lesson.kanjiChars.forEach { k ->
                assertTrue("Duplicate N5 kanji $k across lessons (${file.name})", seenKanji.add(k))
            }
            lesson.vocabKeys.forEach { vk ->
                assertTrue("${file.name}: vocabKey '$vk' must use expression:reading format", vk.contains(':') && vk.substringBefore(':').isNotBlank() && vk.substringAfter(':').isNotBlank())
                seenVocab.add(vk)
            }
            validateExercises(file.name, lesson.exercises)

            // Verify conjugation specs resolve cleanly via LessonDrillBuilder
            val built = LessonDrillBuilder.buildForN5Lesson(lesson, emptyList(), maxTotal = 20)
            assertTrue("${file.name}: built exercises should not be empty", built.isNotEmpty())
        }

        assertEquals("Lesson numbers must span 1..25", (1..25).toSet(), seenNumbers)
        for (m in 1..5) {
            assertEquals("Module $m must contain 5 lessons", 5, lessonsPerModule[m])
        }
        assertEquals("All 103 canonical N5 kanji must be covered without duplicates", 103, seenKanji.size)
        assertEquals("All 80 canonical N5 grammar rules must be covered across the 25 lessons", 80, seenGrammar.size)
        assertTrue("Course must cover >= 750 unique vocabKeys, got ${seenVocab.size}", seenVocab.size >= 750)

        val checkpoints = cpFiles.map { file ->
            val cp = json.decodeFromString<N5CheckpointAsset>(file.readText(Charsets.UTF_8))
            assertTrue("${file.name}: checkpoint needs >= 15 questions", cp.questions.size >= 15)
            validateExercises(file.name, cp.questions)
            cp
        }
        val finalExam = checkpoints.firstOrNull { it.isFinalExam }
        assertTrue("Final JLPT N5 exam checkpoint must exist with >= 25 questions", finalExam != null && finalExam.questions.size >= 25)
    }

    @Test
    fun `LessonDrillBuilder supports CAUSATIVE_PASSIVE and N4 conjugation targets`() {
        val sampleN4 = N5CourseLesson(
            id = "n4_test",
            number = 14,
            moduleId = "n4_m3",
            moduleNumber = 3,
            jlpt = 4,
            titleRu = "Каузатив-пассив",
            titleJp = "使役受身",
            subtitleRu = "Проверка N4-форм",
            conjugationDrillSpecs = listOf(
                N5ConjugationDrillSpec("食べる", "たべる", "есть", "ICHIDAN", "CAUSATIVE_PASSIVE"),
                N5ConjugationDrillSpec("話す", "はなす", "говорить", "GODAN", "POTENTIAL"),
                N5ConjugationDrillSpec("頑張る", "がんばる", "стараться", "GODAN", "VOLITIONAL"),
            ),
        )
        val built = LessonDrillBuilder.buildForN5Lesson(sampleN4, emptyList())
        assertEquals(3, built.size)
        val cp = built.first { it.promptJp.startsWith("食べる") }
        assertTrue("Expected 食べさせられる in options: ${cp.options}", "食べさせられる" in cp.options)
        val pot = built.first { it.promptJp.startsWith("話す") }
        assertTrue("Expected 話せる in options: ${pot.options}", "話せる" in pot.options)
        val vol = built.first { it.promptJp.startsWith("頑張る") }
        assertTrue("Expected 頑張ろう in options: ${vol.options}", "頑張ろう" in vol.options)
    }

    @Test
    fun `all authored JSON N4 course assets deserialize cleanly and pass full v4_5 curriculum validation`() {
        val courseDir = findCourseAssetsDir("n4")
        assertTrue("N4 course assets directory must exist: ${courseDir.absolutePath}", courseDir.isDirectory)

        val lessonFiles = courseDir.listFiles { _, name -> name.startsWith("lesson_") && name.endsWith(".json") }
            ?.sortedBy { it.name }.orEmpty()
        assertEquals("Full v4.5.0 N4/N4+ course must have all 22 lessons", 22, lessonFiles.size)

        val storyFiles = courseDir.listFiles { _, name -> name.startsWith("story_") && name.endsWith(".json") }
            ?.sortedBy { it.name }.orEmpty()
        assertEquals("Full v4.5.0 N4/N4+ course must have all 5 module stories", 5, storyFiles.size)

        val cpFiles = courseDir.listFiles { _, name -> name.startsWith("checkpoint_") && name.endsWith(".json") }
            ?.sortedBy { it.name }.orEmpty()
        assertEquals("Full v4.5.0 N4/N4+ course must have all 5 module checkpoints", 5, cpFiles.size)

        val storiesById = mutableMapOf<String, N5StoryAsset>()
        val kuromoji = KuromojiMorphologicalEngine()
        storyFiles.forEach { file ->
            val story = json.decodeFromString<N5StoryAsset>(file.readText(Charsets.UTF_8))
            assertTrue("${file.name}: story needs >= 5 paragraphs", story.paragraphs.size >= 5)
            val fullJp = story.fullJapaneseText()
            assertTrue("${file.name}: fullJapaneseText must not be blank", fullJp.isNotBlank())
            val tokens = kuromoji.tokenize(fullJp, lookupExact = { null }, knowledgeLookup = { org.tsumugi.core.model.KnowledgeStatus.NEW })
            val contentTokens = tokens.count { it.isContentWord }
            assertTrue("${file.name}: Kuromoji should extract >= 50 Japanese content words, got $contentTokens", contentTokens >= 50)
            assertTrue("${file.name}: story needs >= 3 読解 comprehensionQuestions", story.comprehensionQuestions.size >= 3)
            assertTrue("${file.name}: linkedCheckpointId must be populated", story.linkedCheckpointId.isNotBlank())
            story.comprehensionQuestions.forEach { cq ->
                assertTrue("${file.name}/${cq.id}: options >= 3", cq.options.size >= 3)
                assertTrue("${file.name}/${cq.id}: correctIndex in range", cq.correctIndex in cq.options.indices)
                assertFalse("${file.name}/${cq.id}: explanationRu blank", cq.explanationRu.isBlank())
            }
            storiesById[story.id] = story
        }

        val seenLessonIds = mutableSetOf<String>()
        val seenNumbers = mutableSetOf<Int>()
        val seenCoreKanji = mutableSetOf<String>()
        val seenGrammar = mutableSetOf<String>()
        val seenVocab = mutableSetOf<String>()
        val lessonsPerModule = mutableMapOf<Int, Int>()

        lessonFiles.forEach { file ->
            val lesson = json.decodeFromString<N5CourseLesson>(file.readText(Charsets.UTF_8))
            assertEquals("${file.name}: jlpt must be 4", 4, lesson.jlpt)
            assertTrue("Duplicate N4 lesson id ${lesson.id}", seenLessonIds.add(lesson.id))
            assertTrue("Duplicate N4 lesson number ${lesson.number}", seenNumbers.add(lesson.number))
            assertFalse("${file.name}: titleRu must not repeat 'Урок N ·' prefix", lesson.titleRu.startsWith("Урок "))
            assertTrue("${file.name}: linkedStoryId '${lesson.linkedStoryId}' must resolve", lesson.linkedStoryId in storiesById)
            assertTrue("${file.name}: need >= 3 theory slides", lesson.theorySlides.size >= 3)
            assertTrue("${file.name}: need >= 6 dialogue lines", lesson.dialogue.size >= 6)
            val minVocab = if (lesson.number <= 20) 30 else 20
            assertTrue("${file.name}: need >= $minVocab vocabKeys", lesson.vocabKeys.size >= minVocab)
            val minKanji = if (lesson.number <= 20) 9 else 8
            assertTrue("${file.name}: need >= $minKanji kanjiChars", lesson.kanjiChars.size >= minKanji)
            assertTrue("${file.name}: need >= 8 exercises", lesson.exercises.size >= 8)

            lessonsPerModule[lesson.moduleNumber] = (lessonsPerModule[lesson.moduleNumber] ?: 0) + 1
            seenGrammar.addAll(lesson.grammarIds)
            if (lesson.number <= 20) {
                lesson.kanjiChars.forEach { k ->
                    assertTrue("Duplicate core N4 kanji $k across L1..20 (${file.name})", seenCoreKanji.add(k))
                }
            }
            lesson.vocabKeys.forEach { vk ->
                assertTrue("${file.name}: vocabKey '$vk' must use expression:reading format", vk.contains(':') && vk.substringBefore(':').isNotBlank() && vk.substringAfter(':').isNotBlank())
                seenVocab.add(vk)
            }
            validateExercises(file.name, lesson.exercises)

            val built = LessonDrillBuilder.buildForN5Lesson(lesson, emptyList(), maxTotal = 20)
            assertTrue("${file.name}: built exercises should not be empty", built.isNotEmpty())
        }

        assertEquals("N4 lesson numbers must span 1..22", (1..22).toSet(), seenNumbers)
        for (m in 1..4) {
            assertEquals("N4 Module $m must contain 5 lessons", 5, lessonsPerModule[m])
        }
        assertEquals("N4+ Module 5 must contain 2 bridge lessons", 2, lessonsPerModule[5])
        assertEquals("All 181 canonical N4 kanji must be covered across L1..20 without duplicates", 181, seenCoreKanji.size)
        assertTrue("Full N4+ course must cover >= 95 unique grammar rules, got ${seenGrammar.size}", seenGrammar.size >= 95)
        assertTrue("Full N4+ course must cover >= 700 unique vocabKeys, got ${seenVocab.size}", seenVocab.size >= 700)

        val checkpoints = cpFiles.map { file ->
            val cp = json.decodeFromString<N5CheckpointAsset>(file.readText(Charsets.UTF_8))
            val minQs = if (cp.moduleNumber == 5) 12 else 15
            assertTrue("${file.name}: checkpoint needs >= $minQs questions", cp.questions.size >= minQs)
            validateExercises(file.name, cp.questions)
            cp
        }
        val finalExam = checkpoints.firstOrNull { it.isFinalExam }
        assertTrue("Final JLPT N4 exam checkpoint must exist with >= 25 questions", finalExam != null && finalExam.questions.size >= 25)
    }

    @Test
    fun `practical everyday mini-texts JSON deserializes cleanly with 読解 questions`() {
        val miniFile = File(findCourseAssetsDir("n5").parentFile, "practical_mini_texts.json")
        assertTrue("practical_mini_texts.json must exist: ${miniFile.absolutePath}", miniFile.isFile)
        val list = json.decodeFromString<List<PracticalMiniText>>(miniFile.readText(Charsets.UTF_8))
        assertEquals("Expected 10 everyday practical mini-texts (5 N5 + 5 N4)", 10, list.size)
        assertEquals(5, list.count { it.jlpt == 5 })
        assertEquals(5, list.count { it.jlpt == 4 })
        list.forEach { item ->
            assertTrue("${item.id}: contentJp blank", item.contentJp.isNotBlank())
            assertTrue("${item.id}: need >= 2 読解 questions", item.comprehensionQuestions.size >= 2)
            item.comprehensionQuestions.forEach { cq ->
                assertTrue("${item.id}/${cq.id}: options >= 3", cq.options.size >= 3)
                assertTrue("${item.id}/${cq.id}: correctIndex in range", cq.correctIndex in cq.options.indices)
                assertFalse("${item.id}/${cq.id}: explanationRu blank", cq.explanationRu.isBlank())
            }
        }
    }

    @Test
    fun checkpointsAdvanceRecommendationsWithoutMarkingLessonsAsRead() {
        for (level in listOf("n5", "n4")) {
            val lessons = findCourseAssetsDir(level).listFiles()!!.filter { it.name.startsWith("lesson_") }
                .sortedBy { it.name }.map { Json.decodeFromString<N5CourseLesson>(it.readText()) }
            assertTrue(lessons.flatMap { it.dialogue }.all { it.speakerId.isNotBlank() })
            val first = lessons.first().moduleId
            assertEquals(lessons.first { it.moduleId != first }, lessons.nextCourseLesson(emptySet(), setOf(first)))
            assertEquals(null, lessons.nextCourseLesson(lessons.map { it.id }.toSet(), emptySet()))
        }
    }

    @Test
    fun n3BridgeHasUniqueRulesAndACompleteRoute() {
        val course = N3BridgeCourse
        assertEquals(30, course.units.size)
        val rules = course.units.flatMap { it.ruleIds }
        assertEquals(140, rules.size)
        assertEquals(140, rules.distinct().size)
        assertTrue(course.units.all { it.ruleIds.size in 4..5 })
        assertTrue("Every N3 unit must link to a built-in story", course.units.all { it.linkedStoryId.isNotBlank() })
        assertTrue("Every N3 unit must declare canDoRu", course.units.all { it.canDoRu.isNotBlank() })
        assertEquals(course.units.map { it.id }, course.roadmap.take(30).map { it.id })
        assertTrue(course.roadmap.drop(30).any { it.stage == "N2" })
    }

    @Test
    fun `LessonDrillBuilder preserves 100 percent of authored N5 and N4 exercises without silent truncation`() {
        for (level in listOf("n5", "n4")) {
            val files = findCourseAssetsDir(level).listFiles { _, n -> n.startsWith("lesson_") && n.endsWith(".json") }
                ?.sortedBy { it.name }.orEmpty()
            for (file in files) {
                val lesson = json.decodeFromString<N5CourseLesson>(file.readText(Charsets.UTF_8))
                val built = LessonDrillBuilder.buildForN5Lesson(lesson, emptyList())
                val builtAuthoredIds = built.filter { it.id.contains("_ex_") }.map { it.id }.toSet()
                assertEquals(
                    "${file.name}: authored exercises were silently dropped!",
                    lesson.exercises.size,
                    builtAuthoredIds.size,
                )
            }
        }
    }

    @Test
    fun `LessonDrillBuilder resolves audio, prevents Bunpro prompt leaks, and detects pedagogical traps`() {
        val sampleLesson = N5CourseLesson(
            id = "n5_leak_check",
            number = 10,
            moduleId = "m2",
            moduleNumber = 2,
            titleRu = "Проверка",
            titleJp = "テスト",
            subtitleRu = "Проверка",
            grammarIds = listOf("n5_te_kudasai"),
            conjugationDrillSpecs = listOf(
                N5ConjugationDrillSpec("食べる", "たべる", "есть", "ICHIDAN", "NEGATIVE_NAI"),
                N5ConjugationDrillSpec("飲む", "のむ", "пить", "GODAN", "TE_FORM"),
            ),
            exercises = listOf(
                N5Exercise(
                    phase = "A",
                    kind = "CHOICE",
                    promptRu = "Выбери частицу",
                    promptJp = "図書館【＿＿】本を読みます。",
                    options = listOf("で", "に", "を"),
                    correctIndex = 0,
                    explanationRu = "Место действия — で.",
                ),
            ),
        )
        val gp = GrammarPoint(
            id = "n5_te_kudasai",
            jlpt = 5,
            titleJp = "〜てください",
            formation = "V-て + ください",
            category = "Requests",
            summaryEn = "Please do ~",
            summaryRu = "Вежливая просьба",
            nuanceEn = "",
            nuanceRu = "",
            patternRegex = "[てで]ください",
            examples = listOf(
                GrammarExample("ここに名前を書いてください。", "ここになまえをかいてください。", "Write your name.", "Напишите имя."),
            ),
        )
        val built = LessonDrillBuilder.buildForN5Lesson(sampleLesson, listOf(gp))
        val bunpro = built.first { it.id.contains("_bunpro_") }
        assertFalse("Bunpro prompt must not leak titleJp", bunpro.promptRu.contains("てください"))
        assertEquals("n5_te_kudasai", bunpro.grammarId)
        assertTrue(bunpro.hintRu.isNotBlank())

        val choiceEx = built.first { it.id.contains("_ex_0") }
        assertEquals("図書館で本を読みます。", LessonDrillBuilder.resolveAudioText(choiceEx))

        // Second conjugation drill switches to active typed FILL_BLANK production
        val conjDrills = built.filter { it.id.contains("_conj_") }
        assertEquals(LessonCurriculumCatalog.ExerciseKind.CHOICE, conjDrills[0].kind)
        assertEquals(LessonCurriculumCatalog.ExerciseKind.FILL_BLANK, conjDrills[1].kind)

        val trapEx = bunpro.copy(commonTraps = mapOf("に" to "Для места действия нужна で, а не に."))
        assertEquals("Для места действия нужна で, а не に.", LessonDrillBuilder.findSpecificMistakeHint(trapEx, "ni"))
    }

    private fun validateExercises(sourceName: String, exercises: List<N5Exercise>) {
        exercises.forEachIndexed { idx, ex ->
            assertFalse("$sourceName[$idx]: explanationRu blank", ex.explanationRu.isBlank())
            when (ex.kind.uppercase()) {
                "CHOICE", "LISTENING" -> {
                    assertTrue("$sourceName[$idx]: need >= 2 options", ex.options.size >= 2)
                    assertTrue("$sourceName[$idx]: correctIndex out of range", ex.correctIndex in ex.options.indices)
                    assertEquals("$sourceName[$idx]: duplicate options", ex.options.size, ex.options.toSet().size)
                }
                "FILL_BLANK" -> {
                    assertTrue("$sourceName[$idx]: acceptedFillAnswers empty", ex.acceptedFillAnswers.isNotEmpty())
                }
                "TILE_ORDER" -> {
                    assertTrue("$sourceName[$idx]: orderedTiles need >= 2 items", ex.orderedTiles.size >= 2)
                }
                else -> error("$sourceName[$idx]: unknown kind ${ex.kind}")
            }
        }
    }

    private fun findCourseAssetsDir(level: String = "n5"): File {
        val candidates = listOf(
            File("app/src/main/assets/course/$level"),
            File("../app/src/main/assets/course/$level"),
            File("../../app/src/main/assets/course/$level"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate app/src/main/assets/course/$level from ${File(".").absolutePath}")
    }
}
