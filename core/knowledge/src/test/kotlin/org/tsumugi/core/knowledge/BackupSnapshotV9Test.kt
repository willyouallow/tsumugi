package org.tsumugi.core.knowledge

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSnapshotV9Test {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `v9 snapshot round-trips mediaProgress and non-secret preferences cleanly`() {
        val prefs = UserPreferences(
            aiApiKey = "sk-super-secret-key",
            webDavPass = "super-secret-webdav-pass",
            dailyNewCardLimit = 12,
            srsReminderEnabled = true,
            srsReminderHour = 20,
            kanaGateSkipped = true,
        )
        val snap = KnowledgeBackupSnapshot(
            formatVersion = 9,
            exportedAtMs = 1_700_000_000_000L,
            knowledge = emptyList(),
            minedCards = emptyList(),
            mediaProgress = listOf(
                MediaProgressBackup(mediaId = "modern_n3_remote_work", currentChapterIndex = 2, scrollPercent = 0.65f, progressPosition = 420),
            ),
            preferences = prefs.toBackupPreferences(),
        )

        val encoded = json.encodeToString(snap)
        // Secrets must NEVER appear in exported backup JSON
        assertFalse(encoded.contains("sk-super-secret-key"))
        assertFalse(encoded.contains("super-secret-webdav-pass"))

        val decoded = json.decodeFromString<KnowledgeBackupSnapshot>(encoded)
        assertEquals(9, decoded.formatVersion)
        assertEquals(1, decoded.mediaProgress.size)
        assertEquals("modern_n3_remote_work", decoded.mediaProgress[0].mediaId)
        assertEquals(2, decoded.mediaProgress[0].currentChapterIndex)
        assertEquals(0.65f, decoded.mediaProgress[0].scrollPercent, 0.001f)
        val decodedPrefs = requireNotNull(decoded.preferences)
        assertEquals(12, decodedPrefs.dailyNewCardLimit)
        assertTrue(decodedPrefs.srsReminderEnabled)
        assertEquals(20, decodedPrefs.srsReminderHour)
        assertTrue(decodedPrefs.kanaGateSkipped)
    }

    @Test
    fun `legacy v8 backup JSON without mediaProgress or preferences decodes cleanly`() {
        val legacyV8Json = """
            {
              "formatVersion": 8,
              "exportedAtMs": 1700000000000,
              "knowledge": [],
              "minedCards": []
            }
        """.trimIndent()
        val decoded = json.decodeFromString<KnowledgeBackupSnapshot>(legacyV8Json)
        assertEquals(8, decoded.formatVersion)
        assertTrue(decoded.mediaProgress.isEmpty())
        assertNull(decoded.preferences)
    }
}
