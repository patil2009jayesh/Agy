# Antigravity Mobile — Standalone Android 9 preview

A single sideload APK with its own native UI, private workspace, manual Android shell console and an on-device [Antigravity ACP](https://antigravity.google/docs/cli/acp/) client. No UserLAnd, Termux, SSH, Python daemon or localhost WebSocket. This independent preview is not a Google product.

**[Download the signed v0.4.0 APK](https://github.com/patil2009jayesh/Agy/raw/refs/heads/main/builds/Antigravity-Mobile-Standalone-0.4.0.apk)** · [SHA-256](builds/SHA256SUMS)

## First run
1. Install the APK on **64-bit Android 9 (API 28)**. The engine buttons stay disabled on other Android versions/ABIs in this preview. That's intentional: this path executes a verified native file from app-private storage using Android 9 behavior, not a workaround for newer Android code-execution restrictions.
2. Tap **Install official engine**. The app downloads Google's own Android ARM64 package directly over HTTPS, verifies the pinned release SHA-512, extracts only the expected binary, then verifies the binary again. The download is about 83 MB; it expands to 268 MiB. Keep at least 500 MB free. The official engine is not bundled or redistributed in the APK or ZIP.
3. Tap **Sign in**, follow the official Google flow, and use the browser-link button only if it appears. The app never asks for your Google password or extracts Google tokens.
4. Tap **Start agent**. This launches `agy acp --sandbox` inside the app's ordinary Android UID, with the working directory and HOME private to this APK. If the Android build cannot start its own terminal sandbox, the app does not retry with sandboxing disabled. **Terminal → Open Android shell** is a manual command console using Android's /system/bin/sh, not a Debian distro or PTY. The agent has no API to control that console or the wider phone.

The foreground notification is active while the official engine runs and can stop the session. ColorOS may still suspend/kill the app under memory pressure; this preview does not restart on boot or override OEM restrictions. Antigravity sign-in and model use require internet. No ADB, accessibility, notifications access, private data APIs or permission-granting features.

## Verification
- APK built with Android SDK 35 / JDK 21, minSdk 28, signed and checked with apksigner.
- Downloaded official Android ARM64 package 1.6.1 separately. Ran the same Java archive verification and extraction path against it, verified the extracted digest, rejected an incorrect digest and inspected the AArch64 Android PIE. The binary's build note indicates Android API 24 and its interpreter is /system/bin/linker64; that is not a test on an Oppo K1.
- The JSON-RPC design reuses the previously exercised official ACP handshake. The actual Android executable, browser login callback, sandbox availability and ColorOS foreground behavior still need an Oppo K1 run.

## Build
Set `ANDROID_SDK_ROOT` with API 35 and Build Tools 35.0.1 and run `./scripts/build.sh` using JDK 21. Supply your own PKCS12 with alias `agm` through `AGM_SIGNING_KEY` / `AGM_SIGNING_PASSWORD` for reproducible updates. Keys, auth data and Google binaries are not included.

## GitHub accounts (0.4.0)

Open **GitHub → Add GitHub account** and enter the account’s GitHub username and a
[fine-grained PAT](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/managing-your-personal-access-tokens).
Limit it to the repositories you intend to read and grant **Contents: Read-only**.
The app verifies the username with GitHub before saving. Select any saved profile
and enter `owner/repository` plus an optional path on the default branch. Preview
lists a directory or shows a UTF-8 text file under 24 KB. Add that context to the
Agent composer only after reviewing it. Sending from the composer shares the
selected repository text with Antigravity; unselected repo data is not sent.
This build does not clone, push, or give the model an autonomous GitHub tool.

Credentials are encrypted at rest with Android Keystore AES-GCM, excluded from
Android backup, hidden in the entry dialog, and used only on fixed HTTPS GitHub
API reads. The app never supplies the saved token to ACP, child process
arguments, or environment variables. This is not an isolation boundary against
compromised code running under the same Android app UID or a compromised phone;
use narrowly scoped, expiring credentials and trusted CLI releases. Removing an
account deletes its local entry but does not revoke its PAT on GitHub.
