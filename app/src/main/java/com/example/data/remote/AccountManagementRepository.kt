package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.net.Uri
import com.example.R
import com.example.data.local.SettingsDataStore
import com.example.utils.DeviceContactsHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class AccountManagementRepository(
    private val context: Context,
    private val settingsStore: SettingsDataStore,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val contactsRepo by lazy { ShamContactsRepository(context, db, auth) }
    private val chatRepo by lazy { ShamChatRepository(context, db, auth) }
    private val credentialsRepo by lazy { AccountCredentialsRepository(context, db, auth) }

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("يرجى تسجيل الدخول بحسابك أولاً.")

    private fun usernameHash(usernameLower: String): String =
        DeviceContactsHelper.sha256Hex(usernameLower.trim().lowercase(Locale.ROOT))

    fun observeAccountSnapshot(pendingNewEmailFlow: Flow<String?>): Flow<AccountSnapshot?> = flow {
        val user = auth.currentUser
        if (user == null) {
            emit(null)
            return@flow
        }
        val uid = user.uid
        val userFlow = db.collection("users").document(uid).snapshots()
            .map { snap -> snap.toObject(UserProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, "users/$uid")
                emit(null)
            }
        val dirFlow = db.collection("chat_directory").document(uid).snapshots()
            .map { snap -> snap.toObject(ChatDirectoryProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, "chat_directory/$uid")
                emit(null)
            }
        emitAll(
            combine(userFlow, dirFlow, pendingNewEmailFlow) { profile, dir, pendingEmail ->
                val activeUser = auth.currentUser ?: return@combine null
                buildSnapshot(activeUser, profile, dir, pendingEmail)
            }
        )
    }

    private fun buildSnapshot(
        user: FirebaseUser,
        profile: UserProfileDto?,
        dir: ChatDirectoryProfileDto?,
        pendingNewEmail: String?
    ): AccountSnapshot {
        val providerInfos = AccountProviderType.entries.map { type ->
            val matched = user.providerData.firstOrNull { it.providerId == type.providerId }
            val idText = when (type) {
                AccountProviderType.GOOGLE -> matched?.email ?: user.email
                AccountProviderType.EMAIL_PASSWORD -> matched?.email ?: user.email
                AccountProviderType.PHONE -> matched?.phoneNumber ?: user.phoneNumber
            }
            LinkedProviderInfo(
                type = type,
                providerId = type.providerId,
                identifier = idText,
                isLinked = matched != null
            )
        }
        val effectiveEmail = user.email?.takeIf { it.isNotBlank() } ?: profile?.email
        val effectivePhone = user.phoneNumber?.takeIf { it.isNotBlank() } ?: profile?.phoneNumber
        val effectivePhoneVerified = !user.phoneNumber.isNullOrBlank() || (profile?.phoneVerified == true)
        val creationMillis = user.metadata?.creationTimestamp?.takeIf { it > 0L }
            ?: profile?.createdAt?.toDate()?.time

        return AccountSnapshot(
            uid = user.uid,
            displayName = (profile?.displayName?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: "مستخدم شام"),
            username = profile?.username ?: dir?.username,
            email = effectiveEmail,
            emailVerified = user.isEmailVerified || (profile?.emailVerified == true),
            phoneNumber = effectivePhone,
            phoneVerified = effectivePhoneVerified,
            photoUrl = user.photoUrl?.toString()?.takeIf { it.isNotBlank() } ?: profile?.photoUrl,
            avatarBase64 = dir?.avatarBase64,
            createdAtMillis = creationMillis,
            lastSignInMillis = user.metadata?.lastSignInTimestamp?.takeIf { it > 0L },
            minSessionEpoch = profile?.minSessionEpoch ?: 0L,
            linkedProviders = providerInfos,
            pendingNewEmail = pendingNewEmail
        )
    }

    suspend fun reloadAuthUser(pendingNewEmail: String? = null): Result<AccountSnapshot> {
        return try {
            val user = requireUser()
            user.reload().await()
            val refreshed = requireUser()
            val profile = db.collection("users").document(refreshed.uid).get().await()
                .toObject(UserProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val dir = db.collection("chat_directory").document(refreshed.uid).get().await()
                .toObject(ChatDirectoryProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(buildSnapshot(refreshed, profile, dir, pendingNewEmail))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun updateDisplayName(rawName: String): Result<String> {
        val cleanName = AccountValidation.validateDisplayName(rawName).getOrElse { return Result.failure(it) }
        var path = "users"
        return try {
            val user = requireUser()
            val uid = user.uid
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()).await()

            val userRef = db.collection("users").document(uid)
            path = userRef.path
            contactsRepo.ensureProfileAndDirectoryBootstrapped(displayNameOverride = cleanName).getOrThrow()

            val userSnap = userRef.get().await()
            val usernameLower = userSnap.getString("usernameLower")?.takeIf { it.isNotBlank() }
            if (usernameLower != null) {
                val uRef = db.collection("username_lookup").document(usernameHash(usernameLower))
                runCatching {
                    if (uRef.get().await().getString("userId") == uid) {
                        uRef.update(mapOf("displayName" to cleanName, "updatedAt" to FieldValue.serverTimestamp())).await()
                    }
                }
            }
            Result.success(cleanName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }

    suspend fun checkUsernameAvailable(rawUsername: String): Result<Boolean> {
        val (_, lower) = AccountValidation.validateUsername(rawUsername).getOrElse { return Result.failure(it) }
        val hash = usernameHash(lower)
        val path = "username_lookup/$hash"
        return try {
            val user = requireUser()
            val snap = db.collection("username_lookup").document(hash).get().await()
            val owner = snap.getString("userId")
            Result.success(!snap.exists() || owner == user.uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun updateUsername(rawUsername: String): Result<String> {
        val (clean, lower) = AccountValidation.validateUsername(rawUsername).getOrElse { return Result.failure(it) }
        val newHash = usernameHash(lower)
        var path = "username_lookup/$newHash"
        return try {
            val user = requireUser()
            val uid = user.uid
            val userRef = db.collection("users").document(uid)
            if (!userRef.get().await().exists()) {
                contactsRepo.ensureProfileAndDirectoryBootstrapped().getOrThrow()
            }
            val newLookupRef = db.collection("username_lookup").document(newHash)
            val dirRef = db.collection("chat_directory").document(uid)

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val dirSnap = tx.get(dirRef)
                val targetLookupSnap = tx.get(newLookupRef)

                val existingOwner = targetLookupSnap.getString("userId")
                if (targetLookupSnap.exists() && existingOwner != uid) {
                    throw IllegalStateException("اسم المستخدم @$clean محجوز لحساب آخر. اختر اسماً مختلفاً.")
                }

                val oldLower = userSnap.getString("usernameLower")?.takeIf { it.isNotBlank() }
                val displayName = (userSnap.getString("displayName") ?: user.displayName ?: "مستخدم شام").take(80)

                if (oldLower != null && oldLower != lower) {
                    tx.delete(db.collection("username_lookup").document(usernameHash(oldLower)))
                }

                tx.set(
                    newLookupRef,
                    mapOf(
                        "userId" to uid,
                        "usernameLower" to lower,
                        "displayName" to displayName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    userRef,
                    mapOf(
                        "username" to clean,
                        "usernameLower" to lower,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (dirSnap.exists()) {
                    tx.update(
                        dirRef,
                        mapOf(
                            "username" to clean,
                            "usernameLower" to lower,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAvatarFromUri(uri: Uri): Result<Unit> {
        return try {
            requireUser()
            val b64 = chatRepo.compressUriToBase64Image(uri, maxDim = 480).getOrThrow()
            chatRepo.updateChatAvatar(b64).getOrThrow()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeCustomAvatar(): Result<Unit> {
        var path = "chat_directory"
        return try {
            val uid = requireUser().uid
            val dirRef = db.collection("chat_directory").document(uid)
            path = dirRef.path
            if (dirRef.get().await().exists()) {
                dirRef.update(
                    mapOf(
                        "avatarBase64" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun signOutOtherDevices(): Result<Long> {
        var path = "users"
        return try {
            val user = requireUser()
            val uid = user.uid
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            if (!userRef.get().await().exists()) {
                contactsRepo.ensureProfileAndDirectoryBootstrapped().getOrThrow()
            }

            val currentSnap = userRef.get().await()
            val currentEpoch = currentSnap.getLong("minSessionEpoch") ?: 0L
            val nextEpoch = (currentEpoch + 1L).coerceAtMost(1_000_000_000L)

            // Guard BEFORE writing Firestore so this device adopts nextEpoch and never signs itself out
            settingsStore.setDeviceSessionEpoch(uid, nextEpoch)

            val committedEpoch = db.runTransaction { tx ->
                val snap = tx.get(userRef)
                val latest = snap.getLong("minSessionEpoch") ?: 0L
                val target = maxOf(nextEpoch, latest + 1L).coerceAtMost(1_000_000_000L)
                tx.update(
                    userRef,
                    mapOf(
                        "minSessionEpoch" to target,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                target
            }.await()

            if (committedEpoch != nextEpoch) {
                settingsStore.setDeviceSessionEpoch(uid, committedEpoch)
            }
            runCatching { user.getIdToken(true).await() }
            Result.success(committedEpoch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun signOutAllDevices(): Result<Long> {
        val epochResult = signOutOtherDevices()
        if (epochResult.isSuccess) {
            settingsStore.clearDeviceSessionEpoch()
        }
        return epochResult
    }

    suspend fun checkAndSyncLocalSessionEpoch(remoteEpoch: Long, uid: String): Boolean {
        val currentSettings = settingsStore.settingsFlow.first()
        if (currentSettings.deviceSessionUid != uid || currentSettings.deviceSessionEpoch < 0L) {
            settingsStore.setDeviceSessionEpoch(uid, remoteEpoch)
            return false // Initial device sign-in baseline adopted
        }
        return remoteEpoch > currentSettings.deviceSessionEpoch
    }

    // Delegated Credential / Verification Operations
    suspend fun resendCurrentEmailVerification() = credentialsRepo.resendCurrentEmailVerification()

    suspend fun syncCurrentEmailVerificationStatus() = credentialsRepo.syncCurrentEmailVerificationStatus()

    suspend fun sendPasswordResetForCurrentEmail() = credentialsRepo.sendPasswordResetForCurrentEmail()

    suspend fun requestEmailChangeWithVerification(
        rawNewEmail: String,
        currentPasswordForReauth: String? = null,
        googleIdTokenForReauth: String? = null
    ) = credentialsRepo.requestEmailChangeWithVerification(rawNewEmail, currentPasswordForReauth, googleIdTokenForReauth)

    suspend fun finalizeEmailChangeAfterVerification(expectedNewEmail: String?, previousEmail: String?) =
        credentialsRepo.finalizeEmailChangeAfterVerification(expectedNewEmail, previousEmail)

    suspend fun startPhoneVerification(
        activity: Activity,
        countryCode: String,
        rawLocalPhone: String,
        resendToken: PhoneAuthProvider.ForceResendingToken? = null,
        onEvent: (PhoneVerificationEvent) -> Unit
    ) = credentialsRepo.startPhoneVerification(activity, countryCode, rawLocalPhone, resendToken, onEvent)

    suspend fun applyPhoneCredential(
        credential: PhoneAuthCredential,
        e164Phone: String,
        countryCode: String,
        searchableByPhone: Boolean = true,
        currentPasswordForReauth: String? = null,
        googleIdTokenForReauth: String? = null
    ) = credentialsRepo.applyPhoneCredential(
        credential, e164Phone, countryCode, searchableByPhone, currentPasswordForReauth, googleIdTokenForReauth
    )

    suspend fun changePassword(currentPassword: String, newPassword: String, confirmPassword: String) =
        credentialsRepo.changePassword(currentPassword, newPassword, confirmPassword)

    suspend fun linkPasswordProvider(newPassword: String, confirmPassword: String, googleIdTokenForReauth: String? = null) =
        credentialsRepo.linkPasswordProvider(newPassword, confirmPassword, googleIdTokenForReauth)

    suspend fun linkGoogleProvider(googleIdToken: String) =
        credentialsRepo.linkGoogleProvider(googleIdToken)

    suspend fun unlinkProvider(
        providerId: String,
        currentPasswordForReauth: String? = null,
        googleIdTokenForReauth: String? = null
    ) = credentialsRepo.unlinkProvider(providerId, currentPasswordForReauth, googleIdTokenForReauth)
}
