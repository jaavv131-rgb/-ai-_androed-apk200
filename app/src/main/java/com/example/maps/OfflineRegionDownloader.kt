package com.example.maps

import com.example.maps.data.CachedOsmPlaceEntity
import com.example.maps.data.OfflineMapRegionEntity
import com.example.maps.data.ShamMapsDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Downloads self-contained offline map packs using open OpenStreetMap endpoints:
 * 1. Raster tiles (z = minZoom..maxZoom) persisted via TileCacheManager with shared-tile manifests.
 * 2. Named POIs, neighborhoods, and cities via Overpass API -> local Room `cached_osm_places`.
 * 3. Routable road graph via Overpass API -> gzipped binary `graphs/{regionId}.gz` for OfflineRoadRouter.
 */
class OfflineRegionDownloader(
    private val dao: ShamMapsDao,
    private val tileCache: TileCacheManager,
    private val client: OkHttpClient
) {
    suspend fun downloadRegion(
        name: String,
        bounds: BoundingBox,
        minZoom: Int,
        maxZoom: Int,
        style: MapStyleOption = MapStyleOption.STANDARD,
        includePlacesAndRoads: Boolean = true,
        onProgress: (OfflineDownloadProgress) -> Unit
    ): Result<OfflineMapRegionEntity> = withContext(Dispatchers.IO) {
        val regionId = "reg_${UUID.randomUUID().toString().take(12)}"
        val lo = minZoom.coerceIn(9, 15)
        val hi = maxZoom.coerceIn(lo, 16)
        val estimate = MapsGeoMath.estimateDownload(bounds, lo, hi, includePlacesAndRoads)
        if (estimate.exceedsLimit) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "المنطقة المختارة كبيرة جداً (${estimate.tileCount} بلاطة). قرّب الخريطة أو قلّل دقة التكبير (الحد الأقصى ${estimate.maxAllowedTiles})."
                )
            )
        }

        val tiles = ArrayList<Triple<Int, Int, Int>>(estimate.tileCount)
        for (z in lo..hi) {
            val (xr, yr) = MapsGeoMath.bboxToTileRanges(bounds, z)
            for (x in xr) {
                for (y in yr) {
                    tiles.add(Triple(z, x, y))
                }
            }
        }

        var entity = OfflineMapRegionEntity(
            id = regionId,
            name = name.trim().ifBlank { "منطقة محلية" },
            minLat = bounds.minLat,
            minLng = bounds.minLng,
            maxLat = bounds.maxLat,
            maxLng = bounds.maxLng,
            minZoom = lo,
            maxZoom = hi,
            styleKey = style.key,
            tileCount = tiles.size,
            downloadedTiles = 0,
            sizeBytes = 0L,
            status = "DOWNLOADING"
        )
        dao.upsertOfflineRegion(entity)

        val savedRelPaths = ArrayList<String>(tiles.size)
        var totalBytes = 0L
        var downloaded = 0
        var succeeded = 0
        val tileWeight = if (includePlacesAndRoads) 0.72f else 1.0f

        try {
            // Phase 1: Download raster tiles (politely paced for OSM tile usage policy)
            for ((z, x, y) in tiles) {
                currentCoroutineContext().ensureActive()
                val bytes = tileCache.downloadTileToDisk(style, z, x, y)
                downloaded++
                if (bytes > 0L) {
                    succeeded++
                    totalBytes += bytes
                    savedRelPaths.add(TileKey(style.key, z, x, y).relPath())
                }
                if (downloaded % 4 == 0 || downloaded == tiles.size) {
                    onProgress(
                        OfflineDownloadProgress(
                            regionId = regionId,
                            regionName = entity.name,
                            phaseLabelAr = "تنزيل خرائط المنطقة ($downloaded / ${tiles.size})…",
                            downloadedTiles = downloaded,
                            totalTiles = tiles.size,
                            fraction = (downloaded.toFloat() / tiles.size.coerceAtLeast(1)) * tileWeight
                        )
                    )
                    entity = entity.copy(downloadedTiles = succeeded, sizeBytes = totalBytes)
                    dao.upsertOfflineRegion(entity)
                }
                delay(35L)
            }

            if (succeeded == 0) {
                throw IllegalStateException("تعذر تنزيل بلاطات الخريطة. تحقق من الاتصال بالإنترنت وحاول مجدداً.")
            }

            tileCache.saveRegionManifest(regionId, savedRelPaths)

            var placesCount = 0
            var roadNodesCount = 0
            var roadWaysCount = 0

            if (includePlacesAndRoads) {
                currentCoroutineContext().ensureActive()
                // Phase 2: Download POIs & named landmarks via Overpass
                onProgress(
                    OfflineDownloadProgress(
                        regionId = regionId,
                        regionName = entity.name,
                        phaseLabelAr = "تنزيل الأماكن والمعالم وأسماء الشوارع…",
                        downloadedTiles = succeeded,
                        totalTiles = tiles.size,
                        fraction = 0.80f
                    )
                )
                val bboxStr = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", bounds.minLat, bounds.minLng, bounds.maxLat, bounds.maxLng)
                val poiQuery = """
                    [out:json][timeout:25];
                    (
                      node["name"]["amenity"~"^(restaurant|fast_food|cafe|hospital|clinic|pharmacy|fuel|place_of_worship|bank|atm|parking|school|university)$"]($bboxStr);
                      node["name"]["shop"~"^(supermarket|convenience|mall|bakery|department_store)$"]($bboxStr);
                      node["name"]["tourism"~"^(hotel|motel|guest_house|attraction|museum)$"]($bboxStr);
                      node["name"]["place"~"^(city|town|village|suburb|neighbourhood|quarter)$"]($bboxStr);
                      node["name"]["leisure"~"^(park|garden)$"]($bboxStr);
                    );
                    out center 600;
                """.trimIndent()
                executeOverpass(poiQuery)?.let { raw ->
                    val places = parseOverpassPlaces(raw, regionId)
                    if (places.isNotEmpty()) {
                        dao.upsertCachedPlaces(places)
                        placesCount = places.size
                    }
                }

                currentCoroutineContext().ensureActive()
                // Phase 3: Download routable road graph for offline A* navigation
                onProgress(
                    OfflineDownloadProgress(
                        regionId = regionId,
                        regionName = entity.name,
                        phaseLabelAr = "بناء شبكة الطرق للملاحة دون إنترنت…",
                        downloadedTiles = succeeded,
                        totalTiles = tiles.size,
                        fraction = 0.90f
                    )
                )
                val spanKm = MapsGeoMath.haversineMeters(bounds.minLat, bounds.minLng, bounds.maxLat, bounds.maxLng) / 1000.0
                val hwFilter = if (spanKm <= 16.0) {
                    "^(motorway|trunk|primary|secondary|tertiary|residential|unclassified|living_street|pedestrian|cycleway|footway|roundabout|.*_link)$"
                } else {
                    "^(motorway|trunk|primary|secondary|tertiary|unclassified|roundabout|.*_link)$"
                }
                val roadQuery = """
                    [out:json][timeout:30];
                    (
                      way["highway"~"$hwFilter"]["access"!~"^(private|no)$"]($bboxStr);
                    );
                    (._;>;);
                    out body;
                """.trimIndent()
                executeOverpass(roadQuery)?.let { raw ->
                    val graph = OfflineRoadRouter.buildFromOverpassJson(raw)
                    if (graph.nodeCount > 1 && graph.wayCount > 0) {
                        val gFile = tileCache.graphFile(regionId)
                        OfflineRoadRouter.saveGraph(graph, gFile)
                        totalBytes += gFile.length()
                        roadNodesCount = graph.nodeCount
                        roadWaysCount = graph.wayCount
                    }
                }
            }

            entity = entity.copy(
                downloadedTiles = succeeded,
                sizeBytes = totalBytes,
                placesCount = placesCount,
                roadNodesCount = roadNodesCount,
                roadWaysCount = roadWaysCount,
                status = "READY"
            )
            dao.upsertOfflineRegion(entity)
            onProgress(
                OfflineDownloadProgress(
                    regionId = regionId,
                    regionName = entity.name,
                    phaseLabelAr = "اكتمل التنزيل",
                    downloadedTiles = succeeded,
                    totalTiles = tiles.size,
                    fraction = 1f
                )
            )
            Result.success(entity)
        } catch (ce: CancellationException) {
            tileCache.saveRegionManifest(regionId, savedRelPaths)
            tileCache.deleteRegionFiles(regionId)
            dao.deleteCachedPlacesForRegion(regionId)
            dao.deleteOfflineRegion(regionId)
            throw ce
        } catch (t: Throwable) {
            if (savedRelPaths.isNotEmpty()) {
                tileCache.saveRegionManifest(regionId, savedRelPaths)
            }
            tileCache.deleteRegionFiles(regionId)
            dao.deleteCachedPlacesForRegion(regionId)
            dao.deleteOfflineRegion(regionId)
            Result.failure(t)
        }
    }

    suspend fun deleteRegion(regionId: String) = withContext(Dispatchers.IO) {
        tileCache.deleteRegionFiles(regionId)
        dao.deleteCachedPlacesForRegion(regionId)
        dao.deleteOfflineRegion(regionId)
    }

    suspend fun executeOverpass(query: String): String? = withContext(Dispatchers.IO) {
        for (endpoint in OVERPASS_ENDPOINTS) {
            val result = runCatching {
                val body = FormBody.Builder().add("data", query).build()
                val req = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", TileCacheManager.USER_AGENT)
                    .header("Accept", "application/json")
                    .post(body)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val raw = resp.body?.string().orEmpty()
                    if (raw.trimStart().startsWith("{")) raw else null
                }
            }.getOrNull()
            if (result != null) return@withContext result
        }
        null
    }

    companion object {
        private val OVERPASS_ENDPOINTS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter"
        )

        fun parseOverpassPlaces(rawJson: String, regionId: String): List<CachedOsmPlaceEntity> {
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val arr = root.optJSONArray("elements") ?: return emptyList()
            val now = System.currentTimeMillis()
            val out = ArrayList<CachedOsmPlaceEntity>(arr.length())
            for (i in 0 until arr.length()) {
                val el = arr.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val nameAr = tags.optString("name:ar").trim()
                val name = tags.optString("name").trim()
                if (nameAr.isBlank() && name.isBlank()) continue
                val center = el.optJSONObject("center")
                val lat = if (el.has("lat")) el.optDouble("lat", Double.NaN) else center?.optDouble("lat", Double.NaN) ?: Double.NaN
                val lng = if (el.has("lon")) el.optDouble("lon", Double.NaN) else center?.optDouble("lon", Double.NaN) ?: Double.NaN
                if (lat.isNaN() || lng.isNaN()) continue
                val osmType = el.optString("type", "n")
                val osmId = el.optLong("id", i.toLong())
                val categoryKey = PoiCategory.fromOsmTags(
                    amenity = tags.optString("amenity").takeIf { it.isNotBlank() },
                    shop = tags.optString("shop").takeIf { it.isNotBlank() },
                    tourism = tags.optString("tourism").takeIf { it.isNotBlank() },
                    leisure = tags.optString("leisure").takeIf { it.isNotBlank() }
                )
                val street = tags.optString("addr:street").trim()
                val city = tags.optString("addr:city").trim()
                val suburb = tags.optString("addr:suburb").trim()
                val address = listOf(street, suburb, city).filter { it.isNotBlank() }.joinToString("، ")
                out.add(
                    CachedOsmPlaceEntity(
                        id = "${osmType}_${osmId}",
                        regionId = regionId,
                        name = name.ifBlank { nameAr },
                        nameAr = nameAr,
                        address = address,
                        categoryKey = categoryKey,
                        latitude = lat,
                        longitude = lng,
                        phone = tags.optString("phone").ifBlank { tags.optString("contact:phone") }.trim(),
                        openingHours = tags.optString("opening_hours").trim(),
                        website = tags.optString("website").ifBlank { tags.optString("contact:website") }.trim(),
                        updatedAt = now
                    )
                )
            }
            return out
        }
    }
}
