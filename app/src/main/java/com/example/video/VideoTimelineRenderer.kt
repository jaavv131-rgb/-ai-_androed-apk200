package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import com.example.ui.theme.ArabicFontOption
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class VideoTimelineRenderer(context: Context) {
    private val appContext = context.applicationContext
    private val imageCache = LruCache<String, Bitmap>(20)
    private val videoFrameCache = LruCache<String, Bitmap>(36)
    private val processedFrameCache = LruCache<String, Bitmap>(16)
    private val blurBgCache = LruCache<String, Bitmap>(6)
    private val shiftCache = LruCache<String, Pair<Float, Float>>(64)
    private val typefaceCache = HashMap<String, Typeface>()
    private val camera3d = Camera()
    private val matrix3d = Matrix()
    private val blitPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var workBitmap: Bitmap? = null
    private var workCanvas: Canvas? = null

    private fun obtainWorkCanvas(width: Int, height: Int): Pair<Bitmap, Canvas> {
        val existing = workBitmap
        if (existing != null && !existing.isRecycled && existing.width == width && existing.height == height) {
            existing.eraseColor(Color.TRANSPARENT)
            return existing to workCanvas!!
        }
        existing?.takeIf { !it.isRecycled }?.recycle()
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(16), height.coerceAtLeast(16), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        workBitmap = bmp
        workCanvas = c
        return bmp to c
    }

    fun renderFrame(
        project: VideoProject,
        positionMs: Long,
        outWidth: Int,
        outHeight: Int,
        includeWatermark: Boolean = false
    ): Bitmap {
        val out = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        renderFrameIntoCanvas(project, positionMs, Canvas(out), outWidth, outHeight, includeWatermark = includeWatermark)
        return out
    }

    fun renderFrameIntoCanvas(
        project: VideoProject,
        positionMs: Long,
        canvas: Canvas,
        width: Int,
        height: Int,
        includeWatermark: Boolean = false
    ) {
        val ranges = project.clipTimeRanges()
        val activeIndex = ranges.indexOfFirst { positionMs in it.second }
        val activeClipPair = if (activeIndex >= 0) ranges[activeIndex] else null

        val activeEffects = project.appliedEffects.filter {
            it.isVisible && it.opacity > 0.01f && positionMs in it.startMs..it.endMs
        }
        var frameTransform = EffectFrameTransform()
        var needsPixelPass = false
        for (fx in activeEffects) {
            val fxLocal = positionMs - fx.startMs
            val fxDur = (fx.endMs - fx.startMs).coerceAtLeast(1L)
            frameTransform = frameTransform.combine(
                VideoEffectTransformEngine.computeTransform(fx.rendererKey, fx.tweaks, fx.opacity, fxLocal, fxDur, width, height)
            )
            if (VideoEffectTransformEngine.isPixelEffect(fx.rendererKey)) needsPixelPass = true
        }

        val targetCanvas: Canvas
        val offscreenBmp: Bitmap?
        if (needsPixelPass) {
            val pair = obtainWorkCanvas(width, height)
            offscreenBmp = pair.first
            targetCanvas = pair.second
        } else {
            offscreenBmp = null
            targetCanvas = canvas
        }

        drawCanvasBackground(targetCanvas, width, height, project.canvasBackground, activeClipPair, positionMs)

        targetCanvas.save()
        VideoEffectTransformEngine.applyTransformToCanvas(targetCanvas, frameTransform, width, height, camera3d, matrix3d)

        if (activeIndex >= 0) {
            val (clip, range) = ranges[activeIndex]
            val localMs = (positionMs - range.first).coerceAtLeast(0L)
            val transDur = clip.transitionDurationMs.coerceIn(150L, 1500L)
            val inTransition = activeIndex > 0 && clip.transitionIn != VideoTransitionType.NONE && localMs < transDur

            if (inTransition) {
                val (prevClip, prevRange) = ranges[activeIndex - 1]
                val prevLocal = (prevRange.last - prevRange.first).coerceAtLeast(0L)
                val progress = (localMs.toFloat() / transDur.toFloat()).coerceIn(0f, 1f)
                renderTransitionPair(
                    canvas = targetCanvas,
                    width = width,
                    height = height,
                    outgoing = prevClip,
                    outgoingLocalMs = prevLocal,
                    incoming = clip,
                    incomingLocalMs = localMs,
                    type = clip.transitionIn,
                    progress = progress
                )
            } else {
                drawClip(targetCanvas, width, height, clip, localMs, alphaOverride = 1f)
            }
        }

        // Overlay / PIP track
        project.overlayClips.forEach { pip ->
            val pipEnd = pip.timelineStartMs + pip.effectiveDurationMs
            if (positionMs in pip.timelineStartMs..pipEnd) {
                val localMs = positionMs - pip.timelineStartMs
                val kf = KeyframeInterpolator.evaluate(pip.keyframes, localMs)
                val targetW = (width * pip.pipScale * kf.scale).roundToInt().coerceIn(48, width)
                val targetH = (height * pip.pipScale * kf.scale).roundToInt().coerceIn(48, height)
                val cx = width * (pip.pipX + kf.offsetX)
                val cy = height * (pip.pipY + kf.offsetY)
                val srcBmp = loadClipFrame(pip, localMs, targetW, targetH)
                val combinedAlpha = (kf.opacity * pip.opacity).coerceIn(0f, 1f)
                val rect = computeFitRect(srcBmp.width, srcBmp.height, targetW, targetH, pip.transform.fitMode)
                val paint = buildGradingPaint(pip.colorGrading, (combinedAlpha * 255).roundToInt(), pip.blendMode)
                val hasMask = pip.mask.shape != MaskShapeType.NONE
                val flipX = if (pip.transform.flipHorizontal) -1f else 1f
                val flipY = if (pip.transform.flipVertical) -1f else 1f

                val layerSave = if (hasMask || pip.blendMode != "normal") {
                    targetCanvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
                } else -1

                targetCanvas.save()
                targetCanvas.translate(cx, cy)
                targetCanvas.rotate(kf.rotationDeg + pip.transform.rotationDeg)
                targetCanvas.scale(flipX * pip.transform.cropZoom.coerceIn(0.5f, 3f), flipY * pip.transform.cropZoom.coerceIn(0.5f, 3f))
                targetCanvas.drawBitmap(srcBmp, null, rect, paint)
                if (!hasMask && !pip.chromaKey.enabled && pip.cutout.mode == CutoutMode.NONE) {
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = (width * 0.005f).coerceAtLeast(2f)
                        color = Color.argb(180, 16, 185, 129)
                    }
                    targetCanvas.drawRoundRect(rect, 12f, 12f, border)
                }
                targetCanvas.restore()

                if (hasMask) {
                    applyMaskToLayer(targetCanvas, pip.mask, cx - targetW / 2f, cy - targetH / 2f, targetW.toFloat(), targetH.toFloat())
                }
                if (layerSave >= 0) targetCanvas.restoreToCount(layerSave)
            }
        }

        targetCanvas.restore()

        if (offscreenBmp != null) {
            var current: Bitmap = offscreenBmp
            for (fx in activeEffects) {
                if (VideoEffectTransformEngine.isPixelEffect(fx.rendererKey)) {
                    val fxLocal = positionMs - fx.startMs
                    val fxDur = (fx.endMs - fx.startMs).coerceAtLeast(1L)
                    val next = VideoEffectTransformEngine.applyPixelEffect(current, fx.rendererKey, fx.tweaks, fx.opacity, fxLocal, fxDur)
                    if (current !== offscreenBmp && next !== current && !current.isRecycled) current.recycle()
                    current = next
                }
            }
            canvas.drawBitmap(current, 0f, 0f, blitPaint)
            if (current !== offscreenBmp && !current.isRecycled) current.recycle()
        }

        // Active Applied Effects Procedural / Overlay Layers (respect visibility, opacity & reversed)
        activeEffects.forEach { fx ->
            val fxLocal = positionMs - fx.startMs
            val fxDur = (fx.endMs - fx.startMs).coerceAtLeast(1L)
            drawEffectLayer(canvas, width, height, fx, fxLocal, fxDur)
        }

        // Stickers Track (supports keyframes & opacity)
        project.stickerOverlays.forEach { st ->
            if (positionMs in st.startMs..st.endMs) {
                val localMs = (positionMs - st.startMs).coerceAtLeast(0L)
                val kf = KeyframeInterpolator.evaluate(st.keyframes, localMs)
                val alpha = (st.opacity * kf.opacity).coerceIn(0f, 1f)
                canvas.save()
                canvas.translate(width * (st.xNorm + kf.offsetX), height * (st.yNorm + kf.offsetY))
                canvas.rotate(st.rotationDeg + kf.rotationDeg)
                canvas.scale(st.scale * kf.scale, st.scale * kf.scale)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = (height * 0.11f).coerceIn(28f, 140f)
                    textAlign = Paint.Align.CENTER
                    this.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
                }
                canvas.drawText(st.emojiOrSymbol, 0f, paint.textSize * 0.35f, paint)
                canvas.restore()
            }
        }

        // Arabic RTL Text & Subtitles Track
        project.textOverlays.forEach { item ->
            if (positionMs in item.startMs..item.endMs && item.text.isNotBlank()) {
                drawTextOverlay(canvas, width, height, item, positionMs)
            }
        }

        if (includeWatermark) {
            AnimatedWatermarkCanvasRenderer.drawWatermark(
                context = appContext,
                canvas = canvas,
                frameWidth = width,
                frameHeight = height,
                positionMs = positionMs
            )
        }
    }

    private fun renderTransitionPair(
        canvas: Canvas,
        width: Int,
        height: Int,
        outgoing: VideoTrackClip,
        outgoingLocalMs: Long,
        incoming: VideoTrackClip,
        incomingLocalMs: Long,
        type: VideoTransitionType,
        progress: Float
    ) {
        when (type) {
            VideoTransitionType.NONE -> {
                drawClip(canvas, width, height, incoming, incomingLocalMs, 1f)
            }
            VideoTransitionType.CROSSFADE -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f - progress)
                drawClip(canvas, width, height, incoming, incomingLocalMs, progress)
            }
            VideoTransitionType.SLIDE_LEFT -> {
                canvas.save()
                canvas.translate(-width * progress, 0f)
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f)
                canvas.restore()
                canvas.save()
                canvas.translate(width * (1f - progress), 0f)
                drawClip(canvas, width, height, incoming, incomingLocalMs, 1f)
                canvas.restore()
            }
            VideoTransitionType.ZOOM_IN -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f - progress * 0.6f)
                val scale = 0.65f + 0.35f * progress
                canvas.save()
                canvas.scale(scale, scale, width / 2f, height / 2f)
                drawClip(canvas, width, height, incoming, incomingLocalMs, progress)
                canvas.restore()
            }
            VideoTransitionType.FLASH_WHITE -> {
                if (progress < 0.5f) {
                    drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f)
                    canvas.drawColor(Color.argb((progress * 2f * 230).roundToInt(), 255, 255, 255))
                } else {
                    drawClip(canvas, width, height, incoming, incomingLocalMs, 1f)
                    canvas.drawColor(Color.argb(((1f - progress) * 2f * 230).roundToInt(), 255, 255, 255))
                }
            }
            VideoTransitionType.WIPE_RIGHT -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f)
                canvas.save()
                canvas.clipRect(0f, 0f, width * progress, height.toFloat())
                drawClip(canvas, width, height, incoming, incomingLocalMs, 1f)
                canvas.restore()
            }
            VideoTransitionType.GLITCH_CUT -> {
                drawClip(canvas, width, height, if (progress < 0.45f) outgoing else incoming, if (progress < 0.45f) outgoingLocalMs else incomingLocalMs, 1f)
                val bands = 5
                val bandH = height / bands
                val glitchPaint = Paint().apply {
                    color = Color.argb(((1f - progress) * 140).roundToInt(), 16, 185, 129)
                }
                for (b in 0 until bands) {
                    if ((b + (progress * 10).toInt()) % 2 == 0) {
                        val y = b * bandH.toFloat()
                        canvas.drawRect(0f, y, width.toFloat(), y + bandH * 0.35f, glitchPaint)
                    }
                }
            }
            VideoTransitionType.SLIDE_RIGHT -> {
                canvas.save()
                canvas.translate(width * progress, 0f)
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f)
                canvas.restore()
                canvas.save()
                canvas.translate(-width * (1f - progress), 0f)
                drawClip(canvas, width, height, incoming, incomingLocalMs, 1f)
                canvas.restore()
            }
            VideoTransitionType.ZOOM_OUT -> {
                val outScale = 1f + progress * 0.4f
                canvas.save()
                canvas.scale(outScale, outScale, width / 2f, height / 2f)
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f - progress)
                canvas.restore()
                val inScale = 1.35f - 0.35f * progress
                canvas.save()
                canvas.scale(inScale, inScale, width / 2f, height / 2f)
                drawClip(canvas, width, height, incoming, incomingLocalMs, progress)
                canvas.restore()
            }
            VideoTransitionType.SPIN_360 -> {
                val activeClip = if (progress < 0.5f) outgoing else incoming
                val activeLocal = if (progress < 0.5f) outgoingLocalMs else incomingLocalMs
                val angle = if (progress < 0.5f) progress * 360f else (progress - 1f) * 360f
                val sc = 0.7f + 0.3f * abs(1f - progress * 2f)
                canvas.save()
                canvas.translate(width / 2f, height / 2f)
                canvas.rotate(angle)
                canvas.scale(sc, sc)
                canvas.translate(-width / 2f, -height / 2f)
                drawClip(canvas, width, height, activeClip, activeLocal, 1f)
                canvas.restore()
            }
            VideoTransitionType.BLUR_DISSOLVE -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f - progress)
                drawClip(canvas, width, height, incoming, incomingLocalMs, progress)
                val veil = (sin(PI * progress) * 95).roundToInt().coerceIn(0, 140)
                canvas.drawColor(Color.argb(veil, 220, 232, 244))
            }
            VideoTransitionType.FLIP_3D -> {
                val activeClip = if (progress < 0.5f) outgoing else incoming
                val activeLocal = if (progress < 0.5f) outgoingLocalMs else incomingLocalMs
                val scaleX = abs(cos(PI * progress)).toFloat().coerceAtLeast(0.04f)
                canvas.save()
                canvas.scale(scaleX, 1f, width / 2f, height / 2f)
                drawClip(canvas, width, height, activeClip, activeLocal, 1f)
                canvas.restore()
            }
            VideoTransitionType.MASK_CIRCLE -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f)
                val maxR = maxOf(width, height) * 0.85f
                val clipPath = Path().apply {
                    addCircle(width / 2f, height / 2f, maxR * progress, Path.Direction.CW)
                }
                canvas.save()
                canvas.clipPath(clipPath)
                drawClip(canvas, width, height, incoming, incomingLocalMs, 1f)
                canvas.restore()
            }
            VideoTransitionType.LIGHT_BURN -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f - progress)
                drawClip(canvas, width, height, incoming, incomingLocalMs, progress)
                val burnAlpha = (sin(PI * progress) * 195).roundToInt().coerceIn(0, 220)
                val burnPaint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, width.toFloat(), height.toFloat(),
                        intArrayOf(Color.argb(burnAlpha, 255, 160, 40), Color.argb(burnAlpha, 255, 240, 190)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), burnPaint)
            }
            VideoTransitionType.SMOKE_SWEEP -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f - progress)
                drawClip(canvas, width, height, incoming, incomingLocalMs, progress)
                VideoProceduralEffects.draw(canvas, width, height, "fx_smoke_mist", sin(PI * progress).toFloat(), progress * 2f, progress, 190, 210, 225, 0f, 77)
            }
            VideoTransitionType.SLIDE_UP -> {
                canvas.save(); canvas.translate(0f, -height * progress); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f); canvas.restore()
                canvas.save(); canvas.translate(0f, height * (1f - progress)); drawClip(canvas, width, height, incoming, incomingLocalMs, 1f); canvas.restore()
            }
            VideoTransitionType.SLIDE_DOWN -> {
                canvas.save(); canvas.translate(0f, height * progress); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f); canvas.restore()
                canvas.save(); canvas.translate(0f, -height * (1f - progress)); drawClip(canvas, width, height, incoming, incomingLocalMs, 1f); canvas.restore()
            }
            VideoTransitionType.WIPE_LEFT -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f)
                canvas.save(); canvas.clipRect(width * (1f - progress), 0f, width.toFloat(), height.toFloat()); drawClip(canvas, width, height, incoming, incomingLocalMs, 1f); canvas.restore()
            }
            VideoTransitionType.WIPE_UP -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f)
                canvas.save(); canvas.clipRect(0f, height * (1f - progress), width.toFloat(), height.toFloat()); drawClip(canvas, width, height, incoming, incomingLocalMs, 1f); canvas.restore()
            }
            VideoTransitionType.WIPE_DOWN -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f)
                canvas.save(); canvas.clipRect(0f, 0f, width.toFloat(), height * progress); drawClip(canvas, width, height, incoming, incomingLocalMs, 1f); canvas.restore()
            }
            VideoTransitionType.SPIN_CCW -> {
                val activeClip = if (progress < 0.5f) outgoing else incoming
                val activeLocal = if (progress < 0.5f) outgoingLocalMs else incomingLocalMs
                val angle = if (progress < 0.5f) -progress * 360f else (1f - progress) * 360f
                val sc = 0.7f + 0.3f * abs(1f - progress * 2f)
                canvas.save()
                canvas.translate(width / 2f, height / 2f); canvas.rotate(angle); canvas.scale(sc, sc); canvas.translate(-width / 2f, -height / 2f)
                drawClip(canvas, width, height, activeClip, activeLocal, 1f)
                canvas.restore()
            }
            VideoTransitionType.FLIP_3D_VERTICAL -> {
                val activeClip = if (progress < 0.5f) outgoing else incoming
                val activeLocal = if (progress < 0.5f) outgoingLocalMs else incomingLocalMs
                val angle = if (progress < 0.5f) progress * 180f else (progress - 1f) * 180f
                canvas.save()
                VideoEffectTransformEngine.applyTransformToCanvas(canvas, EffectFrameTransform(rotX = angle), width, height, camera3d, matrix3d)
                drawClip(canvas, width, height, activeClip, activeLocal, 1f)
                canvas.restore()
            }
            VideoTransitionType.MASK_CIRCLE_OUT -> {
                drawClip(canvas, width, height, incoming, incomingLocalMs, 1f)
                val maxR = maxOf(width, height) * 0.85f
                val clipPath = Path().apply { addCircle(width / 2f, height / 2f, maxR * (1f - progress), Path.Direction.CW) }
                canvas.save(); canvas.clipPath(clipPath); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f); canvas.restore()
            }
            VideoTransitionType.SPLIT_HORIZONTAL -> {
                drawClip(canvas, width, height, incoming, incomingLocalMs, 1f)
                val half = width * 0.5f
                canvas.save(); canvas.translate(-half * progress, 0f); canvas.clipRect(0f, 0f, half, height.toFloat()); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f); canvas.restore()
                canvas.save(); canvas.translate(half * progress, 0f); canvas.clipRect(half, 0f, width.toFloat(), height.toFloat()); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f); canvas.restore()
            }
            VideoTransitionType.SPLIT_VERTICAL -> {
                drawClip(canvas, width, height, incoming, incomingLocalMs, 1f)
                val half = height * 0.5f
                canvas.save(); canvas.translate(0f, -half * progress); canvas.clipRect(0f, 0f, width.toFloat(), half); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f); canvas.restore()
                canvas.save(); canvas.translate(0f, half * progress); canvas.clipRect(0f, half, width.toFloat(), height.toFloat()); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f); canvas.restore()
            }
            VideoTransitionType.MERGE_HORIZONTAL -> {
                drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f)
                val half = width * 0.5f
                val offset = half * (1f - progress)
                canvas.save(); canvas.translate(-offset, 0f); canvas.clipRect(0f, 0f, half, height.toFloat()); drawClip(canvas, width, height, incoming, incomingLocalMs, 1f); canvas.restore()
                canvas.save(); canvas.translate(offset, 0f); canvas.clipRect(half, 0f, width.toFloat(), height.toFloat()); drawClip(canvas, width, height, incoming, incomingLocalMs, 1f); canvas.restore()
            }
            VideoTransitionType.WHIP_PAN_LEFT, VideoTransitionType.WHIP_PAN_RIGHT,
            VideoTransitionType.WHIP_PAN_UP, VideoTransitionType.WHIP_PAN_DOWN -> {
                val ease = if (progress < 0.5f) 4f * progress * progress * progress else 1f - (-2f * progress + 2f) * (-2f * progress + 2f) * (-2f * progress + 2f) / 2f
                val (dxOut, dyOut) = when (type) {
                    VideoTransitionType.WHIP_PAN_LEFT -> -width * ease to 0f
                    VideoTransitionType.WHIP_PAN_RIGHT -> width * ease to 0f
                    VideoTransitionType.WHIP_PAN_UP -> 0f to -height * ease
                    else -> 0f to height * ease
                }
                val (dxIn, dyIn) = when (type) {
                    VideoTransitionType.WHIP_PAN_LEFT -> width * (1f - ease) to 0f
                    VideoTransitionType.WHIP_PAN_RIGHT -> -width * (1f - ease) to 0f
                    VideoTransitionType.WHIP_PAN_UP -> 0f to height * (1f - ease)
                    else -> 0f to -height * (1f - ease)
                }
                canvas.save(); canvas.translate(dxOut, dyOut); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f); canvas.restore()
                canvas.save(); canvas.translate(dxIn, dyIn); drawClip(canvas, width, height, incoming, incomingLocalMs, 1f); canvas.restore()
                val streak = (sin(PI * progress) * 75).roundToInt().coerceIn(0, 100)
                canvas.drawColor(Color.argb(streak, 235, 245, 255))
            }
            VideoTransitionType.SPEED_RAMP_FAST -> {
                val fast = (progress * progress * progress).coerceIn(0f, 1f)
                val outSc = 1f + fast * 0.9f
                val inSc = 0.5f + 0.5f * fast
                canvas.save(); canvas.scale(outSc, outSc, width / 2f, height / 2f); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f - fast); canvas.restore()
                canvas.save(); canvas.scale(inSc, inSc, width / 2f, height / 2f); drawClip(canvas, width, height, incoming, incomingLocalMs, fast); canvas.restore()
            }
            VideoTransitionType.SPEED_RAMP_SLOW -> {
                val slow = sin(progress * PI * 0.5).toFloat().coerceIn(0f, 1f)
                val outSc = 1f + slow * 0.14f
                val inSc = 1.12f - 0.12f * slow
                canvas.save(); canvas.scale(outSc, outSc, width / 2f, height / 2f); drawClip(canvas, width, height, outgoing, outgoingLocalMs, 1f - slow); canvas.restore()
                canvas.save(); canvas.scale(inSc, inSc, width / 2f, height / 2f); drawClip(canvas, width, height, incoming, incomingLocalMs, slow); canvas.restore()
            }
            VideoTransitionType.GLITCH_FLASH -> {
                val clipRef = if (progress < 0.5f) outgoing else incoming
                val localRef = if (progress < 0.5f) outgoingLocalMs else incomingLocalMs
                drawClip(canvas, width, height, clipRef, localRef, 1f)
                val flash = (sin(PI * progress) * 210).roundToInt().coerceIn(0, 230)
                canvas.drawColor(Color.argb(flash, 255, 255, 255))
                val p1 = Paint().apply { color = Color.argb((flash * 0.7f).roundToInt(), 0, 240, 255) }
                canvas.drawRect(0f, height * 0.25f, width.toFloat(), height * 0.32f, p1)
                p1.color = Color.argb((flash * 0.7f).roundToInt(), 255, 45, 115)
                canvas.drawRect(0f, height * 0.62f, width.toFloat(), height * 0.69f, p1)
            }
        }
    }

    private fun drawCanvasBackground(
        canvas: Canvas,
        width: Int,
        height: Int,
        bg: CanvasBackgroundSettings,
        activeClipPair: Pair<VideoTrackClip, LongRange>?,
        positionMs: Long
    ) {
        when (bg.type) {
            CanvasBgType.COLOR -> {
                canvas.drawColor(bg.colorHex.toInt())
            }
            CanvasBgType.GRADIENT -> {
                val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, width.toFloat(), height.toFloat(),
                        bg.colorHex.toInt(),
                        bg.secondaryColorHex.toInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), gradPaint)
            }
            CanvasBgType.BLUR -> {
                canvas.drawColor(bg.colorHex.toInt())
                val pair = activeClipPair ?: return
                val (clip, range) = pair
                val localMs = (positionMs - range.first).coerceAtLeast(0L)
                val radius = (3 + (bg.blurAmount * 11).roundToInt()).coerceIn(2, 14)
                val qMs = (localMs / 132L) * 132L
                val key = "${clip.id}_${qMs}_${radius}_${width}x$height"
                val blurred = blurBgCache.get(key)?.takeIf { !it.isRecycled } ?: run {
                    val small = extractRawClipFrame(clip, qMs, (width / 3).coerceAtLeast(64), (height / 3).coerceAtLeast(64))
                    val b = VideoPixelProcessor.applySoftBlur(small, radius)
                    blurBgCache.put(key, b)
                    b
                }
                canvas.drawBitmap(blurred, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.drawColor(Color.argb(65, 0, 0, 0))
            }
        }
    }

    private fun drawClip(
        canvas: Canvas,
        width: Int,
        height: Int,
        clip: VideoTrackClip,
        localMs: Long,
        alphaOverride: Float
    ) {
        val kf = KeyframeInterpolator.evaluate(clip.keyframes, localMs)
        val combinedAlpha = (kf.opacity * clip.opacity * alphaOverride).coerceIn(0f, 1f)
        val bmp = loadClipFrame(clip, localMs, width, height)
        val paint = buildGradingPaint(clip.colorGrading, (combinedAlpha * 255).roundToInt(), clip.blendMode)

        val (stabDx, stabDy) = computeStabilizationOffset(clip, localMs)
        val stabZoom = 1f + clip.stabilizationStrength.coerceIn(0f, 1f) * 0.16f
        val tf = clip.transform
        val flipX = if (tf.flipHorizontal) -1f else 1f
        val flipY = if (tf.flipVertical) -1f else 1f
        val totalScale = kf.scale * tf.cropZoom.coerceIn(0.5f, 3.5f) * stabZoom
        val hasMask = clip.mask.shape != MaskShapeType.NONE

        val layerSave = if (hasMask || clip.blendMode != "normal") {
            canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        } else -1

        canvas.save()
        canvas.translate(
            width / 2f + width * (kf.offsetX + tf.cropOffsetX + stabDx),
            height / 2f + height * (kf.offsetY + tf.cropOffsetY + stabDy)
        )
        canvas.rotate(kf.rotationDeg + tf.rotationDeg)
        canvas.scale(totalScale * flipX, totalScale * flipY)
        val destRect = computeFitRect(bmp.width, bmp.height, width, height, tf.fitMode)
        canvas.drawBitmap(bmp, null, destRect, paint)
        canvas.restore()

        if (hasMask) {
            applyMaskToLayer(canvas, clip.mask, 0f, 0f, width.toFloat(), height.toFloat())
        }
        if (layerSave >= 0) canvas.restoreToCount(layerSave)

        if (clip.colorGrading.grain > 0.02f) {
            val gStrength = clip.colorGrading.grain.coerceIn(0f, 1f)
            val count = (gStrength * 220).roundToInt().coerceIn(20, 220)
            val rng = Random((localMs / 40L).toInt() xor clip.id.hashCode())
            val gPaint = Paint()
            val dotR = (width * 0.0022f).coerceAtLeast(1f)
            for (i in 0 until count) {
                val bright = rng.nextBoolean()
                gPaint.color = if (bright) Color.argb((gStrength * 48).roundToInt(), 255, 255, 255)
                else Color.argb((gStrength * 52).roundToInt(), 0, 0, 0)
                canvas.drawRect(
                    rng.nextFloat() * width,
                    rng.nextFloat() * height,
                    rng.nextFloat() * width + dotR,
                    rng.nextFloat() * height + dotR,
                    gPaint
                )
            }
        }

        if (clip.colorGrading.vignette > 0.02f) {
            val vAlpha = (clip.colorGrading.vignette * 195).roundToInt().coerceIn(0, 220)
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width / 2f,
                    height / 2f,
                    maxOf(width, height) * 0.72f,
                    intArrayOf(Color.TRANSPARENT, Color.argb(vAlpha, 0, 0, 0)),
                    floatArrayOf(0.42f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
        }
    }

    private fun applyMaskToLayer(
        canvas: Canvas,
        mask: ClipMaskSettings,
        left: Float,
        top: Float,
        w: Float,
        h: Float
    ) {
        val cx = left + w * mask.centerX.coerceIn(0f, 1f)
        val cy = top + h * mask.centerY.coerceIn(0f, 1f)
        val halfW = w * mask.widthNorm.coerceIn(0.08f, 1.4f) * 0.5f
        val halfH = h * mask.heightNorm.coerceIn(0.08f, 1.4f) * 0.5f
        val path = VideoPixelProcessor.buildMaskPath(mask.shape, cx, cy, halfW, halfH)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            xfermode = PorterDuffXfermode(if (mask.inverted) PorterDuff.Mode.DST_OUT else PorterDuff.Mode.DST_IN)
            if (mask.feather > 0.01f) {
                val blurR = (mask.feather * minOf(w, h) * 0.09f).coerceAtLeast(1f)
                maskFilter = BlurMaskFilter(blurR, BlurMaskFilter.Blur.NORMAL)
            }
        }
        canvas.save()
        if (mask.rotationDeg != 0f) canvas.rotate(mask.rotationDeg, cx, cy)
        canvas.drawPath(path, maskPaint)
        canvas.restore()
    }

    private fun computeStabilizationOffset(clip: VideoTrackClip, localMs: Long): Pair<Float, Float> {
        val strength = clip.stabilizationStrength.coerceIn(0f, 1f)
        if (strength <= 0.01f || clip.sourceType != VideoClipSourceType.VIDEO || clip.sourceUri.isBlank()) {
            return 0f to 0f
        }
        val qMs = (localMs / 132L) * 132L
        val key = "${clip.id}_${qMs}"
        val rawShift = shiftCache.get(key) ?: run {
            val dur = clip.effectiveDurationMs
            val curr = extractRawClipFrame(clip, qMs, 96, 54)
            val prev = extractRawClipFrame(clip, (qMs - 132L).coerceAtLeast(0L), 96, 54)
            val next = extractRawClipFrame(clip, (qMs + 132L).coerceAtMost(dur), 96, 54)
            val (dx1, dy1) = VideoPixelProcessor.estimateFrameShift(prev, curr, maxShiftPx = 6)
            val (dx2, dy2) = VideoPixelProcessor.estimateFrameShift(curr, next, maxShiftPx = 6)
            // High-pass jitter estimate relative to local midpoint
            val jitter = ((dx1 - dx2) * 0.5f).coerceIn(-0.08f, 0.08f) to ((dy1 - dy2) * 0.5f).coerceIn(-0.08f, 0.08f)
            shiftCache.put(key, jitter)
            jitter
        }
        return (-rawShift.first * strength) to (-rawShift.second * strength)
    }

    private fun computeFitRect(srcW: Int, srcH: Int, dstW: Int, dstH: Int, fitMode: ClipFitMode): RectF {
        if (fitMode == ClipFitMode.STRETCH) {
            return RectF(-dstW / 2f, -dstH / 2f, dstW / 2f, dstH / 2f)
        }
        val srcRatio = srcW.toFloat() / srcH.coerceAtLeast(1).toFloat()
        val dstRatio = dstW.toFloat() / dstH.coerceAtLeast(1).toFloat()
        val drawW: Float
        val drawH: Float
        val fitByWidth = if (fitMode == ClipFitMode.FILL) srcRatio < dstRatio else srcRatio > dstRatio
        if (fitByWidth) {
            drawW = dstW.toFloat()
            drawH = drawW / srcRatio
        } else {
            drawH = dstH.toFloat()
            drawW = drawH * srcRatio
        }
        return RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)
    }

    private fun resolveBlendMode(blendMode: String): PorterDuff.Mode? = when (blendMode.lowercase()) {
        "screen" -> PorterDuff.Mode.SCREEN
        "multiply" -> PorterDuff.Mode.MULTIPLY
        "overlay" -> PorterDuff.Mode.OVERLAY
        "lighten" -> PorterDuff.Mode.LIGHTEN
        "darken" -> PorterDuff.Mode.DARKEN
        else -> null
    }

    private fun buildGradingPaint(g: ColorGradingSettings, alpha255: Int, blendMode: String = "normal"): Paint {
        val cm = ColorMatrix()
        var sat = g.saturation
        var contrast = g.contrast
        var brightness = g.brightness
        var warmth = g.warmth
        var tint = g.tint

        when (g.lutPresetKey) {
            "lut_teal_orange" -> { contrast *= 1.15f; warmth += 0.12f; sat *= 1.1f }
            "lut_damascus_gold" -> { warmth += 0.25f; sat *= 1.15f; brightness += 0.04f }
            "lut_noir_bw" -> { sat = 0f; contrast *= 1.32f }
            "lut_cyber_emerald" -> { contrast *= 1.18f; warmth -= 0.14f; sat *= 1.2f }
            "lut_vivid" -> { sat *= 1.35f; contrast *= 1.16f; brightness += 0.03f }
            "lut_vintage_warm" -> { warmth += 0.18f; sat *= 0.86f; contrast *= 0.94f; brightness += 0.04f }
            "lut_cool_cinema" -> { warmth -= 0.20f; tint -= 0.05f; contrast *= 1.22f; sat *= 0.92f }
            "lut_pastel" -> { sat *= 0.78f; contrast *= 0.88f; brightness += 0.08f }
        }

        cm.setSaturation(sat.coerceIn(0f, 2.5f))

        val exposureMul = (1f + g.exposure * 0.65f + g.highlights * 0.18f).coerceIn(0.45f, 1.85f)
        val fadeLift = g.fade.coerceIn(0f, 0.6f) * 58f
        val shadowLift = g.shadows * 38f
        val sharpenBoost = 1f + g.sharpen.coerceIn(0f, 1f) * 0.18f
        val bShift = brightness * 255f + shadowLift + fadeLift
        val c = (contrast * exposureMul * sharpenBoost).coerceIn(0.4f, 2.4f)
        val t = (1f - c) * 128f
        val rWarm = 1f + warmth * 0.35f + tint * 0.18f
        val gTint = 1f - tint * 0.28f
        val bWarm = 1f - warmth * 0.35f + tint * 0.18f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                c * rWarm, 0f, 0f, 0f, t + bShift,
                0f, c * gTint, 0f, 0f, t + bShift,
                0f, 0f, c * bWarm, 0f, t + bShift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastMatrix)

        return Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = alpha255.coerceIn(0, 255)
            colorFilter = ColorMatrixColorFilter(cm)
            resolveBlendMode(blendMode)?.let { xfermode = PorterDuffXfermode(it) }
        }
    }

    private fun drawEffectLayer(
        canvas: Canvas,
        width: Int,
        height: Int,
        fx: AppliedEffectLayer,
        localMs: Long,
        durationMs: Long
    ) {
        val intensity = (fx.tweaks.intensity * fx.opacity).coerceIn(0.05f, 1f)
        val (sweepRatio, timeSec, effDirDeg) = VideoEffectTransformEngine.effectiveTiming(fx.tweaks, localMs, durationMs)
        val tintColor = fx.tweaks.tintColorHex.toInt()
        val tintR = Color.red(tintColor)
        val tintG = Color.green(tintColor)
        val tintB = Color.blue(tintColor)

        when (fx.rendererKey) {
            "vfx_glitch" -> {
                val p1 = Paint().apply { color = Color.argb((intensity * 95).roundToInt(), 0, 255, 190) }
                val p2 = Paint().apply { color = Color.argb((intensity * 95).roundToInt(), 255, 60, 120) }
                val step = ((timeSec * 12f).toInt() % 6)
                for (i in 0 until 4) {
                    val y = (((i + step) % 6) / 6f) * height
                    val h = (height * 0.045f) * intensity
                    canvas.drawRect(0f, y, width.toFloat(), y + h, if (i % 2 == 0) p1 else p2)
                }
            }
            "vfx_vhs" -> {
                val scanPaint = Paint().apply { color = Color.argb((intensity * 85).roundToInt(), 0, 0, 0) }
                var y = 0f
                val stepY = (height / 36f).coerceAtLeast(4f)
                while (y < height) {
                    canvas.drawRect(0f, y, width.toFloat(), y + stepY * 0.35f, scanPaint)
                    y += stepY
                }
                val warmWash = Paint().apply { color = Color.argb((intensity * 35).roundToInt(), tintR, tintG, tintB) }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), warmWash)
            }
            "vfx_pulse" -> {
                val wave = ((sin(timeSec * 4.5f) + 1f) * 0.5f) * intensity
                val pulsePaint = Paint().apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (width * 0.02f).coerceAtLeast(6f)
                    color = Color.argb((wave * 170).roundToInt(), tintR, tintG, tintB)
                }
                canvas.drawRect(4f, 4f, width - 4f, height - 4f, pulsePaint)
            }
            "vfx_dream" -> {
                val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        width / 2f, height / 2f, width * 0.7f,
                        intArrayOf(Color.argb((intensity * 50).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), haloPaint)
            }
            "lut_teal_orange", "lut_damascus_gold", "lut_noir_bw", "lut_cyber_emerald",
            "lut_vivid", "lut_vintage_warm", "lut_cool_cinema", "lut_pastel", "lut_custom_tint",
            "lut_1998_film", "lut_tokyo_night", "lut_golden_hour", "lut_matte_fade",
            "lut_forest_mood", "lut_rose_dream", "lut_bleach_bypass", "lut_desert_sand",
            "lut_infrared_false", "lut_sepia_classic", "lut_cross_process", "lut_midnight_blue",
            "lut_autumn_amber", "lut_black_gold" -> {
                // Real ColorMatrix pixel grading already ran in VideoEffectTransformEngine.applyPixelEffect.
            }
            "custom_image_overlay" -> {
                if (fx.customAssetPath.isNotBlank() && File(fx.customAssetPath).exists()) {
                    val oKey = "ov_${fx.customAssetPath}_${width}x$height"
                    val ovBmp = imageCache.get(oKey)?.takeIf { !it.isRecycled }
                        ?: decodeScaledImage(fx.customAssetPath, width, height)?.also { imageCache.put(oKey, it) }
                    if (ovBmp != null) {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                            alpha = (intensity * 255).roundToInt().coerceIn(0, 255)
                        }
                        canvas.drawBitmap(ovBmp, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), p)
                    }
                }
            }
            "leak_sunset" -> {
                val rad = effDirDeg * PI.toFloat() / 180f
                val cx = width * (0.5f + 0.45f * cos(rad + timeSec * 0.4f))
                val cy = height * (0.5f + 0.45f * sin(rad + timeSec * 0.4f))
                val leakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, maxOf(width, height) * 0.65f,
                        intArrayOf(Color.argb((intensity * 185).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), leakPaint)
            }
            "leak_prism" -> {
                val rad = effDirDeg * PI.toFloat() / 180f
                val a = (intensity * 145).roundToInt()
                val shift = sin(timeSec * 0.9f) * width * 0.14f
                val prismPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        shift, 0f, width * cos(rad).coerceAtLeast(0.35f) + shift, height.toFloat(),
                        intArrayOf(
                            Color.TRANSPARENT,
                            Color.argb(a, 239, 68, 68),
                            Color.argb(a, 250, 204, 21),
                            Color.argb(a, 34, 211, 238),
                            Color.argb(a, 168, 85, 247),
                            Color.TRANSPARENT
                        ),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), prismPaint)
            }
            "leak_neon" -> {
                val rad = effDirDeg * PI.toFloat() / 180f
                val sweep = ((timeSec * 0.7f) % 1.4f) - 0.2f
                val cx = width * sweep
                val beamW = width * 0.22f
                val dx = cos(rad) * beamW
                val dy = sin(rad) * height * 0.45f
                val neonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        cx - dx, 0f, cx + dx, height.toFloat() + dy,
                        intArrayOf(Color.TRANSPARENT, Color.argb((intensity * 215).roundToInt(), tintR, tintG, tintB), Color.argb((intensity * 190).roundToInt(), 255, 255, 255), Color.argb((intensity * 215).roundToInt(), tintR, tintG, tintB), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.35f, 0.5f, 0.65f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), neonPaint)
            }
            "particles_sparks", "particles_snow", "particles_bokeh" -> {
                val count = if (fx.rendererKey == "particles_bokeh") 14 else 28
                val rng = Random(fx.presetId.hashCode())
                val pPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until count) {
                    val baseX = rng.nextFloat() * width
                    val baseY = rng.nextFloat() * height
                    val spd = 0.6f + rng.nextFloat() * 0.8f
                    val px: Float
                    val py: Float
                    if (fx.rendererKey == "particles_snow") {
                        px = (baseX + sin(timeSec * spd + i) * width * 0.05f + width) % width
                        py = (baseY + timeSec * spd * height * 0.28f) % height
                    } else if (fx.rendererKey == "particles_sparks") {
                        px = (baseX + cos(timeSec * spd + i) * width * 0.04f + width) % width
                        py = ((baseY - timeSec * spd * height * 0.34f) % height + height) % height
                    } else {
                        px = (baseX + sin(timeSec * 0.5f + i) * width * 0.08f + width) % width
                        py = (baseY + cos(timeSec * 0.4f + i) * height * 0.08f + height) % height
                    }
                    val radius = if (fx.rendererKey == "particles_bokeh") (width * (0.025f + rng.nextFloat() * 0.03f))
                    else (width * (0.004f + rng.nextFloat() * 0.006f))
                    val alpha = if (fx.rendererKey == "particles_bokeh") (intensity * 90).roundToInt() else (intensity * 210).roundToInt()
                    pPaint.color = Color.argb(alpha, tintR, tintG, tintB)
                    canvas.drawCircle(px, py, radius.coerceAtLeast(2f), pPaint)
                }
            }
            "frame_cinema" -> {
                val barH = height * 0.11f * intensity
                val barPaint = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, 0f, width.toFloat(), barH, barPaint)
                canvas.drawRect(0f, height - barH, width.toFloat(), height.toFloat(), barPaint)
            }
            "frame_sham_emerald" -> {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (width * 0.015f).coerceAtLeast(5f)
                    color = Color.argb((intensity * 225).roundToInt(), tintR, tintG, tintB)
                }
                val pad = width * 0.025f
                canvas.drawRoundRect(RectF(pad, pad, width - pad, height - pad), 26f, 26f, borderPaint)
            }
            "frame_rec" -> {
                val margin = width * 0.04f
                val cornerLen = width * 0.07f
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (width * 0.006f).coerceAtLeast(3f)
                    color = Color.argb(210, 235, 240, 245)
                }
                // 4 corner brackets
                canvas.drawLine(margin, margin, margin + cornerLen, margin, framePaint)
                canvas.drawLine(margin, margin, margin, margin + cornerLen, framePaint)
                canvas.drawLine(width - margin, margin, width - margin - cornerLen, margin, framePaint)
                canvas.drawLine(width - margin, margin, width - margin, margin + cornerLen, framePaint)
                canvas.drawLine(margin, height - margin, margin + cornerLen, height - margin, framePaint)
                canvas.drawLine(margin, height - margin, margin, height - margin - cornerLen, framePaint)
                canvas.drawLine(width - margin, height - margin, width - margin - cornerLen, height - margin, framePaint)
                canvas.drawLine(width - margin, height - margin, width - margin, height - margin - cornerLen, framePaint)

                val blink = ((localMs / 500L) % 2L == 0L)
                if (blink) {
                    val recDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.RED }
                    canvas.drawCircle(margin + 18f, margin + 22f, (width * 0.012f).coerceAtLeast(5f), recDot)
                }
                val recTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = (height * 0.045f).coerceAtLeast(16f)
                    typeface = Typeface.MONOSPACE
                }
                canvas.drawText("REC", margin + 34f, margin + 28f, recTxt)
            }
            else -> {
                VideoProceduralEffects.draw(
                    canvas = canvas,
                    width = width,
                    height = height,
                    rendererKey = fx.rendererKey,
                    intensity = intensity,
                    timeSec = timeSec,
                    progress = sweepRatio,
                    tintR = tintR,
                    tintG = tintG,
                    tintB = tintB,
                    directionDeg = effDirDeg,
                    seed = fx.presetId.hashCode()
                )
            }
        }
    }

    private fun drawTextOverlay(
        canvas: Canvas,
        width: Int,
        height: Int,
        item: TextOverlayItem,
        positionMs: Long
    ) {
        val elapsed = (positionMs - item.startMs).coerceAtLeast(0L)
        val total = (item.endMs - item.startMs).coerceAtLeast(1L)
        val speedMul = item.animSpeed.coerceIn(0.25f, 3.0f)
        val animElapsed = (elapsed * speedMul).toLong()
        val enterP = (animElapsed / 450f).coerceIn(0f, 1f)

        var displayStr = item.text
        var alphaFactor = 1f
        var scaleFactor = 1f
        var dyPx = 0f
        var dxPx = 0f

        var rotDeg = 0f
        var letterSpacingExtra = 0f
        var overrideColor: Int? = null
        var shadowColor: Int? = null

        when (item.animation) {
            TextAnimationStyle.NONE -> Unit
            TextAnimationStyle.FADE_UP -> {
                alphaFactor = enterP
                dyPx = (1f - enterP) * height * 0.05f
            }
            TextAnimationStyle.TYPEWRITER, TextAnimationStyle.HANDWRITING -> {
                val chars = ((elapsed / total.toFloat()).coerceIn(0f, 0.7f) / 0.7f * item.text.length)
                    .roundToInt().coerceIn(1, item.text.length)
                displayStr = item.text.substring(0, chars)
            }
            TextAnimationStyle.WORD_BY_WORD -> {
                val words = item.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (words.isNotEmpty()) {
                    val count = ((elapsed / total.toFloat()).coerceIn(0f, 0.72f) / 0.72f * words.size)
                        .roundToInt().coerceIn(1, words.size)
                    displayStr = words.take(count).joinToString(" ")
                }
            }
            TextAnimationStyle.BOUNCE_POP -> {
                scaleFactor = if (enterP < 0.7f) 0.5f + enterP * 0.9f else 1.13f - (enterP - 0.7f) * 0.43f
            }
            TextAnimationStyle.NEON_GLOW -> {
                alphaFactor = (0.75f + 0.25f * sin(elapsed / 250f)).coerceIn(0.4f, 1f)
                shadowColor = Color.rgb(16, 185, 129)
            }
            TextAnimationStyle.SLIDE_RTL -> {
                alphaFactor = enterP
                dxPx = -(1f - enterP) * width * 0.14f
            }
            TextAnimationStyle.LETTER_FLY -> {
                alphaFactor = enterP
                scaleFactor = 1.65f - 0.65f * enterP
                rotDeg = (1f - enterP) * -10f
            }
            TextAnimationStyle.THREE_D_EXTRUDE -> {
                scaleFactor = 0.88f + 0.12f * enterP
                shadowColor = Color.argb(230, 15, 23, 42)
            }
            TextAnimationStyle.GOLD_METALLIC -> {
                overrideColor = Color.rgb(251, 191, 36)
                shadowColor = Color.rgb(180, 83, 9)
                alphaFactor = enterP
            }
            TextAnimationStyle.FIRE_TEXT -> {
                overrideColor = Color.rgb(251, 146, 60)
                shadowColor = Color.rgb(239, 68, 68)
                scaleFactor = 0.96f + 0.04f * sin(elapsed / 120f)
            }
            TextAnimationStyle.ICE_TEXT -> {
                overrideColor = Color.rgb(186, 230, 253)
                shadowColor = Color.rgb(14, 165, 233)
                alphaFactor = enterP
            }
            TextAnimationStyle.EXPLODE_SCATTER -> {
                val exitP = ((elapsed - total * 0.78f) / (total * 0.22f)).coerceIn(0f, 1f)
                scaleFactor = if (enterP < 1f) 0.3f + 0.7f * enterP else 1f + exitP * 0.85f
                alphaFactor = (enterP * (1f - exitP)).coerceIn(0f, 1f)
            }
            TextAnimationStyle.CINEMATIC_TRACKING -> {
                alphaFactor = enterP
                letterSpacingExtra = 0.12f * enterP
                scaleFactor = 0.94f + 0.06f * (elapsed / total.toFloat()).coerceIn(0f, 1f)
            }
            TextAnimationStyle.FADE_IN_OUT -> {
                val exitP = ((elapsed - (total - 450L).coerceAtLeast(0L)) / 450f).coerceIn(0f, 1f)
                alphaFactor = (enterP * (1f - exitP)).coerceIn(0f, 1f)
            }
            TextAnimationStyle.GLOW_SHADOW -> {
                alphaFactor = enterP
                shadowColor = Color.argb(235, 255, 215, 110)
                scaleFactor = 0.95f + 0.05f * enterP
            }
            TextAnimationStyle.WAVE_FLOAT -> {
                alphaFactor = enterP
                dyPx = sin(elapsed / 260f) * height * 0.022f
                rotDeg = cos(elapsed / 340f) * 2.5f
            }
            TextAnimationStyle.GLITCH_TEXT -> {
                alphaFactor = if ((elapsed / 90L) % 11L == 0L) 0.72f else 1f
                dxPx = if ((elapsed / 80L) % 5L == 0L) width * 0.008f else 0f
            }
            TextAnimationStyle.CINEMATIC_TITLE -> {
                val exitP = ((elapsed - total * 0.82f) / (total * 0.18f)).coerceIn(0f, 1f)
                alphaFactor = (enterP * (1f - exitP)).coerceIn(0f, 1f)
                letterSpacingExtra = 0.18f * enterP
                scaleFactor = 0.92f + 0.08f * (elapsed / total.toFloat()).coerceIn(0f, 1f)
                shadowColor = Color.argb(200, 0, 0, 0)
            }
        }

        val kf = KeyframeInterpolator.evaluate(item.keyframes, elapsed)
        val combinedAlpha = (alphaFactor * item.opacity * kf.opacity).coerceIn(0f, 1f)
        val combinedScale = scaleFactor * kf.scale
        val combinedRot = rotDeg + item.rotationDeg + kf.rotationDeg
        val totalLetterSpacing = (letterSpacingExtra + item.letterSpacing).coerceIn(-0.08f, 0.5f)

        val scaleDensity = height / 480f
        val resolvedTypeface = resolveTypeface(item.fontKey, item.isBold)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = overrideColor ?: item.textColorHex.toInt()
            alpha = (combinedAlpha * 255).roundToInt().coerceIn(0, 255)
            textSize = (item.fontSizeSp * scaleDensity).coerceIn(18f, 96f)
            typeface = resolvedTypeface
            if (totalLetterSpacing != 0f) letterSpacing = totalLetterSpacing
            if (item.animation == TextAnimationStyle.THREE_D_EXTRUDE) {
                val sc = if (item.shadowRadius > 0.5f) item.shadowColorHex.toInt() else (shadowColor ?: Color.BLACK)
                setShadowLayer(item.shadowRadius.coerceAtLeast(4f), 4f * scaleDensity, 5f * scaleDensity, sc)
            } else if (item.shadowRadius > 0.5f) {
                setShadowLayer((item.shadowRadius * scaleDensity).coerceIn(1f, 36f), 0f, 2f * scaleDensity, item.shadowColorHex.toInt())
            } else if (shadowColor != null) {
                setShadowLayer(12f, 0f, 0f, shadowColor)
            }
        }

        val maxBoxWidth = (width * 0.84f).roundToInt().coerceAtLeast(120)
        val layout = StaticLayout.Builder.obtain(displayStr, 0, displayStr.length, textPaint, maxBoxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()

        val actualWidth = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) }?.coerceAtLeast(40f) ?: maxBoxWidth.toFloat()
        val padH = 20f * scaleDensity
        val padV = 10f * scaleDensity
        val cx = width * (item.xNorm + kf.offsetX) + dxPx
        val cy = height * (item.yNorm + kf.offsetY) + dyPx

        canvas.save()
        canvas.translate(cx, cy)
        if (combinedRot != 0f) canvas.rotate(combinedRot)
        canvas.scale(combinedScale, combinedScale)

        val bgAlpha = ((Color.alpha(item.bgColorHex.toInt())) * combinedAlpha).roundToInt().coerceIn(0, 255)
        if (bgAlpha > 0) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.bgColorHex.toInt()
                alpha = bgAlpha
            }
            val bgRect = RectF(
                -actualWidth / 2f - padH,
                -layout.height / 2f - padV,
                actualWidth / 2f + padH,
                layout.height / 2f + padV
            )
            canvas.drawRoundRect(bgRect, 14f * scaleDensity, 14f * scaleDensity, bgPaint)
        }

        canvas.translate(-maxBoxWidth / 2f, -layout.height / 2f)
        if (item.animation == TextAnimationStyle.THREE_D_EXTRUDE) {
            val depthPaint = TextPaint(textPaint).apply {
                clearShadowLayer()
                color = Color.argb((combinedAlpha * 210).roundToInt().coerceIn(0, 255), 15, 23, 42)
            }
            val depthLayout = StaticLayout.Builder.obtain(displayStr, 0, displayStr.length, depthPaint, maxBoxWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
            for (step in 5 downTo 1) {
                canvas.save()
                canvas.translate(step * 1.4f * scaleDensity, step * 1.7f * scaleDensity)
                depthLayout.draw(canvas)
                canvas.restore()
            }
        } else if (item.animation == TextAnimationStyle.GLITCH_TEXT) {
            val shift = (3.5f * scaleDensity) * (if ((elapsed / 70L) % 2L == 0L) 1f else -1f)
            val cyanPaint = TextPaint(textPaint).apply { color = Color.argb((combinedAlpha * 175).roundToInt(), 0, 240, 255); clearShadowLayer() }
            val pinkPaint = TextPaint(textPaint).apply { color = Color.argb((combinedAlpha * 175).roundToInt(), 255, 45, 115); clearShadowLayer() }
            canvas.save(); canvas.translate(shift, 0f)
            StaticLayout.Builder.obtain(displayStr, 0, displayStr.length, cyanPaint, maxBoxWidth).setAlignment(Layout.Alignment.ALIGN_CENTER).build().draw(canvas)
            canvas.restore()
            canvas.save(); canvas.translate(-shift, 0f)
            StaticLayout.Builder.obtain(displayStr, 0, displayStr.length, pinkPaint, maxBoxWidth).setAlignment(Layout.Alignment.ALIGN_CENTER).build().draw(canvas)
            canvas.restore()
        }
        if (item.strokeWidth > 0.2f) {
            val strokePaint = TextPaint(textPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = item.strokeWidth * scaleDensity * 2f
                strokeJoin = Paint.Join.ROUND
                color = item.strokeColorHex.toInt()
                alpha = (combinedAlpha * 255).roundToInt().coerceIn(0, 255)
                clearShadowLayer()
            }
            StaticLayout.Builder.obtain(displayStr, 0, displayStr.length, strokePaint, maxBoxWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
                .draw(canvas)
        }
        layout.draw(canvas)
        if (item.animation == TextAnimationStyle.CINEMATIC_TITLE) {
            val lineW = actualWidth * enterP
            val lineY = layout.height + 6f * scaleDensity
            val midX = maxBoxWidth * 0.5f
            val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((combinedAlpha * 210).roundToInt().coerceIn(0, 255), 255, 255, 255)
                strokeWidth = (2f * scaleDensity).coerceAtLeast(1.5f)
            }
            canvas.drawLine(midX - lineW * 0.5f, lineY, midX + lineW * 0.5f, lineY, rulePaint)
        }
        canvas.restore()
    }

    private fun resolveTypeface(fontKey: String, isBold: Boolean): Typeface {
        return com.example.ui.theme.StudioFontCatalog.resolveAndroidTypeface(appContext, fontKey, isBold)
    }

    fun extractRawClipFrame(
        clip: VideoTrackClip,
        localTimelineMs: Long,
        targetW: Int,
        targetH: Int
    ): Bitmap {
        val w = targetW.coerceAtLeast(16)
        val h = targetH.coerceAtLeast(16)
        if (clip.cutout.mode == CutoutMode.AI_CLOUD && clip.cutout.processedImagePath.isNotBlank()) {
            val procFile = File(clip.cutout.processedImagePath)
            if (procFile.exists()) {
                val pKey = "ai_co_${procFile.absolutePath}_${w}x$h"
                imageCache.get(pKey)?.takeIf { !it.isRecycled }?.let { return it }
                decodeScaledImage(procFile.absolutePath, w, h)?.let {
                    imageCache.put(pKey, it)
                    return it
                }
            }
        }
        if (clip.sourceType == VideoClipSourceType.COLOR_CARD || clip.sourceUri.isBlank()) {
            return createGradientCardBitmap(clip, w, h)
        }
        if (clip.sourceType == VideoClipSourceType.IMAGE) {
            val key = "${clip.sourceUri}_${w}x$h"
            imageCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
            val loaded = decodeScaledImage(clip.sourceUri, w, h)
            if (loaded != null) {
                imageCache.put(key, loaded)
                return loaded
            }
            return createGradientCardBitmap(clip, w, h)
        }

        val rawSpan = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(100L)
        val mappedOffset = SpeedCurveEvaluator.mapTimelineToSourceOffsetMs(
            localTimelineMs = localTimelineMs,
            rawSpanMs = rawSpan,
            baseSpeed = clip.speed,
            preset = clip.speedCurvePreset,
            customPoints = clip.speedCurvePoints
        )
        val sourceTimeMs = if (clip.reversed) {
            (clip.trimEndMs - mappedOffset).coerceIn(clip.trimStartMs, clip.trimEndMs)
        } else {
            (clip.trimStartMs + mappedOffset).coerceIn(clip.trimStartMs, clip.trimEndMs)
        }.coerceIn(0L, clip.sourceDurationMs.coerceAtLeast(500L))

        val instSpeed = SpeedCurveEvaluator.instantaneousSpeed(
            mappedOffset, rawSpan, clip.speed, clip.speedCurvePreset, clip.speedCurvePoints
        )
        val stepMs = 66L
        val quantizedMs = (sourceTimeMs / stepMs) * stepMs
        val frac = ((sourceTimeMs - quantizedMs).toFloat() / stepMs.toFloat()).coerceIn(0f, 1f)

        if (clip.slowMoMode != SlowMoInterpolationMode.NONE && instSpeed < 0.98f && frac in 0.08f..0.92f) {
            val nextMs = (quantizedMs + stepMs).coerceAtMost(clip.sourceDurationMs.coerceAtLeast(500L))
            val fracBucket = (frac * 10f).roundToInt()
            val interpKey = "${clip.sourceUri}_${quantizedMs}_${nextMs}_${fracBucket}_${clip.slowMoMode.key}_${w}x$h"
            videoFrameCache.get(interpKey)?.takeIf { !it.isRecycled }?.let { return it }

            val keyA = "${clip.sourceUri}_${quantizedMs}_${w}x$h"
            val keyB = "${clip.sourceUri}_${nextMs}_${w}x$h"
            val frameA = videoFrameCache.get(keyA)?.takeIf { !it.isRecycled }
                ?: extractVideoFrame(clip.sourceUri, quantizedMs, w, h)?.also { videoFrameCache.put(keyA, it) }
            val frameB = videoFrameCache.get(keyB)?.takeIf { !it.isRecycled }
                ?: extractVideoFrame(clip.sourceUri, nextMs, w, h)?.also { videoFrameCache.put(keyB, it) }
            if (frameA != null && frameB != null) {
                val blended = VideoSlowMoInterpolator.interpolate(frameA, frameB, frac, clip.slowMoMode)
                videoFrameCache.put(interpKey, blended)
                return blended
            }
            if (frameA != null) return frameA
        }

        val vKey = "${clip.sourceUri}_${quantizedMs}_${w}x$h"
        videoFrameCache.get(vKey)?.takeIf { !it.isRecycled }?.let { return it }

        val frame = extractVideoFrame(clip.sourceUri, quantizedMs, w, h)
        if (frame != null) {
            videoFrameCache.put(vKey, frame)
            return frame
        }
        return createGradientCardBitmap(clip, w, h)
    }

    private fun loadClipFrame(
        clip: VideoTrackClip,
        localTimelineMs: Long,
        targetW: Int,
        targetH: Int
    ): Bitmap {
        val raw = extractRawClipFrame(clip, localTimelineMs, targetW, targetH)
        val needsChroma = clip.chromaKey.enabled
        val needsSmartCutout = clip.cutout.mode == CutoutMode.SMART_BORDER
        val needsBeauty = clip.beauty.isActive
        if (!needsChroma && !needsSmartCutout && !needsBeauty) return raw

        val qMs = if (clip.sourceType == VideoClipSourceType.VIDEO) (localTimelineMs / 66L) * 66L else 0L
        val pKey = "${clip.id}_${qMs}_${targetW}x${targetH}_${clip.chromaKey.hashCode()}_${clip.cutout.hashCode()}_${clip.beauty.hashCode()}_${clip.reversed}_${clip.speedCurvePreset.key}"
        processedFrameCache.get(pKey)?.takeIf { !it.isRecycled }?.let { return it }

        var current = raw
        if (needsChroma) {
            val next = VideoPixelProcessor.applyChromaKey(current, clip.chromaKey)
            if (current !== raw && next !== current) current.recycle()
            current = next
        }
        if (needsSmartCutout) {
            val next = VideoPixelProcessor.applySmartBorderCutout(current, clip.cutout)
            if (current !== raw && next !== current) current.recycle()
            current = next
        }
        if (needsBeauty) {
            val next = VideoPixelProcessor.applyBeautyRetouch(current, clip.beauty)
            if (current !== raw && next !== current) current.recycle()
            current = next
        }
        if (current !== raw) processedFrameCache.put(pKey, current)
        return current
    }

    private fun decodeScaledImage(pathOrUri: String, targetW: Int, targetH: Int): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (pathOrUri.startsWith("content://")) {
            appContext.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } else {
            BitmapFactory.decodeFile(pathOrUri, opts)
        }
        var sample = 1
        while (opts.outWidth / (sample * 2) >= targetW && opts.outHeight / (sample * 2) >= targetH) {
            sample *= 2
        }
        val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = if (pathOrUri.startsWith("content://")) {
            appContext.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use {
                BitmapFactory.decodeStream(it, null, decOpts)
            }
        } else {
            BitmapFactory.decodeFile(pathOrUri, decOpts)
        } ?: return@runCatching null
        scaleProportionally(raw, targetW, targetH)
    }.getOrNull()

    private fun extractVideoFrame(pathOrUri: String, timeMs: Long, targetW: Int, targetH: Int): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            if (pathOrUri.startsWith("content://")) {
                retriever.setDataSource(appContext, Uri.parse(pathOrUri))
            } else {
                retriever.setDataSource(pathOrUri)
            }
            val raw = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return@runCatching null
            scaleProportionally(raw, targetW, targetH)
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    private fun scaleProportionally(raw: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val rw = raw.width.coerceAtLeast(1)
        val rh = raw.height.coerceAtLeast(1)
        val maxSide = maxOf(targetW, targetH).coerceAtLeast(16)
        val scale = minOf(maxSide.toFloat() / rw.toFloat(), maxSide.toFloat() / rh.toFloat(), 1f)
        if (scale >= 0.99f) return raw
        val outW = (rw * scale).roundToInt().coerceAtLeast(16)
        val outH = (rh * scale).roundToInt().coerceAtLeast(16)
        val scaled = Bitmap.createScaledBitmap(raw, outW, outH, true)
        if (scaled !== raw && !raw.isRecycled) raw.recycle()
        return scaled
    }

    private fun createGradientCardBitmap(clip: VideoTrackClip, width: Int, height: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(16), height.coerceAtLeast(16), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val accent = clip.accentColorHex.toInt()
        val p = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                Color.rgb(10, 18, 28),
                Color.argb(255, Color.red(accent) / 2 + 10, Color.green(accent) / 2 + 18, Color.blue(accent) / 2 + 20),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(Rect(0, 0, width, height), p)
        return bmp
    }
}
