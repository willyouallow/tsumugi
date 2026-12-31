# `:feature:library`

Immersion Hub unifying all Japanese reading & media sources:

- **Cached Coverage & `i+1` Engine (`LibraryCoverageCache` + `LibraryIPlusOneRanker`):** Tokenizes each text via Kuromoji once per `(mediaId, contentHash)` (sampling up to 12,000 chars across beginning/middle/end for long EPUB/Aozora books), recomputing coverage % and `i+1` counts in `<1 ms` in RAM via `collectLatest` on `lexemeStatusMap` updates. Recommends up to 5 texts in the `93–98.5%` extensive reading sweet spot.
- Filters: **All** (sorted user books → N5–N1 graded & extensive stories including 12 modern N3–N2 graded readings → News → Aozora), **Graded Course N5–N1**, **My Books** (strictly user-imported content), **Лёгкие новости** (6 built-in offline articles), **Aozora (14)**, **Manga (CBZ/PDF)**, and **Video**.
- Direct launcher for **Web / YouTube Immersion** (`WebImmersionScreen`), multi-chapter EPUB/TXT importer (`EpubExtractor` with chapter chunking and 16k `media_items` preview cap), async IO-downsampled book/manga cover thumbnails (`rememberSampledImageBitmap`), scrollable Clipboard paste dialog, delete confirmation, **jpdb-style «+X%» Pre-Study Preview BottomSheet**, and opt-in AI `$i+1$` story generator.
