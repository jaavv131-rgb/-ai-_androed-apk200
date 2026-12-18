package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.di.ShamContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ShamAuthViewModel(
    private val container: ShamContainer
) : ViewModel() {

    private val authRepo = container.shamAuthRepository

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearMessages() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun setError(msg: String) {
        _statusMessage.value = null
        _errorMessage.value = msg
    }

    fun handleGoogleIdToken(googleIdToken: String, onAuthenticated: () -> Unit) {
        viewModelScope.launch {
            clearMessages()
            _isBusy.value = true
            authRepo.completeGoogleAuth(googleIdToken)
                .onSuccess { res ->
                    _statusMessage.value = when (res.approvalState) {
                        is com.example.data.remote.LoginApprovalUiState.Approved -> {
                            if (res.isNewUser) "تم إنشاء حسابك عبر Google بنجاح."
                            else "تم تسجيل الدخول بحساب Google بنجاح."
                        }
                        is com.example.data.remote.LoginApprovalUiState.Rejected ->
                            "تم رفض طلب تسجيل الدخول لهذا الحساب."
                        is com.example.data.remote.LoginApprovalUiState.Revoked ->
                            "تم إلغاء موافقة الدخول لهذا الحساب."
                        else -> com.example.data.remote.LOGIN_PENDING_MESSAGE_AR
                    }
                    onAuthenticated()
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }
}
