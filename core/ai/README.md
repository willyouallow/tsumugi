# `:core:ai`

Strictly opt-in **BYOK (Bring Your Own Key) / Local AI Sensei** client:

* Disabled by default — makes **zero** network requests unless explicitly enabled by the user with their own OpenAI-compatible endpoint (Gemini OpenAI-compat, OpenAI, OpenRouter, or local Ollama over LAN).
* **`explainSentence(...)`** — Breaks down complex Japanese sentences, colloquial contractions (`〜ちゃう`, `〜んだもん`), particles, and nuance in RU or EN, aware of the user's known vocabulary.
* **`generateIPlusOneStory(...)`** — Generates a fresh 3-paragraph Japanese graded story composed primarily of the user's `KNOWN` words plus targeted `LEARNING` words ($i+1$).
* **`roleplayReply(...)`** — Lesson-scoped conversation partner (Yuki) returning a natural Japanese reply + gentle Russian `✏️ Разбор:` particle/conjugation feedback (strictly opt-in).
