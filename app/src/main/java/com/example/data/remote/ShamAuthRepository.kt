package com.example.data.remote

import android.app.Activity
import android.content.Context
import com.example.R
import com.example.utils.DeviceContactsHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

enum class AuthEntryMode {
    SIGN_IN,
    SIGN_UP
}

sealed interface AuthEntryOutcome {
    data class SignedIn(
        val uid: String,
        val isNewUser: Boolean,
        val providerType: AccountProviderType,
        val emailVerificationSent: Boolean = false,
        val email: String? = null
    ) : AuthEntryOutcome

    data class ExistingAccountPrompt(
        val uid: String?,
        val providerType: AccountProviderType,
        val identifier: String?,
        val message: String,
        val requiresCredentialSignIn: Boolean
    ) : AuthEntryOutcome
}

class ShamAuthRepository(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val contactsRepo by lazy { ShamContactsRepository(context, db, auth) }

    suspend fun signUpWithEmail(
        rawEmail: String,
        password: String,
        confirmPassword: String,
        rawDisplayName: String = ""
    ): Result<AuthEntryOutcome> {
        val cleanEmail = AccountValidation.validateEmail(rawEmail).getOrElse { return Result.failure(it) }
        val validPassword = AccountValidation.validatePasswordChange(password, confirmPassword)
            .getOrElse { return Result.failure(it) }
        val optionalName = rawDisplayName.trim().takeIf { it.isNotBlank() }?.let { raw ->
            AccountValidation.validateDisplayName(raw).getOrElse { return Result.failure(it) }
        }

        return try {
            val result = auth.createUserWithEmailAndPassword(cleanEmail, validPassword).await()
            val user = result.user ?: throw IllegalStateException("تعذر إنشاء الحساب.")
            if (!optionalName.isNullOrBlank()) {
                runCatching {
                    user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(optionalName).build()).await()
                }
            }
            val verificationSent = runCatching {
                user.sendEmailVerification().await()
                true
            }.getOrDefault(false)

            contactsRepo.ensureProfileAndDirectoryBootstrapped(
                displayNameOverride = optionalName
            ).getOrThrow()

            Result.success(
                AuthEntryOutcome.SignedIn(
                    uid = user.uid,
                    isNewUser = true,
                    providerType = AccountProviderType.EMAIL_PASSWORD,
                    emailVerificationSent = verificationSent,
                    email = cleanEmail
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            Result.success(
                AuthEntryOutcome.ExistingAccountPrompt(
                    uid = null,
                    providerType = AccountProviderType.EMAIL_PASSWORD,
                    identifier = cleanEmail,
                    message = "البريد الإلكتروني ($cleanEmail) مسجّل بالفعل في حساب موجود. لا يمكن إنشاء حساب مكرر أو دمجه تلقائياً.",
                    requiresCredentialSignIn = true
                )
            )
        } catch (e: FirebaseAuthException) {
            if (e.errorCode == "ERROR_EMAIL_ALREADY_IN_USE") {
                Result.success(
                    AuthEntryOutcome.ExistingAccountPrompt(
                        uid = null,
                        providerType = AccountProviderType.EMAIL_PASSWORD,
                        identifier = cleanEmail,
                        message = "البريد الإلكتروني ($cleanEmail) مسجّل بالفعل في حساب موجود. يمكنك تسجيل الدخول إليه بدلاً من ذلك.",
                        requiresCredentialSignIn = true
                    )
                )
            } else {
                Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun signInWithEmail(
        rawEmail: String,
        password: String
    ): Result<AuthEntryOutcome.SignedIn> {
        val cleanEmail = AccountValidation.validateEmail(rawEmail).getOrElse { return Result.failure(it) }
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("أدخل كلمة المرور للمتابعة."))
        }
        return try {
            val result = auth.signInWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user ?: throw IllegalStateException("تعذر تسجيل الدخول.")
            runCatching { user.reload().await() }
            contactsRepo.ensureProfileAndDirectoryBootstrapped().getOrThrow()
            Result.success(
                AuthEntryOutcome.SignedIn(
                    uid = user.uid,
                    isNewUser = false,
                    providerType = AccountProviderType.EMAIL_PASSWORD,
                    emailVerificationSent = false,
                    email = user.email ?: cleanEmail
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun sendPasswordReset(rawEmail: String): Result<String> {
        val cleanEmail = AccountValidation.validateEmail(rawEmail).getOrElse { return Result.failure(it) }
        return try {
            auth.sendPasswordResetEmail(cleanEmail).await()
            Result.success(cleanEmail)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    fun startPhoneAuthVerification(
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
        } catch (e: Exception) {
            onEvent(PhoneVerificationEvent.Failed(AccountValidation.mapAuthException(e)))
        }
    }

    suspend fun completePhoneAuth(
        credential: PhoneAuthCredential,
        mode: AuthEntryMode,
        rawDisplayName: String = ""
    ): Result<AuthEntryOutcome> {
        return try {
            val optionalName = if (mode == AuthEntryMode.SIGN_UP && rawDisplayName.isNotBlank()) {
                AccountValidation.validateDisplayName(rawDisplayName).getOrElse { return Result.failure(it) }
            } else {
                null
            }
            val result = auth.signInWithCredential(credential).await()
            val user = result.user ?: throw IllegalStateException("تعذر التحقق من رقم الهاتف.")
            val isNewUser = result.additionalUserInfo?.isNewUser ?: false
            val existingProfile = runCatching { db.collection("users").document(user.uid).get().await() }.getOrNull()
            val alreadyExists = !isNewUser || (existingProfile?.exists() == true)

            if (mode == AuthEntryMode.SIGN_UP && alreadyExists) {
                return Result.success(
                    AuthEntryOutcome.ExistingAccountPrompt(
                        uid = user.uid,
                        providerType = AccountProviderType.PHONE,
                        identifier = user.phoneNumber,
                        message = "رقم الهاتف (${user.phoneNumber ?: ""}) مرتبط بالفعل بحساب موجود في Sham AI. هل تريد الدخول إلى حسابك الموجود مع الحفاظ على بياناته؟",
                        requiresCredentialSignIn = false
                    )
                )
            }

            if (isNewUser && !optionalName.isNullOrBlank()) {
                runCatching {
                    user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(optionalName).build()).await()
                }
            }
            contactsRepo.ensureProfileAndDirectoryBootstrapped(
                displayNameOverride = if (isNewUser) optionalName else null
            ).getOrThrow()

            Result.success(
                AuthEntryOutcome.SignedIn(
                    uid = user.uid,
                    isNewUser = isNewUser,
                    providerType = AccountProviderType.PHONE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun completeGoogleAuth(
        googleIdToken: String,
        mode: AuthEntryMode
    ): Result<AuthEntryOutcome> {
        return try {
            val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(googleIdToken, null)).await()
            val user = result.user ?: throw IllegalStateException("تعذر تسجيل الدخول عبر Google.")
            val isNewUser = result.additionalUserInfo?.isNewUser ?: false
            val existingProfile = runCatching { db.collection("users").document(user.uid).get().await() }.getOrNull()
            val alreadyExists = !isNewUser || (existingProfile?.exists() == true)

            if (mode == AuthEntryMode.SIGN_UP && alreadyExists) {
                return Result.success(
                    AuthEntryOutcome.ExistingAccountPrompt(
                        uid = user.uid,
                        providerType = AccountProviderType.GOOGLE,
                        identifier = user.email,
                        message = "حساب Google (${user.email ?: ""}) مسجّل بالفعل في Sham AI. هل تريد تسجيل الدخول إلى حسابك الموجود دون إنشاء حساب مكرر؟",
                        requiresCredentialSignIn = false
                    )
                )
            }

            contactsRepo.ensureProfileAndDirectoryBootstrapped().getOrThrow()
            Result.success(
                AuthEntryOutcome.SignedIn(
                    uid = user.uid,
                    isNewUser = isNewUser,
                    providerType = AccountProviderType.GOOGLE,
                    email = user.email
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            Result.success(
                AuthEntryOutcome.ExistingAccountPrompt(
                    uid = null,
                    providerType = AccountProviderType.GOOGLE,
                    identifier = null,
                    message = "البريد المرتبط بحساب Google هذا مسجّل بالفعل بوسيلة أخرى. سجّل الدخول بالوسيلة الأصلية ثم اربط Google من «وسائل تسجيل الدخول» حتى لا تُفقد بياناتك.",
                    requiresCredentialSignIn = true
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun completeAgentVerifiedSignIn(
        proof: VerifiedAuthProof,
        mode: AuthEntryMode,
        rawDisplayName: String = ""
    ): Result<AuthEntryOutcome> {
        val customToken = proof.firebaseCustomToken?.takeIf { it.isNotBlank() }
            ?: return Result.failure(
                IllegalStateException(
                    "أكّد خادم التحقق الرمز، لكنه لم يصدر رمز مصادقة Firebase Custom Token لإكمال الجلسة."
                )
            )
        return try {
            val optionalName = if (mode == AuthEntryMode.SIGN_UP && rawDisplayName.isNotBlank()) {
                AccountValidation.validateDisplayName(rawDisplayName).getOrElse { return Result.failure(it) }
            } else {
                null
            }
            val result = auth.signInWithCustomToken(customToken).await()
            val user = result.user ?: throw IllegalStateException("تعذر إتمام تسجيل الدخول بعد التحقق.")
            val isNewUser = result.additionalUserInfo?.isNewUser ?: false
            val existingProfile = runCatching { db.collection("users").document(user.uid).get().await() }.getOrNull()
            val alreadyExists = !isNewUser || (existingProfile?.exists() == true)

            val mappedProvider = when (proof.channel) {
                OtpDeliveryChannel.SMS, OtpDeliveryChannel.WHATSAPP -> AccountProviderType.PHONE
                OtpDeliveryChannel.EMAIL -> AccountProviderType.EMAIL_PASSWORD
            }

            if (mode == AuthEntryMode.SIGN_UP && alreadyExists) {
                return Result.success(
                    AuthEntryOutcome.ExistingAccountPrompt(
                        uid = user.uid,
                        providerType = mappedProvider,
                        identifier = proof.destinationMasked,
                        message = "بيانات (${proof.destinationMasked}) مرتبطة بالفعل بحساب موجود في Sham AI. هل تريد الدخول إلى حسابك الموجود مع الحفاظ على بياناته؟",
                        requiresCredentialSignIn = false
                    )
                )
            }

            if (isNewUser && !optionalName.isNullOrBlank()) {
                runCatching {
                    user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(optionalName).build()).await()
                }
            }
            contactsRepo.ensureProfileAndDirectoryBootstrapped(
                displayNameOverride = if (isNewUser) optionalName else null
            ).getOrThrow()

            Result.success(
                AuthEntryOutcome.SignedIn(
                    uid = user.uid,
                    isNewUser = isNewUser,
                    providerType = mappedProvider,
                    email = if (proof.channel == OtpDeliveryChannel.EMAIL) proof.normalizedDestination else null
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun confirmEnterExistingAccount(): Result<Unit> {
        return contactsRepo.ensureProfileAndDirectoryBootstrapped()
    }

    fun cancelUnconfirmedExistingAccountSession() {
        auth.signOut()
    }
}
