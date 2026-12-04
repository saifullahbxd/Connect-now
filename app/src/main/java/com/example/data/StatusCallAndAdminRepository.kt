package com.example.data

import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.IceCandidateRecord
import com.example.model.MediaType
import com.example.model.PublicProfile
import com.example.model.ReportCategory
import com.example.model.ReportStatus
import com.example.model.StatusUpdate
import com.example.model.UserReport
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import java.util.UUID

class StatusCallAndAdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    // --- 24-HOUR DISAPPEARING STATUSES ---

    fun observeActiveStatuses(uid: String): Flow<List<StatusUpdate>> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        val path = "statuses"
        emitAll(
            db.collection(path)
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    val nowMs = System.currentTimeMillis()
                    snap.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.expiresAtEpochMs > nowMs }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createStatus(
        authorName: String,
        authorAvatarBase64: String?,
        caption: String,
        mediaType: MediaType,
        mediaData: String?,
        backgroundHex: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanCaption = caption.trim().take(500)
            require(cleanCaption.isNotEmpty() || !mediaData.isNullOrBlank()) {
                "Enter a status caption or pick an image"
            }
            val statusId = "st_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val expiresAt = System.currentTimeMillis() + 24L * 60L * 60L * 1000L

            val payload = mapOf(
                "userId" to uid,
                "authorName" to authorName.ifBlank { "User" }.take(60),
                "authorAvatarBase64" to authorAvatarBase64?.takeIf { it.isNotBlank() && it.length <= 180_000 },
                "caption" to cleanCaption,
                "mediaType" to if (mediaType == MediaType.IMAGE && !mediaData.isNullOrBlank()) MediaType.IMAGE.wire else MediaType.TEXT.wire,
                "mediaData" to mediaData?.takeIf { it.isNotBlank() && it.length <= 450_000 },
                "backgroundHex" to backgroundHex.take(12),
                "viewerUids" to emptyList<String>(),
                "expiresAtEpochMs" to expiresAt,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("statuses").document(statusId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "statuses")
            Result.failure(e)
        }
    }

    suspend fun markStatusViewed(statusId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("statuses").document(statusId).update(
                mapOf(
                    "viewerUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "statuses/$statusId")
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("statuses").document(statusId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "statuses/$statusId")
            Result.failure(e)
        }
    }

    // --- CALLS & WEBRTC SIGNALING ---

    fun observeCalls(uid: String): Flow<List<CallSession>> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        val path = "calls"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeCall(callId: String, uid: String): Flow<CallSession?> = flow {
        if (uid.isBlank() || callId.isBlank() || auth.currentUser?.uid != uid) {
            emit(null)
            return@flow
        }
        val path = "calls/$callId"
        emitAll(
            db.collection("calls").document(callId).snapshots()
                .map { snap -> snap.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun createOutgoingCall(
        callerName: String,
        callerAvatarBase64: String?,
        callee: PublicProfile,
        callType: CallType,
        offerSdp: String?
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val payload = mapOf(
                "callerId" to uid,
                "callerName" to callerName.ifBlank { "User" }.take(60),
                "callerAvatarBase64" to callerAvatarBase64?.takeIf { it.isNotBlank() && it.length <= 180_000 },
                "calleeId" to callee.uid,
                "calleeName" to callee.displayName.ifBlank { "Contact" }.take(60),
                "calleeAvatarBase64" to callee.avatarBase64?.takeIf { it.isNotBlank() && it.length <= 180_000 },
                "participantUids" to listOf(uid, callee.uid),
                "callType" to callType.wire,
                "status" to CallStatus.RINGING.wire,
                "offerSdp" to offerSdp?.take(35_000),
                "durationSeconds" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("calls").document(callId).set(payload).await()
            Result.success(callId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls")
            Result.failure(e)
        }
    }

    suspend fun updateCallSignaling(
        callId: String,
        status: CallStatus,
        answerSdp: String? = null,
        offerSdp: String? = null,
        durationSeconds: Long? = null
    ): Result<Unit> {
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to status.wire,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!answerSdp.isNullOrBlank()) updates["answerSdp"] = answerSdp.take(35_000)
            if (!offerSdp.isNullOrBlank()) updates["offerSdp"] = offerSdp.take(35_000)
            if (durationSeconds != null) updates["durationSeconds"] = durationSeconds.coerceIn(0L, 86400L)

            db.collection("calls").document(callId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun addIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val candId = "cand_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val payload = mapOf(
                "callId" to callId,
                "senderId" to uid,
                "participantUids" to participantUids,
                "sdpMid" to sdpMid.take(64),
                "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32).toLong(),
                "candidate" to candidate.take(2048),
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("calls").document(callId)
                .collection("candidates").document(candId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId/candidates")
            Result.failure(e)
        }
    }

    fun observeIceCandidates(callId: String, uid: String): Flow<List<IceCandidateRecord>> = flow {
        if (uid.isBlank() || callId.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        val path = "calls/$callId/candidates"
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(IceCandidateRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    // --- USER REPORTING & ADMIN DASHBOARD ---

    suspend fun submitReport(
        reporterName: String,
        reportedUserId: String,
        reportedUserName: String,
        category: ReportCategory,
        reason: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(500)
            require(cleanReason.length >= 3) { "Please provide a brief description (at least 3 characters)" }
            val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val payload = mapOf(
                "reporterId" to uid,
                "reporterName" to reporterName.ifBlank { "User" }.take(60),
                "reportedUserId" to reportedUserId,
                "reportedUserName" to reportedUserName.ifBlank { "User" }.take(60),
                "category" to category.wire,
                "reason" to cleanReason,
                "status" to ReportStatus.OPEN.wire,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("reports").document(reportId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports")
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(uid: String, email: String?, emailVerified: Boolean): Boolean {
        if (emailVerified && email == "saifullahbxd09@gmail.com") return true
        return try {
            val doc = db.collection("admins").document(uid).get().await()
            doc.exists()
        } catch (_: Exception) {
            false
        }
    }

    fun observeAllReportsAdmin(uid: String): Flow<List<UserReport>> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        val path = "reports"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllUsersAdmin(uid: String): Flow<List<PublicProfile>> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        val path = "publicProfiles"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun updateReportStatusAdmin(
        reportId: String,
        status: ReportStatus,
        adminNote: String?
    ): Result<Unit> {
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to status.wire,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!adminNote.isNullOrBlank()) updates["adminNote"] = adminNote.trim().take(500)
            db.collection("reports").document(reportId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "reports/$reportId")
            Result.failure(e)
        }
    }

    suspend fun setUserSuspendedAdmin(targetUid: String, suspended: Boolean): Result<Unit> {
        return try {
            requireUserId()
            db.collection("publicProfiles").document(targetUid).update(
                mapOf(
                    "suspended" to suspended,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val userDoc = db.collection("users").document(targetUid).get().await()
            if (userDoc.exists()) {
                db.collection("users").document(targetUid).update(
                    mapOf(
                        "suspended" to suspended,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "publicProfiles/$targetUid")
            Result.failure(e)
        }
    }

    private fun handleStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val ex = firestoreError ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(ex, op, path)
        }
    }
}
