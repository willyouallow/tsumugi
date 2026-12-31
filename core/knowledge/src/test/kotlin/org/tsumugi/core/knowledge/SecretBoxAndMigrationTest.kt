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
    fun `Room migrations 2 through 8 execute on real SQLite and match exported 8_json schema`() {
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
        for (i in migrations.indices) {
            assertEquals(2 + i, migrations[i].startVersion)
            assertEquals(3 + i, migrations[i].endVersion)
            migrations[i].migrate(proxyDb)
        }
        assertNotEquals(0, executed.size)

        val schemaCandidates = listOf(
            java.io.File("schemas/org.tsumugi.core.knowledge.TsumugiUserDatabase/8.json"),
            java.io.File("core/knowledge/schemas/org.tsumugi.core.knowledge.TsumugiUserDatabase/8.json"),
        )
        val schemaFile = schemaCandidates.firstOrNull { it.isFile }
            ?: error("Exported 8.json schema not found")

        // Execute every emitted SQL migration on an actual SQLite engine starting from Room v2 schema DDL
        val sqlScriptFile = java.io.File.createTempFile("tsumugi_mig_sql_", ".json")
        try {
            val escapedSqlJson = executed.joinToString(prefix = "[", postfix = "]") { stmt ->
                "\"" + stmt
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "") + "\""
            }
            sqlScriptFile.writeText(escapedSqlJson, Charsets.UTF_8)

            val pyVerifier = """
                import json, sqlite3, sys
                sql_list = json.load(open(sys.argv[1], encoding="utf-8"))
                schema_v8 = json.load(open(sys.argv[2], encoding="utf-8"))

                conn = sqlite3.connect(":memory:")
                cur = conn.cursor()
                # Authentic Room v2 base schema (before MIGRATION_2_3)
                cur.executescript('''
                    CREATE TABLE user_knowledge (
                        entityType TEXT NOT NULL, entityId TEXT NOT NULL, expression TEXT NOT NULL,
                        reading TEXT NOT NULL, status TEXT NOT NULL, stability REAL NOT NULL,
                        difficulty REAL NOT NULL, elapsedDays REAL NOT NULL, scheduledDays REAL NOT NULL,
                        reps INTEGER NOT NULL, lapses INTEGER NOT NULL, cardState TEXT NOT NULL,
                        lastReviewEpochMs INTEGER NOT NULL, dueEpochMs INTEGER NOT NULL,
                        exposuresCount INTEGER NOT NULL, createdAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL,
                        PRIMARY KEY(entityType, entityId)
                    );
                    CREATE TABLE review_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, entityType TEXT NOT NULL,
                        entityId TEXT NOT NULL, rating INTEGER NOT NULL, stabilityAfter REAL NOT NULL,
                        difficultyAfter REAL NOT NULL, scheduledDays REAL NOT NULL,
                        reviewEpochMs INTEGER NOT NULL, dayKey TEXT NOT NULL
                    );
                    CREATE TABLE mined_cards (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, entityId TEXT NOT NULL,
                        expression TEXT NOT NULL, reading TEXT NOT NULL, glossEn TEXT NOT NULL,
                        glossRu TEXT NOT NULL, pitchPattern TEXT NOT NULL, sentenceJp TEXT NOT NULL,
                        mediaId TEXT, createdAtMs INTEGER NOT NULL
                    );
                    CREATE TABLE media_items (
                        id TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, titleJp TEXT NOT NULL,
                        titleEn TEXT NOT NULL, titleRu TEXT NOT NULL, author TEXT NOT NULL,
                        levelHint TEXT NOT NULL, content TEXT NOT NULL,
                        fileUri TEXT, subtitleUri TEXT,
                        progressPosition INTEGER NOT NULL, coveragePercent REAL NOT NULL,
                        totalTokens INTEGER NOT NULL, knownTokens INTEGER NOT NULL,
                        isStarter INTEGER NOT NULL, createdAtMs INTEGER NOT NULL
                    );
                    CREATE TABLE yomitan_terms (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, dictName TEXT NOT NULL,
                        expression TEXT NOT NULL, reading TEXT NOT NULL, pos TEXT NOT NULL,
                        definition TEXT NOT NULL, score INTEGER NOT NULL
                    );
                    INSERT INTO user_knowledge VALUES (
                        'LEXEME','猫::ねこ','猫','ねこ','LEARNING',2.5,5.0,1.0,3.0,2,0,'REVIEW',1000,2000,4,500,1000
                    );
                    INSERT INTO mined_cards (entityId,expression,reading,glossEn,glossRu,pitchPattern,sentenceJp,mediaId,createdAtMs)
                    VALUES ('猫::ねこ','猫','ねこ','cat','кошка','1','白い猫。','starter_n5_morning',500);
                    INSERT INTO media_items VALUES (
                        'starter_n5_morning','STARTER','朝の散歩','Morning Walk','Утренняя прогулка','紡ぎ','N5','猫',NULL,NULL,0,0.0,1,0,1,500
                    );
                ''')

                for stmt in sql_list:
                    cur.execute(stmt)
                conn.commit()

                # Verify seed rows survived with migrated column defaults intact
                uk_row = cur.execute("SELECT expression, ghostLevel FROM user_knowledge WHERE entityId='猫::ねこ'").fetchone()
                assert uk_row == ('猫', 0), f"Unexpected migrated user_knowledge row: {uk_row}"
                mc_row = cur.execute("SELECT expression, imagePath, audioPath FROM mined_cards WHERE entityId='猫::ねこ'").fetchone()
                assert mc_row == ('猫', None, None), f"Unexpected migrated mined_cards row: {mc_row}"
                mi_row = cur.execute("SELECT chapterCount, currentChapterIndex, scrollPercent FROM media_items WHERE id='starter_n5_morning'").fetchone()
                assert mi_row == (1, 0, 0.0), f"Unexpected migrated media_items row: {mi_row}"

                # Compare actual migrated SQLite tables & columns against exported Room 8.json
                actual_tables = {
                    r[0] for r in cur.execute("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'").fetchall()
                }
                assert "zen_garden" not in actual_tables, "zen_garden must be dropped by MIGRATION_7_8"
                expected_entities = {e["tableName"]: e for e in schema_v8["database"]["entities"]}
                assert actual_tables == set(expected_entities.keys()), f"Table mismatch: {actual_tables ^ set(expected_entities.keys())}"

                for tbl, entity in expected_entities.items():
                    actual_cols = {r[1] for r in cur.execute(f"PRAGMA table_info({tbl})").fetchall()}
                    expected_cols = {f["columnName"] for f in entity["fields"]}
                    assert actual_cols == expected_cols, f"Column mismatch in {tbl}: actual={actual_cols} expected={expected_cols}"

                assert cur.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
                print("REAL_SQLITE_MIGRATION_2_TO_8_OK")
            """.trimIndent()

            val proc = ProcessBuilder("python3", "-B", "-c", pyVerifier, sqlScriptFile.absolutePath, schemaFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
            val code = proc.waitFor()
            assertEquals("Real SQLite Room migration 2->8 failed:\n$output", 0, code)
            assertTrue(output.contains("REAL_SQLITE_MIGRATION_2_TO_8_OK"))
        } finally {
            sqlScriptFile.delete()
        }
    }
}
