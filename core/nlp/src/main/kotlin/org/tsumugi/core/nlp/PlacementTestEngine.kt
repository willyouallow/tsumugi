package org.tsumugi.core.nlp

/**
 * Pure-Kotlin 3-minute diagnostic Placement Test engine (Kana -> N5 -> N4 -> N3)
 * used during onboarding or from Settings so returning learners can skip already-mastered
 * basics cleanly without grinding through Hiragana or Lesson 1.
 */
object PlacementTestEngine {

    enum class PlacementTier {
        KANA,
        N5,
        N4,
        N3,
    }

    enum class RecommendedStart(
        val titleRu: String,
        val subtitleRu: String,
        val skipKanaGate: Boolean,
        val baselineKnownJlptLevel: Int?, // null = none, 5 = mark N5 starter known, 4 = mark N5+N4 known
        val recommendedLessonId: String?,
        val preferLibraryStart: Boolean,
    ) {
        ZERO_KANA(
            titleRu = "Старт с «Ворот Каны»",
            subtitleRu = "Освоим хирагану и катакану за короткие микрошаги — затем сразу к курсу JLPT N5.",
            skipKanaGate = false,
            baselineKnownJlptLevel = null,
            recommendedLessonId = null,
            preferLibraryStart = false,
        ),
        N5_BEGINNER(
            titleRu = "Старт с JLPT N5 · Урок 1",
            subtitleRu = "Кана уже знакома! «Ворота Каны» открыты, начинаем курс N5 без ромадзи.",
            skipKanaGate = true,
            baselineKnownJlptLevel = null,
            recommendedLessonId = "n5_01",
            preferLibraryStart = false,
        ),
        N4_ELEMENTARY(
            titleRu = "Старт с JLPT N4 · Урок 1",
            subtitleRu = "База N5 уверена! Можно сразу переходить к курсу N4 и читать тексты N5/N4 в Библиотеке.",
            skipKanaGate = true,
            baselineKnownJlptLevel = 5,
            recommendedLessonId = "n4_01",
            preferLibraryStart = false,
        ),
        N3_IMMERSION(
            titleRu = "Иммерсия i+1 и Мост N3–N1",
            subtitleRu = "Отличный уровень N4+! Откроем полку i+1 в Библиотеке и продвинутый трек N3–N1.",
            skipKanaGate = true,
            baselineKnownJlptLevel = 4,
            recommendedLessonId = null,
            preferLibraryStart = true,
        ),
    }

    data class PlacementQuestion(
        val id: String,
        val tier: PlacementTier,
        val promptRu: String,
        val promptJp: String,
        val options: List<String>,
        val correctIndex: Int,
    )

    data class PlacementEvaluation(
        val recommendedStart: RecommendedStart,
        val kanaCorrect: Int,
        val n5Correct: Int,
        val n4Correct: Int,
        val n3Correct: Int,
        val totalCorrect: Int,
        val totalQuestions: Int,
    )

    val questions: List<PlacementQuestion> = listOf(
        // Tier 0: Kana (3)
        PlacementQuestion(
            id = "pl_kana_1",
            tier = PlacementTier.KANA,
            promptRu = "Как читается слово хираганой?",
            promptJp = "あたらしい",
            options = listOf("atarashii", "atamashii", "arashii", "ashitashii"),
            correctIndex = 0,
        ),
        PlacementQuestion(
            id = "pl_kana_2",
            tier = PlacementTier.KANA,
            promptRu = "Как читается слово катаканой?",
            promptJp = "レストラン",
            options = listOf("resutoran", "tesutoran", "resutason", "nesutoran"),
            correctIndex = 0,
        ),
        PlacementQuestion(
            id = "pl_kana_3",
            tier = PlacementTier.KANA,
            promptRu = "Выберите правильное чтение пары ловушек катаканы:",
            promptJp = "シャツ",
            options = listOf("shatsu", "shashi", "sotsu", "shanso"),
            correctIndex = 0,
        ),
        // Tier 1: JLPT N5 (3)
        PlacementQuestion(
            id = "pl_n5_1",
            tier = PlacementTier.N5,
            promptRu = "Какая частица нужна для места активного действия?",
            promptJp = "毎日、図書館（　）日本語を勉強します。",
            options = listOf("で", "に", "へ", "を"),
            correctIndex = 0,
        ),
        PlacementQuestion(
            id = "pl_n5_2",
            tier = PlacementTier.N5,
            promptRu = "Что означает эта фраза?",
            promptJp = "時間がないので、急ぎましょう。",
            options = listOf(
                "Времени нет, давайте поторопимся.",
                "Погода хорошая, давайте погуляем.",
                "Денег много, давайте купим.",
                "Уже поздно, давайте спать.",
            ),
            correctIndex = 0,
        ),
        PlacementQuestion(
            id = "pl_n5_3",
            tier = PlacementTier.N5,
            promptRu = "Выберите правильную вежливую просьбу от глагола 書く (писать):",
            promptJp = "ここに名前を（　）ください。",
            options = listOf("書いて", "書きて", "書って", "書いで"),
            correctIndex = 0,
        ),
        // Tier 2: JLPT N4 (3)
        PlacementQuestion(
            id = "pl_n4_1",
            tier = PlacementTier.N4,
            promptRu = "Какая форма выражает «выглядит так, будто скоро пойдёт дождь»?",
            promptJp = "空が暗いから、もうすぐ雨が（　）です。",
            options = listOf("降りそう", "降るそう", "降ったそう", "降ってそう"),
            correctIndex = 0,
        ),
        PlacementQuestion(
            id = "pl_n4_2",
            tier = PlacementTier.N4,
            promptRu = "Выберите верный страдательный залог (пассив): «Меня похвалил учитель»:",
            promptJp = "私は先生に（　）。",
            options = listOf("褒められました", "褒めさせました", "褒めました", "褒められましたて"),
            correctIndex = 0,
        ),
        PlacementQuestion(
            id = "pl_n4_3",
            tier = PlacementTier.N4,
            promptRu = "Какой уважительный глагол (сонкэйго) соответствует 食べる / 飲む?",
            promptJp = "どうぞお（　）ください。",
            options = listOf("召し上がり", "いただき", "伺い", "拝見し"),
            correctIndex = 0,
        ),
        // Tier 3: JLPT N3 (3)
        PlacementQuestion(
            id = "pl_n3_1",
            tier = PlacementTier.N3,
            promptRu = "Выберите конструкцию «благодаря тому, что...»:",
            promptJp = "先生の（　）、試験に合格できました。",
            options = listOf("おかげで", "せいで", "くせに", "わりに"),
            correctIndex = 0,
        ),
        PlacementQuestion(
            id = "pl_n3_2",
            tier = PlacementTier.N3,
            promptRu = "Что означает выражение 〜わけにはいかない?",
            promptJp = "約束したから、行かないわけにはいかない。",
            options = listOf(
                "Нельзя не пойти (морально/по обстоятельствам невозможно отказаться)",
                "Нет никакой необходимости идти",
                "Возможно, я не смогу пойти",
                "Я бы хотел пойти, но забыл",
            ),
            correctIndex = 0,
        ),
        PlacementQuestion(
            id = "pl_n3_3",
            tier = PlacementTier.N3,
            promptRu = "Выберите связку «несмотря на сильный дождь...»:",
            promptJp = "大雨（　）、試合は予定通り行われた。",
            options = listOf("にもかかわらず", "にしたがって", "をめぐって", "にくらべて"),
            correctIndex = 0,
        ),
    )

    fun evaluate(selectedByQuestionId: Map<String, Int>): PlacementEvaluation {
        var kana = 0
        var n5 = 0
        var n4 = 0
        var n3 = 0
        for (q in questions) {
            if (selectedByQuestionId[q.id] == q.correctIndex) {
                when (q.tier) {
                    PlacementTier.KANA -> kana++
                    PlacementTier.N5 -> n5++
                    PlacementTier.N4 -> n4++
                    PlacementTier.N3 -> n3++
                }
            }
        }
        val kanaOk = kana >= 2
        val n5Ok = kanaOk && n5 >= 2
        val n4Ok = n5Ok && n4 >= 2
        val n3Ok = n4Ok && n3 >= 2
        val rec = when {
            !kanaOk -> RecommendedStart.ZERO_KANA
            !n5Ok -> RecommendedStart.N5_BEGINNER
            !n4Ok -> RecommendedStart.N4_ELEMENTARY
            !n3Ok -> RecommendedStart.N4_ELEMENTARY
            else -> RecommendedStart.N3_IMMERSION
        }
        return PlacementEvaluation(
            recommendedStart = rec,
            kanaCorrect = kana,
            n5Correct = n5,
            n4Correct = n4,
            n3Correct = n3,
            totalCorrect = kana + n5 + n4 + n3,
            totalQuestions = questions.size,
        )
    }
}
