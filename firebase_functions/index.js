const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, Timestamp } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

// Matches firestore_database_id in app/src/main/res/values/firebase_applet_config.xml
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-memocare-15897303-aa15-461f-b3bb-8dda78db3ae0";
const OFFLINE_THRESHOLD_MS = 6 * 60 * 60 * 1000; // 6 hours

function getDb() {
  return DATABASE_ID === "(default)" ? getFirestore() : getFirestore(DATABASE_ID);
}

/**
 * Checks whether a caregiver is eligible for paid Cloud Function push dispatches
 * (30-day free trial or active MemoCare Gold subscription) to control backend costs.
 */
async function isPushEligibleCaregiver(db, caregiverUid) {
  const userSnap = await db.collection("users").doc(caregiverUid).get();
  if (!userSnap.exists) return false;
  const user = userSnap.data() || {};
  if (user.backgroundAlertsEnabled === false) return false;
  const tier = user.subscriptionTier || "trial";
  if (tier === "gold") return true;
  if (tier === "trial") {
    const trialEnds = Number(user.trialEndsAtMillis || 0);
    return trialEnds === 0 || trialEnds > Date.now();
  }
  return false;
}

async function fetchTokensForCaregivers(db, caregiverUids) {
  const tokens = [];
  for (const uid of caregiverUids) {
    const eligible = await isPushEligibleCaregiver(db, uid);
    if (!eligible) continue;
    const snap = await db.collection("users").doc(uid).collection("fcm_tokens").get();
    snap.forEach((doc) => {
      const token = doc.data()?.token;
      if (token) tokens.push({ uid, tokenDocId: doc.id, token });
    });
  }
  return tokens;
}

async function sendMulticastAndPrune(db, tokenEntries, payload) {
  if (!tokenEntries.length) return;
  const response = await getMessaging().sendEachForMulticast({
    tokens: tokenEntries.map((t) => t.token),
    data: payload,
    android: { priority: "high" },
  });

  // Clean up invalid/unregistered tokens
  const removals = [];
  response.responses.forEach((res, idx) => {
    if (!res.success) {
      const code = res.error?.code || "";
      if (
        code === "messaging/registration-token-not-registered" ||
        code === "messaging/invalid-registration-token"
      ) {
        const entry = tokenEntries[idx];
        removals.push(
          db.collection("users").doc(entry.uid).collection("fcm_tokens").doc(entry.tokenDocId).delete()
        );
      }
    }
  });
  if (removals.length) await Promise.allSettled(removals);
}

/**
 * 1. Instant Caregiver Push on SKIPPED / MISSED patient alerts.
 */
exports.onCaregiverAlertCreated = onDocumentCreated(
  { document: "care_circles/{circleId}/alerts/{alertId}", database: DATABASE_ID },
  async (event) => {
    const alert = event.data?.data();
    if (!alert) return;
    if (alert.alertType !== "SKIPPED" && alert.alertType !== "MISSED") return;

    const db = getDb();
    const circleSnap = await db.collection("care_circles").doc(event.params.circleId).get();
    const caregiverUids = circleSnap.data()?.caregiverUids || [];
    if (!caregiverUids.length) return;

    const tokens = await fetchTokensForCaregivers(db, caregiverUids);
    const patientName = alert.patientName || "Your loved one";
    const actionWord = alert.alertType === "SKIPPED" ? "skipped" : "missed";

    // Keep notification payload privacy-conscious (generic summary; full details inside signed-in app)
    await sendMulticastAndPrune(db, tokens, {
      eventType: alert.alertType,
      eventId: event.params.alertId,
      title: `MemoCare Alert: ${patientName}`,
      body: `${patientName} ${actionWord} a scheduled reminder. Tap to check in.`,
    });
  }
);

/**
 * 2. Instant Patient Push when a Caregiver requests access via 6-char code.
 */
exports.onJoinRequestCreated = onDocumentCreated(
  { document: "care_circles/{circleId}/join_requests/{requesterUid}", database: DATABASE_ID },
  async (event) => {
    const req = event.data?.data();
    if (!req || req.status !== "PENDING") return;

    const db = getDb();
    const snap = await db
      .collection("users")
      .doc(event.params.circleId)
      .collection("fcm_tokens")
      .get();
    const tokens = [];
    snap.forEach((doc) => {
      if (doc.data()?.token) {
        tokens.push({ uid: event.params.circleId, tokenDocId: doc.id, token: doc.data().token });
      }
    });

    await sendMulticastAndPrune(db, tokens, {
      eventType: "JOIN_REQUEST",
      eventId: event.params.requesterUid,
      title: "Family Approval Requested",
      body: `${req.caregiverName || "A caregiver"} wants to join your Care Circle. Open MemoCare to approve or decline.`,
    });
  }
);

/**
 * 3. Scheduled Hourly Check: Proactively alert Trial/Gold Caregivers when a Patient's phone
 * has not synced for 6+ hours (once per offline episode via server-only offline_alert_state).
 */
exports.checkOfflinePatients = onSchedule("every 60 minutes", async () => {
  const db = getDb();
  const cutoffMs = Date.now() - OFFLINE_THRESHOLD_MS;
  const cutoffTs = Timestamp.fromMillis(cutoffMs);

  const staleCircles = await db
    .collection("care_circles")
    .where("lastActiveAt", "<=", cutoffTs)
    .get();

  for (const circleDoc of staleCircles.docs) {
    const circle = circleDoc.data() || {};
    const caregiverUids = circle.caregiverUids || [];
    if (!caregiverUids.length) continue;

    const lastActiveMs = circle.lastActiveAt?.toMillis?.() || 0;
    if (!lastActiveMs) continue;

    // Check server-only dedup state so each offline episode alerts only once
    const stateRef = db.collection("offline_alert_state").doc(circleDoc.id);
    const stateSnap = await stateRef.get();
    const prevAlertedMs = Number(stateSnap.data()?.lastAlertedSyncMillis || 0);
    if (prevAlertedMs === lastActiveMs) continue;

    const tokens = await fetchTokensForCaregivers(db, caregiverUids);
    if (!tokens.length) continue;

    const patientName = circle.patientName || "Your loved one";
    const hoursAgo = Math.max(6, Math.floor((Date.now() - lastActiveMs) / (60 * 60 * 1000)));

    await sendMulticastAndPrune(db, tokens, {
      eventType: "PATIENT_OFFLINE",
      eventId: `offline_${circleDoc.id}_${lastActiveMs}`,
      circleId: circleDoc.id,
      lastSyncMillis: String(lastActiveMs),
      title: `${patientName}'s phone hasn't synced`,
      body: `No sync for ${hoursAgo}h. Their phone may be offline or out of battery. Tap to check in or call.`,
    });

    await stateRef.set(
      {
        circleId: circleDoc.id,
        lastAlertedSyncMillis: lastActiveMs,
        updatedAt: Timestamp.now(),
      },
      { merge: true }
    );
  }
});
