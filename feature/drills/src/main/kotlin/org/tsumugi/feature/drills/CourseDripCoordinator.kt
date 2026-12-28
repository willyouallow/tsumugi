package org.tsumugi.feature.drills

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.tsumugi.core.dictionary.CoreDictionaryRepository
import org.tsumugi.core.dictionary.N5CourseRepository
import org.tsumugi.core.knowledge.KnowledgeGraphRepository
import org.tsumugi.core.knowledge.UserPreferencesRepository
import org.tsumugi.core.model.CoursePackItem
import org.tsumugi.core.model.EntityType
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.N5CourseLesson
import javax.inject.Inject
import javax.inject.Singleton

data class DripBatchResult(
    val wordsIntroduced: Int = 0,
    val kanjiIntroduced: Int = 0,
    val grammarIntroduced: Int = 0,
) {
    val total: Int get() = wordsIntroduced + kanjiIntroduced + grammarIntroduced
}

/**
 * Bridges Core DB v8 (`course_packs`), Room v8 (`course_queue`), and FSRS-5.
 * Passing a lesson unlocks its full pack (~30-35 words, 4-9 kanji, 3-6 grammar rules) into
 * `course_queue`, while [dripTodayBatchToFsrs] safely feeds FSRS-5 up to the user's daily caps
 * with authentic sentence context extracted from the lesson's dialogue/examples or Tatoeba.
 */
@Singleton
class CourseDripCoordinator @Inject constructor(
    private val dictRepo: CoreDictionaryRepository,
    private val courseRepo: N5CourseRepository,
    private val knowledgeRepo: KnowledgeGraphRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val audioEngine: org.tsumugi.core.audio.TsumugiAudioEngine,
) {
    private val dripMutex = Mutex()

    suspend fun loadLessonPack(
        lessonId: String,
        fallbackVocabKeys: List<String> = emptyList(),
        fallbackKanji: List<String> = emptyList(),
        fallbackGrammarIds: List<String> = emptyList(),
    ): List<CoursePackItem> = withContext(Dispatchers.IO) {
        dictRepo.ensureInitialized()
        val dbPack = dictRepo.getCoursePack(lessonId)
        val mergedPack = if (dbPack.isNotEmpty()) {
            dbPack
        } else {
            buildList {
                var ord = 0
                fallbackGrammarIds.distinct().forEach { add(CoursePackItem(lessonId, EntityType.GRAMMAR, it, ord++)) }
                fallbackKanji.distinct().forEach { add(CoursePackItem(lessonId, EntityType.KANJI_READ, it, ord++)) }
                fallbackVocabKeys.distinct().forEach { add(CoursePackItem(lessonId, EntityType.LEXEME, it, ord++)) }
            }
        }
        mergedPack
    }

    suspend fun dripTodayBatchToFsrs(): DripBatchResult = dripMutex.withLock { dripBatch() }

    private suspend fun dripBatch(): DripBatchResult = withContext(Dispatchers.IO) {
        dictRepo.ensureInitialized()
        val prefs = prefsRepo.preferences.first()
        val batch = knowledgeRepo.selectTodayCourseDripBatch(
            dailyWordLimit = prefs.courseDailyWords,
            dailyKanjiLimit = prefs.courseDailyKanji,
            dailyGrammarLimit = prefs.courseDailyGrammar,
        )
        if (batch.isEmpty()) return@withContext DripBatchResult()

        val statusMap = knowledgeRepo.lexemeStatusMap.first()
        val grammarById = dictRepo.loadAllGrammarPoints().associateBy { it.id }
        val kanjiKeys = batch.filter { it.itemType == EntityType.KANJI_READ || it.itemType == EntityType.KANJI_WRITE }
            .map { it.itemKey }
            .distinct()
        val kanjiByLiteral = if (kanjiKeys.isNotEmpty()) {
            dictRepo.lookupKanji(kanjiKeys).associateBy { it.literal }
        } else emptyMap()

        // Cache referenced lesson sentence pools so dripped words inherit natural lesson dialogue + verified Kokoro Opus audio
        val lessonCache = HashMap<String, N5CourseLesson?>()
        suspend fun findLessonContext(lessonId: String, expression: String, reading: String): Pair<String, String?> {
            if (!lessonCache.containsKey(lessonId)) {
                lessonCache[lessonId] = courseRepo.getLessonById(lessonId)
            }
            val lesson = lessonCache[lessonId]
            if (lesson != null) {
                val stem = expression.takeIf { it.length >= 3 }?.dropLast(1)
                // Priority #1: match a lesson dialogue line (and verify studio Kokoro-82M Opus audio actually exists)
                val indexedDialogue = lesson.dialogue.mapIndexed { idx, line -> idx to line.jp }
                val dlgHit = indexedDialogue.firstOrNull { (_, jp) -> jp.contains(expression) }
                    ?: if (reading.length >= 3) indexedDialogue.firstOrNull { (_, jp) -> jp.contains(reading) } else null
                    ?: if (stem != null && stem.length >= 2) indexedDialogue.firstOrNull { (_, jp) -> jp.contains(stem) } else null
                if (dlgHit != null) {
                    val key = "dlg_${lesson.id}_${dlgHit.first}"
                    val verifiedAudio = if (audioEngine.hasBundledAudio(audioKey = key)) "asset:$key" else null
                    return dlgHit.second to verifiedAudio
                }

                // Priority #2: theory slide examples
                val examples = lesson.theorySlides.flatMap { s -> s.examples.map { it.jp } }
                val exHit = examples.firstOrNull { it.contains(expression) }
                    ?: if (reading.length >= 3) examples.firstOrNull { it.contains(reading) } else null
                    ?: if (stem != null && stem.length >= 2) examples.firstOrNull { it.contains(stem) } else null
                if (exHit != null) return exHit to null
            }
            val fallback = dictRepo.getExamplesForWord(expression, limit = 1).firstOrNull()?.jp.orEmpty()
            return fallback to null
        }

        var words = 0
        var kanji = 0
        var grammar = 0
        val now = System.currentTimeMillis()

        knowledgeRepo.courseTransaction {
            batch.forEachIndexed { idx, item ->
                val stamp = now + idx
                when (item.itemType) {
                    EntityType.GRAMMAR -> {
                        val gp = grammarById[item.itemKey] ?: run {
                            knowledgeRepo.skipQueuedItem(item.itemKey, item.itemType, stamp)
                            return@forEachIndexed
                        }
                        knowledgeRepo.mineGrammarToFsrs(gp, nowMs = stamp)
                        grammar++
                        knowledgeRepo.markCourseQueueIntroduced(item.itemKey, item.itemType, nowMs = stamp)
                    }

                    EntityType.KANJI_READ, EntityType.KANJI_WRITE -> {
                        val entry = kanjiByLiteral[item.itemKey] ?: run {
                            knowledgeRepo.skipQueuedItem(item.itemKey, item.itemType, stamp)
                            return@forEachIndexed
                        }
                        knowledgeRepo.mineKanjiToFsrs(
                            entry = entry,
                            includeRead = true,
                            includeWrite = true,
                            nowMs = stamp,
                        )
                        kanji++
                        knowledgeRepo.markCourseQueueIntroduced(item.itemKey, item.itemType, nowMs = stamp)
                    }

                    EntityType.LEXEME -> {
                        val lex = dictRepo.lookupExactWithReadingSync(item.itemKey) ?: run {
                            knowledgeRepo.skipQueuedItem(item.itemKey, item.itemType, stamp)
                            return@forEachIndexed
                        }
                        val existing = statusMap[lex.knowledgeKey]
                        if (existing == KnowledgeStatus.KNOWN || existing == KnowledgeStatus.SUSPENDED) {
                            knowledgeRepo.skipQueuedItem(item.itemKey, item.itemType, stamp)
                            return@forEachIndexed
                        }
                        val (contextSentence, contextAudioPath) = findLessonContext(item.lessonId, lex.expression, lex.reading)
                        knowledgeRepo.mineCardToFsrs(
                            lexeme = lex,
                            sentenceJp = contextSentence,
                            mediaId = "course_${item.lessonId}",
                            audioPath = contextAudioPath,
                            // Course already drips the lesson's kanji explicitly in KANJI_READ+WRITE order,
                            // so don't explode daily card load with extra unbudgeted bottom-up prerequisites.
                            bottomUpKanji = false,
                            nowMs = stamp,
                        )
                        words++
                        knowledgeRepo.markCourseQueueIntroduced(item.itemKey, item.itemType, nowMs = stamp)
                    }

                    EntityType.KANA -> knowledgeRepo.skipQueuedItem(item.itemKey, item.itemType, stamp)
                }
            }
        }

        DripBatchResult(
            wordsIntroduced = words,
            kanjiIntroduced = kanji,
            grammarIntroduced = grammar,
        )
    }
}
