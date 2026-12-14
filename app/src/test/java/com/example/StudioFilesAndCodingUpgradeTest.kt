package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.ai.ShamImageStyle
import com.example.ai.ShamModelTier
import com.example.di.ShamContainer
import com.example.ui.screens.CodingStudioScreen
import com.example.ui.screens.FilesManagerScreen
import com.example.ui.screens.MediaStudioScreen
import com.example.ui.theme.ShamAITheme
import com.example.utils.DocumentProcessor
import com.example.viewmodel.CODING_PROJECT_CATEGORY
import com.example.viewmodel.CodingStudioViewModel
import com.example.viewmodel.ToolsWorkspaceViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class StudioFilesAndCodingUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context) ?: FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:000000000000:android:0000000000000000")
                    .setApiKey("test-api-key")
                    .setProjectId("test-project")
                    .build()
            )
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = shadowOf(cm)
        cm.activeNetwork?.let { net ->
            shadowCm.setNetworkCapabilities(net, ShadowNetworkCapabilities.newInstance())
        }
        shadowCm.setDefaultNetworkActive(false)
    }

    @Test
    fun `ShamModelTier exposes capabilitiesSummary for all tiers`() {
        ShamModelTier.entries.forEach { tier ->
            assertTrue("Expected non-blank capabilitiesSummary for ${tier.name}", tier.capabilitiesSummary.isNotBlank())
        }
    }

    @Test
    fun `WebSearchService parses Wikipedia generator results with real thumbnails cleanly`() {
        val service = ShamContainer(context).webSearchService
        val json = """
            {
              "query": {
                "pages": {
                  "101": {
                    "title": "دمشق",
                    "extract": "دمشق عاصمة الجمهورية العربية السورية.",
                    "thumbnail": { "source": "https://upload.wikimedia.org/damascus.jpg" }
                  },
                  "102": {
                    "title": "الذكاء الاصطناعي",
                    "extract": "فرع من علوم الحاسوب."
                  }
                }
              }
            }
        """.trimIndent()

        val results = service.parseWikipediaGeneratorResponse(json)
        assertEquals(2, results.size)
        val damascus = results.first { it.title == "دمشق" }
        assertEquals("https://upload.wikimedia.org/damascus.jpg", damascus.imageUrl)
        assertTrue(damascus.url.startsWith("https://ar.wikipedia.org/wiki/"))

        val aiItem = results.first { it.title == "الذكاء الاصطناعي" }
        assertNull(aiItem.imageUrl)
    }

    @Test
    fun `ShamAiRepository formats styled image prompt accurately`() {
        val repo = ShamContainer(context).aiRepository
        assertEquals("قلعة حلب", repo.formatStyledImagePrompt("  قلعة حلب ", ShamImageStyle.AUTO))
        val styled = repo.formatStyledImagePrompt("قلعة حلب", ShamImageStyle.CINEMATIC)
        assertTrue(styled.startsWith("قلعة حلب,"))
        assertTrue(styled.contains("cinematic"))
    }

    @Test
    fun `DocumentProcessor exports coding project ZIP bundle and decodes PNG image document`() = runBlocking {
        val zipRes = DocumentProcessor.exportCodeProjectZip(
            context = context,
            projectName = "ShamApp",
            files = mapOf(
                "Main.kt" to "fun main() = println(\"Sham\")",
                "README.md" to "# ShamApp"
            )
        )
        assertTrue(zipRes.isSuccess)
        val zipFile = zipRes.getOrThrow()
        assertTrue(zipFile.exists() && zipFile.length() > 0L)

        val entries = mutableListOf<String>()
        ZipInputStream(zipFile.inputStream()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                entries.add(e.name)
                e = zis.nextEntry
            }
        }
        assertTrue(entries.contains("Main.kt"))
        assertTrue(entries.contains("README.md"))

        val pngFile = File(context.cacheDir, "sample_chart.png")
        val sampleBmp = Bitmap.createBitmap(48, 32, Bitmap.Config.ARGB_8888)
        FileOutputStream(pngFile).use { sampleBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val parsedRes = DocumentProcessor.readDocumentFromUri(context, Uri.fromFile(pngFile))
        assertTrue(parsedRes.isSuccess)
        val parsed = parsedRes.getOrThrow()
        assertEquals("png", parsed.extension)
        assertEquals(1, parsed.pdfPreviewBitmaps.size)
        assertEquals(48, parsed.pdfPreviewBitmaps.first().width)
    }

    @Test
    fun `ToolsWorkspaceViewModel saves coding projects under coding_project category`() = runBlocking {
        val container = ShamContainer(context)
        val vm = ToolsWorkspaceViewModel(container, currentUserId = "test_user_uid")

        vm.saveCodeProject(
            title = "آلة حاسبة ذكية",
            language = "Kotlin",
            filename = "Calc.kt",
            code = "fun add(a: Int, b: Int) = a + b"
        )
        // Wait for Room insert
        val notes = container.dao.observeNotes().first { list ->
            list.any { it.category == CODING_PROJECT_CATEGORY && it.title == "آلة حاسبة ذكية" }
        }
        val saved = notes.first { it.title == "آلة حاسبة ذكية" }
        assertTrue(saved.body.contains("[Kotlin | Calc.kt]"))
        assertTrue(saved.body.contains("fun add"))
    }

    @Test
    fun `MediaStudioScreen exposes aspect ratio and artistic style selectors`() {
        val container = ShamContainer(context)
        val vm = ToolsWorkspaceViewModel(container, currentUserId = null)

        composeRule.setContent {
            ShamAITheme {
                MediaStudioScreen(viewModel = vm, onBack = {})
            }
        }

        composeRule.onNodeWithTag("media_image_prompt").assertIsDisplayed()
        composeRule.onNodeWithTag("media_ratio_16:9").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("media_style_cinematic").performScrollTo().assertIsDisplayed().performClick()
    }

    @Test
    fun `CodingStudioScreen exposes project header, APK build, and ZIP export for signed-in users`() {
        val container = ShamContainer(context)
        val vm = CodingStudioViewModel(container, currentUserId = "test_user_uid")

        composeRule.setContent {
            ShamAITheme {
                CodingStudioScreen(viewModel = vm, onBack = {})
            }
        }

        composeRule.onNodeWithTag("studio_project_header").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_export_zip_button").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_apk_build_button").assertIsDisplayed()
    }

    @Test
    fun `FilesManagerScreen displays open button and export card`() {
        val container = ShamContainer(context)
        val vm = ToolsWorkspaceViewModel(container, currentUserId = null)

        composeRule.setContent {
            ShamAITheme {
                FilesManagerScreen(viewModel = vm, onBack = {})
            }
        }

        composeRule.onNodeWithTag("files_open_button").assertIsDisplayed()
        composeRule.onNodeWithTag("files_export_button").performScrollTo().assertIsDisplayed()
    }
}
