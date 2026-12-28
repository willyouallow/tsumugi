package org.tsumugi.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TsumugiAudioHelpersTest {

    @Test
    fun `normalizeForHash strips spaces and brackets and normalizes ASCII punctuation`() {
        assertEquals("こんにちは？", TsumugiAudioEngine.normalizeForHash(" 「こんにちは」 ? "))
        assertEquals("おはよう！", TsumugiAudioEngine.normalizeForHash("　お は よ う !"))
    }

    @Test
    fun `sha256Prefix12 produces stable 12-char lowercase hex prefix`() {
        val h1 = TsumugiAudioEngine.sha256Prefix12("おはようございます。")
        val h2 = TsumugiAudioEngine.sha256Prefix12("おはようございます。")
        assertEquals(12, h1.length)
        assertEquals(h1, h2)
    }

    @Test
    fun `resolveAssetAudioKey extracts asset prefix and prefers explicit key`() {
        assertEquals("dlg_n5_01_01", TsumugiAudioEngine.resolveAssetAudioKey(null, "asset:dlg_n5_01_01"))
        assertEquals("explicit_key", TsumugiAudioEngine.resolveAssetAudioKey("explicit_key", "asset:dlg_n5_01_01"))
        assertNull(TsumugiAudioEngine.resolveAssetAudioKey(null, "/data/file.m4a"))
        assertNull(TsumugiAudioEngine.resolveAssetAudioKey("  ", "asset:  "))
    }

    @Test
    fun `clampSpeechRate enforces safe bounds`() {
        assertEquals(0.55f, TsumugiAudioEngine.clampSpeechRate(0.1f), 1e-4f)
        assertEquals(1.45f, TsumugiAudioEngine.clampSpeechRate(3.0f), 1e-4f)
        assertEquals(0.95f, TsumugiAudioEngine.clampSpeechRate(0.95f), 1e-4f)
    }
}
