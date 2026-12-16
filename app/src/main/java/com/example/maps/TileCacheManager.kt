package com.example.maps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class TileKey(
    val styleFolder: String,
    val z: Int,
    val x: Int,
    val y: Int
) {
    fun relPath(): String = "$styleFolder/$z/$x/$y.png"
}

data class ParentTileMatch(
    val bitmap: Bitmap,
    val zDiff: Int,
    val subX: Int,
    val subY: Int
)

/**
 * Memory + persistent disk cache for OpenStreetMap slippy tiles.
 * - Uses bounded LruCache to keep RAM low.
 * - Persists tiles in app-private storage (zero storage permissions needed).
 * - Tracks per-region manifest files so deleting a downloaded region never removes shared tiles
 *   and clearing temporary cache preserves downloaded offline regions.
 */
class TileCacheManager(
    context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    val rootDir = File(context.applicationContext.filesDir, "sham_maps")
    val tilesDir = File(rootDir, "tiles").apply { mkdirs() }
    val manifestsDir = File(rootDir, "manifests").apply { mkdirs() }
    val graphsDir = File(rootDir, "graphs").apply { mkdirs() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadSemaphore = Semaphore(4)
    private val inFlight = ConcurrentHashMap.newKeySet<TileKey>()
    private val failedRecently = ConcurrentHashMap<TileKey, Long>()

    private val _tileUpdates = MutableSharedFlow<TileKey>(extraBufferCapacity = 128)
    val tileUpdates: SharedFlow<TileKey> = _tileUpdates.asSharedFlow()

    private val maxCacheKb: Int = run {
        val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxMemKb / 12).coerceIn(6 * 1024, 24 * 1024)
    }

    private val memoryCache = object : LruCache<TileKey, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: TileKey, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun tileFile(key: TileKey): File = File(tilesDir, key.relPath())

    fun manifestFile(regionId: String): File = File(manifestsDir, "${regionId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.txt")

    fun graphFile(regionId: String): File = File(graphsDir, "${regionId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.gz")

    fun getMemoryCached(key: TileKey): Bitmap? {
        val bmp = memoryCache.get(key)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun hasTileOnDisk(key: TileKey): Boolean {
        val f = tileFile(key)
        return f.exists() && f.length() > 64L
    }

    /**
     * Finds the nearest zoomed-out cached ancestor tile (up to 4 zoom levels back) so smooth
     * pinch-zooming displays an instant sharp fallback instead of blank frames.
     */
    fun findBestCachedParent(key: TileKey): ParentTileMatch? {
        for (d in 1..4) {
            val pz = key.z - d
            if (pz < 0) break
            val px = key.x shr d
            val py = key.y shr d
            val parentKey = TileKey(key.styleFolder, pz, px, py)
            val bmp = getMemoryCached(parentKey)
            if (bmp != null) {
                val mask = (1 shl d) - 1
                return ParentTileMatch(bmp, d, key.x and mask, key.y and mask)
            }
        }
        return null
    }

    fun requestTile(style: MapStyleOption, isDark: Boolean, z: Int, x: Int, y: Int, allowNetwork: Boolean) {
        val maxCoord = (1 shl z.coerceIn(0, 20))
        if (y < 0 || y >= maxCoord) return
        val wrappedX = ((x % maxCoord) + maxCoord) % maxCoord
        val primaryFolder = style.cacheFolder(isDark)
        val key = TileKey(primaryFolder, z, wrappedX, y)
        if (getMemoryCached(key) != null) return
        if (!inFlight.add(key)) return

        scope.launch {
            try {
                // 1. Check disk cache for active style
                val diskBmp = decodeTileFromDisk(key)
                if (diskBmp != null) {
                    memoryCache.put(key, diskBmp)
                    _tileUpdates.tryEmit(key)
                    return@launch
                }

                // 2. If offline & looking at dark Voyager or other style, fall back to cached standard OSM tile under its own key
                if (!allowNetwork && primaryFolder != MapStyleOption.STANDARD.key) {
                    val stdKey = TileKey(MapStyleOption.STANDARD.key, z, wrappedX, y)
                    if (getMemoryCached(stdKey) == null) {
                        val stdBmp = decodeTileFromDisk(stdKey)
                        if (stdBmp != null) {
                            memoryCache.put(stdKey, stdBmp)
                            _tileUpdates.tryEmit(stdKey)
                        }
                    }
                    return@launch
                }

                if (!allowNetwork) return@launch

                // 3. Respect brief cooldown on failed tiles to avoid hammering servers
                val now = System.currentTimeMillis()
                val lastFail = failedRecently[key] ?: 0L
                if (now - lastFail < 20_000L) return@launch

                val url = style.tileUrl(z, wrappedX, y, isDark)
                val bytes = downloadSemaphore.withPermit { fetchTileBytes(url) }
                if (bytes != null && bytes.size > 64) {
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (decoded != null) {
                        writeTileBytes(key, bytes)
                        memoryCache.put(key, decoded)
                        failedRecently.remove(key)
                        _tileUpdates.tryEmit(key)
                    } else {
                        failedRecently[key] = now
                    }
                } else {
                    failedRecently[key] = now
                }
            } finally {
                inFlight.remove(key)
            }
        }
    }

    suspend fun downloadTileToDisk(style: MapStyleOption, z: Int, x: Int, y: Int): Long = withContext(Dispatchers.IO) {
        val key = TileKey(style.key, z, x, y)
        val existing = tileFile(key)
        if (existing.exists() && existing.length() > 64L) return@withContext existing.length()
        val bytes = fetchTileBytes(style.tileUrl(z, x, y, isDark = false)) ?: return@withContext -1L
        if (bytes.size <= 64) return@withContext -1L
        writeTileBytes(key, bytes)
        bytes.size.toLong()
    }

    fun writeTileBytes(key: TileKey, bytes: ByteArray) {
        runCatching {
            val file = tileFile(key)
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeBytes(bytes)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    fun saveRegionManifest(regionId: String, relPaths: List<String>) {
        runCatching {
            manifestFile(regionId).writeText(relPaths.joinToString("\n"))
        }
    }

    fun readRegionManifest(regionId: String): Set<String> {
        val f = manifestFile(regionId)
        if (!f.exists()) return emptySet()
        return runCatching {
            f.readLines().filter { it.isNotBlank() }.toHashSet()
        }.getOrDefault(emptySet())
    }

    fun allProtectedTilePaths(excludingRegionId: String? = null): Set<String> {
        val protected = HashSet<String>()
        val excludedName = excludingRegionId?.let { manifestFile(it).name }
        manifestsDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name != excludedName) {
                runCatching {
                    f.forEachLine { line -> if (line.isNotBlank()) protected.add(line) }
                }
            }
        }
        return protected
    }

    suspend fun deleteRegionFiles(regionId: String): Int = withContext(Dispatchers.IO) {
        val regionTiles = readRegionManifest(regionId)
        val keep = allProtectedTilePaths(excludingRegionId = regionId)
        var removed = 0
        for (rel in regionTiles) {
            if (rel !in keep) {
                val f = File(tilesDir, rel)
                if (f.exists() && f.delete()) removed++
            }
        }
        manifestFile(regionId).delete()
        graphFile(regionId).delete()
        removed
    }

    suspend fun clearTemporaryCache(): Long = withContext(Dispatchers.IO) {
        val protected = allProtectedTilePaths()
        var freed = 0L
        tilesDir.walkBottomUp().forEach { f ->
            if (f.isFile) {
                val rel = f.relativeTo(tilesDir).path.replace('\\', '/')
                if (rel !in protected) {
                    val len = f.length()
                    if (f.delete()) freed += len
                }
            }
        }
        memoryCache.evictAll()
        failedRecently.clear()
        freed
    }

    suspend fun computeCacheStats(regionCount: Int): OfflineCacheStats = withContext(Dispatchers.IO) {
        val protected = allProtectedTilePaths()
        var total = 0L
        var temp = 0L
        tilesDir.walkTopDown().forEach { f ->
            if (f.isFile) {
                val len = f.length()
                total += len
                val rel = f.relativeTo(tilesDir).path.replace('\\', '/')
                if (rel !in protected) temp += len
            }
        }
        graphsDir.listFiles()?.forEach { f -> if (f.isFile) total += f.length() }
        OfflineCacheStats(totalBytes = total, temporaryBytes = temp, regionCount = regionCount)
    }

    private fun decodeTileFromDisk(key: TileKey): Bitmap? {
        val f = tileFile(key)
        if (!f.exists() || f.length() <= 64L) return null
        return runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
    }

    private fun fetchTileBytes(url: String): ByteArray? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "image/png,image/*,*/*;q=0.8")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val contentType = resp.header("Content-Type").orEmpty()
            if (contentType.isNotBlank() && !contentType.startsWith("image/", ignoreCase = true)) {
                return@runCatching null
            }
            resp.body?.bytes()
        }
    }.getOrNull()

    companion object {
        const val USER_AGENT = "ShamAI-Maps-Android/1.0 (com.aistudio.shamai.vxkqmr; OpenStreetMap client)"
    }
}
