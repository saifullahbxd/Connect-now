package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SelectedAttachment
import com.example.data.UserAndChatRepository
import com.example.data.unwrapFirestoreMessage
import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.MediaType
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatDetailViewModel(
    private val userChatRepo: UserAndChatRepository,
    val chatId: String,
    val currentUserId: String
) : ViewModel() {

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    val chatState: StateFlow<Chat?> = userChatRepo.observeChat(chatId, currentUserId)
        .catch { error ->
            unwrapAndRethrowIfPureCancel(error, "chat")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        userChatRepo.observeMessages(chatId, currentUserId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                unwrapAndRethrowIfPureCancel(error, "messages")
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load messages")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    fun clearError() {
        _errorBanner.value = null
    }

    fun markMessagesRead(messages: List<ChatMessage>, readReceiptsEnabled: Boolean) {
        viewModelScope.launch {
            userChatRepo.markReceipts(chatId, messages, readReceiptsEnabled)
        }
    }

    fun sendTextMessage(senderName: String, text: String) {
        val chat = chatState.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            _sending.value = true
            userChatRepo.sendMessage(
                chat = chat,
                senderName = senderName,
                text = text,
                mediaType = MediaType.TEXT
            ).onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to send message"
            }
            _sending.value = false
        }
    }

    fun sendImageMessage(senderName: String, caption: String, base64Image: String) {
        val chat = chatState.value ?: return
        viewModelScope.launch {
            _sending.value = true
            userChatRepo.sendMessage(
                chat = chat,
                senderName = senderName,
                text = caption,
                mediaType = MediaType.IMAGE,
                mediaName = "photo_${System.currentTimeMillis()}.jpg",
                mediaMimeType = "image/jpeg",
                mediaData = base64Image
            ).onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to send image"
            }
            _sending.value = false
        }
    }

    fun sendFileOrVideoMessage(
        senderName: String,
        caption: String,
        mediaType: MediaType,
        attachment: SelectedAttachment
    ) {
        val chat = chatState.value ?: return
        viewModelScope.launch {
            _sending.value = true
            userChatRepo.sendMessage(
                chat = chat,
                senderName = senderName,
                text = caption,
                mediaType = mediaType,
                mediaName = attachment.fileName,
                mediaSizeBytes = attachment.sizeBytes,
                mediaMimeType = attachment.mimeType,
                mediaData = attachment.base64Data
            ).onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to share attachment"
            }
            _sending.value = false
        }
    }

    fun updateGroup(newName: String, updatedMembers: List<String>) {
        viewModelScope.launch {
            userChatRepo.updateGroupInfo(chatId, newName, updatedMembers)
                .onFailure { err ->
                    _errorBanner.value = err.localizedMessage ?: "Failed to update group"
                }
        }
    }

    private fun unwrapAndRethrowIfPureCancel(error: Throwable, stream: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w("ChatDetailVM", "Stream error in $stream", firestoreError ?: error)
    }
}
