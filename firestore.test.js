const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_commander_1";
const BOB_UID = "bob_commander_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validSavedGamePayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    title: "Somme Sector · Day 1 Dawn",
    summaryLine: "Day 1 · 08:00 Dawn · A 54 VP vs B 54 VP",
    mode: "SOLO_VS_AI",
    scenario: "STANDARD_ATTRITION",
    day: 1,
    cycleIndex: 0,
    phase: "OCCUPATION",
    activeOrderSlot: 0,
    remainingMp: 12,
    remainingExcavations: 6,
    turnOrderIndices: [0, 1],
    players: [
      { id: 0, teamId: 0, name: "Allied Command", stagingEdge: "SOUTH", aiControlled: false },
      { id: 1, teamId: 1, name: "Field Marshal AI", stagingEdge: "NORTH", aiControlled: true },
    ],
    modifiedTiles: [
      { q: -1, r: 0, terrain: "RUINS", hasBarbedWire: false, isCentralStrategic: true },
    ],
    units: [
      { id: "p0_sq1", playerId: 0, teamId: 0, label: "Sq-1", sniper: false, strength: 6, hasPos: false },
    ],
    flares: [],
    teamPools: [
      { teamId: 0, artilleryMarkers: 1, flaresRemaining: 0, bonusVp: 0 },
      { teamId: 1, artilleryMarkers: 1, flaresRemaining: 0, bonusVp: 0 },
    ],
    artilleryFiredTeams: [],
    wreckageRecovered: false,
    hasWreckageHex: false,
    woundedTokens: [],
    pendingWoundedPlacementTeams: [],
    truceActive: false,
    gameOver: false,
    gameOverReason: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write savedGames", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("savedGames").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("savedGames").doc("save_1").set(validSavedGamePayload())
  );
});

test("Authenticated owner can create, list, overwrite/update, and delete saved game", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("savedGames").doc("save_somme_1");
  const initial = validSavedGamePayload();

  await assertSucceeds(ref.set(initial));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("savedGames").orderBy("updatedAt", "desc").get());

  // Update mutable fields while preserving createdAt
  await assertSucceeds(
    ref.update({
      title: "Somme Sector · Day 2 Noon",
      day: 2,
      cycleIndex: 7,
      phase: "ACTION",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user access to another commander's savedGames is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).collection("savedGames").doc("bob_save").set(validSavedGamePayload());
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("savedGames").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("savedGames").doc("bob_save").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("savedGames").doc("bob_save").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("savedGames").doc("bob_save").delete());
});

test("Shadow fields, extra id field, invalid enums, and future timestamps are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("savedGames");

  // Extra @DocumentId 'id' field forbidden
  await assertFails(col.doc("bad_id_field").set(validSavedGamePayload({ id: "bad_id_field" })));

  // Shadow ghost field forbidden
  await assertFails(col.doc("shadow_field").set(validSavedGamePayload({ isAdmin: true })));

  // Invalid scenario enum
  await assertFails(col.doc("bad_enum").set(validSavedGamePayload({ scenario: "NUCLEAR_WAR" })));

  // Oversized title > 80 chars
  await assertFails(col.doc("long_title").set(validSavedGamePayload({ title: "A".repeat(81) })));

  // Future timestamp rejected
  await assertFails(
    col.doc("future_ts").set(validSavedGamePayload({ createdAt: new Date(Date.now() + 60000) }))
  );
});
