# MemoCare Push Notification Cloud Functions

These Firebase Cloud Functions (v2) dispatch instant Firebase Cloud Messaging (FCM) push notifications for:
1. **Skipped / Missed Reminder Alerts** (`care_circles/{circleId}/alerts/{alertId}`) — sent only to caregivers on an active 30-day free trial or MemoCare Gold subscription to control backend costs.
2. **Caregiver Approval Requests** (`care_circles/{circleId}/join_requests/{requesterUid}`) — alerts the patient to review and approve or decline access.
3. **Offline Parent Alerts** (`checkOfflinePatients`, hourly schedule) — proactively alerts Trial/Gold caregivers once per outage when a parent's phone has not synced for 6+ hours.

## Deployment

1. Upgrade your Firebase project to the Blaze (pay-as-you-go) plan in the Firebase Console.
2. Install dependencies:
   ```bash
   cd firebase_functions && npm install
   ```
3. Set your Firestore database ID if using a named database (check `res/values/strings.xml` for `firestore_database_id`), then deploy:
   ```bash
   firebase deploy --only functions
   ```

> **Automatic Fallback:** Even before deploying these functions, MemoCare automatically delivers alerts via live Firestore listeners when open and periodic `CaregiverAlertWorker` background checks when closed.
