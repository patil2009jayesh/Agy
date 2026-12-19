#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
: "${SDK:?Set ANDROID_SDK_ROOT to Android SDK API 35 and Build Tools 35.0.1}"
TOOLS="$SDK/build-tools/35.0.1"
PLATFORM="$SDK/platforms/android-35/android.jar"
test -s "$PLATFORM" && test -x "$TOOLS/aapt2"
if [[ -n "${JAVA_HOME:-}" ]];then export PATH="$JAVA_HOME/bin:$PATH"; fi
mkdir -p .build
rm -rf .build/classes .build/dex
mkdir -p .build/{classes,dex}
find app/src/main/java -name '*.java' |sort >.build/sources
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$PLATFORM:$TOOLS/core-lambda-stubs.jar" -d .build/classes @.build/sources
jar -cf .build/classes.jar -C .build/classes .
"$TOOLS/d8" --release --min-api 28 --lib "$PLATFORM" --output .build/dex .build/classes.jar
"$TOOLS/aapt2" compile --dir app/src/main/res -o .build/res.zip
"$TOOLS/aapt2" link -I "$PLATFORM" --manifest app/src/main/AndroidManifest.xml --version-code 4 --version-name 0.4.0 -o .build/unsigned.apk .build/res.zip
for dex in .build/dex/classes*.dex; do zip -q -j .build/unsigned.apk "$dex";done
"$TOOLS/zipalign" -p -f 4 .build/unsigned.apk .build/aligned.apk
KEY="${AGM_SIGNING_KEY:-.build/preview-key.p12}"
PASS="${AGM_SIGNING_PASSWORD:-local-preview-only}"
if [[ ! -f "$KEY" ]];then
  if [[ -n "${AGM_SIGNING_KEY:-}" ]]; then echo 'Signing key missing.' >&2;exit 1;fi
  keytool -genkeypair -keystore "$KEY" -storetype PKCS12 -storepass "$PASS" -alias agm -keyalg RSA -keysize 3072 -validity 3650 -dname 'CN=Antigravity Mobile Standalone Preview,O=RKJ Studio' >/dev/null
fi
"$TOOLS/apksigner" sign --ks "$KEY" --ks-type PKCS12 --ks-key-alias agm --ks-pass "pass:$PASS" --out .build/Antigravity-Mobile-Standalone-0.4.0.apk .build/aligned.apk
"$TOOLS/apksigner" verify --verbose .build/Antigravity-Mobile-Standalone-0.4.0.apk
"$TOOLS/aapt2" dump badging .build/Antigravity-Mobile-Standalone-0.4.0.apk|grep -E '^(package|minSdkVersion|targetSdkVersion|launchable-activity|uses-permission)'
