package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LocalContactsSync
import com.example.data.MatchedRegisteredContact
import com.example.data.StatusCallAndAdminRepository
import com.example.data.ThemePreferences
import com.example.data.UserAndChatRepository
import com.example.data.unwrapFirestoreMessage
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.Chat
import com.example.model.MediaType
import com.example.model.PublicProfile
import com.example.model.ReportCategory
import com.example.model.ReportStatus
import com.example.model.StatusUpdate
import com.example.model.UiState
import com.example.model.UserPrivate
import com.example.model.UserReport
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class MainViewModel(
    private val userChatRepo: UserAndChatRepository,
    private val statusCallAdminRepo: StatusCallAndAdminRepository,
    private val themePrefs: ThemePreferences,
    val currentUserId: String
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _matchedContactsState =
        MutableStateFlow<UiState<List<MatchedRegisteredContact>>>(UiState.Success(emptyList()))
    val matchedContactsState: StateFlow<UiState<List<MatchedRegisteredContact>>> =
        _matchedContactsState.asStateFlow()

    private val _deviceContactsCount = MutableStateFlow(0)
    val deviceContactsCount: StateFlow<Int> = _deviceContactsCount.asStateFlow()

    private val _hasSyncedContacts = MutableStateFlow(false)
    val hasSyncedContacts: StateFlow<Boolean> = _hasSyncedContacts.asStateFlow()

    val themePreference: StateFlow<String> = themePrefs.themePreference
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "system")

    val currentUserPrivate: StateFlow<UserPrivate?> = userChatRepo.observeCurrentUserPrivate(currentUserId)
        .catch { error ->
            unwrapAndRethrowIfPureCancel(error, "currentUserPrivate")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val currentPublicProfile: StateFlow<PublicProfile?> = userChatRepo.observeCurrentPublicProfile(currentUserId)
        .catch { error ->
            unwrapAndRethrowIfPureCancel(error, "currentPublicProfile")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val discoverableUsers: StateFlow<UiState<List<PublicProfile>>> =
        userChatRepo.observeDiscoverableProfiles(currentUserId)
            .map<List<PublicProfile>, UiState<List<PublicProfile>>> { UiState.Success(it) }
            .catch { error ->
                unwrapAndRethrowIfPureCancel(error, "discoverableUsers")
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load contacts")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val chatsState: StateFlow<UiState<List<Chat>>> =
        userChatRepo.observeChats(currentUserId)
            .map<List<Chat>, UiState<List<Chat>>> { UiState.Success(it) }
            .catch { error ->
                unwrapAndRethrowIfPureCancel(error, "chats")
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load conversations")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val statusesState: StateFlow<UiState<List<StatusUpdate>>> =
        statusCallAdminRepo.observeActiveStatuses(currentUserId)
            .map<List<StatusUpdate>, UiState<List<StatusUpdate>>> { UiState.Success(it) }
            .catch { error ->
                unwrapAndRethrowIfPureCancel(error, "statuses")
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load status updates")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val callsState: StateFlow<UiState<List<CallSession>>> =
        statusCallAdminRepo.observeCalls(currentUserId)
            .map<List<CallSession>, UiState<List<CallSession>>> { UiState.Success(it) }
            .catch { error ->
                unwrapAndRethrowIfPureCancel(error, "calls")
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load call history")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val incomingRingingCall: StateFlow<CallSession?> = callsState
        .map { state ->
            (state as? UiState.Success)?.data?.firstOrNull { call ->
                call.calleeId == currentUserId && call.status == CallStatus.RINGING.wire
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val adminReportsState: StateFlow<UiState<List<UserReport>>> =
        statusCallAdminRepo.observeAllReportsAdmin(currentUserId)
            .map<List<UserReport>, UiState<List<UserReport>>> { UiState.Success(it) }
            .catch { error ->
                unwrapAndRethrowIfPureCancel(error, "adminReports")
                emit(UiState.Error(unwrapFirestoreMessage(error, "Admin access required")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminUsersState: StateFlow<UiState<List<PublicProfile>>> =
        statusCallAdminRepo.observeAllUsersAdmin(currentUserId)
            .map<List<PublicProfile>, UiState<List<PublicProfile>>> { UiState.Success(it) }
            .catch { error ->
                unwrapAndRethrowIfPureCancel(error, "adminUsers")
                emit(UiState.Error(unwrapFirestoreMessage(error, "Admin access required")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val provisioningJob: Job?

    init {
        val firebaseUser = Firebase.auth.currentUser
        provisioningJob = if (firebaseUser != null && firebaseUser.uid == currentUserId) {
            viewModelScope.launch(Dispatchers.IO) {
                userChatRepo.ensureUserProvisioned(firebaseUser).onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Profile sync warning"
                }
                _isAdmin.value = statusCallAdminRepo.checkIsAdmin(
                    firebaseUser.uid,
                    firebaseUser.email,
                    firebaseUser.isEmailVerified
                )
                runCatching {
                    val token = FirebaseMessaging.getInstance().token.await()
                    if (token.isNotBlank()) userChatRepo.saveFcmToken(currentUserId, token)
                }
            }
        } else {
            null
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun setOnlinePresence(online: Boolean) {
        val showOnline = currentUserPrivate.value?.showOnlineStatus ?: true
        viewModelScope.launch(Dispatchers.IO) {
            provisioningJob?.join()
            userChatRepo.updatePresence(currentUserId, online, showOnline)
        }
    }

    suspend fun prepareSignOutCleanup() {
        provisioningJob?.join()
        userChatRepo.updatePresence(currentUserId, online = false, showOnlineStatus = false)
    }

    fun startDirectChat(peerUid: String, onChatReady: (String) -> Unit) {
        viewModelScope.launch {
            userChatRepo.getOrCreateDirectChat(peerUid)
                .onSuccess { chatId -> onChatReady(chatId) }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Unable to open chat" }
        }
    }

    fun createGroupChat(groupName: String, memberUids: List<String>, onChatReady: (String) -> Unit) {
        viewModelScope.launch {
            userChatRepo.createGroupChat(groupName, memberUids)
                .onSuccess { chatId -> onChatReady(chatId) }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Unable to create group" }
        }
    }

    fun updateProfile(
        displayName: String,
        handle: String,
        bio: String,
        phoneNumber: String?,
        avatarBase64: String?
    ) {
        viewModelScope.launch {
            provisioningJob?.join()
            userChatRepo.updateProfile(displayName, handle, bio, phoneNumber, avatarBase64)
                .onSuccess { _actionMessage.value = "Profile updated" }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Profile update failed" }
        }
    }

    fun syncLocalContacts(context: Context, showToastOnComplete: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            provisioningJob?.join()
            _matchedContactsState.value = UiState.Loading
            val deviceContacts = LocalContactsSync.readDeviceContacts(context.applicationContext)
            _deviceContactsCount.value = deviceContacts.size
            userChatRepo.matchDeviceContactsWithUsers(deviceContacts)
                .onSuccess { matched ->
                    _matchedContactsState.value = UiState.Success(matched)
                    _hasSyncedContacts.value = true
                    if (showToastOnComplete) {
                        _actionMessage.value = if (matched.isEmpty()) {
                            "Scanned ${deviceContacts.size} contacts — no registered users matched yet"
                        } else {
                            "Matched ${matched.size} registered contact(s)"
                        }
                    }
                }
                .onFailure { err ->
                    _matchedContactsState.value = UiState.Error(
                        unwrapFirestoreMessage(err, "Unable to sync local contacts")
                    )
                }
        }
    }

    fun updateSettings(
        showOnlineStatus: Boolean,
        readReceiptsEnabled: Boolean,
        notificationsEnabled: Boolean,
        discoverable: Boolean,
        darkThemePreference: String,
        turnServerUrl: String?,
        turnUsername: String?,
        turnCredential: String?
    ) {
        viewModelScope.launch {
            provisioningJob?.join()
            themePrefs.setThemePreference(darkThemePreference)
            themePrefs.setNotificationsEnabled(notificationsEnabled)
            userChatRepo.updateSettings(
                showOnlineStatus = showOnlineStatus,
                readReceiptsEnabled = readReceiptsEnabled,
                notificationsEnabled = notificationsEnabled,
                discoverable = discoverable,
                darkThemePreference = darkThemePreference,
                turnServerUrl = turnServerUrl,
                turnUsername = turnUsername,
                turnCredential = turnCredential
            ).onSuccess {
                _actionMessage.value = "Settings saved"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Unable to save settings"
            }
        }
    }

    fun toggleBlockUser(targetUid: String) {
        val currentBlocked = currentUserPrivate.value?.blockedUids ?: emptyList()
        viewModelScope.launch {
            provisioningJob?.join()
            userChatRepo.toggleBlockUser(targetUid, currentBlocked)
                .onSuccess {
                    val isNowBlocked = targetUid !in currentBlocked
                    _actionMessage.value = if (isNowBlocked) "User blocked" else "User unblocked"
                }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Action failed" }
        }
    }

    fun postStatus(caption: String, mediaType: MediaType, mediaData: String?, backgroundHex: String) {
        val profile = currentPublicProfile.value
        val authorName = profile?.displayName ?: currentUserPrivate.value?.displayName ?: "Connect User"
        viewModelScope.launch {
            statusCallAdminRepo.createStatus(
                authorName = authorName,
                authorAvatarBase64 = profile?.avatarBase64,
                caption = caption,
                mediaType = mediaType,
                mediaData = mediaData,
                backgroundHex = backgroundHex
            ).onSuccess {
                _actionMessage.value = "24-hour status posted"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to post status"
            }
        }
    }

    fun markStatusViewed(statusId: String) {
        viewModelScope.launch {
            statusCallAdminRepo.markStatusViewed(statusId)
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            statusCallAdminRepo.deleteStatus(statusId)
                .onSuccess { _actionMessage.value = "Status removed" }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Unable to delete status" }
        }
    }

    fun submitUserReport(
        reportedUserId: String,
        reportedUserName: String,
        category: ReportCategory,
        reason: String
    ) {
        val reporterName = currentPublicProfile.value?.displayName
            ?: currentUserPrivate.value?.displayName
            ?: "Connect User"
        viewModelScope.launch {
            statusCallAdminRepo.submitReport(
                reporterName = reporterName,
                reportedUserId = reportedUserId,
                reportedUserName = reportedUserName,
                category = category,
                reason = reason
            ).onSuccess {
                _actionMessage.value = "Report submitted for moderation"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to submit report"
            }
        }
    }

    fun resolveReportAdmin(reportId: String, status: ReportStatus, adminNote: String?) {
        viewModelScope.launch {
            statusCallAdminRepo.updateReportStatusAdmin(reportId, status, adminNote)
                .onSuccess { _actionMessage.value = "Report updated to ${status.label}" }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Admin update failed" }
        }
    }

    fun setUserSuspendedAdmin(targetUid: String, suspended: Boolean) {
        viewModelScope.launch {
            statusCallAdminRepo.setUserSuspendedAdmin(targetUid, suspended)
                .onSuccess { _actionMessage.value = if (suspended) "Account suspended" else "Account reinstated" }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Admin update failed" }
        }
    }

    fun declineIncomingCall(callId: String) {
        viewModelScope.launch {
            statusCallAdminRepo.updateCallSignaling(callId, CallStatus.DECLINED)
        }
    }

    private fun unwrapAndRethrowIfPureCancel(error: Throwable, stream: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w("MainViewModel", "Stream error in $stream", firestoreError ?: error)
    }
}
