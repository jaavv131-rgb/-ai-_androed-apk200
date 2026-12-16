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
                val shift = w * 0.018f * intensity * (0.6f + 0.4f * sin(timeSec * 8f))
                val pr = Paint().apply { style = Paint.Style.STROKE; strokeWidth = shift; color = Color.argb((intensity * 95).roundToInt(), 255, 45, 85) }
                val pb = Paint().apply { style = Paint.Style.STROKE; strokeWidth = shift; color = Color.argb((intensity * 95).roundToInt(), 0, 210, 255) }
                canvas.drawRect(shift, 0f, w, h, pr)
                canvas.drawRect(0f, 0f, w - shift, h, pb)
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
            "vfx_halftone", "fx_comic_dots" -> {
                val spacing = (w / 18f).coerceAtLeast(14f)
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
            "vfx_mirror" -> {
                val seam = Paint().apply {
                    shader = LinearGradient(
                        w * 0.47f, 0f, w * 0.53f, 0f,
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 130).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(w * 0.47f, 0f, w * 0.53f, h, seam)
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
            "fx_god_rays", "fx_prism_beams" -> {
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
            "fx_shake_cam", "fx_zoom_pulse", "fx_tilt_3d" -> {
                val pulse = 0.5f + 0.5f * sin(timeSec * 9f)
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * (0.012f + 0.018f * pulse) * intensity).coerceAtLeast(3f)
                    color = Color.argb((intensity * 160).roundToInt(), tintR, tintG, tintB)
                }
                canvas.save()
                if (rendererKey == "fx_tilt_3d") {
                    canvas.rotate(sin(timeSec * 2.5f) * 3.5f * intensity, w / 2f, h / 2f)
                }
                canvas.drawRect(w * 0.03f, h * 0.03f, w * 0.97f, h * 0.97f, border)
                canvas.restore()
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
            "fx_pixel_mosaic" -> {
                val cell = (w / 14f).coerceAtLeast(14f)
                val p = Paint()
                val stepRng = Random(seed + (timeSec * 6f).toInt())
                for (i in 0 until 18) {
                    val gx = stepRng.nextInt((w / cell).toInt().coerceAtLeast(1)) * cell
                    val gy = stepRng.nextInt((h / cell).toInt().coerceAtLeast(1)) * cell
                    p.color = Color.argb((intensity * 105).roundToInt(), tintR, tintG, tintB)
                    canvas.drawRect(gx, gy, gx + cell, gy + cell, p)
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
            else -> {
                val wash = Paint().apply {
                    color = Color.argb((intensity * 36 * (1f - progress * 0.3f)).roundToInt(), tintR, tintG, tintB)
                }
                canvas.drawRect(0f, 0f, w, h, wash)
            }
        }
    }
}
