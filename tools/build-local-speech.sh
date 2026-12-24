#!/usr/bin/env bash
# Rebuild College+'s completely local, CPU-only Whisper JNI library on Linux.
# Once the NDK, CMake/Ninja, and the archive below are obtained, this build is offline.
# Android NDK r28c: https://dl.google.com/android/repository/android-ndk-r28c-linux.zip
# SHA256 dfb20d396df28ca02a8c708314b814a4d961dc9074f9a161932746f815aa552f
# whisper.cpp v1.7.6 = a8d002cfd879315632a579e73f0148d06959de36
# Archive: https://codeload.github.com/ggml-org/whisper.cpp/tar.gz/refs/tags/v1.7.6
# SHA256 166140e9a6d8a36f787a2bd77f8f44dd64874f12dd8359ff7c1f4f9acb86202e
# Example: ANDROID_NDK_HOME=/opt/android-ndk-r28c WHISPER_ARCHIVE=/downloads/whisper-v1.7.6.tar.gz \
#   CMAKE=/opt/cmake/bin/cmake NINJA=/opt/cmake/bin/ninja ./tools/build-local-speech.sh
# An already-verified WHISPER_SOURCE_DIR may instead be supplied (builders are responsible for its provenance).
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
: "${ANDROID_NDK_HOME:?Point to extracted Android NDK r28c}"
base=${SPEECH_BUILD_DIR:-$project/out/speech}
mkdir -p "$base"
if [[ -n ${WHISPER_ARCHIVE:-} ]]; then
    printf '%s  %s\n' 166140e9a6d8a36f787a2bd77f8f44dd64874f12dd8359ff7c1f4f9acb86202e "$WHISPER_ARCHIVE" | sha256sum -c -
    WHISPER_SOURCE_DIR="$base/source-v1.7.6"
    mkdir -p "$WHISPER_SOURCE_DIR"
    tar -xf "$WHISPER_ARCHIVE" -C "$WHISPER_SOURCE_DIR" --strip-components=1
fi
: "${WHISPER_SOURCE_DIR:?Provide verified WHISPER_ARCHIVE or WHISPER_SOURCE_DIR}"
cmake=${CMAKE:-cmake}; ninja=${NINJA:-$(command -v ninja)}; jobs=${SPEECH_BUILD_JOBS:-2}
llvm="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
for abi in arm64-v8a x86_64; do
    b="$base/$abi"; mkdir -p "$b"
    flags=(); if [[ $abi == arm64-v8a ]]; then flags+=(-DGGML_CPU_ARM_ARCH=armv8-a); fi
    "$cmake" -S "$project/app/src/main/cpp/whisper" -B "$b" -G Ninja \
      -DCMAKE_BUILD_TYPE=Release -DCMAKE_MAKE_PROGRAM="$ninja" \
      -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
      -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static \
      -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
      -DCMAKE_C_VISIBILITY_PRESET=hidden -DCMAKE_CXX_VISIBILITY_PRESET=hidden -DCMAKE_VISIBILITY_INLINES_HIDDEN=ON \
      '-DCMAKE_SHARED_LINKER_FLAGS=-Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384' \
      -DWHISPER_SOURCE_DIR="$WHISPER_SOURCE_DIR" -DBUILD_SHARED_LIBS=OFF -DGGML_BACKEND_DL=OFF \
      -DGGML_NATIVE=OFF -DGGML_CPU_KLEIDIAI=OFF -DGGML_OPENMP=OFF -DGGML_BLAS=OFF \
      -DGGML_METAL=OFF -DGGML_VULKAN=OFF -DGGML_CUDA=OFF -DGGML_LLAMAFILE=OFF \
      -DGGML_SSE42=OFF -DGGML_AVX=OFF -DGGML_AVX2=OFF -DGGML_F16C=OFF -DGGML_FMA=OFF -DGGML_BMI2=OFF \
      -DWHISPER_BUILD_TESTS=OFF -DWHISPER_BUILD_EXAMPLES=OFF -DWHISPER_BUILD_SERVER=OFF "${flags[@]}"
    if [[ ${SPEECH_CORE_ONLY:-0} == 1 ]]; then
        "$cmake" --build "$b" --target whisper -j "$jobs"
        continue
    fi
    "$cmake" --build "$b" --target college_speech -j "$jobs"
    out="$b/libcollege_speech.stripped.so"; input="$b/libcollege_speech.so"
    "$llvm/llvm-strip" --strip-unneeded -o "$out" "$input"
    python3 - "$llvm" "$out" "$abi" <<'PY'
import re,subprocess,sys
llvm,out,abi=sys.argv[1:]
def read(*args): return subprocess.check_output([llvm+'/llvm-readelf',*args,out],text=True)
assert ('AARCH64' if abi=='arm64-v8a' else 'X86-64') in read('-h').upper()
aligns=[int(l.split()[-1],16) for l in read('-lW').splitlines() if l.lstrip().startswith('LOAD ')]
assert aligns and min(aligns)>=16384, aligns
needed=set(re.findall(r'\(NEEDED\).*?\[(.*?)\]',read('-dW')))
assert needed and needed <= {'libc.so','libm.so','libdl.so','liblog.so','libandroid.so'}, needed
symbols=subprocess.check_output([llvm+'/llvm-nm','-D','--defined-only',out],text=True).splitlines()
exports=[l.split()[-1].split('@')[0] for l in symbols if len(l.split())>=3]
assert any(s.startswith(('Java_','JNI_OnLoad')) for s in exports), exports
assert not [s for s in exports if not s.startswith(('Java_','JNI_OnLoad','JNI_OnUnload','COLLEGE_'))],exports
assert not re.search(r'\b(socket|connect|getaddrinfo)\b',read('--dyn-syms','-W'))
print(abi, 'LOAD:',aligns, 'NEEDED:',','.join(sorted(needed)), 'exports:',','.join(exports))
PY
    mkdir -p "$project/app/src/main/jniLibs/$abi"
    install -m0644 "$out" "$project/app/src/main/jniLibs/$abi/libcollege_speech.so"
    sha256sum "$project/app/src/main/jniLibs/$abi/libcollege_speech.so"
done
