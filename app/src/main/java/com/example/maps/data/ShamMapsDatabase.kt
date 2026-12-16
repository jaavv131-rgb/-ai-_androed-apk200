package com.example.maps.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(
    tableName = "saved_map_places",
    indices = [Index("isFavorite"), Index("isPin"), Index("updatedAt")]
)
data class SavedMapPlaceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val address: String = "",
    val categoryKey: String = "",
    val isFavorite: Boolean = false,
    val isPin: Boolean = false,
    val phone: String = "",
    val openingHours: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "map_search_history",
    indices = [Index("timestamp")]
)
data class MapSearchHistoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val query: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val resultLabel: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "map_nav_history",
    indices = [Index("timestamp")]
)
data class MapNavHistoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val originLabel: String,
    val originLat: Double,
    val originLng: Double,
    val destLabel: String,
    val destLat: Double,
    val destLng: Double,
    val stopsJson: String = "[]",
    val travelMode: String,
    val distanceMeters: Long,
    val durationSeconds: Long,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "offline_map_regions",
    indices = [Index("createdAt")]
)
data class OfflineMapRegionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val minLat: Double,
    val minLng: Double,
    val maxLat: Double,
    val maxLng: Double,
    val minZoom: Int,
    val maxZoom: Int,
    val styleKey: String,
    val tileCount: Int = 0,
    val downloadedTiles: Int = 0,
    val sizeBytes: Long = 0L,
    val placesCount: Int = 0,
    val roadNodesCount: Int = 0,
    val roadWaysCount: Int = 0,
    val status: String = "DOWNLOADING", // DOWNLOADING | READY | FAILED
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_osm_places",
    indices = [Index("regionId"), Index("categoryKey"), Index("latitude", "longitude")]
)
data class CachedOsmPlaceEntity(
    @PrimaryKey val id: String,
    val regionId: String,
    val name: String,
    val nameAr: String = "",
    val address: String = "",
    val categoryKey: String = "",
    val latitude: Double,
    val longitude: Double,
    val phone: String = "",
    val openingHours: String = "",
    val website: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_map_routes",
    indices = [Index("cacheKey", "modeKey"), Index("updatedAt")]
)
data class CachedMapRouteEntity(
    @PrimaryKey val id: String,
    val cacheKey: String,
    val modeKey: String,
    val routeJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface ShamMapsDao {
    // Favorites & Dropped Pins
    @Query("SELECT * FROM saved_map_places WHERE isFavorite = 1 ORDER BY updatedAt DESC")
    fun observeFavorites(): Flow<List<SavedMapPlaceEntity>>

    @Query("SELECT * FROM saved_map_places WHERE isPin = 1 ORDER BY updatedAt DESC")
    fun observePins(): Flow<List<SavedMapPlaceEntity>>

    @Query("SELECT * FROM saved_map_places ORDER BY updatedAt DESC")
    suspend fun getAllSavedPlaces(): List<SavedMapPlaceEntity>

    @Query(
        "SELECT * FROM saved_map_places " +
            "WHERE ABS(latitude - :lat) < :eps AND ABS(longitude - :lng) < :eps LIMIT 1"
    )
    suspend fun findSavedNear(lat: Double, lng: Double, eps: Double = 0.00035): SavedMapPlaceEntity?

    @Query("SELECT * FROM saved_map_places WHERE label LIKE :pattern OR address LIKE :pattern OR note LIKE :pattern ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun searchSavedPlaces(pattern: String, limit: Int = 15): List<SavedMapPlaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedPlace(entity: SavedMapPlaceEntity)

    @Query("DELETE FROM saved_map_places WHERE id = :id")
    suspend fun deleteSavedPlace(id: String)

    // Search History
    @Query("SELECT * FROM map_search_history ORDER BY timestamp DESC LIMIT 40")
    fun observeSearchHistory(): Flow<List<MapSearchHistoryEntity>>

    @Query("DELETE FROM map_search_history WHERE LOWER(query) = LOWER(:query)")
    suspend fun deleteSearchHistoryByQuery(query: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSearchHistory(entity: MapSearchHistoryEntity)

    @Query("DELETE FROM map_search_history WHERE id = :id")
    suspend fun deleteSearchHistoryById(id: String)

    @Query("DELETE FROM map_search_history")
    suspend fun clearSearchHistory()

    // Navigation History
    @Query("SELECT * FROM map_nav_history ORDER BY timestamp DESC LIMIT 50")
    fun observeNavHistory(): Flow<List<MapNavHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNavHistory(entity: MapNavHistoryEntity)

    @Query("DELETE FROM map_nav_history WHERE id = :id")
    suspend fun deleteNavHistoryById(id: String)

    @Query("DELETE FROM map_nav_history")
    suspend fun clearNavHistory()

    // Offline Map Regions
    @Query("SELECT * FROM offline_map_regions ORDER BY createdAt DESC")
    fun observeOfflineRegions(): Flow<List<OfflineMapRegionEntity>>

    @Query("SELECT * FROM offline_map_regions WHERE status = 'READY' ORDER BY createdAt DESC")
    suspend fun getReadyOfflineRegions(): List<OfflineMapRegionEntity>

    @Query("SELECT * FROM offline_map_regions WHERE id = :id LIMIT 1")
    suspend fun getOfflineRegion(id: String): OfflineMapRegionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineRegion(region: OfflineMapRegionEntity)

    @Query("DELETE FROM offline_map_regions WHERE id = :id")
    suspend fun deleteOfflineRegion(id: String)

    // Cached OSM Places & Streets
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedPlaces(places: List<CachedOsmPlaceEntity>)

    @Query("DELETE FROM cached_osm_places WHERE regionId = :regionId")
    suspend fun deleteCachedPlacesForRegion(regionId: String)

    @Query(
        "SELECT * FROM cached_osm_places " +
            "WHERE name LIKE :pattern OR nameAr LIKE :pattern OR address LIKE :pattern " +
            "ORDER BY updatedAt DESC LIMIT :limit"
    )
    suspend fun searchCachedPlaces(pattern: String, limit: Int = 20): List<CachedOsmPlaceEntity>

    @Query(
        "SELECT * FROM cached_osm_places " +
            "WHERE categoryKey = :categoryKey " +
            "AND latitude BETWEEN :minLat AND :maxLat " +
            "AND longitude BETWEEN :minLng AND :maxLng " +
            "LIMIT :limit"
    )
    suspend fun queryCachedCategoryInBounds(
        categoryKey: String,
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double,
        limit: Int = 60
    ): List<CachedOsmPlaceEntity>

    @Query(
        "SELECT * FROM cached_osm_places " +
            "WHERE latitude BETWEEN :minLat AND :maxLat " +
            "AND longitude BETWEEN :minLng AND :maxLng " +
            "LIMIT :limit"
    )
    suspend fun queryCachedPlacesInBounds(
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double,
        limit: Int = 40
    ): List<CachedOsmPlaceEntity>

    // Cached Routes
    @Query("SELECT * FROM cached_map_routes WHERE cacheKey = :cacheKey AND modeKey = :modeKey LIMIT 1")
    suspend fun findCachedRoute(cacheKey: String, modeKey: String): CachedMapRouteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedRoute(route: CachedMapRouteEntity)

    @Query("DELETE FROM cached_map_routes WHERE id NOT IN (SELECT id FROM cached_map_routes ORDER BY updatedAt DESC LIMIT 30)")
    suspend fun pruneOldCachedRoutes()
}

@Database(
    entities = [
        SavedMapPlaceEntity::class,
        MapSearchHistoryEntity::class,
        MapNavHistoryEntity::class,
        OfflineMapRegionEntity::class,
        CachedOsmPlaceEntity::class,
        CachedMapRouteEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ShamMapsDatabase : RoomDatabase() {
    abstract fun mapsDao(): ShamMapsDao

    companion object {
        @Volatile
        private var INSTANCE: ShamMapsDatabase? = null

        @Volatile
        private var INSTANCE_DIR: String? = null

        fun getInstance(context: Context): ShamMapsDatabase {
            val appCtx = context.applicationContext
            val dir = runCatching { appCtx.filesDir.canonicalPath }.getOrElse { appCtx.filesDir.absolutePath }
            val existing = INSTANCE
            if (existing != null && INSTANCE_DIR == dir) return existing
            return synchronized(this) {
                val again = INSTANCE
                if (again != null && INSTANCE_DIR == dir) {
                    again
                } else {
                    Room.databaseBuilder(
                        appCtx,
                        ShamMapsDatabase::class.java,
                        "sham_maps_local.db"
                    ).fallbackToDestructiveMigration(true)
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
