package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val modelTier: String,
    val lastPreview: String,
    val messageCount: Int = 0,
    val syncedToCloud: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String, // "user" or "model"
    val content: String,
    val modelUsed: String,
    val attachmentSummary: String? = null,
    val sourcesText: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val category: String = "عام",
    val syncedToCloud: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey val id: String,
    val title: String,
    val triggerAtMillis: Long,
    val alarmEnabled: Boolean = true,
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val title: String,
    val amount: Double,
    val currency: String = "ل.س",
    val category: String = "شخصي",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "password_vault")
data class PasswordEntryEntity(
    @PrimaryKey val id: String,
    val serviceName: String,
    val username: String,
    val encryptedSecret: String,
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "clipboard_items")
data class ClipboardEntryEntity(
    @PrimaryKey val id: String,
    val content: String,
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "browser_bookmarks")
data class BrowserBookmarkEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "browser_history")
data class BrowserHistoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "merchant_products")
data class MerchantProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val barcode: String,
    val buyPrice: Double,
    val sellPrice: Double,
    val stockQuantity: Int,
    val category: String = "عام",
    val syncedToCloud: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "merchant_sales")
data class MerchantSaleEntity(
    @PrimaryKey val id: String,
    val invoiceNumber: String,
    val itemsSummary: String,
    val totalAmount: Double,
    val profitAmount: Double,
    val customerName: String = "زبون نقدي",
    val paidOnCredit: Boolean = false,
    val syncedToCloud: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "merchant_debts")
data class MerchantDebtEntity(
    @PrimaryKey val id: String,
    val partyName: String,
    val partyType: String, // "customer" or "supplier"
    val amount: Double,
    val phone: String = "",
    val note: String = "",
    val settled: Boolean = false,
    val syncedToCloud: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val category: String, // "privacy", "command", "update", "social"
    val actionTitle: String,
    val details: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "social_connections")
data class SocialConnectionEntity(
    @PrimaryKey val platformId: String,
    val platformName: String,
    val connectedAccount: String = "",
    val connected: Boolean = false,
    val draftText: String = "",
    val encryptedAccessToken: String = "",
    val oauthStatus: String = "disconnected", // disconnected | oauth_ready | token_active | share_fallback
    val scopes: String = "",
    val tokenExpiresAt: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "social_posts")
data class SocialPostEntity(
    @PrimaryKey val id: String,
    val platformId: String,
    val platformName: String,
    val caption: String,
    val mediaUri: String = "",
    val status: String = "draft", // draft | scheduled | published | external_share | failed
    val scheduledAtMillis: Long = 0L,
    val remotePostId: String = "",
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "synced_contacts")
data class SyncedContactEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val rawPhone: String,
    val normalizedPhone: String,
    val phoneHash: String,
    val matchedUid: String? = null,
    val matchedDisplayName: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "release_records")
data class ReleaseRecordEntity(
    @PrimaryKey val id: String,
    val versionName: String,
    val versionCode: Int,
    val changelog: String,
    val sha256Checksum: String,
    val downloadUrl: String = "",
    val localApkPath: String = "",
    val signatureVerified: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "verification_requests",
    indices = [Index("userScopeKey"), Index("status"), Index("createdAtMillis")]
)
data class VerificationRequestEntity(
    @PrimaryKey val requestId: String,
    val userScopeKey: String,
    val purpose: String, // SIGN_UP, SIGN_IN, LINK_PHONE, LINK_EMAIL
    val channel: String, // SMS, WHATSAPP, EMAIL
    val destinationMasked: String,
    val destinationHash: String,
    val status: String, // PENDING_DISPATCH, DISPATCHED, DELIVERED, VERIFYING, VERIFIED, FAILED, EXPIRED, CANCELLED, LOCKED_OUT, SUPERSEDED
    val otpAgentDispatchId: String = "",
    val deliveryMessage: String = "",
    val attemptsUsed: Int = 0,
    val maxAttempts: Int = 5,
    val ttlSeconds: Int = 300,
    val resendCooldownSeconds: Int = 60,
    val resendCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val expiresAtMillis: Long = System.currentTimeMillis() + 300_000L,
    val lastAttemptAtMillis: Long = 0L,
    val verifiedAtMillis: Long = 0L,
    val consumed: Boolean = false
)

