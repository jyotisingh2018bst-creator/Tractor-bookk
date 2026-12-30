# Tractor Book 2.3 Cloud update
- Work and receipt dates are independently selectable.
- Payments are stored using an atomic increment plus a unique payment event; historical undated receipts remain in the paid total without inventing their date/method.
- Diesel is a separate owner-only Firestore collection. Date, rupees, optional litres and notes can be saved, edited, deleted and included in backup/restore.
- App lock is optional and device/account-specific, with a 4–6 digit PIN, salted hash, and Android strong biometric authentication. It relocks when leaving the app and hides the app in screenshots/recents while enabled.
- Existing work and profile schemas retain their IDs and fields. Old payments do not have detailed event histories. Update every device before modifying synced records, because older versions do not understand payment history.
- Existing Firebase configuration and original signing key must be reused for an in-place APK update. They are not included in the source archive.
- Build and on-device testing are still required before distribution.
