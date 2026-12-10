#!/usr/bin/env bash
# Copies a built TDLib (from build-tdlib.sh) into the Android project.
set -euo pipefail
SRC="$(realpath "${1:?tdlib output dir}")"
cd "$(dirname "$0")/.."
test -f "$SRC/java/org/drinkless/tdlib/TdApi.java" || { echo "TdApi.java missing in $SRC"; exit 1; }
rm -rf app/src/td/java app/src/main/jniLibs
mkdir -p app/src/td/java app/src/main/jniLibs
cp -r "$SRC/java/." app/src/td/java/
for abi in arm64-v8a armeabi-v7a; do
  test -f "$SRC/libs/$abi/libtdjni.so" || { echo "libtdjni.so missing for $abi"; exit 1; }
  mkdir -p "app/src/main/jniLibs/$abi"
  cp "$SRC/libs/$abi/libtdjni.so" "app/src/main/jniLibs/$abi/"
done
echo "TDLib installed (commit $(cat "$SRC/COMMIT" 2>/dev/null || echo unknown))"
