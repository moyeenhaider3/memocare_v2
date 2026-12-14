# MemoCare Push Notification Cloud Functions

These Firebase Cloud Functions (v2) dispatch instant Firebase Cloud Messaging (FCM) push notifications against the configured named Firestore database (`ai-studio-android-memocare-15897303-aa15-461f-b3bb-8dda78db3ae0`, matching `firestore_database_id` in `app/src/main/res/values/firebase_applet_config.xml`):

1. **Skipped / Missed Reminder Alerts** (`care_circles/{circleId}/alerts/{alertId}`) — sent only to caregivers on an active 30-day free trial or MemoCare Gold subscription to control backend costs.
2. **Caregiver Approval Requests** (`care_circles/{circleId}/join_requests/{requesterUid}`) — alerts the patient to review and approve or decline access.
3. **Offline Parent Alerts** (`checkOfflinePatients`, hourly schedule) — proactively alerts Trial/Gold caregivers once per outage when a parent's phone has not synced for 6+ hours (deduplicated in server-only `offline_alert_state/{circleId}`).

## Deployment

1. Ensure your Firebase project (`gen-lang-client-0476706092`) is on the Blaze (pay-as-you-go) plan in the Firebase Console.
2. Install function dependencies:
   ```bash
   cd firebase_functions && npm install && cd ..
   ```
3. Deploy Cloud Functions from the repository root (`firebase.json` is already wired to `firebase_functions`):
   ```bash
   firebase deploy --only functions --project gen-lang-client-0476706092
   ```
4. *(Optional)* If you also want to deploy Firestore rules manually via the Firebase CLI:
   ```bash
   firebase deploy --only firestore:rules --project gen-lang-client-0476706092
   ```

> **Custom Database Override:** `index.js` already defaults to `ai-studio-android-memocare-15897303-aa15-461f-b3bb-8dda78db3ae0`. Only set `FIRESTORE_DATABASE_ID` if you migrate to a different Firestore database ID.
>
> **Automatic Fallback:** Even before deploying these functions, MemoCare automatically delivers missed/skipped and 6-hour offline alerts via live Firestore listeners when open and periodic `CaregiverAlertWorker` background checks when closed.
