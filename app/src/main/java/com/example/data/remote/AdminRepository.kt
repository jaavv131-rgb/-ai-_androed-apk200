package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class AppAnnouncementDto(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val severity: String = "info", // info | warning | urgent
    val active: Boolean = true,
    val createdBy: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BannedUserDto(
    @DocumentId val id: String = "",
    val targetUid: String = "",
    val displayName: String = "",
    val reason: String = "",
    val bannedBy: String = "",
    val createdAt: Timestamp? = null
)

@Keep
data class AdminStatsSummary(
    val totalDirectoryUsers: Int = 0,
    val pendingReports: Int = 0,
    val openTickets: Int = 0,
    val bannedUsers: Int = 0,
    val activeStatuses: Int = 0,
    val activeAnnouncements: Int = 0
)

class AdminRepository(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "id_${System.currentTimeMillis()}" }

    private fun requireUid(): String = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
        ?: throw IllegalStateException("يرجى تسجيل الدخول للمتابعة.")

    fun observeIsAdmin(uid: String?): Flow<Boolean> = flow {
        if (uid.isNullOrBlank()) {
            emit(false)
            return@flow
        }
        val currentUser = auth.currentUser
        if (currentUser != null && isPlatformOwnerEmail(currentUser.email, currentUser.isEmailVerified)) {
            emit(true)
            return@flow
        }
        val tokenAdmin = runCatching {
            val token = currentUser?.getIdToken(false)?.await()
            token?.claims?.get("admin") == true
        }.getOrDefault(false)
        if (tokenAdmin) {
            emit(true)
            return@flow
        }
        emitAll(
            db.collection("admins").document(sanitizeId(uid))
                .snapshots()
                .map { it.exists() }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(false)
                }
        )
    }

    fun observeMyBanRecord(uid: String?): Flow<BannedUserDto?> = flow {
        if (uid.isNullOrBlank()) {
            emit(null)
            return@flow
        }
        emitAll(
            db.collection("banned_users").document(sanitizeId(uid))
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(BannedUserDto::class.java)
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    fun observeActiveAnnouncements(uid: String?): Flow<List<AppAnnouncementDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("app_announcements")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppAnnouncementDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    // --- Admin-only Queries & Actions (Strictly enforced in firestore.rules) ---

    fun observeAllReportsForAdmin(): Flow<List<UserReportDto>> = flow {
        requireUid()
        emitAll(
            db.collection("reports")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserReportDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun updateReportModeration(reportId: String, status: String, adminNote: String): Result<Unit> {
        val ref = db.collection("reports").document(sanitizeId(reportId))
        return try {
            requireUid()
            ref.update(
                mapOf(
                    "status" to status,
                    "adminNote" to adminNote.trim().take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeAllTicketsForAdmin(): Flow<List<SupportTicketDto>> = flow {
        requireUid()
        emitAll(
            db.collection("support_tickets")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportTicketDto::class.java)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun sendAdminTicketReply(
        ticketId: String,
        body: String,
        newStatus: String = "answered"
    ): Result<Unit> {
        val safeId = sanitizeId(ticketId)
        val replyId = sanitizeId("adm_rp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}")
        val ticketRef = db.collection("support_tickets").document(safeId)
        val replyRef = ticketRef.collection("replies").document(replyId)
        return try {
            val uid = requireUid()
            val senderName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "إدارة Sham AI"
            replyRef.set(
                mapOf(
                    "ticketId" to safeId,
                    "senderId" to uid,
                    "senderName" to senderName.take(80),
                    "fromAdmin" to true,
                    "body" to body.trim().take(3000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            ticketRef.update(
                mapOf(
                    "status" to newStatus,
                    "lastReplyPreview" to body.trim().take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, replyRef.path)
            Result.failure(e)
        }
    }

    fun observeDirectoryUsersForAdmin(): Flow<List<ChatDirectoryProfileDto>> = flow {
        requireUid()
        emitAll(
            db.collection("chat_directory")
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatDirectoryProfileDto::class.java)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    fun observeBannedUsers(): Flow<List<BannedUserDto>> = flow {
        requireUid()
        emitAll(
            db.collection("banned_users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(BannedUserDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun banUser(targetUid: String, displayName: String, reason: String): Result<Unit> {
        val safeTarget = sanitizeId(targetUid)
        val ref = db.collection("banned_users").document(safeTarget)
        return try {
            val adminUid = requireUid()
            if (adminUid == safeTarget) error("لا يمكنك حظر حساب المشرف النشط.")
            ref.set(
                mapOf(
                    "targetUid" to safeTarget,
                    "displayName" to displayName.trim().take(80).ifBlank { safeTarget },
                    "reason" to reason.trim().take(500).ifBlank { "مخالفة سياسات الاستخدام" },
                    "bannedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun unbanUser(targetUid: String): Result<Unit> {
        val ref = db.collection("banned_users").document(sanitizeId(targetUid))
        return try {
            requireUid()
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    fun observeStatusesForAdmin(): Flow<List<ShamStatusDto>> = flow {
        requireUid()
        emitAll(
            db.collection("sham_statuses")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ShamStatusDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun deleteStatusAsAdmin(statusId: String): Result<Unit> {
        val ref = db.collection("sham_statuses").document(sanitizeId(statusId))
        return try {
            requireUid()
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    fun observeAllAnnouncementsForAdmin(): Flow<List<AppAnnouncementDto>> = flow {
        requireUid()
        emitAll(
            db.collection("app_announcements")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppAnnouncementDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun publishAnnouncement(title: String, body: String, severity: String): Result<Unit> {
        val id = sanitizeId("ann_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}")
        val ref = db.collection("app_announcements").document(id)
        return try {
            val uid = requireUid()
            ref.set(
                mapOf(
                    "title" to title.trim().take(160),
                    "body" to body.trim().take(2000),
                    "severity" to severity.take(20),
                    "active" to true,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun toggleAnnouncementActive(annId: String, active: Boolean): Result<Unit> {
        val ref = db.collection("app_announcements").document(sanitizeId(annId))
        return try {
            requireUid()
            ref.update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteAnnouncement(annId: String): Result<Unit> {
        val ref = db.collection("app_announcements").document(sanitizeId(annId))
        return try {
            requireUid()
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }
}
