package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.AccountSnapshot
import com.example.di.ShamContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AccountManagementViewModel(
    private val container: ShamContainer,
    val currentUserId: String?
) : ViewModel() {

    private val repo = container.accountManagementRepository

    private val _snapshot = MutableStateFlow<AccountSnapshot?>(null)
    val snapshot: StateFlow<AccountSnapshot?> = _snapshot.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _usernameAvailable = MutableStateFlow<Boolean?>(null)
    val usernameAvailable: StateFlow<Boolean?> = _usernameAvailable.asStateFlow()

    init {
        if (currentUserId != null) {
            viewModelScope.launch {
                repo.observeAccountSnapshot().collect { snap ->
                    _snapshot.value = snap
                }
            }
        }
    }

    fun clearNotices() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun setError(msg: String) {
        _statusMessage.value = null
        _errorMessage.value = msg
    }

    fun refreshAccount() {
        if (currentUserId == null) return
        viewModelScope.launch {
            _isBusy.value = true
            repo.reloadAuthUser()
                .onSuccess { _snapshot.value = it }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun updateDisplayName(rawName: String) {
        if (currentUserId == null) return
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.updateDisplayName(rawName)
                .onSuccess { clean -> _statusMessage.value = "تم تحديث الاسم الشخصي إلى «$clean»." }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun checkUsernameAvailability(rawUsername: String) {
        if (currentUserId == null) return
        viewModelScope.launch {
            clearNotices()
            _usernameAvailable.value = null
            repo.checkUsernameAvailable(rawUsername)
                .onSuccess { available ->
                    _usernameAvailable.value = available
                    if (!available) {
                        _errorMessage.value = "اسم المستخدم هذا محجوز لحساب آخر."
                    } else {
                        _statusMessage.value = "اسم المستخدم متاح ويمكن اعتماده."
                    }
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
        }
    }

    fun clearUsernameAvailability() {
        _usernameAvailable.value = null
    }

    fun updateUsername(rawUsername: String) {
        if (currentUserId == null) return
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.updateUsername(rawUsername)
                .onSuccess { clean ->
                    _usernameAvailable.value = true
                    _statusMessage.value = "تم حفظ اسم المستخدم الفريد @$clean بنجاح."
                }
                .onFailure {
                    _usernameAvailable.value = false
                    _errorMessage.value = it.localizedMessage
                }
            _isBusy.value = false
        }
    }

    fun updateAvatarFromUri(uri: Uri) {
        if (currentUserId == null) return
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.updateAvatarFromUri(uri)
                .onSuccess { _statusMessage.value = "تم تحديث الصورة الشخصية بنجاح." }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun removeCustomAvatar() {
        if (currentUserId == null) return
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.removeCustomAvatar()
                .onSuccess { _statusMessage.value = "تمت إزالة الصورة الشخصية المخصصة." }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun signOutOtherDevices() {
        if (currentUserId == null) return
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            try {
                repo.signOutOtherDevices()
                    .onSuccess { epoch ->
                        _statusMessage.value =
                            "تم إنهاء جميع الجلسات على الأجهزة الأخرى (رقم الجلسة النشطة الآن #$epoch). سيبقى هذا الجهاز مسجلاً للدخول."
                    }
                    .onFailure { _errorMessage.value = it.localizedMessage }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun signOutAllDevices(onSignedOutCurrentDevice: () -> Unit) {
        if (currentUserId == null) return
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            try {
                repo.signOutAllDevices()
                    .onSuccess {
                        onSignedOutCurrentDevice()
                    }
                    .onFailure { _errorMessage.value = it.localizedMessage }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
            }
        }
    }
}
