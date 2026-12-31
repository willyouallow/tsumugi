package org.tsumugi.core.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseCheckerTest {

    @Test
    fun `isNewerVersion compares semver cleanly and ignores v prefix or debug suffix`() {
        assertTrue(GitHubReleaseChecker.isNewerVersion("v6.5.0", "6.4.1"))
        assertTrue(GitHubReleaseChecker.isNewerVersion("v6.5.0", "6.4.1-debug"))
        assertTrue(GitHubReleaseChecker.isNewerVersion("v7.0.0", "6.9.9"))
        assertFalse(GitHubReleaseChecker.isNewerVersion("v6.5.0", "6.5.0"))
        assertFalse(GitHubReleaseChecker.isNewerVersion("v6.5.0", "6.5.0-debug"))
        assertFalse(GitHubReleaseChecker.isNewerVersion("v6.4.1", "6.5.0"))
    }

    @Test
    fun `parseReleasePayload detects available update and extracts APK asset URL`() {
        val sample = """
            {
              "tag_name": "v6.6.0",
              "html_url": "https://github.com/willyouallow/tsumugi/releases/tag/v6.6.0",
              "body": "## Tsumugi v6.6.0\n- Новые функции",
              "assets": [
                {"name": "SHA256SUMS.txt", "browser_download_url": "https://example.com/SHA256SUMS.txt"},
                {"name": "Tsumugi-v6.6.0-arm64-v8a.apk", "browser_download_url": "https://example.com/Tsumugi-v6.6.0-arm64-v8a.apk"}
              ]
            }
        """.trimIndent()
        val result = GitHubReleaseChecker.parseReleasePayload(sample, "6.5.0")
        assertTrue(result is ReleaseCheckResult.UpdateAvailable)
        val avail = result as ReleaseCheckResult.UpdateAvailable
        assertEquals("6.6.0", avail.latestVersion)
        assertEquals("https://example.com/Tsumugi-v6.6.0-arm64-v8a.apk", avail.apkDownloadUrl)
        assertTrue(avail.notesExcerpt.contains("Tsumugi v6.6.0"))

        val same = GitHubReleaseChecker.parseReleasePayload(sample, "6.6.0")
        assertTrue(same is ReleaseCheckResult.UpToDate)
    }
}
