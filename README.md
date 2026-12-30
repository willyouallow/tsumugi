<div align="center">

# 紡ぎ Tsumugi

**Офлайн-приложение для изучения японского языка на Android — от азбуки и JLPT N5 до свободного чтения книг, манги и видео**

*Offline-first Russian-first Japanese learning and immersion suite for Android (`arm64-v8a`)*

[![Latest Release](https://img.shields.io/github/v/release/willyouallow/tsumugi?style=for-the-badge&color=B3473C&label=APK%20Release)](https://github.com/willyouallow/tsumugi/releases/latest)
[![CI](https://img.shields.io/github/actions/workflow/status/willyouallow/tsumugi/ci.yml?style=for-the-badge&label=CI%20Build)](https://github.com/willyouallow/tsumugi/actions/workflows/ci.yml)
[![Platform](https://img.shields.io/badge/Android-ARM64%20(API%2026%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/willyouallow/tsumugi/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/Code-GPL--3.0--or--later-4E6E58?style=for-the-badge)](LICENSE)
[![Offline](https://img.shields.io/badge/100%25%20Offline-Zero%20Telemetry-2B3A42?style=for-the-badge)](#возможности)

**[Скачать готовый APK (GitHub Releases)](https://github.com/willyouallow/tsumugi/releases/latest)** · **[Скриншоты](#скриншоты)** · **[Возможности](#возможности)** · **[Архитектура](#архитектура-21-модуль)** · **[Сборка](#сборка-и-тестирование)** · **[English Summary](#english-summary)**

</div>

---

## Что такое Tsumugi

**Tsumugi (紡ぎ — «прядение нитей»)** — бесплатная open-source программа для изучения японского языка на Android, объединяющая **структурированный курс**, **интервальные повторения FSRS-5**, **офлайн японско-русский словарь на 255 768 слов**, **читалку книг и манги с фуриганой и OCR**, **видеоплеер с субтитрами** и **613 студийных аудиозаписей** поверх единого **Графа Знаний**.

Всё работает **полностью офлайн**, без подписок, без аккаунтов, без рекламы и без телеметрии.

> **Установка на Android:** откройте [последний релиз](https://github.com/willyouallow/tsumugi/releases/latest), скачайте **`Tsumugi-v6.4.1-arm64-v8a.apk`** и установите. При первом запуске приложение за несколько секунд распакует встроенную офлайн-базу словаря и курса (~117 МБ) — подключение к интернету не требуется.

---

## Скриншоты

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/01_course.png" width="250" alt="Главный экран курса и ежедневный маршрут" /><br />
      <b>Курс и план дня</b>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/02_lesson.png" width="250" alt="Интерактивный урок JLPT N5" /><br />
      <b>Интерактивные уроки N5–N4</b>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/03_practice.png" width="250" alt="10 встроенных тренажёров" /><br />
      <b>10 студий практики</b>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/04_reader.png" width="250" alt="Читалка японских книг с адаптивной фуриганой" /><br />
      <b>Читалка с фуриганой и разбором</b>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/05_dictionary.png" width="250" alt="Офлайн словарь с питч-акцентом и примерами Tatoeba" /><br />
      <b>Словарь, питч и примеры i+1</b>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/06_library.png" width="250" alt="Библиотека иммерсии: книги, манга, видео, новости" /><br />
      <b>Библиотека иммерсии</b>
    </td>
  </tr>
</table>

---

## Возможности

### Курс с нуля до JLPT N3 (47 уроков + 30 модулей N3)
- **2-шаговый онбординг и 3-минутный Placement Test** — можно начать с нуля или сразу определить текущий уровень.
- **«Ворота Каны» (31 микрошаг)** — хирагана и катакана с мнемониками, прописью KanjiVG, минимальными парами и озвучкой.
- **JLPT N5 (25 уроков) + JLPT N4/N4+ (22 урока · 5 модулей)** — уроки в формате `練習A → 練習B → 練習C`: теория, озвученные диалоги с фуриганой только над незнакомыми кандзи, офлайн-разбор предложения в 1 нажатие, карточка кандзи внутри урока и контрольные (`Smart Skip` при `>= 75%` известных слов).
- **Мост JLPT N3 (30 юнитов)** — все 140 конструкций N3 с примерами.
- **613 студийных аудиозаписей (Kokoro-82M Opus)** — все диалоги, рассказы, упражнения и экзаменационные задачи `聴解`, включая **фоновое аудио с экрана блокировки**.
- **Треки совместимости по учебникам** — неофициальные поглавные планы лексики и грамматики для самостоятельных занятий по популярным учебникам (Genki I/II, Minna no Nihongo I/II, Tobira).

### Единый Граф Знаний и FSRS-5
- **FSRS-5** с прогнозом времени очереди (`~ N мин`), отменой опечаток, дневным лимитом повторений, режимом отпуска (`Vacation Freeze`) и студийным контекстным аудио на карточках.
- **Работа со сложными карточками (Leeches)** — 34 группы похожих иероглифов-близнецов (`待/持/特/時`) и **фонетические ряды Keisei (`形声`)**.
- **662 авторских русских мнемоники** для всех кандзи N5–N3 и очищенные контекстные подсказки для N2–N1 (**100% Joyo 2 136/2 136** с русскими значениями).
- **Импорт Anki `.apkg`** (до 10 000 карточек), **JSON-бэкап** и опциональная синхронизация **WebDAV** (`ETag` / `If-Match` / `If-None-Match: *`) с изолированным шифрованием секретов в Android KeyStore.

### 10 встроенных тренажёров («Практика»)
1. **Справочник грамматики N5–N1** — **397** конструкций, контекстный ввод с IME `Romaji → ひらがな`, **37 таблиц нюансов (`〇 / △ / ×`)** и раздел управления падежей RU→JP.
2. **Кандзи и каллиграфия** — 2 136 Дзёё, матрица 214 радикалов Канси, анимация и тренажёр порядка черт **KanjiVG** (6 585 символов).
3. **Спряжения и пары `自動詞 (が) ↔ 他動詞 (を)`** — алгоритмический спрягатель и блиц по 107 парам переходных/непереходных глаголов.
4. **Числа, цены, даты и 60-сек аудиоблиц** — 16 счётных суффиксов и визуальное разбиение `万`.
5. **Питч-акцент и Shadowing** — минимальные пары и запись голоса с наложением эталонной кривой $F_0$.
6. **Подкаст и экзамен `聴解`** — 30 экзаменационных аудирований и фоновый плейлист диалогов курса.
7. **Активный вывод** — 100 офлайн-упражнений перевода RU→JP с проверкой через Kuromoji и 10 тем мини-дневника `日記`.
8. **Сиритори (`しりとり`)** — офлайн-игра в слова на базе словаря из 255 768 статей.
9. **Японские кроссворды** — генерация по словам из FSRS / JLPT.
10. **Пробный экзамен JLPT (N5–N4)** — 4 секции (лексика, грамматика, чтение `読解`, аудирование) со шкалой 0–180.

### Иммерсия: книги, манга (OCR), видео и словарь
- **Офлайн-словарь на 255 768 слов** (JMdict + Warodai RU + Kanjium питч + 54 994 примера Tatoeba с персональным подбором `i+1` + рукописный ввод + импорт **Yomitan `.zip`** + системный перевод выделенного текста через Android `ACTION_PROCESS_TEXT`).
- **Читалка книг (EPUB / TXT / Web / YouTube)** — горизонтальный и вертикальный (`縦書き`) режимы, Tap-to-Peek фуригана, предпросмотр сложности книги `«+X%»` и **69 встроенных текстов** (20 адаптированных рассказов, 9 объёмных рассказов N5+/N4/N3, 10 сюжетных рассказов курса и 10 бытовых мини-текстов с вопросами `読解`, 14 классических произведений Aozora Bunko, 6 лёгких новостей).
- **Читалка манги (CBZ / ZIP / PDF / Mokuro)** — RTL-просмотр, оверлеи Mokuro и **офлайн ONNX Manga-OCR** (выделение облачка, распознавание и добавление в FSRS; модель скачивается по желанию с проверкой SHA-256).
- **Видеоплеер (Media3 ExoPlayer)** — субтитры `.srt`/`.ass` с кликабельным разбором Kuromoji и майнингом карточек с кадром и аудиофрагментом.
- **Темы Wabi-Sabi** — светлая Washi, тёмная AMOLED Sumi и высококонтрастная E-Ink.

---

## English Summary

**Tsumugi (紡ぎ)** is an open-source (`GPL-3.0-or-later` code), offline-first, Russian-first Japanese learning and immersion suite for Android (`arm64-v8a`, API 26+):
- **Structured Course:** 31-step Kana Gate, 47 authored JLPT N5 + N4 lessons (`練習A→B→C`), 30 N3 bridge units, and **613 bundled Kokoro-82M Opus studio audio tracks** (including lock-screen commute playback).
- **Unified Knowledge Graph & FSRS-5:** Queue ETA, typo recovery, daily review cap, vacation freeze, leech rescue with confusable kanji twins, Keisei phonetic series, 662 hand-crafted Russian N5–N3 kanji mnemonics, `.apkg` import, and ETag-checked WebDAV JSON sync.
- **Full Immersion Suite:** 255,768-entry offline dictionary (JMdict + Warodai RU + Kanjium pitch + 54,994 Tatoeba `i+1` sentences + Yomitan `.zip` import + system `ACTION_PROCESS_TEXT` lookup), Kuromoji EPUB/TXT/Web/YouTube reader (69 built-in texts, `縦書き`, Tap-to-Peek furigana), CBZ/PDF/Mokuro manga reader with on-demand SHA-256-verified **offline ONNX Manga-OCR**, and Media3 video player with subtitle mining.

---

## Встроенное офлайн-ядро (`tsumugi_core.db.gz`, Schema v8_7)

- **255 768** лексем `JMdict` (EN `CC BY-SA 4.0` + русские статьи Warodai `CC BY-NC-ND 3.0`, 0 заглушек `см./ср.` по всему JLPT N5–N1) + питч-акценты `Kanjium` + поиск FTS5
- **54 994** примера `Tatoeba` (`CC BY 2.0 FR`, с кликабельными ссылками `Tatoeba #ID`) + **73 308** связей `Tanaka Corpus`
- **13 108** кандзи `KANJIDIC2` (**100% Joyo 2 136/2 136** на русском, 662 ручных мнемоники N5–N3) + **6 585** векторов черт `KanjiVG` (`CC BY-SA 3.0`)
- **397** грамматических конструкций N5–N1 + **2 095** элементов в `course_packs` + **69** встроенных текстов + **613** студийных записей `Kokoro-82M` (`Apache 2.0`)

## Архитектура (21 модуль)

| Модуль | Назначение |
| :--- | :--- |
| `app/` | Точка входа (`v6.4.1`, `versionCode = 29`, R8 + ProGuard, HTTPS-only, без телеметрии, опциональная подпись Release), 4-вкладочная навигация (`Учёба` · `Чтение` · `Словарь` · `Граф`), `ProcessTextLookupActivity`, `TsumugiCommuteAudioService` |
| `core/model/` | Чистые доменные модели курса, FSRS-5, графа знаний и медиа |
| `core/nlp/` | Синглтон **Kuromoji IPADIC**, `TatoebaIPlusOneRanker`, `OfflineSentenceXRay`, `PlacementTestEngine`, `KanaCurriculum`, `KeiseiPhoneticEngine`, `TransitivityPairsCatalog`, `JapaneseConjugator`, `GrammarComparisonCatalog` (37 таблиц), `KanjiStrokeEngine` |
| `core/knowledge/` | FSRS-5, `FsrsAnalyticsEngine`, `CourseDripPlanner`, **Room v8** (`exportSchema = true`, миграции `2→8`), транзакционный импорт, SQL `INNER JOIN` очереди, per-slot `KeystoreSecretBox`, v8 JSON/WebDAV бэкапы |
| `core/dictionary/` | `CoreDbBootstrapper` (атомарная распаковка `tsumugi_core_v8_7.db`), `CoreDictionaryRepository`, `N5CourseRepository`, потоковый импорт **Yomitan `.zip`** |
| `core/audio/` | `TsumugiAudioEngine` (Opus-аудио курса, локальные аудиопаки, AOSP TTS), `TsumugiCommuteAudioService`, `ShadowingRecorder` |
| `core/ocr/` | Офлайн **Manga-OCR (ONNX Runtime ARM64)** + `ModelCatalogManager` (пиннованные commit SHA HuggingFace, `Mutex`, лимиты байт, проверка SHA-256) |
| `core/sync/` | Опциональный **WebDAV** (`ETag`/`If-Match`/`If-None-Match: *`, защита от параллельного синка) + 6 встроенных лёгких новостей |
| `core/anki/` | Безопасный потоковый импорт **Anki `.apkg`** (защита от zip-slip и zip-бомб) |
| `core/ai/` | Строго опциональный BYOK AI-сенсей (выключен по умолчанию, 0 запросов без ключа пользователя) |
| `core/designsystem/` | Темы Wabi-Sabi (Washi / Sumi AMOLED / E-Ink), `PitchAccentDiagram`, `KanjiPracticeCanvas`, `HandwritingSearchPad` |
| `feature/*` | 10 независимых фича-модулей: `library`, `reader`, `manga`, `video`, `srs`, `drills`, `kanji`, `grammar`, `dictionary`, `progress` |

---

## Сборка и тестирование

Требования: **JDK 21**, **Python 3.11+** (с SQLite FTS5) и **Android SDK Platform 37.2** (`sdkmanager "platforms;android-37.2"`). Целевая архитектура: **`arm64-v8a`**.

```bash
# 1. Проверить встроенную БД, аудио и сгенерировать тестовую фикстуру
python3 data-pipeline/build_release.py --mode verify --test-fixture

# 2. Запустить все 21 модуль unit-тестов и собрать Debug APK
./gradlew testDebugUnitTest :app:assembleDebug

# 3. Собрать Release APK (R8) и проверить целостность ассетов
./gradlew :app:assembleRelease :app:lintVitalRelease
python3 data-pipeline/verify_apk.py app/build/outputs/apk/release/app-release-unsigned.apk
```

Для подписи Release APK локально или в CI создайте git-ignored файл `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) или задайте переменные окружения `TSUMUGI_KEYSTORE_PATH`, `TSUMUGI_KEYSTORE_PASSWORD`, `TSUMUGI_KEY_ALIAS`, `TSUMUGI_KEY_PASSWORD`.

Сборка прямо на Android ARM64:
```bash
bash scripts/build-on-device.sh
bash scripts/build-on-device.sh --release
```

---

## Лицензии и прозрачность данных

- **Исходный код приложения:** **`GNU GPL-3.0-or-later`** (см. [LICENSE](LICENSE)). Предоставляется **БЕЗ КАКИХ-ЛИБО ГАРАНТИЙ (WITHOUT ANY WARRANTY)**.
- **Словарные базы и атрибуция:** полный список лицензий и ссылок — в [data-pipeline/ATTRIBUTION.md](data-pipeline/ATTRIBUTION.md) и в разделе «Лицензии» внутри приложения (`JMdict` / `KANJIDIC2` `CC BY-SA 4.0`, **русские статьи Warodai `CC BY-NC-ND 3.0` — только бесплатное некоммерческое использование**, `KanjiVG` `CC BY-SA 3.0`, `Tatoeba` `CC BY 2.0 FR`, `Kanjium` `CC BY-SA 4.0`, `Kokoro-82M` `Apache 2.0`, `Aozora Bunko` Public Domain, оригинальный учебный контент Tsumugi `CC0 1.0`).
- **Участие и безопасность:** [CONTRIBUTING.md](CONTRIBUTING.md) · [SECURITY.md](SECURITY.md) · [CHANGELOG.md](CHANGELOG.md).
