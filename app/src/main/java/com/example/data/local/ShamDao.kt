package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ShamDao {
    // Conversations & Messages
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE title LIKE '%' || :query || '%' OR lastPreview LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun searchConversations(query: String): Flow<List<ConversationEntity>>

    @Upsert
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversationOnce(id: String): ConversationEntity?

    @Query("UPDATE conversations SET syncedToCloud = :synced WHERE id = :id")
    suspend fun markConversationSynced(id: String, synced: Boolean)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    suspend fun getMessagesOnce(conversationId: String): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Transaction
    suspend fun saveMessageWithConversation(conversation: ConversationEntity, message: MessageEntity) {
        upsertConversation(conversation)
        upsertMessage(message)
    }

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: String)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND createdAt > :afterTime")
    suspend fun deleteMessagesAfter(conversationId: String, afterTime: Long)

    // Notes
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: String)

    // Reminders & Alarms
    @Query("SELECT * FROM reminders ORDER BY triggerAtMillis ASC")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: String)

    // Expenses
    @Query("SELECT * FROM expenses ORDER BY createdAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: String)

    // Password Vault
    @Query("SELECT * FROM password_vault ORDER BY updatedAt DESC")
    fun observePasswords(): Flow<List<PasswordEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPassword(entry: PasswordEntryEntity)

    @Query("DELETE FROM password_vault WHERE id = :id")
    suspend fun deletePassword(id: String)

    // Clipboard
    @Query("SELECT * FROM clipboard_items ORDER BY pinned DESC, createdAt DESC")
    fun observeClipboard(): Flow<List<ClipboardEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClipboard(entry: ClipboardEntryEntity)

    @Query("DELETE FROM clipboard_items WHERE id = :id")
    suspend fun deleteClipboard(id: String)

    // Browser Bookmarks & History
    @Query("SELECT * FROM browser_bookmarks ORDER BY createdAt DESC")
    fun observeBookmarks(): Flow<List<BrowserBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: BrowserBookmarkEntity)

    @Query("DELETE FROM browser_bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: String)

    @Query("SELECT * FROM browser_history ORDER BY visitedAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<BrowserHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(history: BrowserHistoryEntity)

    @Query("DELETE FROM browser_history")
    suspend fun clearHistory()

    // Merchant Mode
    @Query("SELECT * FROM merchant_products ORDER BY updatedAt DESC")
    fun observeMerchantProducts(): Flow<List<MerchantProductEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantProduct(product: MerchantProductEntity)

    @Query("DELETE FROM merchant_products WHERE id = :id")
    suspend fun deleteMerchantProduct(id: String)

    @Query("SELECT * FROM merchant_sales ORDER BY createdAt DESC")
    fun observeMerchantSales(): Flow<List<MerchantSaleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantSale(sale: MerchantSaleEntity)

    @Query("SELECT * FROM merchant_debts ORDER BY settled ASC, updatedAt DESC")
    fun observeMerchantDebts(): Flow<List<MerchantDebtEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantDebt(debt: MerchantDebtEntity)

    @Query("DELETE FROM merchant_debts WHERE id = :id")
    suspend fun deleteMerchantDebt(id: String)

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 200")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogs()

    // Social Connections & Posts
    @Query("SELECT * FROM social_connections ORDER BY platformName ASC")
    fun observeSocialConnections(): Flow<List<SocialConnectionEntity>>

    @Query("SELECT * FROM social_connections WHERE platformId = :platformId LIMIT 1")
    suspend fun getSocialConnectionOnce(platformId: String): SocialConnectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSocialConnection(conn: SocialConnectionEntity)

    @Query("SELECT * FROM social_posts ORDER BY updatedAt DESC")
    fun observeSocialPosts(): Flow<List<SocialPostEntity>>

    @Query("SELECT * FROM social_posts WHERE id = :id LIMIT 1")
    suspend fun getSocialPostOnce(id: String): SocialPostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSocialPost(post: SocialPostEntity)

    @Query("DELETE FROM social_posts WHERE id = :id")
    suspend fun deleteSocialPost(id: String)

    // Synced Device Contacts (cleared completely if user disables sync)
    @Query("SELECT * FROM synced_contacts ORDER BY matchedUid IS NULL, displayName ASC")
    fun observeSyncedContacts(): Flow<List<SyncedContactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncedContacts(contacts: List<SyncedContactEntity>)

    @Query("DELETE FROM synced_contacts")
    suspend fun clearSyncedContacts()

    // Updates & Releases
    @Query("SELECT * FROM release_records ORDER BY versionCode DESC")
    fun observeReleases(): Flow<List<ReleaseRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRelease(release: ReleaseRecordEntity)

    @Query("DELETE FROM release_records WHERE id = :id")
    suspend fun deleteRelease(id: String)

    // Full Privacy Wipe
    @Query("DELETE FROM conversations")
    suspend fun wipeConversations()

    @Query("DELETE FROM notes")
    suspend fun wipeNotes()

    @Query("DELETE FROM reminders")
    suspend fun wipeReminders()

    @Query("DELETE FROM expenses")
    suspend fun wipeExpenses()

    @Query("DELETE FROM password_vault")
    suspend fun wipePasswords()

    @Query("DELETE FROM clipboard_items")
    suspend fun wipeClipboard()

    // Sham Verification Agent Requests (no plaintext OTPs stored)
    @Query("SELECT * FROM verification_requests ORDER BY createdAtMillis DESC LIMIT 50")
    fun observeVerificationRequests(): Flow<List<VerificationRequestEntity>>

    @Query("SELECT * FROM verification_requests WHERE requestId = :requestId LIMIT 1")
    suspend fun getVerificationRequestOnce(requestId: String): VerificationRequestEntity?

    @Upsert
    suspend fun upsertVerificationRequest(request: VerificationRequestEntity)

    @Query(
        "UPDATE verification_requests SET status = 'SUPERSEDED', deliveryMessage = 'تم استبدال الطلب بطلب أحدث' " +
            "WHERE userScopeKey = :userScopeKey AND requestId != :exceptRequestId " +
            "AND status IN ('PENDING_DISPATCH', 'DISPATCHED', 'DELIVERED')"
    )
    suspend fun supersedeOpenRequestsForScope(userScopeKey: String, exceptRequestId: String)

    @Query(
        "UPDATE verification_requests SET status = 'EXPIRED', deliveryMessage = 'انتهت صلاحية طلب التحقق' " +
            "WHERE expiresAtMillis <= :nowMillis AND consumed = 0 " +
            "AND status IN ('PENDING_DISPATCH', 'DISPATCHED', 'DELIVERED', 'VERIFYING')"
    )
    suspend fun expireElapsedRequests(nowMillis: Long)

    @Query("DELETE FROM verification_requests")
    suspend fun clearVerificationRequests()
}

