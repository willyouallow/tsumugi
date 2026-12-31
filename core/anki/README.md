# `:core:anki`

Standalone Anki `.apkg` importer and exporter (works 100% offline without requiring AnkiDroid):

* **`ApkgImporter`** — Pure-Kotlin `.apkg` ZIP + SQLite (`collection.anki21` / `collection.anki2`) importer with bounded zip-bomb caps (up to 10,000 cards) that extracts cards, readings, sentences, AND embedded `.mp3`/`.ogg`/`.jpg` media straight into Tsumugi's FSRS-5 queue, with clear Russian guidance when an Anki 23.10+ zstd `collection.anki21b` deck is selected.
* **`ApkgExporter`** — Native offline exporter writing mined FSRS cards to standard Anki 2.1 `.apkg` archives (`collection.anki2` SQLite + `media` manifest + bundled local images/audio) or UTF-8 `.tsv` files for full data portability.
