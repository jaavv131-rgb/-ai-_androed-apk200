package com.example.video

import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class EffectFrameTransform(
    val tx: Float = 0f,
    val ty: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotZ: Float = 0f,
    val rotX: Float = 0f,
    val rotY: Float = 0f
) {
    val isIdentity: Boolean
        get() = abs(tx) < 0.01f && abs(ty) < 0.01f &&
            abs(scaleX - 1f) < 0.001f && abs(scaleY - 1f) < 0.001f &&
            abs(rotZ) < 0.01f && abs(rotX) < 0.01f && abs(rotY) < 0.01f

    fun combine(other: EffectFrameTransform): EffectFrameTransform = EffectFrameTransform(
        tx = tx + other.tx,
        ty = ty + other.ty,
        scaleX = (scaleX * other.scaleX).coerceIn(0.25f, 3.5f),
        scaleY = (scaleY * other.scaleY).coerceIn(0.25f, 3.5f),
        rotZ = rotZ + other.rotZ,
        rotX = rotX + other.rotX,
        rotY = rotY + other.rotY
    )
}

/**
 * Shared real-pixel and 2D/3D frame-transform engine used by BOTH [VideoTimelineRenderer]
 * (live preview + MP4 export) and [com.example.ui.components.studio.EffectAnimatedThumbnail]
 * so preview tiles match the actual rendered output.
 */
object VideoEffectTransformEngine {

    private fun normalizeKey(key: String): String = when (key) {
        "fx_mirror_h" -> "vfx_mirror"
        "glitch_rgb" -> "vfx_rgb_split"
        "3d_tilt_card" -> "fx_tilt_3d"
        else -> key
    }

    private val pixelRendererKeys = setOf(
        "vfx_mirror", "vfx_mirror_quad", "vfx_rgb_split", "vfx_glitch",
        "fx_pixel_mosaic", "vfx_sketch", "vfx_blur_motion", "comp_light_blur",
        "vfx_face_glow", "vfx_face_smooth", "vfx_face_rosy", "vfx_body_aura",
        "vfx_ai_enhance", "vfx_ai_neon_edge", "vfx_ai_cartoon",
        "vfx_shadow_reflect", "vfx_water_reflection", "vfx_thermal", "vfx_duotone",
        "dir_brighten", "dir_darken", "fx_ice_crystal", "fx_vintage_sepia_scratch",
        "vfx_dream", "lut_teal_orange", "lut_damascus_gold", "lut_noir_bw",
        "lut_cyber_emerald", "lut_vivid", "lut_vintage_warm", "lut_cool_cinema",
        "lut_pastel", "lut_custom_tint",
        // Extended real-pixel & distortion/split/lens effects
        "vfx_radial_blur", "vfx_tilt_shift", "vfx_sharpen_hd", "vfx_negative", "vfx_solarize",
        "vfx_fisheye", "vfx_pinch", "vfx_chromatic_lens", "vfx_swirl", "vfx_wave_warp",
        "vfx_clone_trail", "fx_astral_drift", "vfx_split_2h", "vfx_split_3v", "vfx_split_4", "vfx_split_9",
        "vfx_oil_paint", "vfx_emboss", "vfx_halftone_pixel", "vfx_tv_static", "vfx_vhs_tracking",
        "fx_body_electric_outline", "fx_body_fire_outline",
        "fx_halo_blur", "fx_opening_zoom_blur",
        // Extended curated film LUT grades
        "lut_1998_film", "lut_tokyo_night", "lut_golden_hour", "lut_matte_fade",
        "lut_forest_mood", "lut_rose_dream", "lut_bleach_bypass", "lut_desert_sand",
        "lut_infrared_false", "lut_sepia_classic", "lut_cross_process", "lut_midnight_blue",
        "lut_autumn_amber", "lut_black_gold"
    )

    fun isPixelEffect(rendererKey: String): Boolean = normalizeKey(rendererKey) in pixelRendererKeys

    /**
     * Resolves (effectiveProgress, effectiveTimeSec, effectiveDirectionDeg) honoring [tweaks.reversed].
     */
    fun effectiveTiming(tweaks: EffectTweakParams, localMs: Long, durationMs: Long): Triple<Float, Float, Float> {
        val safeDur = durationMs.coerceAtLeast(1L)
        val rawP = (localMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
        val effP = if (tweaks.reversed) 1f - rawP else rawP
        val speed = tweaks.speed.coerceIn(0.2f, 3.0f)
        val effTimeSec = if (tweaks.reversed) {
            ((safeDur - localMs.coerceIn(0L, safeDur)) / 1000f) * speed
        } else {
            (localMs.coerceAtLeast(0L) / 1000f) * speed
        }
        val effDir = if (tweaks.reversed) (tweaks.directionDeg + 180f) % 360f else tweaks.directionDeg
        return Triple(effP, effTimeSec, effDir)
    }

    fun computeTransform(
        rendererKey: String,
        tweaks: EffectTweakParams,
        opacity: Float,
        localMs: Long,
        durationMs: Long,
        width: Int,
        height: Int
    ): EffectFrameTransform {
        val key = normalizeKey(rendererKey)
        val strength = (tweaks.intensity * opacity).coerceIn(0.05f, 1f)
        val (p, t, dirDeg) = effectiveTiming(tweaks, localMs, durationMs)
        val rad = dirDeg * PI.toFloat() / 180f
        val dir = if (tweaks.reversed) -1f else 1f
        val w = width.toFloat()
        val h = height.toFloat()
        return when (key) {
            "fx_shake_cam" -> {
                val ampX = w * 0.042f * strength
                val ampY = h * 0.036f * strength
                val dx = (sin(t * 31f) * 0.65f + cos(t * 47f) * 0.35f) * ampX
                val dy = (cos(t * 27f) * 0.65f + sin(t * 53f) * 0.35f) * ampY
                val rz = sin(t * 23f) * 2.8f * strength
                EffectFrameTransform(tx = dx, ty = dy, scaleX = 1f + 0.09f * strength, scaleY = 1f + 0.09f * strength, rotZ = rz)
            }
            "fx_zoom_pulse" -> {
                val pulse = ((sin(t * 6.5f) + 1f) * 0.5f)
                val sc = 1f + pulse * 0.28f * strength
                EffectFrameTransform(scaleX = sc, scaleY = sc)
            }
            "fx_tilt_3d" -> {
                val rx = sin(t * 2.4f) * 22f * strength
                val ry = cos(t * 2.0f) * 26f * strength
                val rz = sin(t * 1.6f) * 4.5f * strength
                EffectFrameTransform(scaleX = 1.08f, scaleY = 1.08f, rotZ = rz, rotX = rx, rotY = ry)
            }
            "fx_3d_cube_spin" -> {
                val ry = (p * 360f) % 360f
                val sc = 0.88f + 0.12f * abs(cos(p * PI.toFloat()))
                EffectFrameTransform(scaleX = sc, scaleY = sc, rotY = ry * strength)
            }
            "fx_3d_float" -> {
                val dy = sin(t * 2.8f) * h * 0.04f * strength
                val rx = sin(t * 2.1f) * 12f * strength
                val ry = cos(t * 1.7f) * 15f * strength
                EffectFrameTransform(ty = dy, scaleX = 1.06f, scaleY = 1.06f, rotX = rx, rotY = ry)
            }
            "fx_3d_swing" -> {
                val rz = sin(t * 3.4f) * 11f * strength
                val ry = sin(t * 3.4f) * 18f * strength
                EffectFrameTransform(scaleX = 1.12f, scaleY = 1.12f, rotZ = rz, rotY = ry)
            }
            "fx_3d_zoom_pro" -> {
                val arc = sin(p * PI.toFloat())
                val sc = 1.06f + arc * 0.28f * strength
                EffectFrameTransform(scaleX = sc, scaleY = sc, rotX = arc * 18f * strength, rotY = (p - 0.5f) * 38f * strength * dir)
            }
            "fx_3d_orbit" -> {
                val a = t * 2.1f * dir
                EffectFrameTransform(
                    tx = sin(a) * w * 0.04f * strength,
                    scaleX = 1.12f,
                    scaleY = 1.12f,
                    rotX = cos(a) * 16f * strength,
                    rotY = sin(a) * 28f * strength
                )
            }
            "fx_3d_pendulum_x" -> {
                EffectFrameTransform(scaleX = 1.12f, scaleY = 1.12f, rotX = sin(t * 3.0f) * 28f * strength)
            }
            "fx_3d_card_flip" -> {
                val sc = 0.90f + 0.14f * abs(cos(p * PI.toFloat()))
                EffectFrameTransform(
                    scaleX = sc,
                    scaleY = sc,
                    rotX = sin(p * 2f * PI.toFloat()) * 14f * strength,
                    rotY = p * 360f * dir
                )
            }
            "dir_slide_right", "slide_right" -> {
                val ease = 1f - (1f - p) * (1f - p)
                EffectFrameTransform(tx = (ease - 0.5f) * w * 0.36f * strength, scaleX = 1.08f, scaleY = 1.08f)
            }
            "dir_slide_left", "slide_left" -> {
                val ease = 1f - (1f - p) * (1f - p)
                EffectFrameTransform(tx = -(ease - 0.5f) * w * 0.36f * strength, scaleX = 1.08f, scaleY = 1.08f)
            }
            "dir_slide_up", "slide_up" -> {
                val ease = 1f - (1f - p) * (1f - p)
                EffectFrameTransform(ty = -(ease - 0.5f) * h * 0.36f * strength, scaleX = 1.08f, scaleY = 1.08f)
            }
            "dir_slide_down", "slide_down" -> {
                val ease = 1f - (1f - p) * (1f - p)
                EffectFrameTransform(ty = (ease - 0.5f) * h * 0.36f * strength, scaleX = 1.08f, scaleY = 1.08f)
            }
            "dir_zoom_in", "dir_forward", "zoom_in" -> {
                val sc = 1f + p * 0.45f * strength
                val tx = cos(rad) * p * w * 0.04f * strength
                val ty = sin(rad) * p * h * 0.04f * strength
                EffectFrameTransform(tx = tx, ty = ty, scaleX = sc, scaleY = sc)
            }
            "dir_zoom_out", "dir_back", "zoom_out" -> {
                val sc = 1f + (1f - p) * 0.45f * strength
                EffectFrameTransform(scaleX = sc, scaleY = sc)
            }
            "comp_zoom_shake" -> {
                val sc = 1f + p * 0.32f * strength + 0.06f * strength
                val dx = sin(t * 36f) * w * 0.034f * strength
                val dy = cos(t * 31f) * h * 0.028f * strength
                val rz = sin(t * 25f) * 3.2f * strength
                EffectFrameTransform(tx = dx, ty = dy, scaleX = sc, scaleY = sc, rotZ = rz)
            }
            "fx_whip_pan" -> {
                val wave = sin(p * PI.toFloat())
                val dx = cos(rad) * wave * w * 0.28f * strength
                val dy = sin(rad) * wave * h * 0.28f * strength
                EffectFrameTransform(tx = dx, ty = dy, scaleX = 1.18f, scaleY = 1.18f)
            }
            "fx_speed_rush" -> {
                val rush = p * p
                EffectFrameTransform(
                    scaleX = 1f + rush * 0.58f * strength,
                    scaleY = 1f + rush * 0.58f * strength,
                    rotZ = sin(p * PI.toFloat()) * 1.8f * strength
                )
            }
            "fx_slow_drift" -> {
                val drift = sin(t * 1.1f) * w * 0.045f * strength
                EffectFrameTransform(tx = drift, scaleX = 1.06f + 0.04f * p * strength, scaleY = 1.06f + 0.04f * p * strength)
            }
            "fx_bounce_beat" -> {
                val beat = abs(sin(t * 5.2f))
                val dy = -beat * h * 0.06f * strength
                val sc = 1f + (1f - beat) * 0.08f * strength
                EffectFrameTransform(ty = dy, scaleX = sc, scaleY = sc)
            }
            "fx_halo_blur" -> {
                val ease = 1f - (1f - p) * (1f - p)
                val sc = 1f + ease * 0.14f * strength
                EffectFrameTransform(scaleX = sc, scaleY = sc)
            }
            "fx_diamond_zoom" -> {
                val arc = sin(p * PI.toFloat())
                val sc = 1f + arc * 0.34f * strength
                EffectFrameTransform(scaleX = sc, scaleY = sc, rotZ = arc * 8f * strength)
            }
            "fx_play_pendulum" -> {
                val swing = sin(t * 2.6f)
                EffectFrameTransform(
                    tx = swing * w * 0.055f * strength,
                    scaleX = 1.18f,
                    scaleY = 1.18f,
                    rotZ = swing * 14f * strength
                )
            }
            "fx_rebound_swing" -> {
                val cyc = (t * 1.4f) % 1f
                val damp = sin(cyc * PI.toFloat() * 3f) * (1f - cyc * 0.6f)
                val sc = 1.16f + abs(damp) * 0.06f
                EffectFrameTransform(scaleX = sc, scaleY = sc, rotZ = damp * 18f * strength)
            }
            "fx_rock_vertical" -> {
                EffectFrameTransform(ty = sin(t * 4.2f) * h * 0.07f * strength, scaleX = 1.14f, scaleY = 1.14f)
            }
            "fx_rock_horizontal" -> {
                EffectFrameTransform(tx = sin(t * 4.2f) * w * 0.07f * strength, scaleX = 1.14f, scaleY = 1.14f)
            }
            "fx_heartbeat_zoom" -> {
                val cyc = (t * 1.6f) % 1f
                val beat = when {
                    cyc < 0.18f -> sin(cyc / 0.18f * PI.toFloat())
                    cyc in 0.24f..0.42f -> sin((cyc - 0.24f) / 0.18f * PI.toFloat()) * 0.65f
                    else -> 0f
                }
                val sc = 1.02f + beat * 0.32f * strength
                EffectFrameTransform(scaleX = sc, scaleY = sc)
            }
            "fx_mini_zoom" -> {
                val beat = abs(sin(t * 5.8f))
                val sc = 1f + beat * 0.16f * strength
                EffectFrameTransform(ty = -beat * h * 0.015f * strength, scaleX = sc, scaleY = sc)
            }
            "fx_turbulence" -> {
                val dx = (sin(t * 7.3f) + cos(t * 13.1f) * 0.5f) * w * 0.03f * strength
                val dy = (cos(t * 8.7f) + sin(t * 11.9f) * 0.5f) * h * 0.03f * strength
                EffectFrameTransform(tx = dx, ty = dy, scaleX = 1.14f, scaleY = 1.14f, rotZ = sin(t * 9.5f) * 4.5f * strength)
            }
            "fx_spin_continuous" -> {
                val rawT = (localMs.coerceAtLeast(0L) / 1000f) * tweaks.speed.coerceIn(0.2f, 3.0f)
                val rz = ((rawT * 140f * dir) % 360f) * strength
                EffectFrameTransform(scaleX = 1.18f, scaleY = 1.18f, rotZ = rz)
            }
            "fx_dutch_angle" -> {
                val rz = (14f + sin(t * 1.4f) * 6f) * strength * dir
                EffectFrameTransform(scaleX = 1.24f, scaleY = 1.24f, rotZ = rz)
            }
            "fx_ken_burns" -> {
                val sc = 1f + 0.18f * p * strength
                EffectFrameTransform(
                    tx = cos(rad) * (p - 0.5f) * w * 0.10f * strength,
                    ty = sin(rad) * (p - 0.5f) * h * 0.10f * strength,
                    scaleX = sc,
                    scaleY = sc
                )
            }
            "fx_jitter_glitch" -> {
                val step = (t * 18f).toInt()
                val jx = (((step * 37) % 11) - 5) / 5f * w * 0.035f * strength
                val jy = (((step * 53) % 11) - 5) / 5f * h * 0.025f * strength
                EffectFrameTransform(tx = jx, ty = jy, scaleX = 1.08f, scaleY = 1.08f)
            }
            "fx_zoom_snap_in" -> {
                val inv = 1f - p
                val snap = 1f - inv * inv * inv * inv
                val sc = 1f + snap * 0.65f * strength
                EffectFrameTransform(scaleX = sc, scaleY = sc)
            }
            "fx_zoom_snap_out" -> {
                val inv = 1f - p
                val snap = 1f - inv * inv * inv * inv
                val sc = (1f + (1f - snap) * 0.65f * strength).coerceAtLeast(1f)
                EffectFrameTransform(scaleX = sc, scaleY = sc)
            }
            "fx_astral_drift" -> {
                EffectFrameTransform(
                    tx = sin(t * 1.9f) * w * 0.03f * strength,
                    ty = cos(t * 1.5f) * h * 0.025f * strength,
                    scaleX = 1.06f,
                    scaleY = 1.06f
                )
            }
            "fx_opening_zoom_blur" -> {
                val sc = 1f + (1f - p) * 0.45f * strength
                EffectFrameTransform(scaleX = sc, scaleY = sc)
            }
            "flip_3d" -> {
                EffectFrameTransform(rotY = p * 360f)
            }
            else -> EffectFrameTransform()
        }
    }

    fun applyTransformToCanvas(
        canvas: Canvas,
        transform: EffectFrameTransform,
        width: Int,
        height: Int,
        camera: Camera = Camera(),
        matrix: Matrix = Matrix()
    ) {
        if (transform.isIdentity) return
        val cx = width * 0.5f
        val cy = height * 0.5f
        if (abs(transform.rotX) > 0.05f || abs(transform.rotY) > 0.05f) {
            matrix.reset()
            camera.save()
            camera.setLocation(0f, 0f, -12f)
            if (abs(transform.rotX) > 0.05f) camera.rotateX(transform.rotX)
            if (abs(transform.rotY) > 0.05f) camera.rotateY(transform.rotY)
            if (abs(transform.rotZ) > 0.05f) camera.rotateZ(-transform.rotZ)
            camera.getMatrix(matrix)
            camera.restore()
            matrix.preTranslate(-cx, -cy)
            matrix.postScale(transform.scaleX, transform.scaleY)
            matrix.postTranslate(cx + transform.tx, cy + transform.ty)
            canvas.concat(matrix)
        } else {
            canvas.translate(cx + transform.tx, cy + transform.ty)
            if (abs(transform.rotZ) > 0.01f) canvas.rotate(transform.rotZ)
            canvas.scale(transform.scaleX, transform.scaleY)
            canvas.translate(-cx, -cy)
        }
    }

    fun applyPixelEffect(
        src: Bitmap,
        rendererKey: String,
        tweaks: EffectTweakParams,
        opacity: Float,
        localMs: Long,
        durationMs: Long
    ): Bitmap {
        val key = normalizeKey(rendererKey)
        val k = (tweaks.intensity * opacity).coerceIn(0.05f, 1f)
        val (p, t, dirDeg) = effectiveTiming(tweaks, localMs, durationMs)
        val tint = tweaks.tintColorHex.toInt()
        val rad = dirDeg * PI.toFloat() / 180f
        return when (key) {
            "vfx_mirror" -> {
                val normDeg = ((tweaks.directionDeg % 360f) + 360f) % 360f
                val mode = when {
                    normDeg in 135f..225f -> 2
                    abs(sin(normDeg * PI.toFloat() / 180f)) > 0.707f -> 1
                    else -> 0
                }
                VideoPixelProcessor.applyMirror(src, mode)
            }
            "vfx_mirror_quad" -> VideoPixelProcessor.applyMirror(src, 2)
            "vfx_rgb_split", "vfx_glitch" -> {
                val maxShift = (src.width * 0.036f * k).roundToInt().coerceAtLeast(2)
                val pulse = if (key == "vfx_glitch") {
                    if (((t * 10f).toInt() % 3) == 0) 1f else 0.45f
                } else {
                    0.55f + 0.45f * abs(sin(t * 7f))
                }
                val sx = (cos(rad) * maxShift * pulse).roundToInt().let { if (it == 0) (maxShift * pulse).roundToInt().coerceAtLeast(1) else it }
                val sy = (sin(rad) * maxShift * pulse * 0.5f).roundToInt()
                VideoPixelProcessor.applyRgbSplit(src, sx, sy, k)
            }
            "fx_pixel_mosaic" -> {
                val block = (3 + (minOf(src.width, src.height) * 0.065f * k).roundToInt()).coerceIn(3, 36)
                VideoPixelProcessor.applyPixelMosaic(src, block)
            }
            "vfx_sketch" -> VideoPixelProcessor.applyNeonEdges(src, tint, k, invertToSketch = true)
            "vfx_ai_neon_edge" -> VideoPixelProcessor.applyNeonEdges(src, tint, k, backgroundDim = 0.24f, invertToSketch = false)
            "fx_body_electric_outline" -> VideoPixelProcessor.applyNeonEdges(src, 0xFF38E0FF.toInt(), k, backgroundDim = 0.42f, invertToSketch = false)
            "fx_body_fire_outline" -> VideoPixelProcessor.applyNeonEdges(src, 0xFFFF6D00.toInt(), k, backgroundDim = 0.42f, invertToSketch = false)
            "vfx_ai_cartoon" -> VideoPixelProcessor.applyCartoonQuantize(src, levels = (7 - (k * 3).roundToInt()).coerceIn(3, 6), intensity = k)
            "vfx_blur_motion", "comp_light_blur" -> {
                val len = (src.width * 0.035f * k).coerceAtLeast(2f)
                VideoPixelProcessor.applyMotionBlur(src, cos(rad) * len, sin(rad) * len, taps = 5)
            }
            "vfx_dream" -> {
                val r = (2 + (k * 6).roundToInt()).coerceIn(2, 8)
                VideoPixelProcessor.applySoftBlur(src, r)
            }
            "fx_halo_blur" -> {
                val r = (3 + (k * 7 * (1f - p * 0.55f)).roundToInt()).coerceIn(2, 10)
                VideoPixelProcessor.applySoftBlur(src, r)
            }
            "fx_opening_zoom_blur" -> {
                VideoPixelEffectsExtended.applyRadialZoomBlur(src, (k * (1f - p * 0.65f)).coerceAtLeast(0.18f))
            }
            "vfx_radial_blur" -> VideoPixelEffectsExtended.applyRadialZoomBlur(src, k)
            "vfx_tilt_shift" -> VideoPixelEffectsExtended.applyTiltShiftBlur(src, k, vertical = abs(sin(rad)) > 0.707f)
            "vfx_sharpen_hd" -> VideoPixelEffectsExtended.applySharpenOrEmboss(src, k, emboss = false)
            "vfx_emboss" -> VideoPixelEffectsExtended.applySharpenOrEmboss(src, k, emboss = true)
            "vfx_negative" -> VideoPixelEffectsExtended.applyNegativeOrSolarize(src, k, solarize = false)
            "vfx_solarize" -> VideoPixelEffectsExtended.applyNegativeOrSolarize(src, k, solarize = true)
            "vfx_fisheye" -> VideoPixelEffectsExtended.applyFisheyeOrBulge(src, k, pinch = false)
            "vfx_pinch" -> VideoPixelEffectsExtended.applyFisheyeOrBulge(src, k, pinch = true)
            "vfx_chromatic_lens" -> VideoPixelEffectsExtended.applyChromaticLens(src, k, t)
            "vfx_swirl" -> VideoPixelEffectsExtended.applySwirlWarp(src, k, angleRad = if (tweaks.reversed) -3.4f else 3.4f)
            "vfx_wave_warp" -> VideoPixelEffectsExtended.applyWaveWarp(src, k, t, vertical = abs(sin(rad)) > 0.707f)
            "vfx_clone_trail", "fx_astral_drift" -> VideoPixelEffectsExtended.applyCloneTrail(src, k, t, rad, tint)
            "vfx_split_2h" -> VideoPixelEffectsExtended.applySplitGrid(src, cols = 2, rows = 1)
            "vfx_split_3v" -> VideoPixelEffectsExtended.applySplitGrid(src, cols = 1, rows = 3)
            "vfx_split_4" -> VideoPixelEffectsExtended.applySplitGrid(src, cols = 2, rows = 2)
            "vfx_split_9" -> VideoPixelEffectsExtended.applySplitGrid(src, cols = 3, rows = 3)
            "vfx_oil_paint" -> VideoPixelEffectsExtended.applyOilPaint(src, k)
            "vfx_halftone_pixel" -> VideoPixelEffectsExtended.applyHalftonePixel(src, k, tint)
            "vfx_tv_static" -> VideoPixelEffectsExtended.applyTvStaticNoise(src, k, seed = (t * 24f).toInt() * 997 + 17)
            "vfx_vhs_tracking" -> VideoPixelEffectsExtended.applyVhsTracking(src, k, t)
            "vfx_face_smooth" -> VideoPixelProcessor.applyBeautyRetouch(src, BeautySettings(smoothness = k, brighten = 0.14f * k, warmGlow = 0.12f * k, rosy = 0.05f * k))
            "vfx_face_glow" -> VideoPixelProcessor.applyBeautyRetouch(src, BeautySettings(smoothness = 0.45f * k, brighten = 0.42f * k, warmGlow = 0.58f * k, rosy = 0.14f * k))
            "vfx_face_rosy" -> VideoPixelProcessor.applyBeautyRetouch(src, BeautySettings(smoothness = 0.35f * k, brighten = 0.18f * k, warmGlow = 0.20f * k, rosy = 0.65f * k))
            "vfx_body_aura" -> VideoPixelProcessor.applyBodyAura(src, tint, k)
            "vfx_shadow_reflect" -> VideoPixelProcessor.applyWaterReflection(src, k, timeSec = t, ripple = false)
            "vfx_water_reflection" -> VideoPixelProcessor.applyWaterReflection(src, k, timeSec = t, ripple = true)
            "vfx_thermal" -> VideoPixelProcessor.applyDuotoneOrThermal(src, Color.BLACK, Color.WHITE, k, thermal = true)
            "vfx_duotone" -> {
                val dark = Color.rgb((Color.red(tint) * 0.14f).roundToInt(), (Color.green(tint) * 0.14f).roundToInt(), (Color.blue(tint) * 0.22f).roundToInt())
                VideoPixelProcessor.applyDuotoneOrThermal(src, dark, tint, k, thermal = false)
            }
            else -> VideoPixelEffectsExtended.applyExtendedLut(src, key, k)
                ?: VideoPixelProcessor.applyColorGradeFilter(src, key, k, tint, progress = p)
        }
    }
}
