# BIJOY GLORY PRO Android App

This repository keeps the existing BIJOY GLORY PRO Python website/backend and adds an Android WebView app project under `android-app/`.

## Build APK with GitHub Actions
1. Push the complete repository to GitHub.
2. Open the repository's **Actions** tab.
3. Run **Build BIJOY GLORY PRO APK** (or push a commit).
4. Open the completed workflow run and download the `BIJOY-GLORY-PRO-debug-apk` artifact.

The app opens `https://bijoy-glory-v3.up.railway.app/dashboard`. Website changes appear in the app when the hosted site changes. Publishing a new native APK still requires building and distributing a new APK.

## Android project
Open the `android-app` folder in Android Studio, or build it with Gradle 8.9+ and JDK 17:
`gradle assembleDebug`

The supplied BIJOY GLORY PRO image is installed as the Android launcher icon and copied to `assets/logo.png` for the website header.
