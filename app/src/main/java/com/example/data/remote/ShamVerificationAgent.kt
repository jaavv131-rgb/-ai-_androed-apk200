package com.example.data.remote

import com.example.data.local.ShamDao
import com.example.data.local.VerificationRequestEntity
import com.example.utils.DeviceContactsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Sham Verification Agent
 *
 * Strict separation of duties:
 * 1. NEVER sends SMS, WhatsApp, or Email directly.
 * 2. NEVER generates OTP codes.
 * 3. NEVER verifies OTP codes locally or delegates verification to Sham OTP Agent.
 * 4. Dispatches OTP send requests to Sham OTP Agent, receives delivery status updates,
 *    and submits user-entered OTP codes strictly to the Central Verification Server.
 * 5. NEVER stores plaintext OTP codes in database or logs.
 */
class ShamVerificationAgent(
    private val dao: ShamDao,
    private val configStore: VerificationAgentConfigStore,
    private val transport: VerificationNetworkTransport = OkHttpVerificationTransport(),
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    private val agentScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _healthSnapshot = MutableStateFlow(buildInitialHealth())
    val healthSnapshot: StateFlow<VerificationAgentHealthSnapshot> = _healthSnapshot.asStateFlow()

    val recentRequestsFlow: Flow<List<VerificationRequestEntity>> = dao.observeVerificationRequests()

    val metricsFlow: Flow<VerificationMetrics> = recentRequestsFlow.map { list ->
        val now = clockMillis()
        var succeeded = 0
        var failed = 0
        var expiredOrCancelled = 0
        var active = 0
        list.forEach { req ->
            val st = effectiveStatus(req, now)
            when (st) {
                VerificationRequestStatus.VERIFIED -> succeeded++
                VerificationRequestStatus.FAILED, VerificationRequestStatus.LOCKED_OUT -> failed++
                VerificationRequestStatus.EXPIRED, VerificationRequestStatus.CANCELLED, VerificationRequestStatus.SUPERSEDED -> expiredOrCancelled++
                VerificationRequestStatus.PENDING_DISPATCH,
                VerificationRequestStatus.DISPATCHED,
                VerificationRequestStatus.DELIVERED,
                VerificationRequestStatus.VERIFYING -> active++
            }
        }
        VerificationMetrics(
            totalRequests = list.size,
            succeededCount = succeeded,
            failedCount = failed,
            expiredOrCancelledCount = expiredOrCancelled,
            activeCount = active
        )
    }

    init {
        agentScope.launch {
            VerificationDeliveryEventsBus.events.collect { event ->
                onDeliveryPushReceived(event)
            }
        }
    }

    private fun buildInitialHealth(): VerificationAgentHealthSnapshot {
        val cfg = configStore.currentConfig()
        val otpValid = VerificationSecurityUtils.validateHttpsEndpoint(cfg.otpAgentBaseUrl).isSuccess
        val verifyValid = VerificationSecurityUtils.validateHttpsEndpoint(cfg.verifyServerBaseUrl).isSuccess
        return VerificationAgentHealthSnapshot(
            verificationAgentReady = otpValid && verifyValid,
            verificationAgentNote = if (otpValid && verifyValid) {
                "الوكيل مهيأ وجاهز للتواصل الآمن"
            } else {
                "يرجى ضبط روابط Sham OTP Agent وخادم التحقق المركزي"
            },
            otpAgentProbe = EndpointProbeResult(
                state = if (otpValid) EndpointConnectionState.CONNECTED else EndpointConnectionState.UNCONFIGURED,
                message = if (otpValid) "تم ضبط الرابط — اضغط «اختبار الاتصال» للفحص المباشر" else "لم يُضبط رابط Sham OTP Agent"
            ),
            verifyServerProbe = EndpointProbeResult(
                state = if (verifyValid) EndpointConnectionState.CONNECTED else EndpointConnectionState.UNCONFIGURED,
                message = if (verifyValid) "تم ضبط الرابط — اضغط «اختبار الاتصال» للفحص المباشر" else "لم يُضبط رابط خادم التحقق المركزي"
            )
        )
    }

    suspend fun testConnections(): VerificationAgentHealthSnapshot {
        val cfg = configStore.currentConfig()
        val otpProbe = transport.probeHealth(cfg.otpAgentBaseUrl, cfg.otpAgentToken, "Sham OTP Agent")
        val verifyProbe = transport.probeHealth(cfg.verifyServerBaseUrl, cfg.verifyServerToken, "خادم التحقق المركزي")
        val ready = otpProbe.state == EndpointConnectionState.CONNECTED &&
            verifyProbe.state == EndpointConnectionState.CONNECTED
        val note = when {
            ready -> "جميع الاتصالات نشطة وآمنة عبر HTTPS"
            otpProbe.state == EndpointConnectionState.AUTH_ERROR ||
                verifyProbe.state == EndpointConnectionState.AUTH_ERROR -> "خطأ في رمز مصادقة أحد الخادمين"
            otpProbe.state == EndpointConnectionState.UNCONFIGURED ||
                verifyProbe.state == EndpointConnectionState.UNCONFIGURED -> "يلزم إكمال إعدادات الربط أولاً"
            else -> "أحد الخادمين غير متصل حالياً"
        }
        val snapshot = VerificationAgentHealthSnapshot(
            verificationAgentReady = ready,
            verificationAgentNote = note,
            otpAgentProbe = otpProbe,
            verifyServerProbe = verifyProbe,
            lastUpdatedMillis = clockMillis()
        )
        _healthSnapshot.value = snapshot
        return snapshot
    }

    suspend fun requestOtp(
        channel: OtpDeliveryChannel,
        countryCode: String,
        rawDestination: String,
        purpose: VerificationPurpose,
        userScopeKey: String,
        ttlSeconds: Int = DEFAULT_TTL_SECONDS,
        maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
        resendCount: Int = 0
    ): Result<VerificationRequestEntity> {
        val cfg = configStore.currentConfig()
        if (!cfg.hasValidUrls) {
            testConnections()
            return Result.failure(
                IllegalStateException("إعدادات الاتصال بـ Sham OTP Agent وخادم التحقق المركزي غير مضبوطة. اضبطها من الإعدادات -> Sham Verification Agent.")
            )
        }

        val normalizedDest = VerificationSecurityUtils.validateAndNormalizeDestination(channel, countryCode, rawDestination)
            .getOrElse { return Result.failure(it) }
        val destHash = DeviceContactsHelper.sha256Hex(normalizedDest)
        val maskedDest = VerificationSecurityUtils.maskDestination(channel, normalizedDest)

        val now = clockMillis()
        dao.expireElapsedRequests(now)

        val requestId = UUID.randomUUID().toString()
        dao.supersedeOpenRequestsForScope(userScopeKey, requestId)

        val safeTtl = ttlSeconds.coerceIn(60, 900)
        val safeMaxAttempts = maxAttempts.coerceIn(1, 10)
        val initialEntity = VerificationRequestEntity(
            requestId = requestId,
            userScopeKey = userScopeKey,
            purpose = purpose.wireKey,
            channel = channel.wireKey,
            destinationMasked = maskedDest,
            destinationHash = destHash,
            status = VerificationRequestStatus.PENDING_DISPATCH.wireKey,
            deliveryMessage = "جاري إرسال طلب التحقق إلى Sham OTP Agent...",
            attemptsUsed = 0,
            maxAttempts = safeMaxAttempts,
            ttlSeconds = safeTtl,
            resendCooldownSeconds = DEFAULT_RESEND_COOLDOWN_SECONDS,
            resendCount = resendCount,
            createdAtMillis = now,
            expiresAtMillis = now + safeTtl * 1000L,
            consumed = false
        )
        dao.upsertVerificationRequest(initialEntity)

        val dispatchResult = transport.dispatchOtp(
            config = cfg,
            request = DispatchOtpTransportRequest(
                requestId = requestId,
                userScopeHash = userScopeKey,
                purpose = purpose,
                channel = channel,
                destination = normalizedDest,
                clientId = cfg.agentClientId,
                ttlSeconds = safeTtl,
                maxAttempts = safeMaxAttempts
            )
        )

        return dispatchResult.fold(
            onSuccess = { resp ->
                if (!resp.accepted || resp.status == VerificationRequestStatus.FAILED) {
                    val failedEntity = initialEntity.copy(
                        status = VerificationRequestStatus.FAILED.wireKey,
                        otpAgentDispatchId = resp.dispatchId,
                        deliveryMessage = resp.message.ifBlank { "رفض Sham OTP Agent طلب الإرسال." }
                    )
                    dao.upsertVerificationRequest(failedEntity)
                    Result.failure(IllegalStateException(failedEntity.deliveryMessage))
                } else {
                    val finalExpires = resp.expiresAtMillis?.takeIf { it > now } ?: initialEntity.expiresAtMillis
                    val updated = initialEntity.copy(
                        status = resp.status.wireKey,
                        otpAgentDispatchId = resp.dispatchId,
                        deliveryMessage = resp.message,
                        expiresAtMillis = finalExpires,
                        maxAttempts = resp.maxAttempts?.coerceIn(1, 10) ?: initialEntity.maxAttempts,
                        resendCooldownSeconds = resp.resendCooldownSeconds?.coerceIn(15, 300) ?: initialEntity.resendCooldownSeconds
                    )
                    dao.upsertVerificationRequest(updated)
                    markOtpAgentHealthy(updated.deliveryMessage)
                    Result.success(updated)
                }
            },
            onFailure = { err ->
                val msg = err.localizedMessage ?: "تعذر الاتصال بـ Sham OTP Agent."
                val failedEntity = initialEntity.copy(
                    status = VerificationRequestStatus.FAILED.wireKey,
                    deliveryMessage = msg
                )
                dao.upsertVerificationRequest(failedEntity)
                markOtpAgentUnreachable(msg)
                Result.failure(IllegalStateException(msg, err))
            }
        )
    }

    suspend fun resendOtp(
        previousRequestId: String,
        channel: OtpDeliveryChannel,
        countryCode: String,
        rawDestination: String,
        purpose: VerificationPurpose,
        userScopeKey: String
    ): Result<VerificationRequestEntity> {
        val prev = dao.getVerificationRequestOnce(previousRequestId)
        val now = clockMillis()
        if (prev != null) {
            if (prev.userScopeKey != userScopeKey) {
                return Result.failure(IllegalStateException("لا يمكن إعادة إرسال طلب يخص مستخدماً أو عملية أخرى."))
            }
            if (prev.consumed || prev.status == VerificationRequestStatus.VERIFIED.wireKey) {
                return Result.failure(IllegalStateException("تم التحقق من هذا الطلب مسبقاً."))
            }
            val elapsedSec = ((now - prev.createdAtMillis) / 1000L).coerceAtLeast(0L)
            val prevStatus = effectiveStatus(prev, now)
            if (prevStatus != VerificationRequestStatus.EXPIRED &&
                prevStatus != VerificationRequestStatus.FAILED &&
                elapsedSec < prev.resendCooldownSeconds
            ) {
                val waitSec = prev.resendCooldownSeconds - elapsedSec
                return Result.failure(IllegalStateException("يرجى الانتظار $waitSec ثانية قبل إعادة إرسال الرمز."))
            }
            if (!prevStatus.isTerminal) {
                dao.upsertVerificationRequest(
                    prev.copy(
                        status = VerificationRequestStatus.SUPERSEDED.wireKey,
                        deliveryMessage = "تم استبداله بطلب إعادة إرسال جديد"
                    )
                )
                transport.cancelOtpRequest(configStore.currentConfig(), prev.requestId, prev.userScopeKey)
            }
        }
        return requestOtp(
            channel = channel,
            countryCode = countryCode,
            rawDestination = rawDestination,
            purpose = purpose,
            userScopeKey = userScopeKey,
            resendCount = (prev?.resendCount ?: 0) + 1
        )
    }

    suspend fun refreshDeliveryStatus(requestId: String): Result<VerificationRequestEntity> {
        val existing = dao.getVerificationRequestOnce(requestId)
            ?: return Result.failure(IllegalStateException("طلب التحقق غير موجود."))
        val now = clockMillis()
        val currentStatus = effectiveStatus(existing, now)
        if (currentStatus.isTerminal) {
            if (currentStatus == VerificationRequestStatus.EXPIRED && existing.status != VerificationRequestStatus.EXPIRED.wireKey) {
                val expired = existing.copy(
                    status = VerificationRequestStatus.EXPIRED.wireKey,
                    deliveryMessage = "انتهت صلاحية الرمز"
                )
                dao.upsertVerificationRequest(expired)
                return Result.success(expired)
            }
            return Result.success(existing)
        }

        val resp = transport.fetchDeliveryStatus(configStore.currentConfig(), requestId)
            .getOrElse { return Result.failure(it) }
        val updated = existing.copy(
            status = resp.status.wireKey,
            otpAgentDispatchId = resp.dispatchId.ifBlank { existing.otpAgentDispatchId },
            deliveryMessage = resp.message.ifBlank { resp.status.labelAr }
        )
        dao.upsertVerificationRequest(updated)
        return Result.success(updated)
    }

    suspend fun onDeliveryPushReceived(event: OtpDeliveryPushEvent) {
        if (!configStore.currentConfig().fcmStatusSyncEnabled) return
        val existing = dao.getVerificationRequestOnce(event.requestId) ?: return
        val currentStatus = VerificationRequestStatus.fromKey(existing.status)
        if (currentStatus.isTerminal) return
        dao.upsertVerificationRequest(
            existing.copy(
                status = event.status.wireKey,
                otpAgentDispatchId = event.dispatchId.ifBlank { existing.otpAgentDispatchId },
                deliveryMessage = event.message.ifBlank { event.status.labelAr }
            )
        )
    }

    suspend fun verifyOtpCode(
        requestId: String,
        rawOtpCode: String,
        expectedUserScopeKey: String,
        expectedPurpose: VerificationPurpose,
        normalizedDestination: String
    ): Result<VerifiedAuthProof> {
        val cleanOtp = DeviceContactsHelper.convertArabicDigitsToLatin(rawOtpCode).trim()
        if (cleanOtp.length < 4 || cleanOtp.length > 12 || cleanOtp.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("أدخل رمز التحقق الصحيح المكون من 4 إلى 8 أرقام أو أحرف."))
        }

        val now = clockMillis()
        val existing = dao.getVerificationRequestOnce(requestId)
            ?: return Result.failure(IllegalStateException("لا يوجد طلب تحقق نشط بهذا المعرّف. أعد طلب الرمز."))

        if (existing.userScopeKey != expectedUserScopeKey || existing.purpose != expectedPurpose.wireKey) {
            return Result.failure(IllegalStateException("طلب التحقق هذا لا يطابق العملية أو الحساب الحالي."))
        }
        val destHash = DeviceContactsHelper.sha256Hex(normalizedDestination)
        if (existing.destinationHash != destHash) {
            return Result.failure(IllegalStateException("تغيرت الوجهة المستهدفة. اطلب رمز تحقق جديداً."))
        }
        if (existing.consumed || existing.status == VerificationRequestStatus.VERIFIED.wireKey) {
            return Result.failure(IllegalStateException("تم استخدام رمز التحقق هذا مسبقاً ولا يمكن إعادة استخدامه."))
        }
        if (existing.status == VerificationRequestStatus.CANCELLED.wireKey ||
            existing.status == VerificationRequestStatus.SUPERSEDED.wireKey
        ) {
            return Result.failure(IllegalStateException("تم إلغاء أو استبدال طلب التحقق هذا. اطلب رمزاً جديداً."))
        }
        if (now >= existing.expiresAtMillis || existing.status == VerificationRequestStatus.EXPIRED.wireKey) {
            dao.upsertVerificationRequest(
                existing.copy(
                    status = VerificationRequestStatus.EXPIRED.wireKey,
                    deliveryMessage = "انتهت صلاحية رمز التحقق"
                )
            )
            return Result.failure(IllegalStateException("انتهت صلاحية رمز التحقق. اضغط «إعادة إرسال الرمز»."))
        }
        if (existing.attemptsUsed >= existing.maxAttempts || existing.status == VerificationRequestStatus.LOCKED_OUT.wireKey) {
            dao.upsertVerificationRequest(
                existing.copy(
                    status = VerificationRequestStatus.LOCKED_OUT.wireKey,
                    deliveryMessage = "تم تجاوز الحد الأقصى لمحاولات التحقق"
                )
            )
            return Result.failure(IllegalStateException("تم تجاوز الحد الأقصى للمحاولات المسموحة. اطلب رمزاً جديداً."))
        }

        val cfg = configStore.currentConfig()
        val attemptNum = existing.attemptsUsed + 1
        dao.upsertVerificationRequest(
            existing.copy(
                status = VerificationRequestStatus.VERIFYING.wireKey,
                attemptsUsed = attemptNum,
                lastAttemptAtMillis = now
            )
        )

        val channel = OtpDeliveryChannel.fromKey(existing.channel)
        val serverResp = transport.verifyOtp(
            config = cfg,
            request = VerifyOtpTransportRequest(
                requestId = existing.requestId,
                userScopeHash = existing.userScopeKey,
                purpose = expectedPurpose,
                channel = channel,
                destinationHash = existing.destinationHash,
                otpCode = cleanOtp,
                attemptNumber = attemptNum,
                clientId = cfg.agentClientId
            )
        )

        return serverResp.fold(
            onSuccess = { resp ->
                if (resp.verified) {
                    val verifiedEntity = existing.copy(
                        status = VerificationRequestStatus.VERIFIED.wireKey,
                        attemptsUsed = attemptNum,
                        lastAttemptAtMillis = now,
                        verifiedAtMillis = now,
                        consumed = true,
                        deliveryMessage = resp.message.ifBlank { "تم التحقق من الرمز بنجاح" }
                    )
                    dao.upsertVerificationRequest(verifiedEntity)
                    markVerifyServerHealthy(verifiedEntity.deliveryMessage)
                    Result.success(
                        VerifiedAuthProof(
                            requestId = existing.requestId,
                            channel = channel,
                            destinationMasked = existing.destinationMasked,
                            normalizedDestination = normalizedDestination,
                            purpose = expectedPurpose,
                            verificationProofToken = resp.verificationProofToken,
                            firebaseCustomToken = resp.firebaseCustomToken,
                            verifiedUserId = resp.verifiedUserId
                        )
                    )
                } else {
                    val remaining = resp.remainingAttempts ?: (existing.maxAttempts - attemptNum).coerceAtLeast(0)
                    val nextStatus = when {
                        resp.status == VerificationRequestStatus.EXPIRED -> VerificationRequestStatus.EXPIRED
                        resp.status == VerificationRequestStatus.CANCELLED -> VerificationRequestStatus.CANCELLED
                        resp.status == VerificationRequestStatus.LOCKED_OUT || remaining <= 0 -> VerificationRequestStatus.LOCKED_OUT
                        else -> VerificationRequestStatus.DISPATCHED
                    }
                    dao.upsertVerificationRequest(
                        existing.copy(
                            status = nextStatus.wireKey,
                            attemptsUsed = attemptNum,
                            lastAttemptAtMillis = now,
                            deliveryMessage = resp.message
                        )
                    )
                    val suffix = if (nextStatus == VerificationRequestStatus.DISPATCHED) {
                        " (المحاولات المتبقية: $remaining)"
                    } else ""
                    Result.failure(IllegalStateException("${resp.message}$suffix"))
                }
            },
            onFailure = { err ->
                // Restore non-locked status on network outage so user can retry when reconnected
                dao.upsertVerificationRequest(
                    existing.copy(
                        status = existing.status,
                        attemptsUsed = (attemptNum - 1).coerceAtLeast(0),
                        deliveryMessage = err.localizedMessage ?: "تعذر الاتصال بخادم التحقق المركزي"
                    )
                )
                markVerifyServerUnreachable(err.localizedMessage ?: "انقطع الاتصال بخادم التحقق المركزي")
                Result.failure(err)
            }
        )
    }

    suspend fun cancelRequest(requestId: String) {
        val existing = dao.getVerificationRequestOnce(requestId) ?: return
        val status = VerificationRequestStatus.fromKey(existing.status)
        if (!status.isTerminal) {
            dao.upsertVerificationRequest(
                existing.copy(
                    status = VerificationRequestStatus.CANCELLED.wireKey,
                    deliveryMessage = "تم إلغاء الطلب بواسطة المستخدم"
                )
            )
            transport.cancelOtpRequest(configStore.currentConfig(), existing.requestId, existing.userScopeKey)
        }
    }

    suspend fun clearHistory() {
        dao.clearVerificationRequests()
    }

    private fun effectiveStatus(req: VerificationRequestEntity, nowMillis: Long): VerificationRequestStatus {
        val base = VerificationRequestStatus.fromKey(req.status)
        return if (!base.isTerminal && nowMillis >= req.expiresAtMillis) {
            VerificationRequestStatus.EXPIRED
        } else {
            base
        }
    }

    private fun markOtpAgentHealthy(message: String) {
        val cur = _healthSnapshot.value
        _healthSnapshot.value = cur.copy(
            verificationAgentReady = cur.verifyServerProbe.state == EndpointConnectionState.CONNECTED,
            otpAgentProbe = EndpointProbeResult(EndpointConnectionState.CONNECTED, message = message, checkedAtMillis = clockMillis()),
            lastUpdatedMillis = clockMillis()
        )
    }

    private fun markOtpAgentUnreachable(message: String) {
        val cur = _healthSnapshot.value
        _healthSnapshot.value = cur.copy(
            verificationAgentReady = false,
            otpAgentProbe = EndpointProbeResult(EndpointConnectionState.UNREACHABLE, message = message, checkedAtMillis = clockMillis()),
            lastUpdatedMillis = clockMillis()
        )
    }

    private fun markVerifyServerHealthy(message: String) {
        val cur = _healthSnapshot.value
        _healthSnapshot.value = cur.copy(
            verificationAgentReady = cur.otpAgentProbe.state == EndpointConnectionState.CONNECTED,
            verifyServerProbe = EndpointProbeResult(EndpointConnectionState.CONNECTED, message = message, checkedAtMillis = clockMillis()),
            lastUpdatedMillis = clockMillis()
        )
    }

    private fun markVerifyServerUnreachable(message: String) {
        val cur = _healthSnapshot.value
        _healthSnapshot.value = cur.copy(
            verificationAgentReady = false,
            verifyServerProbe = EndpointProbeResult(EndpointConnectionState.UNREACHABLE, message = message, checkedAtMillis = clockMillis()),
            lastUpdatedMillis = clockMillis()
        )
    }

    companion object {
        const val DEFAULT_TTL_SECONDS = 300
        const val DEFAULT_MAX_ATTEMPTS = 5
        const val DEFAULT_RESEND_COOLDOWN_SECONDS = 60
    }
}
