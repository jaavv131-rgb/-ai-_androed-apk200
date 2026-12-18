package com.example.video

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.ai.ShamAiRepository
import com.example.ai.ShamModelTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class EffectsLibraryRepository(context: Context) {
    private val appContext = context.applicationContext
    private val effectsRoot = File(appContext.filesDir, "sham_effects").apply { mkdirs() }
    private val cacheDir = File(effectsRoot, "cache").apply { mkdirs() }
    private val customDir = File(effectsRoot, "custom").apply { mkdirs() }
    private val officialPacksDir = File(effectsRoot, "official_packs").apply { mkdirs() }
    private val favoritesFile = File(effectsRoot, "favorites.json")
    private val downloadsFile = File(effectsRoot, "downloaded_manifest.json")
    private val customPresetsFile = File(effectsRoot, "custom_presets.json")
    private val recentFile = File(effectsRoot, "recent.json")
    private val templatesFile = File(effectsRoot, "chain_templates.json")
    private val downloadedPacksFile = File(effectsRoot, "downloaded_packs.json")
    private val officialPacksFile = File(effectsRoot, "official_packs.json")
    private val onlyOfficialModeFile = File(effectsRoot, "only_official_mode.txt")

    val builtInCatalog: List<EffectPreset>
        get() = EffectsCatalogEngine.allPresets()

    val totalBuiltInCount: Int
        get() = EffectsCatalogEngine.totalCount

    fun findBuiltInById(id: String): EffectPreset? = EffectsCatalogEngine.findById(id)

    suspend fun getAllPresets(): List<EffectPreset> = withContext(Dispatchers.IO) {
        loadCustomPresets() + builtInCatalog
    }

    suspend fun loadCustomPresetsList(): List<EffectPreset> = withContext(Dispatchers.IO) {
        loadCustomPresets()
    }

    suspend fun loadRecentIds(): List<String> = withContext(Dispatchers.IO) {
        if (!recentFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(recentFile.readText(StandardCharsets.UTF_8))
            buildList { for (i in 0 until arr.length()) add(arr.getString(i)) }
        }.getOrDefault(emptyList())
    }

    suspend fun recordRecentEffect(presetId: String): List<String> = withContext(Dispatchers.IO) {
        val updated = (listOf(presetId) + loadRecentIds().filterNot { it == presetId }).take(40)
        recentFile.writeText(JSONArray(updated).toString(), StandardCharsets.UTF_8)
        updated
    }

    suspend fun loadChainTemplates(): List<EffectChainTemplate> = withContext(Dispatchers.IO) {
        if (!templatesFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(templatesFile.readText(StandardCharsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val lArr = o.optJSONArray("layers") ?: JSONArray()
                    val layers = buildList {
                        for (j in 0 until lArr.length()) {
                            val l = lArr.getJSONObject(j)
                            add(
                                AppliedEffectLayer(
                                    presetId = l.getString("presetId"),
                                    titleAr = l.optString("titleAr", "تأثير"),
                                    category = EffectCategory.fromKey(l.optString("category")),
                                    rendererKey = l.optString("rendererKey", "vfx_pulse"),
                                    startMs = l.optLong("startMs", 0L),
                                    endMs = l.optLong("endMs", 3000L),
                                    tweaks = EffectTweakParams(
                                        intensity = l.optDouble("intensity", 0.75).toFloat(),
                                        speed = l.optDouble("speed", 1.0).toFloat(),
                                        tintColorHex = l.optLong("tintColorHex", 0xFF10B981L),
                                        directionDeg = l.optDouble("directionDeg", 0.0).toFloat(),
                                        durationMs = l.optLong("durationMs", 3000L),
                                        reversed = l.optBoolean("reversed", false)
                                    ),
                                    isVisible = l.optBoolean("isVisible", true),
                                    opacity = l.optDouble("opacity", 1.0).toFloat()
                                )
                            )
                        }
                    }
                    add(
                        EffectChainTemplate(
                            id = o.getString("id"),
                            titleAr = o.optString("titleAr", "قالب محفوظ"),
                            layers = layers,
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveChainTemplate(titleAr: String, layers: List<AppliedEffectLayer>): List<EffectChainTemplate> =
        withContext(Dispatchers.IO) {
            val clean = titleAr.trim().ifBlank { "قالب مؤثرات" }
            val current = loadChainTemplates().toMutableList()
            current.add(0, EffectChainTemplate(titleAr = clean, layers = layers))
            persistChainTemplates(current.take(30))
            current.take(30)
        }

    suspend fun deleteChainTemplate(templateId: String): List<EffectChainTemplate> = withContext(Dispatchers.IO) {
        val next = loadChainTemplates().filterNot { it.id == templateId }
        persistChainTemplates(next)
        next
    }

    private fun persistChainTemplates(list: List<EffectChainTemplate>) {
        val arr = JSONArray()
        list.forEach { tpl ->
            arr.put(JSONObject().apply {
                put("id", tpl.id)
                put("titleAr", tpl.titleAr)
                put("createdAt", tpl.createdAt)
                put("layers", JSONArray().apply {
                    tpl.layers.forEach { l ->
                        put(JSONObject().apply {
                            put("presetId", l.presetId)
                            put("titleAr", l.titleAr)
                            put("category", l.category.key)
                            put("rendererKey", l.rendererKey)
                            put("startMs", l.startMs)
                            put("endMs", l.endMs)
                            put("intensity", l.tweaks.intensity.toDouble())
                            put("speed", l.tweaks.speed.toDouble())
                            put("tintColorHex", l.tweaks.tintColorHex)
                            put("directionDeg", l.tweaks.directionDeg.toDouble())
                            put("durationMs", l.tweaks.durationMs)
                            put("reversed", l.tweaks.reversed)
                            put("isVisible", l.isVisible)
                            put("opacity", l.opacity.toDouble())
                        })
                    }
                })
            })
        }
        templatesFile.writeText(arr.toString(2), StandardCharsets.UTF_8)
    }

    suspend fun loadFavoriteIds(): Set<String> = withContext(Dispatchers.IO) {
        if (!favoritesFile.exists()) return@withContext emptySet()
        runCatching {
            val arr = JSONArray(favoritesFile.readText(StandardCharsets.UTF_8))
            buildSet { for (i in 0 until arr.length()) add(arr.getString(i)) }
        }.getOrDefault(emptySet())
    }

    suspend fun toggleFavorite(presetId: String): Set<String> = withContext(Dispatchers.IO) {
        val current = loadFavoriteIds().toMutableSet()
        if (!current.add(presetId)) current.remove(presetId)
        favoritesFile.writeText(JSONArray(current.toList()).toString(), StandardCharsets.UTF_8)
        current
    }

    suspend fun loadDownloadedIds(): Set<String> = withContext(Dispatchers.IO) {
        if (!downloadsFile.exists()) return@withContext emptySet()
        runCatching {
            val obj = JSONObject(downloadsFile.readText(StandardCharsets.UTF_8))
            obj.keys().asSequence().filter { presetId ->
                val path = obj.optString(presetId)
                path.isNotBlank() && File(path).exists()
            }.toSet()
        }.getOrDefault(emptySet())
    }

    /**
     * Downloads/generates an offline-ready asset file for the preset in filesDir/sham_effects/cache/:
     * - AUDIO_SFX -> real 16-bit PCM WAV file playable & mixable offline
     * - Other categories -> deterministic offline config + 1D/tint lookup JSON cache
     */
    suspend fun cachePresetOffline(preset: EffectPreset): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val sfxStyle = preset.sfxWaveStyle
            val outFile = if ((preset.category == EffectCategory.AUDIO_SFX || preset.category == EffectCategory.AUDIO_VOICE_FX) && sfxStyle != null) {
                val wavFile = File(cacheDir, "${preset.id}.wav")
                val pcmBytes = synthesizeSfxPcm(
                    style = sfxStyle,
                    durationMs = preset.defaultTweaks.durationMs.coerceIn(400L, 3000L),
                    pitchFactor = preset.defaultTweaks.speed.toDouble().coerceIn(0.6, 1.8),
                    echoEnabled = preset.category == EffectCategory.AUDIO_VOICE_FX
                )
                writeWavFile(wavFile, pcmBytes, sampleRate = 22050)
                wavFile
            } else {
                val cfgFile = File(cacheDir, "${preset.id}.json")
                val json = JSONObject().apply {
                    put("id", preset.id)
                    put("rendererKey", preset.rendererKey)
                    put("category", preset.category.key)
                    put("intensity", preset.defaultTweaks.intensity.toDouble())
                    put("speed", preset.defaultTweaks.speed.toDouble())
                    put("tintColorHex", preset.defaultTweaks.tintColorHex)
                    put("cachedAt", System.currentTimeMillis())
                }
                cfgFile.writeText(json.toString(2), StandardCharsets.UTF_8)
                cfgFile
            }
            val manifest = if (downloadsFile.exists()) {
                runCatching { JSONObject(downloadsFile.readText(StandardCharsets.UTF_8)) }.getOrDefault(JSONObject())
            } else JSONObject()
            manifest.put(preset.id, outFile.absolutePath)
            downloadsFile.writeText(manifest.toString(2), StandardCharsets.UTF_8)
            outFile
        }
    }

    suspend fun getOrCreateAudioSfxFile(preset: EffectPreset): File = withContext(Dispatchers.IO) {
        if (preset.customAssetPath.isNotBlank() && File(preset.customAssetPath).exists()) {
            return@withContext File(preset.customAssetPath)
        }
        val cached = File(cacheDir, "${preset.id}.wav")
        if (cached.exists()) return@withContext cached
        cachePresetOffline(preset).getOrThrow()
    }

    /**
     * Returns or synthesizes a cached WAV for a preset's paired audio effect (or primary SFX).
     */
    suspend fun getOrCreatePairedSfxFile(preset: EffectPreset): File? = withContext(Dispatchers.IO) {
        if (preset.sfxWaveStyle != null) {
            return@withContext runCatching { getOrCreateAudioSfxFile(preset) }.getOrNull()
        }
        val style = preset.pairedSfxStyle ?: return@withContext null
        val pitchBucket = (preset.pairedSfxPitch.coerceIn(0.6f, 1.8f) * 100f).toInt()
        val cached = File(cacheDir, "paired_${style.key}_p${pitchBucket}.wav")
        if (cached.exists()) return@withContext cached
        runCatching {
            val durMs = when (style) {
                SfxWaveStyle.CAMERA_FLASH, SfxWaveStyle.SHUTTER_CLICK, SfxWaveStyle.UI_CLICK,
                SfxWaveStyle.BEAT_SNAP, SfxWaveStyle.CARTOON_POP -> 420L
                SfxWaveStyle.WHOOSH, SfxWaveStyle.REVERSE_WHOOSH, SfxWaveStyle.FAST_SWISH,
                SfxWaveStyle.SWOOSH_DEEP, SfxWaveStyle.GLITCH_SPARK -> 680L
                else -> 880L
            }
            val pcm = synthesizeSfxPcm(
                style = style,
                durationMs = durMs,
                sampleRate = 22050,
                pitchFactor = preset.pairedSfxPitch.toDouble().coerceIn(0.6, 1.8),
                echoEnabled = false
            )
            writeWavFile(cached, pcm, sampleRate = 22050)
            cached
        }.getOrNull()
    }

    suspend fun loadDownloadedPackKeys(): Set<String> = withContext(Dispatchers.IO) {
        if (!downloadedPacksFile.exists()) return@withContext emptySet()
        runCatching {
            val arr = JSONArray(downloadedPacksFile.readText(StandardCharsets.UTF_8))
            buildSet { for (i in 0 until arr.length()) add(arr.getString(i)) }
        }.getOrDefault(emptySet())
    }

    /**
     * Caches a complete curated offline pack for [category] (JSON configs for visual/filter
     * presets, synthesized 16-bit PCM WAVs for audio presets) and marks the pack installed.
     */
    suspend fun cacheCategoryPackOffline(category: EffectCategory): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val items = builtInCatalog.filter { it.category == category }
            val isAudio = category == EffectCategory.AUDIO_SFX || category == EffectCategory.AUDIO_VOICE_FX
            val limit = if (isAudio) 18 else 64
            val batch = items.take(limit)
            val manifest = if (downloadsFile.exists()) {
                runCatching { JSONObject(downloadsFile.readText(StandardCharsets.UTF_8)) }.getOrDefault(JSONObject())
            } else JSONObject()

            var cachedCount = 0
            batch.forEach { preset ->
                val sfxStyle = preset.sfxWaveStyle
                val outFile = if (isAudio && sfxStyle != null) {
                    val wavFile = File(cacheDir, "${preset.id}.wav")
                    if (!wavFile.exists()) {
                        val pcm = synthesizeSfxPcm(
                            style = sfxStyle,
                            durationMs = preset.defaultTweaks.durationMs.coerceIn(400L, 1800L),
                            pitchFactor = preset.defaultTweaks.speed.toDouble().coerceIn(0.6, 1.8),
                            echoEnabled = category == EffectCategory.AUDIO_VOICE_FX
                        )
                        writeWavFile(wavFile, pcm, sampleRate = 22050)
                    }
                    wavFile
                } else {
                    val cfgFile = File(cacheDir, "${preset.id}.json")
                    if (!cfgFile.exists()) {
                        val json = JSONObject().apply {
                            put("id", preset.id)
                            put("rendererKey", preset.rendererKey)
                            put("category", preset.category.key)
                            put("intensity", preset.defaultTweaks.intensity.toDouble())
                            put("speed", preset.defaultTweaks.speed.toDouble())
                            put("tintColorHex", preset.defaultTweaks.tintColorHex)
                            put("cachedAt", System.currentTimeMillis())
                        }
                        cfgFile.writeText(json.toString(), StandardCharsets.UTF_8)
                    }
                    cfgFile
                }
                manifest.put(preset.id, outFile.absolutePath)
                cachedCount++
            }
            downloadsFile.writeText(manifest.toString(2), StandardCharsets.UTF_8)
            val packs = loadDownloadedPackKeys().toMutableSet()
            packs.add(category.key)
            downloadedPacksFile.writeText(JSONArray(packs.toList()).toString(), StandardCharsets.UTF_8)
            cachedCount
        }
    }

    suspend fun loadOnlyOfficialMode(): Boolean = withContext(Dispatchers.IO) {
        onlyOfficialModeFile.exists() && runCatching {
            onlyOfficialModeFile.readText(StandardCharsets.UTF_8).trim() == "1"
        }.getOrDefault(false)
    }

    suspend fun setOnlyOfficialMode(enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        onlyOfficialModeFile.writeText(if (enabled) "1" else "0", StandardCharsets.UTF_8)
        enabled
    }

    suspend fun loadOfficialPacks(): List<OfficialEffectPack> = withContext(Dispatchers.IO) {
        if (!officialPacksFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(officialPacksFile.readText(StandardCharsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val dirPath = o.optString("directoryPath", "")
                    if (dirPath.isBlank() || File(dirPath).exists()) {
                        add(
                            OfficialEffectPack(
                                id = o.getString("id"),
                                title = o.optString("title", "حزمة رسمية"),
                                sourceLabel = o.optString("sourceLabel", "حزمة رسمية مستوردة"),
                                licenseNote = o.optString("licenseNote", "مرخّصة بواسطة المستخدم"),
                                sha256Short = o.optString("sha256Short", ""),
                                itemCount = o.optInt("itemCount", 0),
                                importedAt = o.optLong("importedAt", System.currentTimeMillis()),
                                directoryPath = dirPath
                            )
                        )
                    }
                }
            }.sortedByDescending { it.importedAt }
        }.getOrDefault(emptyList())
    }

    private fun saveOfficialPacks(packs: List<OfficialEffectPack>) {
        val arr = JSONArray()
        packs.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("title", p.title)
                put("sourceLabel", p.sourceLabel)
                put("licenseNote", p.licenseNote)
                put("sha256Short", p.sha256Short)
                put("itemCount", p.itemCount)
                put("importedAt", p.importedAt)
                put("directoryPath", p.directoryPath)
            })
        }
        officialPacksFile.writeText(arr.toString(2), StandardCharsets.UTF_8)
    }

    suspend fun deleteOfficialPack(packId: String): Pair<List<OfficialEffectPack>, List<EffectPreset>> =
        withContext(Dispatchers.IO) {
            val packs = loadOfficialPacks()
            val target = packs.firstOrNull { it.id == packId }
            if (target != null && target.directoryPath.isNotBlank()) {
                runCatching { File(target.directoryPath).deleteRecursively() }
            }
            val remainingPacks = packs.filterNot { it.id == packId }
            saveOfficialPacks(remainingPacks)
            val remainingCustom = loadCustomPresets().filterNot { it.sourcePackId == packId }
            saveCustomPresets(remainingCustom)
            remainingPacks to remainingCustom
        }

    suspend fun importOfficialPackFromUri(
        uri: Uri,
        customTitle: String = "",
        licenseNote: String = ""
    ): Result<Pair<OfficialEffectPack, List<EffectPreset>>> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri).ifBlank { "official_pack.zip" }
            val input = appContext.contentResolver.openInputStream(uri)
                ?: error("تعذر فتح ملف الحزمة المختار.")
            input.use { ins ->
                importOfficialPackZipStream(ins, displayName, customTitle, licenseNote).getOrThrow()
            }
        }
    }

    /**
     * Securely imports a user-provided authorized/official ZIP asset pack locally:
     * - Protects against ZipSlip traversal, oversized archives (>60MB unpacked), and dot/secret/executable entries.
     * - Supports optional manifest.json (title, source, license, items[]), .cube LUTs, .png/.webp/.jpg overlays,
     *   .wav/.mp3/.m4a/.ogg audio/SFX, and .json effect presets.
     */
    suspend fun importOfficialPackZipStream(
        inputStream: InputStream,
        suggestedFileName: String = "official_pack.zip",
        customTitle: String = "",
        licenseNote: String = ""
    ): Result<Pair<OfficialEffectPack, List<EffectPreset>>> = withContext(Dispatchers.IO) {
        runCatching {
            val packId = "pack_${UUID.randomUUID().toString().take(8)}"
            val packDir = File(officialPacksDir, packId).apply { mkdirs() }
            val canonicalRoot = packDir.canonicalPath + File.separator

            val maxTotalBytes = 60L * 1024L * 1024L
            val maxFiles = 120
            var totalBytes = 0L
            var extractedFiles = 0
            val allowedExts = setOf("cube", "png", "webp", "jpg", "jpeg", "wav", "mp3", "m4a", "ogg", "json")
            val extractedEntries = mutableListOf<Pair<String, File>>()
            var manifestJson: JSONObject? = null

            val digest = MessageDigest.getInstance("SHA-256")
            val dis = DigestInputStream(inputStream, digest)
            ZipInputStream(dis).use { zip ->
                val buf = ByteArray(16 * 1024)
                var entry = zip.nextEntry
                while (entry != null) {
                    val rawName = entry.name.replace('\\', '/')
                    if (!entry.isDirectory &&
                        !rawName.startsWith("/") &&
                        !rawName.contains("..") &&
                        !rawName.startsWith("__MACOSX/") &&
                        !rawName.contains("/__MACOSX/")
                    ) {
                        val segments = rawName.split('/').filter { it.isNotBlank() && it != "." }
                        val fileName = segments.lastOrNull().orEmpty()
                        val ext = fileName.substringAfterLast('.', "").lowercase()
                        val isHiddenOrSecret = segments.any { it.startsWith(".") } ||
                            fileName.equals(".env", ignoreCase = true) ||
                            ext in setOf("sh", "dex", "jar", "so", "apk", "exe", "bat")
                        if (!isHiddenOrSecret && ext in allowedExts && extractedFiles < maxFiles) {
                            val relPath = segments.joinToString("/")
                            val outFile = File(packDir, relPath)
                            if (outFile.canonicalPath.startsWith(canonicalRoot)) {
                                outFile.parentFile?.mkdirs()
                                outFile.outputStream().use { out ->
                                    while (true) {
                                        val read = zip.read(buf)
                                        if (read <= 0) break
                                        totalBytes += read
                                        require(totalBytes <= maxTotalBytes) {
                                            packDir.deleteRecursively()
                                            "حجم الحزمة بعد فك الضغط يتجاوز 60 ميغابايت."
                                        }
                                        out.write(buf, 0, read)
                                    }
                                }
                                if (fileName.equals("manifest.json", ignoreCase = true) && manifestJson == null) {
                                    manifestJson = runCatching {
                                        JSONObject(outFile.readText(StandardCharsets.UTF_8))
                                    }.getOrNull()
                                } else {
                                    extractedEntries += relPath to outFile
                                    extractedFiles++
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
                // Drain remaining bytes for accurate archive SHA-256
                while (dis.read(buf) > 0) { /* digest */ }
            }

            val packTitle = customTitle.trim()
                .ifBlank { manifestJson?.optString("title").orEmpty().trim() }
                .ifBlank { suggestedFileName.substringBeforeLast('.').ifBlank { "حزمة مؤثرات رسمية" } }
            val sourceLabel = manifestJson?.optString("source").orEmpty().trim()
                .ifBlank { "حزمة رسمية مستوردة" }
            val resolvedLicense = licenseNote.trim()
                .ifBlank { manifestJson?.optString("license").orEmpty().trim() }
                .ifBlank { "حزمة رسمية موفّرة ومرخّصة من المستخدم" }

            // Optional per-file metadata overrides from manifest.json -> items[]
            val manifestMetaByFile = mutableMapOf<String, JSONObject>()
            manifestJson?.optJSONArray("items")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val f = obj.optString("file").replace('\\', '/').trim()
                    if (f.isNotBlank()) manifestMetaByFile[f.lowercase()] = obj
                }
            }

            val importedPresets = mutableListOf<EffectPreset>()
            val downloadManifest = if (downloadsFile.exists()) {
                runCatching { JSONObject(downloadsFile.readText(StandardCharsets.UTF_8)) }.getOrDefault(JSONObject())
            } else JSONObject()

            extractedEntries.forEachIndexed { idx, (relPath, file) ->
                val ext = file.extension.lowercase()
                val baseName = file.nameWithoutExtension.replace('_', ' ').replace('-', ' ').trim().ifBlank { "أصل ${idx + 1}" }
                val meta = manifestMetaByFile[relPath.lowercase()] ?: manifestMetaByFile[file.name.lowercase()]
                val presetId = "off_${packId.removePrefix("pack_")}_$idx"
                val inferredCat = meta?.optString("category")?.takeIf { it.isNotBlank() }?.let {
                    runCatching { EffectCategory.valueOf(it.uppercase()) }.getOrNull() ?: EffectCategory.fromKey(it.lowercase())
                } ?: inferCategoryFromPath(relPath, ext)
                val title = meta?.optString("title")?.takeIf { it.isNotBlank() } ?: baseName

                val preset: EffectPreset? = when (ext) {
                    "cube" -> {
                        val tint = parseCubeLutAverageTint(file.readText(StandardCharsets.UTF_8))
                        EffectPreset(
                            id = presetId,
                            titleAr = title,
                            subtitleAr = "$packTitle • LUT رسمي (.cube)",
                            category = EffectCategory.FILTER_LUT,
                            rendererKey = "lut_custom_tint",
                            defaultTweaks = EffectTweakParams(0.82f, 1.0f, tint, 0f, 5000L),
                            isCustom = true,
                            customAssetPath = file.absolutePath,
                            isOfficialImported = true,
                            sourcePackId = packId,
                            licenseLabel = resolvedLicense
                        )
                    }
                    "png", "webp", "jpg", "jpeg" -> {
                        EffectPreset(
                            id = presetId,
                            titleAr = title,
                            subtitleAr = "$packTitle • تراكب رسمي",
                            category = inferredCat,
                            rendererKey = "custom_image_overlay",
                            defaultTweaks = EffectTweakParams(0.88f, 1.0f, 0xFF00E676L, 0f, 4000L),
                            isCustom = true,
                            customAssetPath = file.absolutePath,
                            isOfficialImported = true,
                            sourcePackId = packId,
                            licenseLabel = resolvedLicense
                        )
                    }
                    "wav", "mp3", "m4a", "ogg" -> {
                        EffectPreset(
                            id = presetId,
                            titleAr = title,
                            subtitleAr = "$packTitle • صوت رسمي",
                            category = if (inferredCat == EffectCategory.AUDIO_VOICE_FX) inferredCat else EffectCategory.AUDIO_SFX,
                            rendererKey = "sfx_custom",
                            defaultTweaks = EffectTweakParams(0.92f, 1.0f, 0xFF3B82F6L, 0f, 3000L),
                            sfxWaveStyle = SfxWaveStyle.CUSTOM_FILE,
                            isCustom = true,
                            customAssetPath = file.absolutePath,
                            isOfficialImported = true,
                            sourcePackId = packId,
                            licenseLabel = resolvedLicense
                        )
                    }
                    "json" -> {
                        parseOfficialEffectJson(file.readText(StandardCharsets.UTF_8), presetId, title, packId, packTitle, resolvedLicense, inferredCat)
                    }
                    else -> null
                }
                if (preset != null) {
                    importedPresets += preset
                    downloadManifest.put(preset.id, file.absolutePath)
                }
            }

            if (importedPresets.isEmpty()) {
                packDir.deleteRecursively()
                error("لم يُعثر داخل الحزمة على ملفات أصول مدعومة (.cube أو .png أو .webp أو .wav أو .mp3 أو .json).")
            }

            val shaShort = digest.digest().take(6).joinToString("") { "%02x".format(it) }.uppercase()
            val pack = OfficialEffectPack(
                id = packId,
                title = packTitle,
                sourceLabel = sourceLabel,
                licenseNote = resolvedLicense,
                sha256Short = shaShort,
                itemCount = importedPresets.size,
                importedAt = System.currentTimeMillis(),
                directoryPath = packDir.absolutePath
            )
            saveOfficialPacks(listOf(pack) + loadOfficialPacks())
            saveCustomPresets(importedPresets + loadCustomPresets())
            downloadsFile.writeText(downloadManifest.toString(2), StandardCharsets.UTF_8)
            pack to importedPresets
        }
    }

    private fun inferCategoryFromPath(relPath: String, ext: String): EffectCategory {
        val p = relPath.lowercase()
        return when {
            ext == "cube" || "lut" in p || "filter" in p || "color" in p -> EffectCategory.FILTER_LUT
            ext in setOf("wav", "mp3", "m4a", "ogg") -> if ("voice" in p) EffectCategory.AUDIO_VOICE_FX else EffectCategory.AUDIO_SFX
            "transition" in p -> EffectCategory.TRANSITION
            "body" in p || "face" in p || "portrait" in p || "photo" in p -> EffectCategory.PHOTO_FX
            "light" in p || "neon" in p || "leak" in p || "glow" in p -> EffectCategory.LIGHT_LEAK
            "glitch" in p || "vhs" in p || "retro" in p -> EffectCategory.GLITCH_DIGITAL
            "particle" in p || "spark" in p || "snow" in p || "rain" in p -> EffectCategory.PARTICLES
            "fire" in p || "smoke" in p || "lightning" in p -> EffectCategory.FIRE_SMOKE_LIGHTNING
            "camera" in p || "zoom" in p || "lens" in p -> EffectCategory.CAMERA_ZOOM
            "motion" in p || "shake" in p -> EffectCategory.MOTION_SHAKE
            "text" in p || "title" in p || "caption" in p -> EffectCategory.TEXT_ANIM
            "cinema" in p -> EffectCategory.CINEMATIC
            "anime" in p || "game" in p || "gaming" in p -> EffectCategory.ANIME_GAMING
            "3d" in p -> EffectCategory.THREE_D
            "frame" in p || "border" in p || "overlay" in p -> EffectCategory.FRAME_OVERLAY
            else -> EffectCategory.VISUAL_FX
        }
    }

    private fun parseOfficialEffectJson(
        raw: String,
        presetId: String,
        fallbackTitle: String,
        packId: String,
        packTitle: String,
        licenseLabel: String,
        fallbackCat: EffectCategory
    ): EffectPreset? = runCatching {
        val o = JSONObject(raw)
        val catStr = o.optString("category", "")
        val cat = if (catStr.isNotBlank()) {
            runCatching { EffectCategory.valueOf(catStr.uppercase()) }.getOrNull() ?: EffectCategory.fromKey(catStr.lowercase())
        } else fallbackCat
        val rendererKey = o.optString("rendererKey", "").ifBlank { "vfx_pulse" }
        val tintRaw = o.optString("tintColorHex", "#00E676").removePrefix("#")
        val tint = tintRaw.toLongOrNull(16)?.let { if (tintRaw.length <= 6) 0xFF000000L or it else it } ?: 0xFF00E676L
        EffectPreset(
            id = presetId,
            titleAr = o.optString("titleAr", o.optString("title", "")).ifBlank { fallbackTitle },
            subtitleAr = o.optString("subtitleAr", "").ifBlank { "$packTitle • إعداد رسمي" },
            category = cat,
            rendererKey = rendererKey,
            defaultTweaks = EffectTweakParams(
                intensity = o.optDouble("intensity", 0.8).toFloat().coerceIn(0.1f, 1f),
                speed = o.optDouble("speed", 1.0).toFloat().coerceIn(0.25f, 2.5f),
                tintColorHex = tint,
                directionDeg = o.optDouble("directionDeg", 0.0).toFloat(),
                durationMs = o.optLong("durationMs", 3000L).coerceIn(400L, 12000L)
            ),
            isCustom = true,
            isOfficialImported = true,
            sourcePackId = packId,
            licenseLabel = licenseLabel
        )
    }.getOrNull()

    suspend fun importCustomAssetFromUri(uri: Uri): Result<EffectPreset> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri).ifBlank { "مؤثر مخصص" }
            val ext = displayName.substringAfterLast('.', "").lowercase()
            if (ext == "zip") {
                val (_, items) = importOfficialPackFromUri(uri).getOrThrow()
                return@runCatching items.first()
            }
            val input = appContext.contentResolver.openInputStream(uri)
                ?: error("تعذر فتح الملف المختار.")
            val bytes = input.use { it.readBytes() }
            require(bytes.size <= 12 * 1024 * 1024) { "حجم الملف أكبر من 12 ميغابايت." }

            val presetId = "custom_${UUID.randomUUID().toString().take(8)}"
            val safeFileName = "${presetId}.${ext.ifBlank { "dat" }}"
            val destFile = File(customDir, safeFileName)
            destFile.writeBytes(bytes)

            val preset = when (ext) {
                "cube" -> {
                    val parsedTint = parseCubeLutAverageTint(bytes.toString(StandardCharsets.UTF_8))
                    EffectPreset(
                        id = presetId,
                        titleAr = displayName.substringBeforeLast('.'),
                        subtitleAr = "فلتر 3D LUT مستورد (.cube)",
                        category = EffectCategory.FILTER_LUT,
                        rendererKey = "lut_custom_tint",
                        defaultTweaks = EffectTweakParams(0.8f, 1.0f, parsedTint, 0f, 5000L),
                        isCustom = true,
                        customAssetPath = destFile.absolutePath
                    )
                }
                "wav", "mp3", "m4a", "ogg" -> {
                    EffectPreset(
                        id = presetId,
                        titleAr = displayName.substringBeforeLast('.'),
                        subtitleAr = "مقطع صوتي مستورد من الجهاز",
                        category = EffectCategory.AUDIO_SFX,
                        rendererKey = "sfx_custom",
                        defaultTweaks = EffectTweakParams(0.9f, 1.0f, 0xFF10B981, 0f, 3000L),
                        sfxWaveStyle = SfxWaveStyle.CUSTOM_FILE,
                        isCustom = true,
                        customAssetPath = destFile.absolutePath
                    )
                }
                "json" -> {
                    parseOfficialEffectJson(
                        raw = bytes.toString(StandardCharsets.UTF_8),
                        presetId = presetId,
                        fallbackTitle = displayName.substringBeforeLast('.'),
                        packId = "single_official",
                        packTitle = "أصل مستورد",
                        licenseLabel = "موفّر بواسطة المستخدم",
                        fallbackCat = EffectCategory.VISUAL_FX
                    ) ?: error("صيغة ملف JSON غير صالحة لتعريف تأثير.")
                }
                else -> {
                    EffectPreset(
                        id = presetId,
                        titleAr = displayName.substringBeforeLast('.'),
                        subtitleAr = "تأثير بصري/إطار مخصص مستورد",
                        category = EffectCategory.FRAME_OVERLAY,
                        rendererKey = "custom_image_overlay",
                        defaultTweaks = EffectTweakParams(0.85f, 1.0f, 0xFF10B981, 0f, 4000L),
                        isCustom = true,
                        customAssetPath = destFile.absolutePath,
                        isOfficialImported = true,
                        sourcePackId = "single_official",
                        licenseLabel = "موفّر بواسطة المستخدم"
                    )
                }
            }
            val current = loadCustomPresets().toMutableList()
            current.add(0, preset)
            saveCustomPresets(current)
            cachePresetOffline(preset)
            preset
        }
    }

    /**
     * AI Effect Generator: uses ShamAiRepository (Gemini Cloud) when online,
     * falling back cleanly to a smart local keyword interpreter when offline.
     */
    suspend fun generateAiEffectPreset(
        userPrompt: String,
        aiRepository: ShamAiRepository
    ): Result<EffectPreset> = withContext(Dispatchers.IO) {
        val cleanPrompt = userPrompt.trim()
        require(cleanPrompt.isNotEmpty()) { "يرجى كتابة وصف التأثير المطلوب." }

        val instruction = """
            أنشئ إعداد تأثير فيديو بصري/لوني قابل للتنفيذ بصيغة JSON فقط دون شرح إضافي:
            {
              "titleAr": "اسم عربي جذاب قصير",
              "subtitleAr": "وصف موجز",
              "category": "VISUAL_FX | FILTER_LUT | LIGHT_LEAK | PARTICLES | FRAME_OVERLAY",
              "rendererKey": "vfx_glitch | vfx_vhs | vfx_pulse | vfx_dream | lut_teal_orange | lut_damascus_gold | lut_noir_bw | lut_cyber_emerald | leak_sunset | leak_prism | leak_neon | particles_sparks | particles_snow | particles_bokeh | frame_cinema | frame_sham_emerald",
              "intensity": 0.75,
              "speed": 1.0,
              "tintColorHex": "#10B981",
              "durationMs": 3000
            }
            وصف المستخدم: $cleanPrompt
        """.trimIndent()

        val aiText = aiRepository.generateSingleShot(
            tier = ShamModelTier.SHAM_PRO,
            prompt = instruction,
            allowOfflineFallback = false
        ).getOrNull()
        val parsed = aiText?.let { parseAiEffectJson(it, cleanPrompt) } ?: buildLocalFallbackEffect(cleanPrompt)
        val current = loadCustomPresets().toMutableList()
        current.add(0, parsed)
        saveCustomPresets(current)
        cachePresetOffline(parsed)
        Result.success(parsed)
    }

    internal fun parseAiEffectJson(raw: String, originalPrompt: String): EffectPreset? = runCatching {
        val first = raw.indexOf('{')
        val last = raw.lastIndexOf('}')
        if (first < 0 || last <= first) return@runCatching null
        val obj = JSONObject(raw.substring(first, last + 1))
        val cat = runCatching { EffectCategory.valueOf(obj.optString("category", "VISUAL_FX")) }
            .getOrDefault(EffectCategory.VISUAL_FX)
        val rendererKey = obj.optString("rendererKey").takeIf { it.isNotBlank() } ?: "vfx_pulse"
        val tintStr = obj.optString("tintColorHex", "#10B981").removePrefix("#")
        val tintVal = tintStr.toLongOrNull(16)?.let { if (tintStr.length <= 6) 0xFF000000L or it else it } ?: 0xFF10B981L
        EffectPreset(
            id = "ai_${UUID.randomUUID().toString().take(8)}",
            titleAr = obj.optString("titleAr").ifBlank { originalPrompt.take(28) },
            subtitleAr = obj.optString("subtitleAr").ifBlank { "تأثير مولّد بالذكاء الاصطناعي" },
            category = cat,
            rendererKey = rendererKey,
            defaultTweaks = EffectTweakParams(
                intensity = obj.optDouble("intensity", 0.78).toFloat().coerceIn(0.1f, 1f),
                speed = obj.optDouble("speed", 1.0).toFloat().coerceIn(0.25f, 2.5f),
                tintColorHex = tintVal,
                directionDeg = 0f,
                durationMs = obj.optLong("durationMs", 3000L).coerceIn(500L, 10000L)
            ),
            isCustom = true
        )
    }.getOrNull()

    private fun buildLocalFallbackEffect(prompt: String): EffectPreset {
        val lower = prompt.lowercase()
        val (cat, rKey, tint) = when {
            "ثلج" in prompt || "snow" in lower || "شتاء" in prompt -> Triple(EffectCategory.PARTICLES, "particles_snow", 0xFFF8FAFC)
            "نار" in prompt || "شرار" in prompt || "ذهب" in prompt || "gold" in lower -> Triple(EffectCategory.PARTICLES, "particles_sparks", 0xFFFACC15)
            "قديم" in prompt || "كلاسيك" in prompt || "vhs" in lower -> Triple(EffectCategory.VISUAL_FX, "vfx_vhs", 0xFFF59E0B)
            "نيون" in prompt || "سايبر" in prompt || "glitch" in lower -> Triple(EffectCategory.VISUAL_FX, "vfx_glitch", 0xFF10B981)
            "غروب" in prompt || "شمس" in prompt || "دافئ" in prompt -> Triple(EffectCategory.LIGHT_LEAK, "leak_sunset", 0xFFFB923C)
            "أبيض وأسود" in prompt || "حزين" in prompt || "noir" in lower -> Triple(EffectCategory.FILTER_LUT, "lut_noir_bw", 0xFFE5E7EB)
            else -> Triple(EffectCategory.VISUAL_FX, "vfx_pulse", 0xFF10B981)
        }
        return EffectPreset(
            id = "ai_${UUID.randomUUID().toString().take(8)}",
            titleAr = prompt.take(26),
            subtitleAr = "مولّد محلياً وفق وصفك",
            category = cat,
            rendererKey = rKey,
            defaultTweaks = EffectTweakParams(0.8f, 1.1f, tint, 0f, 3000L),
            isCustom = true
        )
    }

    private fun parseCubeLutAverageTint(cubeText: String): Long {
        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        var count = 0
        cubeText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed[0].isDigit()) {
                val parts = trimmed.split(Regex("\\s+"))
                if (parts.size >= 3) {
                    val r = parts[0].toDoubleOrNull()
                    val g = parts[1].toDoubleOrNull()
                    val b = parts[2].toDoubleOrNull()
                    if (r != null && g != null && b != null) {
                        rSum += r; gSum += g; bSum += b; count++
                    }
                }
            }
        }
        if (count == 0) return 0xFF34D399L
        val r = ((rSum / count).coerceIn(0.0, 1.0) * 255).toInt()
        val g = ((gSum / count).coerceIn(0.0, 1.0) * 255).toInt()
        val b = ((bSum / count).coerceIn(0.0, 1.0) * 255).toInt()
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    private fun loadCustomPresets(): List<EffectPreset> {
        if (!customPresetsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(customPresetsFile.readText(StandardCharsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        EffectPreset(
                            id = o.getString("id"),
                            titleAr = o.getString("titleAr"),
                            subtitleAr = o.optString("subtitleAr", ""),
                            category = EffectCategory.fromKey(o.optString("category")),
                            rendererKey = o.optString("rendererKey", "vfx_pulse"),
                            defaultTweaks = EffectTweakParams(
                                intensity = o.optDouble("intensity", 0.75).toFloat(),
                                speed = o.optDouble("speed", 1.0).toFloat(),
                                tintColorHex = o.optLong("tintColorHex", 0xFF10B981L),
                                directionDeg = o.optDouble("directionDeg", 0.0).toFloat(),
                                durationMs = o.optLong("durationMs", 3000L),
                                reversed = o.optBoolean("reversed", false)
                            ),
                            sfxWaveStyle = o.optString("sfxWaveStyle").takeIf { it.isNotBlank() }?.let { SfxWaveStyle.fromKey(it) },
                            isCustom = true,
                            customAssetPath = o.optString("customAssetPath", ""),
                            isOfficialImported = o.optBoolean("isOfficialImported", false),
                            sourcePackId = o.optString("sourcePackId", ""),
                            licenseLabel = o.optString("licenseLabel", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveCustomPresets(list: List<EffectPreset>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("titleAr", p.titleAr)
                put("subtitleAr", p.subtitleAr)
                put("category", p.category.key)
                put("rendererKey", p.rendererKey)
                put("intensity", p.defaultTweaks.intensity.toDouble())
                put("speed", p.defaultTweaks.speed.toDouble())
                put("tintColorHex", p.defaultTweaks.tintColorHex)
                put("directionDeg", p.defaultTweaks.directionDeg.toDouble())
                put("durationMs", p.defaultTweaks.durationMs)
                put("reversed", p.defaultTweaks.reversed)
                p.sfxWaveStyle?.let { put("sfxWaveStyle", it.key) }
                put("customAssetPath", p.customAssetPath)
                put("isOfficialImported", p.isOfficialImported)
                put("sourcePackId", p.sourcePackId)
                put("licenseLabel", p.licenseLabel)
            })
        }
        customPresetsFile.writeText(arr.toString(2), StandardCharsets.UTF_8)
    }

    private fun queryDisplayName(uri: Uri): String = runCatching {
        appContext.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else ""
        }.orEmpty()
    }.getOrDefault("")

    fun synthesizeSfxPcm(
        style: SfxWaveStyle,
        durationMs: Long,
        sampleRate: Int = 22050,
        pitchFactor: Double = 1.0,
        echoEnabled: Boolean = false
    ): ShortArray {
        val samplesCount = ((sampleRate * durationMs) / 1000L).toInt().coerceIn(2000, sampleRate * 5)
        val raw = DoubleArray(samplesCount)
        val rng = Random(style.ordinal * 997 + 13)
        val pitch = pitchFactor.coerceIn(0.5, 2.0)
        var lpState = 0.0
        for (i in 0 until samplesCount) {
            val t = i.toDouble() / sampleRate
            val p = i.toDouble() / samplesCount
            val white = rng.nextDouble() * 2.0 - 1.0
            lpState = lpState * 0.92 + white * 0.08
            val sample = when (style) {
                SfxWaveStyle.WHOOSH -> {
                    val env = sin(PI * p)
                    val sweep = sin(2.0 * PI * (120.0 + 900.0 * p) * pitch * t) * 0.35
                    (white * 0.45 + sweep) * env
                }
                SfxWaveStyle.BOOM_IMPACT -> {
                    val env = exp(-t * 5.2)
                    val freq = (140.0 * exp(-t * 3.0) + 42.0) * pitch
                    sin(2.0 * PI * freq * t) * env
                }
                SfxWaveStyle.SHUTTER_CLICK -> {
                    val env = if (p < 0.15) 1.0 - p / 0.15 else if (p in 0.25..0.38) 1.0 - (p - 0.25) / 0.13 else 0.0
                    white * env * 0.8
                }
                SfxWaveStyle.GLITCH_SPARK -> {
                    val stepFreq = (260.0 + ((i / 350) % 7) * 190.0) * pitch
                    val env = (1.0 - p) * 0.8
                    (if (sin(2.0 * PI * stepFreq * t) > 0) 0.6 else -0.6) * env
                }
                SfxWaveStyle.EMERALD_CHIME -> {
                    val env = exp(-t * 3.8)
                    (sin(2.0 * PI * 659.25 * pitch * t) * 0.5 + sin(2.0 * PI * 987.77 * pitch * t) * 0.4) * env
                }
                SfxWaveStyle.BASS_RISER -> {
                    val freq = (80.0 + 480.0 * p * p) * pitch
                    sin(2.0 * PI * freq * t) * p * 0.85
                }
                SfxWaveStyle.EXPLOSION -> {
                    val env = exp(-t * 2.4)
                    val rumble = sin(2.0 * PI * (55.0 * exp(-t * 1.4) + 28.0) * pitch * t) * 0.7
                    (rumble + lpState * 2.4 + white * 0.25 * exp(-t * 6.0)) * env
                }
                SfxWaveStyle.WIND -> {
                    val swell = 0.45 + 0.55 * sin(PI * p) * (0.7 + 0.3 * sin(2.0 * PI * 1.4 * t))
                    val howl = sin(2.0 * PI * (240.0 + 90.0 * sin(2.0 * PI * 0.7 * t)) * pitch * t) * 0.15
                    (lpState * 2.2 + howl) * swell
                }
                SfxWaveStyle.RAIN -> {
                    val env = (if (p < 0.08) p / 0.08 else if (p > 0.9) (1.0 - p) / 0.1 else 1.0)
                    val drop = if (rng.nextInt(180) == 0) 0.7 else 0.0
                    (white * 0.22 + lpState * 0.6 + drop) * env
                }
                SfxWaveStyle.THUNDER -> {
                    val crack = if (p < 0.18) white * (1.0 - p / 0.18) * 0.5 else 0.0
                    val roll = lpState * 2.8 * exp(-t * 1.3) * (0.65 + 0.35 * sin(2.0 * PI * 4.5 * t))
                    crack + roll
                }
                SfxWaveStyle.LASER -> {
                    val freq = (1650.0 * exp(-t * 11.0) + 180.0) * pitch
                    sin(2.0 * PI * freq * t) * exp(-t * 5.0) * 0.9
                }
                SfxWaveStyle.SCIFI_ENERGY -> {
                    val carrier = (320.0 + 220.0 * sin(2.0 * PI * 3.0 * t)) * pitch
                    val mod = sin(2.0 * PI * 48.0 * t) * 0.5 + 0.5
                    sin(2.0 * PI * carrier * t) * mod * sin(PI * p) * 0.8
                }
                SfxWaveStyle.UI_CLICK -> {
                    val env = exp(-t * 65.0)
                    sin(2.0 * PI * 1200.0 * pitch * t) * env * 0.85
                }
                SfxWaveStyle.NOTIFICATION -> {
                    val first = if (p < 0.45) sin(2.0 * PI * 880.0 * pitch * t) * exp(-t * 10.0) else 0.0
                    val second = if (p >= 0.32) sin(2.0 * PI * 1318.5 * pitch * t) * exp(-(t - durationMs * 0.00032) * 7.0) else 0.0
                    (first * 0.55 + second * 0.65)
                }
                SfxWaveStyle.CINEMATIC_SUSPENSE -> {
                    val pulse = 0.6 + 0.4 * sin(2.0 * PI * 2.5 * t)
                    val drone = sin(2.0 * PI * 62.0 * pitch * t) * 0.5 + sin(2.0 * PI * 93.0 * pitch * t) * 0.3
                    (drone + lpState * 0.4) * pulse * (0.3 + 0.7 * p)
                }
                SfxWaveStyle.CARTOON_BOING -> {
                    val freq = (190.0 + 380.0 * sin(2.0 * PI * 6.0 * t) * exp(-t * 2.5)) * pitch
                    sin(2.0 * PI * freq.coerceAtLeast(80.0) * t) * exp(-t * 2.8) * 0.85
                }
                SfxWaveStyle.CARTOON_POP -> {
                    val env = exp(-t * 28.0)
                    val freq = (260.0 + 950.0 * p) * pitch
                    sin(2.0 * PI * freq * t) * env * 0.9
                }
                SfxWaveStyle.ECHO_PING -> {
                    val burst = sin(2.0 * PI * 1046.5 * pitch * t) * exp(-t * 9.0)
                    burst * 0.8
                }
                SfxWaveStyle.REVERSE_WHOOSH -> {
                    val rp = 1.0 - p
                    val env = sin(PI * rp * 0.5) * (0.25 + 0.75 * p * p)
                    val sweep = sin(2.0 * PI * (110.0 + 1050.0 * p * p) * pitch * t) * 0.40
                    (white * 0.42 + sweep) * env
                }
                SfxWaveStyle.SUB_DROP -> {
                    val freq = (115.0 * exp(-t * 2.8) + 28.0) * pitch
                    sin(2.0 * PI * freq * t) * exp(-t * 2.1) * 0.95
                }
                SfxWaveStyle.REVERB_HIT -> {
                    val punch = sin(2.0 * PI * (180.0 * exp(-t * 8.0) + 52.0) * pitch * t) * exp(-t * 4.5)
                    (punch * 0.8 + lpState * 1.4 * exp(-t * 3.0))
                }
                SfxWaveStyle.BEAT_STOMP -> {
                    val env = exp(-t * 11.0)
                    val freq = (165.0 * exp(-t * 14.0) + 46.0) * pitch
                    (sin(2.0 * PI * freq * t) * 0.9 + white * 0.25 * exp(-t * 55.0)) * env
                }
                SfxWaveStyle.BEAT_SNAP -> {
                    val env = exp(-t * 42.0)
                    val snap = sin(2.0 * PI * 2100.0 * pitch * t) * 0.45 + white * 0.65
                    snap * env
                }
                SfxWaveStyle.FAST_SWISH -> {
                    val env = sin(PI * p) * sin(PI * p)
                    val sweep = sin(2.0 * PI * (420.0 + 1800.0 * p) * pitch * t) * 0.35
                    (white * 0.55 - lpState * 0.35 + sweep) * env
                }
                SfxWaveStyle.SLOW_DRONE -> {
                    val swell = 0.45 + 0.55 * sin(PI * p)
                    val f1 = sin(2.0 * PI * 55.0 * pitch * t) * 0.45
                    val f2 = sin(2.0 * PI * 82.41 * pitch * t) * 0.30
                    val f3 = sin(2.0 * PI * 110.0 * pitch * t) * 0.22
                    (f1 + f2 + f3) * swell
                }
                SfxWaveStyle.HEARTBEAT -> {
                    val b1 = if (p < 0.38) sin(2.0 * PI * 58.0 * pitch * t) * exp(-t * 14.0) else 0.0
                    val t2 = t - durationMs * 0.00032
                    val b2 = if (t2 >= 0.0) sin(2.0 * PI * 50.0 * pitch * t2) * exp(-t2 * 16.0) * 0.78 else 0.0
                    (b1 + b2) * 0.95
                }
                SfxWaveStyle.TAPE_STOP -> {
                    val slowdown = (1.0 - p * p).coerceAtLeast(0.05)
                    val freq = 620.0 * slowdown * pitch
                    sin(2.0 * PI * freq * t * (1.0 - 0.35 * p)) * (1.0 - p * 0.65) * 0.85
                }
                SfxWaveStyle.CINEMATIC_BRAAM -> {
                    val env = (if (p < 0.12) p / 0.12 else exp(-(p - 0.12) * 2.2))
                    val s1 = sin(2.0 * PI * 65.4 * pitch * t)
                    val s2 = sin(2.0 * PI * 66.2 * pitch * t)
                    val s3 = sin(2.0 * PI * 130.8 * pitch * t) * 0.45
                    kotlin.math.tanh((s1 + s2 + s3) * 1.4) * env * 0.85
                }
                SfxWaveStyle.CAMERA_FLASH -> {
                    val pop = white * exp(-t * 48.0) * 0.9
                    val whineFreq = (1400.0 + 3400.0 * p) * pitch
                    val whine = sin(2.0 * PI * whineFreq * t) * exp(-t * 7.5) * 0.42
                    pop + whine
                }
                SfxWaveStyle.SPARKLE_MAGIC -> {
                    val step = (t * 14.0).toInt() % 5
                    val notes = doubleArrayOf(1318.5, 1568.0, 2093.0, 2637.0, 3136.0)
                    val f = notes[step] * pitch
                    val localT = (t * 14.0) % 1.0
                    val chime = sin(2.0 * PI * f * t) + sin(2.0 * PI * f * 2.0 * t) * 0.35
                    chime * exp(-localT * 5.0) * (1.0 - p * 0.35) * 0.65
                }
                SfxWaveStyle.VINYL_CRACKLE -> {
                    val hiss = (white - lpState) * 0.12
                    val popTrigger = if (rng.nextDouble() > 0.986) (rng.nextDouble() * 1.6 - 0.8) else 0.0
                    val warmHum = sin(2.0 * PI * 60.0 * pitch * t) * 0.08
                    (hiss + popTrigger + warmHum).coerceIn(-0.95, 0.95)
                }
                SfxWaveStyle.GLASS_SHATTER -> {
                    val burst = (white - lpState) * exp(-t * 12.0) * 0.75
                    val shard1 = sin(2.0 * PI * 2850.0 * pitch * t) * exp(-t * 9.5) * 0.35
                    val shard2 = sin(2.0 * PI * 4120.0 * pitch * t) * exp(-t * 14.0) * 0.28
                    val shard3 = sin(2.0 * PI * 5480.0 * pitch * t) * exp(-t * 19.0) * 0.22
                    val tinkle = if (p > 0.22 && rng.nextDouble() > 0.992) sin(2.0 * PI * (3200.0 + rng.nextDouble() * 2400.0) * t) * 0.55 else 0.0
                    (burst + shard1 + shard2 + shard3 + tinkle).coerceIn(-1.0, 1.0)
                }
                SfxWaveStyle.WATER_SPLASH -> {
                    val env = if (p < 0.08) p / 0.08 else exp(-(p - 0.08) * 3.8)
                    val splash = (white * 0.55 - lpState * 0.25 + lpState * 0.9) * env * 0.8
                    val dropFreq = (480.0 + 920.0 * ((t * 11.0) % 1.0)) * pitch
                    val droplet = if (p > 0.18) sin(2.0 * PI * dropFreq * t) * exp(-((t * 11.0) % 1.0) * 10.0) * 0.32 * (1.0 - p) else 0.0
                    splash + droplet
                }
                SfxWaveStyle.FIRE_CRACKLE -> {
                    val rumble = lpState * 1.45 * (0.65 + 0.35 * sin(2.0 * PI * 2.7 * t))
                    val snap = if (rng.nextDouble() > 0.982) (white - lpState) * 0.95 else 0.0
                    (rumble + snap).coerceIn(-0.95, 0.95)
                }
                SfxWaveStyle.CLOCK_TICK -> {
                    val beatPos = (t * 2.0) % 1.0
                    val isTick = ((t * 2.0).toInt() % 2) == 0
                    val f = (if (isTick) 1750.0 else 1320.0) * pitch
                    val click = (sin(2.0 * PI * f * t) * 0.7 + white * 0.35) * exp(-beatPos * 46.0)
                    click * 0.9
                }
                SfxWaveStyle.SWOOSH_DEEP -> {
                    val env = sin(PI * p) * sin(PI * p)
                    val freq = (85.0 + 340.0 * sin(PI * p)) * pitch
                    val body = sin(2.0 * PI * freq * t) * 0.55 + lpState * 1.35
                    body * env * 0.85
                }
                SfxWaveStyle.CUSTOM_FILE -> 0.0
            }
            raw[i] = sample
        }
        val processed = if (echoEnabled || style == SfxWaveStyle.ECHO_PING || style == SfxWaveStyle.REVERB_HIT) {
            applyEchoDsp(raw, sampleRate = sampleRate, delayMs = if (style == SfxWaveStyle.REVERB_HIT) 95 else 140, decay = if (style == SfxWaveStyle.REVERB_HIT) 0.55 else 0.45)
        } else raw
        val out = ShortArray(samplesCount)
        for (i in 0 until samplesCount) {
            out[i] = (processed[i].coerceIn(-1.0, 1.0) * 28000.0).toInt().toShort()
        }
        return out
    }

    private fun applyEchoDsp(input: DoubleArray, sampleRate: Int, delayMs: Int, decay: Double): DoubleArray {
        val delaySamples = ((sampleRate * delayMs) / 1000).coerceIn(1, input.size / 2 + 1)
        val out = input.copyOf()
        for (i in delaySamples until out.size) {
            out[i] = (out[i] + out[i - delaySamples] * decay).coerceIn(-1.2, 1.2)
        }
        return out
    }

    private fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
        val byteData = ByteArray(pcm.size * 2)
        ByteBuffer.wrap(byteData).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm)
        val totalDataLen = byteData.size + 36
        val byteRate = sampleRate * 2
        val header = ByteArrayOutputStream(44).apply {
            write("RIFF".toByteArray())
            write(intToLe(totalDataLen))
            write("WAVEfmt ".toByteArray())
            write(intToLe(16))
            write(shortToLe(1)) // PCM
            write(shortToLe(1)) // Mono
            write(intToLe(sampleRate))
            write(intToLe(byteRate))
            write(shortToLe(2))
            write(shortToLe(16))
            write("data".toByteArray())
            write(intToLe(byteData.size))
        }.toByteArray()
        file.outputStream().use {
            it.write(header)
            it.write(byteData)
        }
    }

    private fun intToLe(v: Int): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(),
        ((v shr 24) and 0xFF).toByte()
    )

    private fun shortToLe(v: Int): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte()
    )
}
