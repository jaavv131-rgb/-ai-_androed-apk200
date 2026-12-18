package com.example.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SmartStorageDao {
    @Query("SELECT * FROM smart_storage_modules ORDER BY categoryKey ASC, titleAr ASC")
    fun observeModules(): Flow<List<SmartStorageModuleEntity>>

    @Query("SELECT * FROM smart_storage_modules ORDER BY categoryKey ASC, titleAr ASC")
    suspend fun getAllModules(): List<SmartStorageModuleEntity>

    @Query("SELECT * FROM smart_storage_modules WHERE id = :id LIMIT 1")
    suspend fun getModule(id: String): SmartStorageModuleEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertModulesIgnore(items: List<SmartStorageModuleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModule(item: SmartStorageModuleEntity)

    @Update
    suspend fun updateModule(item: SmartStorageModuleEntity)

    @Query("SELECT * FROM smart_storage_blobs WHERE sha256 = :sha256 LIMIT 1")
    suspend fun getBlob(sha256: String): BlobRefEntity?

    @Query("SELECT * FROM smart_storage_blobs")
    suspend fun getAllBlobs(): List<BlobRefEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlob(blob: BlobRefEntity)

    @Query("DELETE FROM smart_storage_blobs WHERE sha256 = :sha256")
    suspend fun deleteBlob(sha256: String)
}

@Database(
    entities = [SmartStorageModuleEntity::class, BlobRefEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SmartStorageDatabase : RoomDatabase() {
    abstract fun dao(): SmartStorageDao

    companion object {
        private const val DB_NAME = "sham_smart_storage.db"

        @Volatile
        private var instance: SmartStorageDatabase? = null

        fun getInstance(context: Context): SmartStorageDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartStorageDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
    }
}
