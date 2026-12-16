package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ShamDatabase
import com.example.di.ShamContainer
import com.example.ui.screens.HomeAndChatScreen
import com.example.ui.theme.ShamAITheme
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

    @Test
    fun `MainAppViewModel unlocks all features without sign-in and stores local chats`() = runBlocking {
        val container = ShamContainer(context)
        container.dao.wipeConversations()

        val vm = MainAppViewModel(container, currentUserId = null)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(vm.isGuestMode)

        // Unlocks attachments, web search, image generation, vision, command without sign-in
        val sampleBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        vm.addBitmapAttachment(sampleBmp)
        assertEquals(1, vm.pendingBitmaps.value.size)
        assertNull(vm.guestLockPrompt.value)

        vm.setDocumentAttachment("test.pdf", "content", emptyList())
        assertEquals("test.pdf", vm.pendingDocName.value)
        assertNull(vm.guestLockPrompt.value)

        vm.setForceWebSearch(true)
        assertTrue(vm.forceWebSearch.value)
        assertNull(vm.guestLockPrompt.value)
        vm.setForceWebSearch(false)
        vm.clearAttachments()

        vm.generateImageInsideChat("سماء")
        assertNull(vm.guestLockPrompt.value)

        vm.createCommandPlan("افتح التطبيق")
        assertNull(vm.guestLockPrompt.value)

        vm.analyzeScreenBitmap(sampleBmp, "ما هذا")
        assertNull(vm.guestLockPrompt.value)

        // Chat works locally without sign-in under local scope
        vm.sendMessage("مرحبا شام")
        pumpMainLooperUntilIdle(vm)

        val convId = vm.activeConversationId.value
        assertNotNull(convId)
        val saved = container.dao.getConversationOnce(convId!!)
        assertEquals("local", saved?.ownerScopeKey)
        assertNull(vm.guestLimitNotice.value)
    }

    @Test
    fun `Unauthenticated user sends rapid messages without rate limit or session cap`() = runBlocking {
        val container = ShamContainer(context)
        container.dao.wipeConversations()

        val base = System.currentTimeMillis()
        repeat(10) { idx ->
            container.settingsStore.recordGuestTextMessageSent(base - 5_000L + idx * 100L)
        }

        val vm = MainAppViewModel(container, currentUserId = null)
        shadowOf(Looper.getMainLooper()).idle()

        vm.sendMessage("رسالة بدون قيود")
        pumpMainLooperUntilIdle(vm)

        assertNull(vm.guestLimitNotice.value)
        assertEquals(1, container.dao.countConversationsForScope("local"))
    }

    @Test
    fun `ToolsWorkspaceViewModel and CodingStudioViewModel allow full local usage without sign-in`() = runBlocking {
        val container = ShamContainer(context)
        container.dao.wipeNotes()
        val toolsVm = ToolsWorkspaceViewModel(container, currentUserId = null)
        assertFalse(toolsVm.isGuestMode)

        toolsVm.saveCodeProject("اختبار", "Kotlin", "Test.kt", "fun x() = 1")
        toolsVm.saveNote("ملاحظة محلية", "محتوى كامل بدون تسجيل")
        awaitCondition { container.dao.observeNotes().first().size == 2 }
        assertEquals(2, container.dao.observeNotes().first().size)

        val studioVm = CodingStudioViewModel(container, currentUserId = null)
        assertFalse(studioVm.isGuestMode)
        studioVm.sendStudioPrompt("أنشئ شاشة تسجيل")
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(studioVm.statusBanner.value?.contains("Google") == true)
    }

    @Test
    fun `HomeAndChatScreen renders full composer without guest banner when signed out`() {
        val container = ShamContainer(context)
        val vm = MainAppViewModel(container, currentUserId = null)

        composeRule.setContent {
            ShamAITheme {
                HomeAndChatScreen(
                    viewModel = vm,
                    onNavigate = {},
                    onOpenUrlInBrowser = {}
                )
            }
        }

        assertEquals(0, composeRule.onAllNodesWithTag("guest_status_banner").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_guest_sign_in_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_guest_delete_session_button").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("home_web_search_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_input_field").assertIsDisplayed()
    }
}
