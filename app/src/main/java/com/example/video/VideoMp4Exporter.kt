package com.example.video

import android.content.ContentValues
import android.content.Context
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.roundToInt

data class Mp4ExportResult(
    val internalFile: File,
    val galleryUriString: String?,
    val durationMs: Long,
    val includedAudio: Boolean = false,
    val fileSizeBytes: Long = internalFile.length(),
    val includedWatermark: Boolean = false,
    val statusNote: String = ""
)

class VideoMp4Exporter(
    private val context: Context,
    private val renderer: VideoTimelineRenderer,
    private val effectsRepo: EffectsLibraryRepository
) {
    private val appContext = context.applicationContext

    fun probeDeviceCapabilities(): ExportDeviceCapabilities = runCatching {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        var supports4k = false
        var supports1080p60 = false
        var supports4k60 = false
        var supportsHevc = false
        var supportsHdr10 = false
        for (info in list.codecInfos) {
            if (!info.isEncoder) continue
            if (info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true) }) {
                supportsHevc = true
                val hevcCaps = runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_HEVC) }.getOrNull()
                if (hevcCaps?.profileLevels?.any { pl ->
                        pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                            pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus)
                    } == true
                ) {
                    supportsHdr10 = true
                }
            }
            if (info.supportedTypes.none { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }) continue
            val caps = runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities }.getOrNull()
                ?: continue
            if (caps.isSizeSupported(3840, 2160) || caps.isSizeSupported(2160, 3840)) {
                supports4k = true
                if (caps.areSizeAndRateSupported(3840, 2160, 60.0) || caps.areSizeAndRateSupported(2160, 3840, 60.0)) {
                    supports4k60 = true
                }
            }
            if (caps.areSizeAndRateSupported(1920, 1080, 60.0) || caps.areSizeAndRateSupported(1080, 1920, 60.0)) {
                supports1080p60 = true
            }
        }
        ExportDeviceCapabilities(
            supports4k = supports4k,
            supports1080p60 = supports1080p60,
            supports4k60 = supports4k60,
            supportsHevc = supportsHevc,
            supportsHdr10 = supportsHdr10
        )
    }.getOrDefault(ExportDeviceCapabilities())

    suspend fun exportProjectToMp4(
        project: VideoProject,
        quality: ExportQualityPreset,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): Result<Mp4ExportResult> = exportProjectToMp4(
        project = project,
        config = ExportConfig.fromPreset(quality),
        outputFile = outputFile,
        onProgress = onProgress
    )

    suspend fun exportProjectToMp4(
        project: VideoProject,
        config: ExportConfig,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): Result<Mp4ExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            outputFile.parentFile?.mkdirs()
            val caps = probeDeviceCapabilities()
            val effectiveQuality = if (config.quality == ExportQualityPreset.UHD_4K && !caps.supports4k) {
                ExportQualityPreset.FHD_1080P
            } else config.quality

            val (width, height) = effectiveQuality.resolveDimensions(project.aspectRatio)
            val totalDurationMs = project.totalDurationMs().coerceAtLeast(1000L)
            val requestedFps = config.fps.coerceIn(15, 60)
            val fps = if (effectiveQuality == ExportQualityPreset.UHD_4K && requestedFps > 30 && !caps.supports4k60) 30
            else if (effectiveQuality == ExportQualityPreset.FHD_1080P && requestedFps > 30 && !caps.supports1080p60) 30
            else requestedFps
            val baseBitrate = if (config.smartHdr) (config.bitrateBps * 1.15).toInt() else config.bitrateBps
            val bitrate = baseBitrate.coerceIn(1_000_000, if (effectiveQuality == ExportQualityPreset.UHD_4K) 45_000_000 else 24_000_000)
            val totalFrames = ((totalDurationMs / 1000.0) * fps).roundToInt().coerceAtLeast(fps)

            val notes = mutableListOf<String>()
            if (effectiveQuality != config.quality) {
                val msg = "هذا الجهاز لا يدعم تشفير 4K — تم التصدير بدقة 1080p تلقائياً."
                notes += msg
                onProgress(0.03f, msg)
            }
            if (fps != requestedFps) {
                notes += "تم ضبط معدل الإطارات إلى ${fps}fps بما يتوافق مع عتاد الجهاز."
            }
            if (config.smartHdr) {
                notes += if (caps.supportsHevc && caps.supportsHdr10) {
                    "تم تطبيق تحسين النطاق الديناميكي Smart HDR (إخراج 8-bit SDR متوافق؛ التشفير 10-bit HLG/PQ الكامل يتطلب مسار Hardware Surface)."
                } else {
                    "الجهاز لا يوفّر مشفّر 10-bit HDR10؛ تم تطبيق تحسين تباين Smart HDR والحفظ بصيغة H.264 SDR متوافقة."
                }
            }

            // Pre-mix and AAC-encode project audio if requested
            var encodedAudio: Pair<MediaFormat, List<Pair<ByteArray, MediaCodec.BufferInfo>>>? = null
            if (config.includeAudio && project.audioClips.any { !it.muted && it.volume > 0.01f }) {
                onProgress(0.05f, "جارٍ مزج ومعالجة المسارات الصوتية…")
                val sampleRate = 22050
                val mixedPcm = AudioDspAndMixer.mixProjectAudioPcm(project, effectsRepo, totalDurationMs, sampleRate)
                if (mixedPcm != null) {
                    encodedAudio = AudioDspAndMixer.encodePcmToAacSamples(mixedPcm, sampleRate)
                }
            }

            val encodeOutcome = encodeVideoH264WithMuxer(
                project = project,
                outputFile = outputFile,
                width = width,
                height = height,
                fps = fps,
                bitrate = bitrate,
                totalDurationMs = totalDurationMs,
                totalFrames = totalFrames,
                encodedAudio = encodedAudio,
                includeWatermark = config.includeWatermark,
                smartHdrToneExpand = config.smartHdr,
                onProgress = onProgress
            )
            if (encodeOutcome.videoSamplesWritten <= 0 || !outputFile.exists() || outputFile.length() <= 1024L) {
                runCatching { outputFile.delete() }
                error("تعذّر إخراج ملف فيديو صالح (لم تُكتب إطارات فيديو كافية). حاول بدقة أقل أو أعد المحاولة.")
            }
            val verifiedDurationMs = probeMp4DurationMs(outputFile)
            if (verifiedDurationMs <= 0L) {
                runCatching { outputFile.delete() }
                error("الملف الناتج مدته 0 ثانية وتم حذفه تلقائياً. أعد المحاولة بدقة 720p أو تحقّق من المشهد.")
            }

            onProgress(0.95f, "جارٍ حفظ الفيديو في معرض الجهاز…")
            val galleryUri = saveMp4ToGallery(outputFile, project.title)
            onProgress(1.0f, "اكتمل تصدير MP4 بنجاح!")
            Mp4ExportResult(
                internalFile = outputFile,
                galleryUriString = galleryUri,
                durationMs = verifiedDurationMs.coerceAtLeast(100L),
                includedAudio = encodeOutcome.audioWritten,
                fileSizeBytes = outputFile.length(),
                includedWatermark = config.includeWatermark,
                statusNote = notes.joinToString(" ")
            )
        }
    }

    private data class EncodeOutcome(
        val audioWritten: Boolean,
        val videoSamplesWritten: Int
    )

    private fun probeMp4DurationMs(file: File): Long = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(0L)

    private suspend fun encodeVideoH264WithMuxer(
        project: VideoProject,
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int,
        bitrate: Int,
        totalDurationMs: Long,
        totalFrames: Int,
        encodedAudio: Pair<MediaFormat, List<Pair<ByteArray, MediaCodec.BufferInfo>>>?,
        includeWatermark: Boolean,
        smartHdrToneExpand: Boolean = false,
        onProgress: (Float, String) -> Unit
    ): EncodeOutcome {
        val mime = MediaFormat.MIMETYPE_VIDEO_AVC
        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(mime)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var videoTrackIndex = -1
        var audioTrackIndex = -1
        var audioWritten = false
        var videoSamplesWritten = 0
        var lastVideoPtsUs = -1L
        val frameStepUs = (1_000_000L / fps.coerceAtLeast(1)).coerceAtLeast(1L)
        val bufferInfo = MediaCodec.BufferInfo()
        val timeoutUs = 10_000L

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var inputDone = false
            var outputDone = false
            var stallTries = 0
            var frameIndex = 0
            val argbPixels = IntArray(width * height)
            val yuvBuffer = ByteArray(width * height * 3 / 2)
            val hdrLut = if (smartHdrToneExpand) buildSmartHdrLut() else null

            while (!outputDone) {
                currentCoroutineContext().ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(timeoutUs)
                    if (inIdx >= 0) {
                        if (frameIndex >= totalFrames) {
                            codec.queueInputBuffer(
                                inIdx, 0, 0,
                                (frameIndex * 1_000_000L) / fps,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val timestampMs = ((frameIndex.toLong() * totalDurationMs) / totalFrames.coerceAtLeast(1))
                            val bmp = renderer.renderFrame(
                                project = project,
                                positionMs = timestampMs,
                                outWidth = width,
                                outHeight = height,
                                includeWatermark = includeWatermark
                            )
                            bmp.getPixels(argbPixels, 0, width, 0, 0, width, height)
                            bmp.recycle()
                            if (hdrLut != null) {
                                applySmartHdrLutInPlace(argbPixels, hdrLut)
                            }

                            val inputImage = runCatching { codec.getInputImage(inIdx) }.getOrNull()
                            val bytesQueued: Int
                            if (inputImage != null) {
                                writeArgbToYuvImage(argbPixels, width, height, inputImage)
                                bytesQueued = yuvBuffer.size
                            } else {
                                val inBuf: ByteBuffer? = codec.getInputBuffer(inIdx)
                                if (inBuf != null) {
                                    encodeArgbToNv12(argbPixels, width, height, yuvBuffer)
                                    inBuf.clear()
                                    val bytesToWrite = minOf(yuvBuffer.size, inBuf.remaining())
                                    inBuf.put(yuvBuffer, 0, bytesToWrite)
                                    bytesQueued = bytesToWrite
                                } else {
                                    bytesQueued = 0
                                }
                            }
                            val ptsUs = (frameIndex * 1_000_000L) / fps
                            codec.queueInputBuffer(inIdx, 0, bytesQueued, ptsUs, 0)

                            frameIndex++
                            val pct = (0.08f + (frameIndex.toFloat() / totalFrames.toFloat()) * 0.80f).coerceIn(0.08f, 0.88f)
                            if (frameIndex % 4 == 0 || frameIndex == totalFrames) {
                                onProgress(pct, "جارٍ التصيير (${width}x${height}): إطار $frameIndex من $totalFrames")
                            }
                        }
                    }
                }

                while (!outputDone) {
                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!inputDone) break
                            stallTries++
                            if (stallTries > 300) {
                                outputDone = true
                            }
                            break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) error("تغير تنسيق المخرج بعد بدء الـ Muxer.")
                            videoTrackIndex = muxer.addTrack(codec.outputFormat)
                            if (encodedAudio != null) {
                                audioTrackIndex = runCatching { muxer.addTrack(encodedAudio.first) }.getOrDefault(-1)
                            }
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            stallTries = 0
                            val encodedBuf = codec.getOutputBuffer(outIdx)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && encodedBuf != null && muxerStarted) {
                                if (bufferInfo.presentationTimeUs <= lastVideoPtsUs) {
                                    bufferInfo.presentationTimeUs = lastVideoPtsUs + frameStepUs
                                }
                                lastVideoPtsUs = bufferInfo.presentationTimeUs
                                encodedBuf.position(bufferInfo.offset)
                                encodedBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(videoTrackIndex, encodedBuf, bufferInfo)
                                videoSamplesWritten++
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }

            if (muxerStarted && videoSamplesWritten > 0 && audioTrackIndex >= 0 && encodedAudio != null) {
                onProgress(0.91f, "جارٍ دمج المسار الصوتي AAC في MP4…")
                runCatching {
                    encodedAudio.second.forEach { (data, info) ->
                        val bb = ByteBuffer.wrap(data)
                        muxer.writeSampleData(audioTrackIndex, bb, info)
                    }
                    audioWritten = true
                }
            }
            return EncodeOutcome(audioWritten = audioWritten, videoSamplesWritten = videoSamplesWritten)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun writeArgbToYuvImage(argb: IntArray, width: Int, height: Int, image: Image) {
        val planes = image.planes
        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]
        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        for (j in 0 until height) {
            for (i in 0 until width) {
                val px = argb[j * width + i]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                val y = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                val yPos = j * yRowStride + i * yPixelStride
                if (yPos < yBuf.capacity()) yBuf.put(yPos, y.toByte())

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val cj = j ushr 1
                    val ci = i ushr 1
                    val uPos = cj * uRowStride + ci * uPixelStride
                    val vPos = cj * vRowStride + ci * vPixelStride
                    if (uPos < uBuf.capacity()) uBuf.put(uPos, u.toByte())
                    if (vPos < vBuf.capacity()) vBuf.put(vPos, v.toByte())
                }
            }
        }
    }

    private fun saveMp4ToGallery(internalMp4: File, title: String): String? = runCatching {
        val cleanTitle = title.replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_\\- ]"), "").trim().ifBlank { "ShamAI_Video" }
        val fileName = "${cleanTitle}_${System.currentTimeMillis()}.mp4"
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ShamAI")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
        resolver.openOutputStream(uri)?.use { out ->
            internalMp4.inputStream().use { ins -> ins.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val doneValues = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            resolver.update(uri, doneValues, null, null)
        }
        uri.toString()
    }.getOrNull()

    companion object {
        /**
         * Builds a gentle 256-entry S-curve tone-expansion LUT that lifts shadow detail slightly
         * and adds crisp highlight roll-off when Smart HDR is enabled on the 8-bit render pipeline.
         */
        fun buildSmartHdrLut(): IntArray {
            val lut = IntArray(256)
            for (i in 0..255) {
                val x = i / 255.0
                val sCurve = x * x * (3.0 - 2.0 * x)
                val lifted = (x * 0.72 + sCurve * 0.28 + 0.025 * kotlin.math.sin(Math.PI * x)).coerceIn(0.0, 1.0)
                lut[i] = (lifted * 255.0).roundToInt().coerceIn(0, 255)
            }
            return lut
        }

        fun applySmartHdrLutInPlace(argb: IntArray, lut: IntArray) {
            for (k in argb.indices) {
                val px = argb[k]
                val a = px and -0x1000000
                val r = lut[(px ushr 16) and 0xFF]
                val g = lut[(px ushr 8) and 0xFF]
                val b = lut[px and 0xFF]
                argb[k] = a or (r shl 16) or (g shl 8) or b
            }
        }

        /**
         * Fast ARGB8888 -> NV12 (YUV420SemiPlanar) color-space converter for MediaCodec input buffers.
         */
        fun encodeArgbToNv12(argb: IntArray, width: Int, height: Int, outYuv: ByteArray) {
            val frameSize = width * height
            var yIndex = 0
            var uvIndex = frameSize

            for (j in 0 until height) {
                for (i in 0 until width) {
                    val px = argb[j * width + i]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF

                    val y = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                    outYuv[yIndex++] = y.toByte()

                    if (j % 2 == 0 && i % 2 == 0 && uvIndex + 1 < outYuv.size) {
                        val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                        val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                        outYuv[uvIndex++] = u.toByte()
                        outYuv[uvIndex++] = v.toByte()
                    }
                }
            }
        }
    }
}
