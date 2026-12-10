#!/usr/bin/env bash
# Builds TDLib (Java interface + libtdjni.so) with the official example/android scripts.
# Usage: TDLIB_SHA=<commit> ci/build-tdlib.sh <output-dir>
set -euo pipefail
OUT="$(realpath -m "${1:?output dir}")"
SHA="${TDLIB_SHA:?TDLIB_SHA not set}"

sudo apt-get update -qq
sudo apt-get install -y -qq gperf php-cli perl cmake unzip >/dev/null

# The runner's preinstalled NDK 23 is rejected by OpenSSL 1.1.1's Configure ("ANDROID_NDK_HOME ... is invalid"),
# so use a fresh private SDK/NDK installed by the official fetch-sdk.sh and hide the runner's NDK variables.
unset ANDROID_NDK_HOME ANDROID_NDK_ROOT ANDROID_NDK ANDROID_NDK_LATEST_HOME

WORK="$(mktemp -d)"
git init "$WORK/td"
git -C "$WORK/td" remote add origin https://github.com/tdlib/td.git
git -C "$WORK/td" fetch --depth 1 origin "$SHA" || git -C "$WORK/td" fetch origin
git -C "$WORK/td" checkout "$SHA"
cd "$WORK/td/example/android"

# Build only the ABIs we ship (cuts build time in half).
sed -i -E '/armeabi-v7a/ { s/\bx86_64\b//g; s/\bx86\b//g; }' build-openssl.sh build-tdlib.sh || true
grep -n "armeabi-v7a" build-openssl.sh build-tdlib.sh || true

export CMAKE_BUILD_PARALLEL_LEVEL="$(nproc)"
export MAKEFLAGS="-j$(nproc)"

./fetch-sdk.sh
NDK_DIR="$(find "$PWD" -maxdepth 5 -type d -path '*/ndk/*' -regex '.*/ndk/[0-9.]+' | head -n 1)"
test -n "$NDK_DIR" || { echo "fetch-sdk.sh did not install an NDK"; find "$PWD" -maxdepth 3 -type d | head -50; exit 1; }
SDK="${NDK_DIR%/ndk/*}"
export ANDROID_HOME="$SDK" ANDROID_SDK_ROOT="$SDK"
echo "Using SDK: $SDK"
echo "Using NDK: $NDK_DIR"
ls "$NDK_DIR"

if ! ./build-openssl.sh "$SDK" ''; then
  echo "=== OpenSSL build failed, tracing ==="
  bash -x ./build-openssl.sh "$SDK" '' 2>&1 | tail -n 80 || true
  exit 1
fi
./build-tdlib.sh "$SDK" '' '' '' '' '' 'arm64-v8a armeabi-v7a'

test -d tdlib/libs && test -f tdlib/java/org/drinkless/tdlib/TdApi.java
rm -rf "$OUT" && mkdir -p "$OUT"
cp -r tdlib/libs "$OUT/libs"
cp -r tdlib/java "$OUT/java"
echo "$SHA" > "$OUT/COMMIT"
echo "TDLib $SHA built into $OUT"
find "$OUT/libs" -name '*.so' -exec ls -la {} \;
