const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_director_123";
const BOB_UID = "bob_director_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    title: "Neon Rain",
    synopsis: "A detective searches a flooded megacity.",
    rawStoryText: "INT. SUBWAY STATION - NIGHT\nRain drips through cracked concrete.",
    creativeDirection: "Anamorphic 35mm neo-noir",
    genre: "Sci-Fi Noir",
    audience: "General Adult",
    visualStyle: "CINEMATIC",
    aspectRatio: "16:9",
    targetDurationSec: 120,
    frameGranularity: 3,
    scenesCount: 1,
    framesCount: 2,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validScenePayload(userId, projectId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    projectId,
    orderIndex: 0,
    sceneNumber: 1,
    title: "Subway Arrival",
    summary: "Elena enters the flooded platform.",
    locationName: "Sector 7 Subway",
    timeOfDay: "Night",
    emotionalTone: "Tense mystery",
    transitionToNext: "Dissolve",
    soundNotes: "Distant train hum and rain drip",
    durationEstimateSec: 15,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validFramePayload(userId, projectId, sceneId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    projectId,
    sceneId,
    frameNumber: 1,
    orderIndex: 0,
    shotTitle: "Establishing Platform",
    shotDescription: "Wide shot of neon reflections on ankle-deep water.",
    dialogue: "ELENA (V.O.): The city never dried out.",
    cameraAngle: "LOW_ANGLE",
    cameraMovement: "DOLLY_IN",
    shotType: "WIDE",
    lighting: "Cyan and amber neon rim light",
    composition: "Rule of thirds, leading rails",
    imagePrompt: "Cinematic wide shot, flooded neon subway platform, rain",
    videoPrompt: "Slow dolly forward across reflective water",
    durationSec: 5,
    imageApproved: false,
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write StoryForge projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/projects/proj_1`).set(validProjectPayload(ALICE_UID))
  );
});

test("Owner can create, list, partially update, and delete StoryForge projects", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const projRef = aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`);

  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());

  await assertSucceeds(
    projRef.update({
      title: "Neon Rain: Director's Cut",
      scenesCount: 4,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt cannot be modified
  await assertFails(
    projRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // @DocumentId `id` field and ghost fields are rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_2`).set(
      validProjectPayload(ALICE_UID, { id: "proj_2" })
    )
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_3`).set(
      validProjectPayload(ALICE_UID, { isAdmin: true })
    )
  );
  // Future timestamp rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_4`).set(
      validProjectPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );

  await assertSucceeds(projRef.delete());
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's project and subcollections", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.doc(`users/${ALICE_UID}/projects/proj_1`).set(validProjectPayload(ALICE_UID));
    await db.doc(`users/${ALICE_UID}/projects/proj_1/scenes/scene_1`).set(
      validScenePayload(ALICE_UID, "proj_1")
    );
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/projects/proj_1`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/projects/proj_1`).update({ title: "Hijacked" })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/projects/proj_1/scenes/scene_1`).get());
});

test("Owner can manage scenes, frames, characters, and locations under an existing project", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Orphaned scene without parent project must fail
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/missing_proj/scenes/scene_1`).set(
      validScenePayload(ALICE_UID, "missing_proj")
    )
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`).set(validProjectPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1/scenes/scene_1`).set(
      validScenePayload(ALICE_UID, "proj_1")
    )
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1/frames/frame_1`).set(
      validFramePayload(ALICE_UID, "proj_1", "scene_1")
    )
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1/frames/frame_1`).update({
      imageApproved: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const now = new Date(Date.now() - 2000);
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1/characters/char_1`).set({
      userId: ALICE_UID,
      projectId: "proj_1",
      name: "Elena Vance",
      appearance: "Sharp features, silver-streaked dark bob",
      ageRange: "30s",
      clothing: "Weathered charcoal trench coat",
      personality: "Observant, relentless",
      relationships: "Former partner of Marcus",
      approved: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1/locations/loc_1`).set({
      userId: ALICE_UID,
      projectId: "proj_1",
      name: "Sector 7 Subway",
      architecture: "Brutalist concrete vault with rusted turnstiles",
      weather: "Dripping subterranean condensation",
      lighting: "Flickering cyan fluorescent tubes",
      timeOfDay: "Night",
      recurringDetails: "Flooded tracks, holographic transit map",
      approved: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});
