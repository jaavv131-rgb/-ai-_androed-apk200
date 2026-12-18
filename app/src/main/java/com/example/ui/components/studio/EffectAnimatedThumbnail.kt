package com.example.ui.components.studio

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Camera
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.example.video.AudioDspAndMixer
import com.example.video.AudioTrackClip
import com.example.video.EffectCategory
import com.example.video.EffectPreset
import com.example.video.PreviewModelAssets
import com.example.video.PreviewModelPose
import com.example.video.SfxWaveStyle
import com.example.video.VideoEffectTransformEngine
import com.example.video.VideoProceduralEffects
import com.example.video.VideoProceduralEffectsExtended
import com.example.video.VideoTransitionType
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val PIXEL_THUMB_SIZE = 96
private const val HI_THUMB_SIZE = 192

private object ThumbnailBitmapCache {
    private val fileCache = LruCache<String, ImageBitmap>(48)
    private val renderedCache = LruCache<String, ImageBitmap>(120)

    @Volatile private var frontPixelBmp: Bitmap? = null
    @Volatile private var backPixelBmp: Bitmap? = null
    @Volatile private var frontHiBmp: Bitmap? = null
    @Volatile private var backHiBmp: Bitmap? = null
    @Volatile private var frontImageBmp: ImageBitmap? = null
    @Volatile private var backImageBmp: ImageBitmap? = null

    fun getModelPixel(res: Resources, useFront: Boolean): Bitmap {
        val cached = if (useFront) frontPixelBmp else backPixelBmp
        if (cached != null && !cached.isRecycled) return cached
        return synchronized(this) {
            val again = if (useFront) frontPixelBmp else backPixelBmp
            if (again != null && !again.isRecycled) again
            else {
                val loaded = if (useFront) {
                    PreviewModelAssets.loadFrontSquare(res, PIXEL_THUMB_SIZE)
                } else {
                    PreviewModelAssets.loadBackSquare(res, PIXEL_THUMB_SIZE)
                }
                if (useFront) frontPixelBmp = loaded else backPixelBmp = loaded
                loaded
            }
        }
    }

    fun getModelHi(res: Resources, useFront: Boolean): Bitmap {
        val cached = if (useFront) frontHiBmp else backHiBmp
        if (cached != null && !cached.isRecycled) return cached
        return synchronized(this) {
            val again = if (useFront) frontHiBmp else backHiBmp
            if (again != null && !again.isRecycled) again
            else {
                val loaded = if (useFront) {
                    PreviewModelAssets.loadFrontSquare(res, HI_THUMB_SIZE)
                } else {
                    PreviewModelAssets.loadBackSquare(res, HI_THUMB_SIZE)
                }
                if (useFront) frontHiBmp = loaded else backHiBmp = loaded
                loaded
            }
        }
    }

    fun getModelImageBitmap(res: Resources, useFront: Boolean): ImageBitmap {
        val cached = if (useFront) frontImageBmp else backImageBmp
        if (cached != null) return cached
        return synchronized(this) {
            val again = if (useFront) frontImageBmp else backImageBmp
            if (again != null) again
            else {
                val img = getModelHi(res, useFront).asImageBitmap()
                if (useFront) frontImageBmp = img else backImageBmp = img
                img
            }
        }
    }

    fun loadFile(path: String): ImageBitmap? {
        if (path.isBlank()) return null
        fileCache.get(path)?.let { return it }
        return runCatching {
            val file = File(path)
            if (!file.exists() || !file.isFile) return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            val maxSide = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = (maxSide / 192).coerceAtLeast(1)
            }
            BitmapFactory.decodeFile(path, decodeOpts)?.asImageBitmap()?.also {
                fileCache.put(path, it)
            }
        }.getOrNull()
    }

    fun getOrRenderPixelEffect(
        res: Resources,
        preset: EffectPreset,
        useFront: Boolean,
        bucket: Int,
        seed: Int
    ): ImageBitmap? {
        val key = "${preset.id}|${if (useFront) "f" else "b"}|$bucket"
        renderedCache.get(key)?.let { return it }
        return runCatching {
            val base = getModelPixel(res, useFront)
            val p = (bucket.toFloat() / 6f).coerceIn(0f, 1f)
            val durMs = preset.defaultTweaks.durationMs.coerceAtLeast(1000L)
            val localMs = (p * durMs).toLong()
            val work = Bitmap.createBitmap(PIXEL_THUMB_SIZE, PIXEL_THUMB_SIZE, Bitmap.Config.ARGB_8888)
            val c = AndroidCanvas(work)
            val transform = VideoEffectTransformEngine.computeTransform(
                preset.rendererKey, preset.defaultTweaks, 1f, localMs, durMs, PIXEL_THUMB_SIZE, PIXEL_THUMB_SIZE
            )
            c.save()
            VideoEffectTransformEngine.applyTransformToCanvas(c, transform, PIXEL_THUMB_SIZE, PIXEL_THUMB_SIZE)
            c.drawBitmap(base, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            c.restore()

            val processed = VideoEffectTransformEngine.applyPixelEffect(
                work, preset.rendererKey, preset.defaultTweaks, 1f, localMs, durMs
            )
            val out = if (processed === work) work else {
                work.recycle()
                processed
            }
            val outCanvas = AndroidCanvas(out)
            val (effP, effT, effDir) = VideoEffectTransformEngine.effectiveTiming(preset.defaultTweaks, localMs, durMs)
            val tintInt = preset.defaultTweaks.tintColorHex.toInt()
            VideoProceduralEffects.draw(
                canvas = outCanvas,
                width = PIXEL_THUMB_SIZE,
                height = PIXEL_THUMB_SIZE,
                rendererKey = preset.rendererKey,
                intensity = preset.defaultTweaks.intensity,
                timeSec = effT,
                progress = effP,
                tintR = AndroidColor.red(tintInt),
                tintG = AndroidColor.green(tintInt),
                tintB = AndroidColor.blue(tintInt),
                directionDeg = effDir,
                seed = seed
            )
            out.asImageBitmap().also { renderedCache.put(key, it) }
        }.getOrNull()
    }
}

/**
 * Circular/square crisp avatar displaying one of the user's two exact bundled preview photos.
 */
@Composable
fun PreviewModelAvatar(
    useFront: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val res = LocalContext.current.resources
    val img = remember(useFront) { ThumbnailBitmapCache.getModelImageBitmap(res, useFront) }
    Image(
        bitmap = img,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

/**
 * True-parity live-animated effect preview tile backed by the SAME
 * [VideoEffectTransformEngine], [VideoProceduralEffects], and [AudioDspAndMixer]
 * used during real timeline preview and MP4 export.
 */
@Composable
fun EffectAnimatedThumbnail(
    preset: EffectPreset,
    phase: Float,
    modifier: Modifier = Modifier,
    modelPose: PreviewModelPose = PreviewModelPose.AUTO
) {
    val resources = LocalContext.current.resources
    val useFront = remember(preset.id, preset.catalogIndex, preset.category, modelPose) {
        PreviewModelAssets.shouldUseFrontFor(preset, modelPose)
    }
    val tint = Color(preset.defaultTweaks.tintColorHex)
    val speed = preset.defaultTweaks.speed.coerceIn(0.4f, 2.2f)
    val p = (phase * speed) % 1f
    val seed = remember(preset.id) { abs(preset.id.hashCode()) }

    val customBitmap = remember(preset.customAssetPath) {
        if (preset.rendererKey == "custom_image_overlay" && preset.customAssetPath.isNotBlank()) {
            ThumbnailBitmapCache.loadFile(preset.customAssetPath)
        } else null
    }

    val waveformBars = remember(preset.id, preset.sfxWaveStyle, preset.defaultTweaks.reversed) {
        if (preset.category == EffectCategory.AUDIO_SFX || preset.category == EffectCategory.AUDIO_VOICE_FX) {
            AudioDspAndMixer.generateWaveformPreviewBars(
                clip = AudioTrackClip(
                    id = preset.id,
                    title = "",
                    sfxWaveStyle = preset.sfxWaveStyle ?: SfxWaveStyle.WHOOSH,
                    reversed = preset.defaultTweaks.reversed
                ),
                barCount = 12
            )
        } else emptyList()
    }

    val camera = remember { Camera() }
    val matrix = remember { Matrix() }
    val dstRect = remember { Rect() }
    val blitPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(StudioThemeTokens.TileBg)
            .clipToBounds()
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Canvas(Modifier.fillMaxSize()) {
                val x = (p * 1.8f - 0.4f) * size.width
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.24f), Color.Transparent),
                        start = Offset(x - size.width * 0.2f, 0f),
                        end = Offset(x + size.width * 0.2f, size.height)
                    )
                )
            }
            return@Box
        }

        val isPixel = remember(preset.rendererKey) {
            VideoEffectTransformEngine.isPixelEffect(preset.rendererKey)
        }

        if (isPixel) {
            val bucket = (p * 6f).toInt().coerceIn(0, 5)
            val rendered = remember(preset.id, useFront, bucket) {
                ThumbnailBitmapCache.getOrRenderPixelEffect(resources, preset, useFront, bucket, seed)
            }
            if (rendered != null) {
                Canvas(Modifier.fillMaxSize()) {
                    drawImage(
                        image = rendered,
                        dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
                    )
                }
                return@Box
            }
        }

        val frontImg = remember { ThumbnailBitmapCache.getModelImageBitmap(resources, useFront = true) }
        val backImg = remember { ThumbnailBitmapCache.getModelImageBitmap(resources, useFront = false) }
        val modelHi = remember(useFront) { ThumbnailBitmapCache.getModelHi(resources, useFront) }

        Canvas(Modifier.fillMaxSize()) {
            val dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
            when (preset.category) {
                EffectCategory.TRANSITION -> {
                    val mapped = VideoTransitionType.fromKey(preset.rendererKey)
                        .takeIf { it != VideoTransitionType.NONE } ?: VideoTransitionType.CROSSFADE
                    val tp = if (preset.defaultTweaks.reversed) 1f - p else p
                    val sceneA = if (modelPose == PreviewModelPose.BACK) backImg else frontImg
                    val sceneB = if (modelPose == PreviewModelPose.BACK) frontImg else backImg
                    drawTransitionFrame(mapped, tp, sceneA, sceneB)
                }
                EffectCategory.AUDIO_SFX, EffectCategory.AUDIO_VOICE_FX -> {
                    val bg = if (useFront) frontImg else backImg
                    drawImage(image = bg, dstSize = dstSize, alpha = 0.28f)
                    drawRect(Brush.verticalGradient(listOf(Color(0xB80E1016), Color(0xDC141620))))
                    drawAudioWaveformBars(waveformBars, tint, p)
                }
                EffectCategory.TEXT_ANIM, EffectCategory.ARABIC_LETTERS -> {
                    val w = dstSize.width
                    val h = dstSize.height
                    val durMs = preset.defaultTweaks.durationMs.coerceAtLeast(1000L)
                    val localMs = (p * durMs).toLong()
                    val (effP, effT, effDir) = VideoEffectTransformEngine.effectiveTiming(preset.defaultTweaks, localMs, durMs)
                    val tintInt = preset.defaultTweaks.tintColorHex.toInt()
                    val bg = if (useFront) frontImg else backImg
                    drawImage(image = bg, dstSize = dstSize)
                    drawRect(Brush.verticalGradient(listOf(Color(0x66080A10), Color(0x990A0D16))))
                    drawIntoCanvas { canvas ->
                        VideoProceduralEffectsExtended.draw(
                            canvas = canvas.nativeCanvas,
                            width = w,
                            height = h,
                            rendererKey = preset.rendererKey,
                            intensity = preset.defaultTweaks.intensity,
                            timeSec = effT,
                            progress = effP,
                            tintR = AndroidColor.red(tintInt),
                            tintG = AndroidColor.green(tintInt),
                            tintB = AndroidColor.blue(tintInt),
                            directionDeg = effDir,
                            seed = seed
                        )
                    }
                }
                else -> {
                    val w = dstSize.width
                    val h = dstSize.height
                    val durMs = preset.defaultTweaks.durationMs.coerceAtLeast(1000L)
                    val localMs = (p * durMs).toLong()
                    val transform = VideoEffectTransformEngine.computeTransform(
                        preset.rendererKey, preset.defaultTweaks, 1f, localMs, durMs, w, h
                    )
                    val (effP, effT, effDir) = VideoEffectTransformEngine.effectiveTiming(preset.defaultTweaks, localMs, durMs)
                    val tintInt = preset.defaultTweaks.tintColorHex.toInt()
                    dstRect.set(0, 0, w, h)
                    drawIntoCanvas { canvas ->
                        val nc = canvas.nativeCanvas
                        nc.save()
                        VideoEffectTransformEngine.applyTransformToCanvas(nc, transform, w, h, camera, matrix)
                        nc.drawBitmap(modelHi, null, dstRect, blitPaint)
                        nc.restore()

                        val handled = drawBuiltinEngineOverlay(nc, w, h, preset.rendererKey, preset.defaultTweaks.intensity, effP, tintInt)
                        if (!handled) {
                            VideoProceduralEffects.draw(
                                canvas = nc,
                                width = w,
                                height = h,
                                rendererKey = preset.rendererKey,
                                intensity = preset.defaultTweaks.intensity,
                                timeSec = effT,
                                progress = effP,
                                tintR = AndroidColor.red(tintInt),
                                tintG = AndroidColor.green(tintInt),
                                tintB = AndroidColor.blue(tintInt),
                                directionDeg = effDir,
                                seed = seed
                            )
                        }
                    }
                }
            }
        }

        if (preset.category == EffectCategory.TEXT_ANIM || preset.category == EffectCategory.ARABIC_LETTERS) {
            val isArabic = preset.category == EffectCategory.ARABIC_LETTERS
            val tau = p * 2f * PI.toFloat()
            val glyph = when (preset.rendererKey) {
                "text_typewriter" -> when {
                    p < 0.25f -> "A_"
                    p < 0.55f -> "Aa"
                    p < 0.80f -> "Aa_"
                    else -> "A"
                }
                "text_word_pop" -> if (p < 0.5f) "HI" else "GO"
                "text_cinematic_title" -> "TITLE"
                else -> if (isArabic) "ش" else "Aa"
            }
            val tx = when (preset.rendererKey) {
                "text_rtl_slide" -> (1f - (p * 1.4f).coerceAtMost(1f)) * 22f
                "text_glitch" -> sin(p * 26f * PI.toFloat()) * 4.5f
                "text_letter_fly" -> sin(tau) * 5f
                else -> 0f
            }
            val ty = when (preset.rendererKey) {
                "text_fade_up" -> (1f - (p * 1.3f).coerceAtMost(1f)) * 14f
                "text_wave_float" -> sin(tau) * 5.5f
                "text_letter_fly" -> -abs(sin(tau)) * 6f
                "ar_diwani_ribbon" -> sin(tau) * 3f
                else -> 0f
            }
            val sc = when (preset.rendererKey) {
                "text_bounce_pop" -> 0.72f + 0.42f * abs(sin(p * PI.toFloat()))
                "text_explode" -> 0.82f + 0.36f * sin(p * PI.toFloat())
                "text_3d_extrude" -> 1.06f + 0.08f * sin(tau)
                "ar_thuluth_arch", "ar_damascus_star" -> 0.94f + 0.12f * sin(tau)
                else -> 1f
            }
            val rot = when (preset.rendererKey) {
                "text_glitch" -> sin(p * 18f * PI.toFloat()) * 4f
                "text_wave_float" -> sin(tau) * 5f
                "ar_crescent_glow" -> sin(tau) * 4f
                else -> 0f
            }
            val glyphAlpha = when (preset.rendererKey) {
                "text_fade_up" -> (p * 1.5f).coerceIn(0.15f, 1f)
                "text_neon_glow", "text_fire", "ar_gold_leaf" -> 0.78f + 0.22f * abs(sin(tau))
                else -> 0.96f
            }
            Text(
                text = glyph,
                color = lerp(Color.White, tint, if (isArabic) 0.45f else 0.32f),
                fontSize = when {
                    preset.rendererKey == "text_cinematic_title" -> 11.sp
                    isArabic -> 22.sp
                    else -> 18.sp
                },
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .graphicsLayer {
                        translationX = tx
                        translationY = ty
                        scaleX = sc
                        scaleY = sc
                        rotationZ = rot
                    }
                    .alpha(glyphAlpha)
            )
        }
    }
}

private fun drawBuiltinEngineOverlay(
    nc: AndroidCanvas,
    w: Int,
    h: Int,
    rendererKey: String,
    intensity: Float,
    p: Float,
    tintInt: Int
): Boolean {
    val wf = w.toFloat()
    val hf = h.toFloat()
    val r = AndroidColor.red(tintInt)
    val g = AndroidColor.green(tintInt)
    val b = AndroidColor.blue(tintInt)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    when (rendererKey) {
        "vfx_vhs" -> {
            paint.color = AndroidColor.argb((78 * intensity).roundToInt(), 0, 0, 0)
            var y = 0f
            while (y < hf) {
                nc.drawLine(0f, y, wf, y, paint)
                y += 4f
            }
            paint.color = AndroidColor.argb((72 * intensity).roundToInt(), 255, 255, 255)
            nc.drawRect(0f, p * hf, wf, p * hf + 5f, paint)
            return true
        }
        "vfx_pulse" -> {
            val a = (abs(sin(p * PI.toFloat())) * 115 * intensity).roundToInt()
            paint.color = AndroidColor.argb(a, r, g, b)
            nc.drawRect(0f, 0f, wf, hf, paint)
            return true
        }
        "leak_sunset" -> {
            val cx = wf * (0.22f + 0.56f * (0.5f + 0.5f * cos(p * 2f * PI.toFloat())))
            val cy = hf * (0.25f + 0.45f * (0.5f + 0.5f * sin(p * 2f * PI.toFloat())))
            paint.shader = RadialGradient(
                cx, cy, maxOf(wf, hf) * 0.72f,
                intArrayOf(AndroidColor.argb((205 * intensity).roundToInt(), 255, 138, 44), AndroidColor.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            nc.drawRect(0f, 0f, wf, hf, paint)
            return true
        }
        "leak_prism" -> {
            val shift = (p * 1.4f - 0.2f) * wf
            paint.shader = LinearGradient(
                shift - wf * 0.45f, 0f, shift + wf * 0.45f, hf,
                intArrayOf(
                    AndroidColor.TRANSPARENT,
                    AndroidColor.argb((150 * intensity).roundToInt(), 255, 70, 140),
                    AndroidColor.argb((150 * intensity).roundToInt(), 255, 230, 70),
                    AndroidColor.argb((150 * intensity).roundToInt(), 50, 225, 255),
                    AndroidColor.TRANSPARENT
                ),
                null, Shader.TileMode.CLAMP
            )
            nc.drawRect(0f, 0f, wf, hf, paint)
            return true
        }
        "leak_neon" -> {
            val offset = (p - 0.5f) * wf * 0.8f
            paint.shader = LinearGradient(
                offset, 0f, offset + wf * 0.55f, hf * 0.65f,
                intArrayOf(
                    AndroidColor.TRANSPARENT,
                    AndroidColor.argb((195 * intensity).roundToInt(), r, g, b),
                    AndroidColor.argb((170 * intensity).roundToInt(), 255, 255, 255),
                    AndroidColor.TRANSPARENT
                ),
                floatArrayOf(0f, 0.44f, 0.52f, 0.82f),
                Shader.TileMode.CLAMP
            )
            nc.drawRect(0f, 0f, wf, hf, paint)
            return true
        }
        "particles_snow" -> {
            paint.color = AndroidColor.argb((230 * intensity).roundToInt(), 245, 250, 255)
            for (i in 0 until 14) {
                val x = ((i * 31) % 100) / 100f * wf + sin(p * 2f * PI.toFloat() + i) * 3f
                val y = ((p * 0.85f + i * 0.11f) % 1f) * hf
                nc.drawCircle(x, y, 1.6f + (i % 3) * 0.9f, paint)
            }
            return true
        }
        "particles_bokeh" -> {
            for (i in 0 until 7) {
                val x = ((i * 37 + 12) % 100) / 100f * wf
                val y = ((1f - (p * 0.45f + i * 0.17f) % 1f)) * hf
                val rad = 5f + (i % 4) * 3.5f
                paint.color = AndroidColor.argb((88 * intensity).roundToInt(), if (i % 2 == 0) r else 255, if (i % 2 == 0) g else 240, if (i % 2 == 0) b else 210)
                nc.drawCircle(x, y, rad, paint)
            }
            return true
        }
        "particles_sparks" -> {
            paint.color = AndroidColor.argb((235 * intensity).roundToInt(), 255, 212, 92)
            for (i in 0 until 12) {
                val x = ((i * 29 + 7) % 100) / 100f * wf + sin(p * 4f * PI.toFloat() + i) * 2.5f
                val y = ((1f - (p + i * 0.13f) % 1f)) * hf
                nc.drawCircle(x, y, 1.8f + (i % 2) * 1.1f, paint)
            }
            return true
        }
        "frame_cinema" -> {
            val bar = hf * 0.16f * intensity
            paint.color = AndroidColor.argb(242, 0, 0, 0)
            nc.drawRect(0f, 0f, wf, bar, paint)
            nc.drawRect(0f, hf - bar, wf, hf, paint)
            return true
        }
        "frame_sham_emerald" -> {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3.5f
            paint.color = AndroidColor.argb((230 * intensity).roundToInt(), 16, 185, 129)
            nc.drawRoundRect(RectF(6f, 6f, wf - 6f, hf - 6f), 10f, 10f, paint)
            return true
        }
        "frame_rec" -> {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.6f
            paint.color = AndroidColor.argb((230 * intensity).roundToInt(), 248, 250, 252)
            val m = 7f
            val l = 11f
            nc.drawLine(m, m, m + l, m, paint); nc.drawLine(m, m, m, m + l, paint)
            nc.drawLine(wf - m, m, wf - m - l, m, paint); nc.drawLine(wf - m, m, wf - m, m + l, paint)
            nc.drawLine(m, hf - m, m + l, hf - m, paint); nc.drawLine(m, hf - m, m, hf - m - l, paint)
            nc.drawLine(wf - m, hf - m, wf - m - l, hf - m, paint); nc.drawLine(wf - m, hf - m, wf - m, hf - m - l, paint)
            if (p < 0.55f) {
                paint.style = Paint.Style.FILL
                paint.color = AndroidColor.rgb(239, 68, 68)
                nc.drawCircle(wf - 14f, 14f, 3.6f, paint)
            }
            return true
        }
        else -> return false
    }
}

private fun DrawScope.drawAudioWaveformBars(bars: List<Float>, tint: Color, p: Float) {
    if (bars.isEmpty()) return
    val count = bars.size
    val gap = size.width / (count + 2f)
    val head = (p * count).toInt()
    for (i in 0 until count) {
        val base = bars[i].coerceIn(0.12f, 1f)
        val dist = abs(i - head)
        val boost = if (dist <= 1) 1.25f else 0.9f
        val bh = (size.height * 0.70f * base * boost).coerceIn(4f, size.height * 0.82f)
        val x = gap * (i + 1.5f)
        drawLine(
            color = if (i <= head) tint else Color(0xFFD0D5E0).copy(alpha = 0.65f),
            start = Offset(x, size.height * 0.5f - bh * 0.5f),
            end = Offset(x, size.height * 0.5f + bh * 0.5f),
            strokeWidth = 3.2f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Animated A/B clip transition preview thumbnail covering all 33 [VideoTransitionType] entries,
 * transitioning directly between the user's two exact bundled portrait photos.
 */
@Composable
fun TransitionAnimatedThumbnail(
    transition: VideoTransitionType,
    phase: Float,
    modifier: Modifier = Modifier
) {
    val resources = LocalContext.current.resources
    val sceneA = remember { ThumbnailBitmapCache.getModelImageBitmap(resources, useFront = true) }
    val sceneB = remember { ThumbnailBitmapCache.getModelImageBitmap(resources, useFront = false) }
    Canvas(modifier = modifier.clipToBounds()) {
        drawTransitionFrame(transition, phase, sceneA, sceneB)
    }
}

private fun DrawScope.drawGlitchStripes(p: Float) {
    val shift = sin(p * 12f * PI.toFloat()) * size.width * 0.1f
    for (i in 0 until 5) {
        val y = size.height * (((i * 0.19f + p * 0.6f) % 0.9f) + 0.05f)
        val h = size.height * (0.04f + (i % 3) * 0.03f)
        drawRect(Color(0xFFFF1744).copy(alpha = 0.6f), Offset(shift, y), Size(size.width, h), blendMode = BlendMode.Screen)
        drawRect(Color(0xFF00E5FF).copy(alpha = 0.6f), Offset(-shift, y + 1.5f), Size(size.width, h), blendMode = BlendMode.Screen)
    }
}

private fun DrawScope.drawTransitionFrame(
    transition: VideoTransitionType,
    phase: Float,
    sceneA: ImageBitmap,
    sceneB: ImageBitmap
) {
    val dst = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
    fun DrawScope.drawSceneA(alpha: Float = 1f) {
        drawImage(image = sceneA, dstSize = dst, alpha = alpha.coerceIn(0f, 1f))
    }
    fun DrawScope.drawSceneB(alpha: Float = 1f) {
        drawImage(image = sceneB, dstSize = dst, alpha = alpha.coerceIn(0f, 1f))
    }
    val t = ((phase - 0.15f) / 0.7f).coerceIn(0f, 1f)
    when (transition) {
        VideoTransitionType.NONE -> {
            if (phase < 0.5f) drawSceneA() else drawSceneB()
            drawLine(Color.White.copy(alpha = 0.65f), Offset(size.width * 0.5f, 4f), Offset(size.width * 0.5f, size.height - 4f), 1.5f)
        }
        VideoTransitionType.CROSSFADE -> {
            drawSceneA(1f); drawSceneB(t)
        }
        VideoTransitionType.SLIDE_LEFT -> {
            translate(left = -size.width * t) { drawSceneA() }
            translate(left = size.width * (1f - t)) { drawSceneB() }
        }
        VideoTransitionType.SLIDE_RIGHT -> {
            translate(left = size.width * t) { drawSceneA() }
            translate(left = -size.width * (1f - t)) { drawSceneB() }
        }
        VideoTransitionType.SLIDE_UP -> {
            translate(top = -size.height * t) { drawSceneA() }
            translate(top = size.height * (1f - t)) { drawSceneB() }
        }
        VideoTransitionType.SLIDE_DOWN -> {
            translate(top = size.height * t) { drawSceneA() }
            translate(top = -size.height * (1f - t)) { drawSceneB() }
        }
        VideoTransitionType.ZOOM_IN -> {
            scale(1f + t * 0.6f) { drawSceneA(1f - t) }
            scale(0.55f + t * 0.45f) { drawSceneB(t) }
        }
        VideoTransitionType.ZOOM_OUT -> {
            scale(1f - t * 0.4f) { drawSceneA(1f - t) }
            scale(1.55f - t * 0.55f) { drawSceneB(t) }
        }
        VideoTransitionType.FLASH_WHITE -> {
            if (t < 0.5f) drawSceneA() else drawSceneB()
            drawRect(Color.White.copy(alpha = sin(t * PI.toFloat()).coerceIn(0f, 1f) * 0.92f))
        }
        VideoTransitionType.WIPE_RIGHT -> {
            drawSceneA()
            clipRect(right = size.width * t) { drawSceneB() }
            drawLine(Color.White.copy(alpha = 0.8f), Offset(size.width * t, 0f), Offset(size.width * t, size.height), 1.6f)
        }
        VideoTransitionType.WIPE_LEFT -> {
            drawSceneA()
            val x = size.width * (1f - t)
            clipRect(left = x) { drawSceneB() }
            drawLine(Color.White.copy(alpha = 0.8f), Offset(x, 0f), Offset(x, size.height), 1.6f)
        }
        VideoTransitionType.WIPE_UP -> {
            drawSceneA()
            val y = size.height * (1f - t)
            clipRect(top = y) { drawSceneB() }
            drawLine(Color.White.copy(alpha = 0.8f), Offset(0f, y), Offset(size.width, y), 1.6f)
        }
        VideoTransitionType.WIPE_DOWN -> {
            drawSceneA()
            val y = size.height * t
            clipRect(bottom = y) { drawSceneB() }
            drawLine(Color.White.copy(alpha = 0.8f), Offset(0f, y), Offset(size.width, y), 1.6f)
        }
        VideoTransitionType.GLITCH_CUT -> {
            if (t < 0.5f) drawSceneA() else drawSceneB()
            if (sin(t * PI.toFloat()) > 0.1f) drawGlitchStripes(phase)
        }
        VideoTransitionType.GLITCH_FLASH -> {
            if (t < 0.5f) drawSceneA() else drawSceneB()
            val peak = sin(t * PI.toFloat()).coerceIn(0f, 1f)
            if (peak > 0.1f) drawGlitchStripes(phase)
            drawRect(Color.White.copy(alpha = peak * 0.72f))
        }
        VideoTransitionType.SPIN_360 -> {
            rotate(t * 360f) { if (t < 0.5f) drawSceneA() else drawSceneB() }
        }
        VideoTransitionType.SPIN_CCW -> {
            rotate(-t * 360f) { if (t < 0.5f) drawSceneA() else drawSceneB() }
        }
        VideoTransitionType.BLUR_DISSOLVE -> {
            drawSceneA(1f); drawSceneB(t)
            drawRect(Color.White.copy(alpha = sin(t * PI.toFloat()) * 0.34f))
        }
        VideoTransitionType.FLIP_3D -> {
            val sx = abs(cos(t * PI.toFloat())).coerceAtLeast(0.06f)
            drawRect(Color.Black)
            scale(scaleX = sx, scaleY = 1f) { if (t < 0.5f) drawSceneA() else drawSceneB() }
        }
        VideoTransitionType.FLIP_3D_VERTICAL -> {
            val sy = abs(cos(t * PI.toFloat())).coerceAtLeast(0.06f)
            drawRect(Color.Black)
            scale(scaleX = 1f, scaleY = sy) { if (t < 0.5f) drawSceneA() else drawSceneB() }
        }
        VideoTransitionType.MASK_CIRCLE -> {
            drawSceneA()
            val maxR = sqrt(size.width * size.width + size.height * size.height) * 0.55f
            val circle = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(Offset(size.width * 0.5f, size.height * 0.5f), (maxR * t).coerceAtLeast(1f)))
            }
            clipPath(circle) { drawSceneB() }
        }
        VideoTransitionType.MASK_CIRCLE_OUT -> {
            drawSceneB()
            val maxR = sqrt(size.width * size.width + size.height * size.height) * 0.55f
            val circle = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(Offset(size.width * 0.5f, size.height * 0.5f), (maxR * (1f - t)).coerceAtLeast(1f)))
            }
            clipPath(circle) { drawSceneA() }
        }
        VideoTransitionType.SPLIT_HORIZONTAL -> {
            drawSceneB()
            val half = size.width * 0.5f
            clipRect(right = half * (1f - t)) { translate(left = -half * t) { drawSceneA() } }
            clipRect(left = half + half * t) { translate(left = half * t) { drawSceneA() } }
        }
        VideoTransitionType.SPLIT_VERTICAL -> {
            drawSceneB()
            val half = size.height * 0.5f
            clipRect(bottom = half * (1f - t)) { translate(top = -half * t) { drawSceneA() } }
            clipRect(top = half + half * t) { translate(top = half * t) { drawSceneA() } }
        }
        VideoTransitionType.MERGE_HORIZONTAL -> {
            drawSceneA()
            val half = size.width * 0.5f
            clipRect(right = half * t) { drawSceneB() }
            clipRect(left = size.width - half * t) { drawSceneB() }
        }
        VideoTransitionType.WHIP_PAN_LEFT -> {
            val e = t * t * (3f - 2f * t)
            translate(left = -size.width * e) { drawSceneA() }
            translate(left = size.width * (1f - e)) { drawSceneB() }
            drawRect(Color.White.copy(alpha = sin(t * PI.toFloat()) * 0.25f))
        }
        VideoTransitionType.WHIP_PAN_RIGHT -> {
            val e = t * t * (3f - 2f * t)
            translate(left = size.width * e) { drawSceneA() }
            translate(left = -size.width * (1f - e)) { drawSceneB() }
            drawRect(Color.White.copy(alpha = sin(t * PI.toFloat()) * 0.25f))
        }
        VideoTransitionType.WHIP_PAN_UP -> {
            val e = t * t * (3f - 2f * t)
            translate(top = -size.height * e) { drawSceneA() }
            translate(top = size.height * (1f - e)) { drawSceneB() }
            drawRect(Color.White.copy(alpha = sin(t * PI.toFloat()) * 0.25f))
        }
        VideoTransitionType.WHIP_PAN_DOWN -> {
            val e = t * t * (3f - 2f * t)
            translate(top = size.height * e) { drawSceneA() }
            translate(top = -size.height * (1f - e)) { drawSceneB() }
            drawRect(Color.White.copy(alpha = sin(t * PI.toFloat()) * 0.25f))
        }
        VideoTransitionType.SPEED_RAMP_FAST -> {
            val e = t * t * t
            scale(1f + e * 0.9f) { drawSceneA(1f - e) }
            scale(0.65f + e * 0.35f) { drawSceneB(e) }
        }
        VideoTransitionType.SPEED_RAMP_SLOW -> {
            val inv = 1f - t
            val e = 1f - inv * inv
            scale(1.18f - e * 0.18f) { drawSceneA(1f - e) }
            scale(1f + (1f - e) * 0.18f) { drawSceneB(e) }
        }
        VideoTransitionType.LIGHT_BURN -> {
            drawSceneA(); drawSceneB(t)
            drawRect(Color(0xFFFF9100).copy(alpha = sin(t * PI.toFloat()) * 0.72f), blendMode = BlendMode.Screen)
        }
        VideoTransitionType.SMOKE_SWEEP -> {
            drawSceneA(); drawSceneB(t)
            val smoke = sin(t * PI.toFloat())
            drawCircle(
                Color.White.copy(alpha = smoke * 0.55f),
                radius = size.maxDimension * (0.25f + smoke * 0.45f),
                center = Offset(size.width * t, size.height * 0.5f)
            )
        }
    }
}
