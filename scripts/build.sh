#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
: "${SDK:?Set ANDROID_SDK_ROOT to Android SDK API 35 and Build Tools 35.0.1}"
TOOLS="$SDK/build-tools/${BUILD_TOOLS_VERSION:-35.0.1}"
PLATFORM="$SDK/platforms/android-35/android.jar"
test -s "$PLATFORM" && test -x "$TOOLS/aapt2"
if [[ -n "${JAVA_HOME:-}" ]];then export PATH="$JAVA_HOME/bin:$PATH"; fi
mkdir -p .build
rm -rf .build/classes .build/dex
mkdir -p .build/{classes,dex}
bash scripts/deps.sh
LIB=.build/deps
RUNTIME="$LIB/kotlin-stdlib-1.9.24.jar"
HTTP="$LIB/nanohttpd-2.3.1.jar"
java -cp "$LIB/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -no-jdk \
  -classpath "$PLATFORM:$RUNTIME:$HTTP" -jvm-target 1.8 -d .build/classes app/src/main/kotlin
find app/src/main/java -name '*.java' |sort >.build/sources
java -m jdk.compiler/com.sun.tools.javac.Main -cp ".build/classes:$HTTP:$RUNTIME:.build/api.jar:.build/shared.jar:.build/provider.jar:.build/aidl.jar" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$PLATFORM:$TOOLS/core-lambda-stubs.jar" -d .build/classes @.build/sources
java -m jdk.jartool/sun.tools.jar.Main -cf .build/classes.jar -C .build/classes .
"$TOOLS/d8" --release --min-api 28 --lib "$PLATFORM" --output .build/dex .build/classes.jar "$HTTP" "$RUNTIME" .build/{api,provider,shared,aidl}.jar
"$TOOLS/aapt2" compile --dir app/src/main/res -o .build/res.zip
mkdir -p .build/lib/arm64-v8a
CGO_ENABLED=0 GOOS=android GOARCH=arm64 go build -trimpath -ldflags="-s -w" \
  -o .build/lib/arm64-v8a/libdevicemcp.so tools/device_mcp.go
CGO_ENABLED=0 GOOS=android GOARCH=arm64 go build -trimpath -ldflags="-s -w" \
  -o .build/lib/arm64-v8a/libagypty.so tools/pty/main.go
bash scripts/terminal-assets.sh
python3 scripts/android-tools.py
package_apk() {
  variant=()
  manifest=app/src/main/AndroidManifest.xml
  suffix=""
  if [[ "$1" == 1 ]]; then
    sed 's/com.rkjstudio.antigravitymobile.shizuku/com.rkjstudio.antigravitymobile.preview.shizuku/;s/android:label="Antigravity Mobile"/android:label="Agy Preview"/;s/android:label="Antigravity screen reader"/android:label="Agy Preview screen reader"/' "$manifest" > .build/AndroidManifest.xml
    manifest=.build/AndroidManifest.xml
    variant=(--rename-manifest-package com.rkjstudio.antigravitymobile.preview)
    suffix="-preview"
  fi
  "$TOOLS/aapt2" link "${variant[@]}" -A .build/assets -I "$PLATFORM" --manifest "$manifest" --version-code 23 --version-name 1.0.5 -o .build/unsigned.apk .build/res.zip
  for dex in .build/dex/classes*.dex; do zip -q -j .build/unsigned.apk "$dex";done
  (cd .build && zip -q unsigned.apk lib/arm64-v8a/libdevicemcp.so lib/arm64-v8a/libagypty.so)
  (cd .build/cli && zip -q ../unsigned.apk -@ < files.txt)
  if [[ -n "${AGY_ARM64_FILE:-}" ]]; then
    hash=$(sed -n 's/.*String ENGINE_HASH="\([0-9a-f]*\)";/\1/p' app/src/main/java/com/rkjstudio/antigravitymobile/NativeEngine.java)
    mkdir -p .build/lib/arm64-v8a
    if [[ ! "$AGY_ARM64_FILE" -ef .build/lib/arm64-v8a/libagy.so ]]; then
      cp --remove-destination "$AGY_ARM64_FILE" .build/lib/arm64-v8a/libagy.so
    fi
    (cd .build && echo "$hash  lib/arm64-v8a/libagy.so" | sha512sum -c - && zip -q unsigned.apk lib/arm64-v8a/libagy.so)
    suffix="$suffix-packaged"
  fi
  "$TOOLS/zipalign" -p -f 4 .build/unsigned.apk .build/aligned.apk
  KEY="${AGM_SIGNING_KEY:-.build/preview-key.p12}"
  PASS="${AGM_SIGNING_PASSWORD:-local-preview-only}"
  if [[ ! -f "$KEY" ]];then
    if [[ -n "${AGM_SIGNING_KEY:-}" ]]; then echo 'Signing key missing.' >&2;exit 1;fi
    keytool -genkeypair -keystore "$KEY" -storetype PKCS12 -storepass "$PASS" -alias agm -keyalg RSA -keysize 3072 -validity 3650 -dname 'CN=Antigravity Mobile Standalone Preview,O=RKJ Studio' >/dev/null
  fi
  "$TOOLS/apksigner" sign --ks "$KEY" --ks-type PKCS12 --ks-key-alias agm --ks-pass "pass:$PASS" --out .build/Antigravity-Mobile-Standalone-1.0.5${suffix}.apk .build/aligned.apk
  "$TOOLS/apksigner" verify --verbose .build/Antigravity-Mobile-Standalone-1.0.5${suffix}.apk
  "$TOOLS/aapt2" dump badging .build/Antigravity-Mobile-Standalone-1.0.5${suffix}.apk|grep -E '^(package|minSdkVersion|targetSdkVersion|launchable-activity|uses-permission)'
}
case "${SIDE_BY_SIDE:-0}" in
  both) package_apk 0; package_apk 1 ;;
  0|1) package_apk "${SIDE_BY_SIDE:-0}" ;;
  *) echo "Set SIDE_BY_SIDE to 0, 1 or both"; exit 1 ;;
esac
