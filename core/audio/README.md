# `:core:audio`

Offline-first Japanese Audio, TTS & Shadowing engine:

- `TsumugiAudioEngine` — Unified playback pipeline with `UtteranceProgressListener` (`isSpeaking` sync + cancellation-safe suspending `speakAndAwait`), automatic pause of background commute playback on external speech (`pauseCommute = true`), reactive `audioPackCount` / `hasStudioVocabPack` flows, and Japanese TTS voice availability detection (`isJapaneseVoiceMissing` warning):
  1. Explicit recorded clip (mined video/Anki `.m4a`/`.mp3`)
  2. **Bundled Kokoro-82M Opus Course Audio (`assets/course_audio/manifest.json`, 673 tracks)** — multi-voice pre-synthesized Ogg/Opus 24 kbps studio clips (47 N5/N4 dialogues, 10 module stories, **12 modern N3–N2 graded readings**, 64 listening exercises, 30 exam `聴解` tasks, and 12 kana minimal pairs) played natively via `MediaPlayer` + `PlaybackParams` speed control (`byKey`, `asset:<audioKey>`, `byHash`, `hasBundledAudio`, `hasStudioAudio`)
  3. **Downloaded Studio Vocabulary & Kana Audio Pack (`filesDir/audio_packs/manifest.json`)** + custom imported `.zip` packs (`O(1)` stem/hash/katakana-normalized manifest lookup + direct filename fallback, used by both `speak` and `speakAndAwait`)
  4. AOSP / Google Android Japanese `TextToSpeech` with speed control and `preferReadingForTts` exact-kana mode (for numbers, dates, and counters).
- `StudioAudioPackDownloader` — Strictly opt-in 1-tap downloader for `tsumugi-vocab-kana-audio-v1.zip` from GitHub Releases with `Mutex` guard, 32 MB streaming cap, pinned SHA-256 verification, live progress StateFlow, and clean uninstall.
- `TsumugiCommuteAudioService` + `CommuteAudioController` — Pure FOSS `mediaPlayback` Foreground Service with native `MediaSession` & `Notification.MediaStyle` lock-screen / Bluetooth controls (Prev / Play-Pause / Next / Stop), `AudioFocus`, active-only listening timer (excludes paused durations), app-lifetime persistence scope for reliable immersion logging after UI dismissal, Android 12+ background FGS promotion guards, and `ACTION_AUDIO_BECOMING_NOISY` auto-pause.
- `ShadowingRecorder` — 16 kHz PCM `AudioRecord` capture + measured $F_0$ contours for recorded lines and user speech. `SpeechPitch` compares the contours using DTW and skips scoring when the recording is insufficient.
