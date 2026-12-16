package com.example.video

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin / Android Bitmap offline image processing utilities powering:
 * - Chroma Key (YCbCr distance + feather + spill suppression)
 * - Smart Border Auto-Cutout (offline edge-color sampling + adaptive keying)
 * - Portrait Retouch / Beauty (skin-tone-selective box smoothing + lift + glow)
 * - Masking geometric paths (Split, Filmstrip, Circle, Rectangle, Heart, Star, Diamond)
 * - Auto-Enhance histogram analysis (percentile exposure/contrast/saturation balance)
 * - Fast separable box blur (for Canvas Blur background)
 * - 1D projection cross-correlation for real 2D frame stabilization
 */
object VideoPixelProcessor {

    fun applyChromaKey(src: Bitmap, settings: ChromaKeySettings): Bitmap {
        if (!settings.enabled) return src
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val keyColor = settings.keyColorHex.toInt()
        val kr = Color.red(keyColor)
        val kg = Color.green(keyColor)
        val kb = Color.blue(keyColor)
        val keyCb = rgbToCb(kr, kg, kb)
        val keyCr = rgbToCr(kr, kg, kb)
        val keyY = rgbToY(kr, kg, kb)

        val threshold = (settings.intensity.coerceIn(0.05f, 0.95f) * 115f)
        val featherBand = (settings.feather.coerceIn(0.02f, 0.55f) * 85f).coerceAtLeast(4f)
        val shadowTol = (settings.shadow.coerceIn(0f, 0.65f) * 90f)
        val spillStrength = settings.shadow.coerceIn(0f, 1f) * 0.55f + 0.15f

        for (i in pixels.indices) {
            val px = pixels[i]
            val a = (px ushr 24) and 0xFF
            if (a == 0) continue
            var r = (px ushr 16) and 0xFF
            var g = (px ushr 8) and 0xFF
            var b = px and 0xFF

            val cb = rgbToCb(r, g, b)
            val cr = rgbToCr(r, g, b)
            val y = rgbToY(r, g, b)
            val dCb = cb - keyCb
            val dCr = cr - keyCr
            val chromaDist = sqrt(dCb * dCb + dCr * dCr)
            // Slightly penalize extreme luma divergence unless shadow tolerance is high
            val lumaPenalty = (abs(y - keyY) - shadowTol).coerceAtLeast(0f) * 0.18f
            val dist = chromaDist + lumaPenalty

            if (dist <= threshold) {
                pixels[i] = (r shl 16) or (g shl 8) or b
            } else if (dist < threshold + featherBand) {
                val factor = ((dist - threshold) / featherBand).coerceIn(0f, 1f)
                val newA = (a * factor).roundToInt().coerceIn(0, 255)
                // Spill suppression toward neutral luma on keyed fringe
                val spill = (1f - factor) * spillStrength
                val gray = y.roundToInt().coerceIn(0, 255)
                r = (r + (gray - r) * spill).roundToInt().coerceIn(0, 255)
                g = (g + (gray - g) * spill).roundToInt().coerceIn(0, 255)
                b = (b + (gray - b) * spill).roundToInt().coerceIn(0, 255)
                pixels[i] = (newA shl 24) or (r shl 16) or (g shl 8) or b
            } else if (kg > kr + 25 && kg > kb + 25) {
                // Mild green-spill clamp when keying green screen
                val maxRb = maxOf(r, b)
                if (g > maxRb + 20) {
                    g = (g - (g - maxRb) * spillStrength * 0.35f).roundToInt().coerceIn(0, 255)
                    pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Offline Smart Border Cutout: samples the outer frame border to estimate the dominant
     * backdrop color and keys connected border-like regions with soft edge feathering.
     */
    fun applySmartBorderCutout(src: Bitmap, settings: BackgroundCutoutSettings): Bitmap {
        if (settings.mode != CutoutMode.SMART_BORDER) return src
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        val stepX = (w / 24).coerceAtLeast(1)
        val stepY = (h / 24).coerceAtLeast(1)
        for (x in 0 until w step stepX) {
            val top = pixels[x]
            val bot = pixels[(h - 1) * w + x]
            rSum += ((top ushr 16) and 0xFF) + ((bot ushr 16) and 0xFF)
            gSum += ((top ushr 8) and 0xFF) + ((bot ushr 8) and 0xFF)
            bSum += (top and 0xFF) + (bot and 0xFF)
            count += 2
        }
        for (y in 0 until h step stepY) {
            val left = pixels[y * w]
            val right = pixels[y * w + (w - 1)]
            rSum += ((left ushr 16) and 0xFF) + ((right ushr 16) and 0xFF)
            gSum += ((left ushr 8) and 0xFF) + ((right ushr 8) and 0xFF)
            bSum += (left and 0xFF) + (right and 0xFF)
            count += 2
        }
        val bgR = (rSum / count.coerceAtLeast(1L)).toInt()
        val bgG = (gSum / count.coerceAtLeast(1L)).toInt()
        val bgB = (bSum / count.coerceAtLeast(1L)).toInt()

        val tol = settings.sensitivity.coerceIn(0.08f, 0.85f) * 185f
        val feather = (settings.feather.coerceIn(0.04f, 0.5f) * 90f).coerceAtLeast(6f)
        val maxDist = tol + feather

        // BFS from frame borders so interior objects sharing the same color as the backdrop stay preserved
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0
        fun enqueueIfBg(idx: Int) {
            if (visited[idx]) return
            val px = pixels[idx]
            val dr = ((px ushr 16) and 0xFF) - bgR
            val dg = ((px ushr 8) and 0xFF) - bgG
            val db = (px and 0xFF) - bgB
            val dist = sqrt((dr * dr + dg * dg + db * db).toFloat())
            if (dist <= maxDist) {
                visited[idx] = true
                queue[tail++] = idx
            }
        }
        for (x in 0 until w) {
            enqueueIfBg(x)
            enqueueIfBg((h - 1) * w + x)
        }
        for (y in 0 until h) {
            enqueueIfBg(y * w)
            enqueueIfBg(y * w + (w - 1))
        }
        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w
            val y = idx / w
            if (x > 0) enqueueIfBg(idx - 1)
            if (x < w - 1) enqueueIfBg(idx + 1)
            if (y > 0) enqueueIfBg(idx - w)
            if (y < h - 1) enqueueIfBg(idx + w)
        }

        for (i in pixels.indices) {
            if (!visited[i]) continue
            val px = pixels[i]
            val a = (px ushr 24) and 0xFF
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val dr = r - bgR
            val dg = g - bgG
            val db = b - bgB
            val dist = sqrt((dr * dr + dg * dg + db * db).toFloat())
            val factor = if (dist <= tol) 0f else ((dist - tol) / feather).coerceIn(0f, 1f)
            val newA = (a * factor).roundToInt().coerceIn(0, 255)
            pixels[i] = (newA shl 24) or (r shl 16) or (g shl 8) or b
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Skin-tone-selective portrait retouch (smoothing + brightening + warm glow).
     * Operates offline using YCbCr skin gamut detection and a downscaled blurred blend.
     */
    fun applyBeautyRetouch(src: Bitmap, beauty: BeautySettings): Bitmap {
        if (!beauty.isActive) return src
        val w = src.width
        val h = src.height
        val smooth = beauty.smoothness.coerceIn(0f, 1f)
        val brighten = beauty.brighten.coerceIn(0f, 1f)
        val warm = beauty.warmGlow.coerceIn(0f, 1f)
        val rosy = beauty.rosy.coerceIn(0f, 1f)

        val blurred = if (smooth > 0.02f) applySoftBlur(src, radius = (2 + (smooth * 5).roundToInt())) else src
        val origPx = IntArray(w * h)
        val blurPx = IntArray(w * h)
        src.getPixels(origPx, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPx, 0, w, 0, 0, w, h)

        for (i in origPx.indices) {
            val px = origPx[i]
            val a = (px ushr 24) and 0xFF
            var r = (px ushr 16) and 0xFF
            var g = (px ushr 8) and 0xFF
            var b = px and 0xFF

            val cb = rgbToCb(r, g, b)
            val cr = rgbToCr(r, g, b)
            val inSkin = cb in 74f..132f && cr in 130f..178f && r > g && r > b
            if (inSkin) {
                val bp = blurPx[i]
                val br = (bp ushr 16) and 0xFF
                val bg = (bp ushr 8) and 0xFF
                val bb = bp and 0xFF
                // Edge-preserving weight: smooth small blemishes, preserve eyes/lips edges
                val diff = (abs(r - br) + abs(g - bg) + abs(b - bb)) / 3f
                val edgeKeep = (1f - (diff / 42f)).coerceIn(0f, 1f)
                val blend = smooth * edgeKeep * 0.78f
                r = (r + (br - r) * blend).roundToInt()
                g = (g + (bg - g) * blend).roundToInt()
                b = (b + (bb - b) * blend).roundToInt()

                r += (brighten * 22f + warm * 12f + rosy * 14f).roundToInt()
                g += (brighten * 20f + warm * 6f - rosy * 2f).roundToInt()
                b += (brighten * 18f - warm * 10f).roundToInt()
            } else if (brighten > 0.01f || warm > 0.01f) {
                // Very subtle cohesive global lift so skin doesn't look detached
                r += (brighten * 8f + warm * 6f).roundToInt()
                g += (brighten * 7f + warm * 3f).roundToInt()
                b += (brighten * 6f - warm * 4f).roundToInt()
            }

            origPx[i] = (a shl 24) or
                (r.coerceIn(0, 255) shl 16) or
                (g.coerceIn(0, 255) shl 8) or
                b.coerceIn(0, 255)
        }
        if (blurred !== src) blurred.recycle()
        return Bitmap.createBitmap(origPx, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applySoftBlur(src: Bitmap, radius: Int): Bitmap {
        val r = radius.coerceIn(1, 14)
        val w = src.width
        val h = src.height
        val scale = if (maxOf(w, h) > 220) 2 else 1
        val sw = (w / scale).coerceAtLeast(4)
        val sh = (h / scale).coerceAtLeast(4)
        val small = if (scale > 1) Bitmap.createScaledBitmap(src, sw, sh, true) else src
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        val tmp = IntArray(sw * sh)
        val sr = (r / scale).coerceAtLeast(1)
        val div = sr * 2 + 1

        // Horizontal pass
        for (y in 0 until sh) {
            val row = y * sw
            var aS = 0; var rS = 0; var gS = 0; var bS = 0
            for (k in -sr..sr) {
                val c = px[row + k.coerceIn(0, sw - 1)]
                aS += (c ushr 24) and 0xFF; rS += (c ushr 16) and 0xFF; gS += (c ushr 8) and 0xFF; bS += c and 0xFF
            }
            for (x in 0 until sw) {
                tmp[row + x] = ((aS / div) shl 24) or ((rS / div) shl 16) or ((gS / div) shl 8) or (bS / div)
                val outC = px[row + (x - sr).coerceIn(0, sw - 1)]
                val inC = px[row + (x + sr + 1).coerceIn(0, sw - 1)]
                aS += ((inC ushr 24) and 0xFF) - ((outC ushr 24) and 0xFF)
                rS += ((inC ushr 16) and 0xFF) - ((outC ushr 16) and 0xFF)
                gS += ((inC ushr 8) and 0xFF) - ((outC ushr 8) and 0xFF)
                bS += (inC and 0xFF) - (outC and 0xFF)
            }
        }
        // Vertical pass
        for (x in 0 until sw) {
            var aS = 0; var rS = 0; var gS = 0; var bS = 0
            for (k in -sr..sr) {
                val c = tmp[k.coerceIn(0, sh - 1) * sw + x]
                aS += (c ushr 24) and 0xFF; rS += (c ushr 16) and 0xFF; gS += (c ushr 8) and 0xFF; bS += c and 0xFF
            }
            for (y in 0 until sh) {
                px[y * sw + x] = ((aS / div) shl 24) or ((rS / div) shl 16) or ((gS / div) shl 8) or (bS / div)
                val outC = tmp[(y - sr).coerceIn(0, sh - 1) * sw + x]
                val inC = tmp[(y + sr + 1).coerceIn(0, sh - 1) * sw + x]
                aS += ((inC ushr 24) and 0xFF) - ((outC ushr 24) and 0xFF)
                rS += ((inC ushr 16) and 0xFF) - ((outC ushr 16) and 0xFF)
                gS += ((inC ushr 8) and 0xFF) - ((outC ushr 8) and 0xFF)
                bS += (inC and 0xFF) - (outC and 0xFF)
            }
        }
        if (small !== src) small.recycle()
        val outSmall = Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888)
        return if (scale > 1) {
            val up = Bitmap.createScaledBitmap(outSmall, w, h, true)
            outSmall.recycle()
            up
        } else outSmall
    }

    fun buildMaskPath(shape: MaskShapeType, cx: Float, cy: Float, halfW: Float, halfH: Float): Path {
        val path = Path()
        val hw = halfW.coerceAtLeast(8f)
        val hh = halfH.coerceAtLeast(8f)
        when (shape) {
            MaskShapeType.NONE -> Unit
            MaskShapeType.SPLIT -> {
                path.addRect(cx - hw * 4f, cy - hh * 4f, cx, cy + hh * 4f, Path.Direction.CW)
            }
            MaskShapeType.FILMSTRIP -> {
                val bandH = hh * 0.55f
                path.addRoundRect(
                    RectF(cx - hw * 2.5f, cy - bandH, cx + hw * 2.5f, cy + bandH),
                    12f, 12f, Path.Direction.CW
                )
            }
            MaskShapeType.CIRCLE -> {
                path.addOval(RectF(cx - hw, cy - hh, cx + hw, cy + hh), Path.Direction.CW)
            }
            MaskShapeType.RECTANGLE -> {
                val corner = minOf(hw, hh) * 0.14f
                path.addRoundRect(RectF(cx - hw, cy - hh, cx + hw, cy + hh), corner, corner, Path.Direction.CW)
            }
            MaskShapeType.DIAMOND -> {
                path.moveTo(cx, cy - hh)
                path.lineTo(cx + hw, cy)
                path.lineTo(cx, cy + hh)
                path.lineTo(cx - hw, cy)
                path.close()
            }
            MaskShapeType.STAR -> {
                val points = 5
                val outerR = minOf(hw, hh)
                val innerR = outerR * 0.44f
                for (i in 0 until points * 2) {
                    val angle = -PI / 2.0 + i * PI / points
                    val r = if (i % 2 == 0) outerR else innerR
                    val px = cx + (cos(angle) * r * (hw / outerR)).toFloat()
                    val py = cy + (sin(angle) * r * (hh / outerR)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
            MaskShapeType.HEART -> {
                val topY = cy - hh * 0.35f
                path.moveTo(cx, cy + hh * 0.85f)
                path.cubicTo(cx - hw * 1.15f, cy + hh * 0.25f, cx - hw * 0.95f, topY - hh * 0.65f, cx, topY + hh * 0.05f)
                path.cubicTo(cx + hw * 0.95f, topY - hh * 0.65f, cx + hw * 1.15f, cy + hh * 0.25f, cx, cy + hh * 0.85f)
                path.close()
            }
        }
        return path
    }

    /**
     * Computes real histogram percentiles to auto-enhance exposure, contrast, and saturation.
     */
    fun analyzeAutoEnhance(src: Bitmap, existing: ColorGradingSettings = ColorGradingSettings()): ColorGradingSettings {
        val sample = if (src.width > 96 || src.height > 96) {
            Bitmap.createScaledBitmap(src, 96, 96, true)
        } else src
        val pixels = IntArray(sample.width * sample.height)
        sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
        val hist = IntArray(256)
        var satSum = 0.0
        var lumaSum = 0.0
        val hsv = FloatArray(3)
        for (px in pixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val y = rgbToY(r, g, b).roundToInt().coerceIn(0, 255)
            hist[y]++
            lumaSum += y
            Color.RGBToHSV(r, g, b, hsv)
            satSum += hsv[1]
        }
        if (sample !== src) sample.recycle()

        val n = pixels.size.coerceAtLeast(1)
        val p5 = percentile(hist, n, 0.05)
        val p95 = percentile(hist, n, 0.95)
        val meanY = (lumaSum / n) / 255.0
        val meanSat = satSum / n
        val dynamicRange = ((p95 - p5) / 255.0).coerceAtLeast(0.08)

        val targetContrast = (0.78 / dynamicRange).toFloat().coerceIn(0.95f, 1.38f)
        val targetBrightness = ((0.50 - meanY) * 0.45).toFloat().coerceIn(-0.18f, 0.22f)
        val targetSat = if (meanSat < 0.35) (1.0f + ((0.35 - meanSat) * 0.85).toFloat()).coerceIn(1.05f, 1.35f) else 1.06f
        val targetShadows = if (p5 < 24) 0.14f else 0.04f
        val targetHighlights = if (p95 > 235) -0.10f else 0.04f

        return existing.copy(
            brightness = targetBrightness,
            contrast = targetContrast,
            saturation = targetSat,
            shadows = targetShadows,
            highlights = targetHighlights,
            sharpen = 0.22f
        )
    }

    /**
     * Estimates normalized 2D translation shift (dxNorm, dyNorm) from [prev] to [curr]
     * using fast 1D horizontal/vertical luminance projection cross-correlation.
     */
    fun estimateFrameShift(prev: Bitmap, curr: Bitmap, maxShiftPx: Int = 8): Pair<Float, Float> {
        val sw = 64
        val sh = 36
        val pSmall = Bitmap.createScaledBitmap(prev, sw, sh, true)
        val cSmall = Bitmap.createScaledBitmap(curr, sw, sh, true)
        val pPx = IntArray(sw * sh)
        val cPx = IntArray(sw * sh)
        pSmall.getPixels(pPx, 0, sw, 0, 0, sw, sh)
        cSmall.getPixels(cPx, 0, sw, 0, 0, sw, sh)
        if (pSmall !== prev) pSmall.recycle()
        if (cSmall !== curr) cSmall.recycle()

        val pProjX = FloatArray(sw)
        val cProjX = FloatArray(sw)
        val pProjY = FloatArray(sh)
        val cProjY = FloatArray(sh)
        for (y in 0 until sh) {
            val row = y * sw
            for (x in 0 until sw) {
                val py = quickLuma(pPx[row + x])
                val cy = quickLuma(cPx[row + x])
                pProjX[x] += py
                cProjX[x] += cy
                pProjY[y] += py
                cProjY[y] += cy
            }
        }
        val dx = bestShift1D(pProjX, cProjX, maxShiftPx.coerceAtMost(sw / 4))
        val dy = bestShift1D(pProjY, cProjY, maxShiftPx.coerceAtMost(sh / 4))
        return (dx.toFloat() / sw.toFloat()) to (dy.toFloat() / sh.toFloat())
    }

    private fun bestShift1D(a: FloatArray, b: FloatArray, maxShift: Int): Int {
        var best = 0
        var bestErr = Float.MAX_VALUE
        val n = a.size
        for (s in -maxShift..maxShift) {
            var err = 0f
            var count = 0
            for (i in 0 until n) {
                val j = i + s
                if (j in 0 until n) {
                    err += abs(a[i] - b[j])
                    count++
                }
            }
            val normErr = if (count > 0) err / count else Float.MAX_VALUE
            if (normErr < bestErr) {
                bestErr = normErr
                best = s
            }
        }
        return best
    }

    private fun percentile(hist: IntArray, total: Int, p: Double): Int {
        val target = (total * p).toInt()
        var acc = 0
        for (i in hist.indices) {
            acc += hist[i]
            if (acc >= target) return i
        }
        return 255
    }

    private fun quickLuma(px: Int): Float =
        0.299f * ((px ushr 16) and 0xFF) + 0.587f * ((px ushr 8) and 0xFF) + 0.114f * (px and 0xFF)

    private fun rgbToY(r: Int, g: Int, b: Int): Float = 0.299f * r + 0.587f * g + 0.114f * b
    private fun rgbToCb(r: Int, g: Int, b: Int): Float = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
    private fun rgbToCr(r: Int, g: Int, b: Int): Float = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
}
