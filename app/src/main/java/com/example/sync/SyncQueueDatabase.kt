package com.example.sync

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

object SyncItemStatus {
    const val PENDING = "PENDING"
    const val SYNCING = "SYNCING"
    const val FAILED = "FAILED"
    const val DONE = "DONE"
}

@Entity(tableName = "sync_queue_items")
data class SyncQueueItemEntity(
    @PrimaryKey val idempotencyKey: String,
    val operationType: String,
    val payloadJson: String,
    val status: String = SyncItemStatus.PENDING,
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue_items WHERE status != 'DONE' ORDER BY createdAtMs ASC")
    fun observeActive(): Flow<List<SyncQueueItemEntity>>

    @Query("SELECT * FROM sync_queue_items WHERE status IN ('PENDING', 'SYNCING') ORDER BY createdAtMs ASC")
    suspend fun getPending(): List<SyncQueueItemEntity>

    @Query("SELECT * FROM sync_queue_items WHERE status = 'FAILED' ORDER BY updatedAtMs ASC")
    suspend fun getFailed(): List<SyncQueueItemEntity>

    @Query("SELECT * FROM sync_queue_items ORDER BY createdAtMs ASC")
    suspend fun getAll(): List<SyncQueueItemEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: SyncQueueItemEntity): Long

    @Update
    suspend fun update(item: SyncQueueItemEntity)

    @Query("UPDATE sync_queue_items SET status = 'PENDING', updatedAtMs = :now WHERE status = 'FAILED'")
    suspend fun requeueAllFailed(now: Long)

    @Query("DELETE FROM sync_queue_items WHERE status = 'DONE'")
    suspend fun purgeDone()
}

@Database(
    entities = [SyncQueueItemEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SyncQueueDatabase : RoomDatabase() {
    abstract fun dao(): SyncQueueDao

    companion object {
        private const val DB_NAME = "sham_sync_queue.db"

        @Volatile
        private var instance: SyncQueueDatabase? = null

        fun getInstance(context: Context): SyncQueueDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SyncQueueDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
    }
}
