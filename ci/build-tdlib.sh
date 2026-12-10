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
git clone https://github.com/tdlib/td.git "$WORK/td"
git -C "$WORK/td" checkout "$SHA"
cd "$WORK/td/example/android"

# Build only the ABIs we ship. Harmless if the pattern does not match.
sed -i -E 's/^([[:space:]]*for ABI in )[^;]*(; do)/\1arm64-v8a armeabi-v7a\2/' build-openssl.sh build-tdlib.sh || true
grep -n "ABI in" build-openssl.sh build-tdlib.sh || true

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
./build-tdlib.sh "$SDK" ''

test -d tdlib/libs && test -f tdlib/java/org/drinkless/tdlib/TdApi.java
rm -rf "$OUT" && mkdir -p "$OUT"
cp -r tdlib/libs "$OUT/libs"
cp -r tdlib/java "$OUT/java"
echo "$SHA" > "$OUT/COMMIT"
echo "TDLib $SHA built into $OUT"
find "$OUT/libs" -name '*.so' -exec ls -la {} \;
