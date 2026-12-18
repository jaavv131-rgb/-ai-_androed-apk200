package com.example.data.remote

import android.content.Context
import android.os.Build
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

const val COLLECTION_LOGIN_REQUESTS = "login_requests"
const val SUBCOLLECTION_LOGIN_HISTORY = "history"
const val LOGIN_PENDING_MESSAGE_AR = "طلب تسجيل الدخول قيد انتظار موافقة المطوّر"

enum class LoginApprovalStatus(val key: String, val labelAr: String) {
    PENDING("pending", "قيد انتظار الموافقة"),
    APPROVED("approved", "مقبول"),
    REJECTED("rejected", "مرفوض"),
    REVOKED("revoked", "تم إلغاء الموافقة");

    companion object {
        fun fromKey(key: String?): LoginApprovalStatus =
            entries.firstOrNull { it.key == key } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class LoginApprovalRequestDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val emailVerified: Boolean = false,
    val photoUrl: String? = null,
    val deviceInfo: String? = null,
    val status: String = LoginApprovalStatus.PENDING.key,
    val reviewedBy: String? = null,
    val reviewedByEmail: String? = null,
    val reviewedAt: Timestamp? = null,
    val revokedAt: Timestamp? = null,
    val decisionNote: String? = null,
    val decisionCount: Int = 0,
    val requestedAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val approvalStatus: LoginApprovalStatus
        get() = LoginApprovalStatus.fromKey(status)

    val effectiveUid: String
        get() = userId.ifBlank { id }
}

@Keep
@IgnoreExtraProperties
data class LoginApprovalHistoryDto(
    @DocumentId val id: String = "",
    val action: String = "",
    val status: String = "",
    val previousStatus: String? = null,
    val actorUid: String = "",
    val actorEmail: String? = null,
    val note: String? = null,
    val createdAt: Timestamp? = null
) {
    val actionLabelAr: String
        get() = when (action) {
            "approved" -> "تمت الموافقة على الطلب"
            "re_approved" -> "تمت إعادة الموافقة"
            "rejected" -> "تم رفض الطلب"
            "revoked" -> "تم إلغاء الموافقة"
            else -> "تحديث حالة الطلب"
        }
}

sealed interface LoginApprovalUiState {
    data object SignedOut : LoginApprovalUiState
    data object Loading : LoginApprovalUiState
    data class Pending(val request: LoginApprovalRequestDto?) : LoginApprovalUiState
    data class Approved(
        val isPlatformOwner: Boolean,
        val request: LoginApprovalRequestDto? = null
    ) : LoginApprovalUiState
    data class Rejected(val request: LoginApprovalRequestDto?) : LoginApprovalUiState
    data class Revoked(val request: LoginApprovalRequestDto?) : LoginApprovalUiState
    data class Error(val message: String) : LoginApprovalUiState
}

fun sanitizeHttpsPhotoUrl(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.length > 500) return null
    if (!trimmed.startsWith("https://", ignoreCase = true)) return null
    return "https://" + trimmed.substring(8)
}

fun buildDeviceLabel(): String {
    val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
    val model = Build.MODEL?.trim().orEmpty()
    val base = when {
        model.isBlank() && manufacturer.isBlank() -> "Android"
        manufacturer.isBlank() -> model
        model.startsWith(manufacturer, ignoreCase = true) -> model
        else -> "$manufacturer $model"
    }
    return "$base (Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT})".take(100)
}

fun buildInitialLoginRequestMap(
    uid: String,
    displayName: String?,
    email: String,
    emailVerified: Boolean,
    photoUrl: String?,
    deviceInfo: String?,
    timestampValue: Any = FieldValue.serverTimestamp()
): Map<String, Any> {
    val normalizedEmail = email.trim().lowercase(Locale.ROOT).take(120)
    val fallbackName = normalizedEmail.substringBefore('@').ifBlank { "مستخدم Sham AI" }
    val safeName = displayName?.trim()?.ifBlank { fallbackName }?.take(80) ?: fallbackName.take(80)
    val safePhoto = sanitizeHttpsPhotoUrl(photoUrl)
    val safeDevice = deviceInfo?.trim()?.takeIf { it.isNotEmpty() }?.take(100)

    return buildMap {
        put("userId", uid.trim())
        put("displayName", safeName)
        put("email", normalizedEmail)
        put("emailVerified", emailVerified)
        if (safePhoto != null) put("photoUrl", safePhoto)
        if (safeDevice != null) put("deviceInfo", safeDevice)
        put("status", LoginApprovalStatus.PENDING.key)
        put("requestedAt", timestampValue)
        put("updatedAt", timestampValue)
    }
}

fun mapApprovalRequestToUiState(
    request: LoginApprovalRequestDto?,
    isPlatformOwner: Boolean
): LoginApprovalUiState {
    if (isPlatformOwner) return LoginApprovalUiState.Approved(isPlatformOwner = true, request = request)
    if (request == null) return LoginApprovalUiState.Pending(null)
    return when (request.approvalStatus) {
        LoginApprovalStatus.APPROVED -> LoginApprovalUiState.Approved(isPlatformOwner = false, request = request)
        LoginApprovalStatus.REJECTED -> LoginApprovalUiState.Rejected(request)
        LoginApprovalStatus.REVOKED -> LoginApprovalUiState.Revoked(request)
        LoginApprovalStatus.PENDING -> LoginApprovalUiState.Pending(request)
    }
}

private fun DocumentSnapshot.toLoginApprovalDto(): LoginApprovalRequestDto? {
    if (!exists()) return null
    val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
    return LoginApprovalRequestDto(
        id = id,
        userId = getString("userId") ?: id,
        displayName = getString("displayName").orEmpty(),
        email = getString("email").orEmpty(),
        emailVerified = getBoolean("emailVerified") ?: false,
        photoUrl = sanitizeHttpsPhotoUrl(getString("photoUrl")),
        deviceInfo = getString("deviceInfo")?.takeIf { it.isNotBlank() },
        status = getString("status") ?: LoginApprovalStatus.PENDING.key,
        reviewedBy = getString("reviewedBy")?.takeIf { it.isNotBlank() },
        reviewedByEmail = getString("reviewedByEmail")?.takeIf { it.isNotBlank() },
        reviewedAt = getTimestamp("reviewedAt", est),
        revokedAt = getTimestamp("revokedAt", est),
        decisionNote = getString("decisionNote")?.takeIf { it.isNotBlank() },
        decisionCount = (getLong("decisionCount") ?: 0L).toInt(),
        requestedAt = getTimestamp("requestedAt", est),
        updatedAt = getTimestamp("updatedAt", est)
    )
}

private fun DocumentSnapshot.toLoginHistoryDto(): LoginApprovalHistoryDto {
    val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
    return LoginApprovalHistoryDto(
        id = id,
        action = getString("action").orEmpty(),
        status = getString("status").orEmpty(),
        previousStatus = getString("previousStatus")?.takeIf { it.isNotBlank() },
        actorUid = getString("actorUid").orEmpty(),
        actorEmail = getString("actorEmail")?.takeIf { it.isNotBlank() },
        note = getString("note")?.takeIf { it.isNotBlank() },
        createdAt = getTimestamp("createdAt", est)
    )
}

private fun isRealCancellation(t: Throwable): Boolean {
    val causes = generateSequence(t) { it.cause }
    return t is CancellationException && causes.none { it is FirebaseFirestoreException }
}

class LoginApprovalRepository(
    private val context: Context,
    private val governance: OwnerGovernanceRepository = OwnerGovernanceRepository(context),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireVerifiedOwner(): FirebaseUser {
        val user = auth.currentUser ?: throw IllegalStateException("يرجى تسجيل الدخول أولاً.")
        if (!isPlatformOwnerEmail(user.email, user.isEmailVerified)) {
            throw IllegalStateException("هذا الإجراء مقصور على حساب المطوّر الأساسي فقط.")
        }
        return user
    }

    /**
     * Checks /login_requests/{uid}. If it does not exist yet for a non-owner user, creates it once
     * with status = "pending". Never overwrites or resets an existing rejected/revoked/approved record.
     */
    suspend fun ensureLoginRequestAndFetchStatus(): Result<LoginApprovalUiState> {
        val user = auth.currentUser ?: return Result.success(LoginApprovalUiState.SignedOut)
        if (isPlatformOwnerEmail(user.email, user.isEmailVerified)) {
            return Result.success(LoginApprovalUiState.Approved(isPlatformOwner = true))
        }
        val email = user.email?.trim()?.lowercase(Locale.ROOT)
        if (email.isNullOrBlank()) {
            return Result.failure(IllegalStateException("لا يتوفر بريد إلكتروني مرتبط بحساب Google لإرسال طلب الموافقة."))
        }
        val docRef = db.collection(COLLECTION_LOGIN_REQUESTS).document(user.uid)
        val path = "$COLLECTION_LOGIN_REQUESTS/${user.uid}"
        return try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                val dto = snap.toLoginApprovalDto()
                Result.success(mapApprovalRequestToUiState(dto, isPlatformOwner = false))
            } else {
                val payload = buildInitialLoginRequestMap(
                    uid = user.uid,
                    displayName = user.displayName,
                    email = email,
                    emailVerified = user.isEmailVerified,
                    photoUrl = user.photoUrl?.toString(),
                    deviceInfo = buildDeviceLabel()
                )
                docRef.set(payload).await()
                val createdSnap = docRef.get().await()
                val dto = createdSnap.toLoginApprovalDto()
                Result.success(mapApprovalRequestToUiState(dto, isPlatformOwner = false))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(
                IllegalStateException("تعذر التحقق من حالة موافقة المطوّر. يرجى المحاولة مجدداً.", e)
            )
        }
    }

    /**
     * Fail-closed real-time observer of the current user's approval state.
     * Ensures an initial pending request exists once, then streams live server updates
     * (so approval or revocation takes effect immediately).
     */
    fun observeMyApprovalState(uid: String?): Flow<LoginApprovalUiState> {
        if (uid.isNullOrBlank()) return flowOf(LoginApprovalUiState.SignedOut)
        return flow {
            emit(LoginApprovalUiState.Loading)
            val user = auth.currentUser
            if (user == null || user.uid != uid) {
                emit(LoginApprovalUiState.SignedOut)
                return@flow
            }
            if (isPlatformOwnerEmail(user.email, user.isEmailVerified)) {
                emit(LoginApprovalUiState.Approved(isPlatformOwner = true))
                return@flow
            }
            val initial = ensureLoginRequestAndFetchStatus()
            if (initial.isFailure) {
                emit(
                    LoginApprovalUiState.Error(
                        initial.exceptionOrNull()?.localizedMessage
                            ?: "تعذر الاتصال بقاعدة البيانات للتحقق من الموافقة."
                    )
                )
                return@flow
            }
            initial.getOrNull()?.let { emit(it) }

            val path = "$COLLECTION_LOGIN_REQUESTS/$uid"
            db.collection(COLLECTION_LOGIN_REQUESTS)
                .document(uid)
                .snapshots(MetadataChanges.EXCLUDE)
                .map { snap -> mapApprovalRequestToUiState(snap.toLoginApprovalDto(), isPlatformOwner = false) }
                .catch { t ->
                    if (isRealCancellation(t)) throw t
                    handleFirestoreError(t, OperationType.GET, path)
                    emit(LoginApprovalUiState.Error("انقطع الاتصال أثناء التحقق من حالة الموافقة. يرجى إعادة المحاولة."))
                }
                .collect { emit(it) }
        }
    }

    fun observeAllLoginRequestsForOwner(): Flow<List<LoginApprovalRequestDto>> {
        val user = auth.currentUser
        if (user == null || !isPlatformOwnerEmail(user.email, user.isEmailVerified)) {
            return flowOf(emptyList())
        }
        return db.collection(COLLECTION_LOGIN_REQUESTS)
            .limit(200)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snap ->
                snap.documents
                    .mapNotNull { it.toLoginApprovalDto() }
                    .sortedWith(
                        compareBy<LoginApprovalRequestDto> {
                            when (it.approvalStatus) {
                                LoginApprovalStatus.PENDING -> 0
                                LoginApprovalStatus.APPROVED -> 1
                                LoginApprovalStatus.REVOKED -> 2
                                LoginApprovalStatus.REJECTED -> 3
                            }
                        }.thenByDescending { it.requestedAt?.toDate()?.time ?: 0L }
                    )
            }
            .catch { t ->
                if (isRealCancellation(t)) throw t
                handleFirestoreError(t, OperationType.LIST, COLLECTION_LOGIN_REQUESTS)
                emit(emptyList())
            }
    }

    fun observeRequestHistoryForOwner(targetUid: String): Flow<List<LoginApprovalHistoryDto>> {
        val user = auth.currentUser
        if (targetUid.isBlank() || user == null || !isPlatformOwnerEmail(user.email, user.isEmailVerified)) {
            return flowOf(emptyList())
        }
        val path = "$COLLECTION_LOGIN_REQUESTS/$targetUid/$SUBCOLLECTION_LOGIN_HISTORY"
        return db.collection(COLLECTION_LOGIN_REQUESTS)
            .document(targetUid)
            .collection(SUBCOLLECTION_LOGIN_HISTORY)
            .limit(100)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snap ->
                snap.documents
                    .map { it.toLoginHistoryDto() }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { t ->
                if (isRealCancellation(t)) throw t
                handleFirestoreError(t, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    suspend fun reviewLoginRequest(
        request: LoginApprovalRequestDto,
        newStatus: LoginApprovalStatus,
        note: String = ""
    ): Result<Unit> {
        if (newStatus == LoginApprovalStatus.PENDING) {
            return Result.failure(IllegalArgumentException("لا يمكن إعادة الطلب إلى حالة معلق."))
        }
        return try {
            val owner = requireVerifiedOwner()
            val targetUid = request.effectiveUid
            if (targetUid.isBlank()) throw IllegalArgumentException("معرّف المستخدم غير صالح.")

            val trimmedNote = note.trim().take(500)
            val previousStatus = request.approvalStatus.key
            val action = when (newStatus) {
                LoginApprovalStatus.APPROVED ->
                    if (request.approvalStatus == LoginApprovalStatus.PENDING) "approved" else "re_approved"
                LoginApprovalStatus.REJECTED -> "rejected"
                LoginApprovalStatus.REVOKED -> "revoked"
                LoginApprovalStatus.PENDING -> "pending"
            }

            val reqRef = db.collection(COLLECTION_LOGIN_REQUESTS).document(targetUid)
            val updateMap = buildMap<String, Any> {
                put("status", newStatus.key)
                put("reviewedBy", owner.uid)
                owner.email?.trim()?.takeIf { it.isNotEmpty() }?.let { put("reviewedByEmail", it.take(120)) }
                put("reviewedAt", FieldValue.serverTimestamp())
                if (newStatus == LoginApprovalStatus.REVOKED) {
                    put("revokedAt", FieldValue.serverTimestamp())
                }
                put("decisionNote", trimmedNote)
                put("decisionCount", request.decisionCount + 1)
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val eventId = "evt_${UUID.randomUUID().toString().replace("-", "_")}"
            val historyRef = reqRef.collection(SUBCOLLECTION_LOGIN_HISTORY).document(eventId)
            val historyMap = buildMap<String, Any> {
                put("action", action)
                put("status", newStatus.key)
                put("previousStatus", previousStatus)
                put("actorUid", owner.uid)
                owner.email?.trim()?.takeIf { it.isNotEmpty() }?.let { put("actorEmail", it.take(120)) }
                if (trimmedNote.isNotEmpty()) put("note", trimmedNote)
                put("createdAt", FieldValue.serverTimestamp())
            }

            val batch = db.batch()
            batch.update(reqRef, updateMap)
            batch.set(historyRef, historyMap)
            batch.commit().await()

            // When revoking access, best-effort bump minSessionEpoch without deleting any user data.
            if (newStatus == LoginApprovalStatus.REVOKED) {
                runCatching {
                    val userRef = db.collection("users").document(targetUid)
                    val userSnap = userRef.get().await()
                    if (userSnap.exists()) {
                        val currentEpoch = (userSnap.getLong("minSessionEpoch") ?: 0L)
                            .coerceIn(0L, 999_999_999L)
                        userRef.update(
                            mapOf(
                                "minSessionEpoch" to (currentEpoch + 1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            governance.appendAuditLog(
                action = "login_request_$action",
                targetUid = targetUid,
                targetType = "login_request",
                targetId = targetUid,
                reason = trimmedNote.ifBlank { newStatus.labelAr }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COLLECTION_LOGIN_REQUESTS/${request.effectiveUid}")
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "تعذر حفظ قرار طلب تسجيل الدخول.", e)
            )
        }
    }
}
