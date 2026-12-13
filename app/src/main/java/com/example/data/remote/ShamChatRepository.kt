package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import com.example.R
import com.example.utils.DeviceContactsHelper
import com.example.utils.MediaStudioProcessor
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Date
import java.util.UUID

class ShamChatRepository(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    companion object {
        const val BOOTSTRAPPED_ADMIN_EMAIL = "kkkbkbjbgvvhbh@gmail.com"
        private const val MAX_INLINE_BASE64_CHARS = 440_000
    }

    private fun requireUid(): String = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
        ?: throw IllegalStateException("يرجى تسجيل الدخول للمتابعة.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "id_${System.currentTimeMillis()}" }

    fun emailHash(email: String): String =
        DeviceContactsHelper.sha256Hex(email.trim().lowercase())

    suspend fun compressUriToBase64Image(uri: Uri, maxDim: Int = 960): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = MediaStudioProcessor.loadScaledBitmap(context, uri, maxDim)
                ?: error("تعذر قراءة الصورة المحددة.")
            var quality = 78
            var encoded = ""
            while (quality >= 25) {
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                encoded = b64
                if (b64.length <= MAX_INLINE_BASE64_CHARS) break
                quality -= 15
            }
            if (encoded.length > MAX_INLINE_BASE64_CHARS) {
                error("حجم الصورة كبير جداً، اختر صورة أصغر.")
            }
            encoded
        }
    }

    suspend fun compressVideoPreviewToBase64(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val frames = MediaStudioProcessor.extractVideoFrames(context, uri, frameCount = 1).getOrThrow()
            val bmp = frames.firstOrNull() ?: error("تعذر قراءة إطار الفيديو.")
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 70, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            if (b64.length > MAX_INLINE_BASE64_CHARS) error("حجم المعاينة كبير.")
            b64
        }
    }

    suspend fun ensureDirectoryAndEmailIndex(
        displayNameOverride: String? = null,
        bio: String? = null
    ): Result<Unit> = ShamContactsRepository(context, db, auth).ensureProfileAndDirectoryBootstrapped(
        displayNameOverride = displayNameOverride,
        bioOverride = bio
    )

    suspend fun updateChatAvatar(avatarBase64: String): Result<Unit> {
        var path = "chat_directory"
        return try {
            val uid = requireUid()
            val dirRef = db.collection("chat_directory").document(uid)
            path = dirRef.path
            if (!dirRef.get().await().exists()) {
                ensureDirectoryAndEmailIndex().getOrThrow()
            }
            dirRef.update(
                mapOf(
                    "avatarBase64" to avatarBase64.take(MAX_INLINE_BASE64_CHARS),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeMyDirectoryProfile(): Flow<ChatDirectoryProfileDto?> = flow {
        val uid = requireUid()
        val path = "chat_directory/$uid"
        emitAll(
            db.collection("chat_directory").document(uid)
                .snapshots()
                .map { it.toObject(ChatDirectoryProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, path)
                    emit(null)
                }
        )
    }

    suspend fun getPeerDirectoryProfile(peerUid: String): ChatDirectoryProfileDto? {
        return try {
            val snap = db.collection("chat_directory").document(sanitizeId(peerUid)).get().await()
            snap.toObject(ChatDirectoryProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    suspend fun findUserByEmail(email: String): Result<Pair<String, String>> {
        val clean = email.trim().lowercase()
        if (!clean.contains("@")) return Result.failure(IllegalArgumentException("أدخل بريداً إلكترونياً صحيحاً."))
        val hash = emailHash(clean)
        val path = "email_lookup/$hash"
        return try {
            requireUid()
            val snap = db.collection("email_lookup").document(hash).get().await()
            if (!snap.exists()) {
                return Result.failure(NoSuchElementException("لم يتم العثور على مستخدم Sham AI بهذا البريد. تأكد من فتحه للتطبيق وتسجيل الدخول أولاً."))
            }
            val targetUid = snap.getString("userId").orEmpty()
            val targetName = snap.getString("displayName") ?: clean.substringBefore("@")
            if (targetUid.isBlank()) error("بيانات المستخدم غير مكتملة.")
            Result.success(targetUid to targetName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    // --- Blocking (Silent: no notification to blocked user) ---
    fun observeMyBlocks(): Flow<List<BlockRecordDto>> = flow {
        val uid = requireUid()
        val path = "blocks"
        emitAll(
            db.collection("blocks")
                .whereEqualTo("blockerUid", uid)
                .snapshots()
                .map { it.toObjects(BlockRecordDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    emit(emptyList())
                }
        )
    }

    suspend fun blockUser(blockedUid: String, blockedName: String): Result<Unit> {
        var path = "blocks"
        return try {
            val uid = requireUid()
            if (uid == blockedUid) error("لا يمكنك حظر نفسك.")
            val blockId = sanitizeId("${uid}__${blockedUid}")
            val ref = db.collection("blocks").document(blockId)
            path = ref.path
            ref.set(
                mapOf(
                    "blockerUid" to uid,
                    "blockedUid" to blockedUid,
                    "blockedName" to blockedName.trim().take(80).ifBlank { "مستخدم" },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Remove blocked user from active statuses' allowedViewerIds silently
            val myStatuses = db.collection("sham_statuses").whereEqualTo("ownerId", uid).get().await()
            myStatuses.documents.forEach { st ->
                val allowed = (st.get("allowedViewerIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
                if (blockedUid in allowed) {
                    st.reference.update(
                        "allowedViewerIds",
                        FieldValue.arrayRemove(blockedUid)
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        var path = "blocks"
        return try {
            val uid = requireUid()
            val blockId = sanitizeId("${uid}__${blockedUid}")
            val ref = db.collection("blocks").document(blockId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Sham Chats (1-on-1 & Group) ---
    fun observeMyChats(): Flow<List<ShamChatThreadDto>> = flow {
        val uid = requireUid()
        val path = "sham_chats"
        emitAll(
            db.collection("sham_chats")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ShamChatThreadDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<ShamChatThreadDto> { uid in it.pinnedBy }
                                .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                        )
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    emit(emptyList())
                }
        )
    }

    fun observeChatMessages(chatId: String): Flow<List<ShamChatMessageDto>> = flow {
        val uid = requireUid()
        val safeId = sanitizeId(chatId)
        val path = "sham_chats/$safeId/messages"
        emitAll(
            db.collection("sham_chats").document(safeId).collection("messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ShamChatMessageDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    emit(emptyList())
                }
        )
    }

    suspend fun startOrGetDirectChat(peerUid: String, peerName: String): Result<String> {
        var path = "sham_chats"
        return try {
            val uid = requireUid()
            val myName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.email?.substringBefore("@")
                ?: "أنا"
            if (uid == peerUid) error("لا يمكنك إنشاء محادثة مع نفسك.")

            // Respect peer's messaging privacy
            val peerProfile = getPeerDirectoryProfile(peerUid)
            if (peerProfile?.whoCanMessage == "nobody") {
                error("هذا المستخدم قيّد استلام الرسائل في إعدادات الخصوصية.")
            }

            val ordered = listOf(uid, peerUid).sorted()
            val chatId = sanitizeId("direct_${ordered[0]}_${ordered[1]}")
            val chatRef = db.collection("sham_chats").document(chatId)
            path = chatRef.path
            val existing = chatRef.get().await()
            if (!existing.exists()) {
                chatRef.set(
                    mapOf(
                        "chatType" to "direct",
                        "title" to peerName.trim().take(120).ifBlank { "محادثة خاصة" },
                        "participantIds" to ordered,
                        "participantNames" to mapOf(uid to myName.take(80), peerUid to peerName.take(80)),
                        "adminIds" to ordered,
                        "directUserA" to ordered[0],
                        "directUserB" to ordered[1],
                        "pinnedBy" to emptyList<String>(),
                        "archivedBy" to emptyList<String>(),
                        "lastMessageText" to "بدأت المحادثة",
                        "lastSenderId" to uid,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            val msg = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "تعذر بدء المحادثة: قد يكون الطرف الآخر قيّد المراسلة أو الحظر مفعّل."
            } else e.localizedMessage ?: "تعذر بدء المحادثة."
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun createGroupChat(title: String, memberEntries: List<Pair<String, String>>): Result<String> {
        var path = "sham_chats"
        return try {
            val uid = requireUid()
            val myName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "المشرف"
            val namesMap = linkedMapOf(uid to myName.take(80))
            val allowedMembers = mutableListOf(uid)

            memberEntries.forEach { (mUid, mName) ->
                if (mUid != uid && mUid.isNotBlank()) {
                    val peer = getPeerDirectoryProfile(mUid)
                    if (peer?.whoCanAddToGroups != "nobody") {
                        allowedMembers.add(mUid)
                        namesMap[mUid] = mName.take(80)
                    }
                }
            }
            if (allowedMembers.size < 2) {
                error("اختر عضواً واحداً على الأقل يسمح بإضافته للمجموعات.")
            }
            val chatId = sanitizeId("grp_${UUID.randomUUID().toString().take(12)}")
            val ref = db.collection("sham_chats").document(chatId)
            path = ref.path
            ref.set(
                mapOf(
                    "chatType" to "group",
                    "title" to title.trim().take(120).ifBlank { "مجموعة شام" },
                    "participantIds" to allowedMembers.distinct(),
                    "participantNames" to namesMap,
                    "adminIds" to listOf(uid),
                    "pinnedBy" to emptyList<String>(),
                    "archivedBy" to emptyList<String>(),
                    "lastMessageText" to "تم إنشاء المجموعة",
                    "lastSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendChatMessage(
        chatId: String,
        messageType: String, // text | image | video_preview | file
        text: String,
        mediaData: String? = null,
        mediaName: String? = null,
        replyToMessageId: String? = null,
        replyToPreview: String? = null,
        forwardedFrom: String? = null
    ): Result<Unit> {
        val safeChatId = sanitizeId(chatId)
        val msgId = sanitizeId("m_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}")
        val msgRef = db.collection("sham_chats").document(safeChatId).collection("messages").document(msgId)
        val chatRef = db.collection("sham_chats").document(safeChatId)
        return try {
            val uid = requireUid()
            val myName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.email?.substringBefore("@")
                ?: "مستخدم"

            val payload = buildMap<String, Any> {
                put("chatId", safeChatId)
                put("senderId", uid)
                put("senderName", myName.take(80))
                put("messageType", messageType)
                put("text", text.trim().take(8000))
                if (!mediaData.isNullOrBlank()) put("mediaData", mediaData.take(MAX_INLINE_BASE64_CHARS))
                if (!mediaName.isNullOrBlank()) put("mediaName", mediaName.take(160))
                if (!replyToMessageId.isNullOrBlank()) put("replyToMessageId", replyToMessageId.take(128))
                if (!replyToPreview.isNullOrBlank()) put("replyToPreview", replyToPreview.take(240))
                if (!forwardedFrom.isNullOrBlank()) put("forwardedFrom", forwardedFrom.take(80))
                put("reactions", emptyMap<String, String>())
                put("deliveredTo", listOf(uid))
                put("readBy", listOf(uid))
                put("edited", false)
                put("deletedForEveryone", false)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            msgRef.set(payload).await()

            val preview = when {
                messageType == "image" -> "صورة: ${text.take(80)}".trim()
                messageType == "video_preview" -> "فيديو: ${mediaName ?: text}".take(120)
                messageType == "file" -> "ملف: ${mediaName ?: text}".take(120)
                else -> text.trim().take(120)
            }
            chatRef.update(
                mapOf(
                    "lastMessageText" to preview.ifBlank { "رسالة" },
                    "lastSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            val err = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "تعذر إرسال الرسالة: تم حظر المحادثة أو تقييد الإرسال."
            } else e.localizedMessage ?: "تعذر إرسال الرسالة."
            Result.failure(IllegalStateException(err, e))
        }
    }

    suspend fun editMessage(chatId: String, messageId: String, newText: String): Result<Unit> {
        val ref = db.collection("sham_chats").document(sanitizeId(chatId))
            .collection("messages").document(sanitizeId(messageId))
        return try {
            requireUid()
            ref.update(
                mapOf(
                    "text" to newText.trim().take(8000),
                    "edited" to true,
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

    suspend fun deleteMessageForEveryone(chatId: String, messageId: String): Result<Unit> {
        val ref = db.collection("sham_chats").document(sanitizeId(chatId))
            .collection("messages").document(sanitizeId(messageId))
        return try {
            requireUid()
            ref.update(
                mapOf(
                    "text" to "تم حذف هذه الرسالة",
                    "deletedForEveryone" to true,
                    "mediaData" to FieldValue.delete(),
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

    suspend fun toggleMessageReaction(chatId: String, messageId: String, currentReactions: Map<String, String>, reactionCode: String): Result<Unit> {
        val ref = db.collection("sham_chats").document(sanitizeId(chatId))
            .collection("messages").document(sanitizeId(messageId))
        return try {
            val uid = requireUid()
            val updated = currentReactions.toMutableMap()
            if (updated[uid] == reactionCode) updated.remove(uid) else updated[uid] = reactionCode
            ref.update(
                mapOf(
                    "reactions" to updated,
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

    suspend fun markMessagesDeliveredAndRead(chatId: String, messages: List<ShamChatMessageDto>) {
        val uid = auth.currentUser?.uid ?: return
        val safeChatId = sanitizeId(chatId)
        messages.filter { it.senderId != uid && (uid !in it.readBy || uid !in it.deliveredTo) }
            .takeLast(20)
            .forEach { msg ->
                try {
                    db.collection("sham_chats").document(safeChatId)
                        .collection("messages").document(sanitizeId(msg.id))
                        .update(
                            mapOf(
                                "deliveredTo" to FieldValue.arrayUnion(uid),
                                "readBy" to FieldValue.arrayUnion(uid),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best-effort read receipt update
                }
            }
    }

    suspend fun togglePinChat(chat: ShamChatThreadDto): Result<Unit> {
        val ref = db.collection("sham_chats").document(sanitizeId(chat.id))
        return try {
            val uid = requireUid()
            val pinned = if (uid in chat.pinnedBy) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            ref.update(mapOf("pinnedBy" to pinned, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleArchiveChat(chat: ShamChatThreadDto): Result<Unit> {
        val ref = db.collection("sham_chats").document(sanitizeId(chat.id))
        return try {
            val uid = requireUid()
            val archived = if (uid in chat.archivedBy) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            ref.update(mapOf("archivedBy" to archived, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- 24h Statuses (no public feed/comments) ---
    fun observeMyStatuses(): Flow<List<ShamStatusDto>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("sham_statuses")
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(ShamStatusDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { (it.expiresAt?.toDate()?.time ?: Long.MAX_VALUE) > now }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    fun observeSharedStatuses(): Flow<List<ShamStatusDto>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("sham_statuses")
                .whereArrayContains("allowedViewerIds", uid)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(ShamStatusDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.ownerId != uid && (it.expiresAt?.toDate()?.time ?: 0L) > now }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun publishStatus(
        statusType: String, // text | image | video_preview
        caption: String,
        mediaData: String?,
        audienceMode: String, // all | contacts | only_with | except
        contactUids: List<String>,
        selectedAudienceUids: List<String>
    ): Result<Unit> {
        val statusId = sanitizeId("st_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}")
        val ref = db.collection("sham_statuses").document(statusId)
        return try {
            val uid = requireUid()
            val myName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "مستخدم شام"
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 86_400_000L))
            val allowed = when (audienceMode) {
                "only_with" -> selectedAudienceUids.filter { it.isNotBlank() && it != uid }.distinct()
                "except" -> contactUids.filter { it !in selectedAudienceUids && it != uid }.distinct()
                else -> contactUids.filter { it != uid }.distinct()
            }
            val payload = buildMap<String, Any> {
                put("ownerId", uid)
                put("ownerName", myName.take(80))
                put("statusType", statusType)
                put("caption", caption.trim().take(500))
                put("backgroundHex", "#102A24")
                if (!mediaData.isNullOrBlank()) put("mediaData", mediaData.take(MAX_INLINE_BASE64_CHARS))
                put("audienceMode", audienceMode)
                put("allowedViewerIds", allowed.take(200))
                if (audienceMode == "except") {
                    put("excludedViewerIds", selectedAudienceUids.filter { it.isNotBlank() && it != uid }.distinct().take(200))
                }
                put("viewerIds", emptyList<String>())
                put("viewerNames", emptyMap<String, String>())
                put("expiresAt", expiresAt)
                put("createdAt", FieldValue.serverTimestamp())
            }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun markStatusViewed(statusId: String, viewerName: String) {
        val uid = auth.currentUser?.uid ?: return
        val safeName = viewerName.trim().take(80).ifBlank { "مستخدم" }
        try {
            db.collection("sham_statuses").document(sanitizeId(statusId))
                .update(
                    mapOf(
                        "viewerIds" to FieldValue.arrayUnion(uid),
                        "viewerNames.$uid" to safeName
                    )
                )
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun cleanupExpiredOwnerStatuses() {
        val uid = auth.currentUser?.uid ?: return
        try {
            val now = System.currentTimeMillis()
            val mine = db.collection("sham_statuses").whereEqualTo("ownerId", uid).get().await()
            mine.documents.forEach { doc ->
                val exp = doc.getTimestamp("expiresAt")?.toDate()?.time ?: Long.MAX_VALUE
                if (exp <= now) {
                    runCatching { doc.reference.delete().await() }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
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

    // --- Reports, Support Tickets, Announcements & Admin ---
    fun observeMyReports(): Flow<List<UserReportDto>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("reports")
                .whereEqualTo("reporterId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserReportDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun submitReport(
        targetType: String,
        targetId: String,
        category: String,
        description: String,
        screenshotData: String?
    ): Result<String> {
        val reportId = sanitizeId("rep_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}")
        val tracking = "RPT-${(10000..99999).random()}"
        val ref = db.collection("reports").document(reportId)
        return try {
            val uid = requireUid()
            val name = auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "مستخدم شام"
            val payload = buildMap<String, Any> {
                put("trackingCode", tracking)
                put("reporterId", uid)
                put("reporterName", name.take(80))
                put("targetType", targetType)
                put("targetId", targetId.take(160).ifBlank { "general" })
                put("category", category.take(60))
                put("description", description.trim().take(3000))
                if (!screenshotData.isNullOrBlank()) put("screenshotData", screenshotData.take(MAX_INLINE_BASE64_CHARS))
                put("status", "pending")
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.set(payload).await()
            Result.success(tracking)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    fun observeMySupportTickets(): Flow<List<SupportTicketDto>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("support_tickets")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportTicketDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    fun observeTicketReplies(ticketId: String): Flow<List<SupportReplyDto>> = flow {
        val safeId = sanitizeId(ticketId)
        emitAll(
            db.collection("support_tickets").document(safeId).collection("replies")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportReplyDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun createSupportTicket(
        category: String,
        subject: String,
        description: String,
        screenshotData: String?
    ): Result<String> {
        val ticketId = sanitizeId("tk_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}")
        val tracking = "SUP-${(10000..99999).random()}"
        val ref = db.collection("support_tickets").document(ticketId)
        return try {
            val uid = requireUid()
            val name = auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "مستخدم شام"
            val email = auth.currentUser?.email?.take(120)
            val payload = buildMap<String, Any> {
                put("trackingCode", tracking)
                put("userId", uid)
                put("userName", name.take(80))
                if (!email.isNullOrBlank()) put("userEmail", email)
                put("category", category.take(60))
                put("subject", subject.trim().take(160))
                put("description", description.trim().take(4000))
                if (!screenshotData.isNullOrBlank()) put("screenshotData", screenshotData.take(MAX_INLINE_BASE64_CHARS))
                put("status", "open")
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.set(payload).await()
            Result.success(tracking)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun addSupportTicketReply(ticketId: String, body: String, asAdmin: Boolean): Result<Unit> {
        val safeId = sanitizeId(ticketId)
        val replyId = sanitizeId("rp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}")
        val ticketRef = db.collection("support_tickets").document(safeId)
        val replyRef = ticketRef.collection("replies").document(replyId)
        return try {
            val uid = requireUid()
            val name = if (asAdmin) "فريق دعم Sham AI" else (auth.currentUser?.displayName ?: "المستخدم")
            replyRef.set(
                mapOf(
                    "ticketId" to safeId,
                    "senderId" to uid,
                    "senderName" to name.take(80),
                    "fromAdmin" to asAdmin,
                    "body" to body.trim().take(3000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val ticketUpdate = buildMap<String, Any> {
                put("lastReplyPreview", body.trim().take(160))
                put("updatedAt", FieldValue.serverTimestamp())
                if (asAdmin) put("status", "answered")
            }
            ticketRef.update(ticketUpdate).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, replyRef.path)
            Result.failure(e)
        }
    }

    fun observeAnnouncements(): Flow<List<AppAnnouncementDto>> = flow {
        requireUid()
        emitAll(
            db.collection("app_announcements")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppAnnouncementDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    // --- Admin Controls (strictly validated on Firestore server rules) ---
    suspend fun checkIsAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (user.isEmailVerified && user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
            return true
        }
        return try {
            db.collection("admins").document(user.uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun adminFetchAllUsers(): Result<List<UserProfileDto>> = try {
        val snap = db.collection("users").get().await()
        Result.success(snap.toObjects(UserProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "users")
        Result.failure(e)
    }

    suspend fun adminFetchBannedUsers(): Result<List<BannedUserDto>> = try {
        val snap = db.collection("banned_users").get().await()
        Result.success(snap.toObjects(BannedUserDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adminBanUser(targetUid: String, reason: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("banned_users").document(sanitizeId(targetUid)).set(
            mapOf(
                "targetUid" to targetUid,
                "reason" to reason.trim().take(400).ifBlank { "مخالفة سياسة الاستخدام" },
                "bannedBy" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adminUnbanUser(targetUid: String): Result<Unit> = try {
        db.collection("banned_users").document(sanitizeId(targetUid)).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adminFetchAllReports(): Result<List<UserReportDto>> = try {
        val snap = db.collection("reports").get().await()
        val list = snap.toObjects(UserReportDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        Result.success(list)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adminUpdateReportStatus(reportId: String, status: String, adminNote: String): Result<Unit> = try {
        db.collection("reports").document(sanitizeId(reportId)).update(
            mapOf(
                "status" to status,
                "adminNote" to adminNote.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adminFetchAllTickets(): Result<List<SupportTicketDto>> = try {
        val snap = db.collection("support_tickets").get().await()
        val list = snap.toObjects(SupportTicketDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
        Result.success(list)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adminUpdateTicketStatus(ticketId: String, status: String): Result<Unit> = try {
        db.collection("support_tickets").document(sanitizeId(ticketId)).update(
            mapOf(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adminDeleteReportedContent(targetType: String, targetId: String): Result<Unit> = try {
        when (targetType) {
            "status" -> db.collection("sham_statuses").document(sanitizeId(targetId)).delete().await()
            "chat" -> db.collection("sham_chats").document(sanitizeId(targetId)).delete().await()
            "message" -> {
                val parts = targetId.split("/")
                if (parts.size == 2) {
                    db.collection("sham_chats").document(sanitizeId(parts[0]))
                        .collection("messages").document(sanitizeId(parts[1]))
                        .delete().await()
                }
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adminPublishAnnouncement(
        title: String,
        body: String,
        kind: String,
        versionName: String? = null,
        downloadUrl: String? = null,
        sha256: String? = null
    ): Result<Unit> = try {
        val uid = requireUid()
        val id = sanitizeId("ann_${System.currentTimeMillis()}")
        val payload = buildMap<String, Any> {
            put("title", title.trim().take(160))
            put("body", body.trim().take(4000))
            put("kind", kind)
            if (!versionName.isNullOrBlank()) put("versionName", versionName.trim().take(40))
            if (!downloadUrl.isNullOrBlank()) put("downloadUrl", downloadUrl.trim().take(500))
            if (!sha256.isNullOrBlank()) put("sha256", sha256.trim().take(128))
            put("authorId", uid)
            put("createdAt", FieldValue.serverTimestamp())
        }
        db.collection("app_announcements").document(id).set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
