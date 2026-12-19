# Antigravity Mobile 0.7.1

Independent ARM64 Android client for the official Antigravity CLI 1.6.1.

## Download for ARM64

[**Agy Preview**](builds/Antigravity-Mobile-Standalone-0.7.1-preview.apk?raw=true) · [**Antigravity Mobile**](builds/Antigravity-Mobile-Standalone-0.7.1.apk?raw=true) · [Checksums](builds/SHA256SUMS)

Update the same variant you installed previously. For 0.4.0 use Preview alongside the original installation because the signing certificate changed.

## Floating assistant

1. Start the ACP agent in **Setup**. Select **Floating assistant → Show bubble** and grant Android's **Display over other apps** permission to this variant. Return to Agy. If Android still shows the permission list, select Agy and check the toggle.
2. Switch apps. Drag the mint Agy button to position it, tap to chat or hold for shortcuts. **Hide** keeps the bubble. **Close** removes it and clears its local transcript. **Full** returns to the main Agent tab. The main chat keeps messages from both entry points.
3. **Mic** opens the phone's speech recognizer, which may send speech to its provider. Review the draft before tapping Send. Keyboard dictation is an alternative.
4. **Screen** adds a request to use read_screen on your next Send, then collapses the panel. This requires a connected tool bridge and the accessibility service. Only approve if the package and visible screen are correct. Other tool permissions still require review in Agy.
5. Stopping the ACP session closes the bubble. It runs only while the existing session survives. Android may hide overlays on protected screens. The overlay does not start at boot.

Device test checklist: deny permission, grant and return, switch apps, drag, send and cancel a message, dictate without sending, deny a screen request, approve one on a safe test screen, open Full, close and stop the agent.

## Android tools and controls

- **Agent** offers the model list advertised by the current ACP session, plus copy buttons. When no list is available use the CLI's separate /model picker.
- **Files** opens one user-selected UTF-8 file up to 500 KiB and saves a new copy via Android's file picker. Opening a document does not send it to the model.
- **Setup → Screen capture** asks for a destination, then Android screen-sharing consent for each still PNG or silent 30-second MP4. Use the notification to stop early. Protected content may be blank. No captures are sent to MCP. Android may leave an empty file after cancellation.
- **Setup → Shizuku** runs a local, fixed display size and density check through a non-daemon UserService in ADB mode. Start Shizuku separately, approve permission, then tap Check again. No arbitrary ADB execution, log collection or system modification is exposed.
- The Agent, Agy CLI and Shell have independent process and input state. Stop in Terminal ends only the displayed terminal. Stop agent in Setup leaves both terminals running. The process notification stops all three. Avoid concurrent edits of the same files. Ownership remains with the Activity.

### Approved interactions

With Accessibility enabled and the bridge running, ACP can request open_app from Agy, click_node by unique exact label, type_text into an empty focused field, swipe via accessible scrolling, go_back and go_home. Supported targets are YouTube, Keep, Google or Android Calculator, ColorOS Calculator, Oppo Calculator and ColorOS Notes, identified by the package enum in the MCP schemas. All six require a local Allow once decision. Switches to a different package or window invalidate the request. Password fields and some sensitive labels block actions. These checks cannot detect every sensitive screen. Review the visible target before approving. Deny the request or stop the bridge to cancel.

For a smoke test, start the bridge and agent and ask for get_device_info. Open Google Calculator using open_app with com.google.android.calculator if installed. Try click_node for a digit. First deny and check that nothing happens, then try once with approval. Device tests are required for each manufacturer's UI.

## Interactive terminal

1. Sign in from Setup. You can leave the agent connected while opening the CLI or shell.
2. Open **Terminal**. If sign-in logs are visible, tap **Console**. Tap **Agy CLI** to start the actual interactive `agy --sandbox` process. It uses the same private HOME, sign-in state and working directory as ACP. It starts a separate conversation. Device tools registered by ACP are specific to that mode.
3. Tap the terminal to type. The **/model** and **/help** shortcuts insert text. Press **Enter** to submit, use arrows and Tab to navigate, then Enter to confirm or Esc to dismiss. Available models and commands depend on your account and CLI version. Swipe the shortcut strip sideways for font sizing and control keys.
4. **Shell** opens Android's interactive `/system/bin/sh` with a controlling PTY. Run `tty`, `stty size`, or `agy --help`. This shell runs under the app UID and can modify app files. Only enter trusted commands. There is no Termux package manager or bundled GNU userland.
5. **Stop** ends the active process. Switching tabs keeps it open while the Activity survives. Terminal output is held in memory. **Logs** displays sign-in and ACP diagnostics separately.

The PTY relay is bundled for ARM64. It forwards keystrokes, window-size changes, and terminal output to a local xterm.js view. A working Android System WebView is required. The renderer has no web browsing or direct command-launch interface. The terminal uses only tools actually available to this app on Android.

## Build 0.7.1 for ARM64

For a personal build with an authorized copy of the official Android ARM64 executable, follow the SDK and signing instructions below and run

```sh
AGY_ARM64_FILE=/path/to/antigravity SIDE_BY_SIDE=both ./scripts/build.sh
```

Select the packaged APK matching your installed app. Updating in place requires its original signing key.

## Android 17 ARM64

For 0.7.1 on Android 10 and later, use the packaged build for your existing package and signing key. The Android installer extracts the verified engine in the native library directory. Open Setup → Sign in → Start agent. The download button is only available in unbundled Android 9 builds. Allow at least 500 MB of free space. Real Android 17 sign-in and agent launch still require on-device verification.

## Run on the phone

1. Use **Agy Preview** (package `com.rkjstudio.antigravitymobile.preview`) for a separate install if you already have 0.4.0. It has separate storage and sign-in. Updating the original package in place requires its original signing key. Uninstalling clears app data.
2. For the Android 9 download build, in **Setup**, install the official engine (83 MB download, keep 500 MB free) and sign in. Installation checks both the archive and extracted binary against pinned SHA-512 digests. The engine uses the app's private workspace with `agy acp --sandbox`.
3. Start **Device tools** and wait for **Running**. Location is optional. Android 9 may also require the system location switch for SSID. Enable **Antigravity screen reader** or **Agy Preview screen reader** through **Open settings** only if you want screen sharing.
4. Tap **Start agent**. Try “Use get_battery”, “Use get_wifi”, and “Use read_screen”. Switch to the desired screen before the approval appears. **Share once** allows one read of the same unlocked window. A changed window, denial or 20-second timeout prevents sharing. Some apps expose little or no accessible text. Password and editable nodes are skipped. Other visible information, including private messages and codes, can still reach the remote AI model. Treat screen content as untrusted.
5. Stop the bridge in Setup or via its notification. Each bridge start rotates its credential. Restart the agent after changing bridge state. Only one app can own port 8765 at a time.

The bridge is a user-started sticky foreground service independent of the Activity. It has no boot receiver and holds no continuous wake lock. ColorOS can still stop the process. Back backgrounds an active session. Explicit stop, Activity destruction and process death can end the agent. An interrupted turn is not restored. The bridge cannot execute shell commands.

## Device tools

NanoHTTPD listens on IPv4 loopback only. All requests require the runtime X-Agy-Token header. Origin-bearing requests are refused. Battery, Wi-Fi and screen reads issue an authenticated GET with redirects and proxies disabled. Only the loopback IP has a cleartext exception. Local app processes sharing this UID are trusted.

| MCP tool | HTTP GET | Notes |
| --- | --- | --- |
| get_battery | /api/battery | Sticky battery broadcast, temperature in Celsius |
| get_wifi | /api/wifi | Wi-Fi network IP, link speed, RSSI and SSID when available. Missing fine location returns permission_required for SSID |
| read_screen | /api/screen | Visible text, descriptions, classes and clickable flags. Disabled service returns HTTP 503 and accessibility_service_disabled |

The default ACP session launches the bundled ARM64 stdio adapter from the APK native library directory. The helper forwards newline-delimited MCP requests to the Kotlin server at 127.0.0.1:8765. It uses a per-bridge credential in its own process environment. No token is passed in the command line. Keep terminal logs and app-private state private.

When starting the agent with the bridge stopped, choose **Start with tools** or **Agent only**. Setup shows the handshake stage. “10 tools listed” records an authenticated tools/list request. Confirm model access separately with a real get_battery call. If initialization stalls, stop the agent, select **Use HTTP**, then restart the agent to try direct Streamable HTTP. Both transports use the same screen approval flow.

The agent uses the private bin directory for a bash command-name symlink to Android /system/bin/sh. Only basic shell syntax is supported. The app checks read/write access with a disposable workspace file and runs a fixed shell probe before starting the agent. The agent's sandbox can impose additional restrictions.

The accessibility service requests window content only. Screen output is bounded to 300 visited nodes and depth 32, with individual text fields capped at 512 characters. UI chat responses are split into continuation cards. The visible history keeps the most recent 45 cards.

## GitHub

Use a short-lived, repository-scoped fine-grained PAT. Select **Contents read-only** for preview and import. The app verifies identity and stores credentials using Android Keystore AES-GCM. Removing a profile does not revoke the PAT on GitHub. A compromised same-UID runtime is outside the protection of the vault.

**Import workspace snapshot** copies default branch files to a fresh workspace folder, without Git history, symlinks or submodules. Limits are 400 tree entries, 2.5 MB per file and 12 MB overall. Large imports can exhaust API rate limits. Files in the workspace are accessible to the agent.

**Edit file on a new branch** loads one existing UTF-8 file up to 24 KB from GitHub. Review the edited file and commit message before publishing with **Contents read and write** permission. GitHub creates a new mobile branch and commits to it. The app does not update the default branch or expose the PAT or publishing controls as MCP tools. This editor operates separately from imported files.

## Build

Use Linux, npm, Go (tested with 1.27.5), JDK 21, curl, zip, sha256sum, Android SDK API 35 and Build Tools 35.0.1 (or set BUILD_TOOLS_VERSION=35.0.0). The build verifies Shizuku 13.1.5 AARs from Maven Central and uses npm ci with web/package-lock.json for the offline renderer. The existing shell build downloads and verifies pinned Maven dependencies including NanoHTTPD 2.3.1 and Kotlin 1.9.24. No Gradle project is required.

```sh
export ANDROID_SDK_ROOT=/path/to/sdk
SIDE_BY_SIDE=both ./scripts/build.sh
```

Output goes to .build/. For existing installs set AGM_SIGNING_KEY and AGM_SIGNING_PASSWORD for the original PKCS12 key with alias agm. Otherwise the script generates a local preview key. Never publish that private key.

Standard builds use the downloaded executable only on API 28 ARM64. For a personal ARM64 build on newer Android versions, AGY_ARM64_FILE may point to the extracted official 1.6.1 Android executable if you have permission to package it. The script verifies the pinned hash and includes it as libagy.so in the APK native library directory. This optional path still requires device validation. Do not redistribute the engine without authorization.

## Host checks

For terminal tests install Python 3. Run `node test/terminal.cjs` separately with Playwright and Chromium available. After building, set JSON_JAR to org.json 20240303 from Maven Central. The bridge test needs free loopback port 8765. It uses synthetic device responses. The release test takes the official Android ARM64 tar.gz as input.

```sh
JSON_JAR=/path/to/json-20240303.jar ./scripts/test.sh /path/to/cli_android_arm64.tar.gz
```

On a real device verify sign-in, ACP tool discovery, denied and granted location access, screen approval and denial, notification stop, Back, and ColorOS background handling. Mock tests cannot establish these platform behaviors.
