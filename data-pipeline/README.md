# Tsumugi Data Pipeline (`data-pipeline/`)

Reproducible, dependency-free Python 3 pipeline compiling `tsumugi_core.db.gz` — the complete Schema v8 offline SQLite + FTS5 linguistic core bundled into Tsumugi APKs (~40.0 MiB compressed).

## Database Schema (v8)

* `metadata` — schema version (`8`), build mode, dataset timestamp, entry counts.
* `lexemes` + `lexemes_fts` (FTS5 `unicode61`) — **255,768** `JMdict` multilingual headwords (EN + RU) + **Kanjium** pitch-accent patterns:
  * **Canonical Kana Headwords & Demonstratives (v7–v8):** high-frequency kana rows for `これ/それ/あれ`, modern kana words (`ありがとう`, `すみません`, `おはよう`, `とても`, `もらう`, `くれる`, `きれい`, `りんご`, `みかん`, `くださる`, `いたす`, etc.), and everyday additions replacing obscure ateji forms, plus aligned JLPT tags and 100% populated `gloss_ru` across all 47 lessons.
  * **Warodai Russian gloss cleanup & cross-ref resolution:** markup cleaned, `(связ.:)` stubs stripped, and 4,000+ `см./ср.` redirect stubs resolved (0 `см./ср.` stubs across JLPT N5–N1) with unconditional `lexemes_fts` rebuild + optimize and automated `integrity-check` + drift verification gates.
  * **Calibrated JLPT N5–N1 buckets:** canonical modern spellings only (`sK`/`rK`/`oK`/`iK`, fullwidth-digit variants, and archaic entries excluded from JLPT decks), everyday `ichi1` vocabulary prioritized over newspaper jargon.
* `sentences` + `word_sentences` — **54,994** `Tatoeba` JP–RU–EN example sentences + **73,308** `Tanaka Corpus` word→sentence index links.
* `kanji` — **13,108** `KANJIDIC2` entries enriched with `KanjiVG` radicals, prerequisite kanji dependency trees (`prereq_kanji`), **662 hand-crafted Russian mnemonics across all JLPT N5–N3 kanji** + cleaned N2–N1 contextual hints (0 `см./ср.` stubs), official KANJIDIC2 JLPT + Joyo grade calibration (`N5: 103`, `N4: 181`, `N3: 378`, `N2: 367`, `N1: 1,358`), and **100% Joyo Russian meanings (2,136/2,136)**.
* `kanji_strokes` — **6,585** `KanjiVG` stroke-order paths and compact 4-point handwriting recognition vectors (auto-downloaded over HTTPS in `--mode full` and verified `>= 6000` in `--mode verify`).
* `grammar_points` contains **397** bilingual entries across five levels (N5: 80, N4: 95, N3: 140, N2: 46, N1: 36; zero duplicate `title_jp`). Each entry has at least two verified examples and unique Russian nuance notes; the N3 bridge covers all 140 N3 entries across 30 units.
* `course_packs` — `$i+1$`-cleaned structured per-lesson packs across all **25 JLPT N5 lessons** + **22 JLPT N4 lessons** (**2,095** total items, 100% `grammar_points` & 100% `gloss_ru` coverage) feeding the Room v8 `course_queue` Course Drip pipeline.
* The library includes **63** SQLite readings (including **9** extensive N5+/N4/N3 graded readers, 10 controlled module stories, 10 practical mini-texts, 20 graded stories, and 14 Aozora Bunko classics) plus **6** offline Easy-Japanese news articles (**69** total).
* `course_audio` contains **613** Kokoro-82M Japanese Opus recordings for 47 lesson dialogues, 10 stories, 64 listening exercises, 30 exam tasks and 12 minimal pairs. The 352 dialogue recordings include measured pitch contours.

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

To regenerate speech, install Python packages `numpy` and `onnxruntime`, plus FFmpeg. Put `kokoro-v1.0.int8.onnx`, `voices-v1.0.bin` and `config.json` in `data-pipeline/cache/kokoro/`. The builder updates recordings, pitch data, and the manifest. Re-run verification after changes.

```bash
python3 data-pipeline/build_course_audio.py
python3 data-pipeline/build_release.py --mode verify
```

## Licensing

See [ATTRIBUTION.md](ATTRIBUTION.md). The Python build scripts are licensed under `GPL-3.0-or-later`.
