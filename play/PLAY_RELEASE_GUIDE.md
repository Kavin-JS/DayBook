# Releasing to Google Play: step by step

Do these in order. Steps marked (you) need your accounts; I cannot do them for you.

## 1. Decide the name and package (before anything is uploaded)

The package name becomes permanent the first time you upload, even to a test track.

    python3 tools/rename_package.py com.yourname.appname

Use lowercase letters and digits only. `com.example`, `com.android` and `com.google` are rejected by Play.
Then in Android Studio: File, Sync Project with Gradle Files, then Build, Clean Project.
Also change `app_name` in `app/src/main/res/values/strings.xml`.

## 2. Create your upload key (you, once)

In a terminal inside the project folder:

    keytool -genkeypair -v -keystore upload-keystore.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload

Create a file named `keystore.properties` next to `build.gradle.kts` (never share or commit it):

    storeFile=upload-keystore.jks
    storePassword=YOUR_STORE_PASSWORD
    keyAlias=upload
    keyPassword=YOUR_KEY_PASSWORD

Back up `upload-keystore.jks` and both passwords somewhere safe (not only on this laptop).
When you create the app in Play Console, keep "Play App Signing" on. If you ever lose the upload key, Google can reset it; without Play App Signing you could never update the app again.

## 3. Test the release build on your phone before uploading

Release builds are shrunk (R8), which can break things a debug build does not show.

1. Build, Select Build Variant, choose `release` for the app module.
2. Run it on your phone. Try: import a CSV, PDF and Word file, backup and restore, export to Excel, turn on auto-capture, app lock, switch theme and icon.
3. If anything crashes, the app shows a crash report at the next launch. Send me that text.

## 4. Build the bundle

Build, Generate Signed App Bundle or APK, choose Android App Bundle, pick your keystore, choose `release`.
Or in a terminal: `./gradlew bundleRelease`. The file is `app/build/outputs/bundle/release/app-release.aab`.
Raise `versionCode` in `app/build.gradle.kts` by 1 for every new upload.

## 5. Play Console (you)

1. Create the developer account (one-time fee, ID verification).
2. Create app: name, default language English, App, Free.
3. Host `privacy-policy.html` (see below) and paste the link under App content, Privacy policy.
4. Complete App content: Data safety, Financial features, Content rating, Target audience (18 and over), Ads (none), Government apps (no), News (no). Answers are in `PLAY_CONSOLE_ANSWERS.md`.
5. Store listing: text from `STORE_LISTING.md`, icon 512 x 512, feature graphic 1024 x 500, at least 2 phone screenshots.
6. Testing, Closed testing, create a track, upload the `.aab`, add testers (see `TESTER_GUIDE.md`).

## Hosting the privacy page for free (GitHub Pages)

1. Create a GitHub account and a public repository named `yourname.github.io` or any name.
2. Replace `{{APP_NAME}}`, `{{EMAIL}}` and `{{DATE}}` in `privacy-policy.html`, rename it `index.html`, upload it.
3. Settings, Pages, deploy from the main branch. The link looks like `https://yourname.github.io/repo/`.
4. The page must stay online and public. Use the same link in Play Console.

## Support email

Use an address you check regularly. It is shown publicly on the listing and in the privacy policy.

## Review notes for Google

Add a short note for reviewers under App content, App access: "No login. Notification access is optional. To test it, open Settings, Auto-capture, tap Agree and turn on, and enable the switch."
