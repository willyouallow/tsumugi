# Contributing to Tsumugi (紡ぎ)

Thank you for your interest in contributing to Tsumugi!

## Development Environment

- **JDK 21** (Temurin / OpenJDK)
- **Android SDK Platform 37.2** (`sdkmanager "platforms;android-37.2"`)
- **Python 3.11+** with SQLite FTS5 (for `data-pipeline/` verification)
- Target ABI is `arm64-v8a` (ARM64 Android devices or ARM64 emulators).

## Before Opening a Pull Request

1. Export the grammar test fixture and verify bundled assets:
   ```bash
   python3 data-pipeline/build_release.py --mode verify --test-fixture
   ```
2. Run all unit tests and compile the Debug APK:
   ```bash
   ./gradlew testDebugUnitTest :core:knowledge:assembleDebugAndroidTest :app:assembleDebug
   ```
3. Verify the packaged APK against source assets:
   ```bash
   python3 data-pipeline/verify_apk.py app/build/outputs/apk/debug/app-debug.apk
   ```
4. If you modify any Room `@Entity` or schema in `core/knowledge`, increment `TsumugiUserDatabase` version, write an explicit `Migration`, and commit the exported schema JSON under `core/knowledge/schemas/`.

## Code & Content Guidelines

- Keep `README.md` in sync whenever module interfaces, counts, or schemas change.
- Never commit secrets, keystores (`*.jks`/`*.keystore`), `keystore.properties`, `local.properties`, or machine-specific absolute paths.
- Original lessons, mnemonics, grammar explanations, and graded stories contributed to Tsumugi are dedicated under **CC0 1.0**; application code is licensed under **GNU GPL-3.0-or-later**.
