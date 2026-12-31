package org.tsumugi.core.knowledge

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RoomSchemaIntegrityTest {

    @Test
    fun `exported Room v8 schema drops zen_garden and preserves all 13 core tables`() {
        val candidates = listOf(
            File("schemas/org.tsumugi.core.knowledge.TsumugiUserDatabase/8.json"),
            File("core/knowledge/schemas/org.tsumugi.core.knowledge.TsumugiUserDatabase/8.json"),
        )
        val schemaFile = candidates.firstOrNull { it.isFile }
            ?: error("Exported Room schema 8.json not found from cwd=${File(".").absolutePath}")

        val root = Json.parseToJsonElement(schemaFile.readText()).jsonObject
        val db = root["database"]!!.jsonObject
        assertEquals(8, db["version"]!!.jsonPrimitive.int)

        val tableNames = db["entities"]!!.jsonArray
            .map { it.jsonObject["tableName"]!!.jsonPrimitive.content }
            .toSet()

        assertFalse("Retired zen_garden must not exist in v8 schema", "zen_garden" in tableNames)
        val expected = setOf(
            "user_knowledge",
            "undone_reviews",
            "review_logs",
            "mined_cards",
            "media_items",
            "book_chapters",
            "book_bookmarks",
            "reading_sessions",
            "yomitan_terms",
            "user_notes",
            "study_schedules",
            "completed_lessons",
            "course_queue",
        )
        assertEquals(expected, tableNames)
        assertEquals(7, TsumugiUserDatabase.MIGRATION_7_8.startVersion)
        assertEquals(8, TsumugiUserDatabase.MIGRATION_7_8.endVersion)
    }
}
