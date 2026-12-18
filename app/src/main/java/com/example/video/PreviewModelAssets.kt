package com.example.video

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.annotation.DrawableRes
import com.example.R
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Selects which of the user's two bundled portrait photos drives live effect preview tiles.
 * [AUTO] matches each category to the strongest photo (front portrait vs outdoor back portrait).
 */
enum class PreviewModelPose(val key: String, val ar: String, val en: String) {
    AUTO("auto", "تلقائي", "Auto"),
    FRONT("front", "أمامي", "Front"),
    BACK("back", "خلفي", "Back");

    fun label(isEnglish: Boolean): String = if (isEnglish) en else ar
}

/**
 * Loads and frames the user's exact bundled preview photos ([R.drawable.preview_model_front] and
 * [R.drawable.preview_model_back]) without altering facial features, hair, clothes, or aspect ratio.
 */
object PreviewModelAssets {

    @DrawableRes
    val FRONT_DRAWABLE: Int = R.drawable.preview_model_front

    @DrawableRes
    val BACK_DRAWABLE: Int = R.drawable.preview_model_back

    private const val FRONT_BIAS_Y = 0.28f
    private const val BACK_BIAS_Y = 0.64f

    fun loadFrontSquare(res: Resources, size: Int): Bitmap =
        loadSquareDrawable(res, FRONT_DRAWABLE, size, FRONT_BIAS_Y, fallbackColor = Color.rgb(34, 42, 54))

    fun loadBackSquare(res: Resources, size: Int): Bitmap =
        loadSquareDrawable(res, BACK_DRAWABLE, size, BACK_BIAS_Y, fallbackColor = Color.rgb(72, 118, 168))

    /**
     * Deterministically chooses front vs back photo for a given [preset] so every category
     * highlights the effect clearly while keeping the same real person as the sole preview model.
     */
    fun shouldUseFrontFor(preset: EffectPreset, pose: PreviewModelPose): Boolean = when (pose) {
        PreviewModelPose.FRONT -> true
        PreviewModelPose.BACK -> false
        PreviewModelPose.AUTO -> when (preset.category) {
            EffectCategory.PHOTO_FX,
            EffectCategory.GLITCH_DIGITAL,
            EffectCategory.MOTION_SHAKE,
            EffectCategory.THREE_D,
            EffectCategory.ANIME_GAMING,
            EffectCategory.ADS_PROMO,
            EffectCategory.VIDEO_FX -> true
            EffectCategory.FIRE_SMOKE_LIGHTNING,
            EffectCategory.LIGHT_LEAK,
            EffectCategory.PARTICLES -> false
            EffectCategory.VISUAL_FX -> (preset.catalogIndex % 3) != 0
            EffectCategory.FILTER_LUT,
            EffectCategory.CINEMATIC,
            EffectCategory.FRAME_OVERLAY,
            EffectCategory.CAMERA_ZOOM,
            EffectCategory.TEXT_ANIM,
            EffectCategory.ARABIC_LETTERS,
            EffectCategory.TRANSITION,
            EffectCategory.AUDIO_SFX,
            EffectCategory.AUDIO_VOICE_FX -> (preset.catalogIndex % 2) == 1
        }
    }

    /**
     * Copies the exact original JPEG bytes of both bundled photos into app-private studio storage
     * so the timeline renderer and MP4 exporter read them directly without re-encoding.
     */
    fun ensureStarterMediaFiles(context: Context): Pair<File, File> {
        val mediaDir = File(context.applicationContext.filesDir, "video_studio/media").apply { mkdirs() }
        val frontFile = File(mediaDir, "preview_model_front.jpg")
        val backFile = File(mediaDir, "preview_model_back.jpg")
        copyDrawableBytesIfMissing(context.resources, FRONT_DRAWABLE, frontFile)
        copyDrawableBytesIfMissing(context.resources, BACK_DRAWABLE, backFile)
        return frontFile to backFile
    }

    fun cropSquareWithBias(src: Bitmap, size: Int, biasY: Float): Bitmap {
        val target = size.coerceAtLeast(16)
        val sw = src.width.coerceAtLeast(1)
        val sh = src.height.coerceAtLeast(1)
        val side = minOf(sw, sh)
        val left = ((sw - side) / 2f).roundToInt().coerceIn(0, sw - side)
        val top = ((sh - side) * biasY.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sh - side)
        val out = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, Rect(left, top, left + side, top + side), Rect(0, 0, target, target), paint)
        return out
    }

    private fun loadSquareDrawable(
        res: Resources,
        @DrawableRes resId: Int,
        size: Int,
        biasY: Float,
        fallbackColor: Int
    ): Bitmap {
        val target = size.coerceAtLeast(16)
        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(res, resId, bounds)
            val minSide = minOf(bounds.outWidth, bounds.outHeight)
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = if (minSide > 0) {
                    var s = 1
                    while (minSide / (s * 2) >= target) s *= 2
                    s
                } else 1
            }
            BitmapFactory.decodeResource(res, resId, opts)
        }.getOrNull()

        if (decoded != null) {
            val cropped = cropSquareWithBias(decoded, target, biasY)
            if (cropped !== decoded && !decoded.isRecycled) decoded.recycle()
            return cropped
        }
        return Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888).apply {
            eraseColor(fallbackColor)
        }
    }

    private fun copyDrawableBytesIfMissing(res: Resources, @DrawableRes resId: Int, target: File) {
        if (target.exists() && target.length() > 1024L) return
        val copied = runCatching {
            res.openRawResource(resId).use { input ->
                val tmp = File(target.parentFile, "${target.name}.tmp")
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
                if (tmp.length() > 0L) {
                    if (target.exists()) target.delete()
                    tmp.renameTo(target)
                } else {
                    tmp.delete()
                    false
                }
            }
        }.getOrDefault(false)
        if (!copied) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inScaled = false }
                val bmp = BitmapFactory.decodeResource(res, resId, opts) ?: return
                FileOutputStream(target).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 96, out)
                }
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }
}
