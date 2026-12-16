package com.example

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.coding.ApkBuildBackendMode
import com.example.coding.ApkBuildStage
import com.example.coding.CloudApkBuildClient
import com.example.coding.CodingStudioRepository
import com.example.coding.ExternalAiClient
import com.example.coding.ExternalAiConnection
import com.example.coding.ExternalAiProviderType
import com.example.coding.StudioCipher
import com.example.coding.StudioFile
import com.example.coding.StudioFileOp
import com.example.coding.StudioFileOpAction
import com.example.coding.StudioProjectTemplates
import com.example.coding.StudioProjectType
import com.example.coding.StudioSecretVault
import com.example.data.local.NoteEntity
import com.example.di.ShamContainer
import com.example.ui.screens.CodingStudioScreen
import com.example.ui.theme.ShamAITheme
import com.example.viewmodel.CODING_PROJECT_CATEGORY
import com.example.viewmodel.CodingStudioViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.flow.toList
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

private class TestVaultCipher : StudioCipher {
    override fun encrypt(plainText: String): String =
        "enc:" + Base64.getEncoder().encodeToString(plainText.toByteArray(StandardCharsets.UTF_8))

    override fun decrypt(payload: String): String {
        val raw = payload.removePrefix("enc:")
        return String(Base64.getDecoder().decode(raw), StandardCharsets.UTF_8)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class CodingStudioComprehensiveTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var testVault: StudioSecretVault
    private lateinit var repo: CodingStudioRepository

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
        shadowCm.setDefaultNetworkActive(true)

        File(context.filesDir, "coding_studio").deleteRecursively()
        testVault = StudioSecretVault(TestVaultCipher())
        repo = CodingStudioRepository(context, testVault)
    }

    @Test
    fun `repository creates multi-file Android and Web projects, snapshots, restores, duplicates and exports clean ZIP`() = runBlocking {
        val androidProj = repo.createProject("متجر شام", StudioProjectType.ANDROID_APP)
        assertTrue(androidProj.files.any { it.path.endsWith("AndroidManifest.xml") })
        assertTrue(androidProj.files.any { it.path.endsWith("MainActivity.kt") })
        assertTrue(androidProj.files.any { it.path == ".github/workflows/build-apk.yml" })

        val edited = repo.applyOperationsWithSnapshot(
            projectId = androidProj.id,
            operations = listOf(
                StudioFileOp(StudioFileOpAction.UPSERT, "README.md", "# Updated README"),
                StudioFileOp(StudioFileOpAction.UPSERT, ".env", "SECRET_KEY=must_never_leak")
            ),
            revisionLabel = "تعديل تجريبي",
            revisionSummary = "تحديث README"
        )!!
        assertEquals("# Updated README", edited.files.first { it.path == "README.md" }.content)
        assertTrue(edited.files.first { it.path == "README.md" }.modifiedByAi)

        // ZIP export must NEVER leak .env secret files
        val zipFile = repo.exportProjectZip(edited).getOrThrow()
        val zipEntries = mutableListOf<String>()
        ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                zipEntries.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertTrue(zipEntries.contains("README.md"))
        assertFalse(zipEntries.contains(".env"))

        // Restore initial snapshot
        val initialRev = edited.revisions.last()
        val restored = repo.restoreRevision(edited.id, initialRev.id)!!
        assertNotEquals("# Updated README", restored.files.first { it.path == "README.md" }.content)

        // Duplicate, rename & delete
        val dup = repo.duplicateProject(androidProj.id)!!
        assertTrue(dup.name.contains("(نسخة)"))
        val renamed = repo.renameProject(dup.id, "نسخة معدلة")!!
        assertEquals("نسخة معدلة", renamed.name)
        assertTrue(repo.deleteProject(renamed.id))
    }

    @Test
    fun `path traversal and destructive approval checks work strictly`() = runBlocking {
        var blocked = false
        try {
            repo.sanitizeRelativePath("../../etc/passwd")
        } catch (_: IllegalArgumentException) {
            blocked = true
        }
        assertTrue("Expected path traversal to throw", blocked)

        val proj = repo.createProject("موقع شام", StudioProjectType.WEBSITE)
        val (needsDeleteApproval, reasonDelete) = repo.evaluateRequiresApproval(
            proj,
            listOf(StudioFileOp(StudioFileOpAction.DELETE, "styles.css")),
            modelRequestedApproval = false
        )
        assertTrue(needsDeleteApproval)
        assertTrue(reasonDelete.contains("styles.css"))

        val (needsSingleNewFileApproval, _) = repo.evaluateRequiresApproval(
            proj,
            listOf(StudioFileOp(StudioFileOpAction.UPSERT, "about.html", "<h1>About</h1>")),
            modelRequestedApproval = false
        )
        assertFalse(needsSingleNewFileApproval)
    }

    @Test
    fun `web preview bundler inlines CSS and JS and legacy notes migrate cleanly`() = runBlocking {
        val site = repo.createProject("صفحة هبوط", StudioProjectType.WEBSITE)
        val bundled = StudioProjectTemplates.buildWebPreviewHtml(site.files)!!
        assertTrue(bundled.contains("<style>"))
        assertTrue(bundled.contains("--accent: #00d09c"))
        assertTrue(bundled.contains("ShamPreviewBridge"))
        assertTrue(bundled.contains("ctaBtn"))

        val legacyNote = NoteEntity(
            id = "old_1",
            title = "أداة قديمة",
            body = "[Python | tool.py]\nprint('sham')",
            category = CODING_PROJECT_CATEGORY
        )
        val imported = repo.importLegacyNoteIfMissing(legacyNote)
        assertNotNull(imported)
        assertEquals("أداة قديمة", imported!!.name)
        assertEquals("tool.py", imported.files.first().path)
    }

    @Test
    fun `ExternalAiClient communicates with HTTP endpoint, parses models and coding ops, and encrypts stored key`() = runBlocking {
        val client = ExternalAiClient(allowLoopbackForTesting = true)
        val server = ServerSocket(0)
        val port = server.localPort
        val serverThread = thread {
            repeat(2) {
                server.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader()
                    val requestLine = reader.readLine().orEmpty()
                    while (true) {
                        val h = reader.readLine()
                        if (h.isNullOrEmpty()) break
                    }
                    val body = if (requestLine.contains("/models")) {
                        """{"data":[{"id":"gpt-4o"},{"id":"gpt-4o-mini"}]}"""
                    } else {
                        val planJson = """{"assistantReply":"تمت إضافة زر","summary":"إضافة زر","requiresApproval":false,"approvalReason":"","fileOperations":[{"action":"upsert","path":"app.js","content":"console.log('ready');"}]}"""
                        """{"choices":[{"message":{"content":${org.json.JSONObject.quote(planJson)}}}]}"""
                    }
                    val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                    sock.getOutputStream().write(resp.toByteArray(StandardCharsets.UTF_8))
                }
            }
        }

        val testRes = client.testConnectionAndFetchModels(
            ExternalAiProviderType.COMPATIBLE,
            "http://127.0.0.1:$port/v1",
            "sk-test-123456"
        ).getOrThrow()
        assertTrue(testRes.connected)
        assertTrue(testRes.models.contains("gpt-4o"))

        val editPlan = client.generateCodingEdit(
            providerType = ExternalAiProviderType.COMPATIBLE,
            baseUrl = "http://127.0.0.1:$port/v1",
            rawApiKey = "sk-test-123456",
            modelId = "gpt-4o",
            systemInstruction = "sys",
            userPrompt = "user"
        ).getOrThrow()
        assertEquals("تمت إضافة زر", editPlan.assistantReply)
        assertEquals(1, editPlan.operations.size)
        assertEquals("app.js", editPlan.operations.first().path)

        serverThread.join(3000)
        server.close()

        // OpenAI / ChatGPT endpoints must be rejected
        assertTrue(
            client.testConnectionAndFetchModels(
                ExternalAiProviderType.COMPATIBLE,
                "https://api.openai.com/v1",
                "sk-test-123456"
            ).isFailure
        )
        assertTrue(
            repo.saveExternalConnection(
                ExternalAiConnection(
                    id = "blocked_openai",
                    providerType = ExternalAiProviderType.COMPATIBLE,
                    displayName = "OpenAI",
                    baseUrl = "https://api.openai.com/v1",
                    encryptedApiKey = ""
                ),
                rawApiKeyIfChanged = "sk-secret"
            ).isFailure
        )
        assertTrue(
            repo.saveExternalConnection(
                ExternalAiConnection(
                    id = "blocked_chatgpt",
                    providerType = ExternalAiProviderType.COMPATIBLE,
                    displayName = "ChatGPT",
                    baseUrl = "https://chatgpt.com/backend-api",
                    encryptedApiKey = ""
                ),
                rawApiKeyIfChanged = "sk-secret"
            ).isFailure
        )

        // Encrypted storage check on local loopback compatible server
        val savedConn = repo.saveExternalConnection(
            ExternalAiConnection(
                id = "conn1",
                providerType = ExternalAiProviderType.COMPATIBLE,
                displayName = "Ollama Local",
                baseUrl = "http://127.0.0.1:11434/v1",
                encryptedApiKey = ""
            ),
            rawApiKeyIfChanged = "sk-secret-key-999"
        ).getOrThrow()
        assertNotEquals("sk-secret-key-999", savedConn.encryptedApiKey)
        assertEquals("sk-secret-key-999", testVault.decryptSecret(savedConn.encryptedApiKey).getOrThrow())
    }

    @Test
    fun `CloudApkBuildClient validates project, rejects missing server honestly, and downloads real verified APK`() = runBlocking {
        val builder = CloudApkBuildClient(context, testVault, allowLoopbackForTesting = true)
        val androidProj = repo.createProject("تطبيقي", StudioProjectType.ANDROID_APP)
        val validReport = builder.validateAndroidProject(androidProj)
        assertTrue(validReport.isReadyForBuild)
        assertTrue(validReport.composablesFound.contains("MainScreen"))

        // Without backend URL, never fakes APK success
        val noServerStates = builder.startCloudApkBuild(androidProj).toList()
        assertEquals(ApkBuildStage.FAILED, noServerStates.last().stage)

        // Broken manifest detected
        val brokenProj = androidProj.copy(
            files = androidProj.files.filterNot { it.path.endsWith("AndroidManifest.xml") }
        )
        assertFalse(builder.validateAndroidProject(brokenProj).isReadyForBuild)

        // Real HTTP build server returning a valid ZIP/PK APK archive
        val apkBytes = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { z ->
                z.putNextEntry(ZipEntry("AndroidManifest.xml"))
                z.write("dummy-apk-manifest".toByteArray())
                z.closeEntry()
            }
        }.toByteArray()

        val server = ServerSocket(0)
        val port = server.localPort
        val serverThread = thread {
            repeat(2) {
                server.accept().use { sock ->
                    val rawIn = sock.getInputStream()
                    val headerBuf = ByteArrayOutputStream()
                    var prev = 0
                    var matchState = 0
                    while (true) {
                        val b = rawIn.read()
                        if (b == -1) break
                        headerBuf.write(b)
                        matchState = when {
                            b == '\r'.code && (matchState == 0 || matchState == 2) -> matchState + 1
                            b == '\n'.code && (matchState == 1 || matchState == 3) -> matchState + 1
                            else -> 0
                        }
                        if (matchState == 4) break
                        prev = b
                    }
                    val headersText = headerBuf.toString(StandardCharsets.UTF_8.name())
                    val line = headersText.lineSequence().firstOrNull().orEmpty()
                    val contentLength = headersText.lineSequence()
                        .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                        ?.substringAfter(":")?.trim()?.toIntOrNull() ?: 0
                    var remaining = contentLength
                    val discard = ByteArray(1024)
                    while (remaining > 0) {
                        val r = rawIn.read(discard, 0, minOf(discard.size, remaining))
                        if (r <= 0) break
                        remaining -= r
                    }
                    if (line.contains("POST /builds")) {
                        val json = """{"buildId":"b101","status":"succeeded","apkUrl":"http://127.0.0.1:$port/download/app.apk"}"""
                        val hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${json.toByteArray().size}\r\nConnection: close\r\n\r\n"
                        sock.getOutputStream().write(hdr.toByteArray())
                        sock.getOutputStream().write(json.toByteArray())
                    } else {
                        val hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\nContent-Length: ${apkBytes.size}\r\nConnection: close\r\n\r\n"
                        sock.getOutputStream().write(hdr.toByteArray())
                        sock.getOutputStream().write(apkBytes)
                    }
                }
            }
        }

        val configuredProj = androidProj.copy(
            apkConfig = androidProj.apkConfig.copy(
                backendMode = ApkBuildBackendMode.CLOUD_HTTP,
                cloudBuildBaseUrl = "http://127.0.0.1:$port"
            )
        )
        val buildStates = builder.startCloudApkBuild(configuredProj).toList()
        serverThread.join(4000)
        server.close()

        val finalState = buildStates.last()
        assertEquals(ApkBuildStage.READY, finalState.stage)
        assertNotNull(finalState.downloadedApkPath)
        assertTrue(File(finalState.downloadedApkPath!!).exists())
        assertTrue(finalState.downloadedApkSha256!!.length == 64)
    }

    @Test
    fun `CodingStudioScreen switches between Chat, Preview, and Files tabs cleanly`() {
        val container = ShamContainer(context)
        val vm = CodingStudioViewModel(container)

        composeRule.setContent {
            ShamAITheme {
                CodingStudioScreen(viewModel = vm, onBack = {})
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("studio_chat_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("studio_chat_input").assertIsDisplayed()

        composeRule.onNodeWithTag("studio_tab_files").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("studio_files_tree_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("studio_files_tree_card").assertIsDisplayed()

        composeRule.onNodeWithTag("studio_tab_preview").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("studio_web_preview_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("studio_web_preview_card").assertIsDisplayed()
    }
}
