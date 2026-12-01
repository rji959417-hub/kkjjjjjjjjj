const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_runner_1";
const BOB_UID = "bob_runner_2";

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

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated user: denied on profiles, progress, and leaderboards", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("level_progress").get()
  );
  await assertFails(
    unauthDb
      .collection("leaderboards")
      .doc("level_1")
      .collection("entries")
      .where("visibility", "==", "public")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("leaderboards")
      .doc("level_1")
      .collection("entries")
      .doc(ALICE_UID)
      .set({
        userId: ALICE_UID,
        levelId: "level_1",
        playerName: "Hacker",
        runnerSkinIndex: 0,
        score: 9999,
        distanceMeters: 450,
        stars: 3,
        maxCombo: 25,
        visibility: "public",
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
});

test("UserProfile: owner create, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      playerName: "Alice",
      runnerSkinIndex: 1,
      highestUnlockedLevel: 1,
      totalRuns: 0,
      totalMeters: 0,
      bestEndlessScore: 0,
      soundEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject ghost field
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      playerName: "Bob",
      runnerSkinIndex: 0,
      highestUnlockedLevel: 1,
      totalRuns: 0,
      totalMeters: 0,
      bestEndlessScore: 0,
      soundEnabled: true,
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid progress update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      highestUnlockedLevel: 2,
      totalRuns: 1,
      totalMeters: 450,
      bestEndlessScore: 0,
      updatedAt: pastDate(1000),
    })
  );

  // Reject regression on highestUnlockedLevel or createdAt tamper
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      highestUnlockedLevel: 1,
      totalRuns: 2,
      totalMeters: 500,
      bestEndlessScore: 0,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      playerName: "Pwned",
      updatedAt: pastDate(500),
    })
  );
});

test("LevelProgress: owner subcollection create, list, monotonic update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .doc("level_1")
      .set({
        levelId: "level_1",
        bestScore: 1850,
        bestDistanceMeters: 450,
        stars: 2,
        completed: true,
        attempts: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .doc("level_1")
      .update({
        bestScore: 2400,
        bestDistanceMeters: 450,
        stars: 3,
        completed: true,
        attempts: 2,
        updatedAt: pastDate(1000),
      })
  );

  // Reject cross-user list/read/write
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .doc("level_1")
      .get()
  );
});

test("LeaderboardEntry: public filtered query succeeds, unfiltered fails, monotonic personal best", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  // Alice submits personal best
  await assertSucceeds(
    aliceDb
      .collection("leaderboards")
      .doc("level_1")
      .collection("entries")
      .doc(ALICE_UID)
      .set({
        userId: ALICE_UID,
        levelId: "level_1",
        playerName: "Alice",
        runnerSkinIndex: 2,
        score: 2400,
        distanceMeters: 450,
        stars: 3,
        maxCombo: 14,
        visibility: "public",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Bob submits personal best
  await assertSucceeds(
    bobDb
      .collection("leaderboards")
      .doc("level_1")
      .collection("entries")
      .doc(BOB_UID)
      .set({
        userId: BOB_UID,
        levelId: "level_1",
        playerName: "Bob",
        runnerSkinIndex: 0,
        score: 1900,
        distanceMeters: 450,
        stars: 2,
        maxCombo: 9,
        visibility: "public",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Filtered query matching Kotlin LeaderboardRepository succeeds
  await assertSucceeds(
    aliceDb
      .collection("leaderboards")
      .doc("level_1")
      .collection("entries")
      .where("visibility", "==", "public")
      .limit(100)
      .get()
  );

  // Unfiltered list query MUST be rejected
  await assertFails(
    aliceDb
      .collection("leaderboards")
      .doc("level_1")
      .collection("entries")
      .get()
  );

  // Alice updates her own score upward
  await assertSucceeds(
    aliceDb
      .collection("leaderboards")
      .doc("level_1")
      .collection("entries")
      .doc(ALICE_UID)
      .update({
        playerName: "AlicePro",
        runnerSkinIndex: 3,
        score: 3100,
        distanceMeters: 450,
        stars: 3,
        maxCombo: 19,
        updatedAt: pastDate(1000),
      })
  );

  // Reject lower score overwrite
  await assertFails(
    aliceDb
      .collection("leaderboards")
      .doc("level_1")
      .collection("entries")
      .doc(ALICE_UID)
      .update({
        playerName: "AlicePro",
        runnerSkinIndex: 3,
        score: 100,
        distanceMeters: 100,
        stars: 1,
        maxCombo: 2,
        updatedAt: pastDate(500),
      })
  );

  // Reject Bob overwriting Alice's leaderboard entry
  await assertFails(
    bobDb
      .collection("leaderboards")
      .doc("level_1")
      .collection("entries")
      .doc(ALICE_UID)
      .update({
        playerName: "Bob",
        runnerSkinIndex: 0,
        score: 9999,
        distanceMeters: 450,
        stars: 3,
        maxCombo: 20,
        updatedAt: pastDate(500),
      })
  );

  // Reject future timestamp tampering
  await assertFails(
    bobDb
      .collection("leaderboards")
      .doc("endless")
      .collection("entries")
      .doc(BOB_UID)
      .set({
        userId: BOB_UID,
        levelId: "endless",
        playerName: "Bob",
        runnerSkinIndex: 0,
        score: 5000,
        distanceMeters: 1200,
        stars: 3,
        maxCombo: 30,
        visibility: "public",
        createdAt: new Date(Date.now() + 120000),
        updatedAt: new Date(Date.now() + 120000),
      })
  );
});
