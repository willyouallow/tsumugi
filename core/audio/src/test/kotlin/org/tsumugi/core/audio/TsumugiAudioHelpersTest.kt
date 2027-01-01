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

    @Test
    fun `katakanaToHiragana normalizes katakana syllables and words`() {
        assertEquals("あ", TsumugiAudioEngine.katakanaToHiragana("ア"))
        assertEquals("あいす", TsumugiAudioEngine.katakanaToHiragana("アイス"))
        assertEquals("コーヒー".replace("コーヒー", "こーひー"), TsumugiAudioEngine.katakanaToHiragana("コーヒー"))
        assertEquals("食べる", TsumugiAudioEngine.katakanaToHiragana("食べる"))
    }

    @Test
    fun `resolveAudioPackFilename resolves expression_reading, katakana fallback, and hash`() {
        val hashCat = TsumugiAudioEngine.sha256Prefix12(TsumugiAudioEngine.normalizeForHash("猫"))
        val manifest = TsumugiAudioEngine.AudioPackManifest(
            packId = "tsumugi-vocab-kana-audio-v1",
            clipCount = 2,
            kanaClipCount = 1,
            byStem = mapOf(
                "食べる_たべる" to "v_0001.ogg",
                "あ" to "k_0001.ogg",
            ),
            byHash = mapOf(
                hashCat to "v_0002.ogg",
            ),
        )
        org.junit.Assert.assertTrue(manifest.isStudioVocabPack)
        assertEquals("v_0001.ogg", TsumugiAudioEngine.resolveAudioPackFilename(manifest, "食べる", "たべる"))
        assertEquals("k_0001.ogg", TsumugiAudioEngine.resolveAudioPackFilename(manifest, "ア", ""))
        assertEquals("v_0002.ogg", TsumugiAudioEngine.resolveAudioPackFilename(manifest, "「猫」", ""))
        assertNull(TsumugiAudioEngine.resolveAudioPackFilename(manifest, "未知語", "みちご"))
    }

    @Test
    fun `StudioAudioPackDownloader enforces trusted release URL and 64-hex SHA256`() {
        org.junit.Assert.assertTrue(
            StudioAudioPackDownloader.isTrustedPackUrl(StudioAudioPackDownloader.VOCAB_KANA_AUDIO_PACK_URL)
        )
        org.junit.Assert.assertFalse(
            StudioAudioPackDownloader.isTrustedPackUrl("http://evil.example/pack.zip")
        )
        val hexRegex = Regex("^[0-9a-f]{64}$")
        org.junit.Assert.assertTrue(hexRegex.matches(StudioAudioPackDownloader.SHA256_VOCAB_KANA_AUDIO_PACK))
        org.junit.Assert.assertNotEquals(
            "0".repeat(64),
            StudioAudioPackDownloader.SHA256_VOCAB_KANA_AUDIO_PACK,
        )
        org.junit.Assert.assertTrue(
            StudioAudioPackDownloader.verifySha256(
                StudioAudioPackDownloader.SHA256_VOCAB_KANA_AUDIO_PACK.uppercase(),
                StudioAudioPackDownloader.SHA256_VOCAB_KANA_AUDIO_PACK,
            )
        )
        org.junit.Assert.assertFalse(StudioAudioPackDownloader.verifySha256("short", "short"))
    }
}
