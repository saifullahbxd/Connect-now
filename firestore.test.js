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
const ADMIN_UID = "admin_001";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function tsPast(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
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

test("Unauthenticated user: denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("publicProfiles").where("discoverable", "==", true).get());
  await assertFails(unauth.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("statuses").where("active", "==", true).get());
  await assertFails(unauth.collection("calls").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("reports").where("reporterId", "==", ALICE_UID).get());
});

test("Users PII isolation & anti-privilege escalation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  const validUserPayload = {
    uid: ALICE_UID,
    email: "alice@example.com",
    displayName: "Alice",
    showOnlineStatus: true,
    readReceiptsEnabled: true,
    notificationsEnabled: true,
    darkThemePreference: "dark",
    role: "user",
    suspended: false,
    createdAt: tsPast(5000),
    updatedAt: tsPast(5000),
  };

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Cross-user read/list/update blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: tsPast() }));

  // Self-elevation to admin or ghost field blocked
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ role: "admin", updatedAt: tsPast() }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ suspended: true, updatedAt: tsPast() }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ isVerified: true, updatedAt: tsPast() }));

  // Valid settings partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      showOnlineStatus: false,
      darkThemePreference: "light",
      updatedAt: tsPast(),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      showOnlineStatus: true,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Public profiles: discoverable query alignment and owner-only edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      handle: "alice_dev",
      bio: "Building on CONNECT NOW",
      online: true,
      showOnlineStatus: true,
      readReceiptsEnabled: true,
      discoverable: true,
      suspended: false,
      searchKeywords: ["a", "al", "ali", "alic", "alice"],
      lastSeenAt: tsPast(3000),
      createdAt: tsPast(5000),
      updatedAt: tsPast(3000),
    })
  );

  // Owner can update presence, profile, and settings fields
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      online: false,
      lastSeenAt: tsPast(),
      updatedAt: tsPast(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      displayName: "Alice Vance",
      handle: "alice_v",
      bio: "Online now",
      phoneNumber: "+1 555-234-5678",
      normalizedPhone: "15552345678",
      searchKeywords: ["a", "al", "ali", "alic", "alice"],
      updatedAt: tsPast(),
    })
  );
  await assertSucceeds(
    bobDb.collection("publicProfiles")
      .where("discoverable", "==", true)
      .where("normalizedPhone", "in", ["15552345678", "5552345678"])
      .get()
  );
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
      online: true,
      showOnlineStatus: true,
      readReceiptsEnabled: false,
      discoverable: false,
      updatedAt: tsPast(),
    })
  );

  // Filtered discovery query succeeds; unfiltered query fails
  await assertSucceeds(bobDb.collection("publicProfiles").where("discoverable", "==", true).get());
  await assertFails(bobDb.collection("publicProfiles").get());

  // Bob cannot edit Alice's public profile
  await assertFails(bobDb.collection("publicProfiles").doc(ALICE_UID).update({ bio: "Hijacked", updatedAt: tsPast() }));
});

test("Chats and messages: membership enforcement, receipts, and ghost field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const chatId = "dm_alice_bob";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      chatType: "direct",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageType: "text",
      createdBy: ALICE_UID,
      createdAt: tsPast(5000),
      updatedAt: tsPast(5000),
    })
  );

  // Query alignment
  await assertSucceeds(bobDb.collection("chats").where("memberUids", "array-contains", BOB_UID).get());
  await assertFails(charlieDb.collection("chats").get());
  await assertFails(charlieDb.collection("chats").doc(chatId).get());

  // Send message as Alice
  const msgId = "msg_1";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      text: "Hello Bob!",
      mediaType: "text",
      deliveredTo: [ALICE_UID],
      readBy: [ALICE_UID],
      createdAt: tsPast(3000),
      updatedAt: tsPast(3000),
    })
  );

  // Reject @DocumentId `id` field in message payload
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_bad").set({
      id: "msg_bad",
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      text: "Bad",
      mediaType: "text",
      deliveredTo: [ALICE_UID],
      readBy: [ALICE_UID],
      createdAt: tsPast(3000),
      updatedAt: tsPast(3000),
    })
  );

  // Bob queries messages with memberUids filter and updates read receipt
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      deliveredTo: [ALICE_UID, BOB_UID],
      readBy: [ALICE_UID, BOB_UID],
      updatedAt: tsPast(),
    })
  );

  // Bob cannot edit message text
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      text: "Edited by Bob",
      updatedAt: tsPast(),
    })
  );

  // Charlie cannot read Alice/Bob messages or run unfiltered query
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc(msgId).get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_c").set({
      chatId,
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      memberUids: [CHARLIE_UID],
      text: "Intruder",
      mediaType: "text",
      deliveredTo: [CHARLIE_UID],
      readBy: [CHARLIE_UID],
      createdAt: tsPast(),
      updatedAt: tsPast(),
    })
  );
});

test("Statuses: 24h status creation, viewer tracking, and owner protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      userId: ALICE_UID,
      authorName: "Alice",
      caption: "Hello world!",
      mediaType: "text",
      backgroundHex: "#0E7490",
      viewerUids: [],
      expiresAtEpochMs: Date.now() + 86400000,
      active: true,
      createdAt: tsPast(4000),
      updatedAt: tsPast(4000),
    })
  );

  await assertSucceeds(bobDb.collection("statuses").where("active", "==", true).get());
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").update({
      viewerUids: [BOB_UID],
      updatedAt: tsPast(),
    })
  );
  await assertFails(
    bobDb.collection("statuses").doc("st_1").update({
      caption: "Altered",
      updatedAt: tsPast(),
    })
  );
});

test("WebRTC Calls & ICE candidates: signaling lifecycle and terminal locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const callId = "call_1";
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeId: BOB_UID,
      calleeName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      durationSeconds: 0,
      createdAt: tsPast(4000),
      updatedAt: tsPast(4000),
    })
  );

  // ICE candidate exchange
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).collection("candidates").doc("cand_1").set({
      callId,
      senderId: ALICE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 udp 2122260223 192.168.1.2 50000 typ host",
      createdAt: tsPast(3000),
    })
  );

  // Charlie cannot read call or inject candidate
  await assertFails(charlieDb.collection("calls").doc(callId).get());
  await assertFails(
    charlieDb.collection("calls").doc(callId).collection("candidates").doc("cand_c").set({
      callId,
      senderId: CHARLIE_UID,
      participantUids: [CHARLIE_UID, ALICE_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:fake",
      createdAt: tsPast(),
    })
  );

  // Bob accepts and then ends call
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      status: "accepted",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      updatedAt: tsPast(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).update({
      status: "ended",
      durationSeconds: 42,
      updatedAt: tsPast(1000),
    })
  );

  // Terminal state locking: cannot update ended call
  await assertFails(
    bobDb.collection("calls").doc(callId).update({
      status: "accepted",
      updatedAt: tsPast(),
    })
  );
});

test("Reports & Admin moderation: email spoofing blocked, verified admin allowed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "saifullahbxd09@gmail.com",
    email_verified: false,
  }).firestore();
  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "saifullahbxd09@gmail.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      reporterName: "Alice",
      reportedUserId: BOB_UID,
      reportedUserName: "Bob",
      category: "spam",
      reason: "Sending unsolicited links.",
      status: "open",
      createdAt: tsPast(3000),
      updatedAt: tsPast(3000),
    })
  );

  // Alice cannot resolve her own report; unverified admin email cannot access
  await assertFails(aliceDb.collection("reports").doc("rep_1").update({ status: "resolved", updatedAt: tsPast() }));
  await assertFails(spoofedAdminDb.collection("reports").get());

  // Verified admin can list and resolve reports
  await assertSucceeds(realAdminDb.collection("reports").get());
  await assertSucceeds(
    realAdminDb.collection("reports").doc("rep_1").update({
      status: "resolved",
      adminNote: "Warned user",
      updatedAt: tsPast(),
    })
  );
});
