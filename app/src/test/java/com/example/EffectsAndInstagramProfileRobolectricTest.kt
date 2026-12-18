package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.PlatformSettingsDto
import com.example.data.remote.RegularFeatureKey
import com.example.data.remote.SocialFeatureKey
import com.example.data.remote.SocialTextParser
import com.example.di.ShamContainer
import com.example.ui.components.EffectsLibrarySheet
import com.example.ui.components.social.ReelCreatorDialog
import com.example.ui.components.social.StoryCreatorDialog
import com.example.ui.screens.OtherUserProfileScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.ShamAITheme
import com.example.video.AppliedEffectLayer
import com.example.video.AudioDspAndMixer
import com.example.video.EffectCategory
import com.example.video.EffectTweakParams
import com.example.video.EffectsCatalogEngine
import com.example.video.EffectsLibraryRepository
import com.example.video.SfxWaveStyle
import com.example.video.VideoClipSourceType
import com.example.video.VideoEffectTransformEngine
import com.example.video.VideoPixelProcessor
import com.example.video.VideoProject
import com.example.video.VideoTimelineRenderer
import com.example.video.VideoTrackClip
import com.example.video.VideoTransitionType
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.SocialFeedViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EffectsAndInstagramProfileRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setApiKey("unit-test-placeholder-key")
                    .setProjectId("demo-no-project")
                    .build()
            )
        }
    }

    private fun buildPatternBitmap(w: Int = 64, h: Int = 64): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        p.color = 0xFFE11D48.toInt()
        c.drawRect(0f, 0f, w / 2f, h.toFloat(), p)
        p.color = 0xFF2563EB.toInt()
        c.drawRect(w / 2f, 0f, w.toFloat(), h.toFloat(), p)
        p.color = 0xFF22C55E.toInt()
        p.strokeWidth = 6f
        c.drawLine(4f, 4f, w - 4f, h - 4f, p)
        p.color = 0xFFFACC15.toInt()
        c.drawCircle(w * 0.25f, h * 0.3f, 9f, p)
        return bmp
    }

    private fun bitmapsDiffCount(a: Bitmap, b: Bitmap): Int {
        assertEquals(a.width, b.width)
        assertEquals(a.height, b.height)
        val pa = IntArray(a.width * a.height)
        val pb = IntArray(b.width * b.height)
        a.getPixels(pa, 0, a.width, 0, 0, a.width, a.height)
        b.getPixels(pb, 0, b.width, 0, 0, b.width, b.height)
        var diffs = 0
        for (i in pa.indices) {
            if (pa[i] != pb[i]) diffs++
        }
        return diffs
    }

    private fun writePatternPng(name: String, leftColor: Int, rightColor: Int): Uri {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        p.color = leftColor
        c.drawRect(0f, 0f, 32f, 64f, p)
        p.color = rightColor
        c.drawRect(32f, 0f, 64f, 64f, p)
        p.color = 0xFFFFFFFF.toInt()
        c.drawCircle(16f, 20f, 8f, p)
        val f = File(context.cacheDir, name)
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(f)
    }

    @Test
    fun pixelProcessor_allRealOpsMutateBitmapPixels() {
        val src = buildPatternBitmap()
        val mirror = VideoPixelProcessor.applyMirror(src, mode = 0)
        assertEquals(src.getPixel(8, 32), mirror.getPixel(55, 32))
        assertNotEquals(src.getPixel(55, 32), mirror.getPixel(55, 32))

        val rgb = VideoPixelProcessor.applyRgbSplit(src, shiftX = 5, shiftY = 0, intensity = 1f)
        assertTrue(bitmapsDiffCount(src, rgb) > 50)

        val mosaic = VideoPixelProcessor.applyPixelMosaic(src, blockSize = 8)
        assertTrue(bitmapsDiffCount(src, mosaic) > 50)

        val neon = VideoPixelProcessor.applyNeonEdges(src, tintColor = 0xFF00FFAA.toInt())
        assertTrue(bitmapsDiffCount(src, neon) > 50)

        val cartoon = VideoPixelProcessor.applyCartoonQuantize(src, levels = 4, intensity = 1f)
        assertTrue(bitmapsDiffCount(src, cartoon) > 20)

        val water = VideoPixelProcessor.applyWaterReflection(src, intensity = 1f, timeSec = 0.5f, ripple = true)
        assertTrue(bitmapsDiffCount(src, water) > 50)

        val thermal = VideoPixelProcessor.applyDuotoneOrThermal(src, 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 1f, thermal = true)
        assertTrue(bitmapsDiffCount(src, thermal) > 100)

        val motion = VideoPixelProcessor.applyMotionBlur(src, dx = 6f, dy = 0f, taps = 5)
        assertTrue(bitmapsDiffCount(src, motion) > 30)

        val grade = VideoPixelProcessor.applyColorGradeFilter(src, "dir_brighten", intensity = 0.9f, tintColor = 0xFFFFFBEB.toInt(), progress = 0.8f)
        assertTrue(bitmapsDiffCount(src, grade) > 100)
    }

    @Test
    fun timelineRenderer_executesEffectsReverseAndNewTransitions() {
        val renderer = VideoTimelineRenderer(context)
        val uriA = writePatternPng("fx_test_a.png", 0xFFDC2626.toInt(), 0xFF16A34A.toInt())
        val uriB = writePatternPng("fx_test_b.png", 0xFF2563EB.toInt(), 0xFFEAB308.toInt())

        val clipA = VideoTrackClip(
            title = "A",
            sourceType = VideoClipSourceType.IMAGE,
            sourceUri = uriA.toString(),
            trimStartMs = 0L,
            trimEndMs = 2000L
        )
        val baseFrame = renderer.renderFrame(VideoProject(clips = listOf(clipA)), 1000L, 64, 64)

        val mirrorLayer = AppliedEffectLayer(
            presetId = "mirror",
            titleAr = "مرآة",
            category = EffectCategory.VISUAL_FX,
            rendererKey = "fx_mirror_h",
            startMs = 0L,
            endMs = 2000L
        )
        val rgbLayer = AppliedEffectLayer(
            presetId = "rgb",
            titleAr = "RGB",
            category = EffectCategory.GLITCH_DIGITAL,
            rendererKey = "glitch_rgb",
            startMs = 0L,
            endMs = 2000L
        )
        val mosaicLayer = AppliedEffectLayer(
            presetId = "mosaic",
            titleAr = "فسيفساء",
            category = EffectCategory.VISUAL_FX,
            rendererKey = "fx_pixel_mosaic",
            startMs = 0L,
            endMs = 2000L
        )
        val tiltLayer = AppliedEffectLayer(
            presetId = "tilt",
            titleAr = "3D",
            category = EffectCategory.THREE_D,
            rendererKey = "3d_tilt_card",
            startMs = 0L,
            endMs = 2000L
        )
        val fwdSlide = AppliedEffectLayer(
            presetId = "s_fwd",
            titleAr = "يمين",
            category = EffectCategory.MOTION_SHAKE,
            rendererKey = "dir_forward",
            startMs = 0L,
            endMs = 2000L,
            tweaks = EffectTweakParams(intensity = 0.9f, reversed = false)
        )
        val revSlide = fwdSlide.copy(id = "s_rev", tweaks = EffectTweakParams(intensity = 0.9f, reversed = true))

        assertTrue(bitmapsDiffCount(baseFrame, renderer.renderFrame(VideoProject(clips = listOf(clipA), appliedEffects = listOf(mirrorLayer)), 1000L, 64, 64)) > 20)
        assertTrue(bitmapsDiffCount(baseFrame, renderer.renderFrame(VideoProject(clips = listOf(clipA), appliedEffects = listOf(rgbLayer)), 1000L, 64, 64)) > 10)
        assertTrue(bitmapsDiffCount(baseFrame, renderer.renderFrame(VideoProject(clips = listOf(clipA), appliedEffects = listOf(mosaicLayer)), 1000L, 64, 64)) > 10)
        assertTrue(bitmapsDiffCount(baseFrame, renderer.renderFrame(VideoProject(clips = listOf(clipA), appliedEffects = listOf(tiltLayer)), 450L, 64, 64)) > 10)

        val frameFwd = renderer.renderFrame(VideoProject(clips = listOf(clipA), appliedEffects = listOf(fwdSlide)), 300L, 64, 64)
        val frameRev = renderer.renderFrame(VideoProject(clips = listOf(clipA), appliedEffects = listOf(revSlide)), 300L, 64, 64)
        assertTrue(bitmapsDiffCount(frameFwd, frameRev) > 5)

        val clipRight = VideoTrackClip(
            title = "B",
            sourceType = VideoClipSourceType.IMAGE,
            sourceUri = uriB.toString(),
            trimStartMs = 0L,
            trimEndMs = 2000L,
            transitionIn = VideoTransitionType.SLIDE_RIGHT,
            transitionDurationMs = 600L
        )
        val clipLeft = clipRight.copy(transitionIn = VideoTransitionType.SLIDE_LEFT)
        val trRight = renderer.renderFrame(VideoProject(clips = listOf(clipA, clipRight)), 2200L, 64, 64)
        val trLeft = renderer.renderFrame(VideoProject(clips = listOf(clipA, clipLeft)), 2200L, 64, 64)
        assertTrue(bitmapsDiffCount(trRight, trLeft) > 50)

        // All new transition types render without throwing
        assertEquals(33, VideoTransitionType.entries.size)
        for (tr in listOf(
            VideoTransitionType.WHIP_PAN_LEFT,
            VideoTransitionType.SPLIT_HORIZONTAL,
            VideoTransitionType.FLIP_3D_VERTICAL,
            VideoTransitionType.MASK_CIRCLE_OUT,
            VideoTransitionType.GLITCH_FLASH
        )) {
            val rendered = renderer.renderFrame(
                VideoProject(clips = listOf(clipA, clipRight.copy(transitionIn = tr))),
                2250L,
                64,
                64
            )
            assertEquals(64, rendered.width)
        }
    }

    @Test
    fun audioDspAndSfxSynthesis_supportNewFiltersReverseAndWaveStyles() {
        val sr = 22050
        val pcm = ShortArray(sr / 4) { i ->
            val env = (i.toDouble() / (sr / 4))
            (sin(2.0 * PI * 440.0 * i / sr) * env * 20000.0).toInt().toShort()
        }
        val base = AudioDspAndMixer.processPcm(pcm, sr, audioFilter = "none", reversed = false)
        for (filter in listOf("reverb", "robot", "megaphone", "warm_bass", "clarity_pro")) {
            val out = AudioDspAndMixer.processPcm(pcm, sr, audioFilter = filter)
            assertEquals(pcm.size, out.size)
            val diff = base.indices.sumOf { abs(base[it] - out[it]).toLong() }
            assertTrue("Filter $filter should alter PCM", diff > 10_000L)
        }
        val rev = AudioDspAndMixer.processPcm(pcm, sr, reversed = true)
        val headEnergy = rev.take(500).sumOf { abs(it.toInt()) }
        val tailEnergy = rev.takeLast(500).sumOf { abs(it.toInt()) }
        assertTrue("Reversed ramp should have stronger start than end", headEnergy > tailEnergy)

        val repo = EffectsLibraryRepository(context)
        val whoosh = repo.synthesizeSfxPcm(SfxWaveStyle.WHOOSH, 600L, sr)
        val revWhoosh = repo.synthesizeSfxPcm(SfxWaveStyle.REVERSE_WHOOSH, 600L, sr)
        val subDrop = repo.synthesizeSfxPcm(SfxWaveStyle.SUB_DROP, 600L, sr)
        val braam = repo.synthesizeSfxPcm(SfxWaveStyle.CINEMATIC_BRAAM, 800L, sr)
        assertFalse(whoosh.contentEquals(revWhoosh))
        assertTrue(subDrop.any { abs(it.toInt()) > 500 })
        assertTrue(braam.any { abs(it.toInt()) > 500 })
    }

    @Test
    fun effectsCatalog_preserves20CategoriesUniquenessAndOppositePairs() {
        assertEquals(20, EffectCategory.entries.size)
        val all = EffectsCatalogEngine.allPresets()
        assertEquals(all.size, all.map { it.id }.distinct().size)
        listOf("fx_dir_right", "fx_dir_left", "fx_dir_up", "fx_dir_down", "fx_dir_in", "fx_dir_out").forEach { id ->
            val p = EffectsCatalogEngine.findById(id)
            assertNotNull("Missing $id", p)
            assertTrue(p!!.oppositePresetId.isNotBlank())
        }
        all.filter { it.oppositePresetId.isNotBlank() }.forEach { preset ->
            val opp = EffectsCatalogEngine.findById(preset.oppositePresetId)
            assertNotNull("Broken oppositePresetId on ${preset.id}", opp)
            assertEquals("Asymmetric opposite pair ${preset.id} <-> ${opp!!.id}", preset.id, opp.oppositePresetId)
        }
    }

    @Test
    fun socialTextParser_extractsArabicAndEnglishHashtagsAndMentions() {
        val text = "تجربة #شام_AI و #Montage2026 مع @ahmad.dev و @سارة_99 و #شام_ai"
        val tags = SocialTextParser.extractHashtags(text)
        val mentions = SocialTextParser.extractMentions(text)
        assertEquals(listOf("شام_ai", "montage2026"), tags)
        assertEquals(listOf("ahmad.dev", "سارة_99"), mentions)
    }

    @Test
    fun platformSettings_defaultsAllSocialAndRegularFlagsTrueAndHonorsOverrides() {
        val defaults = PlatformSettingsDto()
        SocialFeatureKey.entries.forEach { assertTrue(defaults.isSocialEnabled(it)) }
        RegularFeatureKey.entries.forEach { assertTrue(defaults.isRegularEnabled(it)) }

        val custom = PlatformSettingsDto(
            socialFlags = mapOf(SocialFeatureKey.REELS.key to false, SocialFeatureKey.STORIES.key to false),
            regularFlags = mapOf(RegularFeatureKey.BIO_EDIT.key to false)
        )
        assertFalse(custom.isSocialEnabled(SocialFeatureKey.REELS))
        assertFalse(custom.isSocialEnabled(SocialFeatureKey.STORIES))
        assertTrue(custom.isSocialEnabled(SocialFeatureKey.POSTS))
        assertFalse(custom.isRegularEnabled(RegularFeatureKey.BIO_EDIT))
        assertTrue(custom.isRegularEnabled(RegularFeatureKey.SAVE_POSTS))
    }

    @Test
    fun composeSmoke_effectsLibrarySheetShowsDirectionAndReverseControls() {
        val presets = listOfNotNull(
            EffectsCatalogEngine.findById("fx_dir_right"),
            EffectsCatalogEngine.findById("fx_dir_left")
        ) + EffectsCatalogEngine.allPresets().take(6)
        composeRule.setContent {
            ShamAITheme {
                EffectsLibrarySheet(
                    presets = presets.distinctBy { it.id },
                    favoriteIds = emptySet(),
                    downloadedIds = emptySet(),
                    isAiBusy = false,
                    onToggleFavorite = {},
                    onDownloadOffline = {},
                    onImportCustomUri = {},
                    onGenerateAiEffect = {},
                    onApplyEffect = { _, _ -> },
                    initialCategory = EffectCategory.TRANSITION,
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("effect_quick_apply_fx_dir_right").performClick()
        composeRule.onNodeWithTag("effect_quick_apply_fx_dir_right").performClick()
        composeRule.onNodeWithTag("effect_reverse_toggle", useUnmergedTree = true).assertExists()
    }

    @Test
    fun composeSmoke_storyCreatorDialogDisplaysInputsAndPublishButton() {
        composeRule.setContent {
            ShamAITheme {
                StoryCreatorDialog(onPublish = { _, _, _, _, _ -> }, onDismiss = {})
            }
        }
        composeRule.onNodeWithTag("story_creator_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("story_caption_input").assertExists()
        composeRule.onNodeWithTag("story_publish_btn").assertIsDisplayed()
    }

    @Test
    fun composeSmoke_reelCreatorDialogDisplaysInputsAndPublishButton() {
        composeRule.setContent {
            ShamAITheme {
                ReelCreatorDialog(onPublish = { _, _, _, _, _, _ -> }, onDismiss = {})
            }
        }
        composeRule.onNodeWithTag("reel_creator_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("reel_caption_input").assertExists()
        composeRule.onNodeWithTag("reel_publish_btn").assertIsDisplayed()
    }

    @Test
    fun composeSmoke_profileScreenPreservesAllRequiredTestTags() {
        val container = ShamContainer(context)
        val mainVm = MainAppViewModel(container, currentUserId = null)
        composeRule.setContent {
            ShamAITheme {
                ProfileScreen(
                    mainViewModel = mainVm,
                    onOpenAgentsHub = {},
                    onOpenFonts = {},
                    onOpenLibrary = {},
                    onAuthChanged = {}
                )
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeRule.onNodeWithTag("profile_screen").assertIsDisplayed()
        listOf(
            "profile_open_account_info",
            "profile_open_agents",
            "profile_open_fonts",
            "profile_open_sham_chat",
            "profile_open_social_feed",
            "profile_open_smart_storage",
            "profile_open_support"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun composeSmoke_otherUserProfileScreenRendersFallbackGracefully() {
        val container = ShamContainer(context)
        val socialVm = SocialFeedViewModel(container, currentUserId = null)
        composeRule.setContent {
            ShamAITheme {
                OtherUserProfileScreen(
                    targetUid = "peer_test_123",
                    viewModel = socialVm,
                    onBack = {},
                    onMessageUser = { _, _ -> }
                )
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeRule.onNodeWithTag("other_user_profile_screen").assertIsDisplayed()
    }
}
