const crypto = require("crypto");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const admin = require("firebase-admin");
const { getFirestore } = require("firebase-admin/firestore");

admin.initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-aymancal-3351ff69-f7be-49ef-b3b0-6d066ab20eef";

function getDb() {
  return getFirestore(DATABASE_ID);
}

/**
 * Sends an FCM push notification when a new private chat message is created.
 * Skips delivery if the recipient has blocked the sender or lacks an fcmToken.
 */
exports.onChatMessageCreated = onDocumentCreated(
  {
    document: "chats/{chatId}/messages/{messageId}",
    database: DATABASE_ID,
    region: "asia-northeast1",
  },
  async (event) => {
    const data = event.data?.data();
    if (!data) return;

    const { chatId, senderUid, participantUids, type, text } = data;
    if (!Array.isArray(participantUids) || participantUids.length !== 2) return;

    const recipientUid = participantUids.find((uid) => uid !== senderUid);
    if (!recipientUid) return;

    const db = getDb();
    const blockedSnap = await db
      .collection("users")
      .doc(recipientUid)
      .collection("blocked")
      .doc(senderUid)
      .get();
    if (blockedSnap.exists) return;

    const recipientSnap = await db.collection("users").doc(recipientUid).get();
    const fcmToken = recipientSnap.data()?.fcmToken;
    if (!fcmToken) return;

    const senderSnap = await db.collection("directory").doc(senderUid).get();
    const senderName = senderSnap.data()?.displayName || "Ayman Call";
    const preview =
      type === "image"
        ? "Sent a photo"
        : type === "voice"
          ? "Sent a voice message"
          : String(text || "").slice(0, 120);

    await admin.messaging().send({
      token: fcmToken,
      data: {
        type: "chat_message",
        chatId: String(chatId || ""),
        peerUid: String(senderUid || ""),
        peerName: senderName,
        preview,
      },
      notification: {
        title: senderName,
        body: preview,
      },
      android: {
        priority: "high",
        notification: {
          channelId: "ayman_messages",
        },
      },
    });
  }
);

/**
 * Sends a high-priority data-only FCM notification to wake the callee's device
 * when a new WebRTC call signaling document is created.
 */
exports.onCallSessionCreated = onDocumentCreated(
  {
    document: "calls/{callId}",
    database: DATABASE_ID,
    region: "asia-northeast1",
  },
  async (event) => {
    const data = event.data?.data();
    if (!data || data.status !== "ringing") return;

    const callId = event.params.callId;
    const { callerUid, calleeUid, callerName, callType } = data;
    if (!callerUid || !calleeUid) return;

    const db = getDb();
    const blockedSnap = await db
      .collection("users")
      .doc(calleeUid)
      .collection("blocked")
      .doc(callerUid)
      .get();
    if (blockedSnap.exists) {
      await db.collection("calls").doc(callId).update({
        status: "rejected",
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      return;
    }

    const calleeSnap = await db.collection("users").doc(calleeUid).get();
    const fcmToken = calleeSnap.data()?.fcmToken;
    if (!fcmToken) return;

    await admin.messaging().send({
      token: fcmToken,
      data: {
        type: "incoming_call",
        callId: String(callId),
        callerUid: String(callerUid),
        callerName: String(callerName || "Ayman Call"),
        callType: callType === "video" ? "video" : "voice",
      },
      android: {
        priority: "high",
        ttl: 45000,
      },
    });
  }
);

/**
 * Issues short-lived TURN ICE server credentials without embedding secrets in the APK.
 * Configure TURN_SERVER_URL and either TURN_SHARED_SECRET (coturn REST API)
 * or TURN_USERNAME / TURN_CREDENTIAL via Cloud Functions environment secrets.
 */
exports.getTurnCredentials = onCall(
  { region: "asia-northeast1" },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }

    const iceServers = [
      { urls: ["stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302"] },
    ];

    const turnUrl = (process.env.TURN_SERVER_URL || "").trim();
    const sharedSecret = (process.env.TURN_SHARED_SECRET || "").trim();

    if (turnUrl) {
      if (sharedSecret) {
        const ttlSeconds = 3600;
        const expiry = Math.floor(Date.now() / 1000) + ttlSeconds;
        const username = `${expiry}:${request.auth.uid}`;
        const credential = crypto
          .createHmac("sha1", sharedSecret)
          .update(username)
          .digest("base64");
        iceServers.push({ urls: [turnUrl], username, credential });
      } else {
        const username = (process.env.TURN_USERNAME || "").trim();
        const credential = (process.env.TURN_CREDENTIAL || "").trim();
        iceServers.push({
          urls: [turnUrl],
          ...(username && credential ? { username, credential } : {}),
        });
      }
    }

    return { iceServers, expiresInSeconds: 3600 };
  }
);
