# Antigravity Mobile 0.8.4

Independent ARM64 Android client for the official Antigravity CLI 1.6.1.

## ARM64 packages

**Android 9 ARM64 only** · [Agy Preview APK](builds/Agy-0.8.4-Android9-preview.apk?raw=true) · [Standard APK](builds/Agy-0.8.4-Android9.apk?raw=true) · [Checksums](builds/SHA256SUMS)

These 0.8.4 APKs exclude the CLI engine. On Android 9 open **Setup → Install official engine** if needed, including after switching from a bundled build. The download is about 83 MB. Keep 500 MB free.

**Android 10 and newer** require a packaged build for the local agent. Do not update with the Android 9 APKs above. See the ARM64 instructions below to build with an authorized local engine.

Update the same variant you installed previously. For 0.4.0 use Preview alongside the original installation because the signing certificate changed.

## Set up access

On first launch after updating, **Set up access** shows which optional Android permissions are already active. Enable the ones you want, then tap **Done**. Reopen the checklist from **Setup → Local agent**. Android keeps grants until revoked or reset. Screen sharing can expose private text to the model. Use it only for windows you intend to share.

**Review in chat** replaces Quiet mode. Pending ACP requests wait for **Review** in Agent, the floating panel or the Live bar. Open the request to inspect it and allow once or deny. Turn the switch off to show ACP reviews immediately. Android permissions and agent approvals are separate. Android grants never automatically approve arbitrary agent requests. UI actions still have a separate local check. Use Cancel to end a waiting turn. **Connect device tools** and **Review in chat** are saved between launches.

With an agent connected, type `battery`, `Wi-Fi`, `network`, `audio`, `display` or `time` in Chat. These direct queries run on the phone without calling the model, even if device tools are disconnected. Wi-Fi omits the network name when unavailable. WhatsApp drafts, YouTube search and explicit screen attachments remain available. Once or Live attaches the initial snapshot when you share it.

## YouTube uploads

Try `latest videos @handle` with the real handle, or use a public channel ID beginning with UC. Agy requests the public channel page and uploads feed from YouTube. It can list up to 15 recent public entries, including Shorts if present. If YouTube blocks access or the handle cannot be resolved, the app reports that the feed is unavailable. The feed is not a complete archive.

A follow-up like `go to his channel and list all latest videos` uses the last explicit channel handle or ID in this session. A search for a name alone does not identify a channel. Without a handle, Agy asks for one. Text chat has no automatic view of the app behind the bubble.

## Direct search in 0.8.4

Type a command in the bubble or Agent tab with the agent connected. Matching commands run locally by default. They do not need a screen snapshot or an ACP tool approval. The bubble collapses so you can see the target app. Other requests may still go to the model.

| Command | What opens |
| --- | --- |
| `yt pe senpai spider search kar` | YouTube results for senpai spider |
| `open youtube and search guitar lessons` | YouTube results for guitar lessons |
| `WhatsApp search Shubham` | A saved contact’s chat |
| `msg hi to shubham on WhatsApp` | A draft for the saved contact Shubham |
| `open whatsapp and msg shubham hi` | A WhatsApp draft saying hi |
| `WhatsApp Shubham Roy: hi there` | A draft for a multi-word contact name |
| `wa +12025550123 hello` | A draft by international number without contact lookup |

For names, grant optional **Setup → Device tools → WhatsApp contact search → Allow** once. Android controls how long permission lasts. Remove it in Android app settings. Matching looks up saved numbers on the device, outside the agent. No contact list is sent to the model or exposed through MCP. Use an international number if your SIM region cannot be determined. If several numbers match, select the right one. Review the chat and tap Send in WhatsApp. This searches saved phone contacts, not message history or WhatsApp groups.

The agent can also request **search_youtube** with a query. It opens results in YouTube or a browser and does not select or play a video. A repeated identical app launch or YouTube search review stops the current turn. Identical screen reads, clicks, text entries and swipes have a limit of three ACP reviews for each action in a turn. Live sharing and UI review rules still apply.

## Shortcuts in 0.8.4

- **Setup → Phone details** shows local battery temperature, network validation, ringer mode, media volume, power saver, display, RAM and storage. The compact readings refresh when you return to Setup. A plus beside battery means connected to power or full. A question mark beside a network means Android has not verified internet access.
- **Setup → Open app** searches launcher entries by name or package, including when the agent is offline. This picker keeps the list on the phone.
- **Agent → +** opens shortcuts for apps, phone details, the bubble, diagnostics and draft prompts. The microphone opens the system recognizer to dictate into the composer. Speech may reach the recognizer provider. Review the text before sending.
- **Files → Ask Agy** adds the selection or, with no selection, the file text to the draft. Choose a smaller selection if it exceeds the composer limit. Check for private content before you tap Send.
- **Agent → + → Draft a calendar event** prepares a prompt. Add the title, date, time and duration, then send. The agent can check the phone time and open an event in the calendar app. Check the calendar and tap Save yourself. No calendar read or write permission is needed.
- Start a fresh agent session with the bridge running after updating. Check for **17 tools listed**. On the phone, test “Use get_network and get_audio to report my connection and ringer mode” and check the result against **Phone details**.

## Floating assistant

1. Start the ACP agent in **Setup**. Select **Floating assistant → Show bubble** and grant Android's **Display over other apps** permission to this variant. Return to Agy. If Android still shows the permission list, select Agy and check the toggle.
2. Switch to the app you want to use. Drag the floating button to either edge to dock it. Tap to chat or hold for shortcuts. The sparkle indicates ready, the terminal icon means working, and the chat icon means a reply is waiting. Use the header buttons to expand, minimize or dismiss. Dismiss clears the bubble transcript. The Agent tab keeps its own conversation.
3. **Mic** opens the system recognizer for a draft. It may send speech to its provider. Review before sending.
4. Choose a mode before sending. Leave the target app visible while the bubble collapses. Screen sharing requires Android Accessibility. Private messages, codes and other visible text can reach the model. Screenshots may include the bubble conversation.

| Mode | What happens |
| --- | --- |
| Chat | Send your message without attaching screen content. |
| Once | **Share once** attaches visible text from the foreground window. No running bridge is required. |
| Live | Start the agent with device tools. **Share live** attaches the initial text and allows authenticated MCP read_screen calls in that same window without repeating the app's screen approval. The amber countdown shows how much time remains. |

Live lasts one reply or 60 seconds, whichever comes first. Tap **Stop** to revoke further reads while the agent finishes. Sharing also ends on a window change, device lock, bridge shutdown or bubble dismissal. A dialog or new activity can change the window even inside one app. The app does not continuously record the screen. ACP can still show its own tool review. Direct HTTP screen requests, reads outside Live and UI actions keep their review flow. The overlay does not run at boot.

### On-device test

Use a non-sensitive note. Choose **Live**, ask “Call read_screen twice and compare the visible text”, then tap **Share live**. Confirm the timer is visible and the bubble returns when the reply ends. Repeat and tap Stop, change apps, or lock the phone. Check that a new read requires review. Test voice drafts, unread state, dragging and keyboard input in both orientations.

## Android tools and controls

- **Agent** offers the model list advertised by the current ACP session, plus copy buttons. When no list is available use the CLI's separate /model picker.
- **Files** opens one user-selected UTF-8 file up to 500 KiB and saves a new copy via Android's file picker. Opening a document does not send it to the model.
- **Setup → Screen capture** asks for a destination, then Android screen-sharing consent for each still PNG or silent 30-second MP4. Use the notification to stop early. Protected content may be blank. No captures are sent to MCP. Android may leave an empty file after cancellation.
- **Setup → Shizuku** runs a local, fixed display size and density check through a non-daemon UserService in ADB mode. Start Shizuku separately, approve permission, then tap Check again. No arbitrary ADB execution, log collection or system modification is exposed.
- The Agent, Agy CLI and Shell have independent process and input state. Stop in Terminal ends only the displayed terminal. Stop agent in Setup leaves both terminals running. The process notification stops all three. Avoid concurrent edits of the same files. Ownership remains with the Activity.

### Approved interactions

Type **WhatsApp kholo**, **Open Gmail** or **Open** followed by an exact launcher label in the Agent tab or bubble. Matching launches run locally without sharing the screen or requiring accessibility. Unmatched commands go to the model. The open_app tool also accepts an Android package or launcher label. Android may block a background launch. A launch request alone does not confirm what is visible.

With the bridge running, ask the agent to use compose_message with channel whatsapp, whatsapp_business or email, a recipient and a body. Use an international phone number or an email address. This opens a draft. Check the recipient and tap Send in the destination app. The tool does not resolve address book names. On some Android builds the email client may ignore the body.

Accessibility actions include click_node by unique exact label or its clickable parent, type_text in an empty focused field, swipe through available scroll actions, go_back and go_home. Targets include WhatsApp, WhatsApp Business, Gmail, YouTube, Keep, Google or Android Calculator, ColorOS Calculator, Oppo Calculator and ColorOS Notes. UI actions and MCP screen reads outside a live share require review. ACP may request its own permission. An active bubble can show that review over the current app. Check the screen before approving. Some sensitive labels and password fields block actions. These checks cannot identify every sensitive screen.

For a smoke test, start the bridge and agent and ask for get_device_info. Open Google Calculator using open_app with com.google.android.calculator if installed. Try click_node for a digit. First deny and check that nothing happens, then try once with approval. Device tests are required for each manufacturer's UI.

## Interactive terminal

1. Sign in from Setup. You can leave the agent connected while opening the CLI or shell.
2. Open **Terminal**. If sign-in logs are visible, tap **Console**. Tap **Agy CLI** to start the actual interactive `agy --sandbox` process. It uses the same private HOME, sign-in state and working directory as ACP. It starts a separate conversation. Device tools registered by ACP are specific to that mode.
3. Tap the terminal to type. The **/model** and **/help** shortcuts insert text. Press **Enter** to submit, use arrows and Tab to navigate, then Enter to confirm or Esc to dismiss. Available models and commands depend on your account and CLI version. Swipe the shortcut strip sideways for font sizing and control keys.
4. **Shell** opens Android's interactive `/system/bin/sh` with a controlling PTY. Run `tty`, `stty size`, or `agy --help`. This shell runs under the app UID and can modify app files. Only enter trusted commands. There is no Termux package manager or bundled GNU userland.
5. **Stop** ends the active process. Switching tabs keeps it open while the Activity survives. Terminal output is held in memory. **Logs** displays sign-in and ACP diagnostics separately.

The PTY relay is bundled for ARM64. It forwards keystrokes, window-size changes, and terminal output to a local xterm.js view. A working Android System WebView is required. The renderer has no web browsing or direct command-launch interface. The terminal uses only tools actually available to this app on Android.

## Build 0.8.4 for ARM64

For a personal build with an authorized copy of the official Android ARM64 executable, follow the SDK and signing instructions below and run

```sh
AGY_ARM64_FILE=/path/to/antigravity SIDE_BY_SIDE=both ./scripts/build.sh
```

Select the packaged APK matching your installed app. Updating in place requires its original signing key.

## Android 17 ARM64

For 0.8.4 on Android 10 and later, use the packaged build for your existing package and signing key. The Android installer extracts the verified engine in the native library directory. Open Setup → Sign in → Start agent. The download button is only available in unbundled Android 9 builds. Allow at least 500 MB of free space. Real Android 17 sign-in and agent launch still require on-device verification.

## Run on the phone

1. Use **Agy Preview** (package `com.rkjstudio.antigravitymobile.preview`) for a separate install if you already have 0.4.0. It has separate storage and sign-in. Updating the original package in place requires its original signing key. Uninstalling clears app data.
2. For the Android 9 download build, in **Setup**, install the official engine (83 MB download, keep 500 MB free) and sign in. Installation checks both the archive and extracted binary against pinned SHA-512 digests. The engine uses the app's private workspace with `agy acp --sandbox`.
3. Start **Device tools** and wait for **Running**. Location is optional. Android 9 may also require the system location switch for SSID. Enable **Antigravity screen reader** or **Agy Preview screen reader** through **Open settings** only if you want screen sharing.
4. Tap **Start agent**. Try “Call the get_battery and get_wifi tools”, then “Use read_screen”. Switch to the desired screen before the approval appears. **Share once** allows one read of the same unlocked window. A changed window, denial or 20-second timeout prevents sharing. Some apps expose little or no accessible text. Password and editable nodes are skipped. Other visible information, including private messages and codes, can still reach the remote AI model. Treat screen content as untrusted.
5. Stop the bridge in Setup or via its notification. Each bridge start rotates its credential. Restart the agent after changing bridge state. Only one app can own port 8765 at a time.

The bridge is a user-started sticky foreground service independent of the Activity. It has no boot receiver and holds no continuous wake lock. ColorOS can still stop the process. Back backgrounds an active session. Explicit stop, Activity destruction and process death can end the agent. An interrupted turn is not restored. The bridge cannot execute shell commands.

## Device tools

NanoHTTPD listens on IPv4 loopback only. All requests require the runtime X-Agy-Token header. Origin-bearing requests are refused. Battery, Wi-Fi and screen reads issue an authenticated GET with redirects and proxies disabled. Only the loopback IP has a cleartext exception. Local app processes sharing this UID are trusted.

| MCP tool | HTTP GET | Notes |
| --- | --- | --- |
| get_network | /api/network | Active network transport, internet validation, metering and sign-in portal |
| get_audio | /api/audio | Ringer mode, media level, maximum and playback indicator |
| get_display | /api/display | App area in pixels, density, font scale and battery saver |
| get_time | /api/time | Device wall clock with offset, time zone, day and seconds since boot |
| get_battery | /api/battery | Sticky battery broadcast, temperature in Celsius |
| get_wifi | /api/wifi | Wi-Fi network IP, link speed, RSSI and SSID when available. Missing fine location returns permission_required for SSID |
| read_screen | /api/screen | Visible text, descriptions, classes and clickable flags. Disabled service returns HTTP 503 and accessibility_service_disabled |

The MCP-only draft_event tool takes title, start and end. Both times must include an ISO 8601 offset. The end must follow the start by at most 31 days. A successful intent request does not confirm that an event was saved.

The default ACP session launches the bundled ARM64 stdio adapter from the APK native library directory. The helper forwards newline-delimited MCP requests to the Kotlin server at 127.0.0.1:8765. It uses a per-bridge credential in its own process environment. No token is passed in the command line. Keep terminal logs and app-private state private.

Enable **Connect device tools** before starting to connect the bridge automatically. Setup shows the handshake stage. “17 tools listed” records an authenticated tools/list request. Confirm model access separately with a real get_battery call. If initialization stalls, stop the agent, select **Use HTTP**, then restart the agent to try direct Streamable HTTP. Both transports use the same screen approval flow.

The agent uses the private bin directory for a bash command-name symlink to Android /system/bin/sh. Only basic shell syntax is supported. The app checks read/write access with a disposable workspace file and runs a fixed shell probe before starting the agent. The agent's sandbox can impose additional restrictions.

The accessibility service requests window content only. Screen output is bounded to 300 visited nodes and depth 32, with individual text fields capped at 512 characters. UI chat responses are split into continuation cards. The visible history keeps the most recent 60 rows.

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
