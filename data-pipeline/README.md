# Tsumugi Data Pipeline (`data-pipeline/`)

Reproducible, dependency-free Python 3 pipeline compiling `tsumugi_core.db.gz` — the complete Schema v8_8 offline SQLite + FTS5 linguistic core bundled into Tsumugi APKs (~37.9 MiB compressed, ~102.4 MiB unpacked after `VACUUM` and dropping redundant `idx_word_sentences_expr`).

## Database Schema (v8_8)

* `metadata` — schema version (`8`), build mode, dataset timestamp, entry counts.
* `lexemes` + `lexemes_fts` (FTS5 `unicode61`) — **255,768** `JMdict` multilingual headwords (EN + RU) + **Kanjium** pitch-accent patterns (empty-reading kana/katakana entries fixed, adding **+16,632** pitch accents and raising N5 pitch coverage to `97.6%`, N4 to `98.3%`):
  * **Canonical Kana Headwords & Demonstratives (v7–v8):** high-frequency kana rows for `これ/それ/あれ`, modern kana words (`ありがとう`, `すみません`, `おはよう`, `とても`, `もらう`, `くれる`, `きれい`, `りんご`, `みかん`, `くださる`, `いたす`, etc.), JMdict `<misc>&uk;</misc>` awareness, and 100% populated `gloss_ru` across all N5/N4/N3 course lessons.
  * **Warodai Russian gloss cleanup & cross-ref resolution:** markup cleaned, `(связ.:)` stubs stripped, and 4,000+ `см./ср.` redirect stubs resolved (0 `см./ср.` stubs across JLPT N5–N1) while preserving 100% of Warodai entries intact, followed by unconditional `lexemes_fts` rebuild + optimize and automated `integrity-check` + drift verification gates.
  * **Calibrated JLPT N5–N1 buckets:** canonical modern spellings only (`sK`/`rK`/`oK`/`iK`, fullwidth-digit variants, and 233 archaic/non-Joyo kanji entries excluded from JLPT N5 while remaining searchable in `lexemes`), everyday `ichi1` vocabulary prioritized over newspaper jargon.
* `sentences` + `word_sentences` — **54,994** `Tatoeba` JP–RU–EN example sentences + **73,308** `Tanaka Corpus` word→sentence index links (redundant `idx_word_sentences_expr` removed).
* `kanji` — **13,108** `KANJIDIC2` entries enriched with `KanjiVG` radicals, prerequisite kanji dependency trees (`prereq_kanji`), **662 hand-crafted Russian mnemonics across all JLPT N5–N3 kanji** + cleaned N2–N1 contextual hints (0 `см./ср.` stubs), official KANJIDIC2 JLPT + Joyo grade calibration (`N5: 103`, `N4: 181`, `N3: 378`, `N2: 367`, `N1: 1,358`), and **100% Joyo Russian meanings (2,136/2,136)**.
* `kanji_strokes` — **6,585** `KanjiVG` stroke-order paths and compact 4-point handwriting recognition vectors (auto-downloaded over HTTPS in `--mode full` and verified `>= 6000` in `--mode verify`).
* `grammar_points` contains **469** bilingual entries across five levels (N5: 80, N4: 95, N3: 140, **N2: 118**, N1: 36; zero duplicate `title_jp`). Each entry has verified examples and Russian nuance notes; `grammar_n2_ext.json` adds 72 unique JLPT N2 patterns.
* `course_packs` — structured per-lesson packs across all **25 JLPT N5 lessons** + **22 JLPT N4 lessons** + **30 JLPT N3 Bridge units (`n3_bridge_01..30`)** (**3,363** total items = 2,095 N5/N4 + 1,268 N3 Bridge, 100% valid `grammar_points` & 100% `gloss_ru` coverage) feeding the Room v8 `course_queue` Course Drip pipeline.
* The library includes **75** SQLite readings (including **12** modern N3–N2 graded readings from `extra_readings_n3_n2.json`, **9** extensive N5+/N4/N3 graded readers, 10 controlled module stories, 10 practical mini-texts, 20 graded stories, and 14 Aozora Bunko classics) plus **6** offline Easy-Japanese news articles (**81** total built-in texts).
* `course_audio` contains **673** Kokoro-82M Japanese Opus recordings for 47 lesson dialogues, 10 stories, **12 modern N3–N2 graded readings (60 paragraphs)**, 64 listening exercises, 30 exam tasks and 12 minimal pairs. The 352 dialogue recordings include measured pitch contours.
* `build_vocab_audio_pack.py` generates the optional downloadable **Studio Vocabulary & Kana Audio Pack (`tsumugi-vocab-kana-audio-v1.zip`, 16 kbps Kokoro-82M Opus)** covering 100% of Kana Gate characters & practice words, 100% of N5/N4/N3 `course_packs` vocabulary, and 100% of JLPT N5 dictionary words (`2,986` unique deduplicated recordings indexed via `manifest.json`).

## Building and verifying the course

Use Python 3.11+ with SQLite FTS5, JDK 21, Android SDK platform 37.2 and the checked-in Gradle wrapper. Run commands from the project root. The full database and recordings are bundled. You can verify any built APK with `python3 data-pipeline/verify_apk.py path/to/app.apk`.

```bash
python3 data-pipeline/build_release.py --mode verify --test-fixture
./gradlew testDebugUnitTest :app:assembleDebug
```

For content changes, update the JSON or Kotlin sources first. `--mode refresh` stages a copy of the bundled full database and replaces it only after validation. `--mode full` downloads all upstream datasets (JMdict, KANJIDIC2, KanjiVG, Kanjium, Tatoeba, Tanaka Corpus) over HTTPS and applies schema upgrades 4 → 5 → 6 → 7 → 8. Keep several GB free for `--mode full`.

```bash
python3 data-pipeline/build_release.py --mode refresh
# Optional clean rebuild from upstream data
python3 data-pipeline/build_release.py --mode full
```

The optional `--mode seed` writes a small schema v4 fixture under `data-pipeline/out/` for local testing only (not shippable).

To regenerate speech, install Python packages `numpy` and `onnxruntime`, plus `opusenc` or FFmpeg. Put `kokoro-v1.0.int8.onnx`, `voices-v1.0.bin` and `config.json` in `data-pipeline/cache/kokoro/`. The builder updates recordings, pitch data, and the manifest. Re-run verification after changes.

```bash
python3 data-pipeline/build_course_audio.py
python3 data-pipeline/build_release.py --mode verify
python3 data-pipeline/build_vocab_audio_pack.py
```

## Licensing

See [ATTRIBUTION.md](ATTRIBUTION.md). The Python build scripts are licensed under `GPL-3.0-or-later`.
