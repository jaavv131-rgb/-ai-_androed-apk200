package com.example.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Extended real-pixel effects (distortion, optical blur, lens warps, split-screen tiling,
 * convolution kernels, halftone, VHS tracking, clone trails, and curated film LUT grades).
 * Heavy per-pixel warps operate on a bounded working buffer (<= 240px max edge) and scale back
 * smoothly so live mobile preview remains responsive.
 */
object VideoPixelEffectsExtended {

    private fun withWorkBuffer(src: Bitmap, maxEdge: Int = 220, block: (IntArray, Int, Int) -> IntArray): Bitmap {
        val ow = src.width
        val oh = src.height
        val longest = maxOf(ow, oh).coerceAtLeast(1)
        val scale = if (longest > maxEdge) maxEdge.toFloat() / longest else 1f
        val w = (ow * scale).roundToInt().coerceAtLeast(4)
        val h = (oh * scale).roundToInt().coerceAtLeast(4)
        val work = if (scale < 0.99f) Bitmap.createScaledBitmap(src, w, h, true) else src
        val pixels = IntArray(w * h)
        work.getPixels(pixels, 0, w, 0, 0, w, h)
        if (work !== src) work.recycle()
        val outPx = block(pixels, w, h)
        val smallOut = Bitmap.createBitmap(outPx, w, h, Bitmap.Config.ARGB_8888)
        return if (scale < 0.99f) {
            val up = Bitmap.createScaledBitmap(smallOut, ow, oh, true)
            smallOut.recycle()
            up
        } else smallOut
    }

    fun applyRadialZoomBlur(src: Bitmap, intensity: Float, taps: Int = 6): Bitmap {
        val k = intensity.coerceIn(0.05f, 1f)
        val count = taps.coerceIn(4, 8)
        val spread = 0.28f * k
        return withWorkBuffer(src, 200) { px, w, h ->
            val out = IntArray(w * h)
            val cx = w * 0.5f
            val cy = h * 0.5f
            for (y in 0 until h) {
                val dy = y - cy
                val row = y * w
                for (x in 0 until w) {
                    val dx = x - cx
                    var sa = 0; var sr = 0; var sg = 0; var sb = 0
                    for (t in 0 until count) {
                        val frac = (t.toFloat() / (count - 1)) * spread
                        val sx = (x - dx * frac).roundToInt().coerceIn(0, w - 1)
                        val sy = (y - dy * frac).roundToInt().coerceIn(0, h - 1)
                        val c = px[sy * w + sx]
                        sa += (c ushr 24) and 0xFF
                        sr += (c ushr 16) and 0xFF
                        sg += (c ushr 8) and 0xFF
                        sb += c and 0xFF
                    }
                    out[row + x] = ((sa / count) shl 24) or ((sr / count) shl 16) or ((sg / count) shl 8) or (sb / count)
                }
            }
            out
        }
    }

    fun applyTiltShiftBlur(src: Bitmap, intensity: Float, vertical: Boolean = false): Bitmap {
        val k = intensity.coerceIn(0.1f, 1f)
        val w = src.width
        val h = src.height
        val blurred = VideoPixelProcessor.applySoftBlur(src, (3 + (k * 6).roundToInt()).coerceIn(3, 10))
        val orig = IntArray(w * h)
        val blur = IntArray(w * h)
        src.getPixels(orig, 0, w, 0, 0, w, h)
        blurred.getPixels(blur, 0, w, 0, 0, w, h)
        if (blurred !== src) blurred.recycle()
        val out = IntArray(w * h)
        val band = 0.20f
        for (y in 0 until h) {
            val row = y * w
            val ny = y.toFloat() / h
            for (x in 0 until w) {
                val dist = if (vertical) abs(x.toFloat() / w - 0.5f) else abs(ny - 0.5f)
                val mix = (((dist - band) / 0.30f).coerceIn(0f, 1f)) * k
                if (mix <= 0.01f) {
                    out[row + x] = orig[row + x]
                } else {
                    val o = orig[row + x]
                    val b = blur[row + x]
                    val inv = 1f - mix
                    val r = (((o ushr 16) and 0xFF) * inv + ((b ushr 16) and 0xFF) * mix).roundToInt()
                    val g = (((o ushr 8) and 0xFF) * inv + ((b ushr 8) and 0xFF) * mix).roundToInt()
                    val bl = ((o and 0xFF) * inv + (b and 0xFF) * mix).roundToInt()
                    out[row + x] = (o and -0x1000000) or (r shl 16) or (g shl 8) or bl
                }
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applySwirlWarp(src: Bitmap, intensity: Float, angleRad: Float): Bitmap {
        val k = intensity.coerceIn(0.05f, 1f)
        val maxTwist = angleRad * k
        return withWorkBuffer(src, 220) { px, w, h ->
            val out = IntArray(w * h)
            val cx = w * 0.5f
            val cy = h * 0.5f
            val maxR = minOf(cx, cy).coerceAtLeast(1f)
            for (y in 0 until h) {
                val dy = y - cy
                val row = y * w
                for (x in 0 until w) {
                    val dx = x - cx
                    val r = sqrt(dx * dx + dy * dy)
                    if (r < maxR) {
                        val factor = 1f - r / maxR
                        val theta = atan2(dy, dx) + factor * factor * maxTwist
                        val sx = (cx + cos(theta) * r).roundToInt().coerceIn(0, w - 1)
                        val sy = (cy + sin(theta) * r).roundToInt().coerceIn(0, h - 1)
                        out[row + x] = px[sy * w + sx]
                    } else {
                        out[row + x] = px[row + x]
                    }
                }
            }
            out
        }
    }

    fun applyWaveWarp(src: Bitmap, intensity: Float, timeSec: Float, vertical: Boolean = false): Bitmap {
        val k = intensity.coerceIn(0.05f, 1f)
        return withWorkBuffer(src, 220) { px, w, h ->
            val out = IntArray(w * h)
            val amp = minOf(w, h) * 0.065f * k
            val freq = 2f * PI.toFloat() / (minOf(w, h) * 0.28f).coerceAtLeast(8f)
            for (y in 0 until h) {
                val row = y * w
                val hShift = if (!vertical) (sin(y * freq + timeSec * 5.2f) * amp).roundToInt() else 0
                for (x in 0 until w) {
                    val vShift = if (vertical) (sin(x * freq + timeSec * 5.2f) * amp).roundToInt() else 0
                    val sx = (x + hShift).coerceIn(0, w - 1)
                    val sy = (y + vShift).coerceIn(0, h - 1)
                    out[row + x] = px[sy * w + sx]
                }
            }
            out
        }
    }

    fun applyFisheyeOrBulge(src: Bitmap, intensity: Float, pinch: Boolean = false): Bitmap {
        val k = intensity.coerceIn(0.08f, 1f)
        val power = if (pinch) 1f + k * 0.95f else (1f - k * 0.58f).coerceAtLeast(0.32f)
        return withWorkBuffer(src, 220) { px, w, h ->
            val out = IntArray(w * h)
            val cx = w * 0.5f
            val cy = h * 0.5f
            val rx = cx.coerceAtLeast(1f)
            val ry = cy.coerceAtLeast(1f)
            for (y in 0 until h) {
                val ny = (y - cy) / ry
                val row = y * w
                for (x in 0 until w) {
                    val nx = (x - cx) / rx
                    val r = sqrt(nx * nx + ny * ny)
                    if (r in 0.0001f..1.0f) {
                        val nr = r.toDouble().pow(power.toDouble()).toFloat()
                        val ratio = nr / r
                        val sx = (cx + nx * ratio * rx).roundToInt().coerceIn(0, w - 1)
                        val sy = (cy + ny * ratio * ry).roundToInt().coerceIn(0, h - 1)
                        out[row + x] = px[sy * w + sx]
                    } else if (!pinch && r > 1.0f) {
                        out[row + x] = Color.rgb(6, 10, 16)
                    } else {
                        out[row + x] = px[row + x]
                    }
                }
            }
            out
        }
    }

    fun applyChromaticLens(src: Bitmap, intensity: Float, timeSec: Float): Bitmap {
        val k = intensity.coerceIn(0.05f, 1f) * (0.8f + 0.2f * sin(timeSec * 3.5f))
        return withWorkBuffer(src, 220) { px, w, h ->
            val out = IntArray(w * h)
            val cx = w * 0.5f
            val cy = h * 0.5f
            val maxShift = 0.095f * k
            for (y in 0 until h) {
                val dy = y - cy
                val row = y * w
                for (x in 0 until w) {
                    val dx = x - cx
                    val rx = (x - dx * maxShift).roundToInt().coerceIn(0, w - 1)
                    val ry = (y - dy * maxShift).roundToInt().coerceIn(0, h - 1)
                    val bx = (x + dx * maxShift).roundToInt().coerceIn(0, w - 1)
                    val by = (y + dy * maxShift).roundToInt().coerceIn(0, h - 1)
                    val c = px[row + x]
                    val r = (px[ry * w + rx] ushr 16) and 0xFF
                    val g = (c ushr 8) and 0xFF
                    val b = px[by * w + bx] and 0xFF
                    out[row + x] = (c and -0x1000000) or (r shl 16) or (g shl 8) or b
                }
            }
            out
        }
    }

    fun applySplitGrid(src: Bitmap, cols: Int, rows: Int): Bitmap {
        val cCount = cols.coerceIn(1, 4)
        val rCount = rows.coerceIn(1, 4)
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val cellW = w.toFloat() / cCount
        val cellH = h.toFloat() / rCount
        val srcRect = Rect(0, 0, w, h)
        for (r in 0 until rCount) {
            for (c in 0 until cCount) {
                val dst = RectF(c * cellW, r * cellH, (c + 1) * cellW, (r + 1) * cellH)
                canvas.drawBitmap(src, srcRect, dst, paint)
            }
        }
        val line = Paint().apply {
            color = Color.argb(190, 8, 12, 18)
            strokeWidth = (minOf(w, h) * 0.01f).coerceAtLeast(1.2f)
        }
        for (c in 1 until cCount) canvas.drawLine(c * cellW, 0f, c * cellW, h.toFloat(), line)
        for (r in 1 until rCount) canvas.drawLine(0f, r * cellH, w.toFloat(), r * cellH, line)
        return out
    }

    fun applyCloneTrail(src: Bitmap, intensity: Float, timeSec: Float, dirRad: Float, tintColor: Int): Bitmap {
        val k = intensity.coerceIn(0.1f, 1f)
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(src, 0f, 0f, null)
        val dist = minOf(w, h) * 0.095f * k
        val drift = 0.65f + 0.35f * sin(timeSec * 4f)
        val ghostPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        val cm = ColorMatrix(
            floatArrayOf(
                Color.red(tintColor) / 255f + 0.35f, 0f, 0f, 0f, 15f,
                0f, Color.green(tintColor) / 255f + 0.35f, 0f, 0f, 15f,
                0f, 0f, Color.blue(tintColor) / 255f + 0.35f, 0f, 15f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        ghostPaint.colorFilter = ColorMatrixColorFilter(cm)
        for (step in listOf(-2, -1, 1, 2)) {
            ghostPaint.alpha = ((0.34f / abs(step)) * k * 255f).roundToInt().coerceIn(20, 120)
            val dx = cos(dirRad) * step * dist * drift
            val dy = sin(dirRad) * step * dist * drift
            canvas.drawBitmap(src, dx, dy, ghostPaint)
        }
        return out
    }

    fun applyNegativeOrSolarize(src: Bitmap, intensity: Float, solarize: Boolean): Bitmap {
        val k = intensity.coerceIn(0.05f, 1f)
        val inv = 1f - k
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val tr = if (solarize) (if (r > 128) (255 - r) * 2 else r * 2).coerceIn(0, 255) else 255 - r
            val tg = if (solarize) (if (g > 128) (255 - g) * 2 else g * 2).coerceIn(0, 255) else 255 - g
            val tb = if (solarize) (if (b > 128) (255 - b) * 2 else b * 2).coerceIn(0, 255) else 255 - b
            val fr = (r * inv + tr * k).roundToInt().coerceIn(0, 255)
            val fg = (g * inv + tg * k).roundToInt().coerceIn(0, 255)
            val fb = (b * inv + tb * k).roundToInt().coerceIn(0, 255)
            px[i] = (c and -0x1000000) or (fr shl 16) or (fg shl 8) or fb
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applySharpenOrEmboss(src: Bitmap, intensity: Float, emboss: Boolean): Bitmap {
        val k = intensity.coerceIn(0.05f, 1f)
        val inv = 1f - k
        return withWorkBuffer(src, 220) { px, w, h ->
            val out = IntArray(w * h)
            for (y in 0 until h) {
                val ym = (y - 1).coerceAtLeast(0) * w
                val y0 = y * w
                val yp = (y + 1).coerceAtMost(h - 1) * w
                for (x in 0 until w) {
                    val xm = (x - 1).coerceAtLeast(0)
                    val xp = (x + 1).coerceAtMost(w - 1)
                    val c = px[y0 + x]
                    val cr = (c ushr 16) and 0xFF
                    val cg = (c ushr 8) and 0xFF
                    val cb = c and 0xFF
                    val tr: Int; val tg: Int; val tb: Int
                    if (emboss) {
                        val tl = px[ym + xm]
                        val br = px[yp + xp]
                        val dr = ((br ushr 16) and 0xFF) - ((tl ushr 16) and 0xFF)
                        val dg = ((br ushr 8) and 0xFF) - ((tl ushr 8) and 0xFF)
                        val db = (br and 0xFF) - (tl and 0xFF)
                        val diff = ((dr * 77 + dg * 150 + db * 29) shr 8)
                        val v = (128 + diff * 2).coerceIn(0, 255)
                        tr = v; tg = v; tb = v
                    } else {
                        val n = px[ym + x]; val s = px[yp + x]; val l = px[y0 + xm]; val r = px[y0 + xp]
                        tr = (cr * 5 - ((n ushr 16) and 0xFF) - ((s ushr 16) and 0xFF) - ((l ushr 16) and 0xFF) - ((r ushr 16) and 0xFF)).coerceIn(0, 255)
                        tg = (cg * 5 - ((n ushr 8) and 0xFF) - ((s ushr 8) and 0xFF) - ((l ushr 8) and 0xFF) - ((r ushr 8) and 0xFF)).coerceIn(0, 255)
                        tb = (cb * 5 - (n and 0xFF) - (s and 0xFF) - (l and 0xFF) - (r and 0xFF)).coerceIn(0, 255)
                    }
                    out[y0 + x] = (c and -0x1000000) or
                        ((cr * inv + tr * k).roundToInt().coerceIn(0, 255) shl 16) or
                        ((cg * inv + tg * k).roundToInt().coerceIn(0, 255) shl 8) or
                        (cb * inv + tb * k).roundToInt().coerceIn(0, 255)
                }
            }
            out
        }
    }

    fun applyOilPaint(src: Bitmap, intensity: Float): Bitmap {
        val k = intensity.coerceIn(0.1f, 1f)
        val bins = 8
        return withWorkBuffer(src, 160) { px, w, h ->
            val out = IntArray(w * h)
            val counts = IntArray(bins)
            val rSum = IntArray(bins)
            val gSum = IntArray(bins)
            val bSum = IntArray(bins)
            val rad = if (k > 0.65f) 2 else 1
            for (y in 0 until h) {
                val y0 = (y - rad).coerceAtLeast(0)
                val y1 = (y + rad).coerceAtMost(h - 1)
                val row = y * w
                for (x in 0 until w) {
                    counts.fill(0); rSum.fill(0); gSum.fill(0); bSum.fill(0)
                    val x0 = (x - rad).coerceAtLeast(0)
                    val x1 = (x + rad).coerceAtMost(w - 1)
                    var bestBin = 0; var bestCnt = -1
                    for (ny in y0..y1) {
                        val nrow = ny * w
                        for (nx in x0..x1) {
                            val c = px[nrow + nx]
                            val r = (c ushr 16) and 0xFF
                            val g = (c ushr 8) and 0xFF
                            val b = c and 0xFF
                            val bin = (((r + g + b) * bins) / 768).coerceIn(0, bins - 1)
                            val cnt = ++counts[bin]
                            rSum[bin] += r; gSum[bin] += g; bSum[bin] += b
                            if (cnt > bestCnt) { bestCnt = cnt; bestBin = bin }
                        }
                    }
                    val orig = px[row + x]
                    val br = rSum[bestBin] / bestCnt.coerceAtLeast(1)
                    val bg = gSum[bestBin] / bestCnt.coerceAtLeast(1)
                    val bb = bSum[bestBin] / bestCnt.coerceAtLeast(1)
                    val inv = 1f - k
                    out[row + x] = (orig and -0x1000000) or
                        ((((orig ushr 16) and 0xFF) * inv + br * k).roundToInt().coerceIn(0, 255) shl 16) or
                        ((((orig ushr 8) and 0xFF) * inv + bg * k).roundToInt().coerceIn(0, 255) shl 8) or
                        (((orig and 0xFF) * inv + bb * k).roundToInt().coerceIn(0, 255))
                }
            }
            out
        }
    }

    fun applyTvStaticNoise(src: Bitmap, intensity: Float, seed: Int): Bitmap {
        val k = intensity.coerceIn(0.08f, 1f)
        return withWorkBuffer(src, 220) { px, w, h ->
            val out = IntArray(w * h)
            val rng = Random(seed)
            val noiseMix = k * 0.58f
            val inv = 1f - noiseMix
            for (y in 0 until h) {
                val row = y * w
                val tear = if ((y / 5 + rng.nextInt(4)) % 7 == 0) rng.nextInt(-w / 10 - 1, w / 10 + 1) else 0
                for (x in 0 until w) {
                    val sx = (x + tear).coerceIn(0, w - 1)
                    val c = px[row + sx]
                    val n = rng.nextInt(256)
                    val r = (((c ushr 16) and 0xFF) * inv + n * noiseMix).roundToInt().coerceIn(0, 255)
                    val g = (((c ushr 8) and 0xFF) * inv + n * noiseMix).roundToInt().coerceIn(0, 255)
                    val b = ((c and 0xFF) * inv + n * noiseMix).roundToInt().coerceIn(0, 255)
                    out[row + x] = (c and -0x1000000) or (r shl 16) or (g shl 8) or b
                }
            }
            out
        }
    }

    fun applyVhsTracking(src: Bitmap, intensity: Float, timeSec: Float): Bitmap {
        val k = intensity.coerceIn(0.08f, 1f)
        return withWorkBuffer(src, 220) { px, w, h ->
            val out = IntArray(w * h)
            val bandY = ((timeSec * 0.35f) % 1f) * h
            val bandH = h * 0.14f
            for (y in 0 until h) {
                val row = y * w
                val dist = abs(y - bandY)
                val inBand = dist < bandH
                val jitter = if (inBand) ((1f - dist / bandH) * sin(y * 1.4f + timeSec * 18f) * w * 0.08f * k).roundToInt() else 0
                val chromaShift = (w * 0.015f * k).roundToInt().coerceAtLeast(1)
                for (x in 0 until w) {
                    val c = px[row + (x + jitter).coerceIn(0, w - 1)]
                    val rPx = px[row + (x + jitter + chromaShift).coerceIn(0, w - 1)]
                    val bPx = px[row + (x + jitter - chromaShift).coerceIn(0, w - 1)]
                    val scanDim = if (y % 2 == 0) 0.88f else 1f
                    val r = (((rPx ushr 16) and 0xFF) * scanDim).roundToInt().coerceIn(0, 255)
                    val g = (((c ushr 8) and 0xFF) * scanDim).roundToInt().coerceIn(0, 255)
                    val b = ((bPx and 0xFF) * scanDim).roundToInt().coerceIn(0, 255)
                    out[row + x] = (c and -0x1000000) or (r shl 16) or (g shl 8) or b
                }
            }
            out
        }
    }

    fun applyHalftonePixel(src: Bitmap, intensity: Float, tintColor: Int): Bitmap {
        val k = intensity.coerceIn(0.1f, 1f)
        val w = src.width
        val h = src.height
        val cell = (minOf(w, h) / 22).coerceIn(4, 14)
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(244, 240, 232))
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tintColor }
        val maxR = cell * 0.56f
        var cy = cell / 2
        while (cy < h) {
            var cx = cell / 2
            while (cx < w) {
                val c = px[cy * w + cx]
                val luma = (((c ushr 16) and 0xFF) * 77 + ((c ushr 8) and 0xFF) * 150 + (c and 0xFF) * 29) ushr 8
                val darkness = 1f - luma / 255f
                val r = maxR * darkness * (0.4f + 0.6f * k)
                if (r > 0.6f) canvas.drawCircle(cx.toFloat(), cy.toFloat(), r, dotPaint)
                cx += cell
            }
            cy += cell
        }
        if (k < 0.98f) {
            val blend = Paint().apply { alpha = ((1f - k) * 255).roundToInt() }
            canvas.drawBitmap(src, 0f, 0f, blend)
        }
        return out
    }

    /**
     * Extended curated CapCut-style LUT color grades. Returns null if [rendererKey] is not handled here.
     */
    fun applyExtendedLut(src: Bitmap, rendererKey: String, intensity: Float): Bitmap? {
        val k = intensity.coerceIn(0f, 1f)
        if (k <= 0.01f) return null
        val matrixValues: FloatArray? = when (rendererKey) {
            "lut_1998_film" -> floatArrayOf(
                1.10f, 0.04f, -0.02f, 0f, 14f,
                0.02f, 1.04f, 0.03f, 0f, 12f,
                -0.02f, 0.06f, 0.88f, 0f, 18f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_tokyo_night" -> floatArrayOf(
                1.08f, -0.04f, 0.16f, 0f, -8f,
                -0.05f, 0.96f, 0.12f, 0f, 2f,
                0.14f, 0.08f, 1.24f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_golden_hour" -> floatArrayOf(
                1.26f, 0.06f, -0.06f, 0f, 12f,
                0.04f, 1.08f, -0.04f, 0f, 6f,
                -0.08f, -0.04f, 0.78f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_matte_fade" -> floatArrayOf(
                0.86f, 0.04f, 0.02f, 0f, 28f,
                0.02f, 0.86f, 0.02f, 0f, 26f,
                0.02f, 0.04f, 0.84f, 0f, 30f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_forest_mood" -> floatArrayOf(
                0.88f, 0.06f, -0.04f, 0f, -4f,
                -0.02f, 1.12f, 0.02f, 0f, 4f,
                -0.04f, 0.04f, 0.90f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_rose_dream" -> floatArrayOf(
                1.18f, 0.05f, 0.08f, 0f, 16f,
                0.02f, 0.98f, 0.04f, 0f, 8f,
                0.06f, 0.02f, 1.08f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_bleach_bypass" -> floatArrayOf(
                0.78f, 0.42f, 0.14f, 0f, -26f,
                0.24f, 0.88f, 0.22f, 0f, -26f,
                0.18f, 0.40f, 0.76f, 0f, -22f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_desert_sand" -> floatArrayOf(
                1.18f, 0.10f, 0.0f, 0f, 16f,
                0.06f, 1.08f, -0.02f, 0f, 12f,
                -0.02f, -0.02f, 0.82f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_infrared_false" -> floatArrayOf(
                0.15f, 0.20f, 0.95f, 0f, 8f,
                0.10f, 0.85f, 0.15f, 0f, -4f,
                0.92f, 0.10f, 0.12f, 0f, 6f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_sepia_classic" -> floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_cross_process" -> floatArrayOf(
                1.18f, -0.08f, 0.04f, 0f, -10f,
                0.06f, 1.14f, -0.06f, 0f, 8f,
                -0.08f, 0.12f, 1.16f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_midnight_blue" -> floatArrayOf(
                0.62f, 0.06f, 0.08f, 0f, -14f,
                0.04f, 0.80f, 0.10f, 0f, -8f,
                0.10f, 0.18f, 1.18f, 0f, 12f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_autumn_amber" -> floatArrayOf(
                1.28f, 0.12f, -0.08f, 0f, 6f,
                0.04f, 0.94f, -0.06f, 0f, -2f,
                -0.10f, -0.06f, 0.72f, 0f, -10f,
                0f, 0f, 0f, 1f, 0f
            )
            "lut_black_gold" -> floatArrayOf(
                0.68f, 0.56f, 0.10f, 0f, -22f,
                0.52f, 0.54f, 0.08f, 0f, -24f,
                0.18f, 0.20f, 0.24f, 0f, -18f,
                0f, 0f, 0f, 1f, 0f
            )
            else -> null
        } ?: return null

        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        val mv = matrixValues ?: return null
        val blended = FloatArray(20) { i -> identity[i] + (mv[i] - identity[i]) * k }
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(blended)) }
        Canvas(out).drawBitmap(src, 0f, 0f, p)
        return out
    }
}
