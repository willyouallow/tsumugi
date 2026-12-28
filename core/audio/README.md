# `:core:audio`

Offline-first Japanese Audio, TTS & Shadowing engine:

- `TsumugiAudioEngine` — Unified playback pipeline with `UtteranceProgressListener` (`isSpeaking` sync + cancellation-safe suspending `speakAndAwait`), automatic pause of background commute playback on external speech (`pauseCommute = true`), and Japanese TTS voice availability detection (`isJapaneseVoiceMissing` warning):
  1. Explicit recorded clip (mined video/Anki `.m4a`/`.mp3`)
  2. **Bundled Kokoro-82M Opus Course Audio (`assets/course_audio/manifest.json`)** — multi-voice pre-synthesized Ogg/Opus 24 kbps studio clips played natively via `MediaPlayer` + `PlaybackParams` speed control (`byKey`, `asset:<audioKey>` FSRS card paths, `byHash` lookup, `hasBundledAudio`, `hasBundledCourseAudio`, `bundledCourseAudioCount`)
  3. Imported local audio packs (`filesDir/audio_packs/`)
  4. AOSP / Google Android Japanese `TextToSpeech` with speed control and `preferReadingForTts` exact-kana mode (for numbers, dates, and counters).
- `TsumugiCommuteAudioService` + `CommuteAudioController` — Pure FOSS `mediaPlayback` Foreground Service with native `MediaSession` & `Notification.MediaStyle` lock-screen / Bluetooth controls (Prev / Play-Pause / Next / Stop), `AudioFocus`, active-only listening timer (excludes paused durations), app-lifetime persistence scope for reliable immersion logging after UI dismissal, Android 12+ background FGS promotion guards, and `ACTION_AUDIO_BECOMING_NOISY` auto-pause.
- `ShadowingRecorder` — 16 kHz PCM `AudioRecord` capture + measured $F_0$ contours for recorded lines and user speech. `SpeechPitch` compares the contours using DTW and skips scoring when the recording is insufficient.
