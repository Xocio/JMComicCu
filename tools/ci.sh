#!/usr/bin/env bash
# Runs every merge gate in order; CI and local runs use the same script.
set -euo pipefail
cd "$(dirname "$0")/.."

gradlew() { bash ./gradlew "$@"; }

echo "== unit tests, lint, debug build"
gradlew :core:test testDebugUnitTest lintDebug assembleDebug

echo "== token boundary"
node tools/check/tokens.cjs check

echo "== public API"
gradlew :kit:bundleLibCompileToJarRelease
node tools/api/api.cjs check

echo "== release build and size limits"
APK=app/build/outputs/apk/release/app-release-unsigned.apk
gradlew assembleRelease
node tools/size/check.cjs "$APK"
