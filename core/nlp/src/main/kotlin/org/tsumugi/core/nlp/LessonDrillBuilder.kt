package org.tsumugi.core.nlp

import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.N5ConjugationDrillSpec
import org.tsumugi.core.model.N5CourseLesson
import org.tsumugi.core.model.N5Exercise
import org.tsumugi.core.nlp.JapaneseConjugator.DrillWord
import org.tsumugi.core.nlp.JapaneseConjugator.TargetForm
import org.tsumugi.core.nlp.JapaneseConjugator.WordClass
import kotlin.random.Random

/**
 * Unified 3-phase (練習A → 練習B → 練習C) lesson exercise builder.
 * Combines:
 *  - Phase A: automatic form-transformation drills derived via [JapaneseConjugator] + authored Phase A items;
 *  - Phase B: authored Phase B items + dynamically built Bunpro Fill-Blank drills from linked DB v5 [GrammarPoint]s;
 *  - Phase C: authored contextual drills (tile assembly, listening, dialogue comprehension).
 */
object LessonDrillBuilder {

    const val PASS_THRESHOLD_PERCENT = 80

    data class BuiltExercise(
        val id: String,
        val phase: String, // "A" | "B" | "C"
        val kind: LessonCurriculumCatalog.ExerciseKind,
        val promptRu: String,
        val promptJp: String = "",
        val audioText: String? = null,
        val audioKey: String? = null,
        val hintRu: String = "",
        val grammarId: String? = null,
        val commonTraps: Map<String, String> = emptyMap(),
        val options: List<String> = emptyList(),
        val correctIndex: Int = 0,
        val acceptedFillAnswers: List<String> = emptyList(),
        val orderedTiles: List<String> = emptyList(),
        val acceptedTileOrders: List<List<String>> = emptyList(),
        val explanationRu: String,
    )

    private val BLANK_PLACEHOLDER_RE = Regex("【[＿_　\\s]+】|（[＿_　\\s]+）|\\([＿_　\\s]+\\)|[＿_]{2,}")
    private val JP_CHAR_RE = Regex("[\\u3040-\\u30FF\\u4E00-\\u9FFF]")

    /**
     * Resolves a natural full Japanese sentence for audio playback (both on correct and wrong answers),
     * reconstructing blanked prompts with the canonical answer when [BuiltExercise.audioText] was omitted.
     */
    fun resolveAudioText(ex: BuiltExercise): String? {
        ex.audioText?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        if (ex.kind == LessonCurriculumCatalog.ExerciseKind.TILE_ORDER && ex.orderedTiles.isNotEmpty()) {
            return ex.orderedTiles.joinToString("")
        }
        val prompt = ex.promptJp.trim()
        if (prompt.isNotBlank() && BLANK_PLACEHOLDER_RE.containsMatchIn(prompt)) {
            val fill = when (ex.kind) {
                LessonCurriculumCatalog.ExerciseKind.CHOICE ->
                    ex.options.getOrNull(ex.correctIndex)?.substringBefore("（")?.substringBefore("(")?.trim()
                LessonCurriculumCatalog.ExerciseKind.FILL_BLANK ->
                    ex.acceptedFillAnswers.firstOrNull()?.trim()
                else -> null
            }
            if (!fill.isNullOrBlank() && JP_CHAR_RE.containsMatchIn(fill)) {
                return BLANK_PLACEHOLDER_RE.replaceFirst(prompt, fill).replace(" ", "")
            }
        }
        if (prompt.isNotBlank() && !BLANK_PLACEHOLDER_RE.containsMatchIn(prompt) && JP_CHAR_RE.containsMatchIn(prompt)) {
            return prompt.substringBefore("（").trim().ifBlank { prompt }
        }
        return null
    }

    /** Matches a learner's incorrect answer against pedagogical traps for specific Russian feedback. */
    fun findSpecificMistakeHint(ex: BuiltExercise, userInput: String): String? {
        if (ex.commonTraps.isEmpty() || userInput.isBlank()) return null
        val norm = KanaUtils.normalizeKanaAnswer(userInput)
        if (norm.isBlank()) return null
        for ((trap, hint) in ex.commonTraps) {
            val normTrap = KanaUtils.normalizeKanaAnswer(trap)
            if (normTrap.isBlank()) continue
            val matched = if (normTrap.length <= 1) norm == normTrap else norm == normTrap || norm.contains(normTrap)
            if (matched) return hint
        }
        return null
    }

    fun buildForN5Lesson(
        lesson: N5CourseLesson,
        linkedGrammar: List<GrammarPoint>,
        maxTotal: Int = 18,
    ): List<BuiltExercise> {
        val authoredA = mutableListOf<BuiltExercise>()
        val authoredB = mutableListOf<BuiltExercise>()
        val authoredC = mutableListOf<BuiltExercise>()

        // 1. Always preserve 100% of authored Phase A/B/C exercises (with explicit listen_ audio keys)
        lesson.exercises.forEachIndexed { idx, ex ->
            val kind = runCatching {
                LessonCurriculumCatalog.ExerciseKind.valueOf(ex.kind.uppercase())
            }.getOrDefault(LessonCurriculumCatalog.ExerciseKind.CHOICE)
            val explicitKey = if (kind == LessonCurriculumCatalog.ExerciseKind.LISTENING) {
                "listen_${lesson.id}_$idx"
            } else null
            val built = fromN5Exercise(ex, "${lesson.id}_ex_$idx", audioKey = explicitKey)
            when (built.phase) {
                "A" -> authoredA += built
                "C" -> authoredC += built
                else -> authoredB += built
            }
        }

        // 2. Dynamic Phase A drills from conjugationDrillSpecs (alternating CHOICE and typed FILL_BLANK)
        val dynamicA = mutableListOf<BuiltExercise>()
        lesson.conjugationDrillSpecs.take(6).forEachIndexed { idx, spec ->
            buildConjugationExercise(
                spec = spec,
                id = "${lesson.id}_conj_$idx",
                typedProduction = idx % 2 == 1,
            )?.let { dynamicA += it }
        }

        // 3. Dynamic Phase B Bunpro Fill-Blank drills from linked DB grammar points (zero answer leaks!)
        val existingPrompts = (authoredA + authoredB + authoredC + dynamicA).mapTo(HashSet()) { it.promptJp }
        val dynamicB = mutableListOf<BuiltExercise>()
        for (gp in linkedGrammar) {
            if (dynamicB.size >= 3) break
            val fb = GrammarComparisonCatalog.buildFillBlankQuestion(gp) ?: continue
            val masked = "${fb.beforeBlank}【＿＿】${fb.afterBlank}"
            if (masked in existingPrompts) continue
            existingPrompts += masked
            dynamicB += BuiltExercise(
                id = "${lesson.id}_bunpro_${gp.id}",
                phase = "B",
                kind = LessonCurriculumCatalog.ExerciseKind.FILL_BLANK,
                promptRu = "Дополни предложение по смыслу: «${fb.translationRu}»",
                promptJp = masked,
                audioText = "${fb.beforeBlank}${fb.acceptedAnswers.firstOrNull().orEmpty()}${fb.afterBlank}",
                hintRu = fb.hintRu.ifBlank { "Формула: ${gp.formation}" },
                grammarId = gp.id,
                commonTraps = fb.commonTraps,
                acceptedFillAnswers = fb.acceptedAnswers,
                explanationRu = "${gp.titleJp}: ${gp.summaryRu}",
            )
        }

        // 4. Keep ALL authored exercises intact and fill remaining budget cleanly with dynamic drills
        val authoredCount = authoredA.size + authoredB.size + authoredC.size
        val dynamicBudget = (maxTotal - authoredCount).coerceAtLeast(0)
        val (keptDynA, keptDynB) = if (dynamicA.size + dynamicB.size <= dynamicBudget) {
            dynamicA to dynamicB
        } else {
            val targetB = minOf(dynamicB.size, 2.coerceAtMost(dynamicBudget))
            val targetA = minOf(dynamicA.size, (dynamicBudget - targetB).coerceAtLeast(0))
            val extraB = (dynamicBudget - targetA - targetB).coerceAtLeast(0)
            dynamicA.take(targetA) to dynamicB.take(minOf(dynamicB.size, targetB + extraB))
        }

        // Put authored trap/exception drills first in Phase A, followed by dynamic conjugations
        val combined = authoredA + keptDynA + authoredB + keptDynB + authoredC
        return combined.map { ex ->
            val resolvedAudio = resolveAudioText(ex)
            if (resolvedAudio != ex.audioText) ex.copy(audioText = resolvedAudio) else ex
        }
    }

    fun buildForCheckpoint(questions: List<N5Exercise>, checkpointId: String): List<BuiltExercise> =
        questions.mapIndexed { idx, ex ->
            val kind = runCatching {
                LessonCurriculumCatalog.ExerciseKind.valueOf(ex.kind.uppercase())
            }.getOrDefault(LessonCurriculumCatalog.ExerciseKind.CHOICE)
            val explicitKey = if (kind == LessonCurriculumCatalog.ExerciseKind.LISTENING) {
                "listen_${checkpointId}_$idx"
            } else null
            val built = fromN5Exercise(ex, "${checkpointId}_q_$idx", audioKey = explicitKey)
            val resolvedAudio = resolveAudioText(built)
            if (resolvedAudio != built.audioText) built.copy(audioText = resolvedAudio) else built
        }

    fun fromLegacyLesson(lesson: LessonCurriculumCatalog.StructuredLesson): List<BuiltExercise> =
        lesson.exercises.mapIndexed { idx, ex ->
            val phase = when (ex.kind) {
                LessonCurriculumCatalog.ExerciseKind.CHOICE -> "A"
                LessonCurriculumCatalog.ExerciseKind.FILL_BLANK -> "B"
                LessonCurriculumCatalog.ExerciseKind.TILE_ORDER,
                LessonCurriculumCatalog.ExerciseKind.LISTENING,
                -> "C"
            }
            val built = BuiltExercise(
                id = "${lesson.id}_leg_$idx",
                phase = phase,
                kind = ex.kind,
                promptRu = ex.promptRu,
                promptJp = ex.promptJp,
                audioText = ex.audioText,
                hintRu = ex.hintRu,
                grammarId = ex.grammarId,
                commonTraps = ex.commonTraps,
                options = ex.options,
                correctIndex = ex.correctIndex,
                acceptedFillAnswers = ex.acceptedFillAnswers,
                orderedTiles = ex.orderedTiles,
                acceptedTileOrders = ex.acceptedTileOrders,
                explanationRu = ex.explanationRu,
            )
            val resolvedAudio = resolveAudioText(built)
            if (resolvedAudio != built.audioText) built.copy(audioText = resolvedAudio) else built
        }

    fun fromN5Exercise(ex: N5Exercise, id: String, audioKey: String? = null): BuiltExercise {
        val kind = runCatching {
            LessonCurriculumCatalog.ExerciseKind.valueOf(ex.kind.uppercase())
        }.getOrDefault(LessonCurriculumCatalog.ExerciseKind.CHOICE)
        return BuiltExercise(
            id = id,
            phase = ex.phase.uppercase().takeIf { it in setOf("A", "B", "C") } ?: "B",
            kind = kind,
            promptRu = ex.promptRu,
            promptJp = ex.promptJp,
            audioText = ex.audioText,
            audioKey = audioKey,
            options = ex.options,
            correctIndex = ex.correctIndex,
            acceptedFillAnswers = ex.acceptedFillAnswers,
            orderedTiles = ex.orderedTiles,
            acceptedTileOrders = ex.acceptedTileOrders,
            explanationRu = ex.explanationRu,
        )
    }

    private fun buildConjugationExercise(
        spec: N5ConjugationDrillSpec,
        id: String,
        typedProduction: Boolean = false,
    ): BuiltExercise? {
        val wordClass = mapWordClass(spec.wordType) ?: return null
        val drillWord = DrillWord(
            kanji = spec.dictionaryForm,
            reading = spec.reading,
            meaningRu = spec.meaningRu,
            meaningEn = "",
            wordClass = wordClass,
            jlpt = 5,
        )

        val normalizedTarget = spec.targetForm.uppercase()
        var extraAccepted: List<String> = emptyList()
        var shortExplanationSuffix = ""
        val excludedDistractors = HashSet<String>()

        val (targetLabelRu, correctKanji, correctReading, ruleNote) = when (normalizedTarget) {
            "PAST_NEGATIVE_NAKATTA", "PAST_NEGATIVE" -> {
                val neg = JapaneseConjugator.conjugate(drillWord, TargetForm.NEGATIVE)
                val pastNegK = if (neg.kanjiForm.endsWith("ない")) neg.kanjiForm.dropLast(2) + "なかった" else neg.kanjiForm + "かった"
                val pastNegR = if (neg.readingForm.endsWith("ない")) neg.readingForm.dropLast(2) + "なかった" else neg.readingForm + "かった"
                QuadStr("Прошедшее отрицание (〜なかった)", pastNegK, pastNegR, "${neg.ruleNoteRu} Затем い → かった.")
            }
            "CAUSATIVE_PASSIVE" -> {
                val cp = JapaneseConjugator.conjugateCausativePassive(drillWord)
                if (cp.shortKanji != null) {
                    extraAccepted = listOfNotNull(cp.shortKanji, cp.shortReading)
                    shortExplanationSuffix = " (разг. краткая: ${cp.shortKanji})"
                    excludedDistractors += cp.shortKanji
                }
                QuadStr("Каузатив-пассив (〜させられる)", cp.fullKanji, cp.fullReading, cp.ruleNoteRu)
            }
            else -> {
                val tf = mapTargetForm(normalizedTarget) ?: return null
                val res = JapaneseConjugator.conjugate(drillWord, tf)
                QuadStr(tf.labelRu, res.kanjiForm, res.readingForm, res.ruleNoteRu)
            }
        }

        val distractors = buildConjugationDistractors(
            drillWord = drillWord,
            normalizedTarget = normalizedTarget,
            correctKanji = correctKanji,
            excluded = excludedDistractors,
        )

        if (distractors.size < 2) return null
        val options = (listOf(correctKanji) + distractors)
            .distinct()
            .shuffled(Random(id.hashCode()))
        val correctIndex = options.indexOf(correctKanji)
        if (correctIndex < 0) return null

        val acceptedFillAnswers = (listOf(correctKanji, correctReading) + extraAccepted)
            .filter { it.isNotBlank() }
            .distinct()

        val classLabelRu = when (wordClass) {
            WordClass.GODAN -> "глагол 1-й группы (года́н)"
            WordClass.ICHIDAN -> "глагол 2-й группы (итида́н)"
            WordClass.SURU -> "неправильный глагол する"
            WordClass.KURU -> "неправильный глагол 来る"
            WordClass.ADJ_I -> "い-прилагательное"
            WordClass.ADJ_NA -> "な-прилагательное"
        }

        return BuiltExercise(
            id = id,
            phase = "A",
            kind = if (typedProduction) LessonCurriculumCatalog.ExerciseKind.FILL_BLANK else LessonCurriculumCatalog.ExerciseKind.CHOICE,
            promptRu = if (typedProduction) {
                "Введи форму ($targetLabelRu) для «${spec.meaningRu}»"
            } else {
                "Преобразуй «${spec.meaningRu}» в форму: $targetLabelRu"
            },
            promptJp = "${spec.dictionaryForm}（${spec.reading}）",
            audioText = correctKanji,
            hintRu = "Класс: $classLabelRu · можно вводить хираганой или ромадзи",
            options = options,
            correctIndex = correctIndex,
            acceptedFillAnswers = acceptedFillAnswers,
            explanationRu = "${spec.dictionaryForm} → $correctKanji（$correctReading）$shortExplanationSuffix. $ruleNote",
        )
    }

    private fun buildConjugationDistractors(
        drillWord: DrillWord,
        normalizedTarget: String,
        correctKanji: String,
        excluded: Set<String>,
    ): List<String> {
        val candidates = mutableListOf<String>()

        when (normalizedTarget) {
            "SOU_APPEARANCE", "SOU" -> {
                val k = drillWord.kanji
                val r = drillWord.reading
                when (drillWord.wordClass) {
                    WordClass.ADJ_I -> {
                        candidates += "${k}そう"
                        when {
                            r == "いい" || k == "良い" || (r.endsWith("いい") && !r.endsWith("かわいい")) -> {
                                val prefix = if (k.endsWith("いい") || k.endsWith("良い")) k.dropLast(2) else k.dropLast(1)
                                candidates += "${prefix}よそう"
                            }
                            r == "ない" || k == "無い" -> candidates += "なそう"
                            else -> candidates += "${k.dropLast(1)}さそう"
                        }
                        listOf(TargetForm.PAST, TargetForm.NEGATIVE, TargetForm.POLITE, TargetForm.TE_FORM)
                            .forEach { candidates += JapaneseConjugator.conjugate(drillWord, it).kanjiForm }
                    }
                    WordClass.ADJ_NA -> {
                        candidates += "${k}なそう"
                        candidates += "${k}さそう"
                        listOf(TargetForm.POLITE, TargetForm.NEGATIVE, TargetForm.PAST, TargetForm.TE_FORM)
                            .forEach { candidates += JapaneseConjugator.conjugate(drillWord, it).kanjiForm }
                    }
                    else -> {
                        candidates += "${k}そう"
                        listOf(TargetForm.POLITE, TargetForm.TE_FORM, TargetForm.POTENTIAL, TargetForm.VOLITIONAL, TargetForm.NEGATIVE)
                            .forEach { candidates += JapaneseConjugator.conjugate(drillWord, it).kanjiForm }
                    }
                }
            }
            "KEIGO_SONKEIGO", "SONKEIGO" -> {
                listOf(
                    TargetForm.KEIGO_KENJOUGO,
                    TargetForm.POLITE,
                    TargetForm.CAUSATIVE,
                    TargetForm.VOLITIONAL,
                    TargetForm.POTENTIAL,
                    TargetForm.TE_FORM,
                ).forEach { candidates += JapaneseConjugator.conjugate(drillWord, it).kanjiForm }
            }
            "KEIGO_KENJOUGO", "KENJOUGO" -> {
                listOf(
                    TargetForm.KEIGO_SONKEIGO,
                    TargetForm.POLITE,
                    TargetForm.CAUSATIVE,
                    TargetForm.VOLITIONAL,
                    TargetForm.POTENTIAL,
                    TargetForm.TE_FORM,
                ).forEach { candidates += JapaneseConjugator.conjugate(drillWord, it).kanjiForm }
            }
            "HONORIFIC_PASSIVE" -> {
                listOf(
                    TargetForm.CAUSATIVE,
                    TargetForm.VOLITIONAL,
                    TargetForm.KEIGO_KENJOUGO,
                    TargetForm.POTENTIAL,
                    TargetForm.POLITE,
                    TargetForm.CONDITIONAL_BA,
                    TargetForm.NEGATIVE,
                ).forEach { candidates += JapaneseConjugator.conjugate(drillWord, it).kanjiForm }
            }
            in setOf("POTENTIAL", "PASSIVE", "CAUSATIVE", "CAUSATIVE_PASSIVE", "CONDITIONAL_BA", "IMPERATIVE") -> {
                listOf(
                    TargetForm.POTENTIAL,
                    TargetForm.PASSIVE,
                    TargetForm.CAUSATIVE,
                    TargetForm.VOLITIONAL,
                    TargetForm.CONDITIONAL_BA,
                    TargetForm.POLITE,
                    TargetForm.TE_FORM,
                    TargetForm.NEGATIVE,
                    TargetForm.PAST,
                ).forEach { candidates += JapaneseConjugator.conjugate(drillWord, it).kanjiForm }
            }
            else -> {
                listOf(
                    TargetForm.POLITE,
                    TargetForm.NEGATIVE,
                    TargetForm.PAST,
                    TargetForm.TE_FORM,
                    TargetForm.VOLITIONAL,
                    TargetForm.CONDITIONAL_BA,
                ).forEach { candidates += JapaneseConjugator.conjugate(drillWord, it).kanjiForm }
            }
        }

        return candidates
            .filter { it != correctKanji && it !in excluded && it.isNotBlank() }
            .distinct()
            .take(3)
    }

    private data class QuadStr(val a: String, val b: String, val c: String, val d: String)

    private fun mapWordClass(raw: String): WordClass? = when (raw.uppercase()) {
        "GODAN" -> WordClass.GODAN
        "ICHIDAN" -> WordClass.ICHIDAN
        "SURU", "IRREGULAR_SURU" -> WordClass.SURU
        "KURU", "IRREGULAR_KURU" -> WordClass.KURU
        "ADJ_I", "I_ADJECTIVE" -> WordClass.ADJ_I
        "ADJ_NA", "NA_ADJECTIVE" -> WordClass.ADJ_NA
        else -> null
    }

    private fun mapTargetForm(raw: String): TargetForm? = when (raw.uppercase()) {
        "POLITE", "POLITE_MASU" -> TargetForm.POLITE
        "NEGATIVE", "NEGATIVE_NAI" -> TargetForm.NEGATIVE
        "PAST", "PAST_TA" -> TargetForm.PAST
        "TE_FORM" -> TargetForm.TE_FORM
        "POTENTIAL" -> TargetForm.POTENTIAL
        "PASSIVE" -> TargetForm.PASSIVE
        "CAUSATIVE" -> TargetForm.CAUSATIVE
        "VOLITIONAL" -> TargetForm.VOLITIONAL
        "CONDITIONAL_BA" -> TargetForm.CONDITIONAL_BA
        "IMPERATIVE" -> TargetForm.IMPERATIVE
        "SOU_APPEARANCE", "SOU" -> TargetForm.SOU_APPEARANCE
        "KEIGO_SONKEIGO", "SONKEIGO" -> TargetForm.KEIGO_SONKEIGO
        "KEIGO_KENJOUGO", "KENJOUGO" -> TargetForm.KEIGO_KENJOUGO
        "HONORIFIC_PASSIVE" -> TargetForm.HONORIFIC_PASSIVE
        else -> null
    }
}
