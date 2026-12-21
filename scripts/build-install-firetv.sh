#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TV_IP="${1:?Usage: $0 <fire-tv-ip>}"
SDK_DIR="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
APK_PATH="app/build/outputs/apk/release/app-release.apk"

cd "$PROJECT_ROOT"

if [[ ! -d "$SDK_DIR" ]]; then
  echo "Android SDK not found at: $SDK_DIR" >&2
  echo "Set ANDROID_HOME or update SDK_DIR in this script." >&2
  exit 1
fi

printf 'sdk.dir=%s\n' "$SDK_DIR" > local.properties

# The supplied source archive does not include the Gradle wrapper scripts/JAR.
if [[ ! -f ./gradlew || ! -f ./gradle/wrapper/gradle-wrapper.jar ]]; then
  if ! command -v gradle >/dev/null 2>&1; then
    echo "Gradle is required to generate the wrapper. Install Gradle 8.11.1 first." >&2
    exit 1
  fi
  gradle wrapper --gradle-version 8.11.1 --distribution-type bin
fi

chmod +x ./gradlew ./scripts/install-firetv.sh
# Release build: signed with your release key when MRUNUTV_KEYSTORE is set, otherwise the debug key.
./gradlew clean assembleRelease
./scripts/install-firetv.sh "$TV_IP" "$APK_PATH"
