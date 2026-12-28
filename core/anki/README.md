# `:core:anki`

Standalone Anki `.apkg` deck importer (works 100% offline without requiring AnkiDroid):

* **`ApkgImporter`** — Pure-Kotlin `.apkg` ZIP + SQLite (`collection.anki21` / `collection.anki2`) importer with bounded zip-bomb caps (up to 10,000 cards) that extracts cards, readings, sentences, AND embedded `.mp3`/`.ogg`/`.jpg` media straight into Tsumugi's FSRS-5 queue, with clear Russian guidance when an Anki 23.10+ zstd `collection.anki21b` deck is selected.
