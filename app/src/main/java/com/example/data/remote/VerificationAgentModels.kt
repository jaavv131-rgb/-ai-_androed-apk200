package com.example.data.remote

import com.example.utils.DeviceContactsHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.net.InetAddress
import java.net.URI
import java.util.Locale

enum class OtpDeliveryChannel(val wireKey: String, val labelAr: String) {
    SMS("sms", "رسالة SMS"),
    WHATSAPP("whatsapp", "واتساب"),
    EMAIL("email", "البريد الإلكتروني");

    companion object {
        fun fromKey(raw: String?): OtpDeliveryChannel =
            entries.firstOrNull { it.wireKey.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: SMS
    }
}

enum class VerificationPurpose(val wireKey: String, val labelAr: String) {
    SIGN_UP("sign_up", "إنشاء حساب جديد"),
    SIGN_IN("sign_in", "تسجيل الدخول"),
    LINK_PHONE("link_phone", "ربط رقم الهاتف"),
    LINK_EMAIL("link_email", "ربط البريد الإلكتروني");

    companion object {
        fun fromKey(raw: String?): VerificationPurpose =
            entries.firstOrNull { it.wireKey.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: SIGN_IN
    }
}

enum class VerificationRequestStatus(val wireKey: String, val labelAr: String) {
    PENDING_DISPATCH("pending_dispatch", "جاري طلب الإرسال"),
    DISPATCHED("dispatched", "تم الإرسال عبر الوكيل"),
    DELIVERED("delivered", "تم التسليم للمستخدم"),
    VERIFYING("verifying", "جاري التحقق من الرمز"),
    VERIFIED("verified", "تم التحقق بنجاح"),
    FAILED("failed", "فشل الإرسال أو التحقق"),
    EXPIRED("expired", "منتهي الصلاحية"),
    CANCELLED("cancelled", "ملغى"),
    LOCKED_OUT("locked_out", "تجاوز حد المحاولات"),
    SUPERSEDED("superseded", "تم استبداله بطلب أحدث");

    val isTerminal: Boolean
        get() = this == VERIFIED || this == EXPIRED || this == CANCELLED || this == LOCKED_OUT || this == SUPERSEDED

    companion object {
        fun fromKey(raw: String?): VerificationRequestStatus =
            entries.firstOrNull { it.wireKey.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: PENDING_DISPATCH
    }
}

enum class EndpointConnectionState(val labelAr: String) {
    UNCONFIGURED("غير مضبوط"),
    CONNECTED("متصل وآمن"),
    AUTH_ERROR("خطأ مصادقة"),
    UNREACHABLE("تعذر الاتصال")
}

data class EndpointProbeResult(
    val state: EndpointConnectionState,
    val latencyMs: Long = 0L,
    val message: String = "",
    val checkedAtMillis: Long = System.currentTimeMillis()
)

data class VerificationAgentHealthSnapshot(
    val verificationAgentReady: Boolean = false,
    val verificationAgentNote: String = "يرجى ضبط روابط الاتصال والمصادقة",
    val otpAgentProbe: EndpointProbeResult = EndpointProbeResult(
        state = EndpointConnectionState.UNCONFIGURED,
        message = "لم يُضبط رابط Sham OTP Agent"
    ),
    val verifyServerProbe: EndpointProbeResult = EndpointProbeResult(
        state = EndpointConnectionState.UNCONFIGURED,
        message = "لم يُضبط رابط خادم التحقق المركزي"
    ),
    val lastUpdatedMillis: Long = System.currentTimeMillis()
)

data class VerificationMetrics(
    val totalRequests: Int = 0,
    val succeededCount: Int = 0,
    val failedCount: Int = 0,
    val expiredOrCancelledCount: Int = 0,
    val activeCount: Int = 0
) {
    val successRatePercent: Int
        get() {
            val completed = succeededCount + failedCount
            return if (completed == 0) 0 else ((succeededCount * 100.0) / completed).toInt().coerceIn(0, 100)
        }
}

data class VerificationAgentConfig(
    val otpAgentBaseUrl: String = "",
    val verifyServerBaseUrl: String = "",
    val otpAgentToken: String = "",
    val verifyServerToken: String = "",
    val agentClientId: String = "sham-ai-android",
    val fcmStatusSyncEnabled: Boolean = true,
    val otpAgentHasStoredToken: Boolean = false,
    val verifyServerHasStoredToken: Boolean = false
) {
    val hasValidUrls: Boolean
        get() = VerificationSecurityUtils.validateHttpsEndpoint(otpAgentBaseUrl).isSuccess &&
            VerificationSecurityUtils.validateHttpsEndpoint(verifyServerBaseUrl).isSuccess
}

data class DispatchOtpTransportRequest(
    val requestId: String,
    val userScopeHash: String,
    val purpose: VerificationPurpose,
    val channel: OtpDeliveryChannel,
    val destination: String,
    val clientId: String,
    val ttlSeconds: Int,
    val maxAttempts: Int
)

data class DispatchOtpTransportResponse(
    val accepted: Boolean,
    val dispatchId: String,
    val status: VerificationRequestStatus,
    val message: String,
    val expiresAtMillis: Long? = null,
    val maxAttempts: Int? = null,
    val resendCooldownSeconds: Int? = null
)

data class DeliveryStatusTransportResponse(
    val requestId: String,
    val dispatchId: String,
    val status: VerificationRequestStatus,
    val message: String
)

data class VerifyOtpTransportRequest(
    val requestId: String,
    val userScopeHash: String,
    val purpose: VerificationPurpose,
    val channel: OtpDeliveryChannel,
    val destinationHash: String,
    val otpCode: String,
    val attemptNumber: Int,
    val clientId: String
)

data class VerifyOtpTransportResponse(
    val verified: Boolean,
    val status: VerificationRequestStatus,
    val message: String,
    val remainingAttempts: Int? = null,
    val verificationProofToken: String? = null,
    val firebaseCustomToken: String? = null,
    val verifiedUserId: String? = null
)

data class VerifiedAuthProof(
    val requestId: String,
    val channel: OtpDeliveryChannel,
    val destinationMasked: String,
    val normalizedDestination: String,
    val purpose: VerificationPurpose,
    val verificationProofToken: String?,
    val firebaseCustomToken: String?,
    val verifiedUserId: String?
)

data class OtpDeliveryPushEvent(
    val requestId: String,
    val dispatchId: String,
    val status: VerificationRequestStatus,
    val message: String,
    val receivedAtMillis: Long = System.currentTimeMillis()
)

object VerificationDeliveryEventsBus {
    private val _events = MutableSharedFlow<OtpDeliveryPushEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<OtpDeliveryPushEvent> = _events.asSharedFlow()

    fun publish(event: OtpDeliveryPushEvent) {
        _events.tryEmit(event)
    }
}

object VerificationSecurityUtils {
    private val BLOCKED_HOST_LITERALS = setOf(
        "localhost", "127.0.0.1", "0.0.0.0", "::1", "169.254.169.254", "metadata.google.internal"
    )

    fun validateHttpsEndpoint(rawUrl: String): Result<String> {
        val clean = rawUrl.trim().trimEnd('/')
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال رابط الخادم (HTTPS)."))
        }
        val uri = runCatching { URI(clean) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("صيغة الرابط غير صالحة."))
        if (!"https".equals(uri.scheme, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("يجب استخدام اتصال مشفر HTTPS فقط لأمان رموز التحقق."))
        }
        val host = uri.host?.trim()?.lowercase(Locale.ROOT)
            ?: return Result.failure(IllegalArgumentException("الرابط لا يحتوي على اسم نطاق صالح."))
        if (host in BLOCKED_HOST_LITERALS || isBlockedPrivateIpLiteral(host)) {
            return Result.failure(IllegalArgumentException("العناوين المحلية أو عناوين الشبكة الداخلية غير مسموحة."))
        }
        if (uri.userInfo != null) {
            return Result.failure(IllegalArgumentException("يُمنع تمرير بيانات الاعتماد داخل الرابط."))
        }
        return Result.success(clean)
    }

    private fun isBlockedPrivateIpLiteral(host: String): Boolean {
        val isIpLiteral = host.all { it.isDigit() || it == '.' } || host.contains(':')
        if (!isIpLiteral) return false
        return runCatching {
            val addr = InetAddress.getByName(host)
            addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress
        }.getOrDefault(true)
    }

    fun validateAndNormalizeDestination(
        channel: OtpDeliveryChannel,
        countryCode: String,
        rawDestination: String
    ): Result<String> {
        return when (channel) {
            OtpDeliveryChannel.SMS, OtpDeliveryChannel.WHATSAPP -> {
                val e164 = DeviceContactsHelper.normalizePhoneNumber(rawDestination, countryCode)
                if (e164 == null) {
                    Result.failure(IllegalArgumentException("أدخل رقم هاتف صحيحاً (8 إلى 15 رقماً مع رمز الدولة)."))
                } else {
                    Result.success(e164)
                }
            }
            OtpDeliveryChannel.EMAIL -> AccountValidation.validateEmail(rawDestination)
        }
    }

    fun maskDestination(channel: OtpDeliveryChannel, normalizedDestination: String): String {
        return when (channel) {
            OtpDeliveryChannel.EMAIL -> {
                val atIdx = normalizedDestination.indexOf('@')
                if (atIdx <= 1) "***"
                else "${normalizedDestination.take(2)}•••${normalizedDestination.substring(atIdx)}"
            }
            OtpDeliveryChannel.SMS, OtpDeliveryChannel.WHATSAPP -> {
                if (normalizedDestination.length <= 6) "••••"
                else "${normalizedDestination.take(4)}••••${normalizedDestination.takeLast(3)}"
            }
        }
    }

    fun computeUserScopeKey(
        uid: String?,
        sessionKey: String,
        purpose: VerificationPurpose,
        destinationHash: String
    ): String {
        val actor = uid?.takeIf { it.isNotBlank() } ?: "guest_${sessionKey.take(24)}"
        return DeviceContactsHelper.sha256Hex("$actor|${purpose.wireKey}|$destinationHash")
    }
}
