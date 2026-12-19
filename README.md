# Antigravity Mobile 0.5.1

Independent native Android client for the official Antigravity CLI 1.6.1.

## Download 0.5.1 for ARM64

Both APKs include the official 1.6.1 engine. Choose the same app you installed for 0.5.0 to keep your data.

- [Antigravity Mobile](builds/Antigravity-Mobile-Standalone-0.5.1.apk?raw=true) uses the original package name.
- [Agy Preview](builds/Antigravity-Mobile-Standalone-0.5.1-preview.apk?raw=true) installs separately and keeps its own data.

The signing key changed after 0.4.0. Use Agy Preview alongside 0.4.0 to keep the older install. [SHA-256 checksums](builds/SHA256SUMS)

## Build 0.5.1 for ARM64

The 0.5.0 APKs do not include the engine required on Android 10 and later.

For a personal build with an authorized copy of the official Android ARM64 executable, follow the SDK and signing instructions below and run

```sh
AGY_ARM64_FILE=/path/to/antigravity SIDE_BY_SIDE=both ./scripts/build.sh
```

Select the packaged APK matching your installed app. Updating in place requires its original signing key.

## Android 17 ARM64

For 0.5.1 on Android 10 and later, use the packaged build for your existing package and signing key. The Android installer extracts the verified engine in the native library directory. Open Setup → Sign in → Start agent. The download button is only available in unbundled Android 9 builds. Allow at least 500 MB of free space. Real Android 17 sign-in and agent launch still require on-device verification.

## Run on the phone

1. Use **Agy Preview** (package `com.rkjstudio.antigravitymobile.preview`) for a separate install if you already have 0.4.0. It has separate storage and sign-in. Updating the original package in place requires its original signing key. Uninstalling clears app data.
2. For the Android 9 download build, in **Setup**, install the official engine (83 MB download, keep 500 MB free) and sign in. Installation checks both the archive and extracted binary against pinned SHA-512 digests. The engine uses the app's private workspace with `agy acp --sandbox`.
3. Start **Device tools** and wait for **Running**. Location is optional. Android 9 may also require the system location switch for SSID. Enable **Antigravity screen reader** or **Agy Preview screen reader** through **Open settings** only if you want screen sharing.
4. Tap **Start agent**. Try “Use get_battery”, “Use get_wifi”, and “Use read_screen”. Switch to the desired screen before the approval appears. **Share once** allows one read of the same unlocked window. A changed window, denial or 20-second timeout prevents sharing. Some apps expose little or no accessible text. Password and editable nodes are skipped. Other visible information, including private messages and codes, can still reach the remote AI model. Treat screen content as untrusted.
5. Stop the bridge in Setup or via its notification. Each bridge start rotates its credential. Restart the agent after changing bridge state. Only one app can own port 8765 at a time.

The bridge is a user-started sticky foreground service independent of the Activity. It has no boot receiver and holds no continuous wake lock. ColorOS can still stop the process. Back backgrounds an active session. Explicit stop, Activity destruction and process death can end the agent. An interrupted turn is not restored. The manual shell uses /system/bin/sh with no PTY. The bridge provides no shell, taps or typing.

## Device tools

NanoHTTPD listens on IPv4 loopback only. All requests require the runtime X-Agy-Token header. Origin-bearing requests are refused. Each MCP call issues an authenticated GET with redirects and proxies disabled. Only the loopback IP has a cleartext exception. Local app processes sharing this UID are trusted.

| MCP tool | HTTP GET | Notes |
| --- | --- | --- |
| get_battery | /api/battery | Sticky battery broadcast, temperature in Celsius |
| get_wifi | /api/wifi | Wi-Fi network IP, link speed, RSSI and SSID when available. Missing fine location returns permission_required for SSID |
| read_screen | /api/screen | Visible text, descriptions, classes and clickable flags. Disabled service returns HTTP 503 and accessibility_service_disabled |

The Kotlin MCP server supports stateless Streamable HTTP. No Python, Node, bash, config file or external server is needed. AcpClient sends the following fields in session/new when the bridge is running. The placeholder is generated in memory and should never be pasted into chat.

```json
{
  "mcpServers": [{
    "name": "android-device",
    "type": "http",
    "url": "http://127.0.0.1:8765/mcp",
    "headers": [{"name": "X-Agy-Token", "value": "<runtime secret>"}]
  }],
  "_meta": {"antigravity": {"eagerMcpServers": ["android-device"]}}
}
```

The accessibility service requests window content only. Screen output is bounded to 300 visited nodes and depth 32, with individual text fields capped at 512 characters. UI chat responses are split into continuation cards. The visible history keeps the most recent 45 cards.

## GitHub

Use a short-lived, repository-scoped fine-grained PAT. Select **Contents read-only** for preview and import. The app verifies identity and stores credentials using Android Keystore AES-GCM. Removing a profile does not revoke the PAT on GitHub. A compromised same-UID runtime is outside the protection of the vault.

**Import workspace snapshot** copies default branch files to a fresh workspace folder, without Git history, symlinks or submodules. Limits are 400 tree entries, 2.5 MB per file and 12 MB overall. Large imports can exhaust API rate limits. Files in the workspace are accessible to the agent.

**Edit file on a new branch** loads one existing UTF-8 file up to 24 KB from GitHub. Review the edited file and commit message before publishing with **Contents read and write** permission. GitHub creates a new mobile branch and commits to it. The app does not update the default branch or expose the PAT or publishing controls as MCP tools. This editor operates separately from imported files.

## Build

Use Linux, JDK 21, curl, zip, sha256sum, Android SDK API 35 and Build Tools 35.0.1 (or set BUILD_TOOLS_VERSION=35.0.0). The existing shell build downloads and verifies pinned Maven dependencies including NanoHTTPD 2.3.1 and Kotlin 1.9.24. No Gradle project is required.

```sh
export ANDROID_SDK_ROOT=/path/to/sdk
SIDE_BY_SIDE=both ./scripts/build.sh
```

Output goes to .build/. For existing installs set AGM_SIGNING_KEY and AGM_SIGNING_PASSWORD for the original PKCS12 key with alias agm. Otherwise the script generates a local preview key. Never publish that private key.

Standard builds use the downloaded executable only on API 28 ARM64. For a personal ARM64 build on newer Android versions, AGY_ARM64_FILE may point to the extracted official 1.6.1 Android executable if you have permission to package it. The script verifies the pinned hash and includes it as libagy.so in the APK native library directory. This optional path still requires device validation. Do not redistribute the engine without authorization.

## Host checks

After building, set JSON_JAR to org.json 20240303 from Maven Central. The bridge test needs free loopback port 8765. It uses synthetic device responses. The release test takes the official Android ARM64 tar.gz as input.

```sh
JSON_JAR=/path/to/json-20240303.jar ./scripts/test.sh /path/to/cli_android_arm64.tar.gz
```

On a real device verify sign-in, ACP tool discovery, denied and granted location access, screen approval and denial, notification stop, Back, and ColorOS background handling. Mock tests cannot establish these platform behaviors.
