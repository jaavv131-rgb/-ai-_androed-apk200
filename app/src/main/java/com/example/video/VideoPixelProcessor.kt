package com.example.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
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

    /**
     * Real bitmap mirror: mode 0 = horizontal (left -> right), 1 = vertical (top -> bottom),
     * 2 = quad kaleidoscope (top-left quadrant mirrored into all 4 quadrants).
     */
    fun applyMirror(src: Bitmap, mode: Int = 0): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = pixels.copyOf()
        val halfW = w / 2
        val halfH = h / 2
        when (mode) {
            1 -> {
                for (y in 0 until halfH) {
                    val srcRow = y * w
                    val dstRow = (h - 1 - y) * w
                    System.arraycopy(pixels, srcRow, out, dstRow, w)
                }
            }
            2 -> {
                for (y in 0 until halfH) {
                    val srcRow = y * w
                    val botRow = (h - 1 - y) * w
                    for (x in 0 until halfW) {
                        val c = pixels[srcRow + x]
                        val mx = w - 1 - x
                        out[srcRow + mx] = c
                        out[botRow + x] = c
                        out[botRow + mx] = c
                    }
                }
            }
            else -> {
                for (y in 0 until h) {
                    val row = y * w
                    for (x in 0 until halfW) {
                        out[row + (w - 1 - x)] = pixels[row + x]
                    }
                }
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real chromatic aberration / RGB channel split directly shifting Red and Blue pixels.
     */
    fun applyRgbSplit(src: Bitmap, shiftX: Int, shiftY: Int = 0, intensity: Float = 1f): Bitmap {
        val w = src.width
        val h = src.height
        val alphaMix = intensity.coerceIn(0f, 1f)
        if ((shiftX == 0 && shiftY == 0) || alphaMix <= 0.01f) return src
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        val inv = 1f - alphaMix
        for (y in 0 until h) {
            val row = y * w
            val ry = (y + shiftY).coerceIn(0, h - 1) * w
            val by = (y - shiftY).coerceIn(0, h - 1) * w
            for (x in 0 until w) {
                val orig = pixels[row + x]
                val a = (orig ushr 24) and 0xFF
                val g = (orig ushr 8) and 0xFF
                val rOrig = (orig ushr 16) and 0xFF
                val bOrig = orig and 0xFF
                val rx = (x + shiftX).coerceIn(0, w - 1)
                val bx = (x - shiftX).coerceIn(0, w - 1)
                val rShift = (pixels[ry + rx] ushr 16) and 0xFF
                val bShift = pixels[by + bx] and 0xFF
                val r = (rOrig * inv + rShift * alphaMix).roundToInt().coerceIn(0, 255)
                val b = (bOrig * inv + bShift * alphaMix).roundToInt().coerceIn(0, 255)
                out[row + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real deterministic pixelation / mosaic via block-center sampling (fast on mid-range CPUs).
     */
    fun applyPixelMosaic(src: Bitmap, blockSize: Int): Bitmap {
        val bs = blockSize.coerceIn(2, 64)
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        var by = 0
        while (by < h) {
            val sy = (by + bs / 2).coerceAtMost(h - 1)
            val yEnd = (by + bs).coerceAtMost(h)
            var bx = 0
            while (bx < w) {
                val sx = (bx + bs / 2).coerceAtMost(w - 1)
                val sample = pixels[sy * w + sx]
                val xEnd = (bx + bs).coerceAtMost(w)
                for (y in by until yEnd) {
                    val row = y * w
                    for (x in bx until xEnd) {
                        out[row + x] = sample
                    }
                }
                bx += bs
            }
            by += bs
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real Sobel edge detector rendering glowing neon edges (or dark ink sketch when [invertToSketch]).
     */
    fun applyNeonEdges(
        src: Bitmap,
        tintColor: Int,
        intensity: Float = 0.85f,
        backgroundDim: Float = 0.30f,
        invertToSketch: Boolean = false
    ): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = IntArray(w * h)
        for (i in pixels.indices) {
            val px = pixels[i]
            luma[i] = ((px ushr 16 and 0xFF) * 77 + (px ushr 8 and 0xFF) * 150 + (px and 0xFF) * 29) ushr 8
        }
        val tr = Color.red(tintColor)
        val tg = Color.green(tintColor)
        val tb = Color.blue(tintColor)
        val strength = intensity.coerceIn(0.05f, 1f)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val ym = (y - 1).coerceAtLeast(0) * w
            val y0 = y * w
            val yp = (y + 1).coerceAtMost(h - 1) * w
            for (x in 0 until w) {
                val xm = (x - 1).coerceAtLeast(0)
                val xp = (x + 1).coerceAtMost(w - 1)
                val gx = -luma[ym + xm] + luma[ym + xp] - 2 * luma[y0 + xm] + 2 * luma[y0 + xp] - luma[yp + xm] + luma[yp + xp]
                val gy = -luma[ym + xm] - 2 * luma[ym + x] - luma[ym + xp] + luma[yp + xm] + 2 * luma[yp + x] + luma[yp + xp]
                val mag = ((abs(gx) + abs(gy)) * strength * 0.55f).coerceIn(0f, 255f) / 255f
                val orig = pixels[y0 + x]
                val a = (orig ushr 24) and 0xFF
                val r: Int
                val g: Int
                val b: Int
                if (invertToSketch) {
                    val ink = (1f - mag * 0.92f).coerceIn(0.05f, 1f)
                    val paper = 242f * ink
                    r = (((orig ushr 16 and 0xFF) * (1f - strength)) + paper * strength).roundToInt().coerceIn(0, 255)
                    g = (((orig ushr 8 and 0xFF) * (1f - strength)) + paper * strength).roundToInt().coerceIn(0, 255)
                    b = (((orig and 0xFF) * (1f - strength)) + paper * strength).roundToInt().coerceIn(0, 255)
                } else {
                    r = ((orig ushr 16 and 0xFF) * backgroundDim + tr * mag).roundToInt().coerceIn(0, 255)
                    g = ((orig ushr 8 and 0xFF) * backgroundDim + tg * mag).roundToInt().coerceIn(0, 255)
                    b = ((orig and 0xFF) * backgroundDim + tb * mag).roundToInt().coerceIn(0, 255)
                }
                out[y0 + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real cartoon / anime posterization + dark ink outline on edges.
     */
    fun applyCartoonQuantize(src: Bitmap, levels: Int = 5, intensity: Float = 0.85f): Bitmap {
        val w = src.width
        val h = src.height
        val lv = levels.coerceIn(2, 12).toFloat()
        val mix = intensity.coerceIn(0.1f, 1f)
        val inv = 1f - mix
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            val nextRow = (y + 1).coerceAtMost(h - 1) * w
            for (x in 0 until w) {
                val px = pixels[row + x]
                val a = (px ushr 24) and 0xFF
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val qr = ((((r / 255f) * lv).roundToInt() / lv) * 255f).roundToInt().coerceIn(0, 255)
                val qg = ((((g / 255f) * lv).roundToInt() / lv) * 255f).roundToInt().coerceIn(0, 255)
                val qb = ((((b / 255f) * lv).roundToInt() / lv) * 255f).roundToInt().coerceIn(0, 255)
                val right = pixels[row + (x + 1).coerceAtMost(w - 1)]
                val down = pixels[nextRow + x]
                val diff = abs(quickLuma(px) - quickLuma(right)) + abs(quickLuma(px) - quickLuma(down))
                val edgeDark = if (diff > 42f) (1f - 0.72f * mix) else 1f
                val fr = ((r * inv + qr * mix) * edgeDark).roundToInt().coerceIn(0, 255)
                val fg = ((g * inv + qg * mix) * edgeDark).roundToInt().coerceIn(0, 255)
                val fb = ((b * inv + qb * mix) * edgeDark).roundToInt().coerceIn(0, 255)
                out[row + x] = (a shl 24) or (fr shl 16) or (fg shl 8) or fb
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real bottom water/glass reflection with horizontal sine ripple and fade mask.
     */
    fun applyWaterReflection(src: Bitmap, intensity: Float = 0.8f, timeSec: Float = 0f, ripple: Boolean = true): Bitmap {
        val w = src.width
        val h = src.height
        val horizon = (h * 0.58f).roundToInt().coerceIn(1, h - 1)
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = pixels.copyOf()
        val strength = intensity.coerceIn(0.1f, 1f)
        val reflH = (h - horizon).coerceAtLeast(1)
        for (y in horizon until h) {
            val depth = (y - horizon).toFloat() / reflH
            val srcY = (horizon - (y - horizon)).coerceIn(0, horizon - 1)
            val waveShift = if (ripple) (sin(depth * 26f + timeSec * 5.5f) * w * 0.018f * (0.3f + depth)).roundToInt() else 0
            val blend = ((1f - depth * 0.42f) * strength * 0.78f).coerceIn(0.05f, 0.88f)
            val inv = 1f - blend
            val dstRow = y * w
            val srcRow = srcY * w
            for (x in 0 until w) {
                val sx = (x + waveShift).coerceIn(0, w - 1)
                val refPx = pixels[srcRow + sx]
                val basePx = pixels[dstRow + x]
                val a = (basePx ushr 24) and 0xFF
                val r = (((basePx ushr 16 and 0xFF) * inv + (refPx ushr 16 and 0xFF) * blend) * 0.88f).roundToInt().coerceIn(0, 255)
                val g = (((basePx ushr 8 and 0xFF) * inv + (refPx ushr 8 and 0xFF) * blend) * 0.94f).roundToInt().coerceIn(0, 255)
                val b = (((basePx and 0xFF) * inv + (refPx and 0xFF) * blend) * 1.04f).roundToInt().coerceIn(0, 255)
                out[dstRow + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real duotone gradient map or 5-stop thermal infrared heat camera color remap.
     */
    fun applyDuotoneOrThermal(
        src: Bitmap,
        darkColor: Int,
        lightColor: Int,
        intensity: Float = 0.85f,
        thermal: Boolean = false
    ): Bitmap {
        val w = src.width
        val h = src.height
        val mix = intensity.coerceIn(0.05f, 1f)
        val inv = 1f - mix
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val dr = Color.red(darkColor)
        val dg = Color.green(darkColor)
        val db = Color.blue(darkColor)
        val lr = Color.red(lightColor)
        val lg = Color.green(lightColor)
        val lb = Color.blue(lightColor)
        val out = IntArray(w * h)
        for (i in pixels.indices) {
            val px = pixels[i]
            val a = (px ushr 24) and 0xFF
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val t = (quickLuma(px) / 255f).coerceIn(0f, 1f)
            val mr: Int
            val mg: Int
            val mb: Int
            if (thermal) {
                when {
                    t < 0.25f -> { val k = t / 0.25f; mr = (20 * (1 - k)).roundToInt(); mg = (255 * k).roundToInt(); mb = (140 + 115 * k).roundToInt() }
                    t < 0.50f -> { val k = (t - 0.25f) / 0.25f; mr = 0; mg = 255; mb = (255 * (1 - k)).roundToInt() }
                    t < 0.75f -> { val k = (t - 0.50f) / 0.25f; mr = (255 * k).roundToInt(); mg = 255; mb = 0 }
                    else -> { val k = (t - 0.75f) / 0.25f; mr = 255; mg = (255 * (1 - k)).roundToInt(); mb = (40 * k).roundToInt() }
                }
            } else {
                mr = (dr + (lr - dr) * t).roundToInt()
                mg = (dg + (lg - dg) * t).roundToInt()
                mb = (db + (lb - db) * t).roundToInt()
            }
            out[i] = (a shl 24) or
                ((r * inv + mr * mix).roundToInt().coerceIn(0, 255) shl 16) or
                ((g * inv + mg * mix).roundToInt().coerceIn(0, 255) shl 8) or
                (b * inv + mb * mix).roundToInt().coerceIn(0, 255)
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real multi-tap directional motion blur along ([dx], [dy]).
     */
    fun applyMotionBlur(src: Bitmap, dx: Float, dy: Float, taps: Int = 5): Bitmap {
        val count = taps.coerceIn(3, 9)
        if (abs(dx) < 0.5f && abs(dy) < 0.5f) return src
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        val half = (count - 1) / 2f
        val offsetsX = IntArray(count) { i -> ((i - half) * dx / half.coerceAtLeast(1f)).roundToInt() }
        val offsetsY = IntArray(count) { i -> ((i - half) * dy / half.coerceAtLeast(1f)).roundToInt() }
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var sr = 0; var sg = 0; var sb = 0; var sa = 0
                for (k in 0 until count) {
                    val sx = (x + offsetsX[k]).coerceIn(0, w - 1)
                    val sy = (y + offsetsY[k]).coerceIn(0, h - 1)
                    val p = pixels[sy * w + sx]
                    sa += (p ushr 24) and 0xFF
                    sr += (p ushr 16) and 0xFF
                    sg += (p ushr 8) and 0xFF
                    sb += p and 0xFF
                }
                out[row + x] = ((sa / count) shl 24) or ((sr / count) shl 16) or ((sg / count) shl 8) or (sb / count)
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real glowing silhouette aura computed from local smart-border foreground segmentation.
     */
    fun applyBodyAura(src: Bitmap, tintColor: Int, intensity: Float = 0.85f): Bitmap {
        val w = src.width
        val h = src.height
        val cut = applySmartBorderCutout(src, BackgroundCutoutSettings(mode = CutoutMode.SMART_BORDER, sensitivity = 0.30f, feather = 0.14f))
        val srcPx = IntArray(w * h)
        val cutPx = IntArray(w * h)
        src.getPixels(srcPx, 0, w, 0, 0, w, h)
        cut.getPixels(cutPx, 0, w, 0, 0, w, h)
        if (cut !== src) cut.recycle()
        val tr = Color.red(tintColor)
        val tg = Color.green(tintColor)
        val tb = Color.blue(tintColor)
        val strength = intensity.coerceIn(0.1f, 1f)
        val radius = (minOf(w, h) / 48).coerceIn(2, 6)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val orig = srcPx[row + x]
                val aCenter = (cutPx[row + x] ushr 24) and 0xFF
                if (aCenter < 180) {
                    var nearFg = 0
                    val y0 = (y - radius).coerceAtLeast(0)
                    val y1 = (y + radius).coerceAtMost(h - 1)
                    val x0 = (x - radius).coerceAtLeast(0)
                    val x1 = (x + radius).coerceAtMost(w - 1)
                    var stepY = y0
                    while (stepY <= y1 && nearFg == 0) {
                        var stepX = x0
                        while (stepX <= x1) {
                            if (((cutPx[stepY * w + stepX] ushr 24) and 0xFF) >= 180) { nearFg = 1; break }
                            stepX += 2
                        }
                        stepY += 2
                    }
                    if (nearFg == 1) {
                        val blend = 0.72f * strength
                        val inv = 1f - blend
                        val r = ((orig ushr 16 and 0xFF) * inv + tr * blend).roundToInt().coerceIn(0, 255)
                        val g = ((orig ushr 8 and 0xFF) * inv + tg * blend).roundToInt().coerceIn(0, 255)
                        val b = ((orig and 0xFF) * inv + tb * blend).roundToInt().coerceIn(0, 255)
                        out[row + x] = (orig and -0x1000000) or (r shl 16) or (g shl 8) or b
                        continue
                    }
                }
                out[row + x] = orig
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real per-pixel / ColorMatrix grading for LUT filters, brighten/darken, vintage sepia, and AI auto-enhance.
     */
    fun applyColorGradeFilter(
        src: Bitmap,
        rendererKey: String,
        intensity: Float,
        tintColor: Int,
        progress: Float = 0.5f
    ): Bitmap {
        val k = intensity.coerceIn(0f, 1f)
        if (k <= 0.01f) return src
        val cm = ColorMatrix()
        var sat = 1f
        var contrast = 1f
        var brightness = 0f
        var rMul = 1f
        var gMul = 1f
        var bMul = 1f
        when (rendererKey) {
            "lut_noir_bw" -> { sat = 1f - k; contrast = 1f + 0.34f * k }
            "lut_teal_orange" -> { sat = 1f + 0.14f * k; contrast = 1f + 0.18f * k; rMul = 1f + 0.12f * k; bMul = 1f + 0.08f * k }
            "lut_damascus_gold" -> { sat = 1f + 0.18f * k; rMul = 1f + 0.22f * k; gMul = 1f + 0.10f * k; bMul = 1f - 0.16f * k; brightness = 0.04f * k }
            "lut_cyber_emerald" -> { sat = 1f + 0.24f * k; contrast = 1f + 0.20f * k; rMul = 1f - 0.14f * k; gMul = 1f + 0.18f * k; bMul = 1f + 0.12f * k }
            "lut_vivid" -> { sat = 1f + 0.42f * k; contrast = 1f + 0.18f * k; brightness = 0.03f * k }
            "lut_vintage_warm", "fx_vintage_sepia_scratch" -> { sat = 1f - 0.55f * k; rMul = 1f + 0.20f * k; gMul = 1f + 0.06f * k; bMul = 1f - 0.24f * k; contrast = 1f - 0.08f * k }
            "lut_cool_cinema", "fx_ice_crystal" -> { sat = 1f - 0.10f * k; contrast = 1f + 0.22f * k; rMul = 1f - 0.14f * k; gMul = 1f + 0.04f * k; bMul = 1f + 0.22f * k }
            "lut_pastel" -> { sat = 1f - 0.25f * k; contrast = 1f - 0.14f * k; brightness = 0.10f * k }
            "dir_brighten" -> { brightness = 0.48f * k * progress.coerceIn(0f, 1f) }
            "dir_darken" -> { brightness = -0.52f * k * progress.coerceIn(0f, 1f) }
            "vfx_ai_enhance" -> {
                val g = analyzeAutoEnhance(src)
                sat = 1f + (g.saturation - 1f) * k
                contrast = 1f + (g.contrast - 1f) * k
                brightness = g.brightness * k
            }
            "lut_custom_tint" -> {
                rMul = 1f + ((Color.red(tintColor) / 128f) - 1f) * 0.25f * k
                gMul = 1f + ((Color.green(tintColor) / 128f) - 1f) * 0.25f * k
                bMul = 1f + ((Color.blue(tintColor) / 128f) - 1f) * 0.25f * k
            }
            else -> return src
        }
        cm.setSaturation(sat.coerceIn(0f, 2.5f))
        val c = contrast.coerceIn(0.4f, 2.4f)
        val t = (1f - c) * 128f + brightness * 255f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c * rMul, 0f, 0f, 0f, t,
                    0f, c * gMul, 0f, 0f, t,
                    0f, 0f, c * bMul, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
        Canvas(out).drawBitmap(src, 0f, 0f, p)
        return out
    }

    private fun quickLuma(px: Int): Float =
        0.299f * ((px ushr 16) and 0xFF) + 0.587f * ((px ushr 8) and 0xFF) + 0.114f * (px and 0xFF)

    private fun rgbToY(r: Int, g: Int, b: Int): Float = 0.299f * r + 0.587f * g + 0.114f * b
    private fun rgbToCb(r: Int, g: Int, b: Int): Float = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
    private fun rgbToCr(r: Int, g: Int, b: Int): Float = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
}
