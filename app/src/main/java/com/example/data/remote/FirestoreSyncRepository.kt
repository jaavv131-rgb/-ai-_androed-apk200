package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.ConversationEntity
import com.example.data.local.MerchantDebtEntity
import com.example.data.local.MerchantProductEntity
import com.example.data.local.MerchantSaleEntity
import com.example.data.local.MessageEntity
import com.example.data.local.NoteEntity
import com.example.data.local.ShamSettingsState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In required before accessing Firestore.")
    }

    private fun sanitizeDocId(rawId: String): String {
        val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return cleaned.take(120).ifBlank { "doc_${System.currentTimeMillis()}" }
    }

    fun observeProfile(userId: String): Flow<UserProfileDto?> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(UserProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeConversations(userId: String): Flow<List<SyncedConversationDto>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "users/$uid/conversations"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .limit(50)
                .snapshots()
                .map { snap -> snap.toObjects(SyncedConversationDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncUserProfile(displayName: String, email: String?, settings: ShamSettingsState): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            val safeName = displayName.trim().take(80).ifBlank { "مستخدم شام" }
            val safeEmail = email?.trim()?.take(120)?.takeIf { it.isNotBlank() }
            val safePhotoUrl = auth.currentUser?.photoUrl?.toString()?.trim()?.take(500)?.takeIf { it.isNotBlank() }

            if (!existing.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", safeName)
                    if (safeEmail != null) put("email", safeEmail)
                    if (safePhotoUrl != null) put("photoUrl", safePhotoUrl)
                    put("phoneVerified", false)
                    put("hideNotificationPreview", settings.hideNotificationPreview)
                    put("fontFamilyKey", settings.typography.selectedFont.key)
                    put("fontScale", settings.typography.fontScale.toDouble().coerceIn(0.8, 1.6))
                    put("fontWeightLevel", settings.typography.fontWeightLevel.coerceIn(300, 800))
                    put("preferredModel", settings.selectedModelKey.take(40).ifBlank { "SHAM" })
                    put("merchantModeEnabled", settings.merchantModeEnabled)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("displayName", safeName)
                    if (safeEmail != null) put("email", safeEmail)
                    if (safePhotoUrl != null) put("photoUrl", safePhotoUrl)
                    put("hideNotificationPreview", settings.hideNotificationPreview)
                    put("fontFamilyKey", settings.typography.selectedFont.key)
                    put("fontScale", settings.typography.fontScale.toDouble().coerceIn(0.8, 1.6))
                    put("fontWeightLevel", settings.typography.fontWeightLevel.coerceIn(300, 800))
                    put("preferredModel", settings.selectedModelKey.take(40).ifBlank { "SHAM" })
                    put("merchantModeEnabled", settings.merchantModeEnabled)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncConversation(conversation: ConversationEntity, messages: List<MessageEntity>): Result<Unit> {
        var docPath = "users/unknown/conversations"
        return try {
            val uid = requireUserId()
            val convId = sanitizeDocId(conversation.id)
            val convRef = db.collection("users").document(uid).collection("conversations").document(convId)
            docPath = convRef.path
            val existing = convRef.get().await()

            if (!existing.exists()) {
                convRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to conversation.title.take(160).ifBlank { "محادثة" },
                        "modelTier" to conversation.modelTier.take(40).ifBlank { "SHAM" },
                        "lastMessagePreview" to conversation.lastPreview.take(300),
                        "messageCount" to messages.size.coerceIn(0, 50000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                convRef.update(
                    mapOf(
                        "title" to conversation.title.take(160).ifBlank { "محادثة" },
                        "modelTier" to conversation.modelTier.take(40).ifBlank { "SHAM" },
                        "lastMessagePreview" to conversation.lastPreview.take(300),
                        "messageCount" to messages.size.coerceIn(0, 50000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            messages.takeLast(40).forEach { msg ->
                val msgId = sanitizeDocId(msg.id)
                val msgRef = convRef.collection("messages").document(msgId)
                if (!msgRef.get().await().exists()) {
                    msgRef.set(
                        mapOf(
                            "userId" to uid,
                            "role" to if (msg.role == "model") "model" else "user",
                            "content" to msg.content.take(20000).ifBlank { "..." },
                            "modelUsed" to msg.modelUsed.take(50).ifBlank { "SHAM" },
                            "hasAttachment" to (msg.attachmentSummary != null),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun pullRemoteConversations(userId: String): List<Pair<SyncedConversationDto, List<SyncedMessageDto>>> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        if (uid != userId) return emptyList()
        val path = "users/$uid/conversations"
        return try {
            val convSnap = db.collection("users").document(uid)
                .collection("conversations")
                .limit(40)
                .get()
                .await()
            val results = mutableListOf<Pair<SyncedConversationDto, List<SyncedMessageDto>>>()
            for (doc in convSnap.documents) {
                val conv = doc.toObject(SyncedConversationDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: continue
                val msgSnap = doc.reference.collection("messages")
                    .limit(60)
                    .get()
                    .await()
                val msgs = msgSnap.toObjects(SyncedMessageDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                results.add(conv to msgs)
            }
            results
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    suspend fun syncNote(note: NoteEntity): Result<Unit> {
        var docPath = "users/unknown/notes"
        return try {
            val uid = requireUserId()
            val noteId = sanitizeDocId(note.id)
            val noteRef = db.collection("users").document(uid).collection("notes").document(noteId)
            docPath = noteRef.path
            val existing = noteRef.get().await()
            if (!existing.exists()) {
                noteRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to note.title.take(150).ifBlank { "ملاحظة" },
                        "body" to note.body.take(10000),
                        "category" to note.category.take(40).ifBlank { "عام" },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                noteRef.update(
                    mapOf(
                        "title" to note.title.take(150).ifBlank { "ملاحظة" },
                        "body" to note.body.take(10000),
                        "category" to note.category.take(40).ifBlank { "عام" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncMerchantProduct(product: MerchantProductEntity): Result<Unit> =
        syncMerchantRecord(
            id = "prod_${product.id}",
            recordType = "product",
            title = product.name,
            amount = product.sellPrice,
            quantity = product.stockQuantity,
            barcode = product.barcode.takeIf { it.isNotBlank() },
            category = product.category.takeIf { it.isNotBlank() },
            settled = true
        )

    suspend fun syncMerchantSale(sale: MerchantSaleEntity): Result<Unit> =
        syncMerchantRecord(
            id = "sale_${sale.id}",
            recordType = "sale",
            title = "${sale.invoiceNumber} - ${sale.customerName}",
            amount = sale.totalAmount,
            quantity = 1,
            barcode = null,
            category = sale.itemsSummary.take(60),
            settled = !sale.paidOnCredit
        )

    suspend fun syncMerchantDebt(debt: MerchantDebtEntity): Result<Unit> =
        syncMerchantRecord(
            id = "debt_${debt.id}",
            recordType = if (debt.partyType == "supplier") "supplier" else "debt",
            title = debt.partyName,
            amount = debt.amount,
            quantity = 1,
            barcode = null,
            category = debt.note.take(60).takeIf { it.isNotBlank() },
            settled = debt.settled
        )

    private suspend fun syncMerchantRecord(
        id: String,
        recordType: String,
        title: String,
        amount: Double,
        quantity: Int,
        barcode: String?,
        category: String?,
        settled: Boolean
    ): Result<Unit> {
        var docPath = "users/unknown/merchant_records"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(id)
            val ref = db.collection("users").document(uid).collection("merchant_records").document(safeId)
            docPath = ref.path
            val existing = ref.get().await()
            val safeTitle = title.take(160).ifBlank { "سجل تجاري" }
            val safeBarcode = barcode?.take(80)?.takeIf { it.isNotBlank() }
            val safeCategory = category?.take(60)?.takeIf { it.isNotBlank() }

            if (!existing.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("recordType", recordType)
                    put("title", safeTitle)
                    put("amount", amount.coerceIn(-1_000_000_000.0, 1_000_000_000.0))
                    put("quantity", quantity.coerceIn(0, 10_000_000))
                    if (safeBarcode != null) put("barcode", safeBarcode)
                    if (safeCategory != null) put("category", safeCategory)
                    put("settled", settled)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("recordType", recordType)
                    put("title", safeTitle)
                    put("amount", amount.coerceIn(-1_000_000_000.0, 1_000_000_000.0))
                    put("quantity", quantity.coerceIn(0, 10_000_000))
                    if (safeBarcode != null) put("barcode", safeBarcode)
                    if (safeCategory != null) put("category", safeCategory)
                    put("settled", settled)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
