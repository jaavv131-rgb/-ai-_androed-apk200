package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.AiMemoryItem
import com.example.data.remote.GeneratedLinkCode
import com.example.data.remote.LinkVerificationResult
import com.example.data.remote.LinkedWebSession
import com.example.data.remote.PendingAiMemoryEntry
import com.example.data.remote.PendingAiMemoryStore
import com.example.data.remote.WebLinkCodeRecord
import com.example.data.remote.WebsiteLinkCrypto
import com.example.data.remote.WebsiteLinkLogic
import com.example.ui.components.studio.StudioFontsPickerSheet
import com.example.ui.components.studio.StudioTextTemplatesSheet
import com.example.ui.screens.WebsiteLinkScreenContent
import com.example.ui.screens.WebsiteLinkUiState
import com.example.ui.theme.ArabicFontOption
import com.example.ui.theme.CustomFontStore
import com.example.ui.theme.StudioFontCatalog
import com.example.ui.theme.StudioFontCategory
import com.example.video.AudioDspAndMixer
import com.example.video.CutoutMode
import com.example.video.EffectCategory
import com.example.video.EffectThemeCollection
import com.example.video.EffectsLibraryRepository
import com.example.video.ExportConfig
import com.example.video.ExportQualityPreset
import com.example.video.KeyframeEasing
import com.example.video.KeyframeInterpolator
import com.example.video.MotionTrackData
import com.example.video.MotionTrackEngine
import com.example.video.MotionTrackSample
import com.example.video.SlowMoInterpolationMode
import com.example.video.SpeedCurveEvaluator
import com.example.video.SpeedCurvePoint
import com.example.video.StickerOverlayItem
import com.example.video.TextOverlayItem
import com.example.video.TextTemplateCatalog
import com.example.video.TextTemplateCategory
import com.example.video.VideoClipSourceType
import com.example.video.VideoExportManager
import com.example.video.VideoExportState
import com.example.video.VideoKeyframe
import com.example.video.VideoMp4Exporter
import com.example.video.VideoProject
import com.example.video.VideoSlowMoInterpolator
import com.example.video.VideoStudioRepository
import com.example.video.VideoTimelineRenderer
import com.example.video.VideoTrackClip
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ShamProUpgradeAndWebLinkRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun test01_effectsLibraryAnd30ThemesHaveUniqueNonDuplicatePresets() = runBlocking {
        assertEquals(20, EffectCategory.entries.size)
        val repo = EffectsLibraryRepository(context)
        val all = repo.getAllPresets()
        assertTrue("Expected >= 250 unique presets, got ${all.size}", all.size >= 250)
        assertEquals(30, EffectThemeCollection.all30.size)

        val numbers = EffectThemeCollection.all30.map { it.number }.toSet()
        assertEquals((1..30).toSet(), numbers)

        for (theme in EffectThemeCollection.all30) {
            val resolved = EffectThemeCollection.resolvePresets(theme, all)
            assertTrue("Theme ${theme.number} (${theme.titleEn}) has < 4 presets", resolved.size >= 4)
            assertEquals(
                "Theme ${theme.number} contains duplicate preset IDs",
                resolved.size,
                resolved.map { it.id }.toSet().size
            )
        }
    }

    @Test
    fun test02_textTemplatesCatalogHas100UniqueAcross20CategoriesAndPreservesLegacyIds() {
        assertEquals(20, TextTemplateCategory.entries.size)
        val templates = TextTemplateCatalog.templates
        assertEquals(100, templates.size)
        assertEquals(100, templates.map { it.id }.toSet().size)

        val legacyIds = listOf(
            "tpl_cinema", "tpl_neon", "tpl_3d_gold", "tpl_fire", "tpl_ice", "tpl_glitch",
            "tpl_shadow", "tpl_typewriter", "tpl_wave", "tpl_reels_pop", "tpl_rtl_promo"
        )
        val idSet = templates.map { it.id }.toSet()
        legacyIds.forEach { legacy ->
            assertTrue("Missing legacy template ID: $legacy", legacy in idSet)
        }

        val sample = templates.first { it.id == "tpl_cinema" }
        val edited = TextOverlayItem(
            text = "نص معدل للاختبار",
            startMs = 0L,
            endMs = 2000L,
            fontKey = sample.fontKey,
            shadowColorHex = 0xFF00E676L,
            shadowRadius = 12f,
            animSpeed = 1.6f
        )
        assertEquals(0xFF00E676L, edited.shadowColorHex)
        assertEquals(12f, edited.shadowRadius, 0.01f)
        assertEquals(1.6f, edited.animSpeed, 0.01f)
    }

    @Test
    fun test03_fontsCatalogHas28BundledFontsFavoritesAndZipSlipSafeImport() {
        assertEquals(7, ArabicFontOption.entries.size)
        assertEquals(11, StudioFontCategory.entries.size)
        val bundled = StudioFontCatalog.bundledFonts
        assertEquals(28, bundled.size)
        assertEquals(28, bundled.map { it.key }.toSet().size)

        val filtered = StudioFontCatalog.filterFonts(
            all = bundled,
            query = "almarai",
            category = null,
            favoritesOnly = false,
            customOnly = false,
            favoriteKeys = emptySet()
        )
        assertTrue(filtered.any { it.key.equals("almarai", ignoreCase = true) })

        val toggled = StudioFontCatalog.toggleFavorite(context, "almarai")
        assertTrue("almarai" in toggled)
        assertTrue("almarai" in StudioFontCatalog.getFavoriteKeys(context))

        // Build a synthetic TTF (valid sfnt magic bytes) + zip containing a zip-slip traversal entry
        val fakeTtf = ByteArray(128).apply {
            this[0] = 0x00; this[1] = 0x01; this[2] = 0x00; this[3] = 0x00
        }
        val zipFile = File(context.cacheDir, "test_fonts_pack.zip")
        val escapedMarker = File(context.filesDir, "evil_escaped.ttf")
        escapedMarker.delete()
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("../../evil_escaped.ttf"))
            zos.write(fakeTtf)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("ArabicCustom.ttf"))
            zos.write(fakeTtf)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("EnglishCustom.otf"))
            zos.write(fakeTtf)
            zos.closeEntry()
        }
        val importRes = CustomFontStore.importFontPackZip(context, Uri.fromFile(zipFile))
        assertTrue("ZIP import failed: ${importRes.exceptionOrNull()}", importRes.isSuccess)
        assertFalse("Zip-slip entry MUST NOT escape to filesDir", escapedMarker.exists())
        val importedNames = importRes.getOrThrow().map { it.displayName }
        assertTrue(importedNames.none { it.contains("evil", ignoreCase = true) })
        assertTrue(importedNames.size >= 1)
    }

    @Test
    fun test04_keyframesEasingsBezierCopyShiftScaleAndRenderer() {
        assertEquals(6, KeyframeEasing.entries.size)
        // Linear cubic-bezier (0,0)-(1,1) returns x
        assertEquals(0.5f, KeyframeInterpolator.solveCubicBezier(0.5f, 0f, 0f, 1f, 1f), 0.01f)
        // Ease-in (0.42, 0, 1, 1) is below 0.5 at x = 0.5
        val easeInMid = KeyframeInterpolator.solveCubicBezier(0.5f, 0.42f, 0f, 1f, 1f)
        assertTrue("Expected easeInMid < 0.45, got $easeInMid", easeInMid < 0.45f)

        val k1 = VideoKeyframe(timeOffsetMs = 0L, offsetX = -0.3f, scale = 0.8f, opacity = 0.2f, easing = KeyframeEasing.LINEAR)
        val k2Linear = VideoKeyframe(timeOffsetMs = 1000L, offsetX = 0.3f, scale = 1.6f, opacity = 1.0f, easing = KeyframeEasing.LINEAR)
        val linearMid = KeyframeInterpolator.evaluate(listOf(k1, k2Linear), 500L)
        assertEquals(0f, linearMid.offsetX, 0.05f)
        assertTrue(linearMid.scale in 1.15f..1.25f)

        val k2 = VideoKeyframe(
            timeOffsetMs = 1000L, offsetX = 0.3f, scale = 1.6f, opacity = 1.0f,
            easing = KeyframeEasing.BEZIER, bezierX1 = 0.2f, bezierY1 = 0.9f, bezierX2 = 0.2f, bezierY2 = 1.0f
        )
        val bezierMid = KeyframeInterpolator.evaluate(listOf(k1, k2), 500L)
        assertTrue("Expected fast-out Bezier to pass 0.2, got ${bezierMid.offsetX}", bezierMid.offsetX > 0.2f)

        val copied = KeyframeInterpolator.copyAtOffset(k1, 1500L)
        assertNotEquals(k1.id, copied.id)
        assertEquals(1500L, copied.timeOffsetMs)

        val shifted = KeyframeInterpolator.shiftAll(listOf(k1, k2), 200L, 2000L)
        assertEquals(200L, shifted.first().timeOffsetMs)
        assertEquals(1200L, shifted.last().timeOffsetMs)

        val scaled = KeyframeInterpolator.scaleTiming(listOf(k1, k2), 0.5f, 2000L)
        assertEquals(500L, scaled.last().timeOffsetMs)

        // Render frames with animated Clip, PIP, Text, and Sticker
        val project = VideoProject(
            title = "اختبار كي فريم",
            clips = listOf(
                VideoTrackClip(
                    title = "خلفية",
                    sourceType = VideoClipSourceType.COLOR_CARD,
                    trimEndMs = 2000L,
                    sourceDurationMs = 2000L,
                    keyframes = listOf(k1, k2)
                )
            ),
            textOverlays = listOf(
                TextOverlayItem(
                    text = "شام AI",
                    startMs = 0L,
                    endMs = 2000L,
                    keyframes = listOf(k1, k2)
                )
            ),
            stickerOverlays = listOf(
                StickerOverlayItem(
                    emojiOrSymbol = "★",
                    label = "نجمة",
                    startMs = 0L,
                    endMs = 2000L,
                    keyframes = listOf(k1, k2)
                )
            )
        )
        val renderer = VideoTimelineRenderer(context)
        val frame0 = renderer.renderFrame(project, 0L, 160, 90, includeWatermark = false)
        val frame1 = renderer.renderFrame(project, 900L, 160, 90, includeWatermark = false)
        assertEquals(160, frame0.width)
        assertEquals(90, frame1.height)
        assertFalse(frame0.isRecycled)
        assertFalse(frame1.isRecycled)
    }

    @Test
    fun test05_speedRange01To100AndSlowMoInterpolation() {
        assertEquals(0.1f, SpeedCurveEvaluator.MIN_SPEED, 0.001f)
        assertEquals(100.0f, SpeedCurveEvaluator.MAX_SPEED, 0.001f)
        val points = listOf(
            SpeedCurvePoint(0f, 0.1f),
            SpeedCurvePoint(0.5f, 10f),
            SpeedCurvePoint(1f, 100f)
        )
        val slow = SpeedCurveEvaluator.sampleSpeedAt(0f, points)
        val fast = SpeedCurveEvaluator.sampleSpeedAt(1f, points)
        assertEquals(0.1f, slow, 0.01f)
        assertEquals(100f, fast, 0.01f)

        val black = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(20, 40, 60)) }
        val white = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(220, 200, 180)) }

        val blended = VideoSlowMoInterpolator.interpolate(black, white, 0.5f, SlowMoInterpolationMode.FRAME_BLEND)
        val midPixel = blended.getPixel(8, 8)
        assertTrue(Color.red(midPixel) in 105..135)

        val flow = VideoSlowMoInterpolator.interpolate(black, white, 0.5f, SlowMoInterpolationMode.OPTICAL_FLOW)
        val flowPixel = flow.getPixel(8, 8)
        assertTrue(Color.red(flowPixel) in 90..150)
    }

    @Test
    fun test06_motionTrackingTracksMovingSquareAndCutoutEnumExists() {
        assertNotNull(CutoutMode.SMART_BORDER)
        val w = 64
        val h = 64
        val track = MotionTrackEngine.trackWithFrameProvider(
            durationMs = 1000L,
            targetXNorm = 0.25f,
            targetYNorm = 0.5f,
            boxSizeNorm = 0.18f,
            sampleCount = 6
        ) { tMs ->
            val frac = (tMs / 1000f).coerceIn(0f, 1f)
            val cx = (0.25f + frac * 0.45f) * w
            val cy = 0.5f * h
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.BLACK)
                val c = Canvas(this)
                val p = Paint().apply { color = Color.WHITE }
                c.drawRect(cx - 5f, cy - 5f, cx + 5f, cy + 5f, p)
            }
        }
        assertTrue(track.samples.size >= 4)
        assertTrue(
            "Expected tracked X to move right: first=${track.samples.first().xNorm}, last=${track.samples.last().xNorm}",
            track.samples.last().xNorm > track.samples.first().xNorm + 0.15f
        )
        val kfs = MotionTrackEngine.toOverlayKeyframes(track, baseXNorm = 0.5f, baseYNorm = 0.5f)
        assertEquals(track.samples.size, kfs.size)
    }

    @Test
    fun test07_audioDspBeatDetectionAndWavRoundTrip() {
        val sampleRate = 8000
        val totalSamples = sampleRate * 2 // 2 seconds
        val pcm = ShortArray(totalSamples)
        // Inject 3 crisp high-energy pulses at 0.3s, 0.9s, 1.5s over a quiet floor
        for (i in 0 until totalSamples) pcm[i] = 80
        listOf(2400, 7200, 12000).forEach { center ->
            for (k in -120..120) {
                if (center + k in 0 until totalSamples) {
                    pcm[center + k] = if (k % 2 == 0) 24000 else -24000
                }
            }
        }
        val beats = AudioDspAndMixer.detectBeatTimestampsMs(pcm, sampleRate = sampleRate, minGapMs = 250L, sensitivity = 1.4f)
        assertTrue("Expected >= 2 detected beats, got $beats", beats.size >= 2)

        val processed = AudioDspAndMixer.processPcm(pcm.copyOf(), sampleRate, noiseReduction = true, voiceEnhance = true, fadeInMs = 100L)
        assertEquals(pcm.size, processed.size)

        val bytes = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        pcm.forEach { bytes.putShort(it) }
        val wavFile = File(context.cacheDir, "test_roundtrip.wav")
        AudioDspAndMixer.writePcm16Wav(wavFile, bytes.array(), sampleRate, 1)
        val readBack = AudioDspAndMixer.readWavPcm16Mono(wavFile)
        assertNotNull(readBack)
        assertEquals(sampleRate, readBack!!.second)
        assertTrue(abs(readBack.first.size - pcm.size) <= 2)
    }

    @Test
    fun test08_exportConfigSmartHdrLutAndBackgroundExportManager() = runBlocking {
        val sdr = ExportConfig.fromPreset(ExportQualityPreset.UHD_4K, smartHdr = false)
        val hdr = ExportConfig.fromPreset(ExportQualityPreset.UHD_4K, smartHdr = true)
        assertTrue(hdr.estimateFileSizeMb(10_000L) > sdr.estimateFileSizeMb(10_000L))
        assertEquals(4, ExportQualityPreset.entries.size)

        val lut = VideoMp4Exporter.buildSmartHdrLut()
        assertEquals(256, lut.size)
        assertTrue(lut[0] <= lut[64] && lut[64] <= lut[128] && lut[128] <= lut[255])
        val pixels = intArrayOf(Color.argb(255, 32, 128, 224))
        VideoMp4Exporter.applySmartHdrLutInPlace(pixels, lut)
        assertEquals(255, Color.alpha(pixels[0]))

        val manager = VideoExportManager(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val gate = CompletableDeferred<Unit>()
        manager.startExport("مشروع تجريبي") { onProgress ->
            onProgress(0.5f, "نصف الطريق")
            gate.await()
            VideoExportState.Failed("done-test")
        }
        delay(60)
        assertTrue(manager.isExporting)
        assertEquals("مشروع تجريبي", manager.activeProjectTitle.value)
        manager.cancelExport()
        assertFalse(manager.isExporting)
        manager.resetIfFinished()
        assertEquals(VideoExportState.Idle, manager.state.value)
    }

    @Test
    fun test09_projectJsonRoundTripPreservesAllNewStudioFields() {
        val repo = VideoStudioRepository(context)
        val project = VideoProject(
            title = "مشروع حفظ واسترجاع",
            clips = listOf(
                VideoTrackClip(
                    title = "مقطع سريع",
                    sourceType = VideoClipSourceType.COLOR_CARD,
                    speed = 100f,
                    slowMoMode = SlowMoInterpolationMode.OPTICAL_FLOW,
                    keyframes = listOf(
                        VideoKeyframe(
                            timeOffsetMs = 400L,
                            easing = KeyframeEasing.BEZIER,
                            bezierX1 = 0.15f, bezierY1 = 0.85f, bezierX2 = 0.35f, bezierY2 = 0.95f
                        )
                    ),
                    motionTrack = MotionTrackData(
                        targetX = 0.3f,
                        targetY = 0.4f,
                        boxSize = 0.2f,
                        samples = listOf(MotionTrackSample(0L, 0.3f, 0.4f), MotionTrackSample(500L, 0.6f, 0.5f))
                    )
                )
            ),
            textOverlays = listOf(
                TextOverlayItem(
                    text = "عنوان",
                    startMs = 0L,
                    endMs = 1500L,
                    shadowColorHex = 0xFF00FF88L,
                    shadowRadius = 9f,
                    animSpeed = 1.75f
                )
            )
        )
        val encoded = repo.encodeProject(project).toString()
        val decoded = repo.decodeProject(encoded)
        val clip = decoded.clips.first()
        assertEquals(100f, clip.speed, 0.01f)
        assertEquals(SlowMoInterpolationMode.OPTICAL_FLOW, clip.slowMoMode)
        assertEquals(KeyframeEasing.BEZIER, clip.keyframes.first().easing)
        assertEquals(0.15f, clip.keyframes.first().bezierX1, 0.01f)
        assertEquals(2, clip.motionTrack?.samples?.size)
        val text = decoded.textOverlays.first()
        assertEquals(0xFF00FF88L, text.shadowColorHex)
        assertEquals(9f, text.shadowRadius, 0.01f)
        assertEquals(1.75f, text.animSpeed, 0.01f)
    }

    @Test
    fun test10_websiteLinkCryptoLogicAndOfflineMemoryQueue() {
        val codes = (1..25).map { WebsiteLinkCrypto.generateCode() }.toSet()
        assertEquals(25, codes.size)
        val sample = codes.first()
        assertTrue(WebsiteLinkCrypto.isValidCodeFormat(sample))
        val compact = sample.replace("-", "").lowercase()
        assertEquals(sample, WebsiteLinkCrypto.normalizeCode(compact))

        val hash = WebsiteLinkCrypto.sha256Hex(sample)
        assertTrue(WebsiteLinkCrypto.isValidSha256Hex(hash))
        assertFalse(hash.contains(sample.removePrefix("SHAM-").take(5), ignoreCase = true))

        val now = 1_000_000L
        assertTrue(
            WebsiteLinkLogic.evaluateRedemption("alice", "Alice", "pending", now + 60_000L, "alice", now)
                is LinkVerificationResult.SameAccountApproved
        )
        assertTrue(
            WebsiteLinkLogic.evaluateRedemption("alice", "Alice", "pending", now + 60_000L, "bob", now)
                is LinkVerificationResult.RequiresOwnerConsent
        )
        assertEquals(
            LinkVerificationResult.Expired,
            WebsiteLinkLogic.evaluateRedemption("alice", "Alice", "pending", now - 1L, "alice", now)
        )
        assertEquals(
            LinkVerificationResult.AlreadyUsed,
            WebsiteLinkLogic.evaluateRedemption("alice", "Alice", "consumed", now + 60_000L, "alice", now)
        )
        assertEquals(
            LinkVerificationResult.Revoked,
            WebsiteLinkLogic.evaluateRedemption("alice", "Alice", "revoked", now + 60_000L, "alice", now)
        )

        assertEquals(
            "أفضل المونتاج السينمائي",
            WebsiteLinkLogic.extractRememberFact("تذكر أن أفضل المونتاج السينمائي.")
        )

        val queueFile = File(context.cacheDir, "test_pending_memory.json")
        queueFile.delete()
        val store = PendingAiMemoryStore(queueFile)
        store.enqueue(PendingAiMemoryEntry("m1", "اللون", "أسود وأخضر نيون", "preference", "app", now))
        assertEquals(1, store.list().size)
        val ctx = WebsiteLinkLogic.formatMemoryContext(
            listOf(AiMemoryItem(id = "m1", memoryKey = "اللون", summary = "أسود وأخضر نيون"))
        )
        assertTrue(ctx.contains("أسود وأخضر نيون"))
        store.remove("m1")
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun test11_composeSmokeTestsForWebsiteLinkTemplatesAndFontsSheets() {
        val code = GeneratedLinkCode("SHAM-23456-789AB-CDEFG", "a".repeat(64), System.currentTimeMillis() + 300_000L)
        composeRule.setContent {
            WebsiteLinkScreenContent(
                state = WebsiteLinkUiState(
                    isSignedIn = true,
                    isOnline = true,
                    accountDisplayName = "أحمد",
                    activeCode = code,
                    remainingSeconds = 299L,
                    pendingCodes = listOf(
                        WebLinkCodeRecord(
                            ownerUid = "alice",
                            codeHash = "b".repeat(64),
                            status = "awaiting_consent",
                            claimedByUid = "bob",
                            claimedDisplayName = "مستخدم ويب"
                        )
                    ),
                    linkedSessions = listOf(
                        LinkedWebSession(
                            sessionId = "s1",
                            linkedDisplayName = "أحمد ويب",
                            deviceLabel = "متصفح Windows",
                            status = "active"
                        )
                    )
                ),
                onBack = {}
            )
        }
        composeRule.onNodeWithText("ربط موقع Sham AI").assertIsDisplayed()
        composeRule.onNodeWithTag("web_link_code_text").assertIsDisplayed()
        composeRule.onNodeWithTag("web_link_countdown_text").assertIsDisplayed()
        composeRule.onNodeWithTag("web_link_consent_card").assertIsDisplayed()
        composeRule.onNodeWithTag("web_link_unlink_all_btn").assertIsDisplayed()
    }

    @Test
    fun test12_composeSmokeTestForTextTemplatesSheet() {
        composeRule.setContent {
            StudioTextTemplatesSheet(
                isEnglish = false,
                onSelectTemplate = {},
                onDismiss = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ابحث في القوالب", substring = true).assertExists()
    }

    @Test
    fun test13_composeSmokeTestForFontsPickerSheet() {
        composeRule.setContent {
            StudioFontsPickerSheet(
                selectedFontKey = "CAIRO",
                isEnglish = false,
                onSelectFont = {},
                onDismiss = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("حزمة ZIP", substring = true).assertExists()
    }
}
