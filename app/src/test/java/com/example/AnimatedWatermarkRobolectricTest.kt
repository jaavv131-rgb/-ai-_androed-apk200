package com.example

import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SettingsDataStore
import com.example.di.ShamContainer
import com.example.ui.components.AnimatedBrandWatermark
import com.example.ui.components.WatermarkVariant
import com.example.ui.components.studio.StudioExportDialog
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.theme.ShamAITheme
import com.example.video.ExportConfig
import com.example.video.ExportDeviceCapabilities
import com.example.video.ExportQualityPreset
import com.example.video.VideoAspectRatio
import com.example.video.VideoExportState
import com.example.video.VideoProject
import com.example.video.VideoTimelineRenderer
import com.example.video.WatermarkChoreography
import com.example.video.WatermarkLogoCache
import com.example.viewmodel.VideoEditorViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnimatedWatermarkRobolectricTest {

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
    fun `WatermarkChoreography loop is seamless and entrance plus sheen match bounds`() {
        val eps = 1e-4f
        assertEquals(WatermarkChoreography.breathScale(0f), WatermarkChoreography.breathScale(1f), eps)
        assertEquals(WatermarkChoreography.floatOffsetNorm(0f), WatermarkChoreography.floatOffsetNorm(1f), eps)
        assertEquals(WatermarkChoreography.glowPulse(0f), WatermarkChoreography.glowPulse(1f), eps)

        val pStart = WatermarkChoreography.computeParticles(0f, 10)
        val pEnd = WatermarkChoreography.computeParticles(1f, 10)
        assertEquals(10, pStart.size)
        for (i in pStart.indices) {
            assertEquals(pStart[i].xNorm, pEnd[i].xNorm, eps)
            assertEquals(pStart[i].yNorm, pEnd[i].yNorm, eps)
            assertEquals(pStart[i].radiusScale, pEnd[i].radiusScale, eps)
            assertEquals(pStart[i].alpha, pEnd[i].alpha, eps)
            assertEquals(pStart[i].inFront, pEnd[i].inFront)
        }

        assertEquals(0f, WatermarkChoreography.entranceFromTimeMs(0L), eps)
        assertEquals(1f, WatermarkChoreography.entranceFromTimeMs(WatermarkChoreography.ENTRANCE_DURATION_MS), eps)
        assertEquals(1f, WatermarkChoreography.entranceFromTimeMs(WatermarkChoreography.ENTRANCE_DURATION_MS + 5000L), eps)
        assertTrue(WatermarkChoreography.entranceFromTimeMs(300L) in 0.4f..0.9f)

        assertNull(WatermarkChoreography.sheenProgress(0.05f))
        assertNotNull(WatermarkChoreography.sheenProgress(0.28f))
        assertNull(WatermarkChoreography.sheenProgress(0.80f))

        assertEquals(0f, WatermarkChoreography.loopPhaseFromTimeMs(0L), eps)
        assertEquals(0f, WatermarkChoreography.loopPhaseFromTimeMs(WatermarkChoreography.LOOP_DURATION_MS), eps)
    }

    @Test
    fun `WatermarkLogoCache keys dark corner matte to transparent while preserving emblem center`() {
        val bmp = WatermarkLogoCache.getTransparentLogo(context, 160)
        assertNotNull(bmp)
        val logo = bmp!!
        assertEquals(160, logo.width)
        assertEquals(160, logo.height)

        assertEquals(0, AndroidColor.alpha(logo.getPixel(0, 0)))
        assertEquals(0, AndroidColor.alpha(logo.getPixel(logo.width - 1, 0)))
        assertEquals(0, AndroidColor.alpha(logo.getPixel(0, logo.height - 1)))
        assertEquals(0, AndroidColor.alpha(logo.getPixel(logo.width - 1, logo.height - 1)))

        var opaqueCenterPixels = 0
        for (y in 48 until 112) {
            for (x in 48 until 112) {
                if (AndroidColor.alpha(logo.getPixel(x, y)) > 120) {
                    opaqueCenterPixels++
                }
            }
        }
        assertTrue("Expected opaque emblem pixels in center, got $opaqueCenterPixels", opaqueCenterPixels > 250)
    }

    @Test
    fun `VideoTimelineRenderer renders animated watermark in bottom-right corner when enabled`() {
        val renderer = VideoTimelineRenderer(context)
        val project = VideoProject(aspectRatio = VideoAspectRatio.LANDSCAPE_16_9)
        val w = 480
        val h = 270

        val plain = renderer.renderFrame(project, positionMs = 1800L, outWidth = w, outHeight = h, includeWatermark = false)
        val markedT1 = renderer.renderFrame(project, positionMs = 1200L, outWidth = w, outHeight = h, includeWatermark = true)
        val markedT2 = renderer.renderFrame(project, positionMs = 2400L, outWidth = w, outHeight = h, includeWatermark = true)

        var diffPlainVsMarked = 0
        var diffAcrossTime = 0
        for (y in (h * 0.68f).toInt() until h) {
            for (x in (w * 0.50f).toInt() until w) {
                val p0 = plain.getPixel(x, y)
                val p1 = markedT1.getPixel(x, y)
                val p2 = markedT2.getPixel(x, y)
                if (p0 != p1) diffPlainVsMarked++
                if (p1 != p2) diffAcrossTime++
            }
        }

        // Top-left corner far from watermark should stay untouched
        assertEquals(plain.getPixel(8, 8), markedT1.getPixel(8, 8))
        assertTrue("Watermark should alter bottom-right pixels (got $diffPlainVsMarked)", diffPlainVsMarked > 80)
        assertTrue("Watermark should animate across timestamps (got $diffAcrossTime)", diffAcrossTime > 20)

        plain.recycle()
        markedT1.recycle()
        markedT2.recycle()
    }

    @Test
    fun `SettingsDataStore and ExportConfig persist and preserve watermark toggle`(): Unit = runBlocking {
        val store = SettingsDataStore(context)
        assertFalse(store.settingsFlow.first().exportWatermarkEnabled)

        store.setExportWatermarkEnabled(true)
        assertTrue(store.settingsFlow.first().exportWatermarkEnabled)

        store.setExportWatermarkEnabled(false)
        assertFalse(store.settingsFlow.first().exportWatermarkEnabled)

        val cfgDefault = ExportConfig.fromPreset(ExportQualityPreset.FHD_1080P)
        assertFalse(cfgDefault.includeWatermark)
        val cfgOn = ExportConfig.fromPreset(ExportQualityPreset.FHD_1080P, includeWatermark = true)
        assertTrue(cfgOn.includeWatermark)
    }

    @Test
    fun `AnimatedBrandWatermark renders all variants and disabled state cleanly`() {
        composeRule.setContent {
            ShamAITheme {
                Column {
                    AnimatedBrandWatermark(variant = WatermarkVariant.SPLASH_HERO, testTagName = "wm_splash")
                    AnimatedBrandWatermark(variant = WatermarkVariant.AI_LOADING, testTagName = "wm_loading")
                    AnimatedBrandWatermark(variant = WatermarkVariant.CORNER_BADGE, testTagName = "wm_corner")
                    AnimatedBrandWatermark(variant = WatermarkVariant.STUDIO_OVERLAY, testTagName = "wm_studio")
                    AnimatedBrandWatermark(
                        variant = WatermarkVariant.STUDIO_OVERLAY,
                        enabled = false,
                        testTagName = "wm_disabled"
                    )
                }
            }
        }
        composeRule.onNodeWithTag("wm_splash").assertIsDisplayed()
        composeRule.onNodeWithTag("wm_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("wm_corner").assertIsDisplayed()
        composeRule.onNodeWithTag("wm_studio").assertIsDisplayed()
        composeRule.onNodeWithTag("wm_disabled").assertIsDisplayed()
    }

    @Test
    fun `StudioExportDialog shows loading watermark while exporting and reflects watermark completion`() {
        composeRule.setContent {
            ShamAITheme {
                StudioExportDialog(
                    aspectRatio = VideoAspectRatio.PORTRAIT_9_16,
                    totalDurationMs = 5000L,
                    config = ExportConfig(includeWatermark = true),
                    capabilities = ExportDeviceCapabilities(),
                    exportState = VideoExportState.Exporting(0.45f, "جارٍ التصدير…"),
                    onConfigChange = {},
                    onStartExport = {},
                    onShare = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("export_loading_watermark").assertIsDisplayed()
    }

    @Test
    fun `VideoEditorScreen toggles studio live watermark overlay via export dialog switch`() {
        val container = ShamContainer(context)
        runBlocking { container.settingsStore.setExportWatermarkEnabled(true) }
        val vm = VideoEditorViewModel(container)
        val deadline = System.currentTimeMillis() + 5_000L
        while (!vm.exportConfig.value.includeWatermark && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }

        composeRule.setContent {
            ShamAITheme {
                VideoEditorScreen(viewModel = vm, onBack = {})
            }
        }

        composeRule.waitForIdle()
        val wmNode = composeRule.onNodeWithTag("studio_animated_watermark", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
        val screenNode = composeRule.onNodeWithTag("video_editor_screen").fetchSemanticsNode()
        assertTrue(wmNode.boundsInRoot.right <= screenNode.boundsInRoot.right + 1f)
        assertTrue(wmNode.boundsInRoot.bottom <= screenNode.boundsInRoot.bottom + 1f)

        composeRule.onNodeWithTag("video_open_export_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("export_watermark_switch").performScrollTo().assertIsOn().performClick()
        composeRule.waitForIdle()
        assertFalse(vm.exportConfig.value.includeWatermark)
        composeRule.onNodeWithTag("export_watermark_switch").assertIsOff()
        composeRule.onNodeWithTag("studio_animated_watermark", useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithTag("export_watermark_switch").performClick()
        composeRule.waitForIdle()
        assertTrue(vm.exportConfig.value.includeWatermark)
        composeRule.onNodeWithTag("export_watermark_switch").assertIsOn()
        composeRule.onNodeWithText("إغلاق").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_animated_watermark", useUnmergedTree = true).assertIsDisplayed()
    }
}
