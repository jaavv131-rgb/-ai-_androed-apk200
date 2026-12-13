package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

interface VerificationNetworkTransport {
    suspend fun probeHealth(baseUrl: String, authToken: String, serviceName: String): EndpointProbeResult
    suspend fun dispatchOtp(
        config: VerificationAgentConfig,
        request: DispatchOtpTransportRequest
    ): Result<DispatchOtpTransportResponse>
    suspend fun fetchDeliveryStatus(
        config: VerificationAgentConfig,
        requestId: String
    ): Result<DeliveryStatusTransportResponse>
    suspend fun cancelOtpRequest(
        config: VerificationAgentConfig,
        requestId: String,
        userScopeHash: String
    ): Result<Unit>
    suspend fun verifyOtp(
        config: VerificationAgentConfig,
        request: VerifyOtpTransportRequest
    ): Result<VerifyOtpTransportResponse>
}

class OkHttpVerificationTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
) : VerificationNetworkTransport {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun probeHealth(
        baseUrl: String,
        authToken: String,
        serviceName: String
    ): EndpointProbeResult = withContext(Dispatchers.IO) {
        val validUrl = VerificationSecurityUtils.validateHttpsEndpoint(baseUrl).getOrElse { err ->
            return@withContext EndpointProbeResult(
                state = EndpointConnectionState.UNCONFIGURED,
                message = err.localizedMessage ?: "رابط $serviceName غير مضبوط"
            )
        }
        val started = System.currentTimeMillis()
        val reqBuilder = Request.Builder()
            .url("$validUrl/health")
            .get()
            .header("Accept", "application/json")
            .header("X-Sham-Agent", "sham-verification-agent/1.0")
        if (authToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $authToken")
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                when {
                    resp.code in 200..299 -> EndpointProbeResult(
                        state = EndpointConnectionState.CONNECTED,
                        latencyMs = latency,
                        message = "متصل ($serviceName) • HTTP ${resp.code} (${latency}ms)"
                    )
                    resp.code == 401 || resp.code == 403 -> EndpointProbeResult(
                        state = EndpointConnectionState.AUTH_ERROR,
                        latencyMs = latency,
                        message = "رفض المصادقة مع $serviceName (HTTP ${resp.code}) — تحقق من رمز التوثيق"
                    )
                    else -> EndpointProbeResult(
                        state = EndpointConnectionState.UNREACHABLE,
                        latencyMs = latency,
                        message = "استجابة غير متوقعة من $serviceName (HTTP ${resp.code})"
                    )
                }
            }
        } catch (io: IOException) {
            EndpointProbeResult(
                state = EndpointConnectionState.UNREACHABLE,
                latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                message = "انقطع الاتصال مع $serviceName: ${io.localizedMessage ?: "تعذر الوصول للشبكة"}"
            )
        }
    }

    override suspend fun dispatchOtp(
        config: VerificationAgentConfig,
        request: DispatchOtpTransportRequest
    ): Result<DispatchOtpTransportResponse> = withContext(Dispatchers.IO) {
        val baseUrl = VerificationSecurityUtils.validateHttpsEndpoint(config.otpAgentBaseUrl)
            .getOrElse { return@withContext Result.failure(IllegalStateException("يرجى ضبط رابط Sham OTP Agent الآمن (HTTPS) من إعدادات الوكيل.")) }

        val bodyJson = JSONObject().apply {
            put("requestId", request.requestId)
            put("userScopeHash", request.userScopeHash)
            put("purpose", request.purpose.wireKey)
            put("channel", request.channel.wireKey)
            put("destination", request.destination)
            put("clientId", request.clientId)
            put("ttlSeconds", request.ttlSeconds)
            put("maxAttempts", request.maxAttempts)
            put("locale", "ar")
        }.toString()

        executeSignedPost(
            url = "$baseUrl/v1/otp/dispatch",
            jsonBody = bodyJson,
            authToken = config.otpAgentToken,
            requestId = request.requestId
        ) { code, obj ->
            when {
                code in 200..299 -> {
                    val statusRaw = obj.optString("status", "dispatched")
                    val status = VerificationRequestStatus.fromKey(statusRaw).let {
                        if (it == VerificationRequestStatus.PENDING_DISPATCH) VerificationRequestStatus.DISPATCHED else it
                    }
                    val expiresEpochSec = obj.optLong("expiresAtEpochSeconds", 0L)
                    val expiresMillis = if (expiresEpochSec > 0L) expiresEpochSec * 1000L else null
                    val maxAttempts = obj.optInt("maxAttempts", 0).takeIf { it > 0 }
                    val cooldown = obj.optInt("resendCooldownSeconds", 0).takeIf { it > 0 }
                    Result.success(
                        DispatchOtpTransportResponse(
                            accepted = obj.optBoolean("accepted", true),
                            dispatchId = obj.optString("dispatchId", request.requestId),
                            status = status,
                            message = obj.optString("message", "تم إرسال طلب الرمز إلى Sham OTP Agent."),
                            expiresAtMillis = expiresMillis,
                            maxAttempts = maxAttempts,
                            resendCooldownSeconds = cooldown
                        )
                    )
                }
                code == 401 || code == 403 -> Result.failure(
                    IllegalStateException("فشل مصادقة Sham Verification Agent أمام Sham OTP Agent (HTTP $code).")
                )
                code == 429 -> Result.failure(
                    IllegalStateException(obj.optString("message", "تم تجاوز حد طلبات الإرسال مؤقتاً. انتظر قليلاً ثم أعد المحاولة."))
                )
                else -> Result.failure(
                    IllegalStateException(obj.optString("message", "فشل إرسال الرمز عبر Sham OTP Agent (HTTP $code)."))
                )
            }
        }
    }

    override suspend fun fetchDeliveryStatus(
        config: VerificationAgentConfig,
        requestId: String
    ): Result<DeliveryStatusTransportResponse> = withContext(Dispatchers.IO) {
        val baseUrl = VerificationSecurityUtils.validateHttpsEndpoint(config.otpAgentBaseUrl)
            .getOrElse { return@withContext Result.failure(it) }

        val timestamp = (System.currentTimeMillis() / 1000L).toString()
        val reqBuilder = Request.Builder()
            .url("$baseUrl/v1/otp/status/$requestId")
            .get()
            .header("Accept", "application/json")
            .header("X-Sham-Agent", "sham-verification-agent/1.0")
            .header("X-Sham-Request-Id", requestId)
            .header("X-Sham-Timestamp", timestamp)
        if (config.otpAgentToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.otpAgentToken}")
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                if (resp.code in 200..299) {
                    val status = VerificationRequestStatus.fromKey(obj.optString("status", "dispatched"))
                    Result.success(
                        DeliveryStatusTransportResponse(
                            requestId = obj.optString("requestId", requestId),
                            dispatchId = obj.optString("dispatchId", ""),
                            status = status,
                            message = obj.optString("message", status.labelAr)
                        )
                    )
                } else {
                    Result.failure(IllegalStateException(obj.optString("message", "تعذر جلب حالة الإرسال (HTTP ${resp.code}).")))
                }
            }
        } catch (io: IOException) {
            Result.failure(IllegalStateException("تعذر الاتصال بـ Sham OTP Agent لتحديث الحالة.", io))
        }
    }

    override suspend fun cancelOtpRequest(
        config: VerificationAgentConfig,
        requestId: String,
        userScopeHash: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val baseUrl = VerificationSecurityUtils.validateHttpsEndpoint(config.otpAgentBaseUrl)
            .getOrElse { return@withContext Result.success(Unit) }

        val bodyJson = JSONObject().apply {
            put("requestId", requestId)
            put("userScopeHash", userScopeHash)
        }.toString()

        executeSignedPost(
            url = "$baseUrl/v1/otp/cancel",
            jsonBody = bodyJson,
            authToken = config.otpAgentToken,
            requestId = requestId
        ) { code, _ ->
            if (code in 200..299) Result.success(Unit)
            else Result.failure(IllegalStateException("HTTP $code"))
        }
    }

    override suspend fun verifyOtp(
        config: VerificationAgentConfig,
        request: VerifyOtpTransportRequest
    ): Result<VerifyOtpTransportResponse> = withContext(Dispatchers.IO) {
        val baseUrl = VerificationSecurityUtils.validateHttpsEndpoint(config.verifyServerBaseUrl)
            .getOrElse { return@withContext Result.failure(IllegalStateException("يرجى ضبط رابط خادم التحقق المركزي الآمن (HTTPS) من إعدادات الوكيل.")) }

        // Notice: otpCode is transmitted only over TLS JSON in-memory and never logged or saved locally.
        val bodyJson = JSONObject().apply {
            put("requestId", request.requestId)
            put("userScopeHash", request.userScopeHash)
            put("purpose", request.purpose.wireKey)
            put("channel", request.channel.wireKey)
            put("destinationHash", request.destinationHash)
            put("otpCode", request.otpCode)
            put("attemptNumber", request.attemptNumber)
            put("clientId", request.clientId)
        }.toString()

        executeSignedPost(
            url = "$baseUrl/v1/verification/verify",
            jsonBody = bodyJson,
            authToken = config.verifyServerToken,
            requestId = request.requestId
        ) { code, obj ->
            when {
                code in 200..299 || code == 400 || code == 404 || code == 410 || code == 422 || code == 429 -> {
                    val verified = obj.optBoolean("verified", false) && code in 200..299
                    val serverStatusRaw = obj.optString("status", if (verified) "verified" else "failed")
                    val mappedStatus = when {
                        verified -> VerificationRequestStatus.VERIFIED
                        serverStatusRaw.equals("expired", true) || code == 410 -> VerificationRequestStatus.EXPIRED
                        serverStatusRaw.equals("locked_out", true) ||
                            serverStatusRaw.equals("max_attempts_exceeded", true) ||
                            code == 429 -> VerificationRequestStatus.LOCKED_OUT
                        serverStatusRaw.equals("already_consumed", true) -> VerificationRequestStatus.CANCELLED
                        else -> VerificationRequestStatus.FAILED
                    }
                    val remaining = if (obj.has("remainingAttempts")) obj.optInt("remainingAttempts") else null
                    val defaultMsg = when {
                        verified -> "تم تأكيد الرمز من خادم التحقق المركزي."
                        mappedStatus == VerificationRequestStatus.EXPIRED -> "انتهت صلاحية رمز التحقق. اطلب رمزاً جديداً."
                        mappedStatus == VerificationRequestStatus.LOCKED_OUT -> "تم استنفاد عدد محاولات التحقق المسموح بها."
                        mappedStatus == VerificationRequestStatus.CANCELLED -> "تم استخدام هذا الطلب مسبقاً أو إلغاؤه."
                        else -> "رمز التحقق غير صحيح."
                    }
                    Result.success(
                        VerifyOtpTransportResponse(
                            verified = verified,
                            status = mappedStatus,
                            message = obj.optString("message", defaultMsg).ifBlank { defaultMsg },
                            remainingAttempts = remaining,
                            verificationProofToken = obj.optString("verificationProofToken", "").takeIf { it.isNotBlank() },
                            firebaseCustomToken = obj.optString("firebaseCustomToken", "").takeIf { it.isNotBlank() },
                            verifiedUserId = obj.optString("verifiedUserId", "").takeIf { it.isNotBlank() }
                        )
                    )
                }
                code == 401 || code == 403 -> Result.failure(
                    IllegalStateException("فشل مصادقة الاتصال مع خادم التحقق المركزي (HTTP $code).")
                )
                else -> Result.failure(
                    IllegalStateException(obj.optString("message", "خطأ مؤقت في خادم التحقق المركزي (HTTP $code)."))
                )
            }
        }
    }

    private fun <T> executeSignedPost(
        url: String,
        jsonBody: String,
        authToken: String,
        requestId: String,
        mapper: (Int, JSONObject) -> Result<T>
    ): Result<T> {
        val timestamp = (System.currentTimeMillis() / 1000L).toString()
        val builder = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .header("X-Sham-Agent", "sham-verification-agent/1.0")
            .header("X-Sham-Request-Id", requestId)
            .header("X-Sham-Timestamp", timestamp)

        if (authToken.isNotBlank()) {
            builder.header("Authorization", "Bearer $authToken")
            builder.header("X-Sham-Signature", hmacSha256Hex(authToken, "$timestamp.$requestId.$jsonBody"))
        }

        return try {
            client.newCall(builder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                mapper(resp.code, obj)
            }
        } catch (io: IOException) {
            Result.failure(
                IllegalStateException("انقطع الاتصال الشبكي بالخادم. تحقق من الإنترنت وأعد المحاولة.", io)
            )
        }
    }

    private fun hmacSha256Hex(secret: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
