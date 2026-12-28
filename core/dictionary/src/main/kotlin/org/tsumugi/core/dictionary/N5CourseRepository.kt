package org.tsumugi.core.dictionary

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.tsumugi.core.model.ComprehensionQuestion
import org.tsumugi.core.model.N5CheckpointAsset
import org.tsumugi.core.model.N5CourseLesson
import org.tsumugi.core.model.N5StoryAsset
import org.tsumugi.core.model.PracticalMiniText
import javax.inject.Inject
import javax.inject.Singleton

data class N5ModuleMeta(
    val id: String,
    val number: Int,
    val titleRu: String,
    val subtitleRu: String,
    val lessonRange: IntRange,
    val storyId: String,
    val checkpointId: String,
)

data class MediaComprehensionBundle(
    val titleRu: String,
    val questions: List<ComprehensionQuestion>,
    val linkedCheckpointId: String? = null,
)

/**
 * Loads structured JSON N5 & N4/N4+ course assets from `assets/course/n5/`, `assets/course/n4/`,
 * and `assets/course/practical_mini_texts.json` with in-memory caching.
 */
@Singleton
class N5CourseRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Volatile
    private var cachedLessons: List<N5CourseLesson>? = null

    @Volatile
    private var cachedStories: List<N5StoryAsset>? = null

    @Volatile
    private var cachedCheckpoints: List<N5CheckpointAsset>? = null

    @Volatile
    private var cachedN4Lessons: List<N5CourseLesson>? = null

    @Volatile
    private var cachedN4Stories: List<N5StoryAsset>? = null

    @Volatile
    private var cachedN4Checkpoints: List<N5CheckpointAsset>? = null

    @Volatile
    private var cachedPracticalTexts: List<PracticalMiniText>? = null

    val modules: List<N5ModuleMeta> = listOf(
        N5ModuleMeta(
            id = "m1",
            number = 1,
            titleRu = "Модуль 1 · Каркас фразы",
            subtitleRu = "Уроки 1–5: は/です/か/も, こ・そ・あ・ど, の, いる/ある, время и глаголы движения",
            lessonRange = 1..5,
            storyId = "story_n5_m1",
            checkpointId = "checkpoint_n5_m1",
        ),
        N5ModuleMeta(
            id = "m2",
            number = 2,
            titleRu = "Модуль 2 · Действия и описания",
            subtitleRu = "Уроки 6–10: 3 группы глаголов, を/で, дарение, い/な-прилагательные, 好き/上手 и счётчики",
            lessonRange = 6..10,
            storyId = "story_n5_m2",
            checkpointId = "checkpoint_n5_m2",
        ),
        N5ModuleMeta(
            id = "m3",
            number = 3,
            titleRu = "Модуль 3 · Сравнения, желания и て-форма",
            subtitleRu = "Уроки 11–15: сравнения より/一番, желания たい/欲しい, て-форма, разрешения и цепочки",
            lessonRange = 11..15,
            storyId = "story_n5_m3",
            checkpointId = "checkpoint_n5_m3",
        ),
        N5ModuleMeta(
            id = "m4",
            number = 4,
            titleRu = "Модуль 4 · Простой стиль и сложные фразы",
            subtitleRu = "Уроки 16–20: ない-, словарная и た-формы, субстантивация の/こと, простой стиль и определительные придаточные",
            lessonRange = 16..20,
            storyId = "story_n5_m4",
            checkpointId = "checkpoint_n5_m4",
        ),
        N5ModuleMeta(
            id = "m5",
            number = 5,
            titleRu = "Модуль 5 · Финал N5 и экзамен",
            subtitleRu = "Уроки 21–25: изменения なる/する, планы つもり, すぎる/やすい, 何か/何も, связки и итог N5",
            lessonRange = 21..25,
            storyId = "story_n5_m5",
            checkpointId = "checkpoint_n5_m5",
        ),
    )

    val n4Modules: List<N5ModuleMeta> = listOf(
        N5ModuleMeta(
            id = "n4_m1",
            number = 1,
            titleRu = "Модуль 1 · Возможности, переходность и планы",
            subtitleRu = "Уроки 1–5: 可能形, переходность 自/他, てある/ておく, волитив 〜よう, てみる/てしまう, ながら/ずに и правила",
            lessonRange = 1..5,
            storyId = "story_n4_m1",
            checkpointId = "checkpoint_n4_m1",
        ),
        N5ModuleMeta(
            id = "n4_m2",
            number = 2,
            titleRu = "Модуль 2 · Условия, цели и тонкие связки",
            subtitleRu = "Уроки 6–10: 4 условия (と/たら/ば/なら), ても/のに, ために/ように, косвенные вопросы, 〜方 и 〜さ",
            lessonRange = 6..10,
            storyId = "story_n4_m2",
            checkpointId = "checkpoint_n4_m2",
        ),
        N5ModuleMeta(
            id = "n4_m3",
            number = 3,
            titleRu = "Модуль 3 · Услуги, время и залоги",
            subtitleRu = "Уроки 11–15: てあげる/くれる/もらう, ていく/くる, ところ/ばかり, пассив 〜られる, каузатив 〜させる и приказы",
            lessonRange = 11..15,
            storyId = "story_n4_m3",
            checkpointId = "checkpoint_n4_m3",
        ),
        N5ModuleMeta(
            id = "n4_m4",
            number = 4,
            titleRu = "Модуль 4 · Догадки, кэйго и экзамен N4",
            subtitleRu = "Уроки 16–20: そうだ/ようだ/らしい, はずだ/はずがない, という, Сонкэйго, Кэндзёго и экзамен JLPT N4",
            lessonRange = 16..20,
            storyId = "story_n4_m4",
            checkpointId = "checkpoint_n4_m4",
        ),
        N5ModuleMeta(
            id = "n4_m5",
            number = 5,
            titleRu = "Модуль 5 · N4+ и мост в N3",
            subtitleRu = "Уроки 21–22: живая речь (〜なくちゃ/〜ちゃいけない/って/かな), уважительный пассив 〜られる, 二重敬語 и связки N3 (おかげで/によると/場合/うちに)",
            lessonRange = 21..22,
            storyId = "story_n4_m5",
            checkpointId = "checkpoint_n4_m5",
        ),
    )

    suspend fun loadAllLessons(): List<N5CourseLesson> = withContext(Dispatchers.IO) {
        cachedLessons?.let { return@withContext it }
        val loaded = loadLessonsFromDir(ASSET_DIR_N5)
        cachedLessons = loaded
        loaded
    }

    suspend fun loadAllN4Lessons(): List<N5CourseLesson> = withContext(Dispatchers.IO) {
        cachedN4Lessons?.let { return@withContext it }
        val loaded = loadLessonsFromDir(ASSET_DIR_N4)
        cachedN4Lessons = loaded
        loaded
    }

    private fun loadLessonsFromDir(dir: String): List<N5CourseLesson> {
        val files = runCatching { context.assets.list(dir)?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { it.startsWith("lesson_") && it.endsWith(".json") }
            .sorted()
        return files.mapNotNull { name ->
            runCatching {
                val raw = context.assets.open("$dir/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
                json.decodeFromString<N5CourseLesson>(raw)
            }.getOrNull()
        }.sortedBy { it.number }
    }

    suspend fun getLessonById(id: String): N5CourseLesson? =
        loadAllLessons().firstOrNull { it.id == id }
            ?: loadAllN4Lessons().firstOrNull { it.id == id }

    suspend fun loadAllStories(): List<N5StoryAsset> = withContext(Dispatchers.IO) {
        cachedStories?.let { return@withContext it }
        val loaded = loadStoriesFromDir(ASSET_DIR_N5)
        cachedStories = loaded
        loaded
    }

    suspend fun loadAllN4Stories(): List<N5StoryAsset> = withContext(Dispatchers.IO) {
        cachedN4Stories?.let { return@withContext it }
        val loaded = loadStoriesFromDir(ASSET_DIR_N4)
        cachedN4Stories = loaded
        loaded
    }

    private fun loadStoriesFromDir(dir: String): List<N5StoryAsset> {
        val files = runCatching { context.assets.list(dir)?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { it.startsWith("story_") && it.endsWith(".json") }
            .sorted()
        return files.mapNotNull { name ->
            runCatching {
                val raw = context.assets.open("$dir/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
                json.decodeFromString<N5StoryAsset>(raw)
            }.getOrNull()
        }.sortedBy { it.moduleNumber }
    }

    suspend fun getStoryById(id: String): N5StoryAsset? =
        loadAllStories().firstOrNull { it.id == id }
            ?: loadAllN4Stories().firstOrNull { it.id == id }

    suspend fun loadPracticalMiniTexts(): List<PracticalMiniText> = withContext(Dispatchers.IO) {
        cachedPracticalTexts?.let { return@withContext it }
        val loaded = runCatching {
            val raw = context.assets.open(PRACTICAL_TEXTS_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString<List<PracticalMiniText>>(raw)
        }.getOrDefault(emptyList())
        cachedPracticalTexts = loaded
        loaded
    }

    suspend fun getComprehensionForMedia(mediaId: String): MediaComprehensionBundle? {
        getStoryById(mediaId)?.let { story ->
            if (story.comprehensionQuestions.isNotEmpty()) {
                val defaultCp = (modules + n4Modules).firstOrNull { it.storyId == story.id }?.checkpointId
                return MediaComprehensionBundle(
                    titleRu = story.titleRu,
                    questions = story.comprehensionQuestions,
                    linkedCheckpointId = story.linkedCheckpointId.ifBlank { defaultCp.orEmpty() }.ifBlank { null },
                )
            }
        }
        loadPracticalMiniTexts().firstOrNull { it.id == mediaId }?.let { mini ->
            if (mini.comprehensionQuestions.isNotEmpty()) {
                return MediaComprehensionBundle(
                    titleRu = "${mini.genreRu} · ${mini.titleRu}",
                    questions = mini.comprehensionQuestions,
                    linkedCheckpointId = null,
                )
            }
        }
        return null
    }

    suspend fun loadAllCheckpoints(): List<N5CheckpointAsset> = withContext(Dispatchers.IO) {
        cachedCheckpoints?.let { return@withContext it }
        val loaded = loadCheckpointsFromDir(ASSET_DIR_N5)
        cachedCheckpoints = loaded
        loaded
    }

    suspend fun loadAllN4Checkpoints(): List<N5CheckpointAsset> = withContext(Dispatchers.IO) {
        cachedN4Checkpoints?.let { return@withContext it }
        val loaded = loadCheckpointsFromDir(ASSET_DIR_N4)
        cachedN4Checkpoints = loaded
        loaded
    }

    private fun loadCheckpointsFromDir(dir: String): List<N5CheckpointAsset> {
        val files = runCatching { context.assets.list(dir)?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { it.startsWith("checkpoint_") && it.endsWith(".json") }
            .sorted()
        return files.mapNotNull { name ->
            runCatching {
                val raw = context.assets.open("$dir/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
                json.decodeFromString<N5CheckpointAsset>(raw)
            }.getOrNull()
        }.sortedBy { it.moduleNumber }
    }

    suspend fun getCheckpointById(id: String): N5CheckpointAsset? =
        loadAllCheckpoints().firstOrNull { it.id == id }
            ?: loadAllN4Checkpoints().firstOrNull { it.id == id }

    companion object {
        private const val ASSET_DIR_N5 = "course/n5"
        private const val ASSET_DIR_N4 = "course/n4"
        private const val PRACTICAL_TEXTS_ASSET = "course/practical_mini_texts.json"
    }
}
