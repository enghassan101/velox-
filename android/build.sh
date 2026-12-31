#!/usr/bin/env bash
# Builds and signs the app. One APK runs on every phone: there is no machine code in it.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}"
out="${VELOX_OUT:-$PWD/../build/android}"
if [[ -n "${VELOX_KEYSTORE:-}" ]]; then
  : "${VELOX_STORE_PASS:?Provide the keystore password}" "${VELOX_KEY_ALIAS:?Provide the key alias}"
else
  VELOX_KEYSTORE="${VELOX_PREVIEW_STORE:-$HOME/.android/velox-preview.p12}"
  VELOX_KEY_ALIAS=velox-preview
  VELOX_STORE_PASS=android
  if [[ ! -f "$VELOX_KEYSTORE" ]]; then
    mkdir -p "$(dirname "$VELOX_KEYSTORE")"
    keytool -genkeypair -keystore "$VELOX_KEYSTORE" -storepass "$VELOX_STORE_PASS" -alias "$VELOX_KEY_ALIAS" \
      -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Velox local preview" >/dev/null
  fi
fi
export VELOX_KEYSTORE VELOX_KEY_ALIAS VELOX_STORE_PASS VELOX_KEY_PASS="${VELOX_KEY_PASS:-$VELOX_STORE_PASS}"
gradle --console=plain :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
mkdir -p "$out"
cp app/build/outputs/apk/release/app-release.apk "$out/velox-universal.apk"
bt=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
"$bt/apksigner" verify "$out/velox-universal.apk"
"$bt/aapt" dump badging "$out/velox-universal.apk" | awk '/^(package:|targetSdkVersion:)/'
ls -l "$out/velox-universal.apk"
