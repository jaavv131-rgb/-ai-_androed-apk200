package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.di.ShamContainer
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.theme.ShamAITheme
import com.example.video.AppliedEffectLayer
import com.example.video.AudioDspAndMixer
import com.example.video.AudioTrackClip
import com.example.video.CutoutMode
import com.example.video.EffectCategory
import com.example.video.EffectsLibraryRepository
import com.example.video.SfxWaveStyle
import com.example.video.VideoAspectRatio
import com.example.video.VideoClipSourceType
import com.example.video.VideoMp4Exporter
import com.example.video.VideoProject
import com.example.video.VideoTimelineRenderer
import com.example.video.VideoTrackClip
import com.example.viewmodel.VideoEditorViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MontageStudioCapCutV2RobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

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
        assertTrue("Timed out waiting for condition after ${timeoutMs}ms", predicate())
    }

    private fun createTinyPngBytes(color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun createTinyWavBytes(sampleRate: Int = 22050, durationMs: Int = 120): ByteArray {
        val numSamples = (sampleRate * durationMs) / 1000
        val dataSize = numSamples * 2
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(StandardCharsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(StandardCharsets.US_ASCII))
        buf.put("fmt ".toByteArray(StandardCharsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1) // PCM
        buf.putShort(1) // mono
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2)
        buf.putShort(16)
        buf.put("data".toByteArray(StandardCharsets.US_ASCII))
        buf.putInt(dataSize)
        for (i in 0 until numSamples) {
            buf.putShort(if (i % 20 < 10) 8000 else -8000)
        }
        return buf.array()
    }

    private fun buildSampleOfficialZip(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            val manifest = """
                {
                  "title": "حزمة رسمية تجريبية",
                  "source": "Licensed Studio Bundle",
                  "license": "Commercial License #2026",
                  "items": [
                    {"file": "filters/gold.cube", "title": "ذهب دمشقي رسمي", "category": "filter_lut"}
                  ]
                }
            """.trimIndent()
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("filters/gold.cube"))
            zip.write("TITLE \"Gold\"\nLUT_3D_SIZE 2\n0.1 0.05 0.0\n1.0 0.8 0.2\n".toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("overlays/glow.png"))
            zip.write(createTinyPngBytes(AndroidColor.argb(220, 255, 64, 129)))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("audio/hit.wav"))
            zip.write(createTinyWavBytes())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("fx/pulse.json"))
            zip.write("""{"titleAr":"نبض رسمي","category":"VISUAL_FX","rendererKey":"particles_bokeh","intensity":0.9}""".toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // Malicious & secret entries that MUST be rejected
            zip.putNextEntry(ZipEntry("../../evil.sh"))
            zip.write("echo pwned".toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(".env"))
            zip.write("SECRET=nope".toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("__MACOSX/._glow.png"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
        }
        return baos.toByteArray()
    }

    @Test
    fun officialZipPackImportPersistsSafelyRejectsZipSlipAndDeletesCleanly(): Unit = runBlocking {
        val repo = EffectsLibraryRepository(context)
        val zipBytes = buildSampleOfficialZip()
        val res = repo.importOfficialPackZipStream(
            inputStream = ByteArrayInputStream(zipBytes),
            suggestedFileName = "official_bundle.zip"
        )
        assertTrue("Expected ZIP import success, got ${res.exceptionOrNull()}", res.isSuccess)
        val (pack, importedPresets) = res.getOrThrow()

        assertEquals("حزمة رسمية تجريبية", pack.title)
        assertTrue(pack.sha256Short.isNotBlank())
        assertTrue("Expected at least 4 imported items, got ${importedPresets.size}", importedPresets.size >= 4)
        assertTrue(importedPresets.all { it.isOfficialImported && it.sourcePackId == pack.id })
        assertFalse(File(context.filesDir, "evil.sh").exists())
        assertFalse(importedPresets.any { it.customAssetPath.contains("evil") || it.customAssetPath.contains(".env") })

        // Render baseline vs frame with imported official PNG overlay -> real pixel difference
        val renderer = VideoTimelineRenderer(context)
        val baseProject = VideoProject(
            aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
            clips = listOf(
                VideoTrackClip(
                    title = "خلفية",
                    sourceType = VideoClipSourceType.COLOR_CARD,
                    trimStartMs = 0L,
                    trimEndMs = 3000L,
                    accentColorHex = 0xFF061018
                )
            )
        )
        val baseBmp = renderer.renderFrame(baseProject, 500L, 160, 90)
        val pngPreset = importedPresets.first { it.rendererKey == "custom_image_overlay" }
        val lutPreset = importedPresets.firstOrNull { it.rendererKey.startsWith("lut_") }
        val fxLayers = mutableListOf(
            AppliedEffectLayer(
                presetId = pngPreset.id,
                titleAr = pngPreset.titleAr,
                category = pngPreset.category,
                rendererKey = pngPreset.rendererKey,
                startMs = 0L,
                endMs = 3000L,
                customAssetPath = pngPreset.customAssetPath
            )
        )
        if (lutPreset != null) {
            fxLayers += AppliedEffectLayer(
                presetId = lutPreset.id,
                titleAr = lutPreset.titleAr,
                category = lutPreset.category,
                rendererKey = lutPreset.rendererKey,
                startMs = 0L,
                endMs = 3000L,
                customAssetPath = lutPreset.customAssetPath
            )
        }
        val fxBmp = renderer.renderFrame(baseProject.copy(appliedEffects = fxLayers), 500L, 160, 90)
        var diffPixels = 0
        for (y in 0 until 90) {
            for (x in 0 until 160) {
                if (baseBmp.getPixel(x, y) != fxBmp.getPixel(x, y)) diffPixels++
            }
        }
        assertTrue("Expected real rendered pixel change from imported official PNG/LUT, got $diffPixels", diffPixels > 100)

        // Encode rendered frame to NV12
        val argb = IntArray(160 * 90)
        fxBmp.getPixels(argb, 0, 160, 0, 0, 160, 90)
        val nv12 = ByteArray(160 * 90 * 3 / 2)
        VideoMp4Exporter.encodeArgbToNv12(argb, 160, 90, nv12)
        assertTrue(nv12.any { it.toInt() != 0 })

        // Mix real imported WAV audio
        val audioPreset = importedPresets.firstOrNull { it.category == EffectCategory.AUDIO_SFX && it.customAssetPath.endsWith(".wav") }
        assertNotNull("Expected imported WAV preset", audioPreset)
        val audioProj = baseProject.copy(
            audioClips = listOf(
                AudioTrackClip(
                    title = audioPreset!!.titleAr,
                    sourcePathOrUri = audioPreset.customAssetPath,
                    sfxWaveStyle = SfxWaveStyle.CUSTOM_FILE,
                    startMs = 0L,
                    durationMs = 500L,
                    volume = 1.0f
                )
            )
        )
        val mixed = AudioDspAndMixer.mixProjectAudioPcm(audioProj, repo, 800L)
        assertNotNull(mixed)
        assertTrue(mixed!!.any { it.toInt() != 0 })

        // Persistence across fresh repository instance
        repo.setOnlyOfficialMode(true)
        val freshRepo = EffectsLibraryRepository(context)
        assertTrue(freshRepo.loadOnlyOfficialMode())
        assertTrue(freshRepo.loadOfficialPacks().any { it.id == pack.id })
        assertTrue(freshRepo.getAllPresets().any { it.sourcePackId == pack.id })

        // Delete pack cleans directory and presets
        val (remPacks, remCustom) = freshRepo.deleteOfficialPack(pack.id)
        assertTrue(remPacks.none { it.id == pack.id })
        assertTrue(remCustom.none { it.sourcePackId == pack.id })
        assertFalse(File(pack.directoryPath).exists())
        freshRepo.setOnlyOfficialMode(false)
    }

    @Test
    fun syrianDialectAiCommandsAndSuggestionsWorkWithTimelineContext(): Unit = runBlocking {
        val container = ShamContainer(context)
        val planner = container.aiMontagePlanner
        var project = VideoProject(
            aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
            clips = listOf(
                VideoTrackClip(
                    title = "لقطة أصلية",
                    sourceType = VideoClipSourceType.COLOR_CARD,
                    trimStartMs = 0L,
                    trimEndMs = 4000L,
                    sourceDurationMs = 4000L
                )
            ),
            audioClips = listOf(AudioTrackClip(title = "صوت", sfxWaveStyle = SfxWaveStyle.WHOOSH, durationMs = 1000L))
        )

        project = planner.applyConversationalCommand(project, "خليه ريلز 9:16", playheadMs = 0L).project
        assertEquals(VideoAspectRatio.PORTRAIT_9_16, project.aspectRatio)

        project = planner.applyConversationalCommand(project, "ساوي بطيء", playheadMs = 0L).project
        assertTrue("Expected slow speed < 1f, got ${project.clips.first().speed}", project.clips.first().speed < 1f)

        project = planner.applyConversationalCommand(project, "حطلي شرار ذهبي", playheadMs = 0L).project
        assertTrue(project.appliedEffects.isNotEmpty())

        project = planner.applyConversationalCommand(project, "شيل الخلفية", playheadMs = 0L).project
        assertEquals(CutoutMode.SMART_BORDER, project.clips.first().cutout.mode)

        project = planner.applyConversationalCommand(project, "زبط الصوت", playheadMs = 0L).project
        assertTrue(project.audioClips.first().noiseReduction || project.audioClips.first().voiceEnhance)

        project = planner.applyConversationalCommand(project, "ضبطلي الألوان", playheadMs = 0L).project
        assertTrue(project.clips.first().colorGrading.contrast > 1.0f || project.clips.first().colorGrading.brightness != 0f)

        project = planner.applyConversationalCommand(project, "شغلو بالعكس", playheadMs = 0L).project
        assertTrue(project.clips.first().reversed)

        val beforeSplit = project.clips.size
        project = planner.applyConversationalCommand(project, "قصو من هون", playheadMs = 2000L).project
        assertEquals("Expected split at playhead to increase clip count", beforeSplit + 1, project.clips.size)

        val beforeScene = project.clips.size
        project = planner.applyConversationalCommand(project, "ضيف مشهد جديد", playheadMs = 0L).project
        assertEquals(beforeScene + 1, project.clips.size)

        project = planner.applyConversationalCommand(project, "امسح التأثيرات", playheadMs = 0L).project
        assertTrue(project.appliedEffects.isEmpty())

        val suggestions = planner.suggestEffectsForProject(project, container.effectsLibraryRepository.getAllPresets(), onlyOfficial = false)
        assertTrue("Expected smart suggestions", suggestions.isNotEmpty())
        assertTrue(suggestions.all { it.reasonAr.isNotBlank() && it.reasonEn.isNotBlank() })
    }

    @Test
    fun viewModelReplaceEffectLayerPreservesTimingWindow() {
        val container = ShamContainer(context)
        val vm = VideoEditorViewModel(container, currentUserId = "user_replace_fx")
        awaitCondition { vm.allEffects.value.size >= 2 }

        val firstPreset = vm.allEffects.value.first { it.id == "pt_golden_sparks" }
        val secondPreset = vm.allEffects.value.first { it.id != firstPreset.id && it.category == EffectCategory.LIGHT_LEAK }

        vm.seekTo(1200L)
        vm.applyEffectPreset(firstPreset, firstPreset.defaultTweaks.copy(durationMs = 2000L))
        val original = vm.activeProject.value.appliedEffects.single()

        vm.replaceEffectLayer(original.id, secondPreset)
        val replaced = vm.activeProject.value.appliedEffects.single()
        assertEquals(original.id, replaced.id)
        assertEquals(original.startMs, replaced.startMs)
        assertEquals(original.endMs, replaced.endMs)
        assertEquals(secondPreset.id, replaced.presetId)
        assertNotEquals(original.presetId, replaced.presetId)
    }

    @Test
    fun dockedEffectsLibraryOfficialTabAndTileApplyWorkInComposeUi() {
        val container = ShamContainer(context)
        val vm = VideoEditorViewModel(container, currentUserId = "user_capcut_ui")
        vm.setOnlyOfficialEffectsMode(false)

        composeRule.setContent {
            ShamAITheme {
                VideoEditorScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.waitForIdle()
        awaitCondition { vm.allEffects.value.isNotEmpty() }

        composeRule.onNodeWithTag("video_editor_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("timeline_add_audio_btn").assertIsDisplayed()

        // Open docked CapCut-style Effects Library half-sheet
        composeRule.onNodeWithTag("video_open_effects_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effects_library_sheet").assertIsDisplayed()

        // Switch to Official Packs tab & verify disclosure, ZIP button, and Official-Only switch
        composeRule.onNodeWithTag("effects_group_official").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effects_official_disclosure_card").assertIsDisplayed()
        composeRule.onNodeWithTag("effects_import_official_zip_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("effects_only_official_switch").assertIsDisplayed()

        // Toggle Official-Only on and off
        composeRule.onNodeWithTag("effects_only_official_switch").performClick()
        composeRule.waitForIdle()
        assertTrue(vm.onlyOfficialEffectsMode.value)
        composeRule.onNodeWithTag("effects_only_official_switch").performClick()
        composeRule.waitForIdle()
        assertFalse(vm.onlyOfficialEffectsMode.value)

        // Switch back to Video tab, search, apply & verify inline adjust on second tap
        composeRule.onNodeWithTag("effects_group_video").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effects_search_input").performTextInput("شرار")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effect_quick_apply_pt_golden_sparks").performClick()
        composeRule.waitForIdle()
        assertTrue(vm.activeProject.value.appliedEffects.any { it.presetId == "pt_golden_sparks" })

        // Second tap toggles inline adjust bar
        composeRule.onNodeWithTag("effect_quick_apply_pt_golden_sparks").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effects_inline_adjust_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("video_editor_screen").assertIsDisplayed()
    }
}
