package com.example.viewmodel

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.VerificationRequestEntity
import com.example.data.remote.AccountProviderType
import com.example.data.remote.AccountValidation
import com.example.data.remote.AuthEntryMode
import com.example.data.remote.AuthEntryOutcome
import com.example.data.remote.OtpDeliveryChannel
import com.example.data.remote.PhoneVerificationEvent
import com.example.data.remote.VerificationPurpose
import com.example.data.remote.VerificationRequestStatus
import com.example.data.remote.VerificationSecurityUtils
import com.example.di.ShamContainer
import com.example.utils.DeviceContactsHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

enum class AuthMethodTab(val labelAr: String) {
    GOOGLE("Google"),
    PHONE("رقم الهاتف"),
    EMAIL("البريد الإلكتروني"),
    VERIFICATION_AGENT("وكيل التحقق OTP")
}

data class ActiveAgentOtpSession(
    val request: VerificationRequestEntity,
    val channel: OtpDeliveryChannel,
    val purpose: VerificationPurpose,
    val userScopeKey: String,
    val normalizedDestination: String,
    val countryCode: String,
    val rawDestination: String,
    val pendingDisplayName: String
)

class ShamAuthViewModel(
    private val container: ShamContainer
) : ViewModel() {

    private val authRepo = container.shamAuthRepository
    private val verificationAgent = container.verificationAgent
    private val verificationConfigStore = container.verificationConfigStore

    private val sessionNonce = UUID.randomUUID().toString()

    private val _entryMode = MutableStateFlow(AuthEntryMode.SIGN_IN)
    val entryMode: StateFlow<AuthEntryMode> = _entryMode.asStateFlow()

    private val _selectedTab = MutableStateFlow(AuthMethodTab.GOOGLE)
    val selectedTab: StateFlow<AuthMethodTab> = _selectedTab.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _phoneOtpState = MutableStateFlow<PhoneOtpFlowState>(PhoneOtpFlowState.Idle)
    val phoneOtpState: StateFlow<PhoneOtpFlowState> = _phoneOtpState.asStateFlow()

    private val _existingAccountPrompt = MutableStateFlow<AuthEntryOutcome.ExistingAccountPrompt?>(null)
    val existingAccountPrompt: StateFlow<AuthEntryOutcome.ExistingAccountPrompt?> = _existingAccountPrompt.asStateFlow()

    private val _agentChannel = MutableStateFlow(OtpDeliveryChannel.SMS)
    val agentChannel: StateFlow<OtpDeliveryChannel> = _agentChannel.asStateFlow()

    private val _activeAgentSession = MutableStateFlow<ActiveAgentOtpSession?>(null)
    val activeAgentSession: StateFlow<ActiveAgentOtpSession?> = _activeAgentSession.asStateFlow()

    val verificationConfig = verificationConfigStore.configFlow

    private var pendingDisplayName: String = ""

    init {
        viewModelScope.launch {
            verificationAgent.recentRequestsFlow.collect { list ->
                val cur = _activeAgentSession.value ?: return@collect
                val updated = list.firstOrNull { it.requestId == cur.request.requestId }
                if (updated != null && updated != cur.request) {
                    _activeAgentSession.value = cur.copy(request = updated)
                }
            }
        }
    }

    fun selectMode(mode: AuthEntryMode) {
        if (_entryMode.value != mode) {
            cancelActiveAgentSessionIfAny()
        }
        _entryMode.value = mode
        clearMessages()
    }

    fun selectTab(tab: AuthMethodTab) {
        if (_selectedTab.value != tab) {
            cancelActiveAgentSessionIfAny()
        }
        _selectedTab.value = tab
        clearMessages()
    }

    fun selectAgentChannel(channel: OtpDeliveryChannel) {
        if (_agentChannel.value != channel) {
            cancelActiveAgentSessionIfAny()
        }
        _agentChannel.value = channel
        clearMessages()
    }

    fun clearMessages() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun setError(msg: String) {
        _statusMessage.value = null
        _errorMessage.value = msg
    }

    // --- Sham Verification Agent Flow (SMS / WhatsApp / Email) ---

    fun requestAgentOtp(
        channel: OtpDeliveryChannel,
        countryCode: String,
        rawDestination: String,
        displayName: String
    ) {
        viewModelScope.launch {
            clearMessages()
            _isBusy.value = true

            val purpose = if (_entryMode.value == AuthEntryMode.SIGN_UP) {
                VerificationPurpose.SIGN_UP
            } else {
                VerificationPurpose.SIGN_IN
            }
            val normalizedDest = VerificationSecurityUtils.validateAndNormalizeDestination(
                channel = channel,
                countryCode = countryCode,
                rawDestination = rawDestination
            ).getOrElse { err ->
                _errorMessage.value = err.localizedMessage
                _isBusy.value = false
                return@launch
            }

            val destHash = DeviceContactsHelper.sha256Hex(normalizedDest)
            val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
            val scopeKey = VerificationSecurityUtils.computeUserScopeKey(uid, sessionNonce, purpose, destHash)

            verificationAgent.requestOtp(
                channel = channel,
                countryCode = countryCode,
                rawDestination = rawDestination,
                purpose = purpose,
                userScopeKey = scopeKey
            ).onSuccess { entity ->
                _activeAgentSession.value = ActiveAgentOtpSession(
                    request = entity,
                    channel = channel,
                    purpose = purpose,
                    userScopeKey = scopeKey,
                    normalizedDestination = normalizedDest,
                    countryCode = countryCode,
                    rawDestination = rawDestination,
                    pendingDisplayName = displayName.trim()
                )
                _statusMessage.value = "${entity.deliveryMessage} (${entity.destinationMasked})"
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage
            }
            _isBusy.value = false
        }
    }

    fun resendAgentOtp() {
        val cur = _activeAgentSession.value ?: return
        viewModelScope.launch {
            clearMessages()
            _isBusy.value = true
            verificationAgent.resendOtp(
                previousRequestId = cur.request.requestId,
                channel = cur.channel,
                countryCode = cur.countryCode,
                rawDestination = cur.rawDestination,
                purpose = cur.purpose,
                userScopeKey = cur.userScopeKey
            ).onSuccess { newEntity ->
                _activeAgentSession.value = cur.copy(request = newEntity)
                _statusMessage.value = "تمت إعادة إرسال رمز جديد عبر ${cur.channel.labelAr}."
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage
            }
            _isBusy.value = false
        }
    }

    fun refreshAgentDeliveryStatus() {
        val cur = _activeAgentSession.value ?: return
        viewModelScope.launch {
            clearMessages()
            _isBusy.value = true
            verificationAgent.refreshDeliveryStatus(cur.request.requestId)
                .onSuccess { updated ->
                    _activeAgentSession.value = cur.copy(request = updated)
                    _statusMessage.value = "حالة الإرسال الحالية: ${updated.deliveryMessage}"
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage
                }
            _isBusy.value = false
        }
    }

    fun verifyAgentOtp(
        rawOtpCode: String,
        onAuthenticated: () -> Unit
    ) {
        val cur = _activeAgentSession.value ?: return
        viewModelScope.launch {
            clearMessages()
            _isBusy.value = true
            verificationAgent.verifyOtpCode(
                requestId = cur.request.requestId,
                rawOtpCode = rawOtpCode,
                expectedUserScopeKey = cur.userScopeKey,
                expectedPurpose = cur.purpose,
                normalizedDestination = cur.normalizedDestination
            ).onSuccess { proof ->
                authRepo.completeAgentVerifiedSignIn(
                    proof = proof,
                    mode = _entryMode.value,
                    rawDisplayName = cur.pendingDisplayName
                ).onSuccess { outcome ->
                    _activeAgentSession.value = null
                    when (outcome) {
                        is AuthEntryOutcome.SignedIn -> {
                            _statusMessage.value = if (outcome.isNewUser) {
                                "تم تأكيد التحقق وإنشاء الحساب عبر ${cur.channel.labelAr} بنجاح."
                            } else {
                                "تم تأكيد التحقق وتسجيل الدخول عبر ${cur.channel.labelAr} بنجاح."
                            }
                            onAuthenticated()
                        }
                        is AuthEntryOutcome.ExistingAccountPrompt -> {
                            _existingAccountPrompt.value = outcome
                        }
                    }
                }.onFailure { err ->
                    _errorMessage.value = err.localizedMessage
                }
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage
            }
            _isBusy.value = false
        }
    }

    fun cancelAgentOtp() {
        val cur = _activeAgentSession.value ?: return
        _activeAgentSession.value = null
        viewModelScope.launch {
            verificationAgent.cancelRequest(cur.request.requestId)
            _statusMessage.value = "تم إلغاء عملية التحقق الحالية."
        }
    }

    private fun cancelActiveAgentSessionIfAny() {
        val cur = _activeAgentSession.value ?: return
        val status = VerificationRequestStatus.fromKey(cur.request.status)
        _activeAgentSession.value = null
        if (!status.isTerminal) {
            viewModelScope.launch {
                verificationAgent.cancelRequest(cur.request.requestId)
            }
        }
    }

    // --- Existing Email, Firebase Phone & Google Flows ---

    fun submitEmailAuth(
        email: String,
        password: String,
        confirmPassword: String,
        displayName: String,
        onAuthenticated: (emailVerificationNotice: String?) -> Unit
    ) {
        viewModelScope.launch {
            clearMessages()
            _isBusy.value = true
            when (_entryMode.value) {
                AuthEntryMode.SIGN_UP -> {
                    authRepo.signUpWithEmail(email, password, confirmPassword, displayName)
                        .onSuccess { outcome ->
                            when (outcome) {
                                is AuthEntryOutcome.SignedIn -> {
                                    val msg = if (outcome.emailVerificationSent) {
                                        "تم إنشاء حسابك وإرسال رابط تأكيد البريد الإلكتروني إلى ${outcome.email}."
                                    } else {
                                        "تم إنشاء حسابك. يمكنك تأكيد البريد الإلكتروني من «وسائل تسجيل الدخول»."
                                    }
                                    _statusMessage.value = msg
                                    onAuthenticated(msg)
                                }
                                is AuthEntryOutcome.ExistingAccountPrompt -> {
                                    _existingAccountPrompt.value = outcome
                                }
                            }
                        }
                        .onFailure { _errorMessage.value = it.localizedMessage }
                }
                AuthEntryMode.SIGN_IN -> {
                    authRepo.signInWithEmail(email, password)
                        .onSuccess {
                            _statusMessage.value = "تم تسجيل الدخول بالبريد الإلكتروني بنجاح."
                            onAuthenticated(null)
                        }
                        .onFailure { _errorMessage.value = it.localizedMessage }
                }
            }
            _isBusy.value = false
        }
    }

    fun sendPasswordReset(rawEmail: String) {
        viewModelScope.launch {
            clearMessages()
            _isBusy.value = true
            authRepo.sendPasswordReset(rawEmail)
                .onSuccess { cleanEmail ->
                    _statusMessage.value =
                        "تم إرسال رابط استعادة كلمة المرور إلى ($cleanEmail) إذا كان مسجلاً."
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun sendPhoneOtp(
        activity: Activity,
        countryCode: String,
        rawLocalPhone: String,
        displayName: String,
        onAuthenticated: () -> Unit
    ) {
        val currentState = _phoneOtpState.value
        val resendToken = (currentState as? PhoneOtpFlowState.CodeSent)?.resendToken
        pendingDisplayName = displayName
        clearMessages()
        _phoneOtpState.value = PhoneOtpFlowState.Sending(rawLocalPhone)
        authRepo.startPhoneAuthVerification(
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
                        searchableByPhone = false
                    )
                    _statusMessage.value = "تم إرسال رمز التحقق SMS إلى ${event.e164Phone}."
                }
                is PhoneVerificationEvent.AutoVerified -> {
                    completePhoneCredential(event.credential, onAuthenticated)
                }
                is PhoneVerificationEvent.Failed -> {
                    _phoneOtpState.value = PhoneOtpFlowState.Idle
                    _errorMessage.value = event.message
                }
            }
        }
    }

    fun verifyPhoneOtp(smsCode: String, onAuthenticated: () -> Unit) {
        val state = _phoneOtpState.value as? PhoneOtpFlowState.CodeSent ?: return
        val clean = smsCode.trim()
        if (clean.length < 4) {
            _errorMessage.value = "أدخل رمز التحقق SMS المكوّن من 6 أرقام."
            return
        }
        val credential = try {
            PhoneAuthProvider.getCredential(state.verificationId, clean)
        } catch (e: Exception) {
            _errorMessage.value = AccountValidation.mapAuthException(e)
            return
        }
        completePhoneCredential(credential, onAuthenticated)
    }

    fun resetPhoneOtpFlow() {
        _phoneOtpState.value = PhoneOtpFlowState.Idle
    }

    private fun completePhoneCredential(
        credential: PhoneAuthCredential,
        onAuthenticated: () -> Unit
    ) {
        viewModelScope.launch {
            clearMessages()
            _phoneOtpState.value = PhoneOtpFlowState.Verifying
            _isBusy.value = true
            authRepo.completePhoneAuth(credential, _entryMode.value, pendingDisplayName)
                .onSuccess { outcome ->
                    _phoneOtpState.value = PhoneOtpFlowState.Idle
                    when (outcome) {
                        is AuthEntryOutcome.SignedIn -> {
                            _statusMessage.value = if (outcome.isNewUser) {
                                "تم إنشاء حسابك برقم الهاتف بنجاح."
                            } else {
                                "تم تسجيل الدخول برقم الهاتف بنجاح."
                            }
                            onAuthenticated()
                        }
                        is AuthEntryOutcome.ExistingAccountPrompt -> {
                            _existingAccountPrompt.value = outcome
                        }
                    }
                }
                .onFailure {
                    _phoneOtpState.value = PhoneOtpFlowState.Idle
                    _errorMessage.value = it.localizedMessage
                }
            _isBusy.value = false
        }
    }

    fun handleGoogleIdToken(googleIdToken: String, onAuthenticated: () -> Unit) {
        viewModelScope.launch {
            clearMessages()
            _isBusy.value = true
            authRepo.completeGoogleAuth(googleIdToken, _entryMode.value)
                .onSuccess { outcome ->
                    when (outcome) {
                        is AuthEntryOutcome.SignedIn -> {
                            _statusMessage.value = if (outcome.isNewUser) {
                                "تم إنشاء حسابك عبر Google بنجاح."
                            } else {
                                "تم تسجيل الدخول بحساب Google بنجاح."
                            }
                            onAuthenticated()
                        }
                        is AuthEntryOutcome.ExistingAccountPrompt -> {
                            _existingAccountPrompt.value = outcome
                        }
                    }
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun acceptExistingAccountSignIn(onAuthenticated: () -> Unit) {
        val prompt = _existingAccountPrompt.value ?: return
        _existingAccountPrompt.value = null
        if (prompt.requiresCredentialSignIn) {
            _entryMode.value = AuthEntryMode.SIGN_IN
            _selectedTab.value = when (prompt.providerType) {
                AccountProviderType.PHONE -> AuthMethodTab.PHONE
                AccountProviderType.EMAIL_PASSWORD -> AuthMethodTab.EMAIL
                AccountProviderType.GOOGLE -> AuthMethodTab.GOOGLE
            }
            _statusMessage.value = "يمكنك الآن تسجيل الدخول إلى حسابك الموجود أدناه."
        } else {
            viewModelScope.launch {
                _isBusy.value = true
                authRepo.confirmEnterExistingAccount()
                    .onSuccess {
                        _statusMessage.value = "تم تسجيل الدخول إلى حسابك الموجود بنجاح."
                        onAuthenticated()
                    }
                    .onFailure { _errorMessage.value = it.localizedMessage }
                _isBusy.value = false
            }
        }
    }

    fun declineExistingAccountPrompt() {
        val prompt = _existingAccountPrompt.value
        _existingAccountPrompt.value = null
        if (prompt != null && !prompt.requiresCredentialSignIn) {
            authRepo.cancelUnconfirmedExistingAccountSession()
        }
    }
}
