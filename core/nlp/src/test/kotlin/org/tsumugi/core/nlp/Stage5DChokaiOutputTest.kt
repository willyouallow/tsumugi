package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Stage5DChokaiOutputTest {

    @Test
    fun `chokai catalog provides 15 N5 and 15 N4 tasks with valid traps and answers`() {
        val all = ChokaiAndOutputCatalog.chokaiDialogues
        assertEquals(30, all.size)
        assertEquals(15, all.count { it.jlpt == 5 })
        assertEquals(15, all.count { it.jlpt == 4 })
        assertEquals(30, all.map { it.id }.distinct().size)

        all.forEach { dlg ->
            assertTrue("${dlg.id} must be a quick reply or dialogue", dlg.lines.size == 1 || dlg.lines.size >= 3)
            assertEquals("${dlg.id} must have 4 options", 4, dlg.options.size)
            assertTrue("${dlg.id} correctIndex in 0..3", dlg.correctIndex in 0..3)
            assertTrue("${dlg.id} trap must not be blank", dlg.trapRu.isNotBlank())
            assertTrue("${dlg.id} explanation must not be blank", dlg.explanationRu.isNotBlank())
            dlg.lines.forEach { line ->
                assertTrue(line.jp.isNotBlank())
                assertTrue(line.reading.isNotBlank())
                assertTrue(line.ru.isNotBlank())
            }
        }
    }

    @Test
    fun allN4TranscriptsCanDisplayFurigana() {
        val lines = ChokaiAndOutputCatalog.chokaiDialogues.filter { it.jlpt == 4 }.flatMap { it.lines }
        lines.forEach { line ->
            val parts = line.rubyParts()
            if (KanaUtils.extractUniqueKanji(line.jp).isNotEmpty()) {
                assertEquals(line.jp, line.jp, parts.joinToString("") { it.surface })
                assertTrue(parts.any { it.reading.isNotBlank() })
            }
        }
        val readings = lines.flatMap { it.rubyParts() }.associate { it.surface to it.reading }
        assertEquals("きいろ", readings["黄色"])
        assertEquals("さいはいたつ", readings["再配達"])
        assertEquals("だいかいぎしつ", readings["大会議室"])
    }

    @Test
    fun `translation drills cover all 10 modules and evaluate model answers at 100 percent`() {
        val drills = ChokaiAndOutputCatalog.translationDrills
        assertEquals(100, drills.size)
        assertEquals(100, drills.distinctBy { it.id }.size)
        assertEquals(50, drills.count { it.jlpt == 5 })
        assertEquals(50, drills.count { it.jlpt == 4 })
        assertEquals(10, drills.map { it.moduleId }.distinct().size)

        drills.forEach { drill ->
            drill.acceptedVariants.forEach { variant ->
                val result = ChokaiAndOutputCatalog.evaluateRuToJpAnswer(variant, drill)
                assertTrue("$variant has inconsistent feedback", result.isExactMatch && result.passedChecks.all { it.second })
            }
            val modelEval = ChokaiAndOutputCatalog.evaluateRuToJpAnswer(drill.modelJp, drill)
            assertTrue("${drill.id} modelJp should be exact match", modelEval.isExactMatch)
            assertEquals("${drill.id} modelJp should score 100%", 100, modelEval.scorePercent)

            val readingEval = ChokaiAndOutputCatalog.evaluateRuToJpAnswer(drill.modelReading, drill)
            assertTrue("${drill.id} modelReading should score >= 70%", readingEval.scorePercent >= 70)

            val emptyEval = ChokaiAndOutputCatalog.evaluateRuToJpAnswer("ぜんぜんちがう", drill)
            assertFalse("${drill.id} nonsense must not be exact match", emptyEval.isExactMatch)
        }
    }

    @Test
    fun `diary prompts cover all 10 modules and pass checklist on model entries`() {
        val prompts = ChokaiAndOutputCatalog.diaryPrompts
        assertEquals(10, prompts.size)
        assertEquals(5, prompts.count { it.jlpt == 5 })
        assertEquals(5, prompts.count { it.jlpt == 4 })

        prompts.forEach { prompt ->
            assertTrue("${prompt.moduleId} checklist >= 3 items", prompt.checklist.size >= 3)
            val modelResults = ChokaiAndOutputCatalog.evaluateDiaryChecklist(prompt.modelDiaryJp, prompt)
            assertTrue(
                "${prompt.moduleId} modelDiaryJp must satisfy every required criterion",
                modelResults.all { it.second },
            )
            val emptyResults = ChokaiAndOutputCatalog.evaluateDiaryChecklist("", prompt)
            assertTrue("${prompt.moduleId} empty diary must pass 0 items", emptyResults.none { it.second })
        }
    }

    @Test
    fun diaryRequestIsAnAlternativeAndNewsIsNotAConjunction() {
        val prompts = ChokaiAndOutputCatalog.diaryPrompts.associateBy { it.moduleId }
        val news = ChokaiAndOutputCatalog.evaluateDiaryChecklist("日本のニュース", prompts.getValue("n4_m1"))
        assertTrue(news.none { it.second })
        val request = ChokaiAndOutputCatalog.evaluateDiaryChecklist(
            "すみません、道に迷ったので、教えていただけませんか。", prompts.getValue("n4_m4"))
        assertTrue(request.all { it.second })
    }

    @Test
    fun fragmentsInTheWrongOrderOrWithTheWrongParticleCannotEarnAPass() {
        val drill = ChokaiAndOutputCatalog.translationDrills.first { it.id == "out_n5_m2_6" }
        for (text in listOf("本を読みます図書館で", "図書館に本を読みます", "図書館で本を読みません", "図書館で本を読みます魚")) {
            assertTrue(text, ChokaiAndOutputCatalog.evaluateRuToJpAnswer(text, drill).scorePercent < 70)
        }
    }

    @Test
    fun bundledAudioManifestIsPresent() {
        val candidates = listOf(
            File("../../app/src/main/assets/course_audio/manifest.json"),
            File("app/src/main/assets/course_audio/manifest.json"),
        )
        val manifestFile = candidates.first { it.exists() }
        val raw = manifestFile.readText(Charsets.UTF_8)
        assertTrue("Manifest must mention Kokoro-82M", raw.contains("Kokoro-82M"))
        assertTrue("Manifest must contain byKey map", raw.contains("\"byKey\""))
        assertTrue("Manifest must contain chokai tracks", raw.contains("chokai_n5_01_0"))
    }
}
