<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/hero.svg">
    <img src=".github/readme/light/hero.svg" alt="DayBook: My money diary. It stays on the phone, with no internet permission." width="100%">
  </picture>
</p>

I made DayBook to manage my own money. It is an Android app that reads my bank statements and payment alerts and shows where the money went. Everything stays on the phone, because the app has no internet permission.

The code and the app itself still use the working name `FinanceApp`.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/stats.svg">
    <img src=".github/readme/light/stats.svg" alt="0 network permissions; 4 statement formats; 46 unit tests; 8.0+ Android version" width="100%">
  </picture>
</p>

<p align="center">
  <img src="docs/screenshots/home.png" alt="Today screen with the street of categories" width="24%">
  <img src="docs/screenshots/payments.png" alt="Payments list" width="24%">
  <img src="docs/screenshots/plan.png" alt="Month forecast and budgets" width="24%">
  <img src="docs/screenshots/insights.png" alt="Insights: where the money went" width="24%">
</p>

<p align="center"><sub>Today, Payments, Plan and Insights, filled with made-up payments.</sub></p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/card-1.svg">
    <img src=".github/readme/light/card-1.svg" alt="Reads bank statements: PDF, CSV, Excel and Word files. Importing the same file twice skips duplicates." width="49%">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/card-2.svg">
    <img src=".github/readme/light/card-2.svg" alt="Catches payments itself: Picks up payment alerts from the apps I choose, and ignores OTPs and offers." width="49%">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/card-3.svg">
    <img src=".github/readme/light/card-3.svg" alt="Learns my payees: Tell it once that a payee is Canteen, and it remembers." width="49%">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/card-4.svg">
    <img src=".github/readme/light/card-4.svg" alt="Never leaves the phone: No account, no ads, no server. Backups can be encrypted with a password." width="49%">
  </picture>
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/flow.svg">
    <img src=".github/readme/light/flow.svg" alt="From a payment to the picture: Alert or file, then Parse, then Skip repeats, then Categorise, then Insights" width="100%">
  </picture>
</p>

<a id="what-it-does"></a>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-01.svg">
    <img src=".github/readme/light/h-01.svg" alt="What it does" width="100%">
  </picture>
</p>

- **Imports statements** from PDF (password-protected ones too), CSV, XLSX and Word (.docx). Importing a file again skips duplicates, and I can review what was skipped.
- **Sorts payments into categories** using payee rules I teach it, my own keywords, then built-in keywords for Indian bank narrations.
- **Plans the month:** budgets, savings goals, recurring payments, and a month-end forecast with a safe-to-spend amount per day.
- **Shows insights:** top payees, biggest payments, a month-by-month chart and a weekday pattern.
- **Edits anything:** add, change or delete payments, with undo for deletes, and searchable notes.
- **Backs up and exports:** backups can be encrypted with a password (AES-256-GCM, key from PBKDF2). Exports are Excel or CSV.
- **Stays private:** app lock with fingerprint, face or screen lock, and a switch that hides amounts.
- **Looks how I want:** four colour themes, each light and dark, and five app icons.

<a id="auto-capture"></a>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-02.svg">
    <img src=".github/readme/light/h-02.svg" alt="Auto-capture" width="100%">
  </picture>
</p>

New payments are read from notifications, so there are no files to download. It is off until you turn it on.

- `PaymentListenerService` reads only the apps you pick: Google Pay, PhonePe, Paytm, BHIM and the messages app. Bank SMS arrive there as notifications, so no SMS permission is needed.
- `MessageParser` finds the amount, direction, payee, account and reference in any bank's wording. It ignores OTPs, offers, requests, failed payments, reminders and balance alerts.
- Only the parsed amount, payee and date are stored, never the notification text.
- Confident payments are added at once. Unsure ones wait in Review.
- `CaptureDedupe` stops a GPay alert and the bank SMS for the same payment from counting twice. A statement imported later skips payments already captured.
- The "Try a message" box shows how any message would be read. When one is read wrongly, I add it to `LogicTest`.

Android 13 and newer grey out notification access for apps installed outside Google Play. Open App info, tap the three dots, and choose Allow restricted settings.

<a id="never-leaves-the-phone"></a>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-03.svg">
    <img src=".github/readme/light/h-03.svg" alt="Never leaves the phone" width="100%">
  </picture>
</p>

This is a hard rule for the project. The manifest removes the `INTERNET`, `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE` permissions, so no library can add network access. Do not add a dependency that needs it.

To check a build: Build, Analyze APK, open `AndroidManifest.xml` and confirm there is no `INTERNET` permission.

`./gradlew assembleLite` builds a version without auto-capture. Android's Play Protect may block a downloaded app that can read notifications; this one cannot. Sign it with the same key as the full app and it installs over it, keeping your payments.

<a id="build-it"></a>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-04.svg">
    <img src=".github/readme/light/h-04.svg" alt="Build it" width="100%">
  </picture>
</p>

You need Android Studio and a JDK from 17 to 22 (21 works well). The wrapper pins Gradle 8.9.

```bash
git clone https://github.com/Kavin-JS/DayBook
cd DayBook
./gradlew test            # unit tests
./gradlew installDebug    # install on a connected phone, Android 8.0 or newer
```

<a id="files"></a>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-05.svg">
    <img src=".github/readme/light/h-05.svg" alt="Files" width="100%">
  </picture>
</p>

| File | What it does |
|---|---|
| `StatementParsing.kt`, `StatementParser.kt`, `PdfParser.kt`, `XlsxReader.kt`, `DocxReader.kt` | Read statements |
| `MessageParser.kt`, `CaptureProcessor.kt`, `PaymentListenerService.kt` | Auto-capture |
| `Categorizer.kt`, `Recurring.kt`, `Insights.kt`, `DayBook.kt` | Sorting, detection, goal maths, calendar and "what can I spend today" |
| `Transaction.kt` | Room database and migrations |
| `FinanceViewModel.kt` | All state and actions |
| `Shell.kt` | Tab bar and the Home, Payments, Plan, Insights and Settings tabs |
| `HomeScreen.kt`, `Sections.kt`, `Dialogs.kt`, `Screens.kt`, `SettingsScreens.kt`, `Components.kt` | Compose UI |
| `Theme.kt`, `Appearance.kt`, `Icons.kt`, `Art.kt` | Colours, fonts, icon switching and the street illustration, drawn in code |
| `Backup.kt`, `BackupCrypto.kt`, `CsvExport.kt`, `XlsxWriter.kt` | Backup, encryption and export |

They are all in [`app/src/main/java/com/example/financeapp`](app/src/main/java/com/example/financeapp).

<a id="notes-for-later"></a>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-06.svg">
    <img src=".github/readme/light/h-06.svg" alt="Notes for later" width="100%">
  </picture>
</p>

- **Keep the `fragment-ktx` line in `app/build.gradle.kts`.** Without it, `androidx.biometric` 1.1.0 brings in Fragment 1.2.x and every file picker crashes with "Can only use lower 16 bits for requestCode".
- Take colours from `LocalTokens`, never hard-code them. No cards, shadows or icon tiles: content sits on the paper.
- The launcher icon is switched through `activity-alias` entries in the manifest. If Android Studio cannot launch the app after a switch, pick the Ledger icon again or reinstall once.
- If the app crashes, the error is saved on the phone and shown at the next launch with a Copy button. It is never sent anywhere.
- Database upgrades are migrations that keep the data. Only an upgrade from the very first version resets it.

<a id="releasing"></a>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-07.svg">
    <img src=".github/readme/light/h-07.svg" alt="Releasing" width="100%">
  </picture>
</p>

The Google Play material is in [`play/`](play). Start with [`PLAY_RELEASE_GUIDE.md`](play/PLAY_RELEASE_GUIDE.md).

Rename the package once, before the first upload: `python3 tools/rename_package.py com.yourname.appname`. Release builds are signed from `keystore.properties`, which git ignores, and shrunk with R8, so test the release build on a phone before uploading.

The font is Mukta (SIL OFL) and the tab icons are Phosphor (MIT). Their licences are in [`licenses/`](licenses).

---

<p align="center">
  Dear diary, the money was last seen with <a href="https://github.com/Kavin-JS">Kavin J S</a>.<br>
  <a href="https://kavinjs.me">Portfolio</a> · <a href="https://www.linkedin.com/in/kavinjs/">LinkedIn</a> · <a href="https://leetcode.com/u/kavinjs/">LeetCode</a> · <a href="mailto:kavinjs.dev@gmail.com">Email</a>
</p>
