package com.example.storage

import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.example.coding.StudioProjectTemplates
import com.example.video.EffectCategory
import com.example.video.EffectsCatalogEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Lossless on-demand storage engine using Android's built-in ZIP (DEFLATE), GZIP,
 * and SHA-256 content-addressed deduplication. All managed directories live strictly
 * under filesDir/sham_smart_storage so deleting or recompressing a module can never
 * touch user projects, chats, notes, videos, or coding workspace files.
 */
class SmartStorageEngine(
    context: Context,
    private val db: SmartStorageDatabase = SmartStorageDatabase.getInstance(context),
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    private val appContext = context.applicationContext
    private val dao = db.dao()
    private val writeMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<String, Job>()

    val rootDir: File = File(appContext.filesDir, "sham_smart_storage").apply { mkdirs() }
    val blobsDir: File = File(rootDir, "blobs").apply { mkdirs() }
    val packsDir: File = File(rootDir, "packs").apply { mkdirs() }
    val activeDir: File = File(rootDir, "active").apply { mkdirs() }
    val tempDir: File = File(rootDir, "temp").apply { mkdirs() }

    private val _progress = MutableStateFlow<Map<String, ModuleProgressEvent>>(emptyMap())
    val progress: StateFlow<Map<String, ModuleProgressEvent>> = _progress.asStateFlow()

    private val _snapshot = MutableStateFlow(DeviceStorageSnapshot())
    val snapshot: StateFlow<DeviceStorageSnapshot> = _snapshot.asStateFlow()

    fun observeModules(): Flow<List<SmartStorageModuleEntity>> = dao.observeModules()

    suspend fun initialize(): Unit = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            ensureDirs()
            dao.insertModulesIgnore(defaultCatalogSeeds())
            reconcileWithDiskLocked()
        }
        refreshSnapshot()
    }

    private fun ensureDirs() {
        rootDir.mkdirs()
        blobsDir.mkdirs()
        packsDir.mkdirs()
        activeDir.mkdirs()
        tempDir.mkdirs()
    }

    private fun defaultCatalogSeeds(): List<SmartStorageModuleEntity> {
        val now = System.currentTimeMillis()
        fun seed(
            id: String,
            titleAr: String,
            descAr: String,
            cat: StorageModuleCategory,
            estCompressed: Long,
            estUnpacked: Long,
            route: String,
            latestVersion: Int = 1
        ) = SmartStorageModuleEntity(
            id = id,
            titleAr = titleAr,
            descriptionAr = descAr,
            categoryKey = cat.key,
            version = 0,
            latestVersion = latestVersion,
            statusKey = StorageModuleStatus.NOT_DOWNLOADED.key,
            compressedBytes = 0L,
            unpackedBytes = 0L,
            estimatedCompressedBytes = estCompressed,
            estimatedUnpackedBytes = estUnpacked,
            downloadedBytes = 0L,
            expectedSha256 = "",
            actualSha256 = "",
            downloadUrl = "",
            linkedRoute = route,
            lastError = "",
            updatedAtMs = now
        )
        return listOf(
            seed(
                id = "pack_fx_cinematic",
                titleAr = "حزمة المؤثرات السينمائية والفلاتر",
                descAr = "إعدادات الألوان والإضاءة والتأثيرات السينمائية المضغوطة لاستوديو المونتاج.",
                cat = StorageModuleCategory.EFFECTS_PACK,
                estCompressed = 180_000L,
                estUnpacked = 1_200_000L,
                route = "video_editor"
            ),
            seed(
                id = "pack_fx_transitions",
                titleAr = "حزمة الانتقالات والاتجاهات المعاكسة",
                descAr = "انتقالات وحركات ثنائية الاتجاه (يمين/يسار، أعلى/أسفل، تقريب/تبعيد).",
                cat = StorageModuleCategory.EFFECTS_PACK,
                estCompressed = 95_000L,
                estUnpacked = 620_000L,
                route = "video_editor"
            ),
            seed(
                id = "pack_fx_arabic",
                titleAr = "حزمة زخارف الخط العربي والنصوص",
                descAr = "أنماط عناوين وزخارف عربية جاهزة للعمل دون إنترنت.",
                cat = StorageModuleCategory.TEMPLATES,
                estCompressed = 64_000L,
                estUnpacked = 410_000L,
                route = "video_editor"
            ),
            seed(
                id = "pack_audio_sfx",
                titleAr = "حزمة المؤثرات الصوتية الأساسية",
                descAr = "ملفات WAV أصلية مضغوطة (نقرات، انتقالات، تنبيهات، نبض).",
                cat = StorageModuleCategory.AUDIO_PACK,
                estCompressed = 140_000L,
                estUnpacked = 520_000L,
                route = "video_editor"
            ),
            seed(
                id = "pack_coding_templates",
                titleAr = "حزمة قوالب استوديو البرمجة",
                descAr = "قوالب مشاريع جاهزة (HTML/CSS/JS وKotlin وFlutter) محفوظة محلياً.",
                cat = StorageModuleCategory.CODING_TEMPLATES,
                estCompressed = 28_000L,
                estUnpacked = 145_000L,
                route = "coding_lab"
            ),
            seed(
                id = "pack_local_ai_kb",
                titleAr = "حزمة المعرفة والردود المحلية",
                descAr = "قواعد معرفة عربية منظمة لتحسين المساعد المحلي عند انقطاع الإنترنت.",
                cat = StorageModuleCategory.LOCAL_AI,
                estCompressed = 32_000L,
                estUnpacked = 160_000L,
                route = "home"
            )
        )
    }

    private suspend fun reconcileWithDiskLocked() {
        val all = dao.getAllModules()
        val now = System.currentTimeMillis()
        for (mod in all) {
            val zipFile = packZipFile(mod.id)
            val activeFolder = moduleActiveDir(mod.id)
            val hasZip = zipFile.exists() && zipFile.length() > 0L
            val hasActive = activeFolder.exists() && (activeFolder.listFiles()?.isNotEmpty() == true)
            val actualCompressed = if (hasZip) zipFile.length() else 0L
            val actualUnpacked = if (hasActive) directorySizeBytes(activeFolder) else 0L
            val expectedStatus = when {
                mod.status == StorageModuleStatus.PAUSED && partFile(mod.id).exists() -> StorageModuleStatus.PAUSED
                hasActive && mod.version in 1 until mod.latestVersion -> StorageModuleStatus.UPDATE_AVAILABLE
                hasActive -> StorageModuleStatus.INSTALLED
                hasZip -> StorageModuleStatus.COMPRESSED
                else -> StorageModuleStatus.NOT_DOWNLOADED
            }
            if (expectedStatus != mod.status || actualCompressed != mod.compressedBytes || actualUnpacked != mod.unpackedBytes) {
                dao.updateModule(
                    mod.copy(
                        statusKey = expectedStatus.key,
                        compressedBytes = actualCompressed,
                        unpackedBytes = actualUnpacked,
                        downloadedBytes = if (expectedStatus == StorageModuleStatus.PAUSED) partFile(mod.id).length() else actualCompressed,
                        updatedAtMs = now
                    )
                )
            }
        }
    }

    fun packZipFile(moduleId: String): File = File(packsDir, "${sanitizeId(moduleId)}.zip")
    fun partFile(moduleId: String): File = File(tempDir, "${sanitizeId(moduleId)}.zip.part")
    fun moduleActiveDir(moduleId: String): File = File(activeDir, sanitizeId(moduleId))

    suspend fun downloadOrBuildModule(moduleId: String, unpackImmediately: Boolean = true): Result<SmartStorageModuleEntity> =
        withContext(Dispatchers.IO) {
            val job = currentCoroutineContext()[Job]
            if (job != null) activeJobs[moduleId] = job
            try {
                ensureDirs()
                val mod = dao.getModule(moduleId)
                    ?: return@withContext Result.failure(IllegalArgumentException("الحزمة غير موجودة"))
                dao.updateModule(
                    mod.copy(
                        statusKey = StorageModuleStatus.DOWNLOADING.key,
                        lastError = "",
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                val targetZip = packZipFile(moduleId)
                val tmpPart = partFile(moduleId)
                if (mod.downloadUrl.startsWith("https://")) {
                    downloadWithResume(mod, tmpPart)
                    if (mod.expectedSha256.isNotBlank()) {
                        val actual = sha256Hex(tmpPart)
                        if (!actual.equals(mod.expectedSha256, ignoreCase = true)) {
                            tmpPart.delete()
                            throw IllegalStateException("فشل التحقق من سلامة الملف (SHA-256 غير مطابق).")
                        }
                    }
                    if (targetZip.exists()) targetZip.delete()
                    if (!tmpPart.renameTo(targetZip)) {
                        tmpPart.copyTo(targetZip, overwrite = true)
                        tmpPart.delete()
                    }
                } else {
                    val entries = buildLocalPackEntries(moduleId)
                    updateProgress(moduleId, 1L, 3L)
                    currentCoroutineContext().ensureActive()
                    val stagingZip = File(tempDir, "${sanitizeId(moduleId)}_stage.zip")
                    compressEntriesToZip(entries, stagingZip)
                    updateProgress(moduleId, 2L, 3L)
                    currentCoroutineContext().ensureActive()
                    if (targetZip.exists()) targetZip.delete()
                    if (!stagingZip.renameTo(targetZip)) {
                        stagingZip.copyTo(targetZip, overwrite = true)
                        stagingZip.delete()
                    }
                }
                val zipHash = sha256Hex(targetZip)
                val compressedSize = targetZip.length()
                var unpackedSize = 0L
                val finalStatus: StorageModuleStatus
                if (unpackImmediately) {
                    val dest = moduleActiveDir(moduleId)
                    dest.deleteRecursively()
                    dest.mkdirs()
                    extractZipSafely(targetZip, dest)
                    unpackedSize = directorySizeBytes(dest)
                    finalStatus = StorageModuleStatus.INSTALLED
                } else {
                    finalStatus = StorageModuleStatus.COMPRESSED
                }
                updateProgress(moduleId, compressedSize, compressedSize.coerceAtLeast(1L))
                val updated = mod.copy(
                    version = mod.latestVersion,
                    statusKey = finalStatus.key,
                    compressedBytes = compressedSize,
                    unpackedBytes = unpackedSize,
                    downloadedBytes = compressedSize,
                    actualSha256 = zipHash,
                    expectedSha256 = mod.expectedSha256.ifBlank { zipHash },
                    lastError = "",
                    updatedAtMs = System.currentTimeMillis()
                )
                dao.updateModule(updated)
                clearProgress(moduleId)
                refreshSnapshot()
                Result.success(updated)
            } catch (ce: CancellationException) {
                val existing = dao.getModule(moduleId)
                if (existing != null && existing.status == StorageModuleStatus.DOWNLOADING) {
                    val partial = partFile(moduleId).takeIf { it.exists() }?.length() ?: 0L
                    dao.updateModule(
                        existing.copy(
                            statusKey = if (partial > 0L) StorageModuleStatus.PAUSED.key else StorageModuleStatus.NOT_DOWNLOADED.key,
                            downloadedBytes = partial,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
                clearProgress(moduleId)
                refreshSnapshot()
                throw ce
            } catch (t: Throwable) {
                val existing = dao.getModule(moduleId)
                if (existing != null) {
                    dao.updateModule(
                        existing.copy(
                            statusKey = StorageModuleStatus.ERROR.key,
                            lastError = t.message ?: "خطأ غير متوقع أثناء تجهيز الحزمة",
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
                clearProgress(moduleId)
                refreshSnapshot()
                Result.failure(t)
            } finally {
                activeJobs.remove(moduleId)
            }
        }

    fun pauseModuleDownload(moduleId: String) {
        activeJobs[moduleId]?.cancel(CancellationException("Paused by user"))
    }

    suspend fun unpackModule(moduleId: String): Result<SmartStorageModuleEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val mod = dao.getModule(moduleId) ?: error("الحزمة غير موجودة")
            val zip = packZipFile(moduleId)
            if (!zip.exists() || zip.length() == 0L) {
                return@runCatching downloadOrBuildModule(moduleId, unpackImmediately = true).getOrThrow()
            }
            if (mod.actualSha256.isNotBlank()) {
                val check = sha256Hex(zip)
                if (!check.equals(mod.actualSha256, ignoreCase = true)) {
                    error("ملف الأرشيف تالف (SHA-256 غير مطابق). أعد تحميل الحزمة.")
                }
            }
            val dest = moduleActiveDir(moduleId)
            dest.deleteRecursively()
            dest.mkdirs()
            extractZipSafely(zip, dest)
            val unpackedSize = directorySizeBytes(dest)
            val updated = mod.copy(
                statusKey = StorageModuleStatus.INSTALLED.key,
                unpackedBytes = unpackedSize,
                compressedBytes = zip.length(),
                lastError = "",
                updatedAtMs = System.currentTimeMillis()
            )
            dao.updateModule(updated)
            refreshSnapshot()
            updated
        }
    }

    /**
     * Recompresses an unpacked module to keep only its lossless ZIP archive and reclaim space.
     * Never modifies any user-created files outside filesDir/sham_smart_storage.
     */
    suspend fun recompressModule(moduleId: String): Result<SmartStorageModuleEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val mod = dao.getModule(moduleId) ?: error("الحزمة غير موجودة")
            val zip = packZipFile(moduleId)
            val dest = moduleActiveDir(moduleId)
            if (!zip.exists() && dest.exists()) {
                val entries = collectDirectoryEntries(dest)
                if (entries.isEmpty()) error("لا توجد ملفات لإعادة ضغطها")
                val stage = File(tempDir, "${sanitizeId(moduleId)}_repack.zip")
                compressEntriesToZip(entries, stage)
                stage.copyTo(zip, overwrite = true)
                stage.delete()
            }
            if (!zip.exists()) error("الحزمة غير محمّلة بعد")
            dest.deleteRecursively()
            val updated = mod.copy(
                statusKey = StorageModuleStatus.COMPRESSED.key,
                compressedBytes = zip.length(),
                unpackedBytes = 0L,
                actualSha256 = sha256Hex(zip),
                lastError = "",
                updatedAtMs = System.currentTimeMillis()
            )
            dao.updateModule(updated)
            refreshSnapshot()
            updated
        }
    }

    /**
     * Deletes ONLY the module's compressed archive, active unpacked directory, and partial temp file.
     * User projects, chats, videos, notes, and coding files are never touched.
     */
    suspend fun deleteModule(moduleId: String): Result<SmartStorageModuleEntity> = withContext(Dispatchers.IO) {
        runCatching {
            pauseModuleDownload(moduleId)
            val mod = dao.getModule(moduleId) ?: error("الحزمة غير موجودة")
            packZipFile(moduleId).delete()
            partFile(moduleId).delete()
            moduleActiveDir(moduleId).deleteRecursively()
            val updated = mod.copy(
                version = 0,
                statusKey = StorageModuleStatus.NOT_DOWNLOADED.key,
                compressedBytes = 0L,
                unpackedBytes = 0L,
                downloadedBytes = 0L,
                actualSha256 = "",
                lastError = "",
                updatedAtMs = System.currentTimeMillis()
            )
            dao.updateModule(updated)
            refreshSnapshot()
            updated
        }
    }

    suspend fun clearTempFilesSafely(): Long = withContext(Dispatchers.IO) {
        var reclaimed = 0L
        tempDir.listFiles()?.forEach { f ->
            if (!f.name.endsWith(".part") || activeJobs.keys.none { f.name.startsWith(sanitizeId(it)) }) {
                reclaimed += if (f.isDirectory) directorySizeBytes(f) else f.length()
                f.deleteRecursively()
            }
        }
        appContext.cacheDir?.listFiles()?.forEach { f ->
            if (f.name.startsWith("sham_tmp_") || f.name.endsWith(".tmp")) {
                reclaimed += if (f.isDirectory) directorySizeBytes(f) else f.length()
                f.deleteRecursively()
            }
        }
        refreshSnapshot()
        reclaimed
    }

    suspend fun storeBlobDedup(bytes: ByteArray): BlobRefEntity = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            ensureDirs()
            val hash = sha256Hex(bytes)
            val existing = dao.getBlob(hash)
            val now = System.currentTimeMillis()
            if (existing != null && File(existing.filePath).exists()) {
                val bumped = existing.copy(refCount = existing.refCount + 1, updatedAtMs = now)
                dao.upsertBlob(bumped)
                refreshSnapshotInternal()
                return@withLock bumped
            }
            val file = File(blobsDir, "$hash.blob")
            file.writeBytes(bytes)
            val created = BlobRefEntity(
                sha256 = hash,
                filePath = file.absolutePath,
                sizeBytes = bytes.size.toLong(),
                refCount = 1,
                updatedAtMs = now
            )
            dao.upsertBlob(created)
            refreshSnapshotInternal()
            created
        }
    }

    suspend fun releaseBlob(sha256: String): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val existing = dao.getBlob(sha256) ?: return@withLock false
            val nextCount = existing.refCount - 1
            if (nextCount <= 0) {
                File(existing.filePath).delete()
                dao.deleteBlob(sha256)
            } else {
                dao.upsertBlob(existing.copy(refCount = nextCount, updatedAtMs = System.currentTimeMillis()))
            }
            refreshSnapshotInternal()
            true
        }
    }

    suspend fun refreshSnapshot(): DeviceStorageSnapshot = withContext(Dispatchers.IO) {
        refreshSnapshotInternal()
    }

    private suspend fun refreshSnapshotInternal(): DeviceStorageSnapshot {
        val statPath = runCatching { appContext.filesDir.absolutePath }
            .getOrElse { Environment.getDataDirectory().absolutePath }
        val (totalDev, freeDev) = runCatching {
            val sf = StatFs(statPath)
            sf.totalBytes to sf.availableBytes
        }.getOrDefault(0L to 0L)
        val baseApk = runCatching {
            val src = appContext.applicationInfo?.sourceDir
            if (src.isNullOrBlank()) 0L else File(src).takeIf { it.exists() }?.length() ?: 0L
        }.getOrDefault(0L)
        val modules = dao.getAllModules()
        val compressedBytes = modules
            .filter { it.status != StorageModuleStatus.NOT_DOWNLOADED }
            .sumOf { it.compressedBytes.coerceAtLeast(0L) }
        val installedBytes = modules
            .filter { it.status == StorageModuleStatus.INSTALLED || it.status == StorageModuleStatus.UPDATE_AVAILABLE }
            .sumOf { it.unpackedBytes.coerceAtLeast(0L) }
        val blobs = dao.getAllBlobs()
        val sharedBlobsBytes = blobs.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val dedupSavedBytes = blobs.sumOf {
            if (it.refCount > 1) it.sizeBytes * (it.refCount - 1) else 0L
        }
        val tempBytes = directorySizeBytes(tempDir)
        val mapsDir = File(appContext.filesDir, "osm_tiles")
        val mapsBytes = if (mapsDir.exists()) directorySizeBytes(mapsDir) else 0L
        val snap = DeviceStorageSnapshot(
            totalDeviceBytes = totalDev,
            freeDeviceBytes = freeDev,
            baseApkBytes = baseApk,
            compressedModulesBytes = compressedBytes,
            installedModulesBytes = installedBytes,
            sharedBlobsBytes = sharedBlobsBytes,
            dedupSavedBytes = dedupSavedBytes,
            tempCacheBytes = tempBytes,
            mapsCacheBytes = mapsBytes,
            measuredAtMs = System.currentTimeMillis()
        )
        _snapshot.value = snap
        return snap
    }

    private suspend fun downloadWithResume(mod: SmartStorageModuleEntity, destPart: File) {
        val existingBytes = if (destPart.exists()) destPart.length() else 0L
        val reqBuilder = Request.Builder().url(mod.downloadUrl)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }
        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful && response.code != 206) {
                error("فشل التنزيل برمز ${response.code}")
            }
            val body = response.body ?: error("استجابة فارغة من الخادم")
            val isAppend = response.code == 206 && existingBytes > 0L
            val contentLen = body.contentLength()
            val total = if (contentLen > 0L) (if (isAppend) existingBytes + contentLen else contentLen) else mod.estimatedCompressedBytes
            var written = if (isAppend) existingBytes else 0L
            if (!isAppend && destPart.exists()) destPart.delete()
            FileOutputStream(destPart, isAppend).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(16 * 1024)
                    var read = input.read(buf)
                    while (read >= 0) {
                        currentCoroutineContext().ensureActive()
                        out.write(buf, 0, read)
                        written += read
                        updateProgress(mod.id, written, total.coerceAtLeast(1L))
                        read = input.read(buf)
                    }
                }
            }
        }
    }

    private fun buildLocalPackEntries(moduleId: String): List<Pair<String, ByteArray>> = when (moduleId) {
        "pack_fx_cinematic" -> buildEffectsPack(
            "cinematic",
            listOf(EffectCategory.FILTER_LUT, EffectCategory.LIGHT_LEAK, EffectCategory.VISUAL_FX)
        )
        "pack_fx_transitions" -> buildEffectsPack(
            "transitions",
            listOf(EffectCategory.TRANSITION, EffectCategory.PARTICLES, EffectCategory.FRAME_OVERLAY)
        )
        "pack_fx_arabic" -> buildEffectsPack(
            "arabic",
            listOf(EffectCategory.TEXT_ANIM, EffectCategory.FRAME_OVERLAY)
        )
        "pack_audio_sfx" -> listOf(
            "manifest.json" to """{"id":"pack_audio_sfx","format":"pcm_16bit_mono_16khz","count":4}""".toByteArray(),
            "click_soft.wav" to synthesizeToneWav(880.0, 90),
            "whoosh_rise.wav" to synthesizeSweepWav(220.0, 1100.0, 260),
            "chime_done.wav" to synthesizeToneWav(1320.0, 220),
            "pulse_low.wav" to synthesizeToneWav(196.0, 240)
        )
        "pack_coding_templates" -> {
            val out = mutableListOf<Pair<String, ByteArray>>()
            for (tpl in StudioProjectTemplates.starterTemplates) {
                val files = StudioProjectTemplates.createTemplateFiles(tpl.id, tpl.titleAr)
                for (f in files) {
                    out += "${tpl.id}/${f.path.trimStart('/')}" to f.content.toByteArray(Charsets.UTF_8)
                }
            }
            out += "manifest.json" to """{"id":"pack_coding_templates","templates":${StudioProjectTemplates.starterTemplates.size}}""".toByteArray()
            out
        }
        "pack_local_ai_kb" -> {
            val kb = JSONObject()
                .put("id", "pack_local_ai_kb")
                .put("language", "ar-SY")
                .put(
                    "topics",
                    JSONArray()
                        .put(JSONObject().put("key", "montage").put("tip", "استخدم أدوات القص والانتقالات الثنائية والمؤثرات داخل استوديو المونتاج دون الحاجة للإنترنت."))
                        .put(JSONObject().put("key", "coding").put("tip", "احفظ مشروعك محلياً في استوديو البرمجة وصدّره بصيغة ZIP في أي وقت."))
                        .put(JSONObject().put("key", "maps").put("tip", "نزّل منطقتك في خرائط Sham AI لتصفح الشوارع والتوجيه المحلي أوفلاين."))
                        .put(JSONObject().put("key", "storage").put("tip", "يمكنك إعادة ضغط الحزم غير المستخدمة لتوفير المساحة دون حذف مشاريعك."))
                )
            listOf("knowledge_ar.json" to kb.toString(2).toByteArray(Charsets.UTF_8))
        }
        else -> listOf("readme.txt" to "Sham AI pack $moduleId".toByteArray())
    }

    private fun buildEffectsPack(name: String, categories: List<EffectCategory>): List<Pair<String, ByteArray>> {
        val all = EffectsCatalogEngine.allPresets()
        val filtered = all.filter { it.category in categories }
        val arr = JSONArray()
        for (p in filtered) {
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("titleAr", p.titleAr)
                    .put("category", p.category.key)
                    .put("rendererKey", p.rendererKey)
                    .put("defaultIntensity", p.defaultTweaks.intensity.toDouble())
            )
        }
        val manifest = JSONObject()
            .put("pack", name)
            .put("count", filtered.size)
            .put("engine", "ShamAI")
        return listOf(
            "manifest.json" to manifest.toString(2).toByteArray(Charsets.UTF_8),
            "presets.json" to arr.toString().toByteArray(Charsets.UTF_8)
        )
    }

    private fun synthesizeToneWav(freqHz: Double, durationMs: Int, sampleRate: Int = 16000): ByteArray {
        val count = (sampleRate * durationMs) / 1000
        val pcm = ByteArray(count * 2)
        for (i in 0 until count) {
            val env = (1.0 - i.toDouble() / count.toDouble()).coerceAtLeast(0.0)
            val sample = (kotlin.math.sin(2.0 * Math.PI * freqHz * i / sampleRate) * 14000.0 * env).toInt().toShort()
            pcm[i * 2] = (sample.toInt() and 0xFF).toByte()
            pcm[i * 2 + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
        }
        return wrapPcmAsWav(pcm, sampleRate)
    }

    private fun synthesizeSweepWav(startHz: Double, endHz: Double, durationMs: Int, sampleRate: Int = 16000): ByteArray {
        val count = (sampleRate * durationMs) / 1000
        val pcm = ByteArray(count * 2)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count.toDouble()
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * Math.PI * freq / sampleRate
            val env = kotlin.math.sin(Math.PI * t)
            val sample = (kotlin.math.sin(phase) * 12000.0 * env).toInt().toShort()
            pcm[i * 2] = (sample.toInt() and 0xFF).toByte()
            pcm[i * 2 + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
        }
        return wrapPcmAsWav(pcm, sampleRate)
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int): ByteArray {
        val out = ByteArrayOutputStream(44 + pcm.size)
        fun writeLeInt(v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
        }
        fun writeLeShort(v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
        }
        out.write("RIFF".toByteArray())
        writeLeInt(36 + pcm.size)
        out.write("WAVEfmt ".toByteArray())
        writeLeInt(16)
        writeLeShort(1) // PCM
        writeLeShort(1) // Mono
        writeLeInt(sampleRate)
        writeLeInt(sampleRate * 2)
        writeLeShort(2)
        writeLeShort(16)
        out.write("data".toByteArray())
        writeLeInt(pcm.size)
        out.write(pcm)
        return out.toByteArray()
    }

    private fun updateProgress(moduleId: String, done: Long, total: Long) {
        val frac = (done.toFloat() / total.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        _progress.update { it + (moduleId to ModuleProgressEvent(moduleId, done, total, frac)) }
    }

    private fun clearProgress(moduleId: String) {
        _progress.update { it - moduleId }
    }

    companion object {
        private const val MAX_ZIP_ENTRIES = 2_000
        private const val MAX_ZIP_TOTAL_BYTES = 250L * 1024L * 1024L

        fun sanitizeId(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "module" }

        fun directorySizeBytes(dir: File): Long {
            if (!dir.exists()) return 0L
            if (dir.isFile) return dir.length()
            var total = 0L
            dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
            return total
        }

        fun collectDirectoryEntries(dir: File): List<Pair<String, ByteArray>> {
            val base = dir.canonicalFile.toPath()
            val list = mutableListOf<Pair<String, ByteArray>>()
            dir.walkTopDown().filter { it.isFile }.forEach { f ->
                val rel = base.relativize(f.canonicalFile.toPath()).toString().replace('\\', '/')
                list += rel to f.readBytes()
            }
            return list
        }

        fun compressEntriesToZip(entries: List<Pair<String, ByteArray>>, outFile: File) {
            outFile.parentFile?.mkdirs()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
                zos.setLevel(Deflater.BEST_COMPRESSION)
                for ((name, bytes) in entries) {
                    val cleanName = name.trimStart('/')
                    require(!cleanName.contains("..")) { "Invalid zip entry path: $name" }
                    zos.putNextEntry(ZipEntry(cleanName))
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
        }

        /**
         * Safely extracts a ZIP archive into [destDir] with canonical-path Zip Slip protection,
         * entry count cap, and total uncompressed byte cap.
         */
        fun extractZipSafely(zipFile: File, destDir: File): Int {
            val canonicalDest = destDir.canonicalFile
            canonicalDest.mkdirs()
            var count = 0
            var totalBytes = 0L
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                val buf = ByteArray(16 * 1024)
                while (entry != null) {
                    count++
                    if (count > MAX_ZIP_ENTRIES) {
                        throw SecurityException("ZIP archive exceeds maximum entry limit.")
                    }
                    val outFile = File(canonicalDest, entry.name).canonicalFile
                    if (!outFile.path.startsWith(canonicalDest.path + File.separator)) {
                        throw SecurityException("Blocked Zip Slip path traversal: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            var read = zis.read(buf)
                            while (read > 0) {
                                totalBytes += read
                                if (totalBytes > MAX_ZIP_TOTAL_BYTES) {
                                    throw SecurityException("ZIP archive exceeds maximum unpacked size.")
                                }
                                fos.write(buf, 0, read)
                                read = zis.read(buf)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            return count
        }

        fun compressGzip(input: ByteArray): ByteArray {
            val baos = ByteArrayOutputStream()
            GZIPOutputStream(baos).use { it.write(input) }
            return baos.toByteArray()
        }

        fun decompressGzip(compressed: ByteArray): ByteArray {
            GZIPInputStream(ByteArrayInputStream(compressed)).use { return it.readBytes() }
        }

        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun sha256Hex(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { fis ->
                val buf = ByteArray(16 * 1024)
                var read = fis.read(buf)
                while (read > 0) {
                    md.update(buf, 0, read)
                    read = fis.read(buf)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
