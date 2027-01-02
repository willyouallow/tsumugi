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

**Tsumugi (紡ぎ — «прядение нитей»)** — бесплатная open-source программа для изучения японского языка на Android, объединяющая **структурированный курс**, **интервальные повторения FSRS-5**, **офлайн японско-русский словарь на 255 768 слов**, **читалку книг и манги с фуриганой и OCR**, **видеоплеер с субтитрами** и **673 встроенных студийных аудиозаписи** (+ опциональный **аудиопак слов и каны на 2 986 треков в 1 нажатие**) поверх единого **Графа Знаний**.

Всё работает **полностью офлайн**, без подписок, без аккаунтов, без рекламы и без телеметрии.

> **Установка на Android:** откройте [последний релиз](https://github.com/willyouallow/tsumugi/releases/latest), скачайте **`Tsumugi-v6.7.0-arm64-v8a.apk`** (**89.4 МБ**) и установите — либо добавьте репозиторий в **[Obtainium](https://github.com/ImranR98/Obtainium)** (готовый профиль: [`obtainium.json`](obtainium.json)) для автоматических обновлений напрямую из GitHub Releases. При первом запуске приложение за несколько секунд распакует встроенную офлайн-базу словаря и курса (~102 МБ) — подключение к интернету не требуется. При желании прямо внутри приложения в 1 нажатие скачивается студийный аудиопак слов и каны (**9.1 МБ**, проверка SHA-256), позволяющий полностью обойтись без системного Android TTS.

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
      <img src="docs/screenshots/03_practice.png" width="250" alt="10 встроенных тренажёров по уровням" /><br />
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

### Курс с нуля до JLPT N3 (47 уроков + 30 полных модулей N3 на отдельной вкладке `N3+`)
- **2-шаговый онбординг и 3-минутный Placement Test** — можно начать с нуля или сразу определить текущий уровень.
- **«Ворота Каны» (31 микрошаг)** — хирагана и катакана с мнемониками, прописью KanjiVG, минимальными парами и озвучкой.
- **JLPT N5 (25 уроков) + JLPT N4/N4+ (22 урока · 5 модулей)** — уроки в формате `練習A → 練習B → 練習C` с **автосохранением прогресса внутри урока**, полосой быстрых переходов (`Теория` · `Диалог` · `Слова` · `Практика`), кнопкой **«Шпаргалка»** во время заданий, диалогом с режимами **«Только аудио» / «Без перевода» / `0.75×` / «Пауза-повтор (Shadowing)»**, проверкой слов с питч-акцентами, активным вводом спряжений, подсказками по ловушкам, озвучкой + офлайн-разбором после каждого ответа, **«Повторить только ошибки»** и экспортом ошибок в Призраки FSRS (`Smart Skip` при `>= 75%` известных слов).
- **Мост JLPT N3 (вкладка `N3+` · 30 блоков · 1 268 контекстных элементов)** — все 140 конструкций N3, 378 кандзи N3, 750 слов лексики N3, перемешанные задания (выбор, ввод по смыслу с подсказками и сборка предложений из плиток Kuromoji), озвученные связанные тексты N3–N2 и дозированный конвейер курса FSRS.
- **673 встроенных студийных аудиозаписи (Kokoro-82M Opus)** — все диалоги, рассказы, упражнения, экзаменационные задачи `聴解` и **все 12 современных текстов N3–N2** (60 абзацев), включая **фоновое аудио с экрана блокировки**.
- **Опциональный аудиопак слов и каны в 1 нажатие (`9.1 МБ`, SHA-256 проверен)** — **2 986** офлайн-записей Kokoro-82M Opus для 100% Ворот Каны (хирагана/катакана), 100% лексики курсов N5–N3 и 100% слов словаря JLPT N5; полностью заменяет системный Android TTS.
- **Треки совместимости по учебникам** — неофициальные поглавные планы лексики и грамматики для самостоятельных занятий по популярным учебникам (Genki I/II, Minna no Nihongo I/II, Tobira).

### Единый Граф Знаний, FSRS-5 и привычка каждый день
- **FSRS-5** с прогнозом времени очереди (`~ N мин`), отменой опечаток, дневным лимитом повторений, режимом отпуска (`Vacation Freeze`) и студийным контекстным аудио на карточках.
- **Виджет на главный экран и тихие локальные напоминания** — Washi-виджет `2x2` показывает счётчик карточек к повторению и серию дней с переходом в повторение в 1 нажатие; ежедневное локальное напоминание включается по желанию, учитывает режим отпуска и работает без интернета.
- **Работа со сложными карточками (Leeches)** — 34 группы похожих иероглифов-близнецов (`待/持/特/時`) и **фонетические ряды Keisei (`形声`)**.
- **662 авторских русских мнемоники** для всех кандзи N5–N3 и очищенные контекстные подсказки для N2–N1 (**100% Joyo 2 136/2 136** с русскими значениями).
- **Полная переносимость данных:** импорт и **экспорт Anki `.apkg` (с медиа) и `.tsv`**, **v9 JSON-бэкап** (граф, прогресс чтения и настройки без секретов) и опциональная синхронизация **WebDAV** (`ETag` / `If-Match` / `If-None-Match: *`) с фоновой автосинхронизацией каждые 12 ч по желанию и изолированным шифрованием секретов в Android KeyStore.

### 10 встроенных тренажёров («Практика» — 3 уровня: База, Углубление, Игры)
1. **Справочник грамматики N5–N1** — **469** конструкций (включая **118** правил N2), контекстный ввод с IME `Romaji → ひらがな`, **37 таблиц нюансов (`〇 / △ / ×`)** и раздел управления падежей RU→JP.
2. **Кандзи и каллиграфия** — 2 136 Дзёё, матрица 214 радикалов Канси, анимация и тренажёр порядка черт **KanjiVG** (6 585 символов).
3. **Спряжения и пары `自動詞 (が) ↔ 他動詞 (を)`** — алгоритмический спрягатель и блиц по 107 парам переходных/непереходных глаголов.
4. **Числа, цены, даты и 60-сек аудиоблиц** — 16 счётных суффиксов и визуальное разбиение `万`.
5. **Питч-акцент и Shadowing** — минимальные пары и запись голоса с наложением эталонной кривой $F_0$.
6. **Подкаст и экзамен `聴解`** — 30 экзаменационных аудирований, фоновый плейлист диалогов курса и **12 озвученных современных текстов N3–N2** (с экрана блокировки).
7. **Активный вывод** — 100 офлайн-упражнений перевода RU→JP с проверкой через Kuromoji и 10 тем мини-дневника `日記`.
8. **Сиритори (`しりとり`)** — офлайн-игра в слова на базе словаря из 255 768 статей.
9. **Японские кроссворды** — генерация по словам из FSRS / JLPT.
10. **Пробный экзамен JLPT (N5–N4)** — 4 секции (лексика, грамматика, чтение `読解`, аудирование) со шкалой 0–180.

### Иммерсия: книги, манга (OCR), видео и словарь
- **Офлайн-словарь на 255 768 слов** (JMdict + полный структурированный Warodai RU с пометками регистров и современными русскими подсказками + расширенное покрытие питч-акцентов Kanjium: **97.6% N5 / 98.3% N4** + 54 994 примера Tatoeba с персональным подбором `i+1` + рукописный ввод + импорт **Yomitan `.zip`** + системный перевод выделенного текста через Android `ACTION_PROCESS_TEXT`).
- **Читалка книг (EPUB / TXT / Web / YouTube)** — горизонтальный и вертикальный (`縦書き`) режимы, Tap-to-Peek фуригана, поабзацная **студийная озвучка с продолжением с позиции прокрутки**, предпросмотр сложности книги `«+X%»` и **81 встроенный текст** (**75** в офлайн-БД: **12 озвученных современных текстов N3–N2**, 20 адаптированных рассказов, 9 объёмных рассказов N5+/N4/N3, 10 сюжетных рассказов курса и 10 бытовых мини-текстов с вопросами `読解`, 14 классических произведений Aozora Bunko + 6 лёгких новостей).
- **Читалка манги (CBZ / ZIP / PDF / Mokuro)** — RTL-просмотр, оверлеи Mokuro и **офлайн ONNX Manga-OCR** (выделение облачка, распознавание и добавление в FSRS; модель скачивается по желанию с проверкой SHA-256).
- **Видеоплеер (Media3 ExoPlayer)** — субтитры `.srt`/`.ass` с кликабельным разбором Kuromoji и майнингом карточек с кадром и аудиофрагментом.
- **Темы Wabi-Sabi** — светлая Washi, тёмная AMOLED Sumi и высококонтрастная E-Ink.

---

## English Summary

**Tsumugi (紡ぎ)** is an open-source (`GPL-3.0-or-later` code), offline-first, Russian-first Japanese learning and immersion suite for Android (`arm64-v8a`, API 26+, **89.4 MB** APK):
- **Structured Course & Active Lesson Studio:** 31-step Kana Gate, 47 authored JLPT N5 + N4 lessons (`練習A→B→C`), **30 context-matched N3 Bridge units on a first-class `N3+` tab** (1,268 DB course-pack items: 140 grammar, 378 kanji, 750 vocab + interleaved choice/fill-blank/bunsetsu tile drills + linked voiced N3–N2 stories), automatic mid-lesson draft resume, section jump strip, in-exercise Cheat Sheet, Dialogue Audio-Only/Shadowing modes, Vocab self-check with kana pitch accents, 1-tap **Retry Missed Only** + Ghost Review loop, **673 bundled Kokoro-82M Opus studio audio tracks** (including lock-screen commute playback), plus a **1-tap optional 9.1 MB Studio Vocab & Kana Audio Pack** (2,986 tracks, pinned SHA-256).
- **Unified Knowledge Graph, FSRS-5 & Retention:** Queue ETA, typo recovery, daily review cap, vacation freeze, **home-screen 2x2 SRS widget**, opt-in **daily offline SRS reminders**, leech rescue with confusable kanji twins, Keisei phonetic series, 662 hand-crafted Russian N5–N3 kanji mnemonics, **Anki `.apkg` import & export (`.apkg` + `.tsv`)**, **v9 JSON backup** (knowledge + reading progress + non-secret preferences), and ETag-checked **WebDAV sync** with opt-in 12h auto-sync.
- **Full Immersion Suite:** 255,768-entry offline dictionary (JMdict + structured Warodai RU + modern gloss hints + Kanjium pitch with 97.6% N5 / 98.3% N4 coverage + 54,994 Tatoeba `i+1` sentences + Yomitan `.zip` import + system `ACTION_PROCESS_TEXT` lookup), **469 N5–N1 grammar constructions** (118 N2), Kuromoji EPUB/TXT/Web/YouTube reader (**81 built-in texts** incl. 12 studio-voiced modern N3–N2 essays with scroll-aware audio resume, `縦書き`, Tap-to-Peek furigana), CBZ/PDF/Mokuro manga reader with on-demand SHA-256-verified **offline ONNX Manga-OCR**, and Media3 video player with subtitle mining.

---

## Встроенное офлайн-ядро (`tsumugi_core.db.gz`, Schema v8_9)

- **255 768** лексем `JMdict` (EN `CC BY-SA 4.0` + полный русский словарь Warodai `CC BY-NC-ND 3.0`, 0 заглушек `см./ср.` по всему JLPT N5–N1) + питч-акценты `Kanjium` (**+16 632** восстановленных кана/катакана-акцентов: `97.6%` N5, `98.3%` N4) + поиск FTS5
- **54 994** примера `Tatoeba` (`CC BY 2.0 FR`, с кликабельными ссылками `Tatoeba #ID`) + **73 308** связей `Tanaka Corpus`
- **13 108** кандзи `KANJIDIC2` (**100% Joyo 2 136/2 136** на русском, 662 ручных мнемоники N5–N3) + **6 585** векторов черт `KanjiVG` (`CC BY-SA 3.0`)
- **469** грамматических конструкций N5–N1 (вкл. **118** правил N2) + **3 363** элемента в `course_packs` (47 уроков N5/N4 + 30 контекстных модулей N3) + **81** встроенный текст (75 в БД + 6 офлайн-новостей) + **673** встроенных студийных записи `Kokoro-82M` (`Apache 2.0`, `16.75 MiB`) + опциональный пакет слов и каны (**2 986** треков, `9.07 MB`, SHA-256 проверен)
- Сжатый образ БД: **`37.9 MiB`** (`102.4 MiB` после распаковки и `VACUUM`).

## Архитектура (21 модуль)

| Модуль | Назначение |
| :--- | :--- |
| `app/` | Точка входа (`v6.7.0`, `versionCode = 32`, **89.4 МБ** R8 + ProGuard + сжатые `jniLibs`, HTTPS-only, без телеметрии), 4-вкладочная навигация (`Учёба` · `Чтение` · `Словарь` · `Граф`), `TsumugiSrsWidgetProvider`, `SrsReminderWorker`, `WebDavAutoSyncWorker`, `ProcessTextLookupActivity`, `TsumugiCommuteAudioService` |
| `core/model/` | Чистые доменные модели курса, FSRS-5, графа знаний и медиа |
| `core/nlp/` | Синглтон **Kuromoji IPADIC**, `LessonDrillBuilder` (100% сохранение авторских заданий, активный ввод, ловушки), `N3BridgeCourse` (10 семантических кластеров, перемешанные плитки Kuromoji), `TatoebaIPlusOneRanker`, `OfflineSentenceXRay` (469 правил), `PlacementTestEngine`, `KanaCurriculum`, `KeiseiPhoneticEngine`, `TransitivityPairsCatalog`, `JapaneseConjugator`, `GrammarComparisonCatalog` (37 таблиц), `KanjiStrokeEngine` |
| `core/knowledge/` | FSRS-5, `FsrsAnalyticsEngine`, `CourseDripPlanner`, **Room v8** (`exportSchema = true`, миграции `2→8` проверены на реальном SQLite), транзакционный импорт, SQL `INNER JOIN` очереди, per-slot `KeystoreSecretBox`, **v9 JSON/WebDAV бэкапы** (граф + прогресс чтения + настройки без секретов) |
| `core/dictionary/` | `CoreDbBootstrapper` (атомарная 64 КБ буферизованная распаковка `tsumugi_core_v8_9.db` с прогрессом), `WarodaiGlossFormatter`, `CoreDictionaryRepository`, `N5CourseRepository`, потоковый импорт **Yomitan `.zip`** |
| `core/audio/` | `TsumugiAudioEngine` (673 вшитых трека + O(1) `AudioPackManifest` для локальных аудиопаков и AOSP TTS), `StudioAudioPackDownloader` (1-тап загрузка 2 986 слов и каны с пиннованным SHA-256), `TsumugiCommuteAudioService`, `ShadowingRecorder` |
| `core/ocr/` | Офлайн **Manga-OCR (ONNX Runtime ARM64)** + `ModelCatalogManager` (пиннованные commit SHA HuggingFace, `Mutex`, лимиты байт, проверка SHA-256) |
| `core/sync/` | Опциональный **WebDAV** (`ETag`/`If-Match`/`If-None-Match: *`, защита от параллельного синка), `GitHubReleaseChecker` (строго по нажатию), `BackgroundTaskScheduler` и 6 встроенных лёгких новостей |
| `core/anki/` | Безопасный потоковый импорт **Anki `.apkg`** (`ApkgImporter`) и нативный офлайн-экспорт **`.apkg` (с медиа) / `.tsv`** (`ApkgExporter`) |
| `core/ai/` | Строго опциональный BYOK AI-сенсей (выключен по умолчанию, 0 запросов без ключа пользователя) |
| `core/designsystem/` | Темы Wabi-Sabi (Washi / Sumi AMOLED / E-Ink), `rememberSampledImageBitmap`, `PitchAccentDiagram`, `KanjiPracticeCanvas`, `HandwritingSearchPad` |
| `feature/*` | 10 независимых фича-модулей: `library`, `reader`, `manga`, `video`, `srs`, `drills` (с `LessonProgressStore`), `kanji`, `grammar`, `dictionary`, `progress` |

---

## Сборка и тестирование

Требования: **JDK 21**, **Python 3.11+** (с SQLite FTS5) и **Android SDK Platform 37.2** (`sdkmanager "platforms;android-37.2"`). Целевая архитектура: **`arm64-v8a`**.

```bash
# 1. Проверить встроенную БД, аудио и сгенерировать тестовую фикстуру
python3 data-pipeline/build_release.py --mode verify --test-fixture

# 2. Запустить все 21 модуль unit-тестов (202 теста) и собрать Debug APK
./gradlew testDebugUnitTest :app:assembleDebug

# 3. Собрать Release APK (R8) и проверить целостность ассетов
./gradlew :app:assembleRelease :app:lintVitalRelease
python3 data-pipeline/verify_apk.py app/build/outputs/apk/release/app-release-unsigned.apk
```

Для подписи Release APK локально или в CI создайте git-ignored файл `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) или задайте переменные окружения `TSUMUGI_KEYSTORE_PATH`, `TSUMUGI_KEYSTORE_PASSWORD`, `TSUMUGI_KEY_ALIAS`, `TSUMUGI_KEY_PASSWORD` (в GitHub Actions — секреты `TSUMUGI_KEYSTORE_B64`, `TSUMUGI_KEYSTORE_PASSWORD`, `TSUMUGI_KEY_ALIAS`, `TSUMUGI_KEY_PASSWORD` для автоматической публикации релиза по тегу `v*.*.*`).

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
