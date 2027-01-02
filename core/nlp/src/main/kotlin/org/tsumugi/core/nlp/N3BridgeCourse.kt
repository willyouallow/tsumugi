package org.tsumugi.core.nlp

import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.nlp.LessonCurriculumCatalog.ExerciseKind
import org.tsumugi.core.nlp.LessonCurriculumCatalog.LessonExample
import org.tsumugi.core.nlp.LessonCurriculumCatalog.LessonExercise
import org.tsumugi.core.nlp.LessonCurriculumCatalog.StructuredLesson
import org.tsumugi.core.nlp.LessonCurriculumCatalog.TheorySlide

/** Stable lesson and rule IDs keep completions and previously mined cards usable. */
object N3BridgeCourse {
    data class UnitSpec(
        val id: String,
        val number: Int,
        val titleRu: String,
        val titleJp: String,
        val ruleIds: List<String>,
        val linkedStoryId: String,
        val canDoRu: String,
    )

    val units = listOf(
        UnitSpec("n3_bridge_01", 1, "Пока есть время", "時間", listOf("n3_koro_ni_wa", "n3_shidai", "n3_ta_totan", "n3_tabi_ni", "n3_uchi_ni_n3"), "modern_n3_konbini_seasons", "Точно передавать временные границы, мгновенные переходы и повторяемость событий."),
        UnitSpec("n3_bridge_02", 2, "Процесс и завершение", "動作", listOf("n3_kake", "n3_kire_nai", "n3_tsuzukeru", "n3_zu_ni", "n3_ue_de"), "modern_n3_remote_work", "Описывать незавершённое действие, продолжение процесса и последовательность шагов."),
        UnitSpec("n3_bridge_03", 3, "Причина и вывод", "理由", listOf("n3_koto_kara", "n3_ni_yoru_to", "n3_okage_sei", "n3_wake_da", "n3_zuru_n3_moshikashitara"), "modern_n3_garbage_sorting", "Объяснять причины, ссылаться на источник и делать логический вывод."),
        UnitSpec("n3_bridge_04", 4, "Привычки и склонности", "傾向", listOf("n3_darake", "n3_furi_wo_suru", "n3_gachi", "n3_gimi", "n3_ppoi"), "modern_n2_digital_detox", "Описывать частые тенденции, лёгкие признаки и субъективное впечатление."),
        UnitSpec("n3_bridge_05", 5, "Чья точка зрения", "立場", listOf("n3_ni_kurabete", "n3_ni_taishite", "n3_ni_totte", "n3_to_shite", "n3_toshite_wa"), "modern_n2_workstyle_career", "Формулировать оценку с определённой позиции, роли и в сравнении."),
        UnitSpec("n3_bridge_06", 6, "О чём идёт речь", "話題", listOf("n3_muke_muki", "n3_ni_tsuite", "n3_ni_tsuite_kan_shite", "n3_ni_tsuke", "n3_ni_kagira_zu"), "modern_n3_used_bookstore", "Обозначать тему обсуждения, целевую аудиторию и охват явлений."),
        UnitSpec("n3_bridge_07", 7, "Мера и сравнение", "比較", listOf("n3_ba_hodo", "n3_hodo", "n3_koto_ka", "n3_sae_ba", "n3_sae_even"), "modern_n2_washoku_dashi", "Выражать степень, пропорциональную зависимость и минимальное условие."),
        UnitSpec("n3_bridge_08", 8, "Сочетание и контраст", "対比", listOf("n3_dake_de_naku", "n3_ippou_de", "n3_kawari_ni", "n3_koto_wa_koto_da_ga", "n3_to_ittemo"), "modern_n2_regional_revitalization", "Противопоставлять две стороны явления, замену и мягкие оговорки."),
        UnitSpec("n3_bridge_09", 9, "Обязанность и выбор", "判断", listOf("n3_beki_da", "n3_kara_ni_wa", "n3_koto_wa_dekiru_n3", "n3_te_kureru_yokatta", "n3_koto_ni_naru"), "modern_n2_disaster_preparedness", "Выражать долг, решимость, благодарность и официальный итог."),
        UnitSpec("n3_bridge_10", 10, "Условие и уступка", "条件", listOf("n3_baai", "n3_to_shite_mo_n3", "n3_toshitemo", "n3_koto_naku", "n3_toori_ni"), "modern_n3_shinkansen_ekiben", "Строить условные и уступительные фразы, следовать инструкции."),
        UnitSpec("n3_bridge_11", 11, "Видимость и вероятность", "推量", listOf("n3_ka_no_you_ni", "n3_ni_chigai_n3_sou_ni_nai", "n3_wake_de_wa_nai", "n3_wake_ga_nai", "n3_you_ni_mieru"), "everyday_n3_bell", "Точно разделять частичное отрицание, невозможность и внешнее впечатление."),
        UnitSpec("n3_bridge_12", 12, "Реакция и намерение", "意思", listOf("n3_kakeru_n3", "n3_koto_ni_wa", "n3_tsui_ni", "n3_you_to_shinai"), "graded_n3_stargazing", "Передавать отказ от попыток, долгожданный итог и эмоциональную реакцию."),
        UnitSpec("n3_bridge_13", 13, "В самый момент", "時点①", listOf("n3_saichuu", "n3_tokoro_ni", "n3_tokoro_datta", "n3_te_irai"), "starter_n3_night_train", "Описывать события в самый разгар действия и со времени важного момента."),
        UnitSpec("n3_bridge_14", 14, "Крайний срок и последовательность", "時点②", listOf("n3_te_kara_denai", "n3_aida_while", "n3_made_ni_deadline", "n3_to_douji", "n3_ka_to_omottara"), "extensive_n3_night_express", "Указывать дедлайны, одновременность и неожиданную смену событий."),
        UnitSpec("n3_bridge_15", 15, "Причина и оправдание", "原因①", listOf("n3_amari_ni", "n3_sei_ka", "n3_mono_dakara", "n3_bakari_ni"), "modern_n3_baito_cafe", "Объяснять сильное следствие, личное оправдание и досадную причину."),
        UnitSpec("n3_bridge_16", 16, "Результат и сожаление", "原因②", listOf("n3_kara_koso", "n3_ni_yori_cause", "n3_tame_da", "n3_kekka", "n3_ageku"), "graded_n3_library_rain", "Подчёркивать ключевую причину, официальную формулировку и итог долгих усилий."),
        UnitSpec("n3_bridge_17", 17, "Усиление и выделение", "強調①", listOf("n3_kurai_nara", "n3_nanka", "n3_koso", "n3_bakari_ka"), "graded_n3_craftsman", "Выделять главное слово в предложении и выражать резкое предпочтение."),
        UnitSpec("n3_bridge_18", 18, "Как уточнить сравнение", "強調②", listOf("n3_mo_ba_mo", "n3_hanmen", "n3_wa_mochiron", "n3_to_iu_yori", "n3_ni_kawatte"), "extensive_n3_clockmaker", "Уточнять определения, добавлять очевидные факты и показывать обратную сторону."),
        UnitSpec("n3_bridge_19", 19, "Что изменилось со временем", "変化①", listOf("n3_te_hajimete", "n3_ta_mama", "n3_tsuideni", "n3_te_kuru_change"), "extensive_n3_coastal_library", "Говорить о переменах, попутных делах и неизменном состоянии."),
        UnitSpec("n3_bridge_20", 20, "Действие в процессе", "変化②", listOf("n3_ta_tokoro", "n3_te_bakari", "n3_tochuu", "n3_uchi_ni_change", "n3_kiru_finish"), "modern_n3_remote_work", "Описывать момент сразу после действия, полпути и полное завершение."),
        UnitSpec("n3_bridge_21", 21, "Чувство, которое трудно скрыть", "感情①", listOf("n3_te_tamaranai", "n3_te_shikata", "n3_te_naranai", "n3_nai_de_irarenai"), "aozora_gongitsune", "Передавать невыносимые, спонтанные и непреодолимые чувства."),
        UnitSpec("n3_bridge_22", 22, "Желания и просьбы", "感情②", listOf("n3_zuni_irarenai", "n3_tagaru", "n3_te_moraitai_polite", "n3_to_ii_na", "n3_ba_ii_noni"), "aozora_mikan", "Выражать чужое желание, мягкие пожелания и сожаление о несбывшемся."),
        UnitSpec("n3_bridge_23", 23, "Отношение к предмету", "関係①", listOf("n3_ni_yotte_varies", "n3_ni_kanren", "n3_ni_tsuite_no", "n3_ni_taisuru"), "modern_n2_language_nuance", "Оформлять атрибутивные связки «связанный с», «в отношении», «зависит от»."),
        UnitSpec("n3_bridge_24", 24, "Критерии и границы", "関係②", listOf("n3_kara_miru", "n3_kara_iu", "n3_to_shite_no", "n3_wo_tsuujite_time", "n3_ni_kakete"), "modern_n2_workstyle_career", "Задавать критерии оценки, временные интервалы и протяжённость."),
        UnitSpec("n3_bridge_25", 25, "Как объяснить понятие", "伝聞①", listOf("n3_to_iu_koto", "n3_to_iu_koto_da", "n3_to_iu_no_wa", "n3_to_iu_to"), "modern_n2_washoku_dashi", "Давать точные определения, перефразировать смысл и приводить ассоциации."),
        UnitSpec("n3_bridge_26", 26, "Как передать чужие слова", "伝聞②", listOf("n3_tte_iu", "n3_to_sareru", "n3_to_ittemo_ii", "n3_to_no_koto", "n3_you_ni_tanomu"), "starter_n2_bookstore", "Передавать косвенную речь, официальные сообщения и просьбы третьих лиц."),
        UnitSpec("n3_bridge_27", 27, "Сомнение и вероятность", "可能性①", listOf("n3_to_wa_kagiranai", "n3_kamoshirenai_ga", "n3_osore", "n3_kanousei"), "modern_n2_disaster_preparedness", "Оценивать риски, вероятности и избегать категоричных обобщений."),
        UnitSpec("n3_bridge_28", 28, "Уверенность и оговорки", "可能性②", listOf("n3_ni_kimatte", "n3_rashii_style", "n3_mitai", "n3_wake_niwa_inai", "n3_nai_koto_wa_nai"), "modern_n2_digital_detox", "Выражать твёрдую уверенность, двойное отрицание и моральную невозможность."),
        UnitSpec("n3_bridge_29", 29, "Как переспросить и договориться", "会話①", listOf("n3_kke", "n3_no_kana", "n3_kotoni_natteiru", "n3_te_goran"), "modern_n3_baito_cafe", "Естественно переспрашивать, размышлять вслух и мягко предлагать попробовать."),
        UnitSpec("n3_bridge_30", 30, "Просьба, разрешение и отказ", "会話②", listOf("n3_saserareru_short", "n3_te_hoshikunai", "n3_nakute_sumimasu", "n3_temo_kamawanai", "n3_te_itadakemasuka"), "modern_n2_language_nuance", "Вежливо просить, давать разрешение и обходиться без лишних усилий."),
    )

    private fun header(unit: UnitSpec) = StructuredLesson(
        id = unit.id,
        number = unit.number,
        chapterId = "n3_bridge",
        stage = "N3",
        estimatedMinutes = unit.ruleIds.size * 3,
        titleRu = unit.titleRu,
        titleJp = unit.titleJp,
        subtitleRu = "Грамматика N3 · ${unit.ruleIds.size} конструкций",
        theorySlides = emptyList(),
        dialogue = emptyList(),
        vocabWords = emptyList(),
        kanjiChars = emptyList(),
        linkedStoryId = unit.linkedStoryId,
        exercises = emptyList(),
        canDoRu = unit.canDoRu,
    )

    val roadmap by lazy {
        units.map(::header) + LessonCurriculumCatalog.allLessons.filter { it.stage in setOf("N3", "N3→N2", "N2", "N1") }
    }

    /** Maps granular DB grammar categories into 10 broad semantic clusters to prevent singleton distractor leaks. */
    internal fun semanticCluster(category: String): String {
        val c = category.lowercase()
        return when {
            "time" in c || "timing" in c || "duration" in c || "sequence" in c || "moment" in c || "врем" in c -> "TIME"
            "cause" in c || "reason" in c || "result" in c || "причин" in c || "результ" in c -> "CAUSE"
            "contrast" in c || "concession" in c || "condition" in c || "услов" in c || "контраст" in c || "сравн" in c -> "CONTRAST"
            "degree" in c || "extent" in c || "comparison" in c || "emphasis" in c || "proportion" in c -> "DEGREE"
            "topic" in c || "relation" in c || "standpoint" in c || "role" in c || "perspective" in c || "target" in c -> "STANCE"
            "tendency" in c || "aspect" in c || "change" in c || "habit" in c || "appearance" in c || "state" in c -> "ASPECT"
            "emotion" in c || "desire" in c || "feeling" in c -> "EMOTION"
            "quote" in c || "hearsay" in c || "definition" in c || "speech" in c -> "QUOTATION"
            "possibility" in c || "certainty" in c || "inference" in c || "obligation" in c || "negation" in c -> "MODALITY"
            else -> "CONVERSATION"
        }
    }

    private fun normalizeOptionText(raw: String): String {
        val trimmed = raw.trim().trim('«', '»', '"')
        return trimmed.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    /** Splits a Japanese sentence into 4..6 natural bunsetsu tiles for sentence-assembly practice. */
    internal fun buildSentenceTiles(sentenceJp: String): List<String>? {
        val clean = sentenceJp.trim().trimEnd('。', '！', '？', '.', '!', '?')
        if (clean.length !in 8..28) return null
        val tokens = KuromojiMorphologicalEngine.shared.rawTokens(clean)
        if (tokens.size < 4) return null

        val bunsetsu = mutableListOf<String>()
        val attachPos1 = setOf("助詞", "助動詞", "記号")
        for (tok in tokens) {
            val surf = tok.surface.orEmpty()
            if (surf.isBlank()) continue
            val pos1 = tok.partOfSpeechLevel1.orEmpty()
            val pos2 = tok.partOfSpeechLevel2.orEmpty()
            val isPunct = surf in setOf("、", "。", "，", "・")
            val shouldAttach = bunsetsu.isNotEmpty() && (
                isPunct ||
                    pos1 in attachPos1 ||
                    pos2 == "接尾" ||
                    pos2 == "非自立"
                )
            if (shouldAttach) {
                bunsetsu[bunsetsu.lastIndex] = bunsetsu.last() + surf
            } else {
                bunsetsu += surf
            }
        }
        // Merge shortest adjacent pair while > 6 tiles so mobile touch targets stay clean
        while (bunsetsu.size > 6) {
            var bestIdx = 0
            var bestLen = Int.MAX_VALUE
            for (i in 0 until bunsetsu.lastIndex) {
                val combined = bunsetsu[i].length + bunsetsu[i + 1].length
                if (combined < bestLen) {
                    bestLen = combined
                    bestIdx = i
                }
            }
            bunsetsu[bestIdx] = bunsetsu[bestIdx] + bunsetsu.removeAt(bestIdx + 1)
        }
        return bunsetsu.takeIf { it.size in 4..6 && it.distinct().size == it.size }
    }

    fun lesson(
        unit: UnitSpec,
        rules: List<GrammarPoint>,
        vocabWords: List<String> = emptyList(),
        kanjiChars: List<String> = emptyList(),
        distractorPool: List<GrammarPoint> = rules,
    ): StructuredLesson {
        val byId = rules.associateBy { it.id }
        val points = unit.ruleIds.map { byId.getValue(it) }
        val pool = (if (distractorPool.size > points.size) distractorPool else rules)
            .distinctBy { it.id }

        val slides = points.map { point ->
            TheorySlide(
                headingRu = point.titleJp,
                bodyRu = point.summaryRu,
                formulaBox = point.formation,
                examples = point.examples.map { LessonExample(it.jp, it.reading, "", it.ru) },
                commonMistakeRu = point.nuanceRu,
            )
        }

        val interleaved = mutableListOf<LessonExercise>()
        var tilesAdded = 0

        points.forEachIndexed { idx, point ->
            val correctDisplay = normalizeOptionText(point.summaryRu)
            val targetCluster = semanticCluster(point.category)
            val otherCandidates = pool.filter {
                it.id != point.id && it.summaryRu.isNotBlank() && normalizeOptionText(it.summaryRu) != correctDisplay
            }
            val sameCluster = otherCandidates.filter { semanticCluster(it.category) == targetCluster }
            val orderedDistractors = (sameCluster + otherCandidates)
                .map { normalizeOptionText(it.summaryRu) }
                .distinct()
                .filter { it != correctDisplay }
            val offset = (point.id.hashCode() and 0x7FFFFFFF) % orderedDistractors.size.coerceAtLeast(1)
            val distractors = List(minOf(3, orderedDistractors.size)) { k ->
                orderedDistractors[(offset + k) % orderedDistractors.size]
            }
            val rawOptions = (listOf(correctDisplay) + distractors).distinct()
            val correctSlot = ((point.id.hashCode() and 0x7FFFFFFF) + idx) % rawOptions.size.coerceAtLeast(1)
            val rotated = if (rawOptions.size > 1) {
                val others = rawOptions.drop(1)
                buildList(rawOptions.size) {
                    addAll(others.take(correctSlot))
                    add(correctDisplay)
                    addAll(others.drop(correctSlot))
                }
            } else {
                rawOptions
            }
            val choiceEx = point.examples.last()
            interleaved += LessonExercise(
                kind = ExerciseKind.CHOICE,
                promptRu = "Какое значение передаёт ${point.titleJp} в этом предложении?",
                promptJp = choiceEx.jp,
                audioText = choiceEx.jp,
                options = rotated,
                correctIndex = rotated.indexOf(correctDisplay).coerceAtLeast(0),
                explanationRu = choiceEx.ru + "\n" + point.nuanceRu,
                grammarId = point.id,
            )

            // Interleave Bunpro Fill-in-Blank production with hintRu + commonTraps + completed sentence audio
            val gap = GrammarComparisonCatalog.buildFillBlankQuestion(point)
            if (gap != null) {
                val fullSentence = "${gap.beforeBlank}${gap.acceptedAnswers.firstOrNull().orEmpty()}${gap.afterBlank}"
                interleaved += LessonExercise(
                    kind = ExerciseKind.FILL_BLANK,
                    promptRu = "Вставь подходящую конструкцию: «${gap.translationRu}»",
                    promptJp = "${gap.beforeBlank}【＿＿】${gap.afterBlank}",
                    audioText = fullSentence,
                    acceptedFillAnswers = gap.acceptedAnswers,
                    explanationRu = "${point.titleJp} · ${point.summaryRu}\n${point.nuanceRu}".trim(),
                    hintRu = gap.hintRu.ifBlank { "Формула: ${point.formation}" },
                    grammarId = point.id,
                    commonTraps = gap.commonTraps,
                )
            }

            // Add up to 2 sentence-assembly TILE_ORDER drills per N3 unit using natural bunsetsu chunks
            if (tilesAdded < 2 && idx % 2 == 1) {
                val tileCandidate = point.examples.firstOrNull { buildSentenceTiles(it.jp) != null }
                val tiles = tileCandidate?.let { buildSentenceTiles(it.jp) }
                if (tileCandidate != null && tiles != null) {
                    interleaved += LessonExercise(
                        kind = ExerciseKind.TILE_ORDER,
                        promptRu = "Собери предложение с «${point.titleJp}»: «${tileCandidate.ru}»",
                        promptJp = "",
                        audioText = tileCandidate.jp,
                        orderedTiles = tiles,
                        explanationRu = "${tileCandidate.jp}\n${point.titleJp}: ${point.summaryRu}",
                        grammarId = point.id,
                    )
                    tilesAdded++
                }
            }
        }

        val subtitle = if (vocabWords.isNotEmpty() || kanjiChars.isNotEmpty()) {
            "N3 · ${unit.ruleIds.size} правил · ${vocabWords.size} слов · ${kanjiChars.size} кандзи"
        } else {
            "Грамматика N3 · ${unit.ruleIds.size} конструкций"
        }
        return header(unit).copy(
            subtitleRu = subtitle,
            theorySlides = slides,
            vocabWords = vocabWords,
            kanjiChars = kanjiChars,
            exercises = interleaved,
        )
    }
}
