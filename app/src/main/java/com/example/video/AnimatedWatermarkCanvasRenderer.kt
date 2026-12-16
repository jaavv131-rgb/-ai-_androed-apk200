package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.util.LruCache
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared deterministic choreography math used identically by both the Jetpack Compose
 * animated watermark and the native Android Canvas MP4 video export renderer.
 * Every periodic component uses integer harmonics of 2*PI so loop=0 matches loop=1 seamlessly.
 */
object WatermarkChoreography {
    const val ENTRANCE_DURATION_MS: Long = 1150L
    const val LOOP_DURATION_MS: Long = 4200L
    const val DEFAULT_BRAND_LABEL: String = "SHOR AI"

    data class ParticleState(
        val xNorm: Float,
        val yNorm: Float,
        val radiusScale: Float,
        val alpha: Float,
        val inFront: Boolean,
        val colorIndex: Int
    )

    fun entranceEased(raw: Float): Float {
        val t = raw.coerceIn(0f, 1f)
        return 1f - (1f - t).pow(3)
    }

    fun entranceFromTimeMs(positionMs: Long): Float {
        val raw = (positionMs.coerceAtLeast(0L).toFloat() / ENTRANCE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        return entranceEased(raw)
    }

    fun loopPhaseFromTimeMs(positionMs: Long): Float {
        val mod = ((positionMs % LOOP_DURATION_MS) + LOOP_DURATION_MS) % LOOP_DURATION_MS
        return mod.toFloat() / LOOP_DURATION_MS.toFloat()
    }

    private fun normalizeLoop(loop: Float): Float {
        val m = ((loop % 1f) + 1f) % 1f
        return if (m >= 1f - 1e-6f) 0f else m
    }

    fun breathScale(loop: Float): Float {
        val t = normalizeLoop(loop)
        return 1f + 0.024f * sin(2.0 * PI * t).toFloat()
    }

    fun floatOffsetNorm(loop: Float): Float {
        val t = normalizeLoop(loop)
        return -0.022f * sin(2.0 * PI * t - 0.55).toFloat()
    }

    fun glowPulse(loop: Float): Float {
        val t = normalizeLoop(loop)
        return 0.68f + 0.32f * (0.5f + 0.5f * sin(2.0 * PI * t).toFloat())
    }

    /**
     * Returns normalized sweep position in -0.5..1.5 during the active specular glint window,
     * or null when resting between sweeps for a refined, non-frantic cinema reflection.
     */
    fun sheenProgress(loop: Float): Float? {
        val t = normalizeLoop(loop)
        val start = 0.14f
        val end = 0.44f
        if (t < start || t > end) return null
        val u = (t - start) / (end - start)
        val eased = u * u * (3f - 2f * u)
        return -0.45f + 1.90f * eased
    }

    /**
     * Computes deterministic 3D-depth orbiting particles across two tilted elliptical rings.
     */
    fun computeParticles(loop: Float, count: Int): List<ParticleState> {
        if (count <= 0) return emptyList()
        val t = normalizeLoop(loop)
        val out = ArrayList<ParticleState>(count)
        for (i in 0 until count) {
            val outerRing = i % 2 == 0
            val tiltRad = if (outerRing) Math.toRadians(24.0) else Math.toRadians(-32.0)
            val rx = if (outerRing) 0.56f else 0.48f
            val ry = if (outerRing) 0.25f else 0.21f
            val direction = if (outerRing) 1.0 else -1.0
            val angle = direction * 2.0 * PI * t + (i.toDouble() / count.toDouble()) * 2.0 * PI
            val lx = (cos(angle) * rx).toFloat()
            val ly = (sin(angle) * ry).toFloat()
            val depth = sin(angle).toFloat() // -1 (behind) .. +1 (front)
            val cosT = cos(tiltRad).toFloat()
            val sinT = sin(tiltRad).toFloat()
            val x = lx * cosT - ly * sinT
            val y = lx * sinT + ly * cosT
            val twinkle = 0.55f + 0.45f * sin(2.0 * PI * t * 3.0 + i * 1.15).toFloat()
            val depthNorm = (depth + 1f) * 0.5f
            out.add(
                ParticleState(
                    xNorm = x,
                    yNorm = y,
                    radiusScale = 0.55f + 0.70f * depthNorm,
                    alpha = ((0.22f + 0.72f * depthNorm) * twinkle).coerceIn(0.08f, 1f),
                    inFront = depth >= -1e-4f,
                    colorIndex = i % 4
                )
            )
        }
        return out
    }
}

/**
 * Decodes and caches the original logo bitmap with a smooth dark-obsidian-to-transparent alpha key
 * so it floats cleanly over any UI or video frame without an opaque black rectangle.
 */
object WatermarkLogoCache {
    private val cache = LruCache<Int, Bitmap>(4)

    fun bucketForPx(targetPx: Int): Int = when {
        targetPx <= 96 -> 96
        targetPx <= 160 -> 160
        else -> 256
    }

    @Synchronized
    fun getTransparentLogo(context: Context, targetPx: Int): Bitmap? {
        val bucket = bucketForPx(targetPx)
        cache.get(bucket)?.let { if (!it.isRecycled) return it }
        return runCatching {
            val res = context.applicationContext.resources
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(res, R.drawable.ic_sham_logo_src_1796970706098, bounds)
            val maxDim = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sample = 1
            while (maxDim / (sample * 2) >= bucket) sample *= 2
            val decoded = BitmapFactory.decodeResource(
                res,
                R.drawable.ic_sham_logo_src_1796970706098,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            ) ?: return null

            val scaled = if (decoded.width != bucket || decoded.height != bucket) {
                Bitmap.createScaledBitmap(decoded, bucket, bucket, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val out = Bitmap.createBitmap(bucket, bucket, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(bucket * bucket)
            scaled.getPixels(pixels, 0, bucket, 0, 0, bucket, bucket)
            if (scaled !== out) scaled.recycle()

            val half = bucket * 0.5f
            val invHalf = 1f / half.coerceAtLeast(1f)
            for (y in 0 until bucket) {
                val dy = (y - half) * invHalf
                val rowOffset = y * bucket
                for (x in 0 until bucket) {
                    val dx = (x - half) * invHalf
                    val px = pixels[rowOffset + x]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    val chroma = maxC - minC
                    // Smoothly key out deep obsidian JPEG matte while keeping emerald/blue rim glow & silver intact
                    val energy = maxC + chroma * 0.85f
                    val rawA = ((energy - 26f) / 40f).coerceIn(0f, 1f)
                    val smoothA = rawA * rawA * (3f - 2f * rawA)
                    // Soft radial vignette at the very outer square margin to eliminate edge artifacts
                    val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                    val edgeFade = (1f - ((dist - 0.84f) / 0.16f).coerceIn(0f, 1f))
                    val finalA = (smoothA * edgeFade * 255f).roundToInt().coerceIn(0, 255)
                    pixels[rowOffset + x] = (finalA shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            out.setPixels(pixels, 0, bucket, 0, 0, bucket, bucket)
            cache.put(bucket, out)
            out
        }.getOrNull()
    }
}

/**
 * Native Android Canvas renderer for frame-accurate animated watermark compositing on exported MP4 videos.
 * Renders directly onto the frame with a transparent background and proportional corner sizing.
 */
object AnimatedWatermarkCanvasRenderer {
    private val particleColors = intArrayOf(
        Color.rgb(0, 230, 118),   // Emerald
        Color.rgb(77, 255, 174),  // Mint bright
        Color.rgb(0, 229, 255),   // Cyan neon
        Color.rgb(96, 165, 250)   // Electric blue soft
    )

    private val emeraldColor = Color.rgb(0, 230, 118)
    private val emeraldBright = Color.rgb(77, 255, 174)
    private val cyanNeon = Color.rgb(0, 229, 255)
    private val blueSoft = Color.rgb(59, 130, 246)

    fun drawWatermark(
        context: Context,
        canvas: Canvas,
        frameWidth: Int,
        frameHeight: Int,
        positionMs: Long,
        brandLabel: String = WatermarkChoreography.DEFAULT_BRAND_LABEL,
        opacity: Float = 0.86f
    ) {
        if (frameWidth <= 0 || frameHeight <= 0 || opacity <= 0.01f) return
        val shortEdge = min(frameWidth, frameHeight).toFloat()
        val emblemSize = (shortEdge * 0.072f).coerceIn(22f, 108f)
        val margin = (shortEdge * 0.032f).coerceIn(10f, 44f)

        val entrance = WatermarkChoreography.entranceFromTimeMs(positionMs)
        val loop = WatermarkChoreography.loopPhaseFromTimeMs(positionMs)
        val masterAlpha = (opacity * (0.15f + 0.85f * entrance)).coerceIn(0f, 1f)
        val breath = WatermarkChoreography.breathScale(loop)
        val entryScale = 0.74f + 0.26f * entrance
        val floatY = emblemSize * WatermarkChoreography.floatOffsetNorm(loop) + (1f - entrance) * emblemSize * 0.16f

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (emblemSize * 0.44f).coerceIn(10f, 44f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.10f
        }
        val cleanLabel = brandLabel.trim().ifEmpty { WatermarkChoreography.DEFAULT_BRAND_LABEL }
        val splitIdx = cleanLabel.lastIndexOf(' ')
        val primaryWord = if (splitIdx > 0) cleanLabel.substring(0, splitIdx + 1) else cleanLabel
        val accentWord = if (splitIdx > 0) cleanLabel.substring(splitIdx + 1) else ""
        val labelWidth = textPaint.measureText(cleanLabel)
        val gap = emblemSize * 0.22f
        val totalWidth = emblemSize + gap + labelWidth

        val left = (frameWidth - margin - totalWidth).coerceAtLeast(margin)
        val cx = left + emblemSize * 0.5f
        val cy = (frameHeight - margin - emblemSize * 0.5f).coerceAtLeast(margin) + floatY

        val particles = WatermarkChoreography.computeParticles(loop, if (emblemSize >= 48f) 8 else 6)
        val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        fun drawParticleList(front: Boolean) {
            particles.forEach { pt ->
                if (pt.inFront != front) return@forEach
                val px = cx + pt.xNorm * emblemSize * entryScale
                val py = cy + pt.yNorm * emblemSize * entryScale
                val r = (emblemSize * 0.038f * pt.radiusScale).coerceAtLeast(1.1f)
                val a = (pt.alpha * masterAlpha * 255f).roundToInt().coerceIn(0, 255)
                particlePaint.color = particleColors[pt.colorIndex]
                particlePaint.alpha = (a * 0.45f).roundToInt()
                canvas.drawCircle(px, py, r * 2.1f, particlePaint)
                particlePaint.alpha = a
                canvas.drawCircle(px, py, r, particlePaint)
                if (front) {
                    particlePaint.color = Color.WHITE
                    particlePaint.alpha = (a * 0.8f).roundToInt()
                    canvas.drawCircle(px, py, r * 0.45f, particlePaint)
                }
            }
        }

        // 1. Back orbiting micro light particles
        drawParticleList(front = false)

        // 2. Animated emerald-green pulsing radial aura
        val pulse = WatermarkChoreography.glowPulse(loop)
        val auraRadius = emblemSize * 0.86f * entryScale * (0.94f + 0.08f * pulse)
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, auraRadius.coerceAtLeast(1f),
                intArrayOf(
                    Color.argb((125 * pulse * masterAlpha).roundToInt(), 0, 230, 118),
                    Color.argb((58 * pulse * masterAlpha).roundToInt(), 59, 130, 246),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, auraRadius, auraPaint)

        // 3. Rotating emerald-cyan sweep halo ring
        val ringRadius = emblemSize * 0.52f * entryScale * breath
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (emblemSize * 0.036f).coerceAtLeast(1.1f)
            val sweep = SweepGradient(
                cx, cy,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb((190 * masterAlpha).roundToInt(), 0, 230, 118),
                    Color.argb((170 * masterAlpha).roundToInt(), 0, 229, 255),
                    Color.argb((110 * masterAlpha).roundToInt(), 59, 130, 246),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.25f, 0.5f, 0.72f, 1f)
            )
            val m = Matrix().apply { postRotate(loop * 360f, cx, cy) }
            sweep.setLocalMatrix(m)
            shader = sweep
        }
        canvas.drawCircle(cx, cy, ringRadius, ringPaint)

        // 4. Original transparent-keyed logo + progressive AI-construction reveal + diagonal light sweep
        val logoSize = emblemSize * 0.96f * entryScale * breath
        val dst = RectF(cx - logoSize * 0.5f, cy - logoSize * 0.5f, cx + logoSize * 0.5f, cy + logoSize * 0.5f)
        val logoBmp = WatermarkLogoCache.getTransparentLogo(context, logoSize.roundToInt().coerceAtLeast(48))

        val saveLayer = canvas.saveLayer(dst.left - 4f, dst.top - 4f, dst.right + 4f, dst.bottom + 4f, null)
        if (logoBmp != null) {
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (masterAlpha * entrance * 255f).roundToInt().coerceIn(0, 255)
            }
            if (entrance < 0.99f) {
                canvas.save()
                val revealBottom = dst.top + dst.height() * entrance
                canvas.clipRect(dst.left, dst.top, dst.right, revealBottom)
                canvas.drawBitmap(logoBmp, null, dst, bmpPaint)
                canvas.restore()
            } else {
                canvas.drawBitmap(logoBmp, null, dst, bmpPaint)
            }
        }

        // Diagonal glossy light reflection sweep across the logo
        val sheen = WatermarkChoreography.sheenProgress(loop)
        if (sheen != null && entrance > 0.45f) {
            val sx = dst.left + dst.width() * sheen
            val bandW = dst.width() * 0.34f
            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                shader = LinearGradient(
                    sx - bandW, dst.top, sx + bandW, dst.bottom,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb((175 * masterAlpha).roundToInt(), 220, 255, 240),
                        Color.argb((210 * masterAlpha).roundToInt(), 255, 255, 255),
                        Color.argb((110 * masterAlpha).roundToInt(), 0, 230, 118),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.35f, 0.5f, 0.65f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(dst, sheenPaint)
        }
        canvas.restoreToCount(saveLayer)

        // 5. Progressive AI-construction Rub el Hizb geometric trace (strong on entrance, subtle comet in loop)
        drawRubElHizbTrace(
            canvas = canvas,
            cx = cx,
            cy = cy,
            radius = logoSize * 0.44f,
            entrance = entrance,
            loop = loop,
            masterAlpha = masterAlpha,
            strokeW = (emblemSize * 0.028f).coerceAtLeast(1f)
        )

        // Horizontal AI scanline during entrance build
        if (entrance in 0.03f..0.97f) {
            val scanY = dst.top + dst.height() * entrance
            val scanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = (emblemSize * 0.03f).coerceAtLeast(1.2f)
                shader = LinearGradient(
                    dst.left, scanY, dst.right, scanY,
                    intArrayOf(Color.TRANSPARENT, emeraldBright, Color.WHITE, cyanNeon, Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawLine(dst.left, scanY, dst.right, scanY, scanPaint)
        }

        // 6. Front orbiting micro light particles
        drawParticleList(front = true)

        // 7. Crisp transparent-backed wordmark ("SHOR AI") with subtle dark halo for universal contrast
        val textAlpha = (masterAlpha * ((entrance - 0.18f) / 0.82f).coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        if (textAlpha > 4) {
            val tx = left + emblemSize + gap + (1f - entrance) * (emblemSize * 0.12f)
            val fm = textPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) * 0.5f

            val shadowPaint = Paint(textPaint).apply {
                color = Color.argb((textAlpha * 0.68f).roundToInt(), 4, 8, 14)
                style = Paint.Style.STROKE
                strokeWidth = (textPaint.textSize * 0.18f).coerceAtLeast(1.8f)
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawText(cleanLabel, tx, baseline, shadowPaint)

            textPaint.style = Paint.Style.FILL
            textPaint.color = Color.argb(textAlpha, 243, 244, 246)
            canvas.drawText(primaryWord, tx, baseline, textPaint)
            if (accentWord.isNotEmpty()) {
                val pWidth = textPaint.measureText(primaryWord)
                textPaint.color = Color.argb(textAlpha, 0, 230, 118)
                canvas.drawText(accentWord, tx + pWidth, baseline, textPaint)
            }
        }
    }

    private fun drawRubElHizbTrace(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        entrance: Float,
        loop: Float,
        masterAlpha: Float,
        strokeW: Float
    ) {
        val side = radius * 1.38f
        val corner = side * 0.14f
        val rect = RectF(cx - side * 0.5f, cy - side * 0.5f, cx + side * 0.5f, cy + side * 0.5f)
        val sq1 = Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) }
        val sq2 = Path(sq1).apply {
            transform(Matrix().apply { postRotate(45f, cx, cy) })
        }

        val pm = PathMeasure()
        val seg = Path()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        if (entrance < 0.99f) {
            val fadeOut = (1f - ((entrance - 0.72f) / 0.28f).coerceIn(0f, 1f))
            val alpha = ((0.35f + 0.65f * fadeOut) * masterAlpha * 255f).roundToInt().coerceIn(0, 255)
            paint.color = Color.argb(alpha, 77, 255, 174)
            pm.setPath(sq1, false)
            seg.reset()
            pm.getSegment(0f, pm.length * (entrance * 1.15f).coerceIn(0f, 1f), seg, true)
            canvas.drawPath(seg, paint)

            paint.color = Color.argb(alpha, 0, 229, 255)
            pm.setPath(sq2, false)
            seg.reset()
            pm.getSegment(0f, pm.length * ((entrance - 0.14f) / 0.86f).coerceIn(0f, 1f), seg, true)
            canvas.drawPath(seg, paint)
        } else {
            // Subtle traveling holographic trace comet along both squares in seamless loop
            val traceAlpha = (0.34f * masterAlpha * 255f).roundToInt().coerceIn(0, 255)
            paint.shader = LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                emeraldColor, blueSoft, Shader.TileMode.CLAMP
            )
            paint.alpha = traceAlpha
            listOf(sq1 to loop, sq2 to ((loop + 0.5f) % 1f)).forEach { (path, phase) ->
                pm.setPath(path, false)
                val len = pm.length
                val span = len * 0.22f
                val start = phase * len
                val end = start + span
                seg.reset()
                if (end <= len) {
                    pm.getSegment(start, end, seg, true)
                } else {
                    pm.getSegment(start, len, seg, true)
                    pm.getSegment(0f, end - len, seg, true)
                }
                canvas.drawPath(seg, paint)
            }
        }
    }
}
