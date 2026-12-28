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
        val options: List<String> = emptyList(),
        val correctIndex: Int = 0,
        val acceptedFillAnswers: List<String> = emptyList(),
        val orderedTiles: List<String> = emptyList(),
        val acceptedTileOrders: List<List<String>> = emptyList(),
        val explanationRu: String,
    )

    fun buildForN5Lesson(
        lesson: N5CourseLesson,
        linkedGrammar: List<GrammarPoint>,
        maxTotal: Int = 16,
    ): List<BuiltExercise> {
        val phaseA = mutableListOf<BuiltExercise>()
        val phaseB = mutableListOf<BuiltExercise>()
        val phaseC = mutableListOf<BuiltExercise>()

        // 1. Dynamic Phase A drills from conjugationDrillSpecs
        lesson.conjugationDrillSpecs.take(6).forEachIndexed { idx, spec ->
            buildConjugationExercise(spec, "${lesson.id}_conj_$idx")?.let { phaseA += it }
        }

        // 2. Partition authored exercises into A / B / C
        lesson.exercises.forEachIndexed { idx, ex ->
            val built = fromN5Exercise(ex, "${lesson.id}_ex_$idx")
            when (built.phase) {
                "A" -> phaseA += built
                "C" -> phaseC += built
                else -> phaseB += built
            }
        }

        // 3. Dynamic Phase B Bunpro Fill-Blank drills from linked DB v5 grammar points
        val existingPrompts = (phaseA + phaseB + phaseC).mapTo(HashSet()) { it.promptJp }
        var addedDynamicB = 0
        for (gp in linkedGrammar) {
            if (addedDynamicB >= 3) break
            val fb = GrammarComparisonCatalog.buildFillBlankQuestion(gp) ?: continue
            val masked = "${fb.beforeBlank}【＿＿】${fb.afterBlank}"
            if (masked in existingPrompts) continue
            existingPrompts += masked
            phaseB += BuiltExercise(
                id = "${lesson.id}_bunpro_${gp.id}",
                phase = "B",
                kind = LessonCurriculumCatalog.ExerciseKind.FILL_BLANK,
                promptRu = "Вставь конструкцию 「${gp.titleJp}」 (${fb.translationRu})",
                promptJp = masked,
                audioText = "${fb.beforeBlank}${fb.acceptedAnswers.firstOrNull().orEmpty()}${fb.afterBlank}",
                acceptedFillAnswers = fb.acceptedAnswers,
                explanationRu = "${gp.titleJp}: ${gp.summaryRu}",
            )
            addedDynamicB++
        }

        val combined = phaseA + phaseB + phaseC
        return if (combined.size <= maxTotal) combined else {
            // Preserve balanced representation across phases when capping to maxTotal
            val capA = minOf(phaseA.size, 6)
            val capC = minOf(phaseC.size, 5)
            val capB = (maxTotal - capA - capC).coerceAtLeast(2)
            phaseA.take(capA) + phaseB.take(capB) + phaseC.take(capC)
        }
    }

    fun buildForCheckpoint(questions: List<N5Exercise>, checkpointId: String): List<BuiltExercise> =
        questions.mapIndexed { idx, ex -> fromN5Exercise(ex, "${checkpointId}_q_$idx") }

    fun fromLegacyLesson(lesson: LessonCurriculumCatalog.StructuredLesson): List<BuiltExercise> =
        lesson.exercises.mapIndexed { idx, ex ->
            val phase = when (ex.kind) {
                LessonCurriculumCatalog.ExerciseKind.CHOICE -> "A"
                LessonCurriculumCatalog.ExerciseKind.FILL_BLANK -> "B"
                LessonCurriculumCatalog.ExerciseKind.TILE_ORDER,
                LessonCurriculumCatalog.ExerciseKind.LISTENING,
                -> "C"
            }
            BuiltExercise(
                id = "${lesson.id}_leg_$idx",
                phase = phase,
                kind = ex.kind,
                promptRu = ex.promptRu,
                promptJp = ex.promptJp,
                audioText = ex.audioText,
                options = ex.options,
                correctIndex = ex.correctIndex,
                acceptedFillAnswers = ex.acceptedFillAnswers,
                orderedTiles = ex.orderedTiles,
                acceptedTileOrders = ex.acceptedTileOrders,
                explanationRu = ex.explanationRu,
            )
        }

    fun fromN5Exercise(ex: N5Exercise, id: String): BuiltExercise {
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
            options = ex.options,
            correctIndex = ex.correctIndex,
            acceptedFillAnswers = ex.acceptedFillAnswers,
            orderedTiles = ex.orderedTiles,
            acceptedTileOrders = ex.acceptedTileOrders,
            explanationRu = ex.explanationRu,
        )
    }

    private fun buildConjugationExercise(spec: N5ConjugationDrillSpec, id: String): BuiltExercise? {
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

        return BuiltExercise(
            id = id,
            phase = "A",
            kind = LessonCurriculumCatalog.ExerciseKind.CHOICE,
            promptRu = "Преобразуй «${spec.meaningRu}» в форму: $targetLabelRu",
            promptJp = "${spec.dictionaryForm}（${spec.reading}）",
            audioText = correctKanji,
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
