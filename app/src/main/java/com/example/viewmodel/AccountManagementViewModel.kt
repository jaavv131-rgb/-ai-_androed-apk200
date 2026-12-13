package com.example.viewmodel

import android.app.Activity
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.AccountCollisionException
import com.example.data.remote.AccountSnapshot
import com.example.data.remote.AccountValidation
import com.example.data.remote.PhoneVerificationEvent
import com.example.data.remote.RecentLoginRequiredException
import com.example.di.ShamContainer
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface PhoneOtpFlowState {
    data object Idle : PhoneOtpFlowState
    data class Sending(val e164Phone: String) : PhoneOtpFlowState
    data class CodeSent(
        val verificationId: String,
        val resendToken: PhoneAuthProvider.ForceResendingToken,
        val e164Phone: String,
        val countryCode: String,
        val searchableByPhone: Boolean
    ) : PhoneOtpFlowState
    data object Verifying : PhoneOtpFlowState
}

sealed interface PendingSensitiveAction {
    data class EmailChange(val newEmail: String) : PendingSensitiveAction
    data class ApplyPhone(
        val credential: PhoneAuthCredential,
        val e164Phone: String,
        val countryCode: String,
        val searchableByPhone: Boolean
    ) : PendingSensitiveAction
    data class LinkPassword(val newPassword: String, val confirmPassword: String) : PendingSensitiveAction
    data class UnlinkProvider(val providerId: String) : PendingSensitiveAction
}

class AccountManagementViewModel(
    private val container: ShamContainer,
    val currentUserId: String?
) : ViewModel() {

    private val repo = container.accountManagementRepository

    private val _pendingNewEmail = MutableStateFlow<String?>(null)
    val pendingNewEmail: StateFlow<String?> = _pendingNewEmail.asStateFlow()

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

    private val _phoneOtpState = MutableStateFlow<PhoneOtpFlowState>(PhoneOtpFlowState.Idle)
    val phoneOtpState: StateFlow<PhoneOtpFlowState> = _phoneOtpState.asStateFlow()

    private val _pendingReauthAction = MutableStateFlow<PendingSensitiveAction?>(null)
    val pendingReauthAction: StateFlow<PendingSensitiveAction?> = _pendingReauthAction.asStateFlow()

    private val _collisionPrompt = MutableStateFlow<AccountCollisionException?>(null)
    val collisionPrompt: StateFlow<AccountCollisionException?> = _collisionPrompt.asStateFlow()

    private var previousEmailBeforeChange: String? = null

    init {
        if (currentUserId != null) {
            viewModelScope.launch {
                repo.observeAccountSnapshot(_pendingNewEmail).collect { snap ->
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
            repo.reloadAuthUser(_pendingNewEmail.value)
                .onSuccess { _snapshot.value = it }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun updateDisplayName(rawName: String) {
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
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.removeCustomAvatar()
                .onSuccess { _statusMessage.value = "تمت إزالة الصورة الشخصية المخصصة." }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun requestEmailChange(
        newEmail: String,
        currentPassword: String? = null,
        googleIdToken: String? = null
    ) {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            if (previousEmailBeforeChange == null) {
                previousEmailBeforeChange = _snapshot.value?.email
            }
            repo.requestEmailChangeWithVerification(newEmail, currentPassword, googleIdToken)
                .onSuccess { cleanNew ->
                    _pendingNewEmail.value = cleanNew
                    _pendingReauthAction.value = null
                    _statusMessage.value =
                        "تم إرسال رابط التحقق إلى $cleanNew. افتح الرسالة واضغط رابط التأكيد ثم اضغط «تأكيد إتمام التغيير»."
                }
                .onFailure { err ->
                    val reauth = generateSequence(err) { it.cause }.firstOrNull { it is RecentLoginRequiredException }
                    val collision = generateSequence(err) { it.cause }.filterIsInstance<AccountCollisionException>().firstOrNull()
                    when {
                        reauth != null -> _pendingReauthAction.value = PendingSensitiveAction.EmailChange(newEmail)
                        collision != null -> _collisionPrompt.value = collision
                        else -> _errorMessage.value = err.localizedMessage
                    }
                }
            _isBusy.value = false
        }
    }

    fun confirmEmailChangeCompleted() {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.finalizeEmailChangeAfterVerification(_pendingNewEmail.value, previousEmailBeforeChange)
                .onSuccess { confirmed ->
                    _pendingNewEmail.value = null
                    previousEmailBeforeChange = null
                    _statusMessage.value = "تم التحقق من ملكية البريد وتحديثه إلى $confirmed."
                    refreshAccount()
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun resendCurrentEmailVerification() {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.resendCurrentEmailVerification()
                .onSuccess { email ->
                    _statusMessage.value = "تم إرسال رابط تأكيد الملكية إلى $email. افتحه ثم اضغط «تحقق من التفعيل»."
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun syncCurrentEmailVerification() {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.syncCurrentEmailVerificationStatus()
                .onSuccess { verified ->
                    if (verified) {
                        _statusMessage.value = "تم تأكيد ملكية البريد الإلكتروني وتوثيقه بنجاح."
                        refreshAccount()
                    } else {
                        _errorMessage.value = "لم يتم تأكيد البريد الإلكتروني بعد. افتح الرسالة المرسلة لبريدك ثم أعد المحاولة."
                    }
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun sendPasswordResetForCurrentEmail() {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.sendPasswordResetForCurrentEmail()
                .onSuccess { email ->
                    _statusMessage.value = "تم إرسال رابط استعادة كلمة المرور إلى $email."
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun dismissCollisionPrompt() {
        _collisionPrompt.value = null
    }

    fun cancelPendingEmailChange() {
        _pendingNewEmail.value = null
        previousEmailBeforeChange = null
    }

    fun sendPhoneOtp(
        activity: Activity,
        countryCode: String,
        rawLocalPhone: String,
        searchableByPhone: Boolean
    ) {
        val currentState = _phoneOtpState.value
        val resendToken = (currentState as? PhoneOtpFlowState.CodeSent)?.resendToken
        viewModelScope.launch {
            clearNotices()
            _phoneOtpState.value = PhoneOtpFlowState.Sending(rawLocalPhone)
            repo.startPhoneVerification(
                activity = activity,
                countryCode = countryCode,
                rawLocalPhone = rawLocalPhone,
                resendToken = resendToken
            ) { event ->
                when (event) {
                    is PhoneVerificationEvent.CodeSent -> {
                        _phoneOtpState.value = PhoneOtpFlowState.CodeSent(
                            verificationId = event.verificationId,
                            resendToken = event.resendToken,
                            e164Phone = event.e164Phone,
                            countryCode = countryCode,
                            searchableByPhone = searchableByPhone
                        )
                        _statusMessage.value = "تم إرسال رمز التحقق SMS إلى ${event.e164Phone}."
                    }
                    is PhoneVerificationEvent.AutoVerified -> {
                        applyPhoneCredentialInternal(
                            credential = event.credential,
                            e164Phone = event.e164Phone,
                            countryCode = countryCode,
                            searchableByPhone = searchableByPhone
                        )
                    }
                    is PhoneVerificationEvent.Failed -> {
                        _phoneOtpState.value = PhoneOtpFlowState.Idle
                        _errorMessage.value = event.message
                    }
                }
            }
        }
    }

    fun verifyPhoneOtp(smsCode: String) {
        val state = _phoneOtpState.value as? PhoneOtpFlowState.CodeSent ?: return
        val cleanCode = smsCode.trim()
        if (cleanCode.length < 4) {
            _errorMessage.value = "أدخل رمز التحقق المكوّن من 6 أرقام."
            return
        }
        val credential = try {
            PhoneAuthProvider.getCredential(state.verificationId, cleanCode)
        } catch (e: Exception) {
            _errorMessage.value = AccountValidation.mapAuthException(e)
            return
        }
        applyPhoneCredentialInternal(
            credential = credential,
            e164Phone = state.e164Phone,
            countryCode = state.countryCode,
            searchableByPhone = state.searchableByPhone
        )
    }

    fun resetPhoneOtpFlow() {
        _phoneOtpState.value = PhoneOtpFlowState.Idle
    }

    private fun applyPhoneCredentialInternal(
        credential: PhoneAuthCredential,
        e164Phone: String,
        countryCode: String,
        searchableByPhone: Boolean,
        currentPassword: String? = null,
        googleIdToken: String? = null
    ) {
        viewModelScope.launch {
            clearNotices()
            _phoneOtpState.value = PhoneOtpFlowState.Verifying
            _isBusy.value = true
            repo.applyPhoneCredential(
                credential = credential,
                e164Phone = e164Phone,
                countryCode = countryCode,
                searchableByPhone = searchableByPhone,
                currentPasswordForReauth = currentPassword,
                googleIdTokenForReauth = googleIdToken
            ).onSuccess { verified ->
                _phoneOtpState.value = PhoneOtpFlowState.Idle
                _pendingReauthAction.value = null
                _statusMessage.value = "تم التحقق من رقم الهاتف وتوثيقه بنجاح: $verified"
                refreshAccount()
            }.onFailure { err ->
                _phoneOtpState.value = PhoneOtpFlowState.Idle
                val reauth = generateSequence(err) { it.cause }.firstOrNull { it is RecentLoginRequiredException }
                val collision = generateSequence(err) { it.cause }.filterIsInstance<AccountCollisionException>().firstOrNull()
                when {
                    reauth != null -> {
                        _pendingReauthAction.value = PendingSensitiveAction.ApplyPhone(
                            credential, e164Phone, countryCode, searchableByPhone
                        )
                    }
                    collision != null -> _collisionPrompt.value = collision
                    else -> _errorMessage.value = err.localizedMessage
                }
            }
            _isBusy.value = false
        }
    }

    fun changePassword(currentPassword: String, newPassword: String, confirmPassword: String) {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.changePassword(currentPassword, newPassword, confirmPassword)
                .onSuccess {
                    _statusMessage.value = "تم تغيير كلمة المرور بنجاح."
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun linkPasswordProvider(
        newPassword: String,
        confirmPassword: String,
        googleIdToken: String? = null
    ) {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.linkPasswordProvider(newPassword, confirmPassword, googleIdToken)
                .onSuccess {
                    _pendingReauthAction.value = null
                    _statusMessage.value = "تم ربط كلمة المرور بحسابك بنجاح."
                    refreshAccount()
                }
                .onFailure { err ->
                    val root = generateSequence(err) { it.cause }.firstOrNull { it is RecentLoginRequiredException }
                    if (root != null) {
                        _pendingReauthAction.value = PendingSensitiveAction.LinkPassword(newPassword, confirmPassword)
                    } else {
                        _errorMessage.value = err.localizedMessage
                    }
                }
            _isBusy.value = false
        }
    }

    fun linkGoogleProvider(googleIdToken: String) {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.linkGoogleProvider(googleIdToken)
                .onSuccess {
                    _statusMessage.value = "تم ربط حساب Google بحسابك بنجاح."
                    refreshAccount()
                }
                .onFailure { err ->
                    val collision = generateSequence(err) { it.cause }.filterIsInstance<AccountCollisionException>().firstOrNull()
                    if (collision != null) {
                        _collisionPrompt.value = collision
                    } else {
                        _errorMessage.value = err.localizedMessage
                    }
                }
            _isBusy.value = false
        }
    }

    fun unlinkProvider(
        providerId: String,
        currentPassword: String? = null,
        googleIdToken: String? = null
    ) {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            repo.unlinkProvider(providerId, currentPassword, googleIdToken)
                .onSuccess {
                    _pendingReauthAction.value = null
                    _statusMessage.value = "تم فصل وسيلة تسجيل الدخول بنجاح."
                    refreshAccount()
                }
                .onFailure { err ->
                    val root = generateSequence(err) { it.cause }.firstOrNull { it is RecentLoginRequiredException }
                    if (root != null) {
                        _pendingReauthAction.value = PendingSensitiveAction.UnlinkProvider(providerId)
                    } else {
                        _errorMessage.value = err.localizedMessage
                    }
                }
            _isBusy.value = false
        }
    }

    fun executePendingReauthWithPassword(currentPassword: String) {
        val action = _pendingReauthAction.value ?: return
        _pendingReauthAction.value = null
        dispatchReauthedAction(action, currentPassword = currentPassword, googleIdToken = null)
    }

    fun executePendingReauthWithGoogle(googleIdToken: String) {
        val action = _pendingReauthAction.value ?: return
        _pendingReauthAction.value = null
        dispatchReauthedAction(action, currentPassword = null, googleIdToken = googleIdToken)
    }

    fun dismissReauthDialog() {
        _pendingReauthAction.value = null
    }

    private fun dispatchReauthedAction(
        action: PendingSensitiveAction,
        currentPassword: String?,
        googleIdToken: String?
    ) {
        when (action) {
            is PendingSensitiveAction.EmailChange ->
                requestEmailChange(action.newEmail, currentPassword, googleIdToken)
            is PendingSensitiveAction.ApplyPhone ->
                applyPhoneCredentialInternal(
                    action.credential, action.e164Phone, action.countryCode, action.searchableByPhone,
                    currentPassword, googleIdToken
                )
            is PendingSensitiveAction.LinkPassword ->
                linkPasswordProvider(action.newPassword, action.confirmPassword, googleIdToken)
            is PendingSensitiveAction.UnlinkProvider ->
                unlinkProvider(action.providerId, currentPassword, googleIdToken)
        }
    }

    fun signOutOtherDevices() {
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
