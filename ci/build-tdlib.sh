#!/usr/bin/env bash
# Builds TDLib (Java interface + libtdjni.so) with the official example/android scripts.
# Usage: TDLIB_SHA=<commit> ci/build-tdlib.sh <output-dir>
set -euo pipefail
OUT="$(realpath -m "${1:?output dir}")"
SHA="${TDLIB_SHA:?TDLIB_SHA not set}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?no Android SDK}}"

sudo apt-get update -qq
sudo apt-get install -y -qq gperf php-cli perl cmake >/dev/null

# Components the official scripts expect.
yes | sdkmanager --licenses >/dev/null || true
sdkmanager "platforms;android-34" "cmake;3.22.1" >/dev/null

WORK="$(mktemp -d)"
git clone https://github.com/tdlib/td.git "$WORK/td"
git -C "$WORK/td" checkout "$SHA"
cd "$WORK/td/example/android"

# Build only the ABIs we ship (saves a lot of time). Harmless if the pattern does not match.
sed -i -E 's/^([[:space:]]*for ABI in )[^;]*(; do)/\1arm64-v8a armeabi-v7a\2/' build-openssl.sh build-tdlib.sh || true
grep -n "ABI in" build-openssl.sh build-tdlib.sh || true

./build-openssl.sh "$SDK" ''
./build-tdlib.sh "$SDK" ''

test -d tdlib/libs && test -f tdlib/java/org/drinkless/tdlib/TdApi.java
rm -rf "$OUT" && mkdir -p "$OUT"
cp -r tdlib/libs "$OUT/libs"
cp -r tdlib/java "$OUT/java"
echo "$SHA" > "$OUT/COMMIT"
echo "TDLib $SHA built into $OUT"
find "$OUT/libs" -name '*.so' -exec ls -la {} \;
