package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ChatType(val wire: String) {
    DIRECT("direct"),
    GROUP("group");

    companion object {
        fun fromWire(raw: String?): ChatType =
            entries.firstOrNull { it.wire == raw } ?: DIRECT
    }
}

enum class MediaType(val wire: String) {
    TEXT("text"),
    IMAGE("image"),
    VIDEO("video"),
    FILE("file"),
    CALL("call");

    companion object {
        fun fromWire(raw: String?): MediaType =
            entries.firstOrNull { it.wire == raw } ?: TEXT
    }
}

enum class CallType(val wire: String) {
    AUDIO("audio"),
    VIDEO("video");

    companion object {
        fun fromWire(raw: String?): CallType =
            entries.firstOrNull { it.wire == raw } ?: AUDIO
    }
}

enum class CallStatus(val wire: String) {
    RINGING("ringing"),
    ACCEPTED("accepted"),
    DECLINED("declined"),
    ENDED("ended"),
    MISSED("missed");

    val isTerminal: Boolean
        get() = this == DECLINED || this == ENDED || this == MISSED

    companion object {
        fun fromWire(raw: String?): CallStatus =
            entries.firstOrNull { it.wire == raw } ?: ENDED
    }
}

enum class ReportCategory(val wire: String, val label: String) {
    SPAM("spam", "Spam"),
    HARASSMENT("harassment", "Harassment"),
    IMPERSONATION("impersonation", "Impersonation"),
    INAPPROPRIATE("inappropriate", "Inappropriate Content"),
    OTHER("other", "Other");

    companion object {
        fun fromWire(raw: String?): ReportCategory =
            entries.firstOrNull { it.wire == raw } ?: OTHER
    }
}

enum class ReportStatus(val wire: String, val label: String) {
    OPEN("open", "Open"),
    REVIEWED("reviewed", "Reviewed"),
    RESOLVED("resolved", "Resolved"),
    DISMISSED("dismissed", "Dismissed");

    companion object {
        fun fromWire(raw: String?): ReportStatus =
            entries.firstOrNull { it.wire == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserPrivate(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val phoneNumber: String? = null,
    val normalizedPhone: String? = null,
    val fcmToken: String? = null,
    val blockedUids: List<String> = emptyList(),
    val showOnlineStatus: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val darkThemePreference: String = "system",
    val turnServerUrl: String? = null,
    val turnUsername: String? = null,
    val turnCredential: String? = null,
    val role: String = "user",
    val suspended: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val handle: String = "",
    val bio: String = "",
    val phoneNumber: String? = null,
    val normalizedPhone: String? = null,
    val avatarBase64: String? = null,
    val online: Boolean = false,
    val showOnlineStatus: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val discoverable: Boolean = true,
    val suspended: Boolean = false,
    val searchKeywords: List<String> = emptyList(),
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val chatType: String = ChatType.DIRECT.wire,
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val groupName: String? = null,
    val groupAvatarBase64: String? = null,
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageType: String = MediaType.TEXT.wire,
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val text: String = "",
    val mediaType: String = MediaType.TEXT.wire,
    val mediaName: String? = null,
    val mediaSizeBytes: Long? = null,
    val mediaMimeType: String? = null,
    val mediaData: String? = null,
    val mediaUrl: String? = null,
    val deliveredTo: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorAvatarBase64: String? = null,
    val caption: String = "",
    val mediaType: String = MediaType.TEXT.wire,
    val mediaData: String? = null,
    val backgroundHex: String = "#0E7490",
    val viewerUids: List<String> = emptyList(),
    val expiresAtEpochMs: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerAvatarBase64: String? = null,
    val calleeId: String = "",
    val calleeName: String = "",
    val calleeAvatarBase64: String? = null,
    val participantUids: List<String> = emptyList(),
    val callType: String = CallType.AUDIO.wire,
    val status: String = CallStatus.RINGING.wire,
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
    @DocumentId val id: String = "",
    val callId: String = "",
    val senderId: String = "",
    val participantUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val reporterName: String = "",
    val reportedUserId: String = "",
    val reportedUserName: String = "",
    val category: String = ReportCategory.SPAM.wire,
    val reason: String = "",
    val status: String = ReportStatus.OPEN.wire,
    val adminNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun buildSearchKeywords(displayName: String, handle: String): List<String> {
    val tokens = mutableSetOf<String>()
    listOf(displayName.lowercase().trim(), handle.lowercase().trim().removePrefix("@"))
        .flatMap { it.split(" ", "_", "-", ".") }
        .filter { it.isNotBlank() }
        .forEach { word ->
            val maxLen = word.length.coerceAtMost(10)
            for (i in 1..maxLen) {
                tokens.add(word.substring(0, i))
            }
        }
    return tokens.take(30)
}

fun normalizePhoneNumber(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    val digits = raw.filter { it.isDigit() }
    if (digits.length < 7) return ""
    return digits.takeLast(15)
}

fun phoneMatchKeys(raw: String?): List<String> {
    val full = normalizePhoneNumber(raw)
    if (full.isEmpty()) return emptyList()
    val keys = linkedSetOf(full)
    if (full.length > 10) {
        keys.add(full.takeLast(10))
    } else if (full.length == 10) {
        keys.add("1$full")
    }
    return keys.toList()
}
