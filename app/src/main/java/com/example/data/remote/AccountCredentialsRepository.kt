package com.example.data.remote

import android.app.Activity
import android.content.Context
import com.example.R
import com.example.utils.DeviceContactsHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface PhoneVerificationEvent {
    data class CodeSent(
        val verificationId: String,
        val resendToken: PhoneAuthProvider.ForceResendingToken,
        val e164Phone: String
    ) : PhoneVerificationEvent
    data class AutoVerified(
        val credential: PhoneAuthCredential,
        val e164Phone: String
    ) : PhoneVerificationEvent
    data class Failed(val message: String) : PhoneVerificationEvent
}

class AccountCredentialsRepository(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val contactsRepo by lazy { ShamContactsRepository(context, db, auth) }

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("يرجى تسجيل الدخول بحسابك أولاً.")

    private fun emailHash(email: String): String =
        DeviceContactsHelper.sha256Hex(email.trim().lowercase(Locale.ROOT))

    private fun phoneHash(e164: String): String =
        DeviceContactsHelper.sha256Hex(e164.trim())

    suspend fun resendCurrentEmailVerification(): Result<String> {
        return try {
            val user = requireUser()
            val email = user.email?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("لا يوجد بريد إلكتروني مرتبط بالحساب."))
            if (user.isEmailVerified) {
                return Result.failure(IllegalStateException("البريد الإلكتروني ($email) مؤكّد بالفعل."))
            }
            user.sendEmailVerification().await()
            Result.success(email)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun syncCurrentEmailVerificationStatus(): Result<Boolean> {
        var path = "users"
        return try {
            val user = requireUser()
            user.reload().await()
            user.getIdToken(true).await()
            val refreshed = requireUser()
            val email = refreshed.email?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                ?: return Result.success(false)
            if (!refreshed.isEmailVerified) {
                return Result.success(false)
            }
            val uid = refreshed.uid
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            if (!userRef.get().await().exists()) {
                contactsRepo.ensureProfileAndDirectoryBootstrapped().getOrThrow()
            }
            userRef.update(
                mapOf(
                    "email" to email,
                    "emailVerified" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun sendPasswordResetForCurrentEmail(): Result<String> {
        return try {
            val user = requireUser()
            val email = user.email?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("لا يوجد بريد إلكتروني مرتبط بالحساب لاستعادة كلمة المرور."))
            auth.sendPasswordResetEmail(email).await()
            Result.success(email)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun requestEmailChangeWithVerification(
        rawNewEmail: String,
        currentPasswordForReauth: String? = null,
        googleIdTokenForReauth: String? = null
    ): Result<String> {
        val cleanNew = AccountValidation.validateEmail(rawNewEmail).getOrElse { return Result.failure(it) }
        return try {
            val user = requireUser()
            if (user.email.equals(cleanNew, ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("البريد الجديد مطابق لبريدك الحالي."))
            }

            val newLookupSnap = db.collection("email_lookup").document(emailHash(cleanNew)).get().await()
            val existingOwner = newLookupSnap.getString("userId")
            if (newLookupSnap.exists() && existingOwner != user.uid) {
                return Result.failure(
                    AccountCollisionException(
                        providerType = AccountProviderType.EMAIL_PASSWORD,
                        conflictingIdentifier = cleanNew,
                        message = "البريد ($cleanNew) مرتبط بالفعل بحساب آخر. لا يمكن استخدامه في حسابين أو دمجهما تلقائياً."
                    )
                )
            }

            performOptionalReauth(user, currentPasswordForReauth, googleIdTokenForReauth)

            try {
                user.verifyBeforeUpdateEmail(cleanNew).await()
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                throw RecentLoginRequiredException()
            } catch (e: com.google.firebase.auth.FirebaseAuthUserCollisionException) {
                throw AccountCollisionException(
                    providerType = AccountProviderType.EMAIL_PASSWORD,
                    conflictingIdentifier = cleanNew,
                    message = "البريد ($cleanNew) مرتبط بالفعل بحساب آخر."
                )
            }
            Result.success(cleanNew)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun finalizeEmailChangeAfterVerification(
        expectedNewEmail: String?,
        previousEmail: String?
    ): Result<String> {
        var path = "users"
        return try {
            val user = requireUser()
            user.reload().await()
            user.getIdToken(true).await()
            val refreshed = requireUser()
            val currentEmail = refreshed.email?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("لا يوجد بريد إلكتروني مرتبط بعد."))

            if (!expectedNewEmail.isNullOrBlank() && !currentEmail.equals(expectedNewEmail.trim(), ignoreCase = true)) {
                return Result.failure(
                    IllegalStateException("لم يتم اعتماد البريد الجديد ($expectedNewEmail) بعد. افتح رابط التحقق المرسل إليه أولاً.")
                )
            }
            if (!refreshed.isEmailVerified) {
                return Result.failure(
                    IllegalStateException("لم يتم تأكيد البريد ($currentEmail) بعد. افتح رسالة التحقق واضغط الرابط ثم حاول مجدداً.")
                )
            }
            if (!previousEmail.isNullOrBlank() && currentEmail.equals(previousEmail.trim(), ignoreCase = true)) {
                return Result.failure(
                    IllegalStateException("ما زال الحساب يستخدم البريد السابق. اضغط رابط التأكيد المرسل إلى البريد الجديد أولاً.")
                )
            }

            val uid = refreshed.uid
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            if (!userRef.get().await().exists()) {
                contactsRepo.ensureProfileAndDirectoryBootstrapped().getOrThrow()
            }
            val displayName = (refreshed.displayName ?: userRef.get().await().getString("displayName") ?: "مستخدم شام").take(80)
            val newHash = emailHash(currentEmail)
            val oldHash = previousEmail?.trim()?.lowercase(Locale.ROOT)
                ?.takeIf { it.isNotBlank() && it != currentEmail }
                ?.let { emailHash(it) }

            userRef.update(
                mapOf(
                    "email" to currentEmail,
                    "emailVerified" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val dirSnap = db.collection("chat_directory").document(uid).get().await()
            val searchableByEmail = dirSnap.getBoolean("searchableByEmail") ?: true
            if (oldHash != null) {
                runCatching { db.collection("email_lookup").document(oldHash).delete().await() }
            }
            if (searchableByEmail) {
                db.collection("email_lookup").document(newHash).set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(currentEmail)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun startPhoneVerification(
        activity: Activity,
        countryCode: String,
        rawLocalPhone: String,
        resendToken: PhoneAuthProvider.ForceResendingToken? = null,
        onEvent: (PhoneVerificationEvent) -> Unit
    ) {
        val e164 = DeviceContactsHelper.normalizePhoneNumber(rawLocalPhone, countryCode)
        if (e164 == null) {
            onEvent(PhoneVerificationEvent.Failed("أدخل رقم هاتف صحيحاً (8 إلى 15 رقماً مع رمز الدولة)."))
            return
        }
        try {
            val user = requireUser()
            val pHash = phoneHash(e164)
            val existingLookup = db.collection("phone_lookup").document(pHash).get().await()
            val ownerUid = existingLookup.getString("userId")
            if (existingLookup.exists() && ownerUid != user.uid) {
                onEvent(PhoneVerificationEvent.Failed("رقم الهاتف هذا مرتبط بحساب آخر ولا يمكن تكراره."))
                return
            }

            val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    onEvent(PhoneVerificationEvent.AutoVerified(credential, e164))
                }

                override fun onVerificationFailed(e: FirebaseException) {
                    onEvent(PhoneVerificationEvent.Failed(AccountValidation.mapAuthException(e)))
                }

                override fun onCodeSent(
                    verificationId: String,
                    token: PhoneAuthProvider.ForceResendingToken
                ) {
                    onEvent(PhoneVerificationEvent.CodeSent(verificationId, token, e164))
                }
            }

            val builder = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(e164)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)
            if (resendToken != null) {
                builder.setForceResendingToken(resendToken)
            }
            PhoneAuthProvider.verifyPhoneNumber(builder.build())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onEvent(PhoneVerificationEvent.Failed(AccountValidation.mapAuthException(e)))
        }
    }

    suspend fun applyPhoneCredential(
        credential: PhoneAuthCredential,
        e164Phone: String,
        countryCode: String,
        searchableByPhone: Boolean = true,
        currentPasswordForReauth: String? = null,
        googleIdTokenForReauth: String? = null
    ): Result<String> {
        var path = "users"
        return try {
            val user = requireUser()
            val uid = user.uid

            val newHash = phoneHash(e164Phone)
            val existingLookup = db.collection("phone_lookup").document(newHash).get().await()
            val existingOwner = existingLookup.getString("userId")
            if (existingLookup.exists() && existingOwner != uid) {
                return Result.failure(
                    AccountCollisionException(
                        providerType = AccountProviderType.PHONE,
                        conflictingIdentifier = e164Phone,
                        message = "رقم الهاتف ($e164Phone) مرتبط بالفعل بحساب آخر ولا يمكن تكراره أو دمجه تلقائياً."
                    )
                )
            }

            performOptionalReauth(user, currentPasswordForReauth, googleIdTokenForReauth)

            val hasPhoneLinked = user.providerData.any { it.providerId == PhoneAuthProvider.PROVIDER_ID }
            try {
                if (hasPhoneLinked) {
                    user.updatePhoneNumber(credential).await()
                } else {
                    user.linkWithCredential(credential).await()
                }
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                throw RecentLoginRequiredException()
            } catch (e: FirebaseAuthUserCollisionException) {
                throw AccountCollisionException(
                    providerType = AccountProviderType.PHONE,
                    conflictingIdentifier = e164Phone,
                    message = "رقم الهاتف ($e164Phone) مرتبط بالفعل بحساب آخر. لا يمكن دمجه تلقائياً."
                )
            }

            val updatedUser = requireUser()
            updatedUser.reload().await()
            updatedUser.getIdToken(true).await()
            val verifiedNumber = updatedUser.phoneNumber?.takeIf { it.isNotBlank() } ?: e164Phone

            val userRef = db.collection("users").document(uid)
            path = userRef.path
            if (!userRef.get().await().exists()) {
                contactsRepo.ensureProfileAndDirectoryBootstrapped().getOrThrow()
            }
            val userSnap = userRef.get().await()
            val oldPhone = userSnap.getString("phoneNumber")?.takeIf { it.isNotBlank() }
            if (oldPhone != null && oldPhone != verifiedNumber) {
                runCatching { db.collection("phone_lookup").document(phoneHash(oldPhone)).delete().await() }
            }

            val displayName = (userSnap.getString("displayName") ?: updatedUser.displayName ?: "مستخدم شام").take(80)
            userRef.update(
                mapOf(
                    "phoneCountryCode" to countryCode.trim().take(10),
                    "phoneNumber" to verifiedNumber,
                    "phoneVerified" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val dirRef = db.collection("chat_directory").document(uid)
            if (dirRef.get().await().exists()) {
                dirRef.update(
                    mapOf(
                        "searchableByPhone" to searchableByPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val finalHash = phoneHash(verifiedNumber)
            val phoneLookupRef = db.collection("phone_lookup").document(finalHash)
            if (searchableByPhone) {
                phoneLookupRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                runCatching { phoneLookupRef.delete().await() }
            }

            Result.success(verifiedNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> {
        if (currentPassword.isBlank()) {
            return Result.failure(IllegalArgumentException("أدخل كلمة المرور الحالية أولاً."))
        }
        val validNew = AccountValidation.validatePasswordChange(newPassword, confirmPassword, currentPassword)
            .getOrElse { return Result.failure(it) }
        return try {
            val user = requireUser()
            val email = user.email?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("لا يوجد بريد إلكتروني مرتبط لتغيير كلمة المرور."))
            val hasPassword = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
            if (!hasPassword) {
                return Result.failure(IllegalStateException("حسابك لا يستخدم كلمة مرور حالياً. اختر «ربط كلمة مرور»."))
            }
            val cred = EmailAuthProvider.getCredential(email, currentPassword)
            user.reauthenticate(cred).await()
            user.updatePassword(validNew).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun linkPasswordProvider(
        newPassword: String,
        confirmPassword: String,
        googleIdTokenForReauth: String? = null
    ): Result<Unit> {
        val validNew = AccountValidation.validatePasswordChange(newPassword, confirmPassword)
            .getOrElse { return Result.failure(it) }
        return try {
            val user = requireUser()
            val email = user.email?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("يجب ربط بريد إلكتروني موثّق بالحساب قبل تعيين كلمة مرور."))
            if (!user.isEmailVerified) {
                return Result.failure(IllegalStateException("يرجى التحقق من ملكية بريدك الإلكتروني أولاً قبل تفعيل كلمة المرور."))
            }
            if (!googleIdTokenForReauth.isNullOrBlank()) {
                user.reauthenticate(GoogleAuthProvider.getCredential(googleIdTokenForReauth, null)).await()
            }
            val emailCred = EmailAuthProvider.getCredential(email, validNew)
            try {
                user.linkWithCredential(emailCred).await()
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                throw RecentLoginRequiredException()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun linkGoogleProvider(googleIdToken: String): Result<Unit> {
        return try {
            val user = requireUser()
            val cred = GoogleAuthProvider.getCredential(googleIdToken, null)
            try {
                user.linkWithCredential(cred).await()
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                throw RecentLoginRequiredException()
            } catch (e: FirebaseAuthUserCollisionException) {
                throw AccountCollisionException(
                    providerType = AccountProviderType.GOOGLE,
                    conflictingIdentifier = null,
                    message = "حساب Google هذا مرتبط بالفعل بحساب آخر في Sham AI. لا يمكن ربط حساب Google واحد بأكثر من حساب."
                )
            }
            user.reload().await()
            contactsRepo.ensureProfileAndDirectoryBootstrapped()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun unlinkProvider(
        providerId: String,
        currentPasswordForReauth: String? = null,
        googleIdTokenForReauth: String? = null
    ): Result<Unit> {
        var path = "users"
        return try {
            val user = requireUser()
            val linkedInfos = AccountProviderType.entries.map { type ->
                val matched = user.providerData.firstOrNull { it.providerId == type.providerId }
                LinkedProviderInfo(type, type.providerId, matched?.email ?: matched?.phoneNumber, matched != null)
            }
            AccountValidation.canUnlinkProvider(linkedInfos, providerId)
                .getOrElse { return Result.failure(it) }

            performOptionalReauth(user, currentPasswordForReauth, googleIdTokenForReauth)

            try {
                user.unlink(providerId).await()
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                throw RecentLoginRequiredException()
            }
            user.reload().await()

            if (providerId == PhoneAuthProvider.PROVIDER_ID) {
                val uid = user.uid
                val userRef = db.collection("users").document(uid)
                path = userRef.path
                val existing = userRef.get().await()
                val oldPhone = existing.getString("phoneNumber")?.takeIf { it.isNotBlank() }
                if (oldPhone != null) {
                    runCatching { db.collection("phone_lookup").document(phoneHash(oldPhone)).delete().await() }
                }
                if (existing.exists()) {
                    userRef.update(
                        mapOf(
                            "phoneCountryCode" to FieldValue.delete(),
                            "phoneNumber" to FieldValue.delete(),
                            "phoneVerified" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                val dirRef = db.collection("chat_directory").document(uid)
                if (dirRef.get().await().exists()) {
                    dirRef.update(
                        mapOf(
                            "searchableByPhone" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    private suspend fun performOptionalReauth(
        user: FirebaseUser,
        currentPassword: String?,
        googleIdToken: String?
    ) {
        val cred: AuthCredential? = when {
            !googleIdToken.isNullOrBlank() -> GoogleAuthProvider.getCredential(googleIdToken, null)
            !currentPassword.isNullOrBlank() && !user.email.isNullOrBlank() ->
                EmailAuthProvider.getCredential(user.email!!, currentPassword)
            else -> null
        }
        if (cred != null) {
            try {
                user.reauthenticate(cred).await()
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                throw RecentLoginRequiredException()
            }
        }
    }
}
