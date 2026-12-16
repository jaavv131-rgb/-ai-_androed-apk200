package com.example

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.coding.CodeLanguage
import com.example.coding.CodeSyntaxHighlighter
import com.example.coding.CodingStudioRepository
import com.example.coding.StudioProjectType
import com.example.data.local.ConversationEntity
import com.example.data.local.NoteEntity
import com.example.di.ShamContainer
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.theme.ArabicFontOption
import com.example.ui.theme.ShamAITheme
import com.example.video.AppliedEffectLayer
import com.example.video.ColorGradingSettings
import com.example.video.EffectCategory
import com.example.video.EffectsLibraryRepository
import com.example.video.ExportQualityPreset
import com.example.video.KeyframeEasing
import com.example.video.KeyframeInterpolator
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayItem
import com.example.video.VideoAspectRatio
import com.example.video.VideoClipSourceType
import com.example.video.VideoKeyframe
import com.example.video.VideoMp4Exporter
import com.example.video.VideoProject
import com.example.video.VideoTimelineRenderer
import com.example.video.VideoTrackClip
import com.example.video.VideoTransitionType
import com.example.viewmodel.VideoEditorViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class VideoEditorAndEffectsRobolectricTest {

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

    @Test
    fun keyframeInterpolatorAndTimelineDurationWorkAccurately() {
        val kfs = listOf(
            VideoKeyframe(timeOffsetMs = 0L, scale = 1.0f, rotationDeg = 0f, opacity = 1.0f, easing = KeyframeEasing.LINEAR),
            VideoKeyframe(timeOffsetMs = 1000L, scale = 2.0f, rotationDeg = 90f, opacity = 0.5f, easing = KeyframeEasing.LINEAR)
        )
        val mid = KeyframeInterpolator.evaluate(kfs, 500L)
        assertEquals(1.5f, mid.scale, 0.01f)
        assertEquals(45f, mid.rotationDeg, 0.5f)
        assertEquals(0.75f, mid.opacity, 0.01f)

        val clip = VideoTrackClip(
            title = "اختبار",
            sourceType = VideoClipSourceType.COLOR_CARD,
            trimStartMs = 0L,
            trimEndMs = 4000L,
            speed = 2.0f
        )
        assertEquals(2000L, clip.effectiveDurationMs)

        val proj = VideoProject(
            clips = listOf(clip),
            textOverlays = listOf(TextOverlayItem(text = "مرحباً", startMs = 0L, endMs = 3500L))
        )
        assertEquals(3500L, proj.totalDurationMs())
    }

    @Test
    fun effectsLibraryHasAllCategoriesAndCachesRealWavSfxOffline() = runBlocking {
        val repo = EffectsLibraryRepository(context)
        val catalog = repo.builtInCatalog

        // Ensure all 8 categories exist and IDs are unique
        assertEquals(catalog.size, catalog.map { it.id }.distinct().size)
        EffectCategory.entries.forEach { cat ->
            assertTrue("Missing category $cat", catalog.any { it.category == cat })
        }

        // Toggle favorite
        val targetId = catalog.first().id
        val favsAfterAdd = repo.toggleFavorite(targetId)
        assertTrue(targetId in favsAfterAdd)
        val favsAfterRemove = repo.toggleFavorite(targetId)
        assertFalse(targetId in favsAfterRemove)

        // Generate real offline WAV SFX file
        val sfxPreset = catalog.first { it.category == EffectCategory.AUDIO_SFX }
        val wavFile = repo.getOrCreateAudioSfxFile(sfxPreset)
        assertTrue(wavFile.exists() && wavFile.length() > 1000L)
        val header = wavFile.readBytes().copyOfRange(0, 12)
        assertEquals("RIFF", String(header, 0, 4, StandardCharsets.US_ASCII))
        assertEquals("WAVE", String(header, 8, 4, StandardCharsets.US_ASCII))

        // Parse AI JSON effect
        val parsed = repo.parseAiEffectJson(
            raw = """{"titleAr":"نيون دمشقي","subtitleAr":"توهج","category":"LIGHT_LEAK","rendererKey":"leak_neon","intensity":0.8,"speed":1.2,"tintColorHex":"#10B981","durationMs":3000}""",
            originalPrompt = "نيون دمشقي"
        )
        assertNotNull(parsed)
        assertEquals("نيون دمشقي", parsed!!.titleAr)
        assertEquals(EffectCategory.LIGHT_LEAK, parsed.category)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun timelineRendererProducesNonBlankFrameWithEffectsAndText() {
        val renderer = VideoTimelineRenderer(context)
        val proj = VideoProject(
            aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
            clips = listOf(
                VideoTrackClip(
                    title = "مشهد 1",
                    sourceType = VideoClipSourceType.COLOR_CARD,
                    trimStartMs = 0L,
                    trimEndMs = 3000L,
                    transitionIn = VideoTransitionType.CROSSFADE,
                    colorGrading = ColorGradingSettings(lutPresetKey = "lut_damascus_gold", vignette = 0.3f),
                    accentColorHex = 0xFF065F46
                )
            ),
            textOverlays = listOf(
                TextOverlayItem(
                    text = "Sham AI Studio",
                    startMs = 0L,
                    endMs = 2500L,
                    animation = TextAnimationStyle.FADE_UP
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

        val bmp = renderer.renderFrame(proj, positionMs = 800L, outWidth = 320, outHeight = 180)
        assertEquals(320, bmp.width)
        assertEquals(180, bmp.height)
        val centerPx = bmp.getPixel(160, 90)
        assertTrue(AndroidColor.alpha(centerPx) == 255)
        assertTrue(centerPx != 0)
    }

    @Test
    fun mp4ExporterNv12AndQualityDimensionsAreValid() {
        ExportQualityPreset.entries.forEach { quality ->
            VideoAspectRatio.entries.forEach { aspect ->
                val (w, h) = quality.resolveDimensions(aspect)
                assertTrue("Width must align to 16: $w", w % 16 == 0)
                assertTrue("Height must align to 16: $h", h % 16 == 0)
                assertTrue(w >= 256 && h >= 256)
            }
        }

        val w = 32
        val h = 32
        val argb = IntArray(w * h) { 0xFF10B981.toInt() }
        val nv12 = ByteArray(w * h * 3 / 2)
        VideoMp4Exporter.encodeArgbToNv12(argb, w, h, nv12)
        // Expected luma for #10B981 is non-zero (~143)
        val ySample = nv12[0].toInt() and 0xFF
        assertTrue("Expected green-ish luma > 100, got $ySample", ySample in 100..190)
    }

    @Test
    fun localBackupManagerRoundtripRestoresDataAndExcludesSecrets() = runBlocking {
        val container = ShamContainer(context)
        val dao = container.database.shamDao()

        container.settingsStore.setFontOption(ArabicFontOption.THULUTH)
        dao.upsertConversation(
            ConversationEntity(
                id = "conv_backup_test",
                ownerScopeKey = "guest",
                title = "محادثة اختبار النسخ",
                modelTier = "sham_pro",
                lastPreview = "معاينة اختبار النسخ",
                createdAt = 1000L,
                updatedAt = 2000L
            )
        )
        dao.upsertNote(NoteEntity(id = "note_backup_test", title = "ملاحظة هامة", body = "محتوى تجريبي", updatedAt = 2000L))

        val baos = ByteArrayOutputStream()
        val exportSummary = container.localBackupManager.exportBackupToStream(baos)
        assertTrue(exportSummary.notesCount >= 1)

        // Verify no .env or secret files leaked into ZIP
        val zipEntries = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                zipEntries.add(e.name)
                e = zip.nextEntry
            }
        }
        assertTrue("manifest.json" in zipEntries)
        assertTrue("settings.json" in zipEntries)
        assertTrue("room_data.json" in zipEntries)
        assertFalse(zipEntries.any { it.contains(".env") || it.contains("secret", ignoreCase = true) })

        // Reset font & wipe note, then restore
        container.settingsStore.setFontOption(ArabicFontOption.CAIRO)
        dao.deleteNote("note_backup_test")
        assertTrue(dao.observeNotes().first().none { it.id == "note_backup_test" })

        val restoreSummary = container.localBackupManager.importBackupFromStream(ByteArrayInputStream(baos.toByteArray()))
        assertTrue(restoreSummary.settingsRestored)
        assertTrue(restoreSummary.notesRestored >= 1)
        assertTrue(dao.observeNotes().first().any { it.id == "note_backup_test" })
        assertEquals(ArabicFontOption.THULUTH, container.settingsStore.settingsFlow.first().typography.selectedFont)
    }

    @Test
    fun codeSyntaxHighlighterAndZipImportWorkSafely() = runBlocking {
        val highlighted = CodeSyntaxHighlighter.highlight(
            code = "fun greet() { val msg = \"مرحبا Sham AI\" }",
            language = CodeLanguage.KOTLIN,
            highlightQuery = "greet"
        )
        assertTrue(highlighted.spanStyles.isNotEmpty())

        // Create sample web ZIP with top-level folder, valid files, .env secret, and ZipSlip path
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zip ->
            zip.putNextEntry(ZipEntry("my_site/index.html"))
            zip.write("<html><body><h1>مرحبا</h1></body></html>".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("my_site/app.js"))
            zip.write("console.log('ready');".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("my_site/.env"))
            zip.write("SECRET_KEY=do_not_import".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("../../evil.sh"))
            zip.write("rm -rf /".toByteArray())
            zip.closeEntry()
        }

        val repo = CodingStudioRepository(context)
        val project = repo.importProjectFromZipStream(
            ByteArrayInputStream(zipOut.toByteArray()),
            suggestedName = "موقع_مستورد.zip"
        )
        assertEquals(StudioProjectType.WEB_APP, project.type)
        val paths = project.files.map { it.path }
        assertTrue("index.html" in paths)
        assertTrue("app.js" in paths)
        assertFalse(paths.any { it.contains(".env") || it.contains("evil") })
    }

    @Test
    fun videoEditorScreenAndEffectsLibrarySheetWorkInComposeUi() {
        val container = ShamContainer(context)
        val vm = VideoEditorViewModel(container, currentUserId = "user_editor_test")

        composeRule.setContent {
            ShamAITheme {
                VideoEditorScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("video_editor_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("video_multi_track_timeline").assertIsDisplayed()
        composeRule.onNodeWithTag("video_play_pause_btn").performClick()
        composeRule.onNodeWithTag("video_play_pause_btn").performClick()

        // Open Effects Library Sheet & apply first effect
        composeRule.onNodeWithTag("video_open_effects_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effects_library_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("effects_search_input").performTextInput("شرار")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("effect_quick_apply_pt_golden_sparks").performClick()
        composeRule.waitForIdle()

        assertTrue(vm.activeProject.value.appliedEffects.isNotEmpty())
    }
}
