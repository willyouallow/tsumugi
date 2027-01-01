# Linguistic Data Attribution & Licenses

Tsumugi strictly separates its application source code (**`GNU GPL-3.0-or-later`**) from bundled linguistic datasets compiled by `data-pipeline/build_core_db.py`.

> **Important Note on Non-Commercial Russian Dictionary Data:** While Tsumugi's source code is 100% open-source under `GNU GPL-3.0-or-later`, the bundled Russian dictionary glosses sourced from `JMdict.gz` (`<gloss xml:lang="rus">`) originate from the **Warodai** project (**`CC BY-NC-ND 3.0`** — NonCommercial, NoDerivatives). Accordingly, prebuilt APK distributions that bundle `tsumugi_core.db.gz` are distributed strictly for **free, non-commercial personal study**.

## Datasets & Libraries Used

1. **JMdict / EDICT** (255,768 multilingual dictionary entries)
   * **Origin:** Electronic Dictionary Research and Development Group (EDRDG), founded by Jim Breen.
   * **License:** `CC BY-SA 4.0` — https://www.edrdg.org/ and https://www.edrdg.org/edrdg/licence.html

2. **Warodai (Russian glosses inside `JMdict.gz`)**
   * **Origin:** Warodai Japanese–Russian Dictionary Project (`warodai.ru`, digitization of the Great Japanese–Russian Dictionary / БЯРС). Excluded from EDRDG's `CC BY-SA 4.0` per the EDRDG licence statement.
   * **License:** `CC BY-NC-ND 3.0` (NonCommercial, NoDerivatives) — https://www.warodai.ru/ and https://creativecommons.org/licenses/by-nc-nd/3.0/

3. **KANJIDIC2** (13,108 Kanji readings, stroke counts, school grades, EN meanings)
   * **Origin:** Electronic Dictionary Research and Development Group (EDRDG).
   * **License:** `CC BY-SA 4.0` — https://www.edrdg.org/edrdg/licence.html

4. **KanjiVG** (6,585 stroke-order paths & component decomposition)
   * **Origin:** Ulrich Apel (`KanjiVG/kanjivg`).
   * **License:** `CC BY-SA 3.0` (bundled as an independent data asset, separate from GPL-3.0 code) — https://kanjivg.tagaini.net/ and https://creativecommons.org/licenses/by-sa/3.0/
   * **Modifications:** Original SVG stroke paths are simplified into compact 4-point stroke polylines and radical component lists for offline Android handwriting recognition and rendering.

5. **Kanjium** (Japanese Pitch Accent dataset)
   * **Origin:** Uros Ozvatic (`mifunetoshiro/kanjium`).
   * **License:** `CC BY-SA 4.0` — https://github.com/mifunetoshiro/kanjium

6. **Tatoeba & Tanaka Corpus** (54,994 natural JP–RU–EN example sentences & word indices)
   * **Origin:** Tatoeba Community & Tanaka Corpus (`downloads.tatoeba.org`).
   * **License:** `CC BY 2.0 FR` — https://tatoeba.org/ (each sentence in the dictionary links to `https://tatoeba.org/sentences/show/<id>` for full author attribution).

7. **Aozora Bunko Literary Classics** (14 bundled + on-demand classic Japanese works)
   * **Origin:** Aozora Bunko Digital Library (`www.aozora.gr.jp`). All included authors died in or before 1948.
   * **License:** Public Domain (expired Japanese literary copyrights).

8. **Tsumugi Original Course Content (469 grammar records, 47 N5+N4 lessons, 30 N3 Bridge course packs, 662 N5–N3 RU kanji mnemonics, 61 graded/extensive/practical/N3–N2 stories & dialogues, Exam `聴解` & Active Output drills)**
   * **Origin:** Original educational content authored for Tsumugi.
   * **License:** Creative Commons Zero (`CC0 1.0` Public Domain Dedication).

9. **Kokoro-82M v1.0 Pre-Synthesized Multi-Voice Japanese Audio (`assets/course_audio/*.ogg` — 673 bundled tracks, plus optional downloadable `tsumugi-vocab-kana-audio-v1.zip` — 2,986 vocab & kana tracks)**
   * **Origin:** `hexgrad/Kokoro-82M` (`jf_alpha`, `jf_gongitsune`, `jf_nezumi`, `jf_tebukuro`, `jm_kumo`), encoded to Ogg/Opus (`24 kbps` bundled course & N3–N2 readings; `16 kbps` optional vocab & kana pack) via `opus-tools`.
   * **License:** `Apache 2.0` — https://huggingface.co/hexgrad/Kokoro-82M

10. **Open-Source Engines:** `Kuromoji IPADIC` (Apache 2.0), `AndroidX Media3 ExoPlayer` (Apache 2.0), `ONNX Runtime` (MIT), `Manga-OCR` (Apache 2.0), `FSRS-5` (MIT).

## Textbook Compatibility Tracks Disclaimer

Optional vocabulary/grammar study tracks in `TextbookScheduleCatalog.kt` referencing **Genki**, **Minna no Nihongo**, or **Tobira** are unofficial compatibility lists provided solely for independent study. Tsumugi is not affiliated with, endorsed by, or sponsored by The Japan Times, 3A Corporation, or Kuroshio Publishers.

## User-Imported Dictionaries & Media

Users may optionally import `.zip` **Yomitan** dictionaries, `.apkg` **Anki** decks, `.zip` native audio packs, `.epub`/`.txt` books, `.cbz`/`.pdf`/`.mokuro` manga, and local videos/subtitles. Each user-provided asset retains its own upstream license.
