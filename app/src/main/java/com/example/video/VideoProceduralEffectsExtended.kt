package com.example.video

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Extended CapCut-inspired procedural Canvas overlays (Opening/Closing curtains, Nightclub strobes,
 * Retro DV/Super 8/Polaroid, Light/Prism/Caustics, Party/Nature particles, Shatter glass, Shadows,
 * Body/Face trackers, Gaming HUD, Manga/Comic bursts, Text animations, and Arabic calligraphy).
 *
 * Returns true if [rendererKey] was handled, false otherwise.
 */
object VideoProceduralEffectsExtended {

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
    ): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        val k = intensity.coerceIn(0.05f, 1f)
        val rng = Random(seed)
        val rad = directionDeg * PI.toFloat() / 180f

        when (rendererKey) {
            // --- Opening & Closing ---
            "fx_open_horiz", "fx_close_horiz" -> {
                val close = if (rendererKey == "fx_open_horiz") (1f - progress).coerceIn(0f, 1f) else progress.coerceIn(0f, 1f)
                val curtainW = (w * 0.5f * close * (0.35f + 0.65f * k)).coerceAtLeast(w * 0.04f)
                val p = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, 0f, curtainW, h, p)
                canvas.drawRect(w - curtainW, 0f, w, h, p)
            }
            "fx_open_vert", "fx_close_vert" -> {
                val close = if (rendererKey == "fx_open_vert") (1f - progress).coerceIn(0f, 1f) else progress.coerceIn(0f, 1f)
                val curtainH = (h * 0.5f * close * (0.35f + 0.65f * k)).coerceAtLeast(h * 0.04f)
                val p = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, 0f, w, curtainH, p)
                canvas.drawRect(0f, h - curtainH, w, h, p)
            }
            "fx_open_blinds" -> {
                val slats = 8
                val step = h / slats
                val closed = (1f - progress * 0.85f).coerceIn(0.12f, 1f) * k
                val p = Paint().apply { color = Color.argb(235, 6, 8, 12) }
                for (i in 0 until slats) {
                    canvas.drawRect(0f, i * step, w, i * step + step * closed * 0.68f, p)
                }
            }
            "fx_open_iris" -> {
                val maxR = kotlin.math.hypot(w, h) * 0.56f
                val openR = maxR * (0.14f + 0.72f * progress) * (1.1f - k * 0.2f)
                val outer = Path().apply {
                    addRect(0f, 0f, w, h, Path.Direction.CW)
                    addCircle(w * 0.5f, h * 0.5f, openR.coerceAtLeast(4f), Path.Direction.CCW)
                    fillType = Path.FillType.EVEN_ODD
                }
                canvas.drawPath(outer, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(240, 4, 6, 10) })
            }
            // --- Frames ---
            "fx_polaroid_frame" -> {
                val side = w * 0.065f
                val bottom = h * 0.20f
                val p = Paint().apply { color = Color.argb((k * 245).roundToInt(), 248, 246, 242) }
                canvas.drawRect(0f, 0f, w, side, p)
                canvas.drawRect(0f, 0f, side, h, p)
                canvas.drawRect(w - side, 0f, w, h, p)
                canvas.drawRect(0f, h - bottom, w, h, p)
                val border = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.argb(80, 30, 30, 30) }
                canvas.drawRect(side, side, w - side, h - bottom, border)
            }
            "fx_tv_border" -> {
                val outer = Path().apply {
                    addRect(0f, 0f, w, h, Path.Direction.CW)
                    addRoundRect(RectF(w * 0.06f, h * 0.06f, w * 0.94f, h * 0.94f), w * 0.14f, h * 0.14f, Path.Direction.CCW)
                    fillType = Path.FillType.EVEN_ODD
                }
                canvas.drawPath(outer, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((k * 238).roundToInt(), 18, 20, 26) })
                val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, 0f, w * 0.55f, h * 0.55f, intArrayOf(Color.argb((k * 55).roundToInt(), 255, 255, 255), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                }
                canvas.drawRoundRect(RectF(w * 0.08f, h * 0.08f, w * 0.92f, h * 0.92f), w * 0.12f, h * 0.12f, sheen)
            }
            "fx_gradient_border" -> {
                val pad = w * 0.03f
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.022f).coerceAtLeast(3f)
                    shader = SweepGradient(
                        w * 0.5f, h * 0.5f,
                        intArrayOf(0xFFEC4899.toInt(), 0xFFA855F7.toInt(), 0xFF06B6D4.toInt(), 0xFF10B981.toInt(), 0xFFEC4899.toInt()),
                        null
                    )
                    alpha = (k * 235).roundToInt()
                }
                canvas.save()
                canvas.rotate((timeSec * 65f) % 360f, w * 0.5f, h * 0.5f)
                canvas.drawRoundRect(RectF(pad, pad, w - pad, h - pad), 18f, 18f, stroke)
                canvas.restore()
            }
            "fx_corner_vignette_blur" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.5f, h * 0.5f, maxOf(w, h) * 0.68f,
                        intArrayOf(Color.TRANSPARENT, Color.argb((k * 165).roundToInt(), 255, 248, 242)),
                        floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            // --- Retro & Cinema ---
            "fx_retro_dv" -> {
                val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((k * 230).roundToInt(), 235, 255, 240)
                    textSize = (h * 0.065f).coerceAtLeast(7f)
                    typeface = Typeface.MONOSPACE
                }
                canvas.drawText("PLAY >", w * 0.06f, h * 0.13f, txt)
                canvas.drawText("SP", w * 0.80f, h * 0.13f, txt)
                val sec = (timeSec.toInt() % 60).toString().padStart(2, '0')
                canvas.drawText("00:00:$sec", w * 0.06f, h * 0.90f, txt)
                canvas.drawText("1999.07.18", w * 0.58f, h * 0.90f, txt)
                val line = Paint().apply { color = Color.argb((k * 45).roundToInt(), 255, 255, 255); strokeWidth = 1f }
                val sy = ((timeSec * 0.3f) % 1f) * h
                canvas.drawLine(0f, sy, w, sy, line)
            }
            "fx_super8_film" -> {
                val barW = w * 0.10f
                val bg = Paint().apply { color = Color.argb((k * 235).roundToInt(), 12, 10, 8) }
                canvas.drawRect(0f, 0f, barW, h, bg)
                canvas.drawRect(w - barW, 0f, w, h, bg)
                val hole = Paint().apply { color = Color.argb((k * 220).roundToInt(), 235, 224, 198) }
                val step = h / 5f
                val offset = (timeSec * h * 0.45f) % step
                var y = -step + offset
                while (y < h + step) {
                    canvas.drawRoundRect(RectF(barW * 0.2f, y, barW * 0.8f, y + step * 0.48f), 2f, 2f, hole)
                    canvas.drawRoundRect(RectF(w - barW * 0.8f, y, w - barW * 0.2f, y + step * 0.48f), 2f, 2f, hole)
                    y += step
                }
            }
            "fx_film_burn_edge" -> {
                val side = if (cos(rad) >= 0f) 0f else w
                val reach = w * (0.42f + 0.22f * sin(timeSec * 2.6f)) * k
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        side, 0f, if (side == 0f) reach else w - reach, h * 0.25f,
                        intArrayOf(
                            Color.argb((k * 215).roundToInt(), 255, 68, 16),
                            Color.argb((k * 160).roundToInt(), 255, 196, 52),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            "fx_rec_timestamp" -> {
                val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((k * 235).roundToInt(), 255, 168, 38)
                    textSize = (h * 0.07f).coerceAtLeast(7f)
                    typeface = Typeface.MONOSPACE
                }
                val mins = (12 + (timeSec / 60).toInt()).toString().padStart(2, '0')
                canvas.drawText("JAN 18 1995", w * 0.52f, h * 0.86f, txt)
                canvas.drawText("PM 08:$mins", w * 0.56f, h * 0.94f, txt)
            }
            "fx_window_blinds_shadow" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((k * 135).roundToInt(), 8, 12, 22) }
                canvas.save()
                canvas.rotate(directionDeg.takeIf { it != 0f } ?: -22f, w * 0.5f, h * 0.5f)
                val step = h / 6f
                var y = -h * 0.4f
                while (y < h * 1.4f) {
                    canvas.drawRect(-w * 0.4f, y, w * 1.4f, y + step * 0.46f, p)
                    y += step
                }
                canvas.restore()
            }
            "fx_leaf_shadow" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((k * 115).roundToInt(), 10, 18, 14) }
                val sway = sin(timeSec * 1.3f) * w * 0.04f
                for (i in 0 until 10) {
                    val cx = rng.nextFloat() * w + sway
                    val cy = rng.nextFloat() * h
                    val rx = w * (0.08f + rng.nextFloat() * 0.09f)
                    val ry = rx * 0.42f
                    canvas.save()
                    canvas.translate(cx, cy)
                    canvas.rotate(rng.nextFloat() * 180f + sway * 1.5f)
                    canvas.drawOval(RectF(-rx, -ry, rx, ry), p)
                    canvas.restore()
                }
            }
            // --- Nightclub & Strobes ---
            "fx_black_flash" -> {
                val phase = (timeSec * 6.5f) % 1f
                val alpha = if (phase < 0.28f) (1f - phase / 0.28f) * 235 * k else 0f
                if (alpha > 1f) canvas.drawColor(Color.argb(alpha.roundToInt(), 0, 0, 0))
            }
            "fx_white_flash" -> {
                val phase = (timeSec * 6.5f) % 1f
                val alpha = if (phase < 0.28f) (1f - phase / 0.28f) * 225 * k else 0f
                if (alpha > 1f) canvas.drawColor(Color.argb(alpha.roundToInt(), 255, 255, 255))
            }
            "fx_club_strobe" -> {
                val palette = intArrayOf(0xFFEC4899.toInt(), 0xFF06B6D4.toInt(), 0xFFA855F7.toInt(), 0xFF22C55E.toInt())
                val idx = ((timeSec * 7.5f).toInt()).coerceAtLeast(0) % palette.size
                val c = palette[idx]
                val pulse = 0.45f + 0.55f * abs(sin(timeSec * 12f))
                val p = Paint().apply {
                    shader = RadialGradient(
                        w * (if (idx % 2 == 0) 0.25f else 0.75f), h * 0.25f, maxOf(w, h) * 0.85f,
                        intArrayOf(Color.argb((k * pulse * 175).roundToInt(), Color.red(c), Color.green(c), Color.blue(c)), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            "fx_laser_show" -> {
                val colors = intArrayOf(0xFF00E676.toInt(), 0xFF00E5FF.toInt(), 0xFFFF1744.toInt(), 0xFFD500F9.toInt())
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 6) {
                    val ox = if (i % 2 == 0) 0f else w
                    val swing = sin(timeSec * (2.2f + i * 0.4f) + i) * 0.45f
                    val tx = w * (0.5f + swing)
                    val path = Path().apply {
                        moveTo(ox, 0f)
                        lineTo(tx - w * 0.03f, h)
                        lineTo(tx + w * 0.03f, h)
                        close()
                    }
                    val c = colors[i % colors.size]
                    p.color = Color.argb((k * 120).roundToInt(), Color.red(c), Color.green(c), Color.blue(c))
                    canvas.drawPath(path, p)
                }
            }
            "fx_spotlight_dual" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (side in listOf(-1f, 1f)) {
                    val ox = if (side < 0) w * 0.1f else w * 0.9f
                    val tx = w * (0.5f + sin(timeSec * 1.9f) * 0.28f * side)
                    val path = Path().apply {
                        moveTo(ox, h)
                        lineTo(tx - w * 0.14f, 0f)
                        lineTo(tx + w * 0.14f, 0f)
                        close()
                    }
                    p.shader = LinearGradient(
                        ox, h, tx, 0f,
                        intArrayOf(Color.argb((k * 150).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawPath(path, p)
                }
            }
            "fx_neon_pulse_grid" -> {
                val horizon = h * 0.60f
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((k * 195).roundToInt(), tintR, tintG, tintB)
                    strokeWidth = (h * 0.006f).coerceAtLeast(1.2f)
                }
                canvas.drawLine(0f, horizon, w, horizon, p)
                for (i in -5..5) {
                    canvas.drawLine(w * 0.5f + i * w * 0.05f, horizon, w * 0.5f + i * w * 0.24f, h, p)
                }
                val scroll = (timeSec * 0.9f) % 1f
                for (j in 0 until 6) {
                    val f = ((j + scroll) / 6f)
                    val y = horizon + (h - horizon) * f * f
                    canvas.drawLine(0f, y, w, y, p)
                }
            }
            // --- Light Effects ---
            "fx_anamorphic_flare" -> {
                val cy = h * (0.48f + 0.08f * sin(timeSec * 1.4f))
                val p = Paint().apply {
                    shader = LinearGradient(
                        0f, cy, w, cy,
                        intArrayOf(Color.TRANSPARENT, Color.argb((k * 225).roundToInt(), 56, 189, 248), Color.argb((k * 245).roundToInt(), 255, 255, 255), Color.argb((k * 225).roundToInt(), 56, 189, 248), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.35f, 0.5f, 0.65f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, cy - h * 0.025f, w, cy + h * 0.025f, p)
                val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.5f, cy, w * 0.14f, intArrayOf(Color.argb((k * 210).roundToInt(), 224, 242, 254), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                }
                canvas.drawCircle(w * 0.5f, cy, w * 0.14f, core)
            }
            "fx_rainbow_sweep" -> {
                val sweep = ((timeSec * 0.45f) % 1.4f) - 0.2f
                val x = sweep * w
                val a = (k * 135).roundToInt()
                val p = Paint().apply {
                    shader = LinearGradient(
                        x - w * 0.3f, 0f, x + w * 0.3f, h,
                        intArrayOf(
                            Color.TRANSPARENT,
                            Color.argb(a, 239, 68, 68),
                            Color.argb(a, 250, 204, 21),
                            Color.argb(a, 34, 197, 94),
                            Color.argb(a, 59, 130, 246),
                            Color.argb(a, 168, 85, 247),
                            Color.TRANSPARENT
                        ),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            "fx_prism_spectrum" -> {
                val colors = intArrayOf(0xFFEF4444.toInt(), 0xFF22D3EE.toInt(), 0xFFA855F7.toInt(), 0xFFFACC15.toInt())
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 4) {
                    val c = colors[i]
                    p.color = Color.argb((k * 105).roundToInt(), Color.red(c), Color.green(c), Color.blue(c))
                    val path = Path().apply {
                        moveTo(if (i % 2 == 0) 0f else w, if (i < 2) 0f else h)
                        lineTo(w * (0.3f + 0.12f * i), h * (0.5f + 0.08f * sin(timeSec * 2f + i)))
                        lineTo(w * (0.5f + 0.08f * cos(timeSec * 2f + i)), h * (0.25f + 0.18f * i))
                        close()
                    }
                    canvas.drawPath(path, p)
                }
            }
            "fx_caustics_light" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.012f).coerceAtLeast(1.8f)
                    color = Color.argb((k * 95).roundToInt(), 186, 238, 255)
                }
                for (i in 0 until 8) {
                    val cx = rng.nextFloat() * w
                    val cy = rng.nextFloat() * h
                    val r = minOf(w, h) * (0.14f + 0.12f * ((sin(timeSec * 2.4f + i) + 1f) * 0.5f))
                    canvas.drawOval(RectF(cx - r, cy - r * 0.65f, cx + r, cy + r * 0.65f), p)
                }
            }
            "fx_sunbeam_corner" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                val ox = if (cos(rad) >= 0f) 0f else w
                for (i in 0 until 4) {
                    val path = Path().apply {
                        moveTo(ox, 0f)
                        lineTo(w * (0.25f + i * 0.22f), h)
                        lineTo(w * (0.40f + i * 0.22f), h)
                        close()
                    }
                    p.shader = LinearGradient(ox, 0f, w * 0.7f, h, intArrayOf(Color.argb((k * 125).roundToInt(), 255, 232, 165), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                    canvas.drawPath(path, p)
                }
            }
            // --- Party & Nature Particles ---
            "fx_sparkle_stars" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
                for (i in 0 until 16) {
                    val sx = rng.nextFloat() * w
                    val sy = rng.nextFloat() * h
                    val tw = ((sin(timeSec * 5.5f + i * 1.9f) + 1f) * 0.5f)
                    val r = (minOf(w, h) * (0.025f + 0.045f * tw) * k).coerceAtLeast(2f)
                    p.color = Color.argb((k * (0.35f + 0.65f * tw) * 245).roundToInt(), 255, 252, 230)
                    p.strokeWidth = (r * 0.22f).coerceAtLeast(1.2f)
                    canvas.drawLine(sx - r, sy, sx + r, sy, p)
                    canvas.drawLine(sx, sy - r, sx, sy + r, p)
                }
            }
            "fx_floating_hearts" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 14) {
                    val bx = rng.nextFloat() * w
                    val by = rng.nextFloat() * h
                    val px = (bx + sin(timeSec * 2.2f + i) * w * 0.05f + w) % w
                    val py = ((by - timeSec * h * (0.22f + (i % 3) * 0.08f)) % h + h) % h
                    val sz = (minOf(w, h) * (0.032f + (i % 3) * 0.012f) * k).coerceAtLeast(3f)
                    p.color = Color.argb((k * 220).roundToInt(), 244, 63 + (i * 19) % 80, 128 + (i * 13) % 60)
                    drawHeart(canvas, px, py, sz, p)
                }
            }
            "fx_sakura_petals", "fx_falling_leaves" -> {
                val isLeaf = rendererKey == "fx_falling_leaves"
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 20) {
                    val bx = rng.nextFloat() * w
                    val by = rng.nextFloat() * h
                    val px = (bx + sin(timeSec * 2.0f + i) * w * 0.09f + w) % w
                    val py = (by + timeSec * h * (0.24f + (i % 4) * 0.06f)) % h
                    val sz = (minOf(w, h) * (if (isLeaf) 0.036f else 0.026f) * k).coerceAtLeast(2.5f)
                    p.color = if (isLeaf) {
                        Color.argb((k * 220).roundToInt(), 220 + (i % 3) * 15, 95 + (i % 4) * 28, 22)
                    } else {
                        Color.argb((k * 215).roundToInt(), 255, 182 + (i % 3) * 18, 212)
                    }
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(timeSec * 90f + i * 41f)
                    canvas.drawOval(RectF(-sz, -sz * 0.52f, sz, sz * 0.52f), p)
                    canvas.restore()
                }
            }
            "fx_bubbles_float" -> {
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f }
                val fill = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 14) {
                    val bx = rng.nextFloat() * w
                    val by = rng.nextFloat() * h
                    val px = (bx + sin(timeSec * 1.8f + i) * w * 0.04f + w) % w
                    val py = ((by - timeSec * h * 0.2f) % h + h) % h
                    val r = (minOf(w, h) * (0.03f + (i % 4) * 0.014f)).coerceAtLeast(3f)
                    fill.color = Color.argb((k * 55).roundToInt(), 186, 230, 253)
                    stroke.color = Color.argb((k * 195).roundToInt(), 224, 242, 254)
                    canvas.drawCircle(px, py, r, fill)
                    canvas.drawCircle(px, py, r, stroke)
                    fill.color = Color.argb((k * 210).roundToInt(), 255, 255, 255)
                    canvas.drawCircle(px - r * 0.32f, py - r * 0.32f, r * 0.22f, fill)
                }
            }
            "fx_dust_motes" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 38) {
                    val px = ((rng.nextFloat() * w + timeSec * 14f * ((i % 3) - 1)) % w + w) % w
                    val py = ((rng.nextFloat() * h + sin(timeSec + i) * 18f) % h + h) % h
                    p.color = Color.argb((k * 135).roundToInt(), 255, 244, 214)
                    canvas.drawCircle(px, py, (1.2f + (i % 3) * 0.9f), p)
                }
            }
            "fx_fireflies" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 16) {
                    val px = (rng.nextFloat() * w + sin(timeSec * 1.4f + i * 2f) * w * 0.08f + w) % w
                    val py = (rng.nextFloat() * h + cos(timeSec * 1.2f + i * 1.7f) * h * 0.08f + h) % h
                    val glow = 0.3f + 0.7f * ((sin(timeSec * 4.2f + i) + 1f) * 0.5f)
                    val r = (minOf(w, h) * 0.045f * glow).coerceAtLeast(3f)
                    p.shader = RadialGradient(px, py, r, intArrayOf(Color.argb((k * glow * 235).roundToInt(), 217, 249, 157), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                    canvas.drawCircle(px, py, r, p)
                }
            }
            // --- Elements & Distortion Overlays ---
            "fx_shatter_glass" -> {
                val cx = w * 0.5f; val cy = h * 0.5f
                val maxR = kotlin.math.hypot(w, h) * 0.6f
                val crack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.006f).coerceAtLeast(1.4f)
                    color = Color.argb((k * 230).roundToInt(), 235, 248, 255)
                }
                val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((k * 62).roundToInt(), 200, 236, 255) }
                val rays = 12
                for (i in 0 until rays) {
                    val a1 = (i.toFloat() / rays) * 2f * PI.toFloat() + (i % 2) * 0.09f
                    val a2 = ((i + 1).toFloat() / rays) * 2f * PI.toFloat()
                    canvas.drawLine(cx, cy, cx + cos(a1) * maxR, cy + sin(a1) * maxR, crack)
                    if (i % 2 == 0) {
                        val rMid = maxR * (0.28f + (i % 3) * 0.16f)
                        val tri = Path().apply {
                            moveTo(cx, cy)
                            lineTo(cx + cos(a1) * rMid, cy + sin(a1) * rMid)
                            lineTo(cx + cos(a2) * rMid * 0.9f, cy + sin(a2) * rMid * 0.9f)
                            close()
                        }
                        canvas.drawPath(tri, glint)
                    }
                }
            }
            "fx_electric_arcs" -> {
                val bRng = Random(seed + (timeSec * 12f).toInt())
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.009f).coerceAtLeast(1.8f)
                    color = Color.argb((k * 230).roundToInt(), 56, 224, 255)
                }
                for (i in 0 until 6) {
                    val path = Path()
                    var x = if (i % 2 == 0) 0f else w
                    var y = h * (0.15f + i * 0.14f)
                    path.moveTo(x, y)
                    for (s in 1..6) {
                        x += (if (i % 2 == 0) 1f else -1f) * w * 0.06f
                        y += (bRng.nextFloat() - 0.5f) * h * 0.12f
                        path.lineTo(x, y)
                    }
                    canvas.drawPath(path, p)
                }
            }
            "fx_heat_haze" -> {
                val p = Paint().apply {
                    shader = LinearGradient(
                        0f, h * 0.52f, 0f, h,
                        intArrayOf(Color.TRANSPARENT, Color.argb((k * 125).roundToInt(), 255, 118, 24), Color.argb((k * 165).roundToInt(), 255, 64, 18)),
                        floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, h * 0.52f, w, h, p)
            }
            // --- Body & Face Overlays ---
            "fx_body_halo_ring" -> {
                val bob = sin(timeSec * 2.8f) * h * 0.02f
                val rect = RectF(w * 0.28f, h * 0.10f + bob, w * 0.72f, h * 0.20f + bob)
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (w * 0.028f).coerceAtLeast(4f); color = Color.argb((k * 120).roundToInt(), 253, 224, 71) }
                val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (w * 0.011f).coerceAtLeast(2f); color = Color.argb((k * 245).roundToInt(), 255, 252, 220) }
                canvas.drawOval(rect, glow)
                canvas.drawOval(rect, core)
            }
            "fx_body_devil_horns" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.argb((k * 225).roundToInt(), 239, 68, 68) }
                for (side in listOf(-1f, 1f)) {
                    val path = Path().apply {
                        moveTo(w * (0.5f + side * 0.10f), h * 0.26f)
                        quadTo(w * (0.5f + side * 0.22f), h * 0.14f, w * (0.5f + side * 0.20f), h * 0.07f)
                        quadTo(w * (0.5f + side * 0.12f), h * 0.16f, w * (0.5f + side * 0.16f), h * 0.26f)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
            }
            "fx_body_laser_eyes" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
                for (ex in listOf(w * 0.42f, w * 0.58f)) {
                    val ey = h * 0.39f
                    p.color = Color.argb((k * 225).roundToInt(), 255, 42, 85)
                    p.strokeWidth = (w * 0.014f).coerceAtLeast(2f)
                    canvas.drawLine(ex, ey, ex + cos(rad + 0.2f) * w * 0.6f, ey + sin(rad + 0.2f) * h * 0.5f, p)
                    p.color = Color.WHITE
                    canvas.drawCircle(ex, ey, (w * 0.022f).coerceAtLeast(2f), p)
                }
            }
            "fx_body_energy_ring" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.018f).coerceAtLeast(3f)
                    color = Color.argb((k * 225).roundToInt(), tintR, tintG, tintB)
                }
                canvas.save()
                canvas.rotate(-18f + sin(timeSec * 2.5f) * 14f, w * 0.5f, h * 0.52f)
                val ry = h * (0.14f + 0.04f * cos(timeSec * 3.2f))
                canvas.drawOval(RectF(w * 0.10f, h * 0.52f - ry, w * 0.90f, h * 0.52f + ry), p)
                canvas.restore()
            }
            "fx_body_heart_crown" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((k * 230).roundToInt(), 236, 72, 153) }
                for (i in 0 until 5) {
                    val a = PI.toFloat() + (i / 4f) * PI.toFloat()
                    val hx = w * 0.5f + cos(a) * w * 0.22f
                    val hy = h * 0.22f + sin(a) * h * 0.06f
                    drawHeart(canvas, hx, hy, (minOf(w, h) * 0.045f).coerceAtLeast(3f), p)
                }
            }
            // --- Glitch / Gaming / Comic ---
            "fx_glitch_blocks" -> {
                val bRng = Random(seed + (timeSec * 14f).toInt())
                val p = Paint()
                val cols = intArrayOf(0xFF00E5FF.toInt(), 0xFFFF1744.toInt(), 0xFF76FF03.toInt(), 0xFFFFFFFF.toInt())
                for (i in 0 until 12) {
                    val bx = bRng.nextFloat() * w * 0.8f
                    val by = bRng.nextFloat() * h * 0.9f
                    val bw = w * (0.08f + bRng.nextFloat() * 0.26f)
                    val bh = h * (0.025f + bRng.nextFloat() * 0.06f)
                    val c = cols[i % cols.size]
                    p.color = Color.argb((k * 165).roundToInt(), Color.red(c), Color.green(c), Color.blue(c))
                    canvas.drawRect(bx, by, bx + bw, by + bh, p)
                }
            }
            "fx_scanline_flicker" -> {
                val parity = ((timeSec * 24f).toInt()) % 2
                val p = Paint().apply { color = Color.argb((k * 115).roundToInt(), 0, 0, 0) }
                var y = parity * 2f
                while (y < h) {
                    canvas.drawRect(0f, y, w, y + 1.5f, p)
                    y += 4f
                }
            }
            "fx_hud_cyber" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.008f).coerceAtLeast(1.4f)
                    color = Color.argb((k * 215).roundToInt(), 0, 230, 180)
                }
                val r = minOf(w, h) * 0.26f
                val start = (timeSec * 70f) % 360f
                canvas.drawArc(RectF(w * 0.5f - r, h * 0.5f - r, w * 0.5f + r, h * 0.5f + r), start, 70f, false, p)
                canvas.drawArc(RectF(w * 0.5f - r, h * 0.5f - r, w * 0.5f + r, h * 0.5f + r), start + 180f, 70f, false, p)
                canvas.drawLine(w * 0.5f - r * 1.25f, h * 0.5f, w * 0.5f - r * 0.7f, h * 0.5f, p)
                canvas.drawLine(w * 0.5f + r * 0.7f, h * 0.5f, w * 0.5f + r * 1.25f, h * 0.5f, p)
            }
            "fx_manga_panel" -> {
                val pad = w * 0.045f
                val white = Paint().apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = pad * 2f }
                canvas.drawRect(0f, 0f, w, h, white)
                val ink = Paint().apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = (w * 0.012f).coerceAtLeast(2.2f) }
                canvas.drawRect(pad, pad, w - pad, h - pad, ink)
                canvas.drawLine(pad, h * 0.26f, w * 0.30f, pad, ink)
            }
            "fx_pop_burst" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((k * 175).roundToInt(), 250, 204, 21) }
                val spikes = 16
                val outerR = maxOf(w, h) * 0.78f
                val innerR = minOf(w, h) * 0.42f
                for (i in 0 until spikes) {
                    val a1 = (i.toFloat() / spikes) * 2f * PI.toFloat()
                    val aMid = ((i + 0.5f) / spikes) * 2f * PI.toFloat()
                    val a2 = ((i + 1f) / spikes) * 2f * PI.toFloat()
                    val path = Path().apply {
                        moveTo(w * 0.5f + cos(a1) * outerR, h * 0.5f + sin(a1) * outerR)
                        lineTo(w * 0.5f + cos(aMid) * innerR, h * 0.5f + sin(aMid) * innerR)
                        lineTo(w * 0.5f + cos(a2) * outerR, h * 0.5f + sin(a2) * outerR)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
            }
            // --- Reels / Promo ---
            "fx_lower_third" -> {
                val slide = progress.coerceIn(0f, 0.3f) / 0.3f
                val barW = w * 0.74f * (0.25f + 0.75f * slide)
                val top = h * 0.74f; val bot = h * 0.89f
                canvas.drawRoundRect(RectF(w * 0.06f, top, w * 0.06f + barW, bot), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((k * 195).roundToInt(), 12, 16, 26) })
                canvas.drawRect(w * 0.06f, top, w * 0.06f + w * 0.025f, bot, Paint().apply { color = Color.argb((k * 240).roundToInt(), tintR, tintG, tintB) })
            }
            "fx_countdown_ring" -> {
                val r = minOf(w, h) * 0.28f
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (w * 0.018f).coerceAtLeast(3f); color = Color.argb((k * 80).roundToInt(), 255, 255, 255) }
                val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (w * 0.02f).coerceAtLeast(3f); strokeCap = Paint.Cap.ROUND; color = Color.argb((k * 235).roundToInt(), tintR, tintG, tintB) }
                val rect = RectF(w * 0.5f - r, h * 0.5f - r, w * 0.5f + r, h * 0.5f + r)
                canvas.drawOval(rect, bg)
                canvas.drawArc(rect, -90f, (1f - progress) * 360f, false, fg)
            }
            // --- Text & Arabic Script Visual Accents ---
            "text_rtl_slide", "text_typewriter", "text_bounce_pop", "text_fade_up",
            "text_neon_glow", "text_word_pop", "text_letter_fly", "text_3d_extrude",
            "text_wave_float", "text_glitch", "text_cinematic_title", "text_fire",
            "text_ice", "text_explode" -> {
                drawTextAccent(canvas, w, h, rendererKey, k, timeSec, progress, tintR, tintG, tintB)
            }
            "ar_thuluth_arch", "ar_gold_leaf", "ar_diwani_ribbon", "ar_kufic_grid",
            "ar_crescent_glow", "ar_manuscript_border", "ar_naskh_underline", "ar_damascus_star" -> {
                drawArabicAccent(canvas, w, h, rendererKey, k, timeSec, progress, tintR, tintG, tintB)
            }
            // Pixel-only & transform-only extended keys (no fallback wash!)
            "vfx_radial_blur", "vfx_tilt_shift", "vfx_sharpen_hd", "vfx_negative", "vfx_solarize",
            "vfx_fisheye", "vfx_pinch", "vfx_chromatic_lens", "vfx_swirl", "vfx_wave_warp",
            "vfx_clone_trail", "fx_astral_drift", "vfx_split_2h", "vfx_split_3v", "vfx_split_4", "vfx_split_9",
            "vfx_oil_paint", "vfx_emboss", "vfx_halftone_pixel", "vfx_tv_static", "vfx_vhs_tracking",
            "fx_body_electric_outline", "fx_body_fire_outline",
            "fx_halo_blur", "fx_diamond_zoom", "fx_play_pendulum", "fx_rebound_swing",
            "fx_rock_vertical", "fx_rock_horizontal", "fx_heartbeat_zoom", "fx_mini_zoom",
            "fx_3d_zoom_pro", "fx_3d_orbit", "fx_3d_pendulum_x", "fx_turbulence",
            "fx_spin_continuous", "fx_dutch_angle", "fx_ken_burns", "fx_jitter_glitch",
            "fx_zoom_snap_in", "fx_zoom_snap_out", "fx_opening_zoom_blur",
            "lut_1998_film", "lut_tokyo_night", "lut_golden_hour", "lut_matte_fade",
            "lut_forest_mood", "lut_rose_dream", "lut_bleach_bypass", "lut_desert_sand",
            "lut_infrared_false", "lut_sepia_classic", "lut_cross_process", "lut_midnight_blue",
            "lut_autumn_amber", "lut_black_gold", "lut_vivid", "lut_vintage_warm", "lut_cool_cinema", "lut_pastel",
            "lut_custom_tint" -> {
                if (rendererKey == "fx_diamond_zoom") {
                    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.argb((k * 165).roundToInt(), 255, 255, 255) }
                    val r = minOf(w, h) * (0.28f + 0.14f * progress)
                    val path = Path().apply {
                        moveTo(w * 0.5f, h * 0.5f - r); lineTo(w * 0.5f + r, h * 0.5f)
                        lineTo(w * 0.5f, h * 0.5f + r); lineTo(w * 0.5f - r, h * 0.5f); close()
                    }
                    canvas.drawPath(path, stroke)
                }
            }
            else -> return false
        }
        return true
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, sz: Float, paint: Paint) {
        val path = Path().apply {
            moveTo(cx, cy + sz * 0.7f)
            cubicTo(cx - sz * 1.1f, cy, cx - sz * 0.9f, cy - sz * 0.9f, cx, cy - sz * 0.25f)
            cubicTo(cx + sz * 0.9f, cy - sz * 0.9f, cx + sz * 1.1f, cy, cx, cy + sz * 0.7f)
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun drawTextAccent(
        canvas: Canvas, w: Float, h: Float, key: String, k: Float, t: Float, p: Float, r: Int, g: Int, b: Int
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val yBase = h * 0.84f
        when (key) {
            "text_rtl_slide" -> {
                val len = w * 0.58f * (0.2f + 0.8f * p)
                paint.color = Color.argb((k * 205).roundToInt(), r, g, b)
                canvas.drawRoundRect(RectF(w * 0.92f - len, yBase - h * 0.05f, w * 0.92f, yBase + h * 0.02f), 6f, 6f, paint)
            }
            "text_typewriter" -> {
                val blink = ((t * 5f).toInt() % 2) == 0
                paint.color = Color.argb((k * if (blink) 235 else 90).roundToInt(), r, g, b)
                val cx = w * (0.25f + 0.5f * p)
                canvas.drawRect(cx, yBase - h * 0.09f, cx + (w * 0.015f).coerceAtLeast(2f), yBase + h * 0.02f, paint)
            }
            "text_bounce_pop" -> {
                val sc = 0.7f + 0.45f * abs(sin(t * 5f))
                paint.color = Color.argb((k * 160).roundToInt(), r, g, b)
                canvas.drawRoundRect(RectF(w * (0.5f - 0.25f * sc), yBase - h * 0.06f, w * (0.5f + 0.25f * sc), yBase + h * 0.04f), 14f, 14f, paint)
            }
            "text_neon_glow" -> {
                paint.shader = RadialGradient(w * 0.5f, yBase - h * 0.02f, w * 0.38f, intArrayOf(Color.argb((k * 180).roundToInt(), r, g, b), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                canvas.drawOval(RectF(w * 0.12f, yBase - h * 0.14f, w * 0.88f, yBase + h * 0.10f), paint)
            }
            "text_wave_float" -> {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.5f; paint.color = Color.argb((k * 215).roundToInt(), r, g, b)
                val path = Path()
                for (i in 0..16) {
                    val x = w * 0.18f + (i / 16f) * w * 0.64f
                    val y = yBase + sin(i * 0.8f + t * 5f) * h * 0.025f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                canvas.drawPath(path, paint)
            }
            "text_glitch" -> {
                paint.color = Color.argb((k * 175).roundToInt(), 0, 230, 255)
                canvas.drawRect(w * 0.18f, yBase - h * 0.05f, w * 0.82f, yBase - h * 0.01f, paint)
                paint.color = Color.argb((k * 175).roundToInt(), 255, 45, 115)
                canvas.drawRect(w * 0.22f, yBase - h * 0.03f, w * 0.86f, yBase + h * 0.01f, paint)
            }
            "text_cinematic_title" -> {
                paint.color = Color.argb((k * 175).roundToInt(), 6, 8, 12)
                canvas.drawRect(0f, h * 0.40f, w, h * 0.60f, paint)
                paint.color = Color.argb((k * 210).roundToInt(), r, g, b)
                canvas.drawRect(w * 0.2f, h * 0.40f, w * 0.8f, h * 0.41f, paint)
                canvas.drawRect(w * 0.2f, h * 0.59f, w * 0.8f, h * 0.60f, paint)
            }
            "text_fire" -> {
                paint.shader = LinearGradient(0f, yBase + h * 0.05f, 0f, yBase - h * 0.16f, intArrayOf(Color.argb((k * 210).roundToInt(), 239, 68, 68), Color.argb((k * 160).roundToInt(), 251, 146, 60), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                canvas.drawRect(w * 0.15f, yBase - h * 0.16f, w * 0.85f, yBase + h * 0.05f, paint)
            }
            "text_ice" -> {
                paint.shader = LinearGradient(0f, yBase - h * 0.10f, 0f, yBase + h * 0.05f, intArrayOf(Color.argb((k * 185).roundToInt(), 186, 230, 253), Color.argb((k * 120).roundToInt(), 14, 165, 233)), null, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(RectF(w * 0.16f, yBase - h * 0.10f, w * 0.84f, yBase + h * 0.05f), 10f, 10f, paint)
            }
            "text_explode" -> {
                paint.color = Color.argb((k * 210).roundToInt(), r, g, b)
                for (i in 0 until 10) {
                    val a = (i / 10f) * 2f * PI.toFloat()
                    val dist = w * (0.06f + 0.18f * p)
                    canvas.drawCircle(w * 0.5f + cos(a) * dist, yBase - h * 0.02f + sin(a) * dist * 0.4f, 2.5f, paint)
                }
            }
            "text_3d_extrude" -> {
                for (d in 4 downTo 0) {
                    paint.color = if (d == 0) Color.argb((k * 220).roundToInt(), r, g, b) else Color.argb((k * 140).roundToInt(), 15, 23, 42)
                    canvas.drawRoundRect(RectF(w * 0.22f + d * 2f, yBase - h * 0.07f + d * 2f, w * 0.78f + d * 2f, yBase + h * 0.02f + d * 2f), 6f, 6f, paint)
                }
            }
            "text_word_pop" -> {
                paint.color = Color.argb((k * 200).roundToInt(), r, g, b)
                val active = ((t * 3f).toInt()) % 3
                for (i in 0 until 3) {
                    val left = w * (0.20f + i * 0.22f)
                    val hh = if (i == active) h * 0.08f else h * 0.04f
                    canvas.drawRoundRect(RectF(left, yBase - hh, left + w * 0.16f, yBase), 6f, 6f, paint)
                }
            }
            "text_letter_fly" -> {
                paint.color = Color.argb((k * 205).roundToInt(), r, g, b)
                for (i in 0 until 5) {
                    val lift = sin(t * 4f + i * 0.7f) * h * 0.04f
                    canvas.drawCircle(w * (0.26f + i * 0.12f), yBase - h * 0.03f + lift, (w * 0.022f).coerceAtLeast(2f), paint)
                }
            }
            else -> { // text_fade_up
                val dy = (1f - p) * h * 0.06f
                paint.color = Color.argb((k * p * 185 + 40).roundToInt().coerceAtMost(255), r, g, b)
                canvas.drawRoundRect(RectF(w * 0.20f, yBase - h * 0.06f + dy, w * 0.80f, yBase + dy), 8f, 8f, paint)
            }
        }
    }

    private fun drawArabicAccent(
        canvas: Canvas, w: Float, h: Float, key: String, k: Float, t: Float, p: Float, r: Int, g: Int, b: Int
    ) {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (w * 0.01f).coerceAtLeast(1.8f)
            color = Color.argb((k * 225).roundToInt(), r, g, b)
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((k * 165).roundToInt(), r, g, b) }
        when (key) {
            "ar_thuluth_arch" -> {
                val path = Path().apply {
                    moveTo(w * 0.12f, h * 0.88f); lineTo(w * 0.12f, h * 0.28f)
                    quadTo(w * 0.12f, h * 0.10f, w * 0.5f, h * 0.06f)
                    quadTo(w * 0.88f, h * 0.10f, w * 0.88f, h * 0.28f)
                    lineTo(w * 0.88f, h * 0.88f); close()
                }
                canvas.drawPath(path, stroke)
            }
            "ar_gold_leaf" -> {
                val sweep = ((t * 0.5f) % 1.4f) - 0.2f
                val gp = Paint().apply {
                    shader = LinearGradient(sweep * w - w * 0.2f, 0f, sweep * w + w * 0.2f, h, intArrayOf(Color.TRANSPARENT, Color.argb((k * 195).roundToInt(), 251, 191, 36), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, gp)
                canvas.drawRect(w * 0.06f, h * 0.06f, w * 0.94f, h * 0.94f, stroke)
            }
            "ar_diwani_ribbon" -> {
                val path = Path().apply {
                    moveTo(w * 0.10f, h * 0.78f)
                    cubicTo(w * 0.35f, h * 0.66f, w * 0.65f, h * 0.90f, w * 0.90f, h * 0.76f)
                }
                stroke.strokeWidth = (w * 0.022f).coerceAtLeast(3f)
                canvas.drawPath(path, stroke)
            }
            "ar_kufic_grid" -> {
                val sz = minOf(w, h) * 0.14f
                for (cx in listOf(w * 0.06f, w * 0.94f - sz)) {
                    for (cy in listOf(h * 0.06f, h * 0.94f - sz)) {
                        canvas.drawRect(cx, cy, cx + sz, cy + sz, stroke)
                        canvas.drawRect(cx + sz * 0.28f, cy + sz * 0.28f, cx + sz * 0.72f, cy + sz * 0.72f, fill)
                    }
                }
            }
            "ar_crescent_glow" -> {
                val cx = w * 0.5f; val cy = h * 0.20f; val rad = minOf(w, h) * 0.10f
                canvas.drawArc(RectF(cx - rad, cy - rad, cx + rad, cy + rad), 35f, 250f, false, stroke.apply { strokeWidth = (w * 0.024f).coerceAtLeast(3f) })
                canvas.drawCircle(cx + rad * 0.55f, cy - rad * 0.2f, rad * 0.22f, fill)
            }
            "ar_manuscript_border" -> {
                canvas.drawRect(w * 0.05f, h * 0.05f, w * 0.95f, h * 0.95f, stroke)
                canvas.drawRect(w * 0.10f, h * 0.10f, w * 0.90f, h * 0.90f, stroke)
                canvas.drawLine(w * 0.05f, h * 0.16f, w * 0.95f, h * 0.16f, stroke)
                canvas.drawLine(w * 0.05f, h * 0.84f, w * 0.95f, h * 0.84f, stroke)
            }
            "ar_naskh_underline" -> {
                val span = w * 0.72f * (0.25f + 0.75f * p)
                stroke.strokeWidth = (w * 0.018f).coerceAtLeast(2.5f)
                stroke.strokeCap = Paint.Cap.ROUND
                canvas.drawLine(w * 0.5f - span * 0.5f, h * 0.84f, w * 0.5f + span * 0.5f, h * 0.84f, stroke)
                canvas.drawCircle(w * 0.5f, h * 0.88f, (w * 0.016f).coerceAtLeast(2f), fill)
            }
            else -> { // ar_damascus_star (8-point star)
                val cx = w * 0.5f; val cy = h * 0.5f; val s = minOf(w, h) * 0.28f
                canvas.save()
                canvas.rotate((t * 18f) % 360f, cx, cy)
                canvas.drawRect(cx - s, cy - s, cx + s, cy + s, stroke)
                canvas.rotate(45f, cx, cy)
                canvas.drawRect(cx - s, cy - s, cx + s, cy + s, stroke)
                canvas.restore()
            }
        }
    }
}
