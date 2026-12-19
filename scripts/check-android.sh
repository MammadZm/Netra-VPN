#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

cd "$ROOT_DIR/android"
./gradlew --no-daemon compileDebugKotlin testDebugUnitTest lintDebug :app:assembleDebug
echo "Debug APK: $ROOT_DIR/android/app/build/outputs/apk/debug/app-debug.apk"
