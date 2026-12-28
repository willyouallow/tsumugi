# `:core:model`

Pure domain models shared across all Tsumugi core and feature modules:

* **Linguistic & Calligraphy models:** `Lexeme`, `KanjiEntry`, `KanjiStrokeData`, `StrokePoint`, `HandwritingCandidate`, `GrammarPoint`, `DeinflectionCandidate`, `TextToken`, `BookCoverage`
* **Knowledge Graph & FSRS models:** `EntityType` (`LEXEME`, `KANJI_READ`, `KANJI_WRITE`, `GRAMMAR`, `KANA`), `KnowledgeStatus`, `ReviewRating`, `FsrsCardState`, `FsrsReviewMode`, `GhostReviewMode`, `FsrsState`, `UserKnowledge`, `MinedCard`, `KanjiMastery`, `GrammarMastery`
* **Media, Subtitles & UI preferences:** `MediaItem`, `MediaKind`, `SubtitleCue`, `MokuroPage`, `MokuroBlock`, `AppThemeMode`, `ReaderOrientation`, `FuriganaMode`, `RomajiMode`, `AiProviderConfig`
* **Structured N5/N4 Course, `読解` & Drip Queue (`CourseModels.kt`):** `N5CourseLesson`, `N5Example`, `N5TheorySlide`, `N5DialogueLine`, `N5ConjugationDrillSpec`, `N5Exercise`, `N5StoryParagraph`, `N5StoryAsset`, `ComprehensionQuestion`, `PracticalMiniText`, `N5CheckpointAsset`, `CoursePackItem`, `CourseQueueState`, `CourseQueueItem`, `CourseQueueSummary`
