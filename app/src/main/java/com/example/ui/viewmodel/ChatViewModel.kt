package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AymanRepository
import com.example.data.ChatMessage
import com.example.data.MediaStorageHelper
import com.example.data.UiState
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
import java.io.File

class ChatViewModel(
    private val repository: AymanRepository,
    val chatId: String,
    val currentUserId: String,
    val myName: String,
    val peerUid: String,
    val peerName: String
) : ViewModel() {

    val messages: StateFlow<UiState<List<ChatMessage>>> =
        repository.observeMessages(chatId, currentUserId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing messages", root)
                emit(UiState.Error(root.message ?: "Failed to load messages"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    private val _errorText = MutableStateFlow<String?>(null)
    val errorText: StateFlow<String?> = _errorText.asStateFlow()

    fun clearError() {
        _errorText.value = null
    }

    fun sendText(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.sendMessage(
                chatId = chatId,
                myName = myName,
                peerUid = peerUid,
                peerName = peerName,
                type = "text",
                text = text
            ).onFailure {
                _errorText.value = it.message ?: "Failed to send message"
            }
        }
    }

    fun sendImage(imageUri: Uri, storageUnavailableMessage: String) {
        viewModelScope.launch {
            _isUploading.value = true
            val upload = MediaStorageHelper.uploadImage(chatId, imageUri)
            _isUploading.value = false
            upload.onSuccess { url ->
                repository.sendMessage(
                    chatId = chatId,
                    myName = myName,
                    peerUid = peerUid,
                    peerName = peerName,
                    type = "image",
                    text = "",
                    mediaUrl = url
                ).onFailure {
                    _errorText.value = it.message ?: "Failed to send image"
                }
            }.onFailure {
                _errorText.value = storageUnavailableMessage
            }
        }
    }

    fun sendVoiceNote(file: File, durationMs: Long, storageUnavailableMessage: String) {
        viewModelScope.launch {
            _isUploading.value = true
            val upload = MediaStorageHelper.uploadVoiceNote(chatId, file)
            file.delete()
            _isUploading.value = false
            upload.onSuccess { url ->
                repository.sendMessage(
                    chatId = chatId,
                    myName = myName,
                    peerUid = peerUid,
                    peerName = peerName,
                    type = "voice",
                    text = "",
                    mediaUrl = url,
                    durationMs = durationMs
                ).onFailure {
                    _errorText.value = it.message ?: "Failed to send voice message"
                }
            }.onFailure {
                _errorText.value = storageUnavailableMessage
            }
        }
    }

    private companion object {
        const val TAG = "ChatVM"
    }
}
