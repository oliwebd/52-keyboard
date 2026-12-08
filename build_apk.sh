#!/usr/bin/env bash
set -euo pipefail

# Restore debug keystore from base64 if missing
if [ ! -f debug.keystore ]; then
  if [ -f debug.keystore.base64 ]; then
    base64 -d debug.keystore.base64 > debug.keystore
  else
    keytool -genkeypair -v -keystore debug.keystore \
      -storepass android -alias androiddebugkey -keypass android \
      -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=Android Debug,O=Android,C=US"
  fi
fi

chmod +x gradlew

echo "Running unit tests..."
./gradlew :app:testDebugUnitTest --tests com.example.BanglaEngineTest

echo "Building Debug APK..."
./gradlew assembleDebug

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
echo "APK built successfully at: $APK_PATH"
ls -lh "$APK_PATH"
