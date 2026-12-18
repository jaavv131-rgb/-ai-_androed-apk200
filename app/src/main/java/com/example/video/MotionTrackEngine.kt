package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Deterministic on-device 2D Motion Tracker using grayscale SAD template matching
 * across sampled video frames with adaptive search window and exponential smoothing.
 * Produces normalized [MotionTrackSample] points convertible into real [VideoKeyframe]s.
 */
object MotionTrackEngine {
    private const val WORK_WIDTH = 160
    private const val WORK_HEIGHT = 120
    private const val MIN_PATCH = 10
    private const val MAX_PATCH = 44
    private const val SEARCH_MARGIN = 26

    fun trackVideoClip(
        context: Context,
        clip: VideoTrackClip,
        targetXNorm: Float,
        targetYNorm: Float,
        boxSizeNorm: Float = 0.16f,
        sampleCount: Int = 18
    ): MotionTrackData {
        val clampedX = targetXNorm.coerceIn(0.08f, 0.92f)
        val clampedY = targetYNorm.coerceIn(0.08f, 0.92f)
        val clampedBox = boxSizeNorm.coerceIn(0.06f, 0.40f)
        val duration = clip.effectiveDurationMs.coerceAtLeast(300L)
        if (clip.sourceType != VideoClipSourceType.VIDEO || clip.sourceUri.isBlank()) {
            return MotionTrackData(
                targetX = clampedX,
                targetY = clampedY,
                boxSize = clampedBox,
                samples = listOf(
                    MotionTrackSample(0L, clampedX, clampedY, 1f),
                    MotionTrackSample(duration, clampedX, clampedY, 1f)
                )
            )
        }
        val retriever = MediaMetadataRetriever()
        val opened = runCatching {
            val uri = Uri.parse(clip.sourceUri)
            if (uri.scheme == "content" || uri.scheme == "file") {
                retriever.setDataSource(context, uri)
            } else {
                retriever.setDataSource(clip.sourceUri)
            }
            true
        }.getOrDefault(false)
        if (!opened) {
            runCatching { retriever.release() }
            return MotionTrackData(
                targetX = clampedX,
                targetY = clampedY,
                boxSize = clampedBox,
                samples = listOf(
                    MotionTrackSample(0L, clampedX, clampedY, 0.5f),
                    MotionTrackSample(duration, clampedX, clampedY, 0.5f)
                )
            )
        }
        return try {
            val rawSpan = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(300L)
            trackWithFrameProvider(
                durationMs = duration,
                targetXNorm = clampedX,
                targetYNorm = clampedY,
                boxSizeNorm = clampedBox,
                sampleCount = sampleCount
            ) { localMs ->
                val srcOffset = SpeedCurveEvaluator.mapTimelineToSourceOffsetMs(
                    localTimelineMs = localMs,
                    rawSpanMs = rawSpan,
                    baseSpeed = clip.speed,
                    preset = clip.speedCurvePreset,
                    customPoints = clip.speedCurvePoints
                )
                val absMs = if (clip.reversed) (clip.trimEndMs - srcOffset) else (clip.trimStartMs + srcOffset)
                runCatching {
                    retriever.getFrameAtTime(absMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun trackWithFrameProvider(
        durationMs: Long,
        targetXNorm: Float,
        targetYNorm: Float,
        boxSizeNorm: Float = 0.16f,
        sampleCount: Int = 16,
        frameProvider: (Long) -> Bitmap?
    ): MotionTrackData {
        val safeDur = durationMs.coerceAtLeast(200L)
        val count = sampleCount.coerceIn(2, 40)
        val initX = targetXNorm.coerceIn(0.08f, 0.92f)
        val initY = targetYNorm.coerceIn(0.08f, 0.92f)
        val box = boxSizeNorm.coerceIn(0.06f, 0.40f)

        val patchSize = (minOf(WORK_WIDTH, WORK_HEIGHT) * box).roundToInt().coerceIn(MIN_PATCH, MAX_PATCH)
        val half = patchSize / 2
        var template: IntArray? = null
        var curCx = (initX * WORK_WIDTH).roundToInt().coerceIn(half, WORK_WIDTH - half - 1)
        var curCy = (initY * WORK_HEIGHT).roundToInt().coerceIn(half, WORK_HEIGHT - half - 1)
        var smoothX = initX
        var smoothY = initY

        val samples = mutableListOf<MotionTrackSample>()
        for (i in 0 until count) {
            val tMs = if (i == count - 1) safeDur else (safeDur * i) / (count - 1)
            val rawBmp = frameProvider(tMs)
            if (rawBmp == null || rawBmp.isRecycled) {
                samples.add(MotionTrackSample(tMs, smoothX, smoothY, 0.4f))
                continue
            }
            val scaled = if (rawBmp.width == WORK_WIDTH && rawBmp.height == WORK_HEIGHT) rawBmp
            else Bitmap.createScaledBitmap(rawBmp, WORK_WIDTH, WORK_HEIGHT, true)
            val luma = extractLuma(scaled)
            if (scaled !== rawBmp) scaled.recycle()

            val tpl = template
            if (tpl == null) {
                template = copyPatch(luma, curCx - half, curCy - half, patchSize)
                samples.add(MotionTrackSample(tMs, initX, initY, 1f))
                continue
            }

            val minX = (curCx - SEARCH_MARGIN).coerceAtLeast(half)
            val maxX = (curCx + SEARCH_MARGIN).coerceAtMost(WORK_WIDTH - half - 1)
            val minY = (curCy - SEARCH_MARGIN).coerceAtLeast(half)
            val maxY = (curCy + SEARCH_MARGIN).coerceAtMost(WORK_HEIGHT - half - 1)

            var bestX = curCx
            var bestY = curCy
            var bestSad = Long.MAX_VALUE
            for (sy in minY..maxY step 2) {
                for (sx in minX..maxX step 2) {
                    val sad = patchSad(luma, tpl, sx - half, sy - half, patchSize)
                    if (sad < bestSad) {
                        bestSad = sad
                        bestX = sx
                        bestY = sy
                    }
                }
            }
            val rx0 = (bestX - 1).coerceAtLeast(half)
            val rx1 = (bestX + 1).coerceAtMost(WORK_WIDTH - half - 1)
            val ry0 = (bestY - 1).coerceAtLeast(half)
            val ry1 = (bestY + 1).coerceAtMost(WORK_HEIGHT - half - 1)
            for (sy in ry0..ry1) {
                for (sx in rx0..rx1) {
                    val sad = patchSad(luma, tpl, sx - half, sy - half, patchSize)
                    if (sad < bestSad) {
                        bestSad = sad
                        bestX = sx
                        bestY = sy
                    }
                }
            }

            val avgDiff = bestSad.toFloat() / (patchSize * patchSize * 255f)
            val confidence = (1f - avgDiff * 2.2f).coerceIn(0f, 1f)
            curCx = bestX
            curCy = bestY

            val rawNormX = (bestX.toFloat() / WORK_WIDTH).coerceIn(0.04f, 0.96f)
            val rawNormY = (bestY.toFloat() / WORK_HEIGHT).coerceIn(0.04f, 0.96f)
            val blend = if (confidence > 0.55f) 0.72f else 0.35f
            smoothX += (rawNormX - smoothX) * blend
            smoothY += (rawNormY - smoothY) * blend
            samples.add(MotionTrackSample(tMs, smoothX, smoothY, confidence))

            // Gently adapt template when match confidence is strong to tolerate slight lighting shifts
            if (confidence > 0.78f) {
                val fresh = copyPatch(luma, curCx - half, curCy - half, patchSize)
                for (k in tpl.indices) {
                    tpl[k] = (tpl[k] * 4 + fresh[k]) / 5
                }
            }
        }
        return MotionTrackData(targetX = initX, targetY = initY, boxSize = box, samples = samples)
    }

    /**
     * Converts tracked normalized positions (relative to the overlay's anchor [baseXNorm], [baseYNorm])
     * into real [VideoKeyframe] entries.
     */
    fun toOverlayKeyframes(
        track: MotionTrackData,
        baseXNorm: Float,
        baseYNorm: Float,
        baseScale: Float = 1f,
        baseRotation: Float = 0f,
        baseOpacity: Float = 1f,
        easing: KeyframeEasing = KeyframeEasing.LINEAR
    ): List<VideoKeyframe> {
        if (track.samples.isEmpty()) return emptyList()
        return track.samples.map { s ->
            VideoKeyframe(
                timeOffsetMs = s.timeOffsetMs.coerceAtLeast(0L),
                offsetX = (s.xNorm - baseXNorm).coerceIn(-0.6f, 0.6f),
                offsetY = (s.yNorm - baseYNorm).coerceIn(-0.6f, 0.6f),
                scale = baseScale,
                rotationDeg = baseRotation,
                opacity = baseOpacity,
                easing = easing
            )
        }
    }

    private fun extractLuma(bmp: Bitmap): IntArray {
        val pixels = IntArray(WORK_WIDTH * WORK_HEIGHT)
        bmp.getPixels(pixels, 0, WORK_WIDTH, 0, 0, WORK_WIDTH, WORK_HEIGHT)
        return IntArray(pixels.size) { i ->
            val c = pixels[i]
            (Color.red(c) * 77 + Color.green(c) * 150 + Color.blue(c) * 29) shr 8
        }
    }

    private fun copyPatch(luma: IntArray, x0: Int, y0: Int, size: Int): IntArray {
        val out = IntArray(size * size)
        for (y in 0 until size) {
            val src = (y0 + y) * WORK_WIDTH + x0
            val dst = y * size
            System.arraycopy(luma, src, out, dst, size)
        }
        return out
    }

    private fun patchSad(luma: IntArray, tpl: IntArray, x0: Int, y0: Int, size: Int): Long {
        var sum = 0L
        for (y in 0 until size) {
            val src = (y0 + y) * WORK_WIDTH + x0
            val dst = y * size
            for (x in 0 until size) {
                sum += abs(luma[src + x] - tpl[dst + x])
            }
        }
        return sum
    }
}
