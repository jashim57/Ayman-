package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AymanRepository
import com.example.data.CallSession
import com.example.data.UiState
import com.example.data.UserPrivate
import com.example.data.UserReport
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
    private val repository: AymanRepository,
    currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.asAdminUiState(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Admin observe failed for $label", root)
                emit(UiState.Error(root.message ?: "Admin access required"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val allUsers: StateFlow<UiState<List<UserPrivate>>> =
        repository.observeAllUsersAdmin(currentUserId).asAdminUiState("users")

    val allReports: StateFlow<UiState<List<UserReport>>> =
        repository.observeAllReportsAdmin(currentUserId).asAdminUiState("reports")

    val allCalls: StateFlow<UiState<List<CallSession>>> =
        repository.observeAllCallsAdmin(currentUserId).asAdminUiState("calls")

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    fun toggleUserStatus(user: UserPrivate) {
        val next = if (user.accountStatus == "suspended") "active" else "suspended"
        viewModelScope.launch {
            repository.setAccountStatusAdmin(user.userId, next).onFailure {
                _message.value = it.message ?: "Failed to update status"
            }
        }
    }

    fun updateReportStatus(reportId: String, status: String) {
        viewModelScope.launch {
            repository.updateReportStatusAdmin(reportId, status).onFailure {
                _message.value = it.message ?: "Failed to update report"
            }
        }
    }

    private companion object {
        const val TAG = "AdminVM"
    }
}
