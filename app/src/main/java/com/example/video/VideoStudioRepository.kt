package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID

class VideoStudioRepository(context: Context) {
    private val appContext = context.applicationContext
    private val studioRoot = File(appContext.filesDir, "video_studio").apply { mkdirs() }
    private val projectsDir = File(studioRoot, "projects").apply { mkdirs() }
    val exportsDir = File(studioRoot, "exports").apply { mkdirs() }
    private val mediaCacheDir = File(studioRoot, "media").apply { mkdirs() }

    suspend fun listProjects(): List<VideoProject> = withContext(Dispatchers.IO) {
        val files = projectsDir.listFiles { f -> f.isFile && f.extension == "json" }?.toList().orEmpty()
        files.mapNotNull { runCatching { decodeProject(it.readText(StandardCharsets.UTF_8)) }.getOrNull() }
            .sortedByDescending { it.updatedAt }
    }

    suspend fun getProject(id: String): VideoProject? = withContext(Dispatchers.IO) {
        val f = File(projectsDir, "${safeId(id)}.json")
        if (!f.exists()) return@withContext null
        runCatching { decodeProject(f.readText(StandardCharsets.UTF_8)) }.getOrNull()
    }

    suspend fun saveProject(project: VideoProject): VideoProject = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAt = System.currentTimeMillis())
        val target = File(projectsDir, "${safeId(updated.id)}.json")
        val tmp = File(projectsDir, "${safeId(updated.id)}.json.tmp")
        tmp.writeText(encodeProject(updated).toString(2), StandardCharsets.UTF_8)
        tmp.renameTo(target)
        updated
    }

    suspend fun createStarterProject(title: String = "مونتاج شام الأول"): VideoProject {
        val (frontFile, backFile) = withContext(Dispatchers.IO) {
            PreviewModelAssets.ensureStarterMediaFiles(appContext)
        }
        val starter = VideoProject(
            title = title,
            aspectRatio = VideoAspectRatio.PORTRAIT_4_5,
            clips = listOf(
                VideoTrackClip(
                    sourceUri = frontFile.takeIf { it.exists() }?.absolutePath.orEmpty(),
                    title = "صورة المعاينة 1",
                    sourceType = if (frontFile.exists()) VideoClipSourceType.IMAGE else VideoClipSourceType.COLOR_CARD,
                    trimStartMs = 0L,
                    trimEndMs = 3500L,
                    sourceDurationMs = 3500L,
                    transitionIn = VideoTransitionType.NONE,
                    transitionDurationMs = 0L,
                    transform = ClipTransformSettings(fitMode = ClipFitMode.FILL),
                    accentColorHex = 0xFF10B981
                ),
                VideoTrackClip(
                    sourceUri = backFile.takeIf { it.exists() }?.absolutePath.orEmpty(),
                    title = "صورة المعاينة 2",
                    sourceType = if (backFile.exists()) VideoClipSourceType.IMAGE else VideoClipSourceType.COLOR_CARD,
                    trimStartMs = 0L,
                    trimEndMs = 3500L,
                    sourceDurationMs = 3500L,
                    transitionIn = VideoTransitionType.CROSSFADE,
                    transitionDurationMs = 600L,
                    transform = ClipTransformSettings(fitMode = ClipFitMode.FILL),
                    accentColorHex = 0xFF38BDF8
                )
            ),
            textOverlays = emptyList()
        )
        return saveProject(starter)
    }

    suspend fun duplicateProject(projectId: String): VideoProject? = withContext(Dispatchers.IO) {
        val original = getProject(projectId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copy = original.copy(
            id = UUID.randomUUID().toString(),
            title = "${original.title} (نسخة)",
            createdAt = now,
            updatedAt = now
        )
        saveProject(copy)
    }

    suspend fun deleteProject(projectId: String): Boolean = withContext(Dispatchers.IO) {
        File(projectsDir, "${safeId(projectId)}.json").delete()
    }

    suspend fun saveBitmapToMedia(bitmap: Bitmap, prefix: String = "ai_img"): File = withContext(Dispatchers.IO) {
        mediaCacheDir.mkdirs()
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "media" }
        val file = File(mediaCacheDir, "${safePrefix}_${UUID.randomUUID().toString().take(8)}.png")
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        file
    }

    suspend fun readUriBytesLimited(uri: Uri, maxBytes: Long = 18L * 1024L * 1024L): Result<Pair<ByteArray, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = appContext.contentResolver
                val mime = resolver.getType(uri).orEmpty().ifBlank {
                    val name = queryDisplayName(uri).lowercase()
                    when (name.substringAfterLast('.', "")) {
                        "mp3" -> "audio/mpeg"
                        "wav" -> "audio/wav"
                        "m4a", "aac" -> "audio/mp4"
                        "ogg" -> "audio/ogg"
                        "mp4", "mov" -> "video/mp4"
                        "webm" -> "video/webm"
                        else -> "audio/mpeg"
                    }
                }
                val input = resolver.openInputStream(uri)
                    ?: error("تعذر فتح الملف المختار.")
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                input.use { ins ->
                    while (true) {
                        val read = ins.read(buf)
                        if (read <= 0) break
                        total += read
                        require(total <= maxBytes) {
                            "حجم الملف يتجاوز الحد المسموح (${maxBytes / (1024 * 1024)} ميغابايت)."
                        }
                        out.write(buf, 0, read)
                    }
                }
                out.toByteArray() to mime
            }
        }

    /**
     * Copies picked photo/video/audio into app-private video_studio/media/ so timeline remains playable
     * even after temporary SAF permission expires.
     */
    suspend fun copyMediaUriLocally(uri: Uri, fallbackExt: String = "mp4"): Result<Pair<File, Long>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = queryDisplayName(uri)
                val ext = displayName.substringAfterLast('.', "").lowercase().ifBlank { fallbackExt }
                val dest = File(mediaCacheDir, "media_${UUID.randomUUID().toString().take(8)}.$ext")
                val input = appContext.contentResolver.openInputStream(uri)
                    ?: error("تعذر فتح ملف الوسائط المختار.")
                input.use { ins -> dest.outputStream().use { out -> ins.copyTo(out) } }

                val durMs = if (ext in setOf("mp4", "mkv", "mov", "webm", "3gp", "mp3", "wav", "m4a", "ogg", "aac")) {
                    probeVideoDurationMs(dest.absolutePath)
                } else {
                    4000L
                }
                dest to durMs
            }
        }

    fun queryDisplayName(uri: Uri): String = runCatching {
        appContext.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else ""
        }.orEmpty()
    }.getOrDefault("")

    fun probeVideoDurationMs(filePathOrUri: String): Long = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(filePathOrUri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(500L) ?: 5000L
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(5000L)

    fun encodeProject(p: VideoProject): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("title", p.title)
        put("aspectRatio", p.aspectRatio.key)
        put("aiMontageNotes", p.aiMontageNotes)
        put("createdAt", p.createdAt)
        put("updatedAt", p.updatedAt)
        put("canvasBackground", JSONObject().apply {
            val bg = p.canvasBackground
            put("type", bg.type.key)
            put("colorHex", bg.colorHex)
            put("secondaryColorHex", bg.secondaryColorHex)
            put("blurAmount", bg.blurAmount.toDouble())
        })
        put("clips", JSONArray().apply { p.clips.forEach { put(encodeClip(it)) } })
        put("overlayClips", JSONArray().apply { p.overlayClips.forEach { put(encodeClip(it)) } })
        put("textOverlays", JSONArray().apply {
            p.textOverlays.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("text", t.text); put("startMs", t.startMs); put("endMs", t.endMs)
                    put("xNorm", t.xNorm.toDouble()); put("yNorm", t.yNorm.toDouble()); put("fontSizeSp", t.fontSizeSp.toDouble())
                    put("textColorHex", t.textColorHex); put("bgColorHex", t.bgColorHex)
                    put("animation", t.animation.key); put("isRtlSubtitle", t.isRtlSubtitle)
                    put("fontKey", t.fontKey); put("isBold", t.isBold)
                    put("strokeColorHex", t.strokeColorHex); put("strokeWidth", t.strokeWidth.toDouble())
                    put("rotationDeg", t.rotationDeg.toDouble()); put("opacity", t.opacity.toDouble())
                    put("letterSpacing", t.letterSpacing.toDouble())
                    put("shadowColorHex", t.shadowColorHex)
                    put("shadowRadius", t.shadowRadius.toDouble())
                    put("animSpeed", t.animSpeed.toDouble())
                    put("keyframes", encodeKeyframes(t.keyframes))
                })
            }
        })
        put("stickerOverlays", JSONArray().apply {
            p.stickerOverlays.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("emojiOrSymbol", s.emojiOrSymbol); put("label", s.label)
                    put("startMs", s.startMs); put("endMs", s.endMs)
                    put("xNorm", s.xNorm.toDouble()); put("yNorm", s.yNorm.toDouble())
                    put("scale", s.scale.toDouble()); put("rotationDeg", s.rotationDeg.toDouble())
                    put("opacity", s.opacity.toDouble())
                    put("keyframes", encodeKeyframes(s.keyframes))
                })
            }
        })
        put("audioClips", JSONArray().apply {
            p.audioClips.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id); put("title", a.title); put("sourcePathOrUri", a.sourcePathOrUri)
                    put("sfxWaveStyle", a.sfxWaveStyle.key); put("startMs", a.startMs); put("durationMs", a.durationMs)
                    put("volume", a.volume.toDouble()); put("muted", a.muted)
                    put("fadeInMs", a.fadeInMs); put("fadeOutMs", a.fadeOutMs)
                    put("pitchFactor", a.pitchFactor.toDouble()); put("echoEnabled", a.echoEnabled)
                    put("audioFilter", a.audioFilter)
                    put("noiseReduction", a.noiseReduction); put("voiceEnhance", a.voiceEnhance)
                    put("reversed", a.reversed)
                })
            }
        })
        put("appliedEffects", JSONArray().apply {
            p.appliedEffects.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id); put("presetId", e.presetId); put("titleAr", e.titleAr)
                    put("category", e.category.key); put("rendererKey", e.rendererKey)
                    put("startMs", e.startMs); put("endMs", e.endMs)
                    put("intensity", e.tweaks.intensity.toDouble()); put("speed", e.tweaks.speed.toDouble())
                    put("tintColorHex", e.tweaks.tintColorHex); put("directionDeg", e.tweaks.directionDeg.toDouble())
                    put("reversed", e.tweaks.reversed)
                    put("isVisible", e.isVisible); put("opacity", e.opacity.toDouble())
                    put("customAssetPath", e.customAssetPath)
                })
            }
        })
    }

    private fun encodeKeyframes(keyframes: List<VideoKeyframe>): JSONArray = JSONArray().apply {
        keyframes.forEach { k ->
            put(JSONObject().apply {
                put("id", k.id); put("timeOffsetMs", k.timeOffsetMs)
                put("offsetX", k.offsetX.toDouble()); put("offsetY", k.offsetY.toDouble())
                put("scale", k.scale.toDouble()); put("rotationDeg", k.rotationDeg.toDouble())
                put("opacity", k.opacity.toDouble()); put("easing", k.easing.key)
                put("bezierX1", k.bezierX1.toDouble()); put("bezierY1", k.bezierY1.toDouble())
                put("bezierX2", k.bezierX2.toDouble()); put("bezierY2", k.bezierY2.toDouble())
            })
        }
    }

    private fun decodeKeyframes(arr: JSONArray?): List<VideoKeyframe> {
        if (arr == null) return emptyList()
        return buildList {
            for (j in 0 until arr.length()) {
                val k = arr.getJSONObject(j)
                add(
                    VideoKeyframe(
                        id = k.optString("id").ifBlank { UUID.randomUUID().toString() },
                        timeOffsetMs = k.optLong("timeOffsetMs", 0L),
                        offsetX = k.optDouble("offsetX", 0.0).toFloat(),
                        offsetY = k.optDouble("offsetY", 0.0).toFloat(),
                        scale = k.optDouble("scale", 1.0).toFloat(),
                        rotationDeg = k.optDouble("rotationDeg", 0.0).toFloat(),
                        opacity = k.optDouble("opacity", 1.0).toFloat(),
                        easing = KeyframeEasing.fromKey(k.optString("easing")),
                        bezierX1 = k.optDouble("bezierX1", 0.42).toFloat().coerceIn(0f, 1f),
                        bezierY1 = k.optDouble("bezierY1", 0.0).toFloat().coerceIn(-0.5f, 1.5f),
                        bezierX2 = k.optDouble("bezierX2", 0.58).toFloat().coerceIn(0f, 1f),
                        bezierY2 = k.optDouble("bezierY2", 1.0).toFloat().coerceIn(-0.5f, 1.5f)
                    )
                )
            }
        }
    }

    private fun encodeClip(c: VideoTrackClip): JSONObject = JSONObject().apply {
        put("id", c.id); put("sourceUri", c.sourceUri); put("title", c.title)
        put("sourceType", c.sourceType.key); put("trimStartMs", c.trimStartMs); put("trimEndMs", c.trimEndMs)
        put("sourceDurationMs", c.sourceDurationMs); put("speed", c.speed.toDouble()); put("volume", c.volume.toDouble())
        put("muted", c.muted); put("isOverlayPip", c.isOverlayPip); put("timelineStartMs", c.timelineStartMs)
        put("pipScale", c.pipScale.toDouble()); put("pipX", c.pipX.toDouble()); put("pipY", c.pipY.toDouble())
        put("transitionIn", c.transitionIn.key); put("transitionDurationMs", c.transitionDurationMs)
        put("accentColorHex", c.accentColorHex)
        put("reversed", c.reversed)
        put("speedCurvePreset", c.speedCurvePreset.key)
        put("speedCurvePoints", JSONArray().apply {
            c.speedCurvePoints.forEach { pt ->
                put(JSONObject().apply {
                    put("pos", pt.positionNorm.toDouble())
                    put("speed", pt.speed.toDouble())
                })
            }
        })
        put("transform", JSONObject().apply {
            val t = c.transform
            put("rotationDeg", t.rotationDeg.toDouble())
            put("flipHorizontal", t.flipHorizontal)
            put("flipVertical", t.flipVertical)
            put("cropZoom", t.cropZoom.toDouble())
            put("cropOffsetX", t.cropOffsetX.toDouble())
            put("cropOffsetY", t.cropOffsetY.toDouble())
            put("fitMode", t.fitMode.key)
        })
        put("chromaKey", JSONObject().apply {
            val ck = c.chromaKey
            put("enabled", ck.enabled)
            put("keyColorHex", ck.keyColorHex)
            put("intensity", ck.intensity.toDouble())
            put("shadow", ck.shadow.toDouble())
            put("feather", ck.feather.toDouble())
        })
        put("mask", JSONObject().apply {
            val m = c.mask
            put("shape", m.shape.key)
            put("centerX", m.centerX.toDouble())
            put("centerY", m.centerY.toDouble())
            put("widthNorm", m.widthNorm.toDouble())
            put("heightNorm", m.heightNorm.toDouble())
            put("rotationDeg", m.rotationDeg.toDouble())
            put("feather", m.feather.toDouble())
            put("inverted", m.inverted)
        })
        put("cutout", JSONObject().apply {
            val co = c.cutout
            put("mode", co.mode.key)
            put("sensitivity", co.sensitivity.toDouble())
            put("feather", co.feather.toDouble())
            put("processedImagePath", co.processedImagePath)
        })
        put("stabilizationStrength", c.stabilizationStrength.toDouble())
        put("beauty", JSONObject().apply {
            val b = c.beauty
            put("smoothness", b.smoothness.toDouble())
            put("brighten", b.brighten.toDouble())
            put("warmGlow", b.warmGlow.toDouble())
            put("rosy", b.rosy.toDouble())
        })
        put("opacity", c.opacity.toDouble())
        put("blendMode", c.blendMode)
        put("slowMoMode", c.slowMoMode.key)
        c.motionTrack?.let { mt ->
            put("motionTrack", JSONObject().apply {
                put("targetX", mt.targetX.toDouble())
                put("targetY", mt.targetY.toDouble())
                put("boxSize", mt.boxSize.toDouble())
                put("samples", JSONArray().apply {
                    mt.samples.forEach { s ->
                        put(JSONObject().apply {
                            put("t", s.timeOffsetMs)
                            put("x", s.xNorm.toDouble())
                            put("y", s.yNorm.toDouble())
                            put("c", s.confidence.toDouble())
                        })
                    }
                })
            })
        }
        put("colorGrading", JSONObject().apply {
            val g = c.colorGrading
            put("brightness", g.brightness.toDouble()); put("contrast", g.contrast.toDouble())
            put("saturation", g.saturation.toDouble()); put("warmth", g.warmth.toDouble())
            put("vignette", g.vignette.toDouble()); put("lutPresetKey", g.lutPresetKey)
            put("exposure", g.exposure.toDouble()); put("highlights", g.highlights.toDouble())
            put("shadows", g.shadows.toDouble()); put("tint", g.tint.toDouble())
            put("fade", g.fade.toDouble()); put("sharpen", g.sharpen.toDouble())
            put("grain", g.grain.toDouble())
        })
        put("keyframes", encodeKeyframes(c.keyframes))
    }

    fun decodeProject(raw: String): VideoProject {
        val o = JSONObject(raw)
        val bgObj = o.optJSONObject("canvasBackground")
        val canvasBg = if (bgObj != null) {
            CanvasBackgroundSettings(
                type = CanvasBgType.fromKey(bgObj.optString("type")),
                colorHex = bgObj.optLong("colorHex", 0xFF080C12L),
                secondaryColorHex = bgObj.optLong("secondaryColorHex", 0xFF0D2622L),
                blurAmount = bgObj.optDouble("blurAmount", 0.55).toFloat().coerceIn(0f, 1f)
            )
        } else CanvasBackgroundSettings()

        return VideoProject(
            id = o.getString("id"),
            title = o.optString("title", "مشروع فيديو"),
            aspectRatio = VideoAspectRatio.fromKey(o.optString("aspectRatio")),
            aiMontageNotes = o.optString("aiMontageNotes", ""),
            canvasBackground = canvasBg,
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            clips = decodeClips(o.optJSONArray("clips")),
            overlayClips = decodeClips(o.optJSONArray("overlayClips")),
            textOverlays = buildList {
                val arr = o.optJSONArray("textOverlays") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val t = arr.getJSONObject(i)
                    add(
                        TextOverlayItem(
                            id = t.getString("id"),
                            text = t.optString("text", ""),
                            startMs = t.optLong("startMs", 0L),
                            endMs = t.optLong("endMs", 2500L),
                            xNorm = t.optDouble("xNorm", 0.5).toFloat(),
                            yNorm = t.optDouble("yNorm", 0.8).toFloat(),
                            fontSizeSp = t.optDouble("fontSizeSp", 24.0).toFloat(),
                            textColorHex = t.optLong("textColorHex", 0xFFF8FAFC),
                            bgColorHex = t.optLong("bgColorHex", 0xAA061014),
                            animation = TextAnimationStyle.fromKey(t.optString("animation")),
                            isRtlSubtitle = t.optBoolean("isRtlSubtitle", true),
                            fontKey = t.optString("fontKey").ifBlank { "CAIRO" },
                            isBold = t.optBoolean("isBold", true),
                            strokeColorHex = t.optLong("strokeColorHex", 0xFF000000L),
                            strokeWidth = t.optDouble("strokeWidth", 0.0).toFloat(),
                            rotationDeg = t.optDouble("rotationDeg", 0.0).toFloat(),
                            opacity = t.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
                            letterSpacing = t.optDouble("letterSpacing", 0.0).toFloat(),
                            shadowColorHex = t.optLong("shadowColorHex", 0xCC000000L),
                            shadowRadius = t.optDouble("shadowRadius", 0.0).toFloat().coerceIn(0f, 32f),
                            animSpeed = t.optDouble("animSpeed", 1.0).toFloat().coerceIn(0.25f, 3.0f),
                            keyframes = decodeKeyframes(t.optJSONArray("keyframes"))
                        )
                    )
                }
            },
            stickerOverlays = buildList {
                val arr = o.optJSONArray("stickerOverlays") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    add(
                        StickerOverlayItem(
                            id = s.getString("id"),
                            emojiOrSymbol = s.optString("emojiOrSymbol", "✨"),
                            label = s.optString("label", "ملصق"),
                            startMs = s.optLong("startMs", 0L),
                            endMs = s.optLong("endMs", 2500L),
                            xNorm = s.optDouble("xNorm", 0.5).toFloat(),
                            yNorm = s.optDouble("yNorm", 0.3).toFloat(),
                            scale = s.optDouble("scale", 1.0).toFloat(),
                            rotationDeg = s.optDouble("rotationDeg", 0.0).toFloat(),
                            opacity = s.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
                            keyframes = decodeKeyframes(s.optJSONArray("keyframes"))
                        )
                    )
                }
            },
            audioClips = buildList {
                val arr = o.optJSONArray("audioClips") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val a = arr.getJSONObject(i)
                    add(
                        AudioTrackClip(
                            id = a.getString("id"),
                            title = a.optString("title", "صوت"),
                            sourcePathOrUri = a.optString("sourcePathOrUri", ""),
                            sfxWaveStyle = SfxWaveStyle.fromKey(a.optString("sfxWaveStyle")),
                            startMs = a.optLong("startMs", 0L),
                            durationMs = a.optLong("durationMs", 1200L),
                            volume = a.optDouble("volume", 0.85).toFloat(),
                            muted = a.optBoolean("muted", false),
                            fadeInMs = a.optLong("fadeInMs", 150L),
                            fadeOutMs = a.optLong("fadeOutMs", 200L),
                            pitchFactor = a.optDouble("pitchFactor", 1.0).toFloat(),
                            echoEnabled = a.optBoolean("echoEnabled", false),
                            audioFilter = a.optString("audioFilter").ifBlank { "none" },
                            noiseReduction = a.optBoolean("noiseReduction", false),
                            voiceEnhance = a.optBoolean("voiceEnhance", false),
                            reversed = a.optBoolean("reversed", false)
                        )
                    )
                }
            },
            appliedEffects = buildList {
                val arr = o.optJSONArray("appliedEffects") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val e = arr.getJSONObject(i)
                    add(
                        AppliedEffectLayer(
                            id = e.getString("id"),
                            presetId = e.getString("presetId"),
                            titleAr = e.optString("titleAr", "تأثير"),
                            category = EffectCategory.fromKey(e.optString("category")),
                            rendererKey = e.optString("rendererKey", "vfx_pulse"),
                            startMs = e.optLong("startMs", 0L),
                            endMs = e.optLong("endMs", 3000L),
                            tweaks = EffectTweakParams(
                                intensity = e.optDouble("intensity", 0.75).toFloat(),
                                speed = e.optDouble("speed", 1.0).toFloat(),
                                tintColorHex = e.optLong("tintColorHex", 0xFF10B981L),
                                directionDeg = e.optDouble("directionDeg", 0.0).toFloat(),
                                durationMs = (e.optLong("endMs", 3000L) - e.optLong("startMs", 0L)).coerceAtLeast(300L),
                                reversed = e.optBoolean("reversed", false)
                            ),
                            isVisible = e.optBoolean("isVisible", true),
                            opacity = e.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
                            customAssetPath = e.optString("customAssetPath", "")
                        )
                    )
                }
            }
        )
    }

    private fun decodeClips(arr: JSONArray?): List<VideoTrackClip> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val c = arr.getJSONObject(i)
                val gObj = c.optJSONObject("colorGrading") ?: JSONObject()
                val tObj = c.optJSONObject("transform")
                val ckObj = c.optJSONObject("chromaKey")
                val mObj = c.optJSONObject("mask")
                val coObj = c.optJSONObject("cutout")
                val bObj = c.optJSONObject("beauty")
                val ptsArr = c.optJSONArray("speedCurvePoints")
                val curvePts = buildList {
                    if (ptsArr != null) {
                        for (j in 0 until ptsArr.length()) {
                            val po = ptsArr.getJSONObject(j)
                            add(
                                SpeedCurvePoint(
                                    positionNorm = po.optDouble("pos", 0.0).toFloat().coerceIn(0f, 1f),
                                    speed = po.optDouble("speed", 1.0).toFloat().coerceIn(SpeedCurveEvaluator.MIN_CURVE_SPEED, SpeedCurveEvaluator.MAX_CURVE_SPEED)
                                )
                            )
                        }
                    }
                }
                add(
                    VideoTrackClip(
                        id = c.getString("id"),
                        sourceUri = c.optString("sourceUri", ""),
                        title = c.optString("title", "مقطع"),
                        sourceType = VideoClipSourceType.fromKey(c.optString("sourceType")),
                        trimStartMs = c.optLong("trimStartMs", 0L),
                        trimEndMs = c.optLong("trimEndMs", 4000L),
                        sourceDurationMs = c.optLong("sourceDurationMs", 4000L),
                        speed = c.optDouble("speed", 1.0).toFloat(),
                        volume = c.optDouble("volume", 1.0).toFloat(),
                        muted = c.optBoolean("muted", false),
                        isOverlayPip = c.optBoolean("isOverlayPip", false),
                        timelineStartMs = c.optLong("timelineStartMs", 0L),
                        pipScale = c.optDouble("pipScale", 0.36).toFloat(),
                        pipX = c.optDouble("pipX", 0.68).toFloat(),
                        pipY = c.optDouble("pipY", 0.22).toFloat(),
                        transitionIn = VideoTransitionType.fromKey(c.optString("transitionIn")),
                        transitionDurationMs = c.optLong("transitionDurationMs", 500L),
                        accentColorHex = c.optLong("accentColorHex", 0xFF10B981L),
                        reversed = c.optBoolean("reversed", false),
                        speedCurvePreset = SpeedCurvePreset.fromKey(c.optString("speedCurvePreset")),
                        speedCurvePoints = curvePts,
                        transform = if (tObj != null) ClipTransformSettings(
                            rotationDeg = tObj.optDouble("rotationDeg", 0.0).toFloat(),
                            flipHorizontal = tObj.optBoolean("flipHorizontal", false),
                            flipVertical = tObj.optBoolean("flipVertical", false),
                            cropZoom = tObj.optDouble("cropZoom", 1.0).toFloat(),
                            cropOffsetX = tObj.optDouble("cropOffsetX", 0.0).toFloat(),
                            cropOffsetY = tObj.optDouble("cropOffsetY", 0.0).toFloat(),
                            fitMode = ClipFitMode.fromKey(tObj.optString("fitMode"))
                        ) else ClipTransformSettings(),
                        chromaKey = if (ckObj != null) ChromaKeySettings(
                            enabled = ckObj.optBoolean("enabled", false),
                            keyColorHex = ckObj.optLong("keyColorHex", 0xFF00FF00L),
                            intensity = ckObj.optDouble("intensity", 0.36).toFloat(),
                            shadow = ckObj.optDouble("shadow", 0.14).toFloat(),
                            feather = ckObj.optDouble("feather", 0.16).toFloat()
                        ) else ChromaKeySettings(),
                        mask = if (mObj != null) ClipMaskSettings(
                            shape = MaskShapeType.fromKey(mObj.optString("shape")),
                            centerX = mObj.optDouble("centerX", 0.5).toFloat(),
                            centerY = mObj.optDouble("centerY", 0.5).toFloat(),
                            widthNorm = mObj.optDouble("widthNorm", 0.66).toFloat(),
                            heightNorm = mObj.optDouble("heightNorm", 0.66).toFloat(),
                            rotationDeg = mObj.optDouble("rotationDeg", 0.0).toFloat(),
                            feather = mObj.optDouble("feather", 0.08).toFloat(),
                            inverted = mObj.optBoolean("inverted", false)
                        ) else ClipMaskSettings(),
                        cutout = if (coObj != null) BackgroundCutoutSettings(
                            mode = CutoutMode.fromKey(coObj.optString("mode")),
                            sensitivity = coObj.optDouble("sensitivity", 0.28).toFloat(),
                            feather = coObj.optDouble("feather", 0.16).toFloat(),
                            processedImagePath = coObj.optString("processedImagePath", "")
                        ) else BackgroundCutoutSettings(),
                        stabilizationStrength = c.optDouble("stabilizationStrength", 0.0).toFloat().coerceIn(0f, 1f),
                        beauty = if (bObj != null) BeautySettings(
                            smoothness = bObj.optDouble("smoothness", 0.0).toFloat(),
                            brighten = bObj.optDouble("brighten", 0.0).toFloat(),
                            warmGlow = bObj.optDouble("warmGlow", 0.0).toFloat(),
                            rosy = bObj.optDouble("rosy", 0.0).toFloat()
                        ) else BeautySettings(),
                        opacity = c.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
                        blendMode = c.optString("blendMode").ifBlank { "normal" },
                        slowMoMode = SlowMoInterpolationMode.fromKey(c.optString("slowMoMode")),
                        motionTrack = c.optJSONObject("motionTrack")?.let { mt ->
                            val sArr = mt.optJSONArray("samples")
                            val samples = buildList {
                                if (sArr != null) {
                                    for (j in 0 until sArr.length()) {
                                        val so = sArr.getJSONObject(j)
                                        add(
                                            MotionTrackSample(
                                                timeOffsetMs = so.optLong("t", 0L),
                                                xNorm = so.optDouble("x", 0.5).toFloat(),
                                                yNorm = so.optDouble("y", 0.5).toFloat(),
                                                confidence = so.optDouble("c", 1.0).toFloat()
                                            )
                                        )
                                    }
                                }
                            }
                            MotionTrackData(
                                targetX = mt.optDouble("targetX", 0.5).toFloat(),
                                targetY = mt.optDouble("targetY", 0.5).toFloat(),
                                boxSize = mt.optDouble("boxSize", 0.16).toFloat(),
                                samples = samples
                            )
                        },
                        colorGrading = ColorGradingSettings(
                            brightness = gObj.optDouble("brightness", 0.0).toFloat(),
                            contrast = gObj.optDouble("contrast", 1.0).toFloat(),
                            saturation = gObj.optDouble("saturation", 1.0).toFloat(),
                            warmth = gObj.optDouble("warmth", 0.0).toFloat(),
                            vignette = gObj.optDouble("vignette", 0.0).toFloat(),
                            lutPresetKey = gObj.optString("lutPresetKey", ""),
                            exposure = gObj.optDouble("exposure", 0.0).toFloat(),
                            highlights = gObj.optDouble("highlights", 0.0).toFloat(),
                            shadows = gObj.optDouble("shadows", 0.0).toFloat(),
                            tint = gObj.optDouble("tint", 0.0).toFloat(),
                            fade = gObj.optDouble("fade", 0.0).toFloat(),
                            sharpen = gObj.optDouble("sharpen", 0.0).toFloat(),
                            grain = gObj.optDouble("grain", 0.0).toFloat()
                        ),
                        keyframes = decodeKeyframes(c.optJSONArray("keyframes"))
                    )
                )
            }
        }
    }

    private fun safeId(id: String): String = id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
}
