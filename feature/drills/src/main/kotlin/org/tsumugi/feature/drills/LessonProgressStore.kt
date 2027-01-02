package org.tsumugi.feature.drills

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight persisted mid-lesson snapshot so learners seamlessly resume where they stopped
 * (including across app restarts or accidental exits) instead of losing answers mid-lesson.
 */
data class LessonDraftSnapshot(
    val lessonId: String,
    val stepIndex: Int,
    val totalPrimarySteps: Int,
    val firstPassAnswers: Map<Int, SavedExerciseAnswer> = emptyMap(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

internal object LessonDraftCodec {
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    fun encodeAll(map: Map<String, LessonDraftSnapshot>): String = buildString {
        map.values.sortedByDescending { it.updatedAtMs }.take(24).forEach { snap ->
            val ansPayload = snap.firstPassAnswers.entries.sortedBy { it.key }.joinToString(";") { (idx, ans) ->
                val opt = ans.selectedOptionIndex?.toString() ?: ""
                val tiles = ans.builtTiles.joinToString(",") { "${it.first}:${enc(it.second)}" }
                "$idx|${if (ans.isCorrect) 1 else 0}|$opt|${enc(ans.fillInput)}|$tiles"
            }
            append(enc(snap.lessonId))
            append('\t')
            append(snap.stepIndex)
            append('\t')
            append(snap.totalPrimarySteps)
            append('\t')
            append(snap.updatedAtMs)
            append('\t')
            append(ansPayload)
            append('\n')
        }
    }

    fun decodeAll(raw: String): Map<String, LessonDraftSnapshot> {
        if (raw.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, LessonDraftSnapshot>()
        for (line in raw.lineSequence()) {
            if (line.isBlank()) continue
            val cols = line.split('\t')
            if (cols.size < 4) continue
            val lessonId = dec(cols[0]).trim()
            val stepIndex = cols[1].toIntOrNull() ?: continue
            val totalPrimary = cols[2].toIntOrNull() ?: continue
            val updatedAt = cols[3].toLongOrNull() ?: 0L
            if (lessonId.isEmpty() || totalPrimary <= 0) continue

            val answers = LinkedHashMap<Int, SavedExerciseAnswer>()
            val ansBlob = cols.getOrNull(4).orEmpty()
            if (ansBlob.isNotBlank()) {
                for (entry in ansBlob.split(';')) {
                    if (entry.isBlank()) continue
                    val parts = entry.split('|')
                    if (parts.size < 4) continue
                    val exIdx = parts[0].toIntOrNull() ?: continue
                    val ok = parts[1] == "1"
                    val optIdx = parts[2].toIntOrNull()
                    val fill = dec(parts[3])
                    val tiles = parts.getOrNull(4).orEmpty()
                        .split(',')
                        .filter { it.isNotBlank() && ':' in it }
                        .mapNotNull { tok ->
                            val tIdx = tok.substringBefore(':').toIntOrNull() ?: return@mapNotNull null
                            tIdx to dec(tok.substringAfter(':'))
                        }
                    answers[exIdx] = SavedExerciseAnswer(
                        isCorrect = ok,
                        selectedOptionIndex = optIdx,
                        fillInput = fill,
                        builtTiles = tiles,
                    )
                }
            }
            result[lessonId] = LessonDraftSnapshot(
                lessonId = lessonId,
                stepIndex = stepIndex.coerceIn(0, (totalPrimary - 1).coerceAtLeast(0)),
                totalPrimarySteps = totalPrimary,
                firstPassAnswers = answers,
                updatedAtMs = updatedAt,
            )
        }
        return result
    }
}

@Singleton
class LessonProgressStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val file = File(context.filesDir, "lesson_drafts_v1.tsv")
    private val lock = Any()
    private val _drafts = MutableStateFlow(loadFromDisk())
    val drafts: StateFlow<Map<String, LessonDraftSnapshot>> = _drafts.asStateFlow()

    fun get(lessonId: String): LessonDraftSnapshot? = _drafts.value[lessonId]

    fun save(snapshot: LessonDraftSnapshot) {
        synchronized(lock) {
            val next = _drafts.value.toMutableMap()
            next[snapshot.lessonId] = snapshot
            persistLocked(next)
            _drafts.value = next
        }
    }

    fun clear(lessonId: String) {
        synchronized(lock) {
            if (lessonId !in _drafts.value) return
            val next = _drafts.value.toMutableMap()
            next.remove(lessonId)
            persistLocked(next)
            _drafts.value = next
        }
    }

    private fun loadFromDisk(): Map<String, LessonDraftSnapshot> = runCatching {
        if (!file.isFile) emptyMap() else LessonDraftCodec.decodeAll(file.readText(Charsets.UTF_8))
    }.getOrDefault(emptyMap())

    private fun persistLocked(map: Map<String, LessonDraftSnapshot>) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(LessonDraftCodec.encodeAll(map), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
