#!/usr/bin/env bash
set -euo pipefail
gradle --version
gradle :app:assembleDebug
echo
echo "APK: app/build/outputs/apk/debug/app-debug.apk"
