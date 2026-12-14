const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write user data or study rooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("decks").get());
  await assertFails(unauthDb.collection("study_rooms").doc("RAIN42").get());
  await assertFails(unauthDb.collection("study_rooms").where("memberUids", "array-contains", ALICE_UID).get());
});

test("User profile: owner create, partial update, cross-user denial, and ghost-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Fernando",
      email: "alice@example.com",
      studyStream: "A/L Combined Maths, Physics, ICT",
      dailyGoalHours: 4,
      totalFocusMinutes: 0,
      streakDays: 1,
      selectedTheme: "RAINY_ZEN",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      selectedTheme: "MIDNIGHT_AURORA",
      totalFocusMinutes: 25,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write rejected (PII protection)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));
});

test("Flashcards, Study Blocks, Study Files, and Focus Logs: owner CRUD and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Deck + Flashcard
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").set({
      userId: ALICE_UID,
      title: "Physics Mechanics",
      subject: "Physics",
      cardCount: 1,
      masteredCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("flashcards").doc("card_1").set({
      userId: ALICE_UID,
      deckId: "deck_1",
      front: "State Newton's Second Law.",
      back: "F = dp/dt = ma for constant mass.",
      masteryLevel: 0,
      reviewCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Study block
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("study_blocks").doc("blk_1").set({
      userId: ALICE_UID,
      title: "2022 Past Paper Part II",
      subject: "Combined Maths",
      dayOfWeek: 1,
      startTime: "18:00",
      endTime: "19:30",
      priority: "HIGH",
      completed: false,
      notes: "Focus on integration Q5",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Study file
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("study_files").doc("file_1").set({
      userId: ALICE_UID,
      name: "2023_Physics_Past_Paper.pdf",
      category: "PAST_PAPERS",
      folderName: "Physics",
      mimeType: "application/pdf",
      uriString: "content://com.android.providers.downloads/document/12",
      sizeBytes: 102400,
      starred: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Focus log
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("focus_logs").doc("log_1").set({
      userId: ALICE_UID,
      subject: "ICT",
      durationMinutes: 25,
      mode: "FOCUS",
      completedAt: past,
    })
  );

  // List queries succeed for owner, fail for Bob
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("study_blocks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("study_blocks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("study_files").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("decks").get());
});

test("Collaborative Study Rooms: create, atomic join batch, collaborative timer sync, activity, and unfiltered query denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const roomRef = aliceDb.collection("study_rooms").doc("RAIN42");

  // Unfiltered list on top-level study_rooms fails
  await assertFails(aliceDb.collection("study_rooms").get());

  // Alice creates room + participant + join activity atomically
  const createBatch = aliceDb.batch();
  createBatch.set(roomRef, {
    roomCode: "RAIN42",
    name: "Late Night Physics Sprint",
    subjectGoal: "Past Papers",
    hostUid: ALICE_UID,
    hostName: "Alice",
    timerSyncMode: "COLLABORATIVE",
    timerRunning: false,
    timerDurationMinutes: 25,
    timerRemainingSeconds: 1500,
    memberUids: [ALICE_UID],
    createdAt: past,
    updatedAt: past,
  });
  createBatch.set(roomRef.collection("participants").doc(ALICE_UID), {
    roomId: "RAIN42",
    uid: ALICE_UID,
    displayName: "Alice",
    status: "FOCUSING",
    currentSubject: "Physics",
    memberUids: [ALICE_UID],
    joinedAt: past,
    updatedAt: past,
  });
  createBatch.set(roomRef.collection("activities").doc("act_1"), {
    roomId: "RAIN42",
    uid: ALICE_UID,
    authorName: "Alice",
    message: "Created study room RAIN42",
    type: "JOIN",
    memberUids: [ALICE_UID],
    createdAt: past,
  });
  await assertSucceeds(createBatch.commit());

  // Bob cannot list participants unfiltered or query Alice's participant records before joining
  await assertFails(
    bobDb.collection("study_rooms").doc("RAIN42").collection("participants").get()
  );
  await assertFails(
    bobDb.collection("study_rooms").doc("RAIN42").collection("participants")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collection("study_rooms").doc("RAIN42").collection("participants").doc(ALICE_UID).get()
  );

  // Bob looks up room by code (get) and joins atomically
  await assertSucceeds(bobDb.collection("study_rooms").doc("RAIN42").get());
  const bobRoomRef = bobDb.collection("study_rooms").doc("RAIN42");
  const joinBatch = bobDb.batch();
  const nowTs = new Date(Date.now() - 1000);
  joinBatch.update(bobRoomRef, {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: nowTs,
  });
  joinBatch.update(bobRoomRef.collection("participants").doc(ALICE_UID), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: nowTs,
  });
  joinBatch.set(bobRoomRef.collection("participants").doc(BOB_UID), {
    roomId: "RAIN42",
    uid: BOB_UID,
    displayName: "Bob",
    status: "FOCUSING",
    currentSubject: "Combined Maths",
    memberUids: [ALICE_UID, BOB_UID],
    joinedAt: nowTs,
    updatedAt: nowTs,
  });
  joinBatch.set(bobRoomRef.collection("activities").doc("act_2"), {
    roomId: "RAIN42",
    uid: BOB_UID,
    authorName: "Bob",
    message: "Joined the study room",
    type: "JOIN",
    memberUids: [ALICE_UID, BOB_UID],
    createdAt: nowTs,
  });
  await assertSucceeds(joinBatch.commit());

  // Filtered member queries succeed for Bob
  await assertSucceeds(
    bobDb.collection("study_rooms").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("study_rooms").doc("RAIN42").collection("participants")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("study_rooms").doc("RAIN42").collection("activities")
      .where("memberUids", "array-contains", BOB_UID).get()
  );

  // Collaborative timer sync with timerMode + targetEndEpochMs succeeds for Bob
  const endEpoch = Date.now() + 1490 * 1000;
  await assertSucceeds(
    bobRoomRef.update({
      timerRunning: true,
      timerMode: "FOCUS",
      timerDurationMinutes: 25,
      timerRemainingSeconds: 1490,
      timerEndEpochMs: endEpoch,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob updates own status to READY and posts a NUDGE
  await assertSucceeds(
    bobRoomRef.collection("participants").doc(BOB_UID).update({
      status: "READY",
      currentSubject: "Combined Maths",
      online: true,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertSucceeds(
    bobRoomRef.collection("activities").doc("act_nudge").set({
      roomId: "RAIN42",
      uid: BOB_UID,
      authorName: "Bob",
      message: "💧 Stay Focused",
      type: "NUDGE",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 200),
    })
  );

  // Invalid timerMode rejected
  await assertFails(
    bobRoomRef.update({
      timerMode: "INVALID_MODE",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Bob cannot delete Alice's room
  await assertFails(bobRoomRef.delete());
});

test("Central Multi-App Registry (/apps/{appId}): public read, non-admin denied, verified admin write & URL validation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext("chami_admin_uid", {
    email: "chamiduharshana613@gmail.com",
    email_verified: true,
  }).firestore();
  const past = new Date(Date.now() - 5000);

  const validPayload = {
    appId: "rainyfocus-v2",
    appName: "RainyFocus v2",
    tagline: "Calm Japanese Sakura Focus Studio",
    studioName: "xCHAMi STUDIO",
    platform: "Android",
    versionName: "2.4.0",
    versionCode: 20400,
    downloadUrl: "https://github.com/xchami-studio/rainyfocus/releases/download/v2.4.0/RainyFocus-v2.4.0.apk",
    changelog: "Horizon Sun/Moon Pomodoro dial, 10-theme mixer, SRS flashcards, and Gemini AI Tutor.",
    forceUpdate: false,
    maintenanceMode: false,
    maintenanceMessage: "",
    announcementActive: true,
    announcementText: "RainyFocus v2.4.0 is live with Sakura Sunset themes!",
    activeThemePreset: "SAKURA_SUNSET",
    featureFlags: { aiTutor: true, studyRooms: true, soundscapeEngine: true },
    remoteConfig: { minSupportedCode: 20000, defaultFocusMinutes: 25 },
    updatedBy: "chamiduharshana613@gmail.com",
    updatedAt: past,
  };

  // Non-admin cannot create or update
  await assertFails(unauthDb.collection("apps").doc("rainyfocus-v2").set(validPayload));
  await assertFails(aliceDb.collection("apps").doc("rainyfocus-v2").set(validPayload));

  // Verified admin cannot write unsafe javascript: URL
  await assertFails(
    adminDb.collection("apps").doc("rainyfocus-v2").set({
      ...validPayload,
      downloadUrl: "javascript:alert(1)",
    })
  );

  // Verified admin succeeds with valid payload
  await assertSucceeds(adminDb.collection("apps").doc("rainyfocus-v2").set(validPayload));

  // Public visitors can read and list studio apps
  await assertSucceeds(unauthDb.collection("apps").doc("rainyfocus-v2").get());
  await assertSucceeds(unauthDb.collection("apps").get());

  // Non-admin cannot delete
  await assertFails(aliceDb.collection("apps").doc("rainyfocus-v2").delete());

  // Private admin_config node: only verified admin chamiduharshana613@gmail.com can read or write
  await assertFails(unauthDb.collection("admin_config").doc("studio_meta").get());
  await assertFails(aliceDb.collection("admin_config").doc("studio_meta").set({ note: "blocked" }));
  await assertSucceeds(adminDb.collection("admin_config").doc("studio_meta").set({ note: "authorized", updatedAt: past }));
  await assertSucceeds(adminDb.collection("admin_config").doc("studio_meta").get());
  await assertFails(aliceDb.collection("admin_config").doc("studio_meta").get());
});

