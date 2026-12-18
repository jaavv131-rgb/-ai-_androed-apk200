package com.example.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * On-device slow-motion frame interpolation for sub-1.0x playback & export.
 * Supports fast linear frame blending and block-matching optical-flow motion-compensated
 * interpolation with bounded memory footprint.
 */
object VideoSlowMoInterpolator {
    private const val MAX_FLOW_EDGE = 240
    private const val BLOCK_SIZE = 12
    private const val SEARCH_RADIUS = 10

    fun interpolate(
        frameA: Bitmap,
        frameB: Bitmap,
        alpha: Float,
        mode: SlowMoInterpolationMode
    ): Bitmap {
        val t = alpha.coerceIn(0f, 1f)
        if (t <= 0.02f) return frameA.copy(Bitmap.Config.ARGB_8888, false)
        if (t >= 0.98f) return frameB.copy(Bitmap.Config.ARGB_8888, false)
        return when (mode) {
            SlowMoInterpolationMode.NONE -> frameA.copy(Bitmap.Config.ARGB_8888, false)
            SlowMoInterpolationMode.FRAME_BLEND -> blendFrames(frameA, frameB, t)
            SlowMoInterpolationMode.OPTICAL_FLOW -> interpolateOpticalFlow(frameA, frameB, t)
        }
    }

    fun blendFrames(frameA: Bitmap, frameB: Bitmap, alpha: Float): Bitmap {
        val t = alpha.coerceIn(0f, 1f)
        val invT = 1f - t
        val w = frameA.width.coerceAtLeast(1)
        val h = frameA.height.coerceAtLeast(1)
        val bScaled = if (frameB.width == w && frameB.height == h) frameB
        else Bitmap.createScaledBitmap(frameB, w, h, true)
        val pixA = IntArray(w * h)
        val pixB = IntArray(w * h)
        val outPix = IntArray(w * h)
        frameA.getPixels(pixA, 0, w, 0, 0, w, h)
        bScaled.getPixels(pixB, 0, w, 0, 0, w, h)
        if (bScaled !== frameB) bScaled.recycle()
        for (i in outPix.indices) {
            val cA = pixA[i]
            val cB = pixB[i]
            val a = (Color.alpha(cA) * invT + Color.alpha(cB) * t).roundToInt().coerceIn(0, 255)
            val r = (Color.red(cA) * invT + Color.red(cB) * t).roundToInt().coerceIn(0, 255)
            val g = (Color.green(cA) * invT + Color.green(cB) * t).roundToInt().coerceIn(0, 255)
            val b = (Color.blue(cA) * invT + Color.blue(cB) * t).roundToInt().coerceIn(0, 255)
            outPix[i] = Color.argb(a, r, g, b)
        }
        return Bitmap.createBitmap(outPix, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Computes coarse block-matching motion vectors (SAD on luma) on a downsampled frame pair,
     * then warps each block symmetrically along its vector and cross-dissolves at [alpha].
     */
    fun interpolateOpticalFlow(frameA: Bitmap, frameB: Bitmap, alpha: Float): Bitmap {
        val t = alpha.coerceIn(0f, 1f)
        val origW = frameA.width.coerceAtLeast(1)
        val origH = frameA.height.coerceAtLeast(1)
        val maxEdge = maxOf(origW, origH)
        val scale = if (maxEdge > MAX_FLOW_EDGE) MAX_FLOW_EDGE.toFloat() / maxEdge else 1f
        val w = (origW * scale).roundToInt().coerceAtLeast(BLOCK_SIZE)
        val h = (origH * scale).roundToInt().coerceAtLeast(BLOCK_SIZE)

        val smallA = if (w == origW && h == origH) frameA else Bitmap.createScaledBitmap(frameA, w, h, true)
        val smallB = if (frameB.width == w && frameB.height == h) frameB else Bitmap.createScaledBitmap(frameB, w, h, true)

        val pixA = IntArray(w * h)
        val pixB = IntArray(w * h)
        smallA.getPixels(pixA, 0, w, 0, 0, w, h)
        smallB.getPixels(pixB, 0, w, 0, 0, w, h)

        val lumaA = toLuma(pixA)
        val lumaB = toLuma(pixB)

        val cols = (w + BLOCK_SIZE - 1) / BLOCK_SIZE
        val rows = (h + BLOCK_SIZE - 1) / BLOCK_SIZE
        val vx = FloatArray(cols * rows)
        val vy = FloatArray(cols * rows)

        for (by in 0 until rows) {
            val y0 = by * BLOCK_SIZE
            val bh = minOf(BLOCK_SIZE, h - y0)
            for (bx in 0 until cols) {
                val x0 = bx * BLOCK_SIZE
                val bw = minOf(BLOCK_SIZE, w - x0)
                var bestDx = 0
                var bestDy = 0
                var bestSad = Long.MAX_VALUE
                // Stride 2 coarse search then refine +-1 for fast real-time mobile performance
                for (dy in -SEARCH_RADIUS..SEARCH_RADIUS step 2) {
                    val ty = y0 + dy
                    if (ty < 0 || ty + bh > h) continue
                    for (dx in -SEARCH_RADIUS..SEARCH_RADIUS step 2) {
                        val tx = x0 + dx
                        if (tx < 0 || tx + bw > w) continue
                        val sad = blockSad(lumaA, lumaB, w, x0, y0, tx, ty, bw, bh, step = 2)
                        if (sad < bestSad) {
                            bestSad = sad
                            bestDx = dx
                            bestDy = dy
                        }
                    }
                }
                val cx = bestDx
                val cy = bestDy
                for (dy in (cy - 1)..(cy + 1)) {
                    val ty = y0 + dy
                    if (ty < 0 || ty + bh > h) continue
                    for (dx in (cx - 1)..(cx + 1)) {
                        val tx = x0 + dx
                        if (tx < 0 || tx + bw > w) continue
                        val sad = blockSad(lumaA, lumaB, w, x0, y0, tx, ty, bw, bh, step = 1)
                        if (sad < bestSad) {
                            bestSad = sad
                            bestDx = dx
                            bestDy = dy
                        }
                    }
                }
                val idx = by * cols + bx
                vx[idx] = bestDx.toFloat()
                vy[idx] = bestDy.toFloat()
            }
        }

        // Smooth motion field with a light 3x3 average to eliminate block-edge tearing
        val svx = FloatArray(vx.size)
        val svy = FloatArray(vy.size)
        for (by in 0 until rows) {
            for (bx in 0 until cols) {
                var sumX = 0f
                var sumY = 0f
                var cnt = 0
                for (ny in (by - 1).coerceAtLeast(0)..(by + 1).coerceAtMost(rows - 1)) {
                    for (nx in (bx - 1).coerceAtLeast(0)..(bx + 1).coerceAtMost(cols - 1)) {
                        val weight = if (nx == bx && ny == by) 2 else 1
                        val nIdx = ny * cols + nx
                        sumX += vx[nIdx] * weight
                        sumY += vy[nIdx] * weight
                        cnt += weight
                    }
                }
                val idx = by * cols + bx
                svx[idx] = sumX / cnt
                svy[idx] = sumY / cnt
            }
        }

        val outPix = IntArray(w * h)
        val invT = 1f - t
        for (y in 0 until h) {
            val by = (y / BLOCK_SIZE).coerceAtMost(rows - 1)
            val rowOff = y * w
            for (x in 0 until w) {
                val bx = (x / BLOCK_SIZE).coerceAtMost(cols - 1)
                val bIdx = by * cols + bx
                val fx = svx[bIdx]
                val fy = svy[bIdx]
                val ax = (x - fx * t).roundToInt().coerceIn(0, w - 1)
                val ay = (y - fy * t).roundToInt().coerceIn(0, h - 1)
                val bpx = (x + fx * invT).roundToInt().coerceIn(0, w - 1)
                val bpy = (y + fy * invT).roundToInt().coerceIn(0, h - 1)

                val cA = pixA[ay * w + ax]
                val cB = pixB[bpy * w + bpx]
                val r = (Color.red(cA) * invT + Color.red(cB) * t).roundToInt().coerceIn(0, 255)
                val g = (Color.green(cA) * invT + Color.green(cB) * t).roundToInt().coerceIn(0, 255)
                val b = (Color.blue(cA) * invT + Color.blue(cB) * t).roundToInt().coerceIn(0, 255)
                val a = (Color.alpha(cA) * invT + Color.alpha(cB) * t).roundToInt().coerceIn(0, 255)
                outPix[rowOff + x] = Color.argb(a, r, g, b)
            }
        }

        if (smallA !== frameA) smallA.recycle()
        if (smallB !== frameB) smallB.recycle()

        val smallOut = Bitmap.createBitmap(outPix, w, h, Bitmap.Config.ARGB_8888)
        if (w == origW && h == origH) return smallOut
        val upscaled = Bitmap.createScaledBitmap(smallOut, origW, origH, true)
        smallOut.recycle()
        return upscaled
    }

    private fun toLuma(pixels: IntArray): IntArray = IntArray(pixels.size) { i ->
        val c = pixels[i]
        (Color.red(c) * 77 + Color.green(c) * 150 + Color.blue(c) * 29) shr 8
    }

    private fun blockSad(
        lumaA: IntArray,
        lumaB: IntArray,
        stride: Int,
        ax: Int,
        ay: Int,
        bx: Int,
        by: Int,
        bw: Int,
        bh: Int,
        step: Int
    ): Long {
        var sum = 0L
        var y = 0
        while (y < bh) {
            val rowA = (ay + y) * stride + ax
            val rowB = (by + y) * stride + bx
            var x = 0
            while (x < bw) {
                sum += abs(lumaA[rowA + x] - lumaB[rowB + x])
                x += step
            }
            y += step
        }
        return sum
    }
}
