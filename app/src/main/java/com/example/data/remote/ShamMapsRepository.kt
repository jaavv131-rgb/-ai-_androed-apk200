package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.LruCache
import androidx.annotation.Keep
import com.example.data.local.SettingsDataStore
import com.example.maps.BoundingBox
import com.example.maps.ManeuverType
import com.example.maps.MapStyleOption
import com.example.maps.MapsGeoMath
import com.example.maps.OfflineCacheStats
import com.example.maps.OfflineDownloadProgress
import com.example.maps.OfflineRegionDownloader
import com.example.maps.OfflineRoadRouter
import com.example.maps.OfflineRoadSegmentPreview
import com.example.maps.PoiCategory
import com.example.maps.TileCacheManager
import com.example.maps.data.CachedMapRouteEntity
import com.example.maps.data.CachedOsmPlaceEntity
import com.example.maps.data.MapNavHistoryEntity
import com.example.maps.data.MapSearchHistoryEntity
import com.example.maps.data.OfflineMapRegionEntity
import com.example.maps.data.SavedMapPlaceEntity
import com.example.maps.data.ShamMapsDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToLong

@Keep
data class ShamMapPoint(
    val latitude: Double,
    val longitude: Double,
    val label: String = "",
    val address: String = "",
    val placeId: String? = null,
    val rating: Double? = null,
    val phone: String? = null,
    val openNow: Boolean? = null,
    val categoryKey: String = "",
    val openingHours: String = "",
    val website: String = "",
    val isPin: Boolean = false,
    val note: String = "",
    val savedId: String? = null
)

@Keep
data class ShamRouteStep(
    val instruction: String,
    val distanceText: String,
    val durationText: String,
    val startLat: Double,
    val startLng: Double,
    val distanceMeters: Double = 0.0,
    val durationSeconds: Long = 0L,
    val streetName: String = "",
    val maneuverType: ManeuverType = ManeuverType.STRAIGHT,
    val bearingAfterDeg: Float = 0f,
    val roundaboutExit: Int? = null
)

@Keep
data class ShamRouteOption(
    val summary: String,
    val distanceText: String,
    val distanceMeters: Long,
    val durationText: String,
    val durationSeconds: Long,
    val polylinePoints: List<Pair<Double, Double>>,
    val steps: List<ShamRouteStep>,
    val isOffline: Boolean = false,
    val modeKey: String = "driving",
    val labelAr: String = ""
)

enum class ShamTravelMode(
    val apiValue: String,
    val arabicLabel: String,
    val fossgisProfile: String,
    val osrmProfile: String
) {
    DRIVING("driving", "سيارة", "routed-car", "driving"),
    BICYCLING("bicycling", "دراجة", "routed-bike", "bike"),
    WALKING("walking", "مشي", "routed-foot", "foot");

    companion object {
        fun fromKey(key: String?): ShamTravelMode = entries.firstOrNull { it.apiValue == key } ?: DRIVING
    }
}

/**
 * 100% open-source, keyless, offline-capable maps repository backed by:
 * - OpenStreetMap tiles (via TileCacheManager, stored locally in app-private storage)
 * - Nominatim & Photon (Komoot) for forward/reverse geocoding
 * - Overpass API for nearby POI categories and offline region data packs
 * - FOSSGIS / OSRM public servers for multi-stop & alternative online routing
 * - Room (ShamMapsDatabase) + OfflineRoadRouter (A*) for strictly local persistence & offline routing
 *
 * No paid SDKs, no API keys, no custom backend, and no cloud database.
 */
class ShamMapsRepository(
    context: Context,
    val settingsStore: SettingsDataStore = SettingsDataStore(context.applicationContext),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val appContext = context.applicationContext
    private val db = ShamMapsDatabase.getInstance(appContext)
    val dao = db.mapsDao()
    val tileCache = TileCacheManager(appContext, client)
    val regionDownloader = OfflineRegionDownloader(dao, tileCache, client)
    private val legacyMigrated = AtomicBoolean(false)
    private val graphMemoryCache = LruCache<String, OfflineRoadRouter.OfflineRoadGraph>(2)

    val favoritesFlow: Flow<List<ShamMapPoint>> = dao.observeFavorites().map { list -> list.map { it.toMapPoint() } }
    val pinsFlow: Flow<List<ShamMapPoint>> = dao.observePins().map { list -> list.map { it.toMapPoint() } }
    val searchHistoryFlow: Flow<List<MapSearchHistoryEntity>> = dao.observeSearchHistory()
    val navHistoryFlow: Flow<List<MapNavHistoryEntity>> = dao.observeNavHistory()
    val offlineRegionsFlow: Flow<List<OfflineMapRegionEntity>> = dao.observeOfflineRegions()

    fun isNetworkConnected(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun migrateLegacyFavoritesIfNeeded() = withContext(Dispatchers.IO) {
        if (!legacyMigrated.compareAndSet(false, true)) return@withContext
        val prefs = appContext.getSharedPreferences("sham_maps_favorites_v1", Context.MODE_PRIVATE)
        if (prefs.getBoolean("migrated_to_room_v1", false)) return@withContext
        val raw = prefs.getString("favorites_json", null).orEmpty()
        if (raw.isNotBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val lat = obj.optDouble("lat", Double.NaN)
                    val lng = obj.optDouble("lng", Double.NaN)
                    if (lat.isNaN() || lng.isNaN()) continue
                    if (dao.findSavedNear(lat, lng) == null) {
                        dao.upsertSavedPlace(
                            SavedMapPlaceEntity(
                                latitude = lat,
                                longitude = lng,
                                label = obj.optString("label").ifBlank { "مكان محفوظ" },
                                address = obj.optString("address"),
                                isFavorite = true,
                                isPin = false
                            )
                        )
                    }
                }
            }
        }
        prefs.edit().putBoolean("migrated_to_room_v1", true).apply()
    }

    // --- Local Search & Instant Suggestions ---

    suspend fun searchLocal(query: String): List<ShamMapPoint> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val pattern = "%$clean%"
        val saved = dao.searchSavedPlaces(pattern, 8).map { it.toMapPoint() }
        val cached = dao.searchCachedPlaces(pattern, 15).map { it.toMapPoint() }
        dedupePoints(saved + cached).take(15)
    }

    // --- Forward Geocoding (Nominatim + Photon fallback + local offline cache) ---

    suspend fun searchPlaces(
        query: String,
        biasBounds: BoundingBox? = null,
        biasLat: Double? = null,
        biasLng: Double? = null,
        offlineOnly: Boolean = false
    ): Result<List<ShamMapPoint>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) error("أدخل اسم مدينة أو شارع أو مكان للبحث.")

            parseLocationCoordinates(clean)?.let { (lat, lng) ->
                return@runCatching listOf(
                    ShamMapPoint(
                        latitude = lat,
                        longitude = lng,
                        label = "إحداثيات محددة",
                        address = MapsGeoMath.formatCoords(lat, lng)
                    )
                )
            }

            val localMatches = searchLocal(clean)
            if (offlineOnly || !isNetworkConnected()) {
                return@runCatching localMatches
            }

            val online = fetchNominatimSearch(clean, biasBounds)
                .ifEmpty { fetchPhotonSearch(clean, biasLat, biasLng) }

            if (online.isNotEmpty()) {
                val now = System.currentTimeMillis()
                dao.upsertCachedPlaces(
                    online.take(15).mapIndexed { idx, pt ->
                        CachedOsmPlaceEntity(
                            id = pt.placeId ?: "nom_${clean.hashCode()}_$idx",
                            regionId = "search_cache",
                            name = pt.label,
                            nameAr = pt.label,
                            address = pt.address,
                            categoryKey = pt.categoryKey,
                            latitude = pt.latitude,
                            longitude = pt.longitude,
                            phone = pt.phone.orEmpty(),
                            openingHours = pt.openingHours,
                            website = pt.website,
                            updatedAt = now
                        )
                    }
                )
            }
            dedupePoints(online + localMatches).take(20)
        }
    }

    private fun fetchNominatimSearch(query: String, biasBounds: BoundingBox?): List<ShamMapPoint> {
        return runCatching {
            val builder = Uri.parse("https://nominatim.openstreetmap.org/search").buildUpon()
                .appendQueryParameter("q", query)
                .appendQueryParameter("format", "jsonv2")
                .appendQueryParameter("addressdetails", "1")
                .appendQueryParameter("namedetails", "1")
                .appendQueryParameter("extratags", "1")
                .appendQueryParameter("accept-language", "ar,en")
                .appendQueryParameter("limit", "15")
            if (biasBounds != null) {
                val vb = String.format(
                    Locale.US,
                    "%.5f,%.5f,%.5f,%.5f",
                    biasBounds.minLng, biasBounds.maxLat, biasBounds.maxLng, biasBounds.minLat
                )
                builder.appendQueryParameter("viewbox", vb)
            }
            val req = Request.Builder()
                .url(builder.build().toString())
                .header("User-Agent", TileCacheManager.USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                parseNominatimSearchJson(resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchPhotonSearch(query: String, biasLat: Double?, biasLng: Double?): List<ShamMapPoint> {
        return runCatching {
            val builder = Uri.parse("https://photon.komoot.io/api/").buildUpon()
                .appendQueryParameter("q", query)
                .appendQueryParameter("limit", "15")
            if (biasLat != null && biasLng != null) {
                builder.appendQueryParameter("lat", String.format(Locale.US, "%.5f", biasLat))
                builder.appendQueryParameter("lon", String.format(Locale.US, "%.5f", biasLng))
            }
            val req = Request.Builder()
                .url(builder.build().toString())
                .header("User-Agent", TileCacheManager.USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                parsePhotonSearchJson(resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }

    // --- Reverse Geocoding ---

    suspend fun reverseGeocode(lat: Double, lng: Double, offlineOnly: Boolean = false): ShamMapPoint = withContext(Dispatchers.IO) {
        if (!offlineOnly && isNetworkConnected()) {
            val remote = runCatching {
                val url = Uri.parse("https://nominatim.openstreetmap.org/reverse").buildUpon()
                    .appendQueryParameter("lat", String.format(Locale.US, "%.6f", lat))
                    .appendQueryParameter("lon", String.format(Locale.US, "%.6f", lng))
                    .appendQueryParameter("format", "jsonv2")
                    .appendQueryParameter("addressdetails", "1")
                    .appendQueryParameter("namedetails", "1")
                    .appendQueryParameter("accept-language", "ar,en")
                    .build()
                    .toString()
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", TileCacheManager.USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    parseNominatimReverseJson(resp.body?.string().orEmpty(), lat, lng)
                }
            }.getOrNull()
            if (remote != null) return@withContext remote
        }

        // Offline fallback: nearest cached place within ~400m
        val pad = 0.004
        val nearby = dao.queryCachedPlacesInBounds(lat - pad, lat + pad, lng - pad, lng + pad, 20)
            .minByOrNull { MapsGeoMath.haversineMeters(lat, lng, it.latitude, it.longitude) }
        if (nearby != null && MapsGeoMath.haversineMeters(lat, lng, nearby.latitude, nearby.longitude) <= 450.0) {
            val nearestName = nearby.nameAr.ifBlank { nearby.name }
            return@withContext ShamMapPoint(
                latitude = lat,
                longitude = lng,
                label = "قرب $nearestName",
                address = nearby.address.ifBlank { MapsGeoMath.formatCoords(lat, lng) }
            )
        }
        ShamMapPoint(
            latitude = lat,
            longitude = lng,
            label = "دبوس على الخريطة",
            address = MapsGeoMath.formatCoords(lat, lng)
        )
    }

    // --- Nearby POI Category Search ---

    suspend fun searchNearbyCategory(
        category: PoiCategory,
        centerLat: Double,
        centerLng: Double,
        radiusMeters: Int = 3000,
        offlineOnly: Boolean = false
    ): Result<List<ShamMapPoint>> = withContext(Dispatchers.IO) {
        runCatching {
            val dLat = radiusMeters / 111_132.0
            val dLng = radiusMeters / (111_320.0 * cos(Math.toRadians(centerLat)).coerceAtLeast(0.1))
            val local = dao.queryCachedCategoryInBounds(
                categoryKey = category.key,
                minLat = centerLat - dLat,
                maxLat = centerLat + dLat,
                minLng = centerLng - dLng,
                maxLng = centerLng + dLng,
                limit = 60
            ).map { it.toMapPoint() }
                .sortedBy { MapsGeoMath.haversineMeters(centerLat, centerLng, it.latitude, it.longitude) }

            if (offlineOnly || !isNetworkConnected()) {
                return@runCatching local
            }

            val query = """
                [out:json][timeout:18];
                (
                  node${category.overpassSelector}(around:$radiusMeters,${String.format(Locale.US, "%.5f", centerLat)},${String.format(Locale.US, "%.5f", centerLng)});
                  way${category.overpassSelector}(around:$radiusMeters,${String.format(Locale.US, "%.5f", centerLat)},${String.format(Locale.US, "%.5f", centerLng)});
                );
                out center 50;
            """.trimIndent()
            val raw = regionDownloader.executeOverpass(query)
            if (raw != null) {
                val entities = OfflineRegionDownloader.parseOverpassPlaces(raw, "poi_cache")
                    .map { if (it.categoryKey.isBlank()) it.copy(categoryKey = category.key) else it }
                if (entities.isNotEmpty()) {
                    dao.upsertCachedPlaces(entities)
                }
                val merged = dedupePoints(entities.map { it.toMapPoint() } + local)
                    .sortedBy { MapsGeoMath.haversineMeters(centerLat, centerLng, it.latitude, it.longitude) }
                    .take(50)
                return@runCatching merged
            }
            local
        }
    }

    // --- Multi-Stop Routing (Online FOSSGIS/OSRM + Local Cache + Offline A* Router) ---

    suspend fun fetchRoutes(
        waypoints: List<ShamMapPoint>,
        mode: ShamTravelMode = ShamTravelMode.DRIVING,
        offlineOnly: Boolean = false
    ): Result<List<ShamRouteOption>> = withContext(Dispatchers.IO) {
        runCatching {
            if (waypoints.size < 2) error("أضف نقطة انطلاق ووجهة واحدة على الأقل.")
            val cacheKey = buildRouteCacheKey(waypoints)

            if (!offlineOnly && isNetworkConnected()) {
                val online = fetchOsrmRoutes(waypoints, mode)
                if (online.isNotEmpty()) {
                    dao.upsertCachedRoute(
                        CachedMapRouteEntity(
                            id = "${cacheKey}_${mode.apiValue}",
                            cacheKey = cacheKey,
                            modeKey = mode.apiValue,
                            routeJson = serializeRoutes(online),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    dao.pruneOldCachedRoutes()
                    return@runCatching online
                }
            }

            // Fallback 1: Locally cached route for these waypoints & mode
            dao.findCachedRoute(cacheKey, mode.apiValue)?.let { cached ->
                val parsed = deserializeRoutes(cached.routeJson).map { it.copy(isOffline = true) }
                if (parsed.isNotEmpty()) return@runCatching parsed
            }

            // Fallback 2: Real on-device A* routing using downloaded OSM road graph
            val offlineRoute = computeOfflineRoute(waypoints, mode)
            if (offlineRoute != null) {
                return@runCatching listOf(offlineRoute)
            }

            if (offlineOnly || !isNetworkConnected()) {
                error("لا تتوفر شبكة طرق محلية تغطي هذا المسار. نزّل خريطة المنطقة من «خرائط دون إنترنت» لتفعيل الملاحة أوفلاين.")
            } else {
                error("تعذر حساب المسار حالياً عبر OpenStreetMap. تحقق من الاتصال أو جرّب وسيلة تنقل أخرى.")
            }
        }
    }

    private fun fetchOsrmRoutes(waypoints: List<ShamMapPoint>, mode: ShamTravelMode): List<ShamRouteOption> {
        val coords = waypoints.joinToString(";") {
            String.format(Locale.US, "%.6f,%.6f", it.longitude, it.latitude)
        }
        val allowAlts = waypoints.size == 2
        val urls = buildList {
            add("https://routing.openstreetmap.de/${mode.fossgisProfile}/route/v1/${mode.osrmProfile}/$coords?overview=full&geometries=polyline&steps=true&alternatives=$allowAlts")
            if (mode == ShamTravelMode.DRIVING) {
                add("https://router.project-osrm.org/route/v1/driving/$coords?overview=full&geometries=polyline&steps=true&alternatives=$allowAlts")
            }
        }
        for (url in urls) {
            val parsed = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", TileCacheManager.USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching emptyList()
                    parseOsrmRoutesJson(resp.body?.string().orEmpty(), mode)
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    suspend fun computeOfflineRoute(
        waypoints: List<ShamMapPoint>,
        mode: ShamTravelMode
    ): ShamRouteOption? = withContext(Dispatchers.IO) {
        val regions = dao.getReadyOfflineRegions().filter { it.roadNodesCount > 1 }
        val matching = regions.filter { reg ->
            val box = BoundingBox(reg.minLat, reg.minLng, reg.maxLat, reg.maxLng)
            waypoints.all { box.contains(it.latitude, it.longitude, padDeg = 0.015) }
        }
        for (reg in matching) {
            val graph = getOrLoadGraph(reg.id) ?: continue
            val routed = OfflineRoadRouter.route(graph, waypoints, mode)
            if (routed != null) return@withContext routed
        }
        null
    }

    suspend fun loadRoadPreviewsForBounds(bounds: BoundingBox): List<OfflineRoadSegmentPreview> = withContext(Dispatchers.IO) {
        val regions = dao.getReadyOfflineRegions().filter { it.roadNodesCount > 1 }
        val reg = regions.firstOrNull { r ->
            r.maxLat >= bounds.minLat && r.minLat <= bounds.maxLat &&
                r.maxLng >= bounds.minLng && r.minLng <= bounds.maxLng
        } ?: return@withContext emptyList()
        val graph = getOrLoadGraph(reg.id) ?: return@withContext emptyList()
        graph.extractRoadPreviews(1400)
    }

    private fun getOrLoadGraph(regionId: String): OfflineRoadRouter.OfflineRoadGraph? {
        graphMemoryCache.get(regionId)?.let { return it }
        val file = tileCache.graphFile(regionId)
        val loaded = OfflineRoadRouter.loadGraph(file) ?: return null
        graphMemoryCache.put(regionId, loaded)
        return loaded
    }

    fun invalidateGraphCache(regionId: String) {
        graphMemoryCache.remove(regionId)
    }

    // --- Favorites, Pins & History ---

    suspend fun toggleFavorite(point: ShamMapPoint): Boolean = withContext(Dispatchers.IO) {
        val existing = dao.findSavedNear(point.latitude, point.longitude)
        val now = System.currentTimeMillis()
        if (existing != null) {
            val nextFav = !existing.isFavorite
            if (!nextFav && !existing.isPin) {
                dao.deleteSavedPlace(existing.id)
            } else {
                dao.upsertSavedPlace(existing.copy(isFavorite = nextFav, updatedAt = now))
            }
            nextFav
        } else {
            dao.upsertSavedPlace(
                SavedMapPlaceEntity(
                    latitude = point.latitude,
                    longitude = point.longitude,
                    label = point.label.ifBlank { "مكان محفوظ" },
                    address = point.address,
                    categoryKey = point.categoryKey,
                    isFavorite = true,
                    isPin = point.isPin,
                    phone = point.phone.orEmpty(),
                    openingHours = point.openingHours,
                    note = point.note,
                    createdAt = now,
                    updatedAt = now
                )
            )
            true
        }
    }

    suspend fun saveOrUpdatePin(
        latitude: Double,
        longitude: Double,
        label: String,
        address: String = "",
        note: String = "",
        existingId: String? = null
    ): ShamMapPoint = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = existingId?.let { id -> dao.getAllSavedPlaces().firstOrNull { it.id == id } }
            ?: dao.findSavedNear(latitude, longitude, 0.00015)
        val entity = (existing ?: SavedMapPlaceEntity(
            id = UUID.randomUUID().toString(),
            latitude = latitude,
            longitude = longitude,
            label = label.ifBlank { "دبوس مخصص" },
            address = address.ifBlank { MapsGeoMath.formatCoords(latitude, longitude) },
            isPin = true,
            note = note,
            createdAt = now,
            updatedAt = now
        )).copy(
            latitude = latitude,
            longitude = longitude,
            label = label.ifBlank { "دبوس مخصص" },
            address = address.ifBlank { existing?.address ?: MapsGeoMath.formatCoords(latitude, longitude) },
            isPin = true,
            note = note,
            updatedAt = now
        )
        dao.upsertSavedPlace(entity)
        entity.toMapPoint()
    }

    suspend fun deleteSavedPlace(id: String) = withContext(Dispatchers.IO) {
        dao.deleteSavedPlace(id)
    }

    suspend fun recordSearch(query: String, picked: ShamMapPoint? = null) = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext
        dao.deleteSearchHistoryByQuery(clean)
        dao.insertSearchHistory(
            MapSearchHistoryEntity(
                query = clean,
                latitude = picked?.latitude,
                longitude = picked?.longitude,
                resultLabel = picked?.label.orEmpty(),
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteSearchHistory(id: String) = dao.deleteSearchHistoryById(id)
    suspend fun clearSearchHistory() = dao.clearSearchHistory()

    suspend fun recordNavigation(waypoints: List<ShamMapPoint>, mode: ShamTravelMode, route: ShamRouteOption) = withContext(Dispatchers.IO) {
        if (waypoints.size < 2) return@withContext
        val origin = waypoints.first()
        val dest = waypoints.last()
        val stopsArr = JSONArray()
        waypoints.forEach { wp ->
            stopsArr.put(JSONObject().apply {
                put("lat", wp.latitude)
                put("lng", wp.longitude)
                put("label", wp.label)
                put("address", wp.address)
            })
        }
        dao.insertNavHistory(
            MapNavHistoryEntity(
                originLabel = origin.label.ifBlank { "نقطة البداية" },
                originLat = origin.latitude,
                originLng = origin.longitude,
                destLabel = dest.label.ifBlank { "الوجهة" },
                destLat = dest.latitude,
                destLng = dest.longitude,
                stopsJson = stopsArr.toString(),
                travelMode = mode.apiValue,
                distanceMeters = route.distanceMeters,
                durationSeconds = route.durationSeconds,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteNavHistory(id: String) = dao.deleteNavHistoryById(id)
    suspend fun clearNavHistory() = dao.clearNavHistory()

    suspend fun downloadOfflineRegion(
        name: String,
        bounds: BoundingBox,
        minZoom: Int,
        maxZoom: Int,
        style: MapStyleOption,
        includeData: Boolean,
        onProgress: (OfflineDownloadProgress) -> Unit
    ): Result<OfflineMapRegionEntity> {
        return regionDownloader.downloadRegion(name, bounds, minZoom, maxZoom, style, includeData, onProgress)
    }

    suspend fun deleteOfflineRegion(regionId: String) {
        invalidateGraphCache(regionId)
        regionDownloader.deleteRegion(regionId)
    }

    suspend fun clearTemporaryCache(): Long = tileCache.clearTemporaryCache()

    suspend fun getCacheStats(): OfflineCacheStats {
        val count = dao.getReadyOfflineRegions().size
        return tileCache.computeCacheStats(count)
    }

    private fun dedupePoints(input: List<ShamMapPoint>): List<ShamMapPoint> {
        val out = ArrayList<ShamMapPoint>()
        for (pt in input) {
            val dup = out.any {
                abs(it.latitude - pt.latitude) < 0.00025 &&
                    abs(it.longitude - pt.longitude) < 0.00025 &&
                    it.label.equals(pt.label, ignoreCase = true)
            }
            if (!dup) out.add(pt)
        }
        return out
    }

    private fun buildRouteCacheKey(waypoints: List<ShamMapPoint>): String =
        waypoints.joinToString("|") { String.format(Locale.US, "%.4f,%.4f", it.latitude, it.longitude) }

    companion object {
        private val COORD_REGEX = Regex("""(-?\d{1,3}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)""")

        fun parseLocationCoordinates(raw: String): Pair<Double, Double>? {
            val match = COORD_REGEX.find(raw) ?: return null
            val lat = match.groupValues[1].toDoubleOrNull() ?: return null
            val lng = match.groupValues[2].toDoubleOrNull() ?: return null
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
            return lat to lng
        }

        fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double =
            MapsGeoMath.haversineMeters(lat1, lng1, lat2, lng2)

        fun decodePolyline(encoded: String): List<Pair<Double, Double>> {
            if (encoded.isBlank()) return emptyList()
            val poly = ArrayList<Pair<Double, Double>>()
            var index = 0
            val len = encoded.length
            var lat = 0
            var lng = 0
            while (index < len) {
                var b: Int
                var shift = 0
                var result = 0
                do {
                    b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                } while (b >= 0x20 && index < len)
                lat += if (result and 1 != 0) (result shr 1).inv() else result shr 1

                shift = 0
                result = 0
                do {
                    if (index >= len) break
                    b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                } while (b >= 0x20 && index < len)
                lng += if (result and 1 != 0) (result shr 1).inv() else result shr 1

                poly.add((lat / 1E5) to (lng / 1E5))
            }
            return poly
        }

        fun parseNominatimSearchJson(rawJson: String): List<ShamMapPoint> {
            val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val lat = obj.optString("lat").toDoubleOrNull() ?: obj.optDouble("lat", Double.NaN)
                    val lng = obj.optString("lon").toDoubleOrNull() ?: obj.optDouble("lon", Double.NaN)
                    if (lat.isNaN() || lng.isNaN()) continue
                    val nameDetails = obj.optJSONObject("namedetails")
                    val extra = obj.optJSONObject("extratags")
                    val displayName = obj.optString("display_name")
                    val label = nameDetails?.optString("name:ar")?.takeIf { it.isNotBlank() }
                        ?: obj.optString("name").takeIf { it.isNotBlank() }
                        ?: displayName.substringBefore(",").trim().ifBlank { "موقع" }
                    val cls = obj.optString("class")
                    val type = obj.optString("type")
                    val cat = PoiCategory.fromOsmTags(
                        amenity = if (cls == "amenity") type else null,
                        shop = if (cls == "shop") type else null,
                        tourism = if (cls == "tourism") type else null,
                        leisure = if (cls == "leisure") type else null
                    )
                    add(
                        ShamMapPoint(
                            latitude = lat,
                            longitude = lng,
                            label = label,
                            address = displayName,
                            placeId = "nom_${obj.optLong("osm_id", i.toLong())}",
                            categoryKey = cat,
                            phone = extra?.optString("phone")?.takeIf { it.isNotBlank() },
                            openingHours = extra?.optString("opening_hours").orEmpty(),
                            website = extra?.optString("website").orEmpty()
                        )
                    )
                }
            }
        }

        fun parseNominatimReverseJson(rawJson: String, lat: Double, lng: Double): ShamMapPoint? {
            val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
            if (obj.has("error")) return null
            val nameDetails = obj.optJSONObject("namedetails")
            val addr = obj.optJSONObject("address")
            val road = addr?.optString("road").orEmpty()
            val suburb = addr?.optString("suburb").orEmpty().ifBlank { addr?.optString("neighbourhood").orEmpty() }
            val city = addr?.optString("city").orEmpty().ifBlank { addr?.optString("town").orEmpty() }
            val display = obj.optString("display_name")
            val label = nameDetails?.optString("name:ar")?.takeIf { it.isNotBlank() }
                ?: obj.optString("name").takeIf { it.isNotBlank() }
                ?: listOf(road, suburb).filter { it.isNotBlank() }.joinToString("، ").ifBlank {
                    city.ifBlank { "موقع محدد" }
                }
            val cleanAddress = display.ifBlank { listOf(road, suburb, city).filter { it.isNotBlank() }.joinToString("، ") }
            return ShamMapPoint(
                latitude = lat,
                longitude = lng,
                label = label,
                address = cleanAddress.ifBlank { MapsGeoMath.formatCoords(lat, lng) },
                placeId = obj.optLong("osm_id", 0L).takeIf { it > 0L }?.let { "nom_$it" }
            )
        }

        fun parsePhotonSearchJson(rawJson: String): List<ShamMapPoint> {
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val features = root.optJSONArray("features") ?: return emptyList()
            return buildList {
                for (i in 0 until features.length()) {
                    val feat = features.optJSONObject(i) ?: continue
                    val coords = feat.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                    if (coords.length() < 2) continue
                    val lng = coords.optDouble(0, Double.NaN)
                    val lat = coords.optDouble(1, Double.NaN)
                    if (lat.isNaN() || lng.isNaN()) continue
                    val props = feat.optJSONObject("properties") ?: continue
                    val name = props.optString("name").trim()
                    val street = props.optString("street").trim()
                    val city = props.optString("city").trim()
                    val state = props.optString("state").trim()
                    val country = props.optString("country").trim()
                    val label = name.ifBlank { street.ifBlank { city.ifBlank { "موقع" } } }
                    val address = listOf(street, city, state, country).filter { it.isNotBlank() }.distinct().joinToString("، ")
                    val osmKey = props.optString("osm_key")
                    val osmVal = props.optString("osm_value")
                    val cat = PoiCategory.fromOsmTags(
                        amenity = if (osmKey == "amenity") osmVal else null,
                        shop = if (osmKey == "shop") osmVal else null,
                        tourism = if (osmKey == "tourism") osmVal else null,
                        leisure = if (osmKey == "leisure") osmVal else null
                    )
                    add(
                        ShamMapPoint(
                            latitude = lat,
                            longitude = lng,
                            label = label,
                            address = address,
                            placeId = "ph_${props.optLong("osm_id", i.toLong())}",
                            categoryKey = cat
                        )
                    )
                }
            }
        }

        fun parseOsrmRoutesJson(rawJson: String, mode: ShamTravelMode): List<ShamRouteOption> {
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            if (!root.optString("code").equals("Ok", ignoreCase = true)) return emptyList()
            val routes = root.optJSONArray("routes") ?: return emptyList()
            return buildList {
                for (i in 0 until routes.length().coerceAtMost(3)) {
                    val r = routes.optJSONObject(i) ?: continue
                    val distM = r.optDouble("distance", 0.0).roundToLong()
                    val durS = r.optDouble("duration", 0.0).roundToLong().coerceAtLeast(1L)
                    val geom = r.optString("geometry")
                    val poly = decodePolyline(geom)
                    val legs = r.optJSONArray("legs")
                    val parsedSteps = ArrayList<ShamRouteStep>()
                    val legSummaries = ArrayList<String>()
                    if (legs != null) {
                        for (l in 0 until legs.length()) {
                            val leg = legs.optJSONObject(l) ?: continue
                            leg.optString("summary").takeIf { it.isNotBlank() }?.let { legSummaries.add(it) }
                            val stepsArr = leg.optJSONArray("steps") ?: continue
                            for (s in 0 until stepsArr.length()) {
                                val st = stepsArr.optJSONObject(s) ?: continue
                                val maneuver = st.optJSONObject("maneuver") ?: continue
                                val mTypeStr = maneuver.optString("type")
                                val modifier = maneuver.optString("modifier")
                                val bearingAfter = maneuver.optDouble("bearing_after", 0.0).toFloat()
                                val exit = if (maneuver.has("exit")) maneuver.optInt("exit") else null
                                val loc = maneuver.optJSONArray("location")
                                val startLng = loc?.optDouble(0, 0.0) ?: 0.0
                                val startLat = loc?.optDouble(1, 0.0) ?: 0.0
                                val street = st.optString("name").trim()
                                val stepDist = st.optDouble("distance", 0.0)
                                val stepDur = st.optDouble("duration", 0.0).roundToLong()
                                val (mType, instruction) = MapsGeoMath.osrmManeuverToArabic(
                                    osrmType = mTypeStr,
                                    modifier = modifier,
                                    streetName = street,
                                    bearingAfterDeg = bearingAfter,
                                    exit = exit
                                )
                                parsedSteps.add(
                                    ShamRouteStep(
                                        instruction = instruction,
                                        distanceText = MapsGeoMath.formatDistanceAr(stepDist),
                                        durationText = if (stepDur > 0L) MapsGeoMath.formatDurationAr(stepDur) else "",
                                        startLat = startLat,
                                        startLng = startLng,
                                        distanceMeters = stepDist,
                                        durationSeconds = stepDur,
                                        streetName = street,
                                        maneuverType = mType,
                                        bearingAfterDeg = bearingAfter,
                                        roundaboutExit = exit
                                    )
                                )
                            }
                        }
                    }
                    val summary = legSummaries.distinct().joinToString(" • ")
                        .takeIf { it.isNotBlank() }
                        ?.let { "عبر $it" }
                        ?: "مسار مقترح"
                    add(
                        ShamRouteOption(
                            summary = summary,
                            distanceText = MapsGeoMath.formatDistanceAr(distM.toDouble()),
                            distanceMeters = distM,
                            durationText = MapsGeoMath.formatDurationAr(durS),
                            durationSeconds = durS,
                            polylinePoints = poly,
                            steps = parsedSteps,
                            isOffline = false,
                            modeKey = mode.apiValue,
                            labelAr = if (i == 0) "الأسرع" else "بديل $i"
                        )
                    )
                }
            }
        }

        fun serializeRoutes(routes: List<ShamRouteOption>): String {
            val arr = JSONArray()
            routes.forEach { r ->
                arr.put(JSONObject().apply {
                    put("summary", r.summary)
                    put("distanceMeters", r.distanceMeters)
                    put("durationSeconds", r.durationSeconds)
                    put("modeKey", r.modeKey)
                    put("labelAr", r.labelAr)
                    val pts = JSONArray()
                    r.polylinePoints.forEach { (la, ln) ->
                        pts.put(JSONArray().put(la).put(ln))
                    }
                    put("points", pts)
                    val steps = JSONArray()
                    r.steps.forEach { st ->
                        steps.put(JSONObject().apply {
                            put("instruction", st.instruction)
                            put("distanceMeters", st.distanceMeters)
                            put("durationSeconds", st.durationSeconds)
                            put("lat", st.startLat)
                            put("lng", st.startLng)
                            put("street", st.streetName)
                            put("maneuver", st.maneuverType.name)
                            put("bearing", st.bearingAfterDeg.toDouble())
                            st.roundaboutExit?.let { put("exit", it) }
                        })
                    }
                    put("steps", steps)
                })
            }
            return arr.toString()
        }

        fun deserializeRoutes(raw: String): List<ShamRouteOption> {
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val distM = o.optLong("distanceMeters", 0L)
                    val durS = o.optLong("durationSeconds", 0L)
                    val ptsArr = o.optJSONArray("points") ?: continue
                    val pts = buildList {
                        for (k in 0 until ptsArr.length()) {
                            val pair = ptsArr.optJSONArray(k) ?: continue
                            add(pair.optDouble(0) to pair.optDouble(1))
                        }
                    }
                    val stepsArr = o.optJSONArray("steps")
                    val steps = buildList {
                        if (stepsArr != null) {
                            for (s in 0 until stepsArr.length()) {
                                val st = stepsArr.optJSONObject(s) ?: continue
                                val d = st.optDouble("distanceMeters", 0.0)
                                val t = st.optLong("durationSeconds", 0L)
                                add(
                                    ShamRouteStep(
                                        instruction = st.optString("instruction"),
                                        distanceText = MapsGeoMath.formatDistanceAr(d),
                                        durationText = if (t > 0L) MapsGeoMath.formatDurationAr(t) else "",
                                        startLat = st.optDouble("lat"),
                                        startLng = st.optDouble("lng"),
                                        distanceMeters = d,
                                        durationSeconds = t,
                                        streetName = st.optString("street"),
                                        maneuverType = ManeuverType.fromKey(st.optString("maneuver")),
                                        bearingAfterDeg = st.optDouble("bearing", 0.0).toFloat(),
                                        roundaboutExit = if (st.has("exit")) st.optInt("exit") else null
                                    )
                                )
                            }
                        }
                    }
                    add(
                        ShamRouteOption(
                            summary = o.optString("summary", "مسار محفوظ"),
                            distanceText = MapsGeoMath.formatDistanceAr(distM.toDouble()),
                            distanceMeters = distM,
                            durationText = MapsGeoMath.formatDurationAr(durS),
                            durationSeconds = durS,
                            polylinePoints = pts,
                            steps = steps,
                            isOffline = true,
                            modeKey = o.optString("modeKey", "driving"),
                            labelAr = "محفوظ أوفلاين"
                        )
                    )
                }
            }
        }
    }
}

private fun SavedMapPlaceEntity.toMapPoint(): ShamMapPoint = ShamMapPoint(
    latitude = latitude,
    longitude = longitude,
    label = label,
    address = address,
    categoryKey = categoryKey,
    phone = phone.takeIf { it.isNotBlank() },
    openingHours = openingHours,
    isPin = isPin,
    note = note,
    savedId = id
)

private fun CachedOsmPlaceEntity.toMapPoint(): ShamMapPoint = ShamMapPoint(
    latitude = latitude,
    longitude = longitude,
    label = nameAr.ifBlank { name },
    address = address,
    placeId = id,
    categoryKey = categoryKey,
    phone = phone.takeIf { it.isNotBlank() },
    openingHours = openingHours,
    website = website
)
