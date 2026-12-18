package com.example.video

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural Canvas renderers for the extended 20-category Sham Effects engine.
 * Every renderer reacts deterministically to [intensity], [timeSec], [tintR]/[tintG]/[tintB],
 * [directionDeg], and [seed] (derived from presetId) so no two presets render identically.
 */
object VideoProceduralEffects {

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        rendererKey: String,
        intensity: Float,
        timeSec: Float,
        progress: Float,
        tintR: Int,
        tintG: Int,
        tintB: Int,
        directionDeg: Float,
        seed: Int
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val rng = Random(seed)
        val rad = directionDeg * PI.toFloat() / 180f

        when (rendererKey) {
            "vfx_rgb_split" -> {
                // Real pixel RGB channel separation is applied by VideoPixelProcessor.applyRgbSplit in VideoTimelineRenderer.
                // Draw only a subtle dynamic scan shimmer matching the shift angle.
                val y = ((timeSec * 1.1f) % 1f) * h
                val scan = Paint().apply {
                    color = Color.argb((intensity * 32).roundToInt(), 0, 240, 255)
                    strokeWidth = 1.5f
                }
                canvas.drawLine(0f, y, w, y, scan)
            }
            "vfx_grid" -> {
                val p = Paint().apply {
                    color = Color.argb((intensity * 95).roundToInt(), tintR, tintG, tintB)
                    strokeWidth = (w * 0.0025f).coerceAtLeast(1.2f)
                }
                val cols = 10
                val rows = 7
                val offset = ((timeSec * 24f) % (w / cols))
                for (i in 0..cols) {
                    val x = i * (w / cols) + offset * 0.35f
                    canvas.drawLine(x, 0f, x, h, p)
                }
                for (j in 0..rows) {
                    val y = j * (h / rows)
                    canvas.drawLine(0f, y, w, y, p)
                }
            }
            "vfx_halftone" -> {
                val spacing = (w / 18f).coerceAtLeast(10f)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((intensity * 78).roundToInt(), tintR, tintG, tintB)
                }
                var y = spacing * 0.5f
                var row = 0
                while (y < h) {
                    var x = if (row % 2 == 0) spacing * 0.5f else spacing
                    while (x < w) {
                        val pulse = 0.6f + 0.4f * sin(timeSec * 2.5f + x * 0.02f + y * 0.02f)
                        val r = spacing * 0.22f * intensity * pulse
                        canvas.drawCircle(x, y, r.coerceAtLeast(1.2f), p)
                        x += spacing
                    }
                    y += spacing * 0.9f
                    row++
                }
            }
            "fx_comic_dots" -> {
                val spacing = (w / 14f).coerceAtLeast(8f)
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                val cx = w * 0.5f; val cy = h * 0.5f
                val maxD = kotlin.math.hypot(cx, cy).coerceAtLeast(1f)
                var y = spacing * 0.5f
                while (y < h) {
                    var x = spacing * 0.5f
                    while (x < w) {
                        val edgeFactor = (kotlin.math.hypot(x - cx, y - cy) / maxD).coerceIn(0f, 1f)
                        if (edgeFactor > 0.35f) {
                            val r = spacing * 0.34f * ((edgeFactor - 0.35f) / 0.65f) * intensity
                            p.color = Color.argb((intensity * edgeFactor * 165).roundToInt(), tintR, tintG, tintB)
                            canvas.drawCircle(x, y, r.coerceAtLeast(1f), p)
                        }
                        x += spacing
                    }
                    y += spacing
                }
                val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = (w * 0.014f).coerceAtLeast(2f); color = Color.argb((intensity * 210).roundToInt(), 12, 12, 18)
                }
                canvas.drawRect(ink.strokeWidth, ink.strokeWidth, w - ink.strokeWidth, h - ink.strokeWidth, ink)
            }
            "vfx_scan_laser" -> {
                val y = ((timeSec * 0.45f) % 1f) * h
                val glow = Paint().apply {
                    shader = LinearGradient(
                        0f, y - h * 0.08f, 0f, y + h * 0.08f,
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 210).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, y - h * 0.08f, w, y + h * 0.08f, glow)
            }
            "vfx_mirror", "vfx_mirror_quad" -> {
                val seam = Paint().apply {
                    color = Color.argb((intensity * 48).roundToInt(), 255, 255, 255)
                    strokeWidth = 1.2f
                }
                val normDeg = ((directionDeg % 360f) + 360f) % 360f
                val isQuad = rendererKey == "vfx_mirror_quad" || normDeg in 135f..225f
                val isHoriz = abs(sin(rad)) > 0.707f
                if (isQuad || !isHoriz) canvas.drawLine(w * 0.5f, 0f, w * 0.5f, h, seam)
                if (isQuad || isHoriz) canvas.drawLine(0f, h * 0.5f, w, h * 0.5f, seam)
            }
            "vfx_sketch" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((intensity * 65).roundToInt(), tintR, tintG, tintB)
                    strokeWidth = 1.5f
                }
                for (i in 0 until 26) {
                    val x1 = rng.nextFloat() * w
                    val y1 = rng.nextFloat() * h
                    val len = w * (0.08f + rng.nextFloat() * 0.14f)
                    canvas.drawLine(x1, y1, x1 + cos(rad) * len, y1 + sin(rad) * len, p)
                }
            }
            "fx_fire_embers" -> {
                val glow = Paint().apply {
                    shader = LinearGradient(
                        0f, h * 0.65f, 0f, h,
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 130).roundToInt(), tintR.coerceAtLeast(200), (tintG / 2).coerceAtLeast(60), 15)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, h * 0.65f, w, h, glow)
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 34) {
                    val bx = rng.nextFloat() * w
                    val by = rng.nextFloat() * h
                    val spd = 0.8f + rng.nextFloat() * 1.3f
                    val px = (bx + sin(timeSec * 3f + i) * w * 0.06f + w) % w
                    val py = ((by - timeSec * spd * h * 0.42f) % h + h) % h
                    val r = (w * (0.004f + rng.nextFloat() * 0.007f)).coerceAtLeast(2f)
                    p.color = Color.argb((intensity * 225).roundToInt(), 255, (140 + (i * 17) % 100), 30)
                    canvas.drawCircle(px, py, r, p)
                }
            }
            "fx_lightning_bolt" -> {
                val flash = if (((timeSec * 7f).toInt() + abs(seed)) % 4 == 0) 1f else 0.28f
                val boltRng = Random(seed + (timeSec * 10f).toInt())
                val path = Path()
                var cx = w * (0.25f + boltRng.nextFloat() * 0.5f)
                var cy = 0f
                path.moveTo(cx, cy)
                val segs = 9
                for (s in 1..segs) {
                    cx += (boltRng.nextFloat() - 0.5f) * w * 0.16f
                    cy = h * (s.toFloat() / segs)
                    path.lineTo(cx, cy)
                }
                val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.022f).coerceAtLeast(6f)
                    color = Color.argb((intensity * flash * 160).roundToInt(), tintR, tintG, tintB)
                }
                val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.007f).coerceAtLeast(2.5f)
                    color = Color.argb((intensity * flash * 245).roundToInt(), 245, 252, 255)
                }
                canvas.drawPath(path, outer)
                canvas.drawPath(path, core)
            }
            "fx_smoke_mist", "smoke_sweep" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 7) {
                    val cx = ((rng.nextFloat() + timeSec * (0.06f + i * 0.01f)) % 1.3f - 0.15f) * w
                    val cy = (0.2f + rng.nextFloat() * 0.65f) * h
                    val r = maxOf(w, h) * (0.28f + rng.nextFloat() * 0.18f)
                    p.shader = RadialGradient(
                        cx, cy, r,
                        intArrayOf(Color.argb((intensity * 78).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(cx, cy, r, p)
                }
            }
            "fx_rain_drops" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((intensity * 155).roundToInt(), tintR.coerceAtLeast(150), tintG.coerceAtLeast(190), 255)
                    strokeWidth = (w * 0.003f).coerceAtLeast(1.5f)
                }
                for (i in 0 until 45) {
                    val bx = rng.nextFloat() * w
                    val by = rng.nextFloat() * h
                    val py = (by + timeSec * h * 1.4f + i * 19f) % h
                    val px = (bx - py * 0.14f + w) % w
                    canvas.drawLine(px, py, px - 6f, py + h * 0.065f, p)
                }
            }
            "fx_confetti" -> {
                val colors = intArrayOf(0xFF10B981.toInt(), 0xFFF59E0B.toInt(), 0xFF3B82F6.toInt(), 0xFFEC4899.toInt(), 0xFFA855F7.toInt(), Color.rgb(tintR, tintG, tintB))
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 32) {
                    val bx = rng.nextFloat() * w
                    val by = rng.nextFloat() * h
                    val px = (bx + sin(timeSec * 3f + i) * w * 0.05f + w) % w
                    val py = (by + timeSec * h * (0.35f + (i % 4) * 0.1f)) % h
                    p.color = colors[i % colors.size]
                    p.alpha = (intensity * 230).roundToInt()
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(timeSec * 140f + i * 37f)
                    canvas.drawRect(-5f, -3f, 5f, 3f, p)
                    canvas.restore()
                }
            }
            "fx_starfield" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 48) {
                    val sx = rng.nextFloat() * w
                    val sy = rng.nextFloat() * h
                    val twinkle = 0.35f + 0.65f * ((sin(timeSec * 4.5f + i * 1.7f) + 1f) * 0.5f)
                    p.color = Color.argb((intensity * twinkle * 235).roundToInt(), tintR.coerceAtLeast(180), tintG.coerceAtLeast(180), tintB.coerceAtLeast(180))
                    val r = (w * (0.0025f + (i % 3) * 0.002f)).coerceAtLeast(1.4f)
                    canvas.drawCircle(sx, sy, r, p)
                }
            }
            "fx_shockwave" -> {
                val ringP = (timeSec * 0.85f) % 1f
                val maxR = maxOf(w, h) * 0.72f
                val r = maxR * ringP
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.032f * (1f - ringP * 0.6f)).coerceAtLeast(3f)
                    color = Color.argb(((1f - ringP) * intensity * 220).roundToInt(), tintR, tintG, tintB)
                }
                canvas.drawCircle(w / 2f, h / 2f, r.coerceAtLeast(4f), p)
            }
            "fx_lens_flare" -> {
                val fx = w * (0.2f + 0.6f * ((sin(timeSec * 0.7f + rad) + 1f) * 0.5f))
                val fy = h * 0.32f
                val streak = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, fy, w, fy,
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 195).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        floatArrayOf(0f, fx / w, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, fy - h * 0.018f, w, fy + h * 0.018f, streak)
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                    color = Color.argb((intensity * 140).roundToInt(), tintR, tintG, tintB)
                }
                canvas.drawCircle(w - fx, h - fy, w * 0.06f, ring)
                canvas.drawCircle(w * 0.5f + (w * 0.5f - fx) * 0.45f, h * 0.5f + (h * 0.5f - fy) * 0.45f, w * 0.03f, ring)
            }
            "fx_god_rays" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 5) {
                    val spread = (i - 2) * 0.22f + sin(timeSec * 0.5f + i) * 0.06f
                    val path = Path().apply {
                        moveTo(w * 0.5f, 0f)
                        lineTo(w * (0.5f + spread - 0.09f), h)
                        lineTo(w * (0.5f + spread + 0.09f), h)
                        close()
                    }
                    p.shader = LinearGradient(
                        w * 0.5f, 0f, w * (0.5f + spread), h,
                        intArrayOf(Color.argb((intensity * 95).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawPath(path, p)
                }
            }
            "fx_prism_beams" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                val colors = intArrayOf(0xFF22D3EE.toInt(), 0xFFEC4899.toInt(), 0xFFFACC15.toInt(), 0xFFA855F7.toInt())
                for (i in colors.indices) {
                    val ox = if (i % 2 == 0) 0f else w
                    val oy = h * (0.18f + i * 0.20f)
                    val tx = if (i % 2 == 0) w else 0f
                    val ty = h * (0.72f - i * 0.14f + sin(timeSec * 1.4f + i) * 0.08f)
                    val path = Path().apply {
                        moveTo(ox, oy - h * 0.04f)
                        lineTo(tx, ty - h * 0.11f)
                        lineTo(tx, ty + h * 0.11f)
                        lineTo(ox, oy + h * 0.04f)
                        close()
                    }
                    val c = colors[i]
                    p.shader = LinearGradient(
                        ox, oy, tx, ty,
                        intArrayOf(Color.argb((intensity * 130).roundToInt(), Color.red(c), Color.green(c), Color.blue(c)), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawPath(path, p)
                }
            }
            "fx_shake_cam", "fx_zoom_pulse", "fx_tilt_3d",
            "fx_3d_cube_spin", "fx_3d_float", "fx_3d_swing",
            "dir_slide_right", "dir_slide_left", "dir_slide_up", "dir_slide_down",
            "dir_zoom_in", "dir_zoom_out", "dir_forward", "dir_back",
            "comp_zoom_shake", "fx_whip_pan", "fx_speed_rush", "fx_slow_drift", "fx_bounce_beat" -> {
                // Real 2D/3D frame transform (translation, scale, android.graphics.Camera perspective)
                // is applied directly to the video frame by VideoTimelineRenderer. No fake border overlay.
                if (rendererKey == "fx_speed_rush" || rendererKey == "dir_forward") {
                    val streak = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb((intensity * 70).roundToInt(), tintR, tintG, tintB)
                        strokeWidth = 1.6f
                    }
                    for (i in 0 until 14) {
                        val a = (i / 14f) * 2f * PI.toFloat()
                        canvas.drawLine(
                            w * 0.5f + cos(a) * minOf(w, h) * 0.38f,
                            h * 0.5f + sin(a) * minOf(w, h) * 0.38f,
                            w * 0.5f + cos(a) * maxOf(w, h) * 0.72f,
                            h * 0.5f + sin(a) * maxOf(w, h) * 0.72f,
                            streak
                        )
                    }
                }
            }
            "fx_vignette_mask", "fx_spotlight" -> {
                val isSpot = rendererKey == "fx_spotlight"
                val cx = if (isSpot) w * (0.5f + 0.16f * sin(timeSec * 1.1f)) else w / 2f
                val cy = if (isSpot) h * (0.5f + 0.12f * cos(timeSec * 0.9f)) else h / 2f
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, maxOf(w, h) * (if (isSpot) 0.48f else 0.72f),
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 205).roundToInt(), if (isSpot) 0 else tintR / 8, if (isSpot) 0 else tintG / 8, if (isSpot) 0 else tintB / 8)),
                        floatArrayOf(0.32f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            "fx_circle_mask", "fx_diamond_mask" -> {
                val outer = Path().apply { addRect(0f, 0f, w, h, Path.Direction.CW) }
                val hole = Path()
                val r = minOf(w, h) * (0.36f + 0.06f * sin(timeSec * 1.6f))
                if (rendererKey == "fx_circle_mask") {
                    hole.addCircle(w / 2f, h / 2f, r, Path.Direction.CCW)
                } else {
                    hole.moveTo(w / 2f, h / 2f - r)
                    hole.lineTo(w / 2f - r, h / 2f)
                    hole.lineTo(w / 2f, h / 2f + r)
                    hole.lineTo(w / 2f + r, h / 2f)
                    hole.close()
                }
                outer.fillType = Path.FillType.EVEN_ODD
                outer.addPath(hole)
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((intensity * 195).roundToInt(), 5, 9, 15) }
                canvas.drawPath(outer, fill)
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.008f).coerceAtLeast(2.5f)
                    color = Color.argb((intensity * 230).roundToInt(), tintR, tintG, tintB)
                }
                canvas.drawPath(hole, stroke)
            }
            "fx_split_bars" -> {
                val barW = w * 0.012f * intensity
                val p = Paint().apply { color = Color.argb((intensity * 225).roundToInt(), tintR, tintG, tintB) }
                canvas.drawRect(w * 0.333f - barW / 2f, 0f, w * 0.333f + barW / 2f, h, p)
                canvas.drawRect(w * 0.666f - barW / 2f, 0f, w * 0.666f + barW / 2f, h, p)
            }
            "fx_speed_lines" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((intensity * 165).roundToInt(), tintR.coerceAtLeast(180), tintG.coerceAtLeast(180), tintB.coerceAtLeast(180))
                    strokeWidth = (w * 0.004f).coerceAtLeast(1.8f)
                }
                val outerR = maxOf(w, h) * 0.78f
                val innerR = minOf(w, h) * 0.34f
                for (i in 0 until 28) {
                    val a = (i / 28f) * 2f * PI.toFloat() + timeSec * 1.4f
                    val jitter = 0.85f + 0.3f * rng.nextFloat()
                    canvas.drawLine(
                        w / 2f + cos(a) * innerR * jitter,
                        h / 2f + sin(a) * innerR * jitter,
                        w / 2f + cos(a) * outerR,
                        h / 2f + sin(a) * outerR,
                        p
                    )
                }
            }
            "fx_pixel_mosaic", "vfx_blur_motion", "comp_light_blur",
            "vfx_face_glow", "vfx_face_smooth", "vfx_face_rosy", "vfx_body_aura",
            "vfx_ai_enhance", "vfx_ai_neon_edge", "vfx_ai_cartoon",
            "vfx_shadow_reflect", "vfx_water_reflection", "vfx_thermal", "vfx_duotone",
            "dir_brighten", "dir_darken" -> {
                // Real pixel processing runs in VideoPixelProcessor via VideoTimelineRenderer.
                if (rendererKey == "comp_light_blur") {
                    val cx = w * (0.5f + 0.42f * cos(rad + timeSec * 1.1f))
                    val cy = h * (0.5f + 0.42f * sin(rad + timeSec * 1.1f))
                    val leak = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            cx, cy, maxOf(w, h) * 0.62f,
                            intArrayOf(Color.argb((intensity * 150).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, w, h, leak)
                }
            }
            "fx_gold_shimmer" -> {
                val sweep = ((timeSec * 0.65f) % 1.4f) - 0.2f
                val x = sweep * w
                val p = Paint().apply {
                    shader = LinearGradient(
                        x - w * 0.2f, 0f, x + w * 0.2f, h,
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 155).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            "fx_frost_edges" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w / 2f, h / 2f, maxOf(w, h) * 0.65f,
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 165).roundToInt(), 186, 230, 253)),
                        floatArrayOf(0.58f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            "fx_film_grain" -> {
                val gRng = Random(seed + (timeSec * 24f).toInt())
                val p = Paint()
                for (i in 0 until 75) {
                    val v = if (gRng.nextBoolean()) 240 else 20
                    p.color = Color.argb((intensity * 75).roundToInt(), v, v, v)
                    val gx = gRng.nextFloat() * w
                    val gy = gRng.nextFloat() * h
                    canvas.drawRect(gx, gy, gx + 2.5f, gy + 2.5f, p)
                }
            }
            "fx_crt_curve" -> {
                val scan = Paint().apply { color = Color.argb((intensity * 70).roundToInt(), 0, 0, 0) }
                var y = 0f
                val step = (h / 42f).coerceAtLeast(3.5f)
                while (y < h) {
                    canvas.drawRect(0f, y, w, y + step * 0.4f, scan)
                    y += step
                }
                val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.045f).coerceAtLeast(12f)
                    color = Color.argb((intensity * 210).roundToInt(), 4, 8, 14)
                }
                canvas.drawRoundRect(RectF(0f, 0f, w, h), w * 0.09f, h * 0.09f, frame)
            }
            "fx_neon_frame", "fx_double_frame" -> {
                val isNeon = rendererKey == "fx_neon_frame"
                val pad = w * 0.03f
                val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * (if (isNeon) 0.022f else 0.008f)).coerceAtLeast(3f)
                    color = Color.argb((intensity * (if (isNeon) 130 else 220)).roundToInt(), tintR, tintG, tintB)
                }
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.006f).coerceAtLeast(2f)
                    color = Color.argb((intensity * 240).roundToInt(), if (isNeon) 255 else tintR, if (isNeon) 255 else tintG, if (isNeon) 255 else tintB)
                }
                canvas.drawRoundRect(RectF(pad, pad, w - pad, h - pad), 20f, 20f, outer)
                val pad2 = pad * (if (isNeon) 1f else 1.75f)
                canvas.drawRoundRect(RectF(pad2, pad2, w - pad2, h - pad2), 14f, 14f, inner)
            }
            "fx_promo_badge" -> {
                val bandH = h * 0.14f
                val p = Paint().apply {
                    shader = LinearGradient(
                        0f, h - bandH, w, h,
                        intArrayOf(Color.argb((intensity * 200).roundToInt(), tintR, tintG, tintB), Color.argb((intensity * 120).roundToInt(), 8, 14, 22)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, h - bandH, w, h, p)
            }
            "light_burn", "flash_white", "blur_dissolve" -> {
                val wave = ((sin(timeSec * 3.2f) + 1f) * 0.5f) * intensity
                val p = Paint().apply {
                    color = Color.argb((wave * 110).roundToInt(), tintR, tintG, tintB)
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            "fx_ice_crystal" -> {
                val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w / 2f, h / 2f, maxOf(w, h) * 0.64f,
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 175).roundToInt(), 186, 230, 253)),
                        floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, rim)
                val shard = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1.6f
                    color = Color.argb((intensity * 200).roundToInt(), 224, 242, 254)
                }
                for (i in 0 until 12) {
                    val a = (i / 12f) * 2f * PI.toFloat() + timeSec * 0.15f
                    val ox = w * 0.5f + cos(a) * w * 0.48f
                    val oy = h * 0.5f + sin(a) * h * 0.48f
                    canvas.drawLine(ox, oy, ox - cos(a + 0.35f) * w * 0.14f, oy - sin(a + 0.35f) * h * 0.14f, shard)
                }
            }
            "fx_frost_shatter" -> {
                val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((intensity * 92).roundToInt(), 103, 232, 249) }
                val crack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.008f).coerceAtLeast(1.8f)
                    color = Color.argb((intensity * 235).roundToInt(), 240, 249, 255)
                }
                for (i in 0 until 14) {
                    val a = (i / 14f) * 2f * PI.toFloat()
                    val ox = w * 0.5f + cos(a) * w * 0.52f
                    val oy = h * 0.5f + sin(a) * h * 0.52f
                    val mx = w * 0.5f + cos(a + 0.14f) * w * 0.30f
                    val my = h * 0.5f + sin(a + 0.14f) * h * 0.30f
                    val ix = w * 0.5f + cos(a - 0.10f) * w * 0.14f
                    val iy = h * 0.5f + sin(a - 0.10f) * h * 0.14f
                    canvas.drawLine(ox, oy, mx, my, crack)
                    canvas.drawLine(mx, my, ix, iy, crack)
                    if (i % 3 == 0) {
                        val poly = Path().apply { moveTo(ox, oy); lineTo(mx, my); lineTo(ix, iy); close() }
                        canvas.drawPath(poly, glint)
                    }
                }
            }
            "fx_fog_dense" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 10) {
                    val cx = ((rng.nextFloat() + timeSec * (0.04f + i * 0.008f)) % 1.4f - 0.2f) * w
                    val cy = (0.35f + rng.nextFloat() * 0.65f) * h
                    val r = maxOf(w, h) * (0.34f + rng.nextFloat() * 0.24f)
                    p.shader = RadialGradient(
                        cx, cy, r,
                        intArrayOf(Color.argb((intensity * 125).roundToInt(), 226, 232, 240), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(cx, cy, r, p)
                }
            }
            "fx_shadow_drape" -> {
                val p = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, w * cos(rad).coerceAtLeast(0.2f), h,
                        intArrayOf(Color.argb((intensity * 175).roundToInt(), 2, 6, 23), Color.TRANSPARENT, Color.argb((intensity * 130).roundToInt(), 2, 6, 23)),
                        floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            "fx_ai_scan_mesh" -> {
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((intensity * 125).roundToInt(), 0, 230, 180)
                    strokeWidth = 1.1f
                }
                val step = (minOf(w, h) / 10f).coerceAtLeast(8f)
                var y = 0f; while (y < h) { canvas.drawLine(0f, y, w, y, line); y += step }
                var x = 0f; while (x < w) { canvas.drawLine(x, 0f, x, h, line); x += step }
                val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f; color = Color.argb((intensity * 225).roundToInt(), 52, 211, 153) }
                val pad = minOf(w, h) * 0.18f
                canvas.drawRect(pad, pad, w - pad, h - pad, box)
                val scanY = ((timeSec * 0.55f) % 1f) * h
                canvas.drawLine(0f, scanY, w, scanY, box)
            }
            "fx_ai_hologram" -> {
                val cyan = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((intensity * 135).roundToInt(), 34, 211, 238); strokeWidth = 1.4f }
                val mag = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((intensity * 95).roundToInt(), 217, 70, 239); strokeWidth = 1.1f }
                val step = (h / 18f).coerceAtLeast(4f)
                var y = 0f
                while (y < h) {
                    val wave = sin(y * 0.12f + timeSec * 5f) * 7f
                    canvas.drawLine(0f, y, w, y + wave, cyan)
                    canvas.drawLine(0f, y + 1.5f, w, y - wave * 0.6f, mag)
                    y += step
                }
                val wash = Paint().apply {
                    shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 75).roundToInt(), 34, 211, 238), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, wash)
            }
            "fx_face_sparkle_crown" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 7) {
                    val a = PI.toFloat() + (i / 6f) * PI.toFloat()
                    val sx = w * 0.5f + cos(a) * w * 0.22f
                    val sy = h * 0.24f + sin(a) * h * 0.06f
                    val tw = 0.5f + 0.5f * sin(timeSec * 5f + i)
                    val r = (w * 0.018f * tw * intensity).coerceAtLeast(2f)
                    p.color = Color.argb((intensity * 235).roundToInt(), 255, 240, 175)
                    canvas.drawLine(sx - r, sy, sx + r, sy, p)
                    canvas.drawLine(sx, sy - r, sx, sy + r, p)
                    canvas.drawCircle(sx, sy, r * 0.35f, p)
                }
            }
            "fx_body_wings_glow" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.012f).coerceAtLeast(3f)
                    color = Color.argb((intensity * 185).roundToInt(), tintR, tintG, tintB)
                }
                val flap = sin(timeSec * 3.8f) * h * 0.05f
                for (side in listOf(-1f, 1f)) {
                    val path = Path().apply {
                        moveTo(w * 0.5f + side * w * 0.1f, h * 0.48f)
                        quadTo(w * 0.5f + side * w * 0.36f, h * 0.22f + flap, w * 0.5f + side * w * 0.44f, h * 0.46f + flap)
                        quadTo(w * 0.5f + side * w * 0.30f, h * 0.62f, w * 0.5f + side * w * 0.1f, h * 0.54f)
                    }
                    canvas.drawPath(path, p)
                }
            }
            "fx_neon_tubes" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.014f).coerceAtLeast(3.5f)
                    color = Color.argb((intensity * 220).roundToInt(), tintR, tintG, tintB)
                }
                val shift = sin(timeSec * 2.2f) * w * 0.06f
                canvas.drawLine(w * 0.12f + shift, h * 0.1f, w * 0.12f - shift, h * 0.9f, p)
                canvas.drawLine(w * 0.88f - shift, h * 0.1f, w * 0.88f + shift, h * 0.9f, p)
            }
            "fx_vintage_sepia_scratch" -> {
                val sRng = Random(seed + (timeSec * 15f).toInt())
                val p = Paint().apply {
                    color = Color.argb((intensity * 120).roundToInt(), 255, 240, 210)
                    strokeWidth = 1.2f
                }
                for (i in 0 until 4) {
                    val x = sRng.nextFloat() * w
                    canvas.drawLine(x, 0f, x + (sRng.nextFloat() - 0.5f) * 8f, h, p)
                }
            }
            "fx_3d_tunnel" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                }
                for (i in 0 until 8) {
                    val frac = ((i / 8f) + timeSec * 0.45f) % 1f
                    val hw = w * 0.08f + frac * w * 0.48f
                    val hh = h * 0.08f + frac * h * 0.48f
                    p.color = Color.argb((intensity * (1f - frac * 0.5f) * 200).roundToInt(), tintR, tintG, tintB)
                    canvas.drawRect(w * 0.5f - hw, h * 0.5f - hh, w * 0.5f + hw, h * 0.5f + hh, p)
                }
            }
            "fx_3d_floating_shards" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 12) {
                    val depth = 0.4f + (i % 3) * 0.3f
                    val cx = ((rng.nextFloat() + timeSec * 0.08f * depth) % 1f) * w
                    val cy = ((rng.nextFloat() + sin(timeSec * 1.5f + i) * 0.08f) + 1f) % 1f * h
                    val sz = w * 0.03f * depth * intensity
                    p.color = Color.argb((intensity * 155 * depth).roundToInt(), tintR, tintG, tintB)
                    val tri = Path().apply {
                        moveTo(cx, cy - sz)
                        lineTo(cx + sz, cy + sz * 0.6f)
                        lineTo(cx - sz * 0.8f, cy + sz)
                        close()
                    }
                    canvas.drawPath(tri, p)
                }
            }
            "fx_body_electric_outline" -> {
                VideoProceduralEffectsExtended.draw(canvas, width, height, "fx_electric_arcs", intensity * 0.85f, timeSec, progress, 56, 224, 255, directionDeg, seed)
            }
            "fx_body_fire_outline" -> {
                draw(canvas, width, height, "fx_fire_embers", intensity * 0.78f, timeSec, progress, 255, 110, 20, directionDeg, seed)
            }
            "fx_halo_blur" -> {
                val mist = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.5f, h * 0.5f, maxOf(w, h) * 0.65f,
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 105 * (1f - progress * 0.45f)).roundToInt(), 255, 255, 255)),
                        floatArrayOf(0.30f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, mist)
            }
            "fx_3d_card_flip", "crossfade", "slide_left", "slide_right", "slide_up", "slide_down",
            "zoom_in", "zoom_out", "wipe_right", "wipe_left", "wipe_up", "wipe_down",
            "glitch_cut", "spin_360", "spin_ccw", "flip_3d", "flip_3d_vertical",
            "mask_circle", "mask_circle_out", "split_horizontal", "split_vertical", "merge_horizontal",
            "whip_pan_left", "whip_pan_right", "whip_pan_up", "whip_pan_down",
            "speed_ramp_fast", "speed_ramp_slow", "glitch_flash" -> {
                // Handled by VideoEffectTransformEngine / VideoTimelineRenderer.renderTransitionPair.
            }
            else -> {
                if (VideoProceduralEffectsExtended.draw(
                        canvas, width, height, rendererKey, intensity, timeSec, progress,
                        tintR, tintG, tintB, directionDeg, seed
                    )
                ) return
                val wash = Paint().apply {
                    color = Color.argb((intensity * 36 * (1f - progress * 0.3f)).roundToInt(), tintR, tintG, tintB)
                }
                canvas.drawRect(0f, 0f, w, h, wash)
            }
        }
    }
}
