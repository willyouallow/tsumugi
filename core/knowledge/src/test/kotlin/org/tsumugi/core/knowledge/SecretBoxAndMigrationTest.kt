package org.tsumugi.core.knowledge

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class SecretBoxAndMigrationTest {

    private class FakeKeyProvider : SecretKeyProvider {
        val keys = mutableMapOf<String, SecretKey>()
        val brokenAliases = mutableSetOf<String>()

        private fun genKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

        override fun getOrCreateKey(alias: String, forceRecreate: Boolean): SecretKey? {
            if (forceRecreate) {
                brokenAliases.remove(alias)
                keys[alias] = genKey()
                return keys[alias]
            }
            if (alias in brokenAliases) {
                // Return a SecretKey stub whose encoding triggers Cipher.init failure
                return object : SecretKey {
                    override fun getAlgorithm() = "BROKEN"
                    override fun getFormat() = "RAW"
                    override fun getEncoded() = ByteArray(0)
                }
            }
            return keys.getOrPut(alias) { genKey() }
        }

        override fun getExistingKey(alias: String): SecretKey? = keys[alias]
    }

    private fun newEngine(provider: FakeKeyProvider) = SecretBoxEngine(
        keyProvider = provider,
        base64Encode = { Base64.getEncoder().encodeToString(it) },
        base64Decode = { Base64.getDecoder().decode(it) },
    )

    @Test
    fun `recreating AI key alias never invalidates WebDAV password key`() {
        val provider = FakeKeyProvider()
        val engine = newEngine(provider)

        val aiCt = engine.encrypt(SecretSlot.AI_API_KEY, "sk-test-ai-secret")
        val davCt = engine.encrypt(SecretSlot.WEBDAV_PASS, "super-webdav-pass")

        assertTrue(aiCt.startsWith("enc:v2:ai:"))
        assertTrue(davCt.startsWith("enc:v2:webdav:"))
        assertEquals("sk-test-ai-secret", engine.decrypt(SecretSlot.AI_API_KEY, aiCt))
        assertEquals("super-webdav-pass", engine.decrypt(SecretSlot.WEBDAV_PASS, davCt))

        // Simulate a corrupted AI key requiring forced recreation on next save
        val oldDavKey = provider.keys[SecretSlot.WEBDAV_PASS.keyAlias]
        provider.brokenAliases.add(SecretSlot.AI_API_KEY.keyAlias)
        val rotatedAiCt = engine.encrypt(SecretSlot.AI_API_KEY, "sk-rotated-ai-secret")

        assertEquals("sk-rotated-ai-secret", engine.decrypt(SecretSlot.AI_API_KEY, rotatedAiCt))
        // WebDAV key alias MUST be untouched and existing ciphertext MUST still decrypt!
        assertEquals(oldDavKey, provider.keys[SecretSlot.WEBDAV_PASS.keyAlias])
        val freshReader = newEngine(provider) // no decrypt cache
        assertEquals("super-webdav-pass", freshReader.decrypt(SecretSlot.WEBDAV_PASS, davCt))
    }

    @Test
    fun `cross-slot decryption is rejected and legacy v1 ciphertext remains readable`() {
        val provider = FakeKeyProvider()
        val engine = newEngine(provider)

        val aiCt = engine.encrypt(SecretSlot.AI_API_KEY, "sk-only-ai")
        assertEquals("", engine.decrypt(SecretSlot.WEBDAV_PASS, aiCt))

        // Manually build a legacy enc:v1 ciphertext encrypted with LEGACY_KEY_ALIAS
        val legacyKey = provider.getOrCreateKey(SecretBoxEngine.LEGACY_KEY_ALIAS, forceRecreate = false)!!
        val cipher = Cipher.getInstance(SecretBoxEngine.TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, legacyKey)
        val iv = cipher.iv
        val ct = cipher.doFinal("legacy-password".toByteArray(Charsets.UTF_8))
        val combined = iv + ct
        val legacyStored = SecretBoxEngine.PREFIX_V1 + Base64.getEncoder().encodeToString(combined)

        assertEquals("legacy-password", engine.decrypt(SecretSlot.WEBDAV_PASS, legacyStored))
        // Legacy plaintext passthrough
        assertEquals("plain-old", engine.decrypt(SecretSlot.AI_API_KEY, "plain-old"))
    }

    @Test
    fun `Room migrations 2 through 8 execute valid SQL and migration 7 to 8 drops zen_garden`() {
        val executed = mutableListOf<String>()
        val proxyDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executed.add(args[0].toString())
            }
            null
        } as SupportSQLiteDatabase

        val migrations = listOf(
            TsumugiUserDatabase.MIGRATION_2_3,
            TsumugiUserDatabase.MIGRATION_3_4,
            TsumugiUserDatabase.MIGRATION_4_5,
            TsumugiUserDatabase.MIGRATION_5_6,
            TsumugiUserDatabase.MIGRATION_6_7,
            TsumugiUserDatabase.MIGRATION_7_8,
        )
        // Verify contiguous version chain 2 -> 3 -> 4 -> 5 -> 6 -> 7 -> 8
        for (i in migrations.indices) {
            assertEquals(2 + i, migrations[i].startVersion)
            assertEquals(3 + i, migrations[i].endVersion)
            migrations[i].migrate(proxyDb)
        }
        assertTrue(executed.any { it.contains("CREATE TABLE IF NOT EXISTS book_chapters") })
        assertTrue(executed.any { it.contains("CREATE TABLE IF NOT EXISTS completed_lessons") })
        assertTrue(executed.any { it.contains("CREATE TABLE IF NOT EXISTS course_queue") })
        assertTrue(executed.any { it.contains("CREATE TABLE IF NOT EXISTS undone_reviews") })
        assertEquals("DROP TABLE IF EXISTS zen_garden", executed.last().trim())
        assertNotEquals(0, executed.size)
    }
}
