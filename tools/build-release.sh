#!/usr/bin/env bash
# Build College+ offline with an installed Android SDK and Java 17+.
set -euo pipefail
export LC_ALL=C.UTF-8
root="$(cd "$(dirname "$0")/.." && pwd)"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Set ANDROID_HOME to Android SDK}"
bt="$sdk/build-tools/${BUILD_TOOLS_VERSION:-35.0.0}"; api="$sdk/platforms/android-35/android.jar"
src="$root/app/src/main"; mkdir -p "$root/out" "$root/dist"
b="$(mktemp -d "$root/out/job.XXXXXXXX")"; mkdir -p "$b/gen" "$b/classes" "$b/dex" "$b/natives/lib"
appid='com.toha.college.next'; version='1.7'; code=8; name="College-Plus-$version.apk"
sign="${COLLEGE_SIGNING_DIR:?Set COLLEGE_SIGNING_DIR to the private signing directory}"
ks="$sign/college-plus-owner-release.p12"; pass="$sign/college-plus-owner-pass.txt"
if [[ ! -s "$ks" || ! -s "$pass" ]]; then echo "Missing signing material; refusing to generate a replacement" >&2; exit 1; fi
# aapt2's manifest application ID differs deliberately from the existing 1.0 signer/package.
python3 - "$src/AndroidManifest.xml" "$b/AndroidManifest.xml" "$appid" <<'PY'
import sys
from pathlib import Path
src,dst,name=sys.argv[1:]
t=Path(src).read_text().replace('<manifest xmlns:android=',f'<manifest package="{name}" xmlns:android=').replace('${applicationId}',name)
Path(dst).write_text(t)
PY
"$bt/aapt2" compile --dir "$src/res" -o "$b/compiled.zip"
"$bt/aapt2" link -I "$api" --manifest "$b/AndroidManifest.xml" -A "$src/assets" -o "$b/resources.apk" --java "$b/gen" --custom-package com.toha.college \
   --min-sdk-version 26 --target-sdk-version 35 --version-code "$code" --version-name "$version" --auto-add-overlay "$b/compiled.zip"
mapfile -d '' -t sources < <(find "$src/java" "$b/gen" -name '*.java' -print0)
mapfile -d '' -t deps < <(find "$root/app/libs" -maxdepth 1 -name '*.jar' -print0)
classpath="$(IFS=:; echo "${deps[*]}")"
java -m jdk.compiler/com.sun.tools.javac.Main -nowarn -encoding UTF-8 -source 8 -target 8 \
   -classpath "$classpath" -bootclasspath "$api:$bt/core-lambda-stubs.jar" -d "$b/classes" "${sources[@]}"
java -m jdk.jartool/sun.tools.jar.Main --create --file "$b/classes.jar" -C "$b/classes" .
"$bt/d8" --release --min-api 26 --lib "$api" --output "$b/dex" "$b/classes.jar" "${deps[@]}"
cp "$b/resources.apk" "$b/unsigned.apk"
(cd "$b/dex" && zip -q -9 "$b/unsigned.apk" classes*.dex)
cp -R "$src/jniLibs/." "$b/natives/lib/"
# The app explicitly extracts native libraries; compress to keep the shared installer small.
(cd "$b/natives" && zip -q -9 -r "$b/unsigned.apk" lib -i '*.so')
"$bt/zipalign" -f -P 16 4 "$b/unsigned.apk" "$b/aligned.apk"
"$bt/apksigner" sign --ks "$ks" --ks-key-alias college-release --ks-pass file:"$pass" \
   --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false \
   --out "$b/$name" "$b/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$b/$name" >"$b/signature-check.txt"
"$bt/zipalign" -c -P 16 4 "$b/$name"
"$bt/aapt" dump badging "$b/$name" >"$b/badging.txt"
python3 "$root/tools/check-apk.py" "$b/$name" >"$b/apk-check.txt"
cp "$b/apk-check.txt" "$root/dist/apk-check.txt"
cp "$b/$name" "$root/dist/$name"; cp "$b/signature-check.txt" "$b/badging.txt" "$root/dist/"
printf '%s\n' "$b" >"$root/out/latest"
sha256sum "$root/dist/$name"; wc -c "$root/dist/$name"
