package com.example.video

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin offline audio DSP, WAV reading, multitrack PCM mixing, AAC encoding
 * (for embedding audio into MP4 via MediaMuxer), and timeline waveform preview helpers.
 */
object AudioDspAndMixer {

    fun processPcm(
        samples: ShortArray,
        sampleRate: Int,
        noiseReduction: Boolean = false,
        voiceEnhance: Boolean = false,
        audioFilter: String = "none",
        volume: Float = 1f,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L,
        reversed: Boolean = false
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val n = samples.size
        val buf = DoubleArray(n)

        // 1. Convert to normalized double & remove DC offset
        var mean = 0.0
        for (i in 0 until n) mean += samples[i].toDouble() / 32768.0
        mean /= n
        for (i in 0 until n) buf[i] = (samples[i].toDouble() / 32768.0) - mean

        // 2. Soft noise gate when noise reduction is enabled
        if (noiseReduction) {
            val threshold = 0.032
            val window = (sampleRate / 100).coerceIn(16, 256)
            var env = 0.0
            val attack = 1.0 - kotlin.math.exp(-1.0 / (window * 0.25))
            val release = 1.0 - kotlin.math.exp(-1.0 / (window * 2.5))
            for (i in 0 until n) {
                val lvl = abs(buf[i])
                env += if (lvl > env) (lvl - env) * attack else (lvl - env) * release
                val gate = when {
                    env <= threshold * 0.45 -> 0.0
                    env < threshold -> (env - threshold * 0.45) / (threshold * 0.55)
                    else -> 1.0
                }
                buf[i] *= gate
            }
        }

        // 3. Voice enhance: gentle high-shelf presence lift + peak normalization
        if (voiceEnhance) {
            var prev = 0.0
            var peak = 0.0001
            for (i in 0 until n) {
                val x = buf[i]
                val hi = x - prev
                prev = x
                val shaped = x + hi * 0.38
                buf[i] = shaped
                val a = abs(shaped)
                if (a > peak) peak = a
            }
            val normGain = (0.86 / peak).coerceIn(1.0, 2.8)
            for (i in 0 until n) buf[i] = (buf[i] * normGain).coerceIn(-1.0, 1.0)
        }

        // 4. Voice filter EQ / effects
        when (audioFilter.lowercase()) {
            "studio" -> {
                var prev = 0.0
                for (i in 0 until n) {
                    val x = buf[i]
                    buf[i] = (x * 1.12 + (x - prev) * 0.22).coerceIn(-1.0, 1.0)
                    prev = x
                }
            }
            "podcast" -> {
                var lp = 0.0
                var prev = 0.0
                for (i in 0 until n) {
                    val x = buf[i]
                    lp = lp * 0.85 + x * 0.15
                    val hi = x - prev
                    prev = x
                    buf[i] = (x * 0.88 + lp * 0.32 + hi * 0.18).coerceIn(-1.0, 1.0)
                }
            }
            "radio" -> {
                var lp = 0.0
                var hp = 0.0
                var prevX = 0.0
                for (i in 0 until n) {
                    val x = buf[i]
                    hp = 0.72 * (hp + x - prevX)
                    prevX = x
                    lp = lp * 0.65 + hp * 0.35
                    // Mild vintage saturation
                    buf[i] = kotlin.math.tanh(lp * 2.4) * 0.85
                }
            }
            "deep" -> {
                var lp = 0.0
                for (i in 0 until n) {
                    lp = lp * 0.78 + buf[i] * 0.22
                    buf[i] = (lp * 1.35).coerceIn(-1.0, 1.0)
                }
            }
            "high" -> {
                var prev = 0.0
                for (i in 0 until n) {
                    val x = buf[i]
                    val hi = x - prev
                    prev = x
                    buf[i] = (x * 0.55 + hi * 0.85).coerceIn(-1.0, 1.0)
                }
            }
            "voice_fx" -> {
                val d1 = ((sampleRate * 115) / 1000).coerceIn(1, (n / 2).coerceAtLeast(1))
                val d2 = ((sampleRate * 230) / 1000).coerceIn(1, (n / 2).coerceAtLeast(1))
                for (i in 0 until n) {
                    var v = buf[i]
                    if (i >= d1) v += buf[i - d1] * 0.38
                    if (i >= d2) v += buf[i - d2] * 0.20
                    buf[i] = v.coerceIn(-1.0, 1.0)
                }
            }
            "reverb" -> {
                val delays = intArrayOf(37, 67, 103, 151).map { ((sampleRate * it) / 1000).coerceIn(1, (n / 2).coerceAtLeast(1)) }
                val gains = doubleArrayOf(0.42, 0.30, 0.22, 0.14)
                val wet = buf.copyOf()
                for (i in 0 until n) {
                    var sum = buf[i]
                    for (t in delays.indices) {
                        val d = delays[t]
                        if (i >= d) sum += wet[i - d] * gains[t]
                    }
                    wet[i] = sum.coerceIn(-1.0, 1.0)
                }
                System.arraycopy(wet, 0, buf, 0, n)
            }
            "robot" -> {
                val carrierHz = 95.0
                for (i in 0 until n) {
                    val mod = sin(2.0 * Math.PI * carrierHz * i / sampleRate)
                    buf[i] = (buf[i] * mod * 1.35).coerceIn(-1.0, 1.0)
                }
            }
            "megaphone" -> {
                var hp = 0.0
                var lp = 0.0
                var prevX = 0.0
                for (i in 0 until n) {
                    val x = buf[i]
                    hp = 0.80 * (hp + x - prevX)
                    prevX = x
                    lp = lp * 0.55 + hp * 0.45
                    buf[i] = kotlin.math.tanh(lp * 3.8) * 0.90
                }
            }
            "warm_bass" -> {
                var lp = 0.0
                for (i in 0 until n) {
                    lp = lp * 0.90 + buf[i] * 0.10
                    buf[i] = (buf[i] * 0.85 + lp * 0.65).coerceIn(-1.0, 1.0)
                }
            }
            "clarity_pro" -> {
                var prev = 0.0
                var lp = 0.0
                for (i in 0 until n) {
                    val x = buf[i]
                    val hi = x - prev
                    prev = x
                    lp = lp * 0.92 + x * 0.08
                    val shaped = x * 0.95 + hi * 0.42 - lp * 0.12
                    buf[i] = kotlin.math.tanh(shaped * 1.25)
                }
            }
        }

        if (reversed) {
            var lo = 0
            var hi = n - 1
            while (lo < hi) {
                val tmp = buf[lo]; buf[lo] = buf[hi]; buf[hi] = tmp
                lo++; hi--
            }
        }

        // 5. Volume & linear fade-in / fade-out envelopes
        val gain = volume.coerceIn(0f, 1.8f).toDouble()
        val fadeInSamples = ((sampleRate * fadeInMs.coerceAtLeast(0L)) / 1000L).toInt().coerceAtMost(n)
        val fadeOutSamples = ((sampleRate * fadeOutMs.coerceAtLeast(0L)) / 1000L).toInt().coerceAtMost(n)
        val out = ShortArray(n)
        for (i in 0 until n) {
            var env = gain
            if (fadeInSamples > 0 && i < fadeInSamples) {
                env *= (i.toDouble() / fadeInSamples.toDouble())
            }
            val rem = n - 1 - i
            if (fadeOutSamples > 0 && rem < fadeOutSamples) {
                env *= (rem.toDouble() / fadeOutSamples.toDouble())
            }
            val scaled = (buf[i] * env * 32767.0).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = scaled.toShort()
        }
        return out
    }

    fun readWavPcm16Mono(file: File): Pair<ShortArray, Int>? = runCatching {
        if (!file.exists() || file.length() < 44L) return@runCatching null
        val bytes = file.readBytes()
        if (String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") return@runCatching null
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var channels = 1
        var sampleRate = 22050
        var bitsPerSample = 16
        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4)
            val chunkSize = bb.getInt(offset + 4).coerceAtLeast(0)
            val dataStart = offset + 8
            if (chunkId == "fmt " && chunkSize >= 16 && dataStart + 16 <= bytes.size) {
                channels = bb.getShort(dataStart + 2).toInt().coerceAtLeast(1)
                sampleRate = bb.getInt(dataStart + 4).coerceAtLeast(8000)
                bitsPerSample = bb.getShort(dataStart + 14).toInt()
            } else if (chunkId == "data") {
                if (bitsPerSample != 16) return@runCatching null
                val availBytes = minOf(chunkSize, bytes.size - dataStart)
                val frameBytes = channels * 2
                val frames = availBytes / frameBytes
                val mono = ShortArray(frames)
                var pos = dataStart
                for (i in 0 until frames) {
                    var sum = 0
                    for (ch in 0 until channels) {
                        sum += bb.getShort(pos).toInt()
                        pos += 2
                    }
                    mono[i] = (sum / channels).toShort()
                }
                return@runCatching mono to sampleRate
            }
            offset = dataStart + chunkSize + (chunkSize and 1)
        }
        null
    }.getOrNull()

    fun resample(pcm: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (pcm.isEmpty() || srcRate <= 0 || dstRate <= 0 || srcRate == dstRate) return pcm
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (pcm.size / ratio).roundToInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx = srcPos.toInt().coerceIn(0, pcm.lastIndex)
            val next = (idx + 1).coerceIn(0, pcm.lastIndex)
            val frac = srcPos - idx
            out[i] = (pcm[idx] + (pcm[next] - pcm[idx]) * frac).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    fun mixProjectAudioPcm(
        project: VideoProject,
        effectsRepo: EffectsLibraryRepository,
        totalDurationMs: Long,
        sampleRate: Int = 22050
    ): ShortArray? {
        val activeClips = project.audioClips.filter { !it.muted && it.volume > 0.01f }
        if (activeClips.isEmpty()) return null
        val totalSamples = ((totalDurationMs.coerceAtLeast(500L) * sampleRate) / 1000L)
            .toInt().coerceIn(sampleRate / 2, sampleRate * 180)
        val mix = IntArray(totalSamples)
        var mixedAny = false

        activeClips.forEach { clip ->
            val rawPair: Pair<ShortArray, Int>? = if (clip.sourcePathOrUri.isNotBlank() && clip.sourcePathOrUri.endsWith(".wav", ignoreCase = true)) {
                readWavPcm16Mono(File(clip.sourcePathOrUri))
            } else null

            val basePcm: ShortArray? = when {
                rawPair != null -> resample(rawPair.first, rawPair.second, sampleRate)
                clip.sfxWaveStyle != SfxWaveStyle.CUSTOM_FILE -> {
                    effectsRepo.synthesizeSfxPcm(
                        style = clip.sfxWaveStyle,
                        durationMs = clip.durationMs.coerceIn(300L, 10_000L),
                        sampleRate = sampleRate,
                        pitchFactor = clip.pitchFactor.toDouble().coerceIn(0.5, 2.0),
                        echoEnabled = clip.echoEnabled
                    )
                }
                else -> null
            }

            if (basePcm != null && basePcm.isNotEmpty()) {
                val processed = processPcm(
                    samples = basePcm,
                    sampleRate = sampleRate,
                    noiseReduction = clip.noiseReduction,
                    voiceEnhance = clip.voiceEnhance,
                    audioFilter = clip.audioFilter,
                    volume = clip.volume,
                    fadeInMs = clip.fadeInMs,
                    fadeOutMs = clip.fadeOutMs,
                    reversed = clip.reversed
                )
                val startSample = ((clip.startMs.coerceAtLeast(0L) * sampleRate) / 1000L).toInt()
                for (i in processed.indices) {
                    val dst = startSample + i
                    if (dst in 0 until totalSamples) {
                        mix[dst] += processed[i].toInt()
                    } else if (dst >= totalSamples) break
                }
                mixedAny = true
            }
        }

        if (!mixedAny) return null
        val out = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            out[i] = mix[i].coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Pre-encodes mono 16-bit PCM into AAC-LC samples so VideoMp4Exporter can add both video
     * and audio tracks to MediaMuxer before calling start(), avoiding deadlocks on all devices.
     */
    fun encodePcmToAacSamples(
        pcm: ShortArray,
        sampleRate: Int = 22050,
        bitrate: Int = 96_000
    ): Pair<MediaFormat, List<Pair<ByteArray, MediaCodec.BufferInfo>>>? {
        if (pcm.isEmpty()) return null
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }
        var codec: MediaCodec? = null
        return runCatching {
            codec = MediaCodec.createEncoderByType(mime)
            val enc = codec!!
            enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()

            val pcmBytes = ByteArray(pcm.size * 2)
            ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm)

            var outFormat: MediaFormat? = null
            val packets = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()
            val info = MediaCodec.BufferInfo()
            var readOffset = 0
            var inputDone = false
            var outputDone = false
            var samplesFed = 0L
            val timeoutUs = 10_000L
            var guardIterations = 0
            val maxIterations = (pcm.size / 128).coerceAtLeast(500) + 1000

            while (!outputDone && guardIterations++ < maxIterations) {
                if (!inputDone) {
                    val inIdx = enc.dequeueInputBuffer(timeoutUs)
                    if (inIdx >= 0) {
                        val inBuf = enc.getInputBuffer(inIdx)
                        if (readOffset >= pcmBytes.size) {
                            val ptsUs = (samplesFed * 1_000_000L) / sampleRate
                            enc.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else if (inBuf != null) {
                            inBuf.clear()
                            val chunk = minOf(inBuf.remaining(), pcmBytes.size - readOffset)
                            inBuf.put(pcmBytes, readOffset, chunk)
                            val ptsUs = (samplesFed * 1_000_000L) / sampleRate
                            enc.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                            readOffset += chunk
                            samplesFed += chunk / 2
                        }
                    }
                }

                val outIdx = enc.dequeueOutputBuffer(info, timeoutUs)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        outFormat = enc.outputFormat
                    }
                    outIdx >= 0 -> {
                        val outBuf = enc.getOutputBuffer(outIdx)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && outBuf != null) {
                            val copy = ByteArray(info.size)
                            outBuf.position(info.offset)
                            outBuf.get(copy)
                            val copyInfo = MediaCodec.BufferInfo().apply {
                                set(0, copy.size, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv())
                            }
                            packets.add(copy to copyInfo)
                        }
                        enc.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            val finalFormat = outFormat ?: return@runCatching null
            if (packets.isEmpty()) null else finalFormat to packets
        }.also {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
        }.getOrNull()
    }

    /**
     * Deterministic visual waveform bar heights (0.15..1.0) for timeline audio clip blocks.
     */
    fun generateWaveformPreviewBars(clip: AudioTrackClip, barCount: Int = 24): List<Float> {
        val count = barCount.coerceIn(6, 96)
        val rng = Random(clip.id.hashCode() xor clip.sfxWaveStyle.ordinal)
        val volScale = if (clip.muted) 0.18f else clip.volume.coerceIn(0.25f, 1.3f)
        return List(count) { i ->
            val rawP = i.toFloat() / (count - 1).coerceAtLeast(1).toFloat()
            val p = if (clip.reversed) 1f - rawP else rawP
            val env = sin(Math.PI * p).toFloat().coerceIn(0.22f, 1f)
            val energy = when (clip.sfxWaveStyle) {
                SfxWaveStyle.BOOM_IMPACT, SfxWaveStyle.EXPLOSION, SfxWaveStyle.THUNDER,
                SfxWaveStyle.SUB_DROP, SfxWaveStyle.REVERB_HIT, SfxWaveStyle.BEAT_STOMP,
                SfxWaveStyle.CINEMATIC_BRAAM, SfxWaveStyle.CAMERA_FLASH, SfxWaveStyle.GLASS_SHATTER,
                SfxWaveStyle.WATER_SPLASH ->
                    ((1f - p * 0.72f) * (0.55f + rng.nextFloat() * 0.45f))
                SfxWaveStyle.BASS_RISER, SfxWaveStyle.REVERSE_WHOOSH ->
                    ((0.20f + p * 0.80f) * (0.65f + rng.nextFloat() * 0.35f))
                SfxWaveStyle.HEARTBEAT -> {
                    val pulse = if (p in 0.1f..0.28f || p in 0.42f..0.60f) 0.92f else 0.18f
                    pulse * (0.75f + rng.nextFloat() * 0.25f)
                }
                SfxWaveStyle.CLOCK_TICK -> {
                    val tick = if (i % 4 == 0) 0.88f else 0.16f
                    tick * (0.85f + rng.nextFloat() * 0.15f)
                }
                SfxWaveStyle.VINYL_CRACKLE, SfxWaveStyle.FIRE_CRACKLE ->
                    if (rng.nextFloat() > 0.76f) 0.82f else 0.24f + rng.nextFloat() * 0.22f
                SfxWaveStyle.SPARKLE_MAGIC ->
                    (0.45f + 0.55f * ((sin(p * Math.PI * 5.0).toFloat() + 1f) * 0.5f)) * (1f - p * 0.3f)
                SfxWaveStyle.SWOOSH_DEEP ->
                    (0.28f + 0.72f * env * env) * (0.75f + rng.nextFloat() * 0.25f)
                else -> (0.35f + rng.nextFloat() * 0.65f) * (0.45f + 0.55f * env)
            }
            (energy * volScale).coerceIn(0.14f, 1.0f)
        }
    }

    /**
     * Real energy-flux beat onset detector on mono PCM16 audio.
     * Returns ascending beat timestamps in milliseconds separated by at least [minGapMs].
     */
    fun detectBeatTimestampsMs(
        pcm: ShortArray,
        sampleRate: Int = 22050,
        minGapMs: Long = 260L,
        sensitivity: Float = 1.45f
    ): List<Long> {
        if (pcm.isEmpty() || sampleRate <= 0) return emptyList()
        val windowSamples = (sampleRate * 0.025).toInt().coerceAtLeast(64)
        val hopSamples = (windowSamples / 2).coerceAtLeast(32)
        val frameCount = ((pcm.size - windowSamples) / hopSamples) + 1
        if (frameCount <= 3) return emptyList()

        val energies = DoubleArray(frameCount)
        for (f in 0 until frameCount) {
            val start = f * hopSamples
            var sumSq = 0.0
            for (i in 0 until windowSamples) {
                val s = pcm[start + i] / 32768.0
                sumSq += s * s
            }
            energies[f] = kotlin.math.sqrt(sumSq / windowSamples)
        }

        val flux = DoubleArray(frameCount)
        for (f in 1 until frameCount) {
            val diff = energies[f] - energies[f - 1]
            flux[f] = if (diff > 0.0) diff else 0.0
        }

        val historyFrames = 24
        val beats = mutableListOf<Long>()
        var lastBeatMs = -minGapMs
        for (f in 2 until frameCount - 1) {
            val from = (f - historyFrames).coerceAtLeast(0)
            var sum = 0.0
            for (k in from until f) sum += flux[k]
            val localMean = sum / (f - from).coerceAtLeast(1)
            val threshold = (localMean * sensitivity.coerceIn(1.1f, 3.0f)).coerceAtLeast(0.025)
            val isLocalPeak = flux[f] > flux[f - 1] && flux[f] >= flux[f + 1] && flux[f] > threshold
            if (isLocalPeak) {
                val tMs = ((f.toLong() * hopSamples) * 1000L) / sampleRate
                if (tMs - lastBeatMs >= minGapMs) {
                    beats.add(tMs)
                    lastBeatMs = tMs
                }
            }
        }
        return beats
    }

    /**
     * Extracts the first audio track from a local video file/URI using [android.media.MediaExtractor]
     * + [MediaCodec], writing mono/stereo 16-bit PCM into [outputWavFile].
     * Returns pair of (outputWavFile, durationMs) or failure if the video has no audio track.
     */
    fun extractAudioFromVideoToWav(
        context: android.content.Context,
        sourcePathOrUri: String,
        outputWavFile: java.io.File,
        maxDurationMs: Long = 180_000L
    ): Result<Pair<java.io.File, Long>> = runCatching {
        val extractor = android.media.MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            if (sourcePathOrUri.startsWith("content://") || sourcePathOrUri.startsWith("file://")) {
                extractor.setDataSource(context.applicationContext, android.net.Uri.parse(sourcePathOrUri), null)
            } else {
                extractor.setDataSource(sourcePathOrUri)
            }
            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    audioFormat = fmt
                    break
                }
            }
            require(audioTrackIdx >= 0 && audioFormat != null) { "هذا الفيديو لا يحتوي على مسار صوتي قابل للاستخراج." }
            extractor.selectTrack(audioTrackIdx)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 96000)
            val channels = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            val dec = MediaCodec.createDecoderByType(mime)
            decoder = dec
            dec.configure(audioFormat, null, null, 0)
            dec.start()

            val pcmOut = java.io.ByteArrayOutputStream()
            val maxBytes = (sampleRate.toLong() * channels * 2L * maxDurationMs / 1000L).coerceAtMost(48L * 1024L * 1024L)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var guard = 0
            while (!outputDone && pcmOut.size() < maxBytes && guard++ < 40_000) {
                if (!inputDone) {
                    val inIdx = dec.dequeueInputBuffer(8_000L)
                    if (inIdx >= 0) {
                        val inBuf = dec.getInputBuffer(inIdx)
                        val size = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (size < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = dec.dequeueOutputBuffer(info, 8_000L)
                if (outIdx >= 0) {
                    val outBuf = dec.getOutputBuffer(outIdx)
                    if (info.size > 0 && outBuf != null) {
                        val chunk = ByteArray(info.size)
                        outBuf.position(info.offset)
                        outBuf.get(chunk)
                        val remaining = (maxBytes - pcmOut.size()).toInt().coerceAtLeast(0)
                        if (remaining > 0) pcmOut.write(chunk, 0, minOf(chunk.size, remaining))
                    }
                    dec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
            val rawPcm = pcmOut.toByteArray()
            require(rawPcm.size >= 400) { "تعذّر فك تشفير الصوت من هذا الفيديو." }
            outputWavFile.parentFile?.mkdirs()
            writePcm16Wav(outputWavFile, rawPcm, sampleRate, channels)
            val durMs = ((rawPcm.size.toLong() / (channels * 2L)) * 1000L) / sampleRate
            outputWavFile to durMs.coerceAtLeast(300L)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    fun writePcm16Wav(file: java.io.File, pcmBytes: ByteArray, sampleRate: Int, channels: Int) {
        val byteRate = sampleRate * channels * 2
        val totalDataLen = pcmBytes.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * 2).toShort())
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmBytes.size)
        }.array()
        file.outputStream().use { out ->
            out.write(header)
            out.write(pcmBytes)
        }
    }
}
