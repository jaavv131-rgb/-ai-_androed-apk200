package com.example.data.remote

import android.content.Context
import android.content.SharedPreferences
import com.example.R
import com.example.sync.OfflineSyncManager
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.UUID

object SocialSyncOps {
    const val CREATE_POST = "social_create_post"
    const val ADD_COMMENT = "social_add_comment"
    const val TOGGLE_LIKE = "social_toggle_like"
    const val CREATE_STORY = "social_create_story"
    const val CREATE_REEL = "social_create_reel"
}

class SocialNetworkRepository(
    context: Context,
    private val syncManager: OfflineSyncManager,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("sham_verified_profile_cache", Context.MODE_PRIVATE)

    init {
        registerSyncHandlers()
    }

    private fun registerSyncHandlers() {
        syncManager.registerHandler(SocialSyncOps.CREATE_POST) { raw ->
            runCatching {
                val user = auth.currentUser ?: error("يرجى تسجيل الدخول لإتمام نشر المنشور.")
                val json = JSONObject(raw)
                val postId = json.optString("postId").ifBlank { UUID.randomUUID().toString() }
                val text = json.optString("text")
                val visibility = json.optString("visibility", PostVisibility.PUBLIC.key)
                val mediaArr = json.optJSONArray("media") ?: JSONArray()
                val media = buildList {
                    for (i in 0 until mediaArr.length()) {
                        val s = mediaArr.optString(i)
                        if (s.isNotBlank()) add(s)
                    }
                }
                val profile = runCatching {
                    db.collection("users").document(user.uid).get().await()
                }.getOrNull()
                val verified = profile?.getBoolean("verified") == true
                val username = profile?.getString("username").orEmpty()
                val displayName = profile?.getString("displayName")
                    ?.takeIf { it.isNotBlank() }
                    ?: user.displayName.orEmpty().ifBlank { "مستخدم Sham AI" }
                val hashtags = SocialTextParser.extractHashtags(text)
                val mentions = SocialTextParser.extractMentions(text)
                val videoLocalUri = json.optString("videoLocalUri", "")
                val durationMs = json.optLong("durationMs", 0L)
                val scheduledMs = json.optLong("scheduledAtMs", 0L)
                val payload = hashMapOf<String, Any?>(
                    "authorId" to user.uid,
                    "authorName" to displayName,
                    "authorUsername" to username,
                    "authorAvatarBase64" to profile?.getString("avatarBase64").orEmpty(),
                    "authorVerified" to verified,
                    "text" to text,
                    "mediaBase64List" to media,
                    "mediaType" to when {
                        videoLocalUri.isNotBlank() -> "video"
                        media.isEmpty() -> "none"
                        media.size == 1 -> "image"
                        else -> "album"
                    },
                    "mediaLayout" to json.optString("mediaLayout", "stack"),
                    "visibility" to visibility,
                    "pinned" to (verified && json.optBoolean("pinned", false)),
                    "editHistory" to emptyList<String>(),
                    "styleKey" to json.optString("styleKey", "default"),
                    "linkUrl" to json.optString("linkUrl", ""),
                    "contactLabel" to json.optString("contactLabel", ""),
                    "hashtags" to hashtags,
                    "mentions" to mentions,
                    "videoLocalUri" to videoLocalUri.take(400),
                    "durationMs" to durationMs.coerceAtLeast(0L),
                    "viewsCount" to 0L,
                    "likesCount" to 0L,
                    "commentsCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (scheduledMs > System.currentTimeMillis() && verified) {
                    payload["scheduledAt"] = Timestamp(Date(scheduledMs))
                }
                db.collection("social_posts").document(postId).set(payload, SetOptions.merge()).await()
                Unit
            }
        }
        syncManager.registerHandler(SocialSyncOps.ADD_COMMENT) { raw ->
            runCatching {
                val user = auth.currentUser ?: error("يرجى تسجيل الدخول لإرسال التعليق.")
                val json = JSONObject(raw)
                val postId = json.getString("postId")
                val commentId = json.optString("commentId").ifBlank { UUID.randomUUID().toString() }
                val text = json.getString("text")
                val parentId = json.optString("parentCommentId", "")
                val profile = runCatching { db.collection("users").document(user.uid).get().await() }.getOrNull()
                val verified = profile?.getBoolean("verified") == true
                val displayName = profile?.getString("displayName")?.takeIf { it.isNotBlank() }
                    ?: user.displayName.orEmpty().ifBlank { "مستخدم Sham AI" }
                val payload = mapOf(
                    "postId" to postId,
                    "authorId" to user.uid,
                    "authorName" to displayName,
                    "authorVerified" to verified,
                    "text" to text,
                    "parentCommentId" to parentId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection("social_posts").document(postId)
                    .collection("comments").document(commentId)
                    .set(payload, SetOptions.merge()).await()
                Unit
            }
        }
        syncManager.registerHandler(SocialSyncOps.TOGGLE_LIKE) { raw ->
            runCatching {
                val user = auth.currentUser ?: error("يرجى تسجيل الدخول.")
                val json = JSONObject(raw)
                val postId = json.getString("postId")
                val liked = json.getBoolean("liked")
                val likeRef = db.collection("social_posts").document(postId)
                    .collection("likes").document(user.uid)
                if (liked) {
                    likeRef.set(
                        mapOf("userId" to user.uid, "createdAt" to FieldValue.serverTimestamp()),
                        SetOptions.merge()
                    ).await()
                } else {
                    likeRef.delete().await()
                }
                Unit
            }
        }
        syncManager.registerHandler(SocialSyncOps.CREATE_STORY) { raw ->
            runCatching {
                val user = auth.currentUser ?: error("يرجى تسجيل الدخول لنشر القصة.")
                val json = JSONObject(raw)
                val storyId = json.optString("storyId").ifBlank { "st_${UUID.randomUUID()}" }
                val profile = runCatching { db.collection("users").document(user.uid).get().await() }.getOrNull()
                val verified = profile?.getBoolean("verified") == true
                val displayName = profile?.getString("displayName")?.takeIf { it.isNotBlank() }
                    ?: user.displayName.orEmpty().ifBlank { "مستخدم Sham AI" }
                val stickersArr = json.optJSONArray("stickers") ?: JSONArray()
                val stickers = buildList {
                    for (i in 0 until stickersArr.length()) {
                        val s = stickersArr.optString(i)
                        if (s.isNotBlank()) add(s)
                    }
                }
                val nowMs = System.currentTimeMillis()
                val payload = hashMapOf<String, Any?>(
                    "authorId" to user.uid,
                    "authorName" to displayName,
                    "authorUsername" to profile?.getString("username").orEmpty(),
                    "authorAvatarBase64" to profile?.getString("avatarBase64").orEmpty(),
                    "authorVerified" to verified,
                    "caption" to json.optString("caption", "").take(500),
                    "mediaBase64" to json.optString("mediaBase64", ""),
                    "backgroundHex" to json.optLong("backgroundHex", 0xFF064E3BL),
                    "musicLabel" to json.optString("musicLabel", "").take(100),
                    "stickers" to stickers.take(8),
                    "visibility" to json.optString("visibility", PostVisibility.PUBLIC.key),
                    "viewerIds" to emptyList<String>(),
                    "reactions" to emptyMap<String, String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "expiresAt" to Timestamp(Date(nowMs + 24L * 60L * 60L * 1000L))
                )
                db.collection("social_stories").document(storyId).set(payload, SetOptions.merge()).await()
                Unit
            }
        }
        syncManager.registerHandler(SocialSyncOps.CREATE_REEL) { raw ->
            runCatching {
                val user = auth.currentUser ?: error("يرجى تسجيل الدخول لنشر الريل.")
                val json = JSONObject(raw)
                val reelId = json.optString("reelId").ifBlank { "rl_${UUID.randomUUID()}" }
                val caption = json.optString("caption", "").take(2000)
                val profile = runCatching { db.collection("users").document(user.uid).get().await() }.getOrNull()
                val verified = profile?.getBoolean("verified") == true
                val displayName = profile?.getString("displayName")?.takeIf { it.isNotBlank() }
                    ?: user.displayName.orEmpty().ifBlank { "مستخدم Sham AI" }
                val payload = hashMapOf<String, Any?>(
                    "authorId" to user.uid,
                    "authorName" to displayName,
                    "authorUsername" to profile?.getString("username").orEmpty(),
                    "authorAvatarBase64" to profile?.getString("avatarBase64").orEmpty(),
                    "authorVerified" to verified,
                    "caption" to caption,
                    "thumbnailBase64" to json.optString("thumbnailBase64", ""),
                    "videoLocalUri" to json.optString("videoLocalUri", "").take(400),
                    "durationMs" to json.optLong("durationMs", 0L).coerceAtLeast(0L),
                    "musicLabel" to json.optString("musicLabel", "").take(100),
                    "effectLabel" to json.optString("effectLabel", "").take(80),
                    "hashtags" to SocialTextParser.extractHashtags(caption),
                    "mentions" to SocialTextParser.extractMentions(caption),
                    "visibility" to json.optString("visibility", PostVisibility.PUBLIC.key),
                    "viewsCount" to 0L,
                    "likesCount" to 0L,
                    "commentsCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("social_reels").document(reelId).set(payload, SetOptions.merge()).await()
                Unit
            }
        }
    }

    private fun <T> safeSnapshotFlow(fallback: T, block: () -> Flow<T>): Flow<T> = flow {
        emitAll(
            block().catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                emit(fallback)
            }
        )
    }

    fun observePublicFeed(uid: String?): Flow<List<SocialPostDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("social_posts")
                .whereEqualTo("visibility", PostVisibility.PUBLIC.key)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SocialPostDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        })
    }

    fun observeMyPosts(uid: String?): Flow<List<SocialPostDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("social_posts")
                .whereEqualTo("authorId", uid)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SocialPostDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        })
    }

    fun observeComments(postId: String): Flow<List<SocialCommentDto>> = safeSnapshotFlow(emptyList()) {
        db.collection("social_posts").document(postId)
            .collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(100)
            .snapshots()
            .map { it.toObjects(SocialCommentDto::class.java) }
    }

    fun observeSavedPostIds(uid: String?): Flow<Set<String>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptySet()); return@flow
        }
        emitAll(safeSnapshotFlow(emptySet()) {
            db.collection("users").document(uid)
                .collection("saved_posts")
                .limit(100)
                .snapshots()
                .map { snap -> snap.documents.map { it.id }.toSet() }
        })
    }

    fun observeMyFollowing(uid: String?): Flow<List<FollowRecordDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("follows")
                .whereEqualTo("followerUid", uid)
                .limit(200)
                .snapshots()
                .map { it.toObjects(FollowRecordDto::class.java) }
        })
    }

    fun observePendingFollowRequests(uid: String?): Flow<List<FollowRecordDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("follows")
                .whereEqualTo("targetUid", uid)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FollowRecordDto::class.java).filter { it.status == "pending" }
                }
        })
    }

    fun observeNotifications(uid: String?): Flow<List<InAppNotificationDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("users").document(uid)
                .collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { it.toObjects(InAppNotificationDto::class.java) }
        })
    }

    fun observePlatformSettings(uid: String?): Flow<PlatformSettingsDto> = flow {
        if (uid.isNullOrBlank()) {
            emit(PlatformSettingsDto()); return@flow
        }
        emitAll(safeSnapshotFlow(PlatformSettingsDto()) {
            db.collection("platform_settings").document(PLATFORM_SETTINGS_DOC_ID)
                .snapshots()
                .map { snap -> snap.toObject(PlatformSettingsDto::class.java) ?: PlatformSettingsDto() }
        })
    }

    fun observeMyProfile(uid: String?): Flow<UserProfileDto?> = flow {
        if (uid.isNullOrBlank()) {
            emit(null); return@flow
        }
        emitAll(safeSnapshotFlow(null) {
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfileDto::class.java) }
        })
    }

    fun observeMyVerificationRequests(uid: String?): Flow<List<VerificationRequestDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("verification_requests")
                .whereEqualTo("userId", uid)
                .limit(10)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VerificationRequestDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        })
    }

    fun observeVerifiedProfileConfig(uid: String?): Flow<VerifiedProfileConfigDto> = flow {
        if (uid.isNullOrBlank()) {
            emit(VerifiedProfileConfigDto()); return@flow
        }
        val cached = loadCachedVerifiedConfig(uid)
        if (cached != null) emit(cached)
        emitAll(safeSnapshotFlow(cached ?: VerifiedProfileConfigDto()) {
            db.collection("users").document(uid)
                .collection("verified_profile").document("config")
                .snapshots()
                .map { snap ->
                    val dto = snap.toObject(VerifiedProfileConfigDto::class.java) ?: cached ?: VerifiedProfileConfigDto()
                    saveCachedVerifiedConfig(uid, dto)
                    dto
                }
        })
    }

    suspend fun createPost(
        text: String,
        visibility: PostVisibility,
        mediaBase64List: List<String> = emptyList(),
        pinned: Boolean = false,
        styleKey: String = "default",
        linkUrl: String = "",
        contactLabel: String = "",
        mediaLayout: String = "stack",
        scheduledAtMs: Long = 0L,
        videoLocalUri: String = "",
        durationMs: Long = 0L
    ): Result<Boolean> {
        val clean = text.trim()
        if (clean.isBlank() && mediaBase64List.isEmpty() && videoLocalUri.isBlank()) {
            return Result.failure(IllegalArgumentException("اكتب نص المنشور أو أضف صورة أولاً."))
        }
        val totalMediaLen = mediaBase64List.sumOf { it.length }
        if (totalMediaLen > 460_000) {
            return Result.failure(IllegalArgumentException("حجم الصور المرفقة يتجاوز الحد المسموح للمنشور (حوالي 340 ك.ب مضغوطة)."))
        }
        val postId = "post_${UUID.randomUUID()}"
        val payload = JSONObject()
            .put("postId", postId)
            .put("text", clean.take(4000))
            .put("visibility", visibility.key)
            .put("pinned", pinned)
            .put("styleKey", styleKey)
            .put("linkUrl", linkUrl.trim().take(300))
            .put("contactLabel", contactLabel.trim().take(80))
            .put("mediaLayout", mediaLayout)
            .put("scheduledAtMs", scheduledAtMs)
            .put("videoLocalUri", videoLocalUri.take(400))
            .put("durationMs", durationMs)
            .put("media", JSONArray(mediaBase64List))
            .toString()
        syncManager.enqueue("create_$postId", SocialSyncOps.CREATE_POST, payload)
        return if (syncManager.isOnline.value && auth.currentUser != null) {
            val drained = syncManager.drainQueue()
            Result.success(drained > 0)
        } else {
            Result.success(false) // queued offline
        }
    }

    suspend fun editPost(post: SocialPostDto, newText: String, keepEditHistory: Boolean): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        require(post.authorId == uid) { "لا يمكنك تعديل منشور لا تملكه." }
        val clean = newText.trim()
        require(clean.isNotBlank()) { "نص المنشور لا يمكن أن يكون فارغاً." }
        val nextHistory = if (keepEditHistory && post.text.isNotBlank() && post.text != clean) {
            (post.editHistory + post.text).takeLast(10)
        } else post.editHistory
        db.collection("social_posts").document(post.id)
            .update(
                mapOf(
                    "text" to clean.take(4000),
                    "hashtags" to SocialTextParser.extractHashtags(clean),
                    "mentions" to SocialTextParser.extractMentions(clean),
                    "editHistory" to nextHistory,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Unit
    }

    suspend fun deletePost(postId: String): Result<Unit> = runCatching {
        auth.currentUser ?: error("يرجى تسجيل الدخول.")
        db.collection("social_posts").document(postId).delete().await()
        Unit
    }

    suspend fun togglePinPost(post: SocialPostDto, currentPinnedCount: Int): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        require(post.authorId == uid) { "لا يمكنك تثبيت منشور لا تملكه." }
        if (!post.pinned && currentPinnedCount >= 5) {
            error("يمكن تثبيت 5 منشورات كحد أقصى للحساب الموثّق.")
        }
        db.collection("social_posts").document(post.id)
            .update("pinned", !post.pinned, "updatedAt", FieldValue.serverTimestamp())
            .await()
        Unit
    }

    suspend fun addComment(postId: String, text: String, parentCommentId: String = ""): Result<Boolean> {
        val clean = text.trim()
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("اكتب تعليقاً أولاً."))
        val commentId = "c_${UUID.randomUUID()}"
        val payload = JSONObject()
            .put("postId", postId)
            .put("commentId", commentId)
            .put("text", clean.take(1500))
            .put("parentCommentId", parentCommentId)
            .toString()
        syncManager.enqueue("comment_$commentId", SocialSyncOps.ADD_COMMENT, payload)
        return if (syncManager.isOnline.value && auth.currentUser != null) {
            val drained = syncManager.drainQueue()
            Result.success(drained > 0)
        } else {
            Result.success(false)
        }
    }

    suspend fun toggleLike(postId: String, currentlyLiked: Boolean): Result<Unit> {
        val payload = JSONObject()
            .put("postId", postId)
            .put("liked", !currentlyLiked)
            .toString()
        val key = "like_${postId}_${System.currentTimeMillis()}"
        syncManager.enqueue(key, SocialSyncOps.TOGGLE_LIKE, payload)
        if (syncManager.isOnline.value && auth.currentUser != null) {
            syncManager.drainQueue()
        }
        return Result.success(Unit)
    }

    suspend fun toggleSavePost(postId: String, currentlySaved: Boolean): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        val ref = db.collection("users").document(uid).collection("saved_posts").document(postId)
        if (currentlySaved) {
            ref.delete().await()
        } else {
            ref.set(mapOf("postId" to postId, "savedAt" to FieldValue.serverTimestamp())).await()
        }
        Unit
    }

    suspend fun followOrRequest(targetUid: String, targetName: String, targetIsPrivate: Boolean): Result<String> = runCatching {
        val user = auth.currentUser ?: error("يرجى تسجيل الدخول.")
        require(user.uid != targetUid) { "لا يمكنك متابعة نفسك." }
        val status = if (targetIsPrivate) "pending" else "accepted"
        val docId = FollowRecordDto.docId(user.uid, targetUid)
        val actorName = user.displayName.orEmpty().ifBlank { "مستخدم Sham AI" }
        db.collection("follows").document(docId).set(
            mapOf(
                "followerUid" to user.uid,
                "followerName" to actorName,
                "targetUid" to targetUid,
                "targetName" to targetName,
                "status" to status,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        sendNotification(
            recipientUid = targetUid,
            type = if (targetIsPrivate) "follow_request" else "follow",
            title = if (targetIsPrivate) "طلب متابعة جديد" else "متابع جديد",
            body = if (targetIsPrivate) "$actorName طلب متابعة حسابك الخاص." else "بدأ $actorName بمتابعتك.",
            targetId = user.uid
        )
        status
    }

    suspend fun unfollow(targetUid: String): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        db.collection("follows").document(FollowRecordDto.docId(uid, targetUid)).delete().await()
        Unit
    }

    suspend fun respondFollowRequest(followerUid: String, accept: Boolean): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("يرجى تسجيل الدخول.")
        val ref = db.collection("follows").document(FollowRecordDto.docId(followerUid, user.uid))
        if (accept) {
            ref.update("status", "accepted", "updatedAt", FieldValue.serverTimestamp()).await()
            sendNotification(
                recipientUid = followerUid,
                type = "follow_accepted",
                title = "تم قبول طلب المتابعة",
                body = "وافق ${user.displayName.orEmpty().ifBlank { "المستخدم" }} على طلب متابعتك.",
                targetId = user.uid
            )
        } else {
            ref.delete().await()
        }
        Unit
    }

    suspend fun setPrivateAccount(isPrivate: Boolean): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        db.collection("users").document(uid)
            .set(mapOf("privateAccount" to isPrivate, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            .await()
        runCatching {
            db.collection("chat_directory").document(uid)
                .set(mapOf("privateAccount" to isPrivate, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
                .await()
        }
        Unit
    }

    suspend fun searchAccounts(query: String): Result<List<ChatDirectoryProfileDto>> = runCatching {
        auth.currentUser ?: return@runCatching emptyList()
        val q = query.trim().lowercase().removePrefix("@")
        if (q.isBlank()) return@runCatching emptyList()
        val snap = db.collection("chat_directory")
            .whereArrayContains("searchTokens", q)
            .limit(20)
            .get().await()
        snap.toObjects(ChatDirectoryProfileDto::class.java)
    }

    suspend fun reportPost(post: SocialPostDto, reason: String): Result<Unit> =
        reportContent(targetType = "social_post", targetId = post.id, reason = reason)

    suspend fun reportContent(targetType: String, targetId: String, reason: String): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("يرجى تسجيل الدخول.")
        val safeType = if (targetType in setOf("user", "chat", "message", "status", "media", "app_bug", "social_post", "story", "reel")) {
            targetType
        } else "social_post"
        val rawUuid = UUID.randomUUID().toString()
        val id = "rep_${rawUuid.replace("-", "")}"
        val tracking = "RPT-${rawUuid.take(8).uppercase()}"
        val cleanDesc = reason.trim().take(2900).let { if (it.length < 3) "محتوى مخالف" else it }
        val reporterName = user.displayName.orEmpty().trim().take(80).ifBlank { "مستخدم Sham AI" }
        db.collection("reports").document(id).set(
            mapOf(
                "trackingCode" to tracking,
                "reporterId" to user.uid,
                "reporterName" to reporterName,
                "targetType" to safeType,
                "targetId" to targetId.take(160).ifBlank { id },
                "category" to safeType,
                "description" to cleanDesc,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }

    // --- Stories, Highlights, Reels, Views, Other Profiles & Blocks ---

    fun observeActivePublicStories(uid: String?): Flow<List<SocialStoryDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("social_stories")
                .whereEqualTo("visibility", PostVisibility.PUBLIC.key)
                .limit(80)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(SocialStoryDto::class.java)
                        .filter { !it.isExpired(now) }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        })
    }

    fun observeUserStories(targetUid: String, viewerUid: String?): Flow<List<SocialStoryDto>> = flow {
        if (targetUid.isBlank() || viewerUid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            val base = db.collection("social_stories").whereEqualTo("authorId", targetUid)
            val query = if (targetUid == viewerUid) base.limit(30)
            else base.whereEqualTo("visibility", PostVisibility.PUBLIC.key).limit(30)
            query.snapshots().map { snap ->
                snap.toObjects(SocialStoryDto::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        })
    }

    fun observeUserHighlights(targetUid: String, viewerUid: String?): Flow<List<ProfileHighlightDto>> = flow {
        if (targetUid.isBlank() || viewerUid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("users").document(targetUid)
                .collection("highlights")
                .limit(20)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ProfileHighlightDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        })
    }

    fun observePublicReels(uid: String?): Flow<List<SocialReelDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("social_reels")
                .whereEqualTo("visibility", PostVisibility.PUBLIC.key)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SocialReelDto::class.java)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        })
    }

    fun observeUserReels(targetUid: String, viewerUid: String?): Flow<List<SocialReelDto>> = flow {
        if (targetUid.isBlank() || viewerUid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            val base = db.collection("social_reels").whereEqualTo("authorId", targetUid)
            val query = if (targetUid == viewerUid) base.limit(50)
            else base.whereEqualTo("visibility", PostVisibility.PUBLIC.key).limit(50)
            query.snapshots().map { snap ->
                snap.toObjects(SocialReelDto::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        })
    }

    fun observeReelComments(reelId: String): Flow<List<SocialCommentDto>> = safeSnapshotFlow(emptyList()) {
        db.collection("social_reels").document(reelId)
            .collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(80)
            .snapshots()
            .map { it.toObjects(SocialCommentDto::class.java) }
    }

    fun observeUserPosts(targetUid: String, viewerUid: String?): Flow<List<SocialPostDto>> = flow {
        if (targetUid.isBlank() || viewerUid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            val base = db.collection("social_posts").whereEqualTo("authorId", targetUid)
            val query = if (targetUid == viewerUid) base.limit(60)
            else base.whereEqualTo("visibility", PostVisibility.PUBLIC.key).limit(60)
            query.snapshots().map { snap ->
                snap.toObjects(SocialPostDto::class.java)
                    .sortedWith(compareByDescending<SocialPostDto> { it.pinned }
                        .thenByDescending { it.createdAt?.toDate()?.time ?: 0L })
            }
        })
    }

    fun observeDirectoryProfile(targetUid: String, viewerUid: String?): Flow<ChatDirectoryProfileDto?> = flow {
        if (targetUid.isBlank() || viewerUid.isNullOrBlank()) {
            emit(null); return@flow
        }
        emitAll(safeSnapshotFlow(null) {
            db.collection("chat_directory").document(targetUid)
                .snapshots()
                .map { it.toObject(ChatDirectoryProfileDto::class.java) }
        })
    }

    fun observeMyFollowers(uid: String?): Flow<List<FollowRecordDto>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(safeSnapshotFlow(emptyList()) {
            db.collection("follows")
                .whereEqualTo("targetUid", uid)
                .limit(200)
                .snapshots()
                .map { snap -> snap.toObjects(FollowRecordDto::class.java).filter { it.status == "accepted" } }
        })
    }

    suspend fun searchPostsByHashtag(rawTag: String): Result<List<SocialPostDto>> = runCatching {
        auth.currentUser ?: return@runCatching emptyList()
        val tag = rawTag.trim().removePrefix("#").lowercase()
        if (tag.isBlank()) return@runCatching emptyList()
        val snap = db.collection("social_posts")
            .whereEqualTo("visibility", PostVisibility.PUBLIC.key)
            .whereArrayContains("hashtags", tag)
            .limit(40)
            .get().await()
        snap.toObjects(SocialPostDto::class.java)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    suspend fun createStory(
        caption: String,
        mediaBase64: String,
        backgroundHex: Long,
        musicLabel: String,
        stickers: List<String>,
        visibility: PostVisibility = PostVisibility.PUBLIC
    ): Result<Boolean> {
        val clean = caption.trim()
        if (clean.isBlank() && mediaBase64.isBlank()) {
            return Result.failure(IllegalArgumentException("أضف نصاً أو صورة للقصة أولاً."))
        }
        if (mediaBase64.length > 450_000) {
            return Result.failure(IllegalArgumentException("حجم صورة القصة يتجاوز الحد المسموح."))
        }
        val storyId = "st_${UUID.randomUUID()}"
        val payload = JSONObject()
            .put("storyId", storyId)
            .put("caption", clean.take(500))
            .put("mediaBase64", mediaBase64)
            .put("backgroundHex", backgroundHex)
            .put("musicLabel", musicLabel.trim().take(100))
            .put("stickers", JSONArray(stickers.take(8)))
            .put("visibility", visibility.key)
            .toString()
        syncManager.enqueue("create_$storyId", SocialSyncOps.CREATE_STORY, payload)
        return if (syncManager.isOnline.value && auth.currentUser != null) {
            Result.success(syncManager.drainQueue() > 0)
        } else Result.success(false)
    }

    suspend fun deleteStory(storyId: String): Result<Unit> = runCatching {
        auth.currentUser ?: error("يرجى تسجيل الدخول.")
        db.collection("social_stories").document(storyId).delete().await()
        Unit
    }

    suspend fun markStoryViewed(storyId: String) {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            db.collection("social_stories").document(storyId)
                .update("viewerIds", FieldValue.arrayUnion(uid)).await()
        }
    }

    suspend fun reactToStory(storyId: String, emoji: String): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        db.collection("social_stories").document(storyId)
            .update("reactions.$uid", emoji.take(8)).await()
        Unit
    }

    suspend fun createHighlight(title: String, coverEmoji: String, accentHex: Long, storyIds: List<String>, coverBase64: String = ""): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        val clean = title.trim()
        require(clean.isNotBlank()) { "أدخل اسماً للهايلايت." }
        val id = "hl_${UUID.randomUUID()}"
        db.collection("users").document(uid).collection("highlights").document(id).set(
            mapOf(
                "ownerId" to uid,
                "title" to clean.take(60),
                "coverEmoji" to coverEmoji.take(6).ifBlank { "✦" },
                "accentHex" to accentHex,
                "coverBase64" to coverBase64.take(220_000),
                "storyIds" to storyIds.take(30),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }

    suspend fun addStoryToHighlight(highlightId: String, storyId: String): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        db.collection("users").document(uid).collection("highlights").document(highlightId)
            .update("storyIds", FieldValue.arrayUnion(storyId)).await()
        Unit
    }

    suspend fun deleteHighlight(highlightId: String): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        db.collection("users").document(uid).collection("highlights").document(highlightId).delete().await()
        Unit
    }

    suspend fun createReel(
        caption: String,
        thumbnailBase64: String,
        videoLocalUri: String,
        durationMs: Long,
        musicLabel: String,
        effectLabel: String,
        visibility: PostVisibility = PostVisibility.PUBLIC
    ): Result<Boolean> {
        val clean = caption.trim()
        if (clean.isBlank() && thumbnailBase64.isBlank()) {
            return Result.failure(IllegalArgumentException("أضف وصفاً أو غلافاً للريل أولاً."))
        }
        if (thumbnailBase64.length > 450_000) {
            return Result.failure(IllegalArgumentException("حجم صورة غلاف الريل يتجاوز الحد المسموح."))
        }
        val reelId = "rl_${UUID.randomUUID()}"
        val payload = JSONObject()
            .put("reelId", reelId)
            .put("caption", clean.take(2000))
            .put("thumbnailBase64", thumbnailBase64)
            .put("videoLocalUri", videoLocalUri.take(400))
            .put("durationMs", durationMs.coerceAtLeast(0L))
            .put("musicLabel", musicLabel.trim().take(100))
            .put("effectLabel", effectLabel.trim().take(80))
            .put("visibility", visibility.key)
            .toString()
        syncManager.enqueue("create_$reelId", SocialSyncOps.CREATE_REEL, payload)
        return if (syncManager.isOnline.value && auth.currentUser != null) {
            Result.success(syncManager.drainQueue() > 0)
        } else Result.success(false)
    }

    suspend fun deleteReel(reelId: String): Result<Unit> = runCatching {
        auth.currentUser ?: error("يرجى تسجيل الدخول.")
        db.collection("social_reels").document(reelId).delete().await()
        Unit
    }

    suspend fun toggleReelLike(reelId: String, currentlyLiked: Boolean): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        val ref = db.collection("social_reels").document(reelId).collection("likes").document(uid)
        if (currentlyLiked) ref.delete().await()
        else ref.set(mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    suspend fun addReelComment(reelId: String, text: String, parentCommentId: String = ""): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("يرجى تسجيل الدخول.")
        val clean = text.trim()
        require(clean.isNotBlank()) { "اكتب تعليقاً أولاً." }
        val profile = runCatching { db.collection("users").document(user.uid).get().await() }.getOrNull()
        val verified = profile?.getBoolean("verified") == true
        val displayName = profile?.getString("displayName")?.takeIf { it.isNotBlank() }
            ?: user.displayName.orEmpty().ifBlank { "مستخدم Sham AI" }
        val cid = "rc_${UUID.randomUUID()}"
        db.collection("social_reels").document(reelId).collection("comments").document(cid).set(
            mapOf(
                "postId" to reelId,
                "authorId" to user.uid,
                "authorName" to displayName,
                "authorVerified" to verified,
                "text" to clean.take(1500),
                "parentCommentId" to parentCommentId,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }

    suspend fun incrementPostView(postId: String) {
        auth.currentUser ?: return
        runCatching {
            db.collection("social_posts").document(postId)
                .update("viewsCount", FieldValue.increment(1L)).await()
        }
    }

    suspend fun incrementReelView(reelId: String) {
        auth.currentUser ?: return
        runCatching {
            db.collection("social_reels").document(reelId)
                .update("viewsCount", FieldValue.increment(1L)).await()
        }
    }

    suspend fun updateMyProfileDetails(displayName: String, bio: String, links: List<String>): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        val cleanName = displayName.trim().take(80)
        require(cleanName.isNotBlank()) { "الاسم لا يمكن أن يكون فارغاً." }
        val cleanBio = bio.trim().take(300)
        val cleanLinks = links.map { it.trim() }.filter { it.isNotBlank() }.take(8)
        db.collection("users").document(uid).update(
            mapOf(
                "displayName" to cleanName,
                "bio" to cleanBio,
                "links" to cleanLinks,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        runCatching {
            db.collection("chat_directory").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "displayNameLower" to cleanName.lowercase(),
                    "bio" to cleanBio,
                    "links" to cleanLinks,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }

    suspend fun updateMyAvatarBase64(avatarBase64: String): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        require(avatarBase64.length <= 450_000) { "حجم الصورة الشخصية كبير جداً." }
        db.collection("users").document(uid).update(
            mapOf("avatarBase64" to avatarBase64, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        runCatching {
            db.collection("chat_directory").document(uid).update(
                mapOf("avatarBase64" to avatarBase64, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
        Unit
    }

    suspend fun blockUser(targetUid: String, displayName: String): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        require(uid != targetUid) { "لا يمكنك حظر نفسك." }
        val id = "${uid}__${targetUid}"
        db.collection("blocks").document(id).set(
            mapOf(
                "blockerUid" to uid,
                "blockedUid" to targetUid,
                "blockedName" to displayName.trim().take(80).ifBlank { "مستخدم" },
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        db.collection("blocks").document("${uid}__${targetUid}").delete().await()
        Unit
    }

    suspend fun isUserBlocked(targetUid: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return runCatching {
            db.collection("blocks").document("${uid}__${targetUid}").get().await().exists()
        }.getOrDefault(false)
    }

    fun getLocalPinnedPostId(uid: String?): String? =
        if (uid.isNullOrBlank()) null else prefs.getString("local_pin_$uid", null)

    fun toggleLocalPinnedPostId(uid: String, postId: String): String? {
        val current = getLocalPinnedPostId(uid)
        val next = if (current == postId) null else postId
        prefs.edit().putString("local_pin_$uid", next).apply()
        return next
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: return@runCatching
        db.collection("users").document(uid)
            .collection("notifications").document(notifId)
            .update("read", true).await()
        Unit
    }

    suspend fun sendNotification(
        recipientUid: String,
        type: String,
        title: String,
        body: String,
        targetId: String = ""
    ) {
        val actor = auth.currentUser ?: return
        if (recipientUid.isBlank()) return
        runCatching {
            val id = "n_${UUID.randomUUID()}"
            db.collection("users").document(recipientUid)
                .collection("notifications").document(id)
                .set(
                    mapOf(
                        "recipientUid" to recipientUid,
                        "actorUid" to actor.uid,
                        "actorName" to actor.displayName.orEmpty().ifBlank { "Sham AI" },
                        "type" to type,
                        "title" to title.take(120),
                        "body" to body.take(400),
                        "targetId" to targetId.take(120),
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    /**
     * Submits a blue-badge verification request captured strictly from the live camera.
     */
    suspend fun submitLiveCameraVerificationRequest(
        selfieBase64: String,
        aiPassed: Boolean,
        aiScore: Int,
        aiSummary: String,
        aiChecks: List<String>,
        profile: UserProfileDto?
    ): Result<String> = runCatching {
        val user = auth.currentUser ?: error("يرجى تسجيل الدخول بحساب Google أولاً.")
        require(selfieBase64.isNotBlank() && selfieBase64.length <= 450_000) {
            "حجم صورة التحقق غير صالح. أعد التقاط الصورة بالكاميرا."
        }
        val reqId = "ver_${UUID.randomUUID()}"
        val retentionDate = Date(System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1000L)
        val payload = hashMapOf<String, Any?>(
            "userId" to user.uid,
            "username" to (profile?.username.orEmpty()),
            "displayName" to (profile?.displayName?.takeIf { it.isNotBlank() } ?: user.displayName.orEmpty()),
            "userEmail" to (user.email.orEmpty()),
            "profilePhotoUrl" to (profile?.photoUrl ?: user.photoUrl?.toString().orEmpty()),
            "accountCreatedAtMs" to (profile?.createdAt?.toDate()?.time ?: user.metadata?.creationTimestamp ?: 0L),
            "accountStatus" to if (profile?.accountDisabled == true) "disabled" else "active",
            "activitySummary" to "متابعون: ${profile?.followersCount ?: 0} • يتابع: ${profile?.followingCount ?: 0}",
            "selfieBase64" to selfieBase64,
            "captureSource" to LIVE_CAMERA_CAPTURE_SOURCE,
            "aiPassed" to aiPassed,
            "aiScore" to aiScore.coerceIn(0, 100),
            "aiSummary" to aiSummary.take(600),
            "aiChecks" to aiChecks.take(12),
            "status" to VerificationStatus.PENDING.key,
            "ownerNote" to "",
            "reviewedBy" to "",
            "deleteAfter" to Timestamp(retentionDate),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("verification_requests").document(reqId).set(payload).await()
        reqId
    }

    suspend fun deleteMyVerificationRequest(reqId: String): Result<Unit> = runCatching {
        auth.currentUser ?: error("يرجى تسجيل الدخول.")
        db.collection("verification_requests").document(reqId).delete().await()
        Unit
    }

    suspend fun saveVerifiedProfileConfig(config: VerifiedProfileConfigDto, isVerified: Boolean): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("يرجى تسجيل الدخول.")
        saveCachedVerifiedConfig(uid, config)
        if (!isVerified) {
            error("مزايا الحساب الموثّق مقفلة حالياً لأن الحساب غير موثّق. إعداداتك ومحتواك محفوظان دون حذف.")
        }
        val payload = mapOf(
            "backgroundPreset" to config.backgroundPreset,
            "coverPreset" to config.coverPreset,
            "avatarFrame" to config.avatarFrame,
            "nameColorKey" to config.nameColorKey,
            "nameFontKey" to config.nameFontKey,
            "nameEffectKey" to config.nameEffectKey,
            "sectionOrder" to config.sectionOrder,
            "extendedBio" to config.extendedBio.take(800),
            "links" to config.links.take(8),
            "contactButtonLabel" to config.contactButtonLabel.take(40),
            "contactButtonTarget" to config.contactButtonTarget.take(200),
            "themePreset" to config.themePreset,
            "welcomeMessage" to config.welcomeMessage.take(300),
            "customStatus" to config.customStatus.take(120),
            "selectedMedal" to config.selectedMedal.take(60),
            "postsPageLayout" to config.postsPageLayout,
            "extraInfoSpecialty" to config.extraInfoSpecialty.take(120),
            "privateCommunityEnabled" to config.privateCommunityEnabled,
            "showVisitCounter" to config.showVisitCounter,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("users").document(uid)
            .collection("verified_profile").document("config")
            .set(payload, SetOptions.merge()).await()
        Unit
    }

    private fun saveCachedVerifiedConfig(uid: String, dto: VerifiedProfileConfigDto) {
        runCatching {
            val json = JSONObject()
                .put("backgroundPreset", dto.backgroundPreset)
                .put("coverPreset", dto.coverPreset)
                .put("avatarFrame", dto.avatarFrame)
                .put("nameColorKey", dto.nameColorKey)
                .put("nameFontKey", dto.nameFontKey)
                .put("nameEffectKey", dto.nameEffectKey)
                .put("sectionOrder", dto.sectionOrder)
                .put("extendedBio", dto.extendedBio)
                .put("links", JSONArray(dto.links))
                .put("contactButtonLabel", dto.contactButtonLabel)
                .put("contactButtonTarget", dto.contactButtonTarget)
                .put("themePreset", dto.themePreset)
                .put("welcomeMessage", dto.welcomeMessage)
                .put("customStatus", dto.customStatus)
                .put("selectedMedal", dto.selectedMedal)
                .put("postsPageLayout", dto.postsPageLayout)
                .put("extraInfoSpecialty", dto.extraInfoSpecialty)
                .put("privateCommunityEnabled", dto.privateCommunityEnabled)
                .put("showVisitCounter", dto.showVisitCounter)
            prefs.edit().putString("cfg_$uid", json.toString()).apply()
        }
    }

    fun loadCachedVerifiedConfig(uid: String): VerifiedProfileConfigDto? = runCatching {
        val raw = prefs.getString("cfg_$uid", null) ?: return null
        val j = JSONObject(raw)
        val linksArr = j.optJSONArray("links")
        val links = buildList {
            if (linksArr != null) {
                for (i in 0 until linksArr.length()) add(linksArr.optString(i))
            }
        }
        VerifiedProfileConfigDto(
            backgroundPreset = j.optString("backgroundPreset", "emerald_night"),
            coverPreset = j.optString("coverPreset", "damascus_sky"),
            avatarFrame = j.optString("avatarFrame", "none"),
            nameColorKey = j.optString("nameColorKey", "default"),
            nameFontKey = j.optString("nameFontKey", "default"),
            nameEffectKey = j.optString("nameEffectKey", "none"),
            sectionOrder = j.optString("sectionOrder", "posts,media,about"),
            extendedBio = j.optString("extendedBio", ""),
            links = links,
            contactButtonLabel = j.optString("contactButtonLabel", ""),
            contactButtonTarget = j.optString("contactButtonTarget", ""),
            themePreset = j.optString("themePreset", "default"),
            welcomeMessage = j.optString("welcomeMessage", ""),
            customStatus = j.optString("customStatus", ""),
            selectedMedal = j.optString("selectedMedal", ""),
            postsPageLayout = j.optString("postsPageLayout", "cards"),
            extraInfoSpecialty = j.optString("extraInfoSpecialty", ""),
            privateCommunityEnabled = j.optBoolean("privateCommunityEnabled", false),
            showVisitCounter = j.optBoolean("showVisitCounter", true)
        )
    }.getOrNull()
}
