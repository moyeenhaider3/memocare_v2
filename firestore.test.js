const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const PATIENT_UID = "patient_alice_123";
const CAREGIVER_UID = "caregiver_bob_456";
const STRANGER_UID = "stranger_eve_789";
const INVITE_CODE = "MC4K9P";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

function baseCirclePayload(overrides = {}) {
  const ts = pastDate(10000);
  return {
    patientUid: PATIENT_UID,
    patientName: "Alice",
    patientPhone: "+15551234567",
    inviteCode: INVITE_CODE,
    memberUids: [PATIENT_UID],
    caregiverUids: [],
    caregiverNames: {},
    remindersPaused: false,
    breakfastHour: 8,
    breakfastMinute: 0,
    lunchHour: 13,
    lunchMinute: 0,
    dinnerHour: 19,
    dinnerMinute: 0,
    lastActiveAt: ts,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function baseReminderPayload(syncId, memberUids, overrides = {}) {
  const ts = pastDate(10000);
  return {
    syncId,
    circleId: PATIENT_UID,
    memberUids,
    title: "Blood Pressure Pill",
    category: "MEDICATION",
    anchor: true,
    active: true,
    deleted: false,
    anchorType: "BREAKFAST",
    anchorTime: "08:00",
    parentSyncId: "",
    delayMinutes: 0,
    escalationMinutes: 15,
    dosageOrNote: "1 tablet with water",
    lastAction: "",
    lastActionTime: 0,
    lastActionDateYmd: "",
    scheduleUpdatedAt: Date.now() - 5000,
    updatedByUid: PATIENT_UID,
    updatedByName: "Alice",
    updatedByRole: "patient",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

async function seedCircleAndInvite(withCaregiver = false) {
  const ts = pastDate(20000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("circle_invites").doc(INVITE_CODE).set({
      code: INVITE_CODE,
      circleId: PATIENT_UID,
      patientUid: PATIENT_UID,
      patientName: "Alice",
      active: true,
      createdAt: ts,
    });
    const memberUids = withCaregiver ? [PATIENT_UID, CAREGIVER_UID] : [PATIENT_UID];
    const caregiverUids = withCaregiver ? [CAREGIVER_UID] : [];
    const caregiverNames = withCaregiver ? { [CAREGIVER_UID]: "Bob" } : {};
    await db.collection("care_circles").doc(PATIENT_UID).set(
      baseCirclePayload({
        memberUids,
        caregiverUids,
        caregiverNames,
        createdAt: ts,
        updatedAt: ts,
        lastActiveAt: ts,
      })
    );
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// ─── 1. Unauthenticated & User Profiles ─────────────────────────────
test("Unauthenticated user cannot read or write any collection", async () => {
  await seedCircleAndInvite(true);
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("users").doc(PATIENT_UID).get());
  await assertFails(unauthDb.collection("circle_invites").doc(INVITE_CODE).get());
  await assertFails(unauthDb.collection("care_circles").doc(PATIENT_UID).get());
  await assertFails(
    unauthDb
      .collection("care_circles")
      .doc(PATIENT_UID)
      .collection("sync")
      .doc("live")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("care_circles")
      .doc(PATIENT_UID)
      .collection("reminders")
      .where("memberUids", "array-contains", PATIENT_UID)
      .get()
  );
});

test("User profile: owner create/update works; cross-user, list, ghost fields, future timestamps fail", async () => {
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    patientDb.collection("users").doc(PATIENT_UID).set({
      uid: PATIENT_UID,
      displayName: "Alice",
      email: "alice@example.com",
      photoUrl: "",
      role: "patient",
      activeCircleId: PATIENT_UID,
      phoneNumber: "+15551234567",
      backgroundAlertsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid update preserving createdAt
  await assertSucceeds(
    patientDb.collection("users").doc(PATIENT_UID).update({
      role: "caregiver",
      updatedAt: pastDate(1000),
    })
  );

  // Reject mutating createdAt
  await assertFails(
    patientDb.collection("users").doc(PATIENT_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Reject future timestamp
  await assertFails(
    patientDb.collection("users").doc(PATIENT_UID).update({
      updatedAt: futureDate(),
    })
  );

  // Reject ghost/id field on create
  await assertFails(
    strangerDb.collection("users").doc(STRANGER_UID).set({
      id: STRANGER_UID,
      uid: STRANGER_UID,
      displayName: "Eve",
      role: "patient",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & collection list denied
  await assertFails(strangerDb.collection("users").doc(PATIENT_UID).get());
  await assertFails(patientDb.collection("users").get());
});

// ─── 2. Consent-Gated Invite Codes & Patient Approval ───────────────
test("Circle invites: lookup works, auto-join blocked; caregiver requests join and patient approves", async () => {
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const ts = pastDate(10000);
  const exp72h = futureDate(72 * 60 * 60 * 1000);

  // Patient creates expiring invite & circle
  await assertSucceeds(
    patientDb.collection("circle_invites").doc(INVITE_CODE).set({
      code: INVITE_CODE,
      circleId: PATIENT_UID,
      patientUid: PATIENT_UID,
      patientName: "Alice",
      direction: "patient_to_caregiver",
      active: true,
      consumed: false,
      expiresAt: exp72h,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).set(baseCirclePayload())
  );

  // Caregiver can get specific invite code, cannot list patient invites
  await assertSucceeds(caregiverDb.collection("circle_invites").doc(INVITE_CODE).get());
  await assertFails(caregiverDb.collection("circle_invites").get());

  // Caregiver cannot read circle or self-add directly without patient approval
  await assertFails(caregiverDb.collection("care_circles").doc(PATIENT_UID).get());
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).update({
      memberUids: [PATIENT_UID, CAREGIVER_UID],
      caregiverUids: [CAREGIVER_UID],
      caregiverNames: { [CAREGIVER_UID]: "Bob" },
      updatedAt: pastDate(1000),
    })
  );

  // Caregiver submits a PENDING join request using the valid invite code
  const joinReqRef = (db) =>
    db
      .collection("care_circles")
      .doc(PATIENT_UID)
      .collection("join_requests")
      .doc(CAREGIVER_UID);

  await assertSucceeds(
    joinReqRef(caregiverDb).set({
      circleId: PATIENT_UID,
      caregiverUid: CAREGIVER_UID,
      caregiverName: "Bob",
      caregiverEmail: "bob@example.com",
      inviteCode: INVITE_CODE,
      status: "PENDING",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Stranger cannot read or approve Bob's join request
  await assertFails(joinReqRef(strangerDb).get());
  await assertFails(
    joinReqRef(strangerDb).update({ status: "APPROVED", updatedAt: pastDate(1000) })
  );

  // Patient lists pending join requests, approves Bob, and adds Bob to care_circles
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).collection("join_requests").get()
  );
  await assertSucceeds(
    joinReqRef(patientDb).update({ status: "APPROVED", updatedAt: pastDate(1000) })
  );
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).update({
      memberUids: [PATIENT_UID, CAREGIVER_UID],
      caregiverUids: [CAREGIVER_UID],
      caregiverNames: { [CAREGIVER_UID]: "Bob" },
      updatedAt: pastDate(1000),
    })
  );

  // Now caregiver can read circle and query circles by memberUids
  await assertSucceeds(caregiverDb.collection("care_circles").doc(PATIENT_UID).get());
  await assertSucceeds(
    caregiverDb
      .collection("care_circles")
      .where("memberUids", "array-contains", CAREGIVER_UID)
      .get()
  );

  // Unfiltered circle list denied
  await assertFails(caregiverDb.collection("care_circles").get());

  // Deactivated invite blocks new join requests
  await assertSucceeds(
    patientDb.collection("circle_invites").doc(INVITE_CODE).update({
      active: false,
      patientName: "Alice",
    })
  );
  await assertFails(
    strangerDb
      .collection("care_circles")
      .doc(PATIENT_UID)
      .collection("join_requests")
      .doc(STRANGER_UID)
      .set({
        circleId: PATIENT_UID,
        caregiverUid: STRANGER_UID,
        caregiverName: "Eve",
        caregiverEmail: "eve@example.com",
        inviteCode: INVITE_CODE,
        status: "PENDING",
        createdAt: pastDate(500),
        updatedAt: pastDate(500),
      })
  );
});

// ─── 2B. Caregiver-First Setup, Expiry, Rate Limits & FCM Tokens ────
test("Caregiver-first draft invite: create, single-use patient claim, expiry & rate-limit enforcement", async () => {
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const DRAFT_CODE = "CG7R4N";
  const EXPIRED_CODE = "EX9P2K";
  const ts = pastDate(10000);

  // Caregiver creates a caregiver-first draft invite (expires in 72h)
  await assertSucceeds(
    caregiverDb.collection("circle_invites").doc(DRAFT_CODE).set({
      code: DRAFT_CODE,
      direction: "caregiver_to_patient",
      caregiverUid: CAREGIVER_UID,
      caregiverName: "Bob",
      patientName: "Alice",
      draftReminders: [
        { title: "Morning Item", category: "Medical", anchorEvent: "Breakfast", anchorTime: "08:00" },
      ],
      active: true,
      consumed: false,
      claimedByPatientUid: "",
      claimedCircleId: "",
      expiresAt: futureDate(72 * 60 * 60 * 1000),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Caregiver can list ONLY their own caregiver_to_patient invites
  await assertSucceeds(
    caregiverDb
      .collection("circle_invites")
      .where("direction", "==", "caregiver_to_patient")
      .where("caregiverUid", "==", CAREGIVER_UID)
      .get()
  );
  await assertFails(
    strangerDb
      .collection("circle_invites")
      .where("direction", "==", "caregiver_to_patient")
      .where("caregiverUid", "==", CAREGIVER_UID)
      .get()
  );

  // Rate-limited user cannot look up invite codes
  await assertSucceeds(
    strangerDb.collection("invite_rate_limits").doc(STRANGER_UID).set({
      uid: STRANGER_UID,
      failedCount: 5,
      windowStartedAt: pastDate(5000),
      lockedUntil: futureDate(15 * 60 * 1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(strangerDb.collection("circle_invites").doc(DRAFT_CODE).get());

  // Patient looks up and claims the draft invite once, then creates approved circle
  await assertSucceeds(patientDb.collection("circle_invites").doc(DRAFT_CODE).get());
  await assertSucceeds(
    patientDb.collection("circle_invites").doc(DRAFT_CODE).update({
      active: false,
      consumed: true,
      claimedByPatientUid: PATIENT_UID,
      claimedCircleId: PATIENT_UID,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).set(
      baseCirclePayload({
        memberUids: [PATIENT_UID, CAREGIVER_UID],
        caregiverUids: [CAREGIVER_UID],
        caregiverNames: { [CAREGIVER_UID]: "Bob" },
      })
    )
  );

  // Second claim on an already-consumed invite fails
  await assertFails(
    patientDb.collection("circle_invites").doc(DRAFT_CODE).update({
      active: false,
      consumed: true,
      claimedByPatientUid: PATIENT_UID,
      claimedCircleId: PATIENT_UID,
      updatedAt: pastDate(500),
    })
  );

  // Expired invite cannot be claimed
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("circle_invites").doc(EXPIRED_CODE).set({
      code: EXPIRED_CODE,
      direction: "caregiver_to_patient",
      caregiverUid: CAREGIVER_UID,
      caregiverName: "Bob",
      patientName: "Alice",
      draftReminders: [],
      active: true,
      consumed: false,
      claimedByPatientUid: "",
      claimedCircleId: "",
      expiresAt: pastDate(60 * 1000),
      createdAt: pastDate(120 * 1000),
      updatedAt: pastDate(120 * 1000),
    });
  });
  await assertFails(
    patientDb.collection("circle_invites").doc(EXPIRED_CODE).update({
      active: false,
      consumed: true,
      claimedByPatientUid: PATIENT_UID,
      claimedCircleId: PATIENT_UID,
      updatedAt: pastDate(500),
    })
  );

  // FCM tokens are strictly owner-only
  await assertSucceeds(
    caregiverDb
      .collection("users")
      .doc(CAREGIVER_UID)
      .collection("fcm_tokens")
      .doc("tok_abc123")
      .set({
        token: "fcm_valid_device_token_1234567890",
        platform: "android",
        updatedAt: pastDate(1000),
      })
  );
  await assertFails(
    strangerDb
      .collection("users")
      .doc(CAREGIVER_UID)
      .collection("fcm_tokens")
      .doc("tok_abc123")
      .get()
  );
});

// ─── 2C. Revoked Caregiver Access Immediate Enforcement ─────────────
test("Revoked caregiver immediately loses read and write access to circle, live sync, reminders, logs, alerts, and notes", async () => {
  await seedCircleAndInvite(true);
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const members = [PATIENT_UID, CAREGIVER_UID];
  const ts = pastDate(5000);

  // Seed live sync, reminder, log, alert, and note while caregiver is an active member
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).collection("sync").doc("live").set({
      circleId: PATIENT_UID,
      patientUid: PATIENT_UID,
      patientName: "Alice",
      todayDateYmd: "2026-12-14",
      totalActiveCount: 1,
      doneTodayCount: 0,
      skippedTodayCount: 0,
      missedTodayCount: 0,
      adherencePercent: 0,
      remindersPaused: false,
      nextReminderTitle: "Morning Step",
      nextReminderTimeLabel: "08:00",
      summaryItems: [],
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).collection("reminders").doc("rem_rev").set(
      baseReminderPayload("rem_rev", members)
    )
  );
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).collection("logs").doc("log_rev").set({
      circleId: PATIENT_UID,
      memberUids: members,
      reminderSyncId: "rem_rev",
      reminderTitle: "Morning Step",
      category: "MEDICATION",
      action: "DONE",
      skipReason: "",
      actionedAtMillis: Date.now() - 4000,
      scheduledAtMillis: Date.now() - 5000,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).collection("alerts").doc("alert_rev").set({
      circleId: PATIENT_UID,
      memberUids: members,
      reminderSyncId: "rem_rev",
      reminderTitle: "Morning Step",
      category: "MEDICATION",
      alertType: "SKIPPED",
      skipReason: "",
      patientName: "Alice",
      acknowledged: false,
      acknowledgedByUid: "",
      acknowledgedByName: "",
      acknowledgedAtMillis: 0,
      occurredAtMillis: Date.now() - 3000,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("notes").doc("note_rev").set({
      circleId: PATIENT_UID,
      memberUids: members,
      senderUid: CAREGIVER_UID,
      senderName: "Bob",
      message: "Checking in!",
      dismissed: false,
      sentAtMillis: Date.now() - 2000,
      createdAt: ts,
    })
  );

  // Sanity check: caregiver can read before revocation
  await assertSucceeds(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("sync").doc("live").get()
  );
  await assertSucceeds(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("reminders").doc("rem_rev").get()
  );

  // Patient revokes caregiver access on the parent circle document
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).update({
      memberUids: [PATIENT_UID],
      caregiverUids: [],
      caregiverNames: {},
      updatedAt: pastDate(500),
    })
  );

  // IMMEDIATELY denied across every collection even before historical memberUids backfill completes
  await assertFails(caregiverDb.collection("care_circles").doc(PATIENT_UID).get());
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("sync").doc("live").get()
  );
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("reminders").doc("rem_rev").get()
  );
  await assertFails(
    caregiverDb
      .collection("care_circles")
      .doc(PATIENT_UID)
      .collection("reminders")
      .where("memberUids", "array-contains", CAREGIVER_UID)
      .get()
  );
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("reminders").doc("rem_rev").update({
      title: "Unauthorized Edit",
      scheduleUpdatedAt: Date.now() - 100,
      updatedByUid: CAREGIVER_UID,
      updatedByName: "Bob",
      updatedByRole: "caregiver",
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("logs").doc("log_rev").get()
  );
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("alerts").doc("alert_rev").get()
  );
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("alerts").doc("alert_rev").update({
      acknowledged: true,
      acknowledgedByUid: CAREGIVER_UID,
      acknowledgedByName: "Bob",
      acknowledgedAtMillis: Date.now() - 100,
    })
  );
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("notes").doc("note_rev").get()
  );
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("notes").doc("note_rev_new").set({
      circleId: PATIENT_UID,
      memberUids: members,
      senderUid: CAREGIVER_UID,
      senderName: "Bob",
      message: "Should be blocked",
      dismissed: false,
      sentAtMillis: Date.now() - 100,
      createdAt: pastDate(200),
    })
  );
});

// ─── 3. Zero-Lag Single-Doc Live Sync Snapshot ──────────────────────
test("Live sync snapshot: patient writes, joined caregiver gets immediately, stranger denied, list denied", async () => {
  await seedCircleAndInvite(true);
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  const liveRef = (db) =>
    db.collection("care_circles").doc(PATIENT_UID).collection("sync").doc("live");

  await assertSucceeds(
    liveRef(patientDb).set({
      circleId: PATIENT_UID,
      patientUid: PATIENT_UID,
      patientName: "Alice",
      todayDateYmd: "2026-12-12",
      totalActiveCount: 3,
      doneTodayCount: 1,
      skippedTodayCount: 0,
      missedTodayCount: 0,
      adherencePercent: 33,
      remindersPaused: false,
      nextReminderTitle: "Lunch Vitamin D",
      nextReminderTimeLabel: "1:00 PM",
      summaryItems: [
        { syncId: "rem_1", title: "Morning BP Pill", status: "DONE", timeLabel: "8:00 AM" },
      ],
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(liveRef(caregiverDb).get());
  await assertFails(liveRef(strangerDb).get());
  await assertFails(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).collection("sync").get()
  );
  await assertFails(
    liveRef(caregiverDb).update({ adherencePercent: 100, updatedAt: pastDate(500) })
  );
});

// ─── 4. Two-Way Reminders & Conflict-Safe Caregiver Schedule Edits ──
test("Reminders: patient & caregiver CRUD, schedule-only caregiver edits, memberUids list filter", async () => {
  await seedCircleAndInvite(true);
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  const members = [PATIENT_UID, CAREGIVER_UID];
  const remCol = (db) =>
    db.collection("care_circles").doc(PATIENT_UID).collection("reminders");

  // Patient creates reminder
  await assertSucceeds(remCol(patientDb).doc("rem_1").set(baseReminderPayload("rem_1", members)));

  // Caregiver lists with memberUids filter (unfiltered list fails)
  await assertSucceeds(
    remCol(caregiverDb).where("memberUids", "array-contains", CAREGIVER_UID).get()
  );
  await assertFails(remCol(caregiverDb).get());
  await assertFails(remCol(strangerDb).doc("rem_1").get());
  await assertFails(
    remCol(strangerDb).where("memberUids", "array-contains", PATIENT_UID).get()
  );
  await assertFails(
    remCol(strangerDb).where("memberUids", "array-contains", STRANGER_UID).get()
  );

  // Caregiver edits schedule fields remotely (stamped with updatedByName)
  await assertSucceeds(
    remCol(caregiverDb).doc("rem_1").update({
      title: "Blood Pressure Pill (5mg)",
      anchorTime: "08:30",
      dosageOrNote: "Take after breakfast",
      scheduleUpdatedAt: Date.now() - 1000,
      updatedByUid: CAREGIVER_UID,
      updatedByName: "Bob",
      updatedByRole: "caregiver",
      updatedAt: pastDate(1000),
    })
  );

  // Caregiver CANNOT overwrite patient completion state (lastAction)
  await assertFails(
    remCol(caregiverDb).doc("rem_1").update({
      lastAction: "DONE",
      updatedAt: pastDate(500),
    })
  );

  // Caregiver can also create a new remote reminder
  await assertSucceeds(
    remCol(caregiverDb).doc("rem_2").set(
      baseReminderPayload("rem_2", members, {
        title: "Evening Walk",
        category: "EXERCISE",
        updatedByUid: CAREGIVER_UID,
        updatedByName: "Bob",
        updatedByRole: "caregiver",
      })
    )
  );
});

// ─── 5. Logs, Low-Fatigue Alerts & Gentle Family Notes ──────────────
test("Logs, Alerts (SKIPPED/MISSED only), and Family Notes enforce strict roles and filters", async () => {
  await seedCircleAndInvite(true);
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const members = [PATIENT_UID, CAREGIVER_UID];
  const ts = pastDate(5000);

  // Patient logs DONE
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).collection("logs").doc("log_1").set({
      circleId: PATIENT_UID,
      memberUids: members,
      reminderSyncId: "rem_1",
      reminderTitle: "Blood Pressure Pill",
      category: "MEDICATION",
      action: "DONE",
      skipReason: "",
      actionedAtMillis: Date.now() - 5000,
      scheduledAtMillis: Date.now() - 6000,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    caregiverDb
      .collection("care_circles")
      .doc(PATIENT_UID)
      .collection("logs")
      .where("memberUids", "array-contains", CAREGIVER_UID)
      .get()
  );

  // Alert creation: ONLY SKIPPED or MISSED allowed
  const alertsCol = (db) =>
    db.collection("care_circles").doc(PATIENT_UID).collection("alerts");

  await assertFails(
    alertsCol(patientDb).doc("alert_bad").set({
      circleId: PATIENT_UID,
      memberUids: members,
      reminderSyncId: "rem_1",
      reminderTitle: "Blood Pressure Pill",
      category: "MEDICATION",
      alertType: "DONE",
      skipReason: "",
      patientName: "Alice",
      acknowledged: false,
      acknowledgedByUid: "",
      acknowledgedByName: "",
      acknowledgedAtMillis: 0,
      occurredAtMillis: Date.now() - 4000,
      createdAt: ts,
    })
  );

  await assertSucceeds(
    alertsCol(patientDb).doc("alert_1").set({
      circleId: PATIENT_UID,
      memberUids: members,
      reminderSyncId: "rem_1",
      reminderTitle: "Blood Pressure Pill",
      category: "MEDICATION",
      alertType: "SKIPPED",
      skipReason: "Felt nauseous",
      patientName: "Alice",
      acknowledged: false,
      acknowledgedByUid: "",
      acknowledgedByName: "",
      acknowledgedAtMillis: 0,
      occurredAtMillis: Date.now() - 4000,
      createdAt: ts,
    })
  );

  // Caregiver reads alerts with memberUids filter and acknowledges alert
  await assertSucceeds(
    alertsCol(caregiverDb).where("memberUids", "array-contains", CAREGIVER_UID).get()
  );
  await assertSucceeds(
    alertsCol(caregiverDb).doc("alert_1").update({
      acknowledged: true,
      acknowledgedByUid: CAREGIVER_UID,
      acknowledgedByName: "Bob",
      acknowledgedAtMillis: Date.now() - 1000,
    })
  );
  await assertFails(
    alertsCol(strangerDb).doc("alert_1").update({
      acknowledged: true,
      acknowledgedByUid: STRANGER_UID,
      acknowledgedByName: "Eve",
      acknowledgedAtMillis: Date.now() - 1000,
    })
  );

  // Caregiver sends Gentle Family Note -> Patient reads & dismisses
  const notesCol = (db) =>
    db.collection("care_circles").doc(PATIENT_UID).collection("notes");

  await assertSucceeds(
    notesCol(caregiverDb).doc("note_1").set({
      circleId: PATIENT_UID,
      memberUids: members,
      senderUid: CAREGIVER_UID,
      senderName: "Bob",
      message: "Hope you are feeling better Mom! Call me after tea.",
      dismissed: false,
      sentAtMillis: Date.now() - 2000,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    notesCol(patientDb).where("memberUids", "array-contains", PATIENT_UID).get()
  );
  await assertSucceeds(notesCol(patientDb).doc("note_1").update({ dismissed: true }));
  await assertFails(notesCol(caregiverDb).doc("note_1").update({ dismissed: true }));

  // Caregiver updates shared meal times & leaves circle
  await assertSucceeds(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).update({
      remindersPaused: true,
      breakfastHour: 8,
      breakfastMinute: 30,
      lunchHour: 13,
      lunchMinute: 0,
      dinnerHour: 19,
      dinnerMinute: 0,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).update({
      memberUids: [PATIENT_UID],
      caregiverUids: [],
      caregiverNames: {},
      updatedAt: pastDate(500),
    })
  );
});

test("cold-start get() on non-existent circle & reminder docs succeeds for owner only and invite regeneration works", async () => {
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  // 1. Cold-start get() on non-existent Care Circle doc
  await assertSucceeds(patientDb.collection("care_circles").doc(PATIENT_UID).get());
  await assertFails(caregiverDb.collection("care_circles").doc(PATIENT_UID).get());
  await assertFails(strangerDb.collection("care_circles").doc(PATIENT_UID).get());

  // 2. Cold-start get() on non-existent reminder doc
  await assertSucceeds(
    patientDb
      .collection("care_circles")
      .doc(PATIENT_UID)
      .collection("reminders")
      .doc("rem_cold_start")
      .get()
  );
  await assertFails(
    caregiverDb
      .collection("care_circles")
      .doc(PATIENT_UID)
      .collection("reminders")
      .doc("rem_cold_start")
      .get()
  );
  await assertFails(
    strangerDb
      .collection("care_circles")
      .doc(PATIENT_UID)
      .collection("reminders")
      .doc("rem_cold_start")
      .get()
  );

  // 3. Create circle + invite, then regenerate invite code end-to-end
  const ts = pastDate(5000);
  await assertSucceeds(
    patientDb.collection("circle_invites").doc(INVITE_CODE).set({
      code: INVITE_CODE,
      circleId: PATIENT_UID,
      patientUid: PATIENT_UID,
      patientName: "Alice",
      active: true,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).set(
      baseCirclePayload({
        createdAt: ts,
        updatedAt: ts,
        lastActiveAt: ts,
      })
    )
  );

  const NEW_CODE = "ZX9Q2M";
  await assertSucceeds(
    patientDb.collection("circle_invites").doc(INVITE_CODE).update({
      active: false,
      patientName: "Alice",
    })
  );
  await assertSucceeds(
    patientDb.collection("circle_invites").doc(NEW_CODE).set({
      code: NEW_CODE,
      circleId: PATIENT_UID,
      patientUid: PATIENT_UID,
      patientName: "Alice",
      active: true,
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    patientDb.collection("care_circles").doc(PATIENT_UID).update({
      inviteCode: NEW_CODE,
      updatedAt: pastDate(500),
    })
  );
});

test("app_config/android allows single-doc get for clients and denies list or writes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("app_config").doc("android").set({
      latestVersionCode: 10,
      latestVersionName: "2.0.7",
      minSupportedVersionCode: 9,
      isMajorUpgrade: false,
      title: "Update Available",
      description: "New improvements available.",
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();

  await assertSucceeds(unauthDb.collection("app_config").doc("android").get());
  await assertSucceeds(patientDb.collection("app_config").doc("android").get());
  await assertFails(patientDb.collection("app_config").get());
  await assertFails(
    patientDb.collection("app_config").doc("android").set({ latestVersionCode: 99 })
  );
  await assertFails(
    patientDb.collection("app_config").doc("android").update({ isMajorUpgrade: true })
  );
});

test("caregiverAlertStatus: joined caregiver updates only own UID entry; tampering, bad tier & revoked caregiver fail", async () => {
  await seedCircleAndInvite(true);
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const circleRef = (db) => db.collection("care_circles").doc(PATIENT_UID);

  // Joined caregiver can sync their own trial/tier status
  await assertSucceeds(
    circleRef(caregiverDb).update({
      [`caregiverAlertStatus.${CAREGIVER_UID}`]: {
        tier: "trial",
        trialEndsAtMillis: Date.now() + 5 * 24 * 60 * 60 * 1000,
        updatedAtMillis: Date.now() - 500,
      },
      updatedAt: pastDate(500),
    })
  );

  // Caregiver CANNOT write incomplete entry missing required fields
  await assertFails(
    circleRef(caregiverDb).update({
      [`caregiverAlertStatus.${CAREGIVER_UID}`]: {
        tier: "trial",
      },
      updatedAt: pastDate(420),
    })
  );

  // Caregiver CANNOT write invalid tier value
  await assertFails(
    circleRef(caregiverDb).update({
      [`caregiverAlertStatus.${CAREGIVER_UID}`]: {
        tier: "platinum",
        trialEndsAtMillis: 0,
        updatedAtMillis: Date.now() - 400,
      },
      updatedAt: pastDate(400),
    })
  );

  // Caregiver CANNOT modify another UID's key in caregiverAlertStatus
  await assertFails(
    circleRef(caregiverDb).update({
      [`caregiverAlertStatus.${STRANGER_UID}`]: {
        tier: "free",
        trialEndsAtMillis: 0,
        updatedAtMillis: Date.now() - 300,
      },
      updatedAt: pastDate(300),
    })
  );

  // Caregiver CANNOT piggyback unauthorized circle fields alongside caregiverAlertStatus
  await assertFails(
    circleRef(caregiverDb).update({
      [`caregiverAlertStatus.${CAREGIVER_UID}`]: {
        tier: "free",
        trialEndsAtMillis: 0,
        updatedAtMillis: Date.now() - 250,
      },
      patientName: "Tampered",
      updatedAt: pastDate(250),
    })
  );

  // Stranger cannot update caregiverAlertStatus
  await assertFails(
    circleRef(strangerDb).update({
      [`caregiverAlertStatus.${STRANGER_UID}`]: {
        tier: "free",
        trialEndsAtMillis: 0,
        updatedAtMillis: Date.now() - 200,
      },
      updatedAt: pastDate(200),
    })
  );

  // After patient revokes caregiver, caregiverAlertStatus update fails immediately
  await assertSucceeds(
    circleRef(patientDb).update({
      memberUids: [PATIENT_UID],
      caregiverUids: [],
      caregiverNames: {},
      updatedAt: pastDate(150),
    })
  );
  await assertFails(
    circleRef(caregiverDb).update({
      [`caregiverAlertStatus.${CAREGIVER_UID}`]: {
        tier: "free",
        trialEndsAtMillis: 0,
        updatedAtMillis: Date.now() - 100,
      },
      updatedAt: pastDate(100),
    })
  );
});

test("legacy care_circles without caregiverAlertStatus allow caregiver meal updates and leaving cleanly", async () => {
  await seedCircleAndInvite(true);
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const circleRef = caregiverDb.collection("care_circles").doc(PATIENT_UID);

  await assertSucceeds(
    circleRef.update({
      remindersPaused: false,
      breakfastHour: 7,
      breakfastMinute: 45,
      lunchHour: 12,
      lunchMinute: 30,
      dinnerHour: 19,
      dinnerMinute: 15,
      updatedAt: pastDate(300),
    })
  );

  await assertSucceeds(
    circleRef.update({
      memberUids: [PATIENT_UID],
      caregiverUids: [],
      caregiverNames: {},
      updatedAt: pastDate(100),
    })
  );
});

