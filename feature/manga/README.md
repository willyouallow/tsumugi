# `:feature:manga`

RTL Japanese Manga & PDF Immersion Reader with offline ONNX OCR:

* Opens `.cbz`/`.zip` archives and **`.pdf`** manga/textbooks (`PdfRenderer`) with natural page ordering, pinch-to-zoom/pan gestures, and smooth RTL horizontal swipe page turning (swipe right → next page, swipe left → previous page when zoom is near `1.0×` and OCR crop mode is off).
* Supports embedded & sidecar **Mokuro (`.mokuro`)** clickable speech-bubble overlays scaled accurately via `LocalDensity`.
* **Drag-to-Crop Offline `Manga-OCR` (ONNX Runtime):** draw a box around any Japanese speech bubble on any manga/PDF page to run on-device ViT+Decoder OCR and tokenize full sentences via Kuromoji IPADIC.
* **Live Knowledge Graph, Speech-Bubble Mining & Honest Immersion Tracking:** uses `KuromojiMorphologicalEngine.shared`, color-codes tokenized Mokuro/OCR speech-bubble words (`knownMoss` / `learningIndigo` / subtle vermilion for `NEW`), supports 1-tap `Знаю ✓` / `+ В FSRS` actions respecting `UserPreferences.jpdbBottomUpKanji`, saves cropped speech-bubble JPEGs to `filesDir/mined_media/manga_<ts>.jpg`, updates `lastOpenedMediaId`, and logs reading duration & Mokuro/OCR character counts via `recordReadingSession` toward the unified streak, 5-min immersion goal, and honest `縁` Zen coins.
