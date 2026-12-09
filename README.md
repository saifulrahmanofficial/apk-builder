# 🛠️ APK Builder

A native Android app that turns **HTML + CSS + JavaScript** into an installable
Android app — right on the phone, with **no internet and no compile step**.

Paste your code, preview it live, tap **Build APK**, and get a real signed APK
saved to `Downloads/APKBuilder/`, ready to install or share.

## How it works (template → inject → sign)

The project has two Gradle modules:

| Module | What it is |
|---|---|
| `:shell` | A minimal native WebView app. It loads `assets/www/index.html`, reads `assets/config.json` (app name, fullscreen), and supports JavaScript, DOM storage, file uploads and downloads. |
| `:app` | The **APK Builder** itself. Native Kotlin UI: project list, a 3-tab code editor (HTML / CSS / JS), live preview, and the build engine. |

At build time, GitHub Actions first builds `:shell`, copies that APK into the
builder as `app/src/main/assets/template.apk`, then builds `:app`.

On the phone, building an app means:

1. Copy the template APK out of the builder's assets.
2. Rewrite the zip: replace `assets/www/index.html` with your combined
   document and `assets/config.json` with your settings; drop the old
   signature; keep `resources.arsc` stored and 4-byte aligned.
3. Sign the result on-device with the [apksig](https://developer.android.com/tools/apksig)
   library and the builder key bundled in the app's assets.
4. Save `<AppName>.apk` to `Downloads/APKBuilder/` and offer Install / Share.

## Honest V1 limits

- Every generated app keeps the **shell's package name**
  (`com.apkbuilder.shell`) and the shell's icon. That means only **one**
  generated app can be installed on a phone at a time — installing a second
  one replaces the first. Per-app package names need manifest patching and
  are planned for a later version.
- All generated apps share **one signing key** (bundled in the builder,
  password documented in `ApkBuilder.kt`). Fine for personal/sideloaded apps;
  not suitable for Play Store publishing.
- Generated apps are **WebView apps**: perfect for HTML/CSS/JS apps, but they
  cannot use native-only features (Bluetooth, background services, etc.).
- The generated app's launcher label is the shell's label; the name you choose
  is shown as the in-app title (from `config.json`).

## Build it yourself

- Push to `main` (or run the workflow manually) — GitHub Actions builds
  everything and attaches the builder APK to the **v1.0 Release**.
- Locally: `./gradlew :shell:assembleDebug`, copy the APK to
  `app/src/main/assets/template.apk`, then `./gradlew :app:assembleDebug`.

## Requirements

- Android 7.0 (API 24) or newer.
- To install generated apps, allow "install unknown apps" for APK Builder
  when Android asks.
