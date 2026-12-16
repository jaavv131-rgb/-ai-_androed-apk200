package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.di.ShamContainer
import com.example.video.AppliedEffectLayer
import com.example.video.AudioDspAndMixer
import com.example.video.AudioTrackClip
import com.example.video.BackgroundCutoutSettings
import com.example.video.BeautySettings
import com.example.video.CanvasBackgroundSettings
import com.example.video.CanvasBgType
import com.example.video.ChromaKeySettings
import com.example.video.ClipFitMode
import com.example.video.ClipMaskSettings
import com.example.video.ClipTransformSettings
import com.example.video.ColorGradingSettings
import com.example.video.CutoutMode
import com.example.video.EffectCategory
import com.example.video.EffectsLibraryRepository
import com.example.video.ExportConfig
import com.example.video.ExportQualityPreset
import com.example.video.KeyframeEasing
import com.example.video.MaskShapeType
import com.example.video.SfxWaveStyle
import com.example.video.SpeedCurveEvaluator
import com.example.video.SpeedCurvePoint
import com.example.video.SpeedCurvePreset
import com.example.video.StickerOverlayItem
import com.example.video.StudioLanguage
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayItem
import com.example.video.VideoAspectRatio
import com.example.video.VideoClipSourceType
import com.example.video.VideoKeyframe
import com.example.video.VideoPixelProcessor
import com.example.video.VideoProject
import com.example.video.VideoProjectTemplates
import com.example.video.VideoStudioRepository
import com.example.video.VideoTimelineRenderer
import com.example.video.VideoTrackClip
import com.example.video.VideoTransitionType
import com.example.viewmodel.VideoEditorViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MontageStudioProRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:000000000000:android:0000000000000000")
                    .setApiKey("test-api-key")
                    .setProjectId("test-project")
                    .build()
            )
        }
    }

    private fun awaitCondition(timeoutMs: Long = 5000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(20L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Timed out waiting for async ViewModel state after ${timeoutMs}ms", predicate())
    }

    @Test
    fun speedCurveEvaluatorPresetsAreMonotonicAndBounded() {
        assertEquals(8, SpeedCurvePreset.entries.size)
        val rawSpan = 4000L

        SpeedCurvePreset.entries.forEach { preset ->
            val eff = SpeedCurveEvaluator.effectiveDurationMs(rawSpan, 1f, preset, preset.defaultPoints)
            assertTrue("Preset $preset effective duration should be >= 300ms, got $eff", eff >= 300L)

            var prevMapped = -1L
            val samples = 16
            for (i in 0..samples) {
                val t = (eff * i) / samples
                val mapped = SpeedCurveEvaluator.mapTimelineToSourceOffsetMs(t, rawSpan, 1f, preset, preset.defaultPoints)
                assertTrue("Preset $preset mapped $mapped out of [0, $rawSpan]", mapped in 0L..rawSpan)
                assertTrue("Preset $preset non-monotonic at step $i: $mapped < $prevMapped", mapped >= prevMapped)
                prevMapped = mapped
            }
            assertEquals(rawSpan, prevMapped)
        }

        val fastCurve = listOf(SpeedCurvePoint(0f, 3.0f), SpeedCurvePoint(1f, 3.0f))
        val slowCurve = listOf(SpeedCurvePoint(0f, 0.4f), SpeedCurvePoint(1f, 0.4f))
        val fastDur = SpeedCurveEvaluator.effectiveDurationMs(rawSpan, 1f, SpeedCurvePreset.CUSTOM, fastCurve)
        val slowDur = SpeedCurveEvaluator.effectiveDurationMs(rawSpan, 1f, SpeedCurvePreset.CUSTOM, slowCurve)
        assertTrue("Fast curve ($fastDur) must be shorter than raw ($rawSpan)", fastDur < rawSpan)
        assertTrue("Slow curve ($slowDur) must be longer than raw ($rawSpan)", slowDur > rawSpan)
    }

    @Test
    fun pixelProcessorChromaKeyCutoutBeautyEnhanceShiftAndMasksWork() {
        // 1. Chroma key: green -> transparent, red -> opaque
        val chromaBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        for (y in 0 until 16) {
            for (x in 0 until 16) {
                chromaBmp.setPixel(x, y, if (x < 8) Color.GREEN else Color.RED)
            }
        }
        val keyed = VideoPixelProcessor.applyChromaKey(
            chromaBmp,
            ChromaKeySettings(enabled = true, keyColorHex = 0xFF00FF00L, intensity = 0.38f, shadow = 0.14f, feather = 0.14f)
        )
        assertEquals(0, Color.alpha(keyed.getPixel(2, 8)))
        assertEquals(255, Color.alpha(keyed.getPixel(12, 8)))

        // 2. Smart border cutout: connected white border removed, distinct dark blue interior kept
        val cutoutBmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        for (y in 10 until 22) {
            for (x in 10 until 22) {
                cutoutBmp.setPixel(x, y, Color.rgb(0, 34, 170))
            }
        }
        val cutout = VideoPixelProcessor.applySmartBorderCutout(
            cutoutBmp,
            BackgroundCutoutSettings(mode = CutoutMode.SMART_BORDER, sensitivity = 0.30f, feather = 0.15f)
        )
        assertEquals(0, Color.alpha(cutout.getPixel(0, 0)))
        assertEquals(255, Color.alpha(cutout.getPixel(16, 16)))

        // 3. Beauty retouch: modifies skin-tone pixel and lifts brightness
        val skinBase = Color.rgb(205, 155, 120)
        val skinAlt = Color.rgb(190, 142, 110)
        val beautyBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        for (y in 0 until 16) {
            for (x in 0 until 16) {
                beautyBmp.setPixel(x, y, if ((x + y) % 2 == 0) skinBase else skinAlt)
            }
        }
        val retouched = VideoPixelProcessor.applyBeautyRetouch(
            beautyBmp,
            BeautySettings(smoothness = 0.75f, brighten = 0.45f, warmGlow = 0.25f, rosy = 0.2f)
        )
        val outPx = retouched.getPixel(8, 8)
        assertNotEquals(skinBase, outPx)
        assertTrue("Expected brightened red channel", Color.red(outPx) > Color.red(skinBase))

        // 4. Auto enhance boosts a dark flat frame
        val darkBmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(28, 30, 32)) }
        val graded = VideoPixelProcessor.analyzeAutoEnhance(darkBmp)
        assertTrue("Expected positive brightness boost, got ${graded.brightness}", graded.brightness > 0.05f)
        assertTrue("Expected contrast > 1.0, got ${graded.contrast}", graded.contrast > 1.05f)
        assertTrue("Expected shadow lift > 0, got ${graded.shadows}", graded.shadows > 0f)

        // 5. Frame shift estimation detects known positive (dx, dy)
        val prev = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val curr = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val whitePaint = Paint().apply { color = Color.WHITE }
        Canvas(prev).drawRect(20f, 10f, 34f, 20f, whitePaint)
        Canvas(curr).drawRect(24f, 12f, 38f, 22f, whitePaint)
        val (dx, dy) = VideoPixelProcessor.estimateFrameShift(prev, curr, maxShiftPx = 8)
        assertTrue("Expected positive dx, got $dx", dx > 0f)
        assertTrue("Expected positive dy, got $dy", dy > 0f)

        // 6. All 7 non-NONE mask shapes produce non-empty bounds
        val nonNoneShapes = MaskShapeType.entries.filter { it != MaskShapeType.NONE }
        assertEquals(7, nonNoneShapes.size)
        val bounds = RectF()
        nonNoneShapes.forEach { shape ->
            val path = VideoPixelProcessor.buildMaskPath(shape, 100f, 100f, 60f, 50f)
            @Suppress("DEPRECATION")
            path.computeBounds(bounds, true)
            assertFalse("Mask $shape should not be empty", bounds.isEmpty)
        }
    }

    @Test
    fun audioDspAndMixerProcessesGateEnhanceFadesAndMixing() {
        val sampleRate = 22050
        val count = 4410 // 200ms

        // Noise gate silences very low-amplitude alternating noise
        val quietNoise = ShortArray(count) { i -> if (i % 2 == 0) 120.toShort() else (-120).toShort() }
        val gated = AudioDspAndMixer.processPcm(quietNoise, sampleRate, noiseReduction = true)
        assertTrue("Noise gate should silence quiet noise", gated.all { it.toInt() == 0 })

        // Voice enhance lifts quiet 440Hz sine peak
        val quietSine = ShortArray(count) { i ->
            (sin(2.0 * PI * 440.0 * i / sampleRate) * 2400.0).roundToInt().toShort()
        }
        val origPeak = quietSine.maxOf { abs(it.toInt()) }
        val enhanced = AudioDspAndMixer.processPcm(quietSine, sampleRate, voiceEnhance = true)
        val enhancedPeak = enhanced.maxOf { abs(it.toInt()) }
        assertTrue("Voice enhance peak ($enhancedPeak) should exceed original ($origPeak)", enhancedPeak > origPeak)

        // Fade-in & fade-out pull first and last sample to 0
        val faded = AudioDspAndMixer.processPcm(quietSine, sampleRate, fadeInMs = 50L, fadeOutMs = 50L)
        assertEquals(0, faded.first().toInt())
        assertEquals(0, faded.last().toInt())

        // Mix active vs muted/empty project audio
        val effectsRepo = EffectsLibraryRepository(context)
        val emptyMix = AudioDspAndMixer.mixProjectAudioPcm(VideoProject(), effectsRepo, 1500L)
        assertNull(emptyMix)

        val mutedProject = VideoProject(
            audioClips = listOf(AudioTrackClip(title = "كتم", sfxWaveStyle = SfxWaveStyle.WHOOSH, muted = true, durationMs = 800L))
        )
        assertNull(AudioDspAndMixer.mixProjectAudioPcm(mutedProject, effectsRepo, 1500L))

        val activeProject = VideoProject(
            audioClips = listOf(
                AudioTrackClip(
                    title = "ووش",
                    sfxWaveStyle = SfxWaveStyle.WHOOSH,
                    startMs = 0L,
                    durationMs = 800L,
                    volume = 0.9f,
                    voiceEnhance = true,
                    audioFilter = "studio"
                )
            )
        )
        val mixed = AudioDspAndMixer.mixProjectAudioPcm(activeProject, effectsRepo, 1500L)
        assertNotNull(mixed)
        assertTrue(mixed!!.any { it.toInt() != 0 })
    }

    @Test
    fun timelineRendererHandlesProEffectsMasksSpeedCurveAndCanvasBackgrounds() {
        val renderer = VideoTimelineRenderer(context)
        val clip = VideoTrackClip(
            title = "مشهد متقدم",
            sourceType = VideoClipSourceType.COLOR_CARD,
            trimStartMs = 0L,
            trimEndMs = 4000L,
            sourceDurationMs = 4000L,
            reversed = true,
            speedCurvePreset = SpeedCurvePreset.HERO,
            speedCurvePoints = SpeedCurvePreset.HERO.defaultPoints,
            transform = ClipTransformSettings(rotationDeg = 15f, flipHorizontal = true, cropZoom = 1.1f, fitMode = ClipFitMode.FILL),
            chromaKey = ChromaKeySettings(enabled = true, keyColorHex = 0xFF00FF00L),
            mask = ClipMaskSettings(shape = MaskShapeType.CIRCLE, feather = 0.1f),
            beauty = BeautySettings(smoothness = 0.3f, brighten = 0.15f),
            opacity = 0.9f,
            blendMode = "screen",
            transitionIn = VideoTransitionType.CROSSFADE,
            colorGrading = ColorGradingSettings(exposure = 0.1f, highlights = 0.1f, shadows = 0.12f, fade = 0.08f, grain = 0.25f)
        )
        val baseProject = VideoProject(
            aspectRatio = VideoAspectRatio.PORTRAIT_9_16,
            clips = listOf(clip),
            textOverlays = listOf(
                TextOverlayItem(
                    text = "شام AI",
                    startMs = 0L,
                    endMs = 3000L,
                    strokeWidth = 3f,
                    rotationDeg = -4f,
                    opacity = 0.95f,
                    letterSpacing = 0.05f,
                    keyframes = listOf(
                        VideoKeyframe(timeOffsetMs = 0L, scale = 0.9f, opacity = 0.5f, easing = KeyframeEasing.LINEAR),
                        VideoKeyframe(timeOffsetMs = 1500L, scale = 1.2f, opacity = 1.0f, easing = KeyframeEasing.EASE_IN_OUT)
                    )
                )
            ),
            stickerOverlays = listOf(
                StickerOverlayItem(
                    emojiOrSymbol = "✨",
                    label = "بريق",
                    startMs = 0L,
                    endMs = 3000L,
                    opacity = 0.9f,
                    keyframes = listOf(
                        VideoKeyframe(timeOffsetMs = 0L, offsetX = -0.1f, scale = 0.8f),
                        VideoKeyframe(timeOffsetMs = 1500L, offsetX = 0.1f, scale = 1.3f)
                    )
                )
            ),
            appliedEffects = listOf(
                AppliedEffectLayer(
                    presetId = "pt_golden_sparks",
                    titleAr = "شرار ذهبي",
                    category = EffectCategory.PARTICLES,
                    rendererKey = "particles_sparks",
                    startMs = 0L,
                    endMs = 3000L
                )
            )
        )

        val blurProj = baseProject.copy(canvasBackground = CanvasBackgroundSettings(type = CanvasBgType.BLUR, blurAmount = 0.6f))
        val blurBmp = renderer.renderFrame(blurProj, positionMs = 900L, outWidth = 180, outHeight = 320)
        assertEquals(180, blurBmp.width)
        assertEquals(320, blurBmp.height)

        val gradProj = baseProject.copy(
            canvasBackground = CanvasBackgroundSettings(
                type = CanvasBgType.GRADIENT,
                colorHex = 0xFF0A192FL,
                secondaryColorHex = 0xFF10B981L
            )
        )
        val gradBmp = renderer.renderFrame(gradProj, positionMs = 1200L, outWidth = 180, outHeight = 320)
        assertEquals(180, gradBmp.width)
        assertEquals(320, gradBmp.height)
    }

    @Test
    fun repositoryRoundTripAndDuplicatePreserveAllNewFields() = runBlocking {
        val repo = VideoStudioRepository(context)
        val original = VideoProject(
            id = "proj_pro_roundtrip",
            title = "مشروع احترافي",
            aspectRatio = VideoAspectRatio.PORTRAIT_4_5,
            canvasBackground = CanvasBackgroundSettings(
                type = CanvasBgType.GRADIENT,
                colorHex = 0xFF112233L,
                secondaryColorHex = 0xFF445566L,
                blurAmount = 0.72f
            ),
            clips = listOf(
                VideoTrackClip(
                    id = "clip_1",
                    title = "لقطة",
                    sourceType = VideoClipSourceType.COLOR_CARD,
                    trimStartMs = 100L,
                    trimEndMs = 3600L,
                    sourceDurationMs = 4000L,
                    reversed = true,
                    speedCurvePreset = SpeedCurvePreset.CUSTOM,
                    speedCurvePoints = listOf(SpeedCurvePoint(0f, 1.0f), SpeedCurvePoint(0.5f, 2.4f), SpeedCurvePoint(1f, 0.7f)),
                    transform = ClipTransformSettings(90f, true, false, 1.25f, 0.08f, -0.05f, ClipFitMode.STRETCH),
                    chromaKey = ChromaKeySettings(true, 0xFF0055FFL, 0.42f, 0.2f, 0.18f),
                    mask = ClipMaskSettings(MaskShapeType.STAR, 0.45f, 0.55f, 0.7f, 0.6f, 22f, 0.12f, true),
                    cutout = BackgroundCutoutSettings(CutoutMode.SMART_BORDER, 0.35f, 0.2f, "/tmp/test.png"),
                    stabilizationStrength = 0.65f,
                    beauty = BeautySettings(0.5f, 0.3f, 0.2f, 0.15f),
                    opacity = 0.82f,
                    blendMode = "multiply",
                    colorGrading = ColorGradingSettings(
                        brightness = 0.1f, contrast = 1.2f, saturation = 1.15f, warmth = 0.08f, vignette = 0.25f,
                        lutPresetKey = "lut_damascus_gold", exposure = 0.12f, highlights = -0.1f, shadows = 0.18f,
                        tint = -0.05f, fade = 0.14f, sharpen = 0.35f, grain = 0.28f
                    )
                )
            ),
            textOverlays = listOf(
                TextOverlayItem(
                    id = "txt_1",
                    text = "عنوان",
                    startMs = 0L,
                    endMs = 2000L,
                    animation = TextAnimationStyle.NEON_GLOW,
                    strokeColorHex = 0xFFFF0000L,
                    strokeWidth = 4.5f,
                    rotationDeg = 12f,
                    opacity = 0.85f,
                    letterSpacing = 0.1f,
                    keyframes = listOf(VideoKeyframe(timeOffsetMs = 500L, scale = 1.4f, easing = KeyframeEasing.OVERSHOOT))
                )
            ),
            stickerOverlays = listOf(
                StickerOverlayItem(
                    id = "stk_1",
                    emojiOrSymbol = "🔥",
                    label = "نار",
                    startMs = 200L,
                    endMs = 1800L,
                    opacity = 0.75f,
                    keyframes = listOf(VideoKeyframe(timeOffsetMs = 400L, rotationDeg = 30f))
                )
            ),
            audioClips = listOf(
                AudioTrackClip(
                    id = "aud_1",
                    title = "صوت",
                    sfxWaveStyle = SfxWaveStyle.EMERALD_CHIME,
                    noiseReduction = true,
                    voiceEnhance = true,
                    audioFilter = "podcast"
                )
            ),
            appliedEffects = listOf(
                AppliedEffectLayer(
                    id = "fx_1",
                    presetId = "custom_1",
                    titleAr = "ملصق",
                    category = EffectCategory.FRAME_OVERLAY,
                    rendererKey = "custom_image_overlay",
                    startMs = 0L,
                    endMs = 1000L,
                    customAssetPath = "/tmp/overlay.png"
                )
            )
        )

        repo.saveProject(original)
        val loaded = repo.getProject(original.id)
        assertNotNull(loaded)
        loaded!!
        assertEquals(CanvasBgType.GRADIENT, loaded.canvasBackground.type)
        assertEquals(0.72f, loaded.canvasBackground.blurAmount, 0.001f)

        val c = loaded.clips.single()
        assertTrue(c.reversed)
        assertEquals(SpeedCurvePreset.CUSTOM, c.speedCurvePreset)
        assertEquals(3, c.speedCurvePoints.size)
        assertEquals(ClipFitMode.STRETCH, c.transform.fitMode)
        assertTrue(c.transform.flipHorizontal)
        assertTrue(c.chromaKey.enabled)
        assertEquals(0xFF0055FFL, c.chromaKey.keyColorHex)
        assertEquals(MaskShapeType.STAR, c.mask.shape)
        assertTrue(c.mask.inverted)
        assertEquals(CutoutMode.SMART_BORDER, c.cutout.mode)
        assertEquals("/tmp/test.png", c.cutout.processedImagePath)
        assertEquals(0.65f, c.stabilizationStrength, 0.001f)
        assertEquals(0.5f, c.beauty.smoothness, 0.001f)
        assertEquals(0.82f, c.opacity, 0.001f)
        assertEquals("multiply", c.blendMode)
        assertEquals(0.12f, c.colorGrading.exposure, 0.001f)
        assertEquals(0.28f, c.colorGrading.grain, 0.001f)
        assertEquals(0.35f, c.colorGrading.sharpen, 0.001f)

        val t = loaded.textOverlays.single()
        assertEquals(4.5f, t.strokeWidth, 0.001f)
        assertEquals(12f, t.rotationDeg, 0.001f)
        assertEquals(1, t.keyframes.size)

        val s = loaded.stickerOverlays.single()
        assertEquals(0.75f, s.opacity, 0.001f)
        assertEquals(1, s.keyframes.size)

        val a = loaded.audioClips.single()
        assertTrue(a.noiseReduction)
        assertTrue(a.voiceEnhance)
        assertEquals("podcast", a.audioFilter)

        assertEquals("/tmp/overlay.png", loaded.appliedEffects.single().customAssetPath)

        val dup = repo.duplicateProject(original.id)
        assertNotNull(dup)
        assertNotEquals(original.id, dup!!.id)
        assertEquals(original.clips.single().blendMode, dup.clips.single().blendMode)
    }

    @Test
    fun aiMontagePlannerOfflineCommandsCaptionsAndMotionKeyframesWork() = runBlocking {
        val container = ShamContainer(context)
        val planner = container.aiMontagePlanner
        var project = VideoProject(
            clips = listOf(VideoTrackClip(title = "مقطع", sourceType = VideoClipSourceType.COLOR_CARD, trimEndMs = 4000L))
        )

        project = planner.applyConversationalCommand(project, "اعكس الفيديو").project
        assertTrue(project.clips.single().reversed)

        project = planner.applyConversationalCommand(project, "دوّر المقطع").project
        assertEquals(90f, project.clips.single().transform.rotationDeg, 0.1f)

        project = planner.applyConversationalCommand(project, "فعّل كروما الشاشة الخضراء").project
        assertTrue(project.clips.single().chromaKey.enabled)

        project = planner.applyConversationalCommand(project, "طبّق قناع دائري").project
        assertEquals(MaskShapeType.CIRCLE, project.clips.single().mask.shape)

        project = planner.applyConversationalCommand(project, "ثبّت الفيديو").project
        assertTrue(project.clips.single().stabilizationStrength >= 0.5f)

        project = planner.applyConversationalCommand(project, "أضف تجميل للبشرة").project
        assertTrue(project.clips.single().beauty.isActive)

        project = planner.applyConversationalCommand(project, "طبّق منحنى مونتاج").project
        assertEquals(SpeedCurvePreset.MONTAGE, project.clips.single().speedCurvePreset)

        val captions = planner.buildAutoCaptionsFromScript(
            "مرحباً بكم في استوديو شام. هذا اختبار عملي للترجمة التلقائية! نتمنى لكم مونتاجاً رائعاً.",
            startMs = 0L,
            totalDurationMs = 9000L
        )
        assertTrue("Expected at least 3 caption segments, got ${captions.size}", captions.size >= 3)
        for (i in 1 until captions.size) {
            assertTrue("Captions must be sequential", captions[i].startMs >= captions[i - 1].endMs)
        }

        listOf("zoom_in", "zoom_out", "pan_left", "pan_right", "dramatic_spin", "pulse").forEach { style ->
            val kfs = planner.buildMotionKeyframes(style, 3000L)
            assertTrue("Motion style $style must generate >= 2 keyframes", kfs.size >= 2)
        }
    }

    @Test
    fun exportConfig4kAlignmentAndOfflineEffectPackDownloadWork() = runBlocking {
        assertEquals(20, EffectCategory.entries.size)
        assertEquals(6, VideoProjectTemplates.all.size)
        assertEquals(7, VideoAspectRatio.entries.size)

        VideoAspectRatio.entries.forEach { aspect ->
            val (w, h) = ExportQualityPreset.UHD_4K.resolveDimensions(aspect)
            assertEquals("4K width for $aspect must align to 16", 0, w % 16)
            assertEquals("4K height for $aspect must align to 16", 0, h % 16)
            assertTrue(w >= 256 && h >= 256)
        }

        val cfgSmall = ExportConfig.fromPreset(ExportQualityPreset.HD_720P).copy(includeAudio = false)
        val cfgLarge = ExportConfig.fromPreset(ExportQualityPreset.UHD_4K).copy(includeAudio = true)
        assertTrue(cfgSmall.estimateFileSizeMb(10_000L) >= 0.1f)
        assertTrue(cfgLarge.estimateFileSizeMb(10_000L) > cfgSmall.estimateFileSizeMb(10_000L))

        val effectsRepo = EffectsLibraryRepository(context)
        val cachedRes = effectsRepo.cacheCategoryPackOffline(EffectCategory.VISUAL_FX)
        assertTrue("Expected offline pack caching success", cachedRes.isSuccess)
        assertTrue((cachedRes.getOrNull() ?: 0) > 0)
        assertTrue(EffectCategory.VISUAL_FX.key in effectsRepo.loadDownloadedPackKeys())
    }

    @Test
    fun viewModelProControlsMergeLanguageCaptionsAnimateAndUndoRedoWork() {
        val container = ShamContainer(context)
        val vm = VideoEditorViewModel(container, currentUserId = "user_pro_test")
        awaitCondition { vm.activeProject.value.clips.isNotEmpty() }

        val clipId = vm.activeProject.value.clips.first().id

        vm.toggleClipReverse(clipId)
        assertTrue(vm.activeProject.value.clips.first().reversed)

        vm.rotateClip90(clipId)
        assertEquals(90f, vm.activeProject.value.clips.first().transform.rotationDeg, 0.1f)

        vm.toggleClipFlipH(clipId)
        assertTrue(vm.activeProject.value.clips.first().transform.flipHorizontal)

        vm.updateClipSpeedCurve(clipId, SpeedCurvePreset.BULLET)
        assertEquals(SpeedCurvePreset.BULLET, vm.activeProject.value.clips.first().speedCurvePreset)

        vm.updateClipChromaKey(clipId, ChromaKeySettings(enabled = true))
        assertTrue(vm.activeProject.value.clips.first().chromaKey.enabled)

        vm.updateClipMask(clipId, ClipMaskSettings(shape = MaskShapeType.HEART))
        assertEquals(MaskShapeType.HEART, vm.activeProject.value.clips.first().mask.shape)

        vm.updateClipBeauty(clipId, BeautySettings(smoothness = 0.6f, brighten = 0.2f))
        assertTrue(vm.activeProject.value.clips.first().beauty.isActive)

        vm.updateClipStabilization(clipId, 0.8f)
        assertEquals(0.8f, vm.activeProject.value.clips.first().stabilizationStrength, 0.001f)

        // Undo & Redo
        assertTrue(vm.canUndo.value)
        vm.undo()
        assertEquals(0f, vm.activeProject.value.clips.first().stabilizationStrength, 0.001f)
        assertTrue(vm.canRedo.value)
        vm.redo()
        assertEquals(0.8f, vm.activeProject.value.clips.first().stabilizationStrength, 0.001f)

        // Duplicate & Merge
        val initialCount = vm.activeProject.value.clips.size
        vm.duplicateClip(clipId)
        assertEquals(initialCount + 1, vm.activeProject.value.clips.size)
        vm.mergeWithNextClip(clipId)
        assertEquals(initialCount, vm.activeProject.value.clips.size)

        // Language toggle
        assertEquals(StudioLanguage.AR, vm.studioLanguage.value)
        vm.toggleStudioLanguage()
        assertEquals(StudioLanguage.EN, vm.studioLanguage.value)

        // Script captions & animate photo
        val beforeTexts = vm.activeProject.value.textOverlays.size
        vm.generateAutoCaptionsFromScript("السطر الأول. السطر الثاني.")
        assertTrue(vm.activeProject.value.textOverlays.size >= beforeTexts + 2)

        vm.animatePhotoClip(clipId, "pan_right")
        assertTrue(vm.activeProject.value.clips.first().keyframes.size >= 2)
    }
}
