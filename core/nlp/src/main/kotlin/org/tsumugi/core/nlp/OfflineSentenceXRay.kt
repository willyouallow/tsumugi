package org.tsumugi.core.nlp

import org.tsumugi.core.model.GrammarMatch
import org.tsumugi.core.model.GrammarPoint
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.Lexeme

data class SentenceXRayToken(
    val surface: String,
    val readingHira: String,
    val baseForm: String,
    val posRu: String,
    val isParticle: Boolean,
    val isContentWord: Boolean,
    val inflectionNoteRu: String,
    val particleRoleRu: String,
    val glossRu: String,
    val glossEn: String,
    val jlpt: Int,
    val pitchPattern: String,
    val status: KnowledgeStatus,
    val lexeme: Lexeme?,
)

data class SentenceXRayResult(
    val sentenceJp: String,
    val tokens: List<SentenceXRayToken>,
    val grammarMatches: List<GrammarMatch>,
    val knownContentPercent: Int,
)

/**
 * 100% offline morphological + grammar + particle X-Ray analyzer for any Japanese sentence.
 * Combines Kuromoji IPADIC tokenization, GrammarDetector (469 N5-N1 patterns),
 * particle/auxiliary/dependent-noun/suffix explanations, and the learner's live Knowledge Graph.
 */
object OfflineSentenceXRay {

    private val particleRolesRu: Map<String, String> = mapOf(
        "は" to "тема предложения («что касается…»)",
        "が" to "подлежащее / фокус внимания",
        "を" to "прямой объект действия, маршрут или покидание места",
        "に" to "направление, время, адресат, место, цель или агент пассива",
        "で" to "место действия, инструмент или способ",
        "へ" to "направление движения («к», «в сторону»)",
        "と" to "«и» (исчерпывающий список), «с кем-то» или цитата",
        "の" to "принадлежность / определение («чей», «из»)",
        "も" to "«тоже», «также»",
        "から" to "«от / с» или причина «потому что»",
        "まで" to "«до» (предел во времени или пространстве)",
        "より" to "сравнение («чем…»)",
        "か" to "вопрос или выбор «или»",
        "よ" to "акцент, новая информация для собеседника",
        "ね" to "поиск согласия («правда ведь?», «да?»)",
        "けど" to "мягкое «но / хотя» (разговорное)",
        "けれど" to "«но / хотя»",
        "けれども" to "«но / однако»",
        "ので" to "мягкая объективная причина «поскольку»",
        "のに" to "«несмотря на то что» (удивление/досада)",
        "て" to "связка действий, причина или просьба (て-форма)",
        "ば" to "условие «если»",
        "たら" to "условие / «после того как»",
        "ながら" to "одновременное действие («делая…, одновременно…»)",
        "だけ" to "«только», «лишь»",
        "しか" to "«только» (с отрицательным глаголом)",
        "ばかり" to "«только что» или «сплошь / только это»",
        "など" to "«и так далее», «например»",
        "や" to "«и» (неисчерпывающий перечень)",
    )

    private val dependentAndSuffixRolesRu: Map<String, String> = mapOf(
        "いる" to "вспом. глагол состояния / процесса (〜ている)",
        "てる" to "разг. форма 〜ている (процесс / состояние)",
        "ある" to "результат действия (〜てある)",
        "おく" to "действие заранее / впрок (〜ておく)",
        "しまう" to "завершённость / сожаление (〜てしまう)",
        "みる" to "попробовать сделать (〜てみる)",
        "くる" to "изменение к настоящему / приближение (〜てくる)",
        "いく" to "развитие в будущее / удаление (〜ていく)",
        "くれる" to "действие в мою пользу (〜てくれる)",
        "もらう" to "получить услугу (〜てもらう)",
        "あげる" to "сделать для другого (〜てあげる)",
        "くださる" to "вежливое действие в мою пользу (〜てくださる)",
        "こと" to "субстантиватор («то, что…» / факт)",
        "もの" to "вещь / предмет / пояснение (もの)",
        "の" to "субстантиватор / пояснение (んです)",
        "ん" to "разг. пояснение (んです / のです)",
        "よう" to "образ / цель / впечатление (よう)",
        "ため" to "цель («ради / чтобы») или причина",
        "はず" to "логическое ожидание («должно быть»)",
        "つもり" to "намерение («собираюсь»)",
        "さん" to "вежливый суффикс к имени",
        "ちゃん" to "ласковый суффикс к имени",
        "くん" to "дружеский суффикс (чаще к юношам)",
        "様" to "высоковежливый суффикс к имени",
        "さま" to "высоковежливый суффикс к имени",
        "達" to "суффикс множественного числа (люди)",
        "たち" to "суффикс множественного числа (люди)",
        "円" to "счётный суффикс: иены",
        "年" to "счётный суффикс: годы",
        "月" to "счётный суффикс: месяцы",
        "日" to "счётный суффикс: дни / числа",
        "時" to "счётный суффикс: часы (время)",
        "分" to "счётный суффикс: минуты",
        "人" to "счётный суффикс: люди",
        "回" to "счётный суффикс: разы",
        "階" to "счётный суффикс: этажи",
        "的" to "суффикс な-прилагательного («-ский / -ный»)",
        "中" to "суффикс «в процессе / в течение / внутри»",
        "方" to "суффикс «способ / сторона» (〜方)",
    )

    fun analyze(
        sentenceJp: String,
        grammarCatalog: List<GrammarPoint>,
        lookupLexeme: (surface: String, baseForm: String, readingHira: String) -> Lexeme?,
        statusLookup: (knowledgeKey: String) -> KnowledgeStatus,
    ): SentenceXRayResult {
        val clean = sentenceJp.trim()
        if (clean.isEmpty()) {
            return SentenceXRayResult("", emptyList(), emptyList(), 100)
        }

        val kuromojiTokens = KuromojiMorphologicalEngine.shared.rawTokens(clean)
        val resultTokens = mutableListOf<SentenceXRayToken>()
        var contentTotal = 0
        var contentKnown = 0

        for (raw in kuromojiTokens) {
            val surf = raw.surface
            if (surf.isBlank() || isPunctuation(surf)) continue

            val pos1 = raw.partOfSpeechLevel1.orEmpty()
            val pos2 = raw.partOfSpeechLevel2.orEmpty()
            val conjForm = raw.conjugationForm.orEmpty()
            val base = raw.baseForm?.takeIf { it.isNotBlank() && it != "*" } ?: surf
            val rawReading = raw.reading?.takeIf { it.isNotBlank() && it != "*" }
            val readingHira = when {
                rawReading != null -> KanaUtils.katakanaToHiragana(rawReading)
                !KanaUtils.containsKanji(surf) -> KanaUtils.katakanaToHiragana(surf)
                else -> ""
            }

            val isParticle = pos1 == "助詞"
            val isAux = pos1 == "助動詞"
            val isDependentOrSuffix = pos2 == "非自立" || pos2 == "接尾"
            val isContent = pos1 in setOf("名詞", "動詞", "形容詞", "副詞", "連体詞", "感動詞", "接続詞") &&
                !isDependentOrSuffix

            val roleFromDependent = if (isDependentOrSuffix) {
                dependentAndSuffixRolesRu[base] ?: dependentAndSuffixRolesRu[surf].orEmpty()
            } else {
                ""
            }
            val lex = if (isContent || (isDependentOrSuffix && roleFromDependent.isBlank())) {
                lookupLexeme(surf, base, readingHira)
            } else {
                null
            }
            val effectiveReading = readingHira.ifBlank { lex?.reading.orEmpty() }
            val key = lex?.knowledgeKey ?: if (effectiveReading.isNotBlank()) "$base::$effectiveReading" else base
            val status = if (isContent) statusLookup(key) else KnowledgeStatus.IGNORED

            if (isContent) {
                contentTotal++
                if (status == KnowledgeStatus.KNOWN || status == KnowledgeStatus.IGNORED) {
                    contentKnown++
                }
            }

            val posRu = mapPosToRu(pos1, pos2)
            val inflectionNoteRu = buildInflectionNote(surf, base, pos1, conjForm)
            val particleRoleRu = when {
                isAux -> auxRoleRu(surf, base).ifBlank { particleRolesRu[surf] ?: particleRolesRu[base].orEmpty() }
                isParticle -> particleRolesRu[surf] ?: particleRolesRu[base] ?: auxRoleRu(surf, base)
                roleFromDependent.isNotBlank() -> roleFromDependent
                else -> ""
            }

            resultTokens.add(
                SentenceXRayToken(
                    surface = surf,
                    readingHira = effectiveReading,
                    baseForm = base,
                    posRu = posRu,
                    isParticle = isParticle,
                    isContentWord = isContent,
                    inflectionNoteRu = inflectionNoteRu,
                    particleRoleRu = particleRoleRu,
                    glossRu = lex?.glossRu.orEmpty(),
                    glossEn = lex?.glossEn.orEmpty(),
                    jlpt = lex?.jlpt ?: 0,
                    pitchPattern = lex?.pitchPattern.orEmpty(),
                    status = status,
                    lexeme = lex,
                )
            )
        }

        val grammarMatches = GrammarDetector.detect(clean, grammarCatalog)
        val knownPct = if (contentTotal == 0) 100 else ((contentKnown * 100) / contentTotal)

        return SentenceXRayResult(
            sentenceJp = clean,
            tokens = resultTokens,
            grammarMatches = grammarMatches,
            knownContentPercent = knownPct,
        )
    }

    private fun isPunctuation(s: String): Boolean =
        s.all { ch -> ch in "。、！？「」『』（）()【】《》〜～・…―—,.!?:;；：“”‘’\"' \t\n\r　" }

    private fun mapPosToRu(pos1: String, pos2: String): String = when (pos1) {
        "名詞" -> when (pos2) {
            "形容動詞語幹" -> "な-прилагательное"
            "代名詞" -> "Местоимение"
            "数" -> "Числительное"
            "固有名詞" -> "Имя собственное"
            "非自立" -> "Служебное сущ."
            "接尾" -> "Суффикс"
            else -> "Существительное"
        }
        "動詞" -> if (pos2 == "非自立") "Вспом. глагол" else "Глагол"
        "形容詞" -> "い-прилагательное"
        "助詞" -> "Частица"
        "助動詞" -> "Связка / суффикс"
        "副詞" -> "Наречие"
        "接続詞" -> "Союз"
        "連体詞" -> "Определение"
        "感動詞" -> "Междометие"
        "接頭詞" -> "Префикс"
        else -> "Элемент"
    }

    private fun buildInflectionNote(surface: String, base: String, pos1: String, conjForm: String): String {
        if (surface == base) return ""
        val formRu = when {
            conjForm.contains("未然") -> "основа на -а (отрицание / пассив / побуждение)"
            conjForm.contains("連用") -> "соединительная основа (ます / て / た)"
            conjForm.contains("仮定") -> "условная форма (ば)"
            conjForm.contains("命令") -> "повелительная форма"
            else -> ""
        }
        return if (pos1 in setOf("動詞", "形容詞")) {
            if (formRu.isNotBlank()) "словарь: $base · $formRu" else "словарь: $base"
        } else {
            ""
        }
    }

    private fun auxRoleRu(surface: String, base: String): String = when {
        base == "です" || surface == "です" || surface == "でし" -> "вежливая связка «является»"
        base == "だ" -> "простая связка «является» (нейтрально-простой стиль)"
        base == "ます" || surface.startsWith("まし") || surface == "ます" -> "вежливая форма глагола"
        base == "た" -> "прошедшее время / завершённость"
        base == "ない" || surface == "ない" || surface == "ん" -> "отрицание («не»)"
        base == "たい" || surface == "たい" -> "желание («хочу…»)"
        base == "れる" || base == "られる" -> "пассив / потенциал / уважение"
        base == "せる" || base == "させる" -> "побудительный залог («заставить/разрешить»)"
        base == "う" || base == "よう" -> "волевая форма / предположение («давай… / наверное»)"
        base == "そうだ" -> "впечатление («выглядит…») / пересказ («говорят…»)"
        base == "らしい" || base == "ようだ" -> "предположение / впечатление"
        else -> ""
    }
}
