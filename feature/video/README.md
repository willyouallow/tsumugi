# `:feature:video`

**Media3 ExoPlayer** Immersion Video & Interactive Subtitles Player:

* Plays local MKV/MP4/WebM/MOV files via `androidx.media3:media3-exoplayer` (automatically pausing on `ON_PAUSE`/`ON_STOP`) with adjustable playback speed (`0.5×–1.25×`), synchronized `.srt`/`.ass` Japanese subtitles tokenized by Kuromoji (reading-disambiguated `baseForm` lookup on tap), A-B cue loop, spoiler mode, and interactive transcript.
* **Live Knowledge Graph Subtitles:** observes `KnowledgeGraphRepository.lexemeStatusMap` to color-code interactive subtitle tokens (`knownMoss` for `KNOWN`, `learningIndigo` for `LEARNING`, subtle vermilion highlight for `NEW`), displaying live status badges plus quick `Знаю ✓` and `+ В FSRS` controls inside the lookup bottom sheet.
* **1-Tap Media Mining & Active Watch-Time Tracking:** uses `KuromojiMorphologicalEngine.shared`, automatically captures the exact video frame thumbnail (`.jpg`) and subtitle audio clip (`.m4a`) onto mined FSRS-5 cards respecting `UserPreferences.jpdbBottomUpKanji`, updates `lastOpenedMediaId`, and logs active playback time (excluding pauses) + displayed subtitle character count via `recordReadingSession` toward the unified streak, 5-min immersion goal, and honest `縁` Zen coins.
