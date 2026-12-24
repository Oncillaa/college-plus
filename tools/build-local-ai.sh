#!/usr/bin/env bash
# Rebuild the offline inference libraries for Android. No build-time network access.
# Required inputs (Linux):
#  1. Download NDK r28c from Google, verify its checksum with the SDK repository metadata,
#     then extract it. https://dl.google.com/android/repository/android-ndk-r28c-linux.zip
#     Google's published Linux SHA1: a7b54a5de87fecd125a17d54f73c446199e72a64
#     Verified download SHA-256: dfb20d396df28ca02a8c708314b814a4d961dc9074f9a161932746f815aa552f
#  2. Get https://codeload.github.com/ggml-org/llama.cpp/tar.gz/refs/tags/b6124
#     Verify SHA-256 8a86ebf030cc1e4d28b317bf9edc5d09169d6e47033045c128689dafd0434906
#     and extract it, or use exact git commit 002cb1bb3345967fbe0fa7766c2d94c2da31ef45.
#  3. Set ANDROID_NDK_HOME, LLAMA_CPP_SOURCE_DIR, CMAKE and optionally NINJA.
#     Tested using the Android SDK's CMake 3.31.6 / Ninja.
#  4. Run this script. Binaries go in app/src/main/jniLibs/{arm64-v8a,x86_64}.
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
: "${ANDROID_NDK_HOME:?Point to extracted Android NDK r28c}"
: "${LLAMA_CPP_SOURCE_DIR:?Point to extracted llama.cpp b6124}"
cmake=${CMAKE:-cmake}
ninja=${NINJA:-$(command -v ninja)}
base=${AI_BUILD_DIR:-$project/out/native}
jobs=${AI_BUILD_JOBS:-2}
llvm="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
for abi in arm64-v8a x86_64; do
    b="$base/$abi"
    "$cmake" -S "$project/app/src/main/cpp" -B "$b" -G Ninja \
        -DCMAKE_BUILD_TYPE=Release -DCMAKE_MAKE_PROGRAM="$ninja" \
        -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static \
        -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DLLAMA_CPP_SOURCE_DIR="$LLAMA_CPP_SOURCE_DIR"
    "$cmake" --build "$b" --target college_ai -j "$jobs"
    mkdir -p "$project/app/src/main/jniLibs/$abi"
    out="$project/app/src/main/jniLibs/$abi/libcollege_ai.so"
    "$llvm/llvm-strip" --strip-unneeded -o "$out" "$b/libcollege_ai.so"
    "$llvm/llvm-readelf" -dW "$out" | grep NEEDED
    python3 - "$llvm/llvm-readelf" "$out" <<'PY'
import subprocess,sys
s=subprocess.check_output([sys.argv[1],'-lW',sys.argv[2]],text=True)
v=[int(l.split()[-1],16) for l in s.splitlines() if l.lstrip().startswith('LOAD ')]
assert v and min(v)>=16384, v
PY
    "$llvm/llvm-nm" -D --defined-only "$out" | grep -E 'Java_|JNI_OnLoad'
    sha256sum "$out"
done
