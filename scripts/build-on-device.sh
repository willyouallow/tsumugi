#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TMP_DIR="${TMPDIR:-${PREFIX:-/tmp}/tmp}"
mkdir -p "$TMP_DIR"
cd "$PROJECT_ROOT"

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -f local.properties ]]; then
  local_sdk="$(sed -n 's/^sdk.dir=//p' local.properties | head -1)"
  sdk="${local_sdk:-$sdk}"
fi
if [[ ! -f "$sdk/platforms/android-37.2/android.jar" ]]; then
  echo "Android SDK platform 37.2 missing. Set ANDROID_HOME and install platforms;android-37.2." >&2
  exit 2
fi
# Optional flags:
#   --fast     Skip Python asset verification & unit tests (fastest debug APK turnaround)
#   --release  Assemble Release APK as well (passes -x lintVitalRelease unless --with-lint)
#   --with-lint Keep lintVitalRelease enabled during --release
fast_mode=0
release_mode=0
with_lint=0
extra_gradle_args=()
for arg in "$@"; do
  case "$arg" in
    --fast) fast_mode=1 ;;
    --release) release_mode=1 ;;
    --with-lint) with_lint=1 ;;
    *) extra_gradle_args+=("$arg") ;;
  esac
done

if [[ "$fast_mode" -eq 0 ]]; then
  python3 -B data-pipeline/build_release.py --mode verify --test-fixture
fi

workers="${TSUMUGI_GRADLE_WORKERS:-3}"
daemon_flag="--daemon"
if [[ "${TSUMUGI_NO_DAEMON:-0}" == "1" ]]; then
  daemon_flag="--no-daemon"
fi

gradle_args=(
  "$daemon_flag"
  --parallel
  "--max-workers=${workers}"
  --build-cache
  -Pkotlin.compiler.execution.strategy=in-process
)
if [[ "${PREFIX:-}" == */com.termux/* || "${PREFIX:-}" == */com.agy/* ]]; then
  if ! command -v aapt2 >/dev/null; then
    echo "Install the local aapt2 package for on-device builds." >&2
    exit 2
  fi
  gradle_args+=("-Pandroid.aapt2FromMavenOverride=$(command -v aapt2)" -Dorg.gradle.native=false -Dorg.gradle.vfs.watch=false)
fi

tasks=()
if [[ "$fast_mode" -eq 0 ]]; then
  tasks+=(
    :core:model:testDebugUnitTest
    :core:nlp:testDebugUnitTest
    :core:knowledge:testDebugUnitTest
    :core:dictionary:testDebugUnitTest
    :core:audio:testDebugUnitTest
    :core:ocr:testDebugUnitTest
    :core:sync:testDebugUnitTest
    :core:ai:testDebugUnitTest
    :core:anki:testDebugUnitTest
    :core:designsystem:testDebugUnitTest
    :feature:library:testDebugUnitTest
    :feature:reader:testDebugUnitTest
    :feature:drills:testDebugUnitTest
    :feature:video:testDebugUnitTest
    :feature:srs:testDebugUnitTest
    :feature:progress:testDebugUnitTest
    :feature:manga:testDebugUnitTest
    :feature:kanji:testDebugUnitTest
    :feature:grammar:testDebugUnitTest
    :feature:dictionary:testDebugUnitTest
    :app:testDebugUnitTest
  )
fi
if [[ "$release_mode" -eq 1 ]]; then
  tasks+=(:app:assembleRelease)
  if [[ "$with_lint" -eq 0 ]]; then
    extra_gradle_args+=(-x lintVitalRelease)
  fi
  echo "[tsumugi] Assembling Release APK (workers=${workers}, cache=on)..."
else
  tasks+=(:app:assembleDebug)
  echo "[tsumugi] Running unit tests and assembling Debug APK (workers=${workers}, cache=on)..."
fi

GRADLE_USER_HOME="${GRADLE_USER_HOME:-${HOME}/.gradle}" \
sh "$PROJECT_ROOT/gradlew" "${gradle_args[@]}" \
  -Dorg.gradle.jvmargs="-Xmx2048m -XX:MaxMetaspaceSize=768m -Duser.home=${HOME} -Djava.io.tmpdir=${TMP_DIR}" \
  "${tasks[@]}" \
  "${extra_gradle_args[@]}"

for arg in "${extra_gradle_args[@]}"; do
  if [[ "$arg" == "--dry-run" || "$arg" == "-m" ]]; then exit 0; fi
done
if [[ "$release_mode" -eq 1 ]]; then
  rel_apk="app/build/outputs/apk/release/app-release.apk"
  if [[ ! -f "$rel_apk" ]]; then
    rel_apk="app/build/outputs/apk/release/app-release-unsigned.apk"
  fi
  python3 -B data-pipeline/verify_apk.py "$rel_apk"
else
  python3 -B data-pipeline/verify_apk.py
fi
