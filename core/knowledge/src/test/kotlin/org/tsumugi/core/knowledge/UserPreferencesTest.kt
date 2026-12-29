package org.tsumugi.core.knowledge

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserPreferencesTest {

    @Test
    fun `toString masks aiApiKey and webDavPass secrets`() {
        val prefs = UserPreferences(
            aiEnabled = true,
            aiApiKey = "sk-super-secret-api-key-999",
            webDavUser = "alice",
            webDavPass = "hunter2-super-secret",
        )
        val rendered = prefs.toString()
        assertFalse(rendered.contains("sk-super-secret-api-key-999"))
        assertFalse(rendered.contains("hunter2-super-secret"))
        assertTrue(rendered.contains("aiApiKey=***"))
        assertTrue(rendered.contains("webDavPass=***"))
    }
}
