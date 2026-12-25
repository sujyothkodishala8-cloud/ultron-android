# ULTRON — Android app

Native Android (APK) build of the **ULTRON OS v7.0** AI command centre:
crimson/amber HUD, particle orb, Gemini AI chat (ready out of the box),
agenda, tasks, weather, quick links and fully customisable shortcuts.

- **Web version:** <https://sujyothkodishala8-cloud.github.io/ultron/>
- **Web source:** <https://github.com/sujyothkodishala8-cloud/ultron>
- **APK download:** see the [Releases](../../releases) page (`ultron-v1.0.apk`)

## What's inside

- `www/` — the dashboard itself (`index.html`, `app.js`, `styles.css`, `config.js`, `icon.svg`), copied straight from the ULTRON web repo.
- `android/` — Capacitor 9 / Android Gradle project (package `com.sujyoth.ultron`, minSdk 26, target 35).
- `scripts/sync-web.cjs` — copies `www/` into `android/app/src/main/assets/public` so Gradle always packages the latest dashboard.

The app is fully **offline-capable**: all files are bundled in the APK, so the HUD, orb, tasks, agenda and local commands work with no connection. Chat uses the built-in shared Gemini key in `config.js` when online; weather uses Open-Meteo when online. The key is public by design (it ships in the web app too) — swap in your own in **Settings → 02 AI Core** or `config.js`.

## Install on a phone

1. Download `ultron-v1.0.apk` from **Releases**.
2. On the phone, allow "Install unknown apps" for the browser/file manager.
3. Open the APK and install. First launch shows the same optional name/city setup as the web version (or **Skip for now**).

## Build it yourself

Requirements: JDK 21, Android SDK (platform 36, build-tools 36; the app targets SDK 35) and the `ANDROID_HOME` / `ANDROID_SDK_ROOT` environment variables. Gradle is fetched by the wrapper (or cached).

```powershell
# 1. refresh bundled web assets after editing www/
node scripts/sync-web.cjs

# 2. create a release keystore and android/signing.properties (see below)

# 3. build the signed release APK
cd android
.\gradlew.bat assembleRelease
# output: android/app/build/outputs/apk/release/app-release.apk
```

### Signing

Release signing reads `android/signing.properties` (git-ignored):

```properties
storeFile=C:/path/to/your-release.jks
storePassword=...
keyAlias=ultron
keyPassword=...
```

Create a keystore with:

```powershell
keytool -genkeypair -v -keystore ultron-release.jks -storetype PKCS12 -alias ultron `
  -keyalg RSA -keysize 3072 -validity 10000
```

Keep the keystore and its passwords safe — Android only accepts updates to the app signed with the same key.

## Permissions / network

- `INTERNET` — Gemini chat, weather, fonts, city search.
- `RECORD_AUDIO` is **not** requested by this build; the orb animation and text chat work without it.
- No analytics, ads or tracking.

## Privacy

- Settings, tasks, agenda and chat history are stored in the app's local WebView storage on the device.
- Prompts go directly to Google Gemini (or the provider chosen in Settings) from the phone.
- The built-in Gemini key in `config.js` is public (it is part of a static site/app). Rotate it at <https://aistudio.google.com/apikey> if it is ever abused.
