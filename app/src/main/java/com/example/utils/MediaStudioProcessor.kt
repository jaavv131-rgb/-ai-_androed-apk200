package com.example.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

object MediaStudioProcessor {

    suspend fun loadScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, optsBounds)
                }
                var sample = 1
                while (optsBounds.outWidth / sample > maxDim || optsBounds.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }.getOrNull()
        }

    fun enhanceBitmap(
        source: Bitmap,
        contrast: Float = 1.22f,
        brightness: Float = 8f,
        saturation: Float = 1.15f
    ): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply {
            setSaturation(saturation)
            val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
            val contrastMatrix = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            postConcat(contrastMatrix)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    suspend fun compressBitmapToFile(
        context: Context,
        bitmap: Bitmap,
        quality: Int = 75,
        maxWidth: Int = 1200
    ): Result<Pair<File, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val scaled = if (bitmap.width > maxWidth) {
                val ratio = maxWidth.toFloat() / bitmap.width
                Bitmap.createScaledBitmap(bitmap, maxWidth, (bitmap.height * ratio).toInt().coerceAtLeast(1), true)
            } else bitmap
            val dir = File(context.filesDir, "media").apply { mkdirs() }
            val outFile = File(dir, "sham_compressed_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(20, 100), fos)
            }
            outFile to outFile.length()
        }
    }

    suspend fun saveBitmapToFile(context: Context, bitmap: Bitmap, prefix: String = "sham_img"): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "media").apply { mkdirs() }
            val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            file
        }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        displayName: String = "ShamAI_${System.currentTimeMillis()}.png"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Sham AI")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("تعذر إنشاء ملف في معرض الصور.")
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        error("تعذر حفظ بيانات الصورة.")
                    }
                } ?: error("تعذر فتح مسار الحفظ.")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Pictures/Sham AI/$displayName"
            } else {
                val file = saveBitmapToFile(context, bitmap, "sham_saved")
                file.absolutePath
            }
        }
    }

    suspend fun extractVideoFrames(context: Context, videoUri: Uri, frameCount: Int = 4): Result<List<Bitmap>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, videoUri)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 4000L
                val frames = mutableListOf<Bitmap>()
                val step = (durationMs * 1000L) / (frameCount + 1).coerceAtLeast(1)
                for (i in 1..frameCount) {
                    val bmp = retriever.getFrameAtTime(step * i, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (bmp != null) {
                        val ratio = 720f / bmp.width.coerceAtLeast(1)
                        val resized = if (bmp.width > 720) {
                            Bitmap.createScaledBitmap(bmp, 720, (bmp.height * ratio).toInt().coerceAtLeast(1), true)
                        } else bmp
                        frames.add(resized)
                    }
                }
                retriever.release()
                if (frames.isEmpty()) error("تعذر استخراج لقطات من الفيديو المحدد.")
                frames
            }
        }

    suspend fun trimVideoClip(
        context: Context,
        videoUri: Uri,
        startSec: Long,
        endSec: Long
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "media").apply { mkdirs() }
            val outFile = File(dir, "sham_trim_${System.currentTimeMillis()}.mp4")
            val extractor = MediaExtractor()
            val pfd = context.contentResolver.openFileDescriptor(videoUri, "r")
                ?: error("تعذر فتح ملف الفيديو")
            pfd.use { fd ->
                extractor.setDataSource(fd.fileDescriptor)
                val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val trackMap = mutableMapOf<Int, Int>()
                var maxBufSize = 256 * 1024
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                        extractor.selectTrack(i)
                        val muxIndex = muxer.addTrack(format)
                        trackMap[i] = muxIndex
                        if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                            maxBufSize = maxOf(maxBufSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                        }
                    }
                }
                val startUs = startSec.coerceAtLeast(0L) * 1_000_000L
                val endUs = endSec.coerceAtLeast(startSec + 1L) * 1_000_000L
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                muxer.start()
                val buffer = ByteBuffer.allocate(maxBufSize)
                val info = android.media.MediaCodec.BufferInfo()
                while (true) {
                    info.offset = 0
                    info.size = extractor.readSampleData(buffer, 0)
                    if (info.size < 0) break
                    val sampleTime = extractor.sampleTime
                    if (sampleTime > endUs) break
                    if (sampleTime >= startUs) {
                        info.presentationTimeUs = sampleTime - startUs
                        info.flags = extractor.sampleFlags
                        val trackIdx = trackMap[extractor.sampleTrackIndex]
                        if (trackIdx != null) muxer.writeSampleData(trackIdx, buffer, info)
                    }
                    extractor.advance()
                }
                muxer.stop()
                muxer.release()
                extractor.release()
            }
            outFile
        }
    }

    fun bitmapByteSizeKb(bitmap: Bitmap): Int {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        return baos.size() / 1024
    }
}
