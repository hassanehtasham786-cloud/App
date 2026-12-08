const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_anim_1";
const BOB_UID = "bob_anim_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validBiblePayload(uid, now = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    title: "Cyber Ronin Episode 1",
    scriptText: "Hero faces the shadow villain on a neon rooftop.",
    animeStyle: "High-contrast 90s cel-shaded anime",
    heroDescription: "Spiky silver hair, red scarf, cyan katana",
    villainDescription: "Obsidian armor, glowing violet visor",
    settingDescription: "Rainy neon Tokyo rooftop at midnight",
    fps: 12,
    targetTotalFrames: 1000,
    keyframeCount: 24,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read, list, or write aiStoryBibles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("aiStoryBibles").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("aiStoryBibles").doc("bible_1").set(
      validBiblePayload(ALICE_UID)
    )
  );
});

test("Owner can create, list, partially update, and delete aiStoryBibles up to 1000 frames", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("aiStoryBibles").doc("bible_1");

  await assertSucceeds(ref.set(validBiblePayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("aiStoryBibles").get());

  await assertSucceeds(
    ref.update({
      title: "Cyber Ronin Director Cut",
      targetTotalFrames: 960,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Rejects DocumentId field, ghost keys, future timestamps, and out-of-range bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("aiStoryBibles");

  await assertFails(col.doc("bad_id").set({ id: "bad_id", ...validBiblePayload(ALICE_UID) }));
  await assertFails(col.doc("bad_ghost").set({ ...validBiblePayload(ALICE_UID), isAdmin: true }));
  await assertFails(col.doc("bad_fps").set({ ...validBiblePayload(ALICE_UID), fps: 120 }));
  await assertFails(col.doc("bad_frames").set({ ...validBiblePayload(ALICE_UID), targetTotalFrames: 1200 }));
  await assertFails(col.doc("bad_batch").set({ ...validBiblePayload(ALICE_UID), keyframeCount: 30 }));
  await assertFails(
    col.doc("bad_time").set(validBiblePayload(ALICE_UID, new Date(Date.now() + 60000)))
  );
});

test("Rejects immutable createdAt/userId update and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceRef = aliceDb.collection("users").doc(ALICE_UID).collection("aiStoryBibles").doc("bible_1");

  await assertSucceeds(aliceRef.set(validBiblePayload(ALICE_UID)));

  await assertFails(
    aliceRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  const bobTarget = bobDb.collection("users").doc(ALICE_UID).collection("aiStoryBibles").doc("bible_1");
  await assertFails(bobTarget.get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("aiStoryBibles").get());
  await assertFails(bobTarget.update({ title: "Hijacked", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(bobTarget.delete());
});
