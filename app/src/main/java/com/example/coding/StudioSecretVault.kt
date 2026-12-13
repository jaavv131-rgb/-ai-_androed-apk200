package com.example.coding

import com.example.security.KeystoreCrypto

interface StudioCipher {
    fun encrypt(plainText: String): String
    fun decrypt(payload: String): String
}

object AndroidKeystoreStudioCipher : StudioCipher {
    override fun encrypt(plainText: String): String = KeystoreCrypto.encrypt(plainText)
    override fun decrypt(payload: String): String = KeystoreCrypto.decrypt(payload)
}

/**
 * Wraps AndroidKeyStore AES-GCM encryption for API keys, build tokens, and signing credentials.
 * Never logs or exports decrypted secrets. Production never downgrades to plaintext storage.
 */
class StudioSecretVault(
    private val cipher: StudioCipher = AndroidKeystoreStudioCipher
) {
    fun encryptSecret(rawSecret: String): Result<String> = runCatching {
        val trimmed = rawSecret.trim()
        require(trimmed.isNotEmpty()) { "القيمة السرية فارغة." }
        cipher.encrypt(trimmed)
    }

    fun decryptSecret(encryptedPayload: String): Result<String> = runCatching {
        if (encryptedPayload.isBlank()) return@runCatching ""
        cipher.decrypt(encryptedPayload)
    }

    fun maskSecret(rawSecret: String): String {
        val clean = rawSecret.trim()
        if (clean.isEmpty()) return "غير مضبوط"
        if (clean.length <= 8) return "••••"
        return "${clean.take(4)}••••${clean.takeLast(4)}"
    }
}
