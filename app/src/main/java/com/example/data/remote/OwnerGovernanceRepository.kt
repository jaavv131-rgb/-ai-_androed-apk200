package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Companion governance repository supporting strict separation between the single verified
 * Platform Owner (jaavv131@gmail.com) and delegated Moderators. All sensitive actions are
 * enforced by firestore.rules and recorded in the immutable admin_audit_logs collection.
 */
class OwnerGovernanceRepository(
    context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "id_${System.currentTimeMillis()}" }

    private fun <T> safeSnapshot(fallback: T, block: () -> Flow<T>): Flow<T> = flow {
        emitAll(
            block().catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                emit(fallback)
            }
        )
    }

    fun observeAdminRole(uid: String?): Flow<AdminRole> = flow {
        if (uid.isNullOrBlank()) {
            emit(AdminRole.NONE); return@flow
        }
        val user = auth.currentUser
        if (user != null && isPlatformOwnerEmail(user.email, user.isEmailVerified)) {
            emit(AdminRole.OWNER)
            // Ensure the owner flag is marked on the owner's own doc so rules can guard it against moderators
            runCatching {
                val ref = db.collection("users").document(user.uid)
                if (ref.get().await().exists()) {
                    ref.update(mapOf("platformOwner" to true, "updatedAt" to FieldValue.serverTimestamp())).await()
                }
            }
            return@flow
        }
        val tokenAdmin = runCatching {
            val token = user?.getIdToken(false)?.await()
            token?.claims?.get("admin") == true
        }.getOrDefault(false)
        if (tokenAdmin) {
            emit(AdminRole.MODERATOR); return@flow
        }
        emitAll(safeSnapshot(AdminRole.NONE) {
            db.collection("admins").document(sanitizeId(uid))
                .snapshots()
                .map { snap -> if (snap.exists()) AdminRole.MODERATOR else AdminRole.NONE }
        })
    }

    fun isCurrentUserPlatformOwner(): Boolean {
        val u = auth.currentUser ?: return false
        return isPlatformOwnerEmail(u.email, u.isEmailVerified)
    }

    fun observeAllUsersForOwner(): Flow<List<UserProfileDto>> = safeSnapshot(emptyList()) {
        db.collection("users")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.toObjects(UserProfileDto::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
    }

    fun observeVerificationRequests(): Flow<List<VerificationRequestDto>> = safeSnapshot(emptyList()) {
        db.collection("verification_requests")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.toObjects(VerificationRequestDto::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
    }

    fun observeModerators(): Flow<List<AdminRoleRecordDto>> = safeSnapshot(emptyList()) {
        db.collection("admins")
            .limit(100)
            .snapshots()
            .map { it.toObjects(AdminRoleRecordDto::class.java) }
    }

    fun observePlatformSettings(): Flow<PlatformSettingsDto> = safeSnapshot(PlatformSettingsDto()) {
        db.collection("platform_settings").document(PLATFORM_SETTINGS_DOC_ID)
            .snapshots()
            .map { it.toObject(PlatformSettingsDto::class.java) ?: PlatformSettingsDto() }
    }

    fun observeAuditLogs(): Flow<List<AdminAuditLogDto>> = safeSnapshot(emptyList()) {
        db.collection("admin_audit_logs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { it.toObjects(AdminAuditLogDto::class.java) }
    }

    fun observeSocialPostsForModeration(): Flow<List<SocialPostDto>> = safeSnapshot(emptyList()) {
        db.collection("social_posts")
            .whereEqualTo("visibility", PostVisibility.PUBLIC.key)
            .limit(60)
            .snapshots()
            .map { snap ->
                snap.toObjects(SocialPostDto::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
    }

    fun observeStoriesForModeration(): Flow<List<SocialStoryDto>> = safeSnapshot(emptyList()) {
        db.collection("social_stories")
            .whereEqualTo("visibility", PostVisibility.PUBLIC.key)
            .limit(60)
            .snapshots()
            .map { snap ->
                snap.toObjects(SocialStoryDto::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
    }

    fun observeReelsForModeration(): Flow<List<SocialReelDto>> = safeSnapshot(emptyList()) {
        db.collection("social_reels")
            .whereEqualTo("visibility", PostVisibility.PUBLIC.key)
            .limit(60)
            .snapshots()
            .map { snap ->
                snap.toObjects(SocialReelDto::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
    }

    suspend fun fetchUserProjectsForOwner(targetUid: String?, reason: String): Result<List<SyncedProjectIndexDto>> = runCatching {
        require(isCurrentUserPlatformOwner()) { "هذا الإجراء متاح لمالك المنصة فقط." }
        val q = if (targetUid.isNullOrBlank()) {
            db.collection("user_projects_index").limit(80)
        } else {
            db.collection("user_projects_index").whereEqualTo("ownerUid", targetUid).limit(80)
        }
        val list = q.get().await().toObjects(SyncedProjectIndexDto::class.java)
        appendAuditLog(
            action = "view_user_projects",
            targetUid = targetUid.orEmpty(),
            targetType = "projects_index",
            targetId = targetUid ?: "all",
            reason = reason.ifBlank { "مراجعة إدارية للمشاريع المتزامنة" },
            result = "success:${list.size}"
        )
        list
    }

    suspend fun grantDirectBlueBadge(targetUid: String, displayName: String, reason: String): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "منح التوثيق المباشر متاح لمالك المنصة فقط." }
        val uid = sanitizeId(targetUid)
        db.collection("users").document(uid).set(
            mapOf(
                "verified" to true,
                "verifiedMethod" to VerificationMethod.OWNER_DIRECT.key,
                "verifiedAt" to FieldValue.serverTimestamp(),
                "prioritySupport" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
        runCatching {
            db.collection("chat_directory").document(uid).set(
                mapOf(
                    "verified" to true,
                    "verifiedMethod" to VerificationMethod.OWNER_DIRECT.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }
        sendOwnerNotification(
            recipientUid = uid,
            type = "verification_granted",
            title = "تم توثيق حسابك بالشارة الزرقاء",
            body = "منحك مالك منصة Sham AI شارة التوثيق الزرقاء مباشرة. يمكنك الآن تخصيص مزايا الحساب الموثّق."
        )
        appendAuditLog(
            action = "grant_blue_badge_direct",
            targetUid = uid,
            targetType = "user",
            targetId = uid,
            reason = reason.ifBlank { "منح مباشر من مالك المنصة ($displayName)" }
        )
        Unit
    }

    suspend fun revokeBlueBadge(targetUid: String, displayName: String, reason: String): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "إزالة التوثيق متاحة لمالك المنصة فقط." }
        val uid = sanitizeId(targetUid)
        db.collection("users").document(uid).set(
            mapOf(
                "verified" to false,
                "verifiedMethod" to null,
                "prioritySupport" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
        runCatching {
            db.collection("chat_directory").document(uid).set(
                mapOf(
                    "verified" to false,
                    "verifiedMethod" to null,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }
        sendOwnerNotification(
            recipientUid = uid,
            type = "verification_revoked",
            title = "تمت إزالة شارة التوثيق",
            body = "تم إيقاف شارة التوثيق الزرقاء وقفل مزاياها دون حذف أي من منشوراتك أو ملفاتك. ${reason.ifBlank { "" }}".trim()
        )
        appendAuditLog(
            action = "revoke_blue_badge",
            targetUid = uid,
            targetType = "user",
            targetId = uid,
            reason = reason.ifBlank { "إزالة شارة التوثيق ($displayName)" }
        )
        Unit
    }

    suspend fun reviewVerificationRequest(
        request: VerificationRequestDto,
        decision: VerificationStatus,
        note: String,
        deletePhotoAfter: Boolean
    ): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "مراجعة طلبات التوثيق متاحة لمالك المنصة فقط." }
        val reviewer = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        val targetUid = sanitizeId(request.userId)
        val updates = hashMapOf<String, Any?>(
            "status" to decision.key,
            "ownerNote" to note.trim().take(500),
            "reviewedBy" to reviewer,
            "reviewedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (deletePhotoAfter) {
            updates["selfieBase64"] = ""
        }
        db.collection("verification_requests").document(request.id).update(updates).await()

        when (decision) {
            VerificationStatus.APPROVED -> {
                db.collection("users").document(targetUid).set(
                    mapOf(
                        "verified" to true,
                        "verifiedMethod" to VerificationMethod.CAMERA_REQUEST.key,
                        "verifiedAt" to FieldValue.serverTimestamp(),
                        "prioritySupport" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
                runCatching {
                    db.collection("chat_directory").document(targetUid).set(
                        mapOf(
                            "verified" to true,
                            "verifiedMethod" to VerificationMethod.CAMERA_REQUEST.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }
                sendOwnerNotification(
                    recipientUid = targetUid,
                    type = "verification_approved",
                    title = "تمت الموافقة على توثيق حسابك",
                    body = "مبارك! تمت الموافقة على طلب التوثيق الخاص بك وتفعيل الشارة الزرقاء."
                )
            }
            VerificationStatus.REJECTED -> {
                sendOwnerNotification(
                    recipientUid = targetUid,
                    type = "verification_rejected",
                    title = "تم رفض طلب التوثيق",
                    body = note.ifBlank { "تعذّرت الموافقة على طلب التوثيق حالياً." }
                )
            }
            VerificationStatus.RESUBMIT_REQUESTED -> {
                sendOwnerNotification(
                    recipientUid = targetUid,
                    type = "verification_resubmit",
                    title = "مطلوب صورة جديدة للتوثيق",
                    body = note.ifBlank { "يرجى التقاط صورة أوضح بالكاميرا المباشرة وإعادة الإرسال." }
                )
            }
            VerificationStatus.PENDING -> Unit
        }

        appendAuditLog(
            action = "review_verification_${decision.key}",
            targetUid = targetUid,
            targetType = "verification_request",
            targetId = request.id,
            reason = note.ifBlank { decision.labelAr }
        )
        Unit
    }

    suspend fun deleteVerificationPhoto(reqId: String, targetUid: String, reason: String): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "هذا الإجراء متاح لمالك المنصة فقط." }
        db.collection("verification_requests").document(reqId).delete().await()
        appendAuditLog(
            action = "delete_verification_request",
            targetUid = targetUid,
            targetType = "verification_request",
            targetId = reqId,
            reason = reason.ifBlank { "حذف صورة وطلب التوثيق بعد المراجعة" }
        )
        Unit
    }

    suspend fun setAccountDisabled(targetUid: String, disabled: Boolean, reason: String): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "تعطيل/تفعيل الحسابات متاح لمالك المنصة فقط." }
        val uid = sanitizeId(targetUid)
        require(uid != auth.currentUser?.uid) { "لا يمكنك تعطيل حساب مالك المنصة." }
        db.collection("users").document(uid).set(
            mapOf(
                "accountDisabled" to disabled,
                "disabledReason" to if (disabled) reason.trim().take(300) else null,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
        appendAuditLog(
            action = if (disabled) "disable_account" else "enable_account",
            targetUid = uid,
            targetType = "user",
            targetId = uid,
            reason = reason.ifBlank { if (disabled) "تعطيل مؤقت" else "إعادة تفعيل" }
        )
        Unit
    }

    suspend fun terminateUserSessions(targetUid: String, reason: String): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "إنهاء الجلسات متاح لمالك المنصة فقط." }
        val uid = sanitizeId(targetUid)
        val snap = db.collection("users").document(uid).get().await()
        val nextEpoch = (snap.getLong("minSessionEpoch") ?: 0L) + 1L
        db.collection("users").document(uid).set(
            mapOf("minSessionEpoch" to nextEpoch, "updatedAt" to FieldValue.serverTimestamp()),
            SetOptions.merge()
        ).await()
        appendAuditLog(
            action = "terminate_sessions",
            targetUid = uid,
            targetType = "user",
            targetId = uid,
            reason = reason.ifBlank { "إنهاء جميع الجلسات (epoch=$nextEpoch)" }
        )
        Unit
    }

    suspend fun grantModerator(targetUid: String, displayName: String, email: String, reason: String): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "تعيين المشرفين متاح لمالك المنصة فقط." }
        val uid = sanitizeId(targetUid)
        require(uid != auth.currentUser?.uid) { "حسابك هو مالك المنصة بالفعل." }
        db.collection("admins").document(uid).set(
            mapOf(
                "role" to "moderator",
                "displayName" to displayName.trim().take(80),
                "email" to email.trim().take(120),
                "grantedBy" to (auth.currentUser?.uid.orEmpty()),
                "grantedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        appendAuditLog(
            action = "grant_moderator",
            targetUid = uid,
            targetType = "admin_role",
            targetId = uid,
            reason = reason.ifBlank { "تعيين مشرف ($displayName)" }
        )
        Unit
    }

    suspend fun revokeModerator(targetUid: String, reason: String): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "سحب الإشراف متاح لمالك المنصة فقط." }
        val uid = sanitizeId(targetUid)
        db.collection("admins").document(uid).delete().await()
        appendAuditLog(
            action = "revoke_moderator",
            targetUid = uid,
            targetType = "admin_role",
            targetId = uid,
            reason = reason.ifBlank { "سحب صلاحية الإشراف" }
        )
        Unit
    }

    suspend fun updatePerkFlag(perkKey: String, enabled: Boolean): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "تعديل إعدادات المزايا متاح لمالك المنصة فقط." }
        val ref = db.collection("platform_settings").document(PLATFORM_SETTINGS_DOC_ID)
        val current = ref.get().await().toObject(PlatformSettingsDto::class.java) ?: PlatformSettingsDto()
        val nextFlags = current.perkFlags.toMutableMap().apply { this[perkKey] = enabled }
        ref.set(
            mapOf(
                "perkFlags" to nextFlags,
                "maintenanceMode" to current.maintenanceMode,
                "verificationRequestsEnabled" to current.verificationRequestsEnabled,
                "updatedBy" to (auth.currentUser?.uid.orEmpty()),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
        appendAuditLog(
            action = "toggle_verified_perk",
            targetUid = "",
            targetType = "platform_settings",
            targetId = perkKey,
            reason = if (enabled) "تفعيل الميزة" else "تعطيل الميزة"
        )
        Unit
    }

    suspend fun updateSocialFlag(flagKey: String, enabled: Boolean): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "تعديل ميزات الشبكة متاح لمالك المنصة فقط." }
        val ref = db.collection("platform_settings").document(PLATFORM_SETTINGS_DOC_ID)
        val current = ref.get().await().toObject(PlatformSettingsDto::class.java) ?: PlatformSettingsDto()
        val next = current.socialFlags.toMutableMap().apply { this[flagKey] = enabled }
        ref.set(
            mapOf("socialFlags" to next, "updatedBy" to (auth.currentUser?.uid.orEmpty()), "updatedAt" to FieldValue.serverTimestamp()),
            SetOptions.merge()
        ).await()
        appendAuditLog("toggle_social_feature", targetType = "platform_settings", targetId = flagKey, reason = if (enabled) "تفعيل" else "تعطيل")
        Unit
    }

    suspend fun updateRegularFlag(flagKey: String, enabled: Boolean): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "تعديل ميزات الحسابات العادية متاح لمالك المنصة فقط." }
        val ref = db.collection("platform_settings").document(PLATFORM_SETTINGS_DOC_ID)
        val current = ref.get().await().toObject(PlatformSettingsDto::class.java) ?: PlatformSettingsDto()
        val next = current.regularFlags.toMutableMap().apply { this[flagKey] = enabled }
        ref.set(
            mapOf("regularFlags" to next, "updatedBy" to (auth.currentUser?.uid.orEmpty()), "updatedAt" to FieldValue.serverTimestamp()),
            SetOptions.merge()
        ).await()
        appendAuditLog("toggle_regular_feature", targetType = "platform_settings", targetId = flagKey, reason = if (enabled) "تفعيل" else "تعطيل")
        Unit
    }

    suspend fun updateVerificationRequestsEnabled(enabled: Boolean): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "تعديل استقبال طلبات التوثيق متاح لمالك المنصة فقط." }
        db.collection("platform_settings").document(PLATFORM_SETTINGS_DOC_ID).set(
            mapOf("verificationRequestsEnabled" to enabled, "updatedBy" to (auth.currentUser?.uid.orEmpty()), "updatedAt" to FieldValue.serverTimestamp()),
            SetOptions.merge()
        ).await()
        appendAuditLog("toggle_verification_requests", targetType = "platform_settings", targetId = "verificationRequestsEnabled", reason = if (enabled) "فتح الطلبات" else "إيقاف الطلبات")
        Unit
    }

    suspend fun updateMaintenanceMode(enabled: Boolean): Result<Unit> = runCatching {
        require(isCurrentUserPlatformOwner()) { "وضع الصيانة متاح لمالك المنصة فقط." }
        db.collection("platform_settings").document(PLATFORM_SETTINGS_DOC_ID).set(
            mapOf("maintenanceMode" to enabled, "updatedBy" to (auth.currentUser?.uid.orEmpty()), "updatedAt" to FieldValue.serverTimestamp()),
            SetOptions.merge()
        ).await()
        appendAuditLog("toggle_maintenance_mode", targetType = "platform_settings", targetId = "maintenanceMode", reason = if (enabled) "تفعيل الصيانة" else "إنهاء الصيانة")
        Unit
    }

    suspend fun deleteSocialPostAsAdmin(postId: String, authorUid: String, reason: String): Result<Unit> = runCatching {
        auth.currentUser ?: error("يرجى تسجيل الدخول.")
        db.collection("social_posts").document(postId).delete().await()
        appendAuditLog(
            action = "delete_social_post",
            targetUid = authorUid,
            targetType = "social_post",
            targetId = postId,
            reason = reason.ifBlank { "إزالة منشور مخالف" }
        )
        Unit
    }

    suspend fun deleteStoryAsAdmin(storyId: String, authorUid: String, reason: String = "إزالة قصة مخالفة"): Result<Unit> = runCatching {
        auth.currentUser ?: error("يرجى تسجيل الدخول.")
        db.collection("social_stories").document(storyId).delete().await()
        appendAuditLog("delete_social_story", targetUid = authorUid, targetType = "story", targetId = storyId, reason = reason)
        Unit
    }

    suspend fun deleteReelAsAdmin(reelId: String, authorUid: String, reason: String = "إزالة ريل مخالف"): Result<Unit> = runCatching {
        auth.currentUser ?: error("يرجى تسجيل الدخول.")
        db.collection("social_reels").document(reelId).delete().await()
        appendAuditLog("delete_social_reel", targetUid = authorUid, targetType = "reel", targetId = reelId, reason = reason)
        Unit
    }

    suspend fun appendAuditLog(
        action: String,
        targetUid: String = "",
        targetType: String = "",
        targetId: String = "",
        reason: String = "",
        result: String = "success"
    ) {
        val user = auth.currentUser ?: return
        val role = if (isPlatformOwnerEmail(user.email, user.isEmailVerified)) AdminRole.OWNER.key else AdminRole.MODERATOR.key
        runCatching {
            val id = "log_${UUID.randomUUID()}"
            db.collection("admin_audit_logs").document(id).set(
                mapOf(
                    "actorUid" to user.uid,
                    "actorEmail" to user.email.orEmpty(),
                    "actorRole" to role,
                    "action" to action.take(80),
                    "targetUid" to targetUid.take(120),
                    "targetType" to targetType.take(60),
                    "targetId" to targetId.take(120),
                    "reason" to reason.take(500),
                    "result" to result.take(80),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun sendOwnerNotification(recipientUid: String, type: String, title: String, body: String) {
        val actor = auth.currentUser ?: return
        runCatching {
            val id = "n_${UUID.randomUUID()}"
            db.collection("users").document(recipientUid)
                .collection("notifications").document(id)
                .set(
                    mapOf(
                        "recipientUid" to recipientUid,
                        "actorUid" to actor.uid,
                        "actorName" to "إدارة Sham AI",
                        "type" to type,
                        "title" to title,
                        "body" to body,
                        "targetId" to recipientUid,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }
}
