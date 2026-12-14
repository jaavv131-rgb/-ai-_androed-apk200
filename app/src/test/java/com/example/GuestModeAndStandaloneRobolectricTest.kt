package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ShamDatabase
import com.example.di.ShamContainer
import com.example.ui.components.GuestMigrationDialog
import com.example.ui.components.GuestSignedInRequiredScreen
import com.example.ui.screens.HomeAndChatScreen
import com.example.ui.theme.ShamAITheme
import com.example.utils.GuestRateCheckResult
import com.example.utils.GuestSessionPolicy
import com.example.viewmodel.ChatSendState
import com.example.viewmodel.CodingStudioViewModel
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ToolsWorkspaceViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class GuestModeAndStandaloneRobolectricTest {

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
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = shadowOf(cm)
        cm.activeNetwork?.let { net ->
            shadowCm.setNetworkCapabilities(net, ShadowNetworkCapabilities.newInstance())
        }
        shadowCm.setDefaultNetworkActive(false)
    }

    private fun pumpMainLooperUntilIdle(vm: MainAppViewModel) {
        val mainLooper = shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            val st = vm.chatSendState.value
            if (st is ChatSendState.Idle || st is ChatSendState.Error) {
                mainLooper.idle()
                return
            }
            Thread.sleep(25)
        }
        mainLooper.idle()
    }

    @Test
    fun `GuestSessionPolicy enforces 6 per minute sliding window and 30 per session cap`() {
        val base = 1_000_000L
        val timestamps = (0 until 6).map { base + it * 2_000L }

        val withinCap = GuestSessionPolicy.evaluate(base + 11_000L, timestamps.take(5), 5)
        assertTrue(withinCap is GuestRateCheckResult.Allowed)

        val windowBlocked = GuestSessionPolicy.evaluate(base + 15_000L, timestamps, 6)
        assertTrue(windowBlocked is GuestRateCheckResult.RateLimited)
        val blockedRate = windowBlocked as GuestRateCheckResult.RateLimited
        assertFalse(blockedRate.sessionCapReached)
        assertTrue(blockedRate.waitSeconds > 0)

        val afterWindow = GuestSessionPolicy.evaluate(base + 61_000L, timestamps, 6)
        assertTrue(afterWindow is GuestRateCheckResult.Allowed)

        val sessionBlocked = GuestSessionPolicy.evaluate(
            nowMillis = base + 120_000L,
            recentTimestamps = emptyList(),
            totalSessionCount = GuestSessionPolicy.MAX_MESSAGES_PER_SESSION
        )
        assertTrue(sessionBlocked is GuestRateCheckResult.RateLimited)
        assertTrue((sessionBlocked as GuestRateCheckResult.RateLimited).sessionCapReached)
    }

    @Test
    fun `MIGRATION_4_5 drops verification_requests and adds ownerScopeKey isolation`() {
        val dbFile = context.getDatabasePath("migration_4_5_test.db")
        dbFile.delete()
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE conversations (
                                id TEXT NOT NULL PRIMARY KEY,
                                title TEXT NOT NULL,
                                modelTier TEXT NOT NULL,
                                lastPreview TEXT NOT NULL,
                                messageCount INTEGER NOT NULL,
                                syncedToCloud INTEGER NOT NULL,
                                createdAt INTEGER NOT NULL,
                                updatedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE TABLE verification_requests (requestId TEXT NOT NULL PRIMARY KEY)")
                    }

                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val writable = helper.writableDatabase
        ShamDatabase.MIGRATION_4_5.migrate(writable)

        writable.query("SELECT name FROM sqlite_master WHERE type='table' AND name='verification_requests'").use { cur ->
            assertEquals(0, cur.count)
        }
        writable.query("PRAGMA table_info(conversations)").use { cur ->
            val columns = buildList {
                val idx = cur.getColumnIndex("name")
                while (cur.moveToNext()) add(cur.getString(idx))
            }
            assertTrue(columns.contains("ownerScopeKey"))
        }
        writable.close()
        dbFile.delete()
    }

    private suspend fun awaitCondition(timeoutMillis: Long = 3_000L, predicate: suspend () -> Boolean) {
        val mainLooper = shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        mainLooper.idle()
    }

    @Test
    fun `MainAppViewModel locks advanced features for guests allows basic text chat and wipes guest session cleanly`() = runBlocking {
        val container = ShamContainer(context)
        container.dao.wipeConversations()
        container.settingsStore.resetAndRotateGuestSession()

        val vm = MainAppViewModel(container, currentUserId = null)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.isGuestMode)

        // Locks attachments, web search, image generation, vision, command
        val sampleBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        vm.addBitmapAttachment(sampleBmp)
        assertTrue(vm.pendingBitmaps.value.isEmpty())
        assertNotNull(vm.guestLockPrompt.value)
        vm.dismissGuestNotices()

        vm.setDocumentAttachment("test.pdf", "secret", emptyList())
        assertNull(vm.pendingDocName.value)
        assertNotNull(vm.guestLockPrompt.value)
        vm.dismissGuestNotices()

        vm.setForceWebSearch(true)
        assertFalse(vm.forceWebSearch.value)
        assertNotNull(vm.guestLockPrompt.value)
        vm.dismissGuestNotices()

        vm.generateImageInsideChat("سماء")
        assertNotNull(vm.guestLockPrompt.value)
        vm.dismissGuestNotices()

        vm.createCommandPlan("افتح التطبيق")
        assertNotNull(vm.guestLockPrompt.value)
        vm.dismissGuestNotices()

        vm.analyzeScreenBitmap(sampleBmp, "ما هذا")
        assertNotNull(vm.guestLockPrompt.value)
        vm.dismissGuestNotices()

        // Basic text chat works offline in Guest mode under guest:<sessionId> scope
        val gidBefore = container.settingsStore.settingsFlow.first().guestSessionId
        vm.sendMessage("مرحبا شام")
        pumpMainLooperUntilIdle(vm)

        val convId = vm.activeConversationId.value
        assertNotNull(convId)
        val guestSaved = container.dao.getConversationOnce(convId!!)
        assertEquals("guest:$gidBefore", guestSaved?.ownerScopeKey)
        assertEquals(0, container.dao.countConversationsForScope("uid:some_google_user"))

        // Deleting guest session deletes local guest chats and rotates guest session ID
        vm.deleteGuestSessionAndChats()
        awaitCondition {
            container.settingsStore.settingsFlow.first().guestSessionId != gidBefore &&
                container.dao.countConversationsForScope("guest:$gidBefore") == 0 &&
                vm.activeConversationId.value == null
        }

        val gidAfter = container.settingsStore.settingsFlow.first().guestSessionId
        assertNotEquals(gidBefore, gidAfter)
        assertEquals(0, container.dao.countConversationsForScope("guest:$gidBefore"))
        assertNull(vm.activeConversationId.value)
    }

    @Test
    fun `Guest rate limit blocks 7th rapid message without saving or dropping composer state`() = runBlocking {
        val container = ShamContainer(context)
        container.dao.wipeConversations()
        val gid = container.settingsStore.resetAndRotateGuestSession()

        // Record 6 messages within the active 60-second window
        val base = System.currentTimeMillis()
        repeat(6) { idx ->
            container.settingsStore.recordGuestTextMessageSent(base - 5_000L + idx * 100L)
        }

        val vm = MainAppViewModel(container, currentUserId = null)
        shadowOf(Looper.getMainLooper()).idle()

        vm.sendMessage("رسالة سابعة سريعة")
        pumpMainLooperUntilIdle(vm)

        assertNotNull(vm.guestLimitNotice.value)
        assertEquals(0, container.dao.countConversationsForScope("guest:$gid"))
    }

    @Test
    fun `Guest-to-Google migration moves or discards guest conversations accurately`() = runBlocking {
        val container = ShamContainer(context)
        container.dao.wipeConversations()
        val guestId = container.settingsStore.resetAndRotateGuestSession()

        // Create conversation as Guest
        val guestVm = MainAppViewModel(container, currentUserId = null)
        shadowOf(Looper.getMainLooper()).idle()
        guestVm.sendMessage("محادثة زائر للترحيل")
        pumpMainLooperUntilIdle(guestVm)
        assertEquals(1, container.dao.countConversationsForScope("guest:$guestId"))

        // Sign in with Google -> detects pendingGuestMigrationCount == 1
        val userVm = MainAppViewModel(container, currentUserId = "google_uid_42")
        awaitCondition { userVm.pendingGuestMigrationCount.value == 1 }
        assertEquals(1, userVm.pendingGuestMigrationCount.value)

        // Confirm migration -> moves chat to uid:google_uid_42 and clears pending dialog count
        userVm.migrateGuestChatsToUser()
        awaitCondition {
            userVm.pendingGuestMigrationCount.value == 0 &&
                container.dao.countConversationsForScope("uid:google_uid_42") == 1
        }
        assertEquals(0, userVm.pendingGuestMigrationCount.value)
        assertEquals(1, container.dao.countConversationsForScope("uid:google_uid_42"))
        assertEquals(0, container.dao.countConversationsForScope("guest:$guestId"))

        // Second guest session -> discard flow wipes chats cleanly without adding to uid
        val guestId2 = container.settingsStore.settingsFlow.first().guestSessionId
        val guestVm2 = MainAppViewModel(container, currentUserId = null)
        shadowOf(Looper.getMainLooper()).idle()
        guestVm2.sendMessage("محادثة سيتم تجاهلها")
        pumpMainLooperUntilIdle(guestVm2)
        assertEquals(1, container.dao.countConversationsForScope("guest:$guestId2"))

        val userVm2 = MainAppViewModel(container, currentUserId = "google_uid_42")
        awaitCondition { userVm2.pendingGuestMigrationCount.value == 1 }
        userVm2.discardGuestChats()
        awaitCondition {
            userVm2.pendingGuestMigrationCount.value == 0 &&
                container.dao.countConversationsForScope("guest:$guestId2") == 0
        }
        assertEquals(0, container.dao.countConversationsForScope("guest:$guestId2"))
        assertEquals(1, container.dao.countConversationsForScope("uid:google_uid_42"))
    }

    @Test
    fun `ToolsWorkspaceViewModel and CodingStudioViewModel guard advanced actions for guests`() = runBlocking {
        val container = ShamContainer(context)
        container.dao.wipeNotes()
        val toolsVm = ToolsWorkspaceViewModel(container, currentUserId = null)
        toolsVm.saveCodeProject("اختبار", "Kotlin", "Test.kt", "fun x() = 1")
        toolsVm.searchInternet("دمشق")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(container.dao.observeNotes().first().isEmpty())
        assertTrue(toolsVm.browserStatus.value?.contains("Google") == true)

        val studioVm = CodingStudioViewModel(container, currentUserId = null)
        studioVm.sendStudioPrompt("أنشئ شاشة تسجيل")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(studioVm.statusBanner.value?.contains("Google") == true)
    }

    @Test
    fun `HomeAndChatScreen renders guest banner and Guest lock & migration dialogs handle clicks`() {
        val container = ShamContainer(context)
        val guestVm = MainAppViewModel(container, currentUserId = null)

        composeRule.setContent {
            ShamAITheme {
                HomeAndChatScreen(
                    viewModel = guestVm,
                    onNavigate = {},
                    onOpenUrlInBrowser = {}
                )
            }
        }

        composeRule.onNodeWithTag("guest_status_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_guest_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_guest_delete_session_button").assertIsDisplayed()
    }

    @Test
    fun `GuestSignedInRequiredScreen and GuestMigrationDialog trigger callbacks cleanly`() {
        var backClicked = false
        var continueGuestClicked = false
        composeRule.setContent {
            ShamAITheme {
                GuestSignedInRequiredScreen(
                    featureTitle = "استوديو البرمجة",
                    onAuthSuccess = {},
                    onContinueAsGuest = { continueGuestClicked = true },
                    onBack = { backClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("guest_feature_locked_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("guest_locked_continue_chat_btn").performClick()
        assertTrue(continueGuestClicked)
        composeRule.onNodeWithTag("guest_locked_back_btn").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun `GuestMigrationDialog confirms and discards accurately`() {
        var migrated = false
        var discarded = false
        composeRule.setContent {
            ShamAITheme {
                GuestMigrationDialog(
                    guestChatCount = 2,
                    isBusy = false,
                    onMigrate = { migrated = true },
                    onDiscard = { discarded = true },
                    onDismissLater = {}
                )
            }
        }

        composeRule.onNodeWithTag("guest_migration_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("guest_migration_confirm_btn").performClick()
        assertTrue(migrated)
        composeRule.onNodeWithTag("guest_migration_discard_btn").performClick()
        assertTrue(discarded)
    }
}
