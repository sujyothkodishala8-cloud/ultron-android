<div align="center">

  [<img src="www/icon.svg" width="128" height="128" alt="ULTRON icon">][web-link]

  <h3>ULTRON for Android</h3>

  The crimson <strong>ULTRON OS v7.0</strong> AI command centre — particle orb, Gemini chat, agenda, tasks and weather — packaged as a native Android app.
  <br>
  <strong>[Download the latest APK][download-link]</strong>
  <br>
  <br>
  [Open the web app][web-link]
  &nbsp;·&nbsp;
  [Report a bug][issue-link]
  &nbsp;·&nbsp;
  [Releases][releases-link]

  [![Latest release][release-badge]][releases-link]
  [![Android 8.0+][android-badge]][download-link]
  <br>
  [![Built with Capacitor][capacitor-badge]][capacitor-link]
  [![Runs offline][offline-badge]][features-link]
  [![No trackers][privacy-badge]][privacy-link]

</div>

## Overview

**ULTRON for Android** is the native Android build of the [ULTRON OS v7.0 dashboard][web-link]. It wraps the complete web dashboard in a [Capacitor][capacitor-link] shell, so the crimson HUD, particle orb, tasks, agenda, weather and AI chat are bundled inside the APK and launch instantly — no browser tab required.

The app is fully **offline-capable**: the interface, tasks, agenda and local commands work without a connection. Chat uses Google Gemini with the built-in shared key from `config.js` when online, and weather comes from Open-Meteo. Your data stays on the phone.

## Features

- **ULTRON HUD** — crimson/amber command centre with a glowing particle orb, segmented arc bands, tick rings and scanner sweep, laid out for phone screens (with safe-area padding for notches and gesture bars).
- **AI chat** — ask anything in the command console; replies come from Google Gemini out of the box, or switch to your own key, an OpenAI-compatible endpoint or offline mode in Settings.
- **First-run setup** — optional name and city prompt on first launch; everything stays generic until you fill it in.
- **Voice communication** — tap the orb to talk: speech is recognised with Android's own speech recogniser (with live partial text) and replies are spoken aloud through Android Text-To-Speech. The microphone is only used while you are talking.
- **Native notifications** — agenda reminders, focus-timer completion, low-battery alerts and test alerts arrive in the Android notification shade; tapping one opens the app. Clear them from the Notifications panel and they clear from the shade too.
- **Daily planning** — priority queue with a 7-day completion sparkline, agenda blocks with Up Next countdown, and a focus timer with a chime.
- **Live weather** — Open-Meteo briefing and top-bar pill, refreshed automatically.
- **Quick links & launcher** — customizable shortcuts and website tiles, editable from Settings → Shortcuts & add-ons.
- **Local-first by design** — settings, tasks, agenda and chat history live only in the app's local WebView storage.

## Download and install

1. Download **[`ultron-v1.2.apk`][download-link]** (or pick any version from [Releases][releases-link]).
2. On your phone, allow **Install unknown apps** for the browser or file manager you are using.
3. Open the downloaded APK and tap **Install**.
4. On first launch, enter your name and city (or tap **Skip for now**).
5. The first time you tap the orb (or the mic), Android asks for **Microphone** access — allow it to talk. On Android 13+, tap **Enable desktop alerts** in the Notifications panel and allow notifications to get system alerts.

The APK is signed for release with the ULTRON key, so v1.2 installs straight over earlier versions and keeps your saved data.

| Version | APK | Notes |
| --- | --- | --- |
| v1.2 | [ultron-v1.2.apk][download-link] | Native voice input and spoken replies, system notifications; `versionCode` 3 |
| v1.1 | [ultron-v1.1.apk](https://github.com/sujyothkodishala8-cloud/ultron-android/releases/download/v1.1/ultron-v1.1.apk) | Bundles mobile safe-area fixes; `versionCode` 2 |
| v1.0 | [Releases][releases-link] | First public build |

## Build it yourself

### Requirements

- JDK 21 (required by the Android Gradle Plugin).
- Android SDK with **platform 36** and **build-tools 36** installed, and `ANDROID_HOME` / `ANDROID_SDK_ROOT` set (or `android/local.properties` pointing to the SDK).
- Node.js and npm (only for `scripts/sync-web.cjs`).
- Gradle is fetched automatically by the wrapper.

### Sync and build

```powershell
# 1. copy www/ into the Android assets (run after editing anything in www/)
node scripts/sync-web.cjs

# 2. build the signed release APK
cd android
.\gradlew.bat assembleRelease
```

The APK is written to `android/app/build/outputs/apk/release/app-release.apk`. Copy it to `dist/` with a versioned name such as `ultron-v1.2.apk` before attaching it to a GitHub Release.

To bump the app version, edit `versionCode` and `versionName` in `android/app/build.gradle` first.

### Signing

Release signing reads `android/signing.properties` (git-ignored, never commit it):

```properties
storeFile=C:/Users/<you>/.android-keys/ultron-release.jks
storePassword=...
keyAlias=ultron
keyPassword=...
```

Create a keystore with:

```powershell
keytool -genkeypair -v -keystore ultron-release.jks -storetype PKCS12 -alias ultron `
  -keyalg RSA -keysize 3072 -validity 10000
```

Keep the keystore and its passwords safe and backed up — Android only accepts updates signed with the same key. Verify a build with `apksigner verify --print-certs <apk>`.

## Project structure

| Path | Purpose |
| --- | --- |
| `www/` | The dashboard itself: `index.html`, `app.js`, `styles.css`, `config.js`, `icon.svg` (mirrors the [ULTRON web repo][web-repo-link]) |
| `android/` | Capacitor 9 / Android Gradle project (`com.sujyoth.ultron`, minSdk 26, compileSdk 36) |
| `android/app/src/main/java/com/sujyoth/ultron/MainActivity.java` | Native shell: background color, WebView settings, edge-to-edge opt-out, bridge registration |
| `android/app/src/main/java/com/sujyoth/ultron/NativeVoice.java` | `AndroidVoice` bridge: `SpeechRecognizer` voice input + `TextToSpeech` replies, microphone runtime permission |
| `android/app/src/main/java/com/sujyoth/ultron/NativeNotify.java` | `AndroidNotify` bridge: notification channel, system alerts, Android 13+ notification permission |
| `android/app/src/main/res/` | Launcher icon, adaptive icon, splash screens, theme |
| `scripts/sync-web.cjs` | Copies `www/` into `android/app/src/main/assets/public` |
| `dist/` | Built APKs (git-ignored; attached to GitHub Releases) |
| `capacitor.config.json`, `package.json` | Capacitor app ID, name and npm scripts |

## Permissions and network

- `INTERNET` — Gemini chat, Open-Meteo weather, Google Fonts and city search.
- `RECORD_AUDIO` — requested the first time you start voice input; used only while the microphone is listening. Typing in the console is always available and never needs it.
- `POST_NOTIFICATIONS` — requested on Android 13+ when you enable desktop alerts; powers agenda, focus-timer and battery notifications. In-app notifications work without it.
- `queries` — lets the app discover the device's speech-recognition service and Text-To-Speech engines on Android 11+.
- Voice output uses the Text-To-Speech engine installed on your phone. Speech recognition is provided by the device's recognition service (for example Google's); if none is installed the app says so and text chat keeps working.
- No analytics, ads, trackers or crash reporting.

## Privacy and data

- Settings, tasks, agenda, stats and chat history are stored in the app's local WebView storage on the device. Uninstalling the app or clearing its data removes them.
- Chat prompts are sent directly from the phone to Google Gemini (or whichever provider you choose in Settings). Weather requests go to Open-Meteo.
- The built-in Gemini key in `config.js` is shared and public by design (it ships in the web app too). For personal use, replace it in **Settings → 02 AI Core**, or rotate it at [Google AI Studio][aistudio-link].

## Related projects

- [ULTRON web app][web-link] — the installable web dashboard and source.
- [ULTRON web repo][web-repo-link] — HTML, CSS and JavaScript source.
- [J.A.R.V.I.S for Android][jarvis-android-link] — the cyan sibling app.

[web-link]:              https://sujyothkodishala8-cloud.github.io/ultron/
[web-repo-link]:         https://github.com/sujyothkodishala8-cloud/ultron
[releases-link]:         https://github.com/sujyothkodishala8-cloud/ultron-android/releases
[download-link]:         https://github.com/sujyothkodishala8-cloud/ultron-android/releases/download/v1.2/ultron-v1.2.apk
[issue-link]:            https://github.com/sujyothkodishala8-cloud/ultron-android/issues
[jarvis-android-link]:   https://github.com/sujyothkodishala8-cloud/jarvis-android
[capacitor-link]:        https://capacitorjs.com/
[aistudio-link]:         https://aistudio.google.com/apikey
[features-link]:         #features
[privacy-link]:          #privacy-and-data
[release-badge]:         https://img.shields.io/badge/release-v1.2-dc2626
[android-badge]:         https://img.shields.io/badge/Android-8.0%2B-3ddc84?logo=android&logoColor=white
[capacitor-badge]:       https://img.shields.io/badge/Capacitor-9-119dff?logo=capacitor&logoColor=white
[offline-badge]:         https://img.shields.io/badge/offline-ready-b91c1c
[privacy-badge]:         https://img.shields.io/badge/trackers-none-7f1d1d
