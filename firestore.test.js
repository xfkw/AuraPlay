const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user cannot read or write any AuraPlay collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("cloudFavorites").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("cloudFavorites").doc("fav_1").set({
      userId: ALICE_UID,
      title: "Unauthorized Track",
      artist: "Unknown",
      album: "Local",
      mediaType: "AUDIO",
      sourceLabel: "Local",
      durationMs: 180000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("cloudSources").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("aiNotes").get()
  );
});

test("Owner can list empty subcollections, create, update, and delete cloudFavorites", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const favCol = aliceDb.collection("users").doc(ALICE_UID).collection("cloudFavorites");

  await assertSucceeds(favCol.get());

  await assertSucceeds(
    favCol.doc("fav_track_1").set({
      userId: ALICE_UID,
      title: "Midnight Jazz",
      artist: "Aura Quartet",
      album: "Night Sessions",
      mediaType: "AUDIO",
      sourceLabel: "本地音乐",
      durationMs: 245000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(favCol.orderBy("updatedAt", "desc").get());

  await assertSucceeds(
    favCol.doc("fav_track_1").update({
      title: "Midnight Jazz (Remastered)",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    favCol.doc("fav_track_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow/ghost field or @DocumentId `id` field
  await assertFails(
    favCol.doc("fav_track_2").set({
      id: "fav_track_2",
      userId: ALICE_UID,
      title: "Bad Doc",
      artist: "Artist",
      album: "Album",
      mediaType: "AUDIO",
      sourceLabel: "Local",
      durationMs: 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    favCol.doc("fav_track_3").set({
      userId: ALICE_UID,
      title: "Future Track",
      artist: "Artist",
      album: "Album",
      mediaType: "AUDIO",
      sourceLabel: "Local",
      durationMs: 1000,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(favCol.doc("fav_track_1").delete());
});

test("Owner can CRUD cloudSources with optional templates omitted or provided", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const srcCol = aliceDb.collection("users").doc(ALICE_UID).collection("cloudSources");

  await assertSucceeds(
    srcCol.doc("src_radio_1").set({
      userId: ALICE_UID,
      name: "Radio Browser",
      sourceType: "JSON_API",
      endpointUrl: "https://de1.api.radio-browser.info/json/stations/search?name={query}",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    srcCol.doc("src_lx_2").set({
      userId: ALICE_UID,
      name: "My LX Manifest",
      sourceType: "LX_MANIFEST",
      endpointUrl: "https://example.com/api/search?q={query}",
      playUrlTemplate: "https://example.com/api/url?id={id}&quality={quality}",
      lyricUrlTemplate: "https://example.com/api/lrc?id={id}",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid sourceType enum
  await assertFails(
    srcCol.doc("src_invalid").set({
      userId: ALICE_UID,
      name: "Invalid",
      sourceType: "ARBITRARY_JS",
      endpointUrl: "https://example.com/script.js",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Owner can CRUD aiNotes and cross-user access is strictly blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const aliceNotes = aliceDb.collection("users").doc(ALICE_UID).collection("aiNotes");

  await assertSucceeds(
    aliceNotes.doc("note_1").set({
      userId: ALICE_UID,
      trackTitle: "Clair de Lune",
      promptType: "INSIGHT",
      promptText: "解读这首曲子的情绪和氛围",
      responseText: "这首钢琴曲以柔和的琶音营造出静谧月光般的流动感。",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read/list/write/delete must all fail
  const bobRefToAlice = bobDb.collection("users").doc(ALICE_UID).collection("aiNotes");
  await assertFails(bobRefToAlice.get());
  await assertFails(bobRefToAlice.doc("note_1").get());
  await assertFails(
    bobRefToAlice.doc("note_1").update({
      responseText: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobRefToAlice.doc("note_1").delete());

  // Identity spoofing inside Bob's own path must fail
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("aiNotes").doc("spoof_1").set({
      userId: ALICE_UID,
      trackTitle: "Spoof",
      promptType: "CUSTOM",
      promptText: "Test",
      responseText: "Test",
      createdAt: created,
      updatedAt: created,
    })
  );
});
