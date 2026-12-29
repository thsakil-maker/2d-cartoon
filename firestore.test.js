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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(userId, now) {
  return {
    userId,
    title: "Echoes of Neon Kyoto",
    logline: "A courier uncovers a memory vault buried beneath rain-soaked rooftops.",
    script: "INT. ROOFTOP - NIGHT. Rain pours as Ren activates the lantern beacon.",
    genre: "Cyberpunk Noir",
    artStyle: "2.5D Anime Cinema",
    voiceLanguage: "English",
    voiceGender: "Dual-Cast",
    musicMood: "Synthwave Pulse",
    targetDurationSec: 60,
    resolution: "1080p",
    fps: 60,
    codec: "H.264",
    status: "ready",
    characters: [
      {
        id: "char_1",
        name: "Ren",
        role: "Protagonist",
        age: "24",
        height: "178cm",
        bodyShape: "Lean athletic",
        face: "Sharp jawline, amber eyes",
        hair: "Wet obsidian swept fringe",
        clothes: "Matte graphite rain trench with cyan collar seam",
        accessories: "Brass lantern compass",
        voiceTone: "Calm, urgent",
        expressionProfile: "Subtle furrowed brow, steady gaze",
        movementProfile: "Deliberate crouch, swift sprint",
        lipSyncStyle: "Natural cinematic cadence",
        accentColorHex: "#F5A623",
        localPortraitKey: "",
      },
    ],
    environments: [
      {
        id: "env_1",
        name: "Rain-Slick Rooftop",
        description: "Layered slate tiles overlooking glowing amber towers.",
        lighting: "Rim amber moonlight and cyan mist",
        weather: "Heavy rain",
        paletteHex: "#0B1220",
        localBgKey: "",
      },
    ],
    scenes: [
      {
        id: "scene_1",
        sceneNumber: 1,
        title: "The Beacon",
        summary: "Ren opens the vault signal under storm clouds.",
        environmentId: "env_1",
        mood: "Suspense",
        transitionOut: "Cross dissolve",
        shots: [
          {
            id: "shot_1",
            shotNumber: 1,
            sceneNumber: 1,
            title: "Establishing Skyline",
            durationSec: 6,
            cameraShotType: "Drone Shot",
            cameraMovement: "Crane",
            parallaxDepth: "Deep 4-Plane",
            lighting: "Twilight cyan shafts with amber rim",
            weatherFx: "Rain",
            particles: "Mist, Rain streaks",
            clothHairPhysics: "Strong wind billowing trench coat",
            characterIds: ["char_1"],
            actionDirection: "Ren steps to the ledge and breathes out mist.",
            facialExpression: "Focused resolve",
            eyeMovement: "Scans horizon left to right",
            handGesture: "Lifts brass lantern compass",
            locomotion: "walking",
            dialogueSpeaker: "Ren",
            dialogueText: "The signal held through the storm.",
            emotion: "Determined",
            subtitleText: "The signal held through the storm.",
            sfxTags: ["Rain", "Wind", "Footsteps"],
            musicCue: "Low synth pulse rises",
            imagePrompt: "2.5D anime cinema wide drone shot of wet cyberpunk rooftop",
            transitionIn: "Fade from black",
            localFrameKey: "",
          },
        ],
      },
    ],
    createdAt: now,
    updatedAt: now,
  };
}

function validExportPayload(userId, projectId, now) {
  return {
    userId,
    projectId,
    projectTitle: "Echoes of Neon Kyoto",
    fileName: "echoes_of_neon_kyoto_1080p.mp4",
    mediaStoreUri: "content://media/external/video/media/42",
    resolution: "1080p",
    width: 1920,
    height: 1080,
    fps: 60,
    durationSec: 60,
    fileSizeBytes: 12456789,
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

test("Unauthenticated users cannot read or write projects or exports", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(validProjectPayload(ALICE_UID, now))
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("exports").doc("exp_1").set(validExportPayload(ALICE_UID, "proj_1", now))
  );
});

test("Owner can create, list (empty & non-empty), update, and delete MovieProject", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = db.collection("users").doc(ALICE_UID).collection("projects");
  const past = new Date(Date.now() - 5000);
  const later = new Date(Date.now() - 1000);

  await assertSucceeds(col.get());
  await assertSucceeds(col.doc("proj_1").set(validProjectPayload(ALICE_UID, past)));
  await assertSucceeds(col.doc("proj_1").get());
  await assertSucceeds(col.orderBy("updatedAt", "desc").get());
  await assertSucceeds(
    col.doc("proj_1").update({
      title: "Echoes of Neon Kyoto — Director's Cut",
      status: "exported",
      updatedAt: later,
    })
  );
  // Reject immutable createdAt modification
  await assertFails(
    col.doc("proj_1").update({
      createdAt: later,
      updatedAt: later,
    })
  );
  // Reject ghost field
  await assertFails(
    col.doc("proj_2").set({
      ...validProjectPayload(ALICE_UID, past),
      isAdmin: true,
    })
  );
  // Reject @DocumentId `id` field
  await assertFails(
    col.doc("proj_3").set({
      ...validProjectPayload(ALICE_UID, past),
      id: "proj_3",
    })
  );
  // Reject tampered future timestamp
  await assertFails(
    col.doc("proj_4").set({
      ...validProjectPayload(ALICE_UID, new Date(Date.now() + 60000)),
    })
  );
  await assertSucceeds(col.doc("proj_1").delete());
});

test("Cross-user access to projects and exports is denied", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").set(validProjectPayload(BOB_UID, past));
    await adminDb.collection("users").doc(BOB_UID).collection("exports").doc("bob_exp").set(validExportPayload(BOB_UID, "bob_proj", past));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("exports").doc("bob_exp").get());
});

test("Owner can manage ExportRecord documents with schema bounds", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = db.collection("users").doc(ALICE_UID).collection("exports");
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(col.doc("exp_1").set(validExportPayload(ALICE_UID, "proj_1", past)));
  await assertSucceeds(col.orderBy("createdAt", "desc").get());
  await assertFails(
    col.doc("exp_bad").set({
      ...validExportPayload(ALICE_UID, "proj_1", past),
      resolution: "8k",
    })
  );
  await assertFails(
    col.doc("exp_1").update({
      projectId: "proj_other",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(col.doc("exp_1").delete());
});
