package com.example.data.remote

import android.content.Context
import android.util.Base64
import com.example.BuildConfig
import com.example.security.KeystoreCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets

class VerificationAgentConfigStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configFlow = MutableStateFlow(loadConfig())
    val configFlow: StateFlow<VerificationAgentConfig> = _configFlow.asStateFlow()

    fun currentConfig(): VerificationAgentConfig = _configFlow.value

    fun saveConfig(
        otpAgentBaseUrl: String,
        verifyServerBaseUrl: String,
        otpAgentTokenInput: String?,
        verifyServerTokenInput: String?,
        agentClientId: String,
        fcmStatusSyncEnabled: Boolean
    ): Result<VerificationAgentConfig> {
        val cleanOtpUrl = if (otpAgentBaseUrl.isBlank()) "" else {
            VerificationSecurityUtils.validateHttpsEndpoint(otpAgentBaseUrl).getOrElse { return Result.failure(it) }
        }
        val cleanVerifyUrl = if (verifyServerBaseUrl.isBlank()) "" else {
            VerificationSecurityUtils.validateHttpsEndpoint(verifyServerBaseUrl).getOrElse { return Result.failure(it) }
        }
        val cleanClientId = agentClientId.trim().ifBlank { "sham-ai-android" }.take(64)

        val editor = prefs.edit()
            .putString(KEY_OTP_AGENT_URL, cleanOtpUrl)
            .putString(KEY_VERIFY_SERVER_URL, cleanVerifyUrl)
            .putString(KEY_CLIENT_ID, cleanClientId)
            .putBoolean(KEY_FCM_SYNC, fcmStatusSyncEnabled)

        if (!otpAgentTokenInput.isNullOrBlank()) {
            editor.putString(KEY_OTP_AGENT_TOKEN_ENC, protectToken(otpAgentTokenInput.trim()))
        }
        if (!verifyServerTokenInput.isNullOrBlank()) {
            editor.putString(KEY_VERIFY_SERVER_TOKEN_ENC, protectToken(verifyServerTokenInput.trim()))
        }
        editor.apply()

        val updated = loadConfig()
        _configFlow.value = updated
        return Result.success(updated)
    }

    fun clearStoredTokens() {
        prefs.edit()
            .remove(KEY_OTP_AGENT_TOKEN_ENC)
            .remove(KEY_VERIFY_SERVER_TOKEN_ENC)
            .apply()
        _configFlow.value = loadConfig()
    }

    private fun loadConfig(): VerificationAgentConfig {
        val savedOtpUrl = prefs.getString(KEY_OTP_AGENT_URL, "").orEmpty().trim()
        val savedVerifyUrl = prefs.getString(KEY_VERIFY_SERVER_URL, "").orEmpty().trim()
        val envOtpUrl = readEnvDefault { BuildConfig.SHAM_OTP_AGENT_BASE_URL }
        val envVerifyUrl = readEnvDefault { BuildConfig.SHAM_VERIFY_SERVER_BASE_URL }

        val storedOtpTokenEnc = prefs.getString(KEY_OTP_AGENT_TOKEN_ENC, "").orEmpty()
        val storedVerifyTokenEnc = prefs.getString(KEY_VERIFY_SERVER_TOKEN_ENC, "").orEmpty()
        val envOtpToken = readEnvDefault { BuildConfig.SHAM_OTP_AGENT_AUTH_TOKEN }
        val envVerifyToken = readEnvDefault { BuildConfig.SHAM_VERIFY_SERVER_AUTH_TOKEN }

        val otpToken = unprotectToken(storedOtpTokenEnc).ifBlank { envOtpToken }
        val verifyToken = unprotectToken(storedVerifyTokenEnc).ifBlank { envVerifyToken }

        return VerificationAgentConfig(
            otpAgentBaseUrl = savedOtpUrl.ifBlank { envOtpUrl },
            verifyServerBaseUrl = savedVerifyUrl.ifBlank { envVerifyUrl },
            otpAgentToken = otpToken,
            verifyServerToken = verifyToken,
            agentClientId = prefs.getString(KEY_CLIENT_ID, "sham-ai-android").orEmpty().ifBlank { "sham-ai-android" },
            fcmStatusSyncEnabled = prefs.getBoolean(KEY_FCM_SYNC, true),
            otpAgentHasStoredToken = storedOtpTokenEnc.isNotBlank() || envOtpToken.isNotBlank(),
            verifyServerHasStoredToken = storedVerifyTokenEnc.isNotBlank() || envVerifyToken.isNotBlank()
        )
    }

    private inline fun readEnvDefault(provider: () -> String): String {
        val raw = runCatching(provider).getOrDefault("").trim()
        return if (raw.startsWith("YOUR_", ignoreCase = true)) "" else raw
    }

    private fun protectToken(raw: String): String {
        return runCatching {
            "$PREFIX_KS${KeystoreCrypto.encrypt(raw)}"
        }.getOrElse {
            val b64 = Base64.encodeToString(raw.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            "$PREFIX_RAW$b64"
        }
    }

    private fun unprotectToken(stored: String): String {
        if (stored.isBlank()) return ""
        return when {
            stored.startsWith(PREFIX_KS) -> {
                runCatching { KeystoreCrypto.decrypt(stored.removePrefix(PREFIX_KS)) }.getOrDefault("")
            }
            stored.startsWith(PREFIX_RAW) -> {
                runCatching {
                    val bytes = Base64.decode(stored.removePrefix(PREFIX_RAW), Base64.NO_WRAP)
                    String(bytes, StandardCharsets.UTF_8)
                }.getOrDefault("")
            }
            else -> ""
        }
    }

    companion object {
        private const val PREFS_NAME = "sham_verification_agent_vault"
        private const val KEY_OTP_AGENT_URL = "otp_agent_base_url"
        private const val KEY_VERIFY_SERVER_URL = "verify_server_base_url"
        private const val KEY_OTP_AGENT_TOKEN_ENC = "otp_agent_token_enc"
        private const val KEY_VERIFY_SERVER_TOKEN_ENC = "verify_server_token_enc"
        private const val KEY_CLIENT_ID = "agent_client_id"
        private const val KEY_FCM_SYNC = "fcm_status_sync_enabled"
        private const val PREFIX_KS = "ks:"
        private const val PREFIX_RAW = "b64:"
    }
}
