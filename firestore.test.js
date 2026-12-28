const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_001";
const BOB_UID = "bob_user_002";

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

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Sayem",
    email: "sayem@example.com",
    nickname: "Janu",
    preferredStyle: "SWEET",
    preferredLanguage: "BANGLISH",
    voiceEnabled: true,
    voiceSpeed: 1.0,
    voicePitch: 1.15,
    voiceVolume: 0.9,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write any FARU AI data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(db.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("memories").get());
});

test("User profile: owner create, partial update, immutable guards, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get()); // list disabled

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredStyle: "ROMANTIC",
      voiceSpeed: 1.25,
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
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voicePitch: 1.0,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Out-of-range voice speed rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voiceSpeed: 4.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Conversations & messages: owner CRUD, @DocumentId guard, cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");

  // Empty list query succeeds without referencing resource.data
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );

  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Late night talk",
      lastMessagePreview: "Kemon acho?",
      style: "ROMANTIC",
      messageCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Extra `id` field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_bad").set({
      id: "conv_bad",
      userId: ALICE_UID,
      title: "Bad",
      lastMessagePreview: "Hi",
      style: "SWEET",
      messageCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial conversation update
  await assertSucceeds(
    convRef.update({
      lastMessagePreview: "Bhalo achi, tumi?",
      messageCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Message create & immutable update denial
  const msgRef = convRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "USER",
      text: "Hello Faru!",
      voiceMessage: true,
      emotionTag: "SWEET",
      hasImage: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(convRef.collection("messages").orderBy("createdAt").get());
  await assertFails(msgRef.update({ text: "Edited" }));

  // Bob cannot list/read Alice's conversations or messages
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").collection("messages").get());
});

test("Memories, documents, and generatedImages: owner access & validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 4000);

  // Memory CRUD
  const memRef = aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1");
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      title: "Favorite drink",
      content: "Loves iced coffee late at night",
      category: "FAVORITE",
      pinned: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(memRef.update({ pinned: false, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_bad").set({
      userId: ALICE_UID,
      title: "Bad category",
      content: "Should fail",
      category: "UNKNOWN",
      pinned: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Document summary
  const docRef = aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1");
  await assertSucceeds(
    docRef.set({
      userId: ALICE_UID,
      fileName: "notes.pdf",
      mimeType: "application/pdf",
      summary: "Key summary points",
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1").get());

  // Generated image record
  const imgRef = aliceDb.collection("users").doc(ALICE_UID).collection("generatedImages").doc("img_1");
  await assertSucceeds(
    imgRef.set({
      userId: ALICE_UID,
      prompt: "Glowing purple neon heart by a lake",
      aspectRatio: "SQUARE_1_1",
      localFileName: "faru_gen_001.png",
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("generatedImages").doc("img_bad").set({
      userId: ALICE_UID,
      prompt: "Bad ratio",
      aspectRatio: "ULTRA_99",
      localFileName: "x.png",
      createdAt: ts,
    })
  );
});
