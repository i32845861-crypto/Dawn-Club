const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function makeUserProfile(uid, ts = pastDate()) {
  return {
    userId: uid,
    displayName: "Alice Dawn",
    avatarInitials: "AD",
    bedtimeHour: 22,
    bedtimeMinute: 30,
    wakeHour: 6,
    wakeMinute: 30,
    sleepingNow: false,
    lastSleepStartMillis: 0,
    lastWakeUpMillis: 0,
    currentStreak: 3,
    bestStreak: 5,
    totalWakeAttempts: 4,
    onTimeWakeCount: 3,
    consistencyScore: 425,
    preferredToneName: "Sunrise Chime",
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeAlarm(uid, ts = pastDate()) {
  return {
    userId: uid,
    label: "Morning Run",
    hour: 6,
    minute: 30,
    enabled: true,
    repeatDays: [1, 2, 3, 4, 5],
    soundType: "CUSTOM_MP3",
    soundName: "sunrise_beat.mp3",
    soundUri: "/data/user/0/app/files/alarm_tones/sunrise_beat.mp3",
    vibrate: true,
    linkedRoomId: "",
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeSleepLog(uid, ts = pastDate()) {
  return {
    userId: uid,
    dateKey: "2026-12-06",
    sleepStartMillis: Date.now() - 8 * 3600 * 1000,
    targetWakeMillis: Date.now() - 60000,
    actualWakeMillis: Date.now() - 30000,
    sleepDurationMinutes: 480,
    onTime: true,
    roomId: "room_morning_1",
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeLeaderboardEntry(uid, ts = pastDate()) {
  return {
    userId: uid,
    displayName: "Alice Dawn",
    avatarInitials: "AD",
    publicVisible: true,
    currentStreak: 3,
    bestStreak: 5,
    onTimeRate: 75,
    onTimeWakeCount: 3,
    totalWakeAttempts: 4,
    consistencyScore: 425,
    lastStatus: "AWAKE",
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeRoom(creatorId, roomType = "CHALLENGE", ts = pastDate()) {
  return {
    creatorId,
    creatorName: "Alice Dawn",
    title: roomType === "DUEL" ? "6 AM Wake-Up Duel" : "5:30 AM Sunrise Club",
    description: "No snoozing allowed!",
    roomType,
    inviteCode: roomType === "DUEL" ? "DUEL99" : "DAWN42",
    targetHour: 6,
    targetMinute: 0,
    graceMinutes: 10,
    status: "ACTIVE",
    openToJoin: true,
    memberUids: [creatorId],
    memberCount: 1,
    wokeUpCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeRoomMember(uid, roomId, ts = pastDate()) {
  return {
    userId: uid,
    roomId,
    displayName: uid === ALICE_UID ? "Alice Dawn" : "Bob Rise",
    avatarInitials: uid === ALICE_UID ? "AD" : "BR",
    status: "READY",
    sleepStartMillis: 0,
    wokeUpMillis: 0,
    onTimeToday: false,
    currentStreak: 3,
    onTimeRate: 80,
    visibleToRoom: true,
    createdAt: ts,
    updatedAt: ts,
  };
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

test("Unauthenticated users are denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(makeUserProfile(ALICE_UID)));
  await assertFails(db.collection("leaderboard").where("publicVisible", "==", true).get());
  await assertFails(db.collection("rooms").where("openToJoin", "==", true).get());
  await assertFails(db.collection("rooms").doc("r1").collection("members").where("visibleToRoom", "==", true).get());
});

test("User profile: owner create/update succeeds; cross-user, ghost fields, and future timestamps fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(makeUserProfile(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      sleepingNow: true,
      lastSleepStartMillis: Date.now(),
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastDate(500) }));

  // Immutable createdAt mutation denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Ghost field & future timestamp denied
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...makeUserProfile(BOB_UID),
      isAdmin: true,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set(makeUserProfile(BOB_UID, new Date(Date.now() + 60000)))
  );
});

test("Alarms and sleepLogs subcollections: owner CRUD & empty list succeed; cross-user fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Empty subcollection list succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("alarms").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("sleepLogs").get());

  // Create & partial update alarm
  const alarmRef = aliceDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_1");
  await assertSucceeds(alarmRef.set(makeAlarm(ALICE_UID)));
  await assertSucceeds(alarmRef.update({ enabled: false, updatedAt: pastDate(1000) }));

  // Invalid soundType denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_bad").set({
      ...makeAlarm(ALICE_UID),
      soundType: "INVALID_TYPE",
    })
  );

  // Create sleep log
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sleepLogs").doc("log_1").set(makeSleepLog(ALICE_UID))
  );

  // Cross-user denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("alarms").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sleepLogs").get());
});

test("Global leaderboard: filtered public query succeeds; unfiltered query and cross-user writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("leaderboard").doc(ALICE_UID).set(makeLeaderboardEntry(ALICE_UID)));
  await assertSucceeds(bobDb.collection("leaderboard").where("publicVisible", "==", true).get());
  await assertFails(bobDb.collection("leaderboard").get());
  await assertFails(
    bobDb.collection("leaderboard").doc(ALICE_UID).update({ currentStreak: 999, updatedAt: pastDate(500) })
  );
});

test("Challenge rooms & Wake-Up Duels: atomic create, join capacity, live member progress, and terminal locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  // Atomic batch create of a 1v1 DUEL room + Alice's member progress
  const duelId = "duel_room_1";
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("rooms").doc(duelId), makeRoom(ALICE_UID, "DUEL"));
  batch.set(aliceDb.collection("rooms").doc(duelId).collection("members").doc(ALICE_UID), makeRoomMember(ALICE_UID, duelId));
  await assertSucceeds(batch.commit());

  // Non-member cannot create member progress before joining
  await assertFails(
    bobDb.collection("rooms").doc(duelId).collection("members").doc(BOB_UID).set(makeRoomMember(BOB_UID, duelId))
  );

  // Bob discovers open rooms and joins the 1v1 duel atomically with his member progress
  await assertSucceeds(bobDb.collection("rooms").where("openToJoin", "==", true).get());
  await assertFails(bobDb.collection("rooms").get());

  const joinBatch = bobDb.batch();
  joinBatch.update(bobDb.collection("rooms").doc(duelId), {
    memberUids: [ALICE_UID, BOB_UID],
    memberCount: 2,
    openToJoin: false,
    updatedAt: pastDate(1000),
  });
  joinBatch.set(bobDb.collection("rooms").doc(duelId).collection("members").doc(BOB_UID), makeRoomMember(BOB_UID, duelId));
  await assertSucceeds(joinBatch.commit());

  // Charlie cannot join a full 1v1 DUEL (max 2 members and openToJoin=false)
  await assertFails(
    charlieDb.collection("rooms").doc(duelId).update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberCount: 3,
      updatedAt: pastDate(500),
    })
  );

  // Both Alice and Bob can query their rooms and inspect everyone's member progress in the room
  await assertSucceeds(aliceDb.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get());
  await assertSucceeds(bobDb.collection("rooms").where("memberUids", "array-contains", BOB_UID).get());
  await assertSucceeds(
    bobDb.collection("rooms").doc(duelId).collection("members").where("visibleToRoom", "==", true).get()
  );
  await assertFails(bobDb.collection("rooms").doc(duelId).collection("members").get());

  // Bob presses Sleep Now and updates his own live progress; cannot modify Alice's progress
  await assertSucceeds(
    bobDb.collection("rooms").doc(duelId).collection("members").doc(BOB_UID).update({
      status: "SLEEPING",
      sleepStartMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc(duelId).collection("members").doc(ALICE_UID).update({
      status: "SNOOZED",
      updatedAt: pastDate(500),
    })
  );

  // Alice marks duel COMPLETED -> terminal lock prevents any subsequent updates
  await assertSucceeds(
    aliceDb.collection("rooms").doc(duelId).update({
      status: "COMPLETED",
      openToJoin: false,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc(duelId).update({
      title: "Reopened Duel",
      updatedAt: pastDate(200),
    })
  );
});

test("Challenge room capacity: allows up to 50 competitors and rejects a 51st member", async () => {
  const roomId = "challenge_50_cap";
  const initial49 = [ALICE_UID, ...Array.from({ length: 48 }, (_, i) => `user_${i + 1}`)];

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("rooms").doc(roomId).set({
      ...makeRoom(ALICE_UID, "CHALLENGE"),
      memberUids: initial49,
      memberCount: 49,
      openToJoin: true,
    });
  });

  // 50th competitor (Bob) joins and closes openToJoin -> succeeds
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const join50Batch = bobDb.batch();
  join50Batch.update(bobDb.collection("rooms").doc(roomId), {
    memberUids: [...initial49, BOB_UID],
    memberCount: 50,
    openToJoin: false,
    updatedAt: pastDate(500),
  });
  join50Batch.set(
    bobDb.collection("rooms").doc(roomId).collection("members").doc(BOB_UID),
    makeRoomMember(BOB_UID, roomId)
  );
  await assertSucceeds(join50Batch.commit());

  // Even if openToJoin were true, a 51st competitor (Charlie) is rejected by the 50-member rule cap
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("rooms").doc(roomId).update({ openToJoin: true });
  });
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(
    charlieDb.collection("rooms").doc(roomId).update({
      memberUids: [...initial49, BOB_UID, CHARLIE_UID],
      memberCount: 51,
      openToJoin: false,
      updatedAt: pastDate(200),
    })
  );
});

test("Post-sleep screen time sync: valid seconds succeed; negative or > 86400 values fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(makeUserProfile(ALICE_UID)));

  // Valid update on user profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      sleepingNow: true,
      postSleepScreenTimeSec: 420,
      updatedAt: pastDate(500),
    })
  );

  // Invalid bounds rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      postSleepScreenTimeSec: -5,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      postSleepScreenTimeSec: 90000,
      updatedAt: pastDate(300),
    })
  );

  // Room member progress post-sleep screen time sync
  const roomId = "screen_time_room";
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("rooms").doc(roomId), makeRoom(ALICE_UID, "CHALLENGE"));
  batch.set(
    aliceDb.collection("rooms").doc(roomId).collection("members").doc(ALICE_UID),
    makeRoomMember(ALICE_UID, roomId)
  );
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).collection("members").doc(ALICE_UID).update({
      status: "SLEEPING",
      postSleepScreenTimeSec: 185,
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc(roomId).collection("members").doc(ALICE_UID).update({
      postSleepScreenTimeSec: -1,
      updatedAt: pastDate(100),
    })
  );
});


