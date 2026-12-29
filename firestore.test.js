const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_001";
const BOB = "bob_uid_002";
const CHARLIE = "charlie_uid_003";
const ADMIN_EMAIL = "mdoyasimmia12434@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowMinus(ms = 2000) {
  return new Date(Date.now() - ms);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE).get());
  await assertFails(db.collection("directory").where("discoverable", "==", true).get());
  await assertFails(db.collection("chats").where("participantUids", "array-contains", ALICE).get());
  await assertFails(db.collection("calls").where("participantUids", "array-contains", ALICE).get());
  await assertFails(db.collection("reports").where("reporterUid", "==", ALICE).get());
});

test("UserPrivate: owner create/update works; cross-user PII read and role escalation fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = nowMinus(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).set({
      userId: ALICE,
      displayName: "Alice Rahman",
      handle: "alice_r",
      email: "alice@example.com",
      phoneNumber: "+8801711000001",
      countryCode: "+880",
      role: "user",
      accountStatus: "active",
      discoverable: true,
      online: true,
      lastSeen: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Self-promotion to admin denied
  await assertFails(
    bobDb.collection("users").doc(BOB).set({
      userId: BOB,
      displayName: "Bob",
      handle: "bob_user",
      countryCode: "+1",
      role: "admin",
      accountStatus: "active",
      discoverable: true,
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user PII read denied
  await assertFails(bobDb.collection("users").doc(ALICE).get());

  // Owner cannot mutate role or accountStatus
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      role: "admin",
      updatedAt: nowMinus(1000),
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).update({
      bio: "Hello from Dhaka",
      updatedAt: nowMinus(1000),
    })
  );
});

test("Directory: filtered discoverable query succeeds; unfiltered query fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = nowMinus(5000);

  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE).set({
      userId: ALICE,
      displayName: "Alice Rahman",
      handle: "alice_r",
      countryCode: "+880",
      discoverable: true,
      online: true,
      lastSeen: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("directory").where("discoverable", "==", true).get());
  await assertFails(bobDb.collection("directory").get());
});

test("Chats & Messages: strictly isolated to the 2 participant UIDs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const chatId = [ALICE, BOB].sort().join("_");
  const pair = [ALICE, BOB].sort();
  const ts = nowMinus(3000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      participantUids: pair,
      participantNames: { [ALICE]: "Alice", [BOB]: "Bob" },
      lastMessageText: "Salam!",
      lastMessageType: "text",
      lastSenderUid: ALICE,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").set({
      chatId,
      senderUid: ALICE,
      participantUids: pair,
      type: "text",
      text: "Salam!",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages")
      .where("participantUids", "array-contains", BOB).get()
  );

  await assertFails(charlieDb.collection("chats").doc(chatId).get());
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages")
      .where("participantUids", "array-contains", CHARLIE).get()
  );
});

test("Calls signaling & terminal status lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const pair = [ALICE, BOB].sort();
  const ts = nowMinus(3000);

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerUid: ALICE,
      calleeUid: BOB,
      participantUids: pair,
      callerName: "Alice",
      calleeName: "Bob",
      callType: "video",
      status: "ringing",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      offerSdp: "v=0...",
      updatedAt: nowMinus(1000),
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      answerSdp: "v=0...",
      status: "accepted",
      updatedAt: nowMinus(500),
    })
  );

  await assertFails(
    charlieDb.collection("calls").doc("call_1").get()
  );

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      status: "ended",
      durationSeconds: 42,
      updatedAt: nowMinus(200),
    })
  );

  // Terminal state lock blocks subsequent participant updates
  await assertFails(
    bobDb.collection("calls").doc("call_1").update({
      status: "accepted",
      updatedAt: nowMinus(100),
    })
  );
});

test("Admin email spoofing rejected; verified admin can moderate reports", async () => {
  const reporterDb = testEnv.authenticatedContext(ALICE).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const verifiedAdminDb = testEnv.authenticatedContext("admin_uid", {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const ts = nowMinus(3000);

  await assertSucceeds(
    reporterDb.collection("reports").doc("rep_1").set({
      reporterUid: ALICE,
      reportedUid: BOB,
      reason: "Spam messages",
      status: "open",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(spoofedAdminDb.collection("reports").get());
  await assertSucceeds(verifiedAdminDb.collection("reports").get());
  await assertSucceeds(
    verifiedAdminDb.collection("reports").doc("rep_1").update({
      status: "reviewed",
      updatedAt: nowMinus(1000),
    })
  );
});

test("Hardened v2 rules: invalid chatId pair, suspended user, and spoofed ICE candidate denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const adminDb = testEnv.authenticatedContext("admin_uid", {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const pair = [ALICE, BOB].sort();
  const ts = nowMinus(3000);

  // Mismatched chatId pair is rejected
  await assertFails(
    aliceDb.collection("chats").doc("fake_chat_id").set({
      participantUids: pair,
      participantNames: { [ALICE]: "Alice", [BOB]: "Bob" },
      lastMessageText: "Hi",
      lastMessageType: "text",
      lastSenderUid: ALICE,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // ICE candidate referencing non-existent call is rejected
  await assertFails(
    aliceDb.collection("calls").doc("missing_call").collection("candidates").doc("c1").set({
      callId: "missing_call",
      senderUid: ALICE,
      participantUids: pair,
      sdpMLineIndex: 0,
      sdp: "candidate:1234",
      createdAt: ts,
    })
  );

  // Suspended user cannot create new chats or calls
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).set({
      userId: ALICE,
      displayName: "Alice",
      handle: "alice_v2",
      countryCode: "+880",
      role: "user",
      accountStatus: "active",
      discoverable: true,
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE).update({
      accountStatus: "suspended",
      updatedAt: nowMinus(1000),
    })
  );
  const validChatId = pair.join("_");
  await assertFails(
    aliceDb.collection("chats").doc(validChatId).set({
      participantUids: pair,
      participantNames: { [ALICE]: "Alice", [BOB]: "Bob" },
      lastMessageText: "Blocked",
      lastMessageType: "text",
      lastSenderUid: ALICE,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("calls").doc("sus_call").set({
      callerUid: ALICE,
      calleeUid: BOB,
      participantUids: pair,
      callerName: "Alice",
      calleeName: "Bob",
      callType: "voice",
      status: "ringing",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Active user can still create a valid ICE candidate for an existing call
  await assertSucceeds(
    bobDb.collection("calls").doc("valid_call").set({
      callerUid: BOB,
      calleeUid: ALICE,
      participantUids: pair,
      callerName: "Bob",
      calleeName: "Alice",
      callType: "voice",
      status: "ringing",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("valid_call").collection("candidates").doc("c_ok").set({
      callId: "valid_call",
      senderUid: BOB,
      participantUids: pair,
      sdpMLineIndex: 0,
      sdp: "candidate:5678",
      createdAt: ts,
    })
  );
});
