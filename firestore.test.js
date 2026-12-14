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

// ─── 2. Invite Codes & Atomic Caregiver Join ────────────────────────
test("Circle invites: lookup by exact code succeeds, listing fails; caregiver atomic join verified", async () => {
  const patientDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const ts = pastDate(10000);

  // Patient creates invite & circle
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
    patientDb.collection("care_circles").doc(PATIENT_UID).set(baseCirclePayload())
  );

  // Caregiver can get specific invite code, cannot list invites
  await assertSucceeds(caregiverDb.collection("circle_invites").doc(INVITE_CODE).get());
  await assertFails(caregiverDb.collection("circle_invites").get());

  // Caregiver cannot read circle before joining
  await assertFails(caregiverDb.collection("care_circles").doc(PATIENT_UID).get());

  // Caregiver joins atomically using verified invite
  await assertSucceeds(
    caregiverDb.collection("care_circles").doc(PATIENT_UID).update({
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

  // Stranger cannot inject another uid or tamper with patientName on join
  await assertFails(
    strangerDb.collection("care_circles").doc(PATIENT_UID).update({
      patientName: "Hacked",
      memberUids: [PATIENT_UID, CAREGIVER_UID, STRANGER_UID],
      caregiverUids: [CAREGIVER_UID, STRANGER_UID],
      caregiverNames: { [CAREGIVER_UID]: "Bob", [STRANGER_UID]: "Eve" },
      updatedAt: pastDate(500),
    })
  );

  // Deactivated invite blocks new joins
  await assertSucceeds(
    patientDb.collection("circle_invites").doc(INVITE_CODE).update({
      active: false,
      patientName: "Alice",
    })
  );
  await assertFails(
    strangerDb.collection("care_circles").doc(PATIENT_UID).update({
      memberUids: [PATIENT_UID, CAREGIVER_UID, STRANGER_UID],
      caregiverUids: [CAREGIVER_UID, STRANGER_UID],
      caregiverNames: { [CAREGIVER_UID]: "Bob", [STRANGER_UID]: "Eve" },
      updatedAt: pastDate(500),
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
  const strangerOwnSnap = await assertSucceeds(
    remCol(strangerDb).where("memberUids", "array-contains", STRANGER_UID).get()
  );
  if (!strangerOwnSnap.empty) {
    throw new Error("Stranger unexpectedly received reminders");
  }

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
