#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" ]]; then
  echo "ANDROID_HOME or ANDROID_SDK_ROOT must point to the Android SDK" >&2
  exit 1
fi
if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
  NDK="${ANDROID_NDK_VERSION:-$SDK/ndk/27.1.12297006}"
  if [[ ! -d "$NDK" ]]; then
    NDK="$(find "$SDK/ndk" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort | tail -n 1)"
  fi
  [[ -n "$NDK" ]] || { echo "No Android NDK found under $SDK/ndk" >&2; exit 1; }
  export ANDROID_NDK_HOME="$NDK"
fi
command -v cargo-ndk >/dev/null || { echo "Install cargo-ndk (cargo install cargo-ndk --locked)" >&2; exit 1; }

cd "$ROOT/features/apple-remote/native"
cargo ndk -t arm64-v8a -t armeabi-v7a -P 21 \
  -o "$ROOT/app/src/main/jniLibs" \
  build --release \
  -p atv-android
