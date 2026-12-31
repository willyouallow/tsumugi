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
        val id: String, val number: Int, val titleRu: String, val titleJp: String, val ruleIds: List<String>,
    )

    val units = listOf(
        UnitSpec("n3_bridge_01", 1, "Пока есть время", "時間", listOf("n3_koro_ni_wa", "n3_shidai", "n3_ta_totan", "n3_tabi_ni", "n3_uchi_ni_n3")),
        UnitSpec("n3_bridge_02", 2, "Процесс и завершение", "動作", listOf("n3_kake", "n3_kire_nai", "n3_tsuzukeru", "n3_zu_ni", "n3_ue_de")),
        UnitSpec("n3_bridge_03", 3, "Причина и вывод", "理由", listOf("n3_koto_kara", "n3_ni_yoru_to", "n3_okage_sei", "n3_wake_da", "n3_zuru_n3_moshikashitara")),
        UnitSpec("n3_bridge_04", 4, "Привычки и склонности", "傾向", listOf("n3_darake", "n3_furi_wo_suru", "n3_gachi", "n3_gimi", "n3_ppoi")),
        UnitSpec("n3_bridge_05", 5, "Чья точка зрения", "立場", listOf("n3_ni_kurabete", "n3_ni_taishite", "n3_ni_totte", "n3_to_shite", "n3_toshite_wa")),
        UnitSpec("n3_bridge_06", 6, "О чём идёт речь", "話題", listOf("n3_muke_muki", "n3_ni_tsuite", "n3_ni_tsuite_kan_shite", "n3_ni_tsuke", "n3_ni_kagira_zu")),
        UnitSpec("n3_bridge_07", 7, "Мера и сравнение", "比較", listOf("n3_ba_hodo", "n3_hodo", "n3_koto_ka", "n3_sae_ba", "n3_sae_even")),
        UnitSpec("n3_bridge_08", 8, "Сочетание и контраст", "対比", listOf("n3_dake_de_naku", "n3_ippou_de", "n3_kawari_ni", "n3_koto_wa_koto_da_ga", "n3_to_ittemo")),
        UnitSpec("n3_bridge_09", 9, "Обязанность и выбор", "判断", listOf("n3_beki_da", "n3_kara_ni_wa", "n3_koto_wa_dekiru_n3", "n3_te_kureru_yokatta", "n3_koto_ni_naru")),
        UnitSpec("n3_bridge_10", 10, "Условие и уступка", "条件", listOf("n3_baai", "n3_to_shite_mo_n3", "n3_toshitemo", "n3_koto_naku", "n3_toori_ni")),
        UnitSpec("n3_bridge_11", 11, "Видимость и вероятность", "推量", listOf("n3_ka_no_you_ni", "n3_ni_chigai_n3_sou_ni_nai", "n3_wake_de_wa_nai", "n3_wake_ga_nai", "n3_you_ni_mieru")),
        UnitSpec("n3_bridge_12", 12, "Реакция и намерение", "意思", listOf("n3_kakeru_n3", "n3_koto_ni_wa", "n3_tsui_ni", "n3_you_to_shinai")),
        UnitSpec("n3_bridge_13", 13, "В самый момент", "時点①", listOf("n3_saichuu", "n3_tokoro_ni", "n3_tokoro_datta", "n3_te_irai")),
        UnitSpec("n3_bridge_14", 14, "Крайний срок и последовательность", "時点②", listOf("n3_te_kara_denai", "n3_aida_while", "n3_made_ni_deadline", "n3_to_douji", "n3_ka_to_omottara")),
        UnitSpec("n3_bridge_15", 15, "Причина и оправдание", "原因①", listOf("n3_amari_ni", "n3_sei_ka", "n3_mono_dakara", "n3_bakari_ni")),
        UnitSpec("n3_bridge_16", 16, "Результат и сожаление", "原因②", listOf("n3_kara_koso", "n3_ni_yori_cause", "n3_tame_da", "n3_kekka", "n3_ageku")),
        UnitSpec("n3_bridge_17", 17, "Усиление и выделение", "強調①", listOf("n3_kurai_nara", "n3_nanka", "n3_koso", "n3_bakari_ka")),
        UnitSpec("n3_bridge_18", 18, "Как уточнить сравнение", "強調②", listOf("n3_mo_ba_mo", "n3_hanmen", "n3_wa_mochiron", "n3_to_iu_yori", "n3_ni_kawatte")),
        UnitSpec("n3_bridge_19", 19, "Что изменилось со временем", "変化①", listOf("n3_te_hajimete", "n3_ta_mama", "n3_tsuideni", "n3_te_kuru_change")),
        UnitSpec("n3_bridge_20", 20, "Действие в процессе", "変化②", listOf("n3_ta_tokoro", "n3_te_bakari", "n3_tochuu", "n3_uchi_ni_change", "n3_kiru_finish")),
        UnitSpec("n3_bridge_21", 21, "Чувство, которое трудно скрыть", "感情①", listOf("n3_te_tamaranai", "n3_te_shikata", "n3_te_naranai", "n3_nai_de_irarenai")),
        UnitSpec("n3_bridge_22", 22, "Желания и просьбы", "感情②", listOf("n3_zuni_irarenai", "n3_tagaru", "n3_te_moraitai_polite", "n3_to_ii_na", "n3_ba_ii_noni")),
        UnitSpec("n3_bridge_23", 23, "Отношение к предмету", "関係①", listOf("n3_ni_yotte_varies", "n3_ni_kanren", "n3_ni_tsuite_no", "n3_ni_taisuru")),
        UnitSpec("n3_bridge_24", 24, "Критерии и границы", "関係②", listOf("n3_kara_miru", "n3_kara_iu", "n3_to_shite_no", "n3_wo_tsuujite_time", "n3_ni_kakete")),
        UnitSpec("n3_bridge_25", 25, "Как объяснить понятие", "伝聞①", listOf("n3_to_iu_koto", "n3_to_iu_koto_da", "n3_to_iu_no_wa", "n3_to_iu_to")),
        UnitSpec("n3_bridge_26", 26, "Как передать чужие слова", "伝聞②", listOf("n3_tte_iu", "n3_to_sareru", "n3_to_ittemo_ii", "n3_to_no_koto", "n3_you_ni_tanomu")),
        UnitSpec("n3_bridge_27", 27, "Сомнение и вероятность", "可能性①", listOf("n3_to_wa_kagiranai", "n3_kamoshirenai_ga", "n3_osore", "n3_kanousei")),
        UnitSpec("n3_bridge_28", 28, "Уверенность и оговорки", "可能性②", listOf("n3_ni_kimatte", "n3_rashii_style", "n3_mitai", "n3_wake_niwa_inai", "n3_nai_koto_wa_nai")),
        UnitSpec("n3_bridge_29", 29, "Как переспросить и договориться", "会話①", listOf("n3_kke", "n3_no_kana", "n3_kotoni_natteiru", "n3_te_goran")),
        UnitSpec("n3_bridge_30", 30, "Просьба, разрешение и отказ", "会話②", listOf("n3_saserareru_short", "n3_te_hoshikunai", "n3_nakute_sumimasu", "n3_temo_kamawanai", "n3_te_itadakemasuka")),
    )

    private fun header(unit: UnitSpec) = StructuredLesson(
        id = unit.id, number = unit.number, chapterId = "n3_bridge", stage = "N3",
        estimatedMinutes = unit.ruleIds.size * 3, titleRu = unit.titleRu, titleJp = unit.titleJp,
        subtitleRu = "Грамматика N3 · ${unit.ruleIds.size} конструкций",
        theorySlides = emptyList(), dialogue = emptyList(), vocabWords = emptyList(),
        kanjiChars = emptyList(), exercises = emptyList(),
    )

    val roadmap by lazy {
        units.map(::header) + LessonCurriculumCatalog.allLessons.filter { it.stage in setOf("N3", "N3→N2", "N2", "N1") }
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
                headingRu = point.titleJp, bodyRu = point.summaryRu + "\n" + point.nuanceRu,
                formulaBox = point.formation,
                examples = point.examples.map { LessonExample(it.jp, it.reading, "", it.ru) },
            )
        }
        val meanings = points.mapIndexed { idx, point ->
            val otherCandidates = pool.filter {
                it.id != point.id && it.summaryRu.isNotBlank() && it.summaryRu != point.summaryRu
            }
            val sameCategory = otherCandidates.filter { it.category == point.category }
            val orderedDistractors = (sameCategory + otherCandidates).distinctBy { it.summaryRu }
            val offset = (point.id.hashCode() and 0x7FFFFFFF) % orderedDistractors.size.coerceAtLeast(1)
            val distractors = List(minOf(3, orderedDistractors.size)) { k ->
                orderedDistractors[(offset + k) % orderedDistractors.size].summaryRu
            }
            val rawOptions = (listOf(point.summaryRu) + distractors).distinct()
            val correctSlot = ((point.id.hashCode() and 0x7FFFFFFF) + idx) % rawOptions.size.coerceAtLeast(1)
            val rotated = if (rawOptions.size > 1) {
                val others = rawOptions.drop(1)
                buildList(rawOptions.size) {
                    addAll(others.take(correctSlot))
                    add(point.summaryRu)
                    addAll(others.drop(correctSlot))
                }
            } else {
                rawOptions
            }
            LessonExercise(
                kind = ExerciseKind.CHOICE,
                promptRu = "Какое значение передаёт ${point.titleJp} в этом примере?",
                promptJp = point.examples.last().jp,
                options = rotated,
                correctIndex = rotated.indexOf(point.summaryRu).coerceAtLeast(0),
                explanationRu = point.examples.last().ru + "\n" + point.nuanceRu,
            )
        }
        val blanks = points.mapNotNull { point ->
            val gap = GrammarComparisonCatalog.buildFillBlankQuestion(point) ?: return@mapNotNull null
            LessonExercise(
                kind = ExerciseKind.FILL_BLANK, promptRu = gap.translationRu,
                promptJp = "${gap.beforeBlank}（　）${gap.afterBlank}",
                acceptedFillAnswers = gap.acceptedAnswers,
                explanationRu = point.titleJp + " · " + point.summaryRu,
            )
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
            exercises = meanings + blanks,
        )
    }
}
