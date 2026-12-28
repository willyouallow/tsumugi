# Changelog

## v6.3.1
- **Sync & Network Hardening:** Added `If-None-Match: *` on initial WebDAV uploads + in-flight sync lock (`AtomicBoolean`) to eliminate concurrent first-sync and double-tap races.
- **OCR & Downloads:** Pinned immutable HuggingFace commit SHAs for Manga-OCR INT8 artifacts, added `Mutex` download guard, streaming max-byte limits, and bounded 8 MB Aozora fetch.
- **Atomicity & Memory Safety:** Wrapped bulk Anki `.apkg` and queue imports (`importMinedCardsBatch`, `queueLexemesBatch`) in `database.withTransaction`; added streaming byte caps for JSON backup restore (50 MB), PDF/CBZ (512 MB), and `.mokuro` (16 MB); guaranteed `crop.recycle()` in `try/finally`; chunked `lookupKanji` queries at 500 items; evicted `SecretBoxEngine` cache on secret clear/rotation.
- **Core Database v8_5 & Reading Bridge:** Deterministic 1-hop Warodai cross-reference resolver + curated JLPT glosses reduced `см./ср.` stubs to **0** across all JLPT N5–N1 lexemes (4,621 → 583 overall); added **3 N3 extensive graded readers** (69 built-in readings total); aligned `お土産` to N5.
- **Open-Source Release Readiness:** Added complete in-app legal/license dialog (GPL-3.0 §5(d), EDRDG, Warodai `CC BY-NC-ND 3.0`, KanjiVG `CC BY-SA 3.0`, Tatoeba `CC BY 2.0 FR` clickable `#ID` links, textbook non-affiliation disclaimer), removed hardcoded device path in tests, fixed HTTPS & KanjiVG auto-download in `build_core_db.py --mode full`, regenerated cross-platform Gradle 9.9.4 wrapper with pinned SHA-256, and added optional Release signing config.

## v6.3.0
- **Room v8 + Exported Schemas:** Enabled `exportSchema = true` (`schemas/.../8.json`), added `MIGRATION_7_8` dropping retired `zen_garden`, purged dead code (`NeuralJapaneseTtsEngine`, `AnkiDroidBridge`, `ZenGardenState`, `LearningUnit`, retired NHK live endpoint).
- **Per-Slot KeyStore & WebDAV ETag:** Isolated AES-256-GCM aliases for AI API key vs WebDAV password; added WebDAV `ETag`/`If-Match` optimistic concurrency with HTTP 412 re-merge retry; pinned SHA-256 verification and repetition-loop guard for Manga-OCR.
- **Reactivity & Architecture:** Shared `shareIn` repository flows, SQL `INNER JOIN` `observeDueReviewRows` and aggregate `observeDueReviewBreakdown`, cached library Kuromoji tokenization, `@Immutable`/`@Stable` UI states, and god-file decomposition (`KnowledgeBackupManager`, `CoreDbBootstrapper`, `LessonPlayerStepPanels`, `WebImmersionViewModel`, `GrammarComparisonsPanel`).
- **Content & Tests:** Added 6 extensive N5+/N4 slice-of-life graded readers, fixed duplicate N1 grammar title, cleaned N2/N1 kanji contextual hints, expanded unit tests from 3 to 12 modules, added full GNU GPL-3.0-or-later `LICENSE`.
