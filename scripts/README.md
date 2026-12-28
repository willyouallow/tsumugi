# Building on Android ARM64

Run `bash scripts/build-on-device.sh` from the project root. Install Python 3.11+ with SQLite FTS5, JDK 21, the Android SDK platform 37.2, Build Tools 36.0.0, and a native `aapt2` in Termux. Set `ANDROID_HOME` to the SDK path. Keep several GB of storage available.

The script verifies the bundled course, exports the grammar fixture used by the JVM tests, then runs the tests and assembles the Debug APK using the checked-in wrapper. An incomplete or missing dictionary stops the build. See [the data pipeline](../data-pipeline/README.md) to build the full database.

Pass `--offline` once the Gradle distribution, SDK and dependencies are cached. Run `sh gradlew :core:knowledge:connectedDebugAndroidTest` separately with an Android device or emulator connected.
