package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.EffectsLibrarySheet
import com.example.ui.theme.ShamAITheme
import com.example.video.AppliedEffectLayer
import com.example.video.ClipFitMode
import com.example.video.ClipTransformSettings
import com.example.video.EffectCategory
import com.example.video.EffectPreset
import com.example.video.EffectsCatalogEngine
import com.example.video.EffectsLibraryRepository
import com.example.video.PreviewModelAssets
import com.example.video.PreviewModelPose
import com.example.video.SfxWaveStyle
import com.example.video.VideoAspectRatio
import com.example.video.VideoClipSourceType
import com.example.video.VideoProject
import com.example.video.VideoStudioRepository
import com.example.video.VideoTimelineRenderer
import com.example.video.VideoTrackClip
import com.example.video.VideoTransitionType
import com.example.video.VoiceFilterPreset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EffectsLibraryDeduplicationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun normalize(s: String): String = s.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun bitmapDigest(bmp: Bitmap): Long {
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        var h = 1125899906842597L
        for (p in pixels) {
            h = h * 31L + p.toLong()
        }
        return h
    }

    private fun createRichSceneFile(name: String, variant: Int = 0): File {
        val size = 48
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = size.toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (variant) {
            0 -> {
                p.shader = LinearGradient(
                    0f, 0f, s, s,
                    intArrayOf(Color.rgb(20, 48, 108), Color.rgb(212, 94, 68), Color.rgb(246, 192, 92), Color.rgb(18, 66, 58)),
                    null, Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, s, s, p)
                p.shader = RadialGradient(
                    s * 0.78f, s * 0.22f, s * 0.22f,
                    intArrayOf(Color.rgb(255, 250, 220), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
                c.drawCircle(s * 0.78f, s * 0.22f, s * 0.22f, p)
                p.shader = null
                // Skin-tone portrait region for face/beauty filters
                p.color = Color.rgb(232, 186, 152)
                c.drawCircle(s * 0.42f, s * 0.48f, s * 0.19f, p)
                // High-contrast dark stripes for sharpen/edge/warp/blur
                p.color = Color.rgb(16, 20, 28)
                for (i in 0 until 6) {
                    c.drawRect(2f + i * 8f, s * 0.74f, 5f + i * 8f, s - 2f, p)
                }
                p.color = Color.rgb(34, 211, 238)
                c.drawRect(4f, 4f, 14f, 14f, p)
            }
            1 -> {
                p.color = Color.rgb(210, 62, 34)
                c.drawRect(0f, 0f, s, s, p)
                p.color = Color.WHITE
                c.drawRect(s * 0.18f, 0f, s * 0.34f, s, p)
                p.color = Color.rgb(250, 204, 21)
                c.drawCircle(s * 0.72f, s * 0.3f, 8f, p)
            }
            else -> {
                p.color = Color.rgb(14, 116, 144)
                c.drawRect(0f, 0f, s, s, p)
                p.color = Color.rgb(16, 230, 128)
                c.drawRect(0f, s * 0.58f, s, s * 0.76f, p)
                p.color = Color.rgb(244, 63, 94)
                c.drawRect(s * 0.55f, s * 0.12f, s * 0.88f, s * 0.40f, p)
            }
        }
        val file = File(context.cacheDir, name)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    @Test
    fun catalog_hasZeroDuplicatesAndHonestLicensing() {
        val all = EffectsCatalogEngine.allPresets()
        assertTrue("Expected curated catalog in 250..499, got ${all.size}", all.size in 250..499)
        assertTrue("Catalog must be strictly smaller than bloated legacy count", all.size < EffectsCatalogEngine.PREVIOUS_BLOATED_COUNT)
        assertEquals(20, EffectCategory.entries.size)
        EffectCategory.entries.forEach { cat ->
            val count = all.count { it.category == cat }
            assertTrue("Category ${cat.key} must have at least 1 preset, got $count", count >= 1)
        }

        // Strict uniqueness across ID, Arabic title, English title, rendererKey, and structural signature
        assertEquals("Duplicate IDs detected", all.size, all.map { it.id }.toSet().size)
        assertEquals("Duplicate Arabic titles detected", all.size, all.map { normalize(it.titleAr) }.toSet().size)
        assertEquals("Duplicate English titles detected", all.size, all.map { normalize(it.englishTitle) }.toSet().size)
        assertEquals("Duplicate rendererKeys detected", all.size, all.map { it.rendererKey }.toSet().size)
        assertEquals("Duplicate signatures detected", all.size, all.map { EffectsCatalogEngine.signatureOf(it) }.toSet().size)

        // Symmetric oppositePresetId
        val byId = all.associateBy { it.id }
        all.filter { it.oppositePresetId.isNotBlank() }.forEach { preset ->
            val opp = byId[preset.oppositePresetId]
            assertNotNull("Missing opposite for ${preset.id}: ${preset.oppositePresetId}", opp)
            assertEquals("Asymmetric opposite link on ${preset.id}", preset.id, opp!!.oppositePresetId)
        }

        // Exact 1:1 coverage for Transitions, SFX, Voice FX
        val nonNoneTransitions = VideoTransitionType.entries.filter { it != VideoTransitionType.NONE }
        val trPresets = all.filter { it.category == EffectCategory.TRANSITION }
        assertEquals("Expected exact 32 transitions", 32, nonNoneTransitions.size)
        assertEquals("Transition presets must match non-NONE VideoTransitionType 1:1", nonNoneTransitions.size, trPresets.size)
        assertEquals(
            nonNoneTransitions.map { it.key }.toSet(),
            trPresets.map { it.rendererKey }.toSet()
        )

        val nonCustomSfx = SfxWaveStyle.entries.filter { it != SfxWaveStyle.CUSTOM_FILE }
        val sfxPresets = all.filter { it.category == EffectCategory.AUDIO_SFX }
        assertEquals("Expected exact 36 non-CUSTOM SFX styles", 36, nonCustomSfx.size)
        assertEquals("SFX presets must match non-CUSTOM SfxWaveStyle 1:1", nonCustomSfx.size, sfxPresets.size)
        assertEquals(nonCustomSfx.toSet(), sfxPresets.mapNotNull { it.sfxWaveStyle }.toSet())

        val nonNoneVoice = VoiceFilterPreset.entries.filter { it != VoiceFilterPreset.NONE }
        val voicePresets = all.filter { it.category == EffectCategory.AUDIO_VOICE_FX }
        assertEquals("Expected exact 11 voice presets", 11, nonNoneVoice.size)
        assertEquals("Voice presets must match non-NONE VoiceFilterPreset 1:1", nonNoneVoice.size, voicePresets.size)

        // Every non-audio preset has a paired SFX style and no primary sfxWaveStyle
        all.forEach { preset ->
            val isAudio = preset.category == EffectCategory.AUDIO_SFX || preset.category == EffectCategory.AUDIO_VOICE_FX
            if (isAudio) {
                assertNotNull("Audio preset ${preset.id} must have sfxWaveStyle", preset.sfxWaveStyle)
            } else {
                assertNull("Visual preset ${preset.id} must not set primary sfxWaveStyle", preset.sfxWaveStyle)
                assertNotNull("Visual preset ${preset.id} must define pairedSfxStyle", preset.pairedSfxStyle)
            }
            // Honest licensing: never claim CapCut or ByteDance ownership
            val license = preset.licenseLabel.lowercase()
            assertFalse("Preset ${preset.id} must not claim CapCut ownership: $license", license.contains("capcut"))
            assertFalse("Preset ${preset.id} must not claim ByteDance ownership: $license", license.contains("bytedance"))
            assertTrue("Preset ${preset.id} must have non-blank English title", preset.englishTitle.isNotBlank())
        }
    }

    @Test
    fun everyVisualPreset_rendersDistinctFromBase() {
        val sceneFile = createRichSceneFile("dedup_base_scene.png", variant = 0)
        val clip = VideoTrackClip(
            id = "clip_base",
            sourceUri = sceneFile.absolutePath,
            title = "Base",
            sourceType = VideoClipSourceType.IMAGE,
            trimStartMs = 0L,
            trimEndMs = 4000L,
            sourceDurationMs = 4000L,
            transitionIn = VideoTransitionType.NONE,
            transitionDurationMs = 0L
        )
        val renderer = VideoTimelineRenderer(context)
        val samples = listOf(40L, 180L, 330L, 480L, 800L)
        val baseProject = VideoProject(clips = listOf(clip))
        val baseDigests = samples.associateWith { ms ->
            val bmp = renderer.renderFrame(baseProject, ms, 48, 48)
            val d = bitmapDigest(bmp)
            bmp.recycle()
            d
        }

        val visualPresets = EffectsCatalogEngine.allPresets().filter {
            it.category != EffectCategory.AUDIO_SFX &&
                it.category != EffectCategory.AUDIO_VOICE_FX &&
                it.category != EffectCategory.TRANSITION
        }
        val unchanged = mutableListOf<String>()
        for (preset in visualPresets) {
            val layer = AppliedEffectLayer(
                presetId = preset.id,
                titleAr = preset.titleAr,
                category = preset.category,
                rendererKey = preset.rendererKey,
                startMs = 0L,
                endMs = 4000L,
                tweaks = preset.defaultTweaks
            )
            val proj = baseProject.copy(appliedEffects = listOf(layer))
            val changed = samples.any { ms ->
                val bmp = renderer.renderFrame(proj, ms, 48, 48)
                val d = bitmapDigest(bmp)
                bmp.recycle()
                d != baseDigests[ms]
            }
            if (!changed) {
                unchanged.add("${preset.id}(${preset.rendererKey})")
            }
        }
        assertTrue(
            "Found ${unchanged.size} visual presets that produced no visible diff from base: ${unchanged.joinToString()}",
            unchanged.isEmpty()
        )
    }

    @Test
    fun keyCategories_presetsProducePairwiseDistinctFrames() {
        val sceneFile = createRichSceneFile("dedup_distinct_scene.png", variant = 0)
        val clip = VideoTrackClip(
            id = "clip_d",
            sourceUri = sceneFile.absolutePath,
            title = "Distinct",
            sourceType = VideoClipSourceType.IMAGE,
            trimStartMs = 0L,
            trimEndMs = 4000L,
            sourceDurationMs = 4000L,
            transitionIn = VideoTransitionType.NONE,
            transitionDurationMs = 0L
        )
        val renderer = VideoTimelineRenderer(context)
        val baseProject = VideoProject(clips = listOf(clip))
        val targetCategories = listOf(
            EffectCategory.FILTER_LUT,
            EffectCategory.VISUAL_FX,
            EffectCategory.CAMERA_ZOOM,
            EffectCategory.FRAME_OVERLAY,
            EffectCategory.PHOTO_FX,
            EffectCategory.ANIME_GAMING,
            EffectCategory.LIGHT_LEAK
        )
        val collisions = mutableListOf<String>()
        for (cat in targetCategories) {
            val presets = EffectsCatalogEngine.allPresets().filter { it.category == cat }
            val bySig = mutableMapOf<String, MutableList<String>>()
            for (preset in presets) {
                val layer = AppliedEffectLayer(
                    presetId = preset.id,
                    titleAr = preset.titleAr,
                    category = preset.category,
                    rendererKey = preset.rendererKey,
                    startMs = 0L,
                    endMs = 4000L,
                    tweaks = preset.defaultTweaks
                )
                val proj = baseProject.copy(appliedEffects = listOf(layer))
                val b1 = renderer.renderFrame(proj, 180L, 48, 48)
                val b2 = renderer.renderFrame(proj, 480L, 48, 48)
                val sig = "${bitmapDigest(b1)}_${bitmapDigest(b2)}"
                b1.recycle()
                b2.recycle()
                bySig.getOrPut(sig) { mutableListOf() }.add("${preset.id}(${preset.rendererKey})")
            }
            bySig.values.filter { it.size > 1 }.forEach { group ->
                collisions.add("${cat.key}: ${group.joinToString(" == ")}")
            }
        }
        assertTrue(
            "Found visually identical presets inside key categories: ${collisions.joinToString(" | ")}",
            collisions.isEmpty()
        )
    }

    @Test
    fun all32Transitions_renderAndOppositePairsDiffer() {
        val fileA = createRichSceneFile("dedup_tr_a.png", variant = 1)
        val fileB = createRichSceneFile("dedup_tr_b.png", variant = 2)
        val renderer = VideoTimelineRenderer(context)

        fun renderPairSig(tr: VideoTransitionType): String {
            val clipA = VideoTrackClip(
                id = "a",
                sourceUri = fileA.absolutePath,
                title = "A",
                sourceType = VideoClipSourceType.IMAGE,
                trimStartMs = 0L,
                trimEndMs = 1000L,
                sourceDurationMs = 1000L,
                transitionIn = VideoTransitionType.NONE,
                transitionDurationMs = 0L
            )
            val clipB = VideoTrackClip(
                id = "b",
                sourceUri = fileB.absolutePath,
                title = "B",
                sourceType = VideoClipSourceType.IMAGE,
                trimStartMs = 0L,
                trimEndMs = 1000L,
                sourceDurationMs = 1000L,
                transitionIn = tr,
                transitionDurationMs = 600L
            )
            val proj = VideoProject(clips = listOf(clipA, clipB))
            // Sample at progress=0.25 (1150ms) and progress=0.50 (1300ms) so SPIN_360 vs SPIN_CCW diverge too
            val b1 = renderer.renderFrame(proj, 1150L, 48, 48)
            val b2 = renderer.renderFrame(proj, 1300L, 48, 48)
            val sig = "${bitmapDigest(b1)}_${bitmapDigest(b2)}"
            b1.recycle()
            b2.recycle()
            return sig
        }

        val sigs = VideoTransitionType.entries
            .filter { it != VideoTransitionType.NONE }
            .associateWith { renderPairSig(it) }
        assertEquals(32, sigs.size)

        val oppositePairs = listOf(
            VideoTransitionType.SLIDE_LEFT to VideoTransitionType.SLIDE_RIGHT,
            VideoTransitionType.SLIDE_UP to VideoTransitionType.SLIDE_DOWN,
            VideoTransitionType.ZOOM_IN to VideoTransitionType.ZOOM_OUT,
            VideoTransitionType.WIPE_LEFT to VideoTransitionType.WIPE_RIGHT,
            VideoTransitionType.WIPE_UP to VideoTransitionType.WIPE_DOWN,
            VideoTransitionType.SPIN_360 to VideoTransitionType.SPIN_CCW,
            VideoTransitionType.FLIP_3D to VideoTransitionType.FLIP_3D_VERTICAL,
            VideoTransitionType.MASK_CIRCLE to VideoTransitionType.MASK_CIRCLE_OUT,
            VideoTransitionType.WHIP_PAN_LEFT to VideoTransitionType.WHIP_PAN_RIGHT,
            VideoTransitionType.SPEED_RAMP_FAST to VideoTransitionType.SPEED_RAMP_SLOW
        )
        oppositePairs.forEach { (a, b) ->
            assertNotEquals("Opposite transitions $a and $b rendered identically", sigs[a], sigs[b])
        }
    }

    @Test
    fun all36SfxStyles_synthesizeNonSilentDistinctPcm() {
        val repo = EffectsLibraryRepository(context)
        val styles = SfxWaveStyle.entries.filter { it != SfxWaveStyle.CUSTOM_FILE }
        assertEquals(36, styles.size)
        val hashes = mutableMapOf<Int, MutableList<SfxWaveStyle>>()
        for (style in styles) {
            val pcm = repo.synthesizeSfxPcm(style, durationMs = 600L)
            assertTrue("SFX $style returned empty PCM", pcm.isNotEmpty())
            val maxAbs = pcm.maxOf { abs(it.toInt()) }
            assertTrue("SFX $style is nearly silent (maxAbs=$maxAbs)", maxAbs > 100)
            hashes.getOrPut(pcm.contentHashCode()) { mutableListOf() }.add(style)
        }
        val dupes = hashes.values.filter { it.size > 1 }
        assertTrue("Duplicate SFX waveforms found: $dupes", dupes.isEmpty())
    }

    @Test
    fun compose_instantTapAppliesAndSecondTapShowsDirectionChips() {
        val presets = listOfNotNull(
            EffectsCatalogEngine.findById("fx_dir_right"),
            EffectsCatalogEngine.findById("fx_dir_left"),
            EffectsCatalogEngine.findById("fx_dir_up"),
            EffectsCatalogEngine.findById("fx_dir_down")
        )
        val applied = mutableListOf<EffectPreset>()
        composeRule.setContent {
            ShamAITheme {
                EffectsLibrarySheet(
                    presets = presets,
                    favoriteIds = emptySet(),
                    downloadedIds = emptySet(),
                    isAiBusy = false,
                    onToggleFavorite = {},
                    onDownloadOffline = {},
                    onImportCustomUri = {},
                    onGenerateAiEffect = {},
                    onApplyEffect = { p, _ -> applied.add(p) },
                    initialCategory = EffectCategory.TRANSITION,
                    onDismiss = {}
                )
            }
        }
        // 1st tap applies immediately
        composeRule.onNodeWithTag("effect_quick_apply_fx_dir_right").performClick()
        assertEquals(1, applied.size)
        assertEquals("fx_dir_right", applied.last().id)

        // 2nd tap reveals inline adjust bar + reverse toggle + direction chips
        composeRule.onNodeWithTag("effect_quick_apply_fx_dir_right").performClick()
        composeRule.onNodeWithTag("effects_inline_adjust_bar").assertExists()
        composeRule.onNodeWithTag("effect_reverse_toggle", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("effect_dir_chip_180", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals("fx_dir_left", applied.last().id)
    }

    @Test
    fun compose_officialTabShowsHonestCapCutDisclosure() {
        val presets = EffectsCatalogEngine.allPresets().take(8)
        composeRule.setContent {
            ShamAITheme {
                EffectsLibrarySheet(
                    presets = presets,
                    favoriteIds = emptySet(),
                    downloadedIds = emptySet(),
                    isAiBusy = false,
                    onToggleFavorite = {},
                    onDownloadOffline = {},
                    onImportCustomUri = {},
                    onGenerateAiEffect = {},
                    onApplyEffect = { _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("effects_group_official").performClick()
        composeRule.onNodeWithTag("effects_official_disclosure_card").assertIsDisplayed()
        composeRule.onAllNodesWithText("CapCut", substring = true, useUnmergedTree = true).onFirst().assertExists()
        composeRule.onNodeWithText("ByteDance", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun previewModelAssets_loadDistinctPhotosAndStarterProjectUsesThem() {
        val front = PreviewModelAssets.loadFrontSquare(context.resources, 96)
        val back = PreviewModelAssets.loadBackSquare(context.resources, 96)
        try {
            assertEquals(96, front.width)
            assertEquals(96, front.height)
            assertEquals(96, back.width)
            assertEquals(96, back.height)
            assertNotEquals("Front and back preview model photos must be distinct", bitmapDigest(front), bitmapDigest(back))

            fun uniqueColorCount(bmp: Bitmap): Int {
                val px = IntArray(bmp.width * bmp.height)
                bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                return px.toSet().size
            }
            assertTrue("Front preview photo appears flat/fallback", uniqueColorCount(front) > 50)
            assertTrue("Back preview photo appears flat/fallback", uniqueColorCount(back) > 50)
        } finally {
            front.recycle()
            back.recycle()
        }

        val (frontFile, backFile) = PreviewModelAssets.ensureStarterMediaFiles(context)
        assertTrue("Front starter media file missing or empty", frontFile.exists() && frontFile.length() > 1024L)
        assertTrue("Back starter media file missing or empty", backFile.exists() && backFile.length() > 1024L)

        val frontBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(frontFile.absolutePath, frontBounds)
        assertEquals(293, frontBounds.outWidth)
        assertEquals(360, frontBounds.outHeight)

        val backBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(backFile.absolutePath, backBounds)
        assertEquals(1236, backBounds.outWidth)
        assertEquals(1464, backBounds.outHeight)

        val samplePreset = EffectsCatalogEngine.allPresets().first()
        assertTrue(PreviewModelAssets.shouldUseFrontFor(samplePreset, PreviewModelPose.FRONT))
        assertFalse(PreviewModelAssets.shouldUseFrontFor(samplePreset, PreviewModelPose.BACK))

        val starter = runBlocking { VideoStudioRepository(context).createStarterProject() }
        assertEquals(VideoAspectRatio.PORTRAIT_4_5, starter.aspectRatio)
        assertEquals(2, starter.clips.size)
        assertTrue(starter.clips.all { it.sourceType == VideoClipSourceType.IMAGE })
        assertTrue("Starter project should not cover the face with default text", starter.textOverlays.isEmpty())
    }

    @Test
    fun videoTimelineRenderer_preservesPortraitAspectRatio() {
        val (frontFile, _) = PreviewModelAssets.ensureStarterMediaFiles(context)
        val renderer = VideoTimelineRenderer(context)

        fun renderWithFit(fitMode: ClipFitMode): Bitmap {
            val clip = VideoTrackClip(
                id = "clip_portrait",
                sourceUri = frontFile.absolutePath,
                title = "Portrait",
                sourceType = VideoClipSourceType.IMAGE,
                trimStartMs = 0L,
                trimEndMs = 2000L,
                sourceDurationMs = 2000L,
                transitionIn = VideoTransitionType.NONE,
                transitionDurationMs = 0L,
                transform = ClipTransformSettings(fitMode = fitMode)
            )
            val proj = VideoProject(
                aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
                clips = listOf(clip)
            )
            return renderer.renderFrame(proj, 200L, 160, 90)
        }

        val emptyBmp = renderer.renderFrame(
            VideoProject(aspectRatio = VideoAspectRatio.LANDSCAPE_16_9, clips = emptyList()),
            200L, 160, 90
        )
        val fitBmp = renderWithFit(ClipFitMode.FIT)
        val stretchBmp = renderWithFit(ClipFitMode.STRETCH)
        try {
            val bgPx = emptyBmp.getPixel(2, 45)
            val leftPx = fitBmp.getPixel(2, 45)
            val rightPx = fitBmp.getPixel(157, 45)
            val centerPx = fitBmp.getPixel(80, 45)
            val stretchLeftPx = stretchBmp.getPixel(2, 45)
            assertEquals("Left letterbox bar should match empty canvas background in FIT mode", bgPx, leftPx)
            assertEquals("Right letterbox bar should match empty canvas background in FIT mode", bgPx, rightPx)
            assertNotEquals("Center of FIT frame should contain the portrait photo", bgPx, centerPx)
            assertNotEquals("STRETCH edge should contain photo pixels instead of background", bgPx, stretchLeftPx)
            assertNotEquals("FIT and STRETCH must produce distinct outputs for portrait on 16:9", bitmapDigest(fitBmp), bitmapDigest(stretchBmp))
        } finally {
            emptyBmp.recycle()
            fitBmp.recycle()
            stretchBmp.recycle()
        }
    }

    @Test
    fun visualPresets_renderDistinctlyOnRealBundledFrontAndBackPhotos() {
        val (frontFile, backFile) = PreviewModelAssets.ensureStarterMediaFiles(context)
        val renderer = VideoTimelineRenderer(context)
        val samples = listOf(40L, 180L, 330L, 480L, 800L)

        val visualCategories = EffectCategory.entries.filter {
            it != EffectCategory.AUDIO_SFX &&
                it != EffectCategory.AUDIO_VOICE_FX &&
                it != EffectCategory.TRANSITION
        }
        assertEquals(17, visualCategories.size)

        val sampledPresets = visualCategories.flatMap { cat ->
            EffectsCatalogEngine.allPresets().filter { it.category == cat }.take(3)
        }
        val unchanged = mutableListOf<String>()

        for ((label, file) in listOf("front" to frontFile, "back" to backFile)) {
            val clip = VideoTrackClip(
                id = "clip_$label",
                sourceUri = file.absolutePath,
                title = label,
                sourceType = VideoClipSourceType.IMAGE,
                trimStartMs = 0L,
                trimEndMs = 4000L,
                sourceDurationMs = 4000L,
                transitionIn = VideoTransitionType.NONE,
                transitionDurationMs = 0L,
                transform = ClipTransformSettings(fitMode = ClipFitMode.FILL)
            )
            val baseProj = VideoProject(aspectRatio = VideoAspectRatio.PORTRAIT_4_5, clips = listOf(clip))
            val baseDigests = samples.associateWith { ms ->
                val bmp = renderer.renderFrame(baseProj, ms, 48, 60)
                val d = bitmapDigest(bmp)
                bmp.recycle()
                d
            }
            for (preset in sampledPresets) {
                val layer = AppliedEffectLayer(
                    presetId = preset.id,
                    titleAr = preset.titleAr,
                    category = preset.category,
                    rendererKey = preset.rendererKey,
                    startMs = 0L,
                    endMs = 4000L,
                    tweaks = preset.defaultTweaks
                )
                val proj = baseProj.copy(appliedEffects = listOf(layer))
                val changed = samples.any { ms ->
                    val bmp = renderer.renderFrame(proj, ms, 48, 60)
                    val d = bitmapDigest(bmp)
                    bmp.recycle()
                    d != baseDigests[ms]
                }
                if (!changed) {
                    unchanged.add("$label:${preset.id}(${preset.rendererKey})")
                }
            }
        }
        assertTrue(
            "Sampled presets produced no diff on real user photos: ${unchanged.joinToString()}",
            unchanged.isEmpty()
        )
    }

    @Test
    fun compose_modelPoseSwitcherAndPreviewModelRender() {
        val presets = EffectsCatalogEngine.allPresets()
            .filter { it.category == EffectCategory.VISUAL_FX }
            .take(6)
        composeRule.setContent {
            ShamAITheme {
                EffectsLibrarySheet(
                    presets = presets,
                    favoriteIds = emptySet(),
                    downloadedIds = emptySet(),
                    isAiBusy = false,
                    onToggleFavorite = {},
                    onDownloadOffline = {},
                    onImportCustomUri = {},
                    onGenerateAiEffect = {},
                    onApplyEffect = { _, _ -> },
                    initialCategory = EffectCategory.VISUAL_FX,
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effects_model_pose_bar").assertExists()
        composeRule.onNodeWithTag("effects_model_pose_auto").assertExists()
        composeRule.onNodeWithTag("effects_model_pose_front").assertExists().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effects_model_pose_back").assertExists().performClick()
        composeRule.waitForIdle()
    }
}
