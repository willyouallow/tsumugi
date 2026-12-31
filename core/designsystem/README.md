# `:core:designsystem`

Tsumugi's **Wabi-Sabi Material 3** design system and custom Japanese visual components:

* **Washi Light (`WASHI_LIGHT`)** — Warm Japanese paper (`#F7F4EE`), Sumi ink (`#1C1B18`), Vermilion Shu (`#B8432E`), Matcha Moss (`#4A6B53`), Ai Indigo (`#2E4A62`).
* **Sumi Dark (`SUMI_AMOLED`)** — Pure `#000000` AMOLED background with warm low-glare surfaces.
* **E-Ink Mode (`E_INK`)** — Pure `#FFFFFF`/`#000000` high contrast, crisp borders, `LocalIsEInkMode = true` disabling shadows and animations.
* **`PitchAccentDiagram`** — Custom Compose `Canvas` rendering mora-accurate Japanese pitch accent curves (Heiban, Atamadaka, Nakadaka, Odaka) with single-line digraph morae.
* **`KanjiPracticeCanvas`** — Interactive calligraphy practice pad powered by `KanjiVG` SVG stroke paths with animated stroke-order playback and real-time geometric stroke verification (`Guided` / `Hints` / `Recall`).
* **`HandwritingSearchPad`** — Multi-stroke offline handwriting canvas for instant Kanji lookup by drawing.
* **`rememberSampledImageBitmap`** — Async `Dispatchers.IO` two-pass `BitmapFactory` downsampler (`inSampleSize`) preventing Main-thread bitmap stalls on book covers and video-mined SRS frames.
* **`HankoBadge` & `WabiSectionHeader`** — Japanese hanko-stamp pills and typographic section headers.
