#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JSON_JAR:?Path to org.json 20240303 jar}"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
CP=".build/tests:.build/classes:.build/deps/nanohttpd-2.3.1.jar:.build/deps/kotlin-stdlib-1.9.24.jar:$JSON_JAR:$SDK/platforms/android-35/android.jar"
mkdir -p .build/tests
go build -trimpath -o .build/tests/pty tools/pty/main.go
python3 test/test_pty.py
go build -trimpath -o .build/tests/device-mcp tools/device_mcp.go
python3 test/test_gh.py
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$CP" -d .build/tests test/*.java
for name in TestChatMarkup TestShell TestChannelFeed TestQuickCommand TestAcpTools TestGitHubAccess TestGitHubWorkspace TestProjectFiles TestStudio TestStorage TestToolBridge; do
    java -cp "$CP" "com.rkjstudio.antigravitymobile.$name"
done
if [[ $# -ge 1 ]]; then
    java -cp "$CP" com.rkjstudio.antigravitymobile.TestRelease "$1"
fi
