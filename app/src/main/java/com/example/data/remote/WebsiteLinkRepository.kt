package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Pure cryptographic and formatting helpers for temporary single-use Sham AI
 * website-linking codes. Uses 15 characters from a 32-character unambiguous
 * alphabet (75 bits of CSPRNG entropy) formatted as `SHAM-XXXXX-XXXXX-XXXXX`.
 * Plaintext codes are NEVER persisted to Firestore or written to logs.
 */
object WebsiteLinkCrypto {
    const val ALPHABET: String = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    const val DEFAULT_TTL_MS: Long = 10 * 60_000L
    const val MAX_TTL_MS: Long = 15 * 60_000L

    private val secureRandom = SecureRandom()
    private val codeRegex = Regex("^SHAM-[$ALPHABET]{5}-[$ALPHABET]{5}-[$ALPHABET]{5}$")
    private val sha256Regex = Regex("^[a-f0-9]{64}$")

    fun generateCode(): String {
        val sb = StringBuilder(22)
        sb.append("SHAM-")
        for (i in 0 until 15) {
            if (i == 5 || i == 10) sb.append('-')
            sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }

    fun normalizeCode(raw: String): String {
        val upper = raw.trim().uppercase(Locale.US)
        val compact = upper.replace(Regex("[^A-Z0-9]"), "")
        val body = if (compact.startsWith("SHAM")) compact.removePrefix("SHAM") else compact
        if (body.length != 15) return upper.replace(Regex("\\s+"), "")
        return "SHAM-${body.substring(0, 5)}-${body.substring(5, 10)}-${body.substring(10, 15)}"
    }

    fun isValidCodeFormat(raw: String): Boolean = codeRegex.matches(normalizeCode(raw))

    fun isValidSha256Hex(hash: String): Boolean = sha256Regex.matches(hash)

    fun sha256Hex(normalizedOrRaw: String): String {
        val normalized = normalizeCode(normalizedOrRaw)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(64)
        for (b in digest) {
            out.append(String.format(Locale.US, "%02x", b))
        }
        return out.toString()
    }

    fun isExpired(expiresAtMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs <= nowMs
}

@Keep
@IgnoreExtraProperties
data class WebLinkCodeRecord(
    val ownerUid: String = "",
    val ownerDisplayName: String = "",
    val ownerPhotoUrl: String? = null,
    val codeHash: String = "",
    val status: String = "pending",
    val requiresConsent: Boolean = false,
    val claimedByUid: String? = null,
    val claimedDisplayName: String? = null,
    val claimedDeviceLabel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val consumedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LinkedWebSession(
    val userId: String = "",
    val sessionId: String = "",
    val linkedUid: String = "",
    val linkedDisplayName: String = "",
    val deviceLabel: String = "",
    val codeHash: String = "",
    val status: String = "active",
    val sameAccount: Boolean = true,
    @ServerTimestamp val linkedAt: Timestamp? = null,
    @ServerTimestamp val lastSyncAt: Timestamp? = null,
    @ServerTimestamp val revokedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiMemoryItem(
    val id: String = "",
    val userId: String = "",
    val memoryKey: String = "",
    val summary: String = "",
    val category: String = "general",
    val source: String = "app",
    val pendingUpload: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class GeneratedLinkCode(
    val plaintextCode: String,
    val codeHash: String,
    val expiresAtMs: Long
)

data class PendingAiMemoryEntry(
    val id: String,
    val memoryKey: String,
    val summary: String,
    val category: String,
    val source: String,
    val createdAtMs: Long
)

sealed interface LinkVerificationResult {
    data object NotFound : LinkVerificationResult
    data object Revoked : LinkVerificationResult
    data object AlreadyUsed : LinkVerificationResult
    data object Expired : LinkVerificationResult
    data class SameAccountApproved(val ownerUid: String, val ownerDisplayName: String) : LinkVerificationResult
    data class RequiresOwnerConsent(val ownerUid: String, val ownerDisplayName: String) : LinkVerificationResult
}

/**
 * Pure decision logic mirroring `firestore.rules` transitions for `web_link_codes`.
 */
object WebsiteLinkLogic {
    fun evaluateRedemption(
        ownerUid: String,
        ownerDisplayName: String,
        status: String,
        expiresAtMs: Long,
        callerUid: String,
        nowMs: Long = System.currentTimeMillis()
    ): LinkVerificationResult {
        if (callerUid.isBlank() || ownerUid.isBlank()) return LinkVerificationResult.NotFound
        return when (status) {
            "revoked" -> LinkVerificationResult.Revoked
            "consumed" -> LinkVerificationResult.AlreadyUsed
            "awaiting_consent" -> LinkVerificationResult.AlreadyUsed
            "pending" -> {
                if (WebsiteLinkCrypto.isExpired(expiresAtMs, nowMs)) {
                    LinkVerificationResult.Expired
                } else if (callerUid == ownerUid) {
                    LinkVerificationResult.SameAccountApproved(ownerUid, ownerDisplayName)
                } else {
                    LinkVerificationResult.RequiresOwnerConsent(ownerUid, ownerDisplayName)
                }
            }
            else -> LinkVerificationResult.NotFound
        }
    }

    fun formatMemoryContext(items: List<AiMemoryItem>, maxItems: Int = 18): String {
        val active = items.filter { it.summary.isNotBlank() }.take(maxItems)
        if (active.isEmpty()) return ""
        return buildString {
            append("[ذاكرة Sham AI الموحدة لهذا الحساب — استخدمها لتحسين التخصيص دون اختلاق معلومات غير موجودة]:\n")
            active.forEachIndexed { index, item ->
                val label = item.memoryKey.ifBlank { item.category }.take(60)
                append("${index + 1}. $label: ${item.summary.trim().take(300)}\n")
            }
        }.trim()
    }

    fun extractRememberFact(prompt: String): String? {
        val trimmed = prompt.trim()
        val prefixes = listOf(
            "تذكر أن ",
            "تذكر ان ",
            "تذكّر أن ",
            "تذكّر ان ",
            "احفظ في ذاكرتك أن ",
            "احفظ في ذاكرتك ",
            "remember that ",
            "remember: "
        )
        val lower = trimmed.lowercase(Locale.US)
        for (prefix in prefixes) {
            if (lower.startsWith(prefix.lowercase(Locale.US))) {
                val fact = trimmed.substring(prefix.length).trim().trimEnd('.', '،')
                if (fact.length in 4..400) return fact
            }
        }
        return null
    }
}

/**
 * Local offline-first queue for AI memory notes authored while offline or signed out.
 */
class PendingAiMemoryStore(private val queueFile: File) {
    fun list(): List<PendingAiMemoryEntry> {
        if (!queueFile.exists()) return emptyList()
        return runCatching {
            val raw = queueFile.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val summary = o.optString("summary").takeIf { it.isNotBlank() } ?: continue
                    add(
                        PendingAiMemoryEntry(
                            id = id,
                            memoryKey = o.optString("memoryKey", "ملاحظة"),
                            summary = summary,
                            category = o.optString("category", "general"),
                            source = o.optString("source", "app"),
                            createdAtMs = o.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun enqueue(entry: PendingAiMemoryEntry) {
        val current = list().filterNot { it.id == entry.id }.toMutableList()
        current.add(0, entry)
        writeAll(current.take(60))
    }

    fun remove(id: String) {
        val updated = list().filterNot { it.id == id }
        writeAll(updated)
    }

    fun clear() {
        runCatching { if (queueFile.exists()) queueFile.delete() }
    }

    private fun writeAll(entries: List<PendingAiMemoryEntry>) {
        runCatching {
            queueFile.parentFile?.mkdirs()
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("memoryKey", e.memoryKey)
                        put("summary", e.summary)
                        put("category", e.category)
                        put("source", e.source)
                        put("createdAtMs", e.createdAtMs)
                    }
                )
            }
            queueFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }
}

class WebsiteLinkRepository(
    private val db: FirebaseFirestore,
    private val pendingStore: PendingAiMemoryStore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        pendingStore = PendingAiMemoryStore(
            File(context.applicationContext.filesDir, "pending_ai_memory.json")
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In required before linking or syncing.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "id_${UUID.randomUUID()}" }

    suspend fun generateLinkCode(ttlMs: Long = WebsiteLinkCrypto.DEFAULT_TTL_MS): Result<GeneratedLinkCode> {
        var docPath = "web_link_codes/unknown"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser!!
            val safeTtl = ttlMs.coerceIn(60_000L, WebsiteLinkCrypto.MAX_TTL_MS - 30_000L)

            // Revoke any earlier pending or awaiting_consent codes owned by this user.
            val prior = db.collection("web_link_codes")
                .whereEqualTo("ownerUid", uid)
                .limit(10)
                .get()
                .await()
            for (doc in prior.documents) {
                val st = doc.getString("status")
                if (st == "pending" || st == "awaiting_consent") {
                    runCatching {
                        doc.reference.update(
                            mapOf(
                                "status" to "revoked",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            val plaintext = WebsiteLinkCrypto.generateCode()
            val codeHash = WebsiteLinkCrypto.sha256Hex(plaintext)
            val expiresAtMs = System.currentTimeMillis() + safeTtl
            val ref = db.collection("web_link_codes").document(codeHash)
            docPath = ref.path

            val displayName = user.displayName?.trim()?.take(80)?.ifBlank { null } ?: "مستخدم شام"
            val photoUrl = user.photoUrl?.toString()?.trim()?.take(500)?.takeIf { it.isNotBlank() }

            val payload = buildMap<String, Any> {
                put("ownerUid", uid)
                put("ownerDisplayName", displayName)
                if (photoUrl != null) put("ownerPhotoUrl", photoUrl)
                put("codeHash", codeHash)
                put("status", "pending")
                put("requiresConsent", false)
                put("createdAt", FieldValue.serverTimestamp())
                put("expiresAt", Timestamp(Date(expiresAtMs)))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.set(payload).await()
            Result.success(GeneratedLinkCode(plaintext, codeHash, expiresAtMs))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun revokeActiveCode(codeHash: String): Result<Unit> {
        if (!WebsiteLinkCrypto.isValidSha256Hex(codeHash)) {
            return Result.failure(IllegalArgumentException("Invalid code hash"))
        }
        val docPath = "web_link_codes/$codeHash"
        return try {
            requireUserId()
            db.collection("web_link_codes").document(codeHash)
                .update(
                    mapOf(
                        "status" to "revoked",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun approveConsentRequest(
        codeHash: String,
        claimedUid: String,
        claimedDisplayName: String?,
        deviceLabel: String?
    ): Result<Unit> {
        if (!WebsiteLinkCrypto.isValidSha256Hex(codeHash)) {
            return Result.failure(IllegalArgumentException("Invalid code hash"))
        }
        var docPath = "web_link_codes/$codeHash"
        return try {
            val uid = requireUserId()
            val codeRef = db.collection("web_link_codes").document(codeHash)
            codeRef.update(
                mapOf(
                    "status" to "consumed",
                    "consumedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val safeSessionId = sanitizeId("web_${claimedUid.take(40)}_${codeHash.take(8)}")
            val sessionRef = db.collection("users").document(uid)
                .collection("linked_web_sessions").document(safeSessionId)
            docPath = sessionRef.path
            sessionRef.set(
                mapOf(
                    "userId" to uid,
                    "sessionId" to safeSessionId,
                    "linkedUid" to claimedUid.take(128),
                    "linkedDisplayName" to (claimedDisplayName?.trim()?.take(80)?.ifBlank { null } ?: "جلسة ويب مرتبطة"),
                    "deviceLabel" to (deviceLabel?.trim()?.take(100)?.ifBlank { null } ?: "متصفح موقع Sham AI"),
                    "codeHash" to codeHash,
                    "status" to "active",
                    "sameAccount" to (claimedUid == uid),
                    "linkedAt" to FieldValue.serverTimestamp(),
                    "lastSyncAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rejectConsentRequest(codeHash: String): Result<Unit> = revokeActiveCode(codeHash)

    fun observeMyCodes(userId: String): Flow<List<WebLinkCodeRecord>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "web_link_codes"
        emitAll(
            db.collection("web_link_codes")
                .whereEqualTo("ownerUid", uid)
                .limit(10)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WebLinkCodeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    fun observeLinkedSessions(userId: String): Flow<List<LinkedWebSession>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "users/$uid/linked_web_sessions"
        emitAll(
            db.collection("users").document(uid)
                .collection("linked_web_sessions")
                .limit(20)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LinkedWebSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastSyncAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun unlinkSession(sessionId: String): Result<Unit> {
        val safeId = sanitizeId(sessionId)
        var docPath = "users/unknown/linked_web_sessions/$safeId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("linked_web_sessions").document(safeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unlinkAllSessions(): Result<Int> {
        return try {
            val uid = requireUserId()
            val snap = db.collection("users").document(uid)
                .collection("linked_web_sessions")
                .limit(20)
                .get()
                .await()
            var count = 0
            for (doc in snap.documents) {
                doc.reference.delete().await()
                count++
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/me/linked_web_sessions")
            Result.failure(e)
        }
    }

    suspend fun touchSessionsLastSync(userId: String) {
        val uid = auth.currentUser?.uid ?: return
        if (uid != userId) return
        try {
            val snap = db.collection("users").document(uid)
                .collection("linked_web_sessions")
                .limit(20)
                .get()
                .await()
            for (doc in snap.documents) {
                if (doc.getString("status") == "active") {
                    runCatching {
                        doc.reference.update("lastSyncAt", FieldValue.serverTimestamp()).await()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/linked_web_sessions")
        }
    }

    // --- Unified Sham AI Memory (offline-first queue + Firestore sync) ---

    suspend fun listPendingMemory(): List<AiMemoryItem> = withContext(Dispatchers.IO) {
        pendingStore.list().map {
            AiMemoryItem(
                id = it.id,
                userId = auth.currentUser?.uid.orEmpty(),
                memoryKey = it.memoryKey,
                summary = it.summary,
                category = it.category,
                source = it.source,
                pendingUpload = true
            )
        }
    }

    suspend fun saveAiMemory(
        memoryKey: String,
        summary: String,
        category: String = "general",
        source: String = "app",
        isOnline: Boolean = true
    ): Result<Boolean> {
        val cleanKey = memoryKey.trim().take(80).ifBlank { "معلومة" }
        val cleanSummary = summary.trim().take(600)
        if (cleanSummary.isBlank()) return Result.failure(IllegalArgumentException("Empty memory summary"))
        val cleanCategory = category.trim().take(40).ifBlank { "general" }
        val cleanSource = if (source in setOf("app", "web", "auto")) source else "app"
        val entryId = "mem_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || !isOnline) {
            withContext(Dispatchers.IO) {
                pendingStore.enqueue(
                    PendingAiMemoryEntry(entryId, cleanKey, cleanSummary, cleanCategory, cleanSource, System.currentTimeMillis())
                )
            }
            return Result.success(false) // queued offline
        }

        val docPath = "users/$uid/ai_memory/$entryId"
        return try {
            db.collection("users").document(uid)
                .collection("ai_memory").document(entryId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "memoryKey" to cleanKey,
                        "summary" to cleanSummary,
                        "category" to cleanCategory,
                        "source" to cleanSource,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            withContext(Dispatchers.IO) {
                pendingStore.enqueue(
                    PendingAiMemoryEntry(entryId, cleanKey, cleanSummary, cleanCategory, cleanSource, System.currentTimeMillis())
                )
            }
            Result.success(false)
        }
    }

    suspend fun flushPendingMemoryQueue(userId: String): Int {
        val uid = auth.currentUser?.uid ?: return 0
        if (uid != userId) return 0
        val pending = withContext(Dispatchers.IO) { pendingStore.list() }
        if (pending.isEmpty()) return 0
        var flushed = 0
        for (item in pending) {
            try {
                val safeId = sanitizeId(item.id)
                db.collection("users").document(uid)
                    .collection("ai_memory").document(safeId)
                    .set(
                        mapOf(
                            "userId" to uid,
                            "memoryKey" to item.memoryKey.take(80).ifBlank { "معلومة" },
                            "summary" to item.summary.take(600),
                            "category" to item.category.take(40).ifBlank { "general" },
                            "source" to if (item.source in setOf("app", "web", "auto")) item.source else "app",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
                withContext(Dispatchers.IO) { pendingStore.remove(item.id) }
                flushed++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, "users/$uid/ai_memory/${item.id}")
            }
        }
        return flushed
    }

    suspend fun listAiMemory(userId: String): List<AiMemoryItem> {
        val pending = listPendingMemory()
        val uid = auth.currentUser?.uid ?: return pending
        if (uid != userId) return pending
        return try {
            val snap = db.collection("users").document(uid)
                .collection("ai_memory")
                .limit(50)
                .get()
                .await()
            val remote = snap.documents.mapNotNull { doc ->
                val dto = doc.toObject(AiMemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                dto?.copy(id = doc.id, pendingUpload = false)
            }.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            val remoteIds = remote.map { it.id }.toSet()
            pending.filterNot { it.id in remoteIds } + remote
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users/$uid/ai_memory")
            pending
        }
    }

    suspend fun deleteAiMemory(memoryId: String): Result<Unit> {
        withContext(Dispatchers.IO) { pendingStore.remove(memoryId) }
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val safeId = sanitizeId(memoryId)
        val path = "users/$uid/ai_memory/$safeId"
        return try {
            db.collection("users").document(uid)
                .collection("ai_memory").document(safeId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncFavorites(itemType: String, itemIds: List<String>): Result<Unit> {
        val safeType = if (itemType in setOf("fonts", "effects", "templates", "places", "chats")) {
            itemType
        } else {
            return Result.failure(IllegalArgumentException("Unsupported favorite type"))
        }
        var path = "users/unknown/synced_favorites/$safeType"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("synced_favorites").document(safeType)
            path = ref.path
            val cleaned = itemIds.mapNotNull { it.trim().take(100).takeIf(String::isNotBlank) }
                .distinct()
                .take(200)
            ref.set(
                mapOf(
                    "userId" to uid,
                    "itemType" to safeType,
                    "itemIds" to cleaned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
