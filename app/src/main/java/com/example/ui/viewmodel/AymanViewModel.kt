package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AymanRepository
import com.example.data.BlockedUser
import com.example.data.CallSession
import com.example.data.ChatRoom
import com.example.data.ContactEntry
import com.example.data.DirectoryProfile
import com.example.data.UiState
import com.example.data.UserPrivate
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AymanViewModel(
    val repository: AymanRepository,
    val currentUserId: String,
    private val userEmail: String?,
    private val userEmailVerified: Boolean,
    private val defaultDisplayName: String?,
    private val defaultPhotoUrl: String?
) : ViewModel() {

    private fun <T> Flow<T>.asUiState(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing $label", root)
                emit(UiState.Error(root.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val myProfile: StateFlow<UiState<UserPrivate?>> =
        repository.observeMyProfile(currentUserId).asUiState("profile")

    val directory: StateFlow<UiState<List<DirectoryProfile>>> =
        repository.observeDirectory(currentUserId).asUiState("directory")

    val contacts: StateFlow<UiState<List<ContactEntry>>> =
        repository.observeContacts(currentUserId).asUiState("contacts")

    val blockedUsers: StateFlow<UiState<List<BlockedUser>>> =
        repository.observeBlockedUsers(currentUserId).asUiState("blocked users")

    val chats: StateFlow<UiState<List<ChatRoom>>> =
        repository.observeChats(currentUserId).asUiState("chats")

    val calls: StateFlow<UiState<List<CallSession>>> =
        repository.observeCalls(currentUserId).asUiState("calls")

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val incomingCall: StateFlow<CallSession?> = combine(calls, blockedUsers) { callsState, blockedState ->
        val callList = (callsState as? UiState.Success)?.data ?: emptyList()
        val blockedSet = ((blockedState as? UiState.Success)?.data ?: emptyList())
            .map { it.blockedUid }
            .toSet()
        val ringing = callList.firstOrNull { it.calleeUid == currentUserId && it.status == "ringing" }
        if (ringing != null && ringing.callerUid in blockedSet) {
            declineIncomingCall(ringing.id)
            null
        } else {
            ringing
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
    )

    init {
        viewModelScope.launch {
            _isAdmin.value = repository.checkIsAdmin(currentUserId, userEmail, userEmailVerified)
            repository.setPresence(true)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    fun saveProfile(
        displayName: String,
        handle: String,
        countryCode: String,
        phoneNumber: String?,
        bio: String?,
        discoverable: Boolean,
        onDone: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.upsertMyProfile(
                displayName = displayName.ifBlank { defaultDisplayName ?: "Ayman User" },
                handle = handle,
                countryCode = countryCode,
                phoneNumber = phoneNumber,
                bio = bio,
                discoverable = discoverable,
                email = userEmail,
                avatarUrl = defaultPhotoUrl
            )
            result.onSuccess {
                onDone(true)
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Failed to save profile"
                onDone(false)
            }
        }
    }

    fun saveContact(profile: DirectoryProfile) {
        viewModelScope.launch {
            repository.saveContact(profile).onFailure {
                _statusBanner.value = it.message ?: "Could not save contact"
            }
        }
    }

    fun removeContact(contactUid: String) {
        viewModelScope.launch {
            repository.removeContact(contactUid).onFailure {
                _statusBanner.value = it.message ?: "Could not remove contact"
            }
        }
    }

    fun blockUser(targetUid: String, reason: String? = null) {
        viewModelScope.launch {
            repository.blockUser(targetUid, reason).onFailure {
                _statusBanner.value = it.message ?: "Could not block user"
            }
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            repository.unblockUser(targetUid).onFailure {
                _statusBanner.value = it.message ?: "Could not unblock user"
            }
        }
    }

    fun reportUser(reportedUid: String, reason: String, details: String?) {
        viewModelScope.launch {
            repository.submitReport(reportedUid, reason, details).onSuccess {
                _statusBanner.value = "Report submitted for review"
            }.onFailure {
                _statusBanner.value = it.message ?: "Failed to submit report"
            }
        }
    }

    fun openOrCreateChat(peerUid: String, peerName: String, onReady: (String) -> Unit) {
        val myName = (myProfile.value as? UiState.Success)?.data?.displayName
            ?: defaultDisplayName
            ?: "User"
        viewModelScope.launch {
            repository.ensureChatRoom(myName, peerUid, peerName)
                .onSuccess { chatId -> onReady(chatId) }
                .onFailure { _statusBanner.value = it.message ?: "Unable to open chat" }
        }
    }

    fun startCall(
        calleeUid: String,
        calleeName: String,
        callType: String,
        onReady: (String) -> Unit
    ) {
        val blockedSet = ((blockedUsers.value as? UiState.Success)?.data ?: emptyList())
            .map { it.blockedUid }
            .toSet()
        if (calleeUid in blockedSet) {
            _statusBanner.value = "Unblock this user before placing a call"
            return
        }
        val myName = (myProfile.value as? UiState.Success)?.data?.displayName
            ?: defaultDisplayName
            ?: "Caller"
        viewModelScope.launch {
            repository.createCallSession(myName, calleeUid, calleeName, callType)
                .onSuccess { callId -> onReady(callId) }
                .onFailure { _statusBanner.value = it.message ?: "Unable to place call" }
        }
    }

    fun declineIncomingCall(callId: String) {
        viewModelScope.launch {
            repository.updateCallStatus(callId, "rejected", 0L)
        }
    }

    fun syncFcmToken(token: String) {
        viewModelScope.launch {
            repository.updateFcmToken(token)
        }
    }

    fun updateVerifiedPhone(e164Phone: String) {
        viewModelScope.launch {
            repository.updateVerifiedPhoneNumber(e164Phone)
                .onSuccess { _statusBanner.value = "Verified phone number updated" }
                .onFailure { _statusBanner.value = it.message ?: "Failed to save phone number" }
        }
    }

    fun deleteAccount(
        recentLoginErrorMessage: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.deleteMyAccount()
                .onSuccess { onSuccess() }
                .onFailure { err ->
                    val isRecentLogin = err.javaClass.simpleName.contains("RecentLogin", ignoreCase = true) ||
                        err.message?.contains("recent", ignoreCase = true) == true
                    onError(if (isRecentLogin) recentLoginErrorMessage else (err.message ?: "Account deletion failed"))
                }
        }
    }

    fun refreshPresenceOnline() {
        viewModelScope.launch {
            repository.setPresence(true)
        }
    }

    suspend fun markOffline() {
        repository.setPresence(false)
    }

    fun currentDisplayName(): String =
        (myProfile.value as? UiState.Success)?.data?.displayName
            ?: defaultDisplayName
            ?: "User"

    private companion object {
        const val TAG = "AymanVM"
    }
}
