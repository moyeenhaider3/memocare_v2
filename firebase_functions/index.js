const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

// Set your Firestore database ID if using a named database (default: "(default)")
const DATABASE_ID = process.env.FIRESTORE_DATABASE_ID || "(default)";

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
