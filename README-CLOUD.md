# Tractor Book 2.0 Cloud — setup and migration

This upgrade is based on the existing Google AI Studio Android project
`jyotisingh2018bst-creator/Tractor-bookk`, commit
`75c78396ce1c057ee5555c7ac4961801689993e6` (v1.3).
It preserves Home, Hisab, Kisan, timer, hourly calculation, Cash/UPI,
UPI QR generation, farmer PDF and sharing, and adds verified Google login.
It does not use a typed email as identity or automatically delete the old Room database.

## IMPORTANT: पहले पुराना बैकअप लें

1. पुराने Tractor Book में Settings > Export JSON से backup निकालें।
2. ऐप को uninstall या Clear data **न करें**।
3. यदि आपका पुराना ऐप इसी package और signing fingerprint वाला v1.3 है,
   APK in-place update हो सकता है। अलग package/signature हो तो पुराना JSON backup
   नई app में import करना होगा।
4. नए ऐप में Google account verify होने के बाद Settings > Merge old records चुनें।
   पहले सही Gmail देखें। यह Internet होने पर missing IDs ही cloud में जोड़ता है।
   पुराना Room data नहीं मिटाया जाता। नए backup का Import JSON भी non-destructive है।
5. पुराने record IDs कभी बदल कर नए unique cloud IDs बनते हैं ताकि दो devices के
   auto-increment local IDs टकराएँ नहीं। तारीख, समय, नाम और रकम जस की तस रखी जाती हैं।

## Firebase setup — one time

No Firebase project or credentials are bundled. The app works with **your own**
Firebase project. These are client-side config values, not a service account key.
Do not share Google passwords or service account private keys.

1. Visit https://console.firebase.google.com/ and create/select your Firebase project.
2. In Project settings > Your apps > Android, register exactly:
   - Android package: `com.example`
   - SHA-1: `20:03:38:F6:88:20:0C:31:3C:2B:16:4A:AB:3A:43:42:F1:DD:03:C8`
   - SHA-256: `48:B2:1F:58:6A:32:8B:7F:4F:03:AA:0E:E9:A2:57:D4:27:5C:B1:12:32:1C:B8:0E:3A:8B:15:AC:50:B8:87:FE`
   (These fingerprints are for the existing v1.3 debug signing identity; recheck the
   delivered APK if you change signing identity.)
3. Authentication > Sign-in method > enable Google only. Choose your project
   support email. Disable other providers.
4. Firestore Database > Create database > choose an appropriate location and
   production mode. This app uses the **(default)** database.
5. In Firestore > Rules, replace with the included `firestore.rules` and Publish.
   The rules restrict each user's transactions/settings to their verified Firebase UID
   authenticated with Google. Never use open test rules.
6. In project settings, download the updated Android `google-services.json`
   *after* enabling Google and adding the fingerprint.
7. Open Tractor Book 2.0; tap **Import Firebase config** and choose that file.
   The Android app checks the package and requires a Google web OAuth Client ID.
8. Tap **Continue with Google**; select your Gmail account. Wait until the
   real cloud restore is confirmed. On another phone, use the same Firebase config
   and the same Google account. All confirmed work entries and profile settings restore.
9. Optional: bundle `google-services.json` in `app/src/main/assets/` before
   rebuilding to avoid importing configuration on every new install.
10. Do not upload this client config to an unrelated repository. For production,
    replace publicly shared debug signing with a privately controlled release key;
    update the Firebase certificate. This may require a backup/reinstall when
    switching signing identity.

## How the sync works
- Signed-in Google UID, not Gmail text, defines cloud ownership.
- `users/{uid}/transactions/{stableLongId}` holds each work transaction.
- `users/{uid}/settings/profile` holds owner, tractor, UPI ID and rate.
- Firestore's Android offline cache persists observed data and queued writes;
  first sign-in / new-phone restore requires Internet. Pending writes are explicitly shown.
- Live snapshots update devices; the same-document concurrent edit is Firebase
  last-write-wins. Payments use atomic increments.
- Logout waits for pending changes and verifies cloud first; it is paused when offline.
- Manual import requires Internet and uses transactions to insert only missing IDs.
- A device-specific PIN lock is optional, not a substitute for cloud authentication.

## Build
Open the folder in Android Studio with JDK 21, Android SDK API 37 and build-tools 37.
Restore the original debug keystore (only for an in-place test update):
```sh
base64 -d debug.keystore.base64 > debug.keystore
./gradlew :app:assembleDebug
```
Gradle dependencies are pulled from Google's Maven and Maven Central.
APK output: `app/build/outputs/apk/debug/app-debug.apk`.
Use a private release keystore for production distribution.

## Verification checklist before trusting real business records
- First, use a test Google account and dummy records only; confirm Google login.
- Add a sample record on phone A. Check status Synced in Settings.
- Open phone B with the same project config and same Google account; confirm the record.
- Edit on phone B; confirm phone A updates. Test Cash and UPI amounts, PDF export.
- Disconnect phone A; add dummy record, reconnect; confirm it reaches phone B.
- Try other Google account and confirm no A records appear.
- Import an old JSON and repeat; verify no extra duplicates, original file retained.
- Only after passing these checks, migrate your real records. Keep backups.
- If authentication fails, check app certificate SHA-1 and OAuth config; if
  permission denied, verify Firestore rules and default database.
- On a new phone, only server-confirmed records restore. Unconfirmed offline changes
  can be lost if the original phone/app is deleted, so verify before uninstalling.

## Scope and limitations
Original v1.3 work billing is hourly (minutes × rate / 60). Its original farmer list,
UPI ID QR generation and PDF code are retained. It did not include a separate bigha,
driver-management, QR photo-upload, or automated SMS implementation; those are not
silently added here. No live backend can be verified without the owner's Firebase
project and Google account. This is a development/test build, not Play Store publication.
