package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        NoteEntity::class,
        ReminderEntity::class,
        ExpenseEntity::class,
        PasswordEntryEntity::class,
        ClipboardEntryEntity::class,
        BrowserBookmarkEntity::class,
        BrowserHistoryEntity::class,
        MerchantProductEntity::class,
        MerchantSaleEntity::class,
        MerchantDebtEntity::class,
        AuditLogEntity::class,
        SocialConnectionEntity::class,
        SocialPostEntity::class,
        SyncedContactEntity::class,
        ReleaseRecordEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class ShamDatabase : RoomDatabase() {
    abstract fun shamDao(): ShamDao

    companion object {
        @Volatile
        private var INSTANCE: ShamDatabase? = null

        @Volatile
        private var INSTANCE_DIR: String? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE social_connections ADD COLUMN encryptedAccessToken TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE social_connections ADD COLUMN oauthStatus TEXT NOT NULL DEFAULT 'disconnected'")
                db.execSQL("ALTER TABLE social_connections ADD COLUMN scopes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE social_connections ADD COLUMN tokenExpiresAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS social_posts (
                        id TEXT NOT NULL PRIMARY KEY,
                        platformId TEXT NOT NULL,
                        platformName TEXT NOT NULL,
                        caption TEXT NOT NULL,
                        mediaUri TEXT NOT NULL,
                        status TEXT NOT NULL,
                        scheduledAtMillis INTEGER NOT NULL,
                        remotePostId TEXT NOT NULL,
                        errorMessage TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS favorite_places")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS synced_contacts (
                        id TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        rawPhone TEXT NOT NULL,
                        normalizedPhone TEXT NOT NULL,
                        phoneHash TEXT NOT NULL,
                        matchedUid TEXT,
                        matchedDisplayName TEXT,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS verification_requests (
                        requestId TEXT NOT NULL PRIMARY KEY,
                        userScopeKey TEXT NOT NULL,
                        purpose TEXT NOT NULL,
                        channel TEXT NOT NULL,
                        destinationMasked TEXT NOT NULL,
                        destinationHash TEXT NOT NULL,
                        status TEXT NOT NULL,
                        otpAgentDispatchId TEXT NOT NULL,
                        deliveryMessage TEXT NOT NULL,
                        attemptsUsed INTEGER NOT NULL,
                        maxAttempts INTEGER NOT NULL,
                        ttlSeconds INTEGER NOT NULL,
                        resendCooldownSeconds INTEGER NOT NULL,
                        resendCount INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        expiresAtMillis INTEGER NOT NULL,
                        lastAttemptAtMillis INTEGER NOT NULL,
                        verifiedAtMillis INTEGER NOT NULL,
                        consumed INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_verification_requests_userScopeKey ON verification_requests(userScopeKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_verification_requests_status ON verification_requests(status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_verification_requests_createdAtMillis ON verification_requests(createdAtMillis)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS verification_requests")
                db.execSQL("ALTER TABLE conversations ADD COLUMN ownerScopeKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_conversations_ownerScopeKey ON conversations(ownerScopeKey)")
            }
        }

        fun getInstance(context: Context): ShamDatabase {
            val appCtx = context.applicationContext
            val dir = runCatching { appCtx.filesDir.canonicalPath }.getOrElse { appCtx.filesDir.absolutePath }
            val existing = INSTANCE
            if (existing != null && INSTANCE_DIR == dir) {
                return existing
            }
            return synchronized(this) {
                val again = INSTANCE
                if (again != null && INSTANCE_DIR == dir) {
                    again
                } else {
                    Room.databaseBuilder(
                        appCtx,
                        ShamDatabase::class.java,
                        "sham_ai_local.db"
                    ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                        .fallbackToDestructiveMigration(true)
                        .build()
                        .also {
                            INSTANCE = it
                            INSTANCE_DIR = dir
                        }
                }
            }
        }
    }
}
