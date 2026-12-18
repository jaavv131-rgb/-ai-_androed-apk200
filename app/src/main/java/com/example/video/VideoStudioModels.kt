package com.example.video

import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong

enum class StudioLanguage(val code: String, val label: String) {
    AR("ar", "عربي"),
    EN("en", "EN")
}

enum class VideoAspectRatio(
    val key: String,
    val label: String,
    val ratio: Float,
    val previewWidth: Int,
    val previewHeight: Int
) {
    LANDSCAPE_16_9("16_9", "16:9", 16f / 9f, 640, 360),
    PORTRAIT_9_16("9_16", "9:16", 9f / 16f, 360, 640),
    SQUARE_1_1("1_1", "1:1", 1f, 480, 480),
    PORTRAIT_4_5("4_5", "4:5", 4f / 5f, 416, 520),
    PORTRAIT_3_4("3_4", "3:4", 3f / 4f, 400, 532),
    LANDSCAPE_4_3("4_3", "4:3", 4f / 3f, 560, 420),
    CINEMA_21_9("21_9", "2.35:1", 2.35f, 680, 288);

    companion object {
        fun fromKey(key: String?): VideoAspectRatio = entries.firstOrNull { it.key == key } ?: LANDSCAPE_16_9
    }
}

enum class ExportQualityPreset(
    val key: String,
    val label: String,
    val longEdgePx: Int,
    val bitrateBps: Int,
    val fps: Int
) {
    SD_480P("480p", "480p", 854, 2_200_000, 24),
    HD_720P("720p", "720p HD", 1280, 5_000_000, 30),
    FHD_1080P("1080p", "1080p FHD", 1920, 10_000_000, 30),
    UHD_4K("4k", "4K UHD", 3840, 28_000_000, 30);

    fun resolveDimensions(aspect: VideoAspectRatio): Pair<Int, Int> {
        val rawW: Int
        val rawH: Int
        when {
            aspect.ratio > 1.01f -> {
                rawW = longEdgePx
                rawH = (longEdgePx / aspect.ratio).toInt()
            }
            aspect.ratio < 0.99f -> {
                rawH = longEdgePx
                rawW = (longEdgePx * aspect.ratio).toInt()
            }
            else -> {
                val side = (longEdgePx * 0.75f).toInt()
                rawW = side
                rawH = side
            }
        }
        // MediaCodec H.264 requires dimensions aligned to multiples of 16
        val alignedW = (rawW / 16) * 16
        val alignedH = (rawH / 16) * 16
        return alignedW.coerceAtLeast(256) to alignedH.coerceAtLeast(256)
    }

    companion object {
        fun fromKey(key: String?): ExportQualityPreset = entries.firstOrNull { it.key == key } ?: HD_720P
    }
}

data class ExportConfig(
    val quality: ExportQualityPreset = ExportQualityPreset.FHD_1080P,
    val fps: Int = quality.fps,
    val bitrateBps: Int = quality.bitrateBps,
    val includeAudio: Boolean = true,
    val includeWatermark: Boolean = false,
    val smartHdr: Boolean = false
) {
    val bitrateMbps: Float get() = bitrateBps / 1_000_000f

    fun estimateFileSizeMb(durationMs: Long): Float {
        val secs = durationMs.coerceAtLeast(1000L) / 1000f
        val audioBps = if (includeAudio) 128_000 else 0
        val hdrFactor = if (smartHdr) 1.15 else 1.0
        val totalBytes = ((bitrateBps * hdrFactor + audioBps) / 8.0) * secs
        return (totalBytes / (1024.0 * 1024.0)).toFloat().coerceAtLeast(0.1f)
    }

    companion object {
        fun fromPreset(
            preset: ExportQualityPreset,
            includeWatermark: Boolean = false,
            smartHdr: Boolean = false
        ) = ExportConfig(
            quality = preset,
            fps = preset.fps,
            bitrateBps = preset.bitrateBps,
            includeAudio = true,
            includeWatermark = includeWatermark,
            smartHdr = smartHdr
        )
    }
}

data class ExportDeviceCapabilities(
    val supports4k: Boolean = false,
    val supports1080p60: Boolean = true,
    val supports4k60: Boolean = false,
    val supportsHevc: Boolean = false,
    val supportsHdr10: Boolean = false
)

enum class VideoClipSourceType(val key: String) {
    VIDEO("video"),
    IMAGE("image"),
    COLOR_CARD("color_card");

    companion object {
        fun fromKey(key: String?): VideoClipSourceType = entries.firstOrNull { it.key == key } ?: IMAGE
    }
}

enum class VideoTransitionType(val key: String, val arabicLabel: String, val englishLabel: String = arabicLabel) {
    NONE("none", "بدون", "None"),
    CROSSFADE("crossfade", "تلاشي ناعم", "Dissolve"),
    SLIDE_LEFT("slide_left", "انزلاق يسار", "Slide Left"),
    SLIDE_RIGHT("slide_right", "انزلاق يمين", "Slide Right"),
    ZOOM_IN("zoom_in", "تقريب سريع", "Pull In"),
    ZOOM_OUT("zoom_out", "تبعيد سلس", "Pull Out"),
    FLASH_WHITE("flash_white", "ومضة بيضاء", "White Flash"),
    WIPE_RIGHT("wipe_right", "مسح أفقي", "Wipe"),
    GLITCH_CUT("glitch_cut", "قطع رقمي", "Glitch"),
    SPIN_360("spin_360", "دوران 360°", "Spin 360°"),
    BLUR_DISSOLVE("blur_dissolve", "ضبابية ناعمة", "Blur Mix"),
    FLIP_3D("flip_3d", "قلب ثلاثي 3D", "3D Flip"),
    MASK_CIRCLE("mask_circle", "قناع دائري", "Iris Circle"),
    LIGHT_BURN("light_burn", "حرق ضوئي", "Light Burn"),
    SMOKE_SWEEP("smoke_sweep", "مسح دخاني", "Smoke"),
    SLIDE_UP("slide_up", "انزلاق للأعلى", "Slide Up"),
    SLIDE_DOWN("slide_down", "انزلاق للأسفل", "Slide Down"),
    WIPE_LEFT("wipe_left", "مسح لليسار", "Wipe Left"),
    WIPE_UP("wipe_up", "مسح للأعلى", "Wipe Up"),
    WIPE_DOWN("wipe_down", "مسح للأسفل", "Wipe Down"),
    SPIN_CCW("spin_ccw", "دوران عكسي 360°", "Spin CCW"),
    FLIP_3D_VERTICAL("flip_3d_vertical", "قلب رأسي 3D", "3D Flip V"),
    MASK_CIRCLE_OUT("mask_circle_out", "إغلاق دائري", "Iris Out"),
    SPLIT_HORIZONTAL("split_horizontal", "انقسام أفقي", "Split H"),
    SPLIT_VERTICAL("split_vertical", "انقسام رأسي", "Split V"),
    MERGE_HORIZONTAL("merge_horizontal", "دمج أفقي", "Merge H"),
    WHIP_PAN_LEFT("whip_pan_left", "سحب خاطف يسار", "Whip Left"),
    WHIP_PAN_RIGHT("whip_pan_right", "سحب خاطف يمين", "Whip Right"),
    WHIP_PAN_UP("whip_pan_up", "سحب خاطف أعلى", "Whip Up"),
    WHIP_PAN_DOWN("whip_pan_down", "سحب خاطف أسفل", "Whip Down"),
    SPEED_RAMP_FAST("speed_ramp_fast", "اندفاع سريع", "Fast Rush"),
    SPEED_RAMP_SLOW("speed_ramp_slow", "تباطؤ ناعم", "Slow Drift"),
    GLITCH_FLASH("glitch_flash", "ومضة وتشويش", "Glitch Flash");

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): VideoTransitionType = entries.firstOrNull { it.key == key } ?: NONE
    }
}

enum class SpeedCurvePreset(
    val key: String,
    val arabicLabel: String,
    val englishLabel: String,
    val defaultPoints: List<SpeedCurvePoint>
) {
    NONE("none", "ثابت", "Normal", emptyList()),
    MONTAGE(
        "montage", "مونتاج", "Montage",
        listOf(
            SpeedCurvePoint(0f, 1.0f),
            SpeedCurvePoint(0.25f, 3.0f),
            SpeedCurvePoint(0.50f, 0.5f),
            SpeedCurvePoint(0.75f, 2.2f),
            SpeedCurvePoint(1f, 0.9f)
        )
    ),
    HERO(
        "hero", "بطولي", "Hero",
        listOf(
            SpeedCurvePoint(0f, 1.0f),
            SpeedCurvePoint(0.20f, 3.4f),
            SpeedCurvePoint(0.45f, 0.35f),
            SpeedCurvePoint(0.70f, 0.45f),
            SpeedCurvePoint(1f, 2.6f)
        )
    ),
    BULLET(
        "bullet", "رصاصة", "Bullet",
        listOf(
            SpeedCurvePoint(0f, 2.8f),
            SpeedCurvePoint(0.30f, 0.4f),
            SpeedCurvePoint(0.65f, 0.4f),
            SpeedCurvePoint(0.85f, 2.5f),
            SpeedCurvePoint(1f, 1.2f)
        )
    ),
    JUMP_CUT(
        "jump_cut", "قفزة", "Jump Cut",
        listOf(
            SpeedCurvePoint(0f, 1.0f),
            SpeedCurvePoint(0.25f, 2.8f),
            SpeedCurvePoint(0.50f, 0.8f),
            SpeedCurvePoint(0.75f, 2.8f),
            SpeedCurvePoint(1f, 1.0f)
        )
    ),
    FLASH_IN(
        "flash_in", "دخول خاطف", "Flash In",
        listOf(
            SpeedCurvePoint(0f, 3.2f),
            SpeedCurvePoint(0.30f, 1.4f),
            SpeedCurvePoint(0.60f, 0.9f),
            SpeedCurvePoint(0.85f, 0.9f),
            SpeedCurvePoint(1f, 1.0f)
        )
    ),
    FLASH_OUT(
        "flash_out", "خروج خاطف", "Flash Out",
        listOf(
            SpeedCurvePoint(0f, 1.0f),
            SpeedCurvePoint(0.35f, 0.9f),
            SpeedCurvePoint(0.65f, 1.2f),
            SpeedCurvePoint(0.85f, 2.8f),
            SpeedCurvePoint(1f, 3.4f)
        )
    ),
    CUSTOM(
        "custom", "مخصّص", "Custom",
        listOf(
            SpeedCurvePoint(0f, 1.0f),
            SpeedCurvePoint(0.25f, 1.5f),
            SpeedCurvePoint(0.50f, 0.6f),
            SpeedCurvePoint(0.75f, 1.8f),
            SpeedCurvePoint(1f, 1.0f)
        )
    );

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): SpeedCurvePreset = entries.firstOrNull { it.key == key } ?: NONE
    }
}

data class SpeedCurvePoint(
    val positionNorm: Float, // 0f..1f (in source-span domain)
    val speed: Float         // 0.1f..100.0f
)

enum class SlowMoInterpolationMode(val key: String, val arabicLabel: String, val englishLabel: String) {
    NONE("none", "إيقاف", "Off"),
    FRAME_BLEND("frame_blend", "دمج الإطارات", "Frame Blend"),
    OPTICAL_FLOW("optical_flow", "Optical Flow", "Optical Flow");

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): SlowMoInterpolationMode =
            entries.firstOrNull { it.key == key } ?: NONE
    }
}

data class MotionTrackSample(
    val timeOffsetMs: Long,
    val xNorm: Float,
    val yNorm: Float,
    val confidence: Float = 1f
)

data class MotionTrackData(
    val targetX: Float = 0.5f,
    val targetY: Float = 0.5f,
    val boxSize: Float = 0.16f,
    val samples: List<MotionTrackSample> = emptyList()
)

object SpeedCurveEvaluator {
    private const val STEPS = 48
    const val MIN_SPEED = 0.1f
    const val MAX_SPEED = 100.0f
    const val MIN_CURVE_SPEED = 0.1f
    const val MAX_CURVE_SPEED = 100.0f

    fun activePoints(preset: SpeedCurvePreset, customPoints: List<SpeedCurvePoint>): List<SpeedCurvePoint> {
        if (preset == SpeedCurvePreset.NONE) return emptyList()
        val raw = if (customPoints.size >= 2) customPoints else preset.defaultPoints
        return raw.sortedBy { it.positionNorm }
            .map { SpeedCurvePoint(it.positionNorm.coerceIn(0f, 1f), it.speed.coerceIn(MIN_CURVE_SPEED, MAX_CURVE_SPEED)) }
    }

    fun sampleSpeedAt(u: Float, points: List<SpeedCurvePoint>): Float {
        if (points.isEmpty()) return 1f
        val x = u.coerceIn(0f, 1f)
        if (points.size == 1 || x <= points.first().positionNorm) return points.first().speed
        if (x >= points.last().positionNorm) return points.last().speed
        val idx = points.indexOfFirst { it.positionNorm >= x }.coerceAtLeast(1)
        val a = points[idx - 1]
        val b = points[idx]
        val span = (b.positionNorm - a.positionNorm).coerceAtLeast(0.0001f)
        val t = ((x - a.positionNorm) / span).coerceIn(0f, 1f)
        // Smooth cosine interpolation for organic velocity ramps
        val smooth = (0.5f - 0.5f * cos(PI * t)).toFloat()
        return (a.speed + (b.speed - a.speed) * smooth).coerceIn(MIN_CURVE_SPEED, MAX_CURVE_SPEED)
    }

    fun instantaneousSpeed(
        sourceOffsetMs: Long,
        rawSpanMs: Long,
        baseSpeed: Float,
        preset: SpeedCurvePreset,
        customPoints: List<SpeedCurvePoint>
    ): Float {
        if (preset == SpeedCurvePreset.NONE) return baseSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
        val safeSpan = rawSpanMs.coerceAtLeast(100L)
        val u = (sourceOffsetMs.toFloat() / safeSpan).coerceIn(0f, 1f)
        return sampleSpeedAt(u, activePoints(preset, customPoints))
    }

    /**
     * Integrates dt_timeline = du * rawSpan / speed(u) over u in [0, 1].
     */
    fun effectiveDurationMs(
        rawSpanMs: Long,
        baseSpeed: Float,
        preset: SpeedCurvePreset,
        customPoints: List<SpeedCurvePoint>
    ): Long {
        val safeSpan = rawSpanMs.coerceAtLeast(100L)
        if (preset == SpeedCurvePreset.NONE) {
            return (safeSpan / baseSpeed.coerceIn(MIN_SPEED, MAX_SPEED)).toLong().coerceAtLeast(100L)
        }
        val pts = activePoints(preset, customPoints)
        val du = 1.0 / STEPS
        var integral = 0.0
        for (i in 0 until STEPS) {
            val u0 = (i * du).toFloat()
            val u1 = ((i + 1) * du).toFloat()
            val inv0 = 1.0 / sampleSpeedAt(u0, pts)
            val inv1 = 1.0 / sampleSpeedAt(u1, pts)
            integral += 0.5 * (inv0 + inv1) * du
        }
        return (safeSpan * integral).roundToLong().coerceAtLeast(100L)
    }

    /**
     * Maps local playback timeline offset [localTimelineMs] to source offset within [0, rawSpanMs].
     */
    fun mapTimelineToSourceOffsetMs(
        localTimelineMs: Long,
        rawSpanMs: Long,
        baseSpeed: Float,
        preset: SpeedCurvePreset,
        customPoints: List<SpeedCurvePoint>
    ): Long {
        val safeSpan = rawSpanMs.coerceAtLeast(100L)
        if (preset == SpeedCurvePreset.NONE) {
            return (localTimelineMs * baseSpeed.coerceIn(MIN_SPEED, MAX_SPEED)).roundToLong().coerceIn(0L, safeSpan)
        }
        val pts = activePoints(preset, customPoints)
        val target = localTimelineMs.coerceAtLeast(0L).toDouble()
        val du = 1.0 / STEPS
        var accum = 0.0
        for (i in 0 until STEPS) {
            val u0 = (i * du).toFloat()
            val u1 = ((i + 1) * du).toFloat()
            val inv0 = 1.0 / sampleSpeedAt(u0, pts)
            val inv1 = 1.0 / sampleSpeedAt(u1, pts)
            val segDt = safeSpan * 0.5 * (inv0 + inv1) * du
            if (i == STEPS - 1 && (accum + segDt) - target <= 0.51) {
                return safeSpan
            }
            if (accum + segDt >= target && segDt > 0.0) {
                val frac = ((target - accum) / segDt).coerceIn(0.0, 1.0)
                val u = u0 + (u1 - u0) * frac
                return (u * safeSpan).roundToLong().coerceIn(0L, safeSpan)
            }
            accum += segDt
        }
        return safeSpan
    }
}

enum class KeyframeEasing(val key: String, val arabicLabel: String, val englishLabel: String = arabicLabel) {
    LINEAR("linear", "خطي", "Linear"),
    EASE_IN("ease_in", "دخول سلس", "Ease In"),
    EASE_OUT("ease_out", "خروج سلس", "Ease Out"),
    EASE_IN_OUT("ease_in_out", "سلس", "Ease In/Out"),
    OVERSHOOT("overshoot", "ارتداد حيوي", "Bounce"),
    BEZIER("bezier", "منحنى Bezier", "Bezier");

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): KeyframeEasing = entries.firstOrNull { it.key == key } ?: EASE_IN_OUT
    }
}

data class VideoKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeOffsetMs: Long,
    val offsetX: Float = 0f,     // -0.6..0.6 normalized
    val offsetY: Float = 0f,     // -0.6..0.6 normalized
    val scale: Float = 1f,       // 0.3..3.0
    val rotationDeg: Float = 0f, // -180..180
    val opacity: Float = 1f,     // 0..1
    val easing: KeyframeEasing = KeyframeEasing.EASE_IN_OUT,
    val bezierX1: Float = 0.42f,
    val bezierY1: Float = 0.0f,
    val bezierX2: Float = 0.58f,
    val bezierY2: Float = 1.0f
)

data class EvaluatedTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f
)

object KeyframeInterpolator {
    fun evaluate(keyframes: List<VideoKeyframe>, localTimeMs: Long): EvaluatedTransform {
        if (keyframes.isEmpty()) return EvaluatedTransform()
        val sorted = keyframes.sortedBy { it.timeOffsetMs }
        if (sorted.size == 1 || localTimeMs <= sorted.first().timeOffsetMs) {
            val k = sorted.first()
            return EvaluatedTransform(k.offsetX, k.offsetY, k.scale, k.rotationDeg, k.opacity)
        }
        if (localTimeMs >= sorted.last().timeOffsetMs) {
            val k = sorted.last()
            return EvaluatedTransform(k.offsetX, k.offsetY, k.scale, k.rotationDeg, k.opacity)
        }
        val rightIdx = sorted.indexOfFirst { it.timeOffsetMs >= localTimeMs }.coerceAtLeast(1)
        val a = sorted[rightIdx - 1]
        val b = sorted[rightIdx]
        val span = (b.timeOffsetMs - a.timeOffsetMs).coerceAtLeast(1L).toFloat()
        val rawT = ((localTimeMs - a.timeOffsetMs) / span).coerceIn(0f, 1f)
        val t = applyEasing(rawT, b.easing, b.bezierX1, b.bezierY1, b.bezierX2, b.bezierY2)
        return EvaluatedTransform(
            offsetX = lerp(a.offsetX, b.offsetX, t),
            offsetY = lerp(a.offsetY, b.offsetY, t),
            scale = lerp(a.scale, b.scale, t),
            rotationDeg = lerp(a.rotationDeg, b.rotationDeg, t),
            opacity = lerp(a.opacity, b.opacity, t).coerceIn(0f, 1f)
        )
    }

    fun applyEasing(
        t: Float,
        easing: KeyframeEasing,
        x1: Float = 0.42f,
        y1: Float = 0f,
        x2: Float = 0.58f,
        y2: Float = 1f
    ): Float = when (easing) {
        KeyframeEasing.LINEAR -> t
        KeyframeEasing.EASE_IN -> t * t * t
        KeyframeEasing.EASE_OUT -> {
            val inv = 1f - t
            1f - inv * inv * inv
        }
        KeyframeEasing.EASE_IN_OUT -> (0.5f - 0.5f * cos(PI * t)).toFloat()
        KeyframeEasing.OVERSHOOT -> {
            val back = t - 1f
            1f + 2.2f * back * back * back + 1.2f * back * back
        }
        KeyframeEasing.BEZIER -> solveCubicBezier(
            x = t.coerceIn(0f, 1f),
            x1 = x1.coerceIn(0f, 1f),
            y1 = y1.coerceIn(-0.5f, 1.5f),
            x2 = x2.coerceIn(0f, 1f),
            y2 = y2.coerceIn(-0.5f, 1.5f)
        )
    }

    /**
     * Evaluates y(x) of the CSS/CapCut cubic-bezier(x1, y1, x2, y2) curve using Newton-Raphson
     * with a guaranteed bisection fallback for stability.
     */
    fun solveCubicBezier(x: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        val cx = 3.0 * x1
        val bx = 3.0 * (x2 - x1) - cx
        val ax = 1.0 - cx - bx

        val cy = 3.0 * y1
        val by = 3.0 * (y2 - y1) - cy
        val ay = 1.0 - cy - by

        fun sampleX(u: Double) = ((ax * u + bx) * u + cx) * u
        fun sampleY(u: Double) = ((ay * u + by) * u + cy) * u
        fun sampleDerivX(u: Double) = (3.0 * ax * u + 2.0 * bx) * u + cx

        var u = x.toDouble()
        for (i in 0 until 8) {
            val err = sampleX(u) - x
            if (kotlin.math.abs(err) < 1e-6) return sampleY(u).toFloat()
            val d = sampleDerivX(u)
            if (kotlin.math.abs(d) < 1e-6) break
            u -= err / d
        }
        var lo = 0.0
        var hi = 1.0
        u = x.toDouble()
        for (i in 0 until 24) {
            val sx = sampleX(u)
            if (kotlin.math.abs(sx - x) < 1e-6) break
            if (x > sx) lo = u else hi = u
            u = 0.5 * (lo + hi)
        }
        return sampleY(u).toFloat()
    }

    fun copyAtOffset(source: VideoKeyframe, newOffsetMs: Long): VideoKeyframe =
        source.copy(id = UUID.randomUUID().toString(), timeOffsetMs = newOffsetMs.coerceAtLeast(0L))

    fun shiftAll(keyframes: List<VideoKeyframe>, deltaMs: Long, maxDurationMs: Long): List<VideoKeyframe> =
        keyframes.map { it.copy(timeOffsetMs = (it.timeOffsetMs + deltaMs).coerceIn(0L, maxDurationMs.coerceAtLeast(0L))) }
            .sortedBy { it.timeOffsetMs }

    fun scaleTiming(keyframes: List<VideoKeyframe>, factor: Float, maxDurationMs: Long): List<VideoKeyframe> {
        val f = factor.coerceIn(0.2f, 5.0f)
        return keyframes.map { it.copy(timeOffsetMs = (it.timeOffsetMs * f).roundToLong().coerceIn(0L, maxDurationMs.coerceAtLeast(0L))) }
            .sortedBy { it.timeOffsetMs }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}

enum class ClipFitMode(val key: String, val arabicLabel: String, val englishLabel: String) {
    FIT("fit", "احتواء", "Fit"),
    FILL("fill", "ملء", "Fill"),
    STRETCH("stretch", "تمديد", "Stretch");

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): ClipFitMode = entries.firstOrNull { it.key == key } ?: FIT
    }
}

data class ClipTransformSettings(
    val rotationDeg: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropZoom: Float = 1f,
    val cropOffsetX: Float = 0f,
    val cropOffsetY: Float = 0f,
    val fitMode: ClipFitMode = ClipFitMode.FIT
)

data class ChromaKeySettings(
    val enabled: Boolean = false,
    val keyColorHex: Long = 0xFF00FF00L,
    val intensity: Float = 0.36f, // 0.05..0.95 chroma distance threshold
    val shadow: Float = 0.14f,    // 0..0.6 spill / shadow softness
    val feather: Float = 0.16f    // 0..0.5 transition band
)

enum class MaskShapeType(val key: String, val arabicLabel: String, val englishLabel: String) {
    NONE("none", "بدون", "None"),
    SPLIT("split", "انقسام", "Split"),
    FILMSTRIP("filmstrip", "شريط", "Filmstrip"),
    CIRCLE("circle", "دائرة", "Circle"),
    RECTANGLE("rectangle", "مستطيل", "Rectangle"),
    HEART("heart", "قلب", "Heart"),
    STAR("star", "نجمة", "Star"),
    DIAMOND("diamond", "معيّن", "Diamond");

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): MaskShapeType = entries.firstOrNull { it.key == key } ?: NONE
    }
}

data class ClipMaskSettings(
    val shape: MaskShapeType = MaskShapeType.NONE,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val widthNorm: Float = 0.66f,
    val heightNorm: Float = 0.66f,
    val rotationDeg: Float = 0f,
    val feather: Float = 0.08f,
    val inverted: Boolean = false
)

enum class CutoutMode(val key: String, val arabicLabel: String, val englishLabel: String) {
    NONE("none", "بدون", "None"),
    SMART_BORDER("smart_border", "عزل محلي ذكي", "Local Cutout"),
    AI_CLOUD("ai_cloud", "عزل بالذكاء AI", "AI Cutout");

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): CutoutMode = entries.firstOrNull { it.key == key } ?: NONE
    }
}

data class BackgroundCutoutSettings(
    val mode: CutoutMode = CutoutMode.NONE,
    val sensitivity: Float = 0.28f,
    val feather: Float = 0.16f,
    val processedImagePath: String = ""
)

data class BeautySettings(
    val smoothness: Float = 0f, // 0..1 skin-tone smoothing
    val brighten: Float = 0f,   // 0..1 portrait lift
    val warmGlow: Float = 0f,   // 0..1 warm studio tone
    val rosy: Float = 0f        // 0..1 subtle warmth on red channel
) {
    val isActive: Boolean get() = smoothness > 0.01f || brighten > 0.01f || warmGlow > 0.01f || rosy > 0.01f
}

enum class CanvasBgType(val key: String, val arabicLabel: String, val englishLabel: String) {
    COLOR("color", "لون", "Color"),
    BLUR("blur", "ضبابية", "Blur"),
    GRADIENT("gradient", "تدرج", "Gradient");

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): CanvasBgType = entries.firstOrNull { it.key == key } ?: COLOR
    }
}

data class CanvasBackgroundSettings(
    val type: CanvasBgType = CanvasBgType.COLOR,
    val colorHex: Long = 0xFF080C12L,
    val secondaryColorHex: Long = 0xFF0D2622L,
    val blurAmount: Float = 0.55f
)

data class ColorGradingSettings(
    val brightness: Float = 0f,    // -0.5..0.5
    val contrast: Float = 1f,      // 0.5..1.8
    val saturation: Float = 1f,    // 0.0..2.0
    val warmth: Float = 0f,        // -0.5..0.5
    val vignette: Float = 0f,      // 0.0..1.0
    val lutPresetKey: String = "",
    val exposure: Float = 0f,      // -0.5..0.5
    val highlights: Float = 0f,    // -0.5..0.5
    val shadows: Float = 0f,       // -0.5..0.5
    val tint: Float = 0f,          // -0.5..0.5 (green <-> magenta)
    val fade: Float = 0f,          // 0.0..0.6
    val sharpen: Float = 0f,       // 0.0..1.0
    val grain: Float = 0f          // 0.0..1.0
)

data class VideoTrackClip(
    val id: String = UUID.randomUUID().toString(),
    val sourceUri: String = "",
    val title: String,
    val sourceType: VideoClipSourceType,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 4000L,
    val sourceDurationMs: Long = 4000L,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val isOverlayPip: Boolean = false,
    val timelineStartMs: Long = 0L,
    val pipScale: Float = 0.36f,
    val pipX: Float = 0.68f,
    val pipY: Float = 0.22f,
    val transitionIn: VideoTransitionType = VideoTransitionType.CROSSFADE,
    val transitionDurationMs: Long = 500L,
    val colorGrading: ColorGradingSettings = ColorGradingSettings(),
    val keyframes: List<VideoKeyframe> = emptyList(),
    val accentColorHex: Long = 0xFF10B981,
    val reversed: Boolean = false,
    val speedCurvePreset: SpeedCurvePreset = SpeedCurvePreset.NONE,
    val speedCurvePoints: List<SpeedCurvePoint> = emptyList(),
    val transform: ClipTransformSettings = ClipTransformSettings(),
    val chromaKey: ChromaKeySettings = ChromaKeySettings(),
    val mask: ClipMaskSettings = ClipMaskSettings(),
    val cutout: BackgroundCutoutSettings = BackgroundCutoutSettings(),
    val stabilizationStrength: Float = 0f,
    val beauty: BeautySettings = BeautySettings(),
    val opacity: Float = 1f,
    val blendMode: String = "normal",
    val slowMoMode: SlowMoInterpolationMode = SlowMoInterpolationMode.NONE,
    val motionTrack: MotionTrackData? = null
) {
    val effectiveDurationMs: Long
        get() {
            val rawSpan = (trimEndMs - trimStartMs).coerceAtLeast(100L)
            return SpeedCurveEvaluator.effectiveDurationMs(rawSpan, speed, speedCurvePreset, speedCurvePoints)
        }
}

enum class TextAnimationStyle(val key: String, val arabicLabel: String, val englishLabel: String = arabicLabel) {
    NONE("none", "ثابت", "None"),
    FADE_UP("fade_up", "صعود ناعم", "Fade Up"),
    TYPEWRITER("typewriter", "آلة كاتبة", "Typewriter"),
    BOUNCE_POP("bounce_pop", "قفزة حيوية", "Bounce"),
    NEON_GLOW("neon_glow", "توهج نيون", "Neon Glow"),
    SLIDE_RTL("slide_rtl", "دخول عربي RTL", "Slide RTL"),
    WORD_BY_WORD("word_by_word", "كلمة بكلمة", "Word Pop"),
    LETTER_FLY("letter_fly", "تطاير الحروف", "Letter Fly"),
    THREE_D_EXTRUDE("three_d_extrude", "مجسّم ثلاثي 3D", "3D Extrude"),
    GOLD_METALLIC("gold_metallic", "ذهبي معدني", "Gold"),
    FIRE_TEXT("fire_text", "ناري متوهج", "Fire"),
    ICE_TEXT("ice_text", "جليدي بارد", "Ice"),
    EXPLODE_SCATTER("explode_scatter", "انفجار وانتشار", "Burst"),
    HANDWRITING("handwriting", "كتابة يدوية", "Write On"),
    CINEMATIC_TRACKING("cinematic_tracking", "سينمائي واسع", "Cinematic"),
    FADE_IN_OUT("fade_in_out", "تلاشي دخول وخروج", "Fade In/Out"),
    GLOW_SHADOW("glow_shadow", "توهج وظل عميق", "Glow & Shadow"),
    WAVE_FLOAT("wave_float", "تموج عائم", "Wave Float"),
    GLITCH_TEXT("glitch_text", "نص متقطع رقمي", "Glitch Text"),
    CINEMATIC_TITLE("cinematic_title", "عنوان سينمائي", "Cinema Title");

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): TextAnimationStyle = entries.firstOrNull { it.key == key } ?: FADE_UP
    }
}

data class TextOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val xNorm: Float = 0.5f,
    val yNorm: Float = 0.80f,
    val fontSizeSp: Float = 24f,
    val textColorHex: Long = 0xFFF8FAFC,
    val bgColorHex: Long = 0xAA061014,
    val animation: TextAnimationStyle = TextAnimationStyle.FADE_UP,
    val isRtlSubtitle: Boolean = true,
    val fontKey: String = "CAIRO",
    val isBold: Boolean = true,
    val strokeColorHex: Long = 0xFF000000L,
    val strokeWidth: Float = 0f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val letterSpacing: Float = 0f,
    val keyframes: List<VideoKeyframe> = emptyList(),
    val shadowColorHex: Long = 0xCC000000L,
    val shadowRadius: Float = 0f,
    val animSpeed: Float = 1f
)

data class TextStyleTemplate(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val sampleTextAr: String,
    val fontKey: String,
    val animation: TextAnimationStyle,
    val textColorHex: Long,
    val bgColorHex: Long,
    val strokeColorHex: Long = 0xFF000000L,
    val strokeWidth: Float = 0f,
    val fontSizeSp: Float = 26f,
    val letterSpacing: Float = 0f,
    val isBold: Boolean = true,
    val category: TextTemplateCategory = TextTemplateCategory.CINEMATIC,
    val sampleTextEn: String = sampleTextAr,
    val shadowColorHex: Long = 0xCC000000L,
    val shadowRadius: Float = 4f,
    val animSpeed: Float = 1f,
    val durationMs: Long = 3000L,
    val isBeatSynced: Boolean = false
)

data class StickerOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val emojiOrSymbol: String,
    val label: String,
    val startMs: Long,
    val endMs: Long,
    val xNorm: Float = 0.5f,
    val yNorm: Float = 0.3f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val keyframes: List<VideoKeyframe> = emptyList()
)

enum class SfxWaveStyle(val key: String) {
    WHOOSH("whoosh"),
    BOOM_IMPACT("boom"),
    SHUTTER_CLICK("shutter"),
    GLITCH_SPARK("glitch"),
    EMERALD_CHIME("chime"),
    BASS_RISER("riser"),
    EXPLOSION("explosion"),
    WIND("wind"),
    RAIN("rain"),
    THUNDER("thunder"),
    LASER("laser"),
    SCIFI_ENERGY("scifi_energy"),
    UI_CLICK("ui_click"),
    NOTIFICATION("notification"),
    CINEMATIC_SUSPENSE("suspense"),
    CARTOON_BOING("boing"),
    CARTOON_POP("pop"),
    ECHO_PING("echo_ping"),
    REVERSE_WHOOSH("reverse_whoosh"),
    SUB_DROP("sub_drop"),
    REVERB_HIT("reverb_hit"),
    BEAT_STOMP("beat_stomp"),
    BEAT_SNAP("beat_snap"),
    FAST_SWISH("fast_swish"),
    SLOW_DRONE("slow_drone"),
    HEARTBEAT("heartbeat"),
    TAPE_STOP("tape_stop"),
    CINEMATIC_BRAAM("cinematic_braam"),
    CAMERA_FLASH("camera_flash"),
    SPARKLE_MAGIC("sparkle_magic"),
    VINYL_CRACKLE("vinyl_crackle"),
    GLASS_SHATTER("glass_shatter"),
    WATER_SPLASH("water_splash"),
    FIRE_CRACKLE("fire_crackle"),
    CLOCK_TICK("clock_tick"),
    SWOOSH_DEEP("swoosh_deep"),
    CUSTOM_FILE("custom");

    companion object {
        fun fromKey(key: String?): SfxWaveStyle = entries.firstOrNull { it.key == key } ?: WHOOSH
    }
}

enum class VoiceFilterPreset(val key: String, val arabicLabel: String, val englishLabel: String) {
    NONE("none", "طبيعي", "Original"),
    STUDIO("studio", "استوديو", "Studio"),
    PODCAST("podcast", "بودكاست", "Podcast"),
    RADIO("radio", "راديو", "Radio"),
    DEEP("deep", "عميق", "Deep"),
    HIGH("high", "حاد", "High"),
    ECHO_HALL("voice_fx", "صدى قاعة", "Hall Echo"),
    REVERB("reverb", "ارتداد واسع", "Reverb"),
    ROBOT("robot", "روبوت", "Robot"),
    MEGAPHONE("megaphone", "مكبر صوت", "Megaphone"),
    WARM_BASS("warm_bass", "باس دافئ", "Warm Bass"),
    CLARITY_PRO("clarity_pro", "وضوح فائق", "Clarity Pro");

    fun label(en: Boolean): String = if (en) englishLabel else arabicLabel

    companion object {
        fun fromKey(key: String?): VoiceFilterPreset = entries.firstOrNull { it.key == key } ?: NONE
    }
}

data class AudioTrackClip(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val sourcePathOrUri: String = "",
    val sfxWaveStyle: SfxWaveStyle = SfxWaveStyle.WHOOSH,
    val startMs: Long = 0L,
    val durationMs: Long = 1500L,
    val volume: Float = 0.85f,
    val muted: Boolean = false,
    val fadeInMs: Long = 150L,
    val fadeOutMs: Long = 200L,
    val pitchFactor: Float = 1.0f,
    val echoEnabled: Boolean = false,
    val audioFilter: String = "none",
    val noiseReduction: Boolean = false,
    val voiceEnhance: Boolean = false,
    val reversed: Boolean = false
)

enum class EffectCategory(
    val key: String,
    val arabicTitle: String,
    val orderNumber: Int,
    val englishTitle: String = arabicTitle
) {
    VISUAL_FX("visual_fx", "أساسي وبصري", 1, "Basic & Visual"),
    TRANSITION("transition", "الانتقالات", 2, "Transitions"),
    FILTER_LUT("filter_lut", "الفلاتر والألوان", 3, "Filters & LUT"),
    LIGHT_LEAK("light_leak", "الإضاءة والتسربات", 4, "Light Effect"),
    CINEMATIC("cinematic", "ريترو وظلال وسينما", 5, "Retro & Shadow"),
    MOTION_SHAKE("motion_shake", "الحركة والاهتزاز", 6, "Motion & Shake"),
    TEXT_ANIM("text_anim", "مؤثرات النصوص", 7, "Text Effects"),
    ARABIC_LETTERS("arabic_letters", "الخط العربي والزخرفة", 8, "Arabic Script"),
    THREE_D("three_d", "ثلاثي الأبعاد 3D", 9, "3D & Depth"),
    FIRE_SMOKE_LIGHTNING("fire_smoke_lightning", "الطبيعة والطقس والنار", 10, "Nature & Elements"),
    PARTICLES("particles", "الحفلات والشرر", 11, "Party & Spark"),
    GLITCH_DIGITAL("glitch_digital", "الجليتش والتلفاز", 12, "Glitch & TV"),
    CAMERA_ZOOM("camera_zoom", "العدسة والكاميرا", 13, "Lens & Camera"),
    FRAME_OVERLAY("frame_overlay", "الافتتاح والإطارات", 14, "Opening & Frames"),
    AUDIO_SFX("audio_sfx", "المؤثرات الصوتية SFX", 15, "Sound Effects"),
    AUDIO_VOICE_FX("audio_voice_fx", "فلاتر الصوت والصدى", 16, "Voice Effects"),
    PHOTO_FX("photo_fx", "الجسم والوجه", 17, "Body & Face"),
    VIDEO_FX("video_fx", "التشويه وتقسيم الشاشة", 18, "Distortion & Split"),
    ANIME_GAMING("anime_gaming", "الكوميك والأنمي", 19, "Comic & Gaming"),
    ADS_PROMO("ads_promo", "النادي الليلي والريلز", 20, "Nightclub & Reels");

    val numberedTitle: String get() = "$orderNumber. $arabicTitle"
    fun title(en: Boolean): String = if (en) "$orderNumber. $englishTitle" else numberedTitle

    companion object {
        fun fromKey(key: String?): EffectCategory = entries.firstOrNull { it.key == key } ?: VISUAL_FX
    }
}

enum class EffectDirectionMode(val key: String) {
    NONE("none"),
    FOUR_WAY("four_way"),
    IN_OUT("in_out"),
    ROTATION_CW_CCW("cw_ccw"),
    HORIZONTAL_VERTICAL("h_v"),
    MIRROR_MODES("mirror"),
    ANGLE_360("angle_360"),
    SPLIT_MERGE("split_merge"),
    REVERSE_ONLY("reverse_only");

    val showsControls: Boolean get() = this != NONE
}

data class EffectTweakParams(
    val intensity: Float = 0.75f,   // 0..1
    val speed: Float = 1.0f,        // 0.25..2.5
    val tintColorHex: Long = 0xFF10B981,
    val directionDeg: Float = 0f,   // 0..360
    val durationMs: Long = 2500L,
    val reversed: Boolean = false
)

data class EffectPreset(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val category: EffectCategory,
    val rendererKey: String,
    val defaultTweaks: EffectTweakParams = EffectTweakParams(),
    val sfxWaveStyle: SfxWaveStyle? = null,
    val isCustom: Boolean = false,
    val customAssetPath: String = "",
    val catalogIndex: Int = 0,
    val isOfficialImported: Boolean = false,
    val sourcePackId: String = "",
    val licenseLabel: String = "Sham AI Native (Original)",
    val oppositePresetId: String = "",
    val englishTitle: String = "",
    val subtitleEn: String = "",
    val directionMode: EffectDirectionMode = EffectDirectionMode.NONE,
    val pairedSfxStyle: SfxWaveStyle? = null,
    val pairedSfxPitch: Float = 1.0f
) {
    val formattedCode: String
        get() = if (catalogIndex > 0) "#${catalogIndex.toString().padStart(3, '0')}" else ""

    fun displayTitle(en: Boolean): String = if (en && englishTitle.isNotBlank()) englishTitle else titleAr
    fun displaySubtitle(en: Boolean): String = if (en && subtitleEn.isNotBlank()) subtitleEn else subtitleAr
}

data class OfficialEffectPack(
    val id: String,
    val title: String,
    val sourceLabel: String = "User-Provided Official Pack",
    val licenseNote: String = "Licensed / Authorized by user",
    val sha256Short: String = "",
    val itemCount: Int = 0,
    val importedAt: Long = System.currentTimeMillis(),
    val directoryPath: String = ""
)

data class SuggestedEffectItem(
    val preset: EffectPreset,
    val reasonAr: String,
    val reasonEn: String
)

data class AppliedEffectLayer(
    val id: String = UUID.randomUUID().toString(),
    val presetId: String,
    val titleAr: String,
    val category: EffectCategory,
    val rendererKey: String,
    val startMs: Long,
    val endMs: Long,
    val tweaks: EffectTweakParams = EffectTweakParams(),
    val isVisible: Boolean = true,
    val opacity: Float = 1f,
    val customAssetPath: String = ""
)

data class EffectChainTemplate(
    val id: String = UUID.randomUUID().toString(),
    val titleAr: String,
    val layers: List<AppliedEffectLayer>,
    val createdAt: Long = System.currentTimeMillis()
)

data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "مشروع فيديو جديد",
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    val clips: List<VideoTrackClip> = emptyList(),
    val overlayClips: List<VideoTrackClip> = emptyList(),
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val stickerOverlays: List<StickerOverlayItem> = emptyList(),
    val audioClips: List<AudioTrackClip> = emptyList(),
    val appliedEffects: List<AppliedEffectLayer> = emptyList(),
    val aiMontageNotes: String = "",
    val canvasBackground: CanvasBackgroundSettings = CanvasBackgroundSettings(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun mainTrackDurationMs(): Long = clips.sumOf { it.effectiveDurationMs }

    fun totalDurationMs(): Long {
        val mainDur = mainTrackDurationMs()
        val overlayMax = overlayClips.maxOfOrNull { it.timelineStartMs + it.effectiveDurationMs } ?: 0L
        val textMax = textOverlays.maxOfOrNull { it.endMs } ?: 0L
        val stickerMax = stickerOverlays.maxOfOrNull { it.endMs } ?: 0L
        val fxMax = appliedEffects.maxOfOrNull { it.endMs } ?: 0L
        val audioMax = audioClips.maxOfOrNull { it.startMs + it.durationMs } ?: 0L
        return maxOf(mainDur, overlayMax, textMax, stickerMax, fxMax, audioMax).coerceAtLeast(1000L)
    }

    fun clipTimeRanges(): List<Pair<VideoTrackClip, LongRange>> {
        var cursor = 0L
        return clips.map { clip ->
            val dur = clip.effectiveDurationMs
            val range = cursor until (cursor + dur)
            cursor += dur
            clip to range
        }
    }
}

sealed interface VideoExportState {
    data object Idle : VideoExportState
    data class Exporting(val progress: Float, val statusLabel: String) : VideoExportState
    data class Completed(
        val filePath: String,
        val galleryUriString: String?,
        val durationMs: Long,
        val includedAudio: Boolean = false,
        val fileSizeBytes: Long = 0L,
        val includedWatermark: Boolean = false,
        val statusNote: String = ""
    ) : VideoExportState
    data class Failed(val errorMessage: String) : VideoExportState
}

sealed interface StudioAiTaskState {
    data object Idle : StudioAiTaskState
    data class Loading(val label: String) : StudioAiTaskState
    data class Success(val message: String) : StudioAiTaskState
    data class Error(val message: String) : StudioAiTaskState
}
