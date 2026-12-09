# BIJOY GLORY PRO — Native Android APK project

This is a native Kotlin + Jetpack Compose Android app (not a WebView wrapper).

## Improvements in this package
- Official supplied BIJOY GLORY PRO artwork is used as the in-app logo and Android launcher icon.\n- Screen content uses a vertical scroll container.
- Status/navigation bar and keyboard insets are handled so lower controls remain reachable.
- Login, registration, account/credit display and logout use the existing backend API.
- Manual app update check downloads an APK over HTTPS, verifies its SHA-256, then opens Android's package installer.
- GitHub Actions can build a debug APK on demand and signed release APKs from version tags.

The app intentionally does not include automated game/glory manipulation features.

## Important: set the correct update URL
The release workflow compiles the app with the raw GitHub URL for `update-manifest.json` in this repository. The Gradle default contains `OWNER/REPOSITORY` only as a placeholder for local builds. Use the supplied GitHub Actions release workflow for published releases.

## Upload from Android phone
1. Create a GitHub repository.
2. Extract this ZIP.
3. Upload the **contents** of this ZIP to the repository root, preserving both:
   - `BIJOY_GLORY_PRO_NATIVE/`
   - `.github/workflows/android.yml`
4. Make sure GitHub Actions is enabled in the repository.

For a first test APK:
1. Open the repository's **Actions** tab.
2. Select **BIJOY GLORY PRO Android APK**.
3. Tap **Run workflow**, then confirm.
4. When complete, open the run and download artifact `BIJOY-GLORY-PRO-debug-APK`.

Debug APK is for testing. It is not suitable as the long-term update channel for public users.

## Set up permanent signed updates (one-time)
Android only accepts an in-place update when every release uses the same signing certificate. Create one private keystore and keep it safe. Never commit it to GitHub and never share it.

Create a keystore on a trusted computer or Termux environment with Java keytool:
```bash
keytool -genkeypair -v -keystore bijoy-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias bijoy
base64 -w 0 bijoy-release.jks
```
Copy the base64 output, then add these GitHub repository Actions secrets:
- `ANDROID_KEYSTORE_BASE64` = base64 text from the keystore
- `ANDROID_KEY_ALIAS` = `bijoy` (or the alias you chose)
- `ANDROID_KEYSTORE_PASSWORD` = keystore password
- `ANDROID_KEY_PASSWORD` = key password

Keep a secure offline backup of the `.jks` file and passwords. If the key is lost, future APKs cannot update existing installations; users may need to uninstall and reinstall, losing local app data.

## Publish an update
1. Increase `versionCode` in `app/build.gradle.kts` (must always increase).
2. Update `versionName` to the next version.
3. Commit and push.
4. Create and push a tag matching the version, e.g. `v1.0.1`:
```bash
git tag v1.0.1
git push origin v1.0.1
```
5. GitHub Actions builds and signs the APK, publishes a GitHub Release, and updates `update-manifest.json`.
6. Users open the app and tap **CHECK FOR APP UPDATE**, then **INSTALL UPDATE**. Android may ask them to allow installs from this app. They must approve the Android prompt; silent installation is not supported.

The workflow reads `versionCode` directly from `app/build.gradle.kts` and writes that same value into the update manifest. Always increase `versionCode` for every release; Android ignores update packages whose version code is not newer.

## Backend and capacity notes
`API_BASE_URL` currently points to `https://bijoy-glory-pro-all.up.railway.app`. Verify this is the correct live API host before distributing the app.

The supplied backend's JSON-file storage and in-process sessions are not a validated 50–100 concurrent-user architecture. PostgreSQL, shared Redis sessions/rate limits, queue-based background work, and load testing are still needed before making a capacity promise.

## Build facts
This package is source code and CI configuration, not a prebuilt APK. GitHub Actions must run successfully before an APK artifact or release exists. The UI and update flow have not been device-tested in this environment.
