package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AymanRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.logFirestoreFailure(op: OperationType, path: String, uid: String): Flow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val ex = fsError ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(ex, op, path)
            }
            throw error
        }

    // ---------- Profile & Presence ----------

    fun observeMyProfile(userId: String): Flow<UserPrivate?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserPrivate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreFailure(OperationType.GET, path, userId)
        )
    }

    fun observeDirectory(currentUserId: String): Flow<List<DirectoryProfile>> = flow {
        val path = "directory"
        emitAll(
            db.collection("directory")
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DirectoryProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.userId != currentUserId }
                        .sortedByDescending { it.online }
                }
                .logFirestoreFailure(OperationType.LIST, path, currentUserId)
        )
    }

    suspend fun upsertMyProfile(
        displayName: String,
        handle: String,
        countryCode: String,
        phoneNumber: String?,
        bio: String?,
        discoverable: Boolean,
        email: String?,
        avatarUrl: String?
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name is required" }
            val cleanHandle = handle.trim().lowercase().replace(Regex("[^a-z0-9_]"), "").take(30)
            require(cleanHandle.length >= 3) { "Handle must be at least 3 characters" }
            val cleanCountry = countryCode.trim().take(8).ifEmpty { "+880" }
            val cleanPhone = phoneNumber?.trim()?.take(24)?.takeIf { it.isNotEmpty() }
            val cleanBio = bio?.trim()?.take(160)?.takeIf { it.isNotEmpty() }
            val cleanEmail = email?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val cleanAvatar = avatarUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

            val userRef = db.collection("users").document(uid)
            val dirRef = db.collection("directory").document(uid)
            path = userRef.path
            val existingUser = userRef.get().await()

            val batch = db.batch()
            if (!existingUser.exists()) {
                val createUserMap = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "email" to cleanEmail,
                    "phoneNumber" to cleanPhone,
                    "countryCode" to cleanCountry,
                    "bio" to cleanBio,
                    "avatarUrl" to cleanAvatar,
                    "role" to "user",
                    "accountStatus" to "active",
                    "discoverable" to discoverable,
                    "online" to true,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(userRef, createUserMap)
            } else {
                val updateUserMap = mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "email" to cleanEmail,
                    "phoneNumber" to cleanPhone,
                    "countryCode" to cleanCountry,
                    "bio" to cleanBio,
                    "avatarUrl" to cleanAvatar,
                    "discoverable" to discoverable,
                    "online" to true,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.update(userRef, updateUserMap)
            }

            val existingDir = dirRef.get().await()
            if (!existingDir.exists()) {
                val createDirMap = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "countryCode" to cleanCountry,
                    "bio" to cleanBio,
                    "avatarUrl" to cleanAvatar,
                    "discoverable" to discoverable,
                    "online" to true,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(dirRef, createDirMap)
            } else {
                val updateDirMap = mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "countryCode" to cleanCountry,
                    "bio" to cleanBio,
                    "avatarUrl" to cleanAvatar,
                    "discoverable" to discoverable,
                    "online" to true,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.update(dirRef, updateDirMap)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setPresence(online: Boolean): Result<Unit> {
        var path = "users"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val snap = userRef.get().await()
            if (!snap.exists()) return Result.success(Unit)

            val payload = mapOf(
                "online" to online,
                "lastSeen" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val batch = db.batch()
            batch.update(userRef, payload)
            val dirRef = db.collection("directory").document(uid)
            if (dirRef.get().await().exists()) {
                batch.update(dirRef, payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFcmToken(token: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val clean = token.trim().take(400)
            if (clean.isEmpty()) return Result.success(Unit)
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            if (!userRef.get().await().exists()) return Result.success(Unit)
            userRef.update(
                mapOf(
                    "fcmToken" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---------- Contacts & Blocked ----------

    fun observeContacts(userId: String): Flow<List<ContactEntry>> = flow {
        val path = "users/$userId/contacts"
        emitAll(
            db.collection("users").document(userId).collection("contacts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ContactEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .logFirestoreFailure(OperationType.LIST, path, userId)
        )
    }

    suspend fun saveContact(profile: DirectoryProfile): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(profile.userId.isNotBlank() && profile.userId != uid)
            val ref = db.collection("users").document(uid)
                .collection("contacts").document(profile.userId)
            path = ref.path
            val payload = mapOf(
                "contactUid" to profile.userId,
                "displayName" to profile.displayName.take(60),
                "handle" to profile.handle.take(30),
                "countryCode" to profile.countryCode.take(8),
                "avatarUrl" to profile.avatarUrl?.take(500),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeContact(contactUid: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("contacts").document(contactUid)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> = flow {
        val path = "users/$userId/blocked"
        emitAll(
            db.collection("users").document(userId).collection("blocked")
                .snapshots()
                .map { snap ->
                    snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreFailure(OperationType.LIST, path, userId)
        )
    }

    suspend fun blockUser(targetUid: String, reason: String? = null): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(targetUid.isNotBlank() && targetUid != uid)
            val ref = db.collection("users").document(uid).collection("blocked").document(targetUid)
            path = ref.path
            val payload = mapOf(
                "blockedUid" to targetUid,
                "reason" to reason?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("blocked").document(targetUid)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---------- Reports ----------

    suspend fun submitReport(reportedUid: String, reason: String, details: String?): Result<Unit> {
        var path = "reports"
        return try {
            val uid = requireUserId()
            require(reportedUid.isNotBlank() && reportedUid != uid)
            val cleanReason = reason.trim().take(100)
            require(cleanReason.length >= 3) { "Please describe a reason (at least 3 characters)" }
            val ref = db.collection("reports").document()
            path = ref.path
            val payload = mapOf(
                "reporterUid" to uid,
                "reportedUid" to reportedUid,
                "reason" to cleanReason,
                "details" to details?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---------- Private 1:1 Chats & Messages ----------

    fun observeChats(userId: String): Flow<List<ChatRoom>> = flow {
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreFailure(OperationType.LIST, path, userId)
        )
    }

    fun observeMessages(chatId: String, currentUserId: String): Flow<List<ChatMessage>> = flow {
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participantUids", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreFailure(OperationType.LIST, path, currentUserId)
        )
    }

    suspend fun ensureChatRoom(
        myName: String,
        peerUid: String,
        peerName: String
    ): Result<String> {
        var path = "chats"
        return try {
            val uid = requireUserId()
            val chatId = buildChatId(uid, peerUid)
            val chatRef = db.collection("chats").document(chatId)
            path = chatRef.path
            val snap = chatRef.get().await()
            if (!snap.exists()) {
                val pair = listOf(uid, peerUid).sorted()
                val names = mapOf(
                    uid to myName.trim().ifEmpty { "User" }.take(60),
                    peerUid to peerName.trim().ifEmpty { "Contact" }.take(60)
                )
                chatRef.set(
                    mapOf(
                        "participantUids" to pair,
                        "participantNames" to names,
                        "lastMessageText" to "",
                        "lastMessageType" to "text",
                        "lastSenderUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chatId: String,
        myName: String,
        peerUid: String,
        peerName: String,
        type: String,
        text: String,
        mediaUrl: String? = null,
        durationMs: Long? = null
    ): Result<Unit> {
        var path = "chats/$chatId/messages"
        return try {
            val uid = requireUserId()
            val pair = listOf(uid, peerUid).sorted()
            val cleanText = text.trim().take(2000)
            val preview = when (type) {
                "image" -> "📷 Photo"
                "voice" -> "🎤 Voice message"
                else -> cleanText
            }.take(500)

            val chatRef = db.collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document()
            path = msgRef.path
            val chatExists = chatRef.get().await().exists()
            val names = mapOf(
                uid to myName.trim().ifEmpty { "User" }.take(60),
                peerUid to peerName.trim().ifEmpty { "Contact" }.take(60)
            )
            val msgPayload = mapOf(
                "chatId" to chatId,
                "senderUid" to uid,
                "participantUids" to pair,
                "type" to type,
                "text" to cleanText,
                "mediaUrl" to mediaUrl?.take(1000),
                "durationMs" to durationMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            if (!chatExists) {
                batch.set(
                    chatRef,
                    mapOf(
                        "participantUids" to pair,
                        "participantNames" to names,
                        "lastMessageText" to preview,
                        "lastMessageType" to type,
                        "lastSenderUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    chatRef,
                    mapOf(
                        "participantNames" to names,
                        "lastMessageText" to preview,
                        "lastMessageType" to type,
                        "lastSenderUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(msgRef, msgPayload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---------- Calls & WebRTC Signaling ----------

    fun observeCalls(userId: String): Flow<List<CallSession>> = flow {
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreFailure(OperationType.LIST, path, userId)
        )
    }

    fun observeCallSession(callId: String, currentUserId: String): Flow<CallSession?> = flow {
        val path = "calls/$callId"
        emitAll(
            db.collection("calls").document(callId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreFailure(OperationType.GET, path, currentUserId)
        )
    }

    fun observeIceCandidates(callId: String, currentUserId: String): Flow<List<IceCandidateRecord>> = flow {
        val path = "calls/$callId/candidates"
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("participantUids", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(IceCandidateRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreFailure(OperationType.LIST, path, currentUserId)
        )
    }

    suspend fun createCallSession(
        callerName: String,
        calleeUid: String,
        calleeName: String,
        callType: String
    ): Result<String> {
        var path = "calls"
        return try {
            val uid = requireUserId()
            val ref = db.collection("calls").document()
            path = ref.path
            val pair = listOf(uid, calleeUid).sorted()
            val payload = mapOf(
                "callerUid" to uid,
                "calleeUid" to calleeUid,
                "participantUids" to pair,
                "callerName" to callerName.trim().ifEmpty { "Caller" }.take(60),
                "calleeName" to calleeName.trim().ifEmpty { "Callee" }.take(60),
                "callType" to if (callType == "video") "video" else "voice",
                "status" to "ringing",
                "durationSeconds" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallOffer(callId: String, offerSdp: String): Result<Unit> =
        updateCallFields(callId, mapOf("offerSdp" to offerSdp.take(50000)))

    suspend fun updateCallAnswer(callId: String, answerSdp: String): Result<Unit> =
        updateCallFields(callId, mapOf("answerSdp" to answerSdp.take(50000), "status" to "accepted"))

    suspend fun updateCallStatus(callId: String, status: String, durationSeconds: Long? = null): Result<Unit> {
        val map = mutableMapOf<String, Any>("status" to status)
        if (durationSeconds != null) map["durationSeconds"] = durationSeconds.coerceIn(0L, 86400L)
        return updateCallFields(callId, map)
    }

    private suspend fun updateCallFields(callId: String, fields: Map<String, Any>): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("calls").document(callId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String?,
        sdpMLineIndex: Int,
        sdp: String
    ): Result<Unit> {
        var path = "calls/$callId/candidates"
        return try {
            val uid = requireUserId()
            val ref = db.collection("calls").document(callId).collection("candidates").document()
            path = ref.path
            val payload = mapOf(
                "callId" to callId,
                "senderUid" to uid,
                "participantUids" to participantUids,
                "sdpMid" to sdpMid?.take(64),
                "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                "sdp" to sdp.take(2000),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---------- Admin Dashboard Queries & Moderation ----------

    fun observeAllUsersAdmin(currentUserId: String): Flow<List<UserPrivate>> = flow {
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserPrivate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreFailure(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeAllReportsAdmin(currentUserId: String): Flow<List<UserReport>> = flow {
        val path = "reports"
        emitAll(
            db.collection("reports")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreFailure(OperationType.LIST, path, currentUserId)
        )
    }

    fun observeAllCallsAdmin(currentUserId: String): Flow<List<CallSession>> = flow {
        val path = "calls"
        emitAll(
            db.collection("calls")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreFailure(OperationType.LIST, path, currentUserId)
        )
    }

    suspend fun setAccountStatusAdmin(targetUserId: String, status: String): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            db.collection("users").document(targetUserId).update(
                mapOf(
                    "accountStatus" to if (status == "suspended") "suspended" else "active",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReportStatusAdmin(reportId: String, status: String): Result<Unit> {
        val path = "reports/$reportId"
        return try {
            requireUserId()
            val clean = if (status in listOf("open", "reviewed", "dismissed")) status else "reviewed"
            db.collection("reports").document(reportId).update(
                mapOf(
                    "status" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(userId: String, email: String?, emailVerified: Boolean): Boolean {
        if (email == "mdoyasimmia12434@gmail.com" && emailVerified) return true
        return try {
            db.collection("admins").document(userId).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updateVerifiedPhoneNumber(e164Phone: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val cleanPhone = e164Phone.trim().take(24)
            require(cleanPhone.startsWith("+") && cleanPhone.length >= 8) {
                "Invalid international phone number"
            }
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            if (userRef.get().await().exists()) {
                userRef.update(
                    mapOf(
                        "phoneNumber" to cleanPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMyAccount(): Result<Unit> {
        var path = "users"
        return try {
            val user = auth.currentUser
                ?: return Result.failure(IllegalStateException("Not signed in"))
            val uid = user.uid
            val userRef = db.collection("users").document(uid)
            path = userRef.path

            // Delete user subcollections first (contacts and blocked)
            val contactsSnap = userRef.collection("contacts").get().await()
            val blockedSnap = userRef.collection("blocked").get().await()
            val batch = db.batch()
            contactsSnap.documents.forEach { batch.delete(it.reference) }
            blockedSnap.documents.forEach { batch.delete(it.reference) }
            val dirRef = db.collection("directory").document(uid)
            batch.delete(dirRef)
            batch.delete(userRef)
            batch.commit().await()

            // Delete Firebase Auth account
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
