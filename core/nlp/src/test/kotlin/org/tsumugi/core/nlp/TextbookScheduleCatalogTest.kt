package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextbookScheduleCatalogTest {

    @Test
    fun allPresetsAreWellFormedWithUniqueIdsAndNonEmptySeedWords() {
        val presets = TextbookScheduleCatalog.presets
        assertTrue("Expected at least 7 textbook/JLPT presets", presets.size >= 7)
        assertEquals("Preset IDs must be unique", presets.size, presets.map { it.id }.distinct().size)

        for (preset in presets) {
            assertTrue("Blank id", preset.id.isNotBlank())
            assertTrue("Blank titleRu in ${preset.id}", preset.titleRu.isNotBlank())
            assertTrue("Blank titleEn in ${preset.id}", preset.titleEn.isNotBlank())
            assertTrue("Blank subtitleRu in ${preset.id}", preset.subtitleRu.isNotBlank())
            assertTrue("Blank sourceTag in ${preset.id}", preset.sourceTag.isNotBlank())
            assertTrue("Invalid targetJlpt in ${preset.id}", preset.targetJlpt in 1..5)
            assertTrue("Invalid defaultDailyLimit in ${preset.id}", preset.defaultDailyLimit > 0)
            assertTrue("Empty seedWords in ${preset.id}", preset.seedWords.isNotEmpty())
            assertTrue("Blank entry in seedWords of ${preset.id}", preset.seedWords.all { it.isNotBlank() })
            assertEquals(
                "Duplicate entries in seedWords of ${preset.id}",
                preset.seedWords.size,
                preset.seedWords.distinct().size,
            )
            assertEquals(preset, TextbookScheduleCatalog.getPresetById(preset.id))
        }
    }

    @Test
    fun genki1Has12CompleteChaptersAndAtLeast600UniqueWords() {
        val genki1 = TextbookScheduleCatalog.getPresetById("sched_genki_1")
        assertNotNull("sched_genki_1 must exist", genki1)
        genki1!!

        assertEquals(5, genki1.targetJlpt)
        assertEquals(12, genki1.chapters.size)
        assertEquals((1..12).toList(), genki1.chapters.map { it.chapterNumber })

        val seenWords = mutableSetOf<String>()
        val seenKanji = mutableSetOf<String>()
        for (chapter in genki1.chapters) {
            assertTrue("Blank title in Genki Ch.${chapter.chapterNumber}", chapter.titleRu.isNotBlank())
            assertTrue("Empty grammarIds in Genki Ch.${chapter.chapterNumber}", chapter.grammarIds.isNotEmpty())
            assertTrue("Empty kanjiChars in Genki Ch.${chapter.chapterNumber}", chapter.kanjiChars.isNotEmpty())
            assertTrue("Empty words in Genki Ch.${chapter.chapterNumber}", chapter.words.isNotEmpty())
            assertTrue(
                "Blank grammarId in Genki Ch.${chapter.chapterNumber}",
                chapter.grammarIds.all { it.startsWith("n5_") && it.isNotBlank() },
            )
            assertTrue(
                "Invalid kanji in Genki Ch.${chapter.chapterNumber}",
                chapter.kanjiChars.all { it.length == 1 && !it[0].isWhitespace() },
            )
            seenKanji.addAll(chapter.kanjiChars)

            for (word in chapter.words) {
                assertTrue("Expected expression:reading format in Genki Ch.${chapter.chapterNumber}: $word", ':' in word)
                val (expr, reading) = word.split(':', limit = 2)
                assertTrue("Blank expression/reading in Genki Ch.${chapter.chapterNumber}: $word", expr.isNotBlank() && reading.isNotBlank())
                assertTrue("Duplicate word across Genki I chapters: $word", seenWords.add(word))
            }
        }

        assertTrue("Expected >= 600 unique words in Genki I, got ${seenWords.size}", seenWords.size >= 600)
        assertEquals("Genki I seedWords must equal flattened chapter words", genki1.chapters.flatMap { it.words }.distinct(), genki1.seedWords)
        assertTrue("Expected full N5 kanji coverage (>= 100) in Genki I, got ${seenKanji.size}", seenKanji.size >= 100)
    }

    @Test
    fun minna1Has25CompleteChaptersAndAtLeast600UniqueWords() {
        val minna1 = TextbookScheduleCatalog.getPresetById("sched_minna_1")
        assertNotNull("sched_minna_1 must exist", minna1)
        minna1!!

        assertEquals(5, minna1.targetJlpt)
        assertEquals(25, minna1.chapters.size)
        assertEquals((1..25).toList(), minna1.chapters.map { it.chapterNumber })

        val seenWords = mutableSetOf<String>()
        val seenKanji = mutableSetOf<String>()
        for (chapter in minna1.chapters) {
            assertTrue("Blank title in Minna Ch.${chapter.chapterNumber}", chapter.titleRu.isNotBlank())
            assertTrue("Empty grammarIds in Minna Ch.${chapter.chapterNumber}", chapter.grammarIds.isNotEmpty())
            assertTrue("Empty kanjiChars in Minna Ch.${chapter.chapterNumber}", chapter.kanjiChars.isNotEmpty())
            assertTrue("Empty words in Minna Ch.${chapter.chapterNumber}", chapter.words.isNotEmpty())
            assertTrue(
                "Blank grammarId in Minna Ch.${chapter.chapterNumber}",
                chapter.grammarIds.all { it.startsWith("n5_") && it.isNotBlank() },
            )
            assertTrue(
                "Invalid kanji in Minna Ch.${chapter.chapterNumber}",
                chapter.kanjiChars.all { it.length == 1 && !it[0].isWhitespace() },
            )
            seenKanji.addAll(chapter.kanjiChars)

            for (word in chapter.words) {
                assertTrue("Expected expression:reading format in Minna Ch.${chapter.chapterNumber}: $word", ':' in word)
                val (expr, reading) = word.split(':', limit = 2)
                assertTrue("Blank expression/reading in Minna Ch.${chapter.chapterNumber}: $word", expr.isNotBlank() && reading.isNotBlank())
                assertTrue("Duplicate word across Minna I chapters: $word", seenWords.add(word))
            }
        }

        assertTrue("Expected >= 600 unique words in Minna I, got ${seenWords.size}", seenWords.size >= 600)
        assertEquals("Minna I seedWords must equal flattened chapter words", minna1.chapters.flatMap { it.words }.distinct(), minna1.seedWords)
        assertTrue("Expected full N5 kanji coverage (>= 100) in Minna I, got ${seenKanji.size}", seenKanji.size >= 100)
    }

    @Test
    fun genki2Has11CompleteChaptersFullN4GrammarAnd181DisjointKanji() {
        val genki2 = TextbookScheduleCatalog.getPresetById("sched_genki_2")
        assertNotNull("sched_genki_2 must exist", genki2)
        genki2!!

        assertEquals(4, genki2.targetJlpt)
        assertEquals(11, genki2.chapters.size)
        assertEquals((13..23).toList(), genki2.chapters.map { it.chapterNumber })

        val seenWords = mutableSetOf<String>()
        val seenKanji = mutableSetOf<String>()
        val seenGrammar = mutableSetOf<String>()
        for (chapter in genki2.chapters) {
            assertTrue("Blank title in Genki II Ch.${chapter.chapterNumber}", chapter.titleRu.isNotBlank())
            assertTrue("Empty grammarIds in Genki II Ch.${chapter.chapterNumber}", chapter.grammarIds.isNotEmpty())
            assertTrue("Empty kanjiChars in Genki II Ch.${chapter.chapterNumber}", chapter.kanjiChars.isNotEmpty())
            assertTrue("Empty words in Genki II Ch.${chapter.chapterNumber}", chapter.words.isNotEmpty())
            assertTrue(
                "Invalid N4 grammarId in Genki II Ch.${chapter.chapterNumber}",
                chapter.grammarIds.all { it.startsWith("n4_") && it.isNotBlank() },
            )
            seenGrammar.addAll(chapter.grammarIds)

            for (kanji in chapter.kanjiChars) {
                assertTrue("Invalid kanji in Genki II Ch.${chapter.chapterNumber}: $kanji", kanji.length == 1 && !kanji[0].isWhitespace())
                assertTrue("Duplicate N4 kanji across Genki II chapters: $kanji", seenKanji.add(kanji))
            }

            for (word in chapter.words) {
                assertTrue("Expected expression:reading format in Genki II Ch.${chapter.chapterNumber}: $word", ':' in word)
                val (expr, reading) = word.split(':', limit = 2)
                assertTrue("Blank expression/reading in Genki II Ch.${chapter.chapterNumber}: $word", expr.isNotBlank() && reading.isNotBlank())
                assertTrue("Duplicate word across Genki II chapters: $word", seenWords.add(word))
            }
        }

        assertTrue("Expected >= 700 unique words in Genki II, got ${seenWords.size}", seenWords.size >= 700)
        assertEquals("Genki II seedWords must equal flattened chapter words", genki2.chapters.flatMap { it.words }.distinct(), genki2.seedWords)
        assertEquals("Expected all 181 disjoint N4 kanji in Genki II", 181, seenKanji.size)
        assertEquals("Expected all 85 N4 grammar IDs in Genki II", 85, seenGrammar.size)
    }

    @Test
    fun minna2Has25CompleteChaptersFullN4GrammarAnd181DisjointKanji() {
        val minna2 = TextbookScheduleCatalog.getPresetById("sched_minna_2")
        assertNotNull("sched_minna_2 must exist", minna2)
        minna2!!

        assertEquals(4, minna2.targetJlpt)
        assertEquals(25, minna2.chapters.size)
        assertEquals((26..50).toList(), minna2.chapters.map { it.chapterNumber })

        val seenWords = mutableSetOf<String>()
        val seenKanji = mutableSetOf<String>()
        val seenGrammar = mutableSetOf<String>()
        for (chapter in minna2.chapters) {
            assertTrue("Blank title in Minna II Ch.${chapter.chapterNumber}", chapter.titleRu.isNotBlank())
            assertTrue("Empty grammarIds in Minna II Ch.${chapter.chapterNumber}", chapter.grammarIds.isNotEmpty())
            assertTrue("Empty kanjiChars in Minna II Ch.${chapter.chapterNumber}", chapter.kanjiChars.isNotEmpty())
            assertTrue("Empty words in Minna II Ch.${chapter.chapterNumber}", chapter.words.isNotEmpty())
            assertTrue(
                "Invalid N4 grammarId in Minna II Ch.${chapter.chapterNumber}",
                chapter.grammarIds.all { it.startsWith("n4_") && it.isNotBlank() },
            )
            seenGrammar.addAll(chapter.grammarIds)

            for (kanji in chapter.kanjiChars) {
                assertTrue("Invalid kanji in Minna II Ch.${chapter.chapterNumber}: $kanji", kanji.length == 1 && !kanji[0].isWhitespace())
                assertTrue("Duplicate N4 kanji across Minna II chapters: $kanji", seenKanji.add(kanji))
            }

            for (word in chapter.words) {
                assertTrue("Expected expression:reading format in Minna II Ch.${chapter.chapterNumber}: $word", ':' in word)
                val (expr, reading) = word.split(':', limit = 2)
                assertTrue("Blank expression/reading in Minna II Ch.${chapter.chapterNumber}: $word", expr.isNotBlank() && reading.isNotBlank())
                assertTrue("Duplicate word across Minna II chapters: $word", seenWords.add(word))
            }
        }

        assertTrue("Expected >= 800 unique words in Minna II, got ${seenWords.size}", seenWords.size >= 800)
        assertEquals("Minna II seedWords must equal flattened chapter words", minna2.chapters.flatMap { it.words }.distinct(), minna2.seedWords)
        assertEquals("Expected all 181 disjoint N4 kanji in Minna II", 181, seenKanji.size)
        assertEquals("Expected all 85 N4 grammar IDs in Minna II", 85, seenGrammar.size)
    }

    @Test
    fun legacyPresetsKeepDefaultEmptyChaptersForBackwardsCompatibility() {
        val legacyIds = listOf("sched_tobira", "sched_jlpt_n5", "sched_jlpt_n3")
        for (id in legacyIds) {
            val preset = TextbookScheduleCatalog.getPresetById(id)
            assertNotNull("Legacy preset $id must remain present", preset)
            assertTrue("Legacy preset $id should default to empty chapters", preset!!.chapters.isEmpty())
            assertTrue("Legacy preset $id must keep non-empty seedWords", preset.seedWords.size >= 20)
        }
    }
}
