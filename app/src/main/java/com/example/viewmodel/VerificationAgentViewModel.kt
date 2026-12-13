package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.VerificationRequestEntity
import com.example.data.remote.VerificationAgentConfig
import com.example.data.remote.VerificationAgentHealthSnapshot
import com.example.data.remote.VerificationMetrics
import com.example.di.ShamContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VerificationAgentViewModel(
    private val container: ShamContainer
) : ViewModel() {

    private val configStore = container.verificationConfigStore
    private val agent = container.verificationAgent

    val config: StateFlow<VerificationAgentConfig> = configStore.configFlow
    val healthSnapshot: StateFlow<VerificationAgentHealthSnapshot> = agent.healthSnapshot

    val recentRequests: StateFlow<List<VerificationRequestEntity>> = agent.recentRequestsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val metrics: StateFlow<VerificationMetrics> = agent.metricsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VerificationMetrics())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearNotices() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun saveConfig(
        otpAgentBaseUrl: String,
        verifyServerBaseUrl: String,
        otpAgentTokenInput: String?,
        verifyServerTokenInput: String?,
        agentClientId: String,
        fcmStatusSyncEnabled: Boolean
    ) {
        clearNotices()
        configStore.saveConfig(
            otpAgentBaseUrl = otpAgentBaseUrl,
            verifyServerBaseUrl = verifyServerBaseUrl,
            otpAgentTokenInput = otpAgentTokenInput,
            verifyServerTokenInput = verifyServerTokenInput,
            agentClientId = agentClientId,
            fcmStatusSyncEnabled = fcmStatusSyncEnabled
        ).onSuccess {
            _statusMessage.value = "تم حفظ إعدادات الربط والمصادقة المشفرة بنجاح."
        }.onFailure { err ->
            _errorMessage.value = err.localizedMessage
        }
    }

    fun clearStoredTokens() {
        clearNotices()
        configStore.clearStoredTokens()
        _statusMessage.value = "تم مسح رموز المصادقة المحفوظة محلياً."
    }

    fun testConnections() {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            val snap = agent.testConnections()
            if (snap.verificationAgentReady) {
                _statusMessage.value = "تم التحقق من الاتصال الآمن بـ Sham OTP Agent وخادم التحقق المركزي."
            } else {
                _errorMessage.value = snap.verificationAgentNote
            }
            _isBusy.value = false
        }
    }

    fun refreshRequestStatus(requestId: String) {
        viewModelScope.launch {
            clearNotices()
            _isBusy.value = true
            agent.refreshDeliveryStatus(requestId)
                .onSuccess { updated ->
                    _statusMessage.value = "تم تحديث حالة الطلب: ${updated.deliveryMessage}"
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage
                }
            _isBusy.value = false
        }
    }

    fun cancelRequest(requestId: String) {
        viewModelScope.launch {
            clearNotices()
            agent.cancelRequest(requestId)
            _statusMessage.value = "تم إلغاء طلب التحقق."
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            clearNotices()
            agent.clearHistory()
            _statusMessage.value = "تم مسح سجل طلبات التحقق المحلي."
        }
    }
}
