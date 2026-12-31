package org.tsumugi.core.knowledge

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.tsumugi.core.model.AppThemeMode
import org.tsumugi.core.model.FuriganaMode
import org.tsumugi.core.model.GhostReviewMode
import org.tsumugi.core.model.ReaderOrientation
import org.tsumugi.core.model.RomajiMode
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

private val Context.tsumugiPrefs by preferencesDataStore(name = "tsumugi_prefs")

/**
 * Hardware-backed AndroidKeyStore AES-256-GCM helper for encrypting optional BYOK AI keys
 * and WebDAV passwords at rest in Preferences DataStore.
 *
 * Each secret uses its own isolated KeyStore alias (`tsumugi_secret_<slot>_v2`), so an
 * unrecoverable key error on one secret can NEVER invalidate or wipe another secret's key.
 * Ciphertext format: `"enc:v2:<slot>:<base64(12-byte-iv || ciphertext+128bit-tag)>"`.
 * Legacy `"enc:v1:<base64>"` entries encrypted under the old shared alias decrypt transparently
 * (read-only) and upgrade automatically to per-slot `enc:v2:` on next save.
 */
internal enum class SecretSlot(val tag: String, val keyAlias: String) {
    AI_API_KEY("ai", "tsumugi_secret_ai_v2"),
    WEBDAV_PASS("webdav", "tsumugi_secret_webdav_v2"),
}

internal interface SecretKeyProvider {
    fun getOrCreateKey(alias: String, forceRecreate: Boolean): SecretKey?
    fun getExistingKey(alias: String): SecretKey?
}

internal class SecretBoxEngine(
    private val keyProvider: SecretKeyProvider,
    private val base64Encode: (ByteArray) -> String,
    private val base64Decode: (String) -> ByteArray,
) {
    private val decryptCache = ConcurrentHashMap<String, String>()

    fun encrypt(slot: SecretSlot, plaintext: String): String {
        val prefix = "$PREFIX_V2${slot.tag}:"
        if (plaintext.isEmpty()) {
            evictCacheForPrefix(prefix)
            return ""
        }
        if (plaintext.startsWith(prefix)) return plaintext

        fun seal(key: SecretKey): String {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ct = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + ct.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ct, 0, combined, iv.size, ct.size)
            return prefix + base64Encode(combined)
        }

        val firstKey = keyProvider.getOrCreateKey(slot.keyAlias, forceRecreate = false)
            ?: throw IllegalStateException("KeyStore unavailable; refusing to persist secret in plaintext")
        val sealed = runCatching { seal(firstKey) }.getOrElse {
            // Only recreate THIS slot's isolated key alias; other slots remain completely untouched.
            evictCacheForPrefix(prefix)
            val freshKey = keyProvider.getOrCreateKey(slot.keyAlias, forceRecreate = true)
                ?: throw IllegalStateException("KeyStore key recreation failed for slot ${slot.tag}")
            seal(freshKey)
        }
        evictCacheForPrefix(prefix)
        decryptCache[sealed] = plaintext
        return sealed
    }

    fun decrypt(slot: SecretSlot, stored: String?): String {
        if (stored.isNullOrEmpty()) return ""
        val v2Prefix = "$PREFIX_V2${slot.tag}:"
        val (alias, encodedPayload) = when {
            stored.startsWith(v2Prefix) -> slot.keyAlias to stored.removePrefix(v2Prefix)
            stored.startsWith(PREFIX_V1) -> LEGACY_KEY_ALIAS to stored.removePrefix(PREFIX_V1)
            stored.startsWith(PREFIX_V2) -> return "" // Wrong slot ciphertext — refuse cross-slot read
            else -> return stored // Legacy plaintext entry
        }
        decryptCache[stored]?.let { return it }
        val decrypted = runCatching {
            val key = keyProvider.getExistingKey(alias) ?: return ""
            val payload = base64Decode(encodedPayload)
            if (payload.size <= IV_LENGTH_BYTES) return ""
            val iv = payload.copyOfRange(0, IV_LENGTH_BYTES)
            val ct = payload.copyOfRange(IV_LENGTH_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ct), StandardCharsets.UTF_8)
        }.getOrDefault("")
        if (decrypted.isNotEmpty()) {
            decryptCache[stored] = decrypted
        }
        return decrypted
    }

    private fun evictCacheForPrefix(prefix: String) {
        val iter = decryptCache.keys.iterator()
        while (iter.hasNext()) {
            if (iter.next().startsWith(prefix)) iter.remove()
        }
    }

    companion object {
        const val LEGACY_KEY_ALIAS = "tsumugi_prefs_secret_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIX_V1 = "enc:v1:"
        const val PREFIX_V2 = "enc:v2:"
        const val IV_LENGTH_BYTES = 12
        const val TAG_LENGTH_BITS = 128
    }
}

internal object KeystoreSecretBox {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"

    private val provider = object : SecretKeyProvider {
        @Synchronized
        override fun getOrCreateKey(alias: String, forceRecreate: Boolean): SecretKey? = runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (forceRecreate) {
                runCatching { ks.deleteEntry(alias) }
            } else {
                val existing = try {
                    ks.getKey(alias, null) as? SecretKey
                } catch (_: UnrecoverableKeyException) {
                    runCatching { ks.deleteEntry(alias) }
                    null
                }
                if (existing != null) return existing
            }
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            kg.init(spec)
            kg.generateKey()
        }.getOrNull()

        @Synchronized
        override fun getExistingKey(alias: String): SecretKey? = runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            ks.getKey(alias, null) as? SecretKey
        }.getOrNull()
    }

    private val engine = SecretBoxEngine(
        keyProvider = provider,
        base64Encode = { bytes -> Base64.encodeToString(bytes, Base64.NO_WRAP) },
        base64Decode = { str -> Base64.decode(str, Base64.NO_WRAP) },
    )

    fun encrypt(slot: SecretSlot, plaintext: String): String = engine.encrypt(slot, plaintext)
    fun decrypt(slot: SecretSlot, stored: String?): String = engine.decrypt(slot, stored)
}

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.WASHI_LIGHT,
    val readerOrientation: ReaderOrientation = ReaderOrientation.HORIZONTAL_TB,
    val furiganaMode: FuriganaMode = FuriganaMode.SMART_ADAPTIVE,
    val readerFontSizeSp: Int = 20,
    val highlightIPlusOne: Boolean = true,
    val aiEnabled: Boolean = false,
    val aiEndpointUrl: String = "https://generativelanguage.googleapis.com/v1beta/openai",
    val aiApiKey: String = "",
    val aiModelName: String = "gemini-2.5-flash",
    val lastOpenedMediaId: String? = null,
    val autoPlayCardAudio: Boolean = true,
    val ttsSpeed: Float = 0.95f,
    val webDavUrl: String = "",
    val webDavUser: String = "",
    val webDavPass: String = "",
    val jpdbBottomUpKanji: Boolean = true,
    val dailyNewCardLimit: Int = 20,
    val dailyReviewCap: Int = 100, // 0 = unlimited; default 100 prevents backlog burnout
    val vacationModeEnabled: Boolean = false,
    val vacationStartedEpochMs: Long = 0L,
    val studyGoal: String = "jlpt", // travel | anime | jlpt | reading
    val dailyMinutesBudget: Int = 20, // 10 | 20 | 40
    val onboardingCompleted: Boolean = false,
    val desiredRetention: Double = 0.90,
    val learnAheadMinutes: Int = 20,
    val ghostReviewMode: GhostReviewMode = GhostReviewMode.REVIEWS_ONLY,
    val romajiMode: RomajiMode = RomajiMode.AUTO,
    val kanaGateSkipped: Boolean = false,
    val courseDailyWords: Int = 10,
    val courseDailyKanji: Int = 3,
    val courseDailyGrammar: Int = 2,
    val pitchColorEnabled: Boolean = false,
    val srsReminderEnabled: Boolean = false,
    val srsReminderHour: Int = 19,
    val webDavAutoSyncEnabled: Boolean = false,
) {
    fun toBackupPreferences(): PreferencesBackup = PreferencesBackup(
        themeMode = themeMode.name,
        readerOrientation = readerOrientation.name,
        furiganaMode = furiganaMode.name,
        readerFontSizeSp = readerFontSizeSp,
        highlightIPlusOne = highlightIPlusOne,
        dailyNewCardLimit = dailyNewCardLimit,
        dailyReviewCap = dailyReviewCap,
        studyGoal = studyGoal,
        dailyMinutesBudget = dailyMinutesBudget,
        desiredRetention = desiredRetention,
        kanaGateSkipped = kanaGateSkipped,
        courseDailyWords = courseDailyWords,
        courseDailyKanji = courseDailyKanji,
        courseDailyGrammar = courseDailyGrammar,
        pitchColorEnabled = pitchColorEnabled,
        srsReminderEnabled = srsReminderEnabled,
        srsReminderHour = srsReminderHour,
    )

    override fun toString(): String =
        "UserPreferences(themeMode=$themeMode, readerOrientation=$readerOrientation, furiganaMode=$furiganaMode, " +
            "readerFontSizeSp=$readerFontSizeSp, highlightIPlusOne=$highlightIPlusOne, aiEnabled=$aiEnabled, " +
            "aiEndpointUrl=$aiEndpointUrl, aiApiKey=${if (aiApiKey.isBlank()) "" else "***"}, aiModelName=$aiModelName, " +
            "webDavUrl=$webDavUrl, webDavUser=$webDavUser, webDavPass=${if (webDavPass.isBlank()) "" else "***"}, " +
            "dailyNewCardLimit=$dailyNewCardLimit, dailyReviewCap=$dailyReviewCap, studyGoal=$studyGoal, " +
            "dailyMinutesBudget=$dailyMinutesBudget, desiredRetention=$desiredRetention, " +
            "srsReminderEnabled=$srsReminderEnabled, srsReminderHour=$srsReminderHour, webDavAutoSyncEnabled=$webDavAutoSyncEnabled)"
}

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val READER_ORIENTATION = stringPreferencesKey("reader_orientation")
        val FURIGANA_MODE = stringPreferencesKey("furigana_mode")
        val READER_FONT_SIZE = intPreferencesKey("reader_font_size")
        val HIGHLIGHT_I_PLUS_ONE = booleanPreferencesKey("highlight_i_plus_one")
        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val AI_ENDPOINT = stringPreferencesKey("ai_endpoint")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val LAST_MEDIA_ID = stringPreferencesKey("last_media_id")
        val AUTO_PLAY_AUDIO = booleanPreferencesKey("auto_play_card_audio")
        val TTS_SPEED = floatPreferencesKey("tts_speed")
        val WEBDAV_URL = stringPreferencesKey("webdav_url")
        val WEBDAV_USER = stringPreferencesKey("webdav_user")
        val WEBDAV_PASS = stringPreferencesKey("webdav_pass")
        val JPDB_BOTTOM_UP = booleanPreferencesKey("jpdb_bottom_up_kanji")
        val DAILY_NEW_LIMIT = intPreferencesKey("daily_new_card_limit")
        val DAILY_REVIEW_CAP = intPreferencesKey("daily_review_cap")
        val VACATION_MODE_ENABLED = booleanPreferencesKey("vacation_mode_enabled")
        val VACATION_STARTED_MS = longPreferencesKey("vacation_started_ms")
        val STUDY_GOAL = stringPreferencesKey("study_goal")
        val DAILY_MINUTES_BUDGET = intPreferencesKey("daily_minutes_budget")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DESIRED_RETENTION = doublePreferencesKey("desired_retention")
        val LEARN_AHEAD_MINUTES = intPreferencesKey("learn_ahead_minutes")
        val GHOST_REVIEW_MODE = stringPreferencesKey("ghost_review_mode")
        val ROMAJI_MODE = stringPreferencesKey("romaji_mode")
        val KANA_GATE_SKIPPED = booleanPreferencesKey("kana_gate_skipped")
        val COURSE_DAILY_WORDS = intPreferencesKey("course_daily_words")
        val COURSE_DAILY_KANJI = intPreferencesKey("course_daily_kanji")
        val COURSE_DAILY_GRAMMAR = intPreferencesKey("course_daily_grammar")
        val PITCH_COLOR_ENABLED = booleanPreferencesKey("pitch_color_enabled")
        val SRS_REMINDER_ENABLED = booleanPreferencesKey("srs_reminder_enabled")
        val SRS_REMINDER_HOUR = intPreferencesKey("srs_reminder_hour")
        val WEBDAV_AUTO_SYNC = booleanPreferencesKey("webdav_auto_sync_enabled")
    }

    val preferences: Flow<UserPreferences> = context.tsumugiPrefs.data.map { p ->
        UserPreferences(
            themeMode = runCatching {
                AppThemeMode.valueOf(p[Keys.THEME_MODE] ?: AppThemeMode.WASHI_LIGHT.name)
            }.getOrDefault(AppThemeMode.WASHI_LIGHT),
            readerOrientation = runCatching {
                ReaderOrientation.valueOf(p[Keys.READER_ORIENTATION] ?: ReaderOrientation.HORIZONTAL_TB.name)
            }.getOrDefault(ReaderOrientation.HORIZONTAL_TB),
            furiganaMode = runCatching {
                FuriganaMode.valueOf(p[Keys.FURIGANA_MODE] ?: FuriganaMode.SMART_ADAPTIVE.name)
            }.getOrDefault(FuriganaMode.SMART_ADAPTIVE),
            readerFontSizeSp = p[Keys.READER_FONT_SIZE] ?: 20,
            highlightIPlusOne = p[Keys.HIGHLIGHT_I_PLUS_ONE] ?: true,
            aiEnabled = p[Keys.AI_ENABLED] ?: false,
            aiEndpointUrl = p[Keys.AI_ENDPOINT] ?: "https://generativelanguage.googleapis.com/v1beta/openai",
            aiApiKey = KeystoreSecretBox.decrypt(SecretSlot.AI_API_KEY, p[Keys.AI_API_KEY]),
            aiModelName = p[Keys.AI_MODEL] ?: "gemini-2.5-flash",
            lastOpenedMediaId = p[Keys.LAST_MEDIA_ID],
            autoPlayCardAudio = p[Keys.AUTO_PLAY_AUDIO] ?: true,
            ttsSpeed = p[Keys.TTS_SPEED] ?: 0.95f,
            webDavUrl = p[Keys.WEBDAV_URL] ?: "",
            webDavUser = p[Keys.WEBDAV_USER] ?: "",
            webDavPass = KeystoreSecretBox.decrypt(SecretSlot.WEBDAV_PASS, p[Keys.WEBDAV_PASS]),
            jpdbBottomUpKanji = p[Keys.JPDB_BOTTOM_UP] ?: true,
            dailyNewCardLimit = p[Keys.DAILY_NEW_LIMIT] ?: 20,
            dailyReviewCap = (p[Keys.DAILY_REVIEW_CAP] ?: 100).coerceIn(0, 500),
            vacationModeEnabled = p[Keys.VACATION_MODE_ENABLED] ?: false,
            vacationStartedEpochMs = p[Keys.VACATION_STARTED_MS] ?: 0L,
            studyGoal = p[Keys.STUDY_GOAL] ?: "jlpt",
            dailyMinutesBudget = (p[Keys.DAILY_MINUTES_BUDGET] ?: 20).coerceIn(5, 120),
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            desiredRetention = (p[Keys.DESIRED_RETENTION] ?: 0.90).coerceIn(0.80, 0.97),
            learnAheadMinutes = (p[Keys.LEARN_AHEAD_MINUTES] ?: 20).coerceIn(0, 60),
            ghostReviewMode = runCatching {
                GhostReviewMode.valueOf(p[Keys.GHOST_REVIEW_MODE] ?: GhostReviewMode.REVIEWS_ONLY.name)
            }.getOrDefault(GhostReviewMode.REVIEWS_ONLY),
            romajiMode = runCatching {
                RomajiMode.valueOf(p[Keys.ROMAJI_MODE] ?: RomajiMode.AUTO.name)
            }.getOrDefault(RomajiMode.AUTO),
            kanaGateSkipped = p[Keys.KANA_GATE_SKIPPED] ?: false,
            courseDailyWords = (p[Keys.COURSE_DAILY_WORDS] ?: 10).coerceIn(3, 30),
            courseDailyKanji = (p[Keys.COURSE_DAILY_KANJI] ?: 3).coerceIn(1, 10),
            courseDailyGrammar = (p[Keys.COURSE_DAILY_GRAMMAR] ?: 2).coerceIn(1, 8),
            pitchColorEnabled = p[Keys.PITCH_COLOR_ENABLED] ?: false,
            srsReminderEnabled = p[Keys.SRS_REMINDER_ENABLED] ?: false,
            srsReminderHour = (p[Keys.SRS_REMINDER_HOUR] ?: 19).coerceIn(7, 22),
            webDavAutoSyncEnabled = p[Keys.WEBDAV_AUTO_SYNC] ?: false,
        )
    }

    suspend fun setSrsReminder(enabled: Boolean, hour: Int) {
        context.tsumugiPrefs.edit {
            it[Keys.SRS_REMINDER_ENABLED] = enabled
            it[Keys.SRS_REMINDER_HOUR] = hour.coerceIn(7, 22)
        }
    }

    suspend fun setWebDavAutoSyncEnabled(enabled: Boolean) {
        context.tsumugiPrefs.edit { it[Keys.WEBDAV_AUTO_SYNC] = enabled }
    }

    suspend fun applyBackupPreferences(backup: PreferencesBackup) {
        context.tsumugiPrefs.edit {
            runCatching { AppThemeMode.valueOf(backup.themeMode) }.getOrNull()?.let { m -> it[Keys.THEME_MODE] = m.name }
            runCatching { ReaderOrientation.valueOf(backup.readerOrientation) }.getOrNull()?.let { o -> it[Keys.READER_ORIENTATION] = o.name }
            runCatching { FuriganaMode.valueOf(backup.furiganaMode) }.getOrNull()?.let { f -> it[Keys.FURIGANA_MODE] = f.name }
            it[Keys.READER_FONT_SIZE] = backup.readerFontSizeSp.coerceIn(14, 34)
            it[Keys.HIGHLIGHT_I_PLUS_ONE] = backup.highlightIPlusOne
            it[Keys.DAILY_NEW_LIMIT] = backup.dailyNewCardLimit.coerceIn(5, 50)
            it[Keys.DAILY_REVIEW_CAP] = backup.dailyReviewCap.coerceIn(0, 500)
            it[Keys.STUDY_GOAL] = backup.studyGoal
            it[Keys.DAILY_MINUTES_BUDGET] = backup.dailyMinutesBudget.coerceIn(5, 120)
            it[Keys.DESIRED_RETENTION] = backup.desiredRetention.coerceIn(0.80, 0.97)
            it[Keys.KANA_GATE_SKIPPED] = backup.kanaGateSkipped
            it[Keys.COURSE_DAILY_WORDS] = backup.courseDailyWords.coerceIn(3, 30)
            it[Keys.COURSE_DAILY_KANJI] = backup.courseDailyKanji.coerceIn(1, 10)
            it[Keys.COURSE_DAILY_GRAMMAR] = backup.courseDailyGrammar.coerceIn(1, 8)
            it[Keys.PITCH_COLOR_ENABLED] = backup.pitchColorEnabled
            it[Keys.SRS_REMINDER_ENABLED] = backup.srsReminderEnabled
            it[Keys.SRS_REMINDER_HOUR] = backup.srsReminderHour.coerceIn(7, 22)
        }
    }

    suspend fun setPitchColorEnabled(enabled: Boolean) {
        context.tsumugiPrefs.edit { it[Keys.PITCH_COLOR_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.tsumugiPrefs.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReaderOrientation(orientation: ReaderOrientation) {
        context.tsumugiPrefs.edit { it[Keys.READER_ORIENTATION] = orientation.name }
    }

    suspend fun setFuriganaMode(mode: FuriganaMode) {
        context.tsumugiPrefs.edit { it[Keys.FURIGANA_MODE] = mode.name }
    }

    suspend fun setReaderFontSize(sp: Int) {
        context.tsumugiPrefs.edit { it[Keys.READER_FONT_SIZE] = sp.coerceIn(14, 34) }
    }

    suspend fun setHighlightIPlusOne(enabled: Boolean) {
        context.tsumugiPrefs.edit { it[Keys.HIGHLIGHT_I_PLUS_ONE] = enabled }
    }

    suspend fun setAiConfig(enabled: Boolean, endpointUrl: String, apiKey: String, model: String) {
        context.tsumugiPrefs.edit {
            it[Keys.AI_ENABLED] = enabled
            it[Keys.AI_ENDPOINT] = endpointUrl.trim()
            it[Keys.AI_API_KEY] = KeystoreSecretBox.encrypt(SecretSlot.AI_API_KEY, apiKey.trim())
            it[Keys.AI_MODEL] = model.trim()
        }
    }

    suspend fun setLastOpenedMediaId(id: String) {
        context.tsumugiPrefs.edit { it[Keys.LAST_MEDIA_ID] = id }
    }

    suspend fun setAudioSettings(autoPlayCardAudio: Boolean, ttsSpeed: Float) {
        context.tsumugiPrefs.edit {
            it[Keys.AUTO_PLAY_AUDIO] = autoPlayCardAudio
            it[Keys.TTS_SPEED] = ttsSpeed.coerceIn(0.6f, 1.4f)
        }
    }

    suspend fun setJpdbBottomUpKanji(enabled: Boolean) {
        context.tsumugiPrefs.edit { it[Keys.JPDB_BOTTOM_UP] = enabled }
    }

    suspend fun setDailyNewCardLimit(limit: Int) {
        context.tsumugiPrefs.edit { it[Keys.DAILY_NEW_LIMIT] = limit.coerceIn(5, 50) }
    }

    suspend fun setDailyReviewCap(cap: Int) {
        context.tsumugiPrefs.edit { it[Keys.DAILY_REVIEW_CAP] = cap.coerceIn(0, 500) }
    }

    suspend fun setVacationMode(enabled: Boolean, startedAtMs: Long = System.currentTimeMillis()) {
        context.tsumugiPrefs.edit {
            it[Keys.VACATION_MODE_ENABLED] = enabled
            it[Keys.VACATION_STARTED_MS] = if (enabled) startedAtMs else 0L
        }
    }

    /** Configures study goal and daily time budget (10/20/40 min), auto-tuning Course Drip & SRS caps. */
    suspend fun setStudyProfile(goal: String, dailyMinutes: Int) {
        val (words, kanji, grammar, newLim, revCap) = when {
            dailyMinutes <= 12 -> PacePreset(5, 2, 1, 8, 50)
            dailyMinutes >= 35 -> PacePreset(15, 5, 3, 20, 140)
            else -> PacePreset(10, 3, 2, 12, 90)
        }
        context.tsumugiPrefs.edit {
            it[Keys.STUDY_GOAL] = goal
            it[Keys.DAILY_MINUTES_BUDGET] = dailyMinutes.coerceIn(5, 120)
            it[Keys.COURSE_DAILY_WORDS] = words
            it[Keys.COURSE_DAILY_KANJI] = kanji
            it[Keys.COURSE_DAILY_GRAMMAR] = grammar
            it[Keys.DAILY_NEW_LIMIT] = newLim
            it[Keys.DAILY_REVIEW_CAP] = revCap
        }
    }

    private data class PacePreset(
        val words: Int,
        val kanji: Int,
        val grammar: Int,
        val newLimit: Int,
        val reviewCap: Int,
    )

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.tsumugiPrefs.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setDesiredRetention(retention: Double) {
        context.tsumugiPrefs.edit { it[Keys.DESIRED_RETENTION] = retention.coerceIn(0.80, 0.97) }
    }

    suspend fun setLearnAheadMinutes(minutes: Int) {
        context.tsumugiPrefs.edit { it[Keys.LEARN_AHEAD_MINUTES] = minutes.coerceIn(0, 60) }
    }

    suspend fun setGhostReviewMode(mode: GhostReviewMode) {
        context.tsumugiPrefs.edit { it[Keys.GHOST_REVIEW_MODE] = mode.name }
    }

    suspend fun setRomajiMode(mode: RomajiMode) {
        context.tsumugiPrefs.edit { it[Keys.ROMAJI_MODE] = mode.name }
    }

    suspend fun setKanaGateSkipped(skipped: Boolean) {
        context.tsumugiPrefs.edit { it[Keys.KANA_GATE_SKIPPED] = skipped }
    }

    suspend fun setCourseDripLimits(words: Int, kanji: Int, grammar: Int) {
        context.tsumugiPrefs.edit {
            it[Keys.COURSE_DAILY_WORDS] = words.coerceIn(3, 30)
            it[Keys.COURSE_DAILY_KANJI] = kanji.coerceIn(1, 10)
            it[Keys.COURSE_DAILY_GRAMMAR] = grammar.coerceIn(1, 8)
        }
    }

    suspend fun setWebDavConfig(url: String, user: String, pass: String) {
        context.tsumugiPrefs.edit {
            it[Keys.WEBDAV_URL] = url.trim()
            it[Keys.WEBDAV_USER] = user.trim()
            it[Keys.WEBDAV_PASS] = KeystoreSecretBox.encrypt(SecretSlot.WEBDAV_PASS, pass)
        }
    }
}
