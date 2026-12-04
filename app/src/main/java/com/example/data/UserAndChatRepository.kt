package com.example.data

import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.ChatType
import com.example.model.MediaType
import com.example.model.PublicProfile
import com.example.model.UserPrivate
import com.example.model.buildSearchKeywords
import com.example.model.normalizePhoneNumber
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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

class UserAndChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun ensureUserProvisioned(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        return try {
            val userDocRef = db.collection("users").document(uid)
            val publicDocRef = db.collection("publicProfiles").document(uid)
            val existingUser = userDocRef.get().await()
            val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Connect User").take(60)
            val email = (user.email?.takeIf { it.isNotBlank() } ?: "$uid@users.connectnow.app").take(254)
            val rawHandle = displayName.lowercase()
                .replace(Regex("[^a-z0-9_]"), "_")
                .trim('_')
                .ifBlank { "user_${uid.take(6)}" }
            val defaultHandle = (if (rawHandle.length < 2) "${rawHandle}_u" else rawHandle).take(32)

            val rawAuthPhone = user.phoneNumber?.trim()?.take(32)?.takeIf { it.isNotBlank() }
            val normalizedAuthPhone = normalizePhoneNumber(rawAuthPhone).takeIf { it.isNotEmpty() }

            if (!existingUser.exists()) {
                val privatePayload = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "blockedUids" to emptyList<String>(),
                    "showOnlineStatus" to true,
                    "readReceiptsEnabled" to true,
                    "notificationsEnabled" to true,
                    "darkThemePreference" to "system",
                    "role" to "user",
                    "suspended" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (rawAuthPhone != null && normalizedAuthPhone != null) {
                    privatePayload["phoneNumber"] = rawAuthPhone
                    privatePayload["normalizedPhone"] = normalizedAuthPhone
                }
                userDocRef.set(privatePayload).await()
            } else {
                userDocRef.update(
                    mapOf(
                        "displayName" to (existingUser.getString("displayName") ?: displayName),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val existingPublic = publicDocRef.get().await()
            if (!existingPublic.exists()) {
                val publicPayload = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "displayName" to displayName,
                    "handle" to defaultHandle,
                    "bio" to "Available on CONNECT NOW",
                    "online" to true,
                    "showOnlineStatus" to true,
                    "readReceiptsEnabled" to true,
                    "discoverable" to true,
                    "suspended" to false,
                    "searchKeywords" to buildSearchKeywords(displayName, defaultHandle),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (rawAuthPhone != null && normalizedAuthPhone != null) {
                    publicPayload["phoneNumber"] = rawAuthPhone
                    publicPayload["normalizedPhone"] = normalizedAuthPhone
                }
                publicDocRef.set(publicPayload).await()
            } else {
                val showOnline = existingPublic.getBoolean("showOnlineStatus") ?: true
                publicDocRef.update(
                    mapOf(
                        "online" to showOnline,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observeCurrentUserPrivate(uid: String): Flow<UserPrivate?> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap -> snap.toObject(UserPrivate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeCurrentPublicProfile(uid: String): Flow<PublicProfile?> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(null)
            return@flow
        }
        val path = "publicProfiles/$uid"
        emitAll(
            db.collection("publicProfiles").document(uid).snapshots()
                .map { snap -> snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeDiscoverableProfiles(uid: String): Flow<List<PublicProfile>> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        val path = "publicProfiles"
        emitAll(
            db.collection(path)
                .whereEqualTo("discoverable", true)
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

    suspend fun updatePresence(uid: String, online: Boolean, showOnlineStatus: Boolean): Result<Unit> {
        val path = "publicProfiles/$uid"
        return try {
            val currentUser = auth.currentUser
            if (currentUser?.uid != uid) return Result.success(Unit)
            val publicRef = db.collection("publicProfiles").document(uid)
            val existing = publicRef.get().await()
            if (!existing.exists()) {
                ensureUserProvisioned(currentUser).getOrThrow()
            }
            val effectiveShowOnline = existing.getBoolean("showOnlineStatus") ?: showOnlineStatus
            publicRef.update(
                mapOf(
                    "online" to (online && effectiveShowOnline),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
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

    suspend fun updateProfile(
        displayName: String,
        handle: String,
        bio: String,
        phoneNumber: String?,
        avatarBase64: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        return try {
            val currentUid = requireUserId()
            val publicRef = db.collection("publicProfiles").document(currentUid)
            if (!publicRef.get().await().exists()) {
                auth.currentUser?.let { ensureUserProvisioned(it).getOrThrow() }
            }
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty" }
            val cleanHandle = handle.trim().removePrefix("@").lowercase()
                .replace(Regex("[^a-z0-9_]"), "_")
                .take(40)
            require(cleanHandle.length >= 2) { "Handle must be at least 2 characters" }
            val cleanBio = bio.trim().take(200)
            val cleanPhone = phoneNumber?.trim()?.take(32).orEmpty()
            val normalizedPhone = normalizePhoneNumber(cleanPhone)
            if (cleanPhone.isNotEmpty()) {
                require(normalizedPhone.isNotEmpty()) { "Enter a valid phone number (at least 7 digits)" }
            }

            val publicUpdate = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "handle" to cleanHandle,
                "bio" to cleanBio,
                "searchKeywords" to buildSearchKeywords(cleanName, cleanHandle),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val userUpdate = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanPhone.isNotEmpty()) {
                publicUpdate["phoneNumber"] = cleanPhone
                publicUpdate["normalizedPhone"] = normalizedPhone
                userUpdate["phoneNumber"] = cleanPhone
                userUpdate["normalizedPhone"] = normalizedPhone
            } else {
                publicUpdate["phoneNumber"] = FieldValue.delete()
                publicUpdate["normalizedPhone"] = FieldValue.delete()
                userUpdate["phoneNumber"] = FieldValue.delete()
                userUpdate["normalizedPhone"] = FieldValue.delete()
            }
            if (!avatarBase64.isNullOrBlank()) {
                require(avatarBase64.length <= 180_000) { "Avatar image too large" }
                publicUpdate["avatarBase64"] = avatarBase64
            }

            publicRef.update(publicUpdate).await()
            db.collection("users").document(currentUid).update(userUpdate).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "publicProfiles/$uid")
            Result.failure(e)
        }
    }

    suspend fun matchDeviceContactsWithUsers(
        deviceContacts: List<DeviceContact>
    ): Result<List<MatchedRegisteredContact>> {
        return try {
            val currentUid = requireUserId()
            val allMatchKeys = deviceContacts
                .flatMap { it.matchKeys }
                .filter { it.isNotBlank() }
                .distinct()
            if (allMatchKeys.isEmpty()) {
                return Result.success(emptyList())
            }

            val fetchedProfiles = mutableListOf<PublicProfile>()
            allMatchKeys.chunked(30).forEach { chunk ->
                val snapshot = db.collection("publicProfiles")
                    .whereEqualTo("discoverable", true)
                    .whereIn("normalizedPhone", chunk)
                    .get()
                    .await()
                fetchedProfiles += snapshot.toObjects(
                    PublicProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

            val matched = LocalContactsSync.matchContactsAgainstProfiles(
                deviceContacts = deviceContacts,
                profiles = fetchedProfiles,
                currentUserId = currentUid
            )
            Result.success(matched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "publicProfiles")
            Result.failure(e)
        }
    }

    suspend fun updateSettings(
        showOnlineStatus: Boolean,
        readReceiptsEnabled: Boolean,
        notificationsEnabled: Boolean,
        discoverable: Boolean,
        darkThemePreference: String,
        turnServerUrl: String?,
        turnUsername: String?,
        turnCredential: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        return try {
            val currentUid = requireUserId()
            val userRef = db.collection("users").document(currentUid)
            val publicRef = db.collection("publicProfiles").document(currentUid)
            if (!userRef.get().await().exists() || !publicRef.get().await().exists()) {
                auth.currentUser?.let { ensureUserProvisioned(it).getOrThrow() }
            }
            val themeVal = if (darkThemePreference in listOf("system", "dark", "light")) darkThemePreference else "system"
            val userUpdates = mutableMapOf<String, Any>(
                "showOnlineStatus" to showOnlineStatus,
                "readReceiptsEnabled" to readReceiptsEnabled,
                "notificationsEnabled" to notificationsEnabled,
                "darkThemePreference" to themeVal,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!turnServerUrl.isNullOrBlank()) userUpdates["turnServerUrl"] = turnServerUrl.trim().take(300)
            if (!turnUsername.isNullOrBlank()) userUpdates["turnUsername"] = turnUsername.trim().take(128)
            if (!turnCredential.isNullOrBlank()) userUpdates["turnCredential"] = turnCredential.trim().take(128)

            userRef.update(userUpdates).await()
            publicRef.update(
                mapOf(
                    "online" to showOnlineStatus,
                    "showOnlineStatus" to showOnlineStatus,
                    "readReceiptsEnabled" to readReceiptsEnabled,
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun toggleBlockUser(targetUid: String, currentBlocked: List<String>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        return try {
            val currentUid = requireUserId()
            val updated = if (targetUid in currentBlocked) {
                currentBlocked.filterNot { it == targetUid }
            } else {
                (currentBlocked + targetUid).distinct().take(100)
            }
            db.collection("users").document(currentUid).update(
                mapOf(
                    "blockedUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun saveFcmToken(uid: String, token: String): Result<Unit> {
        return try {
            val currentUser = auth.currentUser
            if (currentUser?.uid != uid || token.isBlank()) return Result.success(Unit)
            val userRef = db.collection("users").document(uid)
            if (!userRef.get().await().exists()) {
                ensureUserProvisioned(currentUser).getOrThrow()
            }
            userRef.update(
                mapOf(
                    "fcmToken" to token.take(512),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observeChats(uid: String): Flow<List<Chat>> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        val path = "chats"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeChat(chatId: String, uid: String): Flow<Chat?> = flow {
        if (uid.isBlank() || chatId.isBlank() || auth.currentUser?.uid != uid) {
            emit(null)
            return@flow
        }
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId).snapshots()
                .map { snap -> snap.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectChat(peerUid: String): Result<String> {
        return try {
            val currentUid = requireUserId()
            require(peerUid.isNotBlank() && peerUid != currentUid) { "Invalid contact selected" }
            val sorted = listOf(currentUid, peerUid).sorted()
            val chatId = "dm_${sorted[0]}_${sorted[1]}".take(128)
            val chatRef = db.collection("chats").document(chatId)
            val existing = chatRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "chatType" to ChatType.DIRECT.wire,
                    "memberUids" to sorted,
                    "adminUids" to listOf(currentUid),
                    "lastMessageText" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageType" to MediaType.TEXT.wire,
                    "createdBy" to currentUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                chatRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        groupName: String,
        memberUids: List<String>,
        groupAvatarBase64: String? = null
    ): Result<String> {
        return try {
            val currentUid = requireUserId()
            val cleanName = groupName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Group name is required" }
            val allMembers = (memberUids + currentUid).distinct().take(50)
            require(allMembers.size >= 2) { "Select at least 1 other member for a group" }

            val chatId = "grp_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val payload = mapOf(
                "chatType" to ChatType.GROUP.wire,
                "memberUids" to allMembers,
                "adminUids" to listOf(currentUid),
                "groupName" to cleanName,
                "groupAvatarBase64" to groupAvatarBase64?.takeIf { it.isNotBlank() },
                "lastMessageText" to "Group created",
                "lastMessageSenderId" to currentUid,
                "lastMessageType" to MediaType.TEXT.wire,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdBy" to currentUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("chats").document(chatId).set(payload).await()
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun updateGroupInfo(
        chatId: String,
        newGroupName: String,
        updatedMembers: List<String>
    ): Result<Unit> {
        return try {
            requireUserId()
            val cleanName = newGroupName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Group name cannot be empty" }
            require(updatedMembers.size >= 2) { "Group must have at least 2 members" }
            db.collection("chats").document(chatId).update(
                mapOf(
                    "groupName" to cleanName,
                    "memberUids" to updatedMembers.distinct().take(50),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    fun observeMessages(chatId: String, uid: String): Flow<List<ChatMessage>> = flow {
        if (uid.isBlank() || chatId.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun sendMessage(
        chat: Chat,
        senderName: String,
        text: String,
        mediaType: MediaType = MediaType.TEXT,
        mediaName: String? = null,
        mediaSizeBytes: Long? = null,
        mediaMimeType: String? = null,
        mediaData: String? = null,
        mediaUrl: String? = null
    ): Result<Unit> {
        val chatId = chat.id
        return try {
            val currentUid = requireUserId()
            val cleanText = text.trim().take(4000)
            require(cleanText.isNotEmpty() || !mediaData.isNullOrBlank() || !mediaName.isNullOrBlank()) {
                "Message cannot be empty"
            }

            val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val msgRef = db.collection("chats").document(chatId).collection("messages").document(msgId)
            val msgPayload = mapOf(
                "chatId" to chatId,
                "senderId" to currentUid,
                "senderName" to senderName.ifBlank { "User" }.take(60),
                "memberUids" to chat.memberUids,
                "text" to cleanText,
                "mediaType" to mediaType.wire,
                "mediaName" to mediaName?.take(255),
                "mediaSizeBytes" to mediaSizeBytes,
                "mediaMimeType" to mediaMimeType?.take(120),
                "mediaData" to mediaData?.takeIf { it.length <= 450_000 },
                "mediaUrl" to mediaUrl?.take(1000),
                "deliveredTo" to listOf(currentUid),
                "readBy" to listOf(currentUid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val previewText = when (mediaType) {
                MediaType.IMAGE -> cleanText.ifBlank { "Photo" }
                MediaType.VIDEO -> cleanText.ifBlank { "Video: ${mediaName ?: "clip"}" }
                MediaType.FILE -> cleanText.ifBlank { "File: ${mediaName ?: "document"}" }
                MediaType.CALL -> cleanText.ifBlank { "Call update" }
                MediaType.TEXT -> cleanText
            }.take(500)

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(
                db.collection("chats").document(chatId),
                mapOf(
                    "lastMessageText" to previewText,
                    "lastMessageSenderId" to currentUid,
                    "lastMessageType" to mediaType.wire,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    suspend fun markReceipts(
        chatId: String,
        messages: List<ChatMessage>,
        readReceiptsEnabled: Boolean
    ): Result<Unit> {
        return try {
            val currentUid = requireUserId()
            val pending = messages.filter { msg ->
                msg.senderId != currentUid &&
                    (currentUid !in msg.deliveredTo || (readReceiptsEnabled && currentUid !in msg.readBy))
            }.take(25)
            if (pending.isEmpty()) return Result.success(Unit)

            val batch = db.batch()
            pending.forEach { msg ->
                val ref = db.collection("chats").document(chatId).collection("messages").document(msg.id)
                val updates = mutableMapOf<String, Any>(
                    "deliveredTo" to FieldValue.arrayUnion(currentUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (readReceiptsEnabled) {
                    updates["readBy"] = FieldValue.arrayUnion(currentUid)
                }
                batch.update(ref, updates)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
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
