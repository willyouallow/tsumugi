# `:feature:kanji`

Kanji Study Pro-inspired KanjiVG Calligraphy & Decomposition Studio:

- **Offline Kanji Search (`CoreDictionaryRepository.searchKanji`):** Instant search across all 13,108 kanji by character, kana/romaji onyomi/kunyomi, or Russian/English meaning (Cyrillic case-insensitive).
- **Full 214-Radical Kangxi Matrix (`KangxiRadicalsCatalog`):** Common 32, All 214, or stroke-grouped (`1画..17画`) intersection search across 1–3 radicals with symmetric side-radical variants (`人/亻`, `手/扌`, `心/忄`, `食/飠`, `艹/艸`, `辶/辵`, `阝/阜/邑`, etc.).
- **Dual-Vector Kanji SRS (`KANJI_READ` + `KANJI_WRITE`):** Queue reading/meaning and stroke-recall cards independently or together into FSRS-5 with live dual status indicators on the grid and inside the practice sheet.
- **Guided Stroke Snap Canvas:** Interactive KanjiVG verification inside a gesture-locked practice sheet (`sheetGesturesEnabled = false`, clean `closeOnSheetDismiss` exit for single-kanji detail routes) with instant touch-to-cancel animation, flashing directional arrows, and crisp curve snap on matches.
- **Custom User Mnemonics (`✏️ Своя`):** Write and persist personal mnemonics (rotation-safe `rememberSaveable` draft) alongside built-in hooks.
- **Kanji Dependency Tree, Keisei (`形声`) Phonetic Series & Look-Alike Twins:** Clickable prerequisite radicals, derived kanji graph, **`KeiseiPhoneticEngine` shared-on'yomi phonetic families**, **`KanjiConfusableCatalog` look-alike twin comparison cards**, and frequency-sorted tap-to-speak vocabulary.
