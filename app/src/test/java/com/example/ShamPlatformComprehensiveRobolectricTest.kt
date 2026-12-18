package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.coding.ExternalAiProviderType
import com.example.coding.StudioProjectTemplates
import com.example.data.remote.AdminRole
import com.example.data.remote.PLATFORM_OWNER_EMAIL
import com.example.data.remote.PlatformSettingsDto
import com.example.data.remote.VerificationMethod
import com.example.data.remote.VerifiedPerkKey
import com.example.data.remote.canUseVerifiedPerk
import com.example.data.remote.isPlatformOwnerEmail
import com.example.di.ShamContainer
import com.example.storage.DeviceStorageSnapshot
import com.example.storage.SmartStorageDatabase
import com.example.storage.SmartStorageEngine
import com.example.storage.StorageModuleStatus
import com.example.sync.OfflineSyncManager
import com.example.sync.SyncItemStatus
import com.example.sync.SyncQueueDatabase
import com.example.sync.SyncUiStatus
import com.example.ui.components.EffectsLibrarySheet
import com.example.ui.components.social.VerificationRequestDialog
import com.example.ui.components.studio.StudioThemeTokens
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.ShamSmartStorageScreen
import com.example.ui.screens.SocialFeedScreen
import com.example.ui.theme.ShamAITheme
import com.example.video.EffectCategory
import com.example.video.EffectsCatalogEngine
import com.example.video.ExportConfig
import com.example.video.ExportQualityPreset
import com.example.viewmodel.AdminPanelViewModel
import com.example.viewmodel.SmartStorageViewModel
import com.example.viewmodel.SocialFeedViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShamPlatformComprehensiveRobolectricTest {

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

    @Test
    fun smartStorage_zipGzipRoundTrip_and_zipSlipBlocked() {
        val sample = "مرحباً بك في نظام التخزين الذكي لتطبيق Sham AI! ".repeat(40).toByteArray()
        val gz = SmartStorageEngine.compressGzip(sample)
        assertTrue("GZIP should shrink repetitive text", gz.size < sample.size)
        assertArrayEquals(sample, SmartStorageEngine.decompressGzip(gz))

        val workDir = File(context.cacheDir, "zip_test_${System.nanoTime()}").apply { mkdirs() }
        val zipFile = File(workDir, "sample.zip")
        SmartStorageEngine.compressEntriesToZip(
            listOf("a.txt" to sample, "sub/b.txt" to "hello".toByteArray()),
            zipFile
        )
        val outDir = File(workDir, "out")
        val extractedCount = SmartStorageEngine.extractZipSafely(zipFile, outDir)
        assertEquals(2, extractedCount)
        assertArrayEquals(sample, File(outDir, "a.txt").readBytes())
        assertEquals("hello", File(outDir, "sub/b.txt").readText())

        // Craft malicious Zip Slip archive
        val evilZip = File(workDir, "evil.zip")
        ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../../escaped.txt"))
            zos.write("pwn".toByteArray())
            zos.closeEntry()
        }
        try {
            SmartStorageEngine.extractZipSafely(evilZip, File(workDir, "safe_out"))
            fail("Expected SecurityException for Zip Slip entry")
        } catch (_: SecurityException) {
            // Expected
        } finally {
            workDir.deleteRecursively()
        }
    }

    @Test
    fun smartStorage_dedup_lifecycle_userFileSafety_and_budget(): Unit = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SmartStorageDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val userProjectsDir = File(context.filesDir, "user_projects").apply { mkdirs() }
        val keepFile = File(userProjectsDir, "keep.txt").apply { writeText("DO_NOT_DELETE") }
        val engine = SmartStorageEngine(context, db)
        engine.rootDir.deleteRecursively()

        try {
            engine.initialize()
            val seeded = engine.observeModules().first()
            assertEquals(6, seeded.size)
            assertTrue(seeded.all { it.status == StorageModuleStatus.NOT_DOWNLOADED })

            val initialSnap = engine.refreshSnapshot()
            assertEquals(DeviceStorageSnapshot.DEFAULT_BUDGET_BYTES, initialSnap.budgetLimitBytes)
            assertEquals(0L, initialSnap.compressedModulesBytes)
            assertEquals(0L, initialSnap.installedModulesBytes)
            assertTrue(initialSnap.isWithinBudget)

            // SHA-256 content-addressed deduplication
            val blobBytes = "duplicate-payload-sham-ai".repeat(50).toByteArray()
            val firstRef = engine.storeBlobDedup(blobBytes)
            val secondRef = engine.storeBlobDedup(blobBytes)
            assertEquals(firstRef.sha256, secondRef.sha256)
            assertEquals(1, firstRef.refCount)
            assertEquals(2, secondRef.refCount)
            val snapAfterDedup = engine.refreshSnapshot()
            assertTrue(snapAfterDedup.dedupSavedBytes >= blobBytes.size.toLong())
            assertTrue(engine.releaseBlob(firstRef.sha256))
            assertTrue(File(firstRef.filePath).exists())
            assertTrue(engine.releaseBlob(firstRef.sha256))
            assertFalse(File(firstRef.filePath).exists())

            // Full module lifecycle: build/install -> recompress -> unpack -> delete
            val moduleId = "pack_coding_templates"
            val installed = engine.downloadOrBuildModule(moduleId, unpackImmediately = true).getOrThrow()
            assertEquals(StorageModuleStatus.INSTALLED, installed.status)
            assertTrue(installed.unpackedBytes > 0L)
            assertEquals("coding_lab", installed.linkedRoute)

            val recompressed = engine.recompressModule(moduleId).getOrThrow()
            assertEquals(StorageModuleStatus.COMPRESSED, recompressed.status)
            assertTrue(recompressed.compressedBytes > 0L)
            assertEquals(0L, recompressed.unpackedBytes)

            val unpacked = engine.unpackModule(moduleId).getOrThrow()
            assertEquals(StorageModuleStatus.INSTALLED, unpacked.status)
            assertTrue(unpacked.unpackedBytes > 0L)

            // Temp cleanup & delete module must NEVER touch user files
            File(engine.tempDir, "tmp.part").writeText("scratch")
            assertTrue(engine.clearTempFilesSafely() > 0L)
            val deleted = engine.deleteModule(moduleId).getOrThrow()
            assertEquals(StorageModuleStatus.NOT_DOWNLOADED, deleted.status)
            assertTrue(keepFile.exists())
            assertEquals("DO_NOT_DELETE", keepFile.readText())
        } finally {
            keepFile.delete()
            db.close()
        }
    }

    @Test
    fun offlineSyncQueue_dedup_autoDrain_failurePreservation_and_retry(): Unit = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SyncQueueDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val manager = OfflineSyncManager(context, db, scope, autoObserveNetwork = false)

        try {
            manager.setOnlineForTesting(false)
            delay(100)
            assertFalse(manager.isOnline.value)

            val inserted = manager.enqueue("key_1", "op_test", "{\"v\":1}")
            val duplicate = manager.enqueue("key_1", "op_test", "{\"v\":1}")
            assertTrue(inserted)
            assertFalse(duplicate)
            assertTrue(manager.syncStatus.value is SyncUiStatus.Offline)

            val delivered = mutableListOf<String>()
            var shouldFail = true
            manager.registerHandler("op_test") { payload ->
                if (shouldFail) Result.failure(IllegalStateException("network_down"))
                else {
                    delivered += payload
                    Result.success(Unit)
                }
            }

            // Going online auto-drains; failing handler preserves FAILED item with retryCount == 1
            manager.setOnlineForTesting(true)
            repeat(40) {
                val items = manager.getAllItems()
                if (items.firstOrNull()?.status == SyncItemStatus.FAILED) return@repeat
                delay(50)
            }
            val failedItems = manager.getAllItems()
            assertEquals(1, failedItems.size)
            assertEquals(SyncItemStatus.FAILED, failedItems.first().status)
            assertEquals(1, failedItems.first().retryCount)
            assertTrue(failedItems.first().lastError.contains("network_down"))
            assertTrue(manager.syncStatus.value is SyncUiStatus.Error)

            // Recovery succeeds via retryFailed
            shouldFail = false
            val retried = manager.retryFailed()
            assertEquals(1, retried)
            assertEquals(1, delivered.size)
            assertTrue(manager.getAllItems().isEmpty())
            assertTrue(manager.syncStatus.value is SyncUiStatus.Synced)
        } finally {
            db.close()
        }
    }

    @Test
    fun governance_ownerEmail_twoVerificationMethods_and_34Perks() {
        assertEquals("jaavv131@gmail.com", PLATFORM_OWNER_EMAIL)
        assertTrue(isPlatformOwnerEmail("jaavv131@gmail.com", emailVerified = true))
        assertTrue(isPlatformOwnerEmail("JAAVV131@GMAIL.COM", emailVerified = true))
        assertFalse(isPlatformOwnerEmail("jaavv131@gmail.com", emailVerified = false))
        assertFalse(isPlatformOwnerEmail("kkkbkbjbgvvhbh@gmail.com", emailVerified = true))
        assertFalse(isPlatformOwnerEmail(null, emailVerified = true))

        assertEquals(2, VerificationMethod.entries.size)
        assertEquals(
            setOf("camera_request", "owner_direct"),
            VerificationMethod.entries.map { it.key }.toSet()
        )
        assertEquals(AdminRole.OWNER, AdminRole.fromKey("owner"))
        assertEquals(AdminRole.MODERATOR, AdminRole.fromKey("moderator"))

        assertEquals(34, VerifiedPerkKey.entries.size)
        assertEquals(34, VerifiedPerkKey.entries.map { it.key }.toSet().size)

        val allOn = PlatformSettingsDto(perkFlags = VerifiedPerkKey.defaultEnabledMap())
        assertTrue(canUseVerifiedPerk(true, allOn, VerifiedPerkKey.POST_ALBUMS))
        assertFalse(canUseVerifiedPerk(false, allOn, VerifiedPerkKey.POST_ALBUMS))

        val disabled = PlatformSettingsDto(perkFlags = mapOf(VerifiedPerkKey.POST_ALBUMS.key to false))
        assertFalse(canUseVerifiedPerk(true, disabled, VerifiedPerkKey.POST_ALBUMS))
    }

    @Test
    fun montageAndCodingStudios_defaults_pinkTheme_presets_and_templates() {
        assertFalse(ExportConfig().includeWatermark)
        assertFalse(ExportConfig.fromPreset(ExportQualityPreset.FHD_1080P).includeWatermark)

        val pink = StudioThemeTokens.EffectsSheetPinkBg
        assertTrue("Effects library background must be pink (R > B > G)", pink.red > pink.blue && pink.blue > pink.green)

        val presets = EffectsCatalogEngine.allPresets()
        val ids = presets.map { it.id }
        assertEquals("Preset IDs must be unique", ids.size, ids.toSet().size)
        val requiredIds = listOf(
            "fx_dir_right", "fx_dir_left", "fx_dir_up", "fx_dir_down",
            "fx_dir_in", "fx_dir_out", "fx_dir_brighten", "fx_dir_darken",
            "fx_dir_forward", "fx_dir_back", "fx_comp_zoom_shake", "fx_comp_light_blur"
        )
        for (req in requiredIds) {
            assertTrue("Missing preset $req", req in ids)
        }

        assertEquals("gemini-4-hydrogen", ExternalAiProviderType.GEMINI.defaultModel)
        val templateIds = StudioProjectTemplates.starterTemplates.map { it.id }
        assertTrue("flutter_app" in templateIds)
        assertTrue("java_utility" in templateIds)
    }

    @Test
    fun composeSmoke_smartStorageScreen() {
        val storageDb = Room.inMemoryDatabaseBuilder(context, SmartStorageDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val storageVm = SmartStorageViewModel(SmartStorageEngine(context, storageDb))
            composeRule.setContent {
                ShamAITheme {
                    ShamSmartStorageScreen(viewModel = storageVm, onBack = {}, onOpenRoute = {})
                }
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onNodeWithTag("smart_storage_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("smart_storage_budget_card").assertIsDisplayed()
        } finally {
            storageDb.close()
        }
    }

    @Test
    fun composeSmoke_effectsLibrarySheetNumberedCategory() {
        val firstCat = EffectCategory.entries.minBy { it.orderNumber }
        composeRule.setContent {
            ShamAITheme {
                EffectsLibrarySheet(
                    presets = EffectsCatalogEngine.allPresets().take(12),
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
        composeRule.onNodeWithText("${firstCat.orderNumber}. ${firstCat.arabicTitle}", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun composeSmoke_adminPanelSignedOutDenied() {
        val container = ShamContainer(context)
        val adminVm = AdminPanelViewModel(container, currentUserId = null)
        composeRule.setContent {
            ShamAITheme { AdminPanelScreen(viewModel = adminVm, onBack = {}) }
        }
        composeRule.onNodeWithTag("admin_access_denied_card").assertIsDisplayed()
    }

    @Test
    fun composeSmoke_socialFeedSignedOutCard() {
        val container = ShamContainer(context)
        val socialVm = SocialFeedViewModel(container, currentUserId = null)
        composeRule.setContent {
            ShamAITheme { SocialFeedScreen(viewModel = socialVm, onBack = {}, onOpenAuth = {}) }
        }
        composeRule.onNodeWithTag("social_feed_signed_out_card").assertIsDisplayed()
    }

    @Test
    fun composeSmoke_verificationDialogLiveCameraOnly() {
        val container = ShamContainer(context)
        val socialVm = SocialFeedViewModel(container, currentUserId = null)
        composeRule.setContent {
            ShamAITheme { VerificationRequestDialog(viewModel = socialVm, onDismiss = {}) }
        }
        composeRule.onNodeWithTag("verification_request_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("verification_open_camera_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("verification_gallery_btn").assertDoesNotExist()
        composeRule.onNodeWithText("اختر من المعرض", substring = true).assertDoesNotExist()
    }
}
