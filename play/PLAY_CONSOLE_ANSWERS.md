# Play Console answers (draft)

Play Console wording changes over time. Where a question below does not match what you see, pick the closest option and keep the meaning: nothing leaves the phone, nothing is shared.

## Data safety

- Does your app collect or share any of the required user data types? **No.**
- Reason: all data is processed and stored on the device only. Nothing is transmitted off the device, because the app has no internet permission. Google treats data that never leaves the device as not collected.
- Is all of the user data collected by your app encrypted in transit? Not applicable (no data in transit).
- Do you provide a way for users to request that their data be deleted? Not applicable for collected data; the app has Clear all data and uninstall removes everything.
- Security practices to mention: data stays on device, optional app lock, optional encrypted backups.

## Notification access

- Core feature of the app: yes, automatic recording of payments. It is optional and off by default.
- Prominent disclosure: shown on the Auto-capture screen before the system switch is opened, with an "Agree and turn on" button. Screenshot this screen for review if asked.
- Data used: only amount, payee name and date of payment messages, saved on the device. Notification text is not saved.
- The app does not request the SMS or call-log permissions.

## Financial features declaration

- The app only lets people record and view their own spending on their own phone.
- It does not offer or broker loans, banking, payments, money transfers, investments, crypto or insurance, and it is not connected to any bank.
- In the declaration pick the option that says your app has none of the listed financial features, if offered. If a "personal finance management" style option exists and fits, that is the honest one to choose.

## Content rating (IARC questionnaire)

- Category: Utility, productivity, communication or other.
- Violence, sexual content, language, controlled substances, gambling, user-generated content, location sharing: all No.
- Does the app share the user's location or let users interact? No.
- Expected result: rated for everyone.

## Other declarations

- Target audience: 18 and over.
- Ads: No ads.
- App access: no login needed; see review notes in the release guide.
- Advertising ID: not used. Remove the permission question by answering No.
- Health apps, news, COVID, government: No.
- Permissions the app declares: notification listener (user switches on in settings), biometric (app lock), vibrate if present. Check the merged manifest in Android Studio (Analyze APK) and confirm there is no INTERNET permission.
