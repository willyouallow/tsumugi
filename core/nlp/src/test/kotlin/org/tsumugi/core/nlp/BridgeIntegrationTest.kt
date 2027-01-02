package org.tsumugi.core.nlp
import org.tsumugi.core.model.GrammarPoint
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class BridgeIntegrationTest {
    @Test fun buildFromSQLiteSnapshot() {
        val relative = "data-pipeline/out/grammar-test.json"
        val file = listOf(File(relative), File("../../$relative")).firstOrNull { it.isFile }
        assumeTrue("Run build_release.py --mode verify --test-fixture", file != null)
        val points = Json { ignoreUnknownKeys = true }.decodeFromString<List<GrammarPoint>>(requireNotNull(file).readText())
        val guide = GrammarComparisonCatalog.guideEntries(points)
        assertEquals(points.size - 3, guide.size)
        assertEquals(140, points.count { it.jlpt == 3 })
        assertTrue("Expected >= 110 JLPT N2 grammar points", points.count { it.jlpt == 2 } >= 110)
        val lessons = N3BridgeCourse.units.map { N3BridgeCourse.lesson(it,points) }
        assertEquals(140,lessons.sumOf { it.theorySlides.size })
        var gaps = 0
        var tileCount = 0
        lessons.forEach { lesson ->
            val qs = LessonDrillBuilder.fromLegacyLesson(lesson)
            assertTrue(qs.size >= 6)
            for (q in qs) {
                when (q.kind) {
                    LessonCurriculumCatalog.ExerciseKind.CHOICE,
                    LessonCurriculumCatalog.ExerciseKind.LISTENING,
                    -> {
                        assertEquals(q.options.size, q.options.distinct().size)
                        assertTrue(q.options.size >= 2)
                    }
                    LessonCurriculumCatalog.ExerciseKind.FILL_BLANK -> {
                        gaps++
                        assertTrue(q.promptJp.contains("【＿＿】") || q.promptJp.contains("（　）"))
                        assertTrue(q.acceptedFillAnswers.isNotEmpty())
                        assertTrue(q.hintRu.isNotBlank())
                    }
                    LessonCurriculumCatalog.ExerciseKind.TILE_ORDER -> {
                        tileCount++
                        assertTrue("Expected 4..6 bunsetsu tiles, got ${q.orderedTiles}", q.orderedTiles.size in 4..6)
                    }
                }
            }
        }
        assertEquals(140, gaps)
        assertTrue("Expected N3 sentence-assembly TILE_ORDER drills, got $tileCount", tileCount >= 20)
    }
}
